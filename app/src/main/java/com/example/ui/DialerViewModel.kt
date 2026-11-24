package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ContactItem
import com.example.data.DialerRepository
import com.example.data.SecureSessionStore
import com.example.data.local.CallDirection
import com.example.data.local.CallLogEntity
import com.example.sip.CallUiState
import com.example.sip.SIP_USERNAME_REGEX
import com.example.sip.SipAccountStatus
import com.example.sip.SipConnectionState
import com.example.sip.SipManager
import com.example.sip.SipTransportProtocol
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DialerTab {
    PHONE,
    CONTACTS
}

data class LoginUiState(
    val username: String = "",
    val password: String = "",
    val transport: SipTransportProtocol = SipTransportProtocol.UDP,
    val rememberMe: Boolean = true,
    val usernameError: String? = null,
    val passwordError: String? = null
)

data class DialerUiState(
    val isLoggedIn: Boolean = false,
    val activeTab: DialerTab = DialerTab.PHONE,
    val isDialpadOpen: Boolean = false,
    val dialedNumber: String = "",
    val contactSearchQuery: String = "",
    val isEditMode: Boolean = false,
    val selectedLogIds: Set<Long> = emptySet(),
    val callDetailNumber: String? = null,
    val contactDetailId: String? = null,
    val showAccountInfoDialog: Boolean = false,
    val showAddContactDialog: Boolean = false,
    val addContactPrefillPhone: String = "",
    val hasContactsPermission: Boolean = false
)

class DialerViewModel(application: Application) : AndroidViewModel(application) {

    private val sessionStore = SecureSessionStore(application)
    private val repository = DialerRepository(application)
    val sipManager: SipManager = SipManager.getInstance(application)

    val connectionState: StateFlow<SipConnectionState> = sipManager.connectionState
    val accountStatus: StateFlow<SipAccountStatus> = sipManager.accountStatus
    val callState: StateFlow<CallUiState> = sipManager.callState

    val callLogs: StateFlow<List<CallLogEntity>> = repository.callLogs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    val contacts: StateFlow<List<ContactItem>> = repository.contacts.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    private val _loginState = MutableStateFlow(
        LoginUiState(transport = sessionStore.getPreferredTransport())
    )
    val loginState: StateFlow<LoginUiState> = _loginState.asStateFlow()

    private val _uiState = MutableStateFlow(DialerUiState())
    val uiState: StateFlow<DialerUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        sipManager.setDisplayNameResolver { number ->
            val targetDigits = DialerRepository.normalizeDigits(number)
            if (targetDigits.isEmpty()) return@setDisplayNameResolver null
            contacts.value.firstOrNull { item ->
                val contactDigits = DialerRepository.normalizeDigits(item.phoneNumber)
                contactDigits.isNotEmpty() &&
                    (contactDigits == targetDigits ||
                        (targetDigits.length >= 7 && contactDigits.endsWith(targetDigits.takeLast(10))))
            }?.name
        }

        // Observe completed SIP calls and persist them to Room automatically
        viewModelScope.launch {
            sipManager.completedCalls.collect { event ->
                val direction = when {
                    event.isIncoming && !event.wasConnected -> CallDirection.MISSED
                    event.isIncoming -> CallDirection.INCOMING
                    else -> CallDirection.OUTGOING
                }
                val formattedDur = "%02d:%02d".format(event.durationSeconds / 60, event.durationSeconds % 60)
                val statusLabel = when {
                    direction == CallDirection.MISSED -> event.endReason.ifBlank { "Missed" }
                    direction == CallDirection.INCOMING -> "Incoming ($formattedDur)"
                    event.wasConnected -> "Outgoing ($formattedDur)"
                    else -> "Outgoing (${event.endReason})"
                }
                repository.logCall(
                    number = event.number,
                    displayName = event.displayName,
                    direction = direction,
                    durationSeconds = event.durationSeconds,
                    statusLabel = statusLabel
                )
            }
        }

        // Forward SIP engine feedback messages to UI snackbars
        viewModelScope.launch {
            sipManager.feedbackMessages.collect { msg ->
                _messages.emit(msg)
            }
        }

