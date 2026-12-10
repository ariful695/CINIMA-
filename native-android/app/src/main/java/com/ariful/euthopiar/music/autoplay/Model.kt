package com.ariful.euthopiar.music.autoplay

/**
 * One song in the catalog. Audio attributes follow the usual 0..1 conventions
 * (energy, valence, danceability, acousticness). Genres, moods and language are
 * lowercase so they can be compared directly.
 */
data class Track(
    val id: String,
    val title: String,
    val artistIds: List<String>,
    val albumId: String? = null,
    val genres: Set<String> = emptySet(),
    val language: String = "und",
    val moods: Set<String> = emptySet(),
    val tempoBpm: Float = 110f,
    val energy: Float = 0.5f,
    val valence: Float = 0.5f,
    val danceability: Float = 0.5f,
    val acousticness: Float = 0.5f,
    /** Pitch class 0..11 (C = 0), or -1 when unknown. */
    val key: Int = -1,
    /** 1 = major, 0 = minor. */
    val mode: Int = 1,
    val year: Int = 2020,
    /** 0..1, higher means more widely played. */
    val popularity: Float = 0.3f,
    val durationMs: Long = 200_000L,
    val explicit: Boolean = false,
)

/** Where a candidate came from. The bandit learns which sources keep the listener happy. */
enum class CandidateSource {
    SEED_NEIGHBORS,
    TRACK_NEIGHBORS,
    RELATED_ARTISTS,
    ATTRIBUTE_MATCH,
    FAVORITES,
    EXPLORE,
}

/** Why a song stopped playing. */
enum class EndReason {
    FINISHED,
    USER_SKIP_NEXT,
    USER_PICKED_OTHER,
    USER_STOPPED,
    ERROR,
}

/** What the player reports when a song stops playing. */
data class PlaybackEvent(
    val trackId: String,
    val listenedMs: Long,
    val durationMs: Long,
    val reason: EndReason,
    val timestampMs: Long,
    val wasAutoplay: Boolean = false,
    val excludedFromTaste: Boolean = false,
)

enum class ExplicitFeedback { LIKE, UNLIKE, DISLIKE }

/** One song chosen by autoplay, with the reasons that can be shown in the UI. */
data class AutoplayPick(
    val track: Track,
    val score: Float,
    val source: CandidateSource,
    val reasons: List<String>,
)

fun interface Clock {
    fun nowMs(): Long
}
