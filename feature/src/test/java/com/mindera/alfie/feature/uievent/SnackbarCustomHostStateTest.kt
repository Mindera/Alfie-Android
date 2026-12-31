package com.mindera.alfie.feature.uievent

import com.mindera.alfie.designsystem.component.snackbar.SnackbarCustomHostState
import com.mindera.alfie.designsystem.component.snackbar.SnackbarCustomVisuals
import com.mindera.alfie.designsystem.component.snackbar.SnackbarExit
import com.mindera.alfie.designsystem.component.snackbar.SnackbarTimeDuration
import com.mindera.alfie.designsystem.component.snackbar.SnackbarType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Lives beside the UI event handling because that is what drives it: ShowSnackbar events land here.
@OptIn(ExperimentalCoroutinesApi::class)
class SnackbarCustomHostStateTest {

    // A queueing dispatcher, so snackbars started together really do interleave the way they do on
    // the main thread instead of each running to its first suspension on launch.
    private val dispatcher = StandardTestDispatcher()
    private val hostState = SnackbarCustomHostState()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `showSnackbar - WHEN it is dismissed THEN it returns without waiting out its duration`() = runTest(dispatcher) {
        val shown = launch { hostState.showSnackbar(toast("Added.")) }
        runCurrent()

        hostState.dismissSnackbar()
        runCurrent()

        assertTrue(shown.isCompleted)
    }

    @Test
    fun `showSnackbar - WHEN it is left alone THEN it times out after its duration`() = runTest(dispatcher) {
        val shown = launch { hostState.showSnackbar(toast("Added.")) }

        advanceTimeBy(SnackbarTimeDuration.SHORT.milliseconds - 1)
        assertTrue(shown.isActive)

        advanceTimeBy(2)
        assertTrue(shown.isCompleted)
    }

    @Test
    fun `showSnackbar - WHEN a newer one arrives THEN it replaces the one on screen`() = runTest(dispatcher) {
        val first = launch { hostState.showSnackbar(toast("first")) }
        runCurrent()

        val second = launch { hostState.showSnackbar(toast("second")) }
        runCurrent()

        assertTrue(first.isCompleted)
        assertTrue(second.isActive)
    }

    @Test
    fun `showSnackbar - WHEN two arrive together THEN only the newest is shown, for its full duration`() = runTest(dispatcher) {
        val first = launch { hostState.showSnackbar(toast("first")) }
        runCurrent()

        // Both start in the same dispatch, as two events collected back to back do.
        val second = launch { hostState.showSnackbar(toast("second")) }
        val third = launch { hostState.showSnackbar(toast("third")) }
        runCurrent()

        assertTrue(first.isCompleted)
        assertTrue(second.isCompleted)
        assertTrue(third.isActive)

        // Shown straight away rather than queued behind an orphaned display, so it gets its whole
        // duration on screen and no more.
        advanceTimeBy(SnackbarTimeDuration.SHORT.milliseconds - 1)
        assertTrue(third.isActive)
        advanceTimeBy(2)
        assertTrue(third.isCompleted)
    }

    @Test
    fun `showSnackbar - says how the snackbar left the screen`() = runTest(dispatcher) {
        val dismissed = async { hostState.showSnackbar(toast("dismissed")) }
        runCurrent()
        hostState.dismissSnackbar()
        runCurrent()
        assertEquals(SnackbarExit.DISMISSED, dismissed.await())

        val replaced = async { hostState.showSnackbar(toast("replaced")) }
        runCurrent()
        val timedOut = async { hostState.showSnackbar(toast("timed out")) }
        runCurrent()
        assertEquals(SnackbarExit.REPLACED, replaced.await())

        advanceTimeBy(SnackbarTimeDuration.SHORT.milliseconds + 1)
        assertEquals(SnackbarExit.TIMED_OUT, timedOut.await())
    }

    @Test
    fun `showSnackbarUntilDismissed - WHEN another replaces it THEN that one shows, and it comes back after`() =
        runTest(dispatcher) {
            val sticky = launch { hostState.showSnackbarUntilDismissed(stickyMessage) }
            runCurrent()

            val other = launch { hostState.showSnackbar(toast("Couldn't add to bag")) }
            runCurrent()
            assertTrue(other.isActive)

            // The other one leaves on its own, and the sticky one is back on screen to be dismissed.
            advanceTimeBy(SnackbarTimeDuration.SHORT.milliseconds + 1)
            assertTrue(other.isCompleted)
            assertTrue(sticky.isActive)

            hostState.dismissSnackbar()
            runCurrent()
            assertTrue(sticky.isCompleted)
        }

    @Test
    fun `showSnackbarUntilDismissed - WHEN the one shown over it is dismissed THEN it comes back`() = runTest(dispatcher) {
        val sticky = launch { hostState.showSnackbarUntilDismissed(stickyMessage) }
        runCurrent()
        val other = launch { hostState.showSnackbar(toast("Couldn't add to bag")) }
        runCurrent()

        hostState.dismissSnackbar()
        runCurrent()
        assertTrue(other.isCompleted)
        assertTrue(sticky.isActive)

        hostState.dismissSnackbar()
        runCurrent()
        assertTrue(sticky.isCompleted)
    }

    private val stickyMessage = SnackbarCustomVisuals.Snackbar(
        type = SnackbarType.Info,
        message = "Your sign-in has expired",
        actionLabel = "Sign in",
        timeDuration = SnackbarTimeDuration.INDEFINITE
    )

    private fun toast(message: String) = SnackbarCustomVisuals.Toast(message = message)
}
