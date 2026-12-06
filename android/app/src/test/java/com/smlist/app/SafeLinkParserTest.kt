package com.smlist.app

import com.smlist.app.domain.NoteSegment
import com.smlist.app.domain.SafeLinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeLinkParserTest {
    @Test
    fun allowsOnlyHttpHttpsMailtoAndTelSchemes() {
        assertTrue(SafeLinkParser.isAllowedUrl("https://example.com"))
        assertTrue(SafeLinkParser.isAllowedUrl("http://example.com/path?a=1"))
        assertTrue(SafeLinkParser.isAllowedUrl("mailto:user@example.com"))
        assertTrue(SafeLinkParser.isAllowedUrl("tel:+15551234567"))

        assertFalse(SafeLinkParser.isAllowedUrl("javascript:alert(1)"))
        assertFalse(SafeLinkParser.isAllowedUrl("JAVASCRIPT:alert(1)"))
        assertFalse(SafeLinkParser.isAllowedUrl("intent://scan/#Intent;end"))
        assertFalse(SafeLinkParser.isAllowedUrl("file:///etc/passwd"))
        assertFalse(SafeLinkParser.isAllowedUrl("content://media/external/audio/1"))
        assertFalse(SafeLinkParser.isAllowedUrl("data:text/html,<b>hi</b>"))
        assertFalse(SafeLinkParser.isAllowedUrl("ftp://example.com/file"))
    }

    @Test
    fun mixedNoteMakesOnlyHttpsLinkTappableAndKeepsJavascriptPlain() {
        val segments = SafeLinkParser.parse(
            "Check https://example.com and javascript:alert(1) or intent://x#Intent;end.",
        )
        val links = segments.filterIsInstance<NoteSegment.SafeLink>()
        assertEquals(1, links.size)
        assertEquals("https://example.com", links.first().url)
        assertEquals(
            "Check https://example.com and javascript:alert(1) or intent://x#Intent;end.",
            segments.joinToString("") { it.text },
        )
    }

    @Test
    fun stripsTrailingSentencePunctuationFromLinks() {
        val segments = SafeLinkParser.parse("Visit https://example.com/docs, or email mailto:a@b.com.")
        val links = segments.filterIsInstance<NoteSegment.SafeLink>()
        assertEquals(listOf("https://example.com/docs", "mailto:a@b.com"), links.map { it.url })
    }
}
