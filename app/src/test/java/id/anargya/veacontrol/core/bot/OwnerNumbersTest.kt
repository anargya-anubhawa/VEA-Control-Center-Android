package id.anargya.veacontrol.core.bot

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class OwnerNumbersTest {
    private fun entries(vararg pairs: Pair<String, String>) = JSONArray().apply {
        pairs.forEach { (k, v) -> put(JSONObject().put("key", k).put("value", v)) }
    }

    @Test
    fun splitsCommaSeparatedOwners() {
        assertEquals(
            listOf("628111", "628222", "628333"),
            BotStatsRepository.splitOwnerNumbers("628111,628222,+628333")
        )
    }

    @Test
    fun ignoresBlankOwnerValue() {
        assertEquals(emptyList<String>(), BotStatsRepository.splitOwnerNumbers("  ,  "))
    }
}

class OwnerEntriesTest {
    private fun entries(vararg pairs: Pair<String, String>) = JSONArray().apply {
        pairs.forEach { (k, v) -> put(JSONObject().put("key", k).put("value", v)) }
    }

    @Test
    fun readsOwnerNumberKeyOnly() {
        assertEquals(
            listOf("628111", "628222"),
            BotStatsRepository.ownerNumbers(entries("BOT_NUMBER" to "628999", "OWNER_NUMBER" to "628111,628222"))
        )
    }

    @Test
    fun fallsBackToOwnerNumbersKey() {
        assertEquals(listOf("628777"), BotStatsRepository.ownerNumbers(entries("OWNER_NUMBERS" to "628777")))
    }

    @Test
    fun maskedValueIsSkipped() {
        assertEquals(emptyList<String>(), BotStatsRepository.ownerNumbers(entries("OWNER_NUMBER" to "********")))
    }
}
