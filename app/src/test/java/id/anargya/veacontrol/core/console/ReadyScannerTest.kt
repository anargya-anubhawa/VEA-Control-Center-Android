package id.anargya.veacontrol.core.console

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadyScannerTest {
    private val marker = SocketProxyConsole.READY_MARKER

    private fun scan(vararg chunks: ByteArray): Pair<ByteArray, Boolean> = runBlocking {
        val queue = ArrayDeque(chunks.toList())
        val emitted = mutableListOf<Byte>()
        val found = ReadyScanner.streamUntilReady(
            read = { if (queue.isEmpty()) null else queue.removeFirst() },
            marker = marker,
            emit = { emitted.addAll(it.toList()) }
        )
        emitted.toByteArray() to found
    }

    @Test
    fun `detects marker and keeps surrounding payload`() {
        val (out, found) = scan("hello ".toByteArray() + marker + "world".toByteArray())
        assertTrue(found)
        assertEquals("hello world", out.decodeToString())
    }

    @Test
    fun `detects marker split across reads`() {
        val (out, found) = scan(marker.copyOfRange(0, 2), marker.copyOfRange(2, 7), marker.copyOfRange(7, marker.size))
        assertTrue(found)
        assertEquals(0, out.size)
    }

    @Test
    fun `emits data before and after a split marker`() {
        val (out, found) = scan(
            "abc".toByteArray() + marker.copyOfRange(0, 3),
            marker.copyOfRange(3, marker.size) + "tail".toByteArray()
        )
        assertTrue(found)
        assertEquals("abctail", out.decodeToString())
    }

    @Test
    fun `no marker means closed channel`() {
        val (out, found) = scan("plain output".toByteArray(), "\u001b]9;other".toByteArray())
        assertFalse(found)
        assertEquals("plain output\u001b]9;other", out.decodeToString())
    }

    @Test
    fun `partial marker prefix is held then released on close`() {
        val (out, found) = scan("x".toByteArray() + marker.copyOfRange(0, 4))
        assertFalse(found)
        assertArrayEquals("x".toByteArray() + marker.copyOfRange(0, 4), out)
    }

    @Test
    fun `hostile quote escaping in launch command`() {
        val console = SocketProxyConsole(NoopConnection, "node proxy.js", "/tmp/a'; rm -rf ~; '.sock")
        assertEquals("node proxy.js '/tmp/a'\\''; rm -rf ~; '\\''.sock'", console.launchCommand)
    }

    private object NoopConnection : id.anargya.veacontrol.core.ssh.SshConnection {
        override val state = kotlinx.coroutines.flow.MutableStateFlow<id.anargya.veacontrol.core.ssh.SshState>(
            id.anargya.veacontrol.core.ssh.SshState.Disconnected
        )
        override suspend fun connect() = Unit
        override suspend fun openExec(command: String) = error("unused")
        override suspend fun openShell(term: String, cols: Int, rows: Int) = error("unused")
        override suspend fun disconnect() = Unit
    }
}
