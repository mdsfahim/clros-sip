package com.example

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.sip.SipForegroundService
import com.example.sip.SipManager
import com.example.telecom.OemRecordingHelper
import com.example.telecom.TelecomHelper
import com.example.telecom.TelecomSimInfo
import com.example.ui.DialerTab
import com.example.ui.DialerViewModel
import com.example.ui.screens.AccountPickerBottomSheet
import com.example.ui.screens.AddContactDialog
import com.example.ui.screens.CallDetailsScreen
import com.example.ui.screens.CallRecordingScreen
import com.example.ui.screens.CallingAccountsScreen
import com.example.ui.screens.CallingModeScreen
import com.example.ui.screens.ContactDetailsScreen
import com.example.ui.screens.DeleteContactConfirmDialog
import com.example.ui.screens.DialerMainScreen
import com.example.ui.screens.EditContactDialog
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.OverlayPermissionDialog
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SipAccountDialDialog
import com.example.ui.theme.AppMotion
import com.example.ui.theme.CLrosSipTheme
import com.example.ui.theme.ThemePreferenceController
import com.example.ui.theme.resolveDarkTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val _incomingDialNumber = MutableStateFlow<String?>(null)
    private val incomingDialNumber = _incomingDialNumber.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        handleLaunchIntent(intent)

        setContent {
            val themeMode by ThemePreferenceController.themeMode.collectAsStateWithLifecycle()
            val isDark = resolveDarkTheme(themeMode)
            SideEffect {
                val barStyle = if (isDark) {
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
            }
            CLrosSipTheme(darkTheme = isDark) {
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
            CallActivity.launch(this)
            return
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
    data class DirectSimCall(val number: String, val simInfo: TelecomSimInfo) : PendingCallAction
    data class DirectSipCall(val number: String, val displayName: String?, val accountIndex: Int) : PendingCallAction
}

@Composable
private fun CLrosSipApp(
    pendingDialIntentNumber: String?,
    onConsumedDialIntent: () -> Unit,
    viewModel: DialerViewModel = viewModel()
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    val loginState by viewModel.loginState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val accountStatus by viewModel.accountStatus.collectAsStateWithLifecycle()
    val configuredAccounts by viewModel.configuredAccounts.collectAsStateWithLifecycle()
    val accountStates by viewModel.accountStates.collectAsStateWithLifecycle()
    val activeSims by viewModel.activeSims.collectAsStateWithLifecycle()
    val callLogs by viewModel.callLogs.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var pendingCallAction by remember { mutableStateOf<PendingCallAction?>(null) }
    var openDialpadAfterRolePrompt by remember { mutableStateOf(true) }
    var overlayPollJob by remember { mutableStateOf<Job?>(null) }

    // Bounded multi-step re-check covering Android 10-15 / OPPO ColorOS AppOps propagation delay
    fun scheduleOverlayPermissionSync(finalizePendingAfterWindow: Boolean) {
        overlayPollJob?.cancel()
        overlayPollJob = coroutineScope.launch {
            viewModel.syncOverlayPermission(clearPendingIfDenied = false)
            if (Settings.canDrawOverlays(context)) return@launch

            delay(250L)
            viewModel.syncOverlayPermission(clearPendingIfDenied = false)
            if (Settings.canDrawOverlays(context)) return@launch

            delay(400L)
            viewModel.syncOverlayPermission(clearPendingIfDenied = false)
            if (Settings.canDrawOverlays(context)) return@launch

            delay(700L)
            viewModel.syncOverlayPermission(clearPendingIfDenied = finalizePendingAfterWindow)
        }
    }

    // Dedicated ActivityResult launcher for Draw Over Other Apps system Settings
    val overlaySettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        scheduleOverlayPermissionSync(finalizePendingAfterWindow = true)
    }

    fun launchOverlayPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        runCatching {
            overlaySettingsLauncher.launch(intent)
        }.onFailure {
            runCatching {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    // Consume external ACTION_DIAL / tel: intents cleanly
    LaunchedEffect(pendingDialIntentNumber) {
        if (!pendingDialIntentNumber.isNullOrBlank()) {
            viewModel.handleDialIntentNumber(pendingDialIntentNumber)
            onConsumedDialIntent()
        }
    }

    // Real-time AppOps listener for instant SYSTEM_ALERT_WINDOW grant/revoke detection on ColorOS & Android
    DisposableEffect(context) {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
        val mainHandler = Handler(Looper.getMainLooper())
        val opListener = AppOpsManager.OnOpChangedListener { op, packageName ->
            if (op == AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW &&
                (packageName == null || packageName == context.packageName)
            ) {
                mainHandler.post {
                    viewModel.syncOverlayPermission(clearPendingIfDenied = false)
                }
            }
        }
        runCatching {
            appOps?.startWatchingMode(
                AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                context.packageName,
                opListener
            )
        }
        onDispose {
            runCatching { appOps?.stopWatchingMode(opListener) }
        }
    }

    // Refresh overlay permission, default dialer role, active SIMs, call logs, and contacts on resume
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scheduleOverlayPermissionSync(finalizePendingAfterWindow = true)
                viewModel.refreshTelecomEnvironment()
                viewModel.refreshOemRecordingReadiness()
                viewModel.refreshDeviceContacts()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            overlayPollJob?.cancel()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Multi-permission launcher for Telecom (SIM) + VoIP (SIP) permissions
    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val action = pendingCallAction
        pendingCallAction = null

        viewModel.refreshTelecomEnvironment()
        viewModel.refreshOemRecordingReadiness()
        viewModel.refreshDeviceContacts()

        // Show first-open Floating Call Overlay prompt cleanly AFTER runtime permission modals close
        viewModel.showQueuedFirstOpenOverlayPromptIfReady()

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
            is PendingCallAction.DirectSimCall -> {
                viewModel.placeSimCall(action.number, action.simInfo)
            }
            is PendingCallAction.DirectSipCall -> {
                if (micGranted) {
                    viewModel.placeCall(action.number, action.displayName, action.accountIndex)
                } else {
                    viewModel.notifyMessage("Microphone permission is required for SIP audio")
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
        } else {
            viewModel.showQueuedFirstOpenOverlayPromptIfReady()
        }
    }

    // System Default Dialer role request launcher (RoleManager.ROLE_DIALER)
    val defaultDialerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.activateDefaultDialerMode(openDialpadWithHint = openDialpadAfterRolePrompt)
        viewModel.refreshOemRecordingReadiness()
        requestTelecomAndVoipPermissions(includeTelecom = true)
    }

    // Zero-broad-permission SAF folder picker for importing built-in OEM recordings
    val oemRecordingsFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.importOemRecordingsFromFolder(treeUri)
        }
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
                is PendingCallAction.DirectSipCall -> viewModel.placeCall(action.number, action.displayName, action.accountIndex)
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
                is PendingCallAction.DirectSimCall -> viewModel.placeSimCall(action.number, action.simInfo)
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

    // Request VoIP permissions cleanly when user enters ONLY_SIP mode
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

    // Handle system Back gestures cleanly for Dialpad
    BackHandler(
        enabled = uiState.isDialpadOpen &&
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
        if (target == null) emptyList() else callLogs.filter { DialerRepository.numbersMatch(it.number, target) }
    }
    val callDetailRecordings = remember(recordings, uiState.callDetailNumber) {
        val target = uiState.callDetailNumber ?: return@remember emptyList()
        recordings.filter { DialerRepository.numbersMatch(it.callerNumber, target) }
    }
    val callDetailName = remember(callDetailLogs, contacts, uiState.callDetailNumber) {
        val target = uiState.callDetailNumber ?: return@remember null
        callDetailLogs.firstOrNull { !it.displayName.isNullOrBlank() }?.displayName
            ?: contacts.firstOrNull { c ->
                c.phoneNumbers.any { DialerRepository.numbersMatch(it.number, target) }
            }?.name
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
                                requestTelecomAndVoipPermissions(includeTelecom = false)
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
                    accountStates = accountStates,
                    activeSims = activeSims,
                    callLogs = callLogs,
                    contacts = contacts,
                    onSelectTab = viewModel::selectTab,
                    onSelectCallHistoryFilter = viewModel::selectCallHistoryFilter,
                    onToggleEditMode = viewModel::toggleEditMode,
                    onToggleLogGroupSelection = viewModel::toggleLogGroupSelection,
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
                    onToggleAccountPaused = viewModel::toggleSipAccountPaused,
                    onOpenCallingAccounts = { viewModel.openCallingAccountsScreen(fromSettings = false) },
                    onOpenSettings = viewModel::openSettingsScreen
                )

                // Call Details Overlay
                AnimatedVisibility(
                    visible = uiState.callDetailNumber != null,
                    enter = AppMotion.screenEnter(reducedMotion),
                    exit = AppMotion.screenExit(reducedMotion)
                ) {
                    uiState.callDetailNumber?.let { targetNumber ->
                        CallDetailsScreen(
                            number = targetNumber,
                            displayName = callDetailName,
                            logsForNumber = callDetailLogs,
                            recordingsForNumber = callDetailRecordings,
                            playbackState = playbackState,
                            onBack = viewModel::closeCallDetails,
                            onCall = { number, name ->
                                if (uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
                                    viewModel.initiateSmartCall(number, name)
                                } else {
                                    runWithSipMicPermission(PendingCallAction.SmartCall(number, name))
                                }
                            },
                            onSaveContact = viewModel::openAddContactDialog,
                            onTogglePlayRecording = viewModel::togglePlayRecording,
                            onSeekRecording = viewModel::seekRecording,
                            onDismissReceiverTip = viewModel::dismissReceiverModeTip,
                            onNotify = viewModel::notifyMessage
                        )
                    }
                }

                // Contact Details Overlay
                AnimatedVisibility(
                    visible = selectedContact != null,
                    enter = AppMotion.screenEnter(reducedMotion),
                    exit = AppMotion.screenExit(reducedMotion)
                ) {
                    selectedContact?.let { contact ->
                        ContactDetailsScreen(
                            contact = contact,
                            callLogsForContact = selectedContactLogs,
                            recordingsForContact = selectedContactRecordings,
                            playbackState = playbackState,
                            callingMode = uiState.callingMode,
                            activeSims = activeSims,
                            configuredAccounts = configuredAccounts,
                            onBack = viewModel::closeContactDetails,
                            onCall = { number, name ->
                                if (uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
                                    viewModel.initiateSmartCall(number, name)
                                } else {
                                    runWithSipMicPermission(PendingCallAction.SmartCall(number, name))
                                }
                            },
                            onCallWithSim = { number, simInfo ->
                                runWithSimCallPermission(PendingCallAction.DirectSimCall(number, simInfo))
                            },
                            onCallWithSip = { number, name, accountIndex ->
                                runWithSipMicPermission(PendingCallAction.DirectSipCall(number, name, accountIndex))
                            },
                            onToggleFavorite = viewModel::toggleLocalContactFavorite,
                            onEditLocal = viewModel::openEditContactDialog,
                            onDeleteLocal = viewModel::requestDeleteLocalContact,
                            onTogglePlayRecording = viewModel::togglePlayRecording,
                            onSeekRecording = viewModel::seekRecording,
                            onDismissReceiverTip = viewModel::dismissReceiverModeTip,
                            onNotify = viewModel::notifyMessage
                        )
                    }
                }

                // Settings Screen (includes Calling Mode switcher)
                AnimatedVisibility(
                    visible = uiState.showSettingsScreen,
                    enter = AppMotion.screenEnter(reducedMotion),
                    exit = AppMotion.screenExit(reducedMotion)
                ) {
                    SettingsScreen(
                        themeMode = uiState.themeMode,
                        callingMode = uiState.callingMode,
                        isDefaultDialer = uiState.isDefaultDialer,
                        configuredAccountCount = configuredAccounts.size,
                        autoRecordEnabled = uiState.autoRecordCalls,
                        recordingsCount = recordings.size,
                        hasOverlayPermission = uiState.hasOverlayPermission,
                        isFloatingOverlayEnabled = uiState.isFloatingOverlayEnabled,
                        onBack = viewModel::closeSettingsScreen,
                        onSelectThemeMode = viewModel::setThemeMode,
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
                        onOpenOverlaySettings = {
                            if (!uiState.hasOverlayPermission) {
                                viewModel.markOverlayPromptVisited()
                            }
                            launchOverlayPermissionSettings()
                        },
                        onSpamShieldClick = {
                            viewModel.notifyMessage("Spam & Caller ID Shield is coming soon")
                        }
                    )
                }

                // Calling Accounts Screen (Multi-SIP UDP + Editable SIP Server + Drag-to-Reorder + Edit)
                AnimatedVisibility(
                    visible = uiState.showCallingAccountsScreen,
                    enter = AppMotion.screenEnter(reducedMotion),
                    exit = AppMotion.screenExit(reducedMotion)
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
                    enter = AppMotion.screenEnter(reducedMotion),
                    exit = AppMotion.screenExit(reducedMotion)
                ) {
                    CallRecordingScreen(
                        autoRecordEnabled = uiState.autoRecordCalls,
                        simSpeakerAssistEnabled = uiState.simSpeakerAssistEnabled,
                        simRecordAudioSource = uiState.simRecordAudioSource,
                        oemReadiness = uiState.oemRecordingReadiness,
                        hasLinkedOemFolder = uiState.hasLinkedOemRecordingsFolder,
                        recordings = recordings,
                        playbackState = playbackState,
                        onBack = viewModel::closeCallRecordingScreen,
                        onToggleAutoRecord = viewModel::setAutoRecordCalls,
                        onToggleSimSpeakerAssist = viewModel::setSimSpeakerAssistEnabled,
                        onSelectSimAudioSource = viewModel::setSimRecordAudioSource,
                        onRequestDefaultDialer = {
                            launchDefaultDialerSetup(openDialpadWithHint = false)
                        },
                        onRequestMicPermission = {
                            runtimePermissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                        },
                        onOpenOemBackgroundPermissions = {
                            OemRecordingHelper.openOemBackgroundPermissions(context)
                        },
                        onPickOemRecordingsFolder = {
                            runCatching {
                                oemRecordingsFolderLauncher.launch(null)
                            }.onFailure {
                                viewModel.notifyMessage("Unable to open folder picker on this device")
                            }
                        },
                        onResyncOemRecordingsFolder = viewModel::resyncLinkedOemRecordingsFolder,
                        onTogglePlay = viewModel::togglePlayRecording,
                        onSeek = viewModel::seekRecording,
                        onDismissReceiverTip = viewModel::dismissReceiverModeTip,
                        onDeleteRecording = viewModel::deleteRecording
                    )
                }
            }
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

        // Floating Call Overlay Permission Dialog (single-shot after runtime permissions or from Settings toggle)
        if (uiState.showOverlayPermissionDialog && !uiState.hasOverlayPermission) {
            OverlayPermissionDialog(
                onEnableOverlay = {
                    viewModel.markOverlayPromptVisited()
                    launchOverlayPermissionSettings()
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
