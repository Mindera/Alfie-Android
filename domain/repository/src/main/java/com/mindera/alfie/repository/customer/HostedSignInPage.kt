package com.mindera.alfie.repository.customer

/**
 * A Hosted sign-in the BFF has started: the platform's page to open, and the `state` the page's callback
 * must carry back. A callback with any other `state` didn't come from this sign-in.
 */
data class HostedSignInPage(val url: String, val state: String)