        restoreSavedSessionIfPresent()
        refreshDeviceContacts()
    }

    private fun restoreSavedSessionIfPresent() {
        val saved = sessionStore.getSavedSession() ?: return
        _loginState.update {
            it.copy(
                username = saved.username,
                password = saved.password,
                transport = saved.transport,
                rememberMe = saved.rememberMe
            )
        }
        _uiState.update { it.copy(isLoggedIn = true) }
        sipManager.login(saved.username, saved.password, saved.transport)
    }

    fun refreshDeviceContacts() {
        viewModelScope.launch {
            val granted = repository.refreshDeviceContacts()
            _uiState.update { it.copy(hasContactsPermission = granted) }
        }
    }

    // --- Login Actions ---

    fun onLoginUsernameChange(raw: String) {
        val digitsOnly = raw.filter { it.isDigit() }.take(11)
        val liveError = when {
            digitsOnly.isEmpty() -> null
            digitsOnly.length >= 5 && !digitsOnly.startsWith("09649") ->
                "Number must start with 09649 (e.g., 09649200610)."
            else -> null
        }
        _loginState.update {
            it.copy(username = digitsOnly, usernameError = liveError)
        }
    }

    fun onLoginPasswordChange(value: String) {
        _loginState.update {
            it.copy(password = value, passwordError = null)
        }
    }

    fun onLoginTransportSelected(transport: SipTransportProtocol) {
        _loginState.update { it.copy(transport = transport) }
    }

    fun onRememberMeToggle(checked: Boolean) {
        _loginState.update { it.copy(rememberMe = checked) }
    }

    fun fillSampleCredentials() {
        _loginState.update {
            it.copy(
                username = "09649200610",
                password = it.password.ifBlank { "BanglaCall@2026" },
                usernameError = null,
                passwordError = null
            )
        }
    }

    fun submitLogin() {
        val form = _loginState.value
        val validUser = SIP_USERNAME_REGEX.matches(form.username)
        val validPass = form.password.isNotBlank()

        if (!validUser || !validPass) {
            _loginState.update {
                it.copy(
                    usernameError = if (!validUser) {
                        "Enter a valid 11-digit number starting with 09649 (e.g., 09649200610)."
                    } else null,
                    passwordError = if (!validPass) {
                        "Please enter your SIP account password."
                    } else null
                )
            }
            return
        }

        sessionStore.saveSession(
            username = form.username,
            password = form.password,
            transport = form.transport,
            rememberMe = form.rememberMe
        )
        sipManager.login(form.username, form.password, form.transport)
        _uiState.update { it.copy(isLoggedIn = true) }
        viewModelScope.launch {
            _messages.emit("Registering ${form.username} on sip.amarip.net (${form.transport.label})…")
        }
    }

    fun logout() {
        sessionStore.clearSession()
        sipManager.logout()
        _uiState.value = DialerUiState(
            isLoggedIn = false,
            hasContactsPermission = _uiState.value.hasContactsPermission
        )
        _loginState.update {
            it.copy(password = "", usernameError = null, passwordError = null)
        }
    }

    // --- SIP Account & Menu Actions ---

    fun reRegisterSip() {
        sipManager.reRegister()
        viewModelScope.launch { _messages.emit("Re-registering with sip.amarip.net…") }
    }

    fun switchTransport(transport: SipTransportProtocol) {
        sessionStore.updateTransport(transport)
        _loginState.update { it.copy(transport = transport) }
        sipManager.updateTransport(transport)
        viewModelScope.launch {
            _messages.emit("Switched transport to ${transport.label} — re-registering…")
        }
    }

    fun setAccountInfoDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(showAccountInfoDialog = visible) }
    }

    // --- Main Tabs & Edit Mode ---

    fun selectTab(tab: DialerTab) {
        _uiState.update {
            it.copy(
                activeTab = tab,
                isDialpadOpen = if (tab == DialerTab.CONTACTS) false else it.isDialpadOpen,
                isEditMode = if (tab == DialerTab.CONTACTS) false else it.isEditMode,
                selectedLogIds = if (tab == DialerTab.CONTACTS) emptySet() else it.selectedLogIds
            )
        }
    }

    fun toggleEditMode() {
        _uiState.update {
            val next = !it.isEditMode
            it.copy(
                activeTab = DialerTab.PHONE,
                isEditMode = next,
                selectedLogIds = emptySet(),
                isDialpadOpen = if (next) false else it.isDialpadOpen
            )
        }
    }

    fun toggleLogSelection(id: Long) {
        _uiState.update { state ->
            val updated = state.selectedLogIds.toMutableSet()
            if (!updated.add(id)) updated.remove(id)
            state.copy(selectedLogIds = updated)
        }
    }

    fun toggleSelectAllLogs() {
        val allIds = callLogs.value.map { it.id }.toSet()
        _uiState.update { state ->
            val next = if (state.selectedLogIds.size == allIds.size) emptySet() else allIds
            state.copy(selectedLogIds = next)
        }
    }

    fun deleteSelectedCallLogs() {
        val ids = _uiState.value.selectedLogIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.deleteCallLogs(ids)
            _uiState.update { it.copy(isEditMode = false, selectedLogIds = emptySet()) }
            _messages.emit("Deleted ${ids.size} call log(s)")
        }
    }

    fun clearAllCallLogs() {
        viewModelScope.launch {
            repository.clearAllCallLogs()
            _uiState.update { it.copy(isEditMode = false, selectedLogIds = emptySet()) }
            _messages.emit("Call history cleared")
        }
    }

    // --- Dialpad & Calling ---

    fun openDialpad() {
        _uiState.update {
            it.copy(
                activeTab = DialerTab.PHONE,
                isEditMode = false,
                isDialpadOpen = true
            )
        }
    }

    fun closeDialpad() {
        _uiState.update { it.copy(isDialpadOpen = false) }
    }

    fun appendDialDigit(digit: Char) {
        sipManager.playKeypadTone(digit)
        _uiState.update { it.copy(dialedNumber = (it.dialedNumber + digit).take(24)) }
    }

    fun backspaceDialDigit() {
        _uiState.update {
            if (it.dialedNumber.isNotEmpty()) it.copy(dialedNumber = it.dialedNumber.dropLast(1)) else it
        }
    }

    fun clearDialedNumber() {
        _uiState.update { it.copy(dialedNumber = "") }
    }

    fun placeCallFromDialpad() {
        val number = _uiState.value.dialedNumber.trim()
        if (number.isEmpty()) {
            val latest = callLogs.value.firstOrNull()?.number
            if (!latest.isNullOrBlank()) {
                _uiState.update { it.copy(dialedNumber = latest) }
            } else {
                viewModelScope.launch { _messages.emit("Enter a number to call") }
            }
            return
        }
        _uiState.update { it.copy(dialedNumber = "", isDialpadOpen = false) }
        placeCall(number, null)
    }

    fun placeCall(number: String, displayName: String? = null) {
        sipManager.makeCall(number, displayName)
    }

    // --- Contacts & Details ---

    fun onContactSearchChange(query: String) {
        _uiState.update { it.copy(contactSearchQuery = query) }
    }

    fun openCallDetails(number: String) {
        _uiState.update { it.copy(callDetailNumber = number, isDialpadOpen = false) }
    }

    fun closeCallDetails() {
        _uiState.update { it.copy(callDetailNumber = null) }
    }

    fun openContactDetails(contactId: String) {
        _uiState.update { it.copy(contactDetailId = contactId) }
    }

    fun closeContactDetails() {
        _uiState.update { it.copy(contactDetailId = null) }
    }

    fun openAddContactDialog(prefillPhone: String = "") {
        _uiState.update {
            it.copy(
                showAddContactDialog = true,
                addContactPrefillPhone = prefillPhone
            )
        }
    }

    fun closeAddContactDialog() {
        _uiState.update { it.copy(showAddContactDialog = false, addContactPrefillPhone = "") }
    }

    fun saveNewLocalContact(name: String, phone: String) {
        if (name.isBlank() || phone.isBlank()) {
            viewModelScope.launch { _messages.emit("Please enter both name and number") }
            return
        }
        viewModelScope.launch {
            repository.addLocalContact(name, phone)
            closeAddContactDialog()
            _messages.emit("Saved $name to Contacts")
        }
    }

    fun toggleLocalContactFavorite(contact: ContactItem) {
        val localId = contact.localId ?: return
        viewModelScope.launch {
            repository.toggleLocalFavorite(localId, !contact.isFavorite)
        }
    }

    fun deleteLocalContact(contact: ContactItem) {
        val localId = contact.localId ?: return
        viewModelScope.launch {
            repository.deleteLocalContact(localId)
            closeContactDetails()
            _messages.emit("Deleted ${contact.name}")
        }
    }

    fun notifyMessage(text: String) {
        viewModelScope.launch { _messages.emit(text) }
    }
}
