package com.example.sip

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.util.Log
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
import org.linphone.core.AVPFMode
import org.linphone.core.Account
import org.linphone.core.AudioDevice
import org.linphone.core.Call
import org.linphone.core.Core
import org.linphone.core.CoreListenerStub
import org.linphone.core.Factory
import org.linphone.core.MediaEncryption
import org.linphone.core.RegistrationState
import java.io.File

/**
 * Native audio-only VoIP engine wrapping Linphone SDK 5.x [Factory] and [Core] for Bangla Call
 * (sip.amarip.net). Delegates Android `MODE_IN_COMMUNICATION`, audio focus, and earpiece/speaker
 * routing to [CallAudioRouter] so call audio never conflicts with internal SDK audio helpers.
 */
class SipManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioRouter = CallAudioRouter(appContext)
    private val dtmfPlayer = DtmfTonePlayer()

    private var core: Core? = null
    private var activeCall: Call? = null
    private var timerJob: Job? = null
    private var ringbackJob: Job? = null
    private var audioRouteReinforceJob: Job? = null
    private var ringbackToneGenerator: ToneGenerator? = null
    private var callWasConnected = false
    private var currentPassword: String = ""
    private var resolvedNameLookup: ((String) -> String?)? = null

    private val _connectionState = MutableStateFlow(SipConnectionState.OFFLINE)
    val connectionState: StateFlow<SipConnectionState> = _connectionState.asStateFlow()

    private val _accountStatus = MutableStateFlow(SipAccountStatus())
    val accountStatus: StateFlow<SipAccountStatus> = _accountStatus.asStateFlow()

    private val _callState = MutableStateFlow(CallUiState())
    val callState: StateFlow<CallUiState> = _callState.asStateFlow()

    private val _completedCalls = MutableSharedFlow<CompletedCallEvent>(extraBufferCapacity = 8)
    val completedCalls: SharedFlow<CompletedCallEvent> = _completedCalls.asSharedFlow()

    private val _feedbackMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val feedbackMessages: SharedFlow<String> = _feedbackMessages.asSharedFlow()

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
            _connectionState.value = mappedState
            _accountStatus.update { current ->
                current.copy(
                    state = mappedState,
                    statusMessage = message.ifBlank {
                        when (mappedState) {
                            SipConnectionState.REGISTERED -> "Registered on $SIP_DEFAULT_DOMAIN"
                            SipConnectionState.CONNECTING -> "Registering with $SIP_DEFAULT_DOMAIN…"
                            SipConnectionState.ERROR -> "Registration failed"
                            SipConnectionState.OFFLINE -> "Disconnected"
                        }
                    }
                )
            }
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
            val remoteNum = call.remoteAddress.username?.takeIf { it.isNotBlank() }
                ?: call.remoteAddress.asStringUriOnly()
            val remoteDisplay = call.remoteAddress.displayName?.takeIf { it.isNotBlank() }
                ?: resolvedNameLookup?.invoke(remoteNum)
                ?: _callState.value.displayName.takeIf { _callState.value.remoteNumber == remoteNum }
                ?: ""

            when (state) {
                Call.State.IncomingReceived, Call.State.IncomingEarlyMedia -> {
                    activeCall = call
                    callWasConnected = false
                    stopCallTimer()
                    stopRingbackTone()
                    audioRouter.activateCallAudio(
                        core = core,
                        call = call,
                        speakerOn = false,
                        micMuted = false
                    )
                    _callState.value = CallUiState(
                        phase = CallPhase.INCOMING_RINGING,
                        remoteNumber = remoteNum,
                        displayName = remoteDisplay,
                        isIncoming = true,
                        isMinimized = true,
                        statusDetail = "Incoming SIP call"
                    )
                }

                Call.State.OutgoingInit, Call.State.OutgoingProgress -> {
                    activeCall = call
                    callWasConnected = false
                    val current = _callState.value
                    audioRouter.activateCallAudio(
                        core = core,
                        call = call,
                        speakerOn = current.isSpeakerOn,
                        micMuted = current.isMuted
                    )
                    _callState.update {
                        it.copy(
                            phase = CallPhase.OUTGOING_CALLING,
                            remoteNumber = remoteNum,
                            displayName = remoteDisplay,
                            isIncoming = false,
                            statusDetail = "Calling…"
                        )
                    }
                }

                Call.State.OutgoingRinging -> {
                    activeCall = call
                    val current = _callState.value
                    audioRouter.applyRoute(
                        core = core,
                        call = call,
                        speakerOn = current.isSpeakerOn,
                        micMuted = current.isMuted
                    )
                    startRingbackTone()
                    _callState.update {
                        it.copy(
                            phase = CallPhase.OUTGOING_CALLING,
                            remoteNumber = remoteNum,
                            displayName = remoteDisplay,
                            isIncoming = false,
                            statusDetail = "Ringing…"
                        )
                    }
                }

                Call.State.OutgoingEarlyMedia -> {
                    activeCall = call
                    stopRingbackTone()
                    val current = _callState.value
                    audioRouter.activateCallAudio(
                        core = core,
                        call = call,
                        speakerOn = current.isSpeakerOn,
                        micMuted = current.isMuted
                    )
                    scheduleAudioRouteReinforcement(call)
                    _callState.update {
                        it.copy(
                            phase = CallPhase.OUTGOING_CALLING,
                            remoteNumber = remoteNum,
                            displayName = remoteDisplay,
                            isIncoming = false,
                            statusDetail = "Ringing…"
                        )
                    }
                }

                Call.State.Connected, Call.State.StreamsRunning -> {
                    activeCall = call
                    callWasConnected = true
                    stopRingbackTone()
                    val current = _callState.value
                    audioRouter.activateCallAudio(
                        core = core,
                        call = call,
                        speakerOn = current.isSpeakerOn,
                        micMuted = current.isMuted
                    )
                    // Re-apply audio route briefly after StreamsRunning so Android AudioFlinger
                    // locks the live RTP track onto the active earpiece/speaker communication device.
                    scheduleAudioRouteReinforcement(call)
                    startCallTimer()
                    _callState.update {
                        it.copy(
                            phase = CallPhase.CONNECTED,
                            remoteNumber = remoteNum,
                            displayName = remoteDisplay,
                            isOnHold = false,
                            isMuted = call.microphoneMuted,
                            statusDetail = "HD VoIP Connected"
                        )
                    }
                }

                Call.State.Paused, Call.State.Pausing, Call.State.PausedByRemote -> {
                    stopRingbackTone()
                    _callState.update {
                        it.copy(
                            phase = CallPhase.ON_HOLD,
                            isOnHold = true,
                            statusDetail = if (state == Call.State.PausedByRemote) "Held by remote" else "On Hold"
                        )
                    }
                }

                Call.State.End, Call.State.Error, Call.State.Released -> {
                    stopRingbackTone()
                    cancelAudioRouteReinforcement()
                    val snapshot = _callState.value
                    val isRealActive = activeCall == call || snapshot.isActive
                    if (isRealActive && state != Call.State.Released) {
                        val reason = when {
                            state == Call.State.Error -> message.ifBlank { "Call failed" }
                            !callWasConnected && snapshot.isIncoming -> "Missed"
                            !callWasConnected -> "Not connected"
                            else -> "Completed"
                        }
                        emitCompletedCall(snapshot, callWasConnected, reason)
                        if (state == Call.State.Error && message.isNotBlank()) {
                            _feedbackMessages.tryEmit("Call error: $message")
                        }
                    }
                    if (activeCall == call || core.callsNb == 0) {
                        stopCallTimer()
                        if (call.params.recordFile != null) {
                            runCatching { call.stopRecording() }
                        }
                        audioRouter.releaseCallAudio()
                        activeCall = null
                        callWasConnected = false
                        _callState.value = CallUiState()
                    }
                }

                else -> Unit
            }
        }
    }

    fun setDisplayNameResolver(resolver: (String) -> String?) {
        resolvedNameLookup = resolver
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
            factory.setDebugMode(false, "CLrosSip")

            // Use createConfigWithFactory to preserve Linphone's built-in Android audio drivers,
            // while disabling video/Camera2 and letting CallAudioRouter own AudioFocus & MODE_IN_COMMUNICATION.
            val configFile = File(appContext.filesDir, "linphonerc").absolutePath
            val config = factory.createConfigWithFactory(configFile, null)
            config.setBool("video", "capture", false)
            config.setBool("video", "display", false)
            config.setBool("video", "auto_initiate", false)
            config.setBool("video", "auto_accept", false)
            config.setBool("misc", "use_camera2_api", false)
            config.setBool("audio", "android_disable_audio_focus_requests", true)
            config.setBool("audio", "android_pause_calls_when_audio_focus_lost", false)
            config.setInt("rtp", "audio_jitt_comp", 60)

            val created = factory.createCoreWithConfig(config, appContext)
            created.isVideoCaptureEnabled = false
            created.isVideoDisplayEnabled = false
            created.isVideoPreviewEnabled = false
            created.videoActivationPolicy?.let { policy ->
                policy.automaticallyInitiate = false
                policy.automaticallyAccept = false
                created.videoActivationPolicy = policy
            }

            // Configure clean plain-RTP audio compatibility for AmarIP / PSTN SIP trunks
            created.mediaEncryption = MediaEncryption.None
            created.isMediaEncryptionMandatory = false
            created.avpfMode = AVPFMode.Disabled
            created.useRfc2833ForDtmf = true
            created.isEchoCancellationEnabled = true
            created.isMicEnabled = true
            created.micGainDb = 0f
            created.playbackGainDb = 0f
            // Prevent Linphone's internal native ringer from switching AudioManager out of MODE_IN_COMMUNICATION
            created.isNativeRingingEnabled = false
            created.isKeepAliveEnabled = true
            created.isIpv6Enabled = false

            // Ensure standard PSTN & VoIP audio codecs (PCMU, PCMA, Opus, G722, GSM, G729) are enabled
            val preferredAudioCodecs = setOf("PCMU", "PCMA", "opus", "G722", "GSM", "G729")
            created.audioPayloadTypes.forEach { payload ->
                if (preferredAudioCodecs.any { it.equals(payload.mimeType, ignoreCase = true) }) {
                    payload.enable(true)
                }
            }

            // Use ephemeral local ports (-1) so outbound registration to remote port 5060 never collides locally.
            val transports = created.transports
            transports.udpPort = -1
            transports.tcpPort = -1
            transports.tlsPort = -1
            created.transports = transports

            created.addListener(coreListener)
            created.start()
            created.reloadSoundDevices()
            core = created
            created
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize Linphone Core", t)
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

    fun login(
        username: String,
        password: String,
        transport: SipTransportProtocol = _accountStatus.value.transport
    ) {
        runOnMain {
            val cleanUser = username.trim()
            currentPassword = password
            _connectionState.value = SipConnectionState.CONNECTING
            _accountStatus.value = SipAccountStatus(
                state = SipConnectionState.CONNECTING,
                username = cleanUser,
                domain = SIP_DEFAULT_DOMAIN,
                providerName = SIP_PROVIDER_NAME,
                transport = transport,
                statusMessage = "Connecting to $SIP_DEFAULT_DOMAIN (${transport.label})…"
            )

            val linphoneCore = ensureCoreInitialized() ?: return@runOnMain

            try {
                linphoneCore.clearAccounts()
                linphoneCore.clearAllAuthInfo()

                val factory = Factory.instance()
                val authInfo = factory.createAuthInfo(
                    cleanUser,
                    null,
                    password,
                    null,
                    null,
                    SIP_DEFAULT_DOMAIN,
                    null
                )

                val accountParams = linphoneCore.createAccountParams()
                val identity = factory.createAddress("sip:$cleanUser@$SIP_DEFAULT_DOMAIN")
                accountParams.identityAddress = identity

                val serverAddress = factory.createAddress("sip:$SIP_DEFAULT_DOMAIN:$SIP_DEFAULT_PORT")
                serverAddress?.transport = transport.toLinphoneTransport()
                accountParams.serverAddress = serverAddress
                accountParams.isRegisterEnabled = true
                accountParams.expires = 600
                accountParams.avpfMode = AVPFMode.Disabled
                accountParams.isRtpBundleEnabled = false

                // Standard symmetric RTP without forced ICE/TURN so PSTN SIP trunks route audio cleanly
                val natPolicy = linphoneCore.createNatPolicy()
                natPolicy.isIceEnabled = false
                natPolicy.isStunEnabled = false
                natPolicy.isTurnEnabled = false
                accountParams.natPolicy = natPolicy

                val account = linphoneCore.createAccount(accountParams)
                linphoneCore.addAuthInfo(authInfo)
                linphoneCore.addAccount(account)
                linphoneCore.defaultAccount = account

                SipForegroundService.start(appContext)
            } catch (t: Throwable) {
                Log.e(TAG, "SIP login failed", t)
                _connectionState.value = SipConnectionState.ERROR
                _accountStatus.update {
                    it.copy(
                        state = SipConnectionState.ERROR,
                        statusMessage = t.localizedMessage ?: "Failed to configure SIP account"
                    )
                }
            }
        }
    }

    fun reRegister() {
        runOnMain {
            val status = _accountStatus.value
            val linphoneCore = core
            if (linphoneCore != null && linphoneCore.defaultAccount != null) {
                _connectionState.value = SipConnectionState.CONNECTING
                _accountStatus.update {
                    it.copy(
                        state = SipConnectionState.CONNECTING,
                        statusMessage = "Re-registering on $SIP_DEFAULT_DOMAIN…"
                    )
                }
                linphoneCore.refreshRegisters()
            } else if (status.username.isNotBlank() && currentPassword.isNotBlank()) {
                login(status.username, currentPassword, status.transport)
            } else {
                _feedbackMessages.tryEmit("No active SIP account to re-register")
            }
        }
    }

    fun refreshRegistrationIfLoggedIn() {
        runOnMain {
            val linphoneCore = core ?: return@runOnMain
            if (linphoneCore.defaultAccount != null && _accountStatus.value.username.isNotBlank()) {
                runCatching { linphoneCore.refreshRegisters() }
            }
        }
    }

    fun updateTransport(transport: SipTransportProtocol) {
        val status = _accountStatus.value
        _accountStatus.update { it.copy(transport = transport) }
        if (status.username.isNotBlank() && currentPassword.isNotBlank()) {
            login(status.username, currentPassword, transport)
        }
    }

    fun logout() {
        runOnMain {
            hangup()
            core?.let { linphoneCore ->
                runCatching {
                    linphoneCore.defaultAccount?.let { account ->
                        val params = account.params.clone()
                        params.isRegisterEnabled = false
                        account.params = params
                    }
                    linphoneCore.clearAccounts()
                    linphoneCore.clearAllAuthInfo()
                }
            }
            currentPassword = ""
            _connectionState.value = SipConnectionState.OFFLINE
            _accountStatus.value = SipAccountStatus(
                state = SipConnectionState.OFFLINE,
                transport = _accountStatus.value.transport,
                statusMessage = "Signed out"
            )
            SipForegroundService.stop(appContext)
        }
    }

    fun makeCall(number: String, displayName: String? = null) {
        runOnMain {
            val cleaned = number.trim().replace(" ", "")
            if (cleaned.isEmpty()) {
                _feedbackMessages.tryEmit("Enter a phone number to dial")
                return@runOnMain
            }

            val linphoneCore = ensureCoreInitialized()
            if (linphoneCore == null || linphoneCore.defaultAccount == null) {
                _feedbackMessages.tryEmit("Sign in to Bangla Call SIP before placing calls")
                return@runOnMain
            }

            if (_callState.value.isActive) {
                _feedbackMessages.tryEmit("A call is already in progress")
                return@runOnMain
            }

            val resolvedName = displayName ?: resolvedNameLookup?.invoke(cleaned).orEmpty()
            val sipUri = if (cleaned.startsWith("sip:", ignoreCase = true)) {
                cleaned
            } else if (cleaned.contains("@")) {
                "sip:$cleaned"
            } else {
                "sip:$cleaned@$SIP_DEFAULT_DOMAIN"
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
            callParams.mediaEncryption = MediaEncryption.None

            // Enter MODE_IN_COMMUNICATION and bind earpiece/mic before opening RTP media streams
            linphoneCore.reloadSoundDevices()
            audioRouter.activateCallAudio(
                core = linphoneCore,
                call = null,
                speakerOn = false,
                micMuted = false
            )

            val call = linphoneCore.inviteAddressWithParams(remoteAddress, callParams)
            if (call == null) {
                audioRouter.releaseCallAudio()
                _feedbackMessages.tryEmit("Unable to initiate SIP call")
                return@runOnMain
            }

            activeCall = call
            callWasConnected = false
            audioRouter.applyRoute(
                core = linphoneCore,
                call = call,
                speakerOn = false,
                micMuted = false
            )
            _callState.value = CallUiState(
                phase = CallPhase.OUTGOING_CALLING,
                remoteNumber = cleaned,
                displayName = resolvedName,
                isIncoming = false,
                isMinimized = false,
                statusDetail = "Calling…"
            )
            SipForegroundService.start(appContext)
        }
    }

    fun answerCall() {
        runOnMain {
            val state = _callState.value
            if (!state.isActive || state.phase != CallPhase.INCOMING_RINGING) return@runOnMain

            activeCall?.let { call ->
                runCatching {
                    core?.reloadSoundDevices()
                    audioRouter.activateCallAudio(
                        core = core,
                        call = call,
                        speakerOn = state.isSpeakerOn,
                        micMuted = state.isMuted
                    )
                    val params = core?.createCallParams(call)
                    if (params != null) {
                        params.isAudioEnabled = true
                        params.isVideoEnabled = false
                        params.mediaEncryption = MediaEncryption.None
                        call.acceptWithParams(params)
                    } else {
                        call.accept()
                    }
                    audioRouter.applyRoute(
                        core = core,
                        call = call,
                        speakerOn = state.isSpeakerOn,
                        micMuted = state.isMuted
                    )
                }.onFailure {
                    _feedbackMessages.tryEmit("Could not answer call")
                }
            }
        }
    }

    fun hangup() {
        runOnMain {
            val state = _callState.value
            if (!state.isActive) return@runOnMain

            stopRingbackTone()
            cancelAudioRouteReinforcement()
            val call = activeCall ?: core?.currentCall
            if (call != null) {
                runCatching {
                    if (state.isRecording) {
                        call.stopRecording()
                    }
                    call.terminate()
                }.onFailure {
                    stopCallTimer()
                    audioRouter.releaseCallAudio()
                    activeCall = null
                    _callState.value = CallUiState()
                }
            } else {
                stopCallTimer()
                audioRouter.releaseCallAudio()
                _callState.value = CallUiState()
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

    fun toggleHold() {
        runOnMain {
            val current = _callState.value
            if (!current.isActive) return@runOnMain
            if (current.phase == CallPhase.OUTGOING_CALLING || current.phase == CallPhase.INCOMING_RINGING) {
                _feedbackMessages.tryEmit("Wait for the call to connect before holding")
                return@runOnMain
            }

            val newHold = !current.isOnHold
            activeCall?.let { call ->
                runCatching {
                    if (newHold) {
                        call.pause()
                    } else {
                        call.resume()
                        audioRouter.applyRoute(core, call, current.isSpeakerOn, current.isMuted)
                    }
                    _callState.update {
                        it.copy(
                            isOnHold = newHold,
                            phase = if (newHold) CallPhase.ON_HOLD else CallPhase.CONNECTED,
                            statusDetail = if (newHold) "On Hold" else "HD VoIP Connected"
                        )
                    }
                }.onFailure {
                    _feedbackMessages.tryEmit("Unable to change hold state")
                }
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
        }
    }

    fun toggleRecording() {
        runOnMain {
            val current = _callState.value
            if (!current.isActive) return@runOnMain
            val newRecording = !current.isRecording

            val call = activeCall
            if (call == null) {
                _feedbackMessages.tryEmit("No active call to record")
                return@runOnMain
            }
            runCatching {
                if (newRecording) {
                    val recDir = File(appContext.filesDir, "recordings").apply { mkdirs() }
                    val recFile = File(recDir, "banglacall_${System.currentTimeMillis()}.wav")
                    val params = call.params
                    params.recordFile = recFile.absolutePath
                    call.startRecording()
                    _feedbackMessages.tryEmit("Call recording started")
                } else {
                    call.stopRecording()
                    _feedbackMessages.tryEmit("Call recording saved")
                }
            }.onFailure {
                _feedbackMessages.tryEmit("Recording unavailable during current call state")
                return@runOnMain
            }

            _callState.update { it.copy(isRecording = newRecording) }
        }
    }

    fun sendDtmf(digit: Char) {
        runOnMain {
            dtmfPlayer.playDigit(digit)
            val current = _callState.value
            if (!current.isActive) return@runOnMain
            runCatching { activeCall?.sendDtmf(digit) }
            _callState.update { it.copy(dtmfEntered = (it.dtmfEntered + digit).takeLast(24)) }
        }
    }

    fun playKeypadTone(digit: Char) {
        dtmfPlayer.playDigit(digit)
    }

    fun toggleInCallKeypad() {
        _callState.update { it.copy(isKeypadVisible = !it.isKeypadVisible) }
    }

    fun setMinimized(minimized: Boolean) {
        _callState.update {
            if (!it.isActive) it else it.copy(isMinimized = minimized)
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
        if (ringbackJob?.isActive == true) return
        ringbackJob = scope.launch {
            ringbackToneGenerator = runCatching {
                ToneGenerator(AudioManager.STREAM_VOICE_CALL, 72)
            }.getOrNull()
            try {
                while (isActive) {
                    runCatching {
                        ringbackToneGenerator?.startTone(ToneGenerator.TONE_SUP_RINGTONE, 1800)
                    }
                    delay(4000L)
                }
            } finally {
                runCatching {
                    ringbackToneGenerator?.stopTone()
                    ringbackToneGenerator?.release()
                }
                ringbackToneGenerator = null
            }
        }
    }

    private fun stopRingbackTone() {
        ringbackJob?.cancel()
        ringbackJob = null
        runCatching {
            ringbackToneGenerator?.stopTone()
            ringbackToneGenerator?.release()
        }
        ringbackToneGenerator = null
    }

    private fun startCallTimer() {
        if (timerJob?.isActive == true) return
        timerJob = scope.launch {
            while (isActive) {
                delay(1000L)
                _callState.update { state ->
                    if (state.phase == CallPhase.CONNECTED && !state.isOnHold) {
                        state.copy(durationSeconds = state.durationSeconds + 1)
                    } else {
                        state
                    }
                }
            }
        }
    }

    private fun stopCallTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun emitCompletedCall(
        snapshot: CallUiState,
        wasConnected: Boolean,
        endReason: String
    ) {
        if (snapshot.remoteNumber.isBlank()) return
        _completedCalls.tryEmit(
            CompletedCallEvent(
                number = snapshot.remoteNumber,
                displayName = snapshot.displayName.takeIf { it.isNotBlank() },
                isIncoming = snapshot.isIncoming,
                wasConnected = wasConnected,
                durationSeconds = snapshot.durationSeconds,
                endReason = endReason
            )
        )
    }

    fun shutdown() {
        runOnMain {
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
        }
    }

    companion object {
        private const val TAG = "SipManager"

        @Volatile
        private var INSTANCE: SipManager? = null

        fun getInstance(context: Context): SipManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SipManager(context).also { INSTANCE = it }
            }
        }
    }
}
