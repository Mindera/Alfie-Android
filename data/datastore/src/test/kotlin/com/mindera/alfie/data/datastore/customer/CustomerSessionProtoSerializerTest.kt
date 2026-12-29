package com.mindera.alfie.data.datastore.customer

import androidx.datastore.core.CorruptionException
import com.mindera.alfie.data.datastore.CustomerSessionProto
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.crypto.AEADBadTagException
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class CustomerSessionProtoSerializerTest {

    private val serializer = CustomerSessionProtoSerializer(cipher = FakeCipher())

    private val session = CustomerSessionProto.newBuilder()
        .setToken(TOKEN)
        .setExpiresAt("2026-12-31T00:00:00Z")
        .setDisplayName("Casey")
        .setBffUrl("http://10.0.2.2:4000/graphql")
        .build()

    @Test
    fun `writeTo and readFrom - round-trip the session`() = runTest {
        val output = ByteArrayOutputStream()

        serializer.writeTo(session, output)

        assertEquals(session, serializer.readFrom(ByteArrayInputStream(output.toByteArray())))
    }

    @Test
    fun `writeTo - never writes the token in the clear`() = runTest {
        val output = ByteArrayOutputStream()

        serializer.writeTo(session, output)

        assertFalse(String(output.toByteArray(), Charsets.ISO_8859_1).contains(TOKEN))
    }

    // A file restored on another device can't be decrypted there: the Shopper starts signed out.
    @Test
    fun `readFrom - fails as corrupt when the file doesn't decrypt`() = runTest {
        assertThrows<CorruptionException> {
            serializer.readFrom(ByteArrayInputStream(session.toByteArray()))
        }
    }

    @Test
    fun `readFrom - an empty file is signed out`() = runTest {
        assertEquals(serializer.defaultValue, serializer.readFrom(ByteArrayInputStream(byteArrayOf())))
    }

    /** Flips every byte and prefixes a marker, so the output never holds the plaintext and a foreign file fails. */
    private class FakeCipher : SessionCipher {
        override fun encrypt(plaintext: ByteArray): ByteArray =
            byteArrayOf(MARKER) + ByteArray(plaintext.size) { flip(plaintext[it]) }

        override fun decrypt(ciphertext: ByteArray): ByteArray {
            if (ciphertext.firstOrNull() != MARKER) throw AEADBadTagException("Not ours")
            return ByteArray(ciphertext.size - 1) { flip(ciphertext[it + 1]) }
        }

        private fun flip(byte: Byte): Byte = (byte.toInt() xor FLIP_MASK).toByte()
    }

    private companion object {
        const val TOKEN = "customer-token"
        const val MARKER: Byte = 0x7F
        const val FLIP_MASK = 0xFF
    }
}
