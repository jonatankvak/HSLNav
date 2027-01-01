package com.helstop.feature.journey

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.helstop.core.designsystem.HelStopBadgeSize
import com.helstop.core.designsystem.HelStopRouteBadge
import com.helstop.core.designsystem.HelStopTextBadge

/** The [rides] of one **Journey** in the space of a large badge (`DESIGN.md` §7.5). */
@Composable
internal fun JourneyBadge(rides: List<JourneyRideLabel>, modifier: Modifier = Modifier) {
    val description = rides.joinToString(transform = JourneyRideLabel::name)
    Box(
        // No row names its rides in text.
        modifier = modifier
            .size(BadgeSide)
            .semantics { if (description.isNotEmpty()) contentDescription = description },
    ) {
        val first = rides.firstOrNull()
        if (rides.size <= 1 || rides.all { it.mode == null }) {
            HelStopRouteBadge(mode = first?.mode, routeName = first?.routeName)
            return@Box
        }
        HelStopRouteBadge(mode = first?.mode, routeName = first?.routeName, size = HelStopBadgeSize.Small)
        val secondModifier = Modifier.align(Alignment.BottomEnd)
        if (rides.size == 2) {
            HelStopRouteBadge(
                mode = rides[1].mode,
                routeName = rides[1].routeName,
                size = HelStopBadgeSize.Small,
                modifier = secondModifier,
            )
        } else {
            HelStopTextBadge(text = "+${rides.size - 1}", size = HelStopBadgeSize.Small, modifier = secondModifier)
        }
    }
}

private val BadgeSide = 44.dp
