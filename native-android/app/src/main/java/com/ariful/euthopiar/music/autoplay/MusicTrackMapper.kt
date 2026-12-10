package com.ariful.euthopiar.music.autoplay

import com.ariful.euthopiar.data.MusicTrack
import java.util.Locale
import kotlin.math.abs

/**
 * Maps AVOPLAY's [MusicTrack] catalog entries into Tuneflow [Track] metadata & studio
 * audio profiles so content embeddings, harmonic mixing, and energy/tempo reranking
 * work out-of-the-box for streamed & local tracks.
 */
object MusicTrackMapper {

    private data class StudioProfile(
        val tempo: Float,
        val energy: Float,
        val valence: Float,
        val danceability: Float,
        val acousticness: Float,
        val defaultMoods: Set<String>,
    )

    private val profiles = mapOf(
        "bollywood" to StudioProfile(108f, 0.68f, 0.62f, 0.66f, 0.34f, setOf("romantic", "happy")),
        "hindi" to StudioProfile(106f, 0.64f, 0.58f, 0.62f, 0.38f, setOf("romantic", "chill")),
        "punjabi" to StudioProfile(104f, 0.80f, 0.72f, 0.84f, 0.14f, setOf("energetic", "party")),
        "pop" to StudioProfile(118f, 0.72f, 0.74f, 0.75f, 0.24f, setOf("happy", "energetic")),
        "rock" to StudioProfile(134f, 0.84f, 0.54f, 0.48f, 0.15f, setOf("energetic")),
        "hiphop" to StudioProfile(94f, 0.70f, 0.50f, 0.80f, 0.12f, setOf("energetic", "focus")),
        "rap" to StudioProfile(95f, 0.72f, 0.48f, 0.78f, 0.12f, setOf("energetic", "focus")),
        "electronic" to StudioProfile(126f, 0.86f, 0.56f, 0.82f, 0.06f, setOf("energetic", "focus")),
        "edm" to StudioProfile(128f, 0.90f, 0.64f, 0.85f, 0.05f, setOf("party", "energetic")),
        "lofi" to StudioProfile(80f, 0.30f, 0.44f, 0.56f, 0.68f, setOf("chill", "focus")),
        "chill" to StudioProfile(90f, 0.38f, 0.48f, 0.54f, 0.60f, setOf("chill")),
        "jazz" to StudioProfile(96f, 0.36f, 0.56f, 0.52f, 0.74f, setOf("chill", "romantic")),
        "folk" to StudioProfile(88f, 0.34f, 0.46f, 0.46f, 0.86f, setOf("melancholy", "chill")),
        "indie" to StudioProfile(110f, 0.54f, 0.52f, 0.56f, 0.48f, setOf("chill", "melancholy")),
        "sufi" to StudioProfile(86f, 0.42f, 0.48f, 0.40f, 0.78f, setOf("devotional", "chill")),
        "devotional" to StudioProfile(84f, 0.38f, 0.58f, 0.36f, 0.82f, setOf("devotional", "chill")),
        "romantic" to StudioProfile(94f, 0.46f, 0.54f, 0.52f, 0.54f, setOf("romantic", "chill")),
        "sad" to StudioProfile(82f, 0.32f, 0.24f, 0.38f, 0.66f, setOf("melancholy")),
        "rnb" to StudioProfile(92f, 0.52f, 0.52f, 0.70f, 0.36f, setOf("romantic", "chill")),
        "classical" to StudioProfile(86f, 0.28f, 0.44f, 0.26f, 0.92f, setOf("focus", "chill")),
        "kpop" to StudioProfile(122f, 0.84f, 0.76f, 0.84f, 0.12f, setOf("happy", "energetic")),
        "anime" to StudioProfile(138f, 0.86f, 0.66f, 0.62f, 0.14f, setOf("energetic")),
    )

