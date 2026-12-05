package cn.pixcat.webscreensaver

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView

class ScreensaverView @JvmOverloads constructor(
    ctx: Context,
    attrs: AttributeSet? = null
) : FrameLayout(ctx, attrs) {

    private val handler = Handler(Looper.getMainLooper())
    private val webView: WebView = WebView(ctx)
    private val imageA = ImageView(ctx)
    private val imageB = ImageView(ctx)
    private val textureView = TextureView(ctx)
    private val fadeView = View(ctx)
    private val errorView = TextView(ctx)

    private var entry: Entry? = null
    private var stopped = true
    private var fetchToken = 0
    private var fetchThread: Thread? = null
    private var frontIsA = true
    private var frontBitmap: Bitmap? = null
    private var nextBitmap: Bitmap? = null
    private var nextReady = false
    private var firstImageLoaded = false
    private var imageLoading = false
    private var imageRetryDelay = 1000L
    private val imageRetryRunnable = Runnable {
        val e = entry
        if (!stopped && e?.type == EntryType.IMAGE) {
            fetchImage(e, first = !firstImageLoaded)
        }
    }
    private var videoPlayer: VideoPlayer? = null
    private var videoSurface: Surface? = null

    private val imageSwitchRunnable = Runnable { switchImage() }
    private val imageWaitRunnable = Runnable { switchImage() }

    init {
        setBackgroundColor(0xFF000000.toInt())
        webView.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        addView(webView)
        for (iv in listOf(imageA, imageB)) {
            iv.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            iv.scaleType = ImageView.ScaleType.FIT_CENTER
            iv.visibility = View.GONE
            addView(iv)
        }
        textureView.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        textureView.visibility = View.GONE
        textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                videoSurface = Surface(st)
                videoPlayer?.setSurface(videoSurface)
            }

            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                videoPlayer?.setSurface(null)
                videoSurface?.release()
                videoSurface = null
                return true
            }

            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }
        addView(textureView)
        fadeView.setBackgroundColor(0xFF000000.toInt())
        fadeView.alpha = 0f
        fadeView.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        addView(fadeView)
        errorView.apply {
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            visibility = View.GONE
        }
        errorView.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        addView(errorView)
    }

    fun start(e: Entry) {
        entry = e
        stopped = false
        fetchToken++
        imageRetryDelay = 1000L
        firstImageLoaded = false
        handler.removeCallbacks(imageRetryRunnable)
        when (e.type) {
            EntryType.WEB -> startWeb(e)
            EntryType.IMAGE -> startImage(e)
            EntryType.VIDEO -> startVideo(e)
        }
    }

    fun stop() {
        stopped = true
        fetchToken++
        handler.removeCallbacks(imageSwitchRunnable)
        handler.removeCallbacks(imageWaitRunnable)
        handler.removeCallbacks(imageRetryRunnable)
        fetchThread?.interrupt()
        fetchThread = null
        videoPlayer?.stop()
        videoPlayer = null
        try {
            webView.stopLoading()
        } catch (e: Exception) {
        }
        recycleBitmaps()
    }

    fun showError(text: String) {
        errorView.text = text
        errorView.visibility = View.VISIBLE
    }

    private fun startWeb(e: Entry) {
        textureView.visibility = View.GONE
        imageA.visibility = View.GONE
        imageB.visibility = View.GONE
        webView.visibility = View.VISIBLE
        WebViewHelper.applySettings(webView.settings)
        webView.webViewClient = object : WebViewClient() {
            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                if (request.isForMainFrame) showError(context.getString(R.string.webview_load_error))
            }
        }
        webView.loadUrl(e.url)
    }

    private fun startImage(e: Entry) {
        webView.visibility = View.GONE
        textureView.visibility = View.GONE
        val scale = if (e.imageScale == ImageScale.FILL) {
            ImageView.ScaleType.FIT_XY
        } else {
            ImageView.ScaleType.FIT_CENTER
        }
        imageA.scaleType = scale
        imageB.scaleType = scale
        imageA.visibility = View.VISIBLE
        imageB.visibility = View.GONE
        imageB.alpha = 0f
        fetchFirstImage(e)
    }

    private fun fetchFirstImage(e: Entry) = fetchImage(e, first = true)

    private fun preloadNext(e: Entry) = fetchImage(e, first = false)

    private fun fetchImage(e: Entry, first: Boolean) {
        if (stopped || imageLoading) return
        handler.removeCallbacks(imageRetryRunnable)
        imageLoading = true
        val token = fetchToken
        val w = if (width > 0) width else 1920
        val h = if (height > 0) height else 1080
        fetchThread = Thread {
            val bmp = MediaFetcher.fetchBitmap(e.url, w, h)
            handler.post {
                imageLoading = false
                fetchThread = null
                if (stopped || token != fetchToken) {
                    bmp?.recycle()
                    // A new session waits for the old request to finish before loading.
                    if (!stopped && entry?.type == EntryType.IMAGE) {
                        handler.post(imageRetryRunnable)
                    }
                    return@post
                }
                if (bmp == null) {
                    if (first) showError(context.getString(R.string.image_load_error))
                    handler.postDelayed(imageRetryRunnable, imageRetryDelay)
                    imageRetryDelay = (imageRetryDelay * 2).coerceAtMost(60000L)
                    return@post
                }
                imageRetryDelay = 1000L
                errorView.visibility = View.GONE
                if (first) {
                    firstImageLoaded = true
                    showBitmap(bmp)
                    if (e.imageMode == ImageMode.SLIDESHOW) {
                        preloadNext(e)
                        scheduleImageSwitch(e)
                    }
                } else {
                    nextBitmap?.recycle()
                    nextBitmap = bmp
                    nextReady = true
                }
            }
        }.also { it.start() }
    }

    private fun scheduleImageSwitch(e: Entry) {
        handler.removeCallbacks(imageSwitchRunnable)
        handler.postDelayed(imageSwitchRunnable, e.imageIntervalSec.coerceIn(3, 3600) * 1000L)
    }

    private fun switchImage() {
        val e = entry ?: return
        if (stopped || e.type != EntryType.IMAGE || e.imageMode != ImageMode.SLIDESHOW) return
        if (!nextReady || nextBitmap == null) {
            handler.postDelayed(imageWaitRunnable, 1000L)
            return
        }
        val bmp = nextBitmap
        nextBitmap = null
        nextReady = false
        if (bmp != null) {
            showBitmap(bmp)
            preloadNext(e)
        }
        scheduleImageSwitch(e)
    }

    private fun showBitmap(bmp: Bitmap) {
        val front = if (frontIsA) imageA else imageB
        val back = if (frontIsA) imageB else imageA
        back.setImageBitmap(bmp)
        back.alpha = 0f
        back.visibility = View.VISIBLE
        back.animate().alpha(1f).setDuration(600).withEndAction {
            front.visibility = View.GONE
            front.alpha = 0f
            frontBitmap?.recycle()
            frontBitmap = bmp
            frontIsA = !frontIsA
        }.start()
    }

    private fun startVideo(e: Entry) {
        webView.visibility = View.GONE
        imageA.visibility = View.GONE
        imageB.visibility = View.GONE
        textureView.visibility = View.VISIBLE
        val vp = VideoPlayer(
            handler = handler,
            surfaceProvider = { videoSurface },
            onBeforeSwitch = {
                fadeView.animate().alpha(1f).setDuration(300).start()
            },
            onSwitched = {
                fadeView.animate().alpha(0f).setDuration(300).start()
            },
            onError = { showError(context.getString(R.string.video_load_error)) }
        )
        videoPlayer = vp
        if (textureView.isAvailable) {
            videoSurface = Surface(textureView.surfaceTexture)
            vp.setSurface(videoSurface)
        }
        vp.start(e.url, e.videoMode, e.videoIntervalSec, e.videoMuted)
    }

    private fun recycleBitmaps() {
        frontBitmap?.recycle()
        frontBitmap = null
        nextBitmap?.recycle()
        nextBitmap = null
        imageA.setImageBitmap(null)
        imageB.setImageBitmap(null)
    }
}
