package id.anargya.veacontrol.core.tmux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TmuxCommandTest {
    @Test
    fun `builds fixed capture-pane argv with quoted session`() {
        assertEquals(
            "tmux capture-pane -p -J -t 'my-bot' -S -300",
            TmuxCommand.capturePane("my-bot", 300)
        )
    }

    @Test
    fun `rejects shell metacharacters in session name`() {
        assertFalse(TmuxCommand.isValidSessionName("bot; rm -rf ~"))
        assertFalse(TmuxCommand.isValidSessionName("bot name"))
        assertFalse(TmuxCommand.isValidSessionName("bot$(whoami)"))
        assertFalse(TmuxCommand.isValidSessionName(""))
        assertFalse(TmuxCommand.isValidSessionName("a".repeat(65)))
        assertTrue(TmuxCommand.isValidSessionName("vea_1.2"))
    }

    @Test
    fun `capture pane rejects bad input`() {
        assertThrows(IllegalArgumentException::class.java) { TmuxCommand.capturePane("bad name", 10) }
        assertThrows(IllegalArgumentException::class.java) { TmuxCommand.capturePane("ok", 0) }
        assertThrows(IllegalArgumentException::class.java) { TmuxCommand.capturePane("ok", 5001) }
    }

    @Test
    fun `single quotes are escaped defensively`() {
        assertEquals("'a'\\''b'", TmuxCommand.quote("a'b"))
    }
}
