package com.example.auracore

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

    override fun onDestroy() {
        nativeBridge.release()
        super.onDestroy()
    }
}
