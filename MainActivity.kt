package com.example.auracore

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.auracore.ui.AuraApp

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val brain = AuraBrain()

        setContent {
            AuraApp(brain)
        }
    }
}
