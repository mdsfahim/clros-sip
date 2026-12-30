package com.clros.sip

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.telecom.DisconnectCause
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.clros.BuildConfig
import com.clros.CallActivity
import com.clros.data.SecureSessionStore
import com.clros.security.SecureLogger
import com.clros.telecom.CallEventVibrationType
import com.clros.telecom.CallVibrationController
import com.clros.telecom.CallVibrationPolicy
import com.clros.telecom.TelecomHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.linphone.core.AVPFMode
import org.linphone.core.Account
import org.linphone.core.AudioDevice
import org.linphone.core.Call
import org.linphone.core.CallStats
import org.linphone.core.ChatMessage
import org.linphone.core.ChatRoom
import org.linphone.core.Conference
import org.linphone.core.Content
import org.linphone.core.Core
import org.linphone.core.CoreListenerStub
import org.linphone.core.Event
import org.linphone.core.Factory
import org.linphone.core.InfoMessage
import org.linphone.core.LogLevel
import org.linphone.core.LoggingService
import org.linphone.core.LoggingServiceListener
import org.linphone.core.MediaEncryption
import org.linphone.core.Reason
import org.linphone.core.RegistrationState
import org.linphone.core.StreamType
import org.linphone.core.TransportType
import java.io.File

/**
 * Native audio-only Multi-SIP engine wrapping Linphone SDK 5.x [Factory] and [Core] for
 * CLros Phone (UDP / TCP / TLS). Supports simultaneous registration of up to 5 accounts across
 * custom SIP servers, custom ports, auth usernames, outbound proxies, ordered slot routing,
 * pre-bound two-way call recording, and unified audio routing via [CallAudioRouter].
 */
class SipManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioRouter = CallAudioRouter(appContext)
    private val dtmfPlayer = DtmfTonePlayer()
    private val sipDtmfQueue = SerializedDtmfQueue(
        scope = scope,
        toneDurationMs = 0L,
        interDigitPauseMs = DtmfDialPolicy.SIP_INTER_DIGIT_SPACING_MS,
        onStartTone = { digit -> dispatchSingleSipDtmf(digit) },
        onStopTone = { runCatching { core?.stopDtmf() } }
    )

    private var core: Core? = null
    private var activeCall: Call? = null
    private val trackedCalls = LinkedHashSet<Call>()
    private val callMetaById = LinkedHashMap<String, SipCallMeta>()
    private var activeConference: Conference? = null
    private var conferenceHeldLocally: Boolean = false
    private var timerJob: Job? = null
    private var ringbackJob: Job? = null
    private var audioRouteReinforceJob: Job? = null
    private var ringbackToneGenerator: ToneGenerator? = null

    private data class SipCallMeta(
        val id: String,
        val number: String,
        val displayName: String,
        val photoUri: String?,
        val accountSlot: Int,
        val accountLabel: String,
        val isIncoming: Boolean,
        val startedAtMillis: Long = System.currentTimeMillis(),
        var wasConnected: Boolean = false
    )

    private var callWasConnected = false
    private var callWasDeclinedLocally = false
    private var callHasEarlyMedia = false
    private var isPlacingOutgoingCall = false
    private val terminatedCallKeyQueue = ArrayDeque<String>()
    private val terminatedCallKeys = HashSet<String>()
    private var resolvedNameLookup: ((String) -> String?)? = null
    private var resolvedPhotoUriLookup: ((String) -> String?)? = null
    private var beforeCallAudioTransitionListener: (() -> Unit)? = null

    // Multi-account SIP state (up to 5 ordered accounts)
    private var configuredAccounts: List<SipAccountConfig> = emptyList()
    private val linphoneAccountsById = LinkedHashMap<String, Account>()
    private val pausedAccountIds = LinkedHashSet<String>().apply {
        addAll(SecureSessionStore(appContext).getPausedSipAccountIds())
    }
    private var isManuallyOffline: Boolean = false

    // Network monitoring for immediate offline/reconnect transitions & battery optimization
    private val connectivityManager: ConnectivityManager? by lazy {
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    }
    @Volatile
    private var isNetworkAvailable: Boolean = true
    @Volatile
    private var lastNetworkIdentity: String? = null
    private var networkCallbackRegistered: Boolean = false
    @Volatile private var isSipFeatureEnabled: Boolean = true
    @Volatile private var isAppInForeground: Boolean = true
    @Volatile private var mizuBalanceEnabled: Boolean = MizuBalanceStore(appContext).isEnabled()
    @Volatile private var mizuSipSnifferAttached: Boolean = false
    private val mizuSubscribeLastProbeAtMs = LinkedHashMap<String, Long>()

    // Active call recording, noise cancellation, mic boost & ring duration tracking
    private val initialSessionStore = SecureSessionStore(appContext)
    private var autoRecordEnabled: Boolean = initialSessionStore.isAutoRecordEnabled()
    private var noiseCancellationEnabled: Boolean = initialSessionStore.isNoiseCancellationEnabled()
    private var micBoostDb: Int = initialSessionStore.getMicBoostDb()
    private var networkQualityMode: SipNetworkQualityMode = initialSessionStore.getSipNetworkQualityMode()
    private var consecutiveHealthyNetworkSamples: Int = 0
    private val _effectiveNetworkProfile = MutableStateFlow(EffectiveSipProfileState())
    val effectiveNetworkProfile: StateFlow<EffectiveSipProfileState> = _effectiveNetworkProfile.asStateFlow()
    private var activeCallOfflineGraceRunnable: Runnable? = null
    private var preparedRecordingFile: File? = null
    private var recordingCapturedAudio: Boolean = false
    private var recordingFinalizedForCall: Boolean = false
    private var incomingRingStartMillis: Long = 0L

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val caps = runCatching { connectivityManager?.getNetworkCapabilities(network) }.getOrNull()
            val hasInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            val identity = if (hasInternet) "${network.networkHandle}|${transportTagFromCaps(caps)}" else null
            handleNetworkStateChange(available = hasInternet, networkIdentity = identity)
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val identity = if (hasInternet) "${network.networkHandle}|${transportTagFromCaps(networkCapabilities)}" else null
            handleNetworkStateChange(available = hasInternet, networkIdentity = identity)
        }

        override fun onLost(network: Network) {
            val stillOnline = isNetworkCurrentlyAvailable()
            val activeIdentity = if (stillOnline) currentNetworkIdentity() else null
            handleNetworkStateChange(available = stillOnline, networkIdentity = activeIdentity)
        }
    }

    private val telecomCallback = object : SipTelecomBridge.Callback {
        override fun onTelecomAnswerRequested() {
            answerCall()
        }

        override fun onTelecomRejectOrDisconnectRequested() {
            hangup()
        }

        override fun onTelecomHoldRequested(hold: Boolean) {
            runOnMain {
                val current = _callState.value
                if (current.isActive && current.isOnHold != hold) {
                    toggleHold()
                }
            }
        }

        override fun onTelecomSilenceRingerRequested() {
            silenceIncomingRinger()
        }

        override fun onTelecomAudioStateChanged(
            isMuted: Boolean,
            isSpeaker: Boolean,
            isExternalAudioRoute: Boolean
        ) {
            runOnMain {
                val current = _callState.value
                if (!current.isActive || current.phase == CallPhase.INCOMING_RINGING) return@runOnMain
                if (current.isMuted != isMuted ||
                    current.isSpeakerOn != isSpeaker ||
                    current.isExternalAudioRoute != isExternalAudioRoute
                ) {
                    _callState.update {
                        it.copy(
                            isMuted = isMuted,
                            isSpeakerOn = isSpeaker,
                            isExternalAudioRoute = isExternalAudioRoute
                        )
                    }
                    audioRouter.applyRoute(core, activeCall, isSpeaker, isMuted)
                }
            }
        }
    }

    init {
        isNetworkAvailable = isNetworkCurrentlyAvailable()
        lastNetworkIdentity = currentNetworkIdentity()
        registerNetworkMonitoring()
        SipTelecomBridge.setCallback(telecomCallback)
        SipTelecomBridge.ensurePhoneAccountRegistered(appContext)
    }

    private val _connectionState = MutableStateFlow(SipConnectionState.OFFLINE)
    val connectionState: StateFlow<SipConnectionState> = _connectionState.asStateFlow()

    private val _accountStates = MutableStateFlow<List<SipAccountRuntimeState>>(emptyList())
    val accountStates: StateFlow<List<SipAccountRuntimeState>> = _accountStates.asStateFlow()

    private val _accountStatus = MutableStateFlow(SipAccountStatus())
    val accountStatus: StateFlow<SipAccountStatus> = _accountStatus.asStateFlow()

    private val _callState = MutableStateFlow(CallUiState())
    val callState: StateFlow<CallUiState> = _callState.asStateFlow()

    private val _completedCalls = MutableSharedFlow<CompletedCallEvent>(extraBufferCapacity = 8)
    val completedCalls: SharedFlow<CompletedCallEvent> = _completedCalls.asSharedFlow()

    private val _completedRecordings = MutableSharedFlow<CompletedRecordingEvent>(extraBufferCapacity = 8)
    val completedRecordings: SharedFlow<CompletedRecordingEvent> = _completedRecordings.asSharedFlow()

    private val _feedbackMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val feedbackMessages: SharedFlow<String> = _feedbackMessages.asSharedFlow()

    private val _audioCodecs = MutableStateFlow<List<SipAudioCodecItem>>(
        SecureSessionStore(appContext).getAudioCodecPreferences() ?: defaultAudioCodecCatalog()
    )
    val audioCodecs: StateFlow<List<SipAudioCodecItem>> = _audioCodecs.asStateFlow()

    private val _accountReconnectedAfterOffline = MutableSharedFlow<AccountOfflineReconnectEvent>(extraBufferCapacity = 8)
    val accountReconnectedAfterOffline: SharedFlow<AccountOfflineReconnectEvent> = _accountReconnectedAfterOffline.asSharedFlow()

    // Isolated MizuDroid-style passive SIP balance signals (never used for BanglaCall/Weblink)
    private val _mizuBalanceSignals = MutableSharedFlow<MizuSipBalanceSignal>(
        replay = 8,
        extraBufferCapacity = 16
    )
    val mizuBalanceSignals: SharedFlow<MizuSipBalanceSignal> = _mizuBalanceSignals.asSharedFlow()

    // In-memory Belle-SIP packet observer (logcat explicitly disabled so no SIP data is ever logged)
    private val mizuSipPacketListener = LoggingServiceListener { _: LoggingService, _: String, _: LogLevel, message: String ->
        if (!mizuBalanceEnabled) return@LoggingServiceListener
        val detection = runCatching {
            MizuBalanceEngine.extractFromRawSipLogMessage(message)
        }.getOrNull() ?: return@LoggingServiceListener
        val matched = findEligibleMizuAccount(
            targetUser = detection.username,
            targetHost = detection.serverHost
        ) ?: return@LoggingServiceListener
        emitMizuBalanceSignal(matched, detection.parsed)
    }

    private fun configureMizuSipPacketSniffer(factory: Factory) {
        runCatching {
            // Ensure Linphone/Belle-SIP never writes raw SIP traffic or credentials to Android logcat
            factory.enableLogcatLogs(false)
            val loggingService = factory.loggingService
            if (mizuBalanceEnabled) {
                // Enable Debug on belle-sip so raw incoming SIP packets reach the in-memory
                // listener across all SDK builds (system logcat stays strictly disabled).
                loggingService.setDomain("belle-sip")
                loggingService.setLogLevel(LogLevel.Debug)
                loggingService.setDomain("liblinphone")
                loggingService.setLogLevel(LogLevel.Message)
                loggingService.setDomain("")
                loggingService.setLogLevel(LogLevel.Message)
                if (!mizuSipSnifferAttached) {
                    loggingService.addListener(mizuSipPacketListener)
                    mizuSipSnifferAttached = true
                }
            } else {
                if (mizuSipSnifferAttached) {
                    loggingService.removeListener(mizuSipPacketListener)
                    mizuSipSnifferAttached = false
                }
                loggingService.setDomain("belle-sip")
                loggingService.setLogLevel(LogLevel.Warning)
                loggingService.setDomain("liblinphone")
                loggingService.setLogLevel(LogLevel.Warning)
                loggingService.setDomain("")
                loggingService.setLogLevel(LogLevel.Warning)
            }
        }
    }

    /**
     * Sends lightweight RFC 3265 one-shot (`expires = 0`) SUBSCRIBE probes (`message-summary` and
     * `balance`) through the specific third-party account so VoIP switches that only push credit
     * in NOTIFY responses (like MizuDroid's automatic balance check) immediately return balance.
     */
    private fun probeMizuBalanceViaSubscribe(
        linphoneCore: Core,
        account: Account,
        cfg: SipAccountConfig,
        force: Boolean = false
    ) {
        if (!mizuBalanceEnabled || !MizuBalanceEngine.isEligibleAccount(cfg)) return
        val now = System.currentTimeMillis()
        val lastProbe = mizuSubscribeLastProbeAtMs[cfg.id] ?: 0L
        if (!force && now - lastProbe in 0L until MIZU_SUBSCRIBE_COOLDOWN_MS) return
        mizuSubscribeLastProbeAtMs[cfg.id] = now

        runCatching {
            val cleanUser = cfg.username.trim()
            val domain = cfg.serverDomain.trim().ifBlank { SIP_DEFAULT_DOMAIN }
            if (cleanUser.isEmpty() || domain.isEmpty()) return
            val resourceAddr = Factory.instance().createAddress("sip:$cleanUser@$domain") ?: return
            val previousDefault = linphoneCore.defaultAccount
            try {
                linphoneCore.defaultAccount = account
                listOf("message-summary", "balance").forEach { eventPkg ->
                    runCatching {
                        val subEvent = linphoneCore.createSubscribe(resourceAddr, eventPkg, 0)
                        subEvent?.sendSubscribe(null)
                    }
                }
            } finally {
                if (previousDefault != null && previousDefault !== account) {
                    runCatching { linphoneCore.defaultAccount = previousDefault }
                }
            }
        }
    }

    private fun findEligibleMizuAccount(
        targetUser: String = "",
        targetHost: String = ""
    ): SipAccountConfig? {
        val eligible = configuredAccounts.filter { MizuBalanceEngine.isEligibleAccount(it) }
        if (eligible.isEmpty()) return null

        val cleanUser = targetUser.trim()
        val cleanHost = targetHost.trim().lowercase()

        if (cleanUser.isNotEmpty() && cleanHost.isNotEmpty()) {
            eligible.firstOrNull { acc ->
                acc.username.equals(cleanUser, ignoreCase = true) &&
                    (acc.serverDomain.trim().equals(cleanHost, ignoreCase = true) ||
                        acc.outboundProxy.trim().contains(cleanHost, ignoreCase = true))
            }?.let { return it }
        }
        if (cleanUser.isNotEmpty()) {
            eligible.firstOrNull { acc ->
                acc.username.equals(cleanUser, ignoreCase = true) ||
                    acc.authUsername.equals(cleanUser, ignoreCase = true)
            }?.let { return it }
        }
        if (cleanHost.isNotEmpty()) {
            eligible.firstOrNull { acc ->
                acc.serverDomain.trim().equals(cleanHost, ignoreCase = true) ||
                    acc.outboundProxy.trim().contains(cleanHost, ignoreCase = true)
            }?.let { return it }
        }
        return eligible.singleOrNull()
    }

    private fun emitMizuBalanceSignal(matched: SipAccountConfig, parsed: MizuParsedBalance) {
        val now = System.currentTimeMillis()
        runCatching {
            MizuBalanceStore(appContext).saveCachedBalance(matched.id, parsed, now)
            SipForegroundService.refreshNotification()
        }
        _mizuBalanceSignals.tryEmit(
            MizuSipBalanceSignal(
                accountId = matched.id,
                username = matched.username,
                serverDomain = matched.serverDomain,
                parsed = parsed,
                observedAtMillis = now
            )
        )
    }

    private fun inspectCallForMizuBalance(call: Call) {
        if (!mizuBalanceEnabled) return
        runCatching {
            val activeSlotIdx = (_callState.value.accountSlot - 1)
                .coerceIn(0, (configuredAccounts.size - 1).coerceAtLeast(0))
            val matched = configuredAccounts.getOrNull(activeSlotIdx)
                ?.takeIf { MizuBalanceEngine.isEligibleAccount(it) }
                ?: findEligibleMizuAccount(
                    targetUser = call.callLog.localAddress?.username.orEmpty(),
                    targetHost = call.callLog.localAddress?.domain.orEmpty()
                )
                ?: return

            val parsed = MizuBalanceEngine.extractFromHeaders(
                headerLookup = { name -> call.remoteParams?.getCustomHeader(name) },
                source = MizuBalanceSource.SIP_HEADER
            ) ?: call.errorInfo.warnings?.takeIf { it.isNotBlank() }?.let { warnings ->
                MizuBalanceEngine.parseBalanceFromMessageText(warnings, MizuBalanceSource.SIP_HEADER)
            } ?: return

            emitMizuBalanceSignal(matched, parsed)
        }
    }

    private val coreListener = object : CoreListenerStub() {

        override fun onAccountRegistrationStateChanged(
            core: Core,
            account: Account,
            state: RegistrationState,
            message: String
        ) {
            val mappedState = when (state) {
                RegistrationState.Ok -> SipConnectionState.REGISTERED
                RegistrationState.Progress, RegistrationState.Refreshing -> SipConnectionState.CONNECTING
                RegistrationState.Failed -> SipConnectionState.ERROR
                RegistrationState.Cleared, RegistrationState.None -> SipConnectionState.OFFLINE
            }

            if (state == RegistrationState.Ok) {
                isNetworkAvailable = true
            }
            val effectiveMapped = if (!isNetworkAvailable &&
                (mappedState == SipConnectionState.ERROR || mappedState == SipConnectionState.OFFLINE)
            ) {
                SipConnectionState.OFFLINE
            } else {
                mappedState
            }

            val accId = linphoneAccountsById.entries.firstOrNull { it.value == account }?.key
            val accUser = account.params.identityAddress?.username.orEmpty()
            val matchedConfig = configuredAccounts.firstOrNull {
                (!accId.isNullOrBlank() && it.id == accId) || (accUser.isNotBlank() && it.username == accUser)
            }
            val protoLabel = matchedConfig?.transport?.label ?: "SIP"
            val statusMsg = if (!isNetworkAvailable && effectiveMapped == SipConnectionState.OFFLINE) {
                "No internet"
            } else {
                message.ifBlank {
                    when (effectiveMapped) {
                        SipConnectionState.REGISTERED -> "$protoLabel Registered"
                        SipConnectionState.CONNECTING -> "Registering $protoLabel…"
                        SipConnectionState.ERROR -> "Registration failed"
                        SipConnectionState.OFFLINE -> "Offline"
                    }
                }
            }

            _accountStates.update { currentList ->
                currentList.map { item ->
                    val matches = (!accId.isNullOrBlank() && item.id == accId) ||
                        (accUser.isNotBlank() && item.username == accUser)
                    if (matches) {
                        val pausedNow = pausedAccountIds.contains(item.id)
                        val outboundOnly = !pausedNow && isSipFeatureEnabled &&
                            (matchedConfig?.receiveIncomingCalls == false)
                        val bgSleep = !pausedNow && isSipFeatureEnabled &&
                            !isAppInForeground &&
                            (matchedConfig?.keepAliveInBackground == false)
                        val effectiveState = when {
                            !isSipFeatureEnabled || pausedNow -> SipConnectionState.OFFLINE
                            outboundOnly -> if (isNetworkAvailable) SipConnectionState.REGISTERED else SipConnectionState.OFFLINE
                            bgSleep -> SipConnectionState.OFFLINE
                            else -> effectiveMapped
                        }
                        val effectiveMsg = when {
                            !isSipFeatureEnabled -> "SIP off"
                            pausedNow -> "Paused"
                            outboundOnly -> if (isNetworkAvailable) "Outbound only" else "No internet"
                            bgSleep -> "App backgrounded"
                            else -> statusMsg
                        }
                        item.copy(
                            state = effectiveState,
                            isPaused = pausedNow,
                            receiveIncomingCalls = matchedConfig?.receiveIncomingCalls ?: item.receiveIncomingCalls,
                            keepAliveInBackground = matchedConfig?.keepAliveInBackground ?: item.keepAliveInBackground,
                            statusMessage = effectiveMsg
                        )
                    } else {
                        item
                    }
                }
            }
            matchedConfig?.let { cfg ->
                val pausedNow = pausedAccountIds.contains(cfg.id)
                if (isSipFeatureEnabled && !pausedNow) {
                    val effectiveNow = _accountStates.value.firstOrNull { it.id == cfg.id }?.state
                    if (effectiveNow == SipConnectionState.REGISTERED) {
                        handleAccountBackOnlineForOfflineMissedCheck(cfg)
                    } else if (effectiveNow == SipConnectionState.OFFLINE || effectiveNow == SipConnectionState.ERROR) {
                        markAccountOfflineTimestampIfUnset(cfg.id)
                    }
                }
            }
            if (state == RegistrationState.Ok && mizuBalanceEnabled && matchedConfig != null &&
                MizuBalanceEngine.isEligibleAccount(matchedConfig)
            ) {
                val parsed = MizuBalanceEngine.extractFromHeaders(
                    headerLookup = { headerName -> account.getCustomHeader(headerName) },
                    source = MizuBalanceSource.SIP_HEADER
                ) ?: MizuBalanceEngine.parseBalanceFromMessageText(
                    raw = message,
                    source = MizuBalanceSource.SIP_HEADER
                ) ?: runCatching { account.errorInfo.warnings }.getOrNull()?.let { warnings ->
                    MizuBalanceEngine.parseBalanceFromMessageText(warnings, MizuBalanceSource.SIP_HEADER)
                } ?: runCatching { account.contactAddress?.asString() }.getOrNull()?.let { contact ->
                    if (contact.contains("balance", ignoreCase = true) || contact.contains("credit", ignoreCase = true)) {
                        MizuBalanceEngine.parseBalanceFromMessageText(contact, MizuBalanceSource.SIP_HEADER)
                    } else {
                        null
                    }
                }
                if (parsed != null) {
                    emitMizuBalanceSignal(matchedConfig, parsed)
                }
                // Trigger one-shot SUBSCRIBE probes (message-summary & balance) for switches that
                // return balance via NOTIFY rather than REGISTER 200 OK headers.
                probeMizuBalanceViaSubscribe(core, account, matchedConfig, force = false)
            }
            recomputeAggregateStatus()
        }

        override fun onAudioDevicesListUpdated(core: Core) {
            val state = _callState.value
            if (state.isActive && state.phase != CallPhase.INCOMING_RINGING) {
                audioRouter.applyRoute(core, activeCall, state.isSpeakerOn, state.isMuted)
            }
        }

        override fun onAudioDeviceChanged(core: Core, audioDevice: AudioDevice) {
            val state = _callState.value
            if (state.isActive &&
                (audioDevice.hasCapability(AudioDevice.Capabilities.CapabilityPlay) ||
                    audioDevice.hasCapability(AudioDevice.Capabilities.CapabilityAll))
            ) {
                val isSpeaker = audioDevice.type == AudioDevice.Type.Speaker
                if (state.isSpeakerOn != isSpeaker) {
                    _callState.update { it.copy(isSpeakerOn = isSpeaker) }
                }
            }
        }

        override fun onCallStateChanged(
            core: Core,
            call: Call,
            state: Call.State,
            message: String
        ) {
            if (state == Call.State.Idle) return
            if (mizuBalanceEnabled && (
                    state == Call.State.OutgoingProgress ||
                        state == Call.State.Connected ||
                        state == Call.State.End ||
                        state == Call.State.Released
                    )
            ) {
                inspectCallForMizuBalance(call)
            }
            val wasAlreadyTerminated = isCallMarkedTerminated(call)
            val isIncomingEvent = state == Call.State.IncomingReceived || state == Call.State.IncomingEarlyMedia
            val isTerminalEvent = state == Call.State.End || state == Call.State.Error || state == Call.State.Released
            val isHoldEvent = state == Call.State.Paused ||
                state == Call.State.Pausing ||
                state == Call.State.PausedByRemote
            val isOutgoingInitEvent = state == Call.State.OutgoingInit && isPlacingOutgoingCall
            val isKnownTrackedCall = (activeCall != null && activeCall === call) ||
                trackedCalls.contains(call) ||
                isCallInConference(call)
            val decision = evaluateCallStateTransition(
                isIncomingEvent = isIncomingEvent,
                isTerminalEvent = isTerminalEvent,
                isHoldEvent = isHoldEvent,
                isOutgoingInitiationEvent = isOutgoingInitEvent,
                isTrackedActiveCall = isKnownTrackedCall,
                hasActiveUiCall = _callState.value.isActive,
                isAlreadyTerminatedCall = wasAlreadyTerminated
            )
            if (decision != SipCallStateTransitionDecision.APPLY) {
                if (decision == SipCallStateTransitionDecision.IGNORE_AND_TERMINATE) {
                    SecureLogger.i(TAG, "Ignoring and terminating orphaned/stale SIP call in state=$state")
                    markCallTerminated(call)
                    runCatching { call.terminate() }
                }
                return
            }

            val remoteAddr = runCatching { call.remoteAddress }.getOrNull()
            val remoteNum = runCatching {
                remoteAddr?.username?.takeIf { it.isNotBlank() }
                    ?: remoteAddr?.asStringUriOnly()
            }.getOrNull().orEmpty()
            val rawSipHeaderName = com.clros.data.ExactContactLookup.sanitizeCallerHeaderName(
                rawHeaderName = runCatching { remoteAddr?.displayName }.getOrNull(),
                remoteNumber = remoteNum
            )
            val liveSavedContact = if (remoteNum.isNotBlank()) {
                val fromResolver = resolvedNameLookup?.invoke(remoteNum)?.trim()?.takeIf { it.isNotEmpty() }
                fromResolver ?: com.clros.data.ExactContactLookup
                    .findContactByExactDigits(appContext, remoteNum)
                    ?.displayName
            } else {
                null
            }
            val remoteDisplay = liveSavedContact
                ?: rawSipHeaderName
                ?: callMetaById[sipCallParticipantId(call)]?.displayName?.takeIf { it.isNotBlank() }
                ?: _callState.value.displayName.takeIf { _callState.value.remoteNumber == remoteNum }
                ?: ""

            when (state) {
                Call.State.IncomingReceived, Call.State.IncomingEarlyMedia -> {
                    val incomingCfg = resolveIncomingAccountConfig(call)
                    if (!isSipFeatureEnabled ||
                        (incomingCfg != null && (!incomingCfg.receiveIncomingCalls || pausedAccountIds.contains(incomingCfg.id)))
                    ) {
                        SecureLogger.i(TAG, "Auto-declining incoming SIP call (SIP disabled or Receive calls off) from $remoteNum")
                        markCallTerminated(call)
                        runCatching { call.decline(Reason.Declined) }
                        return
                    }
                    val sessionStore = SecureSessionStore(appContext)
                    val isBlocked = sessionStore.isNumberBlocked(remoteNum) ||
                        TelecomHelper.isNumberSystemBlocked(appContext, remoteNum)
                    if (isBlocked) {
                        SecureLogger.i(TAG, "Auto-declining blocked incoming SIP call from $remoteNum")
                        markCallTerminated(call)
                        runCatching { call.decline(Reason.Declined) }
                        return
                    }
                    val callerIdRepo = com.clros.callerid.CallerIdRepository.getInstance(appContext)
                    val spamMode = callerIdRepo.getSpamHandlingMode()
                    val locallyMarkedSpam = sessionStore.isNumberMarkedSpam(remoteNum)
                    val hasSavedContact = !liveSavedContact.isNullOrBlank()
                    val cachedCallerId = callerIdRepo.findCachedSync(remoteNum)
                    val initiallySpam = if (hasSavedContact) {
                        locallyMarkedSpam
                    } else {
                        locallyMarkedSpam || (cachedCallerId?.isSpam == true)
                    }
                    if (!hasSavedContact && initiallySpam && spamMode == com.clros.callerid.SpamHandlingMode.AUTO_BLOCK) {
                        SecureLogger.i(TAG, "Auto-declining confirmed spam incoming SIP call from $remoteNum")
                        markCallTerminated(call)
                        runCatching { call.decline(Reason.Declined) }
                        return
                    }
                    val secondaryOrCachedCallerId = cachedCallerId?.callerName.orEmpty()
                        .ifBlank { rawSipHeaderName.orEmpty() }
                    val effectiveDisplay = if (hasSavedContact) {
                        liveSavedContact.orEmpty()
                    } else {
                        cachedCallerId?.callerName.orEmpty()
                            .ifBlank { rawSipHeaderName.orEmpty() }
                            .ifBlank { remoteDisplay }
                    }
                    val isFromCallerId = !hasSavedContact && (cachedCallerId != null || !rawSipHeaderName.isNullOrBlank())
                    val shouldSilenceSpam = !hasSavedContact && initiallySpam && spamMode == com.clros.callerid.SpamHandlingMode.SILENCE

                    val existing = _callState.value
                    val hasOtherLiveSipCall = trackedCalls.any { it !== call && isSipCallLive(it) }
                    val hasActiveSimCall = com.clros.telecom.SimCallBridge.callState.value.isActive
                    val isSameIncoming = activeCall == call && existing.phase == CallPhase.INCOMING_RINGING
                    trackedCalls.add(call)
                    val (slot, accLabel) = resolveIncomingAccountInfo(call)
                    val photoUri = resolvedPhotoUriLookup?.invoke(remoteNum)
                        ?: if (remoteNum.isNotBlank()) {
                            com.clros.data.ExactContactLookup.findContactByExactDigits(appContext, remoteNum)?.photoUri
                        } else {
                            null
                        }
                    ensureCallMeta(
                        call = call,
                        fallbackNumber = remoteNum,
                        fallbackDisplay = effectiveDisplay,
                        fallbackPhoto = photoUri,
                        fallbackSlot = slot,
                        fallbackLabel = accLabel,
                        isIncoming = true
                    )
                    activeCall = call
                    com.clros.telecom.CrossCallCoordinator.onLineBecameActive(
                        line = com.clros.telecom.ActiveCallLineType.SIP,
                        otherLineActive = hasActiveSimCall
                    )
                    if (!isSameIncoming && !hasOtherLiveSipCall && !hasActiveSimCall) {
                        audioRouter.prepareForIncomingRing(core, call)
                        if (shouldSilenceSpam) {
                            silenceIncomingRinger()
                        }
                    }
                    if (!hasOtherLiveSipCall) {
                        callWasConnected = false
                        if (!isSameIncoming) {
                            callWasDeclinedLocally = false
                        }
                        if (incomingRingStartMillis == 0L) {
                            incomingRingStartMillis = System.currentTimeMillis()
                        }
                        recordingCapturedAudio = false
                        recordingFinalizedForCall = false
                        preparedRecordingFile = null
                        stopCallTimer()
                        stopRingbackTone()
                    }

                    val openFullScreenImmediately = isDeviceLockedOrScreenOff()
                    val incomingFlags = CallOverlayPresentationPolicy.onIncomingCallArrived(
                        isDeviceLockedOrScreenOff = openFullScreenImmediately
                    )
                    if (!isSameIncoming && !hasOtherLiveSipCall) {
                        if (!hasActiveSimCall) {
                            CallOverlayController.resetPopupDismissed()
                        }
                        SipTelecomBridge.reportIncomingCall(
                            context = appContext,
                            remoteNumber = remoteNum,
                            displayName = effectiveDisplay
                        )
                    }
                    _callState.value = if (hasOtherLiveSipCall) {
                        existing.copy(
                            phase = CallPhase.INCOMING_RINGING,
                            remoteNumber = remoteNum,
                            displayName = effectiveDisplay,
                            photoUri = photoUri,
                            isCallerIdName = isFromCallerId,
                            callerIdName = secondaryOrCachedCallerId,
                            callerIdAddress = cachedCallerId?.address.orEmpty(),
                            isSuspectedSpam = initiallySpam,
                            spamType = if (hasSavedContact) "" else cachedCallerId?.spamType.orEmpty(),
                            spamScore = if (hasSavedContact) 0 else (cachedCallerId?.spamScore ?: 0),
                            accountSlot = slot,
                            accountLabel = accLabel,
                            isIncoming = true,
                            isMinimized = false,
                            showFloatingOverlay = false,
                            statusDetail = "Incoming SIP call"
                        )
                    } else {
                        CallUiState(
                            phase = CallPhase.INCOMING_RINGING,
                            callSessionId = if (isSameIncoming && existing.callSessionId != 0L) existing.callSessionId else CallSessionIdGenerator.next(),
                            callStartedAtMillis = if (isSameIncoming && existing.callStartedAtMillis > 0L) existing.callStartedAtMillis else incomingRingStartMillis,
                            remoteNumber = remoteNum,
                            displayName = effectiveDisplay,
                            photoUri = photoUri,
                            isCallerIdName = isFromCallerId,
                            callerIdName = secondaryOrCachedCallerId,
                            callerIdAddress = cachedCallerId?.address.orEmpty(),
                            isSuspectedSpam = initiallySpam,
                            spamType = if (hasSavedContact) "" else cachedCallerId?.spamType.orEmpty(),
                            spamScore = if (hasSavedContact) 0 else (cachedCallerId?.spamScore ?: 0),
                            accountSlot = slot,
                            accountLabel = accLabel,
                            isIncoming = true,
                            isNoiseCancellationEnabled = noiseCancellationEnabled,
                            isMinimized = if (isSameIncoming) existing.isMinimized else if (hasActiveSimCall) false else incomingFlags.isMinimized,
                            showFloatingOverlay = if (isSameIncoming) existing.showFloatingOverlay else if (hasActiveSimCall) false else incomingFlags.showFloatingOverlay,
                            isRingerMuted = if (isSameIncoming) existing.isRingerMuted else (shouldSilenceSpam || hasActiveSimCall),
                            recordingStandby = if (isSameIncoming) existing.recordingStandby else autoRecordEnabled,
                            statusDetail = "Incoming SIP call",
                            networkQuality = initialNetworkQuality()
                        )
                    }
                    syncMultiCallUiState(core)
                    SipForegroundService.start(appContext)
                    if ((!isSameIncoming && openFullScreenImmediately) || hasOtherLiveSipCall || hasActiveSimCall) {
                        CallActivity.launch(appContext)
                    }
                    val needsIncomingCallerIdLookup = cachedCallerId == null || !cachedCallerId.isFresh()
                    if (needsIncomingCallerIdLookup && remoteNum.isNotBlank()) {
                        val targetCallRef = call
                        scope.launch(Dispatchers.IO) {
                            val lookedUp = callerIdRepo.lookupForCall(remoteNum) ?: return@launch
                            val activeMode = callerIdRepo.getSpamHandlingMode()
                            withContext(Dispatchers.Main) {
                                val currentNativeState = runCatching { targetCallRef.state }.getOrNull()
                                if (!hasSavedContact && lookedUp.isSpam && activeMode == com.clros.callerid.SpamHandlingMode.AUTO_BLOCK &&
                                    isSipCallLive(targetCallRef) &&
                                    (currentNativeState == Call.State.IncomingReceived || currentNativeState == Call.State.IncomingEarlyMedia)
                                ) {
                                    markCallTerminated(targetCallRef)
                                    runCatching { targetCallRef.decline(Reason.Declined) }
                                    return@withContext
                                }
                                if (!hasSavedContact && lookedUp.isSpam && activeMode == com.clros.callerid.SpamHandlingMode.SILENCE &&
                                    _callState.value.phase == CallPhase.INCOMING_RINGING &&
                                    _callState.value.remoteNumber == remoteNum
                                ) {
                                    silenceIncomingRinger()
                                }
                                _callState.update { cur ->
                                    if (cur.isActive && !cur.isSimCall && cur.remoteNumber == remoteNum) {
                                        val isUnsavedDisplay = cur.displayName.isBlank() || cur.isCallerIdName
                                        if (isUnsavedDisplay) {
                                            cur.copy(
                                                displayName = lookedUp.callerName,
                                                isCallerIdName = true,
                                                callerIdName = lookedUp.callerName,
                                                callerIdAddress = lookedUp.address,
                                                isSuspectedSpam = cur.isSuspectedSpam || lookedUp.isSpam,
                                                spamType = lookedUp.spamType,
                                                spamScore = lookedUp.spamScore,
                                                isRingerMuted = cur.isRingerMuted || (lookedUp.isSpam && activeMode == com.clros.callerid.SpamHandlingMode.SILENCE)
                                            )
                                        } else {
                                            cur.copy(
                                                callerIdName = lookedUp.callerName,
                                                callerIdAddress = lookedUp.address
                                            )
                                        }
                                    } else {
                                        cur
                                    }
                                }
                            }
                        }
                    }
                }

                Call.State.OutgoingInit -> {
                    val callerIdRepo = com.clros.callerid.CallerIdRepository.getInstance(appContext)
                    val hasSavedContact = !liveSavedContact.isNullOrBlank()
                    val cachedCallerId = callerIdRepo.findCachedSync(remoteNum)
                    val secondaryOrCachedCallerId = cachedCallerId?.callerName.orEmpty()
                        .ifBlank { rawSipHeaderName.orEmpty() }
                    val effectiveDisplay = if (hasSavedContact) {
                        liveSavedContact.orEmpty()
                    } else {
                        cachedCallerId?.callerName.orEmpty()
                            .ifBlank { rawSipHeaderName.orEmpty() }
                            .ifBlank { remoteDisplay }
                    }
                    val isFromCallerId = !hasSavedContact && (cachedCallerId != null || !rawSipHeaderName.isNullOrBlank())
                    val locallyMarkedSpam = SecureSessionStore(appContext).isNumberMarkedSpam(remoteNum)
                    val effectiveOutgoingSpam = if (hasSavedContact) {
                        locallyMarkedSpam
                    } else {
                        locallyMarkedSpam || (cachedCallerId?.isSpam == true)
                    }
                    trackedCalls.add(call)
                    ensureCallMeta(call, fallbackNumber = remoteNum, fallbackDisplay = effectiveDisplay, isIncoming = false)
                    activeCall = call
                    val hasOtherLive = trackedCalls.any { it !== call && isSipCallLive(it) }
                    if (!hasOtherLive) {
                        callWasConnected = false
                        callWasDeclinedLocally = false
                    }
                    callHasEarlyMedia = false
                    val current = _callState.value
                    audioRouter.activateCallAudio(
                        core = core,
                        call = call,
                        speakerOn = current.isSpeakerOn,
                        micMuted = current.isMuted,
                        noiseCancellationEnabled = noiseCancellationEnabled,
                        micBoostDb = micBoostDb
                    )
                    _callState.update {
                        it.copy(
                            phase = CallPhase.OUTGOING_CALLING,
                            callSessionId = if (it.callSessionId != 0L) it.callSessionId else CallSessionIdGenerator.next(),
                            callStartedAtMillis = if (it.callStartedAtMillis > 0L) it.callStartedAtMillis else System.currentTimeMillis(),
                            remoteNumber = remoteNum,
                            displayName = effectiveDisplay.ifBlank { it.displayName },
                            isCallerIdName = isFromCallerId || (it.displayName.isNotBlank() && it.isCallerIdName && !hasSavedContact),
                            callerIdName = secondaryOrCachedCallerId.ifBlank { it.callerIdName },
                            callerIdAddress = cachedCallerId?.address.orEmpty().ifBlank { it.callerIdAddress },
                            isSuspectedSpam = effectiveOutgoingSpam,
                            spamType = if (hasSavedContact) "" else cachedCallerId?.spamType.orEmpty(),
                            spamScore = if (hasSavedContact) 0 else (cachedCallerId?.spamScore ?: 0),
                            isIncoming = false,
                            isNoiseCancellationEnabled = noiseCancellationEnabled,
                            statusDetail = "Calling…"
                        )
                    }
                    syncMultiCallUiState(core)
                    val needsOutgoingCallerIdLookup = cachedCallerId == null || !cachedCallerId.isFresh()
                    if (needsOutgoingCallerIdLookup && remoteNum.isNotBlank()) {
                        scope.launch(Dispatchers.IO) {
                            val lookedUp = callerIdRepo.lookupForCall(remoteNum) ?: return@launch
                            _callState.update { cur ->
                                if (cur.isActive && !cur.isSimCall && cur.remoteNumber == remoteNum) {
                                    val isUnsavedDisplay = cur.displayName.isBlank() || cur.isCallerIdName
                                    if (isUnsavedDisplay) {
                                        cur.copy(
                                            displayName = lookedUp.callerName,
                                            isCallerIdName = true,
                                            callerIdName = lookedUp.callerName,
                                            callerIdAddress = lookedUp.address,
                                            isSuspectedSpam = cur.isSuspectedSpam || lookedUp.isSpam,
                                            spamType = lookedUp.spamType,
                                            spamScore = lookedUp.spamScore
                                        )
                                    } else {
                                        cur.copy(
                                            callerIdName = lookedUp.callerName,
                                            callerIdAddress = lookedUp.address
                                        )
                                    }
                                } else {
                                    cur
                                }
                            }
                        }
                    }
                }

                Call.State.OutgoingProgress -> {
                    trackedCalls.add(call)
                    ensureCallMeta(call, fallbackNumber = remoteNum, fallbackDisplay = remoteDisplay, isIncoming = false)
                    activeCall = call
                    val current = _callState.value
                    audioRouter.applyRoute(
                        core = core,
                        call = call,
                        speakerOn = current.isSpeakerOn,
                        micMuted = current.isMuted
                    )
                    _callState.update {
                        it.copy(
                            phase = CallPhase.OUTGOING_CALLING,
                            remoteNumber = remoteNum,
                            displayName = it.displayName.ifBlank { remoteDisplay },
                            isIncoming = false,
                            statusDetail = "Ringing…"
                        )
                    }
                    syncMultiCallUiState(core)
                }

                Call.State.OutgoingRinging -> {
                    trackedCalls.add(call)
                    ensureCallMeta(call, fallbackNumber = remoteNum, fallbackDisplay = remoteDisplay, isIncoming = false)
                    activeCall = call
                    val current = _callState.value
                    audioRouter.applyRoute(
                        core = core,
                        call = call,
                        speakerOn = current.isSpeakerOn,
                        micMuted = current.isMuted
                    )
                    val remoteHasAudio = runCatching {
                        call.remoteParams?.isAudioEnabled == true
                    }.getOrDefault(false)
                    if (shouldPlayLocalRingbackTone(callHasEarlyMedia, remoteHasAudio)) {
                        startRingbackTone()
                    } else {
                        stopRingbackTone()
                    }
                    _callState.update {
                        it.copy(
                            phase = CallPhase.OUTGOING_CALLING,
                            remoteNumber = remoteNum,
                            displayName = it.displayName.ifBlank { remoteDisplay },
                            isIncoming = false,
                            statusDetail = "Ringing…"
                        )
                    }
                    syncMultiCallUiState(core)
                }

                Call.State.OutgoingEarlyMedia -> {
                    trackedCalls.add(call)
                    ensureCallMeta(call, fallbackNumber = remoteNum, fallbackDisplay = remoteDisplay, isIncoming = false)
                    activeCall = call
                    callHasEarlyMedia = true
                    stopRingbackTone()
                    val current = _callState.value
                    audioRouter.applyRoute(
                        core = core,
                        call = call,
                        speakerOn = current.isSpeakerOn,
                        micMuted = current.isMuted
                    )
                    _callState.update {
                        it.copy(
                            phase = CallPhase.OUTGOING_CALLING,
                            remoteNumber = remoteNum,
                            displayName = it.displayName.ifBlank { remoteDisplay },
                            isIncoming = false,
                            isNoiseCancellationEnabled = noiseCancellationEnabled,
                            statusDetail = "Ringing…"
                        )
                    }
                    syncMultiCallUiState(core)
                }

                Call.State.Connected, Call.State.StreamsRunning -> {
                    trackedCalls.add(call)
                    val meta = ensureCallMeta(call, fallbackNumber = remoteNum, fallbackDisplay = remoteDisplay)
                    meta.wasConnected = true
                    if (!isCallInConference(call)) {
                        activeCall = call
                    } else if (activeCall == null) {
                        activeCall = call
                    }
                    callWasConnected = true
                    callWasDeclinedLocally = false
                    incomingRingStartMillis = 0L
                    stopRingbackTone()
                    SipTelecomBridge.markConnected()
                    val current = _callState.value
                    audioRouter.activateCallAudio(
                        core = core,
                        call = call,
                        speakerOn = current.isSpeakerOn,
                        micMuted = current.isMuted,
                        noiseCancellationEnabled = noiseCancellationEnabled,
                        micBoostDb = micBoostDb
                    )
                    SipTelecomBridge.syncSpeakerRoute(current.isSpeakerOn)
                    scheduleAudioRouteReinforcement(call)
                    startCallTimer()

                    // Start pre-bound call recording automatically when Auto-Record or Standby is on (1-on-1 leg)
                    var nowRecording = current.isRecording
                    val liveCount = liveTrackedCalls().size
                    if (liveCount == 1 &&
                        (autoRecordEnabled || current.recordingStandby) &&
                        !nowRecording &&
                        !recordingFinalizedForCall &&
                        state == Call.State.StreamsRunning
                    ) {
                        nowRecording = startNativeRecording(call)
                    }

                    val micMutedSafe = runCatching { call.microphoneMuted }.getOrDefault(false)
                    val answeredTransition = CallVibrationPolicy.resolveCallEventTransition(
                        previousPhase = _callState.value.phase,
                        nextPhase = CallPhase.CONNECTED
                    )
                    if (answeredTransition == CallEventVibrationType.ANSWERED) {
                        val vibStore = SecureSessionStore(appContext)
                        CallVibrationController.stopIncoming(appContext)
                        CallVibrationController.playCallEvent(
                            context = appContext,
                            enabled = vibStore.isCallEventVibrationEnabled(),
                            style = vibStore.getCallEventVibrationStyle()
                        )
                    }
                    _callState.update {
                        it.copy(
                            phase = CallPhase.CONNECTED,
                            isOnHold = false,
                            isMuted = micMutedSafe,
                            isRecording = nowRecording,
                            recordingStandby = if (nowRecording) false else it.recordingStandby,
                            recordingSourceLabel = if (nowRecording) "SIP Two-Way" else it.recordingSourceLabel,
                            isRecordingSilencedByOs = false
                        )
                    }
                    syncMultiCallUiState(core)
                }

                Call.State.Paused, Call.State.Pausing, Call.State.PausedByRemote -> {
                    if (activeCall === call) {
                        stopRingbackTone()
                    }
                    val otherLiveActive = trackedCalls.any {
                        it !== call && isSipCallLive(it) && isSipCallStreaming(it)
                    } || (isConferenceLocallyActive(core) && !conferenceHeldLocally)

                    if (!otherLiveActive) {
                        SipTelecomBridge.markHold(true)
                        _callState.update { current ->
                            if (!current.isActive) {
                                current
                            } else {
                                current.copy(
                                    phase = CallPhase.ON_HOLD,
                                    isOnHold = true,
                                    statusDetail = if (state == Call.State.PausedByRemote) "Held by remote" else "On Hold"
                                )
                            }
                        }
                    }
                    syncMultiCallUiState(core)
                }

                Call.State.End, Call.State.Error, Call.State.Released -> {
                    markCallTerminated(call)
                    val meta = callMetaById.remove(sipCallParticipantId(call))
                    val wasInTracked = trackedCalls.remove(call)
                    val remainingLive = liveTrackedCalls()
                    val snapshot = _callState.value

                    // Multi-call / conference partial disconnect: keep remaining callers alive!
                    if (remainingLive.isNotEmpty()) {
                        if (activeCall === call) {
                            stopRingbackTone()
                        }
                        if (state != Call.State.Released && meta != null) {
                            val dur = if (meta.wasConnected) {
                                ((System.currentTimeMillis() - meta.startedAtMillis) / 1000L).toInt().coerceAtLeast(1)
                            } else {
                                0
                            }
                            _completedCalls.tryEmit(
                                CompletedCallEvent(
                                    number = meta.number,
                                    displayName = meta.displayName.takeIf { it.isNotBlank() },
                                    accountSlot = meta.accountSlot,
                                    accountLabel = meta.accountLabel,
                                    isIncoming = meta.isIncoming,
                                    wasConnected = meta.wasConnected,
                                    wasDeclined = false,
                                    durationSeconds = dur,
                                    ringDurationSeconds = 0,
                                    endReason = if (state == Call.State.Error) message.ifBlank { "Call failed" } else "Completed"
                                )
                            )
                            if (state == Call.State.Error && message.isNotBlank()) {
                                _feedbackMessages.tryEmit("${meta.displayName.ifBlank { meta.number }}: $message")
                            }
                        }

                        // If conference dropped below 2 remote participants, gracefully collapse back to 1-on-1
                        val conf = currentConference(core)
                        if (conf != null) {
                            val remainingInConf = remainingLive.filter { isCallInConference(it) }
                            if (remainingInConf.size <= 1) {
                                val sole = remainingInConf.firstOrNull()
                                runCatching {
                                    if (sole != null) {
                                        conf.removeParticipant(sole)
                                    }
                                    conf.leave()
                                }
                                activeConference = null
                                conferenceHeldLocally = false
                                if (sole != null && remainingLive.size == 1 && isSipCallPaused(sole)) {
                                    runCatching { sole.resume() }
                                }
                            }
                        }

                        val currentActive = activeCall
                        if (currentActive === call || currentActive == null || !isSipCallLive(currentActive)) {
                            val nextPrimary = pickPreferredPrimaryCall(remainingLive)
                            activeCall = nextPrimary
                            // Auto-resume sole remaining locally-paused call if the other leg hung up
                            if (remainingLive.size == 1 && nextPrimary != null &&
                                runCatching { nextPrimary.state == Call.State.Paused }.getOrDefault(false) &&
                                !isConferenceLocallyActive(core)
                            ) {
                                runCatching { nextPrimary.resume() }
                            }
                        }

                        syncMultiCallUiState(core)
                        return
                    }

                    // Final call ended — full session teardown
                    if (state == Call.State.Error) {
                        val nativeReason = runCatching { call.reason?.name }.getOrNull() ?: "UNKNOWN"
                        SecureLogger.e(
                            TAG,
                            "SIP call ended with error (reason=$nativeReason, detail=${message.ifBlank { "none" }})"
                        )
                    }
                    val isTrackedCall = activeCall === call || wasInTracked
                    val isRealActive = isTrackedCall || (activeCall == null && snapshot.isActive && !wasAlreadyTerminated)

                    if (isTrackedCall || activeCall == null || core.callsNb == 0) {
                        stopRingbackTone()
                        cancelAudioRouteReinforcement()
                    }

                    val declinedLocally = callWasDeclinedLocally ||
                        (!callWasConnected && snapshot.isIncoming && runCatching { call.reason == Reason.Declined }.getOrDefault(false))

                    if (isTrackedCall || (activeCall == null && core.callsNb == 0)) {
                        finalizeRecordingIfNeeded(call, snapshot, emitToast = false)
                        val causeCode = when {
                            state == Call.State.Error -> DisconnectCause.ERROR
                            declinedLocally -> DisconnectCause.REJECTED
                            !callWasConnected && snapshot.isIncoming -> DisconnectCause.MISSED
                            else -> DisconnectCause.LOCAL
                        }
                        SipTelecomBridge.disconnect(causeCode)
                    }

                    if (isRealActive && state != Call.State.Released) {
                        val ringSecs = if (!callWasConnected && !declinedLocally && snapshot.isIncoming && incomingRingStartMillis > 0L) {
                            ((System.currentTimeMillis() - incomingRingStartMillis) / 1000L).toInt().coerceAtLeast(1)
                        } else {
                            0
                        }
                        val reason = when {
                            state == Call.State.Error -> message.ifBlank { "Call failed" }
                            declinedLocally -> "Declined"
                            !callWasConnected && snapshot.isIncoming -> "Missed"
                            !callWasConnected -> "Not connected"
                            else -> "Completed"
                        }
                        emitCompletedCall(
                            snapshot = snapshot,
                            wasConnected = callWasConnected,
                            wasDeclined = declinedLocally,
                            ringDurationSeconds = ringSecs,
                            endReason = reason
                        )
                        if (state == Call.State.Error && message.isNotBlank()) {
                            _feedbackMessages.tryEmit("Call error: $message")
                        }
                    }
                    if (isTrackedCall || (activeCall == null && core.callsNb == 0)) {
                        resetCallStateToIdle()
                        terminateLingeringCalls(core, preserveCall = null)
                    }
                }

                else -> Unit
            }
        }

        override fun onMessageReceived(core: Core, chatRoom: ChatRoom, message: ChatMessage) {
            if (!mizuBalanceEnabled) return
            runCatching {
                val headerParsed = MizuBalanceEngine.extractFromHeaders(
                    headerLookup = { name -> message.getCustomHeader(name) },
                    source = MizuBalanceSource.SIP_MESSAGE
                )
                val bodyText = buildString {
                    message.textContent?.takeIf { it.isNotBlank() }?.let { append(it) }
                    if (isEmpty()) {
                        @Suppress("DEPRECATION")
                        message.utf8Text?.takeIf { it.isNotBlank() }?.let { append(it) }
                    }
                    if (isEmpty()) {
                        message.contents.firstNotNullOfOrNull { content ->
                            content.utf8Text?.takeIf { it.isNotBlank() }
                                ?: content.stringBuffer?.takeIf { it.isNotBlank() }
                        }?.let { append(it) }
                    }
                }.trim()
                val fromUri = message.fromAddress?.asString().orEmpty()
                val parsed = headerParsed
                    ?: MizuBalanceEngine.parseSystemSipMessageBody(bodyText, fromUri)
                    ?: return
                val targetUser = chatRoom.localAddress?.username?.takeIf { it.isNotBlank() }
                    ?: message.toAddress?.username?.takeIf { it.isNotBlank() }
                    ?: message.localAddress?.username.orEmpty()
                val targetHost = chatRoom.localAddress?.domain?.takeIf { it.isNotBlank() }
                    ?: message.fromAddress?.domain?.takeIf { it.isNotBlank() }
                    ?: message.toAddress?.domain.orEmpty()
                val matched = findEligibleMizuAccount(targetUser = targetUser, targetHost = targetHost) ?: return
                emitMizuBalanceSignal(matched, parsed)
            }
        }

        override fun onNotifyReceived(core: Core, linphoneEvent: Event, notifiedEvent: String, body: Content?) {
            if (!mizuBalanceEnabled) return
            runCatching {
                val headerParsed = MizuBalanceEngine.extractFromHeaders(
                    headerLookup = { name -> linphoneEvent.getCustomHeader(name) },
                    source = MizuBalanceSource.SIP_NOTIFY
                )
                val bodyParsed = if (headerParsed == null) {
                    val text = runCatching { body?.utf8Text ?: body?.stringBuffer }.getOrNull().orEmpty()
                    MizuBalanceEngine.parseBalanceFromMessageText(text, MizuBalanceSource.SIP_NOTIFY)
                } else {
                    null
                }
                val parsed = headerParsed ?: bodyParsed ?: return
                val targetUser = runCatching {
                    linphoneEvent.to?.username?.takeIf { it.isNotBlank() }
                        ?: linphoneEvent.resource?.username?.takeIf { it.isNotBlank() }
                }.getOrNull().orEmpty()
                val targetHost = runCatching {
                    linphoneEvent.from?.domain?.takeIf { it.isNotBlank() }
                        ?: linphoneEvent.to?.domain?.takeIf { it.isNotBlank() }
                        ?: linphoneEvent.resource?.domain?.takeIf { it.isNotBlank() }
                }.getOrNull().orEmpty()
                val matched = findEligibleMizuAccount(targetUser = targetUser, targetHost = targetHost) ?: return
                emitMizuBalanceSignal(matched, parsed)
            }
        }

        override fun onInfoReceived(core: Core, call: Call, message: InfoMessage) {
            if (!mizuBalanceEnabled) return
            runCatching {
                val parsed = MizuBalanceEngine.extractFromHeaders(
                    headerLookup = { name -> message.getHeader(name) },
                    source = MizuBalanceSource.SIP_INFO
                ) ?: run {
                    val bodyText = runCatching { message.content?.utf8Text ?: message.content?.stringBuffer }.getOrNull().orEmpty()
                    MizuBalanceEngine.parseBalanceFromMessageText(bodyText, MizuBalanceSource.SIP_INFO)
                } ?: return
                val activeSlotIdx = (_callState.value.accountSlot - 1).coerceIn(0, (configuredAccounts.size - 1).coerceAtLeast(0))
                val matched = configuredAccounts.getOrNull(activeSlotIdx)
                    ?.takeIf { MizuBalanceEngine.isEligibleAccount(it) }
                    ?: findEligibleMizuAccount(
                        targetUser = call.callLog.localAddress?.username.orEmpty(),
                        targetHost = call.callLog.localAddress?.domain.orEmpty()
                    )
                    ?: return
                emitMizuBalanceSignal(matched, parsed)
            }
        }

        override fun onCallStatsUpdated(core: Core, call: Call, callStats: CallStats) {
            if (call != activeCall) return
            if (callStats.type != StreamType.Audio) return
            val computed = buildNetworkQualitySnapshot(call, callStats)
            reevaluateNetworkQualityProfile(liveQuality = computed, forceCodecReapply = false)
            _callState.update { state ->
                if (!state.isActive) {
                    state
                } else {
                    state.copy(
                        networkQuality = mergeNetworkQualityWithHistory(
                            state = state,
                            snapshot = computed,
                            elapsedSeconds = computeTelemetryElapsedSeconds(state, state.durationSeconds)
                        )
                    )
                }
            }
        }
    }

    fun setMizuBalanceEnabled(enabled: Boolean) {
        mizuBalanceEnabled = enabled
        runCatching { configureMizuSipPacketSniffer(Factory.instance()) }
    }

    /**
     * Triggers an immediate targeted SIP re-REGISTER and one-shot SUBSCRIBE balance probe for a
     * specific third-party account (isolated from BanglaCall/Weblink billing).
     */
    fun refreshMizuBalanceForAccount(accountId: String) {
        runOnMain {
            if (!mizuBalanceEnabled || !isSipFeatureEnabled || isManuallyOffline) return@runOnMain
            val linphoneCore = core ?: return@runOnMain
            val cfg = configuredAccounts.firstOrNull { it.id == accountId } ?: return@runOnMain
            if (!MizuBalanceEngine.isEligibleAccount(cfg)) return@runOnMain
            val account = linphoneAccountsById[accountId] ?: return@runOnMain
            runCatching { account.refreshRegister() }
            probeMizuBalanceViaSubscribe(linphoneCore, account, cfg, force = true)
        }
    }

    fun setDisplayNameResolver(resolver: (String) -> String?) {
        resolvedNameLookup = resolver
    }

    fun setPhotoUriResolver(resolver: (String) -> String?) {
        resolvedPhotoUriLookup = resolver
    }

    fun setAutoRecordEnabled(enabled: Boolean) {
        autoRecordEnabled = enabled
    }

    /**
     * Registers a synchronous callback fired immediately before answering or ending a call so
     * [SipForegroundService] halts ringtone playback and releases ring focus before VoIP audio
     * mode activates.
     */
    fun setBeforeCallAudioTransitionListener(listener: (() -> Unit)?) {
        beforeCallAudioTransitionListener = listener
    }

    private fun isDeviceLockedOrScreenOff(): Boolean {
        val keyguard = appContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val power = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val locked = keyguard?.isKeyguardLocked == true
        val screenOff = power?.isInteractive == false
        return locked || screenOff
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun ensureCoreInitialized(): Core? {
        if (core != null) return core
        return try {
            val factory = Factory.instance()
            configureMizuSipPacketSniffer(factory)
            val nativeLibDir = appContext.applicationInfo?.nativeLibraryDir
            if (!nativeLibDir.isNullOrBlank()) {
                runCatching { factory.setMspluginsDir(nativeLibDir) }
            }

            val configFile = File(appContext.filesDir, "linphonerc").absolutePath
            val config = factory.createConfigWithFactory(configFile, null)
            config.setBool("video", "capture", false)
            config.setBool("video", "display", false)
            config.setBool("video", "auto_initiate", false)
            config.setBool("video", "auto_accept", false)
            config.setBool("misc", "use_camera2_api", false)
            config.setBool("misc", "chat_enabled", true)
            config.setBool("misc", "store_friends", false)
            config.setBool("misc", "enable_remote_provisioning", false)
            config.setBool("misc", "use_rls_presence", false)
            config.setBool("misc", "auto_add_new_codecs", true)
            config.setString("misc", "friends_database_path", "")
            config.setString("misc", "chat_database_path", "")
            config.setBool("audio", "android_disable_audio_focus_requests", true)
            config.setBool("audio", "android_pause_calls_when_audio_focus_lost", false)
            config.setBool("rtp", "audio_adaptive_jitt_comp_enabled", true)
            config.setInt("rtp", "audio_jitt_comp", 100)
            config.setInt("rtp", "nortp_timeout", 60)
            config.setInt("rtp", "symmetric", 1)
            config.setBool("sip", "incoming_call_early_media", false)
            config.setInt("sip", "keep_alive_period", 25000)
            config.setBool("sip", "auto_net_state_mon", false)
            config.setString("sip", "media_encryption", "none")
            config.setBool("sip", "media_encryption_mandatory", false)
            config.setString("sound", "local_ring", "")
            config.setString("sound", "remote_ring", "")

            val created = factory.createCoreWithConfig(config, appContext)
            // Explicitly register the bundled native G.729 (bcg729) plugin into MSFactory and
            // refresh Core audio codecs (Android's libmediastreamer2 only auto-loads Linphone's
            // hardcoded BuildConfig.PLUGINS_ARRAY and ignores setMspluginsDir).
            val g729Ready = Bcg729PluginBridge.ensureG729Registered(created, nativeLibDir)
            if (!g729Ready) {
                SecureLogger.w(TAG, "Native G.729 codec plugin did not appear in Core audioPayloadTypes")
            }
            created.setUserAgent(
                "${BuildConfig.SIP_PROVIDER_NAME} ${BuildConfig.VERSION_NAME}",
                null
            )
            created.isVideoCaptureEnabled = false
            created.isVideoDisplayEnabled = false
            created.isVideoPreviewEnabled = false
            created.videoActivationPolicy?.let { policy ->
                policy.automaticallyInitiate = false
                policy.automaticallyAccept = false
                created.videoActivationPolicy = policy
            }
            runCatching {
                created.videoPayloadTypes.forEach { it.enable(false) }
            }

            // Use standard RTP by default so UDP/TCP IPTSP gateways (AmarIP, Weblink, etc.) never
            // stall or reject SDP offers; opportunistic SRTP is enabled per-call for TLS accounts.
            created.mediaEncryption = MediaEncryption.None
            created.isMediaEncryptionMandatory = false
            created.avpfMode = AVPFMode.Disabled
            created.useRfc2833ForDtmf = true
            created.useInfoForDtmf = false
            created.isEchoCancellationEnabled = noiseCancellationEnabled
            created.isMicEnabled = false
            created.micGainDb = micBoostDb.toFloat()
            created.playbackGainDb = 0f
            created.ring = null
            created.ringback = null
            created.remoteRingbackTone = null
            created.isNativeRingingEnabled = false
            runCatching { created.enableChat() }
            created.isKeepAliveEnabled = true
            created.isIpv6Enabled = false
            audioRouter.applyMicBoost(created, null, micBoostDb)
            audioRouter.applyNoiseCancellation(created, noiseCancellationEnabled)

            applySavedAudioCodecsToCore(created)
            reevaluateNetworkQualityProfile(liveQuality = null, forceCodecReapply = true, targetCore = created)

            // Enable ephemeral local ports for UDP, TCP, and TLS so per-account transport works seamlessly
            val transports = created.transports
            transports.udpPort = -1
            transports.tcpPort = -1
            transports.tlsPort = -1
            created.transports = transports

            created.addListener(coreListener)
            created.start()
            configureMizuSipPacketSniffer(factory)
            created.isNetworkReachable = isNetworkAvailable
            created.reloadSoundDevices()
            core = created
            created
        } catch (t: Throwable) {
            SecureLogger.e(TAG, "Failed to initialize Linphone Core", t)
            _connectionState.value = SipConnectionState.ERROR
            _accountStatus.update {
                it.copy(
                    state = SipConnectionState.ERROR,
                    statusMessage = "SIP engine unavailable: ${t.localizedMessage ?: "init error"}"
                )
            }
            null
        }
    }

    /**
     * Synchronizes and simultaneously registers 1..5 ordered SIP accounts with per-account
     * transport (UDP/TCP/TLS), port, authentication username, and optional outbound proxy.
     * Respects individual account pause states stored in [pausedAccountIds].
     */
    fun syncAccounts(
        accounts: List<SipAccountConfig>,
        goOnline: Boolean = true,
        pausedIds: Set<String>? = null
    ) {
        runOnMain {
            val limited = accounts.take(MAX_SIP_ACCOUNTS)
            val nextPaused = LinkedHashSet(pausedAccountIds)
            if (pausedIds != null) {
                nextPaused.clear()
                nextPaused.addAll(pausedIds)
            }
            val validIds = limited.map { it.id }.toSet()
            nextPaused.retainAll(validIds)
            if (!goOnline) {
                nextPaused.addAll(validIds)
            }

            if (!isSipFeatureEnabled) {
                configuredAccounts = limited
                pausedAccountIds.clear()
                pausedAccountIds.addAll(nextPaused)
                SecureSessionStore(appContext).setPausedSipAccountIds(pausedAccountIds)
                _accountStates.value = emptyList()
                _connectionState.value = SipConnectionState.OFFLINE
                _accountStatus.value = SipAccountStatus(
                    state = SipConnectionState.OFFLINE,
                    statusMessage = "SIP off"
                )
                updateForegroundServicePolicy()
                return@runOnMain
            }

            if (limited.isNotEmpty() &&
                configuredAccounts == limited &&
                nextPaused == pausedAccountIds &&
                linphoneAccountsById.size == limited.size &&
                core != null
            ) {
                val onlineNow = isNetworkCurrentlyAvailable()
                isNetworkAvailable = onlineNow
                if (onlineNow && !isManuallyOffline && limited.any { shouldRegisterAccount(it) }) {
                    runCatching {
                        core?.isNetworkReachable = true
                        core?.refreshRegisters()
                    }
                }
                updateForegroundServicePolicy()
                return@runOnMain
            }

            configuredAccounts = limited
            pausedAccountIds.clear()
            pausedAccountIds.addAll(nextPaused)
            SecureSessionStore(appContext).setPausedSipAccountIds(pausedAccountIds)
            isManuallyOffline = limited.isNotEmpty() && limited.all { pausedAccountIds.contains(it.id) }

            if (limited.isEmpty()) {
                logout()
                return@runOnMain
            }

            val onlineNow = isNetworkCurrentlyAvailable()
            isNetworkAvailable = onlineNow
            val linphoneCore = ensureCoreInitialized() ?: return@runOnMain
            linphoneCore.isNetworkReachable = onlineNow

            try {
                linphoneCore.clearAccounts()
                linphoneCore.clearAllAuthInfo()
                linphoneAccountsById.clear()

                val factory = Factory.instance()
                val initialStates = mutableListOf<SipAccountRuntimeState>()
                var primaryAccount: Account? = null

                limited.forEachIndexed { idx, acc ->
                    val cleanUser = acc.username.trim()
                    val cleanAuthUser = acc.authUsername.trim().ifBlank { null }
                    val domain = acc.serverDomain.trim().ifBlank { SIP_DEFAULT_DOMAIN }
                    val port = acc.effectivePort
                    val linphoneTransport = acc.transport.toLinphoneTransport()
                    val isAccPaused = pausedAccountIds.contains(acc.id)
                    val authInfo = factory.createAuthInfo(
                        cleanUser,
                        cleanAuthUser,
                        acc.password,
                        null,
                        null,
                        domain,
                        null
                    )
                    linphoneCore.addAuthInfo(authInfo)

                    val accountParams = linphoneCore.createAccountParams()
                    accountParams.identityAddress = factory.createAddress("sip:$cleanUser@$domain")

                    val serverAddress = factory.createAddress("sip:$domain:$port")
                    serverAddress?.transport = linphoneTransport
                    accountParams.serverAddress = serverAddress

                    val rawProxy = acc.outboundProxy.trim()
                    if (rawProxy.isNotEmpty()) {
                        val normalizedProxy = if (
                            rawProxy.startsWith("sip:", ignoreCase = true) ||
                            rawProxy.startsWith("sips:", ignoreCase = true)
                        ) {
                            rawProxy
                        } else {
                            "sip:$rawProxy"
                        }
                        val proxyAddr = runCatching { factory.createAddress(normalizedProxy) }.getOrNull()
                        if (proxyAddr != null) {
                            proxyAddr.transport = linphoneTransport
                            accountParams.routesAddresses = arrayOf(proxyAddr)
                        } else {
                            SecureLogger.w(TAG, "Ignoring malformed outbound proxy for account slot")
                        }
                    }

                    val registerNow = shouldRegisterAccount(acc)
                    accountParams.isRegisterEnabled = registerNow
                    accountParams.expires = 900
                    accountParams.avpfMode = AVPFMode.Disabled
                    accountParams.isRtpBundleEnabled = false

                    val natPolicy = linphoneCore.createNatPolicy()
                    natPolicy.isIceEnabled = false
                    natPolicy.isStunEnabled = false
                    natPolicy.isTurnEnabled = false
                    accountParams.natPolicy = natPolicy

                    val linphoneAccount = linphoneCore.createAccount(accountParams)
                    linphoneCore.addAccount(linphoneAccount)
                    linphoneAccountsById[acc.id] = linphoneAccount
                    if (idx == 0) primaryAccount = linphoneAccount

                    val initConnState = when {
                        isAccPaused || !onlineNow -> SipConnectionState.OFFLINE
                        !acc.receiveIncomingCalls -> SipConnectionState.REGISTERED
                        !registerNow -> SipConnectionState.OFFLINE
                        else -> SipConnectionState.CONNECTING
                    }
                    val initStatusMsg = when {
                        isAccPaused -> "Paused"
                        !onlineNow -> "No internet"
                        !acc.receiveIncomingCalls -> "Outbound only"
                        !registerNow -> "App backgrounded"
                        else -> "Registering ${acc.transport.label}…"
                    }
                    initialStates.add(
                        SipAccountRuntimeState(
                            id = acc.id,
                            slotIndex = idx + 1,
                            displayName = acc.displayName,
                            username = cleanUser,
                            serverDomain = domain,
                            serverPort = port,
                            outboundProxy = rawProxy,
                            transport = acc.transport,
                            state = initConnState,
                            isPaused = isAccPaused,
                            receiveIncomingCalls = acc.receiveIncomingCalls,
                            keepAliveInBackground = acc.keepAliveInBackground,
                            statusMessage = initStatusMsg
                        )
                    )
                }

                primaryAccount?.let { linphoneCore.defaultAccount = it }
                _accountStates.value = initialStates
                recomputeAggregateStatus()
                updateForegroundServicePolicy()
            } catch (t: Throwable) {
                SecureLogger.e(TAG, "Multi-account SIP sync failed", t)
                _connectionState.value = SipConnectionState.ERROR
                _accountStatus.update {
                    it.copy(
                        state = SipConnectionState.ERROR,
                        statusMessage = t.localizedMessage ?: "Failed to configure SIP accounts"
                    )
                }
            }
        }
    }

    /**
     * Updates slot priority (1..5) without tearing down active registrations.
     */
    fun reorderAccounts(reordered: List<SipAccountConfig>) {
        runOnMain {
            val limited = reordered.take(MAX_SIP_ACCOUNTS)
            configuredAccounts = limited
            val stateById = _accountStates.value.associateBy { it.id }

            _accountStates.value = limited.mapIndexed { idx, acc ->
                val existing = stateById[acc.id]
                val pausedNow = pausedAccountIds.contains(acc.id)
                SipAccountRuntimeState(
                    id = acc.id,
                    slotIndex = idx + 1,
                    displayName = acc.displayName,
                    username = acc.username,
                    serverDomain = acc.serverDomain,
                    serverPort = acc.effectivePort,
                    outboundProxy = acc.outboundProxy,
                    transport = acc.transport,
                    state = if (pausedNow) SipConnectionState.OFFLINE else (existing?.state ?: SipConnectionState.OFFLINE),
                    isPaused = pausedNow,
                    receiveIncomingCalls = acc.receiveIncomingCalls,
                    keepAliveInBackground = acc.keepAliveInBackground,
                    statusMessage = if (pausedNow) "Paused" else (existing?.statusMessage ?: "Offline")
                )
            }

            val firstId = limited.firstOrNull()?.id
            val newPrimary = firstId?.let { linphoneAccountsById[it] }
            if (newPrimary != null) {
                runCatching { core?.defaultAccount = newPrimary }
            }
            recomputeAggregateStatus()
        }
    }

    /**
     * Enables or disables the entire SIP subsystem (used by the Default Phone master SIP toggle).
     * When turned off, saved accounts stay intact in [SecureSessionStore] while Linphone
     * registrations are torn down and [SipForegroundService] is stopped.
     */
    fun setSipFeatureEnabled(enabled: Boolean, savedAccounts: List<SipAccountConfig> = emptyList()) {
        runOnMain {
            isSipFeatureEnabled = enabled
            if (!enabled) {
                if (!_callState.value.isActive) {
                    core?.let { linphoneCore ->
                        runCatching {
                            linphoneAccountsById.values.forEach { account ->
                                val params = account.params.clone()
                                params.isRegisterEnabled = false
                                account.params = params
                            }
                            linphoneCore.clearAccounts()
                            linphoneCore.clearAllAuthInfo()
                        }
                    }
                    linphoneAccountsById.clear()
                }
                _accountStates.value = emptyList()
                _connectionState.value = SipConnectionState.OFFLINE
                _accountStatus.value = SipAccountStatus(
                    state = SipConnectionState.OFFLINE,
                    statusMessage = "SIP off"
                )
                updateForegroundServicePolicy()
            } else {
                val targetAccounts = savedAccounts.ifEmpty { configuredAccounts }
                if (targetAccounts.isNotEmpty()) {
                    syncAccounts(
                        accounts = targetAccounts,
                        goOnline = true,
                        pausedIds = SecureSessionStore(appContext).getPausedSipAccountIds()
                    )
                }
            }
        }
    }

    /**
     * Tracks app foreground/background transitions so accounts with `keepAliveInBackground = false`
     * unregister cleanly when backgrounded and stop [SipForegroundService] if no active account
     * requires background keep-alive.
     */
    fun setAppInForeground(inForeground: Boolean) {
        runOnMain {
            val changed = isAppInForeground != inForeground
            isAppInForeground = inForeground
            if (!isSipFeatureEnabled || configuredAccounts.isEmpty()) {
                updateForegroundServicePolicy()
                return@runOnMain
            }
            val linphoneCore = core
            if (linphoneCore != null && linphoneAccountsById.isNotEmpty()) {
                var needsRefresh = false
                configuredAccounts.forEach { acc ->
                    val target = linphoneAccountsById[acc.id] ?: return@forEach
                    val shouldReg = shouldRegisterAccount(acc)
                    if (target.params.isRegisterEnabled != shouldReg) {
                        runCatching {
                            val params = target.params.clone()
                            params.isRegisterEnabled = shouldReg
                            target.params = params
                        }
                        if (shouldReg) needsRefresh = true
                    }
                }
                if (inForeground && (needsRefresh || changed)) {
                    if (shouldSweepLingeringCallsOnNetworkChange(
                            hasTrackedActiveCall = activeCall != null,
                            hasActiveUiCall = _callState.value.isActive
                        )
                    ) {
                        terminateLingeringCalls(linphoneCore, preserveCall = null)
                    }
                    val hasAnyRegisteredTarget = configuredAccounts.any { shouldRegisterAccount(it) }
                    if (hasAnyRegisteredTarget && isNetworkCurrentlyAvailable()) {
                        runCatching {
                            linphoneCore.isNetworkReachable = true
                            linphoneCore.refreshRegisters()
                        }
                    }
                }
                if (!inForeground) {
                    _accountStates.update { list ->
                        list.map { item ->
                            val cfg = configuredAccounts.firstOrNull { it.id == item.id }
                            if (cfg != null && !item.isPaused && cfg.receiveIncomingCalls && !cfg.keepAliveInBackground) {
                                item.copy(
                                    state = SipConnectionState.OFFLINE,
                                    statusMessage = "App backgrounded"
                                )
                            } else {
                                item
                            }
                        }
                    }
                    recomputeAggregateStatus()
                }
            }
            updateForegroundServicePolicy()
        }
    }

    fun shouldKeepBackgroundServiceAliveNow(): Boolean {
        return shouldKeepServiceAliveInBackground(
            sipFeatureEnabled = isSipFeatureEnabled,
            accounts = configuredAccounts,
            pausedIds = pausedAccountIds,
            hasActiveCall = _callState.value.isActive
        )
    }

    private fun shouldRegisterAccount(acc: SipAccountConfig): Boolean {
        if (!isSipFeatureEnabled) return false
        if (pausedAccountIds.contains(acc.id)) return false
        if (!acc.receiveIncomingCalls) return false
        return isAppInForeground || acc.keepAliveInBackground
    }

    private fun updateForegroundServicePolicy() {
        val keepAlive = shouldKeepBackgroundServiceAliveNow()
        if (keepAlive) {
            SipForegroundService.start(appContext)
        } else {
            SipForegroundService.stop(appContext)
        }
    }

    /**
     * Pauses (takes offline) or resumes a single configured SIP account independently.
     */
    fun setAccountPaused(accountId: String, paused: Boolean) {
        runOnMain {
            val accCfg = configuredAccounts.firstOrNull { it.id == accountId } ?: return@runOnMain
            if (paused) {
                pausedAccountIds.add(accountId)
            } else {
                pausedAccountIds.remove(accountId)
            }
            SecureSessionStore(appContext).setPausedSipAccountIds(pausedAccountIds)
            isManuallyOffline = configuredAccounts.isNotEmpty() &&
                configuredAccounts.all { pausedAccountIds.contains(it.id) }

            val linphoneCore = core
            val targetAccount = linphoneAccountsById[accountId]
            if (linphoneCore == null || targetAccount == null) {
                if (configuredAccounts.isNotEmpty() && isSipFeatureEnabled) {
                    syncAccounts(configuredAccounts, goOnline = true, pausedIds = pausedAccountIds.toSet())
                } else {
                    updateForegroundServicePolicy()
                }
                return@runOnMain
            }

            val shouldReg = shouldRegisterAccount(accCfg)
            runCatching {
                val params = targetAccount.params.clone()
                params.isRegisterEnabled = shouldReg
                targetAccount.params = params
            }

            _accountStates.update { list ->
                list.map { item ->
                    if (item.id == accountId) {
                        val outboundOnly = !paused && !accCfg.receiveIncomingCalls
                        item.copy(
                            isPaused = paused,
                            state = when {
                                paused -> SipConnectionState.OFFLINE
                                outboundOnly -> if (isNetworkAvailable) SipConnectionState.REGISTERED else SipConnectionState.OFFLINE
                                else -> SipConnectionState.CONNECTING
                            },
                            statusMessage = when {
                                paused -> "Paused"
                                outboundOnly -> if (isNetworkAvailable) "Outbound only" else "No internet"
                                else -> "Registering ${item.transport.label}…"
                            }
                        )
                    } else {
                        item
                    }
                }
            }
            recomputeAggregateStatus()
            updateForegroundServicePolicy()
            if (shouldReg) {
                runCatching { linphoneCore.refreshRegisters() }
            }
        }
    }

    fun toggleAccountPaused(accountId: String): Boolean {
        val nextPaused = !pausedAccountIds.contains(accountId)
        setAccountPaused(accountId, nextPaused)
        return nextPaused
    }

    /**
     * Toggles UDP registration online/offline across all configured accounts.
     */
    fun setOnline(online: Boolean) {
        runOnMain {
            if (online) {
                pausedAccountIds.clear()
            } else {
                pausedAccountIds.addAll(configuredAccounts.map { it.id })
            }
            SecureSessionStore(appContext).setPausedSipAccountIds(pausedAccountIds)
            isManuallyOffline = !online
            val linphoneCore = core
            if (linphoneCore == null || linphoneAccountsById.isEmpty()) {
                if (online && isSipFeatureEnabled && configuredAccounts.isNotEmpty()) {
                    syncAccounts(configuredAccounts, goOnline = true, pausedIds = emptySet())
                } else {
                    updateForegroundServicePolicy()
                }
                return@runOnMain
            }

            configuredAccounts.forEach { acc ->
                val account = linphoneAccountsById[acc.id] ?: return@forEach
                val shouldReg = online && shouldRegisterAccount(acc)
                runCatching {
                    val params = account.params.clone()
                    params.isRegisterEnabled = shouldReg
                    account.params = params
                }
            }

            _accountStates.update { list ->
                list.map { item ->
                    val cfg = configuredAccounts.firstOrNull { it.id == item.id }
                    val outboundOnly = online && cfg?.receiveIncomingCalls == false
                    item.copy(
                        isPaused = !online,
                        state = when {
                            !online -> SipConnectionState.OFFLINE
                            outboundOnly -> if (isNetworkAvailable) SipConnectionState.REGISTERED else SipConnectionState.OFFLINE
                            else -> SipConnectionState.CONNECTING
                        },
                        statusMessage = when {
                            !online -> "Paused"
                            outboundOnly -> if (isNetworkAvailable) "Outbound only" else "No internet"
                            else -> "Registering ${item.transport.label}…"
                        }
                    )
                }
            }
            recomputeAggregateStatus()
            updateForegroundServicePolicy()
            if (online && configuredAccounts.any { shouldRegisterAccount(it) }) {
                runCatching { linphoneCore.refreshRegisters() }
            }
        }
    }

    fun toggleOnline(): Boolean {
        val nextOnline = isManuallyOffline || _connectionState.value == SipConnectionState.OFFLINE
        setOnline(nextOnline)
        return nextOnline
    }

    fun refreshRegistrationIfLoggedIn() {
        runOnMain {
            if (!isSipFeatureEnabled || isManuallyOffline) return@runOnMain
            val linphoneCore = core ?: return@runOnMain
            if (configuredAccounts.any { shouldRegisterAccount(it) } && linphoneAccountsById.isNotEmpty()) {
                runCatching { linphoneCore.refreshRegisters() }
            }
        }
    }

    fun logout() {
        runOnMain {
            hangup()
            core?.let { linphoneCore ->
                terminateLingeringCalls(linphoneCore, preserveCall = null)
                runCatching {
                    linphoneAccountsById.values.forEach { account ->
                        val params = account.params.clone()
                        params.isRegisterEnabled = false
                        account.params = params
                    }
                    linphoneCore.clearAccounts()
                    linphoneCore.clearAllAuthInfo()
                }
            }
            configuredAccounts = emptyList()
            linphoneAccountsById.clear()
            pausedAccountIds.clear()
            isManuallyOffline = false
            _accountStates.value = emptyList()
            _connectionState.value = SipConnectionState.OFFLINE
            _accountStatus.value = SipAccountStatus(
                state = SipConnectionState.OFFLINE,
                statusMessage = "Signed out"
            )
            SipForegroundService.stop(appContext)
        }
    }

    fun makeCall(number: String, displayName: String? = null, accountIndex: Int = 0) {
        runOnMain {
            val cleaned = number.trim().replace(" ", "")
            if (cleaned.isEmpty()) {
                _feedbackMessages.tryEmit("Enter a phone number to dial")
                return@runOnMain
            }

            val linphoneCore = ensureCoreInitialized()
            if (linphoneCore == null || configuredAccounts.isEmpty()) {
                _feedbackMessages.tryEmit("Add a CLros Phone account before placing SIP calls")
                return@runOnMain
            }

            if (!CallOverlayPresentationPolicy.canPlaceOutgoingCall(
                    hasActiveSimCall = com.clros.telecom.SimCallBridge.callState.value.isActive,
                    hasActiveSipCall = _callState.value.isActive
                )
            ) {
                _feedbackMessages.tryEmit(appContext.getString(com.clros.R.string.error_call_not_sent_active_call))
                return@runOnMain
            }

            val safeIndex = accountIndex.coerceIn(0, (configuredAccounts.size - 1).coerceAtLeast(0))
            val chosenConfig = configuredAccounts[safeIndex]
            val lineLabel = chosenConfig.callLineLabel(safeIndex + 1)
            if (pausedAccountIds.contains(chosenConfig.id)) {
                _feedbackMessages.tryEmit("$lineLabel is paused — resume it from the SIP menu to call")
                return@runOnMain
            }

            val chosenLinphoneAccount = linphoneAccountsById[chosenConfig.id] ?: linphoneCore.defaultAccount
            if (chosenLinphoneAccount == null) {
                _feedbackMessages.tryEmit("SIP account not ready — please wait a moment")
                return@runOnMain
            }

            val resolvedName = displayName ?: resolvedNameLookup?.invoke(cleaned).orEmpty()
            val resolvedPhoto = resolvedPhotoUriLookup?.invoke(cleaned)
            val domain = chosenConfig.serverDomain.trim().ifBlank { SIP_DEFAULT_DOMAIN }
            val sipUri = when {
                cleaned.startsWith("sip:", ignoreCase = true) -> cleaned
                cleaned.contains("@") -> "sip:$cleaned"
                else -> "sip:$cleaned@$domain"
            }

            val remoteAddress = runCatching { linphoneCore.interpretUrl(sipUri) }
                .onFailure { err -> SecureLogger.e(TAG, "Failed parsing SIP destination URI", err) }
                .getOrNull()
            if (remoteAddress == null) {
                _feedbackMessages.tryEmit("Invalid SIP destination: $cleaned")
                return@runOnMain
            }

            val callParams = runCatching { linphoneCore.createCallParams(null) }
                .onFailure { err -> SecureLogger.e(TAG, "Failed creating SIP call parameters", err) }
                .getOrNull()
            if (callParams == null) {
                _feedbackMessages.tryEmit("Unable to prepare call parameters")
                return@runOnMain
            }

            var recFile: File? = null
            val call = try {
                callParams.isAudioEnabled = true
                callParams.isVideoEnabled = false
                callParams.mediaEncryption = resolveMediaEncryptionForTransport(chosenConfig.transport)
                callParams.account = chosenLinphoneAccount

                // Pre-bind recording WAV target BEFORE invite so Linphone recording captures both sides cleanly
                recFile = runCatching { createRecordingFile(cleaned) }.getOrNull()
                if (recFile != null) {
                    callParams.recordFile = recFile.absolutePath
                }
                preparedRecordingFile = recFile
                recordingCapturedAudio = false
                recordingFinalizedForCall = false

                runCatching { linphoneCore.reloadSoundDevices() }
                audioRouter.activateCallAudio(
                    core = linphoneCore,
                    call = null,
                    speakerOn = false,
                    micMuted = false,
                    noiseCancellationEnabled = noiseCancellationEnabled,
                    micBoostDb = micBoostDb
                )

                terminateLingeringCalls(linphoneCore, preserveCall = null)
                isPlacingOutgoingCall = true
                linphoneCore.inviteAddressWithParams(remoteAddress, callParams)
            } catch (t: Throwable) {
                SecureLogger.e(TAG, "Outgoing SIP invite threw exception", t)
                null
            } finally {
                isPlacingOutgoingCall = false
            }

            if (call == null) {
                audioRouter.releaseCallAudio()
                recFile?.let { cleanupUnusedRecordingFile(it) }
                preparedRecordingFile = null
                _feedbackMessages.tryEmit("Unable to initiate SIP call")
                return@runOnMain
            }

            com.clros.telecom.CrossCallCoordinator.onLineBecameActive(
                line = com.clros.telecom.ActiveCallLineType.SIP,
                otherLineActive = com.clros.telecom.SimCallBridge.callState.value.isActive
            )

            trackedCalls.clear()
            callMetaById.clear()
            activeConference = null
            conferenceHeldLocally = false
            trackedCalls.add(call)
            ensureCallMeta(
                call = call,
                fallbackNumber = cleaned,
                fallbackDisplay = resolvedName,
                fallbackPhoto = resolvedPhoto,
                fallbackSlot = safeIndex + 1,
                fallbackLabel = lineLabel,
                isIncoming = false
            )
            activeCall = call
            callWasConnected = false
            callHasEarlyMedia = false
            runCatching {
                audioRouter.applyRoute(
                    core = linphoneCore,
                    call = call,
                    speakerOn = false,
                    micMuted = false
                )
            }
            val outgoingFlags = CallOverlayPresentationPolicy.onOutgoingCallStarted()
            val cachedPlaceCallerId = runCatching {
                com.clros.callerid.CallerIdRepository.getInstance(appContext).findCachedSync(cleaned)
            }.getOrNull()
            val hasPlaceSavedContact = resolvedName.isNotBlank()
            val effectivePlaceName = resolvedName.ifBlank { cachedPlaceCallerId?.callerName.orEmpty() }
            val placeIsCallerId = !hasPlaceSavedContact && cachedPlaceCallerId != null
            _callState.value = CallUiState(
                phase = CallPhase.OUTGOING_CALLING,
                callSessionId = CallSessionIdGenerator.next(),
                callStartedAtMillis = System.currentTimeMillis(),
                remoteNumber = cleaned,
                displayName = effectivePlaceName,
                photoUri = resolvedPhoto,
                isCallerIdName = placeIsCallerId,
                callerIdName = cachedPlaceCallerId?.callerName.orEmpty(),
                callerIdAddress = cachedPlaceCallerId?.address.orEmpty(),
                isSuspectedSpam = if (hasPlaceSavedContact) false else (cachedPlaceCallerId?.isSpam == true),
                spamType = if (hasPlaceSavedContact) "" else cachedPlaceCallerId?.spamType.orEmpty(),
                spamScore = if (hasPlaceSavedContact) 0 else (cachedPlaceCallerId?.spamScore ?: 0),
                accountSlot = safeIndex + 1,
                accountLabel = lineLabel,
                isIncoming = false,
                isMinimized = outgoingFlags.isMinimized,
                showFloatingOverlay = outgoingFlags.showFloatingOverlay,
                recordingStandby = autoRecordEnabled,
                statusDetail = "Calling…",
                networkQuality = initialNetworkQuality()
            )
            SipTelecomBridge.reportOutgoingCall(
                context = appContext,
                remoteNumber = cleaned,
                displayName = effectivePlaceName
            )
            SipForegroundService.start(appContext)
            CallActivity.launch(appContext)
        }
    }

    /**
     * Places an additional SIP call on the active SIP account to establish or expand a local
     * audio SIP conference. Strictly blocks mixing with an active SIM call and enforces all
     * conference guardrails with automatic recovery if dialing fails.
     */
    fun placeAdditionalCall(number: String, displayName: String? = null) {
        runOnMain {
            val hasActiveSim = com.clros.telecom.SimCallBridge.callState.value.isActive
            val linphoneCore = core
            if (linphoneCore == null || configuredAccounts.isEmpty()) {
                _feedbackMessages.tryEmit("SIP engine is not ready")
                return@runOnMain
            }

            val liveCalls = liveTrackedCalls()
            val nonConferenceCalls = liveCalls.filter { !isCallInConference(it) }
            val hasConference = isConferenceLocallyActive(linphoneCore)
            if ((hasConference && nonConferenceCalls.isNotEmpty()) || (!hasConference && nonConferenceCalls.size >= 2)) {
                _feedbackMessages.tryEmit("Merge or end one of the current calls before adding another caller")
                return@runOnMain
            }

            val hasIncomingWaiting = liveCalls.any {
                val st = runCatching { it.state }.getOrNull()
                st == Call.State.IncomingReceived || st == Call.State.IncomingEarlyMedia
            }
            val existingNumbers = liveCalls.map { ensureCallMeta(it).number }

            when (val check = CallConferencePolicy.validateAddCall(
                isSimCall = false,
                hasOtherTransportActive = hasActiveSim,
                currentPhase = _callState.value.phase,
                hasIncomingWaitingCall = hasIncomingWaiting,
                existingParticipantNumbers = existingNumbers,
                targetNumber = number
            )) {
                is ConferenceActionCheck.Blocked -> {
                    _feedbackMessages.tryEmit(check.reason)
                    return@runOnMain
                }
                ConferenceActionCheck.Allowed -> Unit
            }

            val cleaned = number.trim().replace(" ", "")
            val currentSlot = (_callState.value.accountSlot - 1).coerceIn(0, configuredAccounts.lastIndex)
            val chosenConfig = configuredAccounts[currentSlot]
            val lineLabel = chosenConfig.callLineLabel(currentSlot + 1)
            if (pausedAccountIds.contains(chosenConfig.id)) {
                _feedbackMessages.tryEmit("$lineLabel is paused — resume it from the SIP menu")
                return@runOnMain
            }
            val chosenLinphoneAccount = linphoneAccountsById[chosenConfig.id] ?: linphoneCore.defaultAccount
            if (chosenLinphoneAccount == null) {
                _feedbackMessages.tryEmit("SIP account not ready — please wait a moment")
                return@runOnMain
            }

            val domain = chosenConfig.serverDomain.trim().ifBlank { SIP_DEFAULT_DOMAIN }
            val sipUri = when {
                cleaned.startsWith("sip:", ignoreCase = true) -> cleaned
                cleaned.contains("@") -> "sip:$cleaned"
                else -> "sip:$cleaned@$domain"
            }
            val remoteAddress = linphoneCore.interpretUrl(sipUri)
            if (remoteAddress == null) {
                _feedbackMessages.tryEmit("Invalid SIP destination: $cleaned")
                return@runOnMain
            }
            val callParams = linphoneCore.createCallParams(null)
            if (callParams == null) {
                _feedbackMessages.tryEmit("Unable to prepare call parameters")
                return@runOnMain
            }
            callParams.isAudioEnabled = true
            callParams.isVideoEnabled = false
            callParams.mediaEncryption = resolveMediaEncryptionForTransport(chosenConfig.transport)
            callParams.account = chosenLinphoneAccount

            // Hold current foreground call or step out of active conference before dialing the new leg
            val wasInActiveConference = hasConference && !conferenceHeldLocally
            val previousForegroundCall = activeCall
            runCatching {
                if (wasInActiveConference) {
                    val conf = currentConference(linphoneCore)
                    if (conf != null) conf.leave() else linphoneCore.leaveConference()
                    conferenceHeldLocally = true
                } else if (previousForegroundCall != null) {
                    finalizeRecordingIfNeeded(previousForegroundCall, _callState.value, emitToast = false)
                    if (isSipCallStreaming(previousForegroundCall)) {
                        previousForegroundCall.pause()
                    }
                }
            }

            val newCall = try {
                isPlacingOutgoingCall = true
                linphoneCore.inviteAddressWithParams(remoteAddress, callParams)
            } catch (err: Throwable) {
                SecureLogger.e(TAG, "Failed placing additional SIP call", err)
                null
            } finally {
                isPlacingOutgoingCall = false
            }

            if (newCall == null) {
                // Roll back hold state so the existing call/conference resumes cleanly
                runCatching {
                    if (wasInActiveConference) {
                        val conf = currentConference(linphoneCore)
                        if (conf != null) conf.enter() else linphoneCore.enterConference()
                        conferenceHeldLocally = false
                    } else if (previousForegroundCall != null && isSipCallPaused(previousForegroundCall)) {
                        previousForegroundCall.resume()
                    }
                }
                _feedbackMessages.tryEmit("Unable to place additional SIP call")
                syncMultiCallUiState(linphoneCore)
                return@runOnMain
            }

            val resolvedName = displayName ?: resolvedNameLookup?.invoke(cleaned).orEmpty()
            val resolvedPhoto = resolvedPhotoUriLookup?.invoke(cleaned)
            trackedCalls.add(newCall)
            ensureCallMeta(
                call = newCall,
                fallbackNumber = cleaned,
                fallbackDisplay = resolvedName,
                fallbackPhoto = resolvedPhoto,
                fallbackSlot = currentSlot + 1,
                fallbackLabel = lineLabel,
                isIncoming = false
            )
            activeCall = newCall
            audioRouter.applyRoute(
                core = linphoneCore,
                call = newCall,
                speakerOn = _callState.value.isSpeakerOn,
                micMuted = _callState.value.isMuted
            )
            syncMultiCallUiState(linphoneCore)
        }
    }

    @Volatile
    private var inFlightMultiCallOp: Boolean = false

    /**
     * Merges all connected SIP call legs into a local audio-only Linphone conference mixer.
     */
    fun mergeCalls() {
        runOnMain {
            if (inFlightMultiCallOp) {
                _feedbackMessages.tryEmit("Call merge already in progress")
                return@runOnMain
            }
            val linphoneCore = core
            if (linphoneCore == null) {
                _feedbackMessages.tryEmit("SIP engine is not ready")
                return@runOnMain
            }
            inFlightMultiCallOp = true
            try {
            val liveCalls = liveTrackedCalls()
            val hasUnanswered = liveCalls.any { isSipDialingOrRinging(it) }
            when (val check = CallConferencePolicy.validateMergeCalls(
                isSimCall = false,
                totalCallLegs = liveCalls.size,
                hasUnansweredSecondaryCall = hasUnanswered,
                carrierSupportsMerge = true
            )) {
                is ConferenceActionCheck.Blocked -> {
                    _feedbackMessages.tryEmit(check.reason)
                    return@runOnMain
                }
                ConferenceActionCheck.Allowed -> Unit
            }

            val merged = runCatching {
                var conf: Conference? = currentConference(linphoneCore)
                if (conf == null) {
                    val params = linphoneCore.createConferenceParams(null)
                    if (params != null) {
                        params.isAudioEnabled = true
                        params.isVideoEnabled = false
                        params.isLocalParticipantEnabled = true
                        conf = linphoneCore.createConferenceWithParams(params)
                    }
                }

                val legsToAdd = liveCalls.filter { !isCallInConference(it) }
                var rc = 0
                if (conf != null) {
                    if (legsToAdd.size >= 2) {
                        rc = conf.addParticipants(legsToAdd.toTypedArray())
                    } else {
                        legsToAdd.forEach { leg ->
                            val r = conf.addParticipant(leg)
                            if (r != 0) rc = r
                        }
                    }
                    if (rc != 0) {
                        rc = linphoneCore.addAllToConference()
                    }
                    val enterRc = runCatching { conf.enter() }.getOrElse { linphoneCore.enterConference() }
                    if (enterRc != 0 && !linphoneCore.isInConference) {
                        linphoneCore.enterConference()
                    }
                    activeConference = conf
                } else {
                    rc = linphoneCore.addAllToConference()
                    linphoneCore.enterConference()
                    activeConference = liveCalls.firstNotNullOfOrNull { runCatching { it.conference }.getOrNull() }
                }
                conferenceHeldLocally = false
                rc == 0 || linphoneCore.isInConference || liveCalls.count { isCallInConference(it) } >= 2
            }.onFailure { err ->
                SecureLogger.e(TAG, "SIP conference merge failed", err)
            }.getOrDefault(false)

            val current = _callState.value
            audioRouter.activateCallAudio(
                core = linphoneCore,
                call = activeCall,
                speakerOn = current.isSpeakerOn,
                micMuted = current.isMuted,
                noiseCancellationEnabled = noiseCancellationEnabled,
                micBoostDb = micBoostDb
            )
            syncMultiCallUiState(linphoneCore)

            if (merged) {
                _feedbackMessages.tryEmit("Conference call active")
            } else {
                _feedbackMessages.tryEmit("Unable to merge SIP calls into conference")
            }
            } finally {
                inFlightMultiCallOp = false
            }
        }
    }

    /**
     * Swaps between two separate SIP calls, or between an active SIP conference and a held/private SIP leg.
     */
    fun swapCalls() {
        runOnMain {
            val linphoneCore = core ?: return@runOnMain
            val confUi = _callState.value.conference
            when (val check = CallConferencePolicy.validateSwapCalls(
                hasSecondaryCall = confUi.hasSecondaryCall,
                isSecondaryRingingOrDialing = confUi.isSecondaryRingingOrDialing
            )) {
                is ConferenceActionCheck.Blocked -> {
                    _feedbackMessages.tryEmit(check.reason)
                    return@runOnMain
                }
                ConferenceActionCheck.Allowed -> Unit
            }

            val liveCalls = liveTrackedCalls()
            val hasConf = isConferenceLocallyActive(linphoneCore)
            val nonConfCalls = liveCalls.filter { !isCallInConference(it) }

            val swapped = runCatching {
                if (hasConf && nonConfCalls.isNotEmpty()) {
                    val separateLeg = nonConfCalls.first()
                    val conf = currentConference(linphoneCore)
                    if (!conferenceHeldLocally) {
                        // Switch from Conference -> Private leg
                        if (conf != null) conf.leave() else linphoneCore.leaveConference()
                        conferenceHeldLocally = true
                        if (isSipCallPaused(separateLeg)) {
                            separateLeg.resume()
                        }
                        activeCall = separateLeg
                    } else {
                        // Switch from Private leg -> Conference
                        if (isSipCallStreaming(separateLeg)) {
                            separateLeg.pause()
                        }
                        if (conf != null) conf.enter() else linphoneCore.enterConference()
                        conferenceHeldLocally = false
                    }
                    true
                } else if (nonConfCalls.size >= 2) {
                    val currentFg = activeCall?.takeIf { nonConfCalls.contains(it) } ?: nonConfCalls.first()
                    val other = nonConfCalls.first { it !== currentFg }
                    if (isSipCallStreaming(currentFg)) {
                        currentFg.pause()
                    }
                    if (isSipCallPaused(other)) {
                        other.resume()
                    }
                    activeCall = other
                    true
                } else {
                    false
                }
            }.onFailure { err ->
                SecureLogger.e(TAG, "SIP call swap failed", err)
            }.getOrDefault(false)

            val state = _callState.value
            audioRouter.applyRoute(linphoneCore, activeCall, state.isSpeakerOn, state.isMuted)
            syncMultiCallUiState(linphoneCore)

            if (!swapped) {
                _feedbackMessages.tryEmit("Unable to swap SIP calls right now")
            }
        }
    }

    /**
     * Separates one SIP participant from the local audio conference into a private active call
     * while holding the remaining conference participants.
     */
    fun separateParticipant(participantId: String) {
        runOnMain {
            val linphoneCore = core ?: return@runOnMain
            val liveCalls = liveTrackedCalls()
            val target = liveCalls.firstOrNull {
                sipCallParticipantId(it) == participantId && isCallInConference(it)
            }
            when (val check = CallConferencePolicy.validateSeparateParticipant(
                isSimCall = false,
                participantFound = target != null,
                canSeparate = target != null
            )) {
                is ConferenceActionCheck.Blocked -> {
                    _feedbackMessages.tryEmit(check.reason)
                    return@runOnMain
                }
                ConferenceActionCheck.Allowed -> Unit
            }

            val leg = target ?: return@runOnMain
            val separated = runCatching {
                val conf = currentConference(linphoneCore)
                val rc = if (conf != null) {
                    conf.removeParticipant(leg)
                } else {
                    linphoneCore.removeFromConference(leg)
                }
                // Step out of conference so user speaks privately with the separated participant
                val remainingInConf = liveTrackedCalls().filter { it !== leg && isCallInConference(it) }
                if (remainingInConf.size <= 1) {
                    // Only 1 other caller remains: dissolve conference cleanly and hold that caller
                    val other = remainingInConf.firstOrNull()
                    if (other != null) {
                        runCatching {
                            if (conf != null) conf.removeParticipant(other) else linphoneCore.removeFromConference(other)
                            other.pause()
                        }
                    }
                    activeConference = null
                    conferenceHeldLocally = false
                } else {
                    runCatching {
                        if (conf != null) conf.leave() else linphoneCore.leaveConference()
                    }
                    conferenceHeldLocally = true
                }
                if (isSipCallPaused(leg)) {
                    leg.resume()
                }
                activeCall = leg
                rc == 0 || !isCallInConference(leg)
            }.onFailure { err ->
                SecureLogger.e(TAG, "Failed separating SIP conference participant", err)
            }.getOrDefault(false)

            val state = _callState.value
            audioRouter.applyRoute(linphoneCore, activeCall, state.isSpeakerOn, state.isMuted)
            syncMultiCallUiState(linphoneCore)

            if (separated) {
                _feedbackMessages.tryEmit("Switched to private call")
            } else {
                _feedbackMessages.tryEmit("Unable to separate participant right now")
            }
        }
    }

    /**
     * Disconnects a single participant from a SIP conference or drops a secondary SIP leg.
     */
    fun disconnectParticipant(participantId: String) {
        runOnMain {
            val target = liveTrackedCalls().firstOrNull { sipCallParticipantId(it) == participantId }
            if (target == null) {
                _feedbackMessages.tryEmit("Participant is no longer connected")
                return@runOnMain
            }
            runCatching {
                markCallTerminated(target)
                val st = runCatching { target.state }.getOrNull()
                if (st == Call.State.IncomingReceived || st == Call.State.IncomingEarlyMedia) {
                    target.decline(Reason.Declined)
                } else {
                    target.terminate()
                }
            }.onFailure { err ->
                SecureLogger.e(TAG, "Failed disconnecting SIP participant", err)
                _feedbackMessages.tryEmit("Unable to drop participant right now")
            }
        }
    }

    /**
     * Accepts an incoming call while preserving the current `isMinimized` state — so answering
     * from the floating overlay pill or background notification keeps the call docked in the pill
     * without interrupting the user's current app.
     */
    fun answerCall() {
        runOnMain {
            val state = _callState.value
            if (!state.isActive || state.phase != CallPhase.INCOMING_RINGING) return@runOnMain

            // Stop incoming ringtone and release ring audio focus BEFORE switching to VoIP audio
            CallVibrationController.stopIncoming(appContext)
            runCatching { beforeCallAudioTransitionListener?.invoke() }

            val incomingCall = liveTrackedCalls().firstOrNull {
                val st = runCatching { it.state }.getOrNull()
                st == Call.State.IncomingReceived || st == Call.State.IncomingEarlyMedia
            } ?: activeCall

            incomingCall?.let { call ->
                runCatching {
                    // Hold any existing active SIP call or conference before answering call-waiting leg
                    val linphoneCore = core
                    if (linphoneCore != null && isConferenceLocallyActive(linphoneCore) && !conferenceHeldLocally) {
                        val conf = currentConference(linphoneCore)
                        if (conf != null) conf.leave() else linphoneCore.leaveConference()
                        conferenceHeldLocally = true
                    } else {
                        liveTrackedCalls()
                            .filter { it !== call && isSipCallStreaming(it) }
                            .forEach { runCatching { it.pause() } }
                    }

                    audioRouter.activateCallAudio(
                        core = core,
                        call = call,
                        speakerOn = state.isSpeakerOn,
                        micMuted = state.isMuted,
                        noiseCancellationEnabled = noiseCancellationEnabled,
                        micBoostDb = micBoostDb
                    )
                    val params = core?.createCallParams(call)
                    if (params != null) {
                        params.isAudioEnabled = true
                        params.isVideoEnabled = false
                        params.mediaEncryption = call.remoteParams?.mediaEncryption ?: MediaEncryption.None
                        val recFile = createRecordingFile(state.remoteNumber)
                        params.recordFile = recFile.absolutePath
                        preparedRecordingFile = recFile
                        recordingCapturedAudio = false
                        recordingFinalizedForCall = false
                        call.acceptWithParams(params)
                    } else {
                        call.accept()
                    }
                    activeCall = call
                }.onFailure {
                    _feedbackMessages.tryEmit("Could not answer call")
                }
            }
        }
    }

    fun hangup() {
        runOnMain {
            val state = _callState.value
            val linphoneCore = core
            val liveCalls = liveTrackedCalls()
            val lingeringCalls = runCatching { linphoneCore?.calls?.toList().orEmpty() }.getOrDefault(emptyList())
            if (!state.isActive && activeCall == null && liveCalls.isEmpty() && lingeringCalls.isEmpty()) return@runOnMain

            val isDecliningIncoming = state.isIncoming && state.phase == CallPhase.INCOMING_RINGING
            if (isDecliningIncoming) {
                callWasDeclinedLocally = true
            }

            runCatching { beforeCallAudioTransitionListener?.invoke() }
            stopRingbackTone()
            cancelAudioRouteReinforcement()

            // Multi-call / Conference hangup handling
            val hasConference = linphoneCore != null && isConferenceLocallyActive(linphoneCore)
            val nonConfCalls = liveCalls.filter { !isCallInConference(it) }
            val conferenceInForeground = hasConference && !conferenceHeldLocally &&
                !isDecliningIncoming &&
                nonConfCalls.none { isSipDialingOrRinging(it) }

            if (conferenceInForeground && linphoneCore != null) {
                // End the conference (all conference participants), preserving any separate held call if present
                val confCalls = liveCalls.filter { isCallInConference(it) }
                runCatching {
                    val conf = currentConference(linphoneCore)
                    conf?.terminate() ?: linphoneCore.terminateConference()
                }
                confCalls.forEach { leg ->
                    markCallTerminated(leg)
                    runCatching { leg.terminate() }
                }
                activeConference = null
                conferenceHeldLocally = false
                if (nonConfCalls.isEmpty()) {
                    SipTelecomBridge.disconnect(DisconnectCause.LOCAL)
                    resetCallStateToIdle()
                    terminateLingeringCalls(linphoneCore, preserveCall = null)
                } else {
                    val remaining = nonConfCalls.first()
                    activeCall = remaining
                    if (isSipCallPaused(remaining)) {
                        runCatching { remaining.resume() }
                    }
                    syncMultiCallUiState(linphoneCore)
                }
                return@runOnMain
            }

            if (liveCalls.size > 1) {
                // End ONLY the foreground leg (declining call-waiting or hanging up private leg)
                val target = if (isDecliningIncoming) {
                    liveCalls.firstOrNull {
                        val st = runCatching { it.state }.getOrNull()
                        st == Call.State.IncomingReceived || st == Call.State.IncomingEarlyMedia
                    } ?: activeCall
                } else {
                    activeCall?.takeIf { liveCalls.contains(it) } ?: liveCalls.first()
                }
                if (target != null) {
                    runCatching {
                        markCallTerminated(target)
                        if (isDecliningIncoming) {
                            val declined = runCatching { target.decline(Reason.Declined) }.isSuccess
                            if (!declined) target.terminate()
                        } else {
                            target.terminate()
                        }
                    }
                }
                return@runOnMain
            }

            // Standard single-call hangup path
            val primaryCall = activeCall ?: linphoneCore?.currentCall ?: lingeringCalls.firstOrNull()
            if (primaryCall != null) {
                val primaryIsTracked = activeCall === primaryCall || trackedCalls.contains(primaryCall)
                val wasOfflineOrOrphan = !primaryIsTracked || !isNetworkAvailable
                val termResult = runCatching {
                    finalizeRecordingIfNeeded(primaryCall, state, emitToast = false)
                    markCallTerminated(primaryCall)
                    if (isDecliningIncoming) {
                        val declined = runCatching { primaryCall.decline(Reason.Declined) }.isSuccess
                        if (!declined) {
                            primaryCall.terminate()
                        }
                    } else {
                        primaryCall.terminate()
                    }
                }
                terminateLingeringCalls(linphoneCore, preserveCall = if (termResult.isSuccess && !wasOfflineOrOrphan) primaryCall else null)

                if (termResult.isFailure || wasOfflineOrOrphan) {
                    if (primaryIsTracked && state.isActive) {
                        val reason = when {
                            isDecliningIncoming -> "Declined"
                            !callWasConnected && state.isIncoming -> "Missed"
                            !callWasConnected -> "Not connected"
                            else -> "Completed"
                        }
                        emitCompletedCall(
                            snapshot = state,
                            wasConnected = callWasConnected,
                            wasDeclined = isDecliningIncoming,
                            ringDurationSeconds = 0,
                            endReason = reason
                        )
                    }
                    SipTelecomBridge.disconnect(
                        if (isDecliningIncoming) DisconnectCause.REJECTED else DisconnectCause.LOCAL
                    )
                    resetCallStateToIdle()
                }
            } else {
                terminateLingeringCalls(linphoneCore, preserveCall = null)
                SipTelecomBridge.disconnect(DisconnectCause.LOCAL)
                resetCallStateToIdle()
            }
        }
    }

    fun silenceIncomingRinger() {
        runOnMain {
            _callState.update { state ->
                if (state.phase == CallPhase.INCOMING_RINGING && !state.isRingerMuted) {
                    state.copy(isRingerMuted = true)
                } else {
                    state
                }
            }
        }
    }

    fun toggleMute() {
        runOnMain {
            val current = _callState.value
            if (!current.isActive) return@runOnMain
            val newMuted = !current.isMuted
            audioRouter.applyMute(core, activeCall, newMuted)
            _callState.update { it.copy(isMuted = newMuted) }
        }
    }

    fun setNoiseCancellationEnabled(enabled: Boolean) {
        runOnMain {
            noiseCancellationEnabled = enabled
            audioRouter.applyNoiseCancellation(core, enabled)
            _callState.update { state ->
                if (state.isActive) state.copy(isNoiseCancellationEnabled = enabled) else state
            }
        }
    }

    fun setMicBoostDb(boostDb: Int) {
        runOnMain {
            val normalized = SecureSessionStore.normalizeMicBoostDb(boostDb)
            micBoostDb = normalized
            audioRouter.applyMicBoost(core, activeCall, normalized)
        }
    }

    fun setNetworkQualityMode(mode: SipNetworkQualityMode) {
        runOnMain {
            networkQualityMode = mode
            consecutiveHealthyNetworkSamples = 0
            reevaluateNetworkQualityProfile(liveQuality = null, forceCodecReapply = true)
        }
    }

    private fun effectiveCodecOrder(userCodecs: List<SipAudioCodecItem>): List<SipAudioCodecItem> {
        return if (_effectiveNetworkProfile.value.profile == EffectiveSipNetworkProfile.LOW_NETWORK) {
            SipNetworkProfilePolicy.reorderCodecsForLowNetwork(userCodecs)
        } else {
            userCodecs
        }
    }

    private fun collectNetworkSignals(liveQuality: CallNetworkQuality?): SipNetworkSignals {
        val cm = connectivityManager
        val activeNetwork = runCatching { cm?.activeNetwork }.getOrNull()
        val caps = runCatching { activeNetwork?.let { cm?.getNetworkCapabilities(it) } }.getOrNull()
        val downKbps = runCatching { caps?.linkDownstreamBandwidthKbps ?: 0 }.getOrDefault(0)
        val upKbps = runCatching { caps?.linkUpstreamBandwidthKbps ?: 0 }.getOrDefault(0)
        val wifiRssiDbm = if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q
        ) {
            val strength = runCatching { caps.signalStrength }.getOrDefault(Int.MIN_VALUE)
            if (strength != Int.MIN_VALUE && strength < 0) strength else 0
        } else {
            0
        }
        val is2gOrSlow = if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true) {
            val tm = appContext.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            val netType = runCatching {
                @Suppress("DEPRECATION")
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                    tm?.dataNetworkType ?: TelephonyManager.NETWORK_TYPE_UNKNOWN
                } else {
                    tm?.networkType ?: TelephonyManager.NETWORK_TYPE_UNKNOWN
                }
            }.getOrDefault(TelephonyManager.NETWORK_TYPE_UNKNOWN)
            netType == TelephonyManager.NETWORK_TYPE_GPRS ||
                netType == TelephonyManager.NETWORK_TYPE_EDGE ||
                netType == TelephonyManager.NETWORK_TYPE_CDMA ||
                netType == TelephonyManager.NETWORK_TYPE_1xRTT ||
                netType == TelephonyManager.NETWORK_TYPE_IDEN
        } else {
            false
        }
        val hasLive = liveQuality != null &&
            (liveQuality.rttMs > 0 || liveQuality.jitterMs > 0 || liveQuality.packetLossPercent > 0f)
        return SipNetworkSignals(
            is2gOrSlowCellular = is2gOrSlow,
            linkDownstreamKbps = downKbps,
            linkUpstreamKbps = upKbps,
            wifiRssiDbm = wifiRssiDbm,
            rttMs = liveQuality?.rttMs ?: 0,
            packetLossPercent = liveQuality?.packetLossPercent ?: 0f,
            jitterMs = liveQuality?.jitterMs ?: 0,
            hasLiveStats = hasLive
        )
    }

    private fun reevaluateNetworkQualityProfile(
        liveQuality: CallNetworkQuality?,
        forceCodecReapply: Boolean,
        targetCore: Core? = core
    ) {
        val prevState = _effectiveNetworkProfile.value
        val signals = collectNetworkSignals(liveQuality)
        val (nextState, nextHealthyCount) = SipNetworkProfilePolicy.evaluateProfile(
            mode = networkQualityMode,
            signals = signals,
            currentProfile = prevState.profile,
            consecutiveHealthySamples = consecutiveHealthyNetworkSamples
        )
        consecutiveHealthyNetworkSamples = nextHealthyCount
        _effectiveNetworkProfile.value = nextState

        val profileChanged = nextState.profile != prevState.profile
        val linphoneCore = targetCore ?: return
        if (profileChanged || forceCodecReapply) {
            applyNetworkProfileToCore(linphoneCore, nextState.profile)
            val baseCodecs = _audioCodecs.value.ifEmpty {
                SecureSessionStore(appContext).getAudioCodecPreferences() ?: defaultAudioCodecCatalog()
            }
            applyCodecItemsToCore(linphoneCore, effectiveCodecOrder(baseCodecs))
        }
    }

    private fun applyNetworkProfileToCore(linphoneCore: Core, profile: EffectiveSipNetworkProfile) {
        val isLowNet = profile == EffectiveSipNetworkProfile.LOW_NETWORK
        runCatching {
            linphoneCore.sipDscp = SipNetworkProfilePolicy.DSCP_SIP_CS3
            linphoneCore.audioDscp = SipNetworkProfilePolicy.DSCP_AUDIO_EF
            linphoneCore.isAdaptiveRateControlEnabled = true
            linphoneCore.isAudioAdaptiveJittcompEnabled = true
            val keepAliveMs = if (isLowNet) {
                SipNetworkProfilePolicy.LOW_NET_KEEP_ALIVE_MS
            } else {
                SipNetworkProfilePolicy.NORMAL_KEEP_ALIVE_MS
            }
            val jitterMs = if (isLowNet) {
                SipNetworkProfilePolicy.LOW_NET_JITTER_MS
            } else {
                SipNetworkProfilePolicy.NORMAL_JITTER_MS
            }
            val noRtpTimeoutSec = if (isLowNet) {
                SipNetworkProfilePolicy.LOW_NET_NO_RTP_TIMEOUT_SEC
            } else {
                SipNetworkProfilePolicy.NORMAL_NO_RTP_TIMEOUT_SEC
            }
            linphoneCore.audioJittcomp = jitterMs
            linphoneCore.nortpTimeout = noRtpTimeoutSec
            linphoneCore.config.setInt("sip", "keep_alive_period", keepAliveMs)
            linphoneCore.config.setInt("rtp", "audio_jitt_comp", jitterMs)
            linphoneCore.config.setInt("rtp", "nortp_timeout", noRtpTimeoutSec)
            linphoneCore.config.setInt("rtp", "symmetric", 1)
            linphoneCore.uploadPtime = if (isLowNet) {
                SipNetworkProfilePolicy.LOW_NET_UPLOAD_PTIME
            } else {
                SipNetworkProfilePolicy.NORMAL_UPLOAD_PTIME
            }
        }
    }

    fun toggleNoiseCancellation() {
        runOnMain {
            val next = !noiseCancellationEnabled
            noiseCancellationEnabled = next
            SecureSessionStore(appContext).setNoiseCancellationEnabled(next)
            audioRouter.applyNoiseCancellation(core, next)
            _callState.update { state ->
                if (state.isActive) state.copy(isNoiseCancellationEnabled = next) else state
            }
            _feedbackMessages.tryEmit(
                if (next) "Noise cancellation on" else "Noise cancellation off"
            )
        }
    }

    /**
     * Loads the current ordered audio codec list from Linphone [Core] (synchronizing with saved
     * user preferences) or falls back to the persisted / default codec catalog if Core is idle.
     */
    fun refreshAudioCodecs() {
        runOnMain {
            val linphoneCore = core
            if (linphoneCore != null) {
                applySavedAudioCodecsToCore(linphoneCore)
            } else {
                val saved = SecureSessionStore(appContext).getAudioCodecPreferences()
                _audioCodecs.value = saved ?: defaultAudioCodecCatalog()
            }
        }
    }

    /**
     * Persists and immediately applies a user-ordered audio codec configuration to Linphone [Core].
     * Guarantees at least one codec remains enabled.
     */
    fun updateAudioCodecs(updated: List<SipAudioCodecItem>): Boolean {
        if (updated.none { it.enabled }) {
            return false
        }
        SecureSessionStore(appContext).setAudioCodecPreferences(updated)
        _audioCodecs.value = updated
        runOnMain {
            core?.let { linphoneCore ->
                applyCodecItemsToCore(linphoneCore, effectiveCodecOrder(updated))
            }
        }
        return true
    }

    /**
     * Restores the default recommended audio codec priority order and enabled states.
     */
    fun resetAudioCodecsToDefaults() {
        SecureSessionStore(appContext).setAudioCodecPreferences(null)
        runOnMain {
            val linphoneCore = core
            if (linphoneCore != null) {
                applySavedAudioCodecsToCore(linphoneCore)
            } else {
                _audioCodecs.value = defaultAudioCodecCatalog()
            }
        }
    }

    private fun applySavedAudioCodecsToCore(linphoneCore: Core) {
        val saved = SecureSessionStore(appContext).getAudioCodecPreferences()
        val allPayloads = runCatching { linphoneCore.audioPayloadTypes.toList() }.getOrDefault(emptyList())
        // Never expose or disable RFC 2833/4733 telephone-event payloads as user-selectable voice codecs
        val rawPayloads = allPayloads.filterNot { DtmfDialPolicy.isTelephoneEventMime(it.mimeType) }
        if (rawPayloads.isEmpty()) {
            _audioCodecs.value = saved ?: defaultAudioCodecCatalog()
            return
        }

        val orderedItems = if (!saved.isNullOrEmpty()) {
            val savedById = saved.associateBy { it.id }
            val result = mutableListOf<SipAudioCodecItem>()
            // 1. Add codecs matching saved order first
            saved.forEach { pref ->
                val matched = rawPayloads.firstOrNull { payloadKey(it) == pref.id }
                if (matched != null) {
                    result.add(
                        SipAudioCodecItem(
                            mimeType = matched.mimeType,
                            clockRate = matched.clockRate,
                            channels = matched.channels,
                            enabled = pref.enabled
                        )
                    )
                }
            }
            // 2. Insert any newly discovered Linphone codecs (e.g., G.729 added in v1.1.6):
            // default-enabled codecs go right after existing enabled codecs; others append at bottom.
            val seen = result.map { it.id }.toSet()
            val newlyDiscovered = rawPayloads.filter { payloadKey(it) !in seen }
            newlyDiscovered.forEach { p ->
                val key = payloadKey(p)
                val defaultEnabled = DEFAULT_ENABLED_CODECS.any { it.equals(p.mimeType, ignoreCase = true) }
                val newItem = SipAudioCodecItem(
                    mimeType = p.mimeType,
                    clockRate = p.clockRate,
                    channels = p.channels,
                    enabled = savedById[key]?.enabled ?: defaultEnabled
                )
                if (newItem.enabled) {
                    val insertIndex = result.indexOfFirst { !it.enabled }.let { idx ->
                        if (idx >= 0) idx else result.size
                    }
                    result.add(insertIndex, newItem)
                } else {
                    result.add(newItem)
                }
            }
            if (result.none { it.enabled } && result.isNotEmpty()) {
                result[0] = result[0].copy(enabled = true)
            }
            if (newlyDiscovered.isNotEmpty()) {
                SecureSessionStore(appContext).setAudioCodecPreferences(result)
            }
            result
        } else {
            // Default order: recommended codecs first in priority order, then remaining SDK codecs
            val sortedPayloads = rawPayloads.sortedWith(
                compareBy<org.linphone.core.PayloadType> { p ->
                    val idx = DEFAULT_CODEC_PRIORITY_ORDER.indexOfFirst { it.equals(p.mimeType, ignoreCase = true) }
                    if (idx >= 0) idx else 100
                }.thenByDescending { it.clockRate }
            )
            sortedPayloads.map { p ->
                SipAudioCodecItem(
                    mimeType = p.mimeType,
                    clockRate = p.clockRate,
                    channels = p.channels,
                    enabled = DEFAULT_ENABLED_CODECS.any { it.equals(p.mimeType, ignoreCase = true) }
                )
            }
        }

        applyCodecItemsToCore(linphoneCore, effectiveCodecOrder(orderedItems))
        _audioCodecs.value = orderedItems
    }

    private fun applyCodecItemsToCore(linphoneCore: Core, orderedItems: List<SipAudioCodecItem>) {
        runCatching {
            val rawPayloads = linphoneCore.audioPayloadTypes.toList()
            if (rawPayloads.isEmpty()) return
            val byId = rawPayloads.associateBy { payloadKey(it) }
            val reordered = ArrayList<org.linphone.core.PayloadType>(rawPayloads.size)
            val placed = HashSet<String>()
            val opusFmtp = SipNetworkProfilePolicy.opusSendFmtp(_effectiveNetworkProfile.value.profile)

            orderedItems.forEach { item ->
                val payload = byId[item.id]
                if (payload != null && !DtmfDialPolicy.isTelephoneEventMime(payload.mimeType) && placed.add(item.id)) {
                    payload.enable(item.enabled)
                    if (payload.mimeType.equals("opus", ignoreCase = true)) {
                        runCatching { payload.sendFmtp = opusFmtp }
                    }
                    reordered.add(payload)
                }
            }
            rawPayloads.forEach { payload ->
                val key = payloadKey(payload)
                if (placed.add(key)) {
                    if (DtmfDialPolicy.isTelephoneEventMime(payload.mimeType)) {
                        payload.enable(true)
                    } else if (payload.mimeType.equals("opus", ignoreCase = true)) {
                        runCatching { payload.sendFmtp = opusFmtp }
                    }
                    reordered.add(payload)
                }
            }
            linphoneCore.audioPayloadTypes = reordered.toTypedArray()
        }
    }

    private fun payloadKey(payload: org.linphone.core.PayloadType): String {
        return "${payload.mimeType.trim().uppercase()}_${payload.clockRate}_${payload.channels}"
    }

    private fun markAccountOfflineTimestampIfUnset(accountId: String) {
        if (accountId.isBlank()) return
        val store = SecureSessionStore(appContext)
        if (store.getAccountOfflineSinceMillis(accountId) <= 0L) {
            store.setAccountOfflineSinceMillis(accountId, System.currentTimeMillis())
        }
    }

    fun isAccountCurrentlyRegistered(accountId: String): Boolean {
        if (accountId.isBlank()) return false
        if (!isSipFeatureEnabled || pausedAccountIds.contains(accountId)) return false
        return _accountStates.value.firstOrNull { it.id == accountId }?.state == SipConnectionState.REGISTERED
    }

    private fun handleAccountBackOnlineForOfflineMissedCheck(account: SipAccountConfig) {
        val store = SecureSessionStore(appContext)
        val offlineSince = store.getAccountOfflineSinceMillis(account.id)
        if (offlineSince <= 0L) return
        val now = System.currentTimeMillis()
        store.setAccountOfflineSinceMillis(account.id, 0L)
        if (!store.isOfflineMissedCheckEnabled()) return
        if (SipBillingClient.detectBillingProvider(account) == null) return
        if (store.getBalanceConsent(account.id) != SipBalanceConsent.ENABLED) return
        val intervalMs = SipBillingClient.offlineMissedCheckIntervalMs(store.getOfflineMissedCheckMinutes())
        val safetyState = store.getOfflineMissedCheckSafetyState(account.id)
        if (SipBillingClient.evaluateOfflineMissedCallSafety(
                wentOfflineAtMillis = offlineSince,
                safetyState = safetyState,
                nowMillis = now,
                minOfflineMs = intervalMs,
                cooldownMs = intervalMs
            ) == OfflineMissedCheckDecision.ALLOWED
        ) {
            _accountReconnectedAfterOffline.tryEmit(
                AccountOfflineReconnectEvent(
                    account = account,
                    wentOfflineAtMillis = offlineSince,
                    reconnectedAtMillis = now
                )
            )
        }
    }

    fun toggleHold() {
        runOnMain {
            val current = _callState.value
            if (!current.isActive) return@runOnMain
            if (current.phase == CallPhase.OUTGOING_CALLING || current.phase == CallPhase.INCOMING_RINGING) {
                _feedbackMessages.tryEmit("Wait for the call to connect before holding")
                return@runOnMain
            }

            val linphoneCore = core
            val liveCalls = liveTrackedCalls()
            val hasConference = linphoneCore != null && isConferenceLocallyActive(linphoneCore)
            val nonConfCalls = liveCalls.filter { !isCallInConference(it) }
            val foregroundIsConference = hasConference && nonConfCalls.none { isSipCallStreaming(it) }

            if (foregroundIsConference && linphoneCore != null) {
                val newHold = !current.isOnHold
                runCatching {
                    val conf = currentConference(linphoneCore)
                    if (newHold) {
                        if (conf != null) conf.leave() else linphoneCore.leaveConference()
                        conferenceHeldLocally = true
                    } else {
                        if (conf != null) conf.enter() else linphoneCore.enterConference()
                        conferenceHeldLocally = false
                        audioRouter.applyRoute(linphoneCore, activeCall, current.isSpeakerOn, current.isMuted)
                    }
                    SipTelecomBridge.markHold(newHold)
                    syncMultiCallUiState(linphoneCore)
                }.onFailure {
                    _feedbackMessages.tryEmit("Unable to change conference hold state")
                }
                return@runOnMain
            }

            val call = activeCall ?: liveCalls.firstOrNull()
            if (call == null) {
                terminateLingeringCalls(core, preserveCall = null)
                SipTelecomBridge.disconnect(DisconnectCause.LOCAL)
                resetCallStateToIdle()
                return@runOnMain
            }

            val newHold = !current.isOnHold
            runCatching {
                if (newHold) {
                    call.pause()
                } else {
                    call.resume()
                    audioRouter.applyRoute(core, call, current.isSpeakerOn, current.isMuted)
                }
                SipTelecomBridge.markHold(newHold)
                _callState.update {
                    it.copy(
                        isOnHold = newHold,
                        phase = if (newHold) CallPhase.ON_HOLD else CallPhase.CONNECTED,
                        statusDetail = if (newHold) "On Hold" else "SIP • HD Voice"
                    )
                }
                syncMultiCallUiState(linphoneCore)
            }.onFailure { err ->
                SecureLogger.e(TAG, "Unable to change SIP hold state", err)
                _feedbackMessages.tryEmit("Unable to change hold state")
            }
        }
    }

    /**
     * Safely holds the active SIP call (or leaves an active SIP conference) and releases VoIP
     * audio routing so a concurrent cellular SIM call can take audio cleanly without conflicts.
     */
    fun holdForCrossCall() {
        runOnMain {
            val current = _callState.value
            if (!current.isActive) return@runOnMain
            runCatching { beforeCallAudioTransitionListener?.invoke() }
            stopRingbackTone()
            cancelAudioRouteReinforcement()

            val linphoneCore = core
            val liveCalls = liveTrackedCalls()
            val hasConference = linphoneCore != null && isConferenceLocallyActive(linphoneCore)

            runCatching {
                if (hasConference && linphoneCore != null && !conferenceHeldLocally) {
                    val conf = currentConference(linphoneCore)
                    if (conf != null) conf.leave() else linphoneCore.leaveConference()
                    conferenceHeldLocally = true
                }
                liveCalls.forEach { leg ->
                    if (isSipCallStreaming(leg)) {
                        runCatching { leg.pause() }
                    }
                }
                SipTelecomBridge.markHold(true)
                audioRouter.releaseCallAudio()
                if (current.phase == CallPhase.CONNECTED || current.phase == CallPhase.OUTGOING_CALLING) {
                    _callState.update {
                        if (!it.isActive) it else it.copy(
                            phase = CallPhase.ON_HOLD,
                            isOnHold = true,
                            statusDetail = "On Hold (SIM active)"
                        )
                    }
                }
                if (linphoneCore != null) {
                    syncMultiCallUiState(linphoneCore)
                }
            }.onFailure { err ->
                SecureLogger.e(TAG, "Failed holding SIP call for cross-call switch", err)
            }
        }
    }

    /**
     * Resumes a held SIP call (or re-enters a held SIP conference) and re-acquires VoIP audio
     * after the concurrent SIM call has been placed on hold.
     */
    fun resumeFromCrossCall() {
        runOnMain {
            val current = _callState.value
            if (!current.isActive) return@runOnMain
            val linphoneCore = core ?: return@runOnMain
            val liveCalls = liveTrackedCalls()
            val hasConference = isConferenceLocallyActive(linphoneCore)

            runCatching {
                audioRouter.activateCallAudio(
                    core = linphoneCore,
                    call = activeCall ?: liveCalls.firstOrNull(),
                    speakerOn = current.isSpeakerOn,
                    micMuted = current.isMuted,
                    noiseCancellationEnabled = noiseCancellationEnabled,
                    micBoostDb = micBoostDb
                )
                if (hasConference && conferenceHeldLocally) {
                    val conf = currentConference(linphoneCore)
                    if (conf != null) conf.enter() else linphoneCore.enterConference()
                    conferenceHeldLocally = false
                } else {
                    val target = activeCall ?: liveCalls.firstOrNull()
                    if (target != null && isSipCallPaused(target)) {
                        target.resume()
                    }
                }
                SipTelecomBridge.markHold(false)
                _callState.update {
                    if (!it.isActive) it else it.copy(
                        phase = CallPhase.CONNECTED,
                        isOnHold = false,
                        statusDetail = "SIP • HD Voice"
                    )
                }
                syncMultiCallUiState(linphoneCore)
            }.onFailure { err ->
                SecureLogger.e(TAG, "Failed resuming SIP call from cross-call hold", err)
                _feedbackMessages.tryEmit("Unable to resume SIP call right now")
            }
        }
    }

    fun toggleSpeaker() {
        runOnMain {
            val current = _callState.value
            if (!current.isActive) return@runOnMain
            val enableSpeaker = !current.isSpeakerOn
            _callState.update { it.copy(isSpeakerOn = enableSpeaker) }
            audioRouter.applyRoute(core, activeCall, enableSpeaker, current.isMuted)
            SipTelecomBridge.syncSpeakerRoute(enableSpeaker)
        }
    }

    fun toggleRecording() {
        runOnMain {
            val current = _callState.value
            if (!current.isActive) return@runOnMain

            // Before call connects, allow arming/disarming recording standby
            if (current.phase == CallPhase.OUTGOING_CALLING || current.phase == CallPhase.INCOMING_RINGING) {
                val nextStandby = !current.recordingStandby
                _callState.update { it.copy(recordingStandby = nextStandby) }
                _feedbackMessages.tryEmit(
                    if (nextStandby) "Recording armed — will start on answer" else "Recording standby off"
                )
                return@runOnMain
            }

            val call = activeCall
            if (call == null) {
                _feedbackMessages.tryEmit("No active call to record")
                return@runOnMain
            }

            if (!current.isRecording) {
                // If an earlier recording in the same call was stopped, prepare a fresh file
                if (preparedRecordingFile == null || recordingFinalizedForCall) {
                    val freshFile = createRecordingFile(current.remoteNumber)
                    runCatching {
                        val updatedParams = core?.createCallParams(call)
                        if (updatedParams != null) {
                            updatedParams.recordFile = freshFile.absolutePath
                            call.update(updatedParams)
                        } else {
                            call.params.recordFile = freshFile.absolutePath
                        }
                    }
                    preparedRecordingFile = freshFile
                    recordingCapturedAudio = false
                    recordingFinalizedForCall = false
                }

                val started = startNativeRecording(call)
                if (started) {
                    _callState.update {
                        it.copy(
                            isRecording = true,
                            recordingStandby = false,
                            recordingSeconds = 0,
                            recordingAudioLevel = 0f,
                            recordingSourceLabel = "SIP Two-Way",
                            isRecordingSilencedByOs = false
                        )
                    }
                    _feedbackMessages.tryEmit("Call recording started")
                } else {
                    _feedbackMessages.tryEmit("Unable to start call recording")
                }
            } else {
                finalizeRecordingIfNeeded(call, current, emitToast = true)
                _callState.update {
                    it.copy(
                        isRecording = false,
                        recordingStandby = false,
                        recordingSeconds = 0,
                        recordingAudioLevel = 0f,
                        recordingSourceLabel = "",
                        isRecordingSilencedByOs = false
                    )
                }
            }
        }
    }

    private fun startNativeRecording(call: Call): Boolean {
        return runCatching {
            val target = preparedRecordingFile ?: createRecordingFile(_callState.value.remoteNumber).also {
                preparedRecordingFile = it
            }
            if (call.params.recordFile.isNullOrBlank()) {
                call.params.recordFile = target.absolutePath
            }
            call.startRecording()
            recordingCapturedAudio = true
            recordingFinalizedForCall = false
            true
        }.onFailure { err ->
            SecureLogger.e(TAG, "Linphone startRecording failed", err)
        }.getOrDefault(false)
    }

    private fun finalizeRecordingIfNeeded(
        call: Call,
        snapshot: CallUiState,
        emitToast: Boolean
    ) {
        val file = preparedRecordingFile
        if (recordingCapturedAudio && !recordingFinalizedForCall) {
            recordingFinalizedForCall = true
            runCatching { call.stopRecording() }
            if (file != null && file.exists() && file.length() > 44L) {
                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    val fileDuration = com.clros.telecom.OemRecordingHelper.extractAudioDurationSecondsOrZero(file)
                    val duration = when {
                        fileDuration > 0 -> fileDuration
                        snapshot.recordingSeconds > 0 -> snapshot.recordingSeconds
                        else -> 1
                    }
                    val awbFile = File(file.parentFile, "${file.nameWithoutExtension}.awb")
                    val readyFile = if (com.clros.telecom.AmrWbAudioEncoder.encodeWavToAwb(file, awbFile)) {
                        runCatching { file.delete() }
                        awbFile
                    } else {
                        file
                    }
                    val published = com.clros.telecom.RecordingStorageHelper.publishRecordingToPublicFolder(
                        context = appContext,
                        sourceFile = readyFile,
                        callerName = snapshot.displayName.takeIf { it.isNotBlank() },
                        callerNumber = snapshot.remoteNumber,
                        isSim = false
                    )
                    _completedRecordings.tryEmit(
                        CompletedRecordingEvent(
                            filePath = published.storedPath,
                            callerNumber = snapshot.remoteNumber,
                            callerName = snapshot.displayName.takeIf { it.isNotBlank() },
                            accountSlot = snapshot.accountSlot,
                            accountLabel = snapshot.accountLabel,
                            isIncoming = snapshot.isIncoming,
                            durationSeconds = duration,
                            fileSizeBytes = published.sizeBytes
                        )
                    )
                    if (emitToast) {
                        _feedbackMessages.tryEmit(
                            if (published.isPublicMediaStore) {
                                "Saved to ${com.clros.telecom.RecordingStorageHelper.PUBLIC_DISPLAY_FOLDER}"
                            } else {
                                "Call recording saved"
                            }
                        )
                    }
                }
            } else {
                cleanupUnusedRecordingFile(file)
                if (emitToast) {
                    _feedbackMessages.tryEmit("Recording too short — discarded")
                }
            }
        } else if (!recordingCapturedAudio) {
            cleanupUnusedRecordingFile(file)
        }
    }

    private fun createRecordingFile(remoteNumber: String): File {
        val recDir = File(appContext.filesDir, "recordings").apply { mkdirs() }
        val safeNum = remoteNumber.filter { it.isDigit() }.takeLast(11).ifBlank { "call" }
        return File(recDir, "clros_${safeNum}_${System.currentTimeMillis()}.wav")
    }

    private fun cleanupUnusedRecordingFile(file: File?) {
        if (file != null && file.exists() && file.length() <= 44L) {
            runCatching { file.delete() }
        }
    }

    private fun resolveIncomingAccountConfig(call: Call): SipAccountConfig? {
        val localUser = runCatching {
            call.callLog.localAddress.username
        }.getOrNull().orEmpty().ifBlank {
            runCatching { call.toAddress.username }.getOrNull().orEmpty()
        }
        if (localUser.isBlank()) return configuredAccounts.firstOrNull()
        return configuredAccounts.firstOrNull { it.username == localUser } ?: configuredAccounts.firstOrNull()
    }

    private fun resolveIncomingAccountInfo(call: Call): Pair<Int, String> {
        val localUser = runCatching {
            call.callLog.localAddress.username
        }.getOrNull().orEmpty().ifBlank {
            runCatching { call.toAddress.username }.getOrNull().orEmpty()
        }

        val matchedIdx = configuredAccounts.indexOfFirst { it.username == localUser }
        val idx = if (matchedIdx >= 0) matchedIdx else 0
        val cfg = configuredAccounts.getOrNull(idx)
        val label = cfg?.callLineLabel(idx + 1) ?: "SIP ${idx + 1}"
        return (idx + 1) to label
    }

    private fun recomputeAggregateStatus() {
        val states = _accountStates.value
        val primary = configuredAccounts.firstOrNull()
        val activeStates = states.filter { !it.isPaused }
        val registeredCount = activeStates.count { it.state == SipConnectionState.REGISTERED }
        val connectingCount = activeStates.count { it.state == SipConnectionState.CONNECTING }
        val errorCount = activeStates.count { it.state == SipConnectionState.ERROR }
        val allPaused = configuredAccounts.isNotEmpty() && activeStates.isEmpty()
        isManuallyOffline = allPaused

        val aggregate = when {
            configuredAccounts.isEmpty() || allPaused -> SipConnectionState.OFFLINE
            !isNetworkAvailable && registeredCount == 0 -> SipConnectionState.OFFLINE
            registeredCount > 0 -> SipConnectionState.REGISTERED
            connectingCount > 0 -> SipConnectionState.CONNECTING
            errorCount > 0 -> SipConnectionState.ERROR
            else -> SipConnectionState.OFFLINE
        }

        val primaryTransport = primary?.transport ?: SipTransportProtocol.UDP
        _connectionState.value = aggregate
        _accountStatus.value = SipAccountStatus(
            state = aggregate,
            primaryDisplayName = primary?.displayName.orEmpty(),
            username = primary?.username.orEmpty(),
            domain = primary?.serverDomain?.ifBlank { SIP_DEFAULT_DOMAIN } ?: SIP_DEFAULT_DOMAIN,
            providerName = SIP_PROVIDER_NAME,
            transport = primaryTransport,
            configuredCount = configuredAccounts.size,
            registeredCount = registeredCount,
            isManuallyOffline = allPaused,
            isNetworkAvailable = isNetworkAvailable,
            accounts = states,
            statusMessage = when {
                !isNetworkAvailable && configuredAccounts.isNotEmpty() && !allPaused -> "No internet • Offline"
                aggregate == SipConnectionState.REGISTERED -> "$registeredCount/${configuredAccounts.size} SIP Registered"
                aggregate == SipConnectionState.CONNECTING -> "Registering SIP…"
                aggregate == SipConnectionState.ERROR -> "SIP Registration failed"
                else -> if (allPaused) "All SIP paused" else "Offline"
            }
        )
    }

    private fun registerNetworkMonitoring() {
        if (networkCallbackRegistered) return
        val cm = connectivityManager ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(networkCallback)
            networkCallbackRegistered = true
        }.onFailure { err ->
            SecureLogger.w(TAG, "Unable to register default network callback", err)
        }
    }

    private fun unregisterNetworkMonitoring() {
        if (!networkCallbackRegistered) return
        networkCallbackRegistered = false
        runCatching {
            connectivityManager?.unregisterNetworkCallback(networkCallback)
        }
    }

    private fun isNetworkCurrentlyAvailable(): Boolean {
        val cm = connectivityManager ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun currentNetworkIdentity(): String? {
        val cm = connectivityManager ?: return null
        val active = cm.activeNetwork ?: return null
        val caps = cm.getNetworkCapabilities(active) ?: return null
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return null
        return "${active.networkHandle}|${transportTagFromCaps(caps)}"
    }

    private fun transportTagFromCaps(caps: NetworkCapabilities?): String = when {
        caps == null -> "none"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cell"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "eth"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "vpn"
        else -> "other"
    }

    private fun handleNetworkStateChange(available: Boolean, networkIdentity: String?) {
        runOnMain {
            val wasAvailable = isNetworkAvailable
            val prevIdentity = lastNetworkIdentity
            isNetworkAvailable = available
            lastNetworkIdentity = networkIdentity

            // Sweep any lingering/paused engine calls before network reachability changes so
            // Linphone cannot re-emit Paused/PausedByRemote for an already-ended session on reconnect.
            if (shouldSweepLingeringCallsOnNetworkChange(
                    hasTrackedActiveCall = activeCall != null || liveTrackedCalls().isNotEmpty(),
                    hasActiveUiCall = _callState.value.isActive
                )
            ) {
                terminateLingeringCalls(core, preserveCall = null)
                if (_callState.value.isActive && activeCall == null && liveTrackedCalls().isEmpty()) {
                    SipTelecomBridge.disconnect(DisconnectCause.LOCAL)
                    resetCallStateToIdle()
                }
            }

            if (!available) {
                val hasActiveSipCall = activeCall != null || liveTrackedCalls().isNotEmpty() || _callState.value.isActive
                if (hasActiveSipCall) {
                    // During an active SIP call, wait briefly before declaring the network unreachable
                    // so brief Wi-Fi/cellular handovers or transient onLost callbacks don't kill live audio.
                    if (activeCallOfflineGraceRunnable == null) {
                        val graceRunnable = Runnable {
                            activeCallOfflineGraceRunnable = null
                            if (!isNetworkAvailable) {
                                applyNetworkOfflineState()
                            }
                        }
                        activeCallOfflineGraceRunnable = graceRunnable
                        mainHandler.postDelayed(graceRunnable, ACTIVE_CALL_OFFLINE_GRACE_MS)
                    }
                } else {
                    cancelActiveCallOfflineGrace()
                    val hasUnpausedNonOffline = _accountStates.value.any {
                        !it.isPaused && it.state != SipConnectionState.OFFLINE
                    }
                    if (wasAvailable || hasUnpausedNonOffline) {
                        applyNetworkOfflineState()
                    }
                }
            } else {
                cancelActiveCallOfflineGrace()
                reevaluateNetworkQualityProfile(liveQuality = null, forceCodecReapply = false)
                val switchedOrRestored = !wasAvailable ||
                    (networkIdentity != null && prevIdentity != null && networkIdentity != prevIdentity)
                if (switchedOrRestored && configuredAccounts.isNotEmpty() && !isManuallyOffline) {
                    _accountStates.update { list ->
                        list.map { item ->
                            if (item.isPaused) item
                            else item.copy(state = SipConnectionState.CONNECTING, statusMessage = "Reconnecting…")
                        }
                    }
                    recomputeAggregateStatus()
                    runCatching {
                        core?.let { linphoneCore ->
                            linphoneCore.isNetworkReachable = true
                            linphoneCore.refreshRegisters()
                        }
                    }
                } else if (!wasAvailable) {
                    runCatching { core?.isNetworkReachable = true }
                    recomputeAggregateStatus()
                }
            }
        }
    }

    private fun cancelActiveCallOfflineGrace() {
        activeCallOfflineGraceRunnable?.let { mainHandler.removeCallbacks(it) }
        activeCallOfflineGraceRunnable = null
    }

    private fun applyNetworkOfflineState() {
        configuredAccounts.forEach { acc ->
            if (!pausedAccountIds.contains(acc.id)) {
                markAccountOfflineTimestampIfUnset(acc.id)
            }
        }
        runCatching { core?.isNetworkReachable = false }
        _accountStates.update { list ->
            list.map { item ->
                if (item.isPaused) item
                else item.copy(state = SipConnectionState.OFFLINE, statusMessage = "No internet")
            }
        }
        recomputeAggregateStatus()
    }

    private fun callTrackingKeys(call: Call): List<String> {
        val keys = ArrayList<String>(2)
        keys.add("obj:${System.identityHashCode(call)}")
        val sipCallId = runCatching { call.callLog?.callId?.trim() }.getOrNull()
        if (!sipCallId.isNullOrBlank()) {
            keys.add("sip:$sipCallId")
        }
        return keys
    }

    private fun markCallTerminated(call: Call) {
        callTrackingKeys(call).forEach { key ->
            if (terminatedCallKeys.add(key)) {
                terminatedCallKeyQueue.addLast(key)
                while (terminatedCallKeyQueue.size > MAX_TERMINATED_CALL_KEYS) {
                    val evicted = terminatedCallKeyQueue.removeFirst()
                    terminatedCallKeys.remove(evicted)
                }
            }
        }
    }

    private fun isCallMarkedTerminated(call: Call): Boolean {
        return callTrackingKeys(call).any { terminatedCallKeys.contains(it) }
    }

    private fun sipCallParticipantId(call: Call): String = "sip_${System.identityHashCode(call)}"

    private fun isSipCallLive(call: Call): Boolean {
        val st = runCatching { call.state }.getOrNull() ?: return false
        return st != Call.State.End && st != Call.State.Error && st != Call.State.Released && st != Call.State.Idle
    }

    private fun isSipCallStreaming(call: Call): Boolean {
        val st = runCatching { call.state }.getOrNull() ?: return false
        return st == Call.State.StreamsRunning || st == Call.State.Connected || st == Call.State.Updating || st == Call.State.UpdatedByRemote
    }

    private fun isSipCallPaused(call: Call): Boolean {
        val st = runCatching { call.state }.getOrNull() ?: return false
        return st == Call.State.Paused || st == Call.State.Pausing || st == Call.State.PausedByRemote
    }

    private fun isSipDialingOrRinging(call: Call): Boolean {
        val st = runCatching { call.state }.getOrNull() ?: return false
        return st == Call.State.IncomingReceived ||
            st == Call.State.IncomingEarlyMedia ||
            st == Call.State.OutgoingInit ||
            st == Call.State.OutgoingProgress ||
            st == Call.State.OutgoingRinging ||
            st == Call.State.OutgoingEarlyMedia
    }

    private fun isCallInConference(call: Call): Boolean {
        return runCatching { call.conference != null }.getOrDefault(false)
    }

    private fun liveTrackedCalls(): List<Call> {
        return trackedCalls.filter { isSipCallLive(it) }
    }

    private fun currentConference(linphoneCore: Core? = core): Conference? {
        return activeConference
            ?: liveTrackedCalls().firstNotNullOfOrNull { runCatching { it.conference }.getOrNull() }
    }

    private fun isConferenceLocallyActive(linphoneCore: Core? = core): Boolean {
        val conf = currentConference(linphoneCore)
        val inConfCount = liveTrackedCalls().count { isCallInConference(it) }
        return (conf != null || runCatching { linphoneCore?.isInConference == true }.getOrDefault(false)) &&
            inConfCount >= 2
    }

    private fun ensureCallMeta(
        call: Call,
        fallbackNumber: String = "",
        fallbackDisplay: String = "",
        fallbackPhoto: String? = null,
        fallbackSlot: Int? = null,
        fallbackLabel: String? = null,
        isIncoming: Boolean = false
    ): SipCallMeta {
        val id = sipCallParticipantId(call)
        val existing = callMetaById[id]
        if (existing != null) {
            if (existing.displayName.isBlank() && fallbackDisplay.isNotBlank()) {
                val updated = existing.copy(displayName = fallbackDisplay, photoUri = existing.photoUri ?: fallbackPhoto)
                callMetaById[id] = updated
                return updated
            }
            return existing
        }
        val remoteNum = fallbackNumber.ifBlank {
            runCatching { call.remoteAddress.username?.takeIf { it.isNotBlank() } ?: call.remoteAddress.asStringUriOnly() }
                .getOrDefault("")
        }
        val display = fallbackDisplay.ifBlank {
            runCatching { call.remoteAddress.displayName?.takeIf { it.isNotBlank() } }.getOrNull()
                ?: resolvedNameLookup?.invoke(remoteNum)
                ?: ""
        }
        val photo = fallbackPhoto ?: resolvedPhotoUriLookup?.invoke(remoteNum)
        val (slot, label) = if (fallbackSlot != null && !fallbackLabel.isNullOrBlank()) {
            fallbackSlot to fallbackLabel
        } else {
            resolveIncomingAccountInfo(call)
        }
        return SipCallMeta(
            id = id,
            number = remoteNum,
            displayName = display,
            photoUri = photo,
            accountSlot = slot,
            accountLabel = label,
            isIncoming = isIncoming
        ).also { callMetaById[id] = it }
    }

    private fun pickPreferredPrimaryCall(liveCalls: List<Call>): Call? {
        if (liveCalls.isEmpty()) return null
        return liveCalls.firstOrNull {
            val st = runCatching { it.state }.getOrNull()
            st == Call.State.IncomingReceived || st == Call.State.IncomingEarlyMedia
        }
            ?: liveCalls.firstOrNull { isSipDialingOrRinging(it) }
            ?: liveCalls.firstOrNull { isSipCallStreaming(it) }
            ?: liveCalls.firstOrNull { isCallInConference(it) }
            ?: liveCalls.first()
    }

    private fun syncMultiCallUiState(linphoneCore: Core? = core) {
        val liveCalls = liveTrackedCalls()
        if (liveCalls.isEmpty()) return

        val current = _callState.value
        val hasConference = isConferenceLocallyActive(linphoneCore)
        val confCalls = liveCalls.filter { isCallInConference(it) }
        val nonConfCalls = liveCalls.filter { !isCallInConference(it) }

        val incomingCall = liveCalls.firstOrNull {
            val st = runCatching { it.state }.getOrNull()
            st == Call.State.IncomingReceived || st == Call.State.IncomingEarlyMedia
        }
        val dialingCall = liveCalls.firstOrNull {
            val st = runCatching { it.state }.getOrNull()
            st == Call.State.OutgoingInit || st == Call.State.OutgoingProgress ||
                st == Call.State.OutgoingRinging || st == Call.State.OutgoingEarlyMedia
        }

        // Build participant list for UI and management sheet
        val participants = liveCalls.map { leg ->
            val meta = ensureCallMeta(leg)
            val inConf = isCallInConference(leg)
            val dialing = isSipDialingOrRinging(leg)
            val onHold = if (inConf) conferenceHeldLocally else isSipCallPaused(leg)
            ConferenceParticipant(
                id = meta.id,
                number = meta.number,
                displayName = meta.displayName,
                photoUri = meta.photoUri,
                isOnHold = onHold,
                isRingingOrDialing = dialing,
                isInConference = inConf,
                canSeparate = inConf && hasConference,
                canDisconnect = true
            )
        }

        val conferenceInForeground = hasConference &&
            incomingCall == null &&
            dialingCall == null &&
            (!conferenceHeldLocally || nonConfCalls.none { isSipCallStreaming(it) })

        val primaryLeg = when {
            incomingCall != null -> incomingCall
            dialingCall != null -> dialingCall
            conferenceInForeground -> confCalls.firstOrNull() ?: liveCalls.first()
            else -> activeCall?.takeIf { nonConfCalls.contains(it) }
                ?: nonConfCalls.firstOrNull { isSipCallStreaming(it) }
                ?: nonConfCalls.firstOrNull()
                ?: liveCalls.first()
        }

        // Secondary banner info: either the held conference or the other separate SIP leg
        var hasSecondary = false
        var secNumber = ""
        var secName = ""
        var secStatus = ""
        var secRingingOrDialing = false

        if (conferenceInForeground) {
            val separateOther = nonConfCalls.firstOrNull()
            if (separateOther != null) {
                val meta = ensureCallMeta(separateOther)
                hasSecondary = true
                secNumber = meta.number
                secName = meta.displayName
                secRingingOrDialing = isSipDialingOrRinging(separateOther)
                secStatus = when {
                    secRingingOrDialing -> "Calling…"
                    isSipCallPaused(separateOther) -> "On hold"
                    else -> "Connected"
                }
            }
        } else if (hasConference) {
            hasSecondary = true
            secName = "Conference call"
            secNumber = "${confCalls.size} callers"
            secStatus = if (conferenceHeldLocally) "On hold" else "Active"
            secRingingOrDialing = false
        } else if (nonConfCalls.size >= 2) {
            val other = nonConfCalls.firstOrNull { it !== primaryLeg }
            if (other != null) {
                val meta = ensureCallMeta(other)
                hasSecondary = true
                secNumber = meta.number
                secName = meta.displayName
                secRingingOrDialing = isSipDialingOrRinging(other)
                secStatus = when {
                    secRingingOrDialing -> "Calling…"
                    isSipCallPaused(other) -> "On hold"
                    else -> "Connected"
                }
            }
        }

        val anyUnanswered = liveCalls.any { isSipDialingOrRinging(it) }
        val hasUnmergedLegs = (!hasConference && liveCalls.size >= 2) || (hasConference && nonConfCalls.isNotEmpty())
        val canMerge = hasUnmergedLegs && !anyUnanswered
        val canSwap = hasSecondary && !secRingingOrDialing && incomingCall == null && dialingCall == null
        val canAddMore = incomingCall == null &&
            dialingCall == null &&
            liveCalls.size < CallConferencePolicy.MAX_SIP_CONFERENCE_PARTICIPANTS &&
            ((hasConference && nonConfCalls.isEmpty()) || (!hasConference && nonConfCalls.size < 2))

        val confState = CallConferenceState(
            isConferenceActive = hasConference,
            participants = if (hasConference || liveCalls.size >= 2) participants else emptyList(),
            secondaryCallNumber = secNumber,
            secondaryCallName = secName,
            secondaryCallStatus = secStatus,
            hasSecondaryCall = hasSecondary,
            isSecondaryRingingOrDialing = secRingingOrDialing,
            canAddCall = canAddMore,
            canMerge = canMerge,
            canSwap = canSwap,
            canManageParticipants = hasConference && participants.isNotEmpty(),
            carrierMergeUnsupported = false
        )

        val phase = when {
            incomingCall != null -> CallPhase.INCOMING_RINGING
            dialingCall != null -> CallPhase.OUTGOING_CALLING
            conferenceInForeground -> if (conferenceHeldLocally) CallPhase.ON_HOLD else CallPhase.CONNECTED
            isSipCallPaused(primaryLeg) -> CallPhase.ON_HOLD
            else -> CallPhase.CONNECTED
        }

        val (displayName, remoteNumber, photoUri) = if (conferenceInForeground) {
            val inConfNames = participants
                .filter { it.isInConference }
                .map { it.title }
                .distinct()
                .joinToString(", ")
                .ifBlank { "${confCalls.size} callers" }
            Triple("Conference call", inConfNames, null)
        } else {
            val meta = ensureCallMeta(primaryLeg)
            Triple(meta.displayName, meta.number, meta.photoUri)
        }

        val statusDetail = when (phase) {
            CallPhase.INCOMING_RINGING -> "Incoming SIP call"
            CallPhase.OUTGOING_CALLING -> when (runCatching { primaryLeg.state }.getOrNull()) {
                Call.State.OutgoingRinging, Call.State.OutgoingProgress, Call.State.OutgoingEarlyMedia -> "Ringing…"
                else -> "Calling…"
            }
            CallPhase.ON_HOLD -> if (conferenceInForeground) "Conference on Hold" else {
                if (runCatching { primaryLeg.state == Call.State.PausedByRemote }.getOrDefault(false)) {
                    "Held by remote"
                } else {
                    "On Hold"
                }
            }
            CallPhase.CONNECTED -> if (conferenceInForeground) "SIP • Local Conference" else "SIP • HD Voice"
            CallPhase.IDLE -> ""
        }

        _callState.update { state ->
            state.copy(
                phase = phase,
                remoteNumber = remoteNumber,
                displayName = displayName,
                photoUri = photoUri,
                isOnHold = phase == CallPhase.ON_HOLD,
                statusDetail = statusDetail,
                conference = confState
            )
        }
    }

    private fun resetCallStateToIdle() {
        sipDtmfQueue.clearAndStop()
        dtmfPlayer.stop()
        runCatching { core?.stopDtmf() }
        stopCallTimer()
        stopRingbackTone()
        cancelAudioRouteReinforcement()
        audioRouter.releaseCallAudio()
        activeCall = null
        trackedCalls.clear()
        callMetaById.clear()
        activeConference = null
        conferenceHeldLocally = false
        callWasConnected = false
        callWasDeclinedLocally = false
        callHasEarlyMedia = false
        incomingRingStartMillis = 0L
        preparedRecordingFile = null
        recordingCapturedAudio = false
        recordingFinalizedForCall = false
        val endedTransition = CallVibrationPolicy.resolveCallEventTransition(
            previousPhase = _callState.value.phase,
            nextPhase = CallPhase.IDLE
        )
        if (endedTransition == CallEventVibrationType.ENDED) {
            val vibStore = SecureSessionStore(appContext)
            CallVibrationController.playCallEvent(
                context = appContext,
                enabled = vibStore.isCallEventVibrationEnabled(),
                style = vibStore.getCallEventVibrationStyle()
            )
        }
        _callState.value = CallUiState()
        updateForegroundServicePolicy()
    }

    /**
     * Sweeps Linphone [Core.getCalls] (including paused calls hidden from [Core.getCurrentCall])
     * and terminates every lingering call except [preserveCall].
     */
    private fun terminateLingeringCalls(linphoneCore: Core?, preserveCall: Call?) {
        val coreRef = linphoneCore ?: return
        val calls = runCatching { coreRef.calls.toList() }.getOrDefault(emptyList())
        var sweptCount = 0
        calls.forEach { candidate ->
            if (preserveCall != null && candidate === preserveCall) return@forEach
            val candidateState = runCatching { candidate.state }.getOrNull()
            if (candidateState == Call.State.Released || candidateState == Call.State.Idle) return@forEach
            markCallTerminated(candidate)
            runCatching { candidate.terminate() }
            sweptCount++
        }
        if (preserveCall == null && sweptCount == 0 && runCatching { coreRef.callsNb > 0 }.getOrDefault(false)) {
            runCatching { coreRef.terminateAllCalls() }
        }
        if (sweptCount > 0) {
            SecureLogger.i(TAG, "Swept $sweptCount lingering/orphaned SIP call(s)")
        }
    }

    private fun isCallReadyForDtmf(call: Call?): Boolean {
        if (call == null) return false
        return when (runCatching { call.state }.getOrNull()) {
            Call.State.StreamsRunning,
            Call.State.Connected,
            Call.State.OutgoingEarlyMedia,
            Call.State.EarlyUpdating,
            Call.State.Updating,
            Call.State.UpdatedByRemote -> true
            else -> false
        }
    }

    private fun resolveDtmfTargetCall(linphoneCore: Core): Call? {
        if (isCallReadyForDtmf(activeCall)) return activeCall
        val currentCoreCall = runCatching { linphoneCore.currentCall }.getOrNull()
        if (isCallReadyForDtmf(currentCoreCall)) return currentCoreCall
        trackedCalls.firstOrNull { isCallReadyForDtmf(it) }?.let { return it }
        runCatching { linphoneCore.calls.firstOrNull { isCallReadyForDtmf(it) } }.getOrNull()?.let { return it }
        return activeCall?.takeIf { isSipCallLive(it) }
            ?: currentCoreCall?.takeIf { isSipCallLive(it) }
            ?: liveTrackedCalls().firstOrNull()
    }

    private fun dispatchSingleSipDtmf(digit: Char): Boolean {
        val linphoneCore = core ?: return false
        val targetCall = resolveDtmfTargetCall(linphoneCore) ?: return false
        val rfcStatus = runCatching {
            linphoneCore.useRfc2833ForDtmf = true
            linphoneCore.useInfoForDtmf = false
            targetCall.sendDtmf(digit)
        }.getOrDefault(-1)

        if (rfcStatus == 0) {
            return true
        }

        // Fallback to SIP INFO if the remote gateway did not negotiate RFC 2833 telephone-event
        val infoStatus = try {
            linphoneCore.useRfc2833ForDtmf = false
            linphoneCore.useInfoForDtmf = true
            runCatching { targetCall.sendDtmf(digit) }.getOrDefault(-1)
        } finally {
            runCatching {
                linphoneCore.useRfc2833ForDtmf = true
                linphoneCore.useInfoForDtmf = false
            }
        }
        if (infoStatus != 0) {
            SecureLogger.w(TAG, "SIP DTMF failed via both RFC 2833 ($rfcStatus) and SIP INFO ($infoStatus)")
        }
        return infoStatus == 0
    }

    fun sendDtmf(digit: Char) {
        val normalized = DtmfDialPolicy.normalizeDtmfDigit(digit) ?: return
        runOnMain {
            val current = _callState.value
            val playedThroughLinphone = if (current.isActive && core != null) {
                runCatching {
                    core?.stopDtmf()
                    core?.playDtmf(normalized, DtmfDialPolicy.SIP_LOCAL_TONE_DURATION_MS)
                    true
                }.getOrDefault(false)
            } else {
                false
            }
            if (!playedThroughLinphone) {
                dtmfPlayer.playDigit(normalized, inVoiceCall = current.isActive)
            }
            if (!current.isActive) return@runOnMain
            sipDtmfQueue.enqueue(normalized)
            _callState.update {
                it.copy(dtmfEntered = DtmfDialPolicy.appendEnteredDigit(it.dtmfEntered, normalized))
            }
        }
    }

    fun playKeypadTone(digit: Char) {
        dtmfPlayer.playDigit(digit, inVoiceCall = false)
    }

    fun toggleInCallKeypad() {
        _callState.update { it.copy(isKeypadVisible = !it.isKeypadVisible) }
    }

    fun setMinimized(minimized: Boolean, showFloatingOverlay: Boolean = false) {
        val showOverlay = minimized && showFloatingOverlay
        if (showOverlay || !minimized) {
            CallOverlayController.resetPopupDismissed()
        }
        _callState.update {
            if (!it.isActive) {
                it
            } else {
                it.copy(
                    isMinimized = minimized,
                    showFloatingOverlay = showOverlay
                )
            }
        }
    }

    fun onOverlaySwipedUp() {
        val flags = CallOverlayPresentationPolicy.onOverlaySwipedUp()
        _callState.update {
            if (!it.isActive) {
                it
            } else {
                it.copy(
                    isMinimized = flags.isMinimized,
                    showFloatingOverlay = flags.showFloatingOverlay
                )
            }
        }
    }

    private fun scheduleAudioRouteReinforcement(call: Call) {
        audioRouteReinforceJob?.cancel()
        audioRouteReinforceJob = scope.launch {
            delay(250L)
            val state = _callState.value
            if (state.isActive && activeCall == call) {
                audioRouter.applyRoute(core, call, state.isSpeakerOn, state.isMuted)
            }
        }
    }

    private fun cancelAudioRouteReinforcement() {
        audioRouteReinforceJob?.cancel()
        audioRouteReinforceJob = null
    }

    private fun startRingbackTone() {
        if (ringbackToneGenerator != null) return
        ringbackJob?.cancel()
        ringbackJob = null
        runCatching {
            val generator = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 60)
            // Start continuous native ringback cadence without arbitrary duration cutoffs so
            // AudioFlinger renders smooth, glitch-free tones until stopRingbackTone() is called.
            generator.startTone(ToneGenerator.TONE_SUP_RINGTONE)
            ringbackToneGenerator = generator
        }.onFailure {
            runCatching { ringbackToneGenerator?.release() }
            ringbackToneGenerator = null
        }
    }

    private fun stopRingbackTone() {
        ringbackJob?.cancel()
        ringbackJob = null
        val generator = ringbackToneGenerator ?: return
        ringbackToneGenerator = null
        runCatching {
            generator.stopTone()
            generator.release()
        }
    }

    private fun startCallTimer() {
        if (timerJob?.isActive == true) return
        timerJob = scope.launch {
            while (isActive) {
                delay(1000L)
                val liveCall = activeCall
                val liveQuality = if (liveCall != null) {
                    val stats = runCatching { liveCall.getStats(StreamType.Audio) }.getOrNull()
                    buildNetworkQualitySnapshot(liveCall, stats)
                } else {
                    null
                }
                _callState.update { state ->
                    if (!state.isActive) {
                        state
                    } else if (state.phase == CallPhase.CONNECTED && !state.isOnHold) {
                        val nextDuration = state.durationSeconds + 1
                        val nextQuality = if (liveQuality != null) {
                            mergeNetworkQualityWithHistory(
                                state = state,
                                snapshot = liveQuality,
                                elapsedSeconds = computeTelemetryElapsedSeconds(state, nextDuration)
                            )
                        } else {
                            state.networkQuality
                        }
                        state.copy(
                            durationSeconds = nextDuration,
                            recordingSeconds = if (state.isRecording) state.recordingSeconds + 1 else state.recordingSeconds,
                            networkQuality = nextQuality
                        )
                    } else {
                        val nextQuality = if (liveQuality != null) {
                            mergeNetworkQualityWithHistory(
                                state = state,
                                snapshot = liveQuality,
                                elapsedSeconds = computeTelemetryElapsedSeconds(state, state.durationSeconds)
                            )
                        } else {
                            state.networkQuality
                        }
                        state.copy(networkQuality = nextQuality)
                    }
                }
            }
        }
    }

    private fun stopCallTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun computeTelemetryElapsedSeconds(state: CallUiState, durationSec: Int): Int {
        val sinceStartSec = if (state.callStartedAtMillis > 0L) {
            ((System.currentTimeMillis() - state.callStartedAtMillis) / 1000L).toInt().coerceAtLeast(0)
        } else {
            0
        }
        return maxOf(durationSec.coerceAtLeast(0), sinceStartSec)
    }

    private fun mergeNetworkQualityWithHistory(
        state: CallUiState,
        snapshot: CallNetworkQuality,
        elapsedSeconds: Int
    ): CallNetworkQuality {
        val shouldRecord = state.phase == CallPhase.CONNECTED ||
            state.phase == CallPhase.ON_HOLD ||
            snapshot.rttMs > 0 ||
            snapshot.jitterMs > 0 ||
            snapshot.packetLossPercent > 0f
        return NetworkDiagnosticsGraphPolicy.withMergedSnapshot(
            previous = state.networkQuality,
            snapshot = snapshot,
            elapsedSeconds = elapsedSeconds,
            shouldRecordSample = shouldRecord
        )
    }

    private fun initialNetworkQuality(): CallNetworkQuality {
        val transport = detectNetworkTransport()
        return CallNetworkQuality(
            tier = if (transport == "Offline") NetworkQualityTier.DISCONNECTED else NetworkQualityTier.MEASURING,
            bars = 0,
            codecLabel = "UDP Audio",
            networkTransport = transport
        )
    }

    private fun detectNetworkTransport(): String {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching "Unknown"
            val activeNet = cm.activeNetwork ?: return@runCatching "Offline"
            val caps = cm.getNetworkCapabilities(activeNet) ?: return@runCatching "Offline"
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            if (!hasInternet) return@runCatching "Offline"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                else -> "Network"
            }
        }.getOrDefault("Network")
    }

    private fun buildNetworkQualitySnapshot(call: Call, stats: CallStats?): CallNetworkQuality {
        val transport = detectNetworkTransport()
        val rawQuality = runCatching { call.currentQuality }.getOrDefault(-1f)
        val rttMs = runCatching {
            val rttSec = stats?.roundTripDelay ?: 0f
            if (rttSec.isFinite() && rttSec > 0f) (rttSec * 1000f).toInt().coerceAtMost(9999) else 0
        }.getOrDefault(0)
        val rxLoss = runCatching {
            val v = stats?.receiverLossRate ?: 0f
            if (v.isFinite()) v.coerceIn(0f, 100f) else 0f
        }.getOrDefault(0f)
        val txLoss = runCatching {
            val v = stats?.senderLossRate ?: 0f
            if (v.isFinite()) v.coerceIn(0f, 100f) else 0f
        }.getOrDefault(0f)
        val lossPct = maxOf(rxLoss, txLoss)
        val jitterMs = runCatching {
            val j = stats?.jitterBufferSizeMs ?: 0f
            if (j.isFinite() && j > 0f) j.toInt().coerceAtMost(9999) else 0
        }.getOrDefault(0)
        val upKbps = runCatching {
            val u = stats?.uploadBandwidth ?: 0f
            if (u.isFinite() && u > 0f) u.toInt() else 0
        }.getOrDefault(0)
        val downKbps = runCatching {
            val d = stats?.downloadBandwidth ?: 0f
            if (d.isFinite() && d > 0f) d.toInt() else 0
        }.getOrDefault(0)
        val codec = runCatching {
            val payload = call.currentParams?.usedAudioPayloadType
            if (payload != null && !payload.mimeType.isNullOrBlank()) {
                val khz = payload.clockRate / 1000
                if (khz > 0) "${payload.mimeType.uppercase()} ${khz}kHz" else payload.mimeType.uppercase()
            } else {
                "UDP Audio"
            }
        }.getOrDefault("UDP Audio")

        val tier = when {
            transport == "Offline" -> NetworkQualityTier.DISCONNECTED
            rawQuality >= 4.0f -> NetworkQualityTier.EXCELLENT
            rawQuality >= 3.0f -> NetworkQualityTier.GOOD
            rawQuality >= 2.0f -> NetworkQualityTier.FAIR
            rawQuality >= 0f -> NetworkQualityTier.POOR
            rttMs > 0 || downKbps > 0 || upKbps > 0 -> when {
                rttMs < 120 && lossPct < 1.0f -> NetworkQualityTier.EXCELLENT
                rttMs < 220 && lossPct < 3.0f -> NetworkQualityTier.GOOD
                rttMs < 380 && lossPct < 7.0f -> NetworkQualityTier.FAIR
                else -> NetworkQualityTier.POOR
            }
            else -> NetworkQualityTier.MEASURING
        }

        val activeMediaEncryption = runCatching {
            call.currentParams?.mediaEncryption ?: MediaEncryption.None
        }.getOrDefault(MediaEncryption.None)
        val activeSlot = (_callState.value.accountSlot - 1).coerceIn(0, (configuredAccounts.size - 1).coerceAtLeast(0))
        val isTlsSignaling = configuredAccounts.getOrNull(activeSlot)?.transport == SipTransportProtocol.TLS
        val encryptionLabel = when {
            activeMediaEncryption != MediaEncryption.None && isTlsSignaling -> "SRTP + TLS Encrypted"
            activeMediaEncryption != MediaEncryption.None -> "SRTP Media Encrypted"
            isTlsSignaling -> "TLS Signaling Encrypted"
            else -> "Standard SIP (Provider UDP/TCP)"
        }

        return CallNetworkQuality(
            tier = tier,
            bars = tier.defaultBars,
            mosScore = if (rawQuality.isFinite() && rawQuality >= 0f) rawQuality.coerceIn(0f, 5f) else -1f,
            rttMs = rttMs,
            packetLossPercent = lossPct,
            jitterMs = jitterMs,
            uploadKbps = upKbps,
            downloadKbps = downKbps,
            codecLabel = codec,
            networkTransport = transport,
            encryptionLabel = encryptionLabel
        )
    }

    private fun emitCompletedCall(
        snapshot: CallUiState,
        wasConnected: Boolean,
        wasDeclined: Boolean,
        ringDurationSeconds: Int,
        endReason: String
    ) {
        if (snapshot.remoteNumber.isBlank()) return
        _completedCalls.tryEmit(
            CompletedCallEvent(
                number = snapshot.remoteNumber,
                displayName = snapshot.displayName.takeIf { it.isNotBlank() },
                accountSlot = snapshot.accountSlot,
                accountLabel = snapshot.accountLabel,
                isIncoming = snapshot.isIncoming,
                wasConnected = wasConnected,
                wasDeclined = wasDeclined,
                durationSeconds = snapshot.durationSeconds,
                ringDurationSeconds = ringDurationSeconds,
                endReason = endReason
            )
        )
    }

    fun shutdown() {
        runOnMain {
            unregisterNetworkMonitoring()
            sipDtmfQueue.clearAndStop()
            stopCallTimer()
            stopRingbackTone()
            cancelAudioRouteReinforcement()
            audioRouter.releaseCallAudio()
            dtmfPlayer.release()
            core?.let { linphoneCore ->
                runCatching {
                    linphoneCore.removeListener(coreListener)
                    linphoneCore.stop()
                }
            }
            core = null
            activeCall = null
            linphoneAccountsById.clear()
        }
    }

    companion object {
        private const val TAG = "SipManager"

        val DEFAULT_CODEC_PRIORITY_ORDER: List<String> = listOf(
            "opus",
            "G722",
            "PCMU",
            "PCMA",
            "G729",
            "GSM",
            "speex",
            "iLBC"
        )

        private val DEFAULT_ENABLED_CODECS: Set<String> = setOf(
            "opus",
            "G722",
            "PCMU",
            "PCMA",
            "G729",
            "GSM"
        )

        fun defaultAudioCodecCatalog(): List<SipAudioCodecItem> = listOf(
            SipAudioCodecItem("opus", 48000, 2, enabled = true),
            SipAudioCodecItem("G722", 8000, 1, enabled = true),
            SipAudioCodecItem("PCMU", 8000, 1, enabled = true),
            SipAudioCodecItem("PCMA", 8000, 1, enabled = true),
            SipAudioCodecItem("G729", 8000, 1, enabled = true),
            SipAudioCodecItem("GSM", 8000, 1, enabled = true),
            SipAudioCodecItem("speex", 16000, 1, enabled = false),
            SipAudioCodecItem("speex", 8000, 1, enabled = false)
        )

        @Volatile
        private var INSTANCE: SipManager? = null

        fun getInstance(context: Context): SipManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SipManager(context.applicationContext).also { INSTANCE = it }
            }
        }

        /**
         * Pure policy helper determining whether [SipForegroundService] should remain alive in the
         * background to maintain SIP registrations. Returns true whenever a call is active, or when
         * SIP calling is enabled and at least one unpaused account has both `receiveIncomingCalls`
         * and `keepAliveInBackground` enabled.
         */
        fun shouldKeepServiceAliveInBackground(
            sipFeatureEnabled: Boolean,
            accounts: List<SipAccountConfig>,
            pausedIds: Set<String>,
            hasActiveCall: Boolean
        ): Boolean {
            if (hasActiveCall) return true
            if (!sipFeatureEnabled) return false
            return accounts.any { acc ->
                !pausedIds.contains(acc.id) && acc.receiveIncomingCalls && acc.keepAliveInBackground
            }
        }

        private const val MAX_TERMINATED_CALL_KEYS = 64
        private const val MIZU_SUBSCRIBE_COOLDOWN_MS = 60_000L
        private const val ACTIVE_CALL_OFFLINE_GRACE_MS = 4_000L

        /**
         * Plays local synthetic ringback ONLY when the SIP server has not provided early media
         * (`183 Session Progress` / remote SDP audio), preventing double-tone and cadence glitches
         * when gateways like KS Network stream carrier ringback over RTP.
         */
        fun shouldPlayLocalRingbackTone(
            hasEarlyMedia: Boolean,
            hasRemoteAudio: Boolean
        ): Boolean = !hasEarlyMedia && !hasRemoteAudio

        /**
         * Pure lifecycle guard deciding whether an incoming Linphone [Call.State] callback should
         * update UI state, be ignored, or be ignored and force-terminated.
         *
         * Prevents orphaned or previously ended calls (especially calls that were held/resumed and
         * then re-signaled on internet reconnect) from mutating an idle [CallUiState] into a ghost
         * `"Unknown"` on-hold call.
         */
        fun evaluateCallStateTransition(
            isIncomingEvent: Boolean,
            isTerminalEvent: Boolean,
            isHoldEvent: Boolean,
            isOutgoingInitiationEvent: Boolean,
            isTrackedActiveCall: Boolean,
            hasActiveUiCall: Boolean,
            isAlreadyTerminatedCall: Boolean
        ): SipCallStateTransitionDecision {
            if (isTerminalEvent) return SipCallStateTransitionDecision.APPLY
            if (isAlreadyTerminatedCall) return SipCallStateTransitionDecision.IGNORE_AND_TERMINATE
            if (isIncomingEvent || isOutgoingInitiationEvent) {
                return SipCallStateTransitionDecision.APPLY
            }
            if (isHoldEvent) {
                return if (isTrackedActiveCall && hasActiveUiCall) {
                    SipCallStateTransitionDecision.APPLY
                } else {
                    SipCallStateTransitionDecision.IGNORE_AND_TERMINATE
                }
            }
            return if (isTrackedActiveCall && hasActiveUiCall) {
                SipCallStateTransitionDecision.APPLY
            } else {
                SipCallStateTransitionDecision.IGNORE_AND_TERMINATE
            }
        }

        /**
         * Returns true when a network offline/reconnect transition should sweep lingering engine
         * calls (i.e. whenever there is no verified live call tracked by both engine and UI).
         */
        fun shouldSweepLingeringCallsOnNetworkChange(
            hasTrackedActiveCall: Boolean,
            hasActiveUiCall: Boolean
        ): Boolean {
            return !hasTrackedActiveCall || !hasActiveUiCall
        }

        /**
         * Resolves per-call media encryption based on SIP signaling transport:
         * - TLS accounts use opportunistic SRTP (non-mandatory).
         * - UDP and TCP accounts use standard RTP (`MediaEncryption.None`) for full IPTSP compatibility.
         */
        fun resolveMediaEncryptionForTransport(transport: SipTransportProtocol): MediaEncryption {
            return if (transport == SipTransportProtocol.TLS) {
                MediaEncryption.SRTP
            } else {
                MediaEncryption.None
            }
        }
    }
}

enum class SipCallStateTransitionDecision {
    APPLY,
    IGNORE,
    IGNORE_AND_TERMINATE
}

data class AccountOfflineReconnectEvent(
    val account: SipAccountConfig,
    val wentOfflineAtMillis: Long,
    val reconnectedAtMillis: Long
)
