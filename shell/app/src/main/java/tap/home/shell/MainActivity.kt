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
import android.webkit.ValueCallback
import android.webkit.WebChromeClient.FileChooserParams
import android.webkit.WebView
import android.webkit.WebViewClient
import android.content.Intent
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
    private var fileCallback: ValueCallback<Array<Uri>>? = null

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
            // A file the person picked comes back as content://. That is not broad storage access.
            allowContentAccess = true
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

        val photos = if (wantsPhotos()) Photos(this) else null
        if (photos != null && !photos.granted()) {
            requestPhotoPermission()
        }
        web.addJavascriptInterface(StoreBridge(store, photos, this), "Tap")
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView?,
                callback: ValueCallback<Array<Uri>>?,
                params: FileChooserParams?
            ): Boolean {
                // Any page with a file input gets the system picker. No per-app setup.
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                val intent = try {
                    params?.createIntent()
                } catch (_: Exception) {
                    null
                } ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                return try {
                    @Suppress("DEPRECATION")
                    startActivityForResult(intent, FILE_REQUEST)
                    true
                } catch (_: Exception) {
                    fileCallback = null
                    false
                }
            }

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
                if (request.url.scheme == "content") {
                    return null
                }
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

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != FILE_REQUEST) return
        val callback = fileCallback
        fileCallback = null
        callback?.onReceiveValue(FileChooserParams.parseResult(resultCode, data))
    }

    /** photos.txt in the page folder means this app is allowed to read pictures. */
    private fun wantsPhotos(): Boolean {
        return try {
            assets.open("photos.txt").close()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun requestPhotoPermission() {
        val names = if (Build.VERSION.SDK_INT >= 34) {
            arrayOf(
                android.Manifest.permission.READ_MEDIA_IMAGES,
                android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
        } else if (Build.VERSION.SDK_INT >= 33) {
            arrayOf(android.Manifest.permission.READ_MEDIA_IMAGES)
        } else {
            arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        requestPermissions(names, PHOTO_REQUEST)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PHOTO_REQUEST && this::web.isInitialized) {
            web.reload()
        }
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
        const val PHOTO_REQUEST = 7
        const val FILE_REQUEST = 8
    }
}
