package id.anargya.veacontrol.core.ssh

import id.anargya.veacontrol.data.ServerProfile

fun isValidHostFingerprint(fingerprint: String): Boolean =
    fingerprint.matches(Regex("SHA256:[A-Za-z0-9+/]{43}"))

internal fun String.toFingerprintBytes(): ByteArray {
    require(isValidHostFingerprint(this)) { "Invalid OpenSSH SHA256 fingerprint." }
    return java.util.Base64.getDecoder().decode(removePrefix("SHA256:"))
}

internal fun ServerProfile.hostKeyMatches(fingerprint: String): Boolean =
    hostKeyFingerprint != null && hostKeyFingerprint.toFingerprintBytes()
        .contentEquals(fingerprint.toFingerprintBytes())

/** Thrown by the SSH adapter when the server key was never confirmed by the user. */
class HostKeyNotPinnedException(val fingerprint: String) :
    IllegalStateException("Host key is not pinned yet. Confirm fingerprint $fingerprint.")

/** Thrown when the server presented a key that differs from the pinned fingerprint. */
class HostKeyMismatchException : IllegalStateException("SSH host key changed since it was pinned.")
