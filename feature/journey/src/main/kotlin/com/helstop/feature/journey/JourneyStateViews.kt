package com.helstop.feature.journey

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopIconBadge
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopPrimaryButton
import com.helstop.core.designsystem.HelStopTheme

/** What a screen says instead of its content, with the way on. It scrolls when large text needs the room. */
@Composable
internal fun JourneyMessage(
    title: String,
    text: String,
    actionText: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    badges: @Composable RowScope.() -> Unit,
) {
    val colors = HelStopTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(HelStopDimens.Space20),
        verticalArrangement = Arrangement.aligned(AboveCenter),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8), content = badges)
        Spacer(modifier = Modifier.height(HelStopDimens.Space20))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = colors.inkPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = MessageMaxWidth),
        )
        Spacer(modifier = Modifier.height(HelStopDimens.Space16))
        HelStopPrimaryButton(text = actionText, onClick = onAction, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
internal fun JourneyLoadError(title: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    JourneyMessage(
        title = title,
        text = "If it keeps happening, restart the app.",
        actionText = "Try again",
        onAction = onRetry,
        modifier = modifier,
    ) {
        HelStopIconBadge(icon = HelStopIcons.Alert)
    }
}

private val AboveCenter = BiasAlignment.Vertical(-0.2f)
private val MessageMaxWidth = 300.dp
