package com.looti.player

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.looti.player.ui.LootiApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFFF6B35),
                    secondary = Color(0xFFFFB36B),
                    background = Color(0xFF101114),
                    surface = Color(0xFF1A1C20)
                )
            ) {
                LootiApp()
            }
        }
    }
}