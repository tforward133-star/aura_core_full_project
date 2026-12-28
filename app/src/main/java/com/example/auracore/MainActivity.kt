package com.example.auracore

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.auracore.ui.WebViewScreen

class MainActivity : ComponentActivity() {

    private lateinit var nativeBridge: AuraNativeBridge

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val brain = AuraBrain()
        nativeBridge = AuraNativeBridge(this)
        brain.seed(nativeBridge.loadMemoryList())

        setContent {
            WebViewScreen(brain, nativeBridge)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        nativeBridge.onRequestPermissionsResult(requestCode, grantResults)
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        nativeBridge.onActivityResult(requestCode, resultCode, data)
    }

    override fun onDestroy() {
        nativeBridge.release()
        super.onDestroy()
    }
}
