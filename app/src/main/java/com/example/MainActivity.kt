package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.DialerRepository
import com.example.sip.AppCallingMode
import com.example.sip.CallPhase
import com.example.sip.SipForegroundService
import com.example.sip.SipManager
import com.example.telecom.SimCallBridge
import com.example.telecom.TelecomHelper
import com.example.telecom.TelecomSimInfo
import com.example.ui.DialerTab
import com.example.ui.DialerViewModel
import com.example.ui.screens.AccountPickerBottomSheet
import com.example.ui.screens.ActiveCallScreen
import com.example.ui.screens.AddContactDialog
import com.example.ui.screens.CallDetailsScreen
import com.example.ui.screens.CallRecordingScreen
import com.example.ui.screens.CallingAccountsScreen
import com.example.ui.screens.CallingModeScreen
import com.example.ui.screens.ContactDetailsScreen
import com.example.ui.screens.DeleteContactConfirmDialog
import com.example.ui.screens.DialerMainScreen
import com.example.ui.screens.EditContactDialog
import com.example.ui.screens.FloatingCallPill
import com.example.ui.screens.IncomingCallScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.OverlayPermissionDialog
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SipAccountDialDialog
import com.example.ui.theme.CLrosSipTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainActivity : ComponentActivity() {

    private val _incomingDialNumber = MutableStateFlow<String?>(null)
    private val incomingDialNumber = _incomingDialNumber.asStateFlow()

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

        handleLaunchIntent(intent)

        setContent {
            CLrosSipTheme {
                val pendingDial by incomingDialNumber.collectAsStateWithLifecycle()
                CLrosSipApp(
                    pendingDialIntentNumber = pendingDial,
                    onConsumedDialIntent = { _incomingDialNumber.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(SipForegroundService.EXTRA_OPEN_CALL_UI, false)) {
            SipManager.getInstance(applicationContext).setMinimized(false)
            SimCallBridge.setMinimized(false)
        }
        val action = intent.action
        if (action == Intent.ACTION_DIAL || action == Intent.ACTION_VIEW) {
            val data = intent.data
            if (data != null && data.scheme.equals("tel", ignoreCase = true)) {
                val number = Uri.decode(data.schemeSpecificPart.orEmpty())
                    .filter { it.isDigit() || it in "+*#,- ()" }
                    .trim()
                    .take(24)
                if (number.isNotEmpty()) {
                    _incomingDialNumber.value = number
                }
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing && !isChangingConfigurations) {
            val manager = SipManager.getInstance(applicationContext)
            if (!manager.callState.value.isActive && manager.accountStatus.value.configuredCount == 0) {
                manager.shutdown()
            }
        }
        super.onDestroy()
    }
}

private sealed interface PendingCallAction {
    data class SmartCall(val number: String, val displayName: String?) : PendingCallAction
    data class DialpadSipCall(val accountIndex: Int) : PendingCallAction
    data class DialpadSimCall(val simInfo: TelecomSimInfo?) : PendingCallAction
    data class PickerSipConfirm(val accountIndex: Int) : PendingCallAction
    data class PickerSimConfirm(val simInfo: TelecomSimInfo) : PendingCallAction
    data object AnswerIncoming : PendingCallAction
}

@Composable
private fun CLrosSipApp(
    pendingDialIntentNumber: String?,
    onConsumedDialIntent: () -> Unit,
    viewModel: DialerViewModel = viewModel()
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    val loginState by viewModel.loginState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val accountStatus by viewModel.accountStatus.collectAsStateWithLifecycle()
    val configuredAccounts by viewModel.configuredAccounts.collectAsStateWithLifecycle()
    val accountStates by viewModel.accountStates.collectAsStateWithLifecycle()
    val activeSims by viewModel.activeSims.collectAsStateWithLifecycle()
    val callState by viewModel.callState.collectAsStateWithLifecycle()
    val callLogs by viewModel.callLogs.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var pendingCallAction by remember { mutableStateOf<PendingCallAction?>(null) }
    var openDialpadAfterRolePrompt by remember { mutableStateOf(true) }
    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }

    // Consume external ACTION_DIAL / tel: intents cleanly
    LaunchedEffect(pendingDialIntentNumber) {
        if (!pendingDialIntentNumber.isNullOrBlank()) {
            viewModel.handleDialIntentNumber(pendingDialIntentNumber)
            onConsumedDialIntent()
        }
    }

    // Refresh overlay permission, default dialer role, active SIMs, call logs, and contacts on resume
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = Settings.canDrawOverlays(context)
                hasOverlayPermission = granted
                viewModel.onOverlayPermissionRefreshed(granted)
                viewModel.refreshTelecomEnvironment()
                viewModel.refreshDeviceContacts()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Bind hardware volume keys to STREAM_VOICE_CALL when a call (SIM or SIP) is active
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

    // Multi-permission launcher for Telecom (SIM) + VoIP (SIP) permissions
    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val action = pendingCallAction
        pendingCallAction = null

        viewModel.refreshTelecomEnvironment()
        viewModel.refreshDeviceContacts()

        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

        when (action) {
            is PendingCallAction.SmartCall -> {
                if (uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP || micGranted) {
                    viewModel.initiateSmartCall(action.number, action.displayName)
                } else {
                    viewModel.notifyMessage("Microphone permission is required for SIP audio")
                }
            }
            is PendingCallAction.DialpadSipCall -> {
                if (micGranted) {
                    viewModel.placeCallFromDialpad(action.accountIndex)
                } else {
                    viewModel.notifyMessage("Microphone permission is required for SIP audio")
                }
            }
            is PendingCallAction.DialpadSimCall -> {
                viewModel.placeSimCallFromDialpad(action.simInfo)
            }
            is PendingCallAction.PickerSipConfirm -> {
                if (micGranted) {
                    viewModel.confirmAccountPickerSelection(action.accountIndex)
                } else {
                    viewModel.notifyMessage("Microphone permission is required for SIP audio")
                }
            }
            is PendingCallAction.PickerSimConfirm -> {
                viewModel.confirmSimPickerSelection(action.simInfo)
            }
            PendingCallAction.AnswerIncoming -> {
                if (callState.isSimCall || micGranted) {
                    viewModel.answerActiveCall()
                } else {
                    viewModel.notifyMessage("Microphone permission is required for call audio")
                }
            }
            null -> Unit
        }
    }

    fun requestTelecomAndVoipPermissions(includeTelecom: Boolean) {
        val required = buildList {
            if (includeTelecom) {
                add(Manifest.permission.CALL_PHONE)
                add(Manifest.permission.READ_PHONE_STATE)
                add(Manifest.permission.READ_CALL_LOG)
                add(Manifest.permission.READ_CONTACTS)
            }
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        val missing = required.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            runtimePermissionLauncher.launch(missing.toTypedArray())
        }
    }

    // System Default Dialer role request launcher (RoleManager.ROLE_DIALER)
    val defaultDialerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.activateDefaultDialerMode(openDialpadWithHint = openDialpadAfterRolePrompt)
        requestTelecomAndVoipPermissions(includeTelecom = true)
    }

    fun launchDefaultDialerSetup(openDialpadWithHint: Boolean) {
        openDialpadAfterRolePrompt = openDialpadWithHint
        TelecomHelper.setInCallServiceEnabled(context, true)
        if (TelecomHelper.isDefaultDialer(context)) {
            viewModel.activateDefaultDialerMode(openDialpadWithHint = openDialpadWithHint)
            requestTelecomAndVoipPermissions(includeTelecom = true)
            return
        }
        val roleIntent = TelecomHelper.createDefaultDialerIntent(context)
        if (roleIntent != null) {
            runCatching {
                defaultDialerLauncher.launch(roleIntent)
            }.onFailure {
                viewModel.activateDefaultDialerMode(openDialpadWithHint = openDialpadWithHint)
                requestTelecomAndVoipPermissions(includeTelecom = true)
            }
        } else {
            viewModel.activateDefaultDialerMode(openDialpadWithHint = openDialpadWithHint)
            requestTelecomAndVoipPermissions(includeTelecom = true)
        }
    }

    fun runWithSipMicPermission(action: PendingCallAction) {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            when (action) {
                is PendingCallAction.SmartCall -> viewModel.initiateSmartCall(action.number, action.displayName)
                is PendingCallAction.DialpadSipCall -> viewModel.placeCallFromDialpad(action.accountIndex)
                is PendingCallAction.PickerSipConfirm -> viewModel.confirmAccountPickerSelection(action.accountIndex)
                PendingCallAction.AnswerIncoming -> viewModel.answerActiveCall()
                else -> Unit
            }
        } else {
            pendingCallAction = action
            runtimePermissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
        }
    }

    fun runWithSimCallPermission(action: PendingCallAction) {
        if (uiState.callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
            viewModel.notifyMessage("SIM calling is turned off in Only SIP mode")
            return
        }
        val hasCallPhone = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCallPhone) {
            when (action) {
                is PendingCallAction.DialpadSimCall -> viewModel.placeSimCallFromDialpad(action.simInfo)
                is PendingCallAction.PickerSimConfirm -> viewModel.confirmSimPickerSelection(action.simInfo)
                else -> Unit
            }
        } else {
            pendingCallAction = action
            runtimePermissionLauncher.launch(
                arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE)
            )
        }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshDeviceContacts()
        if (granted) {
            viewModel.notifyMessage("Device contacts synced")
        } else {
            viewModel.notifyMessage("Using local CLros Sip contacts")
        }
    }

    // Request VoIP permissions cleanly when user signs in under ONLY_SIP mode
    LaunchedEffect(uiState.isLoggedIn, uiState.callingMode) {
        if (uiState.isLoggedIn && uiState.callingMode == AppCallingMode.ONLY_SIP) {
            requestTelecomAndVoipPermissions(includeTelecom = false)
        }
    }

    // Auto-request READ_CONTACTS once when user opens the Contacts tab
    var hasAutoPromptedContacts by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.activeTab, uiState.isLoggedIn) {
        if (uiState.isLoggedIn &&
            uiState.activeTab == DialerTab.CONTACTS &&
            !uiState.hasContactsPermission &&
            !hasAutoPromptedContacts
        ) {
            hasAutoPromptedContacts = true
            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Handle system Back gestures cleanly for ActiveCallScreen & Dialpad
    BackHandler(enabled = callState.isActive && !callState.isMinimized) {
        viewModel.setActiveCallMinimized(true)
    }
    BackHandler(
        enabled = uiState.isDialpadOpen &&
            !callState.isActive &&
            !uiState.showSettingsScreen &&
            !uiState.showCallingAccountsScreen &&
            !uiState.showCallRecordingScreen &&
            uiState.callDetailNumber == null &&
            uiState.contactDetailId == null
    ) {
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
    val selectedContactLogs = remember(callLogs, selectedContact) {
        val c = selectedContact ?: return@remember emptyList()
        callLogs.filter { log ->
            c.phoneNumbers.any { entry -> DialerRepository.numbersMatch(entry.number, log.number) }
        }
    }
    val selectedContactRecordings = remember(recordings, selectedContact) {
        val c = selectedContact ?: return@remember emptyList()
        recordings.filter { rec ->
            c.phoneNumbers.any { entry -> DialerRepository.numbersMatch(entry.number, rec.callerNumber) }
        }
    }

    // Show in-app Compose FloatingCallPill fallback whenever system overlay is turned off or ungranted
    val isSystemOverlayActive = hasOverlayPermission && uiState.isFloatingOverlayEnabled
    val showInAppFloatingPill = callState.isActive && callState.isMinimized && !isSystemOverlayActive

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            uiState.callingMode == AppCallingMode.UNSET -> {
                CallingModeScreen(
                    onContinue = { chosenMode ->
                        when (chosenMode) {
                            AppCallingMode.DEFAULT_DIALER_PLUS_SIP -> {
                                launchDefaultDialerSetup(openDialpadWithHint = true)
                            }
                            AppCallingMode.ONLY_SIP -> {
                                viewModel.activateOnlySipMode()
                            }
                            AppCallingMode.UNSET -> Unit
                        }
                    }
                )
            }

            uiState.callingMode == AppCallingMode.ONLY_SIP && !uiState.isLoggedIn -> {
                LoginScreen(
                    state = loginState,
                    onServerChange = viewModel::onLoginServerChange,
                    onAccountNameChange = viewModel::onLoginAccountNameChange,
                    onUsernameChange = viewModel::onLoginUsernameChange,
                    onPasswordChange = viewModel::onLoginPasswordChange,
                    onRememberMeChange = viewModel::onRememberMeToggle,
                    onSubmit = viewModel::submitLogin,
                    onSwitchToDefaultDialer = {
                        launchDefaultDialerSetup(openDialpadWithHint = true)
                    }
                )
            }

            else -> {
                DialerMainScreen(
                    uiState = uiState,
                    accountStatus = accountStatus,
                    accounts = configuredAccounts,
                    activeSims = activeSims,
                    callLogs = callLogs,
                    contacts = contacts,
                    hasTopFloatingPill = callState.isActive && callState.isMinimized,
                    onSelectTab = viewModel::selectTab,
                    onSelectCallHistoryFilter = viewModel::selectCallHistoryFilter,
                    onToggleEditMode = viewModel::toggleEditMode,
                    onToggleLogSelection = viewModel::toggleLogSelection,
                    onToggleSelectAllLogs = viewModel::toggleSelectAllLogs,
                    onDeleteSelectedLogs = viewModel::deleteSelectedCallLogs,
                    onCallClick = { number, name ->
                        if (uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
                            viewModel.initiateSmartCall(number, name)
                        } else {
                            runWithSipMicPermission(PendingCallAction.SmartCall(number, name))
                        }
                    },
                    onOpenCallDetails = viewModel::openCallDetails,
                    onOpenContactDetails = viewModel::openContactDetails,
                    onSearchQueryChange = viewModel::onContactSearchChange,
                    onRequestSyncContacts = {
                        contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    },
                    onOpenAddContact = viewModel::openAddContactDialog,
                    onEditContact = viewModel::openEditContactDialog,
                    onDeleteContact = viewModel::requestDeleteLocalContact,
                    onOpenDialpad = viewModel::openDialpad,
                    onCloseDialpad = viewModel::closeDialpad,
                    onDialDigit = viewModel::appendDialDigit,
                    onDialBackspace = viewModel::backspaceDialDigit,
                    onDialClear = viewModel::clearDialedNumber,
                    onFillDialpadNumber = viewModel::setDialedNumber,
                    onCallSimFromDialpad = { simInfo ->
                        runWithSimCallPermission(PendingCallAction.DialpadSimCall(simInfo))
                    },
                    onCallFromDialpad = { accountIdx ->
                        if (accountIdx < 0) {
                            viewModel.placeCallFromDialpad(accountIdx)
                        } else {
                            runWithSipMicPermission(PendingCallAction.DialpadSipCall(accountIdx))
                        }
                    },
                    onAddSipAccountFromDialpad = {
                        viewModel.dismissSipSwipeHint()
                        viewModel.openCallingAccountsScreen(fromSettings = true)
                    },
                    onDismissSipSwipeHint = viewModel::dismissSipSwipeHint,
                    onToggleSipOnline = viewModel::toggleSipOnline,
                    onOpenCallingAccounts = { viewModel.openCallingAccountsScreen(fromSettings = false) },
                    onOpenSettings = viewModel::openSettingsScreen,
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
                                if (uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
                                    viewModel.initiateSmartCall(number, name)
                                } else {
                                    runWithSipMicPermission(PendingCallAction.SmartCall(number, name))
                                }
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
                            callLogsForContact = selectedContactLogs,
                            recordingsForContact = selectedContactRecordings,
                            playbackState = playbackState,
                            onBack = viewModel::closeContactDetails,
                            onCall = { number, name ->
                                if (uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
                                    viewModel.initiateSmartCall(number, name)
                                } else {
                                    runWithSipMicPermission(PendingCallAction.SmartCall(number, name))
                                }
                            },
                            onToggleFavorite = viewModel::toggleLocalContactFavorite,
                            onEditLocal = viewModel::openEditContactDialog,
                            onDeleteLocal = viewModel::requestDeleteLocalContact,
                            onTogglePlayRecording = viewModel::togglePlayRecording,
                            onSeekRecording = viewModel::seekRecording,
                            onNotify = viewModel::notifyMessage
                        )
                    }
                }

                // Settings Screen (includes Calling Mode switcher)
                AnimatedVisibility(
                    visible = uiState.showSettingsScreen,
                    enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                    exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut()
                ) {
                    SettingsScreen(
                        callingMode = uiState.callingMode,
                        isDefaultDialer = uiState.isDefaultDialer,
                        configuredAccountCount = configuredAccounts.size,
                        autoRecordEnabled = uiState.autoRecordCalls,
                        recordingsCount = recordings.size,
                        hasOverlayPermission = hasOverlayPermission,
                        isFloatingOverlayEnabled = uiState.isFloatingOverlayEnabled,
                        onBack = viewModel::closeSettingsScreen,
                        onSelectCallingMode = { newMode ->
                            when (newMode) {
                                AppCallingMode.DEFAULT_DIALER_PLUS_SIP -> {
                                    launchDefaultDialerSetup(openDialpadWithHint = false)
                                }
                                AppCallingMode.ONLY_SIP -> {
                                    viewModel.activateOnlySipMode()
                                }
                                AppCallingMode.UNSET -> Unit
                            }
                        },
                        onRequestDefaultDialerRole = {
                            launchDefaultDialerSetup(openDialpadWithHint = false)
                        },
                        onOpenCallingAccounts = { viewModel.openCallingAccountsScreen(fromSettings = true) },
                        onOpenCallRecording = viewModel::openCallRecordingScreen,
                        onToggleFloatingOverlay = viewModel::toggleFloatingOverlay,
                        onOpenOverlaySettings = { openOverlayPermissionSettings(context) },
                        onSpamShieldClick = {
                            viewModel.notifyMessage("Spam & Caller ID Shield is coming soon")
                        }
                    )
                }

                // Calling Accounts Screen (Multi-SIP UDP + Editable SIP Server + Drag-to-Reorder + Edit)
                AnimatedVisibility(
                    visible = uiState.showCallingAccountsScreen,
                    enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                    exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut()
                ) {
                    CallingAccountsScreen(
                        callingMode = uiState.callingMode,
                        accounts = configuredAccounts,
                        accountStates = accountStates,
                        onBack = viewModel::closeCallingAccountsScreen,
                        onAddAccount = viewModel::addCallingAccount,
                        onEditAccount = viewModel::updateCallingAccount,
                        onRemoveAccount = viewModel::removeCallingAccount,
                        onReorderAccounts = viewModel::reorderCallingAccounts
                    )
                }

                // Call Recording Screen (Auto-Record + In-App Audio Player)
                AnimatedVisibility(
                    visible = uiState.showCallRecordingScreen,
                    enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                    exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut()
                ) {
                    CallRecordingScreen(
                        autoRecordEnabled = uiState.autoRecordCalls,
                        recordings = recordings,
                        playbackState = playbackState,
                        onBack = viewModel::closeCallRecordingScreen,
                        onToggleAutoRecord = viewModel::setAutoRecordCalls,
                        onTogglePlay = viewModel::togglePlayRecording,
                        onSeek = viewModel::seekRecording,
                        onDeleteRecording = viewModel::deleteRecording
                    )
                }
            }
        }

        // Full-Screen Call Presentation (Unified for both SIM and SIP calls):
        // - INCOMING_RINGING -> Light swipe-up IncomingCallScreen
        // - OUTGOING / CONNECTED / ON_HOLD -> Plain Dark Slate ActiveCallScreen with subtle contact photo gradient
        AnimatedVisibility(
            visible = callState.isActive && !callState.isMinimized,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            if (callState.phase == CallPhase.INCOMING_RINGING) {
                IncomingCallScreen(
                    state = callState,
                    onSwipeReceive = {
                        if (callState.isSimCall) {
                            viewModel.answerActiveCall()
                        } else {
                            runWithSipMicPermission(PendingCallAction.AnswerIncoming)
                        }
                    },
                    onSwipeDecline = viewModel::hangupActiveCall
                )
            } else {
                ActiveCallScreen(
                    state = callState,
                    onToggleMute = viewModel::toggleActiveCallMute,
                    onToggleHold = viewModel::toggleActiveCallHold,
                    onToggleSpeaker = viewModel::toggleActiveCallSpeaker,
                    onToggleKeypad = viewModel::toggleActiveCallKeypad,
                    onToggleRecording = viewModel::toggleActiveCallRecording,
                    onSendDtmf = viewModel::sendActiveCallDtmf,
                    onMinimize = { viewModel.setActiveCallMinimized(true) },
                    onAnswer = {
                        if (callState.isSimCall) {
                            viewModel.answerActiveCall()
                        } else {
                            runWithSipMicPermission(PendingCallAction.AnswerIncoming)
                        }
                    },
                    onHangup = viewModel::hangupActiveCall
                )
            }
        }

        // In-App Fallback Floating Call Pill (only when Draw Over Other Apps is NOT granted)
        AnimatedVisibility(
            visible = showInAppFloatingPill,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            FloatingCallPill(
                state = callState,
                onExpand = { viewModel.setActiveCallMinimized(false) },
                onAnswer = {
                    if (callState.isSimCall) {
                        viewModel.answerActiveCall()
                    } else {
                        runWithSipMicPermission(PendingCallAction.AnswerIncoming)
                    }
                },
                onHangup = viewModel::hangupActiveCall,
                onToggleSpeaker = viewModel::toggleActiveCallSpeaker
            )
        }

        // Account Picker: Centered 3-Account Dial Dialog (from dialpad SIP pill) or SIM+SIP Bottom Sheet
        uiState.pendingAccountPickerTarget?.let { target ->
            if (target.useCenteredDialog) {
                SipAccountDialDialog(
                    target = target,
                    accounts = configuredAccounts,
                    accountStates = accountStates,
                    onSelectAccount = { idx ->
                        runWithSipMicPermission(PendingCallAction.PickerSipConfirm(idx))
                    },
                    onDismiss = viewModel::dismissAccountPicker
                )
            } else {
                AccountPickerBottomSheet(
                    target = target,
                    activeSims = activeSims,
                    accounts = configuredAccounts,
                    accountStates = accountStates,
                    onSelectSim = { simInfo ->
                        runWithSimCallPermission(PendingCallAction.PickerSimConfirm(simInfo))
                    },
                    onSelectAccount = { idx ->
                        runWithSipMicPermission(PendingCallAction.PickerSipConfirm(idx))
                    },
                    onDismiss = viewModel::dismissAccountPicker
                )
            }
        }

        // User-Initiated Floating Call Overlay Opt-In Dialog (only shown when user toggles ON in Settings)
        if (uiState.showOverlayPermissionDialog && !hasOverlayPermission) {
            OverlayPermissionDialog(
                onEnableOverlay = {
                    openOverlayPermissionSettings(context)
                },
                onDismiss = viewModel::dismissOverlayPermissionDialog
            )
        }

        if (uiState.showAddContactDialog) {
            AddContactDialog(
                initialPhone = uiState.addContactPrefillPhone,
                onDismiss = viewModel::closeAddContactDialog,
                onSave = viewModel::saveNewLocalContact
            )
        }

        uiState.editingContact?.let { contactToEdit ->
            EditContactDialog(
                contact = contactToEdit,
                onDismiss = viewModel::closeEditContactDialog,
                onSave = { updatedName, updatedPhone ->
                    viewModel.saveEditedLocalContact(contactToEdit, updatedName, updatedPhone)
                }
            )
        }

        uiState.pendingDeleteContact?.let { contactToDelete ->
            DeleteContactConfirmDialog(
                contact = contactToDelete,
                onDismiss = viewModel::dismissDeleteLocalContact,
                onConfirmDelete = viewModel::confirmDeleteLocalContact
            )
        }

        // Snackbar Host
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        )
    }
}

private fun openOverlayPermissionSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