    fun normalizeLanguage(raw: String): String {
        val v = raw.trim().lowercase(Locale.ROOT)
        return when {
            v.isBlank() || v == "unknown" -> "und"
            v in setOf("hi", "hin", "hindi", "bollywood") -> "hi"
            v in setOf("en", "eng", "english") -> "en"
            v in setOf("bn", "ben", "bengali", "bangla") -> "bn"
            v in setOf("pa", "pan", "punjabi") -> "pa"
            v in setOf("ta", "tam", "tamil") -> "ta"
            v in setOf("te", "tel", "telugu") -> "te"
            v in setOf("ml", "mal", "malayalam") -> "ml"
            v in setOf("kn", "kan", "kannada") -> "kn"
            v in setOf("mr", "mar", "marathi") -> "mr"
            v in setOf("ur", "urd", "urdu") -> "ur"
            v in setOf("ko", "kor", "korean", "k-pop", "kpop") -> "ko"
            v in setOf("ja", "jpn", "japanese", "anime") -> "ja"
            v in setOf("es", "spa", "spanish", "latin") -> "es"
            v in setOf("ar", "ara", "arabic") -> "ar"
            v.length in 2..3 && v.all { it.isLetter() } -> v
            else -> v.take(3).filter { it.isLetter() }.ifBlank { "und" }
        }
    }

    fun parseArtists(artistRaw: String): List<String> {
        val parts = artistRaw
            .split(Regex("\\s*(?:,|&|\\band\\b|\\bfeat\\.?|\\bft\\.?|\\bwith\\b|\\bx\\b|/)\\s*", RegexOption.IGNORE_CASE))
            .map { slug(it) }
            .filter { it.isNotBlank() }
            .distinct()
        return parts.ifEmpty { listOf("unknown-artist") }
    }

    fun toTuneflowTrack(
        src: MusicTrack,
        popularityHint: Float? = null,
    ): Track {
        val artistIds = parseArtists(src.artist)
        val lang = normalizeLanguage(src.language)
        val genres = inferGenres(src, lang)
        val moods = inferMoods(src, genres)
        val primaryGenre = genres.firstOrNull() ?: "pop"
        val profile = profiles[primaryGenre] ?: profiles["pop"]!!

        // Deterministic hash jitter per track id so tracks inside a genre differ realistically.
        val h = src.id.hashCode()
        fun unitJitter(shift: Int): Float {
            val bits = ((h ushr shift) and 0xFF) / 255f // 0..1
            return bits - 0.5f // -0.5..0.5
        }

        var tempo = profile.tempo + unitJitter(0) * 20f
        var energy = profile.energy + unitJitter(8) * 0.18f
        var valence = profile.valence + unitJitter(16) * 0.22f
        var dance = profile.danceability + unitJitter(24) * 0.20f
        var acoustic = profile.acousticness + unitJitter(4) * 0.16f

        if ("lofi" in genres || "chill" in moods || "melancholy" in moods || "sad" in genres) {
            tempo -= 12f
            energy -= 0.18f
            acoustic += 0.14f
        }
        if ("sad" in genres || "melancholy" in moods) {
            valence -= 0.22f
        }
        if ("party" in moods || "energetic" in moods || "dance" in moods) {
            tempo += 10f
            energy += 0.14f
            dance += 0.14f
        }
        if ("romantic" in moods) {
            acoustic += 0.08f
            valence = (valence + 0.55f) * 0.5f
        }

        val parsedYear = src.releaseYear.trim().take(4).toIntOrNull()?.coerceIn(1950, 2030) ?: 2022
        val albumId = src.albumId.trim().takeIf { it.isNotBlank() }
            ?: src.album.trim()
                .takeIf { it.isNotBlank() && !it.equals(src.title, ignoreCase = true) }
                ?.let { "${artistIds.first()}:${slug(it)}" }

        val durationMs = if (src.durationSec > 0) {
            (src.durationSec.toLong() * 1000L).coerceIn(45_000L, 14 * 60_000L)
        } else {
            200_000L
        }

        val basePop = popularityHint ?: (0.45f + abs(unitJitter(12)) * 0.7f).coerceIn(0.15f, 0.95f)
        val explicitFlag = src.explicit ||
            src.title.contains("explicit", ignoreCase = true) ||
            src.genre.contains("explicit", ignoreCase = true)

        return Track(
            id = src.id,
            title = src.title.ifBlank { "Untitled Track" },
            artistIds = artistIds,
            albumId = albumId,
            genres = genres,
            language = lang,
            moods = moods,
            tempoBpm = tempo.coerceIn(60f, 185f),
            energy = energy.coerceIn(0.05f, 0.98f),
            valence = valence.coerceIn(0.05f, 0.98f),
            danceability = dance.coerceIn(0.05f, 0.98f),
            acousticness = acoustic.coerceIn(0.02f, 0.98f),
            key = abs(h) % 12,
            mode = if (valence >= 0.48f) 1 else 0,
            year = parsedYear,
            popularity = basePop.coerceIn(0f, 1f),
            durationMs = durationMs,
            explicit = explicitFlag,
        )
    }

