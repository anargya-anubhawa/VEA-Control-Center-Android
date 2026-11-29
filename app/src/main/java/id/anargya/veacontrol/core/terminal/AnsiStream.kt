package id.anargya.veacontrol.core.terminal

/**
 * Turns a raw PTY byte stream into displayable lines.
 *
 * Strips ANSI/VT escape sequences (CSI `ESC [`, OSC `ESC ]…BEL`, single-char `ESC x`),
 * backspaces and stray control bytes, and honours `\r` by overwriting the current line
 * (so progress bars and prompts redraw instead of spamming). Characters are decoded as
 * UTF-8 across chunk boundaries.
 *
 * ponytail: line-oriented, not a screen. No cursor addressing / scroll regions.
 */
class AnsiStream(private val maxLines: Int = 4000) {
    private val lines = ArrayDeque<String>()
    private val current = StringBuilder()
    private val pending = StringBuilder() // holds a partial escape sequence across chunks
    private val decoder = Utf8Carry()
    private var lastWasCr = false

    /** Appended lines not yet consumed by the UI. */
    val newLines = ArrayDeque<String>()

    fun feed(bytes: ByteArray) {
        val text = decoder.decode(bytes)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                ch == '\u001b' -> {
                    i = consumeEscape(text, i)
                    continue
                }
                ch == '\r' -> current.setLength(0)
                ch == '\n' -> flushLine()
                ch == '\b' -> if (current.isNotEmpty()) current.setLength(current.length - 1)
                ch == '\t' -> current.append("    ")
                ch.isISOControl() -> Unit
                else -> current.append(ch)
            }
            i++
        }
        // Emit a completed fragment at end-of-chunk so the UI scrolls live.
        if (current.isNotEmpty()) {
            flushLine()
            lastWasCr = false
        }
    }

    private fun flushLine() {
        val line = current.toString()
        current.setLength(0)
        newLines.addLast(line)
        lines.addLast(line)
        while (lines.size > maxLines) lines.removeFirst()
    }

    fun snapshot(): List<String> = lines.toList()

    /** Consumes one escape sequence starting at [start] (an ESC). Returns next index. */
    private fun consumeEscape(text: String, start: Int): Int {
        val next = start + 1
        if (next >= text.length) return text.length
        return when (text[next]) {
            '[' -> {
                var j = next + 1
                while (j < text.length && text[j] !in '@'..'~') j++
                if (j < text.length) j + 1 else text.length
            }
            ']' -> {
                // OSC: terminated by BEL or ST (ESC \).
                var j = next + 1
                while (j < text.length) {
                    if (text[j] == '\u0007') return j + 1
                    if (text[j] == '\u001b' && j + 1 < text.length && text[j + 1] == '\\') return j + 2
                    j++
                }
                text.length
            }
            else -> minOf(next + 1, text.length)
        }
    }
}

/** Decodes UTF-8 while carrying an incomplete trailing multibyte sequence to the next call. */
internal class Utf8Carry {
    private var carry = ByteArray(0)

    fun decode(bytes: ByteArray): String {
        val data = if (carry.isEmpty()) bytes else carry + bytes
        var cut = data.size
        // Back up over at most 3 trailing continuation/lead bytes that need more input.
        var back = 0
        while (back < 4 && back < data.size) {
            val b = data[data.size - 1 - back].toInt() and 0xFF
            if (b and 0xC0 == 0x80) { back++; continue } // continuation byte
            val needed = when {
                b and 0x80 == 0x00 -> 1
                b and 0xE0 == 0xC0 -> 2
                b and 0xF0 == 0xE0 -> 3
                b and 0xF8 == 0xF0 -> 4
                else -> 1
            }
            if (back + 1 < needed) cut = data.size - 1 - back
            break
        }
        carry = if (cut < data.size) data.copyOfRange(cut, data.size) else ByteArray(0)
        return String(data, 0, cut, Charsets.UTF_8)
    }
}
