package id.anargya.veacontrol.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One saved server profile. Scalar columns are first-class; nested config (console, logs,
 * status, actions) is stored as serialized JSON text so the shape can evolve without a
 * Room migration for each change. Replaces the v1 single-row Base64 blob.
 */
@Entity(tableName = "server_profiles")
data class ServerProfileEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val host: String,
    val port: Int,
    val username: String,
    val authMethod: String,
    val credentialRef: String?,
    /** Serialized config (console/logs/status/actions), see [ProfileConfigCodec]. */
    val configJson: String,
    /** Pinned host key SHA256, mirrored here for quick display; authoritative in HostKeyPin. */
    val hostKeyFingerprint: String?
)

/** Host-key pin, kept separate from the profile so changing it is an explicit operation. */
@Entity(tableName = "host_key_pins")
data class HostKeyPinEntity(
    @PrimaryKey val profileId: String,
    val sha256Fingerprint: String,
    val pinnedAtMillis: Long
)

/** Local audit trail of actions (no secrets). Shown on Beranda and the history screen. */
@Entity(tableName = "action_history")
data class ActionHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: String,
    val profileName: String,
    val action: String,
    val success: Boolean,
    val durationMs: Long,
    val timestampMillis: Long
)

/** Saved shell/eval snippet for the Alat tab. */
@Entity(tableName = "snippets")
data class SnippetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val kind: String, // "shell" | "eval"
    val body: String,
    val createdAtMillis: Long
)
