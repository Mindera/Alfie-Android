package com.mindera.alfie.core.ui.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.browser.customtabs.CustomTabsIntent.SHARE_STATE_OFF

object CustomTabsUtils {

    @Throws(ActivityNotFoundException::class)
    fun launchUrl(
        context: Context,
        url: String,
        shareState: Int = SHARE_STATE_OFF,
        showTitle: Boolean = true,
        ephemeral: Boolean = false
    ) {
        CustomTabsIntent.Builder()
            .setShareState(shareState)
            .setShowTitle(showTitle)
            // Shares no cookies with the browser, where the browser supports it; others ignore it.
            .setEphemeralBrowsingEnabled(ephemeral)
            .build()
            .launchUrl(context, Uri.parse(url))
    }
}
