package et.digihealth.app

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.JsResult
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import kotlinx.coroutines.launch
import org.json.JSONObject

/** What the page tells the surrounding screen. */
class WebEvents(
    val onUrl: (String) -> Unit = {},
    val onTitle: (String) -> Unit = {},
    val onProgress: (Int) -> Unit = {},
    val onError: (Boolean) -> Unit = {},
    val onFinished: (String) -> Unit = {},
)

/** Lets the screen around the WebView drive it (back, reload, print, run a small script). */
class WebController(val base: String) {
    var webView: WebView? = null
    /** Text for the ambulance form's address box, filled in once that page has loaded. */
    var pendingAddress: String? = null
    /** Bumped to rebuild the WebView after its renderer process died. */
    var generation by mutableIntStateOf(0)

    fun absolute(pathOrUrl: String): String = if (pathOrUrl.startsWith("/")) base + pathOrUrl else pathOrUrl

    fun load(pathOrUrl: String) {
        webView?.loadUrl(absolute(pathOrUrl))
    }

    fun reload() {
        webView?.reload()
    }

    fun canGoBack(): Boolean = webView?.canGoBack() == true

    fun goBack() {
        webView?.goBack()
    }

    fun eval(js: String, done: (String?) -> Unit = {}) {
        webView?.evaluateJavascript(js) { done(it) }
    }

    fun print() {
        val v = webView ?: return
        val pm = v.context.getSystemService(PrintManager::class.java) ?: return
        val name = v.context.getString(R.string.print_job)
        pm.print(name, v.createPrintDocumentAdapter(name), PrintAttributes.Builder().build())
    }

    /** Remove everything the page left on the phone (used on sign-out). */
    fun wipe() {
        webView?.apply {
            stopLoading()
            clearCache(true)
            clearHistory()
            clearFormData()
        }
        WebStorage.getInstance().deleteAllData()
    }
}

/** The only thing web pages can call. The website's print buttons use it because a WebView ignores window.print(). */
class WebBridge(private val controller: WebController) {
    @JavascriptInterface
    fun print() {
        controller.webView?.post { controller.print() }
    }
}

private const val PRINT_JS =
    "(function(){if(window.__dhPrint)return;window.__dhPrint=1;window.print=function(){if(window.DigiHealthBridge)DigiHealthBridge.print();};})();"

fun fillFieldScript(selector: String, text: String, onlyIfEmpty: Boolean): String =
    "(function(t){var e=document.querySelector(${JSONObject.quote(selector)});" +
        "if(!e)return 'no';" + (if (onlyIfEmpty) "if(e.value)return 'full';" else "") +
        "e.value=t;e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}));return 'ok';})(${JSONObject.quote(text)})"

