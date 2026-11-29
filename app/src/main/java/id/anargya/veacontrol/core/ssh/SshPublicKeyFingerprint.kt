package id.anargya.veacontrol.core.ssh

import net.schmizz.sshj.common.Buffer
import net.schmizz.sshj.common.KeyType
import java.security.MessageDigest
import java.security.PublicKey
import java.util.Base64

/**
 * OpenSSH-compatible `SHA256:` fingerprint of an SSH public key.
 *
 * Hashes the SSH wire encoding (RFC 4253 §6.6) — the same bytes `ssh-keygen -lf` hashes —
 * NOT the X.509 encoding from [PublicKey.getEncoded], which produces fingerprints that no
 * OpenSSH tool would ever show. This matters because a wrong value would silently prevent
 * every host key from matching a user-provided pin.
 */
internal fun PublicKey.sha256Fingerprint(): String {
    val type = KeyType.fromKey(this)
    require(type != KeyType.UNKNOWN) { "Unsupported SSH public key type." }
    val buffer = Buffer.PlainBuffer()
    type.putPubKeyIntoBuffer(this, buffer)
    val digest = MessageDigest.getInstance("SHA-256").digest(buffer.compactData)
    return "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(digest)
}