    private fun inferGenres(src: MusicTrack, lang: String): Set<String> {
        val out = LinkedHashSet<String>()
        src.genre.split(Regex("[,/|;&]+"))
            .map { canonicalGenre(it) }
            .filter { it.isNotBlank() }
            .forEach { out.add(it) }

        val text = "${src.title} ${src.album} ${src.genre} ${src.mood}".lowercase(Locale.ROOT)
        if ("lofi" in text || "lo-fi" in text || "slowed" in text || "reverb" in text) out.add("lofi")
        if ("punjabi" in text || lang == "pa") out.add("punjabi")
        if ("bollywood" in text || "filmi" in text || lang == "hi") out.add("bollywood")
        if ("rap" in text || "hip hop" in text || "hip-hop" in text || "hiphop" in text || "drill" in text) out.add("hiphop")
        if ("rock" in text || "metal" in text || "punk" in text) out.add("rock")
        if ("edm" in text || "electronic" in text || "house" in text || "techno" in text || "phonk" in text || "remix" in text) out.add("electronic")
        if ("jazz" in text) out.add("jazz")
        if ("folk" in text) out.add("folk")
        if ("indie" in text || "acoustic" in text || "unplugged" in text) out.add("indie")
        if ("sufi" in text || "qawwali" in text || "ghazal" in text) out.add("sufi")
        if ("bhajan" in text || "devotional" in text || "aarti" in text) out.add("devotional")
        if ("r&b" in text || "rnb" in text || "soul" in text) out.add("rnb")
        if ("k-pop" in text || "kpop" in text || lang == "ko") out.add("kpop")
        if ("anime" in text || "ost" in text || lang == "ja") out.add("anime")
        if (out.isEmpty()) out.add(if (lang == "hi") "bollywood" else "pop")
        return out
    }

    private fun inferMoods(src: MusicTrack, genres: Set<String>): Set<String> {
        val out = LinkedHashSet<String>()
        src.mood.split(Regex("[,/|;&]+"))
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotBlank() }
            .forEach { out.add(it) }

        val text = "${src.title} ${src.album} ${src.genre} ${src.mood}".lowercase(Locale.ROOT)
        if ("sad" in text || "heartbreak" in text || "broken" in text || "bewafa" in text || "rona" in text || "alone" in text) {
            out.add("melancholy")
        }
        if ("love" in text || "ishq" in text || "pyar" in text || "dil" in text || "romantic" in text || "mohabbat" in text) {
            out.add("romantic")
        }
        if ("party" in text || "dance" in text || "club" in text || "dj" in text || "bass" in text || "nach" in text) {
            out.add("party")
            out.add("energetic")
        }
        if ("chill" in text || "lofi" in text || "night" in text || "sleep" in text || "calm" in text || "rain" in text) {
            out.add("chill")
        }
        if ("workout" in text || "gym" in text || "gym" in src.title.lowercase(Locale.ROOT) || "beast" in text) {
            out.add("energetic")
        }
        if ("focus" in text || "study" in text || "instrumental" in text) {
            out.add("focus")
        }

        if (out.isEmpty()) {
            val primary = genres.firstOrNull()
            profiles[primary]?.defaultMoods?.let { out.addAll(it) }
        }
        if (out.isEmpty()) out.add("chill")
        return out
    }

    private fun canonicalGenre(raw: String): String {
        val clean = raw.trim().lowercase(Locale.ROOT)
        return when {
            clean.isBlank() -> ""
            clean == "hip-hop" || clean == "hip hop" -> "hiphop"
            clean == "r&b" -> "rnb"
            clean == "lo-fi" || clean == "lo fi" -> "lofi"
            clean == "k-pop" -> "kpop"
            clean == "j-pop" -> "anime"
            clean == "filmi" -> "bollywood"
            else -> clean.replace(Regex("\\s+"), "-")
        }
    }

    private fun slug(raw: String): String =
        raw.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\u0900-\\u097f\\u0980-\\u09ff]+"), "-")
            .trim('-')
}
