package com.clros.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.clros.BuildConfig
import com.clros.R
import com.clros.callerid.CALLER_ID_FEATURE_ENABLED
import com.clros.callerid.CallerIdEntry
import com.clros.callerid.CallerIdLookupState
import com.clros.callerid.CallerIdOtpSendResult
import com.clros.callerid.CallerIdOtpStage
import com.clros.callerid.CallerIdOtpVerifyResult
import com.clros.callerid.CallerIdRepository
import com.clros.callerid.CallerIdSessionState
import com.clros.callerid.CallerIdUtils
import com.clros.callerid.SpamHandlingMode
import com.clros.data.BangladeshNumberUtils
import com.clros.data.CallRecordingPlayer
import com.clros.data.CallUsageFilter
import com.clros.data.CallUsageStatsCalculator
import com.clros.data.ClipboardPhoneParser
import com.clros.data.WeeklyCallUsageSummary
import com.clros.data.ContactItem
import com.clros.data.ContactPhoneType
import com.clros.data.DialerRepository
import com.clros.data.DualSimCallButtonStyle
import com.clros.data.NavigationBarStyle
import com.clros.data.RecentCallsInfoStyle
import com.clros.data.RecordingPlaybackState
import com.clros.data.SecureSessionStore
import com.clros.data.SipNotificationDisplayMode
import com.clros.data.T9ContactIndex
import com.clros.data.T9ContactMatch
import com.clros.data.T9SearchEngine
import com.clros.data.backup.BackupCategories
import com.clros.data.backup.BackupFileEntry
import com.clros.data.backup.BackupFileNameFormatter
import com.clros.data.backup.BackupListResult
import com.clros.data.backup.BackupOpenResult
import com.clros.data.backup.BackupPayload
import com.clros.data.backup.BackupRestoreCandidate
import com.clros.data.backup.BackupRestoreMode
import com.clros.data.backup.BackupRestoreRepository
import com.clros.data.backup.BackupRestoreSummary
import com.clros.data.backup.BackupStorageGateway
import com.clros.data.backup.BackupUiState
import com.clros.data.backup.BackupWriteResult
import com.clros.data.local.CallDirection
import com.clros.data.local.CallLogEntity
import com.clros.data.local.CallNoteEntity
import com.clros.data.local.CallRecordingEntity
import com.clros.data.local.ScheduledCallEntity
import com.clros.diagnostics.DiagnosticErrorLogger
import com.clros.security.ScreenPrivacyController
import com.clros.simbalance.AirtelArmOutcome
import com.clros.simbalance.AirtelUssdResult
import com.clros.simbalance.AirtelUssdSessionCoordinator
import com.clros.simbalance.BdSimOperator
import com.clros.simbalance.CachedSimBalanceSnapshot
import com.clros.simbalance.ParsedSimBalanceInfo
import com.clros.simbalance.PendingSimChangePrompt
import com.clros.simbalance.SimBalanceCheckMethod
import com.clros.simbalance.SimBalanceConsent
import com.clros.simbalance.SimBalanceMode
import com.clros.simbalance.SimBalancePackItem
import com.clros.simbalance.SimBalanceParser
import com.clros.simbalance.SimBalancePolicy
import com.clros.simbalance.SimBalanceSetupStep
import com.clros.simbalance.SimBalanceStatus
import com.clros.simbalance.SimBalanceUiState
import com.clros.simbalance.SimBalanceUssdClient
import com.clros.simbalance.SimChangeDetector
import com.clros.simbalance.SimOperatorAuthStep
import com.clros.simbalance.SimOperatorAuthUiState
import com.clros.simbalance.SimSwapReconciler
import com.clros.simbalance.SimUssdOutcome
import com.clros.simbalance.cirkle.CirkleApiClient
import com.clros.simbalance.cirkle.CirkleApiResult
import com.clros.simbalance.cirkle.CirkleBalanceParser
import com.clros.simbalance.cirkle.CirkleBalanceSummary
import com.clros.simbalance.cirkle.CirkleLineAccount
import com.clros.simbalance.cirkle.DEFAULT_CIRKLE_BASE_URL
import com.clros.simbalance.gp.GpApiClient
import com.clros.simbalance.gp.GpApiResult
import com.clros.simbalance.gp.GpBalanceSummary
import com.clros.simbalance.gp.GpDashboardParser
import com.clros.simbalance.gp.GpLineAccount
import com.clros.simbalance.mybl.MyBlApiClient
import com.clros.simbalance.mybl.MyBlApiResult
import com.clros.simbalance.mybl.MyBlBalanceParser
import com.clros.simbalance.mybl.MyBlBalanceSummary
import com.clros.simbalance.mybl.MyBlSession
import com.clros.simbalance.robi.DEFAULT_ROBI_BASE_URL
import com.clros.simbalance.robi.RobiApiClient
import com.clros.simbalance.robi.RobiApiResult
import com.clros.simbalance.robi.RobiBalanceParser
import com.clros.simbalance.robi.RobiBalanceSummary
import com.clros.simbalance.robi.RobiLineAccount
import com.clros.simbalance.teletalk.TeletalkApiClient
import com.clros.simbalance.teletalk.TeletalkApiResult
import com.clros.simbalance.teletalk.TeletalkBalanceSummary
import com.clros.simbalance.teletalk.TeletalkHtmlParser
import com.clros.simbalance.teletalk.TeletalkLineAccount
import com.clros.sip.AppCallingMode
import com.clros.sip.BalanceRefreshRateLimiter
import com.clros.sip.CallOverlayController
import com.clros.sip.CallOverlayPresentationPolicy
import com.clros.sip.CallUiState
import com.clros.sip.FloatingOverlayStyle
import com.clros.sip.FloatingOverlayThemeMode
import com.clros.sip.MAX_SIP_ACCOUNTS
import com.clros.sip.MizuBalanceEngine
import com.clros.sip.MizuBalanceFetchResult
import com.clros.sip.MizuBalanceSource
import com.clros.sip.MizuBalanceStore
import com.clros.sip.MizuBalanceUiState
import com.clros.sip.MizuSipBalanceSignal
import com.clros.sip.OverlayPermissionChecker
import com.clros.sip.OverlayPreferenceReconciler
import com.clros.sip.PrefsBalanceRefreshTimestampStore
import com.clros.sip.SIP_DEFAULT_DOMAIN
import com.clros.sip.SipAccountBillingUiState
import com.clros.sip.SipAccountConfig
import com.clros.sip.SipAccountRuntimeState
import com.clros.sip.SipAccountStatus
import com.clros.sip.SipAudioCodecItem
import com.clros.sip.SipBalanceConsent
import com.clros.sip.SipBillingClient
import com.clros.sip.SipBillingFetchResult
import com.clros.sip.SipBillingProvider
import com.clros.sip.SipConnectionState
import com.clros.sip.SipForegroundService
import com.clros.sip.SipManager
import com.clros.telecom.CallEventVibrationStyle
import com.clros.telecom.IncomingVibrationStyle
import com.clros.sip.SipServerSuggestion
import com.clros.sip.SipTransportProtocol
import com.clros.sip.isValidOutboundProxy
import com.clros.sip.isValidSipServer
import com.clros.sip.isValidSipUsername
import com.clros.sip.parseSipPort
import com.clros.sip.resolveAccountDisplayName
import com.clros.telecom.MissedCallNotifier
import com.clros.telecom.OemRecordingHelper
import com.clros.telecom.ScheduledCallReminderManager
import com.clros.telecom.SimCallBridge
import com.clros.telecom.TelecomHelper
import com.clros.telecom.TelecomSimInfo
import com.clros.ui.components.DialerHeightConfig
import com.clros.ui.theme.AppColorSource
import com.clros.ui.theme.AppCustomColorShade
import com.clros.ui.theme.AppThemeMode
import com.clros.ui.theme.ThemePreferenceController
import com.clros.util.DeviceCapabilities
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

data class T9SearchSnapshot(
    val query: String = "",
    val contactMatches: List<T9ContactMatch> = emptyList(),
    val matchingLogs: List<CallLogEntity> = emptyList()
)

enum class DialerTab {
    PHONE,
    CONTACTS,
    BALANCE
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
    val showThemeCustomizationHub: Boolean = false,
    val showThemeSettingsScreen: Boolean = false,
    val showDialerCustomizeScreen: Boolean = false,
    val showNavigationSettingsScreen: Boolean = false,
    val showRecentCallsInfoScreen: Boolean = false,
    val showCallPulseSettingsScreen: Boolean = false,
    val showSoundNotificationScreen: Boolean = false,
    val incomingCallVibrationEnabled: Boolean = true,
    val incomingCallVibrationStyle: IncomingVibrationStyle = IncomingVibrationStyle.BASIC,
    val callEventVibrationEnabled: Boolean = true,
    val callEventVibrationStyle: CallEventVibrationStyle = CallEventVibrationStyle.GENTLE,
    val showFloatingOverlayScreen: Boolean = false,
    val showFloatingOverlayStyleScreen: Boolean = false,
    val showCallingAccountsScreen: Boolean = false,
    val showAudioCodecsScreen: Boolean = false,
    val showMissedCallsSettingsScreen: Boolean = false,
    val offlineMissedCheckEnabled: Boolean = com.clros.sip.SipBillingClient.DEFAULT_OFFLINE_MISSED_CHECK_ENABLED,
    val offlineMissedCheckMinutes: Int = com.clros.sip.SipBillingClient.DEFAULT_OFFLINE_MISSED_CHECK_MINUTES,
    val offlineMissedAccountStatuses: List<com.clros.sip.OfflineMissedAccountStatusRow> = emptyList(),
    val showUsageStatisticsScreen: Boolean = false,
    val usageStatsFilter: CallUsageFilter = CallUsageFilter.ALL,
    val showCallLogImporterScreen: Boolean = false,
    val showCallRecordingScreen: Boolean = false,
    val showBalanceOverviewScreen: Boolean = false,
    val showBalanceSettingsScreen: Boolean = false,
    val showCallerIdSpamScreen: Boolean = false,
    val supportsCallScreeningRole: Boolean = false,
    val isDefaultCallScreeningApp: Boolean = false,
    val showScheduledCallsScreen: Boolean = false,
    val showAppInfoScreen: Boolean = false,
    val showBackupRestoreScreen: Boolean = false,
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
    val navigationBarStyle: NavigationBarStyle = NavigationBarStyle.STANDARD,
    val recentCallsInfoStyle: RecentCallsInfoStyle = RecentCallsInfoStyle.DEFAULT,
    val callPulseMotionStyle: com.clros.ui.theme.CallPulseMotionStyle = com.clros.ui.theme.CallPulseMotionStyle.ADAPTIVE,
    val spamNumbers: Set<String> = emptySet(),
    val displayNameHistory: List<String> = emptyList(),
    val serverSuggestionHistory: List<SipServerSuggestion> = emptyList(),
    val pendingAccountPickerTarget: AccountPickerTarget? = null,
    val activeFeatureSuggestion: FeatureSuggestion? = null,
    val screenPrivacyLockEnabled: Boolean = false,
    val sipNotificationDisplayMode: SipNotificationDisplayMode = SipNotificationDisplayMode.PROVIDER_NAME,
    val showSimBalanceOnNotification: Boolean = true,
    val includeSimPacksOnNotification: Boolean = false,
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
    private val _simModeDrafts = MutableStateFlow<Map<String, SimBalanceMode>>(emptyMap())
    val simModeDrafts: StateFlow<Map<String, SimBalanceMode>> = _simModeDrafts.asStateFlow()
    private val _simBalanceDetailKey = MutableStateFlow<String?>(null)
    val simBalanceDetailKey: StateFlow<String?> = _simBalanceDetailKey.asStateFlow()
    private val _simOperatorAuthState = MutableStateFlow<SimOperatorAuthUiState?>(null)
    val simOperatorAuthState: StateFlow<SimOperatorAuthUiState?> = _simOperatorAuthState.asStateFlow()
    private val _airtelAccessibilityConsentKey = MutableStateFlow<String?>(null)
    val airtelAccessibilityConsentKey: StateFlow<String?> = _airtelAccessibilityConsentKey.asStateFlow()
    private val _isAirtelAccessibilityEnabled = MutableStateFlow(
        AirtelUssdSessionCoordinator.isAccessibilityServiceEnabled(application)
    )
    val isAirtelAccessibilityEnabled: StateFlow<Boolean> = _isAirtelAccessibilityEnabled.asStateFlow()
    private val pendingSimOperatorAuthQueue = ArrayDeque<Pair<String, BdSimOperator>>()
    private var simPostCallBalanceJob: Job? = null
    private var simUssdBatchJob: Job? = null
    private var airtelUssdJob: Job? = null
    private var simSubscriptionChangedListener: SubscriptionManager.OnSubscriptionsChangedListener? = null
    private var simSubscriptionRefreshJob: Job? = null

    private val _pendingSimChangePrompt = MutableStateFlow<PendingSimChangePrompt?>(null)
    val pendingSimChangePrompt: StateFlow<PendingSimChangePrompt?> = _pendingSimChangePrompt.asStateFlow()
    private val _simPickerHighlightedKeys = MutableStateFlow<Set<String>>(emptySet())
    val simPickerHighlightedKeys: StateFlow<Set<String>> = _simPickerHighlightedKeys.asStateFlow()
    private val _simPickerDetectedHeadline = MutableStateFlow<String?>(null)
    val simPickerDetectedHeadline: StateFlow<String?> = _simPickerDetectedHeadline.asStateFlow()

    // Encrypted Local/SAF Backup & Restore state
    private val backupRepository = BackupRestoreRepository(application)
    private val _backupUiState = MutableStateFlow(
        BackupUiState(
            baseNameInput = backupRepository.getDefaultBaseName(),
            locationConfig = backupRepository.getLocationConfig()
        )
    )
    val backupUiState: StateFlow<BackupUiState> = _backupUiState.asStateFlow()
    private val _requestLegacyBackupStoragePermission = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val requestLegacyBackupStoragePermission: SharedFlow<String> =
        _requestLegacyBackupStoragePermission.asSharedFlow()

    // Unified per-card manual balance refresh rate limiter (60s cooldown + 6/hour burst cap)
    private val balanceRefreshRateLimiter = BalanceRefreshRateLimiter(
        store = PrefsBalanceRefreshTimestampStore(application)
    )
    val balanceRefreshCooldowns: StateFlow<Map<String, Long>> =
        balanceRefreshRateLimiter.cooldownUntilByKey

    // Truecaller-style Caller ID & Spam protection state
    private val callerIdRepository = CallerIdRepository.getInstance(application)
    val callerIdSessionState: StateFlow<CallerIdSessionState> = callerIdRepository.sessionState
    val callerIdEntries: StateFlow<List<CallerIdEntry>> = callerIdRepository.entries
    val callerIdCacheIndex: StateFlow<Map<String, CallerIdEntry>> = callerIdRepository.cacheIndex
    private val _callerIdOtpStage = MutableStateFlow<CallerIdOtpStage>(CallerIdOtpStage.Idle)
    val callerIdOtpStage: StateFlow<CallerIdOtpStage> = _callerIdOtpStage.asStateFlow()
    private val _callerIdLookupState = MutableStateFlow<CallerIdLookupState>(CallerIdLookupState.Idle)
    val callerIdLookupState: StateFlow<CallerIdLookupState> = _callerIdLookupState.asStateFlow()
    private val _isCallDetailCallerIdLoading = MutableStateFlow(false)
    val isCallDetailCallerIdLoading: StateFlow<Boolean> = _isCallDetailCallerIdLoading.asStateFlow()
    private var recentsPrefetchJob: Job? = null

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
        OverlayPermissionChecker.hasVerifiedOverlayPermission(application, forceLiveProbe = false)
    private val initialOverlayUserOptIn = sessionStore.isFloatingOverlayEnabled().also { optIn ->
        CallOverlayController.setRuntimeOptIn(initialOverlayGranted && optIn)
    }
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
            isFloatingOverlayEnabled = initialOverlayUserOptIn,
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
            navigationBarStyle = sessionStore.getNavigationBarStyle(),
            recentCallsInfoStyle = sessionStore.getRecentCallsInfoStyle(),
            callPulseMotionStyle = sessionStore.getCallPulseMotionStyle(),
            offlineMissedCheckEnabled = sessionStore.isOfflineMissedCheckEnabled(),
            offlineMissedCheckMinutes = sessionStore.getOfflineMissedCheckMinutes(),
            incomingCallVibrationEnabled = sessionStore.isIncomingCallVibrationEnabled(),
            incomingCallVibrationStyle = sessionStore.getIncomingCallVibrationStyle(),
            callEventVibrationEnabled = sessionStore.isCallEventVibrationEnabled(),
            callEventVibrationStyle = sessionStore.getCallEventVibrationStyle(),
            spamNumbers = sessionStore.getSpamNumbers() + sessionStore.getBlockedNumbers(),
            displayNameHistory = sessionStore.getDisplayNameHistory(),
            serverSuggestionHistory = sessionStore.getServerSuggestionHistory(),
            screenPrivacyLockEnabled = sessionStore.isScreenPrivacyLockEnabled(),
            sipNotificationDisplayMode = sessionStore.getSipNotificationDisplayMode(),
            showSimBalanceOnNotification = sessionStore.isShowSimBalanceOnNotification(),
            includeSimPacksOnNotification = sessionStore.isIncludeSimPacksOnNotification(),
            supportsCallScreeningRole = DeviceCapabilities.supportsCallScreeningRole(application),
            isDefaultCallScreeningApp = DeviceCapabilities.isDefaultCallScreeningApp(application)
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

    val t9SearchSnapshot: StateFlow<T9SearchSnapshot> = combine(
        _uiState.map { it.dialedNumber }.distinctUntilChanged(),
        t9ContactIndex,
        indexedCallLogs,
        _uiState.map { it.callHistoryFilter }.distinctUntilChanged()
    ) { dialed, index, logs, filter ->
        if (dialed.isBlank()) {
            T9SearchSnapshot()
        } else {
            val contactMatches = T9SearchEngine.searchIndexed(dialed, index)
            val byFilter = when (filter) {
                CallHistoryFilter.ALL -> logs
                CallHistoryFilter.MISSED -> logs.filter { it.entity.callDirection == CallDirection.MISSED }
                CallHistoryFilter.INCOMING -> logs.filter { it.entity.callDirection == CallDirection.INCOMING }
                CallHistoryFilter.OUTGOING -> logs.filter { it.entity.callDirection == CallDirection.OUTGOING }
            }
            val queryDigits = DialerRepository.normalizeDigits(dialed)
            val canonicalQuery = BangladeshNumberUtils.canonicalKey(dialed)
            val matchingLogs = if (queryDigits.isEmpty()) {
                emptyList()
            } else {
                byFilter.mapNotNull { entry ->
                    val matched = entry.normalizedDigits.contains(queryDigits) ||
                        (canonicalQuery.isNotEmpty() && entry.canonicalKey.contains(canonicalQuery)) ||
                        (entry.entity.displayName?.contains(dialed, ignoreCase = true) == true)
                    if (matched) entry.entity else null
                }
            }
            T9SearchSnapshot(
                query = dialed,
                contactMatches = contactMatches,
                matchingLogs = matchingLogs
            )
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = T9SearchSnapshot()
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
        refreshPreviousBackups()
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
        airtelUssdJob?.cancel()
        simSubscriptionRefreshJob?.cancel()
        AirtelUssdSessionCoordinator.cancelAll()
        unregisterSimSubscriptionObserver()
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
            forceLiveProbe = false
        )
        val overlayUserOptIn = sessionStore.isFloatingOverlayEnabled()
        CallOverlayController.setRuntimeOptIn(hasOverlay && overlayUserOptIn)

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
                isFloatingOverlayEnabled = overlayUserOptIn,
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
            unregisterSimSubscriptionObserver()
            AirtelUssdSessionCoordinator.cancelAll()
            _airtelAccessibilityConsentKey.value = null
            _pendingSimChangePrompt.value = null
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
        ensureSimSubscriptionObserverRegistered()
        refreshAirtelAccessibilityStatus()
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

    fun refreshAirtelAccessibilityStatus() {
        _isAirtelAccessibilityEnabled.value =
            AirtelUssdSessionCoordinator.isAccessibilityServiceEnabled(appContext)
    }

    fun dismissAirtelAccessibilityConsent() {
        _airtelAccessibilityConsentKey.value = null
    }

    @SuppressLint("MissingPermission")
    private fun ensureSimSubscriptionObserverRegistered() {
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
            unregisterSimSubscriptionObserver()
            return
        }
        val hasPhoneState = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState || simSubscriptionChangedListener != null) return

