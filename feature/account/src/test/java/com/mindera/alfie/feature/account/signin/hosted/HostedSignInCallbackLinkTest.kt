package com.mindera.alfie.feature.account.signin.hosted

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The Hosted sign-in callback link, as the merged manifest declares it and the link's activity reads it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HostedSignInCallbackLinkTest {

    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Test
    fun `the apps' callback link on the Web site opens the link's activity`() {
        assertEquals(listOf(CALLBACK_ACTIVITY), handlers("$CALLBACK?code=one-time-code&state=hosted-state"))
        assertEquals(listOf(CALLBACK_ACTIVITY), handlers(CALLBACK))
    }

    @Test
    fun `Web's own sign-in callback and the rest of the site stay in the browser`() {
        listOf(
            "https://$HOST/account/sign-in/callback?code=c&state=s",
            "https://$HOST/",
            "https://$HOST/app",
            "https://$HOST/app/sign-in",
            "https://$HOST/app/sign-in/callback/more",
            "https://$HOST/products/oxford-shirt"
        ).forEach { link -> assertEquals(link, emptyList<String>(), handlers(link)) }
    }

    @Test
    fun `the callback path on another host or over http stays in the browser`() {
        listOf(
            "http://$HOST/app/sign-in/callback",
            "https://localhost:4000/app/sign-in/callback",
            "https://evil.example/app/sign-in/callback"
        ).forEach { link -> assertEquals(link, emptyList<String>(), handlers(link)) }
    }

    @Test
    fun `the callback link is verified as an App Link`() {
        val filter = shadowOf(context.packageManager)
            .getIntentFiltersForActivity(ComponentName(context, CALLBACK_ACTIVITY))
            .single()

        assertTrue(filter.hasDataScheme("https"))
        // Hidden API: Robolectric's Android has it.
        assertTrue(IntentFilter::class.java.getMethod("getAutoVerify").invoke(filter) as Boolean)
    }

    @Test
    fun `reads the code and state from the callback`() {
        assertEquals(
            HostedSignInCallback(code = "one-time-code", state = "hosted-state"),
            Uri.parse("$CALLBACK?code=one-time-code&state=hosted-state").toHostedSignInCallback()
        )
        assertEquals(HostedSignInCallback(code = null, state = "s"), Uri.parse("$CALLBACK?state=s&error=access_denied").toHostedSignInCallback())
        assertEquals(HostedSignInCallback(code = null, state = null), Uri.parse("$CALLBACK?code=&state=").toHostedSignInCallback())
    }

    @Test
    fun `the code never shows in a log line`() {
        val printed = HostedSignInCallback(code = "one-time-code", state = "hosted-state").toString()

        assertTrue(printed, "one-time-code" !in printed)
    }

    @Test
    fun `returns to the app's launch activity, closing what's above it`() {
        val launcher = ComponentName(context, "com.mindera.alfie.MainActivity")
        shadowOf(context.packageManager).apply {
            addActivityIfNotPresent(launcher)
            addIntentFilterForActivity(
                launcher,
                IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
            )
        }

        val intent = requireNotNull(appReturnIntent(context))

        assertEquals(launcher, intent.component)
        assertEquals(
            Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
            intent.flags and (Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
    }

    private fun handlers(link: String): List<String> = context.packageManager
        .queryIntentActivities(
            Intent(Intent.ACTION_VIEW, Uri.parse(link)).addCategory(Intent.CATEGORY_BROWSABLE),
            0
        )
        .map { it.activityInfo.name }

    private companion object {
        const val HOST = "alfie-web.labs.mindera.com"
        const val CALLBACK = "https://$HOST/app/sign-in/callback"
        val CALLBACK_ACTIVITY: String = HostedSignInCallbackActivity::class.java.name
    }
}
