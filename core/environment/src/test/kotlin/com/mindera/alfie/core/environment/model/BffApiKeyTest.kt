package com.mindera.alfie.core.environment.model

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class BffApiKeyTest {

    // Environments are data classes, so a log line or crash report that prints one prints its key.
    @Test
    fun `WHEN an environment is printed THEN its API key is not`() {
        val environment = Environment.Prod(graphQLUrl = "https://bff", webUrl = "https://web", apiKey = BffApiKey(KEY))

        val printed = environment.toString()

        assertFalse(printed.contains(KEY), printed)
        assertTrue(printed.contains("BffApiKey(redacted)"), printed)
    }

    @Test
    fun `WHEN no key is configured THEN it prints as none`() {
        assertEquals("BffApiKey(none)", BffApiKey.None.toString())
    }

    @Test
    fun `WHEN the key is blank THEN it is not configured`() {
        assertFalse(BffApiKey(" ").isConfigured)
        assertTrue(BffApiKey(KEY).isConfigured)
    }

    private companion object {
        const val KEY = "8f3e1c2a-test-key"
    }
}