        val subscriptionManager = appContext.getSystemService(SubscriptionManager::class.java) ?: return
        val listener = object : SubscriptionManager.OnSubscriptionsChangedListener() {
            override fun onSubscriptionsChanged() {
                scheduleDebouncedSimSubscriptionRefresh()
            }
        }
        val registered = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                subscriptionManager.addOnSubscriptionsChangedListener(appContext.mainExecutor, listener)
            } else {
                @Suppress("DEPRECATION")
                subscriptionManager.addOnSubscriptionsChangedListener(listener)
            }
            true
        }.getOrDefault(false)
        if (registered) {
            simSubscriptionChangedListener = listener
        }
    }

    private fun unregisterSimSubscriptionObserver() {
        simSubscriptionRefreshJob?.cancel()
        simSubscriptionRefreshJob = null
        val listener = simSubscriptionChangedListener ?: return
        simSubscriptionChangedListener = null
        val subscriptionManager = appContext.getSystemService(SubscriptionManager::class.java) ?: return
        runCatching {
            subscriptionManager.removeOnSubscriptionsChangedListener(listener)
        }
    }

    private fun scheduleDebouncedSimSubscriptionRefresh(delayMs: Long = 400L) {
        simSubscriptionRefreshJob?.cancel()
        simSubscriptionRefreshJob = viewModelScope.launch {
            delay(delayMs)
            refreshTelecomEnvironment()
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
        val overlayUserOptIn = sessionStore.isFloatingOverlayEnabled()
        CallOverlayController.setRuntimeOptIn(hasOverlay && overlayUserOptIn)
        val needsFirstSetupOverlayCheck = if (hasOverlay || overlayUserOptIn) {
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
                isFloatingOverlayEnabled = overlayUserOptIn,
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
        _simOperatorAuthState.value = null
        pendingSimOperatorAuthQueue.clear()
        sipManager.setSipFeatureEnabled(true, _configuredAccounts.value)

        val hasSipAccounts = _configuredAccounts.value.isNotEmpty()
        val hasOverlay = OverlayPermissionChecker.hasVerifiedOverlayPermission(
            appContext,
            forceLiveProbe = true
        )
        val overlayUserOptIn = sessionStore.isFloatingOverlayEnabled()
        CallOverlayController.setRuntimeOptIn(hasOverlay && overlayUserOptIn)
        val needsFirstSetupOverlayCheck = if (!hasSipAccounts) {
            // Defer floating overlay check until after the user saves a SIP account
            // and completes runtime permissions (mic, notifications, contacts).
            false
        } else if (hasOverlay || overlayUserOptIn) {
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
                isFloatingOverlayEnabled = overlayUserOptIn,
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
        val savedOptIn = sessionStore.isFloatingOverlayEnabled()
        _uiState.update {
            it.copy(
                pendingSetupOverlayCheck = false,
                hasOverlayPermission = false,
                isFloatingOverlayEnabled = savedOptIn,
                showOverlayPermissionDialog = !savedOptIn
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
                showMissedCallsSettingsScreen = false,
                showCallRecordingScreen = false,
                showBalanceOverviewScreen = false,
                showBalanceSettingsScreen = false,
                showCallerIdSpamScreen = false,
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
        val overlayUserOptIn = sessionStore.isFloatingOverlayEnabled()
        CallOverlayController.setRuntimeOptIn(hasOverlay && overlayUserOptIn)
        val needsFirstSetupOverlayCheck = if (hasOverlay || overlayUserOptIn) {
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
                isFloatingOverlayEnabled = overlayUserOptIn,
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
            // Preserve any existing opt-in without forcing true for brand-new ungranted setups
            // until Android confirms permission, and prompt user to grant Display over other apps.
            val existingOptIn = sessionStore.isFloatingOverlayEnabled()
            pendingOverlayOptIn = true
            CallOverlayController.setRuntimeOptIn(false)
            _uiState.update {
                it.copy(
                    hasOverlayPermission = false,
                    isFloatingOverlayEnabled = existingOptIn,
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
     * Never erases a saved Floating Call Overlay opt-in when OS permission is temporarily delayed,
     * restricted after an APK update, or unavailable on background checks — automatically resuming
     * runtime activation as soon as permission is verified again.
     */
    fun syncOverlayPermission(
        clearPendingIfDenied: Boolean = false,
        forceLiveProbe: Boolean = false
    ) {
        val hasPermission = OverlayPermissionChecker.hasVerifiedOverlayPermission(
            appContext,
            forceLiveProbe = forceLiveProbe
        )
        val storedOptIn = sessionStore.isFloatingOverlayEnabled()
        val decision = OverlayPreferenceReconciler.reconcile(
            storedUserOptIn = storedOptIn,
            hasVerifiedPermission = hasPermission,
            pendingOverlayOptIn = pendingOverlayOptIn,
            clearPendingIfDenied = clearPendingIfDenied
        )
        pendingOverlayOptIn = decision.nextPendingOptIn

        if (hasPermission) {
            if (decision.persistedUserOptIn) {
                sessionStore.markOverlayPromptShown()
                sessionStore.markFloatingOverlaySuggestionShown()
                if (!storedOptIn) {
                    sessionStore.setFloatingOverlayEnabled(true)
                }
            }
            CallOverlayController.setRuntimeOptIn(decision.runtimeActive)
            _uiState.update {
                it.copy(
                    hasOverlayPermission = true,
                    isFloatingOverlayEnabled = decision.persistedUserOptIn,
                    showOverlayPermissionDialog = false
                )
            }
            refreshFeatureSuggestion()
            if (decision.shouldNotifyEnabled) {
                viewModelScope.launch {
                    _messages.emit("Floating Call Overlay enabled")
                }
            }
        } else {
            CallOverlayController.setRuntimeOptIn(false)
            _uiState.update {
                it.copy(
                    hasOverlayPermission = false,
                    isFloatingOverlayEnabled = decision.persistedUserOptIn
                )
            }
            if (decision.shouldNotifyEnableLater) {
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
        val preservedOptIn = sessionStore.isFloatingOverlayEnabled()
        val hasOverlay = OverlayPermissionChecker.hasVerifiedOverlayPermission(appContext)
        CallOverlayController.setRuntimeOptIn(hasOverlay && preservedOptIn)
        _uiState.update {
            it.copy(
                hasOverlayPermission = hasOverlay,
                isFloatingOverlayEnabled = preservedOptIn,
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
            val savedOptIn = sessionStore.isFloatingOverlayEnabled()
            CallOverlayController.setRuntimeOptIn(hasOverlay && savedOptIn)
            _uiState.value = DialerUiState(
                callingMode = currentMode,
                isDefaultDialer = false,
                isLoggedIn = false,
                hasOverlayPermission = hasOverlay,
                isFloatingOverlayEnabled = savedOptIn,
                hasContactsPermission = _uiState.value.hasContactsPermission,
                autoRecordCalls = _uiState.value.autoRecordCalls,
                themeMode = _uiState.value.themeMode,
                colorSource = _uiState.value.colorSource,
                customColorShade = _uiState.value.customColorShade,
                dialpadHeightScale = _uiState.value.dialpadHeightScale,
                dualSimCallButtonStyle = _uiState.value.dualSimCallButtonStyle,
                navigationBarStyle = _uiState.value.navigationBarStyle,
                recentCallsInfoStyle = _uiState.value.recentCallsInfoStyle,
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
        refreshCallScreeningRoleState()
        callerIdRepository.refreshSessionState()
        refreshPreviousBackups()
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                showThemeCustomizationHub = false,
                showThemeSettingsScreen = false,
                showDialerCustomizeScreen = false,
                showNavigationSettingsScreen = false,
                showRecentCallsInfoScreen = false,
                showCallPulseSettingsScreen = false,
                showSoundNotificationScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showMissedCallsSettingsScreen = false,
                showCallRecordingScreen = false,
                showBalanceOverviewScreen = false,
                showBalanceSettingsScreen = false,
                showCallerIdSpamScreen = false,
                showScheduledCallsScreen = false,
                showAppInfoScreen = false,
                showBackupRestoreScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeSettingsScreen() {
        _uiState.update {
            it.copy(
                showSettingsScreen = false,
                showThemeCustomizationHub = false,
                showThemeSettingsScreen = false,
                showDialerCustomizeScreen = false,
                showNavigationSettingsScreen = false,
                showRecentCallsInfoScreen = false,
                showSoundNotificationScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showMissedCallsSettingsScreen = false,
                showUsageStatisticsScreen = false,
                showCallLogImporterScreen = false,
                showCallRecordingScreen = false,
                showBalanceOverviewScreen = false,
                showBalanceSettingsScreen = false,
                showCallerIdSpamScreen = false,
                showScheduledCallsScreen = false,
                showAppInfoScreen = false,
                showBackupRestoreScreen = false
            )
        }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openBackupRestoreScreen() {
        refreshPreviousBackups()
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                showBackupRestoreScreen = true,
                showThemeSettingsScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showMissedCallsSettingsScreen = false,
                showCallLogImporterScreen = false,
                showCallRecordingScreen = false,
                showBalanceOverviewScreen = false,
                showBalanceSettingsScreen = false,
                showCallerIdSpamScreen = false,
                showScheduledCallsScreen = false,
                showAppInfoScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeBackupRestoreScreen() {
        _uiState.update {
            it.copy(showBackupRestoreScreen = false)
        }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openBalanceOverviewScreen(openSettingsShell: Boolean = false) {
        _uiState.update {
            it.copy(
                showSettingsScreen = openSettingsShell || it.showSettingsScreen,
                showBalanceOverviewScreen = true,
                showBalanceSettingsScreen = false,
                showCallerIdSpamScreen = false,
                showThemeSettingsScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showMissedCallsSettingsScreen = false,
                showCallLogImporterScreen = false,
                showCallRecordingScreen = false,
                showScheduledCallsScreen = false,
                showAppInfoScreen = false,
                showBackupRestoreScreen = false,
                callDetailNumber = if (!openSettingsShell) null else it.callDetailNumber,
                contactDetailId = if (!openSettingsShell) null else it.contactDetailId,
                isDialpadOpen = false
            )
        }
        balanceRefreshRateLimiter.pruneExpired()
        syncBillingStatesWithAccounts(_configuredAccounts.value)
        syncSimBalanceStatesWithActiveSims(_activeSims.value)
    }

    fun closeBalanceOverviewScreen() {
        _uiState.update {
            it.copy(
                showBalanceOverviewScreen = false,
                showBalanceSettingsScreen = false
            )
        }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openBalanceSettingsScreen() {
        _uiState.update {
            it.copy(
                showBalanceSettingsScreen = true,
                showCallerIdSpamScreen = false,
                showThemeSettingsScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showMissedCallsSettingsScreen = false,
                showCallLogImporterScreen = false,
                showCallRecordingScreen = false,
                showScheduledCallsScreen = false,
                showAppInfoScreen = false,
                showBackupRestoreScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeBalanceSettingsScreen() {
        _uiState.update { it.copy(showBalanceSettingsScreen = false) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openCallerIdSpamScreen() {
        if (!CALLER_ID_FEATURE_ENABLED) return
        refreshCallScreeningRoleState()
        callerIdRepository.refreshSessionState()
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                showCallerIdSpamScreen = true,
                showBalanceOverviewScreen = false,
                showBalanceSettingsScreen = false,
                showThemeSettingsScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showMissedCallsSettingsScreen = false,
                showCallLogImporterScreen = false,
                showCallRecordingScreen = false,
                showScheduledCallsScreen = false,
                showAppInfoScreen = false,
                showBackupRestoreScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeCallerIdSpamScreen() {
        _uiState.update { it.copy(showCallerIdSpamScreen = false) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openScheduledCallsScreen(openSettingsShell: Boolean = true) {
        _uiState.update {
            it.copy(
                showSettingsScreen = openSettingsShell || it.showSettingsScreen,
                showScheduledCallsScreen = true,
                showBalanceOverviewScreen = false,
                showBalanceSettingsScreen = false,
                showCallerIdSpamScreen = false,
                showThemeSettingsScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showMissedCallsSettingsScreen = false,
                showCallLogImporterScreen = false,
                showCallRecordingScreen = false,
                showAppInfoScreen = false,
                showBackupRestoreScreen = false,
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
                showMissedCallsSettingsScreen = false,
                showCallLogImporterScreen = false,
                showCallRecordingScreen = false,
                showBalanceOverviewScreen = false,
                showBalanceSettingsScreen = false,
                showCallerIdSpamScreen = false,
                showScheduledCallsScreen = false,
                showBackupRestoreScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeAppInfoScreen() {
        _uiState.update { it.copy(showAppInfoScreen = false) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openThemeCustomizationHub() {
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                showThemeCustomizationHub = true,
                showThemeSettingsScreen = false,
                showDialerCustomizeScreen = false,
                showNavigationSettingsScreen = false,
                showRecentCallsInfoScreen = false,
                showCallPulseSettingsScreen = false,
                showSoundNotificationScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showMissedCallsSettingsScreen = false,
                showCallRecordingScreen = false,
                showBalanceOverviewScreen = false,
                showBalanceSettingsScreen = false,
                showCallerIdSpamScreen = false,
                showAppInfoScreen = false,
                showBackupRestoreScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeThemeCustomizationHub() {
        _uiState.update {
            it.copy(
                showThemeCustomizationHub = false,
                showThemeSettingsScreen = false,
                showDialerCustomizeScreen = false,
                showNavigationSettingsScreen = false,
                showRecentCallsInfoScreen = false,
                showCallPulseSettingsScreen = false
            )
        }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openThemeSettingsScreen() {
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                showThemeCustomizationHub = true,
                showThemeSettingsScreen = true,
                showDialerCustomizeScreen = false,
                showNavigationSettingsScreen = false,
                showRecentCallsInfoScreen = false,
                showCallPulseSettingsScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showMissedCallsSettingsScreen = false,
                showCallRecordingScreen = false,
                showBalanceOverviewScreen = false,
                showBalanceSettingsScreen = false,
                showCallerIdSpamScreen = false,
                showAppInfoScreen = false,
                showBackupRestoreScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeThemeSettingsScreen() {
        _uiState.update { it.copy(showThemeSettingsScreen = false) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openDialerCustomizeScreen() {
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                showThemeCustomizationHub = true,
                showDialerCustomizeScreen = true,
                showThemeSettingsScreen = false,
                showNavigationSettingsScreen = false,
                showRecentCallsInfoScreen = false,
                showCallPulseSettingsScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeDialerCustomizeScreen() {
        _uiState.update { it.copy(showDialerCustomizeScreen = false) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openNavigationSettingsScreen() {
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                showThemeCustomizationHub = true,
                showNavigationSettingsScreen = true,
                showThemeSettingsScreen = false,
                showDialerCustomizeScreen = false,
                showRecentCallsInfoScreen = false,
                showCallPulseSettingsScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeNavigationSettingsScreen() {
        _uiState.update { it.copy(showNavigationSettingsScreen = false) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openRecentCallsInfoScreen() {
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                showThemeCustomizationHub = true,
                showRecentCallsInfoScreen = true,
                showThemeSettingsScreen = false,
                showDialerCustomizeScreen = false,
                showNavigationSettingsScreen = false,
                showCallPulseSettingsScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeRecentCallsInfoScreen() {
        _uiState.update { it.copy(showRecentCallsInfoScreen = false) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openCallPulseSettingsScreen() {
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                showThemeCustomizationHub = true,
                showCallPulseSettingsScreen = true,
                showThemeSettingsScreen = false,
                showDialerCustomizeScreen = false,
                showNavigationSettingsScreen = false,
                showRecentCallsInfoScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeCallPulseSettingsScreen() {
        _uiState.update { it.copy(showCallPulseSettingsScreen = false) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun setCallPulseMotionStyle(style: com.clros.ui.theme.CallPulseMotionStyle) {
        sessionStore.setCallPulseMotionStyle(style)
        CallOverlayController.setRuntimePulseStyle(style)
        _uiState.update { it.copy(callPulseMotionStyle = style) }
    }

    fun openSoundNotificationScreen() {
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                showSoundNotificationScreen = true,
                showThemeCustomizationHub = false,
                showThemeSettingsScreen = false,
                showDialerCustomizeScreen = false,
                showNavigationSettingsScreen = false,
                showRecentCallsInfoScreen = false,
                showCallPulseSettingsScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showMissedCallsSettingsScreen = false,
                showCallRecordingScreen = false,
                showBalanceOverviewScreen = false,
                showBalanceSettingsScreen = false,
                showCallerIdSpamScreen = false,
                showAppInfoScreen = false,
                showBackupRestoreScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeSoundNotificationScreen() {
        _uiState.update { it.copy(showSoundNotificationScreen = false) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun setIncomingCallVibrationEnabled(enabled: Boolean) {
        sessionStore.setIncomingCallVibrationEnabled(enabled)
        _uiState.update { it.copy(incomingCallVibrationEnabled = enabled) }
    }

    fun setIncomingCallVibrationStyle(style: IncomingVibrationStyle) {
        sessionStore.setIncomingCallVibrationStyle(style)
        _uiState.update { it.copy(incomingCallVibrationStyle = style) }
    }

    fun setCallEventVibrationEnabled(enabled: Boolean) {
        sessionStore.setCallEventVibrationEnabled(enabled)
        _uiState.update { it.copy(callEventVibrationEnabled = enabled) }
    }

    fun setCallEventVibrationStyle(style: CallEventVibrationStyle) {
        sessionStore.setCallEventVibrationStyle(style)
        _uiState.update { it.copy(callEventVibrationStyle = style) }
    }

    fun openFloatingOverlayScreen() {
        syncOverlayPermission(clearPendingIfDenied = false)
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                showSoundNotificationScreen = false,
                showFloatingOverlayScreen = true,
                showFloatingOverlayStyleScreen = false,
                showThemeSettingsScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showMissedCallsSettingsScreen = false,
                showCallRecordingScreen = false,
                showBalanceOverviewScreen = false,
                showBalanceSettingsScreen = false,
                showCallerIdSpamScreen = false,
                showAppInfoScreen = false,
                showBackupRestoreScreen = false,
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

    fun setNavigationBarStyle(style: NavigationBarStyle) {
        sessionStore.setNavigationBarStyle(style)
        _uiState.update { state ->
            state.copy(
                navigationBarStyle = style,
                activeTab = if (style == NavigationBarStyle.STANDARD && state.activeTab == DialerTab.BALANCE) {
                    DialerTab.PHONE
                } else {
                    state.activeTab
                }
            )
        }
    }

    fun setRecentCallsInfoStyle(style: RecentCallsInfoStyle) {
        sessionStore.setRecentCallsInfoStyle(style)
        _uiState.update { it.copy(recentCallsInfoStyle = style) }
    }

    fun setSipNotificationDisplayMode(mode: SipNotificationDisplayMode) {
        sessionStore.setSipNotificationDisplayMode(mode)
        _uiState.update { it.copy(sipNotificationDisplayMode = mode) }
        SipForegroundService.refreshNotification()
    }

    fun setShowSimBalanceOnNotification(enabled: Boolean) {
        sessionStore.setShowSimBalanceOnNotification(enabled)
        _uiState.update { it.copy(showSimBalanceOnNotification = enabled) }
        SipForegroundService.refreshNotification()
    }

    fun setIncludeSimPacksOnNotification(enabled: Boolean) {
        sessionStore.setIncludeSimPacksOnNotification(enabled)
        _uiState.update { it.copy(includeSimPacksOnNotification = enabled) }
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
                showMissedCallsSettingsScreen = false,
                showUsageStatisticsScreen = false,
                showCallLogImporterScreen = false,
                showThemeSettingsScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallRecordingScreen = false,
                showBalanceOverviewScreen = false,
                showBalanceSettingsScreen = false,
                showCallerIdSpamScreen = false,
                showAppInfoScreen = false,
                showBackupRestoreScreen = false,
                isDialpadOpen = false
            )
        }
    }

    fun closeCallingAccountsScreen() {
        _uiState.update {
            it.copy(
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showMissedCallsSettingsScreen = false,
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
                showSettingsScreen = true,
                showUsageStatisticsScreen = true,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showMissedCallsSettingsScreen = false,
                showCallLogImporterScreen = false,
                showThemeCustomizationHub = false,
                showThemeSettingsScreen = false,
                showDialerCustomizeScreen = false,
                showNavigationSettingsScreen = false,
                showRecentCallsInfoScreen = false,
                showSoundNotificationScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallRecordingScreen = false,
                showBalanceOverviewScreen = false,
                showBalanceSettingsScreen = false,
                showCallerIdSpamScreen = false,
                showScheduledCallsScreen = false,
                showAppInfoScreen = false,
                showBackupRestoreScreen = false,
                isDialpadOpen = false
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
                showMissedCallsSettingsScreen = false,
                showUsageStatisticsScreen = false,
                showCallLogImporterScreen = false
            )
        }
    }

    fun closeAudioCodecsScreen() {
        _uiState.update { it.copy(showAudioCodecsScreen = false) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun openMissedCallsSettingsScreen() {
        val enabled = sessionStore.isOfflineMissedCheckEnabled()
        val minutes = sessionStore.getOfflineMissedCheckMinutes()
        val statuses = buildOfflineMissedAccountStatuses(checkerEnabled = enabled)
        _uiState.update {
            it.copy(
                showMissedCallsSettingsScreen = true,
                showAudioCodecsScreen = false,
                showUsageStatisticsScreen = false,
                showCallLogImporterScreen = false,
                offlineMissedCheckEnabled = enabled,
                offlineMissedCheckMinutes = minutes,
                offlineMissedAccountStatuses = statuses
            )
        }
    }

    fun closeMissedCallsSettingsScreen() {
        _uiState.update { it.copy(showMissedCallsSettingsScreen = false) }
        clearMissedCallBadgesIfViewingRecents()
    }

    fun setOfflineMissedCheckEnabled(enabled: Boolean) {
        sessionStore.setOfflineMissedCheckEnabled(enabled)
        _uiState.update {
            it.copy(
                offlineMissedCheckEnabled = enabled,
                offlineMissedAccountStatuses = buildOfflineMissedAccountStatuses(checkerEnabled = enabled)
            )
        }
    }

    fun setOfflineMissedCheckMinutes(minutes: Int) {
        val normalized = SipBillingClient.normalizeOfflineMissedCheckMinutes(minutes)
        sessionStore.setOfflineMissedCheckMinutes(normalized)
        _uiState.update {
            it.copy(
                offlineMissedCheckMinutes = normalized,
                offlineMissedAccountStatuses = buildOfflineMissedAccountStatuses(
                    checkerEnabled = it.offlineMissedCheckEnabled
                )
            )
        }
    }

    fun resumeOfflineMissedCheckForAccount(accountId: String) {
        if (accountId.isBlank()) return
        sessionStore.clearOfflineMissedCheckSafetyPause(accountId)
        val account = _configuredAccounts.value.firstOrNull { it.id == accountId }
        val slot = (_configuredAccounts.value.indexOfFirst { it.id == accountId }.takeIf { it >= 0 } ?: 0) + 1
        val label = account?.callLineLabel(slot) ?: "account"
        _uiState.update {
            it.copy(
                offlineMissedAccountStatuses = buildOfflineMissedAccountStatuses(
                    checkerEnabled = it.offlineMissedCheckEnabled
                )
            )
        }
        viewModelScope.launch {
            _messages.emit(appContext.getString(R.string.missed_calls_resumed_toast, label))
        }
    }

    private fun buildOfflineMissedAccountStatuses(
        checkerEnabled: Boolean
    ): List<com.clros.sip.OfflineMissedAccountStatusRow> {
        val now = System.currentTimeMillis()
        return _configuredAccounts.value.mapIndexed { idx, acc ->
            val provider = SipBillingClient.detectBillingProvider(acc)
            val isBalanceEnabled = sessionStore.getBalanceConsent(acc.id) == SipBalanceConsent.ENABLED
            val safetyState = sessionStore.getOfflineMissedCheckSafetyState(acc.id)
            SipBillingClient.resolveOfflineMissedAccountStatus(
                accountId = acc.id,
                accountLabel = acc.callLineLabel(idx + 1),
                provider = provider,
                isBalanceEnabled = isBalanceEnabled,
                checkerEnabled = checkerEnabled,
                safetyState = safetyState,
                nowMillis = now
            )
        }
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
                showMissedCallsSettingsScreen = false,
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
                showBalanceOverviewScreen = false,
                showBalanceSettingsScreen = false,
                showCallerIdSpamScreen = false,
                showAppInfoScreen = false,
                showBackupRestoreScreen = false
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
            val isNonPhoneTab = tab != DialerTab.PHONE
            it.copy(
                activeTab = tab,
                isDialpadOpen = if (isNonPhoneTab) false else it.isDialpadOpen,
                isEditMode = if (isNonPhoneTab) false else it.isEditMode,
                selectedLogIds = if (isNonPhoneTab) emptySet() else it.selectedLogIds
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
                showThemeCustomizationHub = false,
                showThemeSettingsScreen = false,
                showDialerCustomizeScreen = false,
                showNavigationSettingsScreen = false,
                showRecentCallsInfoScreen = false,
                showSoundNotificationScreen = false,
                showFloatingOverlayScreen = false,
                showFloatingOverlayStyleScreen = false,
                showCallingAccountsScreen = false,
                showAudioCodecsScreen = false,
                showMissedCallsSettingsScreen = false,
                showUsageStatisticsScreen = false,
                showCallLogImporterScreen = false,
                showCallRecordingScreen = false,
                showBalanceOverviewScreen = false,
                showBalanceSettingsScreen = false,
                showCallerIdSpamScreen = false,
                showAppInfoScreen = false,
                showBackupRestoreScreen = false,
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
                !state.showThemeCustomizationHub &&
                !state.showThemeSettingsScreen &&
                !state.showDialerCustomizeScreen &&
                !state.showNavigationSettingsScreen &&
                !state.showRecentCallsInfoScreen &&
                !state.showCallPulseSettingsScreen &&
                !state.showSoundNotificationScreen &&
                !state.showFloatingOverlayScreen &&
                !state.showFloatingOverlayStyleScreen &&
                !state.showCallingAccountsScreen &&
                !state.showAudioCodecsScreen &&
                !state.showMissedCallsSettingsScreen &&
                !state.showUsageStatisticsScreen &&
                !state.showCallLogImporterScreen &&
                !state.showCallRecordingScreen &&
                !state.showBalanceOverviewScreen &&
                !state.showBalanceSettingsScreen &&
                !state.showCallerIdSpamScreen &&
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
                        SipForegroundService.refreshNotification()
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
        SipForegroundService.refreshNotification()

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

    private fun tryAcquireManualBalanceRefresh(limitKey: String): Boolean {
        val decision = balanceRefreshRateLimiter.tryAcquire(limitKey)
        if (decision is BalanceRefreshRateLimiter.Decision.Allowed) {
            return true
        }
        val waitMessage = BalanceRefreshRateLimiter.formatWaitMessage(decision)
        if (!waitMessage.isNullOrBlank()) {
            viewModelScope.launch { _messages.emit(waitMessage) }
        }
        return false
    }

    fun pruneExpiredBalanceRefreshCooldowns() {
        balanceRefreshRateLimiter.pruneExpired()
    }

    fun retryAccountBalance(accountId: String) {
        val current = _billingStates.value[accountId] ?: return
        if (!current.isSupported || !current.canRetry) return
        if (current.isLoading || inFlightBillingIds.contains(accountId)) return
        val account = _configuredAccounts.value.firstOrNull { it.id == accountId } ?: return
        if (!tryAcquireManualBalanceRefresh(BalanceRefreshRateLimiter.sipKey(accountId))) return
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
                            SipForegroundService.refreshNotification()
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
                            SipForegroundService.refreshNotification()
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
        SipForegroundService.refreshNotification()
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
        if (_mizuBalanceStates.value[accountId]?.isLoading == true || inFlightMizuBalanceIds.contains(accountId)) return
        if (!tryAcquireManualBalanceRefresh(BalanceRefreshRateLimiter.mizuKey(accountId))) return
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
        SipForegroundService.refreshNotification()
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
                        SipForegroundService.refreshNotification()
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
        _simOperatorAuthState.value = null
        pendingSimOperatorAuthQueue.clear()
        cancelAllSimBalanceWork()
        syncSimBalanceStatesWithActiveSims(_activeSims.value)
    }

    fun openSimBalanceCarrierPicker(
        highlightedNewSimKeys: Set<String> = emptySet(),
        highlightedHeadline: String? = null
    ) {
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) return
        refreshTelecomEnvironment()
        val sims = _activeSims.value
        val savedModes = sessionStore.getSimBalanceModes()
        val initialDrafts = LinkedHashMap<String, BdSimOperator>()
        val initialModes = LinkedHashMap<String, SimBalanceMode>()
        sims.forEach { sim ->
            val key = SimBalancePolicy.storageKey(sim)
            val resolvedOp = BdSimOperator.detect(sim)
            initialDrafts[key] = resolvedOp
            initialModes[key] = resolvedOp.effectiveMode(savedModes[key])
        }
        _simPickerHighlightedKeys.value = highlightedNewSimKeys
        _simPickerDetectedHeadline.value = highlightedHeadline
        _simOperatorDrafts.value = initialDrafts
        _simModeDrafts.value = initialModes
        _simBalanceSetupStep.value = SimBalanceSetupStep.CARRIER_PICKER
    }

    fun acceptSimChangePrompt() {
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) return
        val prompt = _pendingSimChangePrompt.value
        val snapshot = SimChangeDetector.buildSnapshotMap(_activeSims.value)
        if (snapshot.isNotEmpty()) {
            sessionStore.saveKnownSimOperators(snapshot)
        }
        _pendingSimChangePrompt.value = null
        openSimBalanceCarrierPicker(
            highlightedNewSimKeys = prompt?.focusedKeys.orEmpty(),
            highlightedHeadline = prompt?.headlineSimNames
        )
    }

    fun declineSimChangePrompt() {
        val snapshot = SimChangeDetector.buildSnapshotMap(_activeSims.value)
        if (snapshot.isNotEmpty()) {
            sessionStore.saveKnownSimOperators(snapshot)
        }
        _pendingSimChangePrompt.value = null
    }

    fun updateDraftSimMode(storageKey: String, mode: SimBalanceMode) {
        val op = _simOperatorDrafts.value[storageKey]
        val resolvedMode = op?.effectiveMode(mode) ?: mode
        _simModeDrafts.update { current ->
            current + (storageKey to resolvedMode)
        }
    }

    fun dismissSimBalanceSetupDialog() {
        if (_simBalanceSetupStep.value == SimBalanceSetupStep.OPT_IN &&
            sessionStore.getSimBalanceConsent() == SimBalanceConsent.UNASKED
        ) {
            sessionStore.setSimBalanceConsent(SimBalanceConsent.DECLINED)
            _simBalanceEnabled.value = false
        }
        _simPickerHighlightedKeys.value = emptySet()
        _simPickerDetectedHeadline.value = null
        _simBalanceSetupStep.value = SimBalanceSetupStep.NONE
    }

    fun confirmSimOperatorSelections() {
        val sims = _activeSims.value
        val existingSaved = LinkedHashMap<String, BdSimOperator>()
        val existingModes = sessionStore.getSimBalanceModes().toMutableMap()
        val modeDrafts = _simModeDrafts.value
        sims.forEach { sim ->
            val key = SimBalancePolicy.storageKey(sim)
            val detected = BdSimOperator.detect(sim)
            val chosenMode = detected.effectiveMode(modeDrafts[key] ?: existingModes[key])
            existingSaved[key] = detected
            existingModes[key] = chosenMode
        }
        sessionStore.saveSimOperatorSelections(existingSaved)
        sessionStore.saveSimBalanceModes(existingModes)
        val knownSnapshot = SimChangeDetector.buildSnapshotMap(sims)
        if (knownSnapshot.isNotEmpty()) {
            sessionStore.saveKnownSimOperators(knownSnapshot)
        }
        _pendingSimChangePrompt.value = null
        _simPickerHighlightedKeys.value = emptySet()
        _simPickerDetectedHeadline.value = null
        sessionStore.setSimBalanceConsent(SimBalanceConsent.ENABLED)
        _simBalanceEnabled.value = true
        syncSimBalanceStatesWithActiveSims(sims)
        _simBalanceSetupStep.value = SimBalanceSetupStep.NONE

        // Immediately prompt login for any SIM configured in Online mode without an active session
        pendingSimOperatorAuthQueue.clear()
        val needsLogin = _simBalanceStates.value.filter {
            it.isOnlineApiMode && !isApiSessionSignedIn(it.storageKey, it.operator, it.balanceMode)
        }
        if (needsLogin.isNotEmpty()) {
            needsLogin.drop(1).forEach { pendingSimOperatorAuthQueue.addLast(it.storageKey to it.operator) }
            openSimOperatorAuth(needsLogin.first().storageKey, needsLogin.first().operator)
        }

        refreshAllSupportedSimBalances()
    }

    fun setSimBalanceEnabled(enabled: Boolean) {
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) return
        if (!enabled) {
            sessionStore.setSimBalanceConsent(SimBalanceConsent.DECLINED)
            _simBalanceEnabled.value = false
            _simBalanceSetupStep.value = SimBalanceSetupStep.NONE
            _simBalanceDetailKey.value = null
            _simOperatorAuthState.value = null
            _airtelAccessibilityConsentKey.value = null
            pendingSimOperatorAuthQueue.clear()
            cancelAllSimBalanceWork()
            syncSimBalanceStatesWithActiveSims(_activeSims.value)
            viewModelScope.launch { _messages.emit("SIM card balance turned off") }
            return
        }

        refreshTelecomEnvironment()
        val sims = _activeSims.value
        val savedModes = sessionStore.getSimBalanceModes()
        val hasModeSetupForCurrentSims = sims.isNotEmpty() && sims.all { sim ->
            savedModes.containsKey(SimBalancePolicy.storageKey(sim))
        }
        if (!hasModeSetupForCurrentSims) {
            openSimBalanceCarrierPicker()
            return
        }

        sessionStore.setSimBalanceConsent(SimBalanceConsent.ENABLED)
        _simBalanceEnabled.value = true
        syncSimBalanceStatesWithActiveSims(sims)
        viewModelScope.launch { _messages.emit("SIM card balance turned on") }
    }

    fun updateSingleSimMode(storageKey: String, mode: SimBalanceMode) {
        val item = _simBalanceStates.value.firstOrNull { it.storageKey == storageKey } ?: return
        val operator = item.operator
        if (!operator.supportsDualMode) return
        val resolvedMode = operator.effectiveMode(mode)
        val currentModes = sessionStore.getSimBalanceModes().toMutableMap()
        currentModes[storageKey] = resolvedMode
        sessionStore.saveSimBalanceModes(currentModes)
        syncSimBalanceStatesWithActiveSims(_activeSims.value)

        if (!_simBalanceEnabled.value || !operator.isSupportedForCheck || operator.isUnderDevelopment) {
            return
        }
        if (resolvedMode == SimBalanceMode.ONLINE_API) {
            if (isApiSessionSignedIn(storageKey, operator, resolvedMode)) {
                refreshSimBalance(storageKey, isManual = true)
            } else {
                openSimOperatorAuth(storageKey, operator)
            }
        } else {
            refreshSimBalance(storageKey, isManual = true)
        }
    }

    fun triggerOneShotUssdFallback(storageKey: String) {
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) return
        if (!_simBalanceEnabled.value) return
        val item = _simBalanceStates.value.firstOrNull { it.storageKey == storageKey } ?: return
        if (!item.operator.supportsOfflineUssd) return
        if (hasActiveCall()) {
            viewModelScope.launch { _messages.emit("Finish active call before checking SIM balance") }
            return
        }
        if (item.subscriptionId <= 0) {
            _simBalanceStates.update { list ->
                list.map {
                    if (it.storageKey == storageKey) {
                        it.copy(
                            status = if (it.hasBalance) SimBalanceStatus.READY else SimBalanceStatus.ERROR,
                            errorMessage = "SIM subscription unavailable"
                        )
                    } else it
                }
            }
            return
        }
        if (SimBalancePolicy.usesInteractiveAccessibilityUssd(item.operator, SimBalanceMode.OFFLINE_USSD)) {
            refreshAirtelAccessibilityStatus()
            if (!_isAirtelAccessibilityEnabled.value) {
                _airtelAccessibilityConsentKey.value = storageKey
                return
            }
            val busySession = AirtelUssdSessionCoordinator.activeSessionIfArmed()
            if (busySession != null) {
                viewModelScope.launch {
                    _messages.emit(
                        appContext.getString(
                            R.string.ussd_busy_other_sim,
                            busySession.slotIndex,
                            busySession.operator.displayName
                        )
                    )
                }
                return
            }
            if (item.status == SimBalanceStatus.CHECKING) return
            if (!tryAcquireManualBalanceRefresh(BalanceRefreshRateLimiter.simKey(storageKey))) return
            airtelUssdJob?.cancel()
            airtelUssdJob = viewModelScope.launch {
                executeInteractiveAccessibilityUssdCheck(
                    storageKey = storageKey,
                    forceOneShotUssd = true
                )
            }
            return
        }
        if (item.status == SimBalanceStatus.CHECKING) return
        if (!tryAcquireManualBalanceRefresh(BalanceRefreshRateLimiter.simKey(storageKey))) return
        viewModelScope.launch {
            executeSimUssdCheck(
                storageKey = storageKey,
                isAutoPostCall = false,
                forceOneShotUssd = true
            )
        }
    }

    fun openSimBalanceDetail(storageKey: String) {
        val item = _simBalanceStates.value.firstOrNull { it.storageKey == storageKey }
        if (item != null &&
            item.isOnlineApiMode &&
            !isApiSessionSignedIn(storageKey, item.operator, item.balanceMode) &&
            !item.hasBalance
        ) {
            openSimOperatorAuth(storageKey, item.operator)
            return
        }
        _simBalanceDetailKey.value = storageKey
    }

    fun dismissSimBalanceDetail() {
        _simBalanceDetailKey.value = null
    }

    // --- Separate Carrier Online Sign-In Flows (MyBL, Cirkle, MyRobi, MyGP, MyTeletalk) ---

    fun openSimOperatorAuth(storageKey: String, operator: BdSimOperator) {
        if (!operator.supportsOnlineApi) return
        val existingState = _simBalanceStates.value.firstOrNull { it.storageKey == storageKey }
        val slotIndex = existingState?.slotIndex
            ?: _activeSims.value.firstOrNull { SimBalancePolicy.storageKey(it) == storageKey }?.slotIndex
            ?: 1
        val savedMsisdn = when (operator.onlineCheckMethod) {
            SimBalanceCheckMethod.MYBL_API -> sessionStore.getMyBlSession(storageKey)?.msisdn.orEmpty()
            SimBalanceCheckMethod.CIRKLE_API -> sessionStore.getCirkleSession(storageKey)?.msisdn.orEmpty()
            SimBalanceCheckMethod.ROBI_API -> sessionStore.getRobiSession(storageKey)?.msisdn.orEmpty()
            SimBalanceCheckMethod.GP_API -> sessionStore.getGpSession(storageKey)?.msisdn.orEmpty()
            SimBalanceCheckMethod.TELETALK_API -> sessionStore.getTeletalkSession(storageKey)?.msisdn.orEmpty()
            else -> ""
        }
        val isTeletalkPasswordOnly = operator.onlineCheckMethod == SimBalanceCheckMethod.TELETALK_API
        _simOperatorAuthState.value = SimOperatorAuthUiState(
            storageKey = storageKey,
            slotIndex = slotIndex,
            operator = operator,
            step = SimOperatorAuthStep.ENTER_NUMBER,
            usePasswordFallback = isTeletalkPasswordOnly,
            phoneInput = savedMsisdn,
            normalizedPhone = savedMsisdn
        )
    }

    fun dismissSimOperatorAuth() {
        _simOperatorAuthState.value = null
        openNextQueuedSimOperatorAuthIfAny()
    }

    fun updateSimOperatorAuthPhone(phone: String) {
        _simOperatorAuthState.update { current ->
            current?.copy(phoneInput = phone, errorMessage = null)
        }
    }

    fun updateSimOperatorAuthOtp(otp: String) {
        val digitsOnly = otp.filter { it.isDigit() }.take(8)
        _simOperatorAuthState.update { current ->
            current?.copy(otpInput = digitsOnly, errorMessage = null)
        }
    }

    fun updateSimOperatorAuthPassword(password: String) {
        _simOperatorAuthState.update { current ->
            current?.copy(passwordInput = password, errorMessage = null)
        }
    }

    fun setSimOperatorAuthUsePassword(usePassword: Boolean) {
        _simOperatorAuthState.update { current ->
            if (current == null || current.operator.onlineCheckMethod != SimBalanceCheckMethod.MYBL_API) {
                current
            } else {
                current.copy(
                    usePasswordFallback = usePassword,
                    step = SimOperatorAuthStep.ENTER_NUMBER,
                    errorMessage = null,
                    statusMessage = null
                )
            }
        }
    }

    fun backToSimOperatorNumberStep() {
        _simOperatorAuthState.update { current ->
            current?.copy(
                step = SimOperatorAuthStep.ENTER_NUMBER,
                otpInput = "",
                errorMessage = null,
                statusMessage = null
            )
        }
    }

    fun sendSimOperatorOtp() {
        val auth = _simOperatorAuthState.value ?: return
        if (auth.isLoading) return
        val normalized = when (auth.operator.onlineCheckMethod) {
            SimBalanceCheckMethod.MYBL_API -> MyBlBalanceParser.normalizeBanglalinkMsisdn(auth.phoneInput)
            SimBalanceCheckMethod.CIRKLE_API -> CirkleBalanceParser.normalizeMsisdn(auth.phoneInput)
            SimBalanceCheckMethod.ROBI_API -> RobiBalanceParser.normalizeMsisdn(auth.phoneInput)
            SimBalanceCheckMethod.GP_API -> GpDashboardParser.normalizeMsisdn(auth.phoneInput)
            else -> null
        }
        if (normalized == null) {
            _simOperatorAuthState.update {
                it?.copy(errorMessage = "Enter a valid 11-digit mobile number (e.g. 01XXXXXXXXX).")
            }
            return
        }

        _simOperatorAuthState.update {
            it?.copy(isLoading = true, errorMessage = null, statusMessage = null, normalizedPhone = normalized)
        }

        viewModelScope.launch {
            when (auth.operator.onlineCheckMethod) {
                SimBalanceCheckMethod.MYBL_API -> {
                    when (val res = MyBlApiClient.sendOtp(normalized)) {
                        is MyBlApiResult.Success -> {
                            _simOperatorAuthState.update {
                                it?.copy(
                                    step = SimOperatorAuthStep.ENTER_OTP,
                                    normalizedPhone = res.data,
                                    phoneInput = res.data,
                                    otpInput = "",
                                    isLoading = false,
                                    statusMessage = res.message.ifBlank {
                                        "OTP sent to ${MyBlBalanceParser.formatMsisdnDisplay(res.data)}"
                                    },
                                    errorMessage = null
                                )
                            }
                        }
                        is MyBlApiResult.Failure -> {
                            _simOperatorAuthState.update {
                                it?.copy(isLoading = false, errorMessage = res.message)
                            }
                        }
                    }
                }
                SimBalanceCheckMethod.CIRKLE_API -> {
                    when (val res = CirkleApiClient.sendOtp(normalized)) {
                        is CirkleApiResult.Success -> {
                            _simOperatorAuthState.update {
                                it?.copy(
                                    step = SimOperatorAuthStep.ENTER_OTP,
                                    normalizedPhone = res.data,
                                    phoneInput = res.data,
                                    otpInput = "",
                                    isLoading = false,
                                    statusMessage = res.message.ifBlank {
                                        "6-digit OTP sent to ${CirkleBalanceParser.formatMsisdnDisplay(res.data)}"
                                    },
                                    errorMessage = null
                                )
                            }
                        }
                        is CirkleApiResult.Failure -> {
                            _simOperatorAuthState.update {
                                it?.copy(isLoading = false, errorMessage = res.message)
                            }
                        }
                    }
                }
                SimBalanceCheckMethod.ROBI_API -> {
                    when (val res = RobiApiClient.sendOtp(normalized)) {
                        is RobiApiResult.Success -> {
                            _simOperatorAuthState.update {
                                it?.copy(
                                    step = SimOperatorAuthStep.ENTER_OTP,
                                    normalizedPhone = res.data,
                                    phoneInput = res.data,
                                    otpInput = "",
                                    isLoading = false,
                                    statusMessage = res.message.ifBlank {
                                        "6-digit OTP sent to ${RobiBalanceParser.formatMsisdnDisplay(res.data)}"
                                    },
                                    errorMessage = null
                                )
                            }
                        }
                        is RobiApiResult.Failure -> {
                            _simOperatorAuthState.update {
                                it?.copy(isLoading = false, errorMessage = res.message)
                            }
                        }
                    }
                }
                SimBalanceCheckMethod.GP_API -> {
                    when (val res = GpApiClient.sendOtp(normalized)) {
                        is GpApiResult.Success -> {
                            _simOperatorAuthState.update {
                                it?.copy(
                                    step = SimOperatorAuthStep.ENTER_OTP,
                                    normalizedPhone = res.data,
                                    phoneInput = res.data,
                                    otpInput = "",
                                    isLoading = false,
                                    statusMessage = res.message.ifBlank {
                                        "OTP sent to ${GpDashboardParser.formatMsisdnDisplay(res.data)}"
                                    },
                                    errorMessage = null
                                )
                            }
                        }
                        is GpApiResult.Failure -> {
                            _simOperatorAuthState.update {
                                it?.copy(isLoading = false, errorMessage = res.message)
                            }
                        }
                    }
                }
                else -> {
                    _simOperatorAuthState.update { it?.copy(isLoading = false) }
                }
            }
        }
    }

    fun verifySimOperatorOtp() {
        val auth = _simOperatorAuthState.value ?: return
        if (auth.isLoading) return
        val targetPhone = auth.normalizedPhone.ifBlank { auth.phoneInput }
        val cleanOtp = auth.otpInput.trim()

        when (auth.operator.onlineCheckMethod) {
            SimBalanceCheckMethod.CIRKLE_API -> {
                if (!CirkleBalanceParser.isValidSixDigitOtp(cleanOtp)) {
                    _simOperatorAuthState.update {
                        it?.copy(errorMessage = "Enter the 6-digit OTP sent to your Airtel number.")
                    }
                    return
                }
            }
            SimBalanceCheckMethod.ROBI_API -> {
                if (!RobiBalanceParser.isValidSixDigitOtp(cleanOtp)) {
                    _simOperatorAuthState.update {
                        it?.copy(errorMessage = "Enter the 6-digit OTP sent to your Robi number.")
                    }
                    return
                }
            }
            SimBalanceCheckMethod.MYBL_API -> {
                if (cleanOtp.length < 4) {
                    _simOperatorAuthState.update {
                        it?.copy(errorMessage = "Enter the OTP code sent to your Banglalink number.")
                    }
                    return
                }
            }
            SimBalanceCheckMethod.GP_API -> {
                if (!GpDashboardParser.isValidOtp(cleanOtp)) {
                    _simOperatorAuthState.update {
                        it?.copy(errorMessage = "Enter the OTP code sent to your Grameenphone number.")
                    }
                    return
                }
            }
            else -> return
        }

        _simOperatorAuthState.update { it?.copy(isLoading = true, errorMessage = null) }

        viewModelScope.launch {
            when (auth.operator.onlineCheckMethod) {
                SimBalanceCheckMethod.MYBL_API -> {
                    when (val res = MyBlApiClient.loginWithOtp(targetPhone, cleanOtp)) {
                        is MyBlApiResult.Success -> {
                            val now = System.currentTimeMillis()
                            val msisdn = res.data.normalizedMsisdn.ifBlank { targetPhone }
                            val session = MyBlSession(
                                msisdn = msisdn,
                                accessToken = res.data.accessToken,
                                refreshToken = res.data.refreshToken,
                                lastFetchedAtMs = now,
                                requiresReauth = false
                            )
                            sessionStore.saveMyBlSession(auth.storageKey, session)
                            val fetched = executeMyBlBalanceFetch(auth.storageKey, isAutoPostCall = false, openAuthOnUnauthorized = false)
                            _simOperatorAuthState.value = null
                            _messages.emit(if (fetched) "Banglalink balance updated" else "Banglalink signed in")
                            openNextQueuedSimOperatorAuthIfAny()
                        }
                        is MyBlApiResult.Failure -> {
                            _simOperatorAuthState.update {
                                it?.copy(isLoading = false, errorMessage = res.message)
                            }
                        }
                    }
                }
                SimBalanceCheckMethod.CIRKLE_API -> {
                    when (val res = CirkleApiClient.verifyOtpAndFetchDashboard(targetPhone, cleanOtp)) {
                        is CirkleApiResult.Success -> {
                            val now = System.currentTimeMillis()
                            val verified = res.data
                            val session = CirkleLineAccount(
                                id = auth.storageKey,
                                msisdn = verified.normalizedMsisdn,
                                label = "SIM ${auth.slotIndex}",
                                baseUrl = DEFAULT_CIRKLE_BASE_URL,
                                accessToken = verified.accessToken,
                                sessionCookie = verified.sessionCookie.ifBlank { res.updatedSessionCookie },
                                sessionExpiresAtMs = if (verified.sessionExpiresAtMs > 0L) verified.sessionExpiresAtMs else res.sessionExpiresAtMs,
                                requiresReauth = false,
                                lastFetchedAtMs = now
                            )
                            sessionStore.saveCirkleSession(auth.storageKey, session)
                            val initialSummary = verified.summary
                            if (initialSummary != null) {
                                applyCirkleBalanceSummary(
                                    storageKey = auth.storageKey,
                                    summary = initialSummary,
                                    msisdn = verified.normalizedMsisdn,
                                    isAutoPostCall = false
                                )
                                _simOperatorAuthState.value = null
                                _messages.emit("Airtel balance updated")
                            } else {
                                val fetched = executeCirkleBalanceFetch(auth.storageKey, isAutoPostCall = false, openAuthOnUnauthorized = false)
                                _simOperatorAuthState.value = null
                                _messages.emit(if (fetched) "Airtel balance updated" else "Airtel signed in")
                            }
                            openNextQueuedSimOperatorAuthIfAny()
                        }
                        is CirkleApiResult.Failure -> {
                            _simOperatorAuthState.update {
                                it?.copy(isLoading = false, errorMessage = res.message)
                            }
                        }
                    }
                }
                SimBalanceCheckMethod.ROBI_API -> {
                    when (val res = RobiApiClient.verifyOtpAndFetchDashboard(targetPhone, cleanOtp)) {
                        is RobiApiResult.Success -> {
                            val now = System.currentTimeMillis()
                            val verified = res.data
                            val session = RobiLineAccount(
                                id = auth.storageKey,
                                msisdn = verified.normalizedMsisdn,
                                label = "SIM ${auth.slotIndex}",
                                baseUrl = DEFAULT_ROBI_BASE_URL,
                                accessToken = verified.accessToken,
                                sessionCookie = verified.sessionCookie.ifBlank { res.updatedSessionCookie },
                                sessionExpiresAtMs = if (verified.sessionExpiresAtMs > 0L) verified.sessionExpiresAtMs else res.sessionExpiresAtMs,
                                requiresReauth = false,
                                lastFetchedAtMs = now
                            )
                            sessionStore.saveRobiSession(auth.storageKey, session)
                            val initialSummary = verified.summary
                            if (initialSummary != null) {
                                applyRobiBalanceSummary(
                                    storageKey = auth.storageKey,
                                    summary = initialSummary,
                                    msisdn = verified.normalizedMsisdn,
                                    isAutoPostCall = false
                                )
                                _simOperatorAuthState.value = null
                                _messages.emit("Robi balance updated")
                            } else {
                                val fetched = executeRobiBalanceFetch(auth.storageKey, isAutoPostCall = false, openAuthOnUnauthorized = false)
                                _simOperatorAuthState.value = null
                                _messages.emit(if (fetched) "Robi balance updated" else "MyRobi signed in")
                            }
                            openNextQueuedSimOperatorAuthIfAny()
                        }
                        is RobiApiResult.Failure -> {
                            _simOperatorAuthState.update {
                                it?.copy(isLoading = false, errorMessage = res.message)
                            }
                        }
                    }
                }
                SimBalanceCheckMethod.GP_API -> {
                    when (val res = GpApiClient.verifyOtpAndFetchDashboard(targetPhone, cleanOtp)) {
                        is GpApiResult.Success -> {
                            val now = System.currentTimeMillis()
                            val verified = res.data
                            val session = GpLineAccount(
                                id = auth.storageKey,
                                msisdn = verified.normalizedMsisdn,
                                label = "SIM ${auth.slotIndex}",
                                accessToken = verified.accessToken,
                                refreshToken = verified.refreshToken,
                                sessionCookie = verified.sessionCookie,
                                cachedAccountTitle = verified.summary.accountTitle,
                                cachedConnectionType = verified.summary.connectionType,
                                sessionExpiresAtMs = verified.sessionExpiresAtMs,
                                requiresReauth = false,
                                lastFetchedAtMs = now
                            )
                            sessionStore.saveGpSession(auth.storageKey, session)
                            applyGpBalanceSummary(
                                storageKey = auth.storageKey,
                                summary = verified.summary,
                                msisdn = verified.normalizedMsisdn,
                                isAutoPostCall = false
                            )
                            _simOperatorAuthState.value = null
                            _messages.emit("Grameenphone balance updated")
                            openNextQueuedSimOperatorAuthIfAny()
                        }
                        is GpApiResult.Failure -> {
                            _simOperatorAuthState.update {
                                it?.copy(isLoading = false, errorMessage = res.message)
                            }
                        }
                    }
                }
                else -> {
                    _simOperatorAuthState.update { it?.copy(isLoading = false) }
                }
            }
        }
    }

    fun loginMyBlWithPassword() {
        loginSimOperatorWithPassword()
    }

    fun loginSimOperatorWithPassword() {
        val auth = _simOperatorAuthState.value ?: return
        if (auth.isLoading) return
        val method = auth.operator.onlineCheckMethod
        if (method != SimBalanceCheckMethod.MYBL_API && method != SimBalanceCheckMethod.TELETALK_API) return

        val normalized = when (method) {
            SimBalanceCheckMethod.MYBL_API -> MyBlBalanceParser.normalizeBanglalinkMsisdn(auth.phoneInput)
            SimBalanceCheckMethod.TELETALK_API -> TeletalkHtmlParser.normalizeMsisdn(auth.phoneInput)
            else -> null
        }
        if (normalized == null) {
            _simOperatorAuthState.update {
                it?.copy(errorMessage = "Enter a valid 11-digit mobile number (e.g. 01XXXXXXXXX).")
            }
            return
        }
        val password = auth.passwordInput
        if (password.isBlank()) {
            val label = if (method == SimBalanceCheckMethod.TELETALK_API) "MyTeletalk" else "MyBL"
            _simOperatorAuthState.update { it?.copy(errorMessage = "Enter your $label password.") }
            return
        }

        _simOperatorAuthState.update {
            it?.copy(isLoading = true, errorMessage = null, normalizedPhone = normalized)
        }

        viewModelScope.launch {
            when (method) {
                SimBalanceCheckMethod.MYBL_API -> {
                    when (val res = MyBlApiClient.loginWithPassword(normalized, password)) {
                        is MyBlApiResult.Success -> {
                            val now = System.currentTimeMillis()
                            val msisdn = res.data.normalizedMsisdn.ifBlank { normalized }
                            val session = MyBlSession(
                                msisdn = msisdn,
                                accessToken = res.data.accessToken,
                                refreshToken = res.data.refreshToken,
                                lastFetchedAtMs = now,
                                requiresReauth = false
                            )
                            sessionStore.saveMyBlSession(auth.storageKey, session)
                            val fetched = executeMyBlBalanceFetch(auth.storageKey, isAutoPostCall = false, openAuthOnUnauthorized = false)
                            _simOperatorAuthState.value = null
                            _messages.emit(if (fetched) "Banglalink balance updated" else "Banglalink signed in")
                            openNextQueuedSimOperatorAuthIfAny()
                        }
                        is MyBlApiResult.Failure -> {
                            _simOperatorAuthState.update {
                                it?.copy(isLoading = false, errorMessage = res.message)
                            }
                        }
                    }
                }
                SimBalanceCheckMethod.TELETALK_API -> {
                    when (val res = TeletalkApiClient.loginAndFetch(normalized, password)) {
                        is TeletalkApiResult.Success -> {
                            val now = System.currentTimeMillis()
                            val verified = res.data
                            val session = TeletalkLineAccount(
                                id = auth.storageKey,
                                msisdn = verified.normalizedMsisdn.ifBlank { normalized },
                                password = password,
                                sessionCookie = verified.sessionCookie,
                                lastFetchedAtMs = now
                            )
                            sessionStore.saveTeletalkSession(auth.storageKey, session)
                            applyTeletalkBalanceSummary(
                                storageKey = auth.storageKey,
                                summary = verified.summary,
                                msisdn = session.msisdn,
                                isAutoPostCall = false
                            )
                            _simOperatorAuthState.value = null
                            _messages.emit("Teletalk balance updated")
                            openNextQueuedSimOperatorAuthIfAny()
                        }
                        is TeletalkApiResult.Failure -> {
                            _simOperatorAuthState.update {
                                it?.copy(isLoading = false, errorMessage = res.message)
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
    }

    fun signOutSimOperatorAccount(storageKey: String) {
        val current = _simBalanceStates.value.firstOrNull { it.storageKey == storageKey } ?: return
        when (current.operator.onlineCheckMethod) {
            SimBalanceCheckMethod.MYBL_API -> sessionStore.clearMyBlSession(storageKey)
            SimBalanceCheckMethod.CIRKLE_API -> sessionStore.clearCirkleSession(storageKey)
            SimBalanceCheckMethod.ROBI_API -> sessionStore.clearRobiSession(storageKey)
            SimBalanceCheckMethod.GP_API -> sessionStore.clearGpSession(storageKey)
            SimBalanceCheckMethod.TELETALK_API -> sessionStore.clearTeletalkSession(storageKey)
            else -> return
        }
        sessionStore.clearCachedSimBalance(storageKey)
        syncSimBalanceStatesWithActiveSims(_activeSims.value)
        viewModelScope.launch {
            _messages.emit("Signed out of ${current.operator.onlineProviderLabel.ifBlank { current.operator.displayName }}")
        }
    }

    private fun openNextQueuedSimOperatorAuthIfAny() {
        while (pendingSimOperatorAuthQueue.isNotEmpty()) {
            val (nextKey, nextOp) = pendingSimOperatorAuthQueue.removeFirst()
            val savedMode = sessionStore.getSimBalanceModes()[nextKey]
            val effectiveMode = nextOp.effectiveMode(savedMode)
            if (nextOp.resolveCheckMethod(effectiveMode).isOnlineApi &&
                !isApiSessionSignedIn(nextKey, nextOp, effectiveMode)
            ) {
                openSimOperatorAuth(nextKey, nextOp)
                return
            }
        }
    }

    private fun isApiSessionSignedIn(
        storageKey: String,
        operator: BdSimOperator,
        mode: SimBalanceMode? = null
    ): Boolean = when (operator.resolveCheckMethod(mode)) {
        SimBalanceCheckMethod.MYBL_API ->
            sessionStore.getMyBlSession(storageKey)?.isSignedIn == true
        SimBalanceCheckMethod.CIRKLE_API ->
            sessionStore.getCirkleSession(storageKey)?.isSignedIn == true
        SimBalanceCheckMethod.ROBI_API -> {
            val s = sessionStore.getRobiSession(storageKey)
            s != null && s.isVerified && !s.requiresReauth &&
                (s.sessionCookie.isNotBlank() || s.accessToken.isNotBlank())
        }
        SimBalanceCheckMethod.GP_API -> {
            val s = sessionStore.getGpSession(storageKey)
            s != null && s.isConnected && !s.requiresReauth && s.accessToken.isNotBlank()
        }
        SimBalanceCheckMethod.TELETALK_API -> {
            val s = sessionStore.getTeletalkSession(storageKey)
            s != null && s.isConnected && (s.sessionCookie.isNotBlank() || s.password.isNotBlank())
        }
        else -> false
    }

    private fun savedApiMsisdn(
        storageKey: String,
        operator: BdSimOperator,
        mode: SimBalanceMode? = null
    ): String? = when (operator.resolveCheckMethod(mode)) {
        SimBalanceCheckMethod.MYBL_API -> sessionStore.getMyBlSession(storageKey)?.msisdn?.takeIf { it.isNotBlank() }
            ?.let { MyBlBalanceParser.formatMsisdnDisplay(it) }
        SimBalanceCheckMethod.CIRKLE_API -> sessionStore.getCirkleSession(storageKey)?.msisdn?.takeIf { it.isNotBlank() }
            ?.let { CirkleBalanceParser.formatMsisdnDisplay(it) }
        SimBalanceCheckMethod.ROBI_API -> sessionStore.getRobiSession(storageKey)?.msisdn?.takeIf { it.isNotBlank() }
            ?.let { RobiBalanceParser.formatMsisdnDisplay(it) }
        SimBalanceCheckMethod.GP_API -> sessionStore.getGpSession(storageKey)?.msisdn?.takeIf { it.isNotBlank() }
            ?.let { GpDashboardParser.formatMsisdnDisplay(it) }
        SimBalanceCheckMethod.TELETALK_API -> sessionStore.getTeletalkSession(storageKey)?.msisdn?.takeIf { it.isNotBlank() }
            ?.let { TeletalkHtmlParser.formatMsisdnDisplay(it) }
        else -> null
    }

    fun hasUssdPermissionsForSimBalance(): Boolean = simUssdClient.hasRequiredUssdPermissions()

    fun requiresUssdPermissionForSim(storageKey: String): Boolean {
        val item = _simBalanceStates.value.firstOrNull { it.storageKey == storageKey } ?: return false
        return item.effectiveCheckMethod == SimBalanceCheckMethod.USSD
    }

    fun refreshAllSupportedSimBalances() {
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) return
        if (!_simBalanceEnabled.value) return
        val targets = _simBalanceStates.value.filter { state ->
            if (!SimBalancePolicy.canBatchAutoRefresh(state.operator, state.balanceMode)) {
                return@filter false
            }
            when (state.effectiveCheckMethod) {
                SimBalanceCheckMethod.USSD ->
                    state.operator.isSupportedForCheck && !state.operator.isUnderDevelopment && state.subscriptionId > 0 && !hasActiveCall()
                SimBalanceCheckMethod.MYBL_API,
                SimBalanceCheckMethod.CIRKLE_API,
                SimBalanceCheckMethod.ROBI_API,
                SimBalanceCheckMethod.GP_API,
                SimBalanceCheckMethod.TELETALK_API ->
                    isApiSessionSignedIn(state.storageKey, state.operator, state.balanceMode)
                SimBalanceCheckMethod.NONE -> false
            }
        }
        if (targets.isEmpty()) return
        simUssdBatchJob?.cancel()
        simUssdBatchJob = viewModelScope.launch {
            for (target in targets) {
                if (!_simBalanceEnabled.value) break
                when (target.effectiveCheckMethod) {
                    SimBalanceCheckMethod.USSD -> {
                        if (!hasActiveCall()) {
                            executeSimUssdCheck(target.storageKey, isAutoPostCall = false)
                        }
                    }
                    SimBalanceCheckMethod.MYBL_API -> {
                        executeMyBlBalanceFetch(target.storageKey, isAutoPostCall = false, openAuthOnUnauthorized = false)
                    }
                    SimBalanceCheckMethod.CIRKLE_API -> {
                        executeCirkleBalanceFetch(target.storageKey, isAutoPostCall = false, openAuthOnUnauthorized = false)
                    }
                    SimBalanceCheckMethod.ROBI_API -> {
                        executeRobiBalanceFetch(target.storageKey, isAutoPostCall = false, openAuthOnUnauthorized = false)
                    }
                    SimBalanceCheckMethod.GP_API -> {
                        executeGpBalanceFetch(target.storageKey, isAutoPostCall = false, openAuthOnUnauthorized = false)
                    }
                    SimBalanceCheckMethod.TELETALK_API -> {
                        executeTeletalkBalanceFetch(target.storageKey, isAutoPostCall = false, openAuthOnUnauthorized = false)
                    }
                    SimBalanceCheckMethod.NONE -> Unit
                }
            }
        }
    }

    fun refreshSimBalance(storageKey: String, isManual: Boolean = true) {
        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) return
        if (!_simBalanceEnabled.value) return
        val item = _simBalanceStates.value.firstOrNull { it.storageKey == storageKey } ?: return
        if (item.operator.isUnderDevelopment || !item.operator.isSupportedForCheck) return

        when (item.effectiveCheckMethod) {
            SimBalanceCheckMethod.MYBL_API -> {
                if (!isApiSessionSignedIn(storageKey, item.operator, item.balanceMode)) {
                    if (isManual) openSimOperatorAuth(storageKey, item.operator)
                    return
                }
                if (item.status == SimBalanceStatus.CHECKING) return
                if (isManual && !tryAcquireManualBalanceRefresh(BalanceRefreshRateLimiter.simKey(storageKey))) return
                viewModelScope.launch {
                    executeMyBlBalanceFetch(storageKey, isAutoPostCall = !isManual, openAuthOnUnauthorized = isManual)
                }
                return
            }
            SimBalanceCheckMethod.CIRKLE_API -> {
                if (!isApiSessionSignedIn(storageKey, item.operator, item.balanceMode)) {
                    if (isManual) openSimOperatorAuth(storageKey, item.operator)
                    return
                }
                if (item.status == SimBalanceStatus.CHECKING) return
                if (isManual && !tryAcquireManualBalanceRefresh(BalanceRefreshRateLimiter.simKey(storageKey))) return
                viewModelScope.launch {
                    executeCirkleBalanceFetch(storageKey, isAutoPostCall = !isManual, openAuthOnUnauthorized = isManual)
                }
                return
            }
            SimBalanceCheckMethod.ROBI_API -> {
                if (!isApiSessionSignedIn(storageKey, item.operator, item.balanceMode)) {
                    if (isManual) openSimOperatorAuth(storageKey, item.operator)
                    return
                }
                if (item.status == SimBalanceStatus.CHECKING) return
                if (isManual && !tryAcquireManualBalanceRefresh(BalanceRefreshRateLimiter.simKey(storageKey))) return
                viewModelScope.launch {
                    executeRobiBalanceFetch(storageKey, isAutoPostCall = !isManual, openAuthOnUnauthorized = isManual)
                }
                return
            }
            SimBalanceCheckMethod.GP_API -> {
                if (!isApiSessionSignedIn(storageKey, item.operator, item.balanceMode)) {
                    if (isManual) openSimOperatorAuth(storageKey, item.operator)
                    return
                }
                if (item.status == SimBalanceStatus.CHECKING) return
                if (isManual && !tryAcquireManualBalanceRefresh(BalanceRefreshRateLimiter.simKey(storageKey))) return
                viewModelScope.launch {
                    executeGpBalanceFetch(storageKey, isAutoPostCall = !isManual, openAuthOnUnauthorized = isManual)
                }
                return
            }
            SimBalanceCheckMethod.TELETALK_API -> {
                if (!isApiSessionSignedIn(storageKey, item.operator, item.balanceMode)) {
                    if (isManual) openSimOperatorAuth(storageKey, item.operator)
                    return
                }
                if (item.status == SimBalanceStatus.CHECKING) return
                if (isManual && !tryAcquireManualBalanceRefresh(BalanceRefreshRateLimiter.simKey(storageKey))) return
                viewModelScope.launch {
                    executeTeletalkBalanceFetch(storageKey, isAutoPostCall = !isManual, openAuthOnUnauthorized = isManual)
                }
                return
            }
            SimBalanceCheckMethod.NONE -> return
            SimBalanceCheckMethod.USSD -> Unit
        }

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
        if (SimBalancePolicy.usesInteractiveAccessibilityUssd(item.operator, item.balanceMode)) {
            if (!isManual) return
            refreshAirtelAccessibilityStatus()
            if (!_isAirtelAccessibilityEnabled.value) {
                _airtelAccessibilityConsentKey.value = storageKey
                return
            }
            val busySession = AirtelUssdSessionCoordinator.activeSessionIfArmed()
            if (busySession != null) {
                viewModelScope.launch {
                    _messages.emit(
                        appContext.getString(
                            R.string.ussd_busy_other_sim,
                            busySession.slotIndex,
                            busySession.operator.displayName
                        )
                    )
                }
                return
            }
            if (item.status == SimBalanceStatus.CHECKING) return
            if (!tryAcquireManualBalanceRefresh(BalanceRefreshRateLimiter.simKey(storageKey))) {
                return
            }
            airtelUssdJob?.cancel()
            airtelUssdJob = viewModelScope.launch {
                executeInteractiveAccessibilityUssdCheck(storageKey)
            }
            return
        }
        if (SimBalancePolicy.isManualOnlyInteractiveUssd(item.operator, item.balanceMode)) {
            if (!isManual) return
            if (item.status == SimBalanceStatus.CHECKING) return
            if (!tryAcquireManualBalanceRefresh(BalanceRefreshRateLimiter.simKey(storageKey))) {
                return
            }
            if (!simUssdClient.hasRequiredUssdPermissions()) {
                _simBalanceStates.update { list ->
                    list.map {
                        if (it.storageKey == storageKey) {
                            it.copy(
                                status = SimBalanceStatus.PERMISSION_REQUIRED,
                                errorMessage = "Phone permission required"
                            )
                        } else it
                    }
                }
                return
            }
            val freshSims = TelecomHelper.getActiveSims(appContext)
            val targetSim = freshSims.firstOrNull { SimBalancePolicy.storageKey(it) == storageKey }
                ?: _activeSims.value.firstOrNull { SimBalancePolicy.storageKey(it) == storageKey }
            if (targetSim == null) {
                viewModelScope.launch {
                    _messages.emit(
                        appContext.getString(R.string.ussd_sim_unavailable, item.operator.displayName)
                    )
                }
                return
            }
            val dialed = AirtelUssdSessionCoordinator.dialInteractiveUssdForSim(
                context = appContext,
                ussdCode = item.operator.balanceUssd,
                simInfo = targetSim,
                totalActiveSims = freshSims.size.coerceAtLeast(_activeSims.value.size)
            )
            if (!dialed) {
                viewModelScope.launch {
                    _messages.emit(
                        appContext.getString(
                            R.string.ussd_dial_failed,
                            item.operator.displayName,
                            item.operator.balanceUssd
                        )
                    )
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
        if (isManual && !tryAcquireManualBalanceRefresh(BalanceRefreshRateLimiter.simKey(storageKey))) {
            return
        }
        viewModelScope.launch {
            executeSimUssdCheck(storageKey, isAutoPostCall = !isManual)
        }
    }

    private suspend fun executeMyBlBalanceFetch(
        storageKey: String,
        isAutoPostCall: Boolean,
        openAuthOnUnauthorized: Boolean
    ): Boolean {
        val session = sessionStore.getMyBlSession(storageKey)
        if (session == null || session.requiresReauth || (session.accessToken.isBlank() && session.refreshToken.isBlank())) {
            markApiSimLoginRequired(storageKey, "Please sign in with your Banglalink number.")
            if (openAuthOnUnauthorized) {
                openSimOperatorAuth(storageKey, BdSimOperator.BANGLALINK)
            }
            return false
        }

        _simBalanceStates.update { list ->
            list.map {
                if (it.storageKey == storageKey) {
                    it.copy(status = SimBalanceStatus.CHECKING, errorMessage = null, canFallbackToUssd = false)
                } else it
            }
        }

        return when (
            val result = MyBlApiClient.fetchAllBalanceDetails(
                accessToken = session.accessToken,
                refreshToken = session.refreshToken,
                fallbackMsisdn = session.msisdn,
                onTokensRefreshed = { refreshed ->
                    sessionStore.saveMyBlSession(
                        storageKey,
                        session.copy(
                            msisdn = refreshed.normalizedMsisdn.ifBlank { session.msisdn },
                            accessToken = refreshed.accessToken,
                            refreshToken = refreshed.refreshToken.ifBlank { session.refreshToken },
                            requiresReauth = false
                        )
                    )
                }
            )
        ) {
            is MyBlApiResult.Success -> {
                applyMyBlBalanceSummary(storageKey, result.data, session.msisdn, isAutoPostCall)
                true
            }
            is MyBlApiResult.Failure -> {
                if (result.isUnauthorized) {
                    sessionStore.saveMyBlSession(storageKey, session.copy(requiresReauth = true))
                    markApiSimLoginRequired(storageKey, result.message)
                    if (openAuthOnUnauthorized) {
                        openSimOperatorAuth(storageKey, BdSimOperator.BANGLALINK)
                    }
                } else {
                    _simBalanceStates.update { list ->
                        list.map {
                            if (it.storageKey == storageKey) {
                                it.copy(
                                    status = if (it.hasBalance) SimBalanceStatus.READY else SimBalanceStatus.ERROR,
                                    errorMessage = result.message,
                                    canFallbackToUssd = false
                                )
                            } else it
                        }
                    }
                }
                false
            }
        }
    }

    private fun applyMyBlBalanceSummary(
        storageKey: String,
        summary: MyBlBalanceSummary,
        msisdn: String,
        isAutoPostCall: Boolean
    ) {
        val now = System.currentTimeMillis()
        val existing = sessionStore.getCachedSimBalance(storageKey)
        val plainBalance = MyBlBalanceParser.extractPlainAmount(summary.mainBalanceText)
            ?: summary.mainBalanceText.takeIf { it.isNotBlank() && it != "—" }
        val formattedMsisdn = msisdn.takeIf { it.isNotBlank() }?.let { MyBlBalanceParser.formatMsisdnDisplay(it) }
        val extra = buildList {
            summary.connectionType.takeIf { it.isNotBlank() }?.let { add(it) }
            summary.loanBalanceText.takeIf { it.isNotBlank() }?.let { add("Loan: $it") }
        }.joinToString(" • ").takeIf { it.isNotBlank() }

        val uiPacks = summary.packs.take(10).map { pack ->
            SimBalancePackItem(
                title = pack.title,
                amountText = pack.amountText,
                subtitle = pack.subtitle,
                expiryText = pack.expiryText
            )
        }
        val rawSummaryText = buildString {
            appendLine("MyBL Account: ${formattedMsisdn ?: "Connected"}")
            appendLine("Main Balance: ${summary.mainBalanceText}")
            if (summary.expiryText.isNotBlank()) appendLine("Expiry: ${summary.expiryText}")
            if (summary.internetTotalText.isNotBlank()) appendLine("Internet: ${summary.internetTotalText}")
            if (summary.voiceTotalText.isNotBlank()) appendLine("Minutes: ${summary.voiceTotalText}")
            if (summary.smsTotalText.isNotBlank()) appendLine("SMS: ${summary.smsTotalText}")
            if (summary.loanBalanceText.isNotBlank()) appendLine("Loan: ${summary.loanBalanceText}")
        }.trim()

        val snapshot = CachedSimBalanceSnapshot(
            operator = BdSimOperator.BANGLALINK,
            balance = plainBalance,
            expiry = summary.expiryText.takeIf { it.isNotBlank() },
            minutes = summary.voiceTotalText.takeIf { it.isNotBlank() },
            dataPack = summary.internetTotalText.takeIf { it.isNotBlank() },
            smsPack = summary.smsTotalText.takeIf { it.isNotBlank() },
            extraSummary = extra,
            accountMsisdn = formattedMsisdn,
            packs = uiPacks,
            rawText = rawSummaryText,
            updatedAtMillis = now,
            lastAutoRefreshMillis = if (isAutoPostCall) now else (existing?.lastAutoRefreshMillis ?: 0L)
        )
        sessionStore.setCachedSimBalance(storageKey, snapshot)
        SipForegroundService.refreshNotification()

        _simBalanceStates.update { list ->
            list.map {
                if (it.storageKey == storageKey) {
                    it.copy(
                        balanceAmount = snapshot.balance,
                        expiryDate = snapshot.expiry,
                        minutes = snapshot.minutes,
                        dataPack = snapshot.dataPack,
                        smsPack = snapshot.smsPack,
                        extraSummary = snapshot.extraSummary,
                        accountMsisdn = snapshot.accountMsisdn,
                        packs = snapshot.packs,
                        isSignedIn = true,
                        canFallbackToUssd = false,
                        rawResponse = snapshot.rawText,
                        status = SimBalanceStatus.READY,
                        errorMessage = null,
                        lastUpdatedMillis = now,
                        lastAutoRefreshMillis = snapshot.lastAutoRefreshMillis
                    )
                } else it
            }
        }
    }

    private suspend fun executeCirkleBalanceFetch(
        storageKey: String,
        isAutoPostCall: Boolean,
        openAuthOnUnauthorized: Boolean
    ): Boolean {
        val session = sessionStore.getCirkleSession(storageKey)
        if (session == null || !session.isSignedIn) {
            markApiSimLoginRequired(storageKey, "Please sign in with your Airtel number.")
            if (openAuthOnUnauthorized) {
                openSimOperatorAuth(storageKey, BdSimOperator.AIRTEL)
            }
            return false
        }

        _simBalanceStates.update { list ->
            list.map {
                if (it.storageKey == storageKey) {
                    it.copy(status = SimBalanceStatus.CHECKING, errorMessage = null, canFallbackToUssd = false)
                } else it
            }
        }

        return when (val result = CirkleApiClient.fetchDashboard(session)) {
            is CirkleApiResult.Success -> {
                val updatedSession = session.copy(
                    sessionCookie = result.updatedSessionCookie.ifBlank { session.sessionCookie },
                    sessionExpiresAtMs = if (result.sessionExpiresAtMs > 0L) result.sessionExpiresAtMs else session.sessionExpiresAtMs,
                    requiresReauth = false,
                    lastFetchedAtMs = System.currentTimeMillis()
                )
                sessionStore.saveCirkleSession(storageKey, updatedSession)
                applyCirkleBalanceSummary(storageKey, result.data, session.msisdn, isAutoPostCall)
                true
            }
            is CirkleApiResult.Failure -> {
                val updatedCookie = result.updatedSessionCookie.ifBlank { session.sessionCookie }
                val updatedExpiry = if (result.sessionExpiresAtMs > 0L) result.sessionExpiresAtMs else session.sessionExpiresAtMs
                if (result.isUnauthorized) {
                    sessionStore.saveCirkleSession(
                        storageKey,
                        session.copy(
                            sessionCookie = updatedCookie,
                            sessionExpiresAtMs = updatedExpiry,
                            requiresReauth = true
                        )
                    )
                    markApiSimLoginRequired(storageKey, result.message)
                    if (openAuthOnUnauthorized) {
                        openSimOperatorAuth(storageKey, BdSimOperator.AIRTEL)
                    }
                } else {
                    sessionStore.saveCirkleSession(
                        storageKey,
                        session.copy(
                            sessionCookie = updatedCookie,
                            sessionExpiresAtMs = updatedExpiry
                        )
                    )
                    _simBalanceStates.update { list ->
                        list.map {
                            if (it.storageKey == storageKey) {
                                it.copy(
                                    status = if (it.hasBalance) SimBalanceStatus.READY else SimBalanceStatus.ERROR,
                                    errorMessage = result.message,
                                    canFallbackToUssd = false
                                )
                            } else it
                        }
                    }
                }
                false
            }
        }
    }

    private fun applyCirkleBalanceSummary(
        storageKey: String,
        summary: CirkleBalanceSummary,
        msisdn: String,
        isAutoPostCall: Boolean
    ) {
        val now = System.currentTimeMillis()
        val existing = sessionStore.getCachedSimBalance(storageKey)
        val plainBalance = summary.plainMainBalanceAmount
            ?: summary.mainBalanceDisplay.takeIf { it.isNotBlank() && it != "—" }
        val formattedMsisdn = msisdn.takeIf { it.isNotBlank() }?.let { CirkleBalanceParser.formatMsisdnDisplay(it) }
        val internetDisplay = summary.internetBalanceDisplay.takeIf { it != "—" }
        val voiceDisplay = summary.voiceBalanceDisplay.takeIf { it != "—" }
        val smsDisplay = summary.smsBalanceDisplay.takeIf { it != "—" }
        val extra = buildList {
            summary.loyaltyCategory.takeIf { it.isNotBlank() }?.let { add(it) }
            summary.points?.let { add("$it pts") }
        }.joinToString(" • ").takeIf { it.isNotBlank() }

        val rawSummaryText = buildString {
            appendLine("Airtel Account: ${formattedMsisdn ?: "Connected"}")
            appendLine("Main Balance: ${summary.mainBalanceDisplay}")
            if (summary.balanceValidity.isNotBlank()) appendLine("Validity: ${summary.balanceValidity}")
            internetDisplay?.let { appendLine("Internet: $it") }
            voiceDisplay?.let { appendLine("Minutes: $it") }
            smsDisplay?.let { appendLine("SMS: $it") }
            extra?.let { appendLine("Loyalty: $it") }
        }.trim()

        val snapshot = CachedSimBalanceSnapshot(
            operator = BdSimOperator.AIRTEL,
            balance = plainBalance,
            expiry = summary.balanceValidity.takeIf { it.isNotBlank() },
            minutes = voiceDisplay,
            dataPack = internetDisplay,
            smsPack = smsDisplay,
            extraSummary = extra,
            accountMsisdn = formattedMsisdn,
            packs = emptyList(),
            rawText = rawSummaryText,
            updatedAtMillis = now,
            lastAutoRefreshMillis = if (isAutoPostCall) now else (existing?.lastAutoRefreshMillis ?: 0L)
        )
        sessionStore.setCachedSimBalance(storageKey, snapshot)
        SipForegroundService.refreshNotification()

        _simBalanceStates.update { list ->
            list.map {
                if (it.storageKey == storageKey) {
                    it.copy(
                        balanceAmount = snapshot.balance,
                        expiryDate = snapshot.expiry,
                        minutes = snapshot.minutes,
                        dataPack = snapshot.dataPack,
                        smsPack = snapshot.smsPack,
                        extraSummary = snapshot.extraSummary,
                        accountMsisdn = snapshot.accountMsisdn,
                        packs = emptyList(),
                        isSignedIn = true,
                        canFallbackToUssd = false,
                        rawResponse = snapshot.rawText,
                        status = SimBalanceStatus.READY,
                        errorMessage = null,
                        lastUpdatedMillis = now,
                        lastAutoRefreshMillis = snapshot.lastAutoRefreshMillis
                    )
                } else it
            }
        }
    }

    private suspend fun executeRobiBalanceFetch(
        storageKey: String,
        isAutoPostCall: Boolean,
        openAuthOnUnauthorized: Boolean
    ): Boolean {
        val session = sessionStore.getRobiSession(storageKey)
        if (session == null || !session.isVerified || session.requiresReauth) {
            markApiSimLoginRequired(storageKey, "Please sign in with your Robi number.")
            if (openAuthOnUnauthorized) {
                openSimOperatorAuth(storageKey, BdSimOperator.ROBI)
            }
            return false
        }

        _simBalanceStates.update { list ->
            list.map {
                if (it.storageKey == storageKey) {
                    it.copy(status = SimBalanceStatus.CHECKING, errorMessage = null, canFallbackToUssd = false)
                } else it
            }
        }

        return when (val result = RobiApiClient.fetchDashboard(session)) {
            is RobiApiResult.Success -> {
                val updatedSession = session.copy(
                    sessionCookie = result.updatedSessionCookie.ifBlank { session.sessionCookie },
                    sessionExpiresAtMs = if (result.sessionExpiresAtMs > 0L) result.sessionExpiresAtMs else session.sessionExpiresAtMs,
                    requiresReauth = false,
                    lastFetchedAtMs = System.currentTimeMillis()
                )
                sessionStore.saveRobiSession(storageKey, updatedSession)
                applyRobiBalanceSummary(storageKey, result.data, session.msisdn, isAutoPostCall)
                true
            }
            is RobiApiResult.Failure -> {
                val updatedCookie = result.updatedSessionCookie.ifBlank { session.sessionCookie }
                val updatedExpiry = if (result.sessionExpiresAtMs > 0L) result.sessionExpiresAtMs else session.sessionExpiresAtMs
                if (result.isUnauthorized) {
                    sessionStore.saveRobiSession(
                        storageKey,
                        session.copy(
                            sessionCookie = updatedCookie,
                            sessionExpiresAtMs = updatedExpiry,
                            requiresReauth = true
                        )
                    )
                    markApiSimLoginRequired(storageKey, result.message)
                    if (openAuthOnUnauthorized) {
                        openSimOperatorAuth(storageKey, BdSimOperator.ROBI)
                    }
                } else {
                    sessionStore.saveRobiSession(
                        storageKey,
                        session.copy(
                            sessionCookie = updatedCookie,
                            sessionExpiresAtMs = updatedExpiry
                        )
                    )
                    _simBalanceStates.update { list ->
                        list.map {
                            if (it.storageKey == storageKey) {
                                it.copy(
                                    status = if (it.hasBalance) SimBalanceStatus.READY else SimBalanceStatus.ERROR,
                                    errorMessage = result.message,
                                    canFallbackToUssd = result.isNetworkError && it.operator.supportsOfflineUssd
                                )
                            } else it
                        }
                    }
                }
                false
            }
        }
    }

    private fun applyRobiBalanceSummary(
        storageKey: String,
        summary: RobiBalanceSummary,
        msisdn: String,
        isAutoPostCall: Boolean
    ) {
        val now = System.currentTimeMillis()
        val existing = sessionStore.getCachedSimBalance(storageKey)
        val plainBalance = summary.plainMainBalanceAmount
            ?: summary.mainBalanceDisplay.takeIf { it.isNotBlank() && it != "—" }
        val formattedMsisdn = msisdn.takeIf { it.isNotBlank() }?.let { RobiBalanceParser.formatMsisdnDisplay(it) }
        val internetDisplay = summary.internetBalanceDisplay.takeIf { it != "—" }
        val voiceDisplay = summary.voiceBalanceDisplay.takeIf { it != "—" }
        val smsDisplay = summary.smsBalanceDisplay.takeIf { it != "—" }
        val extra = summary.extraSummaryLine

        val rawSummaryText = buildString {
            appendLine("MyRobi Account: ${formattedMsisdn ?: "Connected"}")
            appendLine("Main Balance: ${summary.mainBalanceDisplay}")
            if (summary.balanceValidity.isNotBlank()) appendLine("Validity: ${summary.balanceValidity}")
            internetDisplay?.let { appendLine("Internet: $it") }
            voiceDisplay?.let { appendLine("Minutes: $it") }
            smsDisplay?.let { appendLine("SMS: $it") }
            extra?.let { appendLine("Loyalty: $it") }
        }.trim()

        val snapshot = CachedSimBalanceSnapshot(
            operator = BdSimOperator.ROBI,
            balance = plainBalance,
            expiry = summary.balanceValidity.takeIf { it.isNotBlank() },
            minutes = voiceDisplay,
            dataPack = internetDisplay,
            smsPack = smsDisplay,
            extraSummary = extra,
            accountMsisdn = formattedMsisdn,
            packs = emptyList(),
            rawText = rawSummaryText,
            updatedAtMillis = now,
            lastAutoRefreshMillis = if (isAutoPostCall) now else (existing?.lastAutoRefreshMillis ?: 0L)
        )
        sessionStore.setCachedSimBalance(storageKey, snapshot)
        SipForegroundService.refreshNotification()

        _simBalanceStates.update { list ->
            list.map {
                if (it.storageKey == storageKey) {
                    it.copy(
                        balanceAmount = snapshot.balance,
                        expiryDate = snapshot.expiry,
                        minutes = snapshot.minutes,
                        dataPack = snapshot.dataPack,
                        smsPack = snapshot.smsPack,
                        extraSummary = snapshot.extraSummary,
                        accountMsisdn = snapshot.accountMsisdn,
                        packs = emptyList(),
                        isSignedIn = true,
                        canFallbackToUssd = false,
                        rawResponse = snapshot.rawText,
                        status = SimBalanceStatus.READY,
                        errorMessage = null,
                        lastUpdatedMillis = now,
                        lastAutoRefreshMillis = snapshot.lastAutoRefreshMillis
                    )
                } else it
            }
        }
    }

    private suspend fun executeGpBalanceFetch(
        storageKey: String,
        isAutoPostCall: Boolean,
        openAuthOnUnauthorized: Boolean
    ): Boolean {
        val session = sessionStore.getGpSession(storageKey)
        if (session == null || !session.isConnected || session.requiresReauth || session.accessToken.isBlank()) {
            markApiSimLoginRequired(storageKey, "Please sign in with your Grameenphone number.")
            if (openAuthOnUnauthorized) {
                openSimOperatorAuth(storageKey, BdSimOperator.GRAMEENPHONE)
            }
            return false
        }

        _simBalanceStates.update { list ->
            list.map {
                if (it.storageKey == storageKey) {
                    it.copy(status = SimBalanceStatus.CHECKING, errorMessage = null, canFallbackToUssd = false)
                } else it
            }
        }

        return when (val result = GpApiClient.refreshLine(session)) {
            is GpApiResult.Success -> {
                val updated = result.data
                val updatedSession = session.copy(
                    msisdn = updated.normalizedMsisdn.ifBlank { session.msisdn },
                    accessToken = updated.accessToken.ifBlank { session.accessToken },
                    refreshToken = updated.refreshToken.ifBlank { session.refreshToken },
                    sessionCookie = updated.sessionCookie.ifBlank { session.sessionCookie },
                    cachedAccountTitle = updated.summary.accountTitle.ifBlank { session.cachedAccountTitle },
                    cachedConnectionType = updated.summary.connectionType.ifBlank { session.cachedConnectionType },
                    sessionExpiresAtMs = if (updated.sessionExpiresAtMs > 0L) updated.sessionExpiresAtMs else session.sessionExpiresAtMs,
                    requiresReauth = false,
                    lastFetchedAtMs = System.currentTimeMillis()
                )
                sessionStore.saveGpSession(storageKey, updatedSession)
                applyGpBalanceSummary(storageKey, updated.summary, updatedSession.msisdn, isAutoPostCall)
                true
            }
            is GpApiResult.Failure -> {
                val updatedCookie = result.updatedSessionCookie.ifBlank { session.sessionCookie }
                val updatedExpiry = if (result.sessionExpiresAtMs > 0L) result.sessionExpiresAtMs else session.sessionExpiresAtMs
                if (result.isUnauthorized) {
                    sessionStore.saveGpSession(
                        storageKey,
                        session.copy(
                            sessionCookie = updatedCookie,
                            sessionExpiresAtMs = updatedExpiry,
                            requiresReauth = true
                        )
                    )
                    markApiSimLoginRequired(storageKey, result.message)
                    if (openAuthOnUnauthorized) {
                        openSimOperatorAuth(storageKey, BdSimOperator.GRAMEENPHONE)
                    }
                } else {
                    sessionStore.saveGpSession(
                        storageKey,
                        session.copy(
                            sessionCookie = updatedCookie,
                            sessionExpiresAtMs = updatedExpiry
                        )
                    )
                    _simBalanceStates.update { list ->
                        list.map {
                            if (it.storageKey == storageKey) {
                                it.copy(
                                    status = if (it.hasBalance) SimBalanceStatus.READY else SimBalanceStatus.ERROR,
                                    errorMessage = result.message,
                                    canFallbackToUssd = result.isNetworkError && it.operator.supportsOfflineUssd
                                )
                            } else it
                        }
                    }
                }
                false
            }
        }
    }

    private fun applyGpBalanceSummary(
        storageKey: String,
        summary: GpBalanceSummary,
        msisdn: String,
        isAutoPostCall: Boolean
    ) {
        val now = System.currentTimeMillis()
        val existing = sessionStore.getCachedSimBalance(storageKey)
        val plainBalance = summary.plainMainBalanceAmount
            ?: summary.mainBalanceText.takeIf { it.isNotBlank() && it != "—" }
        val formattedMsisdn = msisdn.takeIf { it.isNotBlank() }?.let { GpDashboardParser.formatMsisdnDisplay(it) }
        val internetDisplay = summary.internetAvailable.takeIf { it.isNotBlank() && it != "—" }
        val voiceDisplay = summary.voiceDisplay.takeIf { it.isNotBlank() && it != "—" }
        val smsDisplay = summary.smsDisplay.takeIf { it.isNotBlank() && it != "—" }
        val extra = summary.extraSummaryLine

        val rawSummaryText = buildString {
            appendLine("MyGP Account: ${formattedMsisdn ?: "Connected"}")
            appendLine("Main Balance: ${summary.mainBalanceText}")
            internetDisplay?.let { appendLine("Internet: $it") }
            voiceDisplay?.let { appendLine("Minutes: $it") }
            smsDisplay?.let { appendLine("SMS: $it") }
            extra?.let { appendLine("Account: $it") }
        }.trim()

        val snapshot = CachedSimBalanceSnapshot(
            operator = BdSimOperator.GRAMEENPHONE,
            balance = plainBalance,
            expiry = existing?.takeIf { it.operator == BdSimOperator.GRAMEENPHONE }?.expiry,
            minutes = voiceDisplay,
            dataPack = internetDisplay,
            smsPack = smsDisplay,
            extraSummary = extra,
            accountMsisdn = formattedMsisdn,
            packs = emptyList(),
            rawText = rawSummaryText,
            updatedAtMillis = now,
            lastAutoRefreshMillis = if (isAutoPostCall) now else (existing?.lastAutoRefreshMillis ?: 0L)
        )
        sessionStore.setCachedSimBalance(storageKey, snapshot)
        SipForegroundService.refreshNotification()

        _simBalanceStates.update { list ->
            list.map {
                if (it.storageKey == storageKey) {
                    it.copy(
                        balanceAmount = snapshot.balance,
                        expiryDate = snapshot.expiry,
                        minutes = snapshot.minutes,
                        dataPack = snapshot.dataPack,
                        smsPack = snapshot.smsPack,
                        extraSummary = snapshot.extraSummary,
                        accountMsisdn = snapshot.accountMsisdn,
                        packs = emptyList(),
                        isSignedIn = true,
                        canFallbackToUssd = false,
                        rawResponse = snapshot.rawText,
                        status = SimBalanceStatus.READY,
                        errorMessage = null,
                        lastUpdatedMillis = now,
                        lastAutoRefreshMillis = snapshot.lastAutoRefreshMillis
                    )
                } else it
            }
        }
    }

    private suspend fun executeTeletalkBalanceFetch(
        storageKey: String,
        isAutoPostCall: Boolean,
        openAuthOnUnauthorized: Boolean
    ): Boolean {
        val session = sessionStore.getTeletalkSession(storageKey)
        if (session == null || !session.isConnected) {
            markApiSimLoginRequired(storageKey, "Please sign in to MyTeletalk.")
            if (openAuthOnUnauthorized) {
                openSimOperatorAuth(storageKey, BdSimOperator.TELETALK)
            }
            return false
        }

        _simBalanceStates.update { list ->
            list.map {
                if (it.storageKey == storageKey) {
                    it.copy(status = SimBalanceStatus.CHECKING, errorMessage = null, canFallbackToUssd = false)
                } else it
            }
        }

        return when (val result = TeletalkApiClient.refreshLine(session)) {
            is TeletalkApiResult.Success -> {
                val updated = result.data
                val updatedSession = session.copy(
                    msisdn = updated.normalizedMsisdn.ifBlank { session.msisdn },
                    sessionCookie = updated.sessionCookie.ifBlank { session.sessionCookie },
                    lastFetchedAtMs = System.currentTimeMillis()
                )
                sessionStore.saveTeletalkSession(storageKey, updatedSession)
                applyTeletalkBalanceSummary(storageKey, updated.summary, updatedSession.msisdn, isAutoPostCall)
                true
            }
            is TeletalkApiResult.Failure -> {
                if (result.isUnauthorized) {
                    // Wipe stale cookie & password so user re-enters credentials cleanly
                    sessionStore.saveTeletalkSession(
                        storageKey,
                        session.copy(password = "", sessionCookie = "")
                    )
                    markApiSimLoginRequired(storageKey, result.message)
                    if (openAuthOnUnauthorized) {
                        openSimOperatorAuth(storageKey, BdSimOperator.TELETALK)
                    }
                } else {
                    _simBalanceStates.update { list ->
                        list.map {
                            if (it.storageKey == storageKey) {
                                it.copy(
                                    status = if (it.hasBalance) SimBalanceStatus.READY else SimBalanceStatus.ERROR,
                                    errorMessage = result.message,
                                    canFallbackToUssd = result.isNetworkError && it.operator.supportsOfflineUssd
                                )
                            } else it
                        }
                    }
                }
                false
            }
        }
    }

    private fun applyTeletalkBalanceSummary(
        storageKey: String,
        summary: TeletalkBalanceSummary,
        msisdn: String,
        isAutoPostCall: Boolean
    ) {
        val now = System.currentTimeMillis()
        val existing = sessionStore.getCachedSimBalance(storageKey)
        val plainBalance = summary.plainMainBalanceAmount
        val formattedMsisdn = msisdn.takeIf { it.isNotBlank() }?.let { TeletalkHtmlParser.formatMsisdnDisplay(it) }
        val dataDisplay = summary.cleanRemainingData
        val extra = summary.extraSummaryLine
        val uiPacks = buildList {
            if (dataDisplay != null || summary.cleanDataPackage != null) {
                add(
                    SimBalancePackItem(
                        title = summary.cleanDataPackage ?: "Internet Data",
                        amountText = dataDisplay ?: "Active",
                        subtitle = "",
                        expiryText = summary.cleanDataValidTill.orEmpty()
                    )
                )
            }
        }

        val rawSummaryText = buildString {
            appendLine("MyTeletalk Account: ${formattedMsisdn ?: "Connected"}")
            if (summary.subscriberName.isNotBlank() && !summary.subscriberName.equals("Subscriber", ignoreCase = true)) {
                appendLine("Subscriber: ${summary.subscriberName}")
            }
            appendLine("Main Balance: ${summary.mainBalance}")
            summary.cleanExpiryDate?.let { appendLine("Valid Till: $it") }
            summary.cleanDataPackage?.let { appendLine("Data Pack: $it") }
            dataDisplay?.let { appendLine("Remaining Data: $it") }
            summary.cleanDataValidTill?.let { appendLine("Data Valid Till: $it") }
        }.trim()

        val snapshot = CachedSimBalanceSnapshot(
            operator = BdSimOperator.TELETALK,
            balance = plainBalance,
            expiry = summary.cleanExpiryDate,
            minutes = null,
            dataPack = dataDisplay,
            smsPack = null,
            extraSummary = extra,
            accountMsisdn = formattedMsisdn,
            packs = uiPacks,
            rawText = rawSummaryText,
            updatedAtMillis = now,
            lastAutoRefreshMillis = if (isAutoPostCall) now else (existing?.lastAutoRefreshMillis ?: 0L)
        )
        sessionStore.setCachedSimBalance(storageKey, snapshot)
        SipForegroundService.refreshNotification()

        _simBalanceStates.update { list ->
            list.map {
                if (it.storageKey == storageKey) {
                    it.copy(
                        balanceAmount = snapshot.balance,
                        expiryDate = snapshot.expiry,
                        minutes = snapshot.minutes,
                        dataPack = snapshot.dataPack,
                        smsPack = snapshot.smsPack,
                        extraSummary = snapshot.extraSummary,
                        accountMsisdn = snapshot.accountMsisdn,
                        packs = snapshot.packs,
                        isSignedIn = true,
                        canFallbackToUssd = false,
                        rawResponse = snapshot.rawText,
                        status = SimBalanceStatus.READY,
                        errorMessage = null,
                        lastUpdatedMillis = now,
                        lastAutoRefreshMillis = snapshot.lastAutoRefreshMillis
                    )
                } else it
            }
        }
    }

    private fun markApiSimLoginRequired(storageKey: String, message: String?) {
        _simBalanceStates.update { list ->
            list.map {
                if (it.storageKey == storageKey) {
                    it.copy(
                        isSignedIn = false,
                        canFallbackToUssd = false,
                        status = SimBalanceStatus.LOGIN_REQUIRED,
                        errorMessage = message
                    )
                } else it
            }
        }
    }

    private suspend fun executeSimUssdCheck(
        storageKey: String,
        isAutoPostCall: Boolean,
        forceOneShotUssd: Boolean = false
    ) {
        val current = _simBalanceStates.value.firstOrNull { it.storageKey == storageKey } ?: return
        if (!current.operator.isSupportedForCheck || current.operator.isUnderDevelopment) return
        if (!current.operator.supportsOfflineUssd) return
        if (!forceOneShotUssd && current.effectiveCheckMethod != SimBalanceCheckMethod.USSD) return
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
                val existingParsed = existingSnapshot?.takeIf { it.operator == current.operator }?.let {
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
                    smsPack = merged.smsPack ?: existingSnapshot?.takeIf { it.operator == current.operator }?.smsPack,
                    extraSummary = existingSnapshot?.takeIf { it.operator == current.operator }?.extraSummary,
                    accountMsisdn = existingSnapshot?.takeIf { it.operator == current.operator }?.accountMsisdn,
                    packs = existingSnapshot?.takeIf { it.operator == current.operator }?.packs.orEmpty(),
                    rawText = outcome.responseText,
                    updatedAtMillis = now,
                    lastAutoRefreshMillis = if (isAutoPostCall) now else (existingSnapshot?.lastAutoRefreshMillis ?: 0L)
                )
                sessionStore.setCachedSimBalance(storageKey, snapshot)
        SipForegroundService.refreshNotification()
                val smsNoticeOnly = parsed.balance == null && outcome.responseText.contains("sms", ignoreCase = true)
                _simBalanceStates.update { list ->
                    list.map {
                        if (it.storageKey == storageKey) {
                            it.copy(
                                balanceAmount = merged.balance,
                                expiryDate = merged.expiry,
                                minutes = merged.minutes,
                                dataPack = merged.dataPack,
                                smsPack = snapshot.smsPack,
                                canFallbackToUssd = false,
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
                                status = when {
                                    outcome.missingPermissions -> SimBalanceStatus.PERMISSION_REQUIRED
                                    it.hasBalance -> SimBalanceStatus.READY
                                    else -> SimBalanceStatus.ERROR
                                },
                                errorMessage = outcome.reason
                            )
                        } else it
                    }
                }
            }
        }
    }

    private suspend fun executeInteractiveAccessibilityUssdCheck(
        storageKey: String,
        forceOneShotUssd: Boolean = false
    ) {
        val current = _simBalanceStates.value.firstOrNull { it.storageKey == storageKey } ?: return
        val effectiveMode = if (forceOneShotUssd) SimBalanceMode.OFFLINE_USSD else current.balanceMode
        if (!SimBalancePolicy.usesInteractiveAccessibilityUssd(current.operator, effectiveMode)) return
        if (current.subscriptionId <= 0) return
        if (!simUssdClient.hasRequiredUssdPermissions()) {
            _simBalanceStates.update { list ->
                list.map {
                    if (it.storageKey == storageKey) {
                        it.copy(
                            status = SimBalanceStatus.PERMISSION_REQUIRED,
                            errorMessage = "Phone permission required"
                        )
                    } else it
                }
            }
            return
        }

        val freshSims = TelecomHelper.getActiveSims(appContext)
        val targetSim = freshSims.firstOrNull { SimBalancePolicy.storageKey(it) == storageKey }
            ?: _activeSims.value.firstOrNull { SimBalancePolicy.storageKey(it) == storageKey }

        if (targetSim == null) {
            _simBalanceStates.update { list ->
                list.map {
                    if (it.storageKey == storageKey) {
                        it.copy(
                            status = if (it.hasBalance) SimBalanceStatus.READY else SimBalanceStatus.ERROR,
                            errorMessage = appContext.getString(
                                R.string.ussd_sim_unavailable,
                                current.operator.displayName
                            )
                        )
                    } else it
                }
            }
            return
        }

        val armOutcome = AirtelUssdSessionCoordinator.armSession(
            storageKey = storageKey,
            subscriptionId = targetSim.subscriptionId,
            slotIndex = targetSim.slotIndex,
            operator = current.operator
        )
        val armed = when (armOutcome) {
            is AirtelArmOutcome.Busy -> {
                _messages.emit(
                    appContext.getString(
                        R.string.ussd_busy_other_sim,
                        armOutcome.activeSession.slotIndex,
                        armOutcome.activeSession.operator.displayName
                    )
                )
                return
            }
            is AirtelArmOutcome.Armed -> armOutcome
        }

        _simBalanceStates.update { list ->
            list.map {
                if (it.storageKey == storageKey) {
                    it.copy(status = SimBalanceStatus.CHECKING, errorMessage = null)
                } else it
            }
        }

        val dialed = AirtelUssdSessionCoordinator.dialInteractiveUssdForSim(
            context = appContext,
            ussdCode = current.operator.balanceUssd,
            simInfo = targetSim,
            totalActiveSims = freshSims.size.coerceAtLeast(_activeSims.value.size)
        )
        if (!dialed) {
            AirtelUssdSessionCoordinator.cancelSession(
                token = armed.session.token,
                reason = "Unable to dial ${current.operator.balanceUssd}"
            )
            val errMsg = if (freshSims.size > 1 && targetSim.phoneAccountHandle == null) {
                appContext.getString(
                    R.string.ussd_ambiguous_sim_error,
                    targetSim.slotIndex,
                    current.operator.balanceUssd
                )
            } else {
                appContext.getString(
                    R.string.ussd_dial_failed,
                    current.operator.displayName,
                    current.operator.balanceUssd
                )
            }
            _simBalanceStates.update { list ->
                list.map {
                    if (it.storageKey == storageKey) {
                        it.copy(
                            status = if (it.hasBalance) SimBalanceStatus.READY else SimBalanceStatus.ERROR,
                            errorMessage = errMsg
                        )
                    } else it
                }
            }
            return
        }

        val result = AirtelUssdSessionCoordinator.awaitResult(
            session = armed.session,
            deferred = armed.deferred
        )

        when (result) {
            is AirtelUssdResult.Success -> {
                val stillMatching = _simBalanceStates.value.firstOrNull {
                    it.storageKey == storageKey &&
                        it.operator == armed.session.operator &&
                        it.subscriptionId == result.subscriptionId
                } ?: return

                val now = System.currentTimeMillis()
                val existingSnapshot = sessionStore.getCachedSimBalance(storageKey)
                val existingParsed = existingSnapshot?.takeIf { it.operator == stillMatching.operator }?.let {
                    ParsedSimBalanceInfo(
                        balance = it.balance,
                        expiry = it.expiry,
                        minutes = it.minutes,
                        dataPack = it.dataPack,
                        smsPack = it.smsPack,
                        rawText = it.rawText
                    )
                }
                val merged = SimBalanceParser.merge(existingParsed, result.parsed, isSmsUpdate = false)
                val snapshot = CachedSimBalanceSnapshot(
                    operator = stillMatching.operator,
                    balance = merged.balance,
                    expiry = merged.expiry,
                    minutes = merged.minutes,
                    dataPack = merged.dataPack,
                    smsPack = merged.smsPack,
                    extraSummary = existingSnapshot?.takeIf { it.operator == stillMatching.operator }?.extraSummary,
                    accountMsisdn = existingSnapshot?.takeIf { it.operator == stillMatching.operator }?.accountMsisdn,
                    packs = existingSnapshot?.takeIf { it.operator == stillMatching.operator }?.packs.orEmpty(),
                    rawText = result.rawText,
                    updatedAtMillis = now,
                    lastAutoRefreshMillis = existingSnapshot?.lastAutoRefreshMillis ?: 0L
                )
                sessionStore.setCachedSimBalance(storageKey, snapshot)
                SipForegroundService.refreshNotification()
                _simBalanceStates.update { list ->
                    list.map {
                        if (it.storageKey == storageKey && it.operator == stillMatching.operator) {
                            it.copy(
                                balanceAmount = merged.balance,
                                expiryDate = merged.expiry,
                                minutes = merged.minutes,
                                dataPack = merged.dataPack,
                                smsPack = merged.smsPack,
                                canFallbackToUssd = false,
                                rawResponse = result.rawText,
                                status = if (merged.hasAnyField) SimBalanceStatus.READY else SimBalanceStatus.ERROR,
                                errorMessage = if (merged.hasAnyField) {
                                    null
                                } else {
                                    "Could not parse ${stillMatching.operator.displayName} balance reply"
                                },
                                lastUpdatedMillis = now,
                                lastAutoRefreshMillis = snapshot.lastAutoRefreshMillis
                            )
                        } else it
                    }
                }
            }

            is AirtelUssdResult.Failure -> {
                if (result.canceledBySimChange) return
                _simBalanceStates.update { list ->
                    list.map {
                        if (it.storageKey == storageKey) {
                            it.copy(
                                status = if (it.hasBalance) SimBalanceStatus.READY else SimBalanceStatus.ERROR,
                                errorMessage = result.reason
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
            val signedInForApi = if (target.isOnlineApiMode) {
                isApiSessionSignedIn(target.storageKey, target.operator, target.balanceMode)
            } else {
                true
            }
            if (SimBalancePolicy.canAutoRefreshPostCall(
                    enabled = _simBalanceEnabled.value,
                    operator = target.operator,
                    lastAutoRefreshMillis = target.lastAutoRefreshMillis,
                    nowMillis = now,
                    hasActiveCall = hasActiveCall(),
                    isSignedInForApi = signedInForApi,
                    balanceMode = target.balanceMode
                )
            ) {
                when (target.effectiveCheckMethod) {
                    SimBalanceCheckMethod.USSD ->
                        executeSimUssdCheck(target.storageKey, isAutoPostCall = true)
                    SimBalanceCheckMethod.MYBL_API ->
                        executeMyBlBalanceFetch(target.storageKey, isAutoPostCall = true, openAuthOnUnauthorized = false)
                    SimBalanceCheckMethod.CIRKLE_API ->
                        executeCirkleBalanceFetch(target.storageKey, isAutoPostCall = true, openAuthOnUnauthorized = false)
                    SimBalanceCheckMethod.ROBI_API ->
                        executeRobiBalanceFetch(target.storageKey, isAutoPostCall = true, openAuthOnUnauthorized = false)
                    SimBalanceCheckMethod.GP_API ->
                        executeGpBalanceFetch(target.storageKey, isAutoPostCall = true, openAuthOnUnauthorized = false)
                    SimBalanceCheckMethod.TELETALK_API ->
                        executeTeletalkBalanceFetch(target.storageKey, isAutoPostCall = true, openAuthOnUnauthorized = false)
                    SimBalanceCheckMethod.NONE -> Unit
                }
            }
        }
    }

    private fun syncSimBalanceStatesWithActiveSims(sims: List<TelecomSimInfo>) {
        val previousStates = _simBalanceStates.value
        val previousActiveKeys = previousStates.mapTo(LinkedHashSet()) { it.storageKey }
        val previousRuntimeOperators = previousStates.associate { it.storageKey to it.operator }

        val storedOperators = sessionStore.getSimOperatorSelections()
        val storedModes = sessionStore.getSimBalanceModes()
        val reconciliation = SimSwapReconciler.reconcile(
            previousActiveKeys = previousActiveKeys,
            previousRuntimeOperators = previousRuntimeOperators,
            storedOperators = storedOperators,
            savedModes = storedModes,
            currentSims = sims
        )

        if (reconciliation.storedOperatorsModified) {
            sessionStore.saveSimOperatorSelections(reconciliation.updatedStoredOperators)
        }
        if (reconciliation.modesModified) {
            sessionStore.saveSimBalanceModes(reconciliation.updatedSavedModes)
        }
        reconciliation.operatorChangedKeys.forEach { changedKey ->
            clearAllCarrierDataForStorageKey(changedKey)
        }

        // Immediately disarm any armed Airtel *1# check and close modals for removed/swapped SIMs
        val invalidatedKeys = reconciliation.removedKeys + reconciliation.operatorChangedKeys
        AirtelUssdSessionCoordinator.cancelIfSimRemovedOrChanged(
            activeStorageKeys = reconciliation.activeStorageKeys,
            operatorChangedKeys = reconciliation.operatorChangedKeys
        )
        if (invalidatedKeys.isNotEmpty()) {
            if (_simBalanceDetailKey.value in invalidatedKeys) {
                _simBalanceDetailKey.value = null
            }
            if (_airtelAccessibilityConsentKey.value in invalidatedKeys) {
                _airtelAccessibilityConsentKey.value = null
            }
            if (_simOperatorAuthState.value?.storageKey in invalidatedKeys) {
                _simOperatorAuthState.value = null
            }
            if (pendingSimOperatorAuthQueue.isNotEmpty()) {
                val remaining = pendingSimOperatorAuthQueue.filterNot { (k, _) -> k in invalidatedKeys }
                pendingSimOperatorAuthQueue.clear()
                remaining.forEach { pendingSimOperatorAuthQueue.addLast(it) }
            }
        }

        // Keep carrier setup dialog synchronized if SIMs are swapped while it is open
        if (_simBalanceSetupStep.value == SimBalanceSetupStep.CARRIER_PICKER) {
            val refreshedDraftOps = LinkedHashMap<String, BdSimOperator>()
            val refreshedDraftModes = LinkedHashMap<String, SimBalanceMode>()
            val currentDraftModes = _simModeDrafts.value
            sims.forEach { sim ->
                val key = SimBalancePolicy.storageKey(sim)
                val op = BdSimOperator.detect(sim)
                refreshedDraftOps[key] = op
                val preferredMode = if (key in reconciliation.operatorChangedKeys) {
                    op.defaultBalanceMode
                } else {
                    currentDraftModes[key] ?: reconciliation.updatedSavedModes[key]
                }
                refreshedDraftModes[key] = op.effectiveMode(preferredMode)
            }
            _simOperatorDrafts.value = refreshedDraftOps
            _simModeDrafts.value = refreshedDraftModes
        }

        // Live & launch SIM change detection (ignores transient empty radio frames)
        if (_uiState.value.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP &&
            _uiState.value.isLoggedIn
        ) {
            val evaluation = SimChangeDetector.evaluate(
                hasBaseline = sessionStore.hasKnownSimBaseline(),
                knownSimOperators = sessionStore.getKnownSimOperators(),
                legacyStoredOperators = storedOperators,
                currentSims = sims
            )
            if (evaluation.seedBaselineToSave != null) {
                sessionStore.saveKnownSimOperators(evaluation.seedBaselineToSave)
                _pendingSimChangePrompt.value = null
            } else if (SimChangeDetector.buildSnapshotMap(sims).isNotEmpty()) {
                _pendingSimChangePrompt.value = evaluation.prompt
            } else if (sims.isEmpty()) {
                _pendingSimChangePrompt.value = null
            }
        } else {
            _pendingSimChangePrompt.value = null
        }

        if (_uiState.value.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP ||
            !_simBalanceEnabled.value ||
            sims.isEmpty()
        ) {
            _simBalanceStates.value = emptyList()
            return
        }
        val savedModes = reconciliation.updatedSavedModes
        val prevByKey = previousStates.associateBy { it.storageKey }
        val next = sims.map { sim ->
            val key = SimBalancePolicy.storageKey(sim)
            val operator = BdSimOperator.detect(sim)
            val mode = operator.effectiveMode(savedModes[key])
            val isOnlineMode = operator.resolveCheckMethod(mode).isOnlineApi
            val cached = if (operator.isUnderDevelopment) null else sessionStore.getCachedSimBalance(key)?.takeIf { it.operator == operator }
            val prev = if (operator.isUnderDevelopment) null else prevByKey[key]?.takeIf { it.operator == operator }
            val modeChanged = prev != null && prev.balanceMode != mode
            val signedInApi = if (isOnlineMode) isApiSessionSignedIn(key, operator, mode) else false
            val initialStatus = when {
                operator.isUnderDevelopment -> SimBalanceStatus.UNDER_DEVELOPMENT
                !operator.isSupportedForCheck -> SimBalanceStatus.IDLE
                !modeChanged && prev?.status == SimBalanceStatus.CHECKING -> prev.status
                isOnlineMode && !signedInApi -> SimBalanceStatus.LOGIN_REQUIRED
                cached?.balance != null || prev?.balanceAmount != null -> SimBalanceStatus.READY
                else -> if (modeChanged) SimBalanceStatus.IDLE else (prev?.status ?: SimBalanceStatus.IDLE)
            }
            SimBalanceUiState(
                storageKey = key,
                subscriptionId = sim.subscriptionId,
                slotIndex = sim.slotIndex,
                carrierLabel = sim.carrierName.ifBlank { sim.displayName }.ifBlank { "SIM ${sim.slotIndex}" },
                operator = operator,
                balanceMode = mode,
                balanceAmount = prev?.balanceAmount ?: cached?.balance,
                expiryDate = prev?.expiryDate ?: cached?.expiry,
                minutes = prev?.minutes ?: cached?.minutes,
                dataPack = prev?.dataPack ?: cached?.dataPack,
                smsPack = prev?.smsPack ?: cached?.smsPack,
                extraSummary = prev?.extraSummary ?: cached?.extraSummary,
                accountMsisdn = if (isOnlineMode) {
                    prev?.accountMsisdn ?: cached?.accountMsisdn ?: savedApiMsisdn(key, operator, mode)
                } else {
                    cached?.accountMsisdn
                },
                packs = prev?.packs?.takeIf { it.isNotEmpty() } ?: cached?.packs.orEmpty(),
                isSignedIn = signedInApi,
                canFallbackToUssd = if (isOnlineMode && !modeChanged) (prev?.canFallbackToUssd ?: false) else false,
                rawResponse = prev?.rawResponse?.ifBlank { cached?.rawText.orEmpty() } ?: cached?.rawText.orEmpty(),
                status = initialStatus,
                errorMessage = if (operator.isUnderDevelopment || modeChanged) null else prev?.errorMessage,
                lastUpdatedMillis = maxOf(prev?.lastUpdatedMillis ?: 0L, cached?.updatedAtMillis ?: 0L),
                lastAutoRefreshMillis = maxOf(prev?.lastAutoRefreshMillis ?: 0L, cached?.lastAutoRefreshMillis ?: 0L)
            )
        }
        _simBalanceStates.value = next
        SipForegroundService.refreshNotification()
    }

    private fun clearAllCarrierDataForStorageKey(storageKey: String) {
        sessionStore.clearCachedSimBalance(storageKey)
        SipForegroundService.refreshNotification()
        sessionStore.clearMyBlSession(storageKey)
        sessionStore.clearCirkleSession(storageKey)
        sessionStore.clearRobiSession(storageKey)
        sessionStore.clearGpSession(storageKey)
        sessionStore.clearTeletalkSession(storageKey)
    }

    private fun cancelAllSimBalanceWork() {
        simPostCallBalanceJob?.cancel()
        simUssdBatchJob?.cancel()
        airtelUssdJob?.cancel()
        AirtelUssdSessionCoordinator.cancelAll()
    }

    // --- Truecaller-style Caller ID & Spam Protection ---

    fun refreshCallScreeningRoleState() {
        val supported = DeviceCapabilities.supportsCallScreeningRole(appContext)
        val isDefault = DeviceCapabilities.isDefaultCallScreeningApp(appContext)
        _uiState.update {
            it.copy(
                supportsCallScreeningRole = supported,
                isDefaultCallScreeningApp = isDefault
            )
        }
    }

    fun selectCallerIdCountry(iso: String, dialingCode: Int) {
        callerIdRepository.setCountrySelection(iso, dialingCode)
    }

    private var lastCallerIdLookupQuery: String = ""

    fun requestCallerIdOtp(phoneNumber: String, iso: String, dialingCode: Int) {
        viewModelScope.launch {
            _callerIdOtpStage.value = CallerIdOtpStage.SendingOtp
            val result = withContext(Dispatchers.IO) {
                callerIdRepository.requestOtp(phoneNumber, iso, dialingCode)
            }
            when (result) {
                is CallerIdOtpSendResult.Sent -> {
                    _callerIdOtpStage.value = CallerIdOtpStage.OtpSent(
                        method = result.method,
                        parsedPhoneNumber = result.parsedPhoneNumber,
                        message = appContext.getString(R.string.caller_id_otp_sent_message)
                    )
                    _messages.emit(appContext.getString(R.string.caller_id_otp_sent_message))
                }
                is CallerIdOtpSendResult.AlreadyLoggedIn -> {
                    _callerIdOtpStage.value = CallerIdOtpStage.Idle
                    _messages.emit(appContext.getString(R.string.caller_id_signed_in_toast))
                }
                is CallerIdOtpSendResult.UpgradeRequired -> {
                    _callerIdOtpStage.value = CallerIdOtpStage.Error(result.message)
                    _messages.emit(result.message)
                }
                is CallerIdOtpSendResult.Failure -> {
                    _callerIdOtpStage.value = CallerIdOtpStage.Error(result.message)
                    _messages.emit(result.message)
                }
            }
        }
    }

    fun verifyCallerIdOtp(otpCode: String) {
        viewModelScope.launch {
            _callerIdOtpStage.value = CallerIdOtpStage.VerifyingOtp
            val result = withContext(Dispatchers.IO) {
                callerIdRepository.verifyOtp(otpCode)
            }
            when (result) {
                is CallerIdOtpVerifyResult.Verified -> {
                    _callerIdOtpStage.value = CallerIdOtpStage.Idle
                    _messages.emit(appContext.getString(R.string.caller_id_signed_in_toast))
                }
                is CallerIdOtpVerifyResult.UpgradeRequired -> {
                    _callerIdOtpStage.value = CallerIdOtpStage.Error(result.message)
                    _messages.emit(result.message)
                }
                is CallerIdOtpVerifyResult.Failure -> {
                    _callerIdOtpStage.value = CallerIdOtpStage.OtpSent(message = result.message)
                    _messages.emit(result.message)
                }
            }
        }
    }

    fun signInCallerIdWithManualToken(rawToken: String): String? {
        val result = callerIdRepository.signInWithManualToken(rawToken)
        return result.fold(
            onSuccess = {
                _callerIdOtpStage.value = CallerIdOtpStage.Idle
                _callerIdLookupState.value = CallerIdLookupState.Idle
                viewModelScope.launch {
                    _messages.emit(appContext.getString(R.string.caller_id_token_signed_in_toast))
                }
                null
            },
            onFailure = { err ->
                err.message ?: appContext.getString(R.string.caller_id_token_invalid_error)
            }
        )
    }

    fun saveCallerIdClientConfig(
        onboardingVersion: String,
        searchVersion: String,
        androidOsVersion: String
    ): String? {
        val error = callerIdRepository.saveClientConfig(
            onboardingVersion = onboardingVersion,
            searchVersion = searchVersion,
            androidOsVersion = androidOsVersion
        )
        if (error == null) {
            if (_callerIdLookupState.value is CallerIdLookupState.Error) {
                _callerIdLookupState.value = CallerIdLookupState.Idle
            }
            if (_callerIdOtpStage.value is CallerIdOtpStage.Error) {
                _callerIdOtpStage.value = CallerIdOtpStage.Idle
            }
            viewModelScope.launch {
                _messages.emit(appContext.getString(R.string.caller_id_client_version_saved_toast))
            }
        }
        return error
    }

    fun resetCallerIdClientConfig() {
        callerIdRepository.resetClientConfig()
        if (_callerIdLookupState.value is CallerIdLookupState.Error) {
            _callerIdLookupState.value = CallerIdLookupState.Idle
        }
        if (_callerIdOtpStage.value is CallerIdOtpStage.Error) {
            _callerIdOtpStage.value = CallerIdOtpStage.Idle
        }
        viewModelScope.launch {
            _messages.emit(appContext.getString(R.string.caller_id_client_version_reset_toast))
        }
    }

    fun retryCallerIdAfterUpgradePause() {
        callerIdRepository.clearUpgradePause()
        val lastQuery = lastCallerIdLookupQuery
        if (lastQuery.isNotBlank() && callerIdRepository.sessionState.value.isLoggedIn) {
            lookupCallerIdManual(lastQuery, forceRefresh = true)
        } else {
            _callerIdLookupState.value = CallerIdLookupState.Idle
            viewModelScope.launch {
                _messages.emit(appContext.getString(R.string.caller_id_upgrade_retry_cleared_toast))
            }
        }
    }

    fun signOutCallerId() {
        callerIdRepository.signOut()
        _callerIdOtpStage.value = CallerIdOtpStage.Idle
        _callerIdLookupState.value = CallerIdLookupState.Idle
        viewModelScope.launch {
            _messages.emit(appContext.getString(R.string.caller_id_signed_out_toast))
        }
    }

    fun setCallerIdAutoLookup(enabled: Boolean) {
        callerIdRepository.setAutoLookupEnabled(enabled)
    }

    fun setSpamHandlingMode(mode: SpamHandlingMode) {
        callerIdRepository.setSpamHandlingMode(mode)
    }

    fun lookupCallerIdManual(query: String, forceRefresh: Boolean = false) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _callerIdLookupState.value = CallerIdLookupState.Error(
                appContext.getString(R.string.caller_id_invalid_number_error)
            )
            return
        }
        lastCallerIdLookupQuery = trimmed
        viewModelScope.launch {
            _callerIdLookupState.value = CallerIdLookupState.Loading(trimmed)
            val result = withContext(Dispatchers.IO) {
                callerIdRepository.lookupWithCache(
                    rawHandle = trimmed,
                    forceRefresh = forceRefresh,
                    fastScreeningBudget = false
                )
            }
            _callerIdLookupState.value = when (result) {
                is CallerIdRepository.CallerIdLookupResult.Success -> {
                    CallerIdLookupState.Result(entry = result.entry, fromCache = result.fromCache)
                }
                is CallerIdRepository.CallerIdLookupResult.NotFound -> {
                    CallerIdLookupState.NotFound(query = trimmed, message = result.message)
                }
                is CallerIdRepository.CallerIdLookupResult.UpgradeRequired -> {
                    CallerIdLookupState.Error(result.message)
                }
                is CallerIdRepository.CallerIdLookupResult.Error -> {
                    CallerIdLookupState.Error(result.message)
                }
            }
        }
    }

    fun lookupCallerIdForCallDetail(number: String, forceRefresh: Boolean = false) {
        val trimmed = number.trim()
        if (trimmed.isEmpty() || _isCallDetailCallerIdLoading.value) return
        viewModelScope.launch {
            _isCallDetailCallerIdLoading.value = true
            try {
                val result = withContext(Dispatchers.IO) {
                    callerIdRepository.lookupWithCache(
                        rawHandle = trimmed,
                        forceRefresh = forceRefresh,
                        fastScreeningBudget = false
                    )
                }
                when (result) {
                    is CallerIdRepository.CallerIdLookupResult.Success -> {
                        val prefix = if (result.entry.isSpam) "Suspected Spam: " else "Caller ID: "
                        _messages.emit("$prefix${result.entry.callerName}")
                    }
                    is CallerIdRepository.CallerIdLookupResult.NotFound -> {
                        _messages.emit(result.message)
                    }
                    is CallerIdRepository.CallerIdLookupResult.UpgradeRequired -> {
                        _messages.emit(result.message)
                    }
                    is CallerIdRepository.CallerIdLookupResult.Error -> {
                        _messages.emit(result.message)
                    }
                }
            } finally {
                _isCallDetailCallerIdLoading.value = false
            }
        }
    }

    fun prefetchUnknownRecents(visibleHandles: List<String>) {
        if (!CALLER_ID_FEATURE_ENABLED) return
        val session = callerIdRepository.sessionState.value
        if (!session.isLoggedIn || !session.autoLookupEnabled || session.isUpgradeRequiredPaused || visibleHandles.isEmpty()) return
        val currentContacts = contacts.value
        val candidates = CallerIdRepository.selectHandlesForPrefetch(
            visibleHandles = visibleHandles,
            countryIso = session.countryIso,
            isLoggedIn = session.isLoggedIn,
            autoLookupEnabled = session.autoLookupEnabled,
            includeSavedContacts = true,
            isContact = { handle ->
                currentContacts.any { c ->
                    c.phoneNumbers.any { DialerRepository.numbersMatch(it.number, handle) } ||
                        DialerRepository.numbersMatch(c.phoneNumber, handle)
                }
            },
            isFreshlyCached = { handle -> callerIdRepository.isFreshlyCachedSync(handle) },
            isRecentlyAttempted = { handle -> callerIdRepository.isRecentlyAttemptedInSession(handle) }
        ).take(4)
        if (candidates.isEmpty()) return

        recentsPrefetchJob?.cancel()
        recentsPrefetchJob = viewModelScope.launch(Dispatchers.IO) {
            for ((index, handle) in candidates.withIndex()) {
                val latestSession = callerIdRepository.sessionState.value
                if (!latestSession.isLoggedIn || !latestSession.autoLookupEnabled || latestSession.isUpgradeRequiredPaused) break
                callerIdRepository.lookupForCall(
                    rawHandle = handle,
                    fastScreeningBudget = false
                )
                if (index < candidates.lastIndex) {
                    delay(1_200L)
                }
            }
        }
    }

    fun deleteCallerIdCacheEntry(normalizedKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            callerIdRepository.deleteCachedEntry(normalizedKey)
        }
    }

    fun clearCallerIdCache() {
        viewModelScope.launch(Dispatchers.IO) {
            callerIdRepository.clearCache()
            withContext(Dispatchers.Main) {
                _callerIdLookupState.value = CallerIdLookupState.Idle
                _messages.emit(appContext.getString(R.string.caller_id_cache_cleared_toast))
            }
        }
    }

    // ============================================================================================
    // Encrypted Backup & Restore
    // ============================================================================================

    fun setBackupCategoryCallLogs(checked: Boolean) {
        _backupUiState.update { state ->
            state.copy(
                categories = state.categories.copy(callLogs = checked),
                errorMessage = null
            )
        }
    }

    fun setBackupCategorySipAccounts(checked: Boolean) {
        _backupUiState.update { state ->
            state.copy(
                categories = state.categories.copy(sipAccounts = checked),
                errorMessage = null
            )
        }
    }

    fun setBackupCategoryAppSettings(checked: Boolean) {
        _backupUiState.update { state ->
            state.copy(
                categories = state.categories.copy(appSettings = checked),
                errorMessage = null
            )
        }
    }

    fun updateBackupBaseName(name: String) {
        _backupUiState.update { it.copy(baseNameInput = name, errorMessage = null) }
    }

    fun setBackupCustomFolder(treeUri: Uri) {
        val label = BackupStorageGateway.resolveTreeFolderLabel(appContext, treeUri)
        val config = backupRepository.saveCustomLocation(treeUri, label)
        _backupUiState.update {
            it.copy(
                locationConfig = config,
                customFolderWarning = null,
                errorMessage = null
            )
        }
        refreshPreviousBackups()
    }

    fun resetBackupFolderToDefault() {
        val config = backupRepository.resetLocationToDefault()
        _backupUiState.update {
            it.copy(
                locationConfig = config,
                customFolderWarning = null,
                errorMessage = null
            )
        }
        refreshPreviousBackups()
    }

    fun refreshPreviousBackups() {
        viewModelScope.launch {
            _backupUiState.update { it.copy(isLoadingList = true) }
            val result = backupRepository.listPreviousBackups()
            when (result) {
                is BackupListResult.Success -> {
                    _backupUiState.update {
                        it.copy(
                            previousBackups = result.entries,
                            isLoadingList = false,
                            customFolderWarning = result.customFolderWarning
                        )
                    }
                }
            }
        }
    }

    fun requestCreateBackup() {
        val state = _backupUiState.value
        if (!state.categories.hasAnySelected) {
            val msg = appContext.getString(R.string.backup_select_one_category_error)
            _backupUiState.update { it.copy(errorMessage = msg) }
            viewModelScope.launch { _messages.emit(msg) }
            return
        }
        _backupUiState.update {
            it.copy(
                showCreatePasswordDialog = true,
                errorMessage = null
            )
        }
    }

    fun dismissCreateBackupPasswordDialog() {
        if (_backupUiState.value.isBusy) return
        _backupUiState.update { it.copy(showCreatePasswordDialog = false) }
    }

    fun submitCreateBackupPassword(password: String) {
        performBackupWrite(password)
    }

    fun retryPendingBackupAfterStoragePermission(password: String) {
        performBackupWrite(password)
    }

    private fun performBackupWrite(password: String) {
        val snapshot = _backupUiState.value
        if (snapshot.isBusy) return
        if (!snapshot.categories.hasAnySelected) return
        viewModelScope.launch {
            _backupUiState.update { it.copy(isBusy = true, errorMessage = null) }
            when (
                val result = backupRepository.createAndSaveBackup(
                    categories = snapshot.categories,
                    baseName = snapshot.baseNameInput,
                    password = password
                )
            ) {
                is BackupWriteResult.Success -> {
                    _backupUiState.update {
                        it.copy(
                            isBusy = false,
                            showCreatePasswordDialog = false,
                            baseNameInput = BackupFileNameFormatter.sanitizeBaseName(snapshot.baseNameInput),
                            customFolderWarning = null,
                            errorMessage = null
                        )
                    }
                    refreshPreviousBackups()
                    _messages.emit(
                        appContext.getString(R.string.backup_saved_toast, result.entry.fileName)
                    )
                }

                BackupWriteResult.LegacyStoragePermissionRequired -> {
                    _backupUiState.update {
                        it.copy(
                            isBusy = false,
                            showCreatePasswordDialog = false
                        )
                    }
                    _requestLegacyBackupStoragePermission.tryEmit(password)
                }

                is BackupWriteResult.CustomFolderUnavailable -> {
                    _backupUiState.update {
                        it.copy(
                            isBusy = false,
                            showCreatePasswordDialog = false,
                            customFolderWarning = result.reason,
                            errorMessage = result.reason
                        )
                    }
                    _messages.emit(result.reason)
                }

                is BackupWriteResult.Failure -> {
                    _backupUiState.update {
                        it.copy(
                            isBusy = false,
                            showCreatePasswordDialog = false,
                            errorMessage = result.reason
                        )
                    }
                    _messages.emit(result.reason)
                }
            }
        }
    }

    fun requestRestoreBackup(entry: BackupFileEntry) {
        if (entry.isCorruptOrUnsupported) {
            val msg = "This backup file cannot be read or is corrupted"
            _backupUiState.update { it.copy(errorMessage = msg) }
            viewModelScope.launch { _messages.emit(msg) }
            return
        }
        _backupUiState.update {
            it.copy(
                pendingUnlockTarget = entry,
                unlockErrorMessage = null,
                errorMessage = null
            )
        }
    }

    fun inspectExternalBackupUri(uri: Uri) {
        viewModelScope.launch {
            _backupUiState.update { it.copy(isBusy = true, errorMessage = null) }
            val entry = backupRepository.inspectPickedBackupFile(uri)
            _backupUiState.update { it.copy(isBusy = false) }
            if (entry.isCorruptOrUnsupported) {
                val msg = "Selected file is not a valid CLros .backup archive"
                _backupUiState.update { it.copy(errorMessage = msg) }
                _messages.emit(msg)
            } else {
                _backupUiState.update {
                    it.copy(
                        pendingUnlockTarget = entry,
                        unlockErrorMessage = null
                    )
                }
            }
        }
    }

    fun dismissUnlockBackupDialog() {
        if (_backupUiState.value.isBusy) return
        _backupUiState.update {
            it.copy(
                pendingUnlockTarget = null,
                unlockErrorMessage = null
            )
        }
    }

    fun submitUnlockBackupPassword(password: String) {
        val target = _backupUiState.value.pendingUnlockTarget ?: return
        if (_backupUiState.value.isBusy) return
        viewModelScope.launch {
            _backupUiState.update { it.copy(isBusy = true, unlockErrorMessage = null) }
            when (val openResult = backupRepository.decryptBackupFile(target.uriString, password)) {
                is BackupOpenResult.Success -> {
                    _backupUiState.update {
                        it.copy(
                            isBusy = false,
                            pendingUnlockTarget = null,
                            unlockErrorMessage = null,
                            pendingRestoreCandidate = BackupRestoreCandidate(
                                entry = target,
                                metadata = openResult.metadata,
                                payload = openResult.payload
                            )
                        )
                    }
                }

                is BackupOpenResult.Failure -> {
                    _backupUiState.update {
                        it.copy(
                            isBusy = false,
                            unlockErrorMessage = openResult.reason
                        )
                    }
                }
            }
        }
    }

    fun dismissRestoreModeDialog() {
        if (_backupUiState.value.isBusy) return
        _backupUiState.update { it.copy(pendingRestoreCandidate = null) }
    }

    fun confirmRestoreMode(mode: BackupRestoreMode) {
        val candidate = _backupUiState.value.pendingRestoreCandidate ?: return
        if (_backupUiState.value.isBusy) return
        viewModelScope.launch {
            _backupUiState.update { it.copy(isBusy = true, errorMessage = null) }
            val result = runCatching {
                val summary = backupRepository.applyRestoredPayload(candidate.payload, mode)
                resyncRuntimeStateAfterRestore(candidate.payload)
                summary
            }
            result.onSuccess { summary ->
                _backupUiState.update {
                    it.copy(
                        isBusy = false,
                        pendingRestoreCandidate = null,
                        errorMessage = null
                    )
                }
                _messages.emit(formatRestoreSummaryToast(summary))
            }.onFailure { err ->
                val msg = err.message ?: "Failed to restore backup"
                _backupUiState.update {
                    it.copy(
                        isBusy = false,
                        pendingRestoreCandidate = null,
                        errorMessage = msg
                    )
                }
                _messages.emit(msg)
            }
        }
    }

    fun requestDeleteBackup(entry: BackupFileEntry) {
        _backupUiState.update { it.copy(pendingDeleteTarget = entry) }
    }

    fun dismissDeleteBackupDialog() {
        if (_backupUiState.value.isBusy) return
        _backupUiState.update { it.copy(pendingDeleteTarget = null) }
    }

    fun confirmDeleteBackup() {
        val target = _backupUiState.value.pendingDeleteTarget ?: return
        if (_backupUiState.value.isBusy) return
        viewModelScope.launch {
            _backupUiState.update { it.copy(isBusy = true) }
            val deleted = backupRepository.deleteBackupFile(target)
            _backupUiState.update {
                it.copy(
                    isBusy = false,
                    pendingDeleteTarget = null
                )
            }
            if (deleted) {
                refreshPreviousBackups()
                _messages.emit(appContext.getString(R.string.backup_deleted_toast))
            } else {
                _messages.emit("Unable to delete ${target.fileName}")
            }
        }
    }

    private suspend fun resyncRuntimeStateAfterRestore(payload: BackupPayload) {
        if (payload.categories.appSettings) {
            val themeMode = sessionStore.getAppThemeMode()
            val colorSource = sessionStore.getAppColorSource()
            val customShade = sessionStore.getCustomColorShade()
            ThemePreferenceController.setThemeMode(themeMode)
            ThemePreferenceController.setColorSource(colorSource)
            ThemePreferenceController.setCustomColorShade(customShade)

            val privacyEnabled = sessionStore.isScreenPrivacyLockEnabled()
            ScreenPrivacyController.setEnabled(privacyEnabled)
            DiagnosticErrorLogger.setEnabled(appContext, sessionStore.isDiagnosticLoggingEnabled())

            val hasOverlay = OverlayPermissionChecker.hasVerifiedOverlayPermission(
                appContext,
                forceLiveProbe = false
            )
            val overlayOptIn = sessionStore.isFloatingOverlayEnabled()
            val overlayStyle = sessionStore.getFloatingOverlayStyle()
            val overlayThemeMode = sessionStore.getFloatingOverlayThemeMode()
            CallOverlayController.setRuntimeOptIn(hasOverlay && overlayOptIn)
            CallOverlayController.setRuntimeStyle(overlayStyle)
            CallOverlayController.setRuntimeThemeMode(overlayThemeMode)

            val autoRecord = sessionStore.isAutoRecordEnabled()
            val noiseCancellation = sessionStore.isNoiseCancellationEnabled()
            sipManager.setAutoRecordEnabled(autoRecord)
            sipManager.setNoiseCancellationEnabled(noiseCancellation)
            SimCallBridge.setNoiseCancellationEnabled(noiseCancellation)
            sipManager.refreshAudioCodecs()

            _universalSipBalanceEnabled.value = mizuBalanceStore.isEnabled()
            _simBalanceEnabled.value = (sessionStore.getSimBalanceConsent() == SimBalanceConsent.ENABLED)
            callerIdRepository.refreshSessionState()
        }

        val resolvedMode = sessionStore.getCallingMode()
        val storedSipEnabled = sessionStore.isSipFeatureEnabled()
        val effectiveSip = resolvedMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP || storedSipEnabled
        val accounts = sessionStore.getSavedSession()?.accounts.orEmpty()
        if (payload.categories.sipAccounts || payload.categories.appSettings) {
            _configuredAccounts.value = accounts
            accounts.firstOrNull()?.let { primary ->
                _loginState.update {
                    it.copy(
                        serverDomain = primary.serverDomain,
                        serverPort = if (primary.effectivePort == primary.transport.defaultPort) "" else primary.effectivePort.toString(),
                        transport = primary.transport,
                        outboundProxy = primary.outboundProxy,
                        accountName = primary.displayName,
                        username = primary.username,
                        authUsername = primary.authUsername,
                        password = primary.password
                    )
                }
            }
            sipManager.setSipFeatureEnabled(effectiveSip, accounts)
            if (effectiveSip && accounts.isNotEmpty()) {
                sipManager.syncAccounts(
                    accounts = accounts,
                    goOnline = true,
                    pausedIds = sessionStore.getPausedSipAccountIds()
                )
            } else if (!effectiveSip || accounts.isEmpty()) {
                sipManager.syncAccounts(
                    accounts = emptyList(),
                    goOnline = false,
                    pausedIds = emptySet()
                )
            }
            syncBillingStatesWithAccounts(accounts)
            syncMizuBalanceStatesWithAccounts(accounts)
        }

        val isSimMode = resolvedMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP
        TelecomHelper.setInCallServiceEnabled(appContext, isSimMode)
        if (!isSimMode) {
            SimCallBridge.clearForSipOnlyMode()
        }
        val isDefault = isSimMode && TelecomHelper.isDefaultDialer(appContext)
        val shouldEnterMain = when (resolvedMode) {
            AppCallingMode.DEFAULT_DIALER_PLUS_SIP -> true
            AppCallingMode.ONLY_SIP -> accounts.isNotEmpty()
            AppCallingMode.UNSET -> _uiState.value.isLoggedIn
        }

        _uiState.update { current ->
            current.copy(
                callingMode = resolvedMode,
                isSipFeatureEnabled = storedSipEnabled,
                isDefaultDialer = isDefault,
                showSetDefaultDialerBanner = computeDefaultDialerBannerVisible(resolvedMode, isDefault),
                isLoggedIn = shouldEnterMain,
                autoRecordCalls = sessionStore.isAutoRecordEnabled(),
                noiseCancellationEnabled = sessionStore.isNoiseCancellationEnabled(),
                themeMode = sessionStore.getAppThemeMode(),
                colorSource = sessionStore.getAppColorSource(),
                customColorShade = sessionStore.getCustomColorShade(),
                dialpadHeightScale = sessionStore.getDialpadHeightScale(),
                dualSimCallButtonStyle = sessionStore.getDualSimCallButtonStyle(),
                navigationBarStyle = sessionStore.getNavigationBarStyle(),
                recentCallsInfoStyle = sessionStore.getRecentCallsInfoStyle(),
                incomingCallVibrationEnabled = sessionStore.isIncomingCallVibrationEnabled(),
                incomingCallVibrationStyle = sessionStore.getIncomingCallVibrationStyle(),
                callEventVibrationEnabled = sessionStore.isCallEventVibrationEnabled(),
                callEventVibrationStyle = sessionStore.getCallEventVibrationStyle(),
                spamNumbers = sessionStore.getSpamNumbers() + sessionStore.getBlockedNumbers(),
                isFloatingOverlayEnabled = sessionStore.isFloatingOverlayEnabled(),
                floatingOverlayStyle = sessionStore.getFloatingOverlayStyle(),
                floatingOverlayThemeMode = sessionStore.getFloatingOverlayThemeMode(),
                screenPrivacyLockEnabled = sessionStore.isScreenPrivacyLockEnabled(),
                sipNotificationDisplayMode = sessionStore.getSipNotificationDisplayMode(),
                showSimBalanceOnNotification = sessionStore.isShowSimBalanceOnNotification(),
                includeSimPacksOnNotification = sessionStore.isIncludeSimPacksOnNotification()
            )
        }

        refreshTelecomEnvironment()
        SipForegroundService.refreshNotification()
        if (payload.categories.callLogs) {
            repository.refreshDeviceCallLogs(includeSystemSimLogs = isSimMode)
            if (isSimMode) {
                repository.syncLocalSipLogsToDeviceIfDefaultMode()
            }
        }
    }

    private fun formatRestoreSummaryToast(summary: BackupRestoreSummary): String {
        val parts = buildList {
            if (summary.restoredCallLogs > 0) {
                add("${summary.restoredCallLogs} call log(s)")
            }
            if (summary.restoredSipAccounts > 0) {
                add("${summary.restoredSipAccounts} SIP account(s)")
            }
            if (summary.restoredSettings) {
                add("settings")
            }
        }
        return if (parts.isEmpty()) {
            "Backup applied"
        } else {
            "Restored ${parts.joinToString(", ")}"
        }
    }

    fun notifyMessage(text: String) {
        viewModelScope.launch { _messages.emit(text) }
    }

    companion object {
        fun isViewingRecentCallsScreen(state: DialerUiState): Boolean =
            state.activeTab == DialerTab.PHONE &&
                !state.showSettingsScreen &&
                !state.showThemeCustomizationHub &&
                !state.showThemeSettingsScreen &&
                !state.showDialerCustomizeScreen &&
                !state.showNavigationSettingsScreen &&
                !state.showRecentCallsInfoScreen &&
                !state.showCallPulseSettingsScreen &&
                !state.showSoundNotificationScreen &&
                !state.showFloatingOverlayScreen &&
                !state.showFloatingOverlayStyleScreen &&
                !state.showCallingAccountsScreen &&
                !state.showAudioCodecsScreen &&
                !state.showMissedCallsSettingsScreen &&
                !state.showUsageStatisticsScreen &&
                !state.showCallLogImporterScreen &&
                !state.showCallRecordingScreen &&
                !state.showBalanceOverviewScreen &&
                !state.showBalanceSettingsScreen &&
                !state.showCallerIdSpamScreen &&
                !state.showScheduledCallsScreen &&
                !state.showAppInfoScreen &&
                !state.showBackupRestoreScreen &&
                state.callDetailNumber == null &&
                state.contactDetailId == null
    }
}
