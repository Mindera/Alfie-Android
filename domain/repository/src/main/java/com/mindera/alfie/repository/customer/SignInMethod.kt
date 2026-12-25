package com.mindera.alfie.repository.customer

/** How the platform lets a Shopper sign in. The platform decides, not the Shopper. */
enum class SignInMethod {

    /** An email and password typed into the app's own screen. */
    PASSWORD,

    /** The platform's own page, opened in an in-app browser. */
    HOSTED
}