/** Fills the box the person is in, or else the page's code / specimen box, with a scanned value. */
fun scanScript(text: String): String =
    "(function(t){var a=document.activeElement;" +
        "var ok=a&&a.tagName==='INPUT'&&['text','search','number',''].indexOf(a.type||'')>=0;" +
        "var e=ok?a:document.querySelector('input[name=code],input[name=specimen_id]');" +
        "if(!e)return 'no';e.value=t;e.dispatchEvent(new Event('input',{bubbles:true}));e.focus();return 'ok';})(${JSONObject.quote(text)})"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun NativeWebView(
    controller: WebController,
    startPath: String,
    events: WebEvents,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val ev by rememberUpdatedState(events)
    val scope = rememberCoroutineScope()
    val chooser = remember { FileChooser(ctx) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        chooser.onResult(res.resultCode, res.data)
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    controller.webView?.onPause()
                    CookieManager.getInstance().flush()
                }
                Lifecycle.Event.ON_RESUME -> controller.webView?.onResume()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    key(controller.generation) {
        AndroidView(
            modifier = modifier,
            factory = { context ->
                val web = WebView(context)
                CookieManager.getInstance().apply {
                    setAcceptCookie(true)
                    setAcceptThirdPartyCookies(web, false)
                }
                web.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(false)
                    setGeolocationEnabled(false)
                    builtInZoomControls = true
                    displayZoomControls = false
                    // The website hides its own menus when it sees these two words (network/context_processors.py).
                    userAgentString = userAgentString + " " + Http.userAgent
                }
                WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
                web.addJavascriptInterface(WebBridge(controller), "DigiHealthBridge")

                val refresh = SwipeRefreshLayout(context)
                refresh.addView(web, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                refresh.setOnRefreshListener { web.reload() }
                // Pulling down refreshes only when the page itself is scrolled to the top.
                refresh.setOnChildScrollUpCallback { _, _ -> web.scrollY > 0 }

                web.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val uri = request.url
                        if (sameOrigin(uri, controller.base)) return false
                        ctx.openOutside(uri)
                        return true
                    }

                    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                        ev.onError(false)
                        ev.onUrl(url)
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        refresh.isRefreshing = false
                        view.evaluateJavascript(PRINT_JS, null)
                        val address = controller.pendingAddress
                        if (address != null && pathOf(url).startsWith("/emergency")) {
                            controller.pendingAddress = null
                            view.evaluateJavascript(fillFieldScript("input[name=address]", address, true), null)
                        }
                        ev.onUrl(url)
                        ev.onFinished(url)
                    }

                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                        if (request.isForMainFrame) {
                            refresh.isRefreshing = false
                            ev.onError(true)
                        }
                    }

                    // Never continue past a certificate problem: this app carries patient data.
                    override fun onReceivedSslError(view: WebView, handler: android.webkit.SslErrorHandler, error: android.net.http.SslError) {
                        handler.cancel()
                        ev.onError(true)
                    }

                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                        controller.webView = null
                        controller.generation += 1
                        return true
                    }
                }

                web.webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView, newProgress: Int) = ev.onProgress(newProgress)

                    override fun onReceivedTitle(view: WebView, title: String?) = ev.onTitle(title.orEmpty())

                    override fun onShowFileChooser(
                        webView: WebView,
                        filePathCallback: ValueCallback<Array<Uri>>,
                        fileChooserParams: WebChromeClient.FileChooserParams,
                    ): Boolean {
                        val intent = chooser.start(filePathCallback, fileChooserParams)
                        if (intent == null) {
                            chooser.cancel()
                            return true
                        }
                        try {
                            launcher.launch(intent)
                        } catch (e: ActivityNotFoundException) {
                            chooser.cancel()
                        }
                        return true
                    }

                    override fun onJsAlert(view: WebView, url: String, message: String, result: JsResult): Boolean {
                        val activity = view.context.findActivity() ?: return false
                        AlertDialog.Builder(activity)
                            .setMessage(message)
                            .setPositiveButton(android.R.string.ok) { _, _ -> result.confirm() }
                            .setOnCancelListener { result.cancel() }
                            .show()
                        return true
                    }

                    override fun onJsConfirm(view: WebView, url: String, message: String, result: JsResult): Boolean {
                        val activity = view.context.findActivity() ?: return false
                        AlertDialog.Builder(activity)
                            .setMessage(message)
                            .setPositiveButton(android.R.string.ok) { _, _ -> result.confirm() }
                            .setNegativeButton(android.R.string.cancel) { _, _ -> result.cancel() }
                            .setOnCancelListener { result.cancel() }
                            .show()
                        return true
                    }
                }

                web.setDownloadListener { url, userAgent, disposition, mime, _ ->
                    scope.launch { Downloader.fetchAndOpen(ctx, url, userAgent, disposition, mime) }
                }

                controller.webView = web
                web.loadUrl(controller.absolute(startPath))
                refresh
            },
            onRelease = { layout ->
                (layout.getChildAt(0) as? WebView)?.let { web ->
                    if (controller.webView === web) controller.webView = null
                    web.stopLoading()
                    web.destroy()
                }
            },
        )
    }
}

/** Opens a link that leaves the website in the right app (browser, dialler, mail ...). Dangerous schemes are ignored. */
fun android.content.Context.openOutside(uri: Uri) {
    val scheme = uri.scheme?.lowercase()
    if (scheme !in setOf("http", "https", "tel", "mailto", "sms", "geo")) return
    try {
        startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, R.string.cannot_open_link, Toast.LENGTH_SHORT).show()
    }
}
