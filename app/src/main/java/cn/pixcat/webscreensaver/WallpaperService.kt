package cn.pixcat.webscreensaver

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient

class WebWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = WebEngine()

    inner class WebEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private var entry: Entry? = null
        private var surfaceW = 0
        private var surfaceH = 0
        private var visible = false
        private var surfaceReady = false

        private var bitmap: Bitmap? = null
        private var nextBitmap: Bitmap? = null
        private var incomingBitmap: Bitmap? = null
        private var fadeStep = 0
        private var fetchToken = 0
        private var imageLoading = false
        private var imageRetryDelay = 1000L
        private val imageRetryRunnable = Runnable {
            val e = entry
            if (visible && surfaceReady && e?.type == EntryType.IMAGE) {
                fetchImage(e, first = bitmap == null)
            }
        }

        private var videoPlayer: VideoPlayer? = null
        private var webView: WebView? = null
        private var prefs: SharedPreferences? = null
        private var handlingPrefsChange = false
        private var videoRetryRunnable: Runnable? = null

        private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (handlingPrefsChange) return@OnSharedPreferenceChangeListener
            if (key != EntryStore.KEY_ACTIVE_WALLPAPER && key != EntryStore.KEY_ENTRIES) return@OnSharedPreferenceChangeListener
            handlingPrefsChange = true
            try {
                val newEntry = EntryStore.activeWallpaperEntry(this@WebWallpaperService)
                if (newEntry != entry) switchWallpaperEntry(newEntry)
            } finally {
                handlingPrefsChange = false
            }
        }

        private val imageSwitchRunnable = Runnable { switchImage() }
        private val imageFadeRunnable = Runnable { fadeStepDraw() }
        private val webDrawRunnable = Runnable { drawWeb() }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            entry = EntryStore.activeWallpaperEntry(this@WebWallpaperService)
            setTouchEventsEnabled(false)
            val p = this@WebWallpaperService.getSharedPreferences(EntryStore.PREFS, Context.MODE_PRIVATE)
            prefs = p
            p.registerOnSharedPreferenceChangeListener(prefsListener)
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            surfaceReady = true
            val current = EntryStore.activeWallpaperEntry(this@WebWallpaperService)
            if (current != entry) {
                entry = current
            }
            startEntry()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceW = width
            surfaceH = height
            layoutWebView()
            videoPlayer?.setSurface(holder.surface)
            drawCurrent()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            super.onSurfaceDestroyed(holder)
            surfaceReady = false
            stopEntry()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            if (visible) {
                val current = EntryStore.activeWallpaperEntry(this@WebWallpaperService)
                if (current != entry) {
                    switchWallpaperEntry(current)
                } else if (surfaceReady) {
                    resumeEntry()
                }
            } else {
                pauseEntry()
            }
        }

        override fun onDestroy() {
            prefs?.unregisterOnSharedPreferenceChangeListener(prefsListener)
            prefs = null
            stopEntry()
            super.onDestroy()
        }

        private fun switchWallpaperEntry(newEntry: Entry?) {
            stopEntry()
            entry = newEntry
            if (surfaceReady) {
                startEntry()
                if (!visible) pauseEntry()
            }
        }

        private fun startEntry() {
            val e = entry ?: return
            when (e.type) {
                EntryType.WEB -> startWeb(e)
                EntryType.IMAGE -> startImage(e)
                EntryType.VIDEO -> startVideo(e)
            }
        }

        private fun resumeEntry() {
            val e = entry ?: return
            when (e.type) {
                EntryType.WEB -> {
                    layoutWebView()
                    drawWeb()
                }
                EntryType.IMAGE -> {
                    drawCurrent()
                    if (bitmap == null || (e.imageMode == ImageMode.SLIDESHOW && nextBitmap == null)) {
                        fetchImage(e, first = bitmap == null)
                    }
                    if (e.imageMode == ImageMode.SLIDESHOW) scheduleImageSwitch(e)
                }
                EntryType.VIDEO -> {
                    try {
                        val s = surfaceHolder.surface
                        if (s != null) videoPlayer?.setSurface(s)
                    } catch (e: Exception) {
                    }
                    videoPlayer?.resume()
                }
            }
        }

        private fun pauseEntry() {
            val e = entry ?: return
            when (e.type) {
                EntryType.WEB -> handler.removeCallbacks(webDrawRunnable)
                EntryType.IMAGE -> {
                    handler.removeCallbacks(imageSwitchRunnable)
                    handler.removeCallbacks(imageRetryRunnable)
                }
                EntryType.VIDEO -> videoPlayer?.pause()
            }
        }

        private fun stopEntry() {
            fetchToken++
            imageRetryDelay = 1000L
            handler.removeCallbacks(imageRetryRunnable)
            handler.removeCallbacks(imageSwitchRunnable)
            handler.removeCallbacks(imageFadeRunnable)
            handler.removeCallbacks(webDrawRunnable)
            videoRetryRunnable?.let { handler.removeCallbacks(it) }
            videoRetryRunnable = null
            videoPlayer?.stop()
            videoPlayer = null
            try {
                webView?.stopLoading()
            } catch (e: Exception) {
            }
            try {
                webView?.destroy()
            } catch (e: Exception) {
            }
            webView = null
            bitmap?.recycle()
            bitmap = null
            nextBitmap?.recycle()
            nextBitmap = null
            incomingBitmap?.recycle()
            incomingBitmap = null
            clearSurface()
        }

        private fun clearSurface() {
            if (!surfaceReady) return
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) canvas.drawColor(0xFF000000.toInt())
            } catch (e: Exception) {
            } finally {
                try {
                    if (canvas != null) holder.unlockCanvasAndPost(canvas)
                } catch (e: Exception) {
                }
            }
        }

        private fun startWeb(e: Entry) {
            val wv = WebView(applicationContext)
            WebViewHelper.applySettings(wv.settings)
            wv.webViewClient = WebViewClient()
            webView = wv
            layoutWebView()
            wv.loadUrl(e.url)
            handler.post(webDrawRunnable)
        }

        private fun layoutWebView() {
            val wv = webView ?: return
            if (surfaceW > 0 && surfaceH > 0) {
                wv.measure(
                    View.MeasureSpec.makeMeasureSpec(surfaceW, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(surfaceH, View.MeasureSpec.EXACTLY)
                )
                wv.layout(0, 0, surfaceW, surfaceH)
            }
        }

        private fun drawWeb() {
            handler.removeCallbacks(webDrawRunnable)
            val wv = webView ?: return
            if (!visible || !surfaceReady) return
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) {
                    canvas.drawColor(0xFF000000.toInt())
                    wv.draw(canvas)
                }
            } catch (e: Exception) {
            } finally {
                try {
                    if (canvas != null) holder.unlockCanvasAndPost(canvas)
                } catch (e: Exception) {
                }
            }
            handler.postDelayed(webDrawRunnable, 1000L)
        }

        private fun startImage(e: Entry) {
            fetchToken++
            imageRetryDelay = 1000L
            handler.removeCallbacks(imageRetryRunnable)
            fetchImage(e, first = true)
        }

        private fun preloadNextImage(e: Entry) = fetchImage(e, first = false)

        private fun fetchImage(e: Entry, first: Boolean) {
            if (!visible || !surfaceReady || imageLoading) return
            handler.removeCallbacks(imageRetryRunnable)
            imageLoading = true
            val token = fetchToken
            val w = if (surfaceW > 0) surfaceW else 1920
            val h = if (surfaceH > 0) surfaceH else 1080
            Thread {
                val bmp = MediaFetcher.fetchBitmap(e.url, w, h)
                handler.post {
                    imageLoading = false
                    if (token != fetchToken) {
                        bmp?.recycle()
                        if (visible && surfaceReady && entry?.type == EntryType.IMAGE) {
                            handler.post(imageRetryRunnable)
                        }
                        return@post
                    }
                    if (bmp == null) {
                        if (visible && surfaceReady) {
                            handler.postDelayed(imageRetryRunnable, imageRetryDelay)
                            imageRetryDelay = (imageRetryDelay * 2).coerceAtMost(60000L)
                        }
                        return@post
                    }
                    imageRetryDelay = 1000L
                    if (first) {
                        bitmap?.recycle()
                        bitmap = bmp
                        if (visible && surfaceReady) {
                            drawCurrent()
                            if (e.imageMode == ImageMode.SLIDESHOW) {
                                preloadNextImage(e)
                                scheduleImageSwitch(e)
                            }
                        }
                    } else {
                        nextBitmap?.recycle()
                        nextBitmap = bmp
                    }
                }
            }.start()
        }

        private fun scheduleImageSwitch(e: Entry) {
            handler.removeCallbacks(imageSwitchRunnable)
            handler.postDelayed(imageSwitchRunnable, e.imageIntervalSec.coerceIn(3, 3600) * 1000L)
        }

        private fun switchImage() {
            val e = entry ?: return
            if (!visible || !surfaceReady || e.type != EntryType.IMAGE || e.imageMode != ImageMode.SLIDESHOW) return
            val nb = nextBitmap
            if (nb == null) {
                handler.postDelayed(imageSwitchRunnable, 1000L)
                return
            }
            nextBitmap = null
            incomingBitmap = nb
            fadeStep = 0
            handler.post(imageFadeRunnable)
            preloadNextImage(e)
            scheduleImageSwitch(e)
        }

        private fun fadeStepDraw() {
            val e = entry ?: return
            val incoming = incomingBitmap ?: return
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) {
                    canvas.drawColor(0xFF000000.toInt())
                    val cur = bitmap
                    if (cur != null) {
                        drawBitmapToCanvas(canvas, cur, 255, e.imageScale)
                    }
                    val alpha = ((fadeStep + 1) * 255 / 6).coerceIn(0, 255)
                    drawBitmapToCanvas(canvas, incoming, alpha, e.imageScale)
                }
            } catch (ex: Exception) {
            } finally {
                try {
                    if (canvas != null) holder.unlockCanvasAndPost(canvas)
                } catch (ex: Exception) {
                }
            }
            fadeStep++
            if (fadeStep < 6) {
                handler.postDelayed(imageFadeRunnable, 100L)
            } else {
                bitmap?.recycle()
                bitmap = incoming
                incomingBitmap = null
            }
        }

        private fun drawCurrent() {
            val e = entry ?: return
            if (e.type != EntryType.IMAGE) return
            val bmp = bitmap ?: return
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) {
                    canvas.drawColor(0xFF000000.toInt())
                    drawBitmapToCanvas(canvas, bmp, 255, e.imageScale)
                }
            } catch (ex: Exception) {
            } finally {
                try {
                    if (canvas != null) holder.unlockCanvasAndPost(canvas)
                } catch (ex: Exception) {
                }
            }
        }

        private fun drawBitmapToCanvas(canvas: Canvas, bmp: Bitmap, alpha: Int, scale: ImageScale) {
            val paint = Paint().apply { this.alpha = alpha }
            val dest = computeDestRect(bmp.width, bmp.height, canvas.width, canvas.height, scale)
            canvas.drawBitmap(bmp, null, dest, paint)
        }

        private fun computeDestRect(bw: Int, bh: Int, cw: Int, ch: Int, scale: ImageScale): Rect {
            if (scale == ImageScale.FILL) return Rect(0, 0, cw, ch)
            val s = minOf(cw.toFloat() / bw, ch.toFloat() / bh)
            val dw = (bw * s).toInt()
            val dh = (bh * s).toInt()
            return Rect((cw - dw) / 2, (ch - dh) / 2, (cw + dw) / 2, (ch + dh) / 2)
        }

        private fun startVideo(e: Entry) {
            var attempts = 0
            var vp: VideoPlayer? = null
            vp = VideoPlayer(
                handler = handler,
                surfaceProvider = {
                    try {
                        surfaceHolder.surface
                    } catch (ex: Exception) {
                        null
                    }
                },
                onBeforeSwitch = {},
                onSwitched = {},
                onError = {
                    val cur = vp
                    if (cur != null && videoPlayer === cur && attempts < 3) {
                        attempts++
                        val r = Runnable { cur.start(e.url, e.videoMode, e.videoIntervalSec, e.videoMuted) }
                        videoRetryRunnable = r
                        handler.postDelayed(r, 5000L)
                    }
                }
            )
            val player = vp ?: return
            videoPlayer = player
            try {
                player.setSurface(surfaceHolder.surface)
            } catch (ex: Exception) {
            }
            player.start(e.url, e.videoMode, e.videoIntervalSec, e.videoMuted)
        }
    }
}
