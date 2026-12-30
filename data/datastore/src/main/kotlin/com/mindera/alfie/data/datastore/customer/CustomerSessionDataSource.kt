package com.mindera.alfie.data.datastore.customer

/** Keeps the signed-in Customer's session across launches, encrypted with a Keystore key. */
interface CustomerSessionDataSource {

    /** The stored session, or null when signed out. */
    suspend fun getSession(): StoredCustomerSession?

    suspend fun setSession(session: StoredCustomerSession)

    suspend fun clearSession()
}
