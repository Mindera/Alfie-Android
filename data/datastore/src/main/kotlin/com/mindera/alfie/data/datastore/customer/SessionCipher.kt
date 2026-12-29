package com.mindera.alfie.data.datastore.customer

/** Encrypts the customer session file. Its key never leaves the device. */
internal interface SessionCipher {

    fun encrypt(plaintext: ByteArray): ByteArray

    /** Throws when [ciphertext] wasn't made by [encrypt] with this device's key. */
    fun decrypt(ciphertext: ByteArray): ByteArray
}
