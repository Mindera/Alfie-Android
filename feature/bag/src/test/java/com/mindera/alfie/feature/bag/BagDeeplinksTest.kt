package com.mindera.alfie.feature.bag

import com.mindera.alfie.core.deeplink.DeeplinkHandler
import com.mindera.alfie.core.deeplink.DeeplinkResult
import com.mindera.alfie.feature.bag.destinations.BagScreenDestination
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class BagDeeplinksTest {

    private val deeplinkHandler = DeeplinkHandler(setOf(BagDeeplinks()))

    // The Bag is a bottom-bar tab: the link switches to it, keeping and restoring the tab's own stack.
    private val opensBagTab = DeeplinkResult.NavigateClearingStack(
        direction = BagScreenDestination,
        saveState = true,
        restoreState = true,
        launchSingleTop = true
    )

    @Test
    fun `resolve - WHEN the link is bag THEN it switches to the Bag tab`() = runTest {
        assertEquals(opensBagTab, deeplinkHandler.resolve("https://www.alfie.com/bag"))
    }

    @Test
    fun `resolve - WHEN the bag link has a trailing slash THEN it switches to the Bag tab`() = runTest {
        assertEquals(opensBagTab, deeplinkHandler.resolve("https://www.alfie.com/bag/"))
    }
}
