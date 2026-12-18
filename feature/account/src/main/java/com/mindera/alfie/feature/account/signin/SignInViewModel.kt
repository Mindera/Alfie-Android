package com.mindera.alfie.feature.account.signin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mindera.alfie.feature.mappers.toApiErrorType
import com.mindera.alfie.feature.model.toStringRes
import com.mindera.alfie.feature.uievent.UIEventEmitter
import com.mindera.alfie.feature.uievent.UIEventEmitterDelegate
import com.mindera.alfie.repository.customer.CustomerSessionRepository
import com.mindera.alfie.repository.customer.SignInMethod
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
    uiEventEmitterDelegate: UIEventEmitterDelegate
) : ViewModel(), UIEventEmitter by uiEventEmitterDelegate {

    private val _state = MutableStateFlow<SignInUiState>(SignInUiState.Loading)
    val state = _state.asStateFlow()

    init {
        loadSignInMethod()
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

    // Asked every time sign-in opens, never cached: the platform decides the method.
    private fun loadSignInMethod() {
        _state.value = SignInUiState.Loading
        viewModelScope.launch {
            _state.value = when (val result = customerSessionRepository.getSignInMethod()) {
                is RepositoryResult.Success -> when (result.data) {
                    SignInMethod.PASSWORD -> SignInUiState.Password()
                    SignInMethod.HOSTED -> SignInUiState.HostedUnavailable
                }
                is RepositoryResult.Error -> SignInUiState.MethodFailed(
                    message = result.errorResult.type.toApiErrorType().toStringRes()
                )
            }
        }
    }

    private fun updateForm(transform: (SignInUiState.Password) -> SignInUiState.Password) {
        _state.update { state -> (state as? SignInUiState.Password)?.let(transform) ?: state }
    }
}
