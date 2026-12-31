package com.mindera.alfie.feature.account.signin

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.mindera.alfie.core.navigation.DirectionProvider
import com.mindera.alfie.core.ui.event.ClickEvent
import com.mindera.alfie.core.ui.event.ClickEventOneArg
import com.mindera.alfie.core.ui.test.SIGN_IN_BUTTON
import com.mindera.alfie.core.ui.test.SIGN_IN_EMAIL_FIELD
import com.mindera.alfie.core.ui.test.SIGN_IN_ERROR
import com.mindera.alfie.core.ui.test.SIGN_IN_PASSWORD_FIELD
import com.mindera.alfie.core.ui.util.CustomTabsUtils
import com.mindera.alfie.designsystem.component.bottombar.BottomBarState
import com.mindera.alfie.designsystem.component.button.Button
import com.mindera.alfie.designsystem.component.button.ButtonSize
import com.mindera.alfie.designsystem.component.button.ButtonType
import com.mindera.alfie.designsystem.component.inlinemessage.InlineMessage
import com.mindera.alfie.designsystem.component.input.TextField
import com.mindera.alfie.designsystem.component.input.TextFieldType
import com.mindera.alfie.designsystem.component.loading.Loading
import com.mindera.alfie.designsystem.component.loading.LoadingType
import com.mindera.alfie.designsystem.component.snackbar.SnackbarCustomHostState
import com.mindera.alfie.designsystem.component.state.StateMessage
import com.mindera.alfie.designsystem.component.state.StateMessageAction
import com.mindera.alfie.designsystem.component.topbar.TopBarState
import com.mindera.alfie.designsystem.theme.Theme
import com.mindera.alfie.feature.account.R
import com.mindera.alfie.feature.uievent.handleUIEvents
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import timber.log.Timber
import com.mindera.alfie.feature.R as FeatureR

@Destination
@Composable
internal fun SignInScreen(
    navigator: DestinationsNavigator,
    navController: NavController,
    directionProvider: DirectionProvider,
    snackbarHostState: SnackbarCustomHostState,
    topBarState: TopBarState,
    bottomBarState: BottomBarState
) {
    val viewModel = hiltViewModel<SignInViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()

    topBarState.textTopBar(title = stringResource(R.string.sign_in_title))
    bottomBarState.hideBottomBar()

    viewModel.handleUIEvents(
        navigator = navigator,
        navController = navController,
        directionProvider = directionProvider,
        snackbarHostState = snackbarHostState
    )

    // The Shopper coming back from the platform's page, or the screen showing for the first time.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }

    (state as? SignInUiState.HostedPage)?.let { page ->
        val context = LocalContext.current
        LaunchedEffect(page) {
            try {
                // Ephemeral, so a previous Customer on the device isn't signed straight back in.
                CustomTabsUtils.launchUrl(context = context, url = page.url, ephemeral = true)
                viewModel.onHostedPageOpened()
            } catch (exception: ActivityNotFoundException) {
                Timber.w(exception, "No browser can open the Hosted sign-in page")
                viewModel.onHostedPageNotOpened()
            }
        }
    }

    SignInScreenContent(
        state = state,
        onRetry = viewModel::onRetry,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onSignIn = viewModel::onSignIn
    )
}

@Composable
private fun SignInScreenContent(
    state: SignInUiState,
    onRetry: ClickEvent,
    onEmailChange: ClickEventOneArg<String>,
    onPasswordChange: ClickEventOneArg<String>,
    onSignIn: ClickEvent
) {
    when (state) {
        // The platform's page shows over the spinner while it is open.
        is SignInUiState.Loading, is SignInUiState.HostedPage ->
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Loading(type = LoadingType.Dark, modifier = Modifier.padding(Theme.spacing.spacing12))
            }
        is SignInUiState.Failed -> StateMessage(
            title = stringResource(state.message),
            action = StateMessageAction(label = stringResource(FeatureR.string.retry), onClick = onRetry)
        )
        is SignInUiState.Password -> PasswordSignInForm(
            form = state,
            onEmailChange = onEmailChange,
            onPasswordChange = onPasswordChange,
            onSignIn = onSignIn
        )
    }
}

@Composable
private fun PasswordSignInForm(
    form: SignInUiState.Password,
    onEmailChange: ClickEventOneArg<String>,
    onPasswordChange: ClickEventOneArg<String>,
    onSignIn: ClickEvent
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.spacing16),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(Theme.spacing.spacing16)
    ) {
        TextField(
            value = form.email,
            label = stringResource(R.string.sign_in_email_label),
            placeholder = stringResource(R.string.sign_in_email_placeholder),
            type = TextFieldType.Default,
            onTextChange = onEmailChange,
            isEnabled = !form.isSigningIn,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next
            ),
            contentType = ContentType.EmailAddress + ContentType.Username,
            modifier = Modifier.testTag(SIGN_IN_EMAIL_FIELD)
        )
        TextField(
            value = form.password,
            label = stringResource(R.string.sign_in_password_label),
            placeholder = stringResource(R.string.sign_in_password_placeholder),
            type = TextFieldType.Default,
            onTextChange = onPasswordChange,
            isEnabled = !form.isSigningIn,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { onSignIn() }),
            visualTransformation = PasswordVisualTransformation(),
            contentType = ContentType.Password,
            modifier = Modifier.testTag(SIGN_IN_PASSWORD_FIELD)
        )
        form.error?.let { error ->
            InlineMessage(message = stringResource(error), modifier = Modifier.testTag(SIGN_IN_ERROR))
        }
        Button(
            type = ButtonType.Primary,
            text = stringResource(R.string.sign_in_button),
            onClick = onSignIn,
            buttonSize = ButtonSize.Large,
            isEnabled = form.canSignIn,
            isLoading = form.isSigningIn,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(SIGN_IN_BUTTON)
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PasswordSignInFormPreview() {
    Theme {
        SignInScreenContent(
            state = SignInUiState.Password(
                email = "customer@example.com",
                password = "secret",
                error = R.string.sign_in_error_invalid_credentials
            ),
            onRetry = {},
            onEmailChange = {},
            onPasswordChange = {},
            onSignIn = {}
        )
    }
}
