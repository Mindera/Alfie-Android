package com.mindera.alfie.feature.account.signin

import org.junit.jupiter.api.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class SignInUiStateTest {

    @Test
    fun `Password - toString never shows the password`() {
        val form = SignInUiState.Password(email = "customer@mock.invalid", password = "mock-password")

        assertFalse(form.toString().contains("mock-password"))
        assertTrue(form.toString().contains("customer@mock.invalid"))
    }
}
