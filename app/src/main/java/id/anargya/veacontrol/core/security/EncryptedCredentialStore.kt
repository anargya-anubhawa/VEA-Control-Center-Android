package id.anargya.veacontrol.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class EncryptedCredentialStore(context: Context) {
    private val preferences = context.getSharedPreferences("encrypted_credentials", Context.MODE_PRIVATE)
    private val keyAlias = "veacontrol.credentials.v1"

    /**
     * Aliases from before the VEA rename. Tried only when the current alias does not
     * exist, so credentials saved by an older build keep decrypting and are then
     * re-encrypted under [keyAlias] on the next write.
     */
    private val legacyKeyAliases = listOf("gxidremote.credentials.v1")

    @Synchronized
    fun put(reference: String, secret: String) {
        require(reference.isNotBlank())
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        cipher.updateAAD(reference.toByteArray(Charsets.UTF_8))
        val encrypted = cipher.doFinal(secret.toByteArray(Charsets.UTF_8))
        val value = Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)
        check(preferences.edit().putString(reference, value).commit())
    }

    @Synchronized
    fun get(reference: String): String? {
        val value = preferences.getString(reference, null) ?: return null
        val packed = Base64.decode(value, Base64.NO_WRAP)
        require(packed.size > IV_LENGTH) { "Encrypted credential is invalid." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_BITS, packed, 0, IV_LENGTH))
        cipher.updateAAD(reference.toByteArray(Charsets.UTF_8))
        return cipher.doFinal(packed, IV_LENGTH, packed.size - IV_LENGTH).toString(Charsets.UTF_8)
    }

    @Synchronized
    fun remove(reference: String) {
        check(preferences.edit().remove(reference).commit())
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        // Upgrade path: an older build stored the AES key under the pre-rename alias.
        for (legacy in legacyKeyAliases) {
            (keyStore.getKey(legacy, null) as? SecretKey)?.let { return it }
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val IV_LENGTH = 12
        const val TAG_BITS = 128
    }
}
