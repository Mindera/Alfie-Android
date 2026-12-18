package com.mindera.alfie.feature.account.factory

import com.mindera.alfie.core.commons.dispatcher.DispatcherProvider
import com.mindera.alfie.feature.account.signedInAccountUI
import com.mindera.alfie.feature.account.signedOutAccountUI
import com.mindera.alfie.repository.customer.CustomerSession
import io.mockk.every
import io.mockk.impl.annotations.InjectMockKs
import io.mockk.impl.annotations.RelaxedMockK
import io.mockk.junit5.MockKExtension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.assertEquals

@ExtendWith(MockKExtension::class)
class AccountUIFactoryTest {

    @RelaxedMockK
    private lateinit var dispatcherProvider: DispatcherProvider

    @InjectMockKs
    private lateinit var subject: AccountUIFactory

    @BeforeEach
    fun setup() {
        every { dispatcherProvider.default() } returns Dispatchers.Default
    }

    @Test
    fun `WHEN signed out THEN Sign in leads the menu, with no greeting and no Sign out`() = runTest {
        assertEquals(signedOutAccountUI, subject(CustomerSession.SignedOut))
    }

    @Test
    fun `WHEN signed in THEN greets the Customer and Sign out ends the menu`() = runTest {
        assertEquals(signedInAccountUI(name = "Casey"), subject(CustomerSession.SignedIn(displayName = "Casey")))
    }
}
