package com.mindera.alfie.data.datastore.customer

/**
 * The signed-in Customer's session as this device keeps it.
 *
 * @property token what the app sends as `Authorization: Bearer <token>` while signed in.
 * @property expiresAt when the session, and so the token, ends. ISO 8601 UTC, as the BFF sent it.
 * @property displayName the Customer's first name, or their email when they have none.
 * @property bffUrl the GraphQL URL of the BFF that issued the token. Another BFF doesn't know it.
 */
data class StoredCustomerSession(
    val token: String,
    val expiresAt: String,
    val displayName: String,
    val bffUrl: String
) {
    // A log line or crash report that prints the session mustn't print the token.
    override fun toString(): String = "StoredCustomerSession(token=redacted, expiresAt=$expiresAt, bffUrl=$bffUrl)"
}
