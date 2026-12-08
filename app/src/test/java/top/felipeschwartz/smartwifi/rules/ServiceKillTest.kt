package top.felipeschwartz.smartwifi.rules

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceKillTest {
    private val boot = 1_700_000_000_000L

    @Test
    fun aliveMarkLeftBehindOnTheSameBootMeansTheServiceWasKilled() {
        assertTrue(ServiceKill.wasKilled(true, boot, boot + 500))
    }

    @Test
    fun cleanStopLeavesNoMark() {
        assertFalse(ServiceKill.wasKilled(false, boot, boot))
    }

    @Test
    fun aRebootInBetweenIsNotAKill() {
        assertFalse(ServiceKill.wasKilled(true, boot, boot + 3_600_000L))
    }

    @Test
    fun firstRunEverIsNotAKill() {
        assertFalse(ServiceKill.wasKilled(true, 0L, boot))
    }

    @Test
    fun smallClockDriftStillCountsAsTheSameBoot() {
        assertTrue(ServiceKill.wasKilled(true, boot, boot - ServiceKill.BOOT_TOLERANCE_MS))
        assertFalse(ServiceKill.wasKilled(true, boot, boot - ServiceKill.BOOT_TOLERANCE_MS - 1))
    }
}
