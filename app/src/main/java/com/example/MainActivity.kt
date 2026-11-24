package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.sip.SipForegroundService
import com.example.sip.SipManager
import com.example.ui.DialerViewModel
import com.example.ui.screens.AccountInfoDialog
import com.example.ui.screens.ActiveCallScreen
import com.example.ui.screens.AddContactDialog
import com.example.ui.screens.CallDetailsScreen
import com.example.ui.screens.ContactDetailsScreen
import com.example.ui.screens.DialerMainScreen
import com.example.ui.screens.FloatingCallPill
import com.example.ui.screens.LoginScreen
import com.example.ui.theme.CLrosSipTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )

        handleIncomingCallIntent(intent)

        setContent {
            CLrosSipTheme {
                CLrosSipApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingCallIntent(intent)
    }

    private fun handleIncomingCallIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(SipForegroundService.EXTRA_OPEN_CALL_UI, false) == true) {
            SipManager.getInstance(applicationContext).setMinimized(false)
        }
    }

    override fun onDestroy() {
        if (isFinishing && !isChangingConfigurations) {
            val manager = SipManager.getInstance(applicationContext)
            if (!manager.callState.value.isActive && manager.accountStatus.value.username.isBlank()) {
                manager.shutdown()
            }
        }
        super.onDestroy()
    }
}

private sealed interface PendingAudioAction {
    data class DirectCall(val number: String, val displayName: String?) : PendingAudioAction
    data object DialpadCall : PendingAudioAction
    data object AnswerIncoming : PendingAudioAction
}

