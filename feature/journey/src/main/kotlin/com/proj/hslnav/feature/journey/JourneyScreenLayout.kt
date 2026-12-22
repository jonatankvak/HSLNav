package com.proj.hslnav.feature.journey

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.TransitMode

/** Scrollable content above a footer that always stays on screen. */
@Composable
internal fun JourneyScreenLayout(
    modifier: Modifier = Modifier,
    footer: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HslNavTheme.colors.canvas)
            .safeDrawingPadding(),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(HslNavDimens.Space20),
            verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space16),
            content = content,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HslNavDimens.Space20, vertical = HslNavDimens.Space12),
            verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
            content = footer,
        )
    }
}

@Composable
internal fun JourneyScreenHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space4)) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = HslNavTheme.colors.inkPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = HslNavTheme.colors.inkSecondary,
        )
    }
}

@Composable
internal fun TransitModePill(
    mode: TransitMode,
    modifier: Modifier = Modifier,
) {
    val modeColors = HslNavTheme.colors.modeColors(mode.toModeTone())
    Box(
        modifier = modifier
            .background(modeColors.fill, CircleShape)
            .border(HslNavDimens.BorderStrong, HslNavTheme.colors.borderStrong, CircleShape)
            .padding(horizontal = HslNavDimens.Space8, vertical = HslNavDimens.Space4),
    ) {
        Text(
            text = mode.displayLabel(),
            style = MaterialTheme.typography.labelMedium,
            color = modeColors.onFill,
        )
    }
}
