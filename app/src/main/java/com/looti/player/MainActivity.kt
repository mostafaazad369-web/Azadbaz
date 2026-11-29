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
    primary = Color(0xFF43E6D0),
    onPrimary = Color(0xFF062521),
    secondary = Color(0xFFB39DFF),
    onSecondary = Color(0xFF211640),
    tertiary = Color(0xFFFFC078),
    background = Color(0xFF0B1020),
    onBackground = Color(0xFFF4F7FF),
    surface = Color(0xFF151F33),
    onSurface = Color(0xFFF4F7FF),
    surfaceVariant = Color(0xFF202D46),
    onSurfaceVariant = Color(0xFFB8C5DC),
    outline = Color(0xFF40516F)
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
        window.statusBarColor = android.graphics.Color.rgb(11, 16, 32)
        window.navigationBarColor = android.graphics.Color.rgb(15, 23, 42)
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = false

        setContent {
            MaterialTheme(colorScheme = LootiColors) {
                LootiApp()
            }
        }
    }
}
