package com.shieldnet.firewall.data.preferences

/** Waiting time after repeated wrong PINs, so a 4-digit PIN cannot simply be tried out. */
object PinLockout {

    private const val FREE_ATTEMPTS = 5
    private const val BASE_MILLIS = 30_000L
    private const val MAX_MILLIS = 15 * 60_000L

    /** 0 for the first failures, then 30 s, doubling with each further failure up to 15 min. */
    fun durationMillis(failedAttempts: Int): Long {
        if (failedAttempts < FREE_ATTEMPTS) return 0L
        val doublings = (failedAttempts - FREE_ATTEMPTS).coerceAtMost(10)
        return (BASE_MILLIS shl doublings).coerceAtMost(MAX_MILLIS)
    }
}
