package id.anargya.veacontrol.core.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

class AnsiStreamTest {
    private fun feedAll(stream: AnsiStream, text: String): List<String> {
        stream.feed(text.toByteArray(Charsets.UTF_8))
        return stream.snapshot()
    }

    @Test
    fun `strips color CSI sequences`() {
        val out = feedAll(AnsiStream(), "\u001b[31mred\u001b[0m\n")
        assertEquals(listOf("red"), out)
    }

    @Test
    fun `carriage return overwrites current line`() {
        val out = feedAll(AnsiStream(), "progress 10%\rprogress 99%\n")
        assertEquals(listOf("progress 99%"), out)
    }

    @Test
    fun `osc title sequence is dropped`() {
        val out = feedAll(AnsiStream(), "\u001b]0;title\u0007hello\n")
        assertEquals(listOf("hello"), out)
    }

    @Test
    fun `backspace removes previous char`() {
        val out = feedAll(AnsiStream(), "abc\bX\n")
        assertEquals(listOf("abX"), out)
    }

    @Test
    fun `utf8 split across chunks is not corrupted`() {
        val stream = AnsiStream()
        val bytes = "héllo\n".toByteArray(Charsets.UTF_8)
        stream.feed(bytes.copyOfRange(0, 2))
        stream.feed(bytes.copyOfRange(2, bytes.size))
        // A completed fragment may flush at a chunk boundary, but the multibyte char must survive.
        assertEquals("héllo", stream.snapshot().joinToString(""))
    }
}