@Composable
private fun CLrosSipApp(
    viewModel: DialerViewModel = viewModel()
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val loginState by viewModel.loginState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val accountStatus by viewModel.accountStatus.collectAsStateWithLifecycle()
    val callState by viewModel.callState.collectAsStateWithLifecycle()
    val callLogs by viewModel.callLogs.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var pendingAudioAction by remember { mutableStateOf<PendingAudioAction?>(null) }

    // Bind hardware volume keys to STREAM_VOICE_CALL and wake lock-screen when a SIP call is active
    LaunchedEffect(callState.isActive) {
        activity?.let { act ->
            act.volumeControlStream = if (callState.isActive) {
                AudioManager.STREAM_VOICE_CALL
            } else {
                AudioManager.USE_DEFAULT_STREAM_TYPE
            }
            act.setShowWhenLocked(callState.isActive)
            act.setTurnScreenOn(callState.isActive)
        }
    }

    // Runtime permission launcher for RECORD_AUDIO and POST_NOTIFICATIONS (Android 13+ / API 33+)
    val voipPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val action = pendingAudioAction
        pendingAudioAction = null
        if (micGranted) {
            when (action) {
                is PendingAudioAction.DirectCall -> viewModel.placeCall(action.number, action.displayName)
                PendingAudioAction.DialpadCall -> viewModel.placeCallFromDialpad()
                PendingAudioAction.AnswerIncoming -> viewModel.sipManager.answerCall()
                null -> Unit
            }
        } else if (action != null || results.containsKey(Manifest.permission.RECORD_AUDIO)) {
            viewModel.notifyMessage("Microphone permission is required for call audio")
        }
    }

    fun runWithMicPermission(action: PendingAudioAction) {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            when (action) {
                is PendingAudioAction.DirectCall -> viewModel.placeCall(action.number, action.displayName)
                PendingAudioAction.DialpadCall -> viewModel.placeCallFromDialpad()
                PendingAudioAction.AnswerIncoming -> viewModel.sipManager.answerCall()
            }
        } else {
            pendingAudioAction = action
            voipPermissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
        }
    }

    // Optional READ_CONTACTS runtime launcher (falls back gracefully to Room local contacts)
    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshDeviceContacts()
        if (granted) {
            viewModel.notifyMessage("Device contacts synced")
        } else {
            viewModel.notifyMessage("Using local CLros sip contacts")
        }
    }

    // Request VoIP permissions cleanly when user signs in
    LaunchedEffect(uiState.isLoggedIn) {
        if (uiState.isLoggedIn) {
            val missing = buildList {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    add(Manifest.permission.RECORD_AUDIO)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            if (missing.isNotEmpty()) {
                voipPermissionLauncher.launch(missing.toTypedArray())
            }
        }
    }

    // Collect feedback messages for snackbars
    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Handle system Back gestures cleanly for overlays & sheets
    BackHandler(enabled = callState.isActive && !callState.isMinimized) {
        viewModel.sipManager.setMinimized(true)
    }
    BackHandler(enabled = uiState.isDialpadOpen && !callState.isActive) {
        viewModel.closeDialpad()
    }

    val callDetailLogs = remember(callLogs, uiState.callDetailNumber) {
        val target = uiState.callDetailNumber
        if (target == null) emptyList() else callLogs.filter { it.number == target }
    }
    val callDetailName = remember(callDetailLogs, contacts, uiState.callDetailNumber) {
        val target = uiState.callDetailNumber ?: return@remember null
        callDetailLogs.firstOrNull { !it.displayName.isNullOrBlank() }?.displayName
            ?: contacts.firstOrNull { it.phoneNumber == target }?.name
    }
    val selectedContact = remember(contacts, uiState.contactDetailId) {
        val targetId = uiState.contactDetailId ?: return@remember null
        contacts.firstOrNull { it.id == targetId }
    }

    val showFloatingPill = callState.isActive && callState.isMinimized

    Box(modifier = Modifier.fillMaxSize()) {
        if (!uiState.isLoggedIn) {
            LoginScreen(
                state = loginState,
                onUsernameChange = viewModel::onLoginUsernameChange,
                onPasswordChange = viewModel::onLoginPasswordChange,
                onTransportSelect = viewModel::onLoginTransportSelected,
                onRememberMeChange = viewModel::onRememberMeToggle,
                onFillSample = viewModel::fillSampleCredentials,
                onSubmit = viewModel::submitLogin
            )
        } else {
            DialerMainScreen(
                uiState = uiState,
                accountStatus = accountStatus,
                callLogs = callLogs,
                contacts = contacts,
                hasTopFloatingPill = showFloatingPill,
                onSelectTab = viewModel::selectTab,
                onToggleEditMode = viewModel::toggleEditMode,
                onToggleLogSelection = viewModel::toggleLogSelection,
                onToggleSelectAllLogs = viewModel::toggleSelectAllLogs,
                onDeleteSelectedLogs = viewModel::deleteSelectedCallLogs,
                onCallClick = { number, name ->
                    runWithMicPermission(PendingAudioAction.DirectCall(number, name))
                },
                onOpenCallDetails = viewModel::openCallDetails,
                onOpenContactDetails = viewModel::openContactDetails,
                onSearchQueryChange = viewModel::onContactSearchChange,
                onRequestSyncContacts = {
                    contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                },
                onOpenAddContact = viewModel::openAddContactDialog,
                onOpenDialpad = viewModel::openDialpad,
                onCloseDialpad = viewModel::closeDialpad,
                onDialDigit = viewModel::appendDialDigit,
                onDialBackspace = viewModel::backspaceDialDigit,
                onDialClear = viewModel::clearDialedNumber,
                onPlaceCallFromDialpad = {
                    runWithMicPermission(PendingAudioAction.DialpadCall)
                },
                onReRegisterSip = viewModel::reRegisterSip,
                onOpenAccountInfo = { viewModel.setAccountInfoDialogVisible(true) },
                onClearHistory = viewModel::clearAllCallLogs,
                onLogout = viewModel::logout
            )

            // Call Details Overlay
            AnimatedVisibility(
                visible = uiState.callDetailNumber != null,
                enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut()
            ) {
                uiState.callDetailNumber?.let { targetNumber ->
                    CallDetailsScreen(
                        number = targetNumber,
                        displayName = callDetailName,
                        logsForNumber = callDetailLogs,
                        onBack = viewModel::closeCallDetails,
                        onCall = { number, name ->
                            runWithMicPermission(PendingAudioAction.DirectCall(number, name))
                        },
                        onSaveContact = viewModel::openAddContactDialog,
                        onNotify = viewModel::notifyMessage
                    )
                }
            }

            // Contact Details Overlay
            AnimatedVisibility(
                visible = selectedContact != null,
                enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut()
            ) {
                selectedContact?.let { contact ->
                    ContactDetailsScreen(
                        contact = contact,
                        onBack = viewModel::closeContactDetails,
                        onCall = { number, name ->
                            runWithMicPermission(PendingAudioAction.DirectCall(number, name))
                        },
                        onToggleFavorite = viewModel::toggleLocalContactFavorite,
                        onDeleteLocal = viewModel::deleteLocalContact,
                        onNotify = viewModel::notifyMessage
                    )
                }
            }
        }

        // Full-Screen Warm Brown Active Call Screen (#482610)
        AnimatedVisibility(
            visible = callState.isActive && !callState.isMinimized,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            ActiveCallScreen(
                state = callState,
                onToggleMute = viewModel.sipManager::toggleMute,
                onToggleHold = viewModel.sipManager::toggleHold,
                onToggleSpeaker = viewModel.sipManager::toggleSpeaker,
                onToggleKeypad = viewModel.sipManager::toggleInCallKeypad,
                onToggleRecording = viewModel.sipManager::toggleRecording,
                onSendDtmf = viewModel.sipManager::sendDtmf,
                onMinimize = { viewModel.sipManager.setMinimized(true) },
                onAnswer = { runWithMicPermission(PendingAudioAction.AnswerIncoming) },
                onHangup = viewModel.sipManager::hangup
            )
        }

        // Minimizable Floating Dark Call Pill (#363636)
        AnimatedVisibility(
            visible = showFloatingPill,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            FloatingCallPill(
                state = callState,
                onExpand = { viewModel.sipManager.setMinimized(false) },
                onAnswer = { runWithMicPermission(PendingAudioAction.AnswerIncoming) },
                onHangup = viewModel.sipManager::hangup,
                onToggleSpeaker = viewModel.sipManager::toggleSpeaker
            )
        }

        // Dialogs
        if (uiState.showAccountInfoDialog) {
            AccountInfoDialog(
                accountStatus = accountStatus,
                onSelectTransport = viewModel::switchTransport,
                onReRegister = viewModel::reRegisterSip,
                onDismiss = { viewModel.setAccountInfoDialogVisible(false) }
            )
        }

        if (uiState.showAddContactDialog) {
            AddContactDialog(
                initialPhone = uiState.addContactPrefillPhone,
                onDismiss = viewModel::closeAddContactDialog,
                onSave = viewModel::saveNewLocalContact
            )
        }

        // Toast / Snackbar Host
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        )
    }
}
