package com.mindera.alfie.feature.account.factory

import com.mindera.alfie.core.navigation.Screen
import com.mindera.alfie.core.navigation.arguments.wishlist.wishlistNavArgs
import com.mindera.alfie.core.ui.test.ACCOUNT_ADDRESS_BOOK_SECTION
import com.mindera.alfie.core.ui.test.ACCOUNT_MY_DETAILS_SECTION
import com.mindera.alfie.core.ui.test.ACCOUNT_MY_ORDERS_SECTION
import com.mindera.alfie.core.ui.test.ACCOUNT_SIGN_IN_SECTION
import com.mindera.alfie.core.ui.test.ACCOUNT_SIGN_OUT_SECTION
import com.mindera.alfie.core.ui.test.ACCOUNT_WALLET_SECTION
import com.mindera.alfie.core.ui.test.ACCOUNT_WISHLIST_SECTION
import com.mindera.alfie.designsystem.icons.AlfieIcons
import com.mindera.alfie.feature.account.R
import com.mindera.alfie.feature.account.model.NavigationButtonUI
import com.mindera.alfie.feature.uievent.UIEvent

// TODO Remove this value when all options are implemented
private val noActionImplemented = object : UIEvent.Custom {}

internal val SignIn = NavigationButtonUI(
    title = R.string.account_sign_in,
    icon = AlfieIcons.Account,
    uiEvent = UIEvent.Base.NavigateToScreen(screen = Screen.SignIn),
    testTag = ACCOUNT_SIGN_IN_SECTION
)

internal val MyDetails = NavigationButtonUI(
    title = R.string.account_my_details,
    icon = AlfieIcons.Account,
    uiEvent = noActionImplemented,
    testTag = ACCOUNT_MY_DETAILS_SECTION
)

internal val MyOrders = NavigationButtonUI(
    title = R.string.account_my_orders,
    icon = AlfieIcons.LegacyStore,
    uiEvent = noActionImplemented,
    testTag = ACCOUNT_MY_ORDERS_SECTION
)

internal val Wallet = NavigationButtonUI(
    title = R.string.account_wallet,
    icon = AlfieIcons.CreditCard,
    uiEvent = noActionImplemented,
    testTag = ACCOUNT_WALLET_SECTION
)

internal val MyAddressBook = NavigationButtonUI(
    title = R.string.account_my_address_book,
    icon = AlfieIcons.LegacyLocation,
    uiEvent = noActionImplemented,
    testTag = ACCOUNT_ADDRESS_BOOK_SECTION
)

internal val Wishlist = NavigationButtonUI(
    title = R.string.account_wishlist,
    icon = AlfieIcons.Wishlist,
    uiEvent = UIEvent.Base.NavigateToScreen(screen = Screen.Wishlist(args = wishlistNavArgs())),
    testTag = ACCOUNT_WISHLIST_SECTION
)

/** Sign out has no screen: the Account view model signs out when this entry is opened. */
internal data object SignOutAction : UIEvent.Custom

internal val SignOut = NavigationButtonUI(
    title = R.string.account_sign_out,
    icon = AlfieIcons.Exit,
    uiEvent = SignOutAction,
    testTag = ACCOUNT_SIGN_OUT_SECTION
)
