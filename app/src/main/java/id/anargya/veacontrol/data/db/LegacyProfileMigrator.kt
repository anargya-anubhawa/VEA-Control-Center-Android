package id.anargya.veacontrol.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Base64
import id.anargya.veacontrol.data.ProfileRepository
import org.json.JSONArray

/**
 * One-time import of the v1 profile store into Room.
 *
 * v1 kept all profiles as one Base64 JSON array in `server_profiles.db` (table `profiles`,
 * row id=1) plus a `credentials` table mapping profile_id → credentialRef. The credential
 * secret itself lives in the encrypted store, so only the reference needs copying.
 *
 * Migration is idempotent: it runs only when Room is empty AND the legacy file exists, and
 * records completion in a marker preference so a deleted legacy row is never resurrected.
 */
class LegacyProfileMigrator(
    private val context: Context,
    private val profileDao: ProfileDao,
    private val hostKeyPinDao: HostKeyPinDao
) {
    private val prefs get() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    suspend fun migrateIfNeeded() {
        if (prefs.getBoolean(KEY_DONE, false)) return
        if (profileDao.count() > 0) {
            prefs.edit().putBoolean(KEY_DONE, true).apply()
            return
        }
        val legacy = readLegacy() ?: run {
            prefs.edit().putBoolean(KEY_DONE, true).apply()
            return
        }
        profileDao.upsertAll(legacy.profiles)
        legacy.pins.forEach { hostKeyPinDao.upsert(it) }
        prefs.edit().putBoolean(KEY_DONE, true).apply()
    }

    private data class Result(val profiles: List<ServerProfileEntity>, val pins: List<HostKeyPinEntity>)

    private fun readLegacy(): Result? {
        val dir = context.getDatabasePath("server_profiles.db")
        if (!dir.exists()) return null
        val db = runCatching {
            SQLiteDatabase.openDatabase(dir.path, null, SQLiteDatabase.OPEN_READONLY)
        }.getOrNull() ?: return null
        return try {
            val references = mutableMapOf<String, String>()
            if (tableExists(db, "credentials")) {
                db.rawQuery("SELECT profile_id, reference FROM credentials", null).use { c ->
                    while (c.moveToNext()) references[c.getString(0)] = c.getString(1)
                }
            }
            val stored = db.rawQuery("SELECT json FROM profiles WHERE id = 1", null).use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: return null
            val decoded = decodeStored(stored) ?: return null
            val array = runCatching { JSONArray(decoded) }.getOrNull() ?: return null
            val profiles = mutableListOf<ServerProfileEntity>()
            val pins = mutableListOf<HostKeyPinEntity>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").ifBlank { "legacy-$i" }
                val ref = references[id] ?: obj.optString("credentialRef").ifBlank { null }
                val profile = ProfileRepository.parseLegacyProfile(obj, ref) ?: continue
                profiles.add(ProfileConfigCodec.toEntity(profile))
                profile.hostKeyFingerprint?.let {
                    pins.add(HostKeyPinEntity(id, it, System.currentTimeMillis()))
                }
            }
            Result(profiles, pins)
        } finally {
            db.close()
        }
    }

    private fun tableExists(db: SQLiteDatabase, name: String): Boolean =
        db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name=?", arrayOf(name))
            .use { it.moveToFirst() }

    /** Stored v1 payloads are Base64; tolerate legacy plain-JSON rows. */
    private fun decodeStored(stored: String): String? {
        val decoded = runCatching {
            String(Base64.decode(stored, Base64.NO_WRAP), Charsets.UTF_8)
        }.getOrNull()
        if (decoded != null && decoded.trimStart().startsWith("[")) return decoded
        return if (stored.trimStart().startsWith("[")) stored else null
    }

    private companion object {
        const val PREFS = "vea_migration"
        const val KEY_DONE = "legacy_profile_import_done"
    }
}
