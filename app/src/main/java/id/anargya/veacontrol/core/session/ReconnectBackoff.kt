package id.anargya.veacontrol.core.session

/** Reconnect backoff schedule: 1s, 2s, 5s, 10s, 30s (PRD v2 §3.4). Pure and testable. */
object ReconnectBackoff {
    private val SCHEDULE = longArrayOf(1_000, 2_000, 5_000, 10_000, 30_000)

    val attempts: Int get() = SCHEDULE.size

    /** Delay before attempt [attempt] (1-based). Values beyond the schedule clamp to the last. */
    fun delayFor(attempt: Int): Long {
        require(attempt >= 1) { "attempt must be >= 1" }
        return SCHEDULE[(attempt - 1).coerceAtMost(SCHEDULE.lastIndex)]
    }
}
