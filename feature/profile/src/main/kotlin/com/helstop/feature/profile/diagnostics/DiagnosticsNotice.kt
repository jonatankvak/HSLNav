package com.helstop.feature.profile.diagnostics

import com.helstop.core.data.privacy.DataController

/**
 * What the player reads before agreeing. When it starts to cover anything new, raise
 * `DIAGNOSTICS_NOTICE_VERSION` and update `docs/privacy/diagnostics.md`.
 */
internal class DiagnosticsNotice(controller: DataController) {
    /**
     * Shown with the question itself: for what purpose, which data, who asks, and that it is a free
     * choice. None of them may be left out.
     */
    val summary: List<Section> = listOf(
        Section(
            "What they are for",
            "Finding and fixing problems in HelStop. Nothing else.",
        ),
        Section(
            "What is sent",
            "Crashes, when you open and close the app, how it behaves during a journey, and connection problems. " +
                "With them: the time, your phone model, Android and app version, and a random ID for this " +
                "installation.",
        ),
        Section(
            "What is never sent",
            "Your name, your location, or the stops and routes you travel.",
        ),
        Section(
            "Who gets them",
            "${controller.name} is responsible for them. PostHog, a service for app developers, stores them in the EU.",
        ),
        Section(
            "Your choice",
            "HelStop works the same either way, and you can change your mind at any time in Profile. Please say yes " +
                "only if you are 16 or older.",
        ),
    )

    /** Everything that GDPR Article 13 asks for. */
    val sections: List<Section> = listOf(
        Section(
            "Who is responsible",
            "${controller.name} decides how this data is used. Contact: ${controller.email}.",
        ),
        Section(
            "What it is for",
            "Finding and fixing crashes, errors, and journeys that HelStop handles wrongly. It is not used for " +
                "advertising, for measuring how much you use the app, or for any decision about you.",
        ),
        Section(
            "What is sent",
            "• Crashes and errors: what failed and where in the app's code.\n" +
                "• App events: when the app starts, opens, or goes to the background, and why it last closed.\n" +
                "• Journey events: when a journey starts and ends, how many rides and stops it had, the kind of " +
                "vehicle (such as tram or metro), why travel did not count, how accurate your phone's location " +
                "was, and whether you were offline.\n" +
                "• Connection problems with the services HelStop uses.\n" +
                "• When you answer a question about a ride, and whether you were sure, but not " +
                "your answer.\n" +
                "• Your phone model, Android version, app version, and random IDs for this installation, " +
                "each use of the app, and each journey. They link your reports to each other, but not to your name.",
        ),
        Section(
            "What is never sent",
            "Your name, email address, contacts, location, or the stops, routes, and vehicles of your journeys. " +
                "Those stay on your phone. Error messages are cleaned of web addresses and coordinates before they " +
                "are sent.",
        ),
        Section(
            "Legal basis",
            "Your consent (GDPR Article 6(1)(a) and section 205 of the Finnish Act on Electronic Communications " +
                "Services). You do not have to agree, and nothing in the app changes if you do not. The app asks " +
                "again after a year, or earlier if it would cover anything new.",
        ),
        Section(
            "Who receives it",
            "PostHog Inc. processes the data for ${controller.name} and stores it in Germany. PostHog is a company " +
                "in the United States and uses other companies, listed at posthog.com/subprocessors. If data has to " +
                "be handled outside the EU, the European Commission's Standard Contractual Clauses protect it. " +
                "PostHog sees your IP address when your phone connects, but it is not stored with the reports.",
        ),
        Section(
            "How long it is kept",
            "App and journey events: 14 days. Crashes, errors, and the record of your consent: up to 14 months. " +
                "Backups can hold deleted data for about two more weeks.",
        ),
        Section(
            "Changing your mind",
            "Turn off crash and problem reports in Profile. Sending stops at once, and reports still waiting on " +
                "your phone are deleted. What was sent before stays lawful, but you can ask to have it deleted.",
        ),
        Section(
            "Your rights",
            "You can ask to see, correct, delete, restrict, or receive a copy of your data. Write to " +
                "${controller.email} and include the ID shown in Profile under \"What the reports contain\", " +
                "because the reports cannot be found without it. You can also complain to the Finnish Data " +
                "Protection Ombudsman at tietosuoja.fi, or to the authority where you live.",
        ),
    )

    data class Section(val title: String, val text: String)
}
