package com.proj.hslnav.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.proj.hslnav.R
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.promptTitle
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavSecondaryButton
import com.proj.hslnav.core.designsystem.HslNavTheme

/** What the **Ongoing Journey** needs the player to see on Explore. */
sealed interface OngoingJourneyPrompt {
    /** @property isBeforeReveal true when the journey is finished and waits for the answer. */
    data class Question(val title: String, val isBeforeReveal: Boolean) : OngoingJourneyPrompt

    /** The journey ended without a **Verified Ride**. */
    data object NothingVerified : OngoingJourneyPrompt
}

/** Null when nothing waits for the player. An accepted journey opens its Reward Reveal by itself. */
internal fun OngoingJourney.promptOrNull(): OngoingJourneyPrompt? = when (phase) {
    is OngoingJourneyPhase.Tracking, is OngoingJourneyPhase.Settling -> activeQuestion?.let { question ->
        OngoingJourneyPrompt.Question(
            title = question.promptTitle(),
            isBeforeReveal = phase is OngoingJourneyPhase.Asking,
        )
    }
    is OngoingJourneyPhase.Ended.NothingVerified -> OngoingJourneyPrompt.NothingVerified
    is OngoingJourneyPhase.Ended.Accepted -> null
}

private const val MAX_FONT_SCALE_BESIDE_ACTION = 1.3f

/** Sits on top of the bottom bar, which handles the bottom inset. */
@Composable
internal fun OngoingJourneyPromptBar(
    prompt: OngoingJourneyPrompt,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    val isStacked = LocalDensity.current.fontScale > MAX_FONT_SCALE_BESIDE_ACTION
    val label: String
    val title: String
    val action: String
    when (prompt) {
        is OngoingJourneyPrompt.Question -> {
            label = stringResource(
                if (prompt.isBeforeReveal) R.string.prompt_before_reveal else R.string.prompt_quick_check,
            )
            title = prompt.title
            action = stringResource(R.string.prompt_answer)
        }
        OngoingJourneyPrompt.NothingVerified -> {
            label = stringResource(R.string.prompt_journey_ended)
            title = stringResource(R.string.prompt_nothing_verified)
            action = stringResource(R.string.prompt_see_why)
        }
    }

    val contentModifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
        .padding(horizontal = HslNavDimens.Space16, vertical = HslNavDimens.Space12)

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.rewardSoft,
        contentColor = colors.inkPrimary,
    ) {
        Column {
            HorizontalDivider(thickness = HslNavDimens.BorderStrong, color = colors.borderStrong)
            if (isStacked) {
                Column(
                    modifier = contentModifier,
                    verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
                ) {
                    PromptCopy(label = label, title = title)
                    HslNavSecondaryButton(
                        text = action,
                        onClick = onOpen,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Row(
                    modifier = contentModifier,
                    horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space12),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PromptCopy(label = label, title = title, modifier = Modifier.weight(1f))
                    HslNavSecondaryButton(text = action, onClick = onOpen)
                }
            }
        }
    }
}

@Composable
private fun PromptCopy(
    label: String,
    title: String,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    Column(
        modifier = modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = colors.rewardOnSoft)
        Text(text = title, style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
    }
}
