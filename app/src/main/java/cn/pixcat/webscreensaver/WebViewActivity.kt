package cn.pixcat.webscreensaver

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class WebViewActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_ID = "entry_id"
        private const val EXTRA_NAME = "entry_name"
        private const val EXTRA_URL = "entry_url"

        fun intent(ctx: Context, entry: Entry): Intent {
            return Intent(ctx, WebViewActivity::class.java)
                .putExtra(EXTRA_ID, entry.id)
                .putExtra(EXTRA_NAME, entry.name)
                .putExtra(EXTRA_URL, entry.url)
        }
    }

    private lateinit var webView: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_webview)

        val name = intent.getStringExtra(EXTRA_NAME) ?: ""
        val url = intent.getStringExtra(EXTRA_URL) ?: ""
        findViewById<TextView>(R.id.text_title).text = name

        webView = findViewById(R.id.webview)
        WebViewHelper.applySettings(webView.settings)
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = WebChromeClient()
        webView.loadUrl(url)

        findViewById<Button>(R.id.btn_back).setOnClickListener {
            if (webView.canGoBack()) webView.goBack() else finish()
        }
        findViewById<Button>(R.id.btn_reload).setOnClickListener {
            webView.reload()
        }
        findViewById<Button>(R.id.btn_done).setOnClickListener {
            finish()
        }
    }

    override fun onBackPressed() {
        if (webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }
}
