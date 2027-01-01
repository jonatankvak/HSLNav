package com.helstop.feature.profile.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.helstop.core.data.privacy.DataController
import com.helstop.core.data.privacy.DiagnosticsConsent
import com.helstop.core.data.privacy.DiagnosticsConsentRepository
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
     * @property unsavedAnswer the last answer, when it could not be saved.
     */
    data class Shown(
        val controller: DataController,
        val isOn: Boolean,
        val needsAnswer: Boolean,
        val installId: String? = null,
        val unsavedAnswer: Boolean? = null,
    ) : DiagnosticsUiState
}

@HiltViewModel
class DiagnosticsViewModel @Inject constructor(
    private val consents: DiagnosticsConsentRepository,
) : ViewModel() {
    private val turnOnFailed = MutableStateFlow(false)

    val uiState: StateFlow<DiagnosticsUiState> = combine(consents.consent, turnOnFailed) { consent, turnOnFailed ->
        val unsaved = when {
            consent is DiagnosticsConsent.Declined && !consent.isSaved -> false
            turnOnFailed -> true
            else -> null
        }
        when (consent) {
            DiagnosticsConsent.Unavailable -> DiagnosticsUiState.Hidden
            DiagnosticsConsent.NotAsked -> shown(isOn = false, needsAnswer = true, null, unsaved)
            is DiagnosticsConsent.Declined -> shown(isOn = false, needsAnswer = false, consent.installId, unsaved)
            is DiagnosticsConsent.Granted -> shown(isOn = true, needsAnswer = false, consent.installId, unsaved)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DiagnosticsUiState.Loading)

    /** Only for the question itself. Everywhere else, reports can only be turned off. */
    fun onAnswer(isGranted: Boolean) {
        viewModelScope.launch {
            turnOnFailed.value = consents.setGranted(isGranted).isFailure && isGranted
        }
    }

    fun onTurnOff() = onAnswer(isGranted = false)

    /** Saves the last answer again. Does nothing unless the player gave one that could not be saved. */
    fun onRetryAnswer() {
        (uiState.value as? DiagnosticsUiState.Shown)?.unsavedAnswer?.let(::onAnswer)
    }

    internal fun switchActions(onAsk: () -> Unit) = DiagnosticsSwitchActions(
        onAsk = onAsk,
        onTurnOff = ::onTurnOff,
        onRetryAnswer = ::onRetryAnswer,
    )

    private fun shown(isOn: Boolean, needsAnswer: Boolean, installId: String?, unsaved: Boolean?) =
        DiagnosticsUiState.Shown(consents.controller, isOn, needsAnswer, installId, unsaved)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
