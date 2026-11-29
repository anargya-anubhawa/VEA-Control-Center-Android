package id.anargya.veacontrol.core.session

import org.junit.Assert.assertEquals
import org.junit.Test

class ReconnectBackoffTest {
    @Test
    fun `schedule escalates and clamps`() {
        assertEquals(1_000, ReconnectBackoff.delayFor(1))
        assertEquals(2_000, ReconnectBackoff.delayFor(2))
        assertEquals(5_000, ReconnectBackoff.delayFor(3))
        assertEquals(10_000, ReconnectBackoff.delayFor(4))
        assertEquals(30_000, ReconnectBackoff.delayFor(5))
        assertEquals(30_000, ReconnectBackoff.delayFor(9))
    }
}
