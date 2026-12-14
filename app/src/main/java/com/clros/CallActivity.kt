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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.clros.data.SecureSessionStore
import com.clros.security.ScreenPrivacyController
import com.clros.sip.CallOverlayController
import com.clros.sip.CallOverlayPresentationPolicy
import com.clros.sip.CallPhase
import com.clros.sip.CallUiState
import com.clros.sip.SipManager
import com.clros.telecom.ActiveCallLineType
import com.clros.telecom.CallProximityController
import com.clros.telecom.CrossCallCoordinator
import com.clros.telecom.OemRecordingHelper
import com.clros.telecom.SimCallBridge
import com.clros.ui.components.AppBottomSnackbarHost
import com.clros.ui.components.collectDeduplicatedBottomMessages
import com.clros.ui.screens.ActiveCallScreen
import com.clros.ui.screens.IncomingCallScreen
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.CLrosSipTheme
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.ThemePreferenceController
import com.clros.ui.theme.resolveDarkTheme
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.merge

private enum class PendingCallScreenMicAction {
    ANSWER_SIP,
    ANSWER_CROSS_SIP,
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

    val initialCrossCall = remember {
        CrossCallCoordinator.resolveState(
            simCall = SimCallBridge.callState.value,
            sipCall = sipManager.callState.value
        )
    }
    val combinedCrossCallFlow = remember(sipManager) {
        combine(
            sipManager.callState,
            SimCallBridge.callState,
            CrossCallCoordinator.preferredFocusedLine
        ) { sipCall, simCall, preferredLine ->
            CrossCallCoordinator.resolveState(
                simCall = simCall,
                sipCall = sipCall,
                preferredLine = preferredLine
            )
        }
    }
    val crossCallState by combinedCrossCallFlow.collectAsState(initial = initialCrossCall)
    val callState = crossCallState.primaryCall
    val secondaryCall = crossCallState.secondaryCall

    val useDarkBars = isAppDark
    SideEffect {
        onUpdateSystemBars(useDarkBars)
    }

    LaunchedEffect(callState) {
        onCallStateChanged(callState)
    }

    LaunchedEffect(callState.phase, secondaryCall?.phase) {
        onUpdateAudioStream(callState.phase)
        if (!crossCallState.hasAnyActiveCall) {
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
            PendingCallScreenMicAction.ANSWER_CROSS_SIP -> {
                CrossCallCoordinator.answerCrossCallAndHoldCurrent(
                    context = context.applicationContext,
                    sipManager = sipManager,
                    targetLine = ActiveCallLineType.SIP
                )
            }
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
                PendingCallScreenMicAction.ANSWER_CROSS_SIP -> {
                    CrossCallCoordinator.answerCrossCallAndHoldCurrent(
                        context = context.applicationContext,
                        sipManager = sipManager,
                        targetLine = ActiveCallLineType.SIP
                    )
                }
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

        AnimatedVisibility(
            visible = secondaryCall != null && secondaryCall.isActive,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75)
        ) {
            val sec = secondaryCall
            if (sec != null && sec.isActive) {
                val secondaryLine = if (sec.isSimCall) ActiveCallLineType.SIM else ActiveCallLineType.SIP
                CrossCallSwitcherBanner(
                    secondaryCall = sec,
                    onAnswerAndHold = {
                        if (secondaryLine == ActiveCallLineType.SIP) {
                            runWithMicPermission(PendingCallScreenMicAction.ANSWER_CROSS_SIP)
                        } else {
                            CrossCallCoordinator.answerCrossCallAndHoldCurrent(
                                context = context.applicationContext,
                                sipManager = sipManager,
                                targetLine = ActiveCallLineType.SIM
                            )
                        }
                    },
                    onSwitch = {
                        CrossCallCoordinator.switchBetweenLines(
                            context = context.applicationContext,
                            sipManager = sipManager
                        )
                    },
                    onEndOrDecline = {
                        CrossCallCoordinator.declineOrEndSecondaryCall(
                            sipManager = sipManager,
                            secondaryLine = secondaryLine
                        )
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = secondaryCall != null && secondaryCall.isActive,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75)
        ) {
            val sec = secondaryCall
            if (sec != null && sec.isActive) {
                val secondaryLine = if (sec.isSimCall) ActiveCallLineType.SIM else ActiveCallLineType.SIP
                CrossCallSwitcherBanner(
                    secondaryCall = sec,
                    onAnswerAndHold = {
                        if (secondaryLine == ActiveCallLineType.SIP) {
                            runWithMicPermission(PendingCallScreenMicAction.ANSWER_CROSS_SIP)
                        } else {
                            CrossCallCoordinator.answerCrossCallAndHoldCurrent(
                                context = context.applicationContext,
                                sipManager = sipManager,
                                targetLine = ActiveCallLineType.SIM
                            )
                        }
                    },
                    onSwitch = {
                        CrossCallCoordinator.switchBetweenLines(
                            context = context.applicationContext,
                            sipManager = sipManager
                        )
                    },
                    onEndOrDecline = {
                        CrossCallCoordinator.declineOrEndSecondaryCall(
                            sipManager = sipManager,
                            secondaryLine = secondaryLine
                        )
                    }
                )
            }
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

@Composable
private fun CrossCallSwitcherBanner(
    secondaryCall: CallUiState,
    onAnswerAndHold: () -> Unit,
    onSwitch: () -> Unit,
    onEndOrDecline: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val isIncoming = secondaryCall.phase == CallPhase.INCOMING_RINGING
    val lineTag = if (secondaryCall.isSimCall) {
        secondaryCall.accountLabel.ifBlank { "SIM" }
    } else {
        secondaryCall.accountLabel.ifBlank { "SIP" }
    }
    val statusText = when (secondaryCall.phase) {
        CallPhase.INCOMING_RINGING -> "Incoming $lineTag call"
        CallPhase.ON_HOLD -> "$lineTag • On hold"
        CallPhase.CONNECTED -> "$lineTag • Active"
        CallPhase.OUTGOING_CALLING -> "$lineTag • Calling"
        CallPhase.IDLE -> lineTag
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .testTag("cross_call_switcher_banner"),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = c.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, if (isIncoming) c.mint else c.outline),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (isIncoming) c.mintSoft else c.surfaceMuted),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (secondaryCall.isSimCall) PhosphorIcons.DeviceMobile else PhosphorIcons.Globe,
                    contentDescription = null,
                    tint = if (isIncoming) c.mintOnSoft else c.inkPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = secondaryCall.title.ifBlank { secondaryCall.remoteNumber },
                    style = t.body4,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = statusText,
                    style = t.caption5,
                    color = if (isIncoming) c.mintOnSoft else c.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isIncoming) {
                IconButton(
                    onClick = onEndOrDecline,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(c.destructiveSoft)
                        .testTag("cross_call_decline_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.PhoneDisconnect,
                        contentDescription = "Decline incoming call",
                        tint = c.destructive,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Button(
                    onClick = onAnswerAndHold,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.mint,
                        contentColor = c.onAccent
                    ),
                    contentPadding = PaddingValues(horizontal = AppSpacing.s200, vertical = AppSpacing.s50),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cross_call_answer_hold_button")
                ) {
                    Text(
                        text = "Answer",
                        style = t.caption3
                    )
                }
            } else {
                Button(
                    onClick = onSwitch,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.mintSoft,
                        contentColor = c.mintOnSoft
                    ),
                    contentPadding = PaddingValues(horizontal = AppSpacing.s125, vertical = AppSpacing.s50),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cross_call_switch_button")
                ) {
                    Text(
                        text = "Switch",
                        style = t.caption3
                    )
                }
                IconButton(
                    onClick = onEndOrDecline,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("cross_call_end_secondary_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.PhoneDisconnect,
                        contentDescription = "End secondary call",
                        tint = c.destructive,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CrossCallSwitcherBanner(
    secondaryCall: CallUiState,
    onAnswerAndHold: () -> Unit,
    onSwitch: () -> Unit,
    onEndOrDecline: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val isIncoming = secondaryCall.phase == CallPhase.INCOMING_RINGING
    val lineTag = if (secondaryCall.isSimCall) {
        secondaryCall.accountLabel.ifBlank { "SIM" }
    } else {
        secondaryCall.accountLabel.ifBlank { "SIP" }
    }
    val statusText = when (secondaryCall.phase) {
        CallPhase.INCOMING_RINGING -> "Incoming $lineTag call"
        CallPhase.ON_HOLD -> "$lineTag • On hold"
        CallPhase.CONNECTED -> "$lineTag • Active"
        CallPhase.OUTGOING_CALLING -> "$lineTag • Calling"
        CallPhase.IDLE -> lineTag
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .testTag("cross_call_switcher_banner"),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = c.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, if (isIncoming) c.mint else c.outline),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (isIncoming) c.mintSoft else c.surfaceMuted),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (secondaryCall.isSimCall) PhosphorIcons.DeviceMobile else PhosphorIcons.Globe,
                    contentDescription = null,
                    tint = if (isIncoming) c.mintOnSoft else c.inkPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = secondaryCall.title.ifBlank { secondaryCall.remoteNumber },
                    style = t.body4,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = statusText,
                    style = t.caption5,
                    color = if (isIncoming) c.mintOnSoft else c.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isIncoming) {
                IconButton(
                    onClick = onEndOrDecline,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(c.destructiveSoft)
                        .testTag("cross_call_decline_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.PhoneDisconnect,
                        contentDescription = "Decline incoming call",
                        tint = c.destructive,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Button(
                    onClick = onAnswerAndHold,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.mint,
                        contentColor = c.onAccent
                    ),
                    contentPadding = PaddingValues(horizontal = AppSpacing.s200, vertical = AppSpacing.s50),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cross_call_answer_hold_button")
                ) {
                    Text(
                        text = "Answer",
                        style = t.caption3
                    )
                }
            } else {
                Button(
                    onClick = onSwitch,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.mintSoft,
                        contentColor = c.mintOnSoft
                    ),
                    contentPadding = PaddingValues(horizontal = AppSpacing.s200, vertical = AppSpacing.s50),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cross_call_switch_button")
                ) {
                    Text(
                        text = "Switch",
                        style = t.caption3
                    )
                }
                IconButton(
                    onClick = onEndOrDecline,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("cross_call_end_secondary_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.PhoneDisconnect,
                        contentDescription = "End secondary call",
                        tint = c.destructive,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
