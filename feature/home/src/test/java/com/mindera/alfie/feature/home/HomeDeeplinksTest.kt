package com.mindera.alfie.feature.home

import androidx.navigation.navOptions
import com.mindera.alfie.core.deeplink.DeeplinkHandler
import com.mindera.alfie.core.deeplink.DeeplinkResult
import com.mindera.alfie.feature.home.destinations.HomeScreenDestination
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class HomeDeeplinksTest {

    private val deeplinkHandler = DeeplinkHandler(setOf(HomeDeeplinks()))

    @Test
    fun `resolve - WHEN the link is the site root THEN it opens Home`() = runTest {
        assertOpensHome(deeplinkHandler.resolve("https://www.alfie.com"))
    }

    @Test
    fun `resolve - WHEN the site root has a trailing slash THEN it opens Home`() = runTest {
        assertOpensHome(deeplinkHandler.resolve("https://www.alfie.com/"))
    }

    private fun assertOpensHome(result: DeeplinkResult) {
        assertTrue("expected NavigateTo, got $result", result is DeeplinkResult.NavigateTo)
        result as DeeplinkResult.NavigateTo
        assertEquals(HomeScreenDestination, result.direction)
        val options = navOptions(result.navOptions)
        assertTrue("expected launchSingleTop", options.shouldLaunchSingleTop())
        assertEquals(HomeScreenDestination.route, options.popUpToRoute)
        assertEquals(false, options.isPopUpToInclusive())
    }
}
