package com.ariful.euthopiar.music.autoplay

/** Every tunable number of the engine in one place. */
data class AutoplayConfig(
    /** How many songs to line up per batch. */
    val queueSize: Int = 10,
    /** Candidates gathered before ranking. */
    val poolSize: Int = 260,
    /** Best-ranked candidates the diversity step may choose from. */
    val rerankPool: Int = 70,
    /** Among the best few adjusted scores, one is drawn at random with these many in play. */
    val samplePool: Int = 4,
    /** Softmax temperature for that draw. Lower is more deterministic. */
    val temperature: Float = 0.07f,

    /** How many recent songs shape the next pick. */
    val seedHistory: Int = 8,
    /** Songs that must pass before the same artist can repeat. */
    val artistGap: Int = 4,
    val albumGap: Int = 6,
    /** Songs played within this many plays are never suggested again. */
    val noRepeatWindow: Int = 120,

    /** Largest energy change tolerated between neighbours before a penalty applies. */
    val maxEnergyJump: Float = 0.35f,
    val maxTempoJumpBpm: Float = 28f,
    val diversityLambda: Float = 0.35f,
    val transitionWeight: Float = 0.5f,

    /** Every Nth slot may be filled with something new. */
    val exploreEvery: Int = 4,
    val exploreProbability: Float = 0.6f,

    val allowExplicit: Boolean = true,
    val preferredLanguages: Set<String> = emptySet(),
    /** When true, only preferredLanguages are ever suggested. */
    val strictLanguages: Boolean = false,
    val timeOfDayBiasEnabled: Boolean = true,
    val minDurationMs: Long = 45_000L,
    val maxDurationMs: Long = 15 * 60_000L,
)
