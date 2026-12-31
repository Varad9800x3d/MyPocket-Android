// The Android app: one window that shows My Pocket's screens, and the phone
// features they need (choosing a picture, the camera, saving a backup).
package com.github.varad9800x3d.mypocket

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import com.github.varad9800x3d.mypocket.price.PriceService
import com.github.varad9800x3d.mypocket.price.Web
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread

private const val PICK_FILE = 1
private const val SAVE_BACKUP = 2
private const val ASK_CAMERA = 3

/** The little server the screens talk to: one for as long as the app is running. */
private object Pocket {
    private var server: Server? = null

    @Synchronized
    fun server(context: Context): Server = server ?: run {
        val app = context.applicationContext
        val store = Store(app.filesDir)
        thread {
            try {
                store.cleanPictures()
            } catch (e: Exception) {
                // Tidying up can wait for next time.
            }
        }
        val routes = Routes(store, PriceService(Web())) { name -> app.assets.open(name).use { it.readBytes() } }
        Server(handler = routes::handle).also { server = it }
    }
}

class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var root: FrameLayout
    private var chosenFile: ValueCallback<Array<Uri>>? = null
    private var cameraRequest: PermissionRequest? = null

    /** A backup waiting for the user to say where it goes. */
    private val backup get() = File(cacheDir, "backup.json")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val server = Pocket.server(this)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false // the camera view
        web.settings.allowFileAccess = false
        web.addJavascriptInterface(Bridge(), "Android")
        web.webViewClient = OwnPagesOnly(server.origin)
        web.webChromeClient = Phone(server.origin)

        root = FrameLayout(this)
        root.addView(web)
        root.setOnApplyWindowInsetsListener { view, insets -> keepClear(view, insets) }
        setContentView(root)
        web.loadUrl(server.url)
    }

    /** Keeps the screens out from under the status bar, the navigation bar and the keyboard. */
    @Suppress("DEPRECATION")
    private fun keepClear(view: View, insets: WindowInsets): WindowInsets {
        var left = insets.systemWindowInsetLeft
        var top = insets.systemWindowInsetTop
        var right = insets.systemWindowInsetRight
        var bottom = insets.systemWindowInsetBottom
        if (Build.VERSION.SDK_INT >= 28) {
            val notch = cutout(insets)
            left = maxOf(left, notch.left)
            top = maxOf(top, notch.top)
            right = maxOf(right, notch.right)
            bottom = maxOf(bottom, notch.bottom)
        }
        view.setPadding(left, top, right, bottom)
        return insets.consumeSystemWindowInsets()
    }

    /** Links to shops open in the phone's browser; only My Pocket is shown here. */
    private inner class OwnPagesOnly(private val origin: String) : WebViewClient() {
        @Deprecated("Still what every Android version calls")
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
            if (url.startsWith("$origin/")) return false
            if (url.startsWith("https://") || url.startsWith("http://")) {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (e: ActivityNotFoundException) {
                    say("No browser to open this link")
                }
            }
            return true
        }
    }

    private inner class Phone(private val origin: String) : WebChromeClient() {
        override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
            chosenFile?.onReceiveValue(null)
            chosenFile = callback
            val pictures = params.acceptTypes.any { it.startsWith("image/") }
            val pick = Intent(Intent.ACTION_GET_CONTENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(if (pictures) "image/*" else "*/*")
            return try {
                startActivityForResult(pick, PICK_FILE)
                true
            } catch (e: ActivityNotFoundException) {
                chosenFile = null
                false
            }
        }

        override fun onPermissionRequest(request: PermissionRequest) {
            val camera = PermissionRequest.RESOURCE_VIDEO_CAPTURE
            if (request.origin.toString().trimEnd('/') != origin || camera !in request.resources) {
                request.deny()
            } else if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                request.grant(arrayOf(camera))
            } else {
                cameraRequest?.deny()
                cameraRequest = request
                requestPermissions(arrayOf(Manifest.permission.CAMERA), ASK_CAMERA)
            }
        }

        override fun onPermissionRequestCanceled(request: PermissionRequest) {
            if (cameraRequest == request) cameraRequest = null
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        if (requestCode != ASK_CAMERA) return
        val request = cameraRequest ?: return
        cameraRequest = null
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            request.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
        } else {
            request.deny()
        }
    }

    /** What the screens can ask of the app. Android calls these off the main thread. */
    inner class Bridge {
        /** A web view cannot download, so the user picks where a backup goes. */
        @JavascriptInterface
        fun saveFile(name: String, text: String) {
            try {
                backup.writeText(text)
            } catch (e: IOException) {
                runOnUiThread { say("The backup could not be prepared") }
                return
            }
            runOnUiThread {
                val create = Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE, name)
                try {
                    startActivityForResult(create, SAVE_BACKUP)
                } catch (e: ActivityNotFoundException) {
                    say("No app here can save files")
                }
            }
        }

        /** Colours the status and navigation bars like the chosen theme. */
        @JavascriptInterface
        fun barColour(colour: String) {
            val parsed = try {
                Color.parseColor(colour)
            } catch (e: IllegalArgumentException) {
                return
            }
            runOnUiThread { paintBars(parsed) }
        }
    }

    @Suppress("DEPRECATION")
    private fun paintBars(colour: Int) {
        root.setBackgroundColor(colour) // shows behind the bars on Android 15 and newer
        window.statusBarColor = colour
        window.navigationBarColor = colour
        // Dark icons on a light colour, light icons on a dark one.
        val light = (Color.red(colour) * 299 + Color.green(colour) * 587 + Color.blue(colour) * 114) / 1000 > 140
        val icons = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or 0x10 // 0x10: light navigation bar
        val flags = window.decorView.systemUiVisibility
        window.decorView.systemUiVisibility = if (light) flags or icons else flags and icons.inv()
    }

    @Deprecated("The replacement needs extra libraries")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == PICK_FILE) {
            chosenFile?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data))
            chosenFile = null
        } else if (requestCode == SAVE_BACKUP) {
            writeBackup(if (resultCode == RESULT_OK) data?.data else null)
        }
    }

    private fun writeBackup(target: Uri?) {
        if (target != null) {
            try {
                val out = contentResolver.openOutputStream(target, "wt") ?: throw IOException("could not open")
                out.use { backup.inputStream().use { saved -> saved.copyTo(it) } }
                say("Backup saved")
            } catch (e: Exception) { // file providers fail in many ways
                say("The backup could not be saved")
            }
        }
        backup.delete()
    }

    private fun say(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    /** Back closes what is open in the page before it leaves the app. */
    @Deprecated("Still what Android calls for apps without extra libraries")
    override fun onBackPressed() {
        web.evaluateJavascript("typeof goBack === 'function' && goBack()") { handled ->
            if (handled != "true") moveTaskToBack(true)
        }
    }

    override fun onDestroy() {
        root.removeView(web)
        web.destroy()
        super.onDestroy()
    }
}
