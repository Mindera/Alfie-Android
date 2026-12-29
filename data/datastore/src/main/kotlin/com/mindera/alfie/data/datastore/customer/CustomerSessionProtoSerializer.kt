package com.mindera.alfie.data.datastore.customer

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.google.protobuf.InvalidProtocolBufferException
import com.mindera.alfie.data.datastore.CustomerSessionProto
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException

/**
 * Writes the customer session encrypted, never as plain proto. A file that doesn't decrypt, such as
 * one restored on another device, is corrupt: the corruption handler then starts signed out.
 */
internal class CustomerSessionProtoSerializer(private val cipher: SessionCipher) : Serializer<CustomerSessionProto> {

    override val defaultValue: CustomerSessionProto = CustomerSessionProto.getDefaultInstance()

    override suspend fun readFrom(input: InputStream): CustomerSessionProto {
        val bytes = input.readBytes()
        if (bytes.isEmpty()) return defaultValue
        return try {
            CustomerSessionProto.parseFrom(cipher.decrypt(bytes))
        } catch (exception: GeneralSecurityException) {
            throw CorruptionException("Cannot decrypt the customer session.", exception)
        } catch (exception: IllegalArgumentException) {
            throw CorruptionException("Cannot decrypt the customer session.", exception)
        } catch (exception: InvalidProtocolBufferException) {
            throw CorruptionException("Cannot read the customer session.", exception)
        }
    }

    override suspend fun writeTo(t: CustomerSessionProto, output: OutputStream) {
        output.write(cipher.encrypt(t.toByteArray()))
    }
}
