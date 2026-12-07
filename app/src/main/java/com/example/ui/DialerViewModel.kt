package com.example.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.R
import com.example.data.BangladeshNumberUtils
import com.example.data.CallRecordingPlayer
import com.example.data.CallUsageFilter
import com.example.data.CallUsageStatsCalculator
import com.example.data.ClipboardPhoneParser
import com.example.data.WeeklyCallUsageSummary
import com.example.data.ContactItem
import com.example.data.ContactPhoneType
import com.example.data.DialerRepository
import com.example.data.DualSimCallButtonStyle
import com.example.data.RecordingPlaybackState
import com.example.data.SecureSessionStore
import com.example.data.T9ContactIndex
import com.example.data.T9ContactMatch
import com.example.data.T9SearchEngine
import com.example.data.local.CallDirection
import com.example.data.local.CallLogEntity
import com.example.data.local.CallNoteEntity
import com.example.data.local.CallRecordingEntity
import com.example.data.local.ScheduledCallEntity
import com.example.security.ScreenPrivacyController
import com.example.simbalance.BdSimOperator
import com.example.simbalance.CachedSimBalanceSnapshot
import com.example.simbalance.ParsedSimBalanceInfo
import com.example.simbalance.SimBalanceConsent
import com.example.simbalance.SimBalanceParser
import com.example.simbalance.SimBalancePolicy
import com.example.simbalance.SimBalanceSetupStep
import com.example.simbalance.SimBalanceStatus
import com.example.simbalance.SimBalanceUiState
import com.example.simbalance.SimBalanceUssdClient
import com.example.simbalance.SimUssdOutcome
import com.example.sip.AppCallingMode
import com.example.sip.CallOverlayController
import com.example.sip.CallOverlayPresentationPolicy
import com.example.sip.CallUiState
import com.example.sip.FloatingOverlayStyle
import com.example.sip.FloatingOverlayThemeMode
import com.example.sip.MAX_SIP_ACCOUNTS
import com.example.sip.MizuBalanceEngine
import com.example.sip.MizuBalanceFetchResult
import com.example.sip.MizuBalanceSource
import com.example.sip.MizuBalanceStore
import com.example.sip.MizuBalanceUiState
import com.example.sip.MizuSipBalanceSignal
import com.example.sip.OverlayPermissionChecker
import com.example.sip.SIP_DEFAULT_DOMAIN
import com.example.sip.SipAccountBillingUiState
import com.example.sip.SipAccountConfig
import com.example.sip.SipAccountRuntimeState
import com.example.sip.SipAccountStatus
import com.example.sip.SipAudioCodecItem
import com.example.sip.SipBalanceConsent
import com.example.sip.SipBillingClient
import com.example.sip.SipBillingFetchResult
import com.example.sip.SipBillingProvider
import com.example.sip.SipConnectionState
import com.example.sip.SipForegroundService
import com.example.sip.SipManager
import com.example.sip.SipServerSuggestion
import com.example.sip.SipTransportProtocol
import com.example.sip.isValidOutboundProxy
import com.example.sip.isValidSipServer
import com.example.sip.isValidSipUsername
import com.example.sip.parseSipPort
import com.example.sip.resolveAccountDisplayName
import com.example.telecom.MissedCallNotifier
import com.example.telecom.OemRecordingHelper
import com.example.telecom.ScheduledCallReminderManager
import com.example.telecom.SimCallBridge
import com.example.telecom.TelecomHelper
import com.example.telecom.TelecomSimInfo
import com.example.ui.components.DialerHeightConfig
import com.example.ui.theme.AppColorSource
import com.example.ui.theme.AppCustomColorShade
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.ThemePreferenceController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private data class PreNormalizedCallLog(
    val entity: CallLogEntity,
    val normalizedDigits: String,
    val canonicalKey: String
)

enum class DialerTab {
    PHONE,
    CONTACTS
}

enum class CallHistoryFilter {
    ALL,
    MISSED,
    INCOMING,
    OUTGOING
}

data class AccountPickerTarget(
    val number: String,
    val displayName: String? = null,
    val clearDialAfter: Boolean = false,
    val includeSimOptions: Boolean = false,
    val useCenteredDialog: Boolean = false
)

data class LoginUiState(
    val serverDomain: String = SIP_DEFAULT_DOMAIN,
    val serverPort: String = "",
    val transport: SipTransportProtocol = SipTransportProtocol.UDP,
    val outboundProxy: String = "",
    val accountName: String = "",
    val username: String = "",
    val authUsername: String = "",
    val password: String = "",
    val rememberMe: Boolean = true,
    val serverError: String? = null,
    val portError: String? = null,
    val outboundProxyError: String? = null,
    val usernameError: String? = null,
    val passwordError: String? = null
)

data class DialerUiState(
    val callingMode: AppCallingMode = AppCallingMode.UNSET,
    val isSipFeatureEnabled: Boolean = true,
    val isDefaultDialer: Boolean = false,
    val showSetDefaultDialerBanner: Boolean = false,
    val pendingSetupOverlayCheck: Boolean = false,
    val showSipSwipeHint: Boolean = false,
    val isLoggedIn: Boolean = false,
    val activeTab: DialerTab = DialerTab.PHONE,
    val callHistoryFilter: CallHistoryFilter = CallHistoryFilter.ALL,
    val isDialpadOpen: Boolean = false,
    val dialedNumber: String = "",
    val clipboardSuggestedNumber: String? = null,
    val contactSearchQuery: String = "",
    val isEditMode: Boolean = false,
    val selectedLogIds: Set<Long> = emptySet(),
    val callDetailNumber: String? = null,
    val contactDetailId: String? = null,
    val showSettingsScreen: Boolean = false,
    val showThemeSettingsScreen: Boolean = false,
    val showFloatingOverlayScreen: Boolean = false,
    val showFloatingOverlayStyleScreen: Boolean = false,
    val showCallingAccountsScreen: Boolean = false,
    val showAudioCodecsScreen: Boolean = false,
    val showUsageStatisticsScreen: Boolean = false,
    val usageStatsFilter: CallUsageFilter = CallUsageFilter.ALL,
    val showCallLogImporterScreen: Boolean = false,
    val showCallRecordingScreen: Boolean = false,
    val showBalanceSettingsScreen: Boolean = false,
    val showScheduledCallsScreen: Boolean = false,
    val showAppInfoScreen: Boolean = false,
    val showOverlayPermissionDialog: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val isFloatingOverlayEnabled: Boolean = false,
    val floatingOverlayStyle: FloatingOverlayStyle = FloatingOverlayStyle.CLASSIC_PILL,
    val floatingOverlayThemeMode: FloatingOverlayThemeMode = FloatingOverlayThemeMode.SYSTEM,
    val showAddContactDialog: Boolean = false,
    val addContactPrefillPhone: String = "",
    val editingContact: ContactItem? = null,
    val pendingDeleteContact: ContactItem? = null,
    val undoDeleteContact: ContactItem? = null,
    val undoDeleteNote: CallNoteEntity? = null,
    val hasContactsPermission: Boolean = false,
    val autoRecordCalls: Boolean = false,
    val noiseCancellationEnabled: Boolean = true,
    val hasPrivilegedSimRecording: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val colorSource: AppColorSource = AppColorSource.DEFAULT,
    val customColorShade: AppCustomColorShade = AppCustomColorShade.OCEAN,
    val dialpadHeightScale: Float = DialerHeightConfig.DEFAULT_SCALE,
    val dualSimCallButtonStyle: DualSimCallButtonStyle = DualSimCallButtonStyle.AUTO,
    val spamNumbers: Set<String> = emptySet(),
    val displayNameHistory: List<String> = emptyList(),
    val serverSuggestionHistory: List<SipServerSuggestion> = emptyList(),
    val pendingAccountPickerTarget: AccountPickerTarget? = null,
    val activeFeatureSuggestion: FeatureSuggestion? = null,
    val screenPrivacyLockEnabled: Boolean = false,
    val showProviderNameOnNotification: Boolean = true,
    val recentlyImportedCdrUuids: Set<String> = emptySet(),
    val isBannerCdrImporting: Boolean = false,
    val importingCdrAccountIds: Set<String> = emptySet(),
    val callLogImporterAuthAccountId: String? = null,
    val balancePromptAccountId: String? = null,
    val balanceUnavailableAccountId: String? = null,
    val billingPasswordPromptAccountId: String? = null
) {
    val effectiveSipEnabled: Boolean
        get() = callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP || isSipFeatureEnabled
}

class DialerViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val sessionStore = SecureSessionStore(application)
    private val repository = DialerRepository(application)
    private val recordingPlayer = CallRecordingPlayer(application) { recordingId, actualSeconds ->
        viewModelScope.launch {
            repository.updateRecordingDuration(recordingId, actualSeconds)
        }
    }
    val sipManager: SipManager = SipManager.getInstance(application)

    val connectionState: StateFlow<SipConnectionState> = sipManager.connectionState
    val accountStates: StateFlow<List<SipAccountRuntimeState>> = sipManager.accountStates
    val accountStatus: StateFlow<SipAccountStatus> = sipManager.accountStatus
    val audioCodecs: StateFlow<List<SipAudioCodecItem>> = sipManager.audioCodecs
    val playbackState: StateFlow<RecordingPlaybackState> = recordingPlayer.playbackState

    // Unified CallUiState combining native Telecom SIM calls and Linphone SIP UDP calls
    val callState: StateFlow<CallUiState> = combine(
        sipManager.callState,
        SimCallBridge.callState
    ) { sipCall, simCall ->
        if (simCall.isActive) simCall else sipCall
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = CallUiState()
    )

    private val _configuredAccounts = MutableStateFlow<List<SipAccountConfig>>(emptyList())
    val configuredAccounts: StateFlow<List<SipAccountConfig>> = _configuredAccounts.asStateFlow()

    private val _billingStates = MutableStateFlow<Map<String, SipAccountBillingUiState>>(emptyMap())
    val billingStates: StateFlow<Map<String, SipAccountBillingUiState>> = _billingStates.asStateFlow()
    private val inFlightBillingIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val inFlightCdrCheckIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private var cdrHighlightClearJob: Job? = null

    // Isolated MizuDroid-style universal SIP balance state (strictly separate from BanglaCall/Weblink billing)
    private val mizuBalanceStore = MizuBalanceStore(application)
    private val _universalSipBalanceEnabled = MutableStateFlow(mizuBalanceStore.isEnabled())
    val universalSipBalanceEnabled: StateFlow<Boolean> = _universalSipBalanceEnabled.asStateFlow()
    private val _mizuBalanceStates = MutableStateFlow<Map<String, MizuBalanceUiState>>(emptyMap())
    val mizuBalanceStates: StateFlow<Map<String, MizuBalanceUiState>> = _mizuBalanceStates.asStateFlow()
    private val _mizuBalanceDialogAccountId = MutableStateFlow<String?>(null)
    val mizuBalanceDialogAccountId: StateFlow<String?> = _mizuBalanceDialogAccountId.asStateFlow()
    private val inFlightMizuBalanceIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    private val _activeSims = MutableStateFlow<List<TelecomSimInfo>>(emptyList())
    val activeSims: StateFlow<List<TelecomSimInfo>> = _activeSims.asStateFlow()

    // Bangladeshi SIM Card Balance state (Default Dialer + SIP mode only, isolated from SIP billing)
    private val simUssdClient = SimBalanceUssdClient(application)
    private val _simBalanceEnabled = MutableStateFlow(
        sessionStore.getSimBalanceConsent() == SimBalanceConsent.ENABLED
    )
    val simBalanceEnabled: StateFlow<Boolean> = _simBalanceEnabled.asStateFlow()
    private val _simBalanceStates = MutableStateFlow<List<SimBalanceUiState>>(emptyList())
    val simBalanceStates: StateFlow<List<SimBalanceUiState>> = _simBalanceStates.asStateFlow()
    private val _simBalanceSetupStep = MutableStateFlow(SimBalanceSetupStep.NONE)
    val simBalanceSetupStep: StateFlow<SimBalanceSetupStep> = _simBalanceSetupStep.asStateFlow()
    private val _simOperatorDrafts = MutableStateFlow<Map<String, BdSimOperator>>(emptyMap())
    val simOperatorDrafts: StateFlow<Map<String, BdSimOperator>> = _simOperatorDrafts.asStateFlow()
    private val _simBalanceDetailKey = MutableStateFlow<String?>(null)
    val simBalanceDetailKey: StateFlow<String?> = _simBalanceDetailKey.asStateFlow()
    private var simPostCallBalanceJob: Job? = null
    private var simUssdBatchJob: Job? = null

    val callLogs: StateFlow<List<CallLogEntity>> = repository.callLogs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    private val softDeletedContactIds = MutableStateFlow<Set<String>>(emptySet())
    private var undoDeleteJob: Job? = null
    private var pendingUndoContact: ContactItem? = null
    private val softDeletedNoteIds = MutableStateFlow<Set<Long>>(emptySet())
    private var undoDeleteNoteJob: Job? = null
    private var pendingUndoNote: CallNoteEntity? = null
    private var callLogContentObserver: ContentObserver? = null
    private var callLogObserverRefreshJob: Job? = null
    private var postSimCallRefreshJob: Job? = null

    val contacts: StateFlow<List<ContactItem>> = combine(
        repository.contacts,
        softDeletedContactIds
    ) { allContacts, hiddenIds ->
        if (hiddenIds.isEmpty()) allContacts
        else allContacts.filterNot { it.id in hiddenIds }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    val recordings: StateFlow<List<CallRecordingEntity>> = repository.recordings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    val callNotes: StateFlow<List<CallNoteEntity>> = combine(
        repository.callNotes,
        softDeletedNoteIds
    ) { allNotes, hiddenIds ->
        if (hiddenIds.isEmpty()) allNotes
        else allNotes.filterNot { it.id in hiddenIds }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    val scheduledCalls: StateFlow<List<ScheduledCallEntity>> = repository.scheduledCalls.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    private val _loginState = MutableStateFlow(LoginUiState())
    val loginState: StateFlow<LoginUiState> = _loginState.asStateFlow()

    private val initialOverlayGranted =
        OverlayPermissionChecker.hasVerifiedOverlayPermission(application, forceLiveProbe = true)
    private val initialOverlayEnabled = initialOverlayGranted && sessionStore.isFloatingOverlayEnabled()
    private val initialOverlayStyle = sessionStore.getFloatingOverlayStyle().also {
        CallOverlayController.setRuntimeStyle(it)
    }
    private val initialOverlayThemeMode = sessionStore.getFloatingOverlayThemeMode().also {
        CallOverlayController.setRuntimeThemeMode(it)
    }

    private val _uiState = MutableStateFlow(
        DialerUiState(
            callingMode = sessionStore.getCallingMode(),
            isSipFeatureEnabled = sessionStore.isSipFeatureEnabled(),
            isDefaultDialer = sessionStore.getCallingMode() == AppCallingMode.DEFAULT_DIALER_PLUS_SIP &&
                TelecomHelper.isDefaultDialer(application),
            hasOverlayPermission = initialOverlayGranted,
            isFloatingOverlayEnabled = initialOverlayEnabled,
            floatingOverlayStyle = initialOverlayStyle,
            floatingOverlayThemeMode = initialOverlayThemeMode,
            autoRecordCalls = sessionStore.isAutoRecordEnabled(),
            noiseCancellationEnabled = sessionStore.isNoiseCancellationEnabled(),
            hasPrivilegedSimRecording = OemRecordingHelper.hasPrivilegedVoiceCallGrant(application),
            themeMode = sessionStore.getAppThemeMode(),
            colorSource = sessionStore.getAppColorSource(),
            customColorShade = sessionStore.getCustomColorShade(),
            dialpadHeightScale = sessionStore.getDialpadHeightScale(),
            dualSimCallButtonStyle = sessionStore.getDualSimCallButtonStyle(),
            spamNumbers = sessionStore.getSpamNumbers() + sessionStore.getBlockedNumbers(),
            displayNameHistory = sessionStore.getDisplayNameHistory(),
            serverSuggestionHistory = sessionStore.getServerSuggestionHistory(),
            screenPrivacyLockEnabled = sessionStore.isScreenPrivacyLockEnabled(),
            showProviderNameOnNotification = sessionStore.isShowProviderNameOnNotification()
        )
    )
    val uiState: StateFlow<DialerUiState> = _uiState.asStateFlow()

    // Pre-indexed T9 contact search & pre-normalized call-log filtering on Dispatchers.Default
    // eliminates main-thread typing lag on large contact lists and call histories.
    private val t9ContactIndex: StateFlow<T9ContactIndex> = contacts
        .map { list -> T9SearchEngine.buildIndex(list) }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = T9ContactIndex(emptyList())
        )

    private val indexedCallLogs: StateFlow<List<PreNormalizedCallLog>> = callLogs
        .map { list ->
            list.map { log ->
                PreNormalizedCallLog(
                    entity = log,
                    normalizedDigits = DialerRepository.normalizeDigits(log.number),
                    canonicalKey = BangladeshNumberUtils.canonicalKey(log.number)
                )
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val t9Matches: StateFlow<List<T9ContactMatch>> = combine(
        _uiState.map { it.dialedNumber }.distinctUntilChanged(),
        t9ContactIndex
    ) { dialed, index ->
        if (dialed.isBlank()) emptyList() else T9SearchEngine.searchIndexed(dialed, index)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val filteredCallLogs: StateFlow<List<CallLogEntity>> = combine(
        indexedCallLogs,
        _uiState.map { it.dialedNumber }.distinctUntilChanged(),
        _uiState.map { it.callHistoryFilter }.distinctUntilChanged()
    ) { logs, dialed, filter ->
        val byFilter = when (filter) {
            CallHistoryFilter.ALL -> logs
            CallHistoryFilter.MISSED -> logs.filter { it.entity.callDirection == CallDirection.MISSED }
            CallHistoryFilter.INCOMING -> logs.filter { it.entity.callDirection == CallDirection.INCOMING }
            CallHistoryFilter.OUTGOING -> logs.filter { it.entity.callDirection == CallDirection.OUTGOING }
        }
        val query = DialerRepository.normalizeDigits(dialed)
        if (query.isEmpty()) {
            byFilter.map { it.entity }
        } else {
            val canonicalQuery = BangladeshNumberUtils.canonicalKey(dialed)
            byFilter.mapNotNull { entry ->
                val matched = entry.normalizedDigits.contains(query) ||
                    (canonicalQuery.isNotEmpty() && entry.canonicalKey.contains(canonicalQuery)) ||
                    (entry.entity.displayName?.contains(dialed, ignoreCase = true) == true)
                if (matched) entry.entity else null
            }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    // 7-day Usage Statistics summary (preview always uses ALL; full screen follows usageStatsFilter)
    val weeklyUsagePreviewSummary: StateFlow<WeeklyCallUsageSummary> = callLogs
        .map { logs ->
            CallUsageStatsCalculator.computeLast7Days(
                logs = logs,
                filter = CallUsageFilter.ALL
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = CallUsageStatsCalculator.computeLast7Days(emptyList(), CallUsageFilter.ALL)
        )

    val weeklyUsageSummary: StateFlow<WeeklyCallUsageSummary> = combine(
        callLogs,
        _uiState.map { it.usageStatsFilter }.distinctUntilChanged()
    ) { logs, filter ->
        CallUsageStatsCalculator.computeLast7Days(
            logs = logs,
            filter = filter
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = CallUsageStatsCalculator.computeLast7Days(emptyList(), CallUsageFilter.ALL)
        )

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var rememberMeSession: Boolean = true
    private var pendingOverlayOptIn: Boolean = false
    private var pendingFirstOpenOverlayPrompt: Boolean = false
    private var lastDismissedClipboardNumber: String? = sessionStore.getLastDetectedClipboardNumber()

    init {
        val autoRecord = sessionStore.isAutoRecordEnabled()
        val noiseCancel = sessionStore.isNoiseCancellationEnabled()
        ThemePreferenceController.setThemeMode(sessionStore.getAppThemeMode())
        ThemePreferenceController.setColorSource(sessionStore.getAppColorSource())
        ThemePreferenceController.setCustomColorShade(sessionStore.getCustomColorShade())
        sipManager.setAutoRecordEnabled(autoRecord)
        sipManager.setNoiseCancellationEnabled(noiseCancel)
        SimCallBridge.init(appContext)
        SimCallBridge.setAutoRecordEnabled(autoRecord)
        SimCallBridge.setNoiseCancellationEnabled(noiseCancel)

        sipManager.setDisplayNameResolver { number ->
            findContactByNumber(number)?.name
        }

        sipManager.setPhotoUriResolver { number ->
            findContactByNumber(number)?.photoUri
        }

        SimCallBridge.setContactResolver { number ->
            val match = findContactByNumber(number)
            Pair(match?.name, match?.photoUri)
        }

        // Forward SIP & SIM engine feedback messages to UI snackbars
        // (Completed SIP call logs and SIM/SIP recordings are persisted process-wide in CLrosSipApplication)
        viewModelScope.launch {
            sipManager.feedbackMessages.collect { msg ->
                _messages.emit(msg)
            }
        }

        viewModelScope.launch {
            SimCallBridge.feedbackMessages.collect { msg ->
                _messages.emit(msg)
            }
        }

        // Self-heal UI state immediately if WindowManager rejects overlay attachment during a call
        viewModelScope.launch {
            OverlayPermissionChecker.runtimeRevocationCounter.collect { revocations ->
                if (revocations > 0) {
                    syncOverlayPermission(clearPendingIfDenied = true, forceLiveProbe = false)
                }
            }
        }

        // Re-evaluate one-time feature suggestions when recordings save or calls finish
        viewModelScope.launch {
            sipManager.completedRecordings.collect {
                delay(150L)
                refreshFeatureSuggestion()
            }
        }
        viewModelScope.launch {
            SimCallBridge.completedRecordings.collect {
                delay(150L)
                refreshFeatureSuggestion()
            }
        }
        viewModelScope.launch {
            SimCallBridge.simCallEndedEvents.collect { endedEvent ->
                schedulePostSimCallLogSync()
                schedulePostSimCallBalanceRefresh(endedEvent.accountSlot)
                delay(150L)
                refreshFeatureSuggestion()
            }
        }
        viewModelScope.launch {
            var wasSimActive = SimCallBridge.callState.value.isActive
            SimCallBridge.callState.collect { state ->
                if (wasSimActive && !state.isActive) {
                    schedulePostSimCallLogSync()
                }
                wasSimActive = state.isActive
            }
        }
        viewModelScope.launch {
            sipManager.completedCalls.collect { event ->
                // Refresh balance ONLY after an answered SIP call where both sides talked (duration > 0)
                if (event.wasConnected && event.durationSeconds > 0) {
                    val slotIdx = (event.accountSlot - 1).coerceAtLeast(0)
                    val targetAccount = _configuredAccounts.value.getOrNull(slotIdx)
                    if (targetAccount != null) {
                        viewModelScope.launch {
                            delay(1_500L)
                            val runtime = accountStates.value.firstOrNull { it.id == targetAccount.id }
                            if (runtime?.state == SipConnectionState.REGISTERED && !runtime.isPaused) {
                                maybeRefreshBalanceForAccount(targetAccount, force = true, isUserRetry = false)
                                if (_universalSipBalanceEnabled.value &&
                                    MizuBalanceEngine.isEligibleAccount(targetAccount) &&
                                    mizuBalanceStore.getApiUrl(targetAccount.id).isBlank()
                                ) {
                                    sipManager.refreshMizuBalanceForAccount(targetAccount.id)
                                } else {
                                    maybeRefreshMizuBalanceForAccount(targetAccount, force = true)
                                }
                            }
                        }
                    }
                }
                if (event.wasConnected) {
                    delay(150L)
                    refreshFeatureSuggestion()
                }
            }
        }

        // Reconcile per-account billing state whenever configured SIP accounts change
        viewModelScope.launch {
            configuredAccounts.collect { accounts ->
                syncBillingStatesWithAccounts(accounts)
                syncMizuBalanceStatesWithAccounts(accounts)
            }
        }

        // Collect isolated passive SIP header/NOTIFY/INFO balance updates for third-party SIP accounts
        viewModelScope.launch {
            sipManager.mizuBalanceSignals.collect { signal ->
                handleIncomingMizuSipBalanceSignal(signal)
            }
        }

        // Trigger cached-cooldown balance check ONLY when a supported SIP account is Online (REGISTERED)
        viewModelScope.launch {
            accountStates.collect { runtimes ->
                val accountsById = _configuredAccounts.value.associateBy { it.id }
                runtimes.forEach { runtime ->
                    if (runtime.state == SipConnectionState.REGISTERED && !runtime.isPaused) {
                        val cfg = accountsById[runtime.id] ?: return@forEach
                        maybeRefreshBalanceForAccount(cfg, force = false, isUserRetry = false)
                        maybeRefreshMizuBalanceForAccount(cfg, force = false)
                    }
                }
            }
        }

        ScreenPrivacyController.setEnabled(sessionStore.isScreenPrivacyLockEnabled())
        restoreSavedStateOnLaunch()
        refreshDeviceContacts()
        refreshTelecomEnvironment()
        refreshFeatureSuggestion()
    }

    override fun onCleared() {
        val pending = pendingUndoContact
        if (pending != null) {
            undoDeleteJob?.cancel()
            pendingUndoContact = null
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                performPermanentContactDelete(pending)
            }
        }
        val pendingNote = pendingUndoNote
        if (pendingNote != null) {
            undoDeleteNoteJob?.cancel()
            pendingUndoNote = null
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                repository.deleteCallNoteById(pendingNote.id)
            }
        }
        callLogObserverRefreshJob?.cancel()
        postSimCallRefreshJob?.cancel()
        simPostCallBalanceJob?.cancel()
        simUssdBatchJob?.cancel()
        unregisterSystemCallLogObserver()
        recordingPlayer.release()
        super.onCleared()
    }

    private fun findContactByNumber(number: String): ContactItem? {
        val targetDigits = DialerRepository.normalizeDigits(number)
        if (targetDigits.isEmpty()) return null
        return contacts.value.firstOrNull { item ->
            item.phoneNumbers.any { entry ->
                DialerRepository.numbersMatch(entry.number, number)
            }
        }
    }

    private fun restoreSavedStateOnLaunch() {
        val storedMode = sessionStore.getCallingMode()
        val saved = sessionStore.getSavedSession()
        val savedAccounts = saved?.accounts.orEmpty()
        val storedSipEnabled = sessionStore.isSipFeatureEnabled()

        val resolvedMode = when {
            storedMode != AppCallingMode.UNSET -> storedMode
            savedAccounts.isNotEmpty() -> {
                sessionStore.setCallingMode(AppCallingMode.ONLY_SIP)
                AppCallingMode.ONLY_SIP
            }
            else -> AppCallingMode.UNSET
        }
        val effectiveSipEnabled = resolvedMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP || storedSipEnabled

        if (saved != null && savedAccounts.isNotEmpty()) {
            rememberMeSession = saved.rememberMe
            _configuredAccounts.value = savedAccounts
            val primary = savedAccounts.first()
            _loginState.update {
                it.copy(
                    serverDomain = primary.serverDomain,
                    serverPort = if (primary.effectivePort == primary.transport.defaultPort) "" else primary.effectivePort.toString(),
                    transport = primary.transport,
                    outboundProxy = primary.outboundProxy,
                    accountName = primary.displayName,
                    username = primary.username,
                    authUsername = primary.authUsername,
                    password = primary.password,
                    rememberMe = saved.rememberMe
                )
            }
        }

        sipManager.setSipFeatureEnabled(effectiveSipEnabled, savedAccounts)
        if (effectiveSipEnabled && saved != null && savedAccounts.isNotEmpty()) {
            sipManager.syncAccounts(
                accounts = savedAccounts,
                goOnline = true,
                pausedIds = sessionStore.getPausedSipAccountIds()
            )
        }

        val isSimMode = resolvedMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP
        TelecomHelper.setInCallServiceEnabled(appContext, isSimMode)
        if (!isSimMode) {
            SimCallBridge.clearForSipOnlyMode()
            _activeSims.value = emptyList()
        }

        val hasOverlay = OverlayPermissionChecker.hasVerifiedOverlayPermission(
            appContext,
            forceLiveProbe = true
        )
        val overlayOptIn = hasOverlay && sessionStore.isFloatingOverlayEnabled()
        CallOverlayController.setRuntimeOptIn(overlayOptIn)

        val isDefault = isSimMode && TelecomHelper.isDefaultDialer(appContext)
        val showRestoreDefaultBanner = computeDefaultDialerBannerVisible(resolvedMode, isDefault)
        val shouldEnterMain = when (resolvedMode) {
            AppCallingMode.DEFAULT_DIALER_PLUS_SIP -> true
            AppCallingMode.ONLY_SIP -> savedAccounts.isNotEmpty()
            AppCallingMode.UNSET -> false
        }

        _uiState.update {
            it.copy(
                callingMode = resolvedMode,
                isSipFeatureEnabled = storedSipEnabled,
                isDefaultDialer = isDefault,
                showSetDefaultDialerBanner = showRestoreDefaultBanner,
                isLoggedIn = shouldEnterMain,
                hasOverlayPermission = hasOverlay,
                isFloatingOverlayEnabled = overlayOptIn,
                showSipSwipeHint = resolvedMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP &&
                    effectiveSipEnabled &&
                    !sessionStore.hasSeenSipSwipeHint(),
                showOverlayPermissionDialog = false
            )
        }
    }

    private fun computeDefaultDialerBannerVisible(
        mode: AppCallingMode,
        isDefaultNow: Boolean
    ): Boolean {
        if (mode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) return false
        if (isDefaultNow) {
            sessionStore.markWasDefaultDialer()
            return false
        }
        return sessionStore.hasBeenDefaultDialerOnce()
    }

    fun refreshDeviceContacts() {
        viewModelScope.launch {
            val granted = repository.refreshDeviceContacts()
            _uiState.update { it.copy(hasContactsPermission = granted) }
        }
    }

    fun refreshTelecomEnvironment() {
        val currentMode = _uiState.value.callingMode
        val isSimMode = currentMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP
        if (!isSimMode) {
            unregisterSystemCallLogObserver()
            _activeSims.value = emptyList()
            syncSimBalanceStatesWithActiveSims(emptyList())
            _uiState.update {
                it.copy(
                    isDefaultDialer = false,
                    showSetDefaultDialerBanner = false
                )
            }
            viewModelScope.launch {
                repository.refreshDeviceCallLogs(includeSystemSimLogs = false)
            }
            return
        }

        ensureSystemCallLogObserverRegistered()
        val isDefault = TelecomHelper.isDefaultDialer(appContext)
        val showRestoreBanner = computeDefaultDialerBannerVisible(currentMode, isDefault)
        val sims = TelecomHelper.getActiveSims(appContext)
        _activeSims.value = sims
        syncSimBalanceStatesWithActiveSims(sims)
        _uiState.update {
            it.copy(
                isDefaultDialer = isDefault,
                showSetDefaultDialerBanner = showRestoreBanner
            )
        }
        viewModelScope.launch {
            repository.syncLocalSipLogsToDeviceIfDefaultMode()
        }
    }

    private fun ensureSystemCallLogObserverRegistered() {
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
            unregisterSystemCallLogObserver()
            return
        }
        val hasReadCallLog = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasReadCallLog || callLogContentObserver != null) return

        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                super.onChange(selfChange)
                scheduleDebouncedDeviceCallLogRefresh(delayMs = 250L)
            }
        }
        val registered = runCatching {
            appContext.contentResolver.registerContentObserver(
                CallLog.Calls.CONTENT_URI,
                true,
                observer
            )
            true
        }.getOrDefault(false)
        if (registered) {
            callLogContentObserver = observer
        }
    }

    private fun unregisterSystemCallLogObserver() {
        val observer = callLogContentObserver ?: return
        callLogContentObserver = null
        runCatching {
            appContext.contentResolver.unregisterContentObserver(observer)
        }
    }

    private fun scheduleDebouncedDeviceCallLogRefresh(delayMs: Long) {
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) return
        callLogObserverRefreshJob?.cancel()
        callLogObserverRefreshJob = viewModelScope.launch {
            delay(delayMs)
            if (_uiState.value.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
                repository.refreshDeviceCallLogs(includeSystemSimLogs = true)
            }
        }
    }

    private fun schedulePostSimCallLogSync() {
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) return
        ensureSystemCallLogObserverRegistered()
        postSimCallRefreshJob?.cancel()
        postSimCallRefreshJob = viewModelScope.launch {
            // Android Telecom writes SIM call entries asynchronously shortly after disconnect;
            // re-read quickly and once more as a safety net so the new row appears immediately.
            delay(450L)
            if (_uiState.value.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
                repository.refreshDeviceCallLogs(includeSystemSimLogs = true)
            }
            delay(1_200L)
            if (_uiState.value.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
                repository.refreshDeviceCallLogs(includeSystemSimLogs = true)
            }
        }
    }

    // --- Calling Mode Selection & Switching ---

    fun activateDefaultDialerMode(openDialpadWithHint: Boolean) {
        sessionStore.setCallingMode(AppCallingMode.DEFAULT_DIALER_PLUS_SIP)
        TelecomHelper.setInCallServiceEnabled(appContext, true)
        val sipEnabled = sessionStore.isSipFeatureEnabled()
        sipManager.setSipFeatureEnabled(sipEnabled, _configuredAccounts.value)
        val isDefault = TelecomHelper.isDefaultDialer(appContext)
        val showRestoreBanner = computeDefaultDialerBannerVisible(
            AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
            isDefault
        )
        val shouldShowHint = sipEnabled && openDialpadWithHint && !sessionStore.hasSeenSipSwipeHint()
        val hasOverlay = OverlayPermissionChecker.hasVerifiedOverlayPermission(
            appContext,
            forceLiveProbe = true
        )
        val needsFirstSetupOverlayCheck = if (hasOverlay) {
            sessionStore.markOverlayPromptShown()
            false
        } else {
            !sessionStore.hasShownOverlayPrompt()
        }
        pendingFirstOpenOverlayPrompt = needsFirstSetupOverlayCheck

        _uiState.update {
            it.copy(
                callingMode = AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
                isSipFeatureEnabled = sipEnabled,
                isDefaultDialer = isDefault,
                showSetDefaultDialerBanner = showRestoreBanner,
                pendingSetupOverlayCheck = needsFirstSetupOverlayCheck,
                isLoggedIn = true,
                hasOverlayPermission = hasOverlay,
                isFloatingOverlayEnabled = hasOverlay && sessionStore.isFloatingOverlayEnabled(),
                activeTab = if (openDialpadWithHint) DialerTab.PHONE else it.activeTab,
                isDialpadOpen = if (openDialpadWithHint) true else it.isDialpadOpen,
                showSipSwipeHint = if (sipEnabled) (shouldShowHint || it.showSipSwipeHint) else false,
                showSettingsScreen = if (openDialpadWithHint) false else it.showSettingsScreen,
                showCallingAccountsScreen = if (openDialpadWithHint) false else it.showCallingAccountsScreen,
                showOverlayPermissionDialog = false
            )
        }
        refreshTelecomEnvironment()
        refreshDeviceContacts()

        viewModelScope.launch {
            repository.syncLocalSipLogsToDeviceIfDefaultMode()
            val statusText = when {
                isDefault && sipEnabled -> "CLros Phone set as Default Phone Dialer (SIM + SIP)"
                isDefault -> "CLros Phone set as Default Phone Dialer"
                else -> "Default Dialer mode active"
            }
            _messages.emit(statusText)
        }
    }

    fun activateOnlySipMode() {
        sessionStore.setCallingMode(AppCallingMode.ONLY_SIP)
        sessionStore.clearWasDefaultDialer()
        TelecomHelper.setInCallServiceEnabled(appContext, false)
        SimCallBridge.clearForSipOnlyMode()
        _activeSims.value = emptyList()
        cancelAllSimBalanceWork()
        _simBalanceStates.value = emptyList()
        _simBalanceSetupStep.value = SimBalanceSetupStep.NONE
        _simBalanceDetailKey.value = null
        sipManager.setSipFeatureEnabled(true, _configuredAccounts.value)

        val hasSipAccounts = _configuredAccounts.value.isNotEmpty()
        val hasOverlay = OverlayPermissionChecker.hasVerifiedOverlayPermission(
            appContext,
            forceLiveProbe = true
        )
        val needsFirstSetupOverlayCheck = if (!hasSipAccounts) {
            // Defer floating overlay check until after the user saves a SIP account
            // and completes runtime permissions (mic, notifications, contacts).
            false
        } else if (hasOverlay) {
            sessionStore.markOverlayPromptShown()
            false
        } else {
            !sessionStore.hasShownOverlayPrompt()
        }
        pendingFirstOpenOverlayPrompt = needsFirstSetupOverlayCheck

        _uiState.update {
            it.copy(
                callingMode = AppCallingMode.ONLY_SIP,
                isDefaultDialer = false,
                showSetDefaultDialerBanner = false,
                pendingSetupOverlayCheck = needsFirstSetupOverlayCheck,
                isLoggedIn = hasSipAccounts,
                hasOverlayPermission = hasOverlay,
                isFloatingOverlayEnabled = hasOverlay && sessionStore.isFloatingOverlayEnabled(),
                showSipSwipeHint = false,
                isDialpadOpen = false,
                pendingAccountPickerTarget = null,
                showOverlayPermissionDialog = false,
                showSettingsScreen = if (hasSipAccounts) it.showSettingsScreen else false,
                showCallingAccountsScreen = if (hasSipAccounts) it.showCallingAccountsScreen else false,
                showCallRecordingScreen = if (hasSipAccounts) it.showCallRecordingScreen else false
            )
        }
        viewModelScope.launch {
            repository.refreshDeviceCallLogs(includeSystemSimLogs = false)
            _messages.emit(
                if (hasSipAccounts) "Switched to Only SIP mode • SIM calling turned off"
                else "Sign in to your SIP account to start calling"
            )
        }
    }

    fun setSipFeatureEnabled(enabled: Boolean) {
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) return
        sessionStore.setSipFeatureEnabled(enabled)
        sipManager.setSipFeatureEnabled(enabled, _configuredAccounts.value)
        _uiState.update {
            it.copy(
                isSipFeatureEnabled = enabled,
                showSipSwipeHint = if (enabled) it.showSipSwipeHint else false,
                pendingAccountPickerTarget = if (enabled) it.pendingAccountPickerTarget else null
            )
        }
        val savedCount = _configuredAccounts.value.size
        viewModelScope.launch {
            val msg = when {
                !enabled && savedCount > 0 -> "SIP calling turned off • $savedCount saved account(s) paused"
                !enabled -> "SIP calling turned off • Pure SIM phone mode active"
                savedCount > 0 -> "SIP calling turned on • Resuming saved accounts"
                else -> "SIP calling turned on"
            }
            _messages.emit(msg)
        }
    }

    /**
     * Checks live [Settings.canDrawOverlays] state once during first-time setup for BOTH
     * Default Dialer + SIP and Only SIP modes. If already granted, proceeds immediately without
     * showing a dialog; if not granted, prompts once cleanly after initial permissions finish.
     */
    fun showQueuedFirstOpenOverlayPromptIfReady() {
        val currentState = _uiState.value
        if (currentState.callingMode == AppCallingMode.ONLY_SIP && !currentState.isLoggedIn) {
            return
        }
        val queued = pendingFirstOpenOverlayPrompt || currentState.pendingSetupOverlayCheck
        if (!queued) return
        pendingFirstOpenOverlayPrompt = false

        val hasOverlay = OverlayPermissionChecker.hasVerifiedOverlayPermission(
            appContext,
            forceLiveProbe = true
        )
        if (hasOverlay || sessionStore.hasShownOverlayPrompt()) {
            sessionStore.markOverlayPromptShown()
            _uiState.update { it.copy(pendingSetupOverlayCheck = false) }
            syncOverlayPermission(clearPendingIfDenied = false, forceLiveProbe = false)
            return
        }

        // Persist immediately so this prompt can NEVER loop on mode switch or activity resume
        sessionStore.markOverlayPromptShown()
        _uiState.update {
            it.copy(
                pendingSetupOverlayCheck = false,
                hasOverlayPermission = false,
                isFloatingOverlayEnabled = false,
                showOverlayPermissionDialog = true
            )
        }
    }

    fun dismissSipSwipeHint() {
        sessionStore.markSipSwipeHintShown()
        _uiState.update { it.copy(showSipSwipeHint = false) }
    }

    fun handleDialIntentNumber(rawNumber: String) {
        val cleaned = rawNumber.filter { it.isDigit() || it in "+*#,- ()" }.trim().take(24)
        if (cleaned.isEmpty()) return
        if (_uiState.value.callingMode == AppCallingMode.UNSET) {
            activateDefaultDialerMode(openDialpadWithHint = false)
        }
        _uiState.update {
            it.copy(
                activeTab = DialerTab.PHONE,
                isDialpadOpen = true,
                dialedNumber = cleaned,
                clipboardSuggestedNumber = null,
                showSettingsScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showCallRecordingScreen = false,
                showBalanceSettingsScreen = false,
                showScheduledCallsScreen = false,
                callDetailNumber = null,
                contactDetailId = null
            )
        }
    }

    // --- Login Actions (UDP / TCP / TLS) ---

    fun onLoginServerChange(value: String) {
        _loginState.update {
            it.copy(
                serverDomain = value.trim(),
                serverError = null
            )
        }
    }

    fun onLoginPortChange(raw: String) {
        val digits = raw.filter { it.isDigit() }.take(5)
        _loginState.update {
            it.copy(serverPort = digits, portError = null)
        }
    }

    fun onLoginTransportChange(transport: SipTransportProtocol) {
        _loginState.update {
            it.copy(transport = transport, portError = null)
        }
    }

    fun onLoginOutboundProxyChange(value: String) {
        _loginState.update {
            it.copy(
                outboundProxy = value.trim().take(96),
                outboundProxyError = null
            )
        }
    }

    fun onLoginAccountNameChange(value: String) {
        _loginState.update { it.copy(accountName = value.take(24)) }
    }

    fun onLoginUsernameChange(raw: String) {
        val cleaned = raw.filter { !it.isWhitespace() }.take(32)
        _loginState.update {
            it.copy(username = cleaned, usernameError = null)
        }
    }

    fun onLoginAuthUsernameChange(raw: String) {
        val cleaned = raw.filter { !it.isWhitespace() }.take(48)
        _loginState.update {
            it.copy(authUsername = cleaned)
        }
    }

    fun onLoginPasswordChange(value: String) {
        _loginState.update {
            it.copy(password = value, passwordError = null)
        }
    }

    fun onRememberMeToggle(checked: Boolean) {
        _loginState.update { it.copy(rememberMe = checked) }
    }

    fun submitLogin() {
        val form = _loginState.value
        val server = form.serverDomain.trim()
        val username = form.username.trim()
        val authUser = form.authUsername.trim()
        val proxy = form.outboundProxy.trim()
        val parsedPort = parseSipPort(form.serverPort, form.transport)

        val validServer = isValidSipServer(server)
        val validPort = parsedPort != null
        val validProxy = isValidOutboundProxy(proxy)
        val validUser = isValidSipUsername(username)
        val validPass = form.password.isNotBlank()

        if (!validServer || !validPort || !validProxy || !validUser || !validPass) {
            _loginState.update {
                it.copy(
                    serverError = if (!validServer) "Enter a valid SIP server host or IP (e.g., sip.example.com)." else null,
                    portError = if (!validPort) "Port 1–65535" else null,
                    outboundProxyError = if (!validProxy) "Enter a valid outbound proxy host or URI." else null,
                    usernameError = if (!validUser) "Enter a valid SIP username (min 3 characters, no spaces)." else null,
                    passwordError = if (!validPass) "Please enter your password." else null
                )
            }
            return
        }

        val resolvedName = resolveAccountDisplayName(form.accountName, username)
        val effectivePort = parsedPort ?: form.transport.defaultPort
        val firstAccount = SipAccountConfig(
            id = "acc_${UUID.randomUUID().toString().take(8)}",
            displayName = resolvedName,
            username = username,
            authUsername = authUser,
            password = form.password,
            serverDomain = server,
            serverPort = effectivePort,
            outboundProxy = proxy,
            transport = form.transport
        )
        val list = listOf(firstAccount)
        rememberMeSession = form.rememberMe
        _configuredAccounts.value = list
        sessionStore.saveAccounts(list, form.rememberMe)
        val effectiveMode = if (_uiState.value.callingMode == AppCallingMode.UNSET) {
            sessionStore.setCallingMode(AppCallingMode.ONLY_SIP)
            TelecomHelper.setInCallServiceEnabled(appContext, false)
            AppCallingMode.ONLY_SIP
        } else {
            _uiState.value.callingMode
        }
        sipManager.syncAccounts(list, goOnline = true)

        val hasOverlay = OverlayPermissionChecker.hasVerifiedOverlayPermission(
            appContext,
            forceLiveProbe = true
        )
        val needsFirstSetupOverlayCheck = if (hasOverlay) {
            sessionStore.markOverlayPromptShown()
            false
        } else {
            !sessionStore.hasShownOverlayPrompt()
        }
        pendingFirstOpenOverlayPrompt = needsFirstSetupOverlayCheck

        _uiState.update {
            it.copy(
                callingMode = effectiveMode,
                isLoggedIn = true,
                hasOverlayPermission = hasOverlay,
                isFloatingOverlayEnabled = hasOverlay && sessionStore.isFloatingOverlayEnabled(),
                pendingSetupOverlayCheck = needsFirstSetupOverlayCheck,
                showOverlayPermissionDialog = false,
                displayNameHistory = sessionStore.getDisplayNameHistory(),
                serverSuggestionHistory = sessionStore.getServerSuggestionHistory()
            )
        }
        viewModelScope.launch {
            _messages.emit(
                "Registering $resolvedName ($username@${firstAccount.formattedServerEndpoint()}) over ${form.transport.label}…"
            )
        }
    }

    fun toggleFloatingOverlay(enabled: Boolean) {
        val systemGranted = OverlayPermissionChecker.hasVerifiedOverlayPermission(
            appContext,
            forceLiveProbe = true
        )
        if (!enabled) {
            pendingOverlayOptIn = false
            sessionStore.setFloatingOverlayEnabled(false)
            CallOverlayController.setRuntimeOptIn(false)
            _uiState.update {
                it.copy(
                    hasOverlayPermission = systemGranted,
                    isFloatingOverlayEnabled = false,
                    showOverlayPermissionDialog = false
                )
            }
            viewModelScope.launch {
                _messages.emit("Floating Call Overlay turned off • Using system call notifications")
            }
            return
        }

        if (systemGranted) {
            pendingOverlayOptIn = false
            sessionStore.markOverlayPromptShown()
            sessionStore.markFloatingOverlaySuggestionShown()
            sessionStore.setFloatingOverlayEnabled(true)
            CallOverlayController.setRuntimeOptIn(true)
            _uiState.update {
                it.copy(
                    hasOverlayPermission = true,
                    isFloatingOverlayEnabled = true,
                    showOverlayPermissionDialog = false
                )
            }
            refreshFeatureSuggestion()
            viewModelScope.launch {
                _messages.emit("Floating Call Overlay enabled")
            }
        } else {
            // Never flip toggle ON when Android system permission is not granted
            pendingOverlayOptIn = true
            sessionStore.setFloatingOverlayEnabled(false)
            CallOverlayController.setRuntimeOptIn(false)
            _uiState.update {
                it.copy(
                    hasOverlayPermission = false,
                    isFloatingOverlayEnabled = false,
                    showOverlayPermissionDialog = true
                )
            }
        }
    }

    fun markOverlayPromptVisited() {
        pendingOverlayOptIn = true
        sessionStore.markOverlayPromptShown()
        _uiState.update { it.copy(showOverlayPermissionDialog = false) }
    }

    /**
     * Reconciles live Android [Settings.canDrawOverlays] truth with app preference.
     *
     * On OPPO ColorOS and Android 10–15 devices, AppOps can take 300–1200ms after returning from
     * Android Settings to commit `OPSTR_SYSTEM_ALERT_WINDOW`. Keeping [pendingOverlayOptIn] alive
     * until [clearPendingIfDenied] is true prevents the toggle from staying stuck OFF after grant.
     */
    fun syncOverlayPermission(
        clearPendingIfDenied: Boolean = false,
        forceLiveProbe: Boolean = false
    ) {
        val hasPermission = OverlayPermissionChecker.hasVerifiedOverlayPermission(
            appContext,
            forceLiveProbe = forceLiveProbe
        )
        if (hasPermission) {
            val wasPending = pendingOverlayOptIn
            pendingOverlayOptIn = false
            if (wasPending) {
                sessionStore.markOverlayPromptShown()
                sessionStore.markFloatingOverlaySuggestionShown()
                sessionStore.setFloatingOverlayEnabled(true)
            }
            val effectiveEnabled = sessionStore.isFloatingOverlayEnabled()
            if (effectiveEnabled) {
                sessionStore.markFloatingOverlaySuggestionShown()
            }
            CallOverlayController.setRuntimeOptIn(effectiveEnabled)
            _uiState.update {
                it.copy(
                    hasOverlayPermission = true,
                    isFloatingOverlayEnabled = effectiveEnabled,
                    showOverlayPermissionDialog = false
                )
            }
            refreshFeatureSuggestion()
            if (wasPending) {
                viewModelScope.launch {
                    _messages.emit("Floating Call Overlay enabled")
                }
            }
        } else {
            val hadPending = pendingOverlayOptIn
            if (clearPendingIfDenied) {
                pendingOverlayOptIn = false
            }
            sessionStore.setFloatingOverlayEnabled(false)
            CallOverlayController.setRuntimeOptIn(false)
            _uiState.update {
                it.copy(
                    hasOverlayPermission = false,
                    isFloatingOverlayEnabled = false
                )
            }
            if (clearPendingIfDenied && hadPending) {
                viewModelScope.launch {
                    _messages.emit(appContext.getString(R.string.overlay_enable_later_message))
                }
            }
        }
    }

    fun recheckOverlayPermissionWithFeedback() {
        OverlayPermissionChecker.invalidateCache()
        syncOverlayPermission(clearPendingIfDenied = false, forceLiveProbe = true)
        val granted = _uiState.value.hasOverlayPermission
        viewModelScope.launch {
            _messages.emit(
                if (granted) "Display over other apps permission is granted"
                else "Display over other apps permission is not granted yet"
            )
        }
    }

    fun dismissOverlayPermissionDialog() {
        pendingOverlayOptIn = false
        pendingFirstOpenOverlayPrompt = false
        sessionStore.markOverlayPromptShown()
        sessionStore.setFloatingOverlayEnabled(false)
        CallOverlayController.setRuntimeOptIn(false)
        _uiState.update {
            it.copy(
                hasOverlayPermission = OverlayPermissionChecker.hasVerifiedOverlayPermission(appContext),
                isFloatingOverlayEnabled = false,
                showOverlayPermissionDialog = false
            )
        }
        viewModelScope.launch {
            _messages.emit(appContext.getString(R.string.overlay_enable_later_message))
        }
    }

    fun logout() {
        val pendingNote = pendingUndoNote
        if (pendingNote != null) {
            undoDeleteNoteJob?.cancel()
            undoDeleteNoteJob = null
            pendingUndoNote = null
            softDeletedNoteIds.update { it - pendingNote.id }
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                repository.deleteCallNoteById(pendingNote.id)
            }
        }
        recordingPlayer.stop()
        sessionStore.clearSession()
        sipManager.logout()
        _configuredAccounts.value = emptyList()
        val currentMode = _uiState.value.callingMode
        if (currentMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
            // Stay in Default Dialer mode for SIM calling; swiped-up button reverts to "Add SIP Account"
            _uiState.update {
                it.copy(
                    isLoggedIn = true,
                    showCallingAccountsScreen = false
                )
            }
            viewModelScope.launch {
                _messages.emit("Signed out of SIP accounts • SIM calling stays active")
            }
        } else {
            val hasOverlay = OverlayPermissionChecker.hasVerifiedOverlayPermission(appContext)
            _uiState.value = DialerUiState(
                callingMode = currentMode,
                isDefaultDialer = false,
                isLoggedIn = false,
                hasOverlayPermission = hasOverlay,
                isFloatingOverlayEnabled = hasOverlay && _uiState.value.isFloatingOverlayEnabled,
                hasContactsPermission = _uiState.value.hasContactsPermission,
                autoRecordCalls = _uiState.value.autoRecordCalls,
                themeMode = _uiState.value.themeMode,
                colorSource = _uiState.value.colorSource,
                customColorShade = _uiState.value.customColorShade,
                dialpadHeightScale = _uiState.value.dialpadHeightScale,
                dualSimCallButtonStyle = _uiState.value.dualSimCallButtonStyle,
                spamNumbers = _uiState.value.spamNumbers,
                displayNameHistory = _uiState.value.displayNameHistory,
                serverSuggestionHistory = _uiState.value.serverSuggestionHistory
            )
        }
        _loginState.update {
            it.copy(
                password = "",
                serverError = null,
                portError = null,
                outboundProxyError = null,
                usernameError = null,
                passwordError = null
            )
        }
    }

    // --- Account Status Popup & Multi-Account SIP Management ---

    fun toggleSipOnline() {
        val nowOnline = sipManager.toggleOnline()
        viewModelScope.launch {
            _messages.emit(
                if (nowOnline) "Registering all SIP accounts…"
                else "SIP accounts set Offline"
            )
        }
    }

    fun toggleSipAccountPaused(accountId: String) {
        val idx = _configuredAccounts.value.indexOfFirst { it.id == accountId }
        val account = _configuredAccounts.value.getOrNull(idx) ?: return
        val label = account.callLineLabel(idx + 1)
        val nowPaused = sipManager.toggleAccountPaused(accountId)
        viewModelScope.launch {
            _messages.emit(
                if (nowPaused) "$label paused (offline)"
                else "Resuming $label over ${account.transport.label}…"
            )
        }
    }

    fun openSettingsScreen() {
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                showThemeSettingsScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showCallRecordingScreen = false,
                showBalanceSettingsScreen = false,
                showScheduledCallsScreen = false,
                showAppInfoScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeSettingsScreen() {
        _uiState.update {
            it.copy(
                showSettingsScreen = false,
                showThemeSettingsScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showUsageStatisticsScreen = false,
                showCallLogImporterScreen = false,
                showCallRecordingScreen = false,
                showBalanceSettingsScreen = false,
                showScheduledCallsScreen = false,
                showAppInfoScreen = false
            )
        }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openBalanceSettingsScreen() {
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                showBalanceSettingsScreen = true,
                showThemeSettingsScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showCallLogImporterScreen = false,
                showCallRecordingScreen = false,
                showScheduledCallsScreen = false,
                showAppInfoScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeBalanceSettingsScreen() {
        _uiState.update { it.copy(showBalanceSettingsScreen = false) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openScheduledCallsScreen(openSettingsShell: Boolean = true) {
        _uiState.update {
            it.copy(
                showSettingsScreen = openSettingsShell || it.showSettingsScreen,
                showScheduledCallsScreen = true,
                showBalanceSettingsScreen = false,
                showThemeSettingsScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showCallLogImporterScreen = false,
                showCallRecordingScreen = false,
                showAppInfoScreen = false,
                callDetailNumber = if (!openSettingsShell) null else it.callDetailNumber,
                contactDetailId = if (!openSettingsShell) null else it.contactDetailId,
                isDialpadOpen = false
            )
        }
    }

    fun closeScheduledCallsScreen() {
        _uiState.update { it.copy(showScheduledCallsScreen = false) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openAppInfoScreen() {
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                showAppInfoScreen = true,
                showThemeSettingsScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showCallLogImporterScreen = false,
                showCallRecordingScreen = false,
                showBalanceSettingsScreen = false,
                showScheduledCallsScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeAppInfoScreen() {
        _uiState.update { it.copy(showAppInfoScreen = false) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openThemeSettingsScreen() {
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                showThemeSettingsScreen = true,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showCallRecordingScreen = false,
                showBalanceSettingsScreen = false,
                showAppInfoScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeThemeSettingsScreen() {
        _uiState.update { it.copy(showThemeSettingsScreen = false) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openFloatingOverlayScreen() {
        syncOverlayPermission(clearPendingIfDenied = false)
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                showFloatingOverlayScreen = true,
                showFloatingOverlayStyleScreen = false,
                showThemeSettingsScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showCallRecordingScreen = false,
                showBalanceSettingsScreen = false,
                showAppInfoScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeFloatingOverlayScreen() {
        _uiState.update {
            it.copy(
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false
            )
        }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openFloatingOverlayStyleScreen() {
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                showFloatingOverlayScreen = true,
                showFloatingOverlayStyleScreen = true,
                isDialpadOpen = false
            )
        }
    }

    fun closeFloatingOverlayStyleScreen() {
        _uiState.update { it.copy(showFloatingOverlayStyleScreen = false) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun setFloatingOverlayStyle(style: FloatingOverlayStyle) {
        sessionStore.setFloatingOverlayStyle(style)
        CallOverlayController.setRuntimeStyle(style)
        _uiState.update { it.copy(floatingOverlayStyle = style) }
    }

    fun setFloatingOverlayThemeMode(mode: FloatingOverlayThemeMode) {
        sessionStore.setFloatingOverlayThemeMode(mode)
        CallOverlayController.setRuntimeThemeMode(mode)
        _uiState.update { it.copy(floatingOverlayThemeMode = mode) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        sessionStore.setAppThemeMode(mode)
        ThemePreferenceController.setThemeMode(mode)
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setColorSource(source: AppColorSource) {
        sessionStore.setAppColorSource(source)
        ThemePreferenceController.setColorSource(source)
        _uiState.update { it.copy(colorSource = source) }
    }

    fun setCustomColorShade(shade: AppCustomColorShade) {
        sessionStore.setCustomColorShade(shade)
        sessionStore.setAppColorSource(AppColorSource.CUSTOM)
        ThemePreferenceController.setCustomColorShade(shade)
        ThemePreferenceController.setColorSource(AppColorSource.CUSTOM)
        _uiState.update {
            it.copy(
                colorSource = AppColorSource.CUSTOM,
                customColorShade = shade
            )
        }
    }

    fun setDialpadHeightScale(scale: Float) {
        val clamped = DialerHeightConfig.clamp(scale)
        sessionStore.setDialpadHeightScale(clamped)
        _uiState.update { it.copy(dialpadHeightScale = clamped) }
    }

    fun resetDialpadHeightScale() {
        setDialpadHeightScale(DialerHeightConfig.DEFAULT_SCALE)
    }

    fun setDualSimCallButtonStyle(style: DualSimCallButtonStyle) {
        sessionStore.setDualSimCallButtonStyle(style)
        _uiState.update { it.copy(dualSimCallButtonStyle = style) }
    }

    fun setShowProviderNameOnNotification(enabled: Boolean) {
        sessionStore.setShowProviderNameOnNotification(enabled)
        _uiState.update { it.copy(showProviderNameOnNotification = enabled) }
        SipForegroundService.refreshNotification()
    }

    fun setNoiseCancellationEnabled(enabled: Boolean) {
        sessionStore.setNoiseCancellationEnabled(enabled)
        sipManager.setNoiseCancellationEnabled(enabled)
        SimCallBridge.setNoiseCancellationEnabled(enabled)
        _uiState.update { it.copy(noiseCancellationEnabled = enabled) }
        viewModelScope.launch {
            _messages.emit(if (enabled) "Noise cancellation enabled" else "Noise cancellation turned off")
        }
    }

    fun refreshNoiseCancellationPreference() {
        val enabled = sessionStore.isNoiseCancellationEnabled()
        if (_uiState.value.noiseCancellationEnabled != enabled) {
            _uiState.update { it.copy(noiseCancellationEnabled = enabled) }
        }
    }

    fun openCallingAccountsScreen(fromSettings: Boolean = false) {
        _uiState.update {
            it.copy(
                showSettingsScreen = fromSettings || it.showSettingsScreen,
                showCallingAccountsScreen = true,
                showAudioCodecsScreen = false,
                showUsageStatisticsScreen = false,
                showCallLogImporterScreen = false,
                showThemeSettingsScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallRecordingScreen = false,
                showBalanceSettingsScreen = false,
                showAppInfoScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeCallingAccountsScreen() {
        _uiState.update {
            it.copy(
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showUsageStatisticsScreen = false,
                showCallLogImporterScreen = false,
                callLogImporterAuthAccountId = null
            )
        }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openUsageStatisticsScreen() {
        _uiState.update {
            it.copy(
                showUsageStatisticsScreen = true,
                showAudioCodecsScreen = false,
                showCallLogImporterScreen = false
            )
        }
    }

    fun closeUsageStatisticsScreen() {
        _uiState.update { it.copy(showUsageStatisticsScreen = false) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun setUsageStatsFilter(filter: CallUsageFilter) {
        _uiState.update { it.copy(usageStatsFilter = filter) }
    }

    fun openAudioCodecsScreen() {
        sipManager.refreshAudioCodecs()
        _uiState.update {
            it.copy(
                showAudioCodecsScreen = true,
                showUsageStatisticsScreen = false,
                showCallLogImporterScreen = false
            )
        }
    }

    fun closeAudioCodecsScreen() {
        _uiState.update { it.copy(showAudioCodecsScreen = false) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun toggleAudioCodec(codecId: String, enabled: Boolean) {
        val current = sipManager.audioCodecs.value
        val updated = current.map { codec ->
            if (codec.id == codecId) codec.copy(enabled = enabled) else codec
        }
        if (updated.none { it.enabled }) {
            viewModelScope.launch {
                _messages.emit(appContext.getString(R.string.audio_codecs_min_one_error))
            }
            return
        }
        sipManager.updateAudioCodecs(updated)
    }

    fun moveAudioCodec(fromIndex: Int, toIndex: Int) {
        val current = sipManager.audioCodecs.value
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val mutable = current.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        sipManager.updateAudioCodecs(mutable)
    }

    fun resetAudioCodecsToDefaults() {
        sipManager.resetAudioCodecsToDefaults()
        viewModelScope.launch {
            _messages.emit("Audio codecs reset to defaults")
        }
    }

    fun openCallLogImporterScreen() {
        syncBillingStatesWithAccounts(_configuredAccounts.value)
        _uiState.update {
            it.copy(
                showCallLogImporterScreen = true,
                showAudioCodecsScreen = false,
                showUsageStatisticsScreen = false,
                callLogImporterAuthAccountId = null
            )
        }
        runDailyCdrDiffChecksForImporter()
    }

    fun closeCallLogImporterScreen() {
        _uiState.update {
            it.copy(
                showCallLogImporterScreen = false,
                callLogImporterAuthAccountId = null
            )
        }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openCallLogImporterPasswordPrompt(accountId: String) {
        if (accountId.isBlank()) return
        _uiState.update { it.copy(callLogImporterAuthAccountId = accountId) }
    }

    fun dismissCallLogImporterAuthPrompt() {
        _uiState.update { it.copy(callLogImporterAuthAccountId = null) }
    }

    fun openCallRecordingScreen() {
        refreshSimRecordingCapability()
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                showCallRecordingScreen = true,
                showThemeSettingsScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showBalanceSettingsScreen = false,
                showAppInfoScreen = false
            )
        }
    }

    fun closeCallRecordingScreen() {
        recordingPlayer.stop()
        _uiState.update {
            it.copy(
                showCallRecordingScreen = false
            )
        }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun refreshFeatureSuggestion() {
        val current = _uiState.value

        // Pre-emptively mark suggestions as satisfied if user already enabled the feature
        if (current.autoRecordCalls && !sessionStore.hasShownAutoRecordSuggestion()) {
            sessionStore.markAutoRecordSuggestionShown()
        }
        if (current.isFloatingOverlayEnabled && !sessionStore.hasShownFloatingOverlaySuggestion()) {
            sessionStore.markFloatingOverlaySuggestionShown()
        }

        val next = FeatureSuggestionEngine.nextSuggestion(
            FeatureSuggestionSnapshot(
                successfulRecordingCount = sessionStore.getSuccessfulRecordingCount(),
                autoRecordEnabled = current.autoRecordCalls,
                hasShownAutoRecordSuggestion = sessionStore.hasShownAutoRecordSuggestion(),
                completedCallCount = sessionStore.getCompletedCallCount(),
                floatingOverlayEnabled = current.isFloatingOverlayEnabled,
                hasShownFloatingOverlaySuggestion = sessionStore.hasShownFloatingOverlaySuggestion()
            )
        )
        _uiState.update { it.copy(activeFeatureSuggestion = next) }
    }

    fun onAcceptFeatureSuggestion() {
        val active = _uiState.value.activeFeatureSuggestion ?: return
        markFeatureSuggestionShown(active)
        _uiState.update { it.copy(activeFeatureSuggestion = null) }
        when (active) {
            FeatureSuggestion.AUTO_CALL_RECORDING -> openCallRecordingScreen()
            FeatureSuggestion.FLOATING_CALL_OVERLAY -> openFloatingOverlayScreen()
        }
    }

    fun onDismissFeatureSuggestion() {
        val active = _uiState.value.activeFeatureSuggestion ?: return
        markFeatureSuggestionShown(active)
        _uiState.update { it.copy(activeFeatureSuggestion = null) }
    }

    private fun markFeatureSuggestionShown(suggestion: FeatureSuggestion) {
        when (suggestion) {
            FeatureSuggestion.AUTO_CALL_RECORDING -> sessionStore.markAutoRecordSuggestionShown()
            FeatureSuggestion.FLOATING_CALL_OVERLAY -> sessionStore.markFloatingOverlaySuggestionShown()
        }
    }

    fun addCallingAccount(
        customName: String,
        rawUsername: String,
        rawAuthUsername: String,
        password: String,
        serverDomain: String,
        rawPort: String,
        transport: SipTransportProtocol,
        rawOutboundProxy: String,
        receiveIncomingCalls: Boolean = true,
        keepAliveInBackground: Boolean = true
    ): String? {
        val current = _configuredAccounts.value
        if (current.size >= MAX_SIP_ACCOUNTS) {
            return "Maximum $MAX_SIP_ACCOUNTS calling accounts reached."
        }
        val cleanUser = rawUsername.trim()
        if (!isValidSipUsername(cleanUser)) {
            return "Enter a valid SIP username (min 3 characters, no spaces)."
        }
        if (password.isBlank()) {
            return "Please enter the password."
        }
        val cleanServer = serverDomain.trim()
        if (!isValidSipServer(cleanServer)) {
            return "Enter a valid SIP server host or IP."
        }
        val parsedPort = parseSipPort(rawPort, transport)
            ?: return "Enter a valid SIP port (1–65535)."
        val cleanProxy = rawOutboundProxy.trim()
        if (!isValidOutboundProxy(cleanProxy)) {
            return "Enter a valid outbound proxy host or URI."
        }
        if (current.any {
                it.username == cleanUser &&
                    it.serverDomain.equals(cleanServer, ignoreCase = true) &&
                    it.effectivePort == parsedPort &&
                    it.transport == transport
            }
        ) {
            return "Account $cleanUser@$cleanServer:$parsedPort (${transport.label}) is already added."
        }

        val resolvedName = resolveAccountDisplayName(customName, cleanUser)
        val newAccount = SipAccountConfig(
            id = "acc_${UUID.randomUUID().toString().take(8)}",
            displayName = resolvedName,
            username = cleanUser,
            authUsername = rawAuthUsername.trim(),
            password = password,
            serverDomain = cleanServer,
            serverPort = parsedPort,
            outboundProxy = cleanProxy,
            transport = transport,
            receiveIncomingCalls = receiveIncomingCalls,
            keepAliveInBackground = keepAliveInBackground
        )
        val updated = current + newAccount
        _configuredAccounts.value = updated
        sessionStore.saveAccounts(updated, rememberMeSession)
        _uiState.update {
            it.copy(
                displayNameHistory = sessionStore.getDisplayNameHistory(),
                serverSuggestionHistory = sessionStore.getServerSuggestionHistory()
            )
        }
        if (_uiState.value.effectiveSipEnabled) {
            sipManager.syncAccounts(updated, goOnline = true)
        }
        viewModelScope.launch {
            _messages.emit("Added $resolvedName ($cleanUser) over ${transport.label} — SIP calling enabled")
        }
        return null
    }

    fun updateCallingAccount(
        accountId: String,
        customName: String,
        rawUsername: String,
        rawAuthUsername: String,
        password: String,
        serverDomain: String,
        rawPort: String,
        transport: SipTransportProtocol,
        rawOutboundProxy: String,
        receiveIncomingCalls: Boolean? = null,
        keepAliveInBackground: Boolean? = null
    ): String? {
        val current = _configuredAccounts.value
        val existing = current.firstOrNull { it.id == accountId } ?: return "Account not found."

        val cleanUser = rawUsername.trim()
        if (!isValidSipUsername(cleanUser)) {
            return "Enter a valid SIP username (min 3 characters, no spaces)."
        }
        if (password.isBlank()) {
            return "Please enter the password."
        }
        val cleanServer = serverDomain.trim()
        if (!isValidSipServer(cleanServer)) {
            return "Enter a valid SIP server host or IP."
        }
        val parsedPort = parseSipPort(rawPort, transport)
            ?: return "Enter a valid SIP port (1–65535)."
        val cleanProxy = rawOutboundProxy.trim()
        if (!isValidOutboundProxy(cleanProxy)) {
            return "Enter a valid outbound proxy host or URI."
        }
        if (current.any {
                it.id != accountId &&
                    it.username == cleanUser &&
                    it.serverDomain.equals(cleanServer, ignoreCase = true) &&
                    it.effectivePort == parsedPort &&
                    it.transport == transport
            }
        ) {
            return "Another saved account already uses $cleanUser@$cleanServer:$parsedPort (${transport.label})."
        }

        val resolvedName = resolveAccountDisplayName(customName, cleanUser)
        val updatedAccount = SipAccountConfig(
            id = accountId,
            displayName = resolvedName,
            username = cleanUser,
            authUsername = rawAuthUsername.trim(),
            password = password,
            serverDomain = cleanServer,
            serverPort = parsedPort,
            outboundProxy = cleanProxy,
            transport = transport,
            receiveIncomingCalls = receiveIncomingCalls ?: existing.receiveIncomingCalls,
            keepAliveInBackground = keepAliveInBackground ?: existing.keepAliveInBackground
        )
        val previousProvider = SipBillingClient.detectBillingProvider(existing)
        val newProvider = SipBillingClient.detectBillingProvider(updatedAccount)
        val identityChanged = existing.username != updatedAccount.username || previousProvider != newProvider
        if (identityChanged) {
            sessionStore.clearBillingDataForAccount(accountId)
        }
        val updatedList = current.map { if (it.id == accountId) updatedAccount else it }
        _configuredAccounts.value = updatedList
        sessionStore.saveAccounts(updatedList, rememberMeSession)
        _uiState.update {
            it.copy(
                displayNameHistory = sessionStore.getDisplayNameHistory(),
                serverSuggestionHistory = sessionStore.getServerSuggestionHistory()
            )
        }
        if (_uiState.value.effectiveSipEnabled) {
            sipManager.syncAccounts(updatedList, goOnline = true)
        }
        viewModelScope.launch {
            _messages.emit("Updated $resolvedName ($cleanUser)")
        }
        return null
    }

    fun updateSipAccountCallOptions(
        accountId: String,
        receiveIncomingCalls: Boolean,
        keepAliveInBackground: Boolean
    ) {
        val current = _configuredAccounts.value
        val existing = current.firstOrNull { it.id == accountId } ?: return
        if (existing.receiveIncomingCalls == receiveIncomingCalls &&
            existing.keepAliveInBackground == keepAliveInBackground
        ) {
            return
        }
        val updatedAccount = existing.copy(
            receiveIncomingCalls = receiveIncomingCalls,
            keepAliveInBackground = keepAliveInBackground
        )
        val updatedList = current.map { if (it.id == accountId) updatedAccount else it }
        _configuredAccounts.value = updatedList
        sessionStore.saveAccounts(updatedList, rememberMeSession)
        if (_uiState.value.effectiveSipEnabled) {
            sipManager.syncAccounts(
                accounts = updatedList,
                goOnline = true,
                pausedIds = sessionStore.getPausedSipAccountIds()
            )
        }
        viewModelScope.launch {
            val msg = when {
                existing.receiveIncomingCalls != receiveIncomingCalls -> {
                    if (receiveIncomingCalls) "${existing.displayName}: receiving incoming calls"
                    else "${existing.displayName}: incoming calls off (outbound only)"
                }
                keepAliveInBackground -> "${existing.displayName}: staying online in background"
                else -> "${existing.displayName}: background keep-alive turned off"
            }
            _messages.emit(msg)
        }
    }

    fun removeCallingAccount(accountId: String) {
        val current = _configuredAccounts.value
        val removed = current.firstOrNull { it.id == accountId } ?: return
        sessionStore.clearBillingDataForAccount(accountId)
        val updated = current.filterNot { it.id == accountId }
        val isOnlySipMode = _uiState.value.callingMode == AppCallingMode.ONLY_SIP

        if (updated.isEmpty()) {
            if (isOnlySipMode) {
                logout()
                viewModelScope.launch {
                    _messages.emit("Removed ${removed.displayName} — sign in to add a SIP account")
                }
            } else {
                _configuredAccounts.value = emptyList()
                sessionStore.clearSession()
                sipManager.logout()
                viewModelScope.launch {
                    _messages.emit("Removed ${removed.displayName} (${removed.username})")
                }
            }
            return
        }

        _configuredAccounts.value = updated
        sessionStore.saveAccounts(updated, rememberMeSession)
        sipManager.syncAccounts(updated, goOnline = true)
        viewModelScope.launch {
            _messages.emit("Removed ${removed.displayName} (${removed.username})")
        }
    }

    fun reorderCallingAccounts(fromIndex: Int, toIndex: Int) {
        val current = _configuredAccounts.value.toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val moved = current.removeAt(fromIndex)
        current.add(toIndex, moved)
        val updated = current.toList()
        _configuredAccounts.value = updated
        sessionStore.saveAccounts(updated, rememberMeSession)
        sipManager.reorderAccounts(updated)
    }

    // --- Call Recording Settings & Player ---

    fun setAutoRecordCalls(enabled: Boolean) {
        sessionStore.setAutoRecordEnabled(enabled)
        if (enabled) {
            sessionStore.markAutoRecordSuggestionShown()
        }
        sipManager.setAutoRecordEnabled(enabled)
        SimCallBridge.setAutoRecordEnabled(enabled)
        _uiState.update { it.copy(autoRecordCalls = enabled) }
        refreshFeatureSuggestion()
        viewModelScope.launch {
            val hasPrivilegedSim = OemRecordingHelper.hasPrivilegedVoiceCallGrant(appContext)
            _messages.emit(
                when {
                    enabled && hasPrivilegedSim -> "Auto-Record enabled for SIM & SIP calls"
                    enabled -> "Auto-Record enabled for SIP calls"
                    else -> "Auto-Record turned off"
                }
            )
        }
    }

    fun refreshSimRecordingCapability() {
        val privileged = OemRecordingHelper.hasPrivilegedVoiceCallGrant(appContext)
        _uiState.update { it.copy(hasPrivilegedSimRecording = privileged) }
        refreshFeatureSuggestion()
    }

    fun togglePlayRecording(recording: CallRecordingEntity) {
        val ok = recordingPlayer.togglePlay(recording)
        if (!ok) {
            val err = recordingPlayer.playbackState.value.errorMessage
            if (!err.isNullOrBlank()) {
                viewModelScope.launch { _messages.emit(err) }
            }
        }
    }

    fun seekRecording(positionMs: Int) {
        recordingPlayer.seekTo(positionMs)
    }

    fun dismissReceiverModeTip() {
        recordingPlayer.dismissReceiverModeTip()
    }

    fun deleteRecording(recording: CallRecordingEntity) {
        recordingPlayer.stopIfPlaying(recording.id)
        viewModelScope.launch {
            repository.deleteRecording(recording)
            _messages.emit("Deleted call recording")
        }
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
        if (tab == DialerTab.PHONE) {
            clearMissedCallBadgesIfViewingRecents()
        }
    }

    fun clearMissedCallBadgesIfViewingRecents() {
        if (isViewingRecentCallsScreen(_uiState.value) &&
            MissedCallNotifier.hasPendingMissedBadgeOrNotifications(appContext)
        ) {
            MissedCallNotifier.clearAllMissedNotifications(appContext)
        }
    }

    fun selectCallHistoryFilter(filter: CallHistoryFilter) {
        _uiState.update {
            it.copy(
                callHistoryFilter = filter,
                selectedLogIds = emptySet()
            )
        }
        if (filter == CallHistoryFilter.MISSED) {
            MissedCallNotifier.clearAllMissedNotifications(appContext)
        }
    }

    fun openMissedCallsTab() {
        _uiState.update {
            it.copy(
                activeTab = DialerTab.PHONE,
                callHistoryFilter = CallHistoryFilter.MISSED,
                isDialpadOpen = false,
                isEditMode = false,
                selectedLogIds = emptySet(),
                callDetailNumber = null,
                contactDetailId = null,
                showSettingsScreen = false,
                showThemeSettingsScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showUsageStatisticsScreen = false,
                showCallLogImporterScreen = false,
                showCallRecordingScreen = false,
                showBalanceSettingsScreen = false,
                showAppInfoScreen = false,
                pendingAccountPickerTarget = null
            )
        }
        MissedCallNotifier.clearAllMissedNotifications(appContext)
        refreshTelecomEnvironment()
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

    fun toggleLogGroupSelection(ids: Set<Long>) {
        if (ids.isEmpty()) return
        _uiState.update { state ->
            val updated = state.selectedLogIds.toMutableSet()
            val allSelected = ids.all { updated.contains(it) }
            if (allSelected) {
                updated.removeAll(ids)
            } else {
                updated.addAll(ids)
            }
            state.copy(selectedLogIds = updated)
        }
    }

    fun toggleSelectAllLogs(visibleIds: Set<Long> = callLogs.value.map { it.id }.toSet()) {
        _uiState.update { state ->
            val next = if (state.selectedLogIds.size == visibleIds.size && visibleIds.isNotEmpty()) {
                emptySet()
            } else {
                visibleIds
            }
            state.copy(selectedLogIds = next)
        }
    }

    fun deleteSelectedCallLogs() {
        val ids = _uiState.value.selectedLogIds
        if (ids.isEmpty()) return
        deleteCallLogGroup(ids = ids, exitEditMode = true)
    }

    fun deleteCallLogGroup(ids: Set<Long>, exitEditMode: Boolean = false) {
        if (ids.isEmpty()) return
        val localSipIds = ids.filter { it >= 0L }
        val systemSimIds = ids.filter { it < 0L }
        viewModelScope.launch {
            var deletedCount = 0
            if (localSipIds.isNotEmpty()) {
                repository.deleteCallLogs(localSipIds)
                deletedCount += localSipIds.size
            }
            if (systemSimIds.isNotEmpty()) {
                deletedCount += repository.deleteSystemCallLogs(systemSimIds)
            }
            if (exitEditMode) {
                _uiState.update { it.copy(isEditMode = false, selectedLogIds = emptySet()) }
            }
            val msg = when {
                deletedCount == 0 && systemSimIds.isNotEmpty() ->
                    "Call log permission required to delete SIM call history"
                deletedCount == 1 -> "Deleted call log"
                deletedCount > 1 -> "Deleted $deletedCount call logs"
                else -> "Call log deleted"
            }
            _messages.emit(msg)
        }
    }

    fun editNumberBeforeCalling(number: String) {
        val cleaned = number.filter { it.isDigit() || it in "+*#,- ()" }.trim().take(24)
        _uiState.update {
            it.copy(
                activeTab = DialerTab.PHONE,
                isEditMode = false,
                selectedLogIds = emptySet(),
                isDialpadOpen = true,
                dialedNumber = cleaned,
                callDetailNumber = null,
                contactDetailId = null,
                showSettingsScreen = false,
                showCallingAccountsScreen = false,
                showCallRecordingScreen = false
            )
        }
    }

    fun addNumbersToBlocklist(numbers: List<String>, displayLabel: String? = null) {
        val distinctNumbers = numbers.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (distinctNumbers.isEmpty()) return
        viewModelScope.launch {
            val systemResult = withContext(Dispatchers.IO) {
                var addedToSystem = false
                distinctNumbers.forEach { num ->
                    sessionStore.addBlockedNumber(num)
                    if (TelecomHelper.addNumberToSystemBlocklist(appContext, num)) {
                        addedToSystem = true
                    }
                }
                addedToSystem
            }
            val updatedSpamAndBlocked = sessionStore.getSpamNumbers() + sessionStore.getBlockedNumbers()
            _uiState.update { it.copy(spamNumbers = updatedSpamAndBlocked) }
            val targetLabel = displayLabel?.takeIf { it.isNotBlank() } ?: distinctNumbers.first()
            val message = if (systemResult) {
                "Blocked $targetLabel"
            } else {
                "Added $targetLabel to blocklist"
            }
            _messages.emit(message)
        }
    }

    fun toggleNumberSpam(number: String, displayName: String? = null) {
        val trimmed = number.trim()
        if (trimmed.isEmpty()) return
        val key = BangladeshNumberUtils.canonicalKey(trimmed).ifBlank { trimmed }
        val currentlyMarked = sessionStore.getSpamNumbers().contains(key)
        val markAsSpam = !currentlyMarked
        sessionStore.setNumberSpam(trimmed, markAsSpam)
        val combined = sessionStore.getSpamNumbers() + sessionStore.getBlockedNumbers()
        _uiState.update { it.copy(spamNumbers = combined) }
        val targetLabel = displayName?.takeIf { it.isNotBlank() } ?: trimmed
        viewModelScope.launch {
            _messages.emit(
                if (markAsSpam) "Marked $targetLabel as Spam"
                else "Removed Spam mark for $targetLabel"
            )
        }
    }

    // --- Dialpad & Smart SIM + Multi-Account SIP Calling ---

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

    fun checkClipboardForPhoneNumber(rawClipboardText: String?) {
        val extracted = ClipboardPhoneParser.extractPhoneNumber(rawClipboardText)
        if (extracted.isNullOrBlank()) {
            return
        }
        val persistedLastNumber = sessionStore.getLastDetectedClipboardNumber()
        if (extracted == lastDismissedClipboardNumber || extracted == persistedLastNumber) {
            lastDismissedClipboardNumber = extracted
            return
        }
        val state = _uiState.value
        if (state.dialedNumber.isNotEmpty()) {
            return
        }
        if (state.clipboardSuggestedNumber != extracted) {
            // Remember this clipboard number immediately so subsequent launches with the same
            // copied number will not show the paste suggestion again; only a new number triggers it.
            lastDismissedClipboardNumber = extracted
            sessionStore.setLastDetectedClipboardNumber(extracted)

            val canAutoOpenDialpad = state.isLoggedIn &&
                state.callingMode != AppCallingMode.UNSET &&
                !state.showSettingsScreen &&
                !state.showThemeSettingsScreen &&
                !state.showFloatingOverlayScreen &&
                !state.showFloatingOverlayStyleScreen &&
                !state.showCallingAccountsScreen &&
                !state.showAudioCodecsScreen &&
                !state.showUsageStatisticsScreen &&
                !state.showCallLogImporterScreen &&
                !state.showCallRecordingScreen &&
                !state.showBalanceSettingsScreen &&
                !state.showScheduledCallsScreen &&
                !state.showAppInfoScreen &&
                state.callDetailNumber == null &&
                state.contactDetailId == null &&
                !state.isEditMode
            _uiState.update {
                it.copy(
                    clipboardSuggestedNumber = extracted,
                    activeTab = if (canAutoOpenDialpad) DialerTab.PHONE else it.activeTab,
                    isDialpadOpen = if (canAutoOpenDialpad) true else it.isDialpadOpen
                )
            }
        }
    }

    fun pasteClipboardSuggestion() {
        val suggested = _uiState.value.clipboardSuggestedNumber?.trim().orEmpty()
        if (suggested.isEmpty()) return
        lastDismissedClipboardNumber = suggested
        sessionStore.setLastDetectedClipboardNumber(suggested)
        _uiState.update {
            it.copy(
                dialedNumber = suggested.take(24),
                clipboardSuggestedNumber = null
            )
        }
    }

    fun dismissClipboardSuggestion() {
        val current = _uiState.value.clipboardSuggestedNumber
        if (!current.isNullOrBlank()) {
            lastDismissedClipboardNumber = current
            sessionStore.setLastDetectedClipboardNumber(current)
        }
        _uiState.update { it.copy(clipboardSuggestedNumber = null) }
    }

    fun appendDialDigit(digit: Char) {
        sipManager.playKeypadTone(digit)
        _uiState.update {
            if (!it.clipboardSuggestedNumber.isNullOrBlank()) {
                lastDismissedClipboardNumber = it.clipboardSuggestedNumber
                sessionStore.setLastDetectedClipboardNumber(it.clipboardSuggestedNumber)
            }
            it.copy(
                dialedNumber = (it.dialedNumber + digit).take(24),
                clipboardSuggestedNumber = null
            )
        }
    }

    fun backspaceDialDigit() {
        _uiState.update {
            when {
                it.dialedNumber.isNotEmpty() -> it.copy(dialedNumber = it.dialedNumber.dropLast(1))
                !it.clipboardSuggestedNumber.isNullOrBlank() -> {
                    lastDismissedClipboardNumber = it.clipboardSuggestedNumber
                    sessionStore.setLastDetectedClipboardNumber(it.clipboardSuggestedNumber)
                    it.copy(clipboardSuggestedNumber = null)
                }
                else -> it
            }
        }
    }

    fun updateDialedNumber(number: String, toneDigit: Char? = null) {
        if (toneDigit != null) {
            sipManager.playKeypadTone(toneDigit)
        }
        _uiState.update {
            if (!it.clipboardSuggestedNumber.isNullOrBlank()) {
                lastDismissedClipboardNumber = it.clipboardSuggestedNumber
                sessionStore.setLastDetectedClipboardNumber(it.clipboardSuggestedNumber)
            }
            it.copy(
                dialedNumber = number.take(24),
                clipboardSuggestedNumber = null
            )
        }
    }

    fun clearDialedNumber() {
        _uiState.update {
            if (!it.clipboardSuggestedNumber.isNullOrBlank()) {
                lastDismissedClipboardNumber = it.clipboardSuggestedNumber
                sessionStore.setLastDetectedClipboardNumber(it.clipboardSuggestedNumber)
            }
            it.copy(dialedNumber = "", clipboardSuggestedNumber = null)
        }
    }

    fun setDialedNumber(number: String) {
        val cleaned = number.trim().take(24)
        _uiState.update {
            if (!it.clipboardSuggestedNumber.isNullOrBlank()) {
                lastDismissedClipboardNumber = it.clipboardSuggestedNumber
                sessionStore.setLastDetectedClipboardNumber(it.clipboardSuggestedNumber)
            }
            it.copy(
                activeTab = DialerTab.PHONE,
                isDialpadOpen = true,
                dialedNumber = cleaned,
                clipboardSuggestedNumber = null
            )
        }
    }

    fun hasActiveCall(): Boolean =
        !CallOverlayPresentationPolicy.canPlaceOutgoingCall(
            hasActiveSimCall = SimCallBridge.callState.value.isActive,
            hasActiveSipCall = sipManager.callState.value.isActive
        )

    private fun blockDialIfCallRunning(): Boolean {
        if (hasActiveCall()) {
            viewModelScope.launch {
                _messages.emit(appContext.getString(R.string.error_call_not_sent_active_call))
            }
            return true
        }
        return false
    }

    /**
     * Places a native cellular SIM call from the Dialpad SIM button (Page 0 in Default Dialer mode).
     */
    fun placeSimCallFromDialpad(simInfo: TelecomSimInfo?) {
        if (blockDialIfCallRunning()) return
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
            viewModelScope.launch { _messages.emit("SIM calling is turned off in Only SIP mode") }
            return
        }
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
        placeSimCall(number, simInfo)
    }

    /**
     * Called from the Dialpad SIP call button(s).
     * - 0 accounts: navigates directly to Calling accounts in Settings
     * - 1 account: [accountIndex] = 0 -> dials directly on slot 1
     * - 2 accounts: [accountIndex] = 0 or 1 -> dials directly on the tapped account button
     * - 3 accounts: [accountIndex] = -1 -> opens centered 3-account Dial Popup with Cancel button
     */
    fun placeCallFromDialpad(accountIndex: Int = 0) {
        if (blockDialIfCallRunning()) return
        if (_configuredAccounts.value.isEmpty()) {
            dismissSipSwipeHint()
            openCallingAccountsScreen(fromSettings = true)
            return
        }

        val currentNumber = _uiState.value.dialedNumber.trim()
        val effectiveNumber = if (currentNumber.isNotEmpty()) {
            currentNumber
        } else {
            val latest = callLogs.value.firstOrNull()?.number?.trim().orEmpty()
            if (latest.isNotEmpty()) {
                _uiState.update { it.copy(dialedNumber = latest) }
                // For 3-account popup trigger, immediately show the chooser with the filled number;
                // for direct 1/2-account call buttons, populate the number first to avoid accidental redials.
                if (accountIndex < 0 && _configuredAccounts.value.size > 1) {
                    latest
                } else {
                    return
                }
            } else {
                viewModelScope.launch { _messages.emit("Enter a number to call") }
                return
            }
        }

        if (accountIndex < 0 && _configuredAccounts.value.size > 1) {
            _uiState.update {
                it.copy(
                    pendingAccountPickerTarget = AccountPickerTarget(
                        number = effectiveNumber,
                        displayName = findContactByNumber(effectiveNumber)?.name,
                        clearDialAfter = true,
                        includeSimOptions = false,
                        useCenteredDialog = true
                    )
                )
            }
            return
        }

        _uiState.update { it.copy(dialedNumber = "", isDialpadOpen = false) }
        placeCall(effectiveNumber, findContactByNumber(effectiveNumber)?.name, accountIndex.coerceAtLeast(0))
    }

    /**
     * Opens the unified SIM + SIP "Choose calling account" bottom sheet from the Dialpad call button
     * (used when 1 SIM + 2+ SIP accounts are active, or when Dual-SIM users select Unified Button).
     */
    fun openUnifiedDialpadAccountPicker() {
        if (blockDialIfCallRunning()) return
        val currentNumber = _uiState.value.dialedNumber.trim()
        val effectiveNumber = if (currentNumber.isNotEmpty()) {
            currentNumber
        } else {
            val latest = callLogs.value.firstOrNull()?.number?.trim().orEmpty()
            if (latest.isNotEmpty()) {
                _uiState.update { it.copy(dialedNumber = latest) }
                latest
            } else {
                viewModelScope.launch { _messages.emit("Enter a number to call") }
                return
            }
        }
        val includeSimOptions = _uiState.value.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP
        _uiState.update {
            it.copy(
                pendingAccountPickerTarget = AccountPickerTarget(
                    number = effectiveNumber,
                    displayName = findContactByNumber(effectiveNumber)?.name,
                    clearDialAfter = true,
                    includeSimOptions = includeSimOptions,
                    useCenteredDialog = false
                )
            )
        }
    }

    /**
     * Smart-dial from Call Logs or Contacts:
     * - In Default Dialer + SIP mode: shows SIM + SIP picker when multiple lines exist; otherwise dials SIM directly.
     * - In Only SIP mode: dials slot 1 directly when 1 account is configured, or opens SIP account picker for 2-3 accounts.
     */
    fun initiateSmartCall(number: String, displayName: String? = null) {
        if (blockDialIfCallRunning()) return
        val isDefaultMode = _uiState.value.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP
        val sipEnabled = _uiState.value.effectiveSipEnabled
        val sipCount = if (sipEnabled) _configuredAccounts.value.size else 0
        val sims = _activeSims.value

        if (isDefaultMode) {
            val totalLines = sims.size.coerceAtLeast(1) + sipCount
            if (totalLines > 1) {
                _uiState.update {
                    it.copy(
                        pendingAccountPickerTarget = AccountPickerTarget(
                            number = number,
                            displayName = displayName,
                            clearDialAfter = false,
                            includeSimOptions = true
                        )
                    )
                }
            } else {
                placeSimCall(number, sims.firstOrNull())
            }
            return
        }

        if (sipCount > 1) {
            _uiState.update {
                it.copy(
                    pendingAccountPickerTarget = AccountPickerTarget(
                        number = number,
                        displayName = displayName,
                        clearDialAfter = false,
                        includeSimOptions = false
                    )
                )
            }
        } else {
            placeCall(number, displayName, accountIndex = 0)
        }
    }

    fun dismissAccountPicker() {
        _uiState.update { it.copy(pendingAccountPickerTarget = null) }
    }

    fun confirmSimPickerSelection(simInfo: TelecomSimInfo) {
        val target = _uiState.value.pendingAccountPickerTarget ?: return
        _uiState.update {
            it.copy(
                pendingAccountPickerTarget = null,
                dialedNumber = if (target.clearDialAfter) "" else it.dialedNumber,
                isDialpadOpen = if (target.clearDialAfter) false else it.isDialpadOpen
            )
        }
        placeSimCall(target.number, simInfo)
    }

    fun confirmAccountPickerSelection(accountIndex: Int) {
        val target = _uiState.value.pendingAccountPickerTarget ?: return
        _uiState.update {
            it.copy(
                pendingAccountPickerTarget = null,
                dialedNumber = if (target.clearDialAfter) "" else it.dialedNumber,
                isDialpadOpen = if (target.clearDialAfter) false else it.isDialpadOpen
            )
        }
        placeCall(target.number, target.displayName, accountIndex)
    }

    fun placeSimCall(number: String, simInfo: TelecomSimInfo? = null) {
        if (blockDialIfCallRunning()) return
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
            viewModelScope.launch { _messages.emit("SIM calling is turned off in Only SIP mode") }
            return
        }
        val ok = TelecomHelper.placeSimCall(appContext, number, simInfo)
        if (!ok) {
            viewModelScope.launch { _messages.emit("Unable to place SIM call on this device") }
        }
    }

    fun placeCall(number: String, displayName: String? = null, accountIndex: Int = 0) {
        if (blockDialIfCallRunning()) return
        sipManager.makeCall(number, displayName, accountIndex)
    }

    // --- Unified Active Call Controls (Routes seamlessly between SIM & SIP calls) ---

    fun answerActiveCall() {
        if (callState.value.isSimCall) SimCallBridge.answer() else sipManager.answerCall()
    }

    fun hangupActiveCall() {
        if (callState.value.isSimCall) SimCallBridge.hangup() else sipManager.hangup()
    }

    fun toggleActiveCallMute() {
        if (callState.value.isSimCall) SimCallBridge.toggleMute() else sipManager.toggleMute()
    }

    fun toggleActiveCallHold() {
        if (callState.value.isSimCall) SimCallBridge.toggleHold() else sipManager.toggleHold()
    }

    fun toggleActiveCallSpeaker() {
        if (callState.value.isSimCall) SimCallBridge.toggleSpeaker() else sipManager.toggleSpeaker()
    }

    fun toggleActiveCallKeypad() {
        if (callState.value.isSimCall) SimCallBridge.toggleKeypad() else sipManager.toggleInCallKeypad()
    }

    fun toggleActiveCallRecording() {
        if (callState.value.isSimCall) {
            SimCallBridge.toggleRecording()
        } else {
            sipManager.toggleRecording()
        }
    }

    fun sendActiveCallDtmf(digit: Char) {
        if (callState.value.isSimCall) SimCallBridge.sendDtmf(digit) else sipManager.sendDtmf(digit)
    }

    fun setActiveCallMinimized(minimized: Boolean, showFloatingOverlay: Boolean = false) {
        if (callState.value.isSimCall) {
            SimCallBridge.setMinimized(minimized, showFloatingOverlay)
        } else {
            sipManager.setMinimized(minimized, showFloatingOverlay)
        }
    }

    // --- Contacts & Details ---

    fun onContactSearchChange(query: String) {
        _uiState.update { it.copy(contactSearchQuery = query) }
    }

    fun openCallDetails(number: String) {
        val matchedContact = findContactByNumber(number)
        if (matchedContact != null) {
            _uiState.update {
                it.copy(
                    contactDetailId = matchedContact.id,
                    callDetailNumber = null,
                    isDialpadOpen = false
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    callDetailNumber = number,
                    contactDetailId = null,
                    isDialpadOpen = false
                )
            }
        }
    }

    fun closeCallDetails() {
        recordingPlayer.stop()
        _uiState.update { it.copy(callDetailNumber = null) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openContactDetails(contactId: String) {
        _uiState.update { it.copy(contactDetailId = contactId, callDetailNumber = null) }
    }

    fun closeContactDetails() {
        recordingPlayer.stop()
        _uiState.update { it.copy(contactDetailId = null) }
        clearMissedCallBadgesIfViewingRecents()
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

    fun saveNewSystemContact(
        name: String,
        phone: String,
        phoneType: ContactPhoneType,
        onFallbackToSystemApp: () -> Unit
    ) {
        if (name.isBlank() && phone.isBlank()) {
            viewModelScope.launch { _messages.emit("Please enter a name or number") }
            return
        }
        viewModelScope.launch {
            val result = repository.saveContactToSystemContacts(
                name = name,
                phoneNumber = phone,
                phoneType = phoneType
            )
            closeAddContactDialog()
            result.onSuccess { savedLabel ->
                _uiState.update { it.copy(hasContactsPermission = true) }
                refreshTelecomEnvironment()
                _messages.emit("Saved $savedLabel to Contacts")
            }.onFailure {
                onFallbackToSystemApp()
            }
        }
    }

    fun saveNewLocalContact(name: String, phone: String) {
        if (name.isBlank() || phone.isBlank()) {
            viewModelScope.launch { _messages.emit("Please enter both name and number") }
            return
        }
        viewModelScope.launch {
            repository.addLocalContact(name, phone)
            closeAddContactDialog()
            _messages.emit("Saved ${name.trim()} to Contacts")
        }
    }

    fun openEditContactDialog(contact: ContactItem) {
        if (contact.isDeviceContact || contact.localId == null) {
            viewModelScope.launch { _messages.emit("Device contacts are managed in your phone's Contacts app") }
            return
        }
        _uiState.update { it.copy(editingContact = contact) }
    }

    fun closeEditContactDialog() {
        _uiState.update { it.copy(editingContact = null) }
    }

    fun saveEditedLocalContact(contact: ContactItem, name: String, phone: String) {
        val localId = contact.localId ?: return
        if (name.isBlank() || phone.isBlank()) {
            viewModelScope.launch { _messages.emit("Please enter both name and number") }
            return
        }
        viewModelScope.launch {
            repository.updateLocalContact(localId, name, phone)
            closeEditContactDialog()
            _messages.emit("Updated ${name.trim()}")
        }
    }

    fun toggleContactFavorite(contact: ContactItem) {
        val nextFavorite = !contact.isFavorite
        viewModelScope.launch {
            val updated = if (contact.isDeviceContact) {
                val deviceId = contact.deviceContactId
                    ?: contact.id.removePrefix("device_").toLongOrNull()
                if (deviceId != null) {
                    repository.setDeviceContactFavorite(deviceId, nextFavorite)
                } else {
                    false
                }
            } else {
                val localId = contact.localId
                if (localId != null) {
                    repository.toggleLocalFavorite(localId, nextFavorite)
                    true
                } else {
                    false
                }
            }
            if (updated) {
                _messages.emit(
                    if (nextFavorite) "Added ${contact.name} to star contacts"
                    else "Removed ${contact.name} from star contacts"
                )
            } else {
                _messages.emit("Unable to update star contact")
            }
        }
    }

    fun toggleLocalContactFavorite(contact: ContactItem) {
        toggleContactFavorite(contact)
    }

    fun startUndoableDeleteContact(contact: ContactItem) {
        val previous = pendingUndoContact
        if (previous != null && previous.id != contact.id) {
            undoDeleteJob?.cancel()
            undoDeleteJob = null
            pendingUndoContact = null
            viewModelScope.launch {
                commitContactDeletion(previous)
            }
        } else if (previous != null && previous.id == contact.id) {
            return
        }

        pendingUndoContact = contact
        softDeletedContactIds.update { it + contact.id }
        _uiState.update { state ->
            state.copy(
                pendingDeleteContact = null,
                undoDeleteContact = contact,
                contactDetailId = if (state.contactDetailId == contact.id) null else state.contactDetailId
            )
        }

        undoDeleteJob = viewModelScope.launch {
            delay(5_000L)
            commitContactDeletion(contact)
        }
    }

    fun undoPendingDeleteContact() {
        val target = pendingUndoContact ?: _uiState.value.undoDeleteContact ?: return
        undoDeleteJob?.cancel()
        undoDeleteJob = null
        pendingUndoContact = null
        softDeletedContactIds.update { it - target.id }
        _uiState.update { it.copy(undoDeleteContact = null) }
        viewModelScope.launch {
            _messages.emit("Restored ${target.name}")
        }
    }

    private suspend fun commitContactDeletion(contact: ContactItem) {
        if (pendingUndoContact?.id == contact.id) {
            pendingUndoContact = null
        }
        _uiState.update { state ->
            if (state.undoDeleteContact?.id == contact.id) {
                state.copy(undoDeleteContact = null)
            } else {
                state
            }
        }
        val deleted = performPermanentContactDelete(contact)
        softDeletedContactIds.update { it - contact.id }
        if (!deleted) {
            _messages.emit("Unable to delete ${contact.name}")
        }
    }

    private suspend fun performPermanentContactDelete(contact: ContactItem): Boolean {
        return if (contact.isDeviceContact) {
            val deviceId = contact.deviceContactId
                ?: contact.id.removePrefix("device_").toLongOrNull()
            if (deviceId != null) {
                repository.deleteDeviceContact(deviceId, contact.lookupKey)
            } else {
                false
            }
        } else {
            val localId = contact.localId
            if (localId != null) {
                repository.deleteLocalContact(localId)
                true
            } else {
                false
            }
        }
    }

    fun requestDeleteLocalContact(contact: ContactItem) {
        if (contact.isDeviceContact || contact.localId == null) return
        _uiState.update { it.copy(pendingDeleteContact = contact) }
    }

    // --- Call Notes (Update + 5-second Undoable Delete) ---

    fun saveOrUpdateCallNote(note: CallNoteEntity, newText: String) {
        val trimmed = newText.trim()
        if (trimmed.isEmpty()) {
            // If all text is removed and user clicks Save, delete and show 5s Undo identically to Delete
            startUndoableDeleteCallNote(note)
            return
        }
        viewModelScope.launch {
            repository.upsertCallNote(note.copy(noteText = trimmed))
            _messages.emit(appContext.getString(R.string.call_note_updated_toast))
        }
    }

    fun startUndoableDeleteCallNote(note: CallNoteEntity) {
        val previous = pendingUndoNote
        if (previous != null && previous.id != note.id) {
            undoDeleteNoteJob?.cancel()
            undoDeleteNoteJob = null
            pendingUndoNote = null
            viewModelScope.launch {
                commitNoteDeletion(previous)
            }
        } else if (previous != null && previous.id == note.id) {
            return
        }

        pendingUndoNote = note
        softDeletedNoteIds.update { it + note.id }
        _uiState.update { it.copy(undoDeleteNote = note) }

        undoDeleteNoteJob = viewModelScope.launch {
            delay(5_000L)
            commitNoteDeletion(note)
        }
    }

    fun undoPendingDeleteCallNote() {
        val target = pendingUndoNote ?: _uiState.value.undoDeleteNote ?: return
        undoDeleteNoteJob?.cancel()
        undoDeleteNoteJob = null
        pendingUndoNote = null
        softDeletedNoteIds.update { it - target.id }
        _uiState.update { it.copy(undoDeleteNote = null) }
    }

    private suspend fun commitNoteDeletion(note: CallNoteEntity) {
        if (pendingUndoNote?.id == note.id) {
            pendingUndoNote = null
        }
        _uiState.update { state ->
            if (state.undoDeleteNote?.id == note.id) {
                state.copy(undoDeleteNote = null)
            } else {
                state
            }
        }
        repository.deleteCallNoteById(note.id)
        softDeletedNoteIds.update { it - note.id }
    }

    // --- Scheduled Calls & Reminder Alarms ---

    fun saveScheduledCall(
        number: String,
        displayName: String?,
        scheduledAtMillis: Long,
        note: String,
        reminderOffsetsMinutes: Set<Int>,
        editingId: Long? = null
    ) {
        val cleanedNumber = number.trim()
        if (cleanedNumber.isEmpty()) return
        val csv = reminderOffsetsMinutes
            .filter { it in ScheduledCallEntity.SUPPORTED_OFFSETS_MINUTES }
            .sortedDescending()
            .joinToString(",")
        viewModelScope.launch {
            val savedItem = ScheduledCallEntity(
                id = editingId ?: 0L,
                number = cleanedNumber,
                displayName = displayName?.trim()?.takeIf { it.isNotBlank() },
                note = note.trim(),
                scheduledAtMillis = scheduledAtMillis,
                reminderOffsetsCsv = csv,
                isCompleted = false,
                createdAtMillis = System.currentTimeMillis()
            )
            val savedId = repository.upsertScheduledCall(savedItem)
            val persisted = savedItem.copy(id = savedId)
            ScheduledCallReminderManager.scheduleAlarmsForItem(appContext, persisted)
            _messages.emit(
                appContext.getString(
                    if (editingId != null) R.string.schedule_call_updated_toast
                    else R.string.schedule_call_saved_toast
                )
            )
        }
    }

    fun deleteScheduledCall(item: ScheduledCallEntity) {
        ScheduledCallReminderManager.cancelAlarmsForItem(appContext, item.id)
        viewModelScope.launch {
            repository.deleteScheduledCallById(item.id)
            _messages.emit(appContext.getString(R.string.schedule_call_deleted_toast))
        }
    }

    fun markScheduledCallCompleted(scheduleId: Long) {
        if (scheduleId <= 0L) return
        ScheduledCallReminderManager.cancelAlarmsForItem(appContext, scheduleId)
        viewModelScope.launch {
            repository.markScheduledCallCompleted(scheduleId, true)
        }
    }

    fun dismissDeleteLocalContact() {
        _uiState.update { it.copy(pendingDeleteContact = null) }
    }

    fun confirmDeleteLocalContact() {
        val target = _uiState.value.pendingDeleteContact ?: return
        val localId = target.localId ?: return
        viewModelScope.launch {
            repository.deleteLocalContact(localId)
            _uiState.update { state ->
                state.copy(
                    pendingDeleteContact = null,
                    contactDetailId = if (state.contactDetailId == target.id) null else state.contactDetailId
                )
            }
            _messages.emit("Deleted ${target.name}")
        }
    }

    fun deleteLocalContact(contact: ContactItem) {
        requestDeleteLocalContact(contact)
    }

    // --- SIP Balance Lookup, Error Recovery, CDR Call Log Import & Security ---

    private fun syncBillingStatesWithAccounts(accounts: List<SipAccountConfig>) {
        val dismissedUnsupported = sessionStore.getDismissedUnsupportedBalanceIds()
        _billingStates.update { existing ->
            val next = LinkedHashMap<String, SipAccountBillingUiState>(accounts.size)
            accounts.forEachIndexed { idx, acc ->
                val provider = SipBillingClient.detectBillingProvider(acc)
                val consent = sessionStore.getBalanceConsent(acc.id)
                val cached = if (provider != null && consent == SipBalanceConsent.ENABLED) {
                    sessionStore.getCachedBillingSnapshot(acc.id)
                } else {
                    null
                }
                val hasCustomPass = provider != null && !sessionStore.getBillingPasswordOverride(acc.id).isNullOrEmpty()
                val lastCdrImportAt = sessionStore.getLastCdrImportAtMillis(acc.id)
                val lastCdrCheckAt = sessionStore.getLastCdrCheckAtMillis(acc.id)
                val prev = existing[acc.id]
                val sameProvider = prev != null && prev.provider == provider && prev.username == acc.username
                next[acc.id] = SipAccountBillingUiState(
                    accountId = acc.id,
                    accountLabel = acc.callLineLabel(idx + 1),
                    username = acc.username,
                    accountSlot = idx + 1,
                    provider = provider,
                    balanceConsent = consent,
                    balance = if (consent == SipBalanceConsent.ENABLED) {
                        cached?.balance ?: if (sameProvider) prev?.balance else null
                    } else {
                        null
                    },
                    lastSyncedAtMillis = if (consent == SipBalanceConsent.ENABLED) {
                        cached?.syncedAtMillis ?: if (sameProvider) prev?.lastSyncedAtMillis ?: 0L else 0L
                    } else {
                        0L
                    },
                    isLoading = if (sameProvider && consent == SipBalanceConsent.ENABLED) prev?.isLoading == true else false,
                    hasError = if (sameProvider && provider != null && consent == SipBalanceConsent.ENABLED) prev?.hasError == true else false,
                    errorMessage = if (sameProvider && provider != null && consent == SipBalanceConsent.ENABLED) prev?.errorMessage else null,
                    failedRetryCount = if (sameProvider && provider != null && consent == SipBalanceConsent.ENABLED) prev?.failedRetryCount ?: 0 else 0,
                    errorBannerDismissed = if (sameProvider && provider != null && consent == SipBalanceConsent.ENABLED) prev?.errorBannerDismissed == true else false,
                    unsupportedNoticeDismissed = acc.id in dismissedUnsupported,
                    hasCustomPassword = hasCustomPass,
                    lastCheckSucceeded = if (sameProvider && provider != null && consent == SipBalanceConsent.ENABLED) prev?.lastCheckSucceeded == true else false,
                    pendingCdrEntries = if (sameProvider && provider != null && consent == SipBalanceConsent.ENABLED) prev?.pendingCdrEntries.orEmpty() else emptyList(),
                    cdrBannerDismissed = if (sameProvider && provider != null && consent == SipBalanceConsent.ENABLED) prev?.cdrBannerDismissed == true else false,
                    lastCdrImportAtMillis = maxOf(lastCdrImportAt, if (sameProvider) prev?.lastCdrImportAtMillis ?: 0L else 0L),
                    lastCdrCheckAtMillis = maxOf(lastCdrCheckAt, if (sameProvider) prev?.lastCdrCheckAtMillis ?: 0L else 0L),
                    isCheckingCdrDiff = if (sameProvider && provider != null) prev?.isCheckingCdrDiff == true else false,
                    cachedUnmatchedCdrDrafts = if (sameProvider && provider != null) {
                        prev?.cachedUnmatchedCdrDrafts ?: emptyList()
                    } else {
                        emptyList()
                    },
                    cdrCheckAuthRequired = if (sameProvider && provider != null) prev?.cdrCheckAuthRequired == true else false,
                    cdrCheckFailed = if (sameProvider && provider != null) prev?.cdrCheckFailed == true else false
                )
            }
            next
        }
    }

    private fun maybeRefreshBalanceForAccount(
        account: SipAccountConfig,
        force: Boolean,
        isUserRetry: Boolean,
        autoPromptPasswordOnFailure: Boolean = false
    ) {
        val provider = SipBillingClient.detectBillingProvider(account) ?: return
        if (!_uiState.value.effectiveSipEnabled) return

        val consent = sessionStore.getBalanceConsent(account.id)
        if (!SipBillingClient.shouldAutoFetchBalance(consent = consent, isSupported = true)) {
            return
        }

        val existing = _billingStates.value[account.id]
        // Stop automatic checks once an account already failed until user retries or changes password
        if (!force && existing?.hasError == true) return

        val cached = sessionStore.getCachedBillingSnapshot(account.id)
        val lastSynced = maxOf(existing?.lastSyncedAtMillis ?: 0L, cached?.syncedAtMillis ?: 0L)
        val now = System.currentTimeMillis()
        if (!SipBillingClient.shouldRefreshBalance(lastSynced, now, force = force)) {
            return
        }
        if (!inFlightBillingIds.add(account.id)) return

        _billingStates.update { map ->
            val current = map[account.id] ?: return@update map
            map + (account.id to current.copy(isLoading = true))
        }

        viewModelScope.launch {
            try {
                val effectivePassword = sessionStore.getBillingPasswordOverride(account.id)
                    ?: account.password
                // Reuse cached Bearer token to avoid repeated POST /api/login calls; SipBillingClient
                // automatically re-authenticates if the server responds with 401/403.
                val cachedToken = if (isUserRetry && existing?.hasError == true) {
                    null
                } else {
                    sessionStore.getBillingToken(account.id)
                }
                val shouldFetchInitialCdr = !sessionStore.isInitialCdrImportSettled(account.id)
                val result = SipBillingClient.fetchBalanceAndCdr(
                    provider = provider,
                    username = account.username,
                    password = effectivePassword,
                    cachedToken = cachedToken,
                    includeCdr = shouldFetchInitialCdr
                )

                when (result) {
                    is SipBillingFetchResult.Success -> {
                        val syncedNow = System.currentTimeMillis()
                        sessionStore.setBillingToken(account.id, result.token)
                        sessionStore.saveCachedBillingSnapshot(account.id, result.balance, syncedNow)
                        val freshCdr = if (shouldFetchInitialCdr) {
                            val alreadyImportedUuids = sessionStore.getImportedCdrUuids()
                            val filtered = result.cdrEntries.filterNot { it.callUuid in alreadyImportedUuids }
                            if (filtered.isEmpty()) {
                                // First-time check found nothing new to import — lock so future
                                // syncs stay strictly balance-only and use device call logs only.
                                sessionStore.markInitialCdrImportSettled(account.id)
                            }
                            filtered
                        } else {
                            emptyList()
                        }

                        _billingStates.update { map ->
                            val current = map[account.id] ?: return@update map
                            map + (
                                account.id to current.copy(
                                    balanceConsent = SipBalanceConsent.ENABLED,
                                    balance = result.balance,
                                    lastSyncedAtMillis = syncedNow,
                                    isLoading = false,
                                    hasError = false,
                                    errorMessage = null,
                                    failedRetryCount = 0,
                                    errorBannerDismissed = false,
                                    lastCheckSucceeded = true,
                                    pendingCdrEntries = freshCdr,
                                    cdrBannerDismissed = if (freshCdr.isNotEmpty()) false else true
                                )
                            )
                        }
                        if (isUserRetry || autoPromptPasswordOnFailure) {
                            _messages.emit("Balance updated: ${SipBillingClient.formatTakaBalance(result.balance)}")
                        }
                    }

                    is SipBillingFetchResult.Failure -> {
                        if (result.isAuthError) {
                            sessionStore.setBillingToken(account.id, null)
                        }
                        _billingStates.update { map ->
                            val current = map[account.id] ?: return@update map
                            val nextRetryCount = if (isUserRetry) {
                                (current.failedRetryCount + 1).coerceAtMost(SipBillingClient.MAX_BALANCE_RETRIES)
                            } else {
                                current.failedRetryCount
                            }
                            map + (
                                account.id to current.copy(
                                    isLoading = false,
                                    hasError = true,
                                    errorMessage = result.reason,
                                    failedRetryCount = nextRetryCount,
                                    errorBannerDismissed = false,
                                    lastCheckSucceeded = false
                                )
                            )
                        }
                        if (autoPromptPasswordOnFailure) {
                            _uiState.update { it.copy(billingPasswordPromptAccountId = account.id) }
                        }
                    }
                }
            } finally {
                inFlightBillingIds.remove(account.id)
            }
        }
    }

    fun respondToBalanceOptIn(accountId: String, allow: Boolean) {
        val account = _configuredAccounts.value.firstOrNull { it.id == accountId } ?: return
        val provider = SipBillingClient.detectBillingProvider(account)
        val newConsent = if (allow) SipBalanceConsent.ENABLED else SipBalanceConsent.DECLINED
        sessionStore.setBalanceConsent(accountId, newConsent)

        val cached = if (allow && provider != null) {
            sessionStore.getCachedBillingSnapshot(accountId)
        } else {
            null
        }

        _billingStates.update { map ->
            val current = map[accountId] ?: return@update map
            map + (
                accountId to current.copy(
                    balanceConsent = newConsent,
                    balance = if (allow) cached?.balance ?: current.balance else null,
                    lastSyncedAtMillis = if (allow) cached?.syncedAtMillis ?: current.lastSyncedAtMillis else 0L,
                    isLoading = false,
                    hasError = if (allow) current.hasError else false,
                    errorMessage = if (allow) current.errorMessage else null,
                    errorBannerDismissed = false
                )
            )
        }

        _uiState.update { state ->
            state.copy(
                balancePromptAccountId = if (state.balancePromptAccountId == accountId) null else state.balancePromptAccountId,
                balanceUnavailableAccountId = if (allow && provider == null) accountId else state.balanceUnavailableAccountId
            )
        }

        if (allow && provider != null) {
            maybeRefreshBalanceForAccount(
                account = account,
                force = true,
                isUserRetry = false,
                autoPromptPasswordOnFailure = true
            )
        }
    }

    fun openBalanceOptInPrompt(accountId: String) {
        if (_billingStates.value[accountId] == null) return
        _uiState.update { it.copy(balancePromptAccountId = accountId) }
    }

    fun dismissBalanceOptInPrompt() {
        _uiState.update { it.copy(balancePromptAccountId = null) }
    }

    fun openBalanceUnavailableDialog(accountId: String) {
        if (_billingStates.value[accountId] == null) return
        _uiState.update { it.copy(balanceUnavailableAccountId = accountId) }
    }

    fun dismissBalanceUnavailableDialog() {
        _uiState.update { it.copy(balanceUnavailableAccountId = null) }
    }

    fun openBillingPasswordPrompt(accountId: String) {
        val state = _billingStates.value[accountId] ?: return
        if (!state.isSupported) return
        _uiState.update { it.copy(billingPasswordPromptAccountId = accountId) }
    }

    fun dismissBillingPasswordPrompt() {
        _uiState.update { it.copy(billingPasswordPromptAccountId = null) }
    }

    fun retryAccountBalance(accountId: String) {
        val current = _billingStates.value[accountId] ?: return
        if (!current.isSupported || !current.canRetry) return
        val account = _configuredAccounts.value.firstOrNull { it.id == accountId } ?: return
        sessionStore.setBalanceConsent(accountId, SipBalanceConsent.ENABLED)
        _billingStates.update { map ->
            val state = map[accountId] ?: return@update map
            map + (accountId to state.copy(balanceConsent = SipBalanceConsent.ENABLED))
        }
        maybeRefreshBalanceForAccount(account, force = true, isUserRetry = true)
    }

    fun submitBillingPasswordAndRetry(accountId: String, password: String) {
        val trimmed = password.trim()
        if (trimmed.isEmpty()) return
        val account = _configuredAccounts.value.firstOrNull { it.id == accountId } ?: return
        if (SipBillingClient.detectBillingProvider(account) == null) return

        sessionStore.setBalanceConsent(accountId, SipBalanceConsent.ENABLED)
        sessionStore.setBillingPasswordOverride(accountId, trimmed)
        sessionStore.setBillingToken(accountId, null)
        _uiState.update { state ->
            if (state.billingPasswordPromptAccountId == accountId) {
                state.copy(billingPasswordPromptAccountId = null)
            } else {
                state
            }
        }
        _billingStates.update { map ->
            val current = map[accountId] ?: return@update map
            map + (
                accountId to current.copy(
                    balanceConsent = SipBalanceConsent.ENABLED,
                    failedRetryCount = 0,
                    errorBannerDismissed = false,
                    hasCustomPassword = true
                )
            )
        }
        maybeRefreshBalanceForAccount(account, force = true, isUserRetry = true)
    }

    fun dismissBalanceErrorBanner(accountId: String) {
        _billingStates.update { map ->
            val current = map[accountId] ?: return@update map
            map + (accountId to current.copy(errorBannerDismissed = true))
        }
    }

    fun dismissUnsupportedBalanceNotice(accountId: String) {
        sessionStore.dismissUnsupportedBalanceNotice(accountId)
        _billingStates.update { map ->
            val current = map[accountId] ?: return@update map
            map + (accountId to current.copy(unsupportedNoticeDismissed = true))
        }
    }

    fun importPendingSipCdrLogs() {
        if (_uiState.value.callingMode != AppCallingMode.ONLY_SIP) return
        if (_uiState.value.isBannerCdrImporting) return
        val eligibleStates = _billingStates.value.values.filter {
            it.isSupported && it.lastCheckSucceeded && it.pendingCdrEntries.isNotEmpty()
        }
        if (eligibleStates.isEmpty()) return

        // Synchronous lock prevents duplicate clicks immediately before IO coroutine runs
        _uiState.update { it.copy(isBannerCdrImporting = true) }

        viewModelScope.launch {
            try {
                val drafts = eligibleStates.flatMap { state ->
                    state.pendingCdrEntries.mapNotNull { entry ->
                        SipBillingClient.toCallLogDraft(
                            entry = entry,
                            ownUsername = state.username,
                            accountSlot = state.accountSlot
                        )
                    }
                }
                val importedCount = repository.importCdrCallLogs(drafts)
                val importedAt = System.currentTimeMillis()
                val allUuids = eligibleStates.flatMap { state ->
                    state.pendingCdrEntries.map { it.callUuid }
                }
                val settledIds = eligibleStates.map { it.accountId }
                sessionStore.markCdrUuidsImported(allUuids)
                sessionStore.markInitialCdrImportSettled(settledIds)
                settledIds.forEach { accId ->
                    sessionStore.setLastCdrImportAtMillis(accId, importedAt)
                    sessionStore.setLastCdrCheckAtMillis(accId, importedAt)
                    sessionStore.setCachedCdrDrafts(accId, emptyList())
                }
                if (importedCount > 0) {
                    val highlightedUuids = drafts.map { it.cdrUuid }.filter { it.isNotBlank() }.toSet()
                    _uiState.update { it.copy(recentlyImportedCdrUuids = highlightedUuids) }
                    cdrHighlightClearJob?.cancel()
                    cdrHighlightClearJob = viewModelScope.launch {
                        delay(2_000L)
                        _uiState.update { it.copy(recentlyImportedCdrUuids = emptySet()) }
                    }
                }
                _billingStates.update { map ->
                    map.mapValues { (_, st) ->
                        if (st.accountId in settledIds) {
                            st.copy(
                                pendingCdrEntries = emptyList(),
                                cdrBannerDismissed = true,
                                lastCdrImportAtMillis = importedAt,
                                lastCdrCheckAtMillis = importedAt,
                                cachedUnmatchedCdrDrafts = emptyList(),
                                isCheckingCdrDiff = false,
                                cdrCheckAuthRequired = false,
                                cdrCheckFailed = false
                            )
                        } else {
                            st
                        }
                    }
                }
                val msg = if (importedCount > 0) {
                    "Imported $importedCount recent SIP call log${if (importedCount == 1) "" else "s"}"
                } else {
                    "Recent SIP call logs are already saved"
                }
                _messages.emit(msg)
            } finally {
                _uiState.update { it.copy(isBannerCdrImporting = false) }
            }
        }
    }

    fun dismissCdrImportBanner() {
        if (_uiState.value.isBannerCdrImporting) return
        val settledAccountIds = _billingStates.value.values
            .filter { it.pendingCdrEntries.isNotEmpty() }
            .map { it.accountId }
        if (settledAccountIds.isNotEmpty()) {
            sessionStore.markInitialCdrImportSettled(settledAccountIds)
        }
        _billingStates.update { map ->
            map.mapValues { (_, st) ->
                if (st.pendingCdrEntries.isNotEmpty()) {
                    st.copy(pendingCdrEntries = emptyList(), cdrBannerDismissed = true)
                } else {
                    st
                }
            }
        }
        viewModelScope.launch {
            _messages.emit("You can import later from calling account section")
        }
    }

    /**
     * Runs the once-daily server vs. device/system call log comparison when opening Call Log Importer.
     * Enforces at most 1 server request per 24 hours per supported SIP account; within the same 24h
     * window it reconciles cached server drafts locally against live device/system logs with zero network calls.
     */
    private fun runDailyCdrDiffChecksForImporter() {
        val accountsList = _configuredAccounts.value
        accountsList.forEachIndexed { index, account ->
            val provider = SipBillingClient.detectBillingProvider(account) ?: return@forEachIndexed
            runDailyCdrDiffCheckForAccount(
                account = account,
                accountSlot = index + 1,
                provider = provider,
                passwordOverride = null
            )
        }
    }

    /**
     * Saves a user-provided billing portal password and performs the daily diff check for that
     * account inside Call Log Importer.
     */
    fun submitCallLogImporterPassword(accountId: String, password: String) {
        val trimmed = password.trim()
        if (accountId.isBlank() || trimmed.isEmpty()) return
        val accountsList = _configuredAccounts.value
        val idx = accountsList.indexOfFirst { it.id == accountId }
        if (idx < 0) return
        val account = accountsList[idx]
        val provider = SipBillingClient.detectBillingProvider(account) ?: return
        _uiState.update { it.copy(callLogImporterAuthAccountId = null) }
        runDailyCdrDiffCheckForAccount(
            account = account,
            accountSlot = idx + 1,
            provider = provider,
            passwordOverride = trimmed
        )
    }

    private fun runDailyCdrDiffCheckForAccount(
        account: SipAccountConfig,
        accountSlot: Int,
        provider: SipBillingProvider,
        passwordOverride: String?
    ) {
        val accountId = account.id
        if (accountId in _uiState.value.importingCdrAccountIds) return

        val now = System.currentTimeMillis()
        val lastImportedAt = sessionStore.getLastCdrImportAtMillis(accountId)
        if (!SipBillingClient.canImportCdrToday(isSupported = true, lastImportAtMillis = lastImportedAt, nowMillis = now)) {
            _billingStates.update { map ->
                val cur = map[accountId] ?: return@update map
                map + (
                    accountId to cur.copy(
                        lastCdrImportAtMillis = lastImportedAt,
                        isCheckingCdrDiff = false,
                        cdrCheckAuthRequired = false,
                        cdrCheckFailed = false
                    )
                )
            }
            return
        }

        if (!inFlightCdrCheckIds.add(accountId)) return

        val lastCheckedAt = sessionStore.getLastCdrCheckAtMillis(accountId)
        val trimmedOverride = passwordOverride?.trim().orEmpty()
        val shouldFetchFromServer = trimmedOverride.isNotEmpty() || SipBillingClient.canCheckCdrToday(
            isSupported = true,
            lastCheckAtMillis = lastCheckedAt,
            lastImportAtMillis = lastImportedAt,
            nowMillis = now
        )

        _billingStates.update { map ->
            val cur = map[accountId] ?: return@update map
            map + (
                accountId to cur.copy(
                    isCheckingCdrDiff = true,
                    cdrCheckAuthRequired = false,
                    cdrCheckFailed = false
                )
            )
        }

        viewModelScope.launch {
            try {
                if (!shouldFetchFromServer) {
                    // Already checked within 24h: re-compare cached server snapshot against live
                    // device/system call logs locally (zero extra server requests).
                    val cachedDrafts = sessionStore.getCachedCdrDrafts(accountId)
                    val unmatched = repository.findUnmatchedCdrDrafts(cachedDrafts)
                    if (unmatched.size != cachedDrafts.size) {
                        sessionStore.setCachedCdrDrafts(accountId, unmatched)
                    }
                    _billingStates.update { map ->
                        val cur = map[accountId] ?: return@update map
                        map + (
                            accountId to cur.copy(
                                lastCdrCheckAtMillis = lastCheckedAt,
                                cachedUnmatchedCdrDrafts = unmatched,
                                isCheckingCdrDiff = false,
                                cdrCheckAuthRequired = false,
                                cdrCheckFailed = false
                            )
                        )
                    }
                    return@launch
                }

                if (trimmedOverride.isNotEmpty()) {
                    sessionStore.setBillingPasswordOverride(accountId, trimmedOverride)
                    sessionStore.setBillingToken(accountId, null)
                }
                val effectivePassword = sessionStore.getBillingPasswordOverride(accountId)
                    ?: account.password
                val cachedToken = if (trimmedOverride.isNotEmpty()) {
                    null
                } else {
                    sessionStore.getBillingToken(accountId)
                }

                val result = SipBillingClient.fetchBalanceAndCdr(
                    provider = provider,
                    username = account.username,
                    password = effectivePassword,
                    cachedToken = cachedToken,
                    includeCdr = true
                )

                val accountLabel = account.callLineLabel(accountSlot)
                when (result) {
                    is SipBillingFetchResult.Success -> {
                        val checkedAt = System.currentTimeMillis()
                        sessionStore.setBillingToken(accountId, result.token)
                        val consent = sessionStore.getBalanceConsent(accountId)
                        if (consent == SipBalanceConsent.ENABLED) {
                            sessionStore.saveCachedBillingSnapshot(accountId, result.balance, checkedAt)
                        }
                        val allDrafts = result.cdrEntries.mapNotNull { entry ->
                            SipBillingClient.toCallLogDraft(
                                entry = entry,
                                ownUsername = account.username,
                                accountSlot = accountSlot
                            )
                        }
                        val unmatched = repository.findUnmatchedCdrDrafts(allDrafts)
                        sessionStore.setLastCdrCheckAtMillis(accountId, checkedAt)
                        sessionStore.setCachedCdrDrafts(accountId, unmatched)

                        _billingStates.update { map ->
                            val cur = map[accountId] ?: return@update map
                            map + (
                                accountId to cur.copy(
                                    balance = if (consent == SipBalanceConsent.ENABLED) result.balance else cur.balance,
                                    lastSyncedAtMillis = if (consent == SipBalanceConsent.ENABLED) checkedAt else cur.lastSyncedAtMillis,
                                    hasCustomPassword = !sessionStore.getBillingPasswordOverride(accountId).isNullOrEmpty(),
                                    lastCdrCheckAtMillis = checkedAt,
                                    cachedUnmatchedCdrDrafts = unmatched,
                                    isCheckingCdrDiff = false,
                                    cdrCheckAuthRequired = false,
                                    cdrCheckFailed = false
                                )
                            )
                        }

                        if (trimmedOverride.isNotEmpty()) {
                            val msg = if (unmatched.isEmpty()) {
                                "$accountLabel call logs are all up-to-date"
                            } else {
                                "Import available for $accountLabel"
                            }
                            _messages.emit(msg)
                        }
                    }

                    is SipBillingFetchResult.Failure -> {
                        if (result.isAuthError) {
                            sessionStore.setBillingToken(accountId, null)
                            _billingStates.update { map ->
                                val cur = map[accountId] ?: return@update map
                                map + (
                                    accountId to cur.copy(
                                        isCheckingCdrDiff = false,
                                        cdrCheckAuthRequired = true,
                                        cdrCheckFailed = false
                                    )
                                )
                            }
                            if (trimmedOverride.isNotEmpty()) {
                                _uiState.update { it.copy(callLogImporterAuthAccountId = accountId) }
                                _messages.emit("Incorrect billing portal password for $accountLabel")
                            }
                        } else {
                            _billingStates.update { map ->
                                val cur = map[accountId] ?: return@update map
                                map + (
                                    accountId to cur.copy(
                                        isCheckingCdrDiff = false,
                                        cdrCheckAuthRequired = false,
                                        cdrCheckFailed = true
                                    )
                                )
                            }
                            if (trimmedOverride.isNotEmpty()) {
                                _messages.emit("Could not check call logs: ${result.reason}")
                            }
                        }
                    }
                }
            } finally {
                inFlightCdrCheckIds.remove(accountId)
            }
        }
    }

    /**
     * Manual on-demand call log import triggered from Calling Accounts -> ⋮ -> Call logs.
     * Enforces synchronous double-click lock, silent 24-hour per-account cooldown, reuses today's
     * daily check snapshot without making redundant server requests, and performs lossless merging
     * with pre-existing device call logs (zero deletions).
     */
    fun importAccountCallLogsFromImporter(
        accountId: String,
        passwordOverride: String? = null
    ) {
        if (accountId.isBlank()) return
        if (accountId in _uiState.value.importingCdrAccountIds) return

        val accountsList = _configuredAccounts.value
        val accountIdx = accountsList.indexOfFirst { it.id == accountId }
        if (accountIdx < 0) return
        val account = accountsList[accountIdx]
        val accountSlot = accountIdx + 1
        val accountLabel = account.callLineLabel(accountSlot)
        val provider = SipBillingClient.detectBillingProvider(account)
        if (provider == null) {
            viewModelScope.launch {
                _messages.emit("Import unavailable")
            }
            return
        }

        val lastImportedAt = sessionStore.getLastCdrImportAtMillis(accountId)
        val now = System.currentTimeMillis()
        if (!SipBillingClient.canImportCdrToday(isSupported = true, lastImportAtMillis = lastImportedAt, nowMillis = now)) {
            _billingStates.update { map ->
                val cur = map[accountId] ?: return@update map
                map + (accountId to cur.copy(lastCdrImportAtMillis = lastImportedAt))
            }
            viewModelScope.launch {
                _messages.emit("Come back later, log available soon.")
            }
            return
        }

        // Synchronously lock UI immediately on click so repeated taps cannot queue extra requests
        _uiState.update {
            it.copy(
                importingCdrAccountIds = it.importingCdrAccountIds + accountId,
                callLogImporterAuthAccountId = null
            )
        }

        viewModelScope.launch {
            try {
                val trimmedOverride = passwordOverride?.trim().orEmpty()
                val lastCheckedAt = sessionStore.getLastCdrCheckAtMillis(accountId)
                val hasFreshDailyCheck = trimmedOverride.isEmpty() &&
                    lastCheckedAt > 0L &&
                    (now - lastCheckedAt) in 0L until SipBillingClient.DAILY_CDR_CHECK_COOLDOWN_MS

                if (hasFreshDailyCheck) {
                    val cachedDrafts = _billingStates.value[accountId]
                        ?.cachedUnmatchedCdrDrafts
                        ?.takeIf { it.isNotEmpty() }
                        ?: sessionStore.getCachedCdrDrafts(accountId)
                    val completedAt = System.currentTimeMillis()
                    val importedCount = repository.importCdrCallLogs(cachedDrafts)
                    sessionStore.markCdrUuidsImported(cachedDrafts.map { it.cdrUuid })
                    sessionStore.markInitialCdrImportSettled(accountId)
                    sessionStore.setCachedCdrDrafts(accountId, emptyList())
                    if (importedCount > 0) {
                        sessionStore.setLastCdrImportAtMillis(accountId, completedAt)
                        val highlightedUuids = cachedDrafts.map { it.cdrUuid }.filter { it.isNotBlank() }.toSet()
                        _uiState.update { it.copy(recentlyImportedCdrUuids = highlightedUuids) }
                        cdrHighlightClearJob?.cancel()
                        cdrHighlightClearJob = viewModelScope.launch {
                            delay(2_000L)
                            _uiState.update { it.copy(recentlyImportedCdrUuids = emptySet()) }
                        }
                    }
                    _billingStates.update { map ->
                        val current = map[accountId] ?: return@update map
                        map + (
                            accountId to current.copy(
                                pendingCdrEntries = emptyList(),
                                cdrBannerDismissed = true,
                                lastCdrImportAtMillis = if (importedCount > 0) completedAt else current.lastCdrImportAtMillis,
                                lastCdrCheckAtMillis = maxOf(lastCheckedAt, completedAt),
                                cachedUnmatchedCdrDrafts = emptyList(),
                                isCheckingCdrDiff = false,
                                cdrCheckAuthRequired = false,
                                cdrCheckFailed = false
                            )
                        )
                    }
                    val msg = if (importedCount > 0) {
                        "Imported $importedCount call log${if (importedCount == 1) "" else "s"} from $accountLabel"
                    } else {
                        "$accountLabel call logs are all up-to-date"
                    }
                    _messages.emit(msg)
                    return@launch
                }

                if (trimmedOverride.isNotEmpty()) {
                    sessionStore.setBillingPasswordOverride(accountId, trimmedOverride)
                    sessionStore.setBillingToken(accountId, null)
                }
                val effectivePassword = sessionStore.getBillingPasswordOverride(accountId)
                    ?: account.password
                val cachedToken = if (trimmedOverride.isNotEmpty()) {
                    null
                } else {
                    sessionStore.getBillingToken(accountId)
                }

                val result = SipBillingClient.fetchBalanceAndCdr(
                    provider = provider,
                    username = account.username,
                    password = effectivePassword,
                    cachedToken = cachedToken,
                    includeCdr = true
                )

                when (result) {
                    is SipBillingFetchResult.Success -> {
                        val completedAt = System.currentTimeMillis()
                        sessionStore.setBillingToken(accountId, result.token)
                        val consent = sessionStore.getBalanceConsent(accountId)
                        if (consent == SipBalanceConsent.ENABLED) {
                            sessionStore.saveCachedBillingSnapshot(accountId, result.balance, completedAt)
                        }

                        val drafts = result.cdrEntries.mapNotNull { entry ->
                            SipBillingClient.toCallLogDraft(
                                entry = entry,
                                ownUsername = account.username,
                                accountSlot = accountSlot
                            )
                        }
                        val importedCount = repository.importCdrCallLogs(drafts)
                        sessionStore.markCdrUuidsImported(result.cdrEntries.map { it.callUuid })
                        sessionStore.markInitialCdrImportSettled(accountId)
                        sessionStore.setLastCdrCheckAtMillis(accountId, completedAt)
                        sessionStore.setCachedCdrDrafts(accountId, emptyList())
                        if (importedCount > 0) {
                            sessionStore.setLastCdrImportAtMillis(accountId, completedAt)
                            val highlightedUuids = drafts.map { it.cdrUuid }.filter { it.isNotBlank() }.toSet()
                            _uiState.update { it.copy(recentlyImportedCdrUuids = highlightedUuids) }
                            cdrHighlightClearJob?.cancel()
                            cdrHighlightClearJob = viewModelScope.launch {
                                delay(2_000L)
                                _uiState.update { it.copy(recentlyImportedCdrUuids = emptySet()) }
                            }
                        }

                        _billingStates.update { map ->
                            val current = map[accountId] ?: return@update map
                            map + (
                                accountId to current.copy(
                                    balance = if (consent == SipBalanceConsent.ENABLED) result.balance else current.balance,
                                    lastSyncedAtMillis = if (consent == SipBalanceConsent.ENABLED) completedAt else current.lastSyncedAtMillis,
                                    isLoading = false,
                                    hasError = false,
                                    errorMessage = null,
                                    failedRetryCount = 0,
                                    errorBannerDismissed = false,
                                    hasCustomPassword = !sessionStore.getBillingPasswordOverride(accountId).isNullOrEmpty(),
                                    lastCheckSucceeded = if (consent == SipBalanceConsent.ENABLED) true else current.lastCheckSucceeded,
                                    pendingCdrEntries = emptyList(),
                                    cdrBannerDismissed = true,
                                    lastCdrImportAtMillis = if (importedCount > 0) completedAt else current.lastCdrImportAtMillis,
                                    lastCdrCheckAtMillis = completedAt,
                                    cachedUnmatchedCdrDrafts = emptyList(),
                                    isCheckingCdrDiff = false,
                                    cdrCheckAuthRequired = false,
                                    cdrCheckFailed = false
                                )
                            )
                        }

                        val msg = if (importedCount > 0) {
                            "Imported $importedCount call log${if (importedCount == 1) "" else "s"} from $accountLabel"
                        } else {
                            "$accountLabel call logs are all up-to-date"
                        }
                        _messages.emit(msg)
                    }

                    is SipBillingFetchResult.Failure -> {
                        if (result.isAuthError) {
                            sessionStore.setBillingToken(accountId, null)
                            _uiState.update { it.copy(callLogImporterAuthAccountId = accountId) }
                            _messages.emit("Enter billing portal password for $accountLabel")
                        } else {
                            _messages.emit("Could not import call logs: ${result.reason}")
                        }
                    }
                }
            } finally {
                _uiState.update {
                    it.copy(importingCdrAccountIds = it.importingCdrAccountIds - accountId)
                }
            }
        }
    }

    fun setScreenPrivacyLockEnabled(enabled: Boolean) {
        sessionStore.setScreenPrivacyLockEnabled(enabled)
        ScreenPrivacyController.setEnabled(enabled)
        _uiState.update { it.copy(screenPrivacyLockEnabled = enabled) }
        viewModelScope.launch {
            _messages.emit(
                if (enabled) "Screen privacy lock turned on"
                else "Screen privacy lock turned off"
            )
        }
    }

    // ============================================================================================
    // Isolated MizuDroid-Style Universal SIP Balance Controls (non-BanglaCall / non-Weblink only)
    // ============================================================================================

    fun setUniversalSipBalanceEnabled(enabled: Boolean) {
        mizuBalanceStore.setEnabled(enabled)
        sipManager.setMizuBalanceEnabled(enabled)
        _universalSipBalanceEnabled.value = enabled
        if (!enabled) {
            _mizuBalanceDialogAccountId.value = null
            _mizuBalanceStates.value = emptyMap()
            viewModelScope.launch { _messages.emit("Universal SIP balance turned off") }
        } else {
            val accounts = _configuredAccounts.value
            syncMizuBalanceStatesWithAccounts(accounts)
            val onlineIds = accountStates.value
                .filter { it.state == SipConnectionState.REGISTERED && !it.isPaused }
                .map { it.id }
                .toSet()
            accounts.forEach { acc ->
                if (acc.id in onlineIds) {
                    maybeRefreshMizuBalanceForAccount(acc, force = false)
                }
            }
            viewModelScope.launch { _messages.emit("Universal SIP balance turned on") }
        }
    }

    fun openMizuBalanceDialog(accountId: String) {
        if (!_universalSipBalanceEnabled.value) return
        val account = _configuredAccounts.value.firstOrNull { it.id == accountId } ?: return
        if (!MizuBalanceEngine.isEligibleAccount(account)) return
        if (!_mizuBalanceStates.value.containsKey(accountId)) {
            syncMizuBalanceStatesWithAccounts(_configuredAccounts.value)
        }
        _mizuBalanceDialogAccountId.value = accountId
    }

    fun dismissMizuBalanceDialog() {
        _mizuBalanceDialogAccountId.value = null
    }

    fun saveMizuBalanceApiUrl(accountId: String, rawUrl: String) {
        if (!_universalSipBalanceEnabled.value) return
        val account = _configuredAccounts.value.firstOrNull { it.id == accountId } ?: return
        if (!MizuBalanceEngine.isEligibleAccount(account)) return

        val check = MizuBalanceEngine.validateAndNormalizeUrl(rawUrl)
        val normalized = check.normalizedUrl
        if (!check.isValid || normalized == null) {
            viewModelScope.launch {
                _messages.emit(check.errorMessage ?: "Enter a valid https:// Balance API URL")
            }
            return
        }

        mizuBalanceStore.setApiUrl(accountId, normalized)
        _mizuBalanceStates.update { map ->
            val current = map[accountId] ?: MizuBalanceUiState(
                accountId = account.id,
                accountLabel = account.displayName.ifBlank { account.username },
                username = account.username
            )
            map + (accountId to current.copy(apiUrl = normalized, errorMessage = null))
        }
        maybeRefreshMizuBalanceForAccount(account, force = true)
    }

    fun clearMizuBalanceApiUrl(accountId: String) {
        mizuBalanceStore.setApiUrl(accountId, "")
        val cached = mizuBalanceStore.getCachedBalance(accountId)
        if (cached?.source == MizuBalanceSource.HTTP_API) {
            mizuBalanceStore.clearCachedBalance(accountId)
        }
        _mizuBalanceStates.update { map ->
            val current = map[accountId] ?: return@update map
            val keepSipHeader = current.source != MizuBalanceSource.HTTP_API && current.hasBalance
            map + (
                accountId to current.copy(
                    apiUrl = "",
                    balanceText = if (keepSipHeader) current.balanceText else null,
                    amount = if (keepSipHeader) current.amount else null,
                    currency = if (keepSipHeader) current.currency else "",
                    source = if (keepSipHeader) current.source else null,
                    lastSyncedAtMillis = if (keepSipHeader) current.lastSyncedAtMillis else 0L,
                    isLoading = false,
                    errorMessage = null
                )
            )
        }
        viewModelScope.launch { _messages.emit("Balance API URL cleared") }
    }

    fun refreshMizuBalanceNow(accountId: String) {
        if (!_universalSipBalanceEnabled.value) return
        val account = _configuredAccounts.value.firstOrNull { it.id == accountId } ?: return
        if (!MizuBalanceEngine.isEligibleAccount(account)) return
        val url = mizuBalanceStore.getApiUrl(accountId)
        if (url.isBlank()) {
            sipManager.refreshMizuBalanceForAccount(accountId)
            viewModelScope.launch { _messages.emit("Checking SIP server for balance update…") }
            return
        }
        maybeRefreshMizuBalanceForAccount(account, force = true)
    }

    private fun syncMizuBalanceStatesWithAccounts(accounts: List<SipAccountConfig>) {
        if (!_universalSipBalanceEnabled.value) {
            _mizuBalanceStates.value = emptyMap()
            return
        }
        _mizuBalanceStates.update { existing ->
            val next = LinkedHashMap<String, MizuBalanceUiState>()
            accounts.forEach { acc ->
                if (!MizuBalanceEngine.isEligibleAccount(acc)) return@forEach
                val prev = existing[acc.id]
                val apiUrl = mizuBalanceStore.getApiUrl(acc.id)
                val cached = mizuBalanceStore.getCachedBalance(acc.id)
                next[acc.id] = MizuBalanceUiState(
                    accountId = acc.id,
                    accountLabel = acc.displayName.ifBlank { acc.username },
                    username = acc.username,
                    apiUrl = apiUrl,
                    balanceText = prev?.balanceText ?: cached?.displayText,
                    amount = prev?.amount ?: cached?.amount,
                    currency = prev?.currency?.ifBlank { cached?.currency.orEmpty() } ?: cached?.currency.orEmpty(),
                    source = prev?.source ?: cached?.source,
                    lastSyncedAtMillis = maxOf(prev?.lastSyncedAtMillis ?: 0L, cached?.syncedAtMillis ?: 0L),
                    isLoading = prev?.isLoading == true,
                    errorMessage = prev?.errorMessage
                )
            }
            next
        }
    }

    private fun handleIncomingMizuSipBalanceSignal(signal: MizuSipBalanceSignal) {
        if (!_universalSipBalanceEnabled.value) return
        val eligible = _configuredAccounts.value.filter { MizuBalanceEngine.isEligibleAccount(it) }
        if (eligible.isEmpty()) return

        val sigId = signal.accountId?.trim().orEmpty()
        val sigUser = signal.username.trim()
        val sigHost = signal.serverDomain.trim()

        val matched = eligible.firstOrNull { sigId.isNotEmpty() && it.id == sigId }
            ?: eligible.firstOrNull { acc ->
                sigUser.isNotEmpty() && sigHost.isNotEmpty() &&
                    (acc.username.equals(sigUser, ignoreCase = true) ||
                        acc.authUsername.equals(sigUser, ignoreCase = true)) &&
                    (acc.serverDomain.trim().equals(sigHost, ignoreCase = true) ||
                        acc.outboundProxy.trim().contains(sigHost, ignoreCase = true))
            }
            ?: eligible.firstOrNull { acc ->
                sigUser.isNotEmpty() &&
                    (acc.username.equals(sigUser, ignoreCase = true) ||
                        acc.authUsername.equals(sigUser, ignoreCase = true))
            }
            ?: eligible.firstOrNull { acc ->
                sigHost.isNotEmpty() &&
                    (acc.serverDomain.trim().equals(sigHost, ignoreCase = true) ||
                        acc.outboundProxy.trim().contains(sigHost, ignoreCase = true))
            }
            ?: eligible.singleOrNull()
            ?: return

        mizuBalanceStore.saveCachedBalance(matched.id, signal.parsed, signal.observedAtMillis)
        _mizuBalanceStates.update { map ->
            val prev = map[matched.id]
            map + (
                matched.id to MizuBalanceUiState(
                    accountId = matched.id,
                    accountLabel = matched.displayName.ifBlank { matched.username },
                    username = matched.username,
                    apiUrl = prev?.apiUrl ?: mizuBalanceStore.getApiUrl(matched.id),
                    balanceText = signal.parsed.displayText,
                    amount = signal.parsed.amount,
                    currency = signal.parsed.currency,
                    source = signal.parsed.source,
                    lastSyncedAtMillis = signal.observedAtMillis,
                    isLoading = false,
                    errorMessage = null
                )
            )
        }
    }

    private fun maybeRefreshMizuBalanceForAccount(account: SipAccountConfig, force: Boolean) {
        if (!_universalSipBalanceEnabled.value) return
        if (!MizuBalanceEngine.isEligibleAccount(account)) return
        val templateUrl = mizuBalanceStore.getApiUrl(account.id)
        if (templateUrl.isBlank()) return

        val now = System.currentTimeMillis()
        val current = _mizuBalanceStates.value[account.id]
        if (!force && current != null && current.lastSyncedAtMillis > 0L) {
            val elapsed = now - current.lastSyncedAtMillis
            if (elapsed in 0L until MizuBalanceEngine.AUTO_REFRESH_COOLDOWN_MS) {
                return
            }
        }
        if (!inFlightMizuBalanceIds.add(account.id)) return

        _mizuBalanceStates.update { map ->
            val cur = map[account.id] ?: MizuBalanceUiState(
                accountId = account.id,
                accountLabel = account.displayName.ifBlank { account.username },
                username = account.username,
                apiUrl = templateUrl
            )
            map + (account.id to cur.copy(isLoading = true, errorMessage = null))
        }

        viewModelScope.launch {
            try {
                when (val result = MizuBalanceEngine.fetchBalanceFromUrl(templateUrl, account)) {
                    is MizuBalanceFetchResult.Success -> {
                        val syncedAt = System.currentTimeMillis()
                        mizuBalanceStore.saveCachedBalance(account.id, result.parsed, syncedAt)
                        _mizuBalanceStates.update { map ->
                            val cur = map[account.id] ?: MizuBalanceUiState(
                                accountId = account.id,
                                accountLabel = account.displayName.ifBlank { account.username },
                                username = account.username,
                                apiUrl = templateUrl
                            )
                            map + (
                                account.id to cur.copy(
                                    apiUrl = templateUrl,
                                    balanceText = result.parsed.displayText,
                                    amount = result.parsed.amount,
                                    currency = result.parsed.currency,
                                    source = result.parsed.source,
                                    lastSyncedAtMillis = syncedAt,
                                    isLoading = false,
                                    errorMessage = null
                                )
                            )
                        }
                    }
                    is MizuBalanceFetchResult.Failure -> {
                        _mizuBalanceStates.update { map ->
                            val cur = map[account.id] ?: return@update map
                            map + (
                                account.id to cur.copy(
                                    isLoading = false,
                                    errorMessage = result.reason
                                )
                            )
                        }
                    }
                }
            } finally {
                inFlightMizuBalanceIds.remove(account.id)
            }
        }
    }

    // ============================================================================================
    // Bangladeshi SIM Card Balance Checker (Default Dialer + SIP Mode Only)
    // ============================================================================================

    fun maybePromptSimBalanceOptInOnDefaultModeReady() {
        val state = _uiState.value
        if (state.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) return
        if (!state.isLoggedIn) return
        if (state.showOverlayPermissionDialog || state.pendingSetupOverlayCheck || pendingFirstOpenOverlayPrompt) return
        if (_simBalanceSetupStep.value != SimBalanceSetupStep.NONE) return
        if (sessionStore.getSimBalanceConsent() != SimBalanceConsent.UNASKED) return
        _simBalanceSetupStep.value = SimBalanceSetupStep.OPT_IN
    }

    fun declineSimBalanceOptIn() {
        sessionStore.setSimBalanceConsent(SimBalanceConsent.DECLINED)
        _simBalanceEnabled.value = false
        _simBalanceSetupStep.value = SimBalanceSetupStep.NONE
        cancelAllSimBalanceWork()
        syncSimBalanceStatesWithActiveSims(_activeSims.value)
    }

    fun openSimBalanceCarrierPicker() {
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) return
        refreshTelecomEnvironment()
        val sims = _activeSims.value
        val saved = sessionStore.getSimOperatorSelections()
        val initialDrafts = LinkedHashMap<String, BdSimOperator>()
        sims.forEach { sim ->
            val key = SimBalancePolicy.storageKey(sim)
            val resolved = saved[key] ?: BdSimOperator.detect(sim.carrierName, sim.displayName)
            initialDrafts[key] = resolved
        }
        _simOperatorDrafts.value = initialDrafts
        _simBalanceSetupStep.value = SimBalanceSetupStep.CARRIER_PICKER
    }

    fun updateDraftSimOperator(storageKey: String, operator: BdSimOperator) {
        _simOperatorDrafts.update { current ->
            current + (storageKey to operator)
        }
    }

    fun dismissSimBalanceSetupDialog() {
        if (_simBalanceSetupStep.value == SimBalanceSetupStep.OPT_IN &&
            sessionStore.getSimBalanceConsent() == SimBalanceConsent.UNASKED
        ) {
            sessionStore.setSimBalanceConsent(SimBalanceConsent.DECLINED)
            _simBalanceEnabled.value = false
        }
        _simBalanceSetupStep.value = SimBalanceSetupStep.NONE
    }

    fun confirmSimOperatorSelections() {
        val sims = _activeSims.value
        val existingSaved = sessionStore.getSimOperatorSelections().toMutableMap()
        val drafts = _simOperatorDrafts.value
        sims.forEach { sim ->
            val key = SimBalancePolicy.storageKey(sim)
            val chosen = drafts[key] ?: existingSaved[key] ?: BdSimOperator.detect(sim.carrierName, sim.displayName)
            existingSaved[key] = chosen
        }
        sessionStore.saveSimOperatorSelections(existingSaved)
        sessionStore.setSimBalanceConsent(SimBalanceConsent.ENABLED)
        _simBalanceEnabled.value = true
        syncSimBalanceStatesWithActiveSims(sims)
        _simBalanceSetupStep.value = SimBalanceSetupStep.NONE
        refreshAllSupportedSimBalances()
    }

    fun setSimBalanceEnabled(enabled: Boolean) {
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) return
        if (!enabled) {
            sessionStore.setSimBalanceConsent(SimBalanceConsent.DECLINED)
            _simBalanceEnabled.value = false
            _simBalanceSetupStep.value = SimBalanceSetupStep.NONE
            _simBalanceDetailKey.value = null
            cancelAllSimBalanceWork()
            syncSimBalanceStatesWithActiveSims(_activeSims.value)
            viewModelScope.launch { _messages.emit("SIM card balance turned off") }
            return
        }

        val sims = _activeSims.value
        val savedOps = sessionStore.getSimOperatorSelections()
        val hasSavedForCurrentSims = sims.isNotEmpty() && sims.all { sim ->
            savedOps.containsKey(SimBalancePolicy.storageKey(sim))
        }
        if (!hasSavedForCurrentSims) {
            openSimBalanceCarrierPicker()
            return
        }

        sessionStore.setSimBalanceConsent(SimBalanceConsent.ENABLED)
        _simBalanceEnabled.value = true
        syncSimBalanceStatesWithActiveSims(sims)
        viewModelScope.launch { _messages.emit("SIM card balance turned on") }
    }

    fun updateSingleSimOperator(storageKey: String, operator: BdSimOperator) {
        val currentMap = sessionStore.getSimOperatorSelections().toMutableMap()
        currentMap[storageKey] = operator
        sessionStore.saveSimOperatorSelections(currentMap)
        syncSimBalanceStatesWithActiveSims(_activeSims.value)
        if (_simBalanceEnabled.value && operator.isSupportedForCheck && !operator.isUnderDevelopment) {
            refreshSimBalance(storageKey, isManual = true)
        }
    }

    fun openSimBalanceDetail(storageKey: String) {
        _simBalanceDetailKey.value = storageKey
    }

    fun dismissSimBalanceDetail() {
        _simBalanceDetailKey.value = null
    }

    fun hasUssdPermissionsForSimBalance(): Boolean = simUssdClient.hasRequiredUssdPermissions()

    fun refreshAllSupportedSimBalances() {
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) return
        if (!_simBalanceEnabled.value) return
        if (hasActiveCall()) return
        val targets = _simBalanceStates.value.filter {
            it.operator.isSupportedForCheck && !it.operator.isUnderDevelopment && it.subscriptionId > 0
        }
        if (targets.isEmpty()) return
        simUssdBatchJob?.cancel()
        simUssdBatchJob = viewModelScope.launch {
            for (target in targets) {
                if (!_simBalanceEnabled.value || hasActiveCall()) break
                executeSimUssdCheck(target.storageKey, isAutoPostCall = false)
            }
        }
    }

    fun refreshSimBalance(storageKey: String, isManual: Boolean = true) {
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) return
        if (!_simBalanceEnabled.value) return
        val item = _simBalanceStates.value.firstOrNull { it.storageKey == storageKey } ?: return
        if (item.operator.isUnderDevelopment || !item.operator.isSupportedForCheck) return
        if (hasActiveCall()) {
            if (isManual) {
                viewModelScope.launch { _messages.emit("Finish active call before checking SIM balance") }
            }
            return
        }
        if (item.subscriptionId <= 0) {
            _simBalanceStates.update { list ->
                list.map {
                    if (it.storageKey == storageKey) {
                        it.copy(
                            status = SimBalanceStatus.ERROR,
                            errorMessage = "SIM subscription unavailable"
                        )
                    } else it
                }
            }
            return
        }
        val now = System.currentTimeMillis()
        if (isManual &&
            item.status == SimBalanceStatus.CHECKING &&
            item.lastUpdatedMillis > 0L &&
            (now - item.lastUpdatedMillis) < SimBalancePolicy.MANUAL_DEBOUNCE_MS
        ) {
            return
        }
        viewModelScope.launch {
            executeSimUssdCheck(storageKey, isAutoPostCall = !isManual)
        }
    }

    private suspend fun executeSimUssdCheck(storageKey: String, isAutoPostCall: Boolean) {
        val current = _simBalanceStates.value.firstOrNull { it.storageKey == storageKey } ?: return
        if (!current.operator.isSupportedForCheck || current.operator.isUnderDevelopment) return
        if (current.subscriptionId <= 0) return

        _simBalanceStates.update { list ->
            list.map {
                if (it.storageKey == storageKey) {
                    it.copy(status = SimBalanceStatus.CHECKING, errorMessage = null)
                } else it
            }
        }

        val outcome = withContext(Dispatchers.IO) {
            simUssdClient.sendUssd(current.operator.balanceUssd, current.subscriptionId)
        }

        when (outcome) {
            is SimUssdOutcome.Success -> {
                val now = System.currentTimeMillis()
                val parsed = SimBalanceParser.parse(outcome.responseText, parsePacks = false)
                val existingSnapshot = sessionStore.getCachedSimBalance(storageKey)
                val existingParsed = existingSnapshot?.let {
                    ParsedSimBalanceInfo(
                        balance = it.balance,
                        expiry = it.expiry,
                        minutes = it.minutes,
                        dataPack = it.dataPack,
                        rawText = it.rawText
                    )
                }
                val merged = SimBalanceParser.merge(existingParsed, parsed, isSmsUpdate = false)
                val snapshot = CachedSimBalanceSnapshot(
                    operator = current.operator,
                    balance = merged.balance,
                    expiry = merged.expiry,
                    minutes = merged.minutes,
                    dataPack = merged.dataPack,
                    rawText = outcome.responseText,
                    updatedAtMillis = now,
                    lastAutoRefreshMillis = if (isAutoPostCall) now else (existingSnapshot?.lastAutoRefreshMillis ?: 0L)
                )
                sessionStore.setCachedSimBalance(storageKey, snapshot)
                val smsNoticeOnly = parsed.balance == null && outcome.responseText.contains("sms", ignoreCase = true)
                _simBalanceStates.update { list ->
                    list.map {
                        if (it.storageKey == storageKey) {
                            it.copy(
                                balanceAmount = merged.balance,
                                expiryDate = merged.expiry,
                                minutes = merged.minutes,
                                dataPack = merged.dataPack,
                                rawResponse = outcome.responseText,
                                status = if (merged.balance != null) SimBalanceStatus.READY else SimBalanceStatus.ERROR,
                                errorMessage = when {
                                    merged.balance != null -> null
                                    smsNoticeOnly -> "Carrier replied by SMS; check Messages app"
                                    else -> "Could not parse balance from carrier reply"
                                },
                                lastUpdatedMillis = now,
                                lastAutoRefreshMillis = snapshot.lastAutoRefreshMillis
                            )
                        } else it
                    }
                }
            }

            is SimUssdOutcome.Failure -> {
                _simBalanceStates.update { list ->
                    list.map {
                        if (it.storageKey == storageKey) {
                            it.copy(
                                status = if (outcome.missingPermissions) {
                                    SimBalanceStatus.PERMISSION_REQUIRED
                                } else {
                                    SimBalanceStatus.ERROR
                                },
                                errorMessage = outcome.reason
                            )
                        } else it
                    }
                }
            }
        }
    }

    private fun schedulePostSimCallBalanceRefresh(accountSlot: Int) {
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) return
        if (!_simBalanceEnabled.value) return
        simPostCallBalanceJob?.cancel()
        simPostCallBalanceJob = viewModelScope.launch {
            delay(SimBalancePolicy.POST_CALL_DELAY_MS)
            if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) return@launch
            if (!_simBalanceEnabled.value || hasActiveCall()) return@launch
            val states = _simBalanceStates.value
            val target = states.firstOrNull { it.slotIndex == accountSlot }
                ?: states.singleOrNull()
                ?: return@launch
            val now = System.currentTimeMillis()
            if (SimBalancePolicy.canAutoRefreshPostCall(
                    enabled = _simBalanceEnabled.value,
                    operator = target.operator,
                    lastAutoRefreshMillis = target.lastAutoRefreshMillis,
                    nowMillis = now,
                    hasActiveCall = hasActiveCall()
                )
            ) {
                executeSimUssdCheck(target.storageKey, isAutoPostCall = true)
            }
        }
    }

    private fun syncSimBalanceStatesWithActiveSims(sims: List<TelecomSimInfo>) {
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP ||
            !_simBalanceEnabled.value ||
            sims.isEmpty()
        ) {
            _simBalanceStates.value = emptyList()
            return
        }
        val savedOperators = sessionStore.getSimOperatorSelections()
        val prevByKey = _simBalanceStates.value.associateBy { it.storageKey }
        val next = sims.map { sim ->
            val key = SimBalancePolicy.storageKey(sim)
            val operator = savedOperators[key] ?: BdSimOperator.detect(sim.carrierName, sim.displayName)
            val cached = if (operator.isUnderDevelopment) null else sessionStore.getCachedSimBalance(key)?.takeIf { it.operator == operator }
            val prev = if (operator.isUnderDevelopment) null else prevByKey[key]?.takeIf { it.operator == operator }
            val initialStatus = when {
                operator.isUnderDevelopment -> SimBalanceStatus.UNDER_DEVELOPMENT
                !operator.isSupportedForCheck -> SimBalanceStatus.IDLE
                prev?.status == SimBalanceStatus.CHECKING -> prev.status
                cached?.balance != null || prev?.balanceAmount != null -> SimBalanceStatus.READY
                else -> prev?.status ?: SimBalanceStatus.IDLE
            }
            SimBalanceUiState(
                storageKey = key,
                subscriptionId = sim.subscriptionId,
                slotIndex = sim.slotIndex,
                carrierLabel = sim.carrierName.ifBlank { sim.displayName }.ifBlank { "SIM ${sim.slotIndex}" },
                operator = operator,
                balanceAmount = prev?.balanceAmount ?: cached?.balance,
                expiryDate = prev?.expiryDate ?: cached?.expiry,
                minutes = prev?.minutes ?: cached?.minutes,
                dataPack = prev?.dataPack ?: cached?.dataPack,
                rawResponse = prev?.rawResponse?.ifBlank { cached?.rawText.orEmpty() } ?: cached?.rawText.orEmpty(),
                status = initialStatus,
                errorMessage = if (operator.isUnderDevelopment) null else prev?.errorMessage,
                lastUpdatedMillis = maxOf(prev?.lastUpdatedMillis ?: 0L, cached?.updatedAtMillis ?: 0L),
                lastAutoRefreshMillis = maxOf(prev?.lastAutoRefreshMillis ?: 0L, cached?.lastAutoRefreshMillis ?: 0L)
            )
        }
        _simBalanceStates.value = next
    }

    private fun cancelAllSimBalanceWork() {
        simPostCallBalanceJob?.cancel()
        simUssdBatchJob?.cancel()
    }

    fun notifyMessage(text: String) {
        viewModelScope.launch { _messages.emit(text) }
    }

    companion object {
        fun isViewingRecentCallsScreen(state: DialerUiState): Boolean =
            state.activeTab == DialerTab.PHONE &&
                !state.showSettingsScreen &&
                !state.showThemeSettingsScreen &&
                !state.showFloatingOverlayScreen &&
                !state.showFloatingOverlayStyleScreen &&
                !state.showCallingAccountsScreen &&
                !state.showAudioCodecsScreen &&
                !state.showUsageStatisticsScreen &&
                !state.showCallLogImporterScreen &&
                !state.showCallRecordingScreen &&
                !state.showBalanceSettingsScreen &&
                !state.showScheduledCallsScreen &&
                !state.showAppInfoScreen &&
                state.callDetailNumber == null &&
                state.contactDetailId == null
    }
}
