package com.helstop.feature.explore

import com.helstop.core.model.TransitMode

object ExploreTestTags {
    const val Root = "explore_root"
    const val MapContainer = "explore_map_container"
    const val TerritoryPill = "explore_territory_pill"
    const val LevelPill = "explore_level_pill"
    const val ModeFilterRow = "explore_mode_filter_row"
    const val LoadingStatus = "explore_loading_status"
    const val RetryButton = "explore_retry_button"
    const val ClearFilterButton = "explore_clear_filter_button"
    const val RecenterButton = "explore_recenter_button"
    const val Panel = "explore_panel"
    const val GoalRow = "explore_goal_row"
    const val SelectedStopRow = "explore_selected_stop_row"
    const val NoticeRow = "explore_notice_row"
    const val StopsLine = "explore_stops_line"
    const val StopsProblem = "explore_stops_problem"
    const val StopList = "explore_stop_list"
    const val CloseListButton = "explore_close_list_button"
    const val MainButton = "explore_main_button"
    const val RewardPanel = "explore_reward_panel"
    const val RewardHeaderXp = "explore_reward_header_xp"
    const val RewardRowsList = "explore_reward_rows_list"
    const val RewardDoneButton = "explore_reward_done_button"
    const val RewardRetryButton = "explore_reward_retry_button"

    fun modeChip(mode: TransitMode?): String = "explore_mode_chip_${mode?.name ?: "ALL"}"

    fun nearbyStopRow(stopId: String): String = "explore_nearby_row_$stopId"
}
