package com.mindera.alfie.feature.account.expiry

import app.cash.turbine.test
import com.mindera.alfie.core.test.CoroutineExtension
import com.mindera.alfie.feature.account.FakeCustomerSessionRepository
import com.mindera.alfie.repository.customer.CustomerSession
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@ExtendWith(CoroutineExtension::class)
class SignInExpiryViewModelTest {

    private val customerSession = FakeCustomerSessionRepository()

    @Test
    fun `WHEN the sign-in expires THEN the message shows`() = runTest {
        val subject = SignInExpiryViewModel(customerSession)

        subject.isMessageShown.test {
            assertFalse(awaitItem())

            customerSession.signInExpiries.emit(Unit)

            assertTrue(awaitItem())
        }
    }

    @Test
    fun `WHEN the Shopper signs out THEN no message shows`() = runTest {
        customerSession.session.value = CustomerSession.SignedIn(displayName = "Casey")
        val subject = SignInExpiryViewModel(customerSession)

        customerSession.signOut()

        subject.isMessageShown.test {
            assertFalse(expectMostRecentItem())
        }
    }

    @Test
    fun `WHEN the message is gone THEN it stays gone until the next expiry`() = runTest {
        val subject = SignInExpiryViewModel(customerSession)
        customerSession.signInExpiries.emit(Unit)

        subject.isMessageShown.test {
            assertTrue(expectMostRecentItem())

            subject.onMessageGone()
            assertFalse(awaitItem())

            customerSession.signInExpiries.emit(Unit)
            assertTrue(awaitItem())
        }
    }

    @Test
    fun `WHEN the Shopper signs in again THEN the message goes`() = runTest {
        val subject = SignInExpiryViewModel(customerSession)
        customerSession.signInExpiries.emit(Unit)

        subject.isMessageShown.test {
            assertTrue(expectMostRecentItem())

            customerSession.session.value = CustomerSession.SignedIn(displayName = "Casey")

            assertFalse(awaitItem())
        }
    }
}
