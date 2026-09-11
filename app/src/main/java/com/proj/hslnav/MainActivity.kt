package com.proj.hslnav

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.feature.explore.ExploreScreen
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HslNavTheme {
                ExploreScreen()
            }
        }
    }
}
