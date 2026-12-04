package tap.home.shell

import android.annotation.SuppressLint
import android.app.Activity
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import androidx.webkit.WebViewAssetLoader
import java.io.ByteArrayInputStream

/**
 * One WebView, one page, one origin.
 *
 * The page is loaded from https://appassets.androidplatform.net and nowhere else.
 * A link, a remote image, or a remote script is refused here. The manifest also
 * has no INTERNET permission, so a miss in this class still cannot open the network.
 * The phone test is what proves both.
 */
class MainActivity : Activity() {

    private lateinit var web: WebView
    private lateinit var errorLine: TextView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val store = Store(filesDir, installedVersionCode())
        store.noteThisVersion()

        errorLine = TextView(this).apply {
            textSize = 16f
            setTextColor(0xFFB00020.toInt())
            setBackgroundColor(0xFFFFFFFF.toInt())
            setPadding(32, 32, 32, 32)
            visibility = View.GONE
        }
        web = WebView(this)
        // Match the dark page. The WebView is white until the HTML paints otherwise.
        web.setBackgroundColor(0xFF0F0E0C.toInt())
        val root = FrameLayout(this)
        root.addView(
            web,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        root.addView(
            errorLine,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )
        setContentView(root)

        val loader = WebViewAssetLoader.Builder()
            .setDomain(ORIGIN_HOST)
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        web.settings.apply {
            javaScriptEnabled = true
            // The page is written in CSS pixels with width=device-width.
            useWideViewPort = true
            // Default is already off. Set it so a later edit cannot miss it.
            domStorageEnabled = false
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            // Safe Browsing phones home. This app has no network.
            if (Build.VERSION.SDK_INT >= 26) {
                safeBrowsingEnabled = false
            }
        }
        WebView.setWebContentsDebuggingEnabled(false)

        web.addJavascriptInterface(StoreBridge(store), "Tap")
        web.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR &&
                    !message.message().contains("favicon", ignoreCase = true)
                ) {
                    showError(message.message())
                }
                return true
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                request.deny()
            }
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                // Subresources and some navigations land here. Anything off our
                // origin becomes an empty 404, including a remote image or script.
                if (!isOurOrigin(request.url)) {
                    return denied()
                }
                return loader.shouldInterceptRequest(request.url) ?: denied()
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                // true means "do not load this". Without that, a link opens in
                // another app, and that app may have network access.
                return !isOurOrigin(request.url)
            }
        }

        web.loadUrl("https://$ORIGIN_HOST/assets/page.html")
    }

    override fun onDestroy() {
        if (this::web.isInitialized) {
            web.destroy()
        }
        super.onDestroy()
    }

    private fun installedVersionCode(): Int {
        val info = packageManager.getPackageInfo(packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) {
            info.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            info.versionCode
        }
    }

    private fun isOurOrigin(url: Uri): Boolean {
        return url.scheme == "https" && url.host == ORIGIN_HOST
    }

    private fun denied(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            404,
            "Not found",
            emptyMap(),
            ByteArrayInputStream(ByteArray(0))
        )
    }

    private fun showError(message: String) {
        val line = message.replace("\n", " ").take(180)
        runOnUiThread {
            errorLine.text = line
            errorLine.visibility = View.VISIBLE
        }
    }

    companion object {
        const val ORIGIN_HOST = "appassets.androidplatform.net"
    }
}
