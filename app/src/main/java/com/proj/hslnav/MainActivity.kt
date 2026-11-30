package com.proj.hslnav

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.proj.hslnav.core.designsystem.HslNavBottomTab
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.feature.explore.ExploreRoute
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HslNavTheme {
                var selectedTab by remember { mutableStateOf(HslNavBottomTab.Explore) }
                ExploreRoute(
                    onStartJourney = {
                        // Navigation target will be wired when the Journey screen is implemented.
                    },
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it },
                )
            }
        }
    }
}
