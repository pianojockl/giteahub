package org.pianojockl.giteahub.ui.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pianojockl.giteahub.data.AccountRepository
import org.pianojockl.giteahub.data.friendlyMessage
import org.pianojockl.giteahub.data.model.Account
import org.pianojockl.giteahub.data.model.ForgeKind

class AccountsViewModel(private val repository: AccountRepository) : ViewModel() {

    val accounts: StateFlow<List<Account>> = repository.accounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _adding = MutableStateFlow(false)
    val adding: StateFlow<Boolean> = _adding.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _addedEvent = MutableStateFlow(0L)
    val addedEvent: StateFlow<Long> = _addedEvent.asStateFlow()

    fun add(kind: ForgeKind, serverUrl: String, token: String) {
        if (_adding.value) return
        viewModelScope.launch {
            _adding.value = true
            _error.value = null
            _message.value = null
            repository.add(kind, serverUrl, token)
                .onSuccess {
                    _message.value = "Connected as @${it.username} on ${it.kind.label}."
                    _addedEvent.value = System.currentTimeMillis()
                }
                .onFailure { _error.value = friendlyMessage(it) }
            _adding.value = false
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            _error.value = null
            runCatching { repository.delete(id) }
                .onSuccess { _message.value = "Account removed. Its favorites were kept." }
                .onFailure { _error.value = friendlyMessage(it) }
        }
    }

    fun clearMessages() {
        _error.value = null
        _message.value = null
    }
}
