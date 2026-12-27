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
import com.proj.hslnav.core.data.recording.FieldRecorder
import com.proj.hslnav.core.data.recording.FieldRecordingEvent
import com.proj.hslnav.core.data.recording.FieldRecordingRunner
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.navigation.HslNavAppRoot
import com.proj.hslnav.ongoing.OngoingJourneyResumer
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var ongoingJourney: OngoingJourneyResumer

    @Inject lateinit var fieldRecorder: FieldRecorder

    @Inject lateinit var fieldRecordingRunner: FieldRecordingRunner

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
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { fieldRecordingRunner.runWhileAppOpen() }
        }
        window.isNavigationBarContrastEnforced = false
        setContent {
            val openOngoingRequest by openOngoingResultRequests.collectAsStateWithLifecycle()
            HslNavTheme {
                HslNavAppRoot(
                    openOngoingResultRequest = openOngoingRequest,
                    onScreenChange = { screen ->
                        fieldRecorder.record(
                            FieldRecordingEvent.Lifecycle(
                                ts = System.currentTimeMillis(),
                                state = "screen",
                                screen = screen,
                            ),
                            flushImmediately = true,
                        )
                    },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        ongoingJourney.onForegroundStarted()
        fieldRecorder.record(
            FieldRecordingEvent.Lifecycle(ts = System.currentTimeMillis(), state = "foreground"),
            flushImmediately = true,
        )
    }

    override fun onStop() {
        ongoingJourney.onForegroundStopped(isChangingConfigurations = isChangingConfigurations)
        if (!isChangingConfigurations) {
            fieldRecorder.record(
                FieldRecordingEvent.Lifecycle(ts = System.currentTimeMillis(), state = "background"),
                flushImmediately = true,
            )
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
