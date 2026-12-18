package com.mindera.alfie.feature.account.signin

import app.cash.turbine.test
import com.mindera.alfie.core.test.CoroutineExtension
import com.mindera.alfie.feature.account.FakeCustomerSessionRepository
import com.mindera.alfie.feature.account.R
import com.mindera.alfie.feature.uievent.UIEvent
import com.mindera.alfie.feature.uievent.UIEventEmitterDelegate
import com.mindera.alfie.repository.customer.CustomerSession
import com.mindera.alfie.repository.customer.SignInMethod
import com.mindera.alfie.repository.result.ErrorResult
import com.mindera.alfie.repository.result.ErrorType
import com.mindera.alfie.repository.result.RepositoryResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import com.mindera.alfie.feature.R as FeatureR

@ExtendWith(CoroutineExtension::class)
class SignInViewModelTest {

    private val customerSession = FakeCustomerSessionRepository()

    @Test
    fun `WHEN sign-in opens THEN asks the BFF for the Sign-in method every time`() = runTest {
        setupViewModel()
        setupViewModel()

        assertEquals(2, customerSession.signInMethodCalls)
    }

    @Test
    fun `WHEN the platform uses Password sign-in THEN shows the empty form`() = runTest {
        assertEquals(SignInUiState.Password(), setupViewModel().state.value)
    }

    @Test
    fun `WHEN the Sign-in method fails THEN shows the normal failure message, and retry asks again`() = runTest {
        customerSession.signInMethod = RepositoryResult.Error(ErrorResult(type = ErrorType.NETWORK))
        val subject = setupViewModel()

        assertEquals(SignInUiState.MethodFailed(message = FeatureR.string.error_network), subject.state.value)

        customerSession.signInMethod = RepositoryResult.Success(SignInMethod.PASSWORD)
        subject.onRetry()

        assertEquals(SignInUiState.Password(), subject.state.value)
        assertEquals(2, customerSession.signInMethodCalls)
    }

    @Test
    fun `WHEN either field is empty THEN Sign in is disabled and does nothing`() = runTest {
        val subject = setupViewModel()

        subject.onEmailChange(EMAIL)
        assertFalse(subject.form().canSignIn)
        subject.onSignIn()

        subject.onEmailChange("")
        subject.onPasswordChange(PASSWORD)
        assertFalse(subject.form().canSignIn)
        subject.onSignIn()

        assertEquals(emptyList(), customerSession.signInCalls)
    }

    @Test
    fun `WHEN both fields are filled in THEN Sign in is enabled`() = runTest {
        val subject = setupViewModel()

        subject.onEmailChange(EMAIL)
        subject.onPasswordChange(PASSWORD)

        assertTrue(subject.form().canSignIn)
    }

    @Test
    fun `WHEN sign-in succeeds THEN signs in with the trimmed email and goes back`() = runTest {
        val subject = setupViewModel()
        subject.onEmailChange(" $EMAIL ")
        subject.onPasswordChange(PASSWORD)

        subject.uiEvent.test {
            subject.onSignIn()

            assertEquals(UIEvent.Base.NavigateBack, awaitItem())
        }
        assertEquals(listOf(EMAIL to PASSWORD), customerSession.signInCalls)
        assertEquals(CustomerSession.SignedIn(displayName = "Casey"), customerSession.session.value)
    }

    @Test
    fun `WHEN signing in THEN the form is busy and Sign in can't be tapped again`() = runTest {
        customerSession.signInGate = CompletableDeferred()
        val subject = setupViewModel()
        subject.onEmailChange(EMAIL)
        subject.onPasswordChange(PASSWORD)

        subject.onSignIn()
        subject.onSignIn()

        assertTrue(subject.form().isSigningIn)
        assertFalse(subject.form().canSignIn)
        assertEquals(1, customerSession.signInCalls.size)
        customerSession.signInGate?.complete(Unit)
    }

    @Test
    fun `WHEN the credentials are wrong THEN says so and stays signed out`() = runTest {
        assertSignInFailure(
            error = ErrorResult(type = ErrorType.AUTHENTICATION_FAILED, extensionCode = "ERR_INVALID_CREDENTIALS"),
            message = R.string.sign_in_error_invalid_credentials
        )
    }

    @Test
    fun `WHEN the BFF rate-limits sign-in THEN shows the Rate limited message`() = runTest {
        assertSignInFailure(
            error = ErrorResult(type = ErrorType.THROTTLED, extensionCode = "ERR_RATE_LIMITED"),
            message = FeatureR.string.error_throttled
        )
    }

    @Test
    fun `WHEN sign-in fails for another reason THEN shows the normal failure message`() = runTest {
        assertSignInFailure(
            error = ErrorResult(type = ErrorType.SERVER_ERROR, extensionCode = "ERR_INTERNAL_SERVER"),
            message = FeatureR.string.error_server
        )
    }

    @Test
    fun `WHEN the Shopper edits a field after a failure THEN the message goes`() = runTest {
        customerSession.signInError = ErrorResult(type = ErrorType.AUTHENTICATION_FAILED, extensionCode = "ERR_INVALID_CREDENTIALS")
        val subject = filledInViewModel()
        subject.onSignIn()

        subject.onPasswordChange("another")

        assertEquals(null, subject.form().error)
    }

    // TODO(ALFMOB-613, Hosted sign-in): open the platform's page instead.
    @Test
    fun `WHEN the platform uses Hosted sign-in THEN says it isn't available yet`() = runTest {
        customerSession.signInMethod = RepositoryResult.Success(SignInMethod.HOSTED)

        assertEquals(SignInUiState.HostedUnavailable, setupViewModel().state.value)
    }

    private fun assertSignInFailure(error: ErrorResult, message: Int) {
        customerSession.signInError = error
        val subject = filledInViewModel()

        subject.onSignIn()

        assertEquals(
            SignInUiState.Password(email = EMAIL, password = PASSWORD, isSigningIn = false, error = message),
            subject.state.value
        )
        assertEquals(CustomerSession.SignedOut, customerSession.session.value)
    }

    private fun filledInViewModel() = setupViewModel().apply {
        onEmailChange(EMAIL)
        onPasswordChange(PASSWORD)
    }

    private fun SignInViewModel.form() = assertIs<SignInUiState.Password>(state.value)

    private fun setupViewModel() = SignInViewModel(
        customerSessionRepository = customerSession,
        uiEventEmitterDelegate = UIEventEmitterDelegate()
    )

    private companion object {
        const val EMAIL = "customer@mock.invalid"
        const val PASSWORD = "mock-password"
    }
}
