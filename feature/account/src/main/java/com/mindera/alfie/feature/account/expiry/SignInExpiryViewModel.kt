package com.mindera.alfie.feature.account.expiry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mindera.alfie.repository.customer.CustomerSession
import com.mindera.alfie.repository.customer.CustomerSessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Whether the Sign-in expiry message shows: from an expiry until it's dealt with or the Shopper signs in again. */
@HiltViewModel
class SignInExpiryViewModel @Inject constructor(
    customerSessionRepository: CustomerSessionRepository
) : ViewModel() {

    private val _isMessageShown = MutableStateFlow(false)
    val isMessageShown = _isMessageShown.asStateFlow()

    init {
        viewModelScope.launch {
            customerSessionRepository.getSignInExpiries().collect { _isMessageShown.value = true }
        }
        viewModelScope.launch {
            customerSessionRepository.getSession()
                .filterIsInstance<CustomerSession.SignedIn>()
                .collect { _isMessageShown.value = false }
        }
    }

    /** Dismissed, its Sign in tapped, or replaced by another message. */
    fun onMessageGone() {
        _isMessageShown.value = false
    }
}
