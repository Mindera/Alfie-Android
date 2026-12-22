package com.mindera.alfie.feature.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mindera.alfie.feature.account.factory.AccountUIFactory
import com.mindera.alfie.feature.account.factory.SignOutAction
import com.mindera.alfie.feature.account.model.AccountEvent
import com.mindera.alfie.feature.account.model.AccountEvent.OpenEntry
import com.mindera.alfie.feature.account.model.AccountUIState
import com.mindera.alfie.feature.account.model.AccountUIState.Loaded
import com.mindera.alfie.feature.account.model.AccountUIState.Loading
import com.mindera.alfie.feature.uievent.UIEventEmitter
import com.mindera.alfie.feature.uievent.UIEventEmitterDelegate
import com.mindera.alfie.repository.customer.CustomerSessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
internal class AccountViewModel @Inject constructor(
    private val accountUIFactory: AccountUIFactory,
    private val customerSessionRepository: CustomerSessionRepository,
    uiEventEmitterDelegate: UIEventEmitterDelegate
) : ViewModel(), UIEventEmitter by uiEventEmitterDelegate {

    private val _state: MutableStateFlow<AccountUIState> = MutableStateFlow(Loading)
    val state = _state.asStateFlow()

    init {
        collectSession()
    }

    fun handleEvent(event: AccountEvent) {
        when (event) {
            is OpenEntry -> openAccountEntry(event = event)
        }
    }

    // Rebuilds the menu whenever the Shopper signs in or out.
    private fun collectSession() {
        viewModelScope.launch {
            customerSessionRepository.getSession().collectLatest { session ->
                _state.value = Loaded(accountUI = accountUIFactory(session))
            }
        }
    }

    private fun openAccountEntry(event: OpenEntry) {
        if (event.uiEvent == SignOutAction) signOut() else emitUIEvent(event.uiEvent)
    }

    // No confirmation. The session going signed out rebuilds the menu.
    private fun signOut() {
        viewModelScope.launch { customerSessionRepository.signOut() }
    }
}
