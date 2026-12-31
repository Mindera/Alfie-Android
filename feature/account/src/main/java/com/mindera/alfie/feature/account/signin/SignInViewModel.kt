package com.mindera.alfie.feature.account.signin

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mindera.alfie.feature.account.R
import com.mindera.alfie.feature.account.signin.hosted.HostedSignInCallback
import com.mindera.alfie.feature.account.signin.hosted.HostedSignInReturns
import com.mindera.alfie.feature.mappers.toApiErrorType
import com.mindera.alfie.feature.model.toStringRes
import com.mindera.alfie.feature.uievent.UIEventEmitter
import com.mindera.alfie.feature.uievent.UIEventEmitterDelegate
import com.mindera.alfie.repository.customer.CustomerSessionRepository
import com.mindera.alfie.repository.customer.SignInMethod
import com.mindera.alfie.repository.result.ErrorType
import com.mindera.alfie.repository.result.RepositoryResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
internal class SignInViewModel @Inject constructor(
    private val customerSessionRepository: CustomerSessionRepository,
    private val hostedSignInReturns: HostedSignInReturns,
    // Survives the app being closed while the platform's page is open.
    private val savedState: SavedStateHandle,
    uiEventEmitterDelegate: UIEventEmitterDelegate
) : ViewModel(), UIEventEmitter by uiEventEmitterDelegate {

    private val _state = MutableStateFlow<SignInUiState>(SignInUiState.Loading)
    val state = _state.asStateFlow()

    // The `state` of the Hosted sign-in whose page is open, until the Shopper comes back from it.
    private var openPageState: String?
        get() = savedState[OPEN_PAGE_STATE]
        set(value) {
            savedState[OPEN_PAGE_STATE] = value
        }

    // Set from the start of a Hosted sign-in until its page has opened.
    private var startedState: String? = null

    init {
        // Back from the platform's page after the app was closed: that sign-in finishes or ends when the
        // screen resumes, and no new page opens.
        if (openPageState == null) loadSignInMethod()
    }

    fun onRetry() = loadSignInMethod()

    fun onEmailChange(email: String) = updateForm { it.copy(email = email, error = null) }

    fun onPasswordChange(password: String) = updateForm { it.copy(password = password, error = null) }

    /** Signs in, then goes back to where sign-in was opened from. A failure stays on the form. */
    fun onSignIn() {
        val form = _state.value as? SignInUiState.Password ?: return
        if (!form.canSignIn) return
        _state.value = form.copy(isSigningIn = true, error = null)

        viewModelScope.launch {
            val result = customerSessionRepository.signInWithPassword(email = form.email.trim(), password = form.password)
            when (result) {
                is RepositoryResult.Success -> navigateBack()
                is RepositoryResult.Error -> updateForm {
                    it.copy(isSigningIn = false, error = result.errorResult.toSignInMessage())
                }
            }
        }
    }

    /** The screen has opened the platform's page; the Shopper is on it until the screen resumes. */
    fun onHostedPageOpened() {
        openPageState = startedState
        _state.value = SignInUiState.Loading
    }

    /** No browser could open the platform's page. */
    fun onHostedPageNotOpened() {
        _state.value = SignInUiState.Failed(message = ErrorType.UNKNOWN.toApiErrorType().toStringRes())
    }

    /**
     * Back from the platform's page: with the callback, which the App Link has handed over by now, the
     * sign-in finishes; without one, the Shopper closed the page and goes back to where they started.
     */
    fun onResume() {
        val pageState = openPageState ?: return
        openPageState = null
        val callback = hostedSignInReturns.take() ?: return navigateBack()
        completeHostedSignIn(callback, pageState)
    }

    private fun completeHostedSignIn(callback: HostedSignInCallback, pageState: String) {
        // A callback for another sign-in, possibly someone else's: the BFF never sees it.
        if (callback.code == null || callback.state != pageState) {
            _state.value = SignInUiState.Failed(message = R.string.sign_in_error_not_finished)
            return
        }
        _state.value = SignInUiState.Loading
        viewModelScope.launch {
            when (val result = customerSessionRepository.completeHostedSignIn(code = callback.code, state = pageState)) {
                is RepositoryResult.Success -> navigateBack()
                is RepositoryResult.Error ->
                    _state.value = SignInUiState.Failed(message = result.errorResult.toHostedSignInMessage())
            }
        }
    }

    // Asked every time sign-in opens, never cached: the platform decides the method.
    private fun loadSignInMethod() {
        _state.value = SignInUiState.Loading
        viewModelScope.launch {
            when (val result = customerSessionRepository.getSignInMethod()) {
                is RepositoryResult.Success -> when (result.data) {
                    SignInMethod.PASSWORD -> _state.value = SignInUiState.Password()
                    SignInMethod.HOSTED -> startHostedSignIn()
                }
                is RepositoryResult.Error -> _state.value = SignInUiState.Failed(
                    message = result.errorResult.type.toApiErrorType().toStringRes()
                )
            }
        }
    }

    private suspend fun startHostedSignIn() {
        // A callback left from an earlier page belongs to no sign-in now.
        hostedSignInReturns.take()
        _state.value = when (val result = customerSessionRepository.startHostedSignIn()) {
            is RepositoryResult.Success -> {
                startedState = result.data.state
                SignInUiState.HostedPage(url = result.data.url)
            }
            is RepositoryResult.Error -> SignInUiState.Failed(message = result.errorResult.type.toApiErrorType().toStringRes())
        }
    }

    private fun updateForm(transform: (SignInUiState.Password) -> SignInUiState.Password) {
        _state.update { state -> (state as? SignInUiState.Password)?.let(transform) ?: state }
    }

    private companion object {
        const val OPEN_PAGE_STATE = "hostedSignInOpenPageState"
    }
}
