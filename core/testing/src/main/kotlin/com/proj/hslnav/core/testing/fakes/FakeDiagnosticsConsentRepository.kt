package com.proj.hslnav.core.testing.fakes

import com.proj.hslnav.core.data.privacy.DataController
import com.proj.hslnav.core.data.privacy.DiagnosticsConsent
import com.proj.hslnav.core.data.privacy.DiagnosticsConsentRepository
import kotlinx.coroutines.flow.MutableStateFlow

class FakeDiagnosticsConsentRepository(
    initial: DiagnosticsConsent = DiagnosticsConsent.NotAsked,
    override val controller: DataController = DataController("Test Controller", "privacy@example.com"),
) : DiagnosticsConsentRepository {
    override val consent = MutableStateFlow(initial)

    var saveResult: Result<Unit> = Result.success(Unit)

    override suspend fun setGranted(isGranted: Boolean): Result<Unit> {
        val declined = DiagnosticsConsent.Declined(SAMPLE_CONSENT.installId)
        if (saveResult.isSuccess) {
            consent.value = if (isGranted) SAMPLE_CONSENT else declined
        } else if (!isGranted && consent.value is DiagnosticsConsent.Granted) {
            consent.value = declined.copy(isSaved = false)
        }
        return saveResult
    }

    companion object {
        val SAMPLE_CONSENT = DiagnosticsConsent.Granted(
            installId = "7b0c3f7e-6c0e-4a4e-9c61-6f0f3f5b2d11",
            noticeVersion = 1,
            grantedAtEpochMillis = 1_000L,
        )
    }
}
