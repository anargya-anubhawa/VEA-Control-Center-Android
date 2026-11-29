package id.anargya.veacontrol.core.security

/**
 * Strips known secrets from text before it can reach errors, UI status, or logs.
 * Prefer [redactAll]: build the redaction set from the actual secrets in scope.
 */
object SecretRedactor {
    /** Secrets shorter than this are ignored, so "a" from a typo does not blank the UI. */
    private const val MIN_LENGTH = 4

    const val PLACEHOLDER = "***"

    fun redact(text: String, secrets: Collection<String>): String {
        if (text.isEmpty()) return text
        var result = text
        for (secret in secrets) {
            if (secret.length < MIN_LENGTH) continue
            result = result.replace(secret, PLACEHOLDER)
        }
        return result
    }
}

fun redactAll(text: String, vararg secrets: String?): String =
    SecretRedactor.redact(text, secrets.filterNotNull())
