package com.ariful.euthopiar.data

/**
 * Upgrades YouTube Music thumbnail URLs to 720px crisp resolution
 * and provides fallback resolution when maxresdefault returns 404.
 */
object ArtworkUrlUtils {

    fun upgradeYtmArtworkUrl(rawUrl: String?): String {
        val clean = rawUrl?.trim().orEmpty()
        if (clean.isBlank()) return ""
        if (clean.startsWith("//")) return upgradeYtmArtworkUrl("https:$clean")

        if (clean.contains("googleusercontent.com") || clean.contains("ggpht.com")) {
            if (clean.contains(Regex("=w\\d+-h\\d+", RegexOption.IGNORE_CASE))) {
                return clean.replace(Regex("=w\\d+-h\\d+[^&\\s]*", RegexOption.IGNORE_CASE), "=w720-h720-l90-rj")
            }
            if (clean.contains(Regex("=s\\d+", RegexOption.IGNORE_CASE))) {
                return clean.replace(Regex("=s\\d+[^&\\s]*", RegexOption.IGNORE_CASE), "=s720-c-k-c0x00ffffff-no-rj")
            }
            if (!clean.contains("=")) {
                return "$clean=w720-h720-l90-rj"
            }
            return clean
        }

        if (clean.contains("ytimg.com/vi/")) {
            return clean.replace(
                Regex("/(?:default|mqdefault|hqdefault|sddefault)\\.jpg(\\?.*)?$", RegexOption.IGNORE_CASE),
                "/maxresdefault.jpg$1"
            )
        }

        return clean
    }

    fun fallbackYtmArtworkUrl(failedUrl: String): String? {
        val clean = failedUrl.trim()
        if (clean.isBlank()) return null
        if (clean.contains("ytimg.com/vi/") && clean.contains("/maxresdefault.jpg")) {
            return clean.replace("/maxresdefault.jpg", "/hqdefault.jpg")
        }
        if (clean.contains("ytimg.com/vi/") && clean.contains("/sddefault.jpg")) {
            return clean.replace("/sddefault.jpg", "/hqdefault.jpg")
        }
        if (clean.contains("=w720-h720-l90-rj")) {
            return clean.replace("=w720-h720-l90-rj", "=w544-h544-l90-rj")
        }
        return null
    }
}
