package com.helstop.core.designsystem

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Sizes of the square badges in `DESIGN.md` §7.1, §7.2, and §7.5. */
enum class HelStopBadgeSize(
    internal val side: Dp,
    internal val radius: Dp,
    internal val textSize: Dp,
    internal val iconSize: Dp,
) {
    /** Two of these fit in the place of a [Large] badge. */
    Small(side = 26.dp, radius = 7.dp, textSize = 11.dp, iconSize = 13.dp),
    Medium(side = 32.dp, radius = 9.dp, textSize = 14.dp, iconSize = 16.dp),
    Large(side = 44.dp, radius = 12.dp, textSize = 17.dp, iconSize = 22.dp),

    /** Leads a row of a panel. */
    Panel(side = HelStopDimens.PanelBadgeSize, radius = 12.dp, textSize = 18.dp, iconSize = 22.dp),

    /** As big as [Medium], with larger text for the Journey Strip, which is read while riding. */
    MediumGlance(side = 32.dp, radius = 9.dp, textSize = 16.dp, iconSize = 18.dp),

    /** As big as [Large], with larger text for the Journey Strip, which is read while riding. */
    LargeGlance(side = 44.dp, radius = 12.dp, textSize = 22.dp, iconSize = 24.dp),
}
