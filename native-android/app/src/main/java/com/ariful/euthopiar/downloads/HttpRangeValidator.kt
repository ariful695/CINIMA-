package com.ariful.euthopiar.downloads

/**
 * Pure JVM HTTP byte-range, entity-validator, and redacted-URL logging utilities.
 * Prevents range corruption when a CDN returns HTTP 206 with mismatched start offset,
 * wrong total length, or a changed strong ETag/Last-Modified.
 */
object HttpRangeValidator {

    data class ParsedContentRange(
        val start: Long,
        val end: Long,
        val total: Long // -1L when server responds with "/*"
    )

    private val contentRangeRegex = Regex(
        pattern = "^bytes\\s+(\\d+)-(\\d+)/(\\d+|\\*)$",
        option = RegexOption.IGNORE_CASE
    )

    fun parseContentRange(rawHeader: String?): ParsedContentRange? {
        val trimmed = rawHeader?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val match = contentRangeRegex.matchEntire(trimmed) ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].toLongOrNull() ?: return null
        if (start < 0L || end < start) return null
        val totalRaw = match.groupValues[3]
        val total = if (totalRaw == "*") {
            -1L
        } else {
            val parsedTotal = totalRaw.toLongOrNull() ?: return null
            if (parsedTotal <= end) return null
            parsedTotal
        }
        return ParsedContentRange(start = start, end = end, total = total)
    }

    fun isStrongEtagMatch(expectedEtag: String, responseEtag: String?): Boolean {
        val exp = expectedEtag.trim()
        val resp = responseEtag?.trim().orEmpty()
        if (exp.isEmpty() || resp.isEmpty()) return true
        if (exp.startsWith("W/", ignoreCase = true) || resp.startsWith("W/", ignoreCase = true)) {
            return true
        }
        return exp == resp
    }

    fun isLastModifiedMatch(expectedLastModified: String, responseLastModified: String?): Boolean {
        val exp = expectedLastModified.trim()
        val resp = responseLastModified?.trim().orEmpty()
        if (exp.isEmpty() || resp.isEmpty()) return true
        return exp.equals(resp, ignoreCase = true)
    }

    fun sanitizeUrlForLog(rawUrl: String): String {
        val clean = rawUrl.trim().substringBefore('|').substringBefore('#')
        val qIdx = clean.indexOf('?')
        if (qIdx < 0) return clean
        val base = clean.substring(0, qIdx)
        val query = clean.substring(qIdx + 1)
        if (query.isBlank()) return base
        val maskedParams = query.split('&').map { pair ->
            val eq = pair.indexOf('=')
            val key = if (eq >= 0) pair.substring(0, eq) else pair
            val low = key.lowercase()
            val sensitive = low.contains("token") ||
                low.contains("sig") ||
                low.contains("auth") ||
                low.contains("key") ||
                low.contains("pass") ||
                low.startsWith("x-amz-") ||
                low == "exp" ||
                low == "expires" ||
                low == "h"
            if (sensitive && eq >= 0) "$key=<redacted>" else pair
        }
        return "$base?${maskedParams.joinToString("&")}"
    }
}
