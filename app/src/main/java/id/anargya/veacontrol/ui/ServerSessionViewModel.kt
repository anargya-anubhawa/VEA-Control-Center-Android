package id.anargya.veacontrol.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.anargya.veacontrol.core.security.EncryptedCredentialStore
import id.anargya.veacontrol.data.ProfileRepository
import id.anargya.veacontrol.data.ServerProfile
import kotlinx.coroutines.launch

/**
 * Shared UI state: saved profiles, the active server, and its credentials.
 * Persistence stays in the tested repositories; this only coordinates screens.
 */
class ServerSessionViewModel(
    private val profiles: ProfileRepository,
    private val credentials: EncryptedCredentialStore
) : ViewModel() {
    val profileList = mutableStateListOf<ServerProfile>()

    var activeProfileId by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    init {
        reload()
        activeProfileId = profileList.firstOrNull()?.id
    }

    val activeProfile: ServerProfile?
        get() = profileList.firstOrNull { it.id == activeProfileId }

    fun selectServer(id: String) {
        activeProfileId = id
    }

    fun reload() {
        profileList.clear()
        profileList.addAll(profiles.load())
    }

    fun passwordFor(profile: ServerProfile?): String? =
        profile?.credentialRef?.let { ref -> runCatching { credentials.get(ref) }.getOrNull() }

    fun saveProfile(profile: ServerProfile): Boolean = runCatching {
        val previous = profileList.firstOrNull { it.id == profile.id }?.credentialRef
        val updated = profileList.toMutableList().apply {
            val index = indexOfFirst { it.id == profile.id }
            if (index >= 0) this[index] = profile else add(profile)
        }
        profiles.save(updated)
        if (previous != null && previous != profile.credentialRef) {
            runCatching { credentials.remove(previous) }
        }
        reload()
        if (activeProfileId == null) activeProfileId = profile.id
        true
    }.getOrElse { message = it.message ?: "Could not save profile."; false }

    fun setFingerprint(profile: ServerProfile, fingerprint: String): Boolean = runCatching {
        val updated = profileList.toMutableList().apply {
            val index = indexOfFirst { it.id == profile.id }
            if (index >= 0) this[index] = this[index].copy(hostKeyFingerprint = fingerprint)
        }
        profiles.save(updated)
        reload()
        true
    }.getOrElse { message = it.message ?: "Could not save fingerprint."; false }

    fun deleteProfile(profile: ServerProfile): Boolean = runCatching {
        val updated = profileList.filterNot { it.id == profile.id }
        profiles.save(updated)
        profile.credentialRef?.let { runCatching { credentials.remove(it) } }
        reload()
        if (activeProfileId == profile.id) activeProfileId = profileList.firstOrNull()?.id
        true
    }.getOrElse { message = it.message ?: "Could not delete profile."; false }

    fun storeCredential(reference: String, secret: String): Result<Unit> =
        runCatching { credentials.put(reference, secret) }

    fun clearMessage() {
        message = null
    }
}
