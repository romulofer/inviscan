package io.github.romulofer.inviscan.ui

import io.github.romulofer.inviscan.i18n.StringsEn
import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.RateLimit
import io.github.romulofer.inviscan.model.ScopeRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProfileSummaryTest {
    private val s = StringsEn

    @Test
    fun emptyProfile() {
        val lines = profileSummaryLines(s, ProgramProfile(id = "a"))
        assertEquals(listOf(s.summaryNoHeaders, s.summaryNotAffected, s.summaryNoScope), lines)
    }

    @Test
    fun fullProfileNeverShowsValues() {
        val p = ProgramProfile(
            id = "a",
            headers = listOf(HttpHeader("X-Bug", "valor-visivel"), HttpHeader("Authorization", "", sensitive = true)),
            userAgent = "ua",
            scope = ScopeRules(listOf("*.a.com"), listOf("x.a.com")),
            rateLimit = RateLimit(requestsPerSecond = 5),
        )
        val lines = profileSummaryLines(s, p)
        assertEquals(s.summaryHeadersLine("X-Bug, Authorization, User-Agent"), lines[0])
        assertTrue(s.summaryAffected in lines)
        assertTrue(s.summaryScope(1, 1) in lines)
        assertTrue(s.summaryRate("5", s.summaryRateDefault) in lines)
        assertTrue(s.sensitiveMissingNote("Authorization") in lines)
        assertFalse(lines.any { "valor-visivel" in it })
    }
}
