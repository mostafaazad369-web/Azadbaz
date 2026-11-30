package com.looti.player

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import com.looti.player.ui.LootiApp
import com.looti.player.data.OnlineFeedSyncWorker
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

private val LootiColors = darkColorScheme(
    primary = Color(0xFFB56CFF),
    onPrimary = Color(0xFF210D32),
    secondary = Color(0xFFD9A5FF),
    onSecondary = Color(0xFF2A123B),
    tertiary = Color(0xFFFFC078),
    background = Color(0xFF09060F),
    onBackground = Color(0xFFF8F3FF),
    surface = Color(0xFF171020),
    onSurface = Color(0xFFF8F3FF),
    surfaceVariant = Color(0xFF281A35),
    onSurfaceVariant = Color(0xFFC8BDD8),
    outline = Color(0xFF554366)
)

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val feedSync = PeriodicWorkRequestBuilder<OnlineFeedSyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        WorkManager.getInstance(applicationContext).enqueueUniquePeriodicWork(
            "looti-online-feed-sync",
            ExistingPeriodicWorkPolicy.KEEP,
            feedSync
        )
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = android.graphics.Color.rgb(9, 6, 15)
        window.navigationBarColor = android.graphics.Color.rgb(23, 16, 32)
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = false

        setContent {
            MaterialTheme(colorScheme = LootiColors) {
                LootiApp()
            }
        }
    }
}
