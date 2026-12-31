package dev.shoreninth.rine.core.webview

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.AttributeSet
import android.util.Log
import android.webkit.URLUtil
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * 应用内通用 WebView（原版 com.cxincx.base.webview.CommonWebView）。
 *
 * 统一开启 JS / DOM Storage / 缩放 等设置，并把页面加载状态回调给
 * [CommonWebView.WebViewListener]（原版是通过 w2.b 接口 + 强转实现的，这里改成显式接口）。
 */
open class CommonWebView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : WebView(context, attrs, defStyleAttr) {

    /** 页面状态回调，对应原版 w2.b + g 的实际契约（a(int) / b()）。 */
    interface WebViewListener {
        /** 主框架加载失败，errorCode 为 WebView 错误码（-6 无网络等）或业务码（-12 页面无效）。 */
        fun onPageError(errorCode: Int) {}

        /** 页面跳转 / 加载完成，可在这里刷新标题与"关闭"按钮。 */
        fun onHistoryChanged() {}
    }

    var webViewListener: WebViewListener? = null

    init {
        initSettings()
    }

    private fun initSettings() {
        scrollBarStyle = SCROLLBARS_INSIDE_OVERLAY
        try {
            val settings = settings
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            settings.allowFileAccess = true
            settings.allowFileAccessFromFileURLs = true
            settings.allowUniversalAccessFromFileURLs = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            settings.setGeolocationEnabled(false)
            settings.textZoom = 100
            settings.mediaPlaybackRequiresUserGesture = false
        } catch (e: Exception) {
            e.printStackTrace()
        }
        setWebViewClient(CommonWebViewClient())
    }


    override fun onPause() {
        super.onPause()
        Log.d(TAG, "onPause")
    }

    override fun onResume() {
        super.onResume()
        Log.d(TAG, "onResume")
    }

    override fun setWebViewClient(client: WebViewClient) {
        require(client is CommonWebViewClient) {
            "client must instanceof CommonWebViewClient"
        }
        client.webView = this
        @Suppress("DEPRECATION")
        super.setWebViewClient(client)
    }

    private companion object {
        const val TAG = "CommonWebView"
    }
}

/**
 * [CommonWebView] 的默认 WebViewClient（原版 w2.a）。
 *
 * 只处理主框架错误上报（[CommonWebView.WebViewListener.onPageError]）、
 * 历史变化（[CommonWebView.WebViewListener.onHistoryChanged]），
 * 以及把站外链接交给系统浏览器。
 */
open class CommonWebViewClient : WebViewClient() {

    var webView: CommonWebView? = null

    /** 主框架是否已经报错过（原版 w2.a.a）。 */
    var hasPageError: Boolean = false

    private val listener: CommonWebView.WebViewListener?
        get() = webView?.webViewListener

    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
        Log.d(TAG, "doUpdateVisitedHistory:$url")
        listener?.onHistoryChanged()
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        Log.d(TAG, "onPageStarted:$url")
        if (URLUtil.isNetworkUrl(url) || URLUtil.isAssetUrl(url) ||
            URLUtil.isFileUrl(url) || URLUtil.isContentUrl(url)
        ) {
            hasPageError = false
        }
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        Log.d(TAG, "onPageFinished:$url")
        listener?.onHistoryChanged()
    }

    @Suppress("DEPRECATION")
    override fun onReceivedError(view: WebView?, errorCode: Int, description: String?, failingUrl: String?) {
        Log.d(TAG, "onReceivedError 6.0-")
        super.onReceivedError(view, errorCode, description, failingUrl)
    }

    override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
        Log.d(TAG, "onReceivedError 6.0+")
        if (request != null && request.isForMainFrame) {
            val errorCode = error?.errorCode ?: -1
            val url = request.url?.toString() ?: webView?.url
            Log.w(TAG, "onReceivedError[code:$errorCode]:$url")
            hasPageError = true
            listener?.onPageError(errorCode)
        }
        super.onReceivedError(view, request, error)
    }

    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        val url = request?.url?.toString()
        if (url != null) {
            Log.d(TAG, "shouldOverrideUrlLoading $url")
            if (url.endsWith("@cxincx.com") || (URLUtil.isNetworkUrl(url) && !url.contains("cxincx.com"))) {
                openInBrowser(view?.context, url)
                return true
            }
        }
        return super.shouldOverrideUrlLoading(view, request)
    }

    private fun openInBrowser(context: Context?, url: String) {
        if (context == null) return
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private companion object {
        const val TAG = "CommonWebViewClient"
    }
}