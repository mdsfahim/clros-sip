package com.clros

import android.Manifest
import android.app.Activity
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.clros.data.SecureSessionStore
import com.clros.security.ScreenPrivacyController
import com.clros.sip.CallOverlayController
import com.clros.sip.CallOverlayPresentationPolicy
import com.clros.sip.CallPhase
import com.clros.sip.CallUiState
import com.clros.sip.SipManager
import com.clros.telecom.CallProximityController
import com.clros.telecom.OemRecordingHelper
import com.clros.telecom.SimCallBridge
import com.clros.ui.components.AppBottomSnackbarHost
import com.clros.ui.components.collectDeduplicatedBottomMessages
import com.clros.ui.screens.ActiveCallScreen
import com.clros.ui.screens.IncomingCallScreen
import com.clros.ui.theme.CLrosSipTheme
import com.clros.ui.theme.ThemePreferenceController
import com.clros.ui.theme.resolveDarkTheme
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.merge

private enum class PendingCallScreenMicAction {
    ANSWER_SIP,
    TOGGLE_RECORDING
}

/**
 * Isolated full-screen call activity (`exported="false"`, `taskAffinity=""`, `singleInstance`,
 * `excludeFromRecents="true"`).
 *
 * Launching this activity from a call notification, floating call popup, or lock-screen full-screen
 * intent opens ONLY the Incoming/Active Call UI without pulling [MainActivity] to the foreground.
 * Pressing Back or tapping Minimize sets the call minimized (showing the ongoing call notification
 * or floating popup) and calls [finish], returning the user straight to their previous app or Home screen.
 */
class CallActivity : ComponentActivity() {

    private var proximityController: CallProximityController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ensureLockScreenVisibility()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        val proximity = CallProximityController(this).also {
            proximityController = it
            it.attach()
        }

        expandActiveCallState()

        val sipManager = SipManager.getInstance(applicationContext)
        setContent {
            val screenPrivacyEnabled by ScreenPrivacyController.isEnabled.collectAsState()
            SideEffect {
                ScreenPrivacyController.applyToActivity(this@CallActivity, screenPrivacyEnabled)
            }
            val themeMode by ThemePreferenceController.themeMode.collectAsState()
            val colorSource by ThemePreferenceController.colorSource.collectAsState()
            val customColorShade by ThemePreferenceController.customColorShade.collectAsState()
            val isDark = resolveDarkTheme(themeMode)
            CLrosSipTheme(
                darkTheme = isDark,
                colorSource = colorSource,
                customColorShade = customColorShade
            ) {
                val isNearEar by proximity.isNearEar.collectAsState()
                StandaloneCallScreenHost(
                    sipManager = sipManager,
                    isAppDark = isDark,
                    isNearEar = isNearEar,
                    onCallStateChanged = { callState ->
                        proximity.updateCallState(callState)
                    },
                    onUpdateSystemBars = { useDarkBars ->
                        val barStyle = if (useDarkBars) {
                            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT
                            )
                        }
                        enableEdgeToEdge(
                            statusBarStyle = barStyle,
                            navigationBarStyle = barStyle
                        )
                    },
                    onBackWithoutOverlayAndFinish = { isSimCall ->
                        val flags = CallOverlayPresentationPolicy.onNavigateBackFromCallScreen()
                        if (isSimCall) {
                            SimCallBridge.setMinimized(
                                minimized = flags.isMinimized,
                                showFloatingOverlay = flags.showFloatingOverlay
                            )
                        } else {
                            sipManager.setMinimized(
                                minimized = flags.isMinimized,
                                showFloatingOverlay = flags.showFloatingOverlay
                            )
                        }
                        finish()
                    },
                    onMinimizeToOverlayAndFinish = { isSimCall ->
                        val flags = CallOverlayPresentationPolicy.onMinimizeButtonClicked()
                        if (isSimCall) {
                            SimCallBridge.setMinimized(
                                minimized = flags.isMinimized,
                                showFloatingOverlay = flags.showFloatingOverlay
                            )
                        } else {
                            sipManager.setMinimized(
                                minimized = flags.isMinimized,
                                showFloatingOverlay = flags.showFloatingOverlay
                            )
                        }
                        finish()
                    },
                    onCallEnded = {
                        finishAndRemoveTask()
                    },
                    onUpdateAudioStream = { phase ->
                        volumeControlStream = when (phase) {
                            CallPhase.INCOMING_RINGING -> AudioManager.STREAM_RING
                            CallPhase.OUTGOING_CALLING, CallPhase.CONNECTED, CallPhase.ON_HOLD -> AudioManager.STREAM_VOICE_CALL
                            CallPhase.IDLE -> AudioManager.USE_DEFAULT_STREAM_TYPE
                        }
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        ensureLockScreenVisibility()
        expandActiveCallState()
    }

    override fun onStop() {
        super.onStop()
        // Only auto-minimize when the user leaves CallActivity while the display is awake
        // (Home/Recents). When the screen turns off near the ear or via the power button,
        // keep CallActivity foregrounded so it wakes straight back up on the active call screen.
        val isScreenInteractive = runCatching {
            (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive != false
        }.getOrDefault(true)
        if (isScreenInteractive && !isChangingConfigurations && !isFinishing) {
            val flags = CallOverlayPresentationPolicy.onNavigateBackFromCallScreen()
            if (SimCallBridge.callState.value.isActive) {
                SimCallBridge.setMinimized(
                    minimized = flags.isMinimized,
                    showFloatingOverlay = flags.showFloatingOverlay
                )
            }
            val sipManager = SipManager.getInstance(applicationContext)
            if (sipManager.callState.value.isActive) {
                sipManager.setMinimized(
                    minimized = flags.isMinimized,
                    showFloatingOverlay = flags.showFloatingOverlay
                )
            }
        }
    }

    override fun onDestroy() {
        proximityController?.detach()
        proximityController = null
        super.onDestroy()
    }

    private fun ensureLockScreenVisibility() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    private fun expandActiveCallState() {
        val flags = CallOverlayPresentationPolicy.onExpandFullScreen()
        CallOverlayController.resetPopupDismissed()
        SipManager.getInstance(applicationContext).setMinimized(
            minimized = flags.isMinimized,
            showFloatingOverlay = flags.showFloatingOverlay
        )
        SimCallBridge.setMinimized(
            minimized = flags.isMinimized,
            showFloatingOverlay = flags.showFloatingOverlay
        )
    }

    companion object {
        fun createIntent(context: Context): Intent {
            return Intent(context, CallActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        }

        fun launch(context: Context) {
            val intent = createIntent(context)
            // On Android 14–16 (API 34+, targetSdk 36), launching an Activity from a background
            // Service (e.g., tapping the floating call overlay) requires BOTH creator and sender
            // PendingIntent BAL opt-in; otherwise Android 15/16 silently drops the launch.
            if (context !is Activity && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val launchedViaPendingIntent = runCatching {
                    val creatorBundle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                        ActivityOptions.makeBasic()
                            .setPendingIntentCreatorBackgroundActivityStartMode(
                                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                            )
                            .toBundle()
                    } else {
                        null
                    }
                    val pendingIntent = PendingIntent.getActivity(
                        context,
                        0,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        creatorBundle
                    )
                    val senderOptions = ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                        )
                    pendingIntent.send(context, 0, null, null, null, null, senderOptions.toBundle())
                    true
                }.getOrDefault(false)
                if (launchedViaPendingIntent) return
            }
            runCatching { context.startActivity(intent) }
        }
    }
}

@Composable
private fun StandaloneCallScreenHost(
    sipManager: SipManager,
    isAppDark: Boolean,
    isNearEar: Boolean,
    onCallStateChanged: (CallUiState) -> Unit,
    onUpdateSystemBars: (useDarkBars: Boolean) -> Unit,
    onBackWithoutOverlayAndFinish: (isSimCall: Boolean) -> Unit,
    onMinimizeToOverlayAndFinish: (isSimCall: Boolean) -> Unit,
    onCallEnded: () -> Unit,
    onUpdateAudioStream: (CallPhase) -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingMicAction by remember { mutableStateOf<PendingCallScreenMicAction?>(null) }

    val initialCall = remember {
        val sim = SimCallBridge.callState.value
        if (sim.isActive) sim else sipManager.callState.value
    }
    val combinedCallFlow = remember(sipManager) {
        combine(sipManager.callState, SimCallBridge.callState) { sipCall, simCall ->
            if (simCall.isActive) simCall else sipCall
        }
    }
    val callState by combinedCallFlow.collectAsState(initial = initialCall)

    val useDarkBars = isAppDark
    SideEffect {
        onUpdateSystemBars(useDarkBars)
    }

    LaunchedEffect(callState) {
        onCallStateChanged(callState)
    }

    LaunchedEffect(callState.phase) {
        onUpdateAudioStream(callState.phase)
        if (!callState.isActive) {
            onCallEnded()
        }
    }

    LaunchedEffect(sipManager) {
        collectDeduplicatedBottomMessages(
            messages = merge(sipManager.feedbackMessages, SimCallBridge.feedbackMessages),
            snackbarHostState = snackbarHostState
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingMicAction
        pendingMicAction = null
        if (!granted) {
            return@rememberLauncherForActivityResult
        }
        when (action) {
            PendingCallScreenMicAction.ANSWER_SIP -> sipManager.answerCall()
            PendingCallScreenMicAction.TOGGLE_RECORDING -> {
                if (callState.isSimCall) SimCallBridge.toggleRecording() else sipManager.toggleRecording()
            }
            null -> Unit
        }
    }

    fun runWithMicPermission(action: PendingCallScreenMicAction) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            when (action) {
                PendingCallScreenMicAction.ANSWER_SIP -> sipManager.answerCall()
                PendingCallScreenMicAction.TOGGLE_RECORDING -> {
                    if (callState.isSimCall) SimCallBridge.toggleRecording() else sipManager.toggleRecording()
                }
            }
        } else {
            pendingMicAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Pressing Back returns to the previous screen with NO floating overlay (notification + in-app bar stay active)
    BackHandler(enabled = callState.isActive) {
        onBackWithoutOverlayAndFinish(callState.isSimCall)
    }

    if (!callState.isActive) return

    Box(modifier = Modifier.fillMaxSize()) {
        if (callState.phase == CallPhase.INCOMING_RINGING) {
            IncomingCallScreen(
                state = callState,
                onMuteRinger = {
                    if (callState.isSimCall) {
                        SimCallBridge.silenceIncomingRinger()
                    } else {
                        sipManager.silenceIncomingRinger()
                    }
                },
                onSwipeReceive = {
                    if (callState.isSimCall) {
                        SimCallBridge.answer()
                    } else {
                        runWithMicPermission(PendingCallScreenMicAction.ANSWER_SIP)
                    }
                },
                onSwipeDecline = {
                    if (callState.isSimCall) SimCallBridge.hangup() else sipManager.hangup()
                },
                onReplyWithMessage = { messageBody ->
                    val number = callState.remoteNumber.trim()
                    if (callState.isSimCall) SimCallBridge.hangup() else sipManager.hangup()
                    if (number.isNotEmpty()) {
                        runCatching {
                            val smsIntent = Intent(
                                Intent.ACTION_SENDTO,
                                Uri.parse("smsto:${Uri.encode(number)}")
                            ).apply {
                                if (messageBody.isNotBlank()) {
                                    putExtra("sms_body", messageBody)
                                }
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(smsIntent)
                        }
                    }
                }
            )
        } else {
            ActiveCallScreen(
                state = callState,
                isNearEar = isNearEar,
                onToggleMute = {
                    if (callState.isSimCall) SimCallBridge.toggleMute() else sipManager.toggleMute()
                },
                onToggleHold = {
                    if (callState.isSimCall) SimCallBridge.toggleHold() else sipManager.toggleHold()
                },
                onToggleSpeaker = {
                    if (callState.isSimCall) SimCallBridge.toggleSpeaker() else sipManager.toggleSpeaker()
                },
                onToggleKeypad = {
                    if (callState.isSimCall) SimCallBridge.toggleKeypad() else sipManager.toggleInCallKeypad()
                },
                onToggleRecording = {
                    if (callState.isSimCall && !OemRecordingHelper.hasPrivilegedVoiceCallGrant(context)) {
                        SimCallBridge.toggleRecording()
                    } else {
                        runWithMicPermission(PendingCallScreenMicAction.TOGGLE_RECORDING)
                    }
                },
                onToggleNoiseCancellation = {
                    val nextEnabled = !callState.isNoiseCancellationEnabled
                    SecureSessionStore(context.applicationContext).setNoiseCancellationEnabled(nextEnabled)
                    if (callState.isSimCall) {
                        SimCallBridge.setNoiseCancellationEnabled(nextEnabled)
                        sipManager.setNoiseCancellationEnabled(nextEnabled)
                    } else {
                        sipManager.setNoiseCancellationEnabled(nextEnabled)
                        SimCallBridge.setNoiseCancellationEnabled(nextEnabled)
                    }
                },
                onAddCall = { targetNumber ->
                    if (callState.isSimCall) {
                        SimCallBridge.placeAddCall(context, targetNumber)
                    } else {
                        sipManager.placeAdditionalCall(targetNumber)
                    }
                },
                onMergeCalls = {
                    if (callState.isSimCall) {
                        SimCallBridge.mergeCalls()
                    } else {
                        sipManager.mergeCalls()
                    }
                },
                onSwapCalls = {
                    if (callState.isSimCall) {
                        SimCallBridge.swapCalls()
                    } else {
                        sipManager.swapCalls()
                    }
                },
                onSeparateParticipant = { participantId ->
                    if (callState.isSimCall) {
                        SimCallBridge.separateParticipant(participantId)
                    } else {
                        sipManager.separateParticipant(participantId)
                    }
                },
                onDisconnectParticipant = { participantId ->
                    if (callState.isSimCall) {
                        SimCallBridge.disconnectParticipant(participantId)
                    } else {
                        sipManager.disconnectParticipant(participantId)
                    }
                },
                onSendDtmf = { digit ->
                    if (callState.isSimCall) SimCallBridge.sendDtmf(digit) else sipManager.sendDtmf(digit)
                },
                onMinimize = { onMinimizeToOverlayAndFinish(callState.isSimCall) },
                onHangup = {
                    if (callState.isSimCall) SimCallBridge.hangup() else sipManager.hangup()
                }
            )
        }

        AppBottomSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        )
    }
}
