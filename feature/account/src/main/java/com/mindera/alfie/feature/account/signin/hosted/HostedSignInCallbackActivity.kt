package com.mindera.alfie.feature.account.signin.hosted

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Where the App Link `https://<Web site>/app/sign-in/callback` lands (see the manifest). Hands the callback
 * to sign-in, then brings the app back with the page's Custom Tab closed, and shows nothing itself.
 *
 * Not the app's own activity: that one is under the Custom Tab, and a link it receives directly would
 * open a second copy of the app on top of the page.
 */
@AndroidEntryPoint
internal class HostedSignInCallbackActivity : ComponentActivity() {

    @Inject
    lateinit var hostedSignInReturns: HostedSignInReturns

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent.data?.let { hostedSignInReturns.receive(it.toHostedSignInCallback()) }
        appReturnIntent(this)?.let(::startActivity)
        finish()
    }
}

internal fun Uri.toHostedSignInCallback() = HostedSignInCallback(
    code = getQueryParameter("code")?.takeIf { it.isNotBlank() },
    state = getQueryParameter("state")?.takeIf { it.isNotBlank() }
)

/**
 * The app's launch activity, brought to the front: clearing what's above it in the task closes the Custom
 * Tab, and it gets a new intent instead of starting again.
 */
internal fun appReturnIntent(context: Context): Intent? =
    context.packageManager.getLaunchIntentForPackage(context.packageName)
        ?.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
