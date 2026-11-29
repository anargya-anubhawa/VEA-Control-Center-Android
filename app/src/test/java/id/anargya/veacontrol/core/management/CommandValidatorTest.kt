package id.anargya.veacontrol.core.management

import id.anargya.veacontrol.core.ssh.SshState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandValidatorTest {
    @Test
    fun `accepts ordinary allowlisted commands`() {
        assertNull(CommandValidator.validate("systemctl restart vea"))
        assertNull(CommandValidator.validate("node /opt/vea-control/socket-proxy.js '/tmp/s.sock'"))
        assertNull(CommandValidator.validate("tmux has-session -t 'bot'"))
    }

    @Test
    fun `rejects empty, control characters and oversized input`() {
        assertNotNull(CommandValidator.validate("   "))
        assertNotNull(CommandValidator.validate("echo a\u0000b"))
        assertNotNull(CommandValidator.validate("x".repeat(513)))
    }

    @Test
    fun `rejects dangerous patterns`() {
        assertNotNull(CommandValidator.validate("rm -rf /"))
        assertNotNull(CommandValidator.validate("mkfs.ext4 /dev/sda1"))
        assertNotNull(CommandValidator.validate("dd if=/dev/zero of=/dev/sda"))
        assertNotNull(CommandValidator.validate("sudo reboot"))
        assertNotNull(CommandValidator.validate("echo > /dev/sda"))
    }

    @Test
    fun `never allows killing the tmux session as a restart`() {
        assertNotNull(CommandValidator.validate("tmux kill-session -t bot"))
        assertNotNull(CommandValidator.validate("tmux kill-server"))
        assertNull(CommandValidator.validate("tmux send-keys -t bot C-c"))
    }

    @Test
    fun `flags destructive commands for confirmation`() {
        assertTrue(CommandValidator.isDestructive("systemctl stop vea"))
        assertTrue(CommandValidator.isDestructive("pm2 restart vea"))
        assertFalse(CommandValidator.isDestructive("systemctl status vea"))
    }

    @Test
    fun `names validation rejects metacharacters`() {
        assertTrue(Names.isValid("vea_1.2"))
        assertFalse(Names.isValid("bot; rm -rf"))
        assertFalse(Names.isValid("a b"))
        assertEquals("'a'\\''b'", Names.quote("a'b"))
    }

    @Test
    fun `ssh state maps to independent status rows`() {
        assertEquals(StatusValue.OK, StatusFormatter.fromSshState(SshState.Connected).value)
        assertEquals(StatusValue.DOWN, StatusFormatter.fromSshState(SshState.Disconnected).value)
        assertEquals(StatusValue.UNKNOWN, StatusFormatter.fromSshState(SshState.HostKeyConfirmationRequired).value)
        assertEquals(StatusValue.DOWN, StatusFormatter.fromSshState(SshState.Failed("nope")).value)
    }

    @Test
    fun `unconfigured probe stays unknown not fake ok`() {
        assertEquals(StatusValue.UNKNOWN, StatusFormatter.fromExit(false, null, "").value)
        assertEquals(StatusValue.OK, StatusFormatter.fromExit(true, 0, "").value)
        assertEquals(StatusValue.DOWN, StatusFormatter.fromExit(true, 3, "not running").value)
        assertEquals(StatusValue.UNKNOWN, StatusFormatter.fromExit(true, null, "").value)
    }
}
