package cn.pixcat.webscreensaver

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class PreviewActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_ID = "entry_id"

        fun intent(ctx: Context, entry: Entry): Intent {
            return Intent(ctx, PreviewActivity::class.java)
                .putExtra(EXTRA_ID, entry.id)
        }
    }

    private var view: ScreensaverView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val id = intent.getStringExtra(EXTRA_ID)
        val entry = EntryStore.loadEntries(this).find { it.id == id }
        if (entry == null) {
            finish()
            return
        }
        setContentView(R.layout.activity_preview)
        view = findViewById(R.id.preview_view)
        view?.start(entry)
        Toast.makeText(this, R.string.preview_hint, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        view?.stop()
        view = null
        super.onDestroy()
    }
}
