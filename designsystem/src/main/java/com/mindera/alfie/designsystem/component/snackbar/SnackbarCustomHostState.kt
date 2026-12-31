package com.mindera.alfie.designsystem.component.snackbar

import androidx.annotation.DrawableRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import com.mindera.alfie.designsystem.component.snackbar.SnackbarTimeDuration.INDEFINITE
import com.mindera.alfie.designsystem.component.snackbar.SnackbarTimeDuration.SHORT
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@Stable
class SnackbarCustomHostState {

    internal val hostState = SnackbarHostState()

    /**
     * The display currently on screen, or null when nothing is showing.
     *
     * Only ever touched from [Dispatchers.Main], which is what makes it safe without a lock.
     */
    private var displayJob: Job? = null

    suspend fun showSnackbar(
        type: SnackbarType,
        message: String,
        actionLabel: String? = null,
        withDismissAction: Boolean = true,
        singleLine: Boolean = true,
        timeDuration: SnackbarTimeDuration = SHORT,
        @DrawableRes icon: Int? = null,
        action: () -> Unit = {}
    ): SnackbarExit = showSnackbar(
        SnackbarCustomVisuals.Snackbar(
            type = type,
            message = message,
            actionLabel = actionLabel,
            withDismissAction = withDismissAction,
            singleLine = singleLine,
            timeDuration = timeDuration,
            icon = icon,
            onActionClick = action
        )
    )

    /**
     * Shows [visuals], replacing whatever is on screen rather than queueing behind it.
     *
     * The newest message is the relevant one: a shopper who adds two items wants to see the second
     * confirmation, not the first one held over. Queueing also made a snackbar's own action button
     * feel broken, because the display outlived the tap that dismissed it.
     *
     * Returns once this snackbar is off screen — dismissed, actioned, replaced by a newer one, or
     * timed out, whichever comes first, and says which. It does not sit out the remaining duration
     * after the shopper has already dealt with it.
     */
    suspend fun showSnackbar(visuals: SnackbarCustomVisuals): SnackbarExit = withContext(Dispatchers.Main) {
        // Stays REPLACED unless the display finishes on its own.
        var exit = SnackbarExit.REPLACED
        // Claimed before anything suspends: two callers that both read the old display and only
        // then published their own would each launch one, the earlier of which nothing could
        // cancel any more — it would hold Material's host and the later one would queue behind it.
        val previous = displayJob
        val display = launch {
            // Material's own host serialises on an internal mutex, so the outgoing snackbar has to
            // be fully cancelled before this one is shown — otherwise this one waits out the old
            // one's duration inside SnackbarHostState, with its own timeout already running.
            previous?.cancelAndJoin()

            val snackbar = launch { hostState.showSnackbar(visuals) }
            // `snackbar` completes the moment the shopper dismisses or taps the action; the
            // timeout is the other way out. Racing the two is what keeps a dealt-with snackbar
            // from holding the screen — and, before this class stopped blocking on it, the app.
            exit = if (visuals.timeDuration == INDEFINITE) {
                snackbar.join()
                SnackbarExit.DISMISSED
            } else {
                val dismissed = withTimeoutOrNull(visuals.timeDuration.milliseconds) { snackbar.join() } != null
                snackbar.cancel()
                if (dismissed) SnackbarExit.DISMISSED else SnackbarExit.TIMED_OUT
            }
        }
        displayJob = display

        // A newer snackbar cancels `display`; cancelling a child is not a failure, so this caller
        // simply returns and the newer one owns the screen.
        display.join()
        exit
    }

    /**
     * Shows [visuals] until the shopper dismisses it or taps its action, or it times out. A newer
     * snackbar still replaces it, so that one is seen, and [visuals] comes back once it has gone:
     * for a message that mustn't be lost, such as an [INDEFINITE] one asking the shopper to act.
     */
    suspend fun showSnackbarUntilDismissed(visuals: SnackbarCustomVisuals) {
        while (showSnackbar(visuals) == SnackbarExit.REPLACED) awaitNothingShown()
    }

    private suspend fun awaitNothingShown() = withContext(Dispatchers.Main) {
        // Each replacement publishes its own display, so wait for whichever is current.
        while (true) {
            val current = displayJob?.takeUnless { it.isCompleted } ?: break
            current.join()
        }
    }

    fun dismissSnackbar() {
        hostState.currentSnackbarData?.dismiss()
    }
}

/** How a snackbar left the screen. Tapping its action dismisses it. */
enum class SnackbarExit { DISMISSED, TIMED_OUT, REPLACED }

@Composable
fun rememberSnackbarCustomHostState() = remember { SnackbarCustomHostState() }
