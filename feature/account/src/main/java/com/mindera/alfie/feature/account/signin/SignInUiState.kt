package com.mindera.alfie.feature.account.signin

import androidx.annotation.StringRes

internal sealed interface SignInUiState {

    /** Asking the BFF for the platform's Sign-in method. */
    data object Loading : SignInUiState

    /** The Sign-in method couldn't be fetched: [message] with a retry. */
    data class MethodFailed(@StringRes val message: Int) : SignInUiState

    // TODO(ALFMOB-613, Hosted sign-in): open the platform's page instead.
    data object HostedUnavailable : SignInUiState

    /**
     * The Password sign-in form.
     *
     * @property error the last sign-in's failure, until the Shopper edits a field or tries again.
     */
    data class Password(
        val email: String = "",
        val password: String = "",
        val isSigningIn: Boolean = false,
        @StringRes val error: Int? = null
    ) : SignInUiState {

        /** The only local check: both fields filled in. */
        val canSignIn: Boolean get() = email.isNotBlank() && password.isNotBlank() && !isSigningIn

        // A log line or crash report that prints the form mustn't print the password.
        override fun toString(): String =
            "Password(email=$email, password=redacted, isSigningIn=$isSigningIn, error=$error)"
    }
}
