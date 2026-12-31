package com.mindera.alfie.feature.account.signin.hosted

import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the platform's page sent back on the sign-in callback link. Either may be missing: the link can be
 * opened by hand, or the platform can send an error instead.
 */
data class HostedSignInCallback(val code: String?, val state: String?) {

    // The code signs the Customer in once: a log line or crash report mustn't print it.
    override fun toString(): String = "HostedSignInCallback(code=${code?.let { "redacted" }}, state=$state)"
}

/**
 * The sign-in callback the App Link brought back, held until sign-in takes it. The link's activity hands it
 * over before the app resumes, so sign-in can tell a page that came back from one the Shopper closed.
 */
@Singleton
class HostedSignInReturns @Inject constructor() {

    private val latest = AtomicReference<HostedSignInCallback?>(null)

    /** A later callback replaces one not taken yet. */
    fun receive(callback: HostedSignInCallback) = latest.set(callback)

    /** The callback, at most once. */
    fun take(): HostedSignInCallback? = latest.getAndSet(null)
}
