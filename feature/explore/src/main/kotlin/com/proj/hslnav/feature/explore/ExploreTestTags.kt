package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.model.TransitMode

object ExploreTestTags {
    const val Root = "explore_root"
    const val MapContainer = "explore_map_container"
    const val TerritoryPill = "explore_territory_pill"
    const val LevelPill = "explore_level_pill"
    const val ModeFilterRow = "explore_mode_filter_row"
    const val CityPreviewBanner = "explore_city_preview_banner"
    const val OfflineFallbackBanner = "explore_offline_fallback_banner"
    const val NearbyStatusCard = "explore_nearby_status_card"
    const val LoadingStatus = "explore_loading_status"
    const val EmptyStatus = "explore_empty_status"
    const val FilteredEmptyStatus = "explore_filtered_empty_status"
    const val ErrorStatus = "explore_error_status"
    const val RetryButton = "explore_retry_button"
    const val ClearFilterButton = "explore_clear_filter_button"
    const val RecenterButton = "explore_recenter_button"
    const val SelectedStopCard = "explore_selected_stop_card"
    const val NearbySheet = "explore_nearby_sheet"
    const val NearbySheetToggle = "explore_nearby_sheet_toggle"
    const val ProgressChallengeCard = "explore_progress_challenge_card"
    const val StartJourneyButton = "explore_start_journey_button"
    const val OngoingJourneyCard = "explore_ongoing_journey_card"
    const val FinishJourneyButton = "explore_finish_journey_button"
    const val VehicleQuestionBanner = "explore_vehicle_question_banner"
    const val VehicleQuestionNotSureButton = "explore_vehicle_question_not_sure"
    const val OngoingEndedSummaryCard = "explore_ongoing_ended_summary_card"
    const val DismissEndedJourneyButton = "explore_dismiss_ended_journey_button"
    const val PreciseLocationPromptBanner = "explore_precise_location_prompt_banner"
    const val StartJourneyErrorBanner = "explore_start_journey_error_banner"
    const val MarkProblemButton = "explore_mark_problem_button"
    const val FieldRecordingStoppedBanner = "explore_field_recording_stopped_banner"

    fun modeChip(mode: TransitMode?): String = "explore_mode_chip_${mode?.name ?: "ALL"}"

    fun nearbyStopRow(stopId: String): String = "explore_nearby_row_$stopId"
}
