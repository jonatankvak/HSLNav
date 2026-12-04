package com.proj.hslnav

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.proj.hslnav.core.designsystem.HslNavBottomBar
import com.proj.hslnav.core.designsystem.HslNavBottomTab
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.feature.explore.ExploreRoute
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HslNavTheme {
                HslNavAppRoot()
            }
        }
    }
}

@Composable
private fun HslNavAppRoot(modifier: Modifier = Modifier) {
    var selectedTab by remember { mutableStateOf(HslNavBottomTab.Explore) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showComingSoon: (String) -> Unit = { message ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short,
            )
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            ExploreRoute(
                onStartJourney = {
                    showComingSoon("Journey recording is coming in the next milestone.")
                },
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(
                        top = HslNavDimens.Space16,
                        start = HslNavDimens.Space16,
                        end = HslNavDimens.Space16,
                    ),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = HslNavTheme.colors.inkPrimary,
                    contentColor = HslNavTheme.colors.surface,
                )
            }
        }

        HslNavBottomBar(
            selectedTab = selectedTab,
            onSelectTab = { tab ->
                selectedTab = tab
                when (tab) {
                    HslNavBottomTab.Explore -> Unit
                    HslNavBottomTab.Journeys ->
                        showComingSoon("Journeys screen is coming next.")
                    HslNavBottomTab.Profile ->
                        showComingSoon("Profile screen is coming next.")
                }
            },
        )
    }
}
