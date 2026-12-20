package blbl.cat3399.feature.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CdnSlowReadMonitorTest {
    @Test
    fun disabledWhenRequiredBytesPerSecondIsZero() {
        val monitor = CdnSlowReadMonitor(requiredBytesPerSecond = 0L)
        assertFalse(monitor.onBytes(bytes = 10_000, nowMs = 1_000))
        assertFalse(monitor.onBytes(bytes = 10_000, nowMs = 60_000))
    }

    @Test
    fun doesNotTriggerBeforeWindowElapsed() {
        val monitor = CdnSlowReadMonitor(requiredBytesPerSecond = 500_000L, windowMs = 5_000L)
        assertFalse(monitor.onBytes(bytes = 1_000, nowMs = 1_000))
        assertFalse(monitor.onBytes(bytes = 1_000, nowMs = 5_999))
    }

    @Test
    fun triggersWhenFullWindowIsBelowHalfOfRequiredRate() {
        val monitor = CdnSlowReadMonitor(requiredBytesPerSecond = 500_000L, windowMs = 5_000L)
        assertFalse(monitor.onBytes(bytes = 20_000, nowMs = 1_000))
        assertTrue(monitor.onBytes(bytes = 1, nowMs = 6_000))
    }

    @Test
    fun doesNotTriggerAtHealthyRate() {
        val monitor = CdnSlowReadMonitor(requiredBytesPerSecond = 500_000L, windowMs = 5_000L)
        assertFalse(monitor.onBytes(bytes = 2_000_000, nowMs = 10_000))
        assertFalse(monitor.onBytes(bytes = 1, nowMs = 15_000))
    }

    @Test
    fun resetsWindowAfterCheck() {
        val monitor = CdnSlowReadMonitor(requiredBytesPerSecond = 500_000L, windowMs = 5_000L)
        assertFalse(monitor.onBytes(bytes = 10_000, nowMs = 1_000))
        assertTrue(monitor.onBytes(bytes = 1, nowMs = 6_000))
        assertFalse(monitor.onBytes(bytes = 2_000_000, nowMs = 11_000))
    }
}
