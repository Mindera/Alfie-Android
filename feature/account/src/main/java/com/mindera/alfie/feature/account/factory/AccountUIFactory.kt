package com.mindera.alfie.feature.account.factory

import com.mindera.alfie.core.commons.dispatcher.DispatcherProvider
import com.mindera.alfie.feature.account.model.AccountUI
import com.mindera.alfie.feature.account.model.NavigationButtonUI
import com.mindera.alfie.repository.customer.CustomerSession
import kotlinx.coroutines.withContext
import javax.inject.Inject

internal class AccountUIFactory @Inject constructor(
    private val dispatcher: DispatcherProvider
) {

    suspend operator fun invoke(session: CustomerSession): AccountUI = withContext(dispatcher.default()) {
        AccountUI(
            greetingName = (session as? CustomerSession.SignedIn)?.displayName,
            items = buildMenuItems(session)
        )
    }

    // Signed out, Sign in leads the menu; signed in, Sign out ends it. The items between never change.
    private fun buildMenuItems(session: CustomerSession): List<NavigationButtonUI> = buildList {
        if (session is CustomerSession.SignedOut) add(SignIn)
        add(MyDetails)
        add(MyOrders)
        add(Wallet)
        add(MyAddressBook)
        add(Wishlist)
        if (session is CustomerSession.SignedIn) add(SignOut)
    }
}
