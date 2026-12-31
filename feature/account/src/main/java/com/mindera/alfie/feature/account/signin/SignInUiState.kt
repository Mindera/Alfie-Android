package com.mindera.alfie.feature.account.signin

import androidx.annotation.StringRes

internal sealed interface SignInUiState {

    /** Asking the BFF for the platform's Sign-in method, or waiting on Hosted sign-in. */
    data object Loading : SignInUiState

    /** Sign-in can't go ahead: [message] with a retry, which starts sign-in again. */
    data class Failed(@StringRes val message: Int) : SignInUiState

    /** Hosted sign-in has started: the screen opens the platform's page at [url], once. */
    data class HostedPage(val url: String) : SignInUiState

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
