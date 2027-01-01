package com.helstop.feature.profile.diagnostics

import com.helstop.core.data.privacy.DataController
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsNoticeTest {
    private val notice = DiagnosticsNotice(DataController("Test Controller", "privacy@example.com"))

    /** EDPB Guidelines 05/2020 on consent, paragraph 64. */
    @Test
    fun theQuestionSaysWhatConsentNeeds() {
        val summary = notice.summary.joinToString("\n") { "${it.title}\n${it.text}" }
        listOf(
            "Test Controller",
            "Finding and fixing problems",
            "when you open and close the app",
            "during a journey",
            "connection problems",
            "random ID",
            "What is never sent",
            "PostHog",
            "change your mind at any time",
            "works the same either way",
        ).forEach { assertTrue(it, it in summary) }
    }

    @Test
    fun thePlayerIsToldWhereTheIdIs() {
        val rights = notice.sections.single { it.title == "Your rights" }.text
        assertTrue(rights, "in Profile under \"What the reports contain\"" in rights)
    }

    /** GDPR Article 13. */
    @Test
    fun theFullNoticeHasEverythingArticle13AsksFor() {
        val text = notice.sections.joinToString("\n") { "${it.title}\n${it.text}" }
        listOf(
            "Test Controller",
            "privacy@example.com",
            "What it is for",
            "Article 6(1)(a)",
            "PostHog Inc.",
            "Standard Contractual Clauses",
            "14 days",
            "14 months",
            "see, correct, delete, restrict, or receive a copy",
            "Changing your mind",
            "tietosuoja.fi",
            "You do not have to agree",
            "any decision about you",
        ).forEach { assertTrue(it, it in text) }
    }
}
