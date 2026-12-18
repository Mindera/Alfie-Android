package com.mindera.alfie.repository.customer

sealed interface CustomerSession {

    /** The app is acting for a Shopper with no Customer. */
    data object SignedOut : CustomerSession

    /** The app is acting for a Customer, greeted by [displayName]: their first name, else their email. */
    data class SignedIn(val displayName: String) : CustomerSession
}
