package com.mindera.alfie.feature.account

import app.cash.turbine.test
import com.mindera.alfie.core.commons.dispatcher.DispatcherProvider
import com.mindera.alfie.core.test.CoroutineExtension
import com.mindera.alfie.feature.account.factory.AccountUIFactory
import com.mindera.alfie.feature.account.factory.SignOutAction
import com.mindera.alfie.feature.account.model.AccountEvent
import com.mindera.alfie.feature.account.model.AccountUIState
import com.mindera.alfie.feature.uievent.UIEvent
import com.mindera.alfie.feature.uievent.UIEventEmitterDelegate
import com.mindera.alfie.repository.customer.CustomerSession
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.assertEquals

@ExtendWith(CoroutineExtension::class)
class AccountViewModelTest {

    private val customerSession = FakeCustomerSessionRepository()

    private val dispatcherProvider = mockk<DispatcherProvider> {
        every { default() } returns Dispatchers.Unconfined
    }

    @Test
    fun `WHEN signed out THEN the Account tab offers Sign in`() = runTest {
        val subject = setupViewModel()

        subject.state.test {
            assertEquals(AccountUIState.Loaded(signedOutAccountUI), expectMostRecentItem())
        }
    }

    @Test
    fun `WHEN the Shopper signs in THEN the Account tab greets the Customer and offers Sign out`() = runTest {
        val subject = setupViewModel()

        subject.state.test {
            assertEquals(AccountUIState.Loaded(signedOutAccountUI), expectMostRecentItem())

            customerSession.session.value = CustomerSession.SignedIn(displayName = "Casey")

            assertEquals(AccountUIState.Loaded(signedInAccountUI(name = "Casey")), awaitItem())
        }
    }

    @Test
    fun `WHEN the Shopper taps Sign out THEN signs out and the Account tab offers Sign in again`() = runTest {
        customerSession.session.value = CustomerSession.SignedIn(displayName = "Casey")
        val subject = setupViewModel()

        subject.state.test {
            assertEquals(AccountUIState.Loaded(signedInAccountUI(name = "Casey")), expectMostRecentItem())

            subject.handleEvent(AccountEvent.OpenEntry(SignOutAction))

            assertEquals(AccountUIState.Loaded(signedOutAccountUI), awaitItem())
        }
        assertEquals(1, customerSession.signOutCalls)
    }

    @Test
    fun `WHEN nav event is triggered THEN event should be handled`() = runTest {
        val uiEvent = mockk<UIEvent>()

        val subject = setupViewModel()

        subject.uiEvent.test {
            subject.handleEvent(AccountEvent.OpenEntry(uiEvent))

            val result = expectMostRecentItem()
            assertEquals(uiEvent, result)
        }
    }

    private fun setupViewModel() = AccountViewModel(
        accountUIFactory = AccountUIFactory(dispatcher = dispatcherProvider),
        customerSessionRepository = customerSession,
        uiEventEmitterDelegate = UIEventEmitterDelegate()
    )
}
