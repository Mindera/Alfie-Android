package com.mindera.alfie.feature.account.signin

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.mindera.alfie.core.test.CoroutineExtension
import com.mindera.alfie.feature.account.FakeCustomerSessionRepository
import com.mindera.alfie.feature.account.R
import com.mindera.alfie.feature.account.signin.hosted.HostedSignInCallback
import com.mindera.alfie.feature.account.signin.hosted.HostedSignInReturns
import com.mindera.alfie.feature.uievent.UIEvent
import com.mindera.alfie.feature.uievent.UIEventEmitterDelegate
import com.mindera.alfie.repository.customer.CustomerSession
import com.mindera.alfie.repository.customer.HostedSignInPage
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
    private val hostedSignInReturns = HostedSignInReturns()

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

        assertEquals(SignInUiState.Failed(message = FeatureR.string.error_network), subject.state.value)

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

    @Test
    fun `WHEN the platform uses Hosted sign-in THEN starts it and opens the platform's page`() = runTest {
        customerSession.signInMethod = RepositoryResult.Success(SignInMethod.HOSTED)

        assertEquals(SignInUiState.HostedPage(url = HOSTED_URL), setupViewModel().state.value)
        assertEquals(1, customerSession.hostedStartCalls)
    }

    @Test
    fun `WHEN Hosted sign-in can't start THEN shows the normal failure message, and retry starts again`() = runTest {
        customerSession.signInMethod = RepositoryResult.Success(SignInMethod.HOSTED)
        customerSession.hostedPage = RepositoryResult.Error(ErrorResult(type = ErrorType.NETWORK))
        val subject = setupViewModel()

        assertEquals(SignInUiState.Failed(message = FeatureR.string.error_network), subject.state.value)

        customerSession.hostedPage = RepositoryResult.Success(HostedSignInPage(url = HOSTED_URL, state = STATE))
        subject.onRetry()

        assertEquals(SignInUiState.HostedPage(url = HOSTED_URL), subject.state.value)
        assertEquals(2, customerSession.signInMethodCalls)
    }

    @Test
    fun `WHEN the page comes back with the sign-in's code THEN finishes the sign-in and goes back`() = runTest {
        val subject = hostedPageOpen()

        subject.uiEvent.test {
            returnFromPage(subject, HostedSignInCallback(code = CODE, state = STATE))

            assertEquals(UIEvent.Base.NavigateBack, awaitItem())
        }
        assertEquals(listOf(CODE to STATE), customerSession.hostedCompleteCalls)
        assertEquals(CustomerSession.SignedIn(displayName = "Casey"), customerSession.session.value)
    }

    @Test
    fun `WHEN the Shopper closes the page THEN goes back with no message, signing nothing in`() = runTest {
        val subject = hostedPageOpen()

        subject.uiEvent.test {
            returnFromPage(subject, callback = null)

            assertEquals(UIEvent.Base.NavigateBack, awaitItem())
        }
        assertEquals(emptyList(), customerSession.hostedCompleteCalls)
        assertEquals(CustomerSession.SignedOut, customerSession.session.value)
    }

    @Test
    fun `WHEN the callback carries another sign-in's state THEN says it didn't finish, without asking the BFF`() =
        runTest {
            val subject = hostedPageOpen()

            returnFromPage(subject, HostedSignInCallback(code = CODE, state = "another-state"))

            assertEquals(SignInUiState.Failed(message = R.string.sign_in_error_not_finished), subject.state.value)
            assertEquals(emptyList(), customerSession.hostedCompleteCalls)
        }

    @Test
    fun `WHEN the callback has no code or no state THEN says it didn't finish, without asking the BFF`() = runTest {
        for (callback in listOf(HostedSignInCallback(code = null, state = STATE), HostedSignInCallback(code = CODE, state = null))) {
            val subject = hostedPageOpen()

            returnFromPage(subject, callback)

            assertEquals(SignInUiState.Failed(message = R.string.sign_in_error_not_finished), subject.state.value)
        }
        assertEquals(emptyList(), customerSession.hostedCompleteCalls)
    }

    @Test
    fun `WHEN the BFF answers a state mismatch THEN says it didn't finish, and Try again opens a new page`() = runTest {
        customerSession.hostedCompleteError =
            ErrorResult(type = ErrorType.BAD_REQUEST, extensionCode = "ERR_LOGIN_STATE_MISMATCH")
        val subject = hostedPageOpen()

        returnFromPage(subject, HostedSignInCallback(code = CODE, state = STATE))

        assertEquals(SignInUiState.Failed(message = R.string.sign_in_error_not_finished), subject.state.value)
        assertEquals(CustomerSession.SignedOut, customerSession.session.value)

        subject.onRetry()

        assertEquals(SignInUiState.HostedPage(url = HOSTED_URL), subject.state.value)
        assertEquals(2, customerSession.hostedStartCalls)
    }

    @Test
    fun `WHEN the Shopper leaves the app and comes back to a failure THEN the message stays`() = runTest {
        customerSession.hostedCompleteError =
            ErrorResult(type = ErrorType.BAD_REQUEST, extensionCode = "ERR_LOGIN_STATE_MISMATCH")
        val subject = hostedPageOpen()
        returnFromPage(subject, HostedSignInCallback(code = CODE, state = STATE))

        subject.uiEvent.test {
            subject.onResume()

            expectNoEvents()
        }
        assertEquals(SignInUiState.Failed(message = R.string.sign_in_error_not_finished), subject.state.value)
        assertEquals(1, customerSession.hostedCompleteCalls.size)
    }

    @Test
    fun `WHEN finishing the sign-in fails for another reason THEN shows the normal failure message`() = runTest {
        customerSession.hostedCompleteError = ErrorResult(type = ErrorType.NETWORK)
        val subject = hostedPageOpen()

        returnFromPage(subject, HostedSignInCallback(code = CODE, state = STATE))

        assertEquals(SignInUiState.Failed(message = FeatureR.string.error_network), subject.state.value)
    }

    @Test
    fun `WHEN no browser can open the page THEN shows the generic failure message`() = runTest {
        customerSession.signInMethod = RepositoryResult.Success(SignInMethod.HOSTED)
        val subject = setupViewModel()

        subject.onHostedPageNotOpened()

        assertEquals(SignInUiState.Failed(message = FeatureR.string.error_generic), subject.state.value)
    }

    @Test
    fun `WHEN the screen resumes before the page has opened THEN nothing happens`() = runTest {
        customerSession.signInMethod = RepositoryResult.Success(SignInMethod.HOSTED)
        hostedSignInReturns.receive(HostedSignInCallback(code = CODE, state = STATE))
        val subject = setupViewModel()

        subject.uiEvent.test {
            subject.onResume()

            expectNoEvents()
        }
        assertEquals(SignInUiState.HostedPage(url = HOSTED_URL), subject.state.value)
        assertEquals(emptyList(), customerSession.hostedCompleteCalls)
    }

    @Test
    fun `WHEN a callback was left from before this sign-in THEN it is dropped, and closing still goes back`() = runTest {
        hostedSignInReturns.receive(HostedSignInCallback(code = "old-code", state = STATE))
        val subject = hostedPageOpen()

        subject.uiEvent.test {
            subject.onResume()

            assertEquals(UIEvent.Base.NavigateBack, awaitItem())
        }
        assertEquals(emptyList(), customerSession.hostedCompleteCalls)
    }

    @Test
    fun `WHEN the app was closed while the page was open THEN finishes the sign-in on return, opening no new page`() =
        runTest {
            val savedState = SavedStateHandle()
            hostedPageOpen(savedState)
            customerSession.signInMethodCalls = 0

            val recreated = setupViewModel(savedState)

            assertEquals(SignInUiState.Loading, recreated.state.value)
            recreated.uiEvent.test {
                returnFromPage(recreated, HostedSignInCallback(code = CODE, state = STATE))

                assertEquals(UIEvent.Base.NavigateBack, awaitItem())
            }
            assertEquals(0, customerSession.signInMethodCalls)
            assertEquals(1, customerSession.hostedStartCalls)
            assertEquals(listOf(CODE to STATE), customerSession.hostedCompleteCalls)
        }

    @Test
    fun `WHEN the app was closed while the page was open and the Shopper closed it THEN goes back`() = runTest {
        val savedState = SavedStateHandle()
        hostedPageOpen(savedState)

        val recreated = setupViewModel(savedState)

        recreated.uiEvent.test {
            returnFromPage(recreated, callback = null)

            assertEquals(UIEvent.Base.NavigateBack, awaitItem())
        }
        assertEquals(1, customerSession.hostedStartCalls)
    }

    private fun hostedPageOpen(savedState: SavedStateHandle = SavedStateHandle()): SignInViewModel {
        customerSession.signInMethod = RepositoryResult.Success(SignInMethod.HOSTED)
        customerSession.hostedPage = RepositoryResult.Success(HostedSignInPage(url = HOSTED_URL, state = STATE))
        return setupViewModel(savedState).apply {
            assertEquals(SignInUiState.HostedPage(url = HOSTED_URL), state.value)
            onHostedPageOpened()
            assertEquals(SignInUiState.Loading, state.value)
        }
    }

    // As the App Link's activity does before the app resumes.
    private fun returnFromPage(subject: SignInViewModel, callback: HostedSignInCallback?) {
        callback?.let(hostedSignInReturns::receive)
        subject.onResume()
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

    private fun setupViewModel(savedState: SavedStateHandle = SavedStateHandle()) = SignInViewModel(
        customerSessionRepository = customerSession,
        hostedSignInReturns = hostedSignInReturns,
        savedState = savedState,
        uiEventEmitterDelegate = UIEventEmitterDelegate()
    )

    private companion object {
        const val EMAIL = "customer@mock.invalid"
        const val PASSWORD = "mock-password"
        const val HOSTED_URL = "https://shopify.com/authentication/1/oauth/authorize"
        const val STATE = "hosted-state"
        const val CODE = "one-time-code"
    }
}
