package com.proj.hslnav.feature.explore

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreUiStateTest {
    @Test
    fun allChallengesAreCompleted_onlyWhenSomeAreDoneAndNoneIsSuggested() {
        val challenge = checkNotNull(NewPlayerProgression.activeSuggestedChallenge)
        val oneDone = NewPlayerProgression.copy(completedChallenges = listOf(challenge))

        assertFalse(ExploreUiState().hasCompletedAllChallenges)
        assertFalse(ExploreUiState(progression = oneDone).hasCompletedAllChallenges)
        assertTrue(
            ExploreUiState(progression = oneDone.copy(activeSuggestedChallenge = null)).hasCompletedAllChallenges,
        )
    }
}
