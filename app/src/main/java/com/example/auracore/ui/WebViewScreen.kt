package com.example.auracore.ui

import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.viewinterop.AndroidView
import com.example.auracore.AuraBrain
import com.example.auracore.AuraNativeBridge

private class WebAppInterface(
    private val brain: AuraBrain,
    private val nativeBridge: AuraNativeBridge
) {
    @JavascriptInterface
    fun sendCommand(command: String): String {
        val reply = brain.think(command)
        nativeBridge.saveMemoryList(brain.history())
        return reply
    }

    @JavascriptInterface
    fun reloadMemory(): Boolean {
        brain.seed(nativeBridge.loadMemoryList())
        return true
    }
}

@Composable
fun WebViewScreen(brain: AuraBrain, nativeBridge: AuraNativeBridge) {
    AndroidView(
        factory = { context ->
            WebView(context).apply {
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val uri: Uri = request?.url ?: return true
                        val localAsset = uri.scheme == "file" &&
                            uri.path?.startsWith("/android_asset/") == true
                        return !localAsset
                    }
                }

                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                @Suppress("DEPRECATION")
                settings.allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                settings.allowUniversalAccessFromFileURLs = false
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportZoom(false)
                settings.builtInZoomControls = false

                addJavascriptInterface(WebAppInterface(brain, nativeBridge), "Android")
                addJavascriptInterface(nativeBridge, "AuraNative")
                nativeBridge.attachWebView(this)
                loadUrl("file:///android_asset/index.html")
            }
        },
        onRelease = { view ->
            view.removeJavascriptInterface("Android")
            view.removeJavascriptInterface("AuraNative")
            view.destroy()
        }
    )
}
