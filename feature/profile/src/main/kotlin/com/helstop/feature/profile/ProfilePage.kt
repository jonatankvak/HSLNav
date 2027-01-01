package com.helstop.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopTheme

/** A full screen that a row in Profile opens. The title and **Back** stay while [content] scrolls. */
@Composable
internal fun ProfilePage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = HelStopTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = HelStopDimens.Space4, vertical = HelStopDimens.Space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PageIconButton(icon = HelStopIcons.Back, contentDescription = "Back", onClick = onBack)
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.inkPrimary,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                // After verticalScroll, so that the content scrolls behind the navigation bar.
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(start = HelStopDimens.Space20, end = HelStopDimens.Space20, bottom = HelStopDimens.Space20),
            content = content,
        )
    }
}

@Composable
internal fun PageIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Material's own size is smaller than a touch target.
    IconButton(onClick = onClick, modifier = modifier.size(HelStopDimens.MinTouchTarget)) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = HelStopTheme.colors.inkPrimary,
        )
    }
}
