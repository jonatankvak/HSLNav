package com.proj.hslnav

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.feature.profile.diagnostics.DiagnosticsQuestionGate
import com.proj.hslnav.navigation.HslNavAppRoot
import com.proj.hslnav.ongoing.OngoingJourneyCoordinator
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var ongoingJourney: OngoingJourneyCoordinator

    @Inject lateinit var diagnostics: Diagnostics

    private val openOngoingResultRequests = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            consumeOpenOngoingResultExtra(intent)
        }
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
            val openOngoingRequest by openOngoingResultRequests.collectAsStateWithLifecycle()
            HslNavTheme {
                DiagnosticsQuestionGate {
                    HslNavAppRoot(openOngoingResultRequest = openOngoingRequest)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        ongoingJourney.onForegroundStarted()
        diagnostics.log(DiagnosticEvent.AppVisibility(isVisible = true))
    }

    override fun onStop() {
        ongoingJourney.onForegroundStopped(isChangingConfigurations = isChangingConfigurations)
        if (!isChangingConfigurations) {
            diagnostics.log(DiagnosticEvent.AppVisibility(isVisible = false))
        }
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeOpenOngoingResultExtra(intent)
    }

    private fun consumeOpenOngoingResultExtra(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_ONGOING_RESULT, false) == true) {
            intent.removeExtra(EXTRA_OPEN_ONGOING_RESULT)
            openOngoingResultRequests.update { it + 1 }
        }
    }

    companion object {
        const val EXTRA_OPEN_ONGOING_RESULT = "com.proj.hslnav.OPEN_ONGOING_RESULT"
    }
}
