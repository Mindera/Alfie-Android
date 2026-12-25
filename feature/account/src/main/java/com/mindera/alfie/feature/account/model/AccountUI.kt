package com.mindera.alfie.feature.account.model

/**
 * @property greetingName who the Account tab greets: the signed-in Customer's display name, or null
 * when signed out.
 */
internal data class AccountUI(
    val greetingName: String?,
    val items: List<NavigationButtonUI>
)
