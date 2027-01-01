---
status: accepted
---

# Send diagnostics to PostHog, only with the player's consent

After a real trip, it has to be possible to see how the app behaved without connecting the phone (`JON-49`). HelStop sends crash reports and a small list of app and journey events to PostHog's EU cloud. It asks once, when the app is first opened, and sends nothing before the player agrees. The developer is asked like everyone else.

[`docs/privacy/diagnostics.md`](../privacy/diagnostics.md) lists what is sent and what to do when that changes.

## Why consent, when no name is sent

- Reports carry a random ID for each installation. Data that can single out one person's phone is personal data, even when nobody knows the name (GDPR Recitals 26 and 30).
- Section 205 of the Finnish Act on Electronic Communications Services requires consent for storing or reading data on a phone unless the service needs it. It applies to anonymous data too, and "legitimate interest" is no way around it. The app works without diagnostics, so they are not needed for it.

## Decisions

- **One purpose: finding and fixing problems.** Usage statistics are left out. EU guidance requires a separate choice for each purpose.
- **The question comes before the app opens.** It names the controller, the purpose, the data, and the right to change one's mind. The full notice is one tap away. Both buttons look the same, nothing is switched on beforehand, and the app is the same after either answer.
- **The SDK does not start before consent.** It would store files and contact its server at once. Events from before the answer are thrown away.
- **Turning it off is one tap in Profile.** It stops the SDK and deletes reports that still wait on the phone, before the SDK can send them.
- **Consent is asked again after a year or when the notice covers something new.** A "no" is never asked again unless the player opens Profile.
- **The app decides what is sent, not the SDK.** Automatic collection is off. Events are a closed list in code, and properties that are not listed are removed.
- **No location, stops, routes, or vehicles.** Finding bugs in ride matching has not needed them so far: the reason a ride was rejected is sent instead. This is not a permanent rule. Location may be processed on a server later, with its own purpose and consent.
- **No configuration, no question.** A build without the project token, the controller's name, and a contact address sends nothing.
- **16 or older.** Finland's limit for a child's own consent is 13, but it is up to 16 in other EU countries (GDPR Article 8).

## Considered options

- **Sentry or Firebase Crashlytics**: Both report crashes well. PostHog's free plan also covers logs, which journeys need, and has room for usage statistics later. Its data can be searched by an AI agent, which is how problems are investigated here.
- **Asking for forgiveness: on by default with a switch**: Not valid consent, because silence and pre-ticked choices do not count.
- **Only the field recorder on the phone (formerly ADR 0005)**: It had every detail, but needed a cable, and it stored exact locations on every phone without asking. It was removed when these diagnostics were added.
- **Our own server**: Full control, but it has to be run, secured, and paid for.

## Consequences

- Reports from players who decline never arrive, so a missing report does not mean that nothing went wrong.
- Release builds are shrunk. Stack traces have to be decoded with the `mapping.txt` that the release workflow keeps for 90 days.
- The controller must accept PostHog's data processing agreement and answer requests from players.

## Sources

- [GDPR](https://gdpr-info.eu): Articles 4, 6, 7, 8, 13, 28 and 30
- [EDPB Guidelines 05/2020 on consent](https://www.edpb.europa.eu/system/files/documents/files/file1/edpb_guidelines_202005_consent_en.pdf): purpose by purpose, first layer of information, equal choices, withdrawal, asking again. Example 14 is about crash reports
- [EDPB Guidelines 2/2023 on Article 5(3) of the ePrivacy Directive](https://www.edpb.europa.eu/system/files/2024-10/edpb_guidelines_202302_technical_scope_art_53_eprivacydirective_v2_en_0.pdf): SDKs in apps are covered
- [Traficom's guide to section 205](https://www.kyberturvallisuuskeskus.fi/sites/default/files/media/file/Guidance_on_the_use_of_web_cookies_for_the_service_providers.pdf): applies to mobile apps, and to anonymous data
- [PostHog: data processing agreement](https://posthog.com/dpa) and [sub-processors](https://posthog.com/subprocessors)
