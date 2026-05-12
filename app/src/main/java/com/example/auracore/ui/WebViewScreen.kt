package com.example.auracore.ui

import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.JavascriptInterface
import androidx.compose.runtime.Composable
import androidx.compose.ui.viewinterop.AndroidView

class WebAppInterface {
    @JavascriptInterface
    fun sendCommand(command: String) {
        println("Command: $command")
    }
}

@Composable
fun WebViewScreen() {
    AndroidView(factory = { context ->
        WebView(context).apply {
            webViewClient = WebViewClient()
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            addJavascriptInterface(WebAppInterface(), "Android")
            loadUrl("file:///android_asset/index.html")
        }
    })
}
