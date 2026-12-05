package com.example.core.common

import android.util.Log

/**
 * Redacts sensitive credentials, passphrases, session cookies, and tokens before logging.
 */
object SecureLogger {
    private val sensitivePatterns = listOf(
        Regex("(?i)Bearer\\s+[A-Za-z0-9._-]+"),
        Regex("(?i)Basic\\s+[A-Za-z0-9+/=]+"),
        Regex("(?i)(password|passphrase|psk|token|secret|cookie|authorization|session|key)\\s*[:=]\\s*[^\\s,;]+")
    )

    fun sanitize(message: String): String {
        var sanitized = message
        for (pattern in sensitivePatterns) {
            sanitized = pattern.replace(sanitized) { match ->
                val prefix = match.value.substringBefore('=', match.value.substringBefore(':', ""))
                if (prefix.isNotEmpty() && prefix.length < match.value.length) {
                    "$prefix=[REDACTED]"
                } else {
                    "[REDACTED]"
                }
            }
        }
        return sanitized
    }

    fun d(tag: String, message: String) {
        runCatching { Log.d(tag, sanitize(message)) }
    }

    fun w(tag: String, message: String) {
        runCatching { Log.w(tag, sanitize(message)) }
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        val safeMsg = sanitize(message)
        runCatching {
            if (throwable != null) {
                Log.e(tag, "$safeMsg (${throwable.javaClass.simpleName})")
            } else {
                Log.e(tag, safeMsg)
            }
        }
    }
}
