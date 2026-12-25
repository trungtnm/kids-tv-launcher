package com.kidstv.launcher

/**
 * When each step of a voice message happens on the TV. Times are milliseconds of a steady
 * clock given by the caller, so the rules can be checked without a TV.
 */
class VoiceTimeline(private val startedAt: Long) {
    enum class Stage { PLAYING, WAITING, CAN_RESUME, POWER_OFF }

    companion object {
        const val MAX_VOICE_MS = 60_000L
        const val RESUME_AFTER_MS = 30_000L
        const val POWER_OFF_AFTER_MS = 3 * 60_000L

        /** A player that stalls must not hold the TV forever; the slack covers slow start-up. */
        const val PLAY_CUTOFF_MS = MAX_VOICE_MS + 10_000L
    }

    private var finishedAt: Long? = null

    /** The voice has been heard to the end, or could not be played. */
    fun finish(now: Long) {
        if (finishedAt == null) finishedAt = now
    }

    fun stage(now: Long): Stage {
        if (now - startedAt >= PLAY_CUTOFF_MS) finish(startedAt + PLAY_CUTOFF_MS)
        val silent = now - (finishedAt ?: return Stage.PLAYING)
        return when {
            silent < RESUME_AFTER_MS -> Stage.WAITING
            silent < POWER_OFF_AFTER_MS -> Stage.CAN_RESUME
            else -> Stage.POWER_OFF
        }
    }
}
