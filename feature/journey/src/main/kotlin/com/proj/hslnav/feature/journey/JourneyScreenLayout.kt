package com.proj.hslnav.feature.journey

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavHairlineDivider
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.designsystem.statusBarProtection
import com.proj.hslnav.core.model.TransitMode

/** Scrollable edge-to-edge content above an optional sticky footer. */
@Composable
internal fun JourneyScreenLayout(
    modifier: Modifier = Modifier,
    headerContainerColor: Color = HslNavTheme.colors.canvas,
    header: (@Composable ColumnScope.() -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = HslNavTheme.colors
    val scrollState = rememberScrollState()
    val topAndHorizontalInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    val horizontalInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
    val bottomAndHorizontalInsets = WindowInsets.safeDrawing.only(
        WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas),
    ) {
        if (header != null) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .statusBarProtection(colors.canvas, visible = { scrollState.value > 0 })
                    .verticalScroll(scrollState),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerContainerColor)
                        .windowInsetsPadding(topAndHorizontalInsets)
                        .padding(HslNavDimens.Space20),
                    content = header,
                )
                if (headerContainerColor != colors.canvas) {
                    HorizontalDivider(
                        thickness = HslNavDimens.BorderStrong,
                        color = colors.borderStrong,
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(horizontalInsets)
                        .padding(HslNavDimens.Space20),
                    verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space16),
                    content = content,
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .statusBarProtection(colors.canvas)
                    .verticalScroll(scrollState)
                    .windowInsetsPadding(topAndHorizontalInsets)
                    .padding(HslNavDimens.Space20),
                verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space16),
                content = content,
            )
        }
        if (footer != null) {
            HslNavHairlineDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(bottomAndHorizontalInsets)
                    .padding(horizontal = HslNavDimens.Space20, vertical = HslNavDimens.Space12),
                verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
                content = footer,
            )
        }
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
