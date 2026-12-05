package cn.pixcat.webscreensaver

import android.service.dreams.DreamService

class WebDreamService : DreamService() {

    private var view: ScreensaverView? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = true

        val v = ScreensaverView(this)
        setContentView(v)
        view = v
        val entry = EntryStore.activeDreamEntry(this)
        if (entry != null) {
            v.start(entry)
        } else {
            v.showError(getString(R.string.dream_no_url))
        }
    }

    override fun onDreamingStopped() {
        super.onDreamingStopped()
        view?.stop()
    }

    override fun onDetachedFromWindow() {
        view?.stop()
        view = null
        super.onDetachedFromWindow()
    }
}
