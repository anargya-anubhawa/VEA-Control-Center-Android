package id.anargya.veacontrol.core.bot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BotDiscoveryTest {
    @Test
    fun `ranks env socket above bare socket`() {
        val raw = """
            ##socks
            /tmp/vea-console.sock
            /tmp/other.sock
            ##procs
            node index.js
            ##tmux
            bot: 1 windows
            ##env
            CONSOLE_PIPE=/tmp/vea-console.sock
        """.trimIndent()
        val result = BotDiscovery.parse(raw)
        assertEquals("/tmp/vea-console.sock", result.first().socketPath)
        assertTrue(result.first().score > result.last().score)
    }

    @Test
    fun `empty output yields no candidates`() {
        val raw = "##socks\n##procs\n##tmux\n##env\n"
        assertTrue(BotDiscovery.parse(raw).isEmpty())
    }

    @Test
    fun `filters non-socket entries`() {
        val raw = "##socks\n/tmp/a.sock\n/tmp/not-socket\n/run/b.sock"
        val paths = BotDiscovery.parse(raw).map { it.socketPath }
        assertEquals(setOf("/tmp/a.sock", "/run/b.sock"), paths.toSet())
    }
}
