package com.shieldnet.firewall.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Test

class PinLockoutTest {

    @Test
    fun firstFourFailuresAreFree() {
        for (attempts in 0..4) assertEquals(0L, PinLockout.durationMillis(attempts))
    }

    @Test
    fun lockoutDoublesUpToFifteenMinutes() {
        assertEquals(30_000L, PinLockout.durationMillis(5))
        assertEquals(60_000L, PinLockout.durationMillis(6))
        assertEquals(480_000L, PinLockout.durationMillis(9))
        assertEquals(900_000L, PinLockout.durationMillis(10))
        assertEquals(900_000L, PinLockout.durationMillis(1_000))
    }
}
