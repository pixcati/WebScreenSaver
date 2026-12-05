package cn.pixcat.webscreensaver

import android.media.MediaPlayer
import android.os.Handler
import android.view.Surface

class VideoPlayer(
    private val handler: Handler,
    private val surfaceProvider: () -> Surface?,
    private val onBeforeSwitch: () -> Unit,
    private val onSwitched: () -> Unit,
    private val onError: () -> Unit
) {
    var mode: VideoMode = VideoMode.LOOP
    var intervalSec: Int = 30

    private var player: MediaPlayer? = null
    private var rawUrl: String? = null
    private var currentFinalUrl: String? = null
    private var switching = false
    private var stopped = false
    private var muted = false
    private var surface: Surface? = null
    private var pendingPlay = false

    private val switchRunnable = Runnable { switchToNext() }

    fun setSurface(s: Surface?) {
        surface = s
        try {
            player?.setSurface(s)
        } catch (e: Exception) {
        }
        if (s != null && pendingPlay) {
            pendingPlay = false
            prepareCurrent()
        }
    }

    fun start(url: String, mode: VideoMode, intervalSec: Int, muted: Boolean = false) {
        this.rawUrl = url
        this.mode = mode
        this.intervalSec = intervalSec.coerceIn(0, 3600)
        this.muted = muted
        stopped = false
        switching = false
        playFresh()
    }

    fun stop() {
        stopped = true
        handler.removeCallbacks(switchRunnable)
        releasePlayer()
        pendingPlay = false
    }

    fun pause() {
        try {
            player?.let { if (it.isPlaying) it.pause() }
        } catch (e: Exception) {
        }
    }

    fun resume() {
        try {
            player?.let { if (!it.isPlaying) it.start() }
        } catch (e: Exception) {
        }
    }

    private fun playFresh() {
        val url = rawUrl ?: return
        Thread {
            val finalUrl = MediaFetcher.resolveFinalUrl(url)
            handler.post {
                if (stopped) return@post
                currentFinalUrl = finalUrl
                prepareCurrent()
            }
        }.start()
    }

    private fun prepareCurrent() {
        val finalUrl = currentFinalUrl ?: return
        val s = surfaceProvider() ?: surface
        if (s == null) {
            pendingPlay = true
            return
        }
        surface = s
        releasePlayer()
        val mp = MediaPlayer()
        player = mp
        try {
            mp.setSurface(s)
            mp.setDataSource(finalUrl)
            if (muted) mp.setVolume(0f, 0f)
            if (mode == VideoMode.LOOP) mp.setLooping(true)
            mp.setOnPreparedListener {
                if (stopped) return@setOnPreparedListener
                it.start()
                onSwitched()
                switching = false
            }
            mp.setOnCompletionListener {
                if (stopped) return@setOnCompletionListener
                if (mode == VideoMode.SLIDESHOW) scheduleSwitch()
            }
            mp.setOnErrorListener { _, _, _ ->
                if (!stopped) onError()
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            if (!stopped) onError()
        }
    }

    private fun scheduleSwitch() {
        handler.removeCallbacks(switchRunnable)
        handler.postDelayed(switchRunnable, intervalSec * 1000L)
    }

    private fun switchToNext() {
        if (stopped || switching) return
        switching = true
        handler.removeCallbacks(switchRunnable)
        onBeforeSwitch()
        val url = rawUrl ?: return
        Thread {
            val finalUrl = MediaFetcher.resolveFinalUrl(url)
            handler.post {
                if (stopped) return@post
                if (finalUrl == currentFinalUrl) {
                    try {
                        player?.let {
                            it.seekTo(0)
                            if (!it.isPlaying) it.start()
                        }
                    } catch (e: Exception) {
                    }
                    onSwitched()
                    switching = false
                    return@post
                }
                currentFinalUrl = finalUrl
                prepareCurrent()
            }
        }.start()
    }

    private fun releasePlayer() {
        try {
            player?.stop()
        } catch (e: Exception) {
        }
        try {
            player?.release()
        } catch (e: Exception) {
        }
        player = null
    }
}
