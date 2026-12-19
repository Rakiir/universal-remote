package io.github.rakiir.universalremote.core.log

/**
 * Removes secrets from text before it reaches any log. Diagnostic logs stay
 * on the device and are only written to a file the user explicitly chooses.
 */
object Redactor {
    private const val MASK = "[REDACTED]"

    private val patterns = listOf(
        Regex("""(?i)(authorization\s*[:=]\s*)(\S+(\s+\S+)?)"""),
        Regex("""(?i)\b(password|passwd|pwd|passphrase|token|access_token|auth_token|secret|api[_-]?key|pin|psk|credential)s?(\s*[=:]\s*|"\s*:\s*")([^\s",&;]+)"""),
        Regex("""(?i)(://)([^/\s:@]+):([^/\s@]+)@"""),
    )

    fun redact(text: String): String {
        var result = text
        result = patterns[0].replace(result) { "${it.groupValues[1]}$MASK" }
        result = patterns[1].replace(result) { "${it.groupValues[1]}${it.groupValues[2]}$MASK" }
        result = patterns[2].replace(result) { "${it.groupValues[1]}$MASK@" }
        return result
    }
}
