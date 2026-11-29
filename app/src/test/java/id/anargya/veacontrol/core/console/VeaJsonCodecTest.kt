package id.anargya.veacontrol.core.console

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/** Fixtures are copied verbatim from the VEA bot's lib/control-server.js responses. */
class VeaJsonCodecTest {
    private fun buffer(text: String) = ByteArrayOutputStream().apply { write(text.toByteArray()) }

    @Test
    fun `splits newline-delimited lines and keeps the remainder`() {
        val stream = buffer("{\"a\":1}\n{\"b\":2}\n{\"c\":")
        assertEquals("{\"a\":1}", VeaJsonCodec.takeLine(stream))
        assertEquals("{\"b\":2}", VeaJsonCodec.takeLine(stream))
        assertNull(VeaJsonCodec.takeLine(stream))
        assertEquals("{\"c\":", String(stream.toByteArray()))
    }

    @Test
    fun `decodes hello and log events`() {
        val hello = VeaJsonCodec.decode("""{"event":"hello","bot":"VEA","version":"1.0.0"}""")
        assertEquals(VeaEvent.Hello("VEA", "1.0.0"), hello)

        val log = VeaJsonCodec.decode("""{"event":"log","entry":{"tag":"INFO","message":"bot started"}}""")
        assertEquals(VeaEvent.Log("INFO", "bot started"), log)
    }

    @Test
    fun `decodes incoming and broadcast progress`() {
        val incoming = VeaJsonCodec.decode(
            """{"event":"incoming","message":{"chat":"g@g.us","pushName":"Alice","body":"hi","fromMe":false}}"""
        )
        assertEquals(VeaEvent.Incoming("Alice", "hi", false), incoming)

        val progress = VeaJsonCodec.decode("""{"event":"broadcast-progress","jid":"1@g.us","ok":true,"sent":2,"failed":0}""")
        assertEquals(VeaEvent.BroadcastProgress("1@g.us", true, 2, 0), progress)
    }

    @Test
    fun `decodes replies by id`() {
        val reply = VeaJsonCodec.decode("""{"id":7,"ok":true,"status":{"connected":true}}""")
        assertTrue(reply is VeaEvent.Reply)
        assertEquals(7, (reply as VeaEvent.Reply).id)
    }

    @Test
    fun `bridge-ready line is ignored and garbage returns null`() {
        assertNull(VeaJsonCodec.decode("""{"event":"bridge-ready"}"""))
        assertNull(VeaJsonCodec.decode("not json"))
        assertNull(VeaJsonCodec.decode(""))
    }

    @Test
    fun `status fixture from control-server parses`() {
        val reply = JSONObject(
            """{"id":1,"ok":true,"status":{"connected":true,"uptime":120000,"ping":42,"memory":268435456,"groups":3,"bot":"VEA","time":1}}"""
        )
        val status = VeaJsonCodec.status(reply)
        assertTrue(status.connected)
        assertEquals(120_000L, status.uptimeMs)
        assertEquals(42L, status.pingMs)
        assertEquals(256L, status.memoryBytes / (1024 * 1024))
        assertEquals(3, status.groups)
    }

    @Test
    fun `targets fixture from control-utils parses, alias null becomes null`() {
        val reply = JSONObject(
            """{"id":2,"ok":true,"targets":[{"jid":"a@g.us","name":"Alpha","alias":null,"registered":true},{"jid":"b@s.whatsapp.net","name":"Bob","registered":false}]}"""
        )
        val targets = VeaJsonCodec.targets(reply)
        assertEquals(2, targets.size)
        assertEquals("Alpha", targets[0].name)
        assertNull(targets[0].alias)
        assertTrue(targets[0].registered)
        assertNull(targets[1].alias)
    }

    @Test
    fun `status without ping reports null not zero`() {
        val status = VeaJsonCodec.status(JSONObject("""{"status":{"connected":true,"ping":null}}"""))
        assertNull(status.pingMs)
    }

    @Test
    fun `quote escapes single quotes for the argv`() {
        assertEquals("'/tmp/a'\\''b.sock'", VeaJsonCodec.quote("/tmp/a'b.sock"))
    }
}
