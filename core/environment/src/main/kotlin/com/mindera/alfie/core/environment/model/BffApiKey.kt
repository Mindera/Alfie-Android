package com.mindera.alfie.core.environment.model

/**
 * The BFF API key the app sends to a BFF, which takes the calling channel from it. Comes from build
 * config, never from source control (see the README, "BFF API key").
 *
 * [toString] never shows the value, so logging an [Environment] doesn't leak the key.
 */
@JvmInline
value class BffApiKey(val value: String) {

    /** False when the build has no key for this environment: the app then sends none. */
    val isConfigured: Boolean get() = value.isNotBlank()

    override fun toString(): String = if (isConfigured) "BffApiKey(redacted)" else "BffApiKey(none)"

    companion object {
        /** No key: only a BFF started with `AUTH_DISABLED=true` accepts the app's requests. */
        val None = BffApiKey("")
    }
}
