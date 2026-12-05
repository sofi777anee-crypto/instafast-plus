package rocks.instafast.plus

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.text.InputType
import android.view.View
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar
    private lateinit var title: TextView
    private lateinit var pinStore: SecurePinStore
    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null
    private var shouldLockOnResume = false
    private var pinDialog: AlertDialog? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        webView = findViewById(R.id.webview)
        progress = findViewById(R.id.progress)
        title = findViewById(R.id.title)
        pinStore = SecurePinStore(this)

        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(webView, true)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            userAgentString = userAgentString + " InstaFastPlusAndroid/0.1"
            cacheMode = WebSettings.LOAD_DEFAULT
            allowFileAccess = false
            allowContentAccess = true
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = false
            override fun onPageFinished(view: WebView, url: String) {
                title.text = view.title?.takeIf { it.isNotBlank() } ?: "InstaFast Plus"
                cookies.flush()
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress.visibility = if (newProgress < 100) View.VISIBLE else View.GONE
                progress.progress = newProgress
            }

            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                pendingFileCallback?.onReceiveValue(null)
                pendingFileCallback = filePathCallback
                val intent = fileChooserParams.createIntent().apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = fileChooserParams.acceptTypes.firstOrNull { it.isNotBlank() } ?: "*/*"
                }
                return runCatching { startActivityForResult(intent, FILE_PICKER_REQUEST) }
                    .onFailure {
                        pendingFileCallback?.onReceiveValue(null)
                        pendingFileCallback = null
                    }.isSuccess
            }
        }
        webView.setDownloadListener(DownloadListener { url, userAgent, _, mimeType, _ ->
            val request = DownloadManager.Request(Uri.parse(url))
                .setMimeType(mimeType)
                .addRequestHeader("User-Agent", userAgent)
                .setDescription("InstaFast Plus download")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    Uri.parse(url).lastPathSegment ?: "instagram_media"
                )
            (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
            Toast.makeText(this, "بدأ التنزيل", Toast.LENGTH_SHORT).show()
        })

        findViewById<Button>(R.id.back).setOnClickListener { if (webView.canGoBack()) webView.goBack() }
        findViewById<Button>(R.id.forward).setOnClickListener { if (webView.canGoForward()) webView.goForward() }
        findViewById<Button>(R.id.reload).setOnClickListener { webView.reload() }
        findViewById<Button>(R.id.lock).setOnClickListener { showLockSettings() }

        if (savedInstanceState == null) webView.loadUrl(INSTAGRAM_HOME)
        else webView.restoreState(savedInstanceState)
        if (pinStore.isEnabled()) webView.post { showPinPrompt() }
    }

    private fun showLockSettings() {
        if (pinStore.isEnabled()) {
            AlertDialog.Builder(this)
                .setTitle("قفل التطبيق")
                .setMessage("القفل مفعل. هل تريد تعطيله؟")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("تعطيل") { _, _ ->
                    requestPin("أدخل الرمز الحالي") { pin ->
                        if (pinStore.matches(pin)) {
                            pinStore.clearPin()
                            Toast.makeText(this, "تم تعطيل القفل", Toast.LENGTH_SHORT).show()
                        } else showError("الرمز غير صحيح")
                    }
                }.show()
        } else {
            requestPin("أنشئ رمز قفل من 4 إلى 8 أرقام") { pin ->
                if (pin.length in 4..8 && pin.all(Char::isDigit)) {
                    pinStore.setPin(pin)
                    Toast.makeText(this, "تم تفعيل قفل التطبيق", Toast.LENGTH_SHORT).show()
                } else showError("استخدم أرقامًا من 4 إلى 8 خانات")
            }
        }
    }

    private fun requestPin(message: String, onSubmit: (String) -> Unit) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "PIN"
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 0, 48, 0)
            addView(input)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("InstaFast Plus")
            .setMessage(message)
            .setView(box)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("متابعة", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val pin = input.text.toString()
                if (pin.isNotEmpty()) { dialog.dismiss(); onSubmit(pin) }
                else input.error = "أدخل الرمز"
            }
        }
        dialog.show()
    }

    private fun showPinPrompt() {
        if (!pinStore.isEnabled() || isFinishing || pinDialog?.isShowing == true) return
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "PIN"
        }
        pinDialog = AlertDialog.Builder(this)
            .setTitle("التطبيق مقفل")
            .setMessage("أدخل رمز القفل للمتابعة")
            .setView(input)
            .setCancelable(false)
            .setPositiveButton("فتح", null)
            .create()
        pinDialog!!.setOnShowListener {
            pinDialog!!.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (pinStore.matches(input.text.toString())) {
                    pinDialog!!.dismiss()
                    webView.visibility = View.VISIBLE
                } else input.error = "الرمز غير صحيح"
            }
        }
        webView.visibility = View.INVISIBLE
        pinDialog!!.show()
    }

    private fun showError(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    override fun onPause() {
        super.onPause()
        shouldLockOnResume = pinStore.isEnabled() && !isChangingConfigurations
    }

    override fun onResume() {
        super.onResume()
        if (shouldLockOnResume) { shouldLockOnResume = false; showPinPrompt() }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == FILE_PICKER_REQUEST) {
            val result = if (resultCode == RESULT_OK) data?.data?.let { arrayOf(it) } else null
            pendingFileCallback?.onReceiveValue(result)
            pendingFileCallback = null
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onBackPressed() {
        if (webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }

    companion object {
        private const val INSTAGRAM_HOME = "https://www.instagram.com/"
        private const val FILE_PICKER_REQUEST = 4107
    }
}
