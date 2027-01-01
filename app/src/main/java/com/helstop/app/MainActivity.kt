package com.helstop.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.helstop.app.navigation.HelStopAppRoot
import com.helstop.app.navigation.OngoingJourneyHandoffViewModel
import com.helstop.app.ongoing.OngoingJourneyCoordinator
import com.helstop.app.strip.JourneyStripViewModel
import com.helstop.core.common.diagnostics.DiagnosticEvent
import com.helstop.core.common.diagnostics.Diagnostics
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.feature.profile.diagnostics.DiagnosticsQuestionGate
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var ongoingJourney: OngoingJourneyCoordinator

    @Inject lateinit var diagnostics: Diagnostics

    private val ongoingJourneyHandoff: OngoingJourneyHandoffViewModel by viewModels()

    private val journeyStrip: JourneyStripViewModel by viewModels()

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
            HelStopTheme {
                DiagnosticsQuestionGate {
                    HelStopAppRoot(
                        ongoingJourneyHandoff = ongoingJourneyHandoff,
                        journeyStrip = journeyStrip,
                    )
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
            ongoingJourneyHandoff.onResultRequested()
        }
    }

    companion object {
        const val EXTRA_OPEN_ONGOING_RESULT = "com.helstop.app.OPEN_ONGOING_RESULT"
    }
}
