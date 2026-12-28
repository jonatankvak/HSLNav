# Crash and problem reports: what is sent, and why

This is the record of processing for HSLNav's diagnostics (GDPR Article 30) and the working guide for keeping it lawful. The decisions behind it are in [ADR 0006](../adr/0006-diagnostics-with-consent.md). The text the player reads is in `DiagnosticsNotice.kt`; the two must say the same.

It is written by developers from the sources listed in ADR 0006. It is not legal advice.

## Record of processing

| | |
|---|---|
| Controller | The name and email address in `PRIVACY_CONTROLLER_NAME` and `PRIVACY_CONTACT_EMAIL`, shown in the app |
| Purpose | Finding and fixing crashes, errors, and journeys that the app handles wrongly. Nothing else |
| Legal basis | Consent: GDPR Article 6(1)(a), and section 205 of the Finnish Act on Electronic Communications Services for reading data from the phone |
| People | Players who agreed |
| Data | The events below, crash reports, phone model, Android version, app version, random IDs |
| Not collected | Name, email address, location, stops, routes, vehicles, free text |
| Processor | PostHog Inc. (San Francisco), EU Cloud, stored in Frankfurt. Sub-processors: <https://posthog.com/subprocessors> |
| Transfers outside the EU | Possible for support and by sub-processors, under the EU Standard Contractual Clauses in PostHog's data processing agreement |
| Kept for | App and journey events: 14 days. Crashes and proof of consent: 1 year, deleted monthly, so up to 14 months. Backups: about two more weeks |
| Security | HTTPS, access to the PostHog project only for the developer, IP addresses discarded by the project, reports waiting on the phone in private storage that is not backed up |

## What is sent

`DiagnosticEventsAreDocumentedTest` fails when this list and the code differ.

### App and journey events

| Event | Attributes | The question it answers |
|---|---|---|
| `app_started` | `last_exit_reason` | Did Android or a crash close the app? |
| `app_visibility` | `is_visible` | Was the app open, or did it have to work in the background? |
| `journey_started` | `journey_id` | Which events belong to one journey? The ID is random |
| `journey_finished` | `journey_id`, `is_automatic` | Did the journey end by itself, and too early? |
| `location_quality` | `journey_id`, `status`, `accuracy` | Did the phone know where it was? `accuracy` is `good`, `usable` or `too_inaccurate`, never a place |
| `rides_matched` | `journey_id`, `phase`, `rides`, `modes`, `undecided_count`, `rejected`, `location_count`, `vehicle_position_count`, `duration_ms` | Why was a ride recognized, or not? Sent only when the outcome changes |
| `journey_connection` | `journey_id`, `is_offline` | Did the ride fall into a time without internet? |
| `questions_asked` | `journey_id`, `count` | Does the app ask too often? |
| `question_answered` | `journey_id`, `is_sure` | Could the player tell? The answer itself is not sent |
| `journey_ended` | `journey_id`, `ride_count`, `stop_count`, `rejected` | What did the player get for the journey? |
| `vehicle_feed` | `is_connected`, `cause` | Was HSL's live feed down? |
| `trip_lookup_failed` | `outcome`, `cause` | Could a vehicle's stops not be loaded? |
| `transit_data_problem` | `api`, `outcome`, `cause` | Did the player see saved or bundled stops instead of current ones? |
| `problem_marked` | `journey_id`, `phase` | Where in the journey did the player see something wrong? |

`cause` is only the kind of failure, such as `http_500` or `transport_timeout`. The number in `transport_mqtt_32000` is a reason code of the MQTT library. Messages can repeat what was requested.

PostHog's SDK adds to each event: the time, the installation ID, a session ID, whether the app is open, app version, Android version, and the SDK's name and version.

### Crashes and errors

The exception's class, cleaned message and stack trace, and the phone model, Android version and app version. `PostHogRedaction.kt` removes web addresses, HSL IDs and coordinates from messages, and every property that is not on its list, so an SDK update cannot start sending more.

### Proof of consent

`diagnostics_consent_given` with `consent_notice_version` and `consent_given_at` (GDPR Article 7(1)).

## Rules for changes

1. A new event or attribute needs a question it answers in the table above. If nobody would act on the answer, do not send it.
2. If the data is not covered by the notice, change the notice and this document, and raise `DIAGNOSTICS_NOTICE_VERSION`. Everyone is asked again, and nothing is sent until they answer.
3. Another purpose, such as usage statistics, needs its own question. A player must be able to agree to one and refuse the other.
4. Location, stops, routes, and vehicles together show where someone lives and works. Sending them needs its own purpose, notice, consent, and a risk assessment (GDPR Article 35), also when the app logic moves to a backend. This is a question of consent, not a ban.
5. Saying no must never make the app worse, and the buttons stay equal in size and style.
6. When updating the PostHog SDK, read its changelog for new automatic collection.

## Before the first public release with diagnostics

- [ ] The controller accepted PostHog's data processing agreement at <https://app.posthog.com/legal> (GDPR Article 28). Keep a copy.
- [ ] `POSTHOG_PROJECT_TOKEN`, `PRIVACY_CONTROLLER_NAME` and `PRIVACY_CONTACT_EMAIL` are set as GitHub secrets. Without all three, the app sends nothing and does not ask.
- [ ] The mailbox is read. Requests must be answered within one month (GDPR Article 12(3)).
- [ ] In the PostHog project: IP addresses are discarded, session replay is off, exception capture is on.
- [ ] If the app is published on Google Play, its Data safety form and a privacy policy page match this document.

## When a player asks

**For a copy, or to delete.** Ask for the ID in Profile. Do not ask for proof of identity: the ID is the only link to the data, and more would collect more. In the PostHog project:

1. *Copy*: export the crashes and the proof of consent with a query for `distinct_id`, and the app and journey events by searching the logs for `posthogDistinctId`.
2. *Delete*: first ask the player to turn reports off in Profile, because the app would keep sending with the same ID. PostHog deletes events only together with a person, and the app never creates persons (`PersonProfiles.NEVER`). Send one event for the ID with a `$set` property through the capture API, wait until the person appears, and delete that person with the option to delete its events. PostHog removes events in the background, so check afterwards that the query finds nothing. If it still finds events, ask PostHog's support to delete them.
3. App and journey events are logs, which disappear by themselves after 14 days. Tell the player so.

Try step 2 once with a test ID before the first public release.

**Without an ID** (the app was removed). The reports cannot be linked to the person (GDPR Article 11). Say so, and say when they are deleted.

**After a leak.** Assess it at once. If it puts people at risk, tell the Finnish Data Protection Ombudsman within 72 hours (GDPR Article 33).
