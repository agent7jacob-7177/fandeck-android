package com.code7.fandeck

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.code7.fandeck.ui.navigation.FanDeckNavHost
import com.code7.fandeck.ui.theme.FanDeckTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FanDeckTheme {
                FanDeckNavHost()
            }
        }
    }
}
