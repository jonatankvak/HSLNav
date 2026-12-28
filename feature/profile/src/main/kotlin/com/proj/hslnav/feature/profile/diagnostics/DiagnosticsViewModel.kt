package com.proj.hslnav.feature.profile.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.data.privacy.DataController
import com.proj.hslnav.core.data.privacy.DiagnosticsConsent
import com.proj.hslnav.core.data.privacy.DiagnosticsConsentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DiagnosticsUiState {
    data object Loading : DiagnosticsUiState

    /** This build cannot send diagnostics, so there is nothing to ask or to switch. */
    data object Hidden : DiagnosticsUiState

    /**
     * @property needsAnswer true until the player answered once.
     * @property installId the random ID the player needs to have their data deleted, if there is any.
     */
    data class Shown(
        val controller: DataController,
        val isOn: Boolean,
        val needsAnswer: Boolean,
        val installId: String? = null,
        val saveFailed: Boolean = false,
    ) : DiagnosticsUiState
}

@HiltViewModel
class DiagnosticsViewModel @Inject constructor(
    private val consents: DiagnosticsConsentRepository,
) : ViewModel() {
    private val saveFailed = MutableStateFlow(false)

    val uiState: StateFlow<DiagnosticsUiState> = combine(consents.consent, saveFailed) { consent, saveFailed ->
        when (consent) {
            DiagnosticsConsent.Unavailable -> DiagnosticsUiState.Hidden
            DiagnosticsConsent.NotAsked -> shown(isOn = false, needsAnswer = true, null, saveFailed)
            is DiagnosticsConsent.Declined -> shown(isOn = false, needsAnswer = false, consent.installId, saveFailed)
            is DiagnosticsConsent.Granted -> shown(isOn = true, needsAnswer = false, consent.installId, saveFailed)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DiagnosticsUiState.Loading)

    fun onAnswer(isGranted: Boolean) {
        viewModelScope.launch {
            saveFailed.value = consents.setGranted(isGranted).isFailure
        }
    }

    private fun shown(isOn: Boolean, needsAnswer: Boolean, installId: String?, saveFailed: Boolean) =
        DiagnosticsUiState.Shown(consents.controller, isOn, needsAnswer, installId, saveFailed)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
