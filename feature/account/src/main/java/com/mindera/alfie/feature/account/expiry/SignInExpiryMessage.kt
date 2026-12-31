package com.mindera.alfie.feature.account.expiry

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mindera.alfie.designsystem.component.snackbar.SnackbarCustomHostState
import com.mindera.alfie.designsystem.component.snackbar.SnackbarCustomVisuals
import com.mindera.alfie.designsystem.component.snackbar.SnackbarTimeDuration
import com.mindera.alfie.designsystem.component.snackbar.SnackbarType
import com.mindera.alfie.feature.account.R

/**
 * "Your sign-in has expired", with a Sign in action, on [snackbarHostState] after a Sign-in expiry. It
 * stays until the Shopper dismisses it, taps Sign in, or signs in another way; another snackbar, such as
 * the refused call's own error, shows over it and it comes back after. Sign-in never opens by itself:
 * only [onSignIn], from the action.
 */
@Composable
fun SignInExpiryMessage(snackbarHostState: SnackbarCustomHostState, onSignIn: () -> Unit) {
    val viewModel = hiltViewModel<SignInExpiryViewModel>()
    val isShown by viewModel.isMessageShown.collectAsStateWithLifecycle()
    val message = stringResource(R.string.sign_in_expired_message)
    val signIn = stringResource(R.string.sign_in_button)

    // Leaving composition, when the Shopper signs in again, takes the message off screen.
    if (isShown) {
        LaunchedEffect(Unit) {
            snackbarHostState.showSnackbarUntilDismissed(
                SnackbarCustomVisuals.Snackbar(
                    type = SnackbarType.Info,
                    message = message,
                    actionLabel = signIn,
                    singleLine = false,
                    timeDuration = SnackbarTimeDuration.INDEFINITE,
                    onActionClick = onSignIn
                )
            )
            viewModel.onMessageGone()
        }
    }
}
