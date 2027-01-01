package com.helstop.feature.explore

import com.helstop.core.location.LocationState

/**
 * A message about the player's location, or about a journey that did not start (`DESIGN.md` §7.1). It takes the
 * **Now row**, and the big button becomes the way out.
 */
enum class ExploreNotice(
    val title: String,
    val text: String,
    val actionLabel: String,
    val action: ExploreEvent,
    /** False when the notice only informs. */
    val needsPlayer: Boolean = true,
    /** Whether it answers a tap on **Start**. Only such a notice can be closed. */
    val answersStart: Boolean = false,
) {
    LOCATION_NOT_ALLOWED(
        title = "See the stops around you",
        text = "This is central Helsinki. With your location, the map starts where you are.",
        actionLabel = "Allow location",
        action = ExploreEvent.AllowLocation,
    ),
    LOCATION_OFF(
        title = "Location is off",
        text = "Turn it on to see stops around you and to start a journey.",
        actionLabel = "Turn on location",
        action = ExploreEvent.TurnOnLocation,
    ),
    PRECISE_LOCATION_NEEDED(
        title = "Precise location needed",
        text = "Without it we can't tell which tram or bus you're on.",
        actionLabel = "Allow precise location",
        action = ExploreEvent.StartJourney,
        answersStart = true,
    ),
    START_FAILED(
        title = "The journey couldn't start",
        text = "Something went wrong on our side. Please try again.",
        actionLabel = "Try again",
        action = ExploreEvent.StartJourney,
        answersStart = true,
    ),
    PHONE_FULL(
        title = "Your phone is full",
        text = "HelStop saves your journey as you ride. Free up some space, then try again.",
        actionLabel = "Try again",
        action = ExploreEvent.StartJourney,
        answersStart = true,
    ),
    OUTSIDE_HSL_AREA(
        title = "You're outside the HSL area",
        text = "Look around Helsinki for now. Journeys count once you're inside.",
        actionLabel = "Start journey",
        action = ExploreEvent.StartJourney,
        needsPlayer = false,
    ),
}

/** The one notice that matters most, or null. Without location, nothing else can work. */
internal fun noticeFor(
    locationState: LocationState,
    isCityPreview: Boolean,
    startNotice: ExploreNotice?,
): ExploreNotice? = when (locationState) {
    LocationState.PermissionRequired -> ExploreNotice.LOCATION_NOT_ALLOWED
    LocationState.ProviderDisabled -> ExploreNotice.LOCATION_OFF
    LocationState.Locating -> startNotice
    is LocationState.Fix -> startNotice ?: ExploreNotice.OUTSIDE_HSL_AREA.takeIf { isCityPreview }
}
