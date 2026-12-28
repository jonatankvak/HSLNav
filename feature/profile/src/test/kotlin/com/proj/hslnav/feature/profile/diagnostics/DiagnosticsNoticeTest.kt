package com.proj.hslnav.feature.profile.diagnostics

import com.proj.hslnav.core.data.privacy.DataController
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsNoticeTest {
    private val notice = DiagnosticsNotice(DataController("Test Controller", "privacy@example.com"))

    /** EDPB Guidelines 05/2020 on consent, paragraph 64. */
    @Test
    fun theQuestionSaysWhatConsentNeeds() {
        val summary = notice.summary.joinToString("\n")
        listOf(
            "Test Controller",
            "find and fix problems",
            "random ID",
            "change your mind at any time",
            "works the same either way",
        ).forEach { assertTrue(it, it in summary) }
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
