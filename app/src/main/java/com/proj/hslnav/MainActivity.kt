package com.proj.hslnav

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.navigation.HslNavAppRoot
import com.proj.hslnav.ongoing.OngoingJourneyResumer
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var ongoingJourney: OngoingJourneyResumer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                scrim = Color.TRANSPARENT,
                darkScrim = Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.light(
                scrim = Color.TRANSPARENT,
                darkScrim = Color.TRANSPARENT,
            ),
        )
        lifecycleScope.launch {
            // Returning from a permission dialog only resumes the activity.
            repeatOnLifecycle(Lifecycle.State.RESUMED) { ongoingJourney.keepRunning() }
        }
        window.isNavigationBarContrastEnforced = false
        setContent {
            HslNavTheme {
                HslNavAppRoot()
            }
        }
    }
}
