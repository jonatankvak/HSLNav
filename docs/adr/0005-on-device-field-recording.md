---
status: superseded by ADR-0006
---

# On-device field recording for debugging real trips

> The recorder was removed in `JON-49`. [ADR-0006](0006-diagnostics-with-consent.md) replaces it with diagnostics that are sent only with the player's consent and contain no locations. When the app starts, it deletes recordings that older versions left on the phone. The text below describes how it worked.

During developer field testing of live ride matching (`JON-56`, `JON-57`, `JON-58`), HSLNav writes a continuous on-device JSONL recording of location readings, nearby HSL vehicle positions, trip lookups, feed status, API fallbacks, ride-matcher runs, screen/lifecycle transitions, user problem marks, and crashes (`JON-66`).

## Exception to coordinate-logging policy (`JON-49`)

The diagnostics that HSLNav sends (`JON-49`, [ADR 0006](0006-diagnostics-with-consent.md)) contain no coordinates. This ADR records a temporary, scoped exception for developer field testing under strict safeguards:

1. **Strictly on-device**: Recordings are stored only in the app's private external files directory (`Android/data/<package>/files/field-recordings/`), so they can be pulled over USB via `adb` from both debug and release builds without root. They are never uploaded, transmitted, or shared by the app.
2. **Excluded from backups**: `android:allowBackup="false"`, `backup_rules.xml`, and `data_extraction_rules.xml` exclude all file, shared-preference, and external domains from cloud backup and device-to-device transfer.
3. **No API keys**: Diagnostic messages and errors are sanitized before writing; Digitransit API keys and auth tokens are never recorded.
4. **Transparent and controllable in Profile**: The **Profile** screen clearly states that field recording is on by default, lets the user turn it off at any time (writing nothing while off), and provides a **Delete recordings** action behind a confirmation dialog. If the saved choice cannot be read, recording stays off.
5. **Bounded storage**: Total recording size is capped at 20 GiB. Oldest finished recordings are deleted first; the active session file is never deleted. If recording stops due to storage failure, the app displays a notice on Explore and Profile.

## Sunset / default-off requirement

Recording is **on by default** only during the current single-developer field-testing phase. Because release APKs are published publicly, **the default must be flipped to off before inviting other players** to install release builds.
