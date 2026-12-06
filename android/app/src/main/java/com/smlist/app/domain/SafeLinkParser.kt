package com.smlist.app.domain

sealed interface NoteSegment {
    val text: String

    data class Plain(override val text: String) : NoteSegment
    data class SafeLink(override val text: String, val url: String) : NoteSegment
}

/**
 * Security S6: Only http, https, mailto, and tel links are tappable.
 * Every other scheme (javascript:, intent:, file:, content:, data:, etc.) stays plain text.
 */
object SafeLinkParser {
    private val allowedSchemes = setOf("http", "https", "mailto", "tel")

    // Matches any scheme:rest token so we explicitly evaluate and reject unsafe schemes.
    private val candidateRegex = Regex(
        """(?i)\b([a-z][a-z0-9+.-]*):([^\s<>'"()]+)""",
    )
    private val trailingPunctuation = setOf('.', ',', ';', ':', '!', '?', ')', ']', '}')

    fun isAllowedUrl(url: String): Boolean {
        val colon = url.indexOf(':')
        if (colon <= 0) return false
        val scheme = url.substring(0, colon).lowercase()
        if (scheme !in allowedSchemes) return false
        val rest = url.substring(colon + 1)
        return when (scheme) {
            "http", "https" -> rest.startsWith("//") && rest.length > 2
            "mailto" -> rest.contains("@") && rest.length >= 3
            "tel" -> rest.any { it.isDigit() }
            else -> false
        }
    }

    fun parse(text: String): List<NoteSegment> {
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<NoteSegment>()
        var cursor = 0

        for (match in candidateRegex.findAll(text)) {
            val start = match.range.first
            var end = match.range.last + 1

            while (end > start && text[end - 1] in trailingPunctuation) {
                end--
            }

            val candidate = text.substring(start, end)
            if (!isAllowedUrl(candidate)) {
                continue
            }

            if (start > cursor) {
                result += NoteSegment.Plain(text.substring(cursor, start))
            }
            result += NoteSegment.SafeLink(text = candidate, url = candidate)
            cursor = end
        }

        if (cursor < text.length) {
            result += NoteSegment.Plain(text.substring(cursor))
        }
        return result
    }
}
