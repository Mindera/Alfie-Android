package com.mindera.alfie.feature.account

import com.mindera.alfie.repository.customer.CustomerSession
import com.mindera.alfie.repository.customer.CustomerSessionRepository
import com.mindera.alfie.repository.customer.HostedSignInPage
import com.mindera.alfie.repository.customer.SignInMethod
import com.mindera.alfie.repository.result.ErrorResult
import com.mindera.alfie.repository.result.RepositoryResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/** A customer session that signs in whoever it's told to, or fails as it's told to. */
internal class FakeCustomerSessionRepository : CustomerSessionRepository {

    val session = MutableStateFlow<CustomerSession>(CustomerSession.SignedOut)

    var signInMethod: RepositoryResult<SignInMethod> = RepositoryResult.Success(SignInMethod.PASSWORD)
    var signInMethodCalls = 0

    /** Null signs in as [signedInName]. */
    var signInError: ErrorResult? = null
    var signedInName = "Casey"
    val signInCalls = mutableListOf<Pair<String, String>>()

    /** When set, sign-in waits for it, so a test can see the form while signing in. */
    var signInGate: CompletableDeferred<Unit>? = null

    override fun getSession(): Flow<CustomerSession> = session

    val signInExpiries = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun getSignInExpiries(): Flow<Unit> = signInExpiries

    override suspend fun getSignInMethod(): RepositoryResult<SignInMethod> {
        signInMethodCalls++
        return signInMethod
    }

    override suspend fun signInWithPassword(email: String, password: String): RepositoryResult<Unit> {
        signInCalls += email to password
        signInGate?.await()
        signInError?.let { return RepositoryResult.Error(it) }
        session.value = CustomerSession.SignedIn(displayName = signedInName)
        return RepositoryResult.Success(Unit)
    }

    var hostedPage: RepositoryResult<HostedSignInPage> =
        RepositoryResult.Success(HostedSignInPage(url = "https://shopify.com/authentication/1/oauth/authorize", state = "hosted-state"))
    var hostedStartCalls = 0

    override suspend fun startHostedSignIn(): RepositoryResult<HostedSignInPage> {
        hostedStartCalls++
        return hostedPage
    }

    /** Null signs in as [signedInName]. */
    var hostedCompleteError: ErrorResult? = null
    val hostedCompleteCalls = mutableListOf<Pair<String, String>>()

    override suspend fun completeHostedSignIn(code: String, state: String): RepositoryResult<Unit> {
        hostedCompleteCalls += code to state
        hostedCompleteError?.let { return RepositoryResult.Error(it) }
        session.value = CustomerSession.SignedIn(displayName = signedInName)
        return RepositoryResult.Success(Unit)
    }

    var signOutCalls = 0

    override suspend fun signOut() {
        signOutCalls++
        session.value = CustomerSession.SignedOut
    }
}
