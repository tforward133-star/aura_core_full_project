package com.example.auracore.ui

import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.viewinterop.AndroidView
import com.example.auracore.AuraBrain

private class WebAppInterface(private val brain: AuraBrain) {
    @JavascriptInterface
    fun sendCommand(command: String): String = brain.think(command)
}

@Composable
fun WebViewScreen(brain: AuraBrain) {
    AndroidView(factory = { context ->
        WebView(context).apply {
            webViewClient = WebViewClient()
            settings.javaScriptEnabled = true
            addJavascriptInterface(WebAppInterface(brain), "Android")
            loadUrl("file:///android_asset/index.html")
        }
    })
}
