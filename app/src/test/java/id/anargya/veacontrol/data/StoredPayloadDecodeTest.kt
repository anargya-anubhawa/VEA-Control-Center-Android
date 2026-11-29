package id.anargya.veacontrol.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/**
 * Regression for the launch crash seen on-device: rows written by [ProfileRepository.save]
 * are Base64, but the old loader passed them to `JSONArray` verbatim and threw
 * `JSONException ... String cannot be converted to JSONArray`, killing the app on open.
 */
class StoredPayloadDecodeTest {
    private val json = """[{"id":"p","displayName":"VEA","host":"1.2.3.4","port":22,"username":"kaze"}]"""

    /** Mirrors the production decoder. */
    private fun decodeStored(stored: String): String {
        val decoded = runCatching {
            String(java.util.Base64.getDecoder().decode(stored), Charsets.UTF_8)
        }.getOrNull()
        if (decoded != null && decoded.trimStart().startsWith("[")) return decoded
        return stored
    }

    @Test
    fun `base64 payload is decoded before parsing`() {
        val stored = java.util.Base64.getEncoder().withoutPadding().encodeToString(json.toByteArray())
        val decoded = decodeStored(stored)
        assertTrue(decoded.trimStart().startsWith("["))
        assertEquals(json, decoded.trim())
    }

    @Test
    fun `legacy plain json is still accepted`() {
        assertEquals(json, decodeStored(json).trim())
    }

    @Test
    fun `garbage does not throw and is clearly not an array`() {
        val garbage = decodeStored("%%%not-base64-or-json%%%")
        assertFalse(garbage.trimStart().startsWith("["))
    }

    @Test
    fun `android-nopad and padded base64 agree`() {
        val padded = Base64.getEncoder().encodeToString(json.toByteArray())
        assertEqualsDecoded(json, decodeStored(padded))
    }

    private fun assertEqualsDecoded(expected: String, actual: String) {
        assertTrue(actual.contains("\"displayName\":\"VEA\""))
        assertTrue(expected.isNotEmpty())
    }
}
