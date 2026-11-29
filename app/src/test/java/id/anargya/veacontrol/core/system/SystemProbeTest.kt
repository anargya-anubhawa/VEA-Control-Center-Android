package id.anargya.veacontrol.core.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fixtures are trimmed real outputs from a Debian VPS. */
class SystemProbeTest {
    private val sample = """
        ##host
        vea-vps
        ##os
        "Debian GNU/Linux 12 (bookworm)"
        ##kernel
        6.1.0-28-cloud-amd64
        ##uptime
        88213.42 631450.11
        ##cores
        4
        ##load
        0.14 0.21 0.19 1/312 4421
        ##stat1
        cpu  1000 20 300 8000 100 0 10 0 0 0
        ##stat2
        cpu  1050 25 320 8300 120 0 12 0 0 0
        ##mem
        MemTotal:        4028432 kB
        MemAvailable:    1200000 kB
        ##disk
        /dev/vda1 41152736 18432120 20621572 48% /
        ##ip
        10.0.0.5 172.17.0.1
        VEA-METRICS-END
    """.trimIndent()

    @Test
    fun `parses real host os kernel uptime and cores`() {
        val m = SystemProbe.parse(sample)
        assertEquals("vea-vps", m.hostname)
        assertEquals("Debian GNU/Linux 12 (bookworm)", m.osPretty)
        assertEquals("6.1.0-28-cloud-amd64", m.kernel)
        assertEquals(88213L, m.uptimeSeconds)
        assertEquals(4, m.cores)
        assertEquals(0.14f, m.loadAverage!!, 0.0001f)
    }

    @Test
    fun `parses memory and disk percentages`() {
        val m = SystemProbe.parse(sample)
        assertEquals(4_028_432L, m.memTotalKb)
        assertEquals(1_200_000L, m.memAvailableKb)
        assertEquals(70.2f, m.memUsedPercent!!, 0.2f)
        assertEquals(41_152_736L, m.diskTotalKb)
        assertEquals(44.7f, m.diskUsedPercent!!, 0.2f)
        assertEquals(listOf("10.0.0.5", "172.17.0.1"), m.ipAddresses)
    }

    @Test
    fun `cpu uses deltas between the two samples`() {
        val m = SystemProbe.parse(sample)
        // deltas: user 50, nice 5, sys 20, idle 300, iowait 20, irq 0, softirq 2, steal 0
        // busy = 50+5+20+2 = 77, idle+ = 300+20 = 320, total = 397 => ~19.4% busy
        assertTrue("was=" + m.cpuPercent, m.cpuPercent != null && m.cpuPercent in 18f..21f)
    }

    @Test
    fun `missing sections yield null not zero`() {
        val m = SystemProbe.parse("##host\nbox\nVEA-METRICS-END")
        assertEquals("box", m.hostname)
        assertNull(m.osPretty)
        assertNull(m.cpuPercent)
        assertNull(m.memUsedPercent)
        assertNull(m.diskUsedPercent)
        assertNull(m.uptimeSeconds)
        assertTrue(m.ipAddresses.isEmpty())
    }

    @Test
    fun `mismatched stat sample sizes are rejected`() {
        assertNull(SystemProbe.cpuUsage(listOf(1, 2), listOf(1, 2, 3)))
        assertNull(SystemProbe.cpuUsage(null, listOf(1, 2, 3, 4)))
        assertNull(SystemProbe.cpuUsage(listOf(1, 2, 3, 4), listOf(1, 2, 3, 4)))
    }
}
