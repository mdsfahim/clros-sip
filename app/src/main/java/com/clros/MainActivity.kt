package com.clros

import android.Manifest
import android.app.AppOpsManager
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Settings
import com.clros.sip.OverlayPermissionChecker
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.clros.data.ContactItem
import com.clros.data.ContactPhoneType
import com.clros.data.DialerRepository
import com.clros.security.ScreenPrivacyController
import com.clros.security.SecureLogger
import com.clros.sip.AppCallingMode
import com.clros.sip.SipForegroundService
import com.clros.sip.SipManager
import com.clros.telecom.MissedCallNotifier
import com.clros.telecom.ScheduledCallReminderManager
import com.clros.telecom.SimCallBridge
import com.clros.telecom.TelecomHelper
import com.clros.telecom.TelecomSimInfo
import com.clros.simbalance.AirtelUssdSessionCoordinator
import com.clros.simbalance.SimBalanceMode
import com.clros.simbalance.SimBalanceSetupStep
import com.clros.ui.components.AirtelAccessibilityConsentDialog
import com.clros.ui.DialerTab
import com.clros.ui.DialerViewModel
import com.clros.ui.components.AppBottomSnackbarHost
import com.clros.ui.components.FloatingFeatureSuggestionBanner
import com.clros.ui.components.InAppActiveCallBar
import com.clros.ui.components.MizuBalanceSetupDialog
import com.clros.ui.components.SimBalanceDetailDialog
import com.clros.ui.components.SimBalanceOptInDialog
import com.clros.ui.components.SimOperatorAuthDialog
import com.clros.ui.components.SimOperatorPickerDialog
import com.clros.ui.components.TranslucentBottomBannerSurface
import com.clros.ui.components.collectDeduplicatedBottomMessages
import com.clros.callerid.CallerIdUtils
import com.clros.ui.screens.AccountPickerBottomSheet
import com.clros.ui.screens.AppInfoScreen
import com.clros.ui.screens.AppUpdatePopupDialog
import com.clros.ui.screens.AudioCodecsScreen
import com.clros.ui.screens.BackupRestoreScreen
import com.clros.ui.screens.BalanceOverviewScreen
import com.clros.ui.screens.BalanceSettingsScreen
import com.clros.ui.screens.CallDetailsScreen
import com.clros.ui.screens.CallRecordingScreen
import com.clros.ui.screens.CallLogImporterScreen
import com.clros.ui.screens.CallerIdSpamScreen
import com.clros.ui.screens.CallingAccountsScreen
import com.clros.ui.screens.CallingModeScreen
import com.clros.ui.screens.ContactDetailsScreen
import com.clros.ui.screens.DeleteContactConfirmDialog
import com.clros.ui.screens.DiagnosticLogsScreen
import com.clros.ui.screens.DialerMainScreen
import com.clros.ui.screens.EditContactDialog
import com.clros.ui.screens.FloatingOverlaySettingsScreen
import com.clros.ui.screens.FloatingOverlayStyleScreen
import com.clros.ui.screens.LaunchSplashScreen
import com.clros.ui.screens.LoginScreen
import com.clros.ui.screens.NewContactBottomSheet
import com.clros.ui.screens.OfflineMissedCallsSettingsScreen
import com.clros.ui.screens.OverlayPermissionDialog
import com.clros.ui.screens.ScheduledCallsSettingsScreen
import com.clros.ui.screens.SettingsScreen
import com.clros.ui.screens.SipAccountDialDialog
import com.clros.ui.screens.DialerCustomizeScreen
import com.clros.ui.screens.NavigationSettingsScreen
import com.clros.ui.screens.RecentCallsInfoSettingsScreen
import com.clros.ui.screens.SettingsDetailDestination
import com.clros.ui.screens.SplitPaneSettingsShell
import com.clros.ui.screens.ThemeCustomizationHubScreen
import com.clros.ui.screens.ThemeSettingsScreen
import com.clros.ui.screens.UsageStatisticsScreen
import com.clros.ui.screens.resolveSettingsDetailDestination
import com.clros.ui.theme.AppMotion
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.CLrosSipTheme
import com.clros.ui.theme.LandscapeTwoPaneMinWidth
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.ThemePreferenceController
import com.clros.ui.theme.pressScale
import com.clros.ui.theme.resolveDarkTheme
import com.clros.update.AppUpdateManager
import com.clros.update.AppUpdateNotifier
import com.clros.util.DeviceCapabilities
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val _incomingDialNumber = MutableStateFlow<String?>(null)
    private val incomingDialNumber = _incomingDialNumber.asStateFlow()

    private val _pendingMissedAction = MutableStateFlow<PendingMissedNotificationAction?>(null)
    private val pendingMissedAction = _pendingMissedAction.asStateFlow()

    private val _pendingScheduledAction = MutableStateFlow<PendingScheduledNotificationAction?>(null)
    private val pendingScheduledAction = _pendingScheduledAction.asStateFlow()

    private val _pendingOpenAppUpdate = MutableStateFlow(false)
    private val pendingOpenAppUpdate = _pendingOpenAppUpdate.asStateFlow()

    private val _showLaunchSplash = MutableStateFlow(false)
    private val showLaunchSplash = _showLaunchSplash.asStateFlow()

    private val _clipboardFocusEvent = MutableStateFlow<Pair<Long, String?>?>(null)
    private val clipboardFocusEvent = _clipboardFocusEvent.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val isFreshLaunchBeforeModeSelection =
            com.clros.data.SecureSessionStore(applicationContext).getCallingMode() == AppCallingMode.UNSET
        val urgentLaunch = isUrgentLaunchIntent(intent)
        if (!isFreshLaunchBeforeModeSelection && !urgentLaunch) {
            val repo = DialerRepository.getInstance(applicationContext)
            val splashStartMs = android.os.SystemClock.elapsedRealtime()
            splashScreen.setKeepOnScreenCondition {
                !repo.hasLoadedCallLogs.value &&
                    (android.os.SystemClock.elapsedRealtime() - splashStartMs) < 350L
            }
        }
        val shouldPlaySplash = isFreshLaunchBeforeModeSelection &&
            !hasPlayedLaunchSplash &&
            savedInstanceState == null &&
            !urgentLaunch
        if (shouldPlaySplash) {
            hasPlayedLaunchSplash = true
            _showLaunchSplash.value = true
        }

        handleLaunchIntent(intent)

        setContent {
            val themeMode by ThemePreferenceController.themeMode.collectAsStateWithLifecycle()
            val colorSource by ThemePreferenceController.colorSource.collectAsStateWithLifecycle()
            val customColorShade by ThemePreferenceController.customColorShade.collectAsStateWithLifecycle()
            val screenPrivacyEnabled by ScreenPrivacyController.isEnabled.collectAsStateWithLifecycle()
            val isDark = resolveDarkTheme(themeMode)
            SideEffect {
                ScreenPrivacyController.applyToActivity(this@MainActivity, screenPrivacyEnabled)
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
            CLrosSipTheme(
                darkTheme = isDark,
                colorSource = colorSource,
                customColorShade = customColorShade
            ) {
                val pendingDial by incomingDialNumber.collectAsStateWithLifecycle()
                val missedAction by pendingMissedAction.collectAsStateWithLifecycle()
                val scheduledAction by pendingScheduledAction.collectAsStateWithLifecycle()
                val openAppUpdate by pendingOpenAppUpdate.collectAsStateWithLifecycle()
                val splashVisible by showLaunchSplash.collectAsStateWithLifecycle()
                val clipboardEvent by clipboardFocusEvent.collectAsStateWithLifecycle()
                Box(modifier = Modifier.fillMaxSize()) {
                    CLrosSipApp(
                        pendingDialIntentNumber = pendingDial,
                        onConsumedDialIntent = { _incomingDialNumber.value = null },
                        pendingMissedAction = missedAction,
                        onConsumedMissedAction = { _pendingMissedAction.value = null },
                        pendingScheduledAction = scheduledAction,
                        onConsumedScheduledAction = { _pendingScheduledAction.value = null },
                        pendingOpenAppUpdate = openAppUpdate,
                        onConsumedOpenAppUpdate = { _pendingOpenAppUpdate.value = false },
                        clipboardFocusEvent = clipboardEvent
                    )
                    AnimatedVisibility(
                        visible = splashVisible,
                        exit = fadeOut(animationSpec = tween(durationMillis = 180))
                    ) {
                        LaunchSplashScreen(
                            onFinished = { _showLaunchSplash.value = false }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (isUrgentLaunchIntent(intent)) {
            _showLaunchSplash.value = false
        }
        handleLaunchIntent(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            val clipText = runCatching {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clip = cm?.primaryClip
                if (clip != null && clip.itemCount > 0) {
                    clip.getItemAt(0).coerceToText(this)?.toString()
                } else {
                    null
                }
            }.getOrNull()
            _clipboardFocusEvent.value = System.nanoTime() to clipText
        }
    }

    private fun isUrgentLaunchIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        if (intent.getBooleanExtra(SipForegroundService.EXTRA_OPEN_CALL_UI, false)) return true
        if (intent.getBooleanExtra(MissedCallNotifier.EXTRA_OPEN_MISSED_CALLS, false)) return true
        if (!intent.getStringExtra(MissedCallNotifier.EXTRA_MISSED_ACTION).isNullOrBlank()) return true
        if (!intent.getStringExtra(ScheduledCallReminderManager.EXTRA_CALL_NOW_NUMBER).isNullOrBlank()) return true
        if (intent.getBooleanExtra(ScheduledCallReminderManager.EXTRA_OPEN_SCHEDULED_CALLS, false)) return true
        if (intent.getBooleanExtra(AppUpdateNotifier.EXTRA_OPEN_APP_UPDATE, false)) return true
        val action = intent.action
        if ((action == Intent.ACTION_DIAL || action == Intent.ACTION_VIEW) &&
            intent.data?.scheme.equals("tel", ignoreCase = true)
        ) {
            return true
        }
        return false
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(SipForegroundService.EXTRA_OPEN_CALL_UI, false)) {
            intent.removeExtra(SipForegroundService.EXTRA_OPEN_CALL_UI)
            val hasActiveCall = SipManager.getInstance(applicationContext).callState.value.isActive ||
                SimCallBridge.callState.value.isActive
            if (hasActiveCall) {
                CallActivity.launch(this)
            }
            return
        }

        val missedActionType = intent.getStringExtra(MissedCallNotifier.EXTRA_MISSED_ACTION)
        val missedNumber = intent.getStringExtra(MissedCallNotifier.EXTRA_MISSED_NUMBER)?.trim().orEmpty()
        val missedName = intent.getStringExtra(MissedCallNotifier.EXTRA_MISSED_NAME)?.trim()?.takeIf { it.isNotBlank() }
        val missedSipSlot = intent.getIntExtra(MissedCallNotifier.EXTRA_MISSED_SIP_SLOT, 1)
        val missedAuthTag = intent.getStringExtra(MissedCallNotifier.EXTRA_INTERNAL_AUTH_TAG)
        val openMissedCalls = intent.getBooleanExtra(MissedCallNotifier.EXTRA_OPEN_MISSED_CALLS, false)

        if (!missedActionType.isNullOrBlank() || openMissedCalls) {
            intent.removeExtra(MissedCallNotifier.EXTRA_MISSED_ACTION)
            intent.removeExtra(MissedCallNotifier.EXTRA_MISSED_NUMBER)
            intent.removeExtra(MissedCallNotifier.EXTRA_MISSED_NAME)
            intent.removeExtra(MissedCallNotifier.EXTRA_MISSED_SIP_SLOT)
            intent.removeExtra(MissedCallNotifier.EXTRA_INTERNAL_AUTH_TAG)
            intent.removeExtra(MissedCallNotifier.EXTRA_OPEN_MISSED_CALLS)

            if (!missedActionType.isNullOrBlank()) {
                val isAuthorized = MissedCallNotifier.verifyInternalAction(
                    context = applicationContext,
                    action = missedActionType,
                    number = missedNumber,
                    sipSlot = missedSipSlot,
                    providedTag = missedAuthTag
                )
                if (!isAuthorized) {
                    SecureLogger.w(
                        "MainActivity",
                        "Rejected unauthenticated missed-call action intent ($missedActionType)"
                    )
                    return
                }
            }

            _pendingMissedAction.value = when (missedActionType) {
                MissedCallNotifier.ACTION_CALLBACK_SIM -> if (missedNumber.isNotBlank()) {
                    PendingMissedNotificationAction.CallbackSim(missedNumber)
                } else {
                    PendingMissedNotificationAction.OpenMissedTab
                }
                MissedCallNotifier.ACTION_CALLBACK_SIP -> if (missedNumber.isNotBlank()) {
                    PendingMissedNotificationAction.CallbackSip(
                        number = missedNumber,
                        displayName = missedName,
                        accountSlot = missedSipSlot
                    )
                } else {
                    PendingMissedNotificationAction.OpenMissedTab
                }
                MissedCallNotifier.ACTION_MESSAGE_SIM -> if (missedNumber.isNotBlank()) {
                    PendingMissedNotificationAction.MessageSim(missedNumber)
                } else {
                    PendingMissedNotificationAction.OpenMissedTab
                }
                else -> PendingMissedNotificationAction.OpenMissedTab
            }
            return
        }

        val callNowNumber = intent.getStringExtra(ScheduledCallReminderManager.EXTRA_CALL_NOW_NUMBER)?.trim().orEmpty()
        val callNowName = intent.getStringExtra(ScheduledCallReminderManager.EXTRA_CALL_NOW_NAME)?.trim()?.takeIf { it.isNotBlank() }
        val openScheduled = intent.getBooleanExtra(ScheduledCallReminderManager.EXTRA_OPEN_SCHEDULED_CALLS, false)
        val scheduleId = intent.getLongExtra(ScheduledCallReminderManager.EXTRA_SCHEDULE_ID, -1L)
        if (callNowNumber.isNotEmpty() || openScheduled) {
            intent.removeExtra(ScheduledCallReminderManager.EXTRA_CALL_NOW_NUMBER)
            intent.removeExtra(ScheduledCallReminderManager.EXTRA_CALL_NOW_NAME)
            intent.removeExtra(ScheduledCallReminderManager.EXTRA_OPEN_SCHEDULED_CALLS)
            intent.removeExtra(ScheduledCallReminderManager.EXTRA_SCHEDULE_ID)
            _pendingScheduledAction.value = if (callNowNumber.isNotEmpty()) {
                PendingScheduledNotificationAction.CallNow(
                    number = callNowNumber,
                    displayName = callNowName,
                    scheduleId = scheduleId
                )
            } else {
                PendingScheduledNotificationAction.OpenScheduledList
            }
            return
        }

        if (intent.getBooleanExtra(AppUpdateNotifier.EXTRA_OPEN_APP_UPDATE, false)) {
            intent.removeExtra(AppUpdateNotifier.EXTRA_OPEN_APP_UPDATE)
            _pendingOpenAppUpdate.value = true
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

    companion object {
        @Volatile
        private var hasPlayedLaunchSplash: Boolean = false
    }
}

private sealed interface PendingMissedNotificationAction {
    data object OpenMissedTab : PendingMissedNotificationAction
    data class CallbackSim(val number: String) : PendingMissedNotificationAction
    data class CallbackSip(
        val number: String,
        val displayName: String?,
        val accountSlot: Int
    ) : PendingMissedNotificationAction
    data class MessageSim(val number: String) : PendingMissedNotificationAction
}

private sealed interface PendingScheduledNotificationAction {
    data object OpenScheduledList : PendingScheduledNotificationAction
    data class CallNow(
        val number: String,
        val displayName: String?,
        val scheduleId: Long
    ) : PendingScheduledNotificationAction
}

private sealed interface PendingCallAction {
    data class SmartCall(val number: String, val displayName: String?) : PendingCallAction
    data class DialpadSipCall(val accountIndex: Int) : PendingCallAction
    data class DialpadSimCall(val simInfo: TelecomSimInfo?) : PendingCallAction
    data class PickerSipConfirm(val accountIndex: Int) : PendingCallAction
    data class PickerSimConfirm(val simInfo: TelecomSimInfo) : PendingCallAction
    data class DirectSimCall(val number: String, val simInfo: TelecomSimInfo? = null) : PendingCallAction
    data class DirectSipCall(val number: String, val displayName: String?, val accountIndex: Int) : PendingCallAction
}

private sealed interface PendingWriteContactsAction {
    data class CreateNew(
        val name: String,
        val phone: String,
        val phoneType: ContactPhoneType
    ) : PendingWriteContactsAction
    data class ToggleFavorite(val contact: ContactItem) : PendingWriteContactsAction
    data class DeleteContact(val contact: ContactItem) : PendingWriteContactsAction
}

private sealed interface PendingSimBalanceAction {
    data object OpenCarrierPicker : PendingSimBalanceAction
    data object AcceptSimChange : PendingSimBalanceAction
    data class RefreshSim(val storageKey: String) : PendingSimBalanceAction
    data class OneShotUssdFallback(val storageKey: String) : PendingSimBalanceAction
    data class SwitchToOfflineMode(val storageKey: String) : PendingSimBalanceAction
}

@Composable
private fun CLrosSipApp(
    pendingDialIntentNumber: String?,
    onConsumedDialIntent: () -> Unit,
    pendingMissedAction: PendingMissedNotificationAction?,
    onConsumedMissedAction: () -> Unit,
    pendingScheduledAction: PendingScheduledNotificationAction?,
    onConsumedScheduledAction: () -> Unit,
    pendingOpenAppUpdate: Boolean = false,
    onConsumedOpenAppUpdate: () -> Unit = {},
    clipboardFocusEvent: Pair<Long, String?>?,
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
    val billingStates by viewModel.billingStates.collectAsStateWithLifecycle()
    val universalSipBalanceEnabled by viewModel.universalSipBalanceEnabled.collectAsStateWithLifecycle()
    val mizuBalanceStates by viewModel.mizuBalanceStates.collectAsStateWithLifecycle()
    val mizuBalanceDialogAccountId by viewModel.mizuBalanceDialogAccountId.collectAsStateWithLifecycle()
    val simBalanceEnabled by viewModel.simBalanceEnabled.collectAsStateWithLifecycle()
    val simBalanceStates by viewModel.simBalanceStates.collectAsStateWithLifecycle()
    val balanceRefreshCooldowns by viewModel.balanceRefreshCooldowns.collectAsStateWithLifecycle()
    val simBalanceSetupStep by viewModel.simBalanceSetupStep.collectAsStateWithLifecycle()
    val simOperatorDrafts by viewModel.simOperatorDrafts.collectAsStateWithLifecycle()
    val simModeDrafts by viewModel.simModeDrafts.collectAsStateWithLifecycle()
    val simBalanceDetailKey by viewModel.simBalanceDetailKey.collectAsStateWithLifecycle()
    val simOperatorAuthState by viewModel.simOperatorAuthState.collectAsStateWithLifecycle()
    val airtelAccessibilityConsentKey by viewModel.airtelAccessibilityConsentKey.collectAsStateWithLifecycle()
    val isAirtelAccessibilityEnabled by viewModel.isAirtelAccessibilityEnabled.collectAsStateWithLifecycle()
    val pendingSimChangePrompt by viewModel.pendingSimChangePrompt.collectAsStateWithLifecycle()
    val simPickerHighlightedKeys by viewModel.simPickerHighlightedKeys.collectAsStateWithLifecycle()
    val simPickerDetectedHeadline by viewModel.simPickerDetectedHeadline.collectAsStateWithLifecycle()
    val backupUiState by viewModel.backupUiState.collectAsStateWithLifecycle()
    val audioCodecs by viewModel.audioCodecs.collectAsStateWithLifecycle()
    val effectiveNetworkProfile by viewModel.effectiveNetworkProfile.collectAsStateWithLifecycle()
    val weeklyUsageSummary by viewModel.weeklyUsageSummary.collectAsStateWithLifecycle()
    val activeSims by viewModel.activeSims.collectAsStateWithLifecycle()
    val callLogs by viewModel.callLogs.collectAsStateWithLifecycle()
    val filteredCallLogs by viewModel.filteredCallLogs.collectAsStateWithLifecycle()
    val hasLoadedCallLogs by viewModel.hasLoadedCallLogs.collectAsStateWithLifecycle()
    val hasMoreCallLogs by viewModel.hasMoreDeviceCallLogs.collectAsStateWithLifecycle()
    val isLoadingOlderCallLogs by viewModel.isLoadingOlderCallLogs.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val t9Matches by viewModel.t9Matches.collectAsStateWithLifecycle()
    val t9SearchSnapshot by viewModel.t9SearchSnapshot.collectAsStateWithLifecycle()
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val callNotes by viewModel.callNotes.collectAsStateWithLifecycle()
    val scheduledCalls by viewModel.scheduledCalls.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val callState by viewModel.callState.collectAsStateWithLifecycle()
    val callerIdSessionState by viewModel.callerIdSessionState.collectAsStateWithLifecycle()
    val callerIdEntries by viewModel.callerIdEntries.collectAsStateWithLifecycle()
    val callerIdCacheIndex by viewModel.callerIdCacheIndex.collectAsStateWithLifecycle()
    val callerIdOtpStage by viewModel.callerIdOtpStage.collectAsStateWithLifecycle()
    val callerIdLookupState by viewModel.callerIdLookupState.collectAsStateWithLifecycle()
    val isCallDetailCallerIdLoading by viewModel.isCallDetailCallerIdLoading.collectAsStateWithLifecycle()
    val appUpdateState by AppUpdateManager.uiState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var pendingCallAction by remember { mutableStateOf<PendingCallAction?>(null) }
    var pendingSimBalanceAction by remember { mutableStateOf<PendingSimBalanceAction?>(null) }
    var pendingBackupPasswordForPermission by remember { mutableStateOf<String?>(null) }
    var openDialpadAfterRolePrompt by remember { mutableStateOf(true) }
    var isRequestingDefaultRole by remember { mutableStateOf(false) }
    var isRequestingRuntimePermissions by remember { mutableStateOf(false) }
    var overlayPollJob by remember { mutableStateOf<Job?>(null) }

    val backupFolderTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, takeFlags)
            }
            viewModel.setBackupCustomFolder(uri)
        }
    }

    val backupFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.inspectExternalBackupUri(uri)
        }
    }

    val legacyBackupStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pendingPassword = pendingBackupPasswordForPermission
        pendingBackupPasswordForPermission = null
        if (granted && pendingPassword != null) {
            viewModel.retryPendingBackupAfterStoragePermission(pendingPassword)
        } else if (!granted) {
            viewModel.notifyMessage(context.getString(R.string.backup_storage_perm_required_toast))
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.requestLegacyBackupStoragePermission.collect { pendingPassword ->
            pendingBackupPasswordForPermission = pendingPassword
            legacyBackupStorageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    // Bounded multi-step re-check covering Android 10-15 / OPPO ColorOS AppOps propagation delay
    fun scheduleOverlayPermissionSync(finalizePendingAfterWindow: Boolean) {
        overlayPollJob?.cancel()
        overlayPollJob = coroutineScope.launch {
            OverlayPermissionChecker.invalidateCache()
            viewModel.syncOverlayPermission(clearPendingIfDenied = false, forceLiveProbe = true)
            if (OverlayPermissionChecker.hasVerifiedOverlayPermission(context)) return@launch

            delay(250L)
            viewModel.syncOverlayPermission(clearPendingIfDenied = false, forceLiveProbe = true)
            if (OverlayPermissionChecker.hasVerifiedOverlayPermission(context)) return@launch

            delay(400L)
            viewModel.syncOverlayPermission(clearPendingIfDenied = false, forceLiveProbe = true)
            if (OverlayPermissionChecker.hasVerifiedOverlayPermission(context)) return@launch

            delay(700L)
            viewModel.syncOverlayPermission(
                clearPendingIfDenied = finalizePendingAfterWindow,
                forceLiveProbe = true
            )
        }
    }

    // Dedicated ActivityResult launcher for Draw Over Other Apps system Settings
    val overlaySettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        scheduleOverlayPermissionSync(finalizePendingAfterWindow = true)
    }

    // Dedicated ActivityResult launcher for Android 10+ Default Caller ID & Spam App role
    val callScreeningRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshCallScreeningRoleState()
    }

    fun requestCallScreeningRole() {
        val intent = DeviceCapabilities.createCallScreeningRoleIntent(context)
        if (intent == null) {
            viewModel.notifyMessage(context.getString(R.string.caller_id_role_unsupported_toast))
            return
        }
        runCatching {
            callScreeningRoleLauncher.launch(intent)
        }.onFailure {
            viewModel.notifyMessage(context.getString(R.string.caller_id_role_open_failed_toast))
        }
    }

    // Legacy storage permission launcher used strictly on Android 8-9 (API 26-28) for Download/Clros
    val legacyUpdateStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        AppUpdateManager.startDownload(context)
    }

    fun startUpdateDownloadWithPermission() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            legacyUpdateStorageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            AppUpdateManager.startDownload(context)
        }
    }

    fun handleOpenUpdateOnGitHub() {
        if (!AppUpdateManager.openReleaseOnGitHub(context)) {
            viewModel.notifyMessage(context.getString(R.string.app_update_open_github_failed_toast))
        }
    }

    fun handleOpenDownloadedFiles() {
        if (!AppUpdateManager.openDownloadedFolderInFiles(context)) {
            viewModel.notifyMessage(context.getString(R.string.app_update_open_files_fallback_toast))
        }
    }

    var pendingWriteContactsAction by remember {
        mutableStateOf<PendingWriteContactsAction?>(null)
    }
    var pendingDeleteCallLogRequest by remember {
        mutableStateOf<Pair<Set<Long>, Boolean>?>(null)
    }

    fun openSystemContactsInsert(
        name: String,
        phone: String,
        phoneType: ContactPhoneType
    ) {
        val intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
            type = ContactsContract.RawContacts.CONTENT_TYPE
            if (name.isNotBlank()) {
                putExtra(ContactsContract.Intents.Insert.NAME, name)
            }
            if (phone.isNotBlank()) {
                putExtra(ContactsContract.Intents.Insert.PHONE, phone)
                putExtra(ContactsContract.Intents.Insert.PHONE_TYPE, phoneType.androidType)
            }
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            viewModel.notifyMessage("No system Contacts app found")
        }
    }

    fun openAddToExistingContact(phone: String) {
        val intent = Intent(Intent.ACTION_INSERT_OR_EDIT).apply {
            type = ContactsContract.Contacts.CONTENT_ITEM_TYPE
            if (phone.isNotBlank()) {
                putExtra(ContactsContract.Intents.Insert.PHONE, phone)
            }
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            viewModel.notifyMessage("No system Contacts app found")
        }
    }

    fun shareContactAsText(contact: ContactItem) {
        val phoneLines = contact.phoneNumbers
            .ifEmpty { listOf(com.clros.data.ContactPhoneEntry(contact.phoneNumber, "Mobile")) }
            .joinToString(separator = "\n") { entry ->
                val cleanLabel = entry.label.trim().takeIf { it.isNotEmpty() }
                if (cleanLabel != null) "$cleanLabel: ${entry.number}" else entry.number
            }
        val shareText = buildString {
            append(contact.name.trim())
            if (phoneLines.isNotBlank()) {
                append("\n")
                append(phoneLines)
            }
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, contact.name)
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, "Share contact"))
        }.onFailure {
            viewModel.notifyMessage("No app available to share contact")
        }
    }

    fun openSystemBlocklist() {
        val intent = TelecomHelper.createSystemBlocklistIntent(context)
        if (intent == null) {
            viewModel.notifyMessage("Set CLros Phone as default phone app to open system blocklist")
            return
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            viewModel.notifyMessage("System blocklist settings unavailable on this device")
        }
    }

    fun openSystemCallSettings() {
        for (intent in TelecomHelper.createSystemCallSettingsIntents()) {
            val launched = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return
        }
        viewModel.notifyMessage("System call settings unavailable on this device")
    }

    fun openSystemContactEditor(contact: ContactItem) {
        val contactId = contact.deviceContactId ?: contact.id.removePrefix("device_").toLongOrNull()
        val lookupKey = contact.lookupKey
        val contactUri = when {
            contactId != null && !lookupKey.isNullOrBlank() ->
                ContactsContract.Contacts.getLookupUri(contactId, lookupKey)
            contactId != null ->
                ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
            else -> null
        }
        if (contactUri == null) {
            viewModel.notifyMessage("Unable to open system contact editor")
            return
        }
        val editIntent = Intent(Intent.ACTION_EDIT).apply {
            setDataAndType(contactUri, ContactsContract.Contacts.CONTENT_ITEM_TYPE)
            putExtra("finishActivityOnSaveCompleted", true)
        }
        runCatching {
            context.startActivity(editIntent)
        }.onFailure {
            viewModel.notifyMessage("No system Contacts app found")
        }
    }

    val writeContactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingWriteContactsAction
        pendingWriteContactsAction = null
        when (action) {
            is PendingWriteContactsAction.CreateNew -> {
                if (granted) {
                    viewModel.saveNewSystemContact(
                        name = action.name,
                        phone = action.phone,
                        phoneType = action.phoneType,
                        onFallbackToSystemApp = {
                            openSystemContactsInsert(action.name, action.phone, action.phoneType)
                        }
                    )
                } else {
                    viewModel.closeAddContactDialog()
                    openSystemContactsInsert(action.name, action.phone, action.phoneType)
                }
            }
            is PendingWriteContactsAction.ToggleFavorite -> {
                if (granted) {
                    viewModel.toggleContactFavorite(action.contact)
                } else {
                    viewModel.notifyMessage("Contacts permission required to star device contacts")
                }
            }
            is PendingWriteContactsAction.DeleteContact -> {
                if (granted) {
                    viewModel.startUndoableDeleteContact(action.contact)
                } else {
                    viewModel.notifyMessage("Contacts permission required to delete device contacts")
                }
            }
            null -> Unit
        }
    }

    val writeCallLogPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val request = pendingDeleteCallLogRequest
        pendingDeleteCallLogRequest = null
        if (request == null) return@rememberLauncherForActivityResult
        if (granted) {
            viewModel.deleteCallLogGroup(request.first, exitEditMode = request.second)
        } else {
            val localOnly = request.first.filter { it >= 0L }.toSet()
            if (localOnly.isNotEmpty()) {
                viewModel.deleteCallLogGroup(localOnly, exitEditMode = request.second)
            } else {
                viewModel.notifyMessage("Call log permission is required to delete SIM call logs")
            }
        }
    }

    fun deleteCallLogsWithPermission(ids: Set<Long>, exitEditMode: Boolean = false) {
        if (ids.isEmpty()) return
        val needsSystemWrite = ids.any { it < 0L } ||
            (uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP &&
                TelecomHelper.hasReadCallLogPermission(context) &&
                ids.any { it > 0L })
        val hasWriteCallLog = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
        if (needsSystemWrite && !hasWriteCallLog) {
            pendingDeleteCallLogRequest = ids to exitEditMode
            writeCallLogPermissionLauncher.launch(Manifest.permission.WRITE_CALL_LOG)
        } else {
            viewModel.deleteCallLogGroup(ids, exitEditMode = exitEditMode)
        }
    }

    fun toggleContactFavoriteWithPermission(contact: ContactItem) {
        if (!contact.isDeviceContact) {
            viewModel.toggleContactFavorite(contact)
            return
        }
        val hasWriteContacts = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (hasWriteContacts) {
            viewModel.toggleContactFavorite(contact)
        } else {
            pendingWriteContactsAction = PendingWriteContactsAction.ToggleFavorite(contact)
            writeContactsPermissionLauncher.launch(Manifest.permission.WRITE_CONTACTS)
        }
    }

    fun deleteContactWithUndoPermission(contact: ContactItem) {
        if (!contact.isDeviceContact) {
            viewModel.startUndoableDeleteContact(contact)
            return
        }
        val hasWriteContacts = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (hasWriteContacts) {
            viewModel.startUndoableDeleteContact(contact)
        } else {
            pendingWriteContactsAction = PendingWriteContactsAction.DeleteContact(contact)
            writeContactsPermissionLauncher.launch(Manifest.permission.WRITE_CONTACTS)
        }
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

    // Detect copied phone numbers from device clipboard on app launch / window focus
    LaunchedEffect(clipboardFocusEvent) {
        val text = clipboardFocusEvent?.second ?: return@LaunchedEffect
        viewModel.checkClipboardForPhoneNumber(text)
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
                    OverlayPermissionChecker.invalidateCache()
                    viewModel.syncOverlayPermission(
                        clearPendingIfDenied = false,
                        forceLiveProbe = true
                    )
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
                viewModel.refreshOnAppResumed()
                viewModel.refreshCallScreeningRoleState()
                viewModel.refreshSimRecordingCapability()
                viewModel.refreshNoiseCancellationPreference()
                viewModel.clearMissedCallBadgesIfViewingRecents()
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
        isRequestingRuntimePermissions = false
        val action = pendingCallAction
        pendingCallAction = null

        viewModel.refreshTelecomEnvironment()
        viewModel.refreshSimRecordingCapability()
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

    fun requestTelecomAndVoipPermissions(
        includeTelecom: Boolean,
        includeContacts: Boolean = false
    ) {
        val required = buildList {
            if (includeTelecom) {
                add(Manifest.permission.CALL_PHONE)
                add(Manifest.permission.READ_PHONE_STATE)
                add(Manifest.permission.READ_CALL_LOG)
                add(Manifest.permission.WRITE_CALL_LOG)
                add(Manifest.permission.READ_CONTACTS)
            } else if (includeContacts) {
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
            isRequestingRuntimePermissions = true
            runtimePermissionLauncher.launch(missing.toTypedArray())
        } else {
            isRequestingRuntimePermissions = false
        }
    }

    // Tracks whether post-login runtime permissions have been dispatched for the current session
    var postLoginPermissionsDispatched by remember { mutableStateOf(false) }

    // Deterministic first-time Draw Over Other Apps check:
    // - Default Dialer + SIP: after default dialer role + runtime permissions finish
    // - Only SIP: only AFTER saving the SIP account AND after all runtime permissions finish
    LaunchedEffect(
        uiState.pendingSetupOverlayCheck,
        uiState.callingMode,
        uiState.isLoggedIn,
        postLoginPermissionsDispatched,
        isRequestingDefaultRole,
        isRequestingRuntimePermissions
    ) {
        if (uiState.pendingSetupOverlayCheck &&
            uiState.callingMode != AppCallingMode.UNSET &&
            uiState.isLoggedIn &&
            postLoginPermissionsDispatched &&
            !isRequestingDefaultRole &&
            !isRequestingRuntimePermissions
        ) {
            delay(260L)
            viewModel.showQueuedFirstOpenOverlayPromptIfReady()
        }
    }

    val simUssdPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        val action = pendingSimBalanceAction
        pendingSimBalanceAction = null
        viewModel.refreshTelecomEnvironment()
        val hasPerms = viewModel.hasUssdPermissionsForSimBalance()
        if (hasPerms) {
            when (action) {
                PendingSimBalanceAction.OpenCarrierPicker -> viewModel.openSimBalanceCarrierPicker()
                PendingSimBalanceAction.AcceptSimChange -> viewModel.acceptSimChangePrompt()
                is PendingSimBalanceAction.RefreshSim -> viewModel.refreshSimBalance(action.storageKey, isManual = true)
                is PendingSimBalanceAction.OneShotUssdFallback -> viewModel.triggerOneShotUssdFallback(action.storageKey)
                is PendingSimBalanceAction.SwitchToOfflineMode -> viewModel.updateSingleSimMode(action.storageKey, SimBalanceMode.OFFLINE_USSD)
                null -> Unit
            }
        } else if (action == PendingSimBalanceAction.AcceptSimChange) {
            viewModel.acceptSimChangePrompt()
            viewModel.notifyMessage("Phone permissions are needed for offline USSD balance checks")
        } else {
            viewModel.notifyMessage("Phone permissions are required to check SIM balance")
        }
    }

    fun runWithSimBalanceUssdPermissions(action: PendingSimBalanceAction) {
        if (action is PendingSimBalanceAction.RefreshSim && !viewModel.requiresUssdPermissionForSim(action.storageKey)) {
            viewModel.refreshSimBalance(action.storageKey, isManual = true)
            return
        }
        if (viewModel.hasUssdPermissionsForSimBalance()) {
            when (action) {
                PendingSimBalanceAction.OpenCarrierPicker -> viewModel.openSimBalanceCarrierPicker()
                PendingSimBalanceAction.AcceptSimChange -> viewModel.acceptSimChangePrompt()
                is PendingSimBalanceAction.RefreshSim -> viewModel.refreshSimBalance(action.storageKey, isManual = true)
                is PendingSimBalanceAction.OneShotUssdFallback -> viewModel.triggerOneShotUssdFallback(action.storageKey)
                is PendingSimBalanceAction.SwitchToOfflineMode -> viewModel.updateSingleSimMode(action.storageKey, SimBalanceMode.OFFLINE_USSD)
            }
        } else {
            pendingSimBalanceAction = action
            simUssdPermissionLauncher.launch(
                arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE)
            )
        }
    }

    // Prompt user once in Default Dialer + SIP mode whether they want to show Bangladeshi SIM balance
    LaunchedEffect(
        uiState.callingMode,
        uiState.isLoggedIn,
        postLoginPermissionsDispatched,
        isRequestingDefaultRole,
        isRequestingRuntimePermissions,
        uiState.pendingSetupOverlayCheck,
        uiState.showOverlayPermissionDialog
    ) {
        if (uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP &&
            uiState.isLoggedIn &&
            postLoginPermissionsDispatched &&
            !isRequestingDefaultRole &&
            !isRequestingRuntimePermissions &&
            !uiState.pendingSetupOverlayCheck &&
            !uiState.showOverlayPermissionDialog
        ) {
            delay(300L)
            viewModel.maybePromptSimBalanceOptInOnDefaultModeReady()
        }
    }

    // System Default Dialer role request launcher (RoleManager.ROLE_DIALER)
    val defaultDialerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        isRequestingDefaultRole = false
        isRequestingRuntimePermissions = true
        viewModel.activateDefaultDialerMode(openDialpadWithHint = openDialpadAfterRolePrompt)
        viewModel.refreshSimRecordingCapability()
        coroutineScope.launch {
            delay(250L)
            requestTelecomAndVoipPermissions(includeTelecom = true)
        }
    }

    fun launchDefaultDialerSetup(openDialpadWithHint: Boolean) {
        openDialpadAfterRolePrompt = openDialpadWithHint
        TelecomHelper.setInCallServiceEnabled(context, true)
        if (TelecomHelper.isDefaultDialer(context)) {
            isRequestingRuntimePermissions = true
            viewModel.activateDefaultDialerMode(openDialpadWithHint = openDialpadWithHint)
            coroutineScope.launch {
                delay(200L)
                requestTelecomAndVoipPermissions(includeTelecom = true)
            }
            return
        }
        val roleIntent = TelecomHelper.createDefaultDialerIntent(context)
        if (roleIntent != null) {
            isRequestingDefaultRole = true
            runCatching {
                defaultDialerLauncher.launch(roleIntent)
            }.onFailure {
                isRequestingDefaultRole = false
                isRequestingRuntimePermissions = true
                viewModel.activateDefaultDialerMode(openDialpadWithHint = openDialpadWithHint)
                coroutineScope.launch {
                    delay(200L)
                    requestTelecomAndVoipPermissions(includeTelecom = true)
                }
            }
        } else {
            isRequestingRuntimePermissions = true
            viewModel.activateDefaultDialerMode(openDialpadWithHint = openDialpadWithHint)
            coroutineScope.launch {
                delay(200L)
                requestTelecomAndVoipPermissions(includeTelecom = true)
            }
        }
    }

    fun runWithSipMicPermission(action: PendingCallAction) {
        if (viewModel.hasActiveCall()) {
            viewModel.notifyMessage(context.getString(R.string.error_call_not_sent_active_call))
            return
        }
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
        if (viewModel.hasActiveCall()) {
            viewModel.notifyMessage(context.getString(R.string.error_call_not_sent_active_call))
            return
        }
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
            viewModel.notifyMessage("Using local CLros Phone contacts")
        }
    }

    // Handle taps and quick actions from CLros Sip missed call notifications
    LaunchedEffect(pendingMissedAction) {
        val action = pendingMissedAction ?: return@LaunchedEffect
        onConsumedMissedAction()
        when (action) {
            PendingMissedNotificationAction.OpenMissedTab -> {
                viewModel.openMissedCallsTab()
            }
            is PendingMissedNotificationAction.CallbackSim -> {
                MissedCallNotifier.clearSimMissedNotification(context)
                viewModel.openMissedCallsTab()
                runWithSimCallPermission(PendingCallAction.DirectSimCall(action.number, null))
            }
            is PendingMissedNotificationAction.CallbackSip -> {
                MissedCallNotifier.clearSipMissedNotification(context)
                viewModel.openMissedCallsTab()
                val slotIndex = (action.accountSlot - 1).coerceAtLeast(0)
                runWithSipMicPermission(
                    PendingCallAction.DirectSipCall(
                        number = action.number,
                        displayName = action.displayName,
                        accountIndex = slotIndex
                    )
                )
            }
            is PendingMissedNotificationAction.MessageSim -> {
                MissedCallNotifier.clearSimMissedNotification(context)
                val smsIntent = Intent(
                    Intent.ACTION_SENDTO,
                    Uri.parse("smsto:${Uri.encode(action.number)}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching {
                    context.startActivity(smsIntent)
                }.onFailure {
                    viewModel.notifyMessage("No messaging app found")
                }
            }
        }
    }

    // Handle taps and "Call now" actions from Scheduled Call reminder notifications
    LaunchedEffect(pendingScheduledAction) {
        val action = pendingScheduledAction ?: return@LaunchedEffect
        onConsumedScheduledAction()
        when (action) {
            PendingScheduledNotificationAction.OpenScheduledList -> {
                viewModel.openScheduledCallsScreen(openSettingsShell = false)
            }
            is PendingScheduledNotificationAction.CallNow -> {
                if (action.scheduleId > 0L) {
                    viewModel.markScheduledCallCompleted(action.scheduleId)
                }
                if (uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
                    viewModel.initiateSmartCall(action.number, action.displayName)
                } else {
                    runWithSipMicPermission(PendingCallAction.SmartCall(action.number, action.displayName))
                }
            }
        }
    }

    // Check GitHub Releases once on app launch (cooldown-protected inside AppUpdateManager)
    LaunchedEffect(Unit) {
        AppUpdateManager.triggerLaunchCheck(context)
    }

    // Handle taps on the "Update Available" notification -> open Settings -> App Info
    LaunchedEffect(pendingOpenAppUpdate) {
        if (pendingOpenAppUpdate) {
            onConsumedOpenAppUpdate()
            AppUpdateManager.dismissLaunchPopup(context)
            viewModel.openAppInfoScreen()
        }
    }

    // Request mic, notification, and contacts permissions ONLY after saving the SIP account in ONLY_SIP mode;
    // floating overlay check waits until postLoginPermissionsDispatched && !isRequestingRuntimePermissions.
    LaunchedEffect(uiState.isLoggedIn, uiState.callingMode) {
        if (!uiState.isLoggedIn) {
            postLoginPermissionsDispatched = false
        } else if (uiState.callingMode == AppCallingMode.ONLY_SIP) {
            requestTelecomAndVoipPermissions(includeTelecom = false, includeContacts = false)
            postLoginPermissionsDispatched = true
        } else {
            postLoginPermissionsDispatched = true
        }
    }

    LaunchedEffect(Unit) {
        collectDeduplicatedBottomMessages(
            messages = viewModel.messages,
            snackbarHostState = snackbarHostState
        )
    }

    // Handle system Back gestures cleanly for Dialpad and minimized T9 search
    var showDiagnosticLogsScreen by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.showSettingsScreen) {
        if (!uiState.showSettingsScreen) {
            showDiagnosticLogsScreen = false
        }
    }

    val isOnMainDialerRoot = !uiState.showSettingsScreen &&
        !showDiagnosticLogsScreen &&
        !uiState.showThemeCustomizationHub &&
        !uiState.showThemeSettingsScreen &&
        !uiState.showDialerCustomizeScreen &&
        !uiState.showNavigationSettingsScreen &&
        !uiState.showRecentCallsInfoScreen &&
        !uiState.showSoundNotificationScreen &&
        !uiState.showFloatingOverlayScreen &&
        !uiState.showFloatingOverlayStyleScreen &&
        !uiState.showCallingAccountsScreen &&
        !uiState.showAudioCodecsScreen &&
        !uiState.showMissedCallsSettingsScreen &&
        !uiState.showUsageStatisticsScreen &&
        !uiState.showCallLogImporterScreen &&
        !uiState.showCallRecordingScreen &&
        !uiState.showBalanceOverviewScreen &&
        !uiState.showBalanceSettingsScreen &&
        !uiState.showCallerIdSpamScreen &&
        !uiState.showScheduledCallsScreen &&
        !uiState.showAppInfoScreen &&
        !uiState.showBackupRestoreScreen &&
        uiState.callDetailNumber == null &&
        uiState.contactDetailId == null

    BackHandler(enabled = uiState.isDialpadOpen && isOnMainDialerRoot) {
        viewModel.closeDialpad()
    }

    BackHandler(
        enabled = !uiState.isDialpadOpen &&
            uiState.activeTab == DialerTab.PHONE &&
            uiState.dialedNumber.isNotEmpty() &&
            isOnMainDialerRoot
    ) {
        viewModel.clearDialedNumber()
    }

    val callDetailLogs = remember(callLogs, uiState.callDetailNumber) {
        val target = uiState.callDetailNumber
        if (target == null) emptyList() else callLogs.filter { DialerRepository.numbersMatch(it.number, target) }
    }
    val callDetailRecordings = remember(recordings, uiState.callDetailNumber) {
        val target = uiState.callDetailNumber ?: return@remember emptyList()
        recordings.filter { DialerRepository.numbersMatch(it.callerNumber, target) }
    }
    val callDetailNotes = remember(callNotes, uiState.callDetailNumber) {
        val target = uiState.callDetailNumber ?: return@remember emptyList()
        callNotes.filter { DialerRepository.numbersMatch(it.number, target) }
    }
    val callDetailScheduledCalls = remember(scheduledCalls, uiState.callDetailNumber) {
        val target = uiState.callDetailNumber ?: return@remember emptyList()
        scheduledCalls.filter { DialerRepository.numbersMatch(it.number, target) }
    }
    val callDetailName = remember(callDetailLogs, contacts, uiState.callDetailNumber) {
        val target = uiState.callDetailNumber ?: return@remember null
        callDetailLogs.firstOrNull { !it.displayName.isNullOrBlank() }?.displayName
            ?: contacts.firstOrNull { c ->
                c.phoneNumbers.any { DialerRepository.numbersMatch(it.number, target) }
            }?.name
    }
    val callDetailCallerIdEntry = remember(callerIdCacheIndex, uiState.callDetailNumber, callerIdSessionState.countryIso) {
        val target = uiState.callDetailNumber ?: return@remember null
        CallerIdUtils.lookupCandidateKeys(target, callerIdSessionState.countryIso)
            .firstNotNullOfOrNull { callerIdCacheIndex[it] }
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
    val selectedContactNotes = remember(callNotes, selectedContact) {
        val c = selectedContact ?: return@remember emptyList()
        callNotes.filter { note ->
            c.phoneNumbers.any { entry -> DialerRepository.numbersMatch(entry.number, note.number) }
        }
    }
    val selectedContactScheduledCalls = remember(scheduledCalls, selectedContact) {
        val c = selectedContact ?: return@remember emptyList()
        scheduledCalls.filter { sched ->
            c.phoneNumbers.any { entry -> DialerRepository.numbersMatch(entry.number, sched.number) }
        }
    }
    val upcomingScheduledCallsCount = remember(scheduledCalls) {
        val now = System.currentTimeMillis()
        scheduledCalls.count { !it.isCompleted && it.scheduledAtMillis >= now - 60_000L }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = LocalAppColors.current.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AnimatedVisibility(
                visible = callState.isActive,
                enter = expandVertically(AppMotion.stateSpec()) + fadeIn(AppMotion.stateSpec()),
                exit = shrinkVertically(AppMotion.stateSpec()) + fadeOut(AppMotion.stateSpec())
            ) {
                InAppActiveCallBar(
                    callState = callState,
                    onReturnToCall = { CallActivity.launch(context) },
                    onAnswer = viewModel::answerActiveCall,
                    onHangup = viewModel::hangupActiveCall
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .then(
                    if (callState.isActive) {
                        Modifier.consumeWindowInsets(WindowInsets.statusBars)
                    } else {
                        Modifier
                    }
                )
        ) {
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
                    onAccountNameChange = viewModel::onLoginAccountNameChange,
                    onUsernameChange = viewModel::onLoginUsernameChange,
                    onAuthUsernameChange = viewModel::onLoginAuthUsernameChange,
                    onPasswordChange = viewModel::onLoginPasswordChange,
                    onServerChange = viewModel::onLoginServerChange,
                    onPortChange = viewModel::onLoginPortChange,
                    onTransportChange = viewModel::onLoginTransportChange,
                    onOutboundProxyChange = viewModel::onLoginOutboundProxyChange,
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
                    billingStates = billingStates,
                    universalSipBalanceEnabled = universalSipBalanceEnabled,
                    mizuBalanceStates = mizuBalanceStates,
                    onOpenMizuBalanceDialog = viewModel::openMizuBalanceDialog,
                    simBalanceEnabled = simBalanceEnabled,
                    simBalanceStates = simBalanceStates,
                    onRefreshSimBalance = { storageKey ->
                        runWithSimBalanceUssdPermissions(PendingSimBalanceAction.RefreshSim(storageKey))
                    },
                    onOpenSimBalanceDetail = viewModel::openSimBalanceDetail,
                    pendingSimChangePrompt = pendingSimChangePrompt,
                    onAcceptSimChangePrompt = {
                        runWithSimBalanceUssdPermissions(PendingSimBalanceAction.AcceptSimChange)
                    },
                    onDeclineSimChangePrompt = viewModel::declineSimChangePrompt,
                    activeSims = activeSims,
                    callLogs = callLogs,
                    filteredCallLogs = filteredCallLogs,
                    hasLoadedCallLogs = hasLoadedCallLogs,
                    hasMoreCallLogs = hasMoreCallLogs,
                    isLoadingOlderCallLogs = isLoadingOlderCallLogs,
                    onLoadOlderCallLogs = viewModel::loadOlderDeviceCallLogs,
                    contacts = contacts,
                    t9Matches = t9Matches,
                    t9SearchSnapshot = t9SearchSnapshot,
                    onSelectTab = viewModel::selectTab,
                    onSelectCallHistoryFilter = viewModel::selectCallHistoryFilter,
                    onToggleEditMode = viewModel::toggleEditMode,
                    onToggleLogGroupSelection = viewModel::toggleLogGroupSelection,
                    onToggleSelectAllLogs = viewModel::toggleSelectAllLogs,
                    onDeleteSelectedLogs = {
                        deleteCallLogsWithPermission(uiState.selectedLogIds, exitEditMode = true)
                    },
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
                    onUpdateDialedNumber = viewModel::updateDialedNumber,
                    onDialClear = viewModel::clearDialedNumber,
                    onFillDialpadNumber = viewModel::setDialedNumber,
                    onPasteClipboardNumber = viewModel::pasteClipboardSuggestion,
                    onDismissClipboardNumber = viewModel::dismissClipboardSuggestion,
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
                    onOpenUnifiedAccountPicker = viewModel::openUnifiedDialpadAccountPicker,
                    onAddSipAccountFromDialpad = {
                        viewModel.dismissSipSwipeHint()
                        viewModel.openCallingAccountsScreen(fromSettings = true)
                    },
                    onDismissSipSwipeHint = viewModel::dismissSipSwipeHint,
                    onToggleAccountPaused = viewModel::toggleSipAccountPaused,
                    onOpenCallingAccounts = { viewModel.openCallingAccountsScreen(fromSettings = false) },
                    onOpenBalance = { viewModel.openBalanceOverviewScreen(openSettingsShell = false) },
                    onOpenBalanceSettings = viewModel::openBalanceSettingsScreen,
                    balanceRefreshCooldowns = balanceRefreshCooldowns,
                    onCooldownsExpired = viewModel::pruneExpiredBalanceRefreshCooldowns,
                    onOpenSettings = viewModel::openSettingsScreen,
                    hasAppUpdate = appUpdateState.isUpdateAvailable,
                    upcomingScheduledCallsCount = upcomingScheduledCallsCount,
                    onOpenScheduledCalls = { viewModel.openScheduledCallsScreen(openSettingsShell = false) },
                    onRequestSetDefaultDialer = { launchDefaultDialerSetup(openDialpadWithHint = false) },
                    onEditBeforeCalling = viewModel::editNumberBeforeCalling,
                    onAddToExistingContact = ::openAddToExistingContact,
                    onToggleContactFavorite = ::toggleContactFavoriteWithPermission,
                    onAddToBlocklist = { number, label ->
                        viewModel.addNumbersToBlocklist(listOf(number), label)
                    },
                    onToggleSpam = viewModel::toggleNumberSpam,
                    onDeleteCallLogGroup = { ids ->
                        deleteCallLogsWithPermission(ids, exitEditMode = false)
                    },
                    onRetryAccountBalance = viewModel::retryAccountBalance,
                    onRespondToBalanceOptIn = viewModel::respondToBalanceOptIn,
                    onOpenBalanceOptInPrompt = viewModel::openBalanceOptInPrompt,
                    onDismissBalanceOptInPrompt = viewModel::dismissBalanceOptInPrompt,
                    onOpenBalanceUnavailableDialog = viewModel::openBalanceUnavailableDialog,
                    onDismissBalanceUnavailableDialog = viewModel::dismissBalanceUnavailableDialog,
                    onOpenBillingPasswordPrompt = viewModel::openBillingPasswordPrompt,
                    onDismissBillingPasswordPrompt = viewModel::dismissBillingPasswordPrompt,
                    onSubmitBillingPassword = viewModel::submitBillingPasswordAndRetry,
                    onDismissBalanceErrorBanner = viewModel::dismissBalanceErrorBanner,
                    onDismissUnsupportedBalanceNotice = viewModel::dismissUnsupportedBalanceNotice,
                    onImportPendingCdrLogs = viewModel::importPendingSipCdrLogs,
                    onDismissCdrImportBanner = viewModel::dismissCdrImportBanner,
                    callerIdCacheIndex = callerIdCacheIndex,
                    callerIdCountryIso = callerIdSessionState.countryIso,
                    onPrefetchUnknownRecents = viewModel::prefetchUnknownRecents,
                    onNotify = viewModel::notifyMessage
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
                            notesForNumber = callDetailNotes,
                            scheduledCallsForNumber = callDetailScheduledCalls,
                            playbackState = playbackState,
                            spamNumbers = uiState.spamNumbers,
                            allCallLogs = callLogs,
                            onBack = viewModel::closeCallDetails,
                            onCall = { number, name ->
                                if (uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
                                    viewModel.initiateSmartCall(number, name)
                                } else {
                                    runWithSipMicPermission(PendingCallAction.SmartCall(number, name))
                                }
                            },
                            onSaveContact = viewModel::openAddContactDialog,
                            onToggleSpam = viewModel::toggleNumberSpam,
                            onUpdateNote = viewModel::saveOrUpdateCallNote,
                            onDeleteNote = viewModel::startUndoableDeleteCallNote,
                            onSaveScheduledCall = viewModel::saveScheduledCall,
                            onDeleteScheduledCall = viewModel::deleteScheduledCall,
                            onTogglePlayRecording = viewModel::togglePlayRecording,
                            onSeekRecording = viewModel::seekRecording,
                            onDismissReceiverTip = viewModel::dismissReceiverModeTip,
                            callerIdEntry = callDetailCallerIdEntry,
                            isCallerIdLookupLoading = isCallDetailCallerIdLoading,
                            onLookupCallerId = viewModel::lookupCallerIdForCallDetail,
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
                            notesForContact = selectedContactNotes,
                            scheduledCallsForContact = selectedContactScheduledCalls,
                            playbackState = playbackState,
                            onBack = viewModel::closeContactDetails,
                            onCall = { number, name ->
                                if (uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
                                    viewModel.initiateSmartCall(number, name)
                                } else {
                                    runWithSipMicPermission(PendingCallAction.SmartCall(number, name))
                                }
                            },
                            onToggleFavorite = ::toggleContactFavoriteWithPermission,
                            onEditLocal = viewModel::openEditContactDialog,
                            onEditDeviceContact = ::openSystemContactEditor,
                            onShareContact = ::shareContactAsText,
                            onAddToBlocklist = { target ->
                                val nums = target.phoneNumbers.map { it.number }.ifEmpty { listOf(target.phoneNumber) }
                                viewModel.addNumbersToBlocklist(nums, target.name)
                            },
                            onDeleteContact = ::deleteContactWithUndoPermission,
                            onUpdateNote = viewModel::saveOrUpdateCallNote,
                            onDeleteNote = viewModel::startUndoableDeleteCallNote,
                            onSaveScheduledCall = viewModel::saveScheduledCall,
                            onDeleteScheduledCall = viewModel::deleteScheduledCall,
                            onTogglePlayRecording = viewModel::togglePlayRecording,
                            onSeekRecording = viewModel::seekRecording,
                            onDismissReceiverTip = viewModel::dismissReceiverModeTip,
                            onNotify = viewModel::notifyMessage
                        )
                    }
                }

                // Settings & Sub-Screens (full-screen stack on portrait, split-pane two-column layout on landscape/big screens)
                val settingsDetailDestination = resolveSettingsDetailDestination(
                    uiState = uiState,
                    showDiagnosticLogsScreen = showDiagnosticLogsScreen
                )
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isSettingsSplitPane = maxWidth >= LandscapeTwoPaneMinWidth && maxWidth > maxHeight
                    val useSplitPaneShell = uiState.showSettingsScreen && isSettingsSplitPane

                    LaunchedEffect(useSplitPaneShell, settingsDetailDestination) {
                        if (useSplitPaneShell && settingsDetailDestination == SettingsDetailDestination.NONE) {
                            viewModel.openThemeCustomizationHub()
                        }
                    }

                    val closeRootOrSettings: (() -> Unit) -> (() -> Unit) = { portraitClose ->
                        if (useSplitPaneShell) viewModel::closeSettingsScreen else portraitClose
                    }

                    val renderRootSettingsPane: @Composable (Boolean) -> Unit = { splitMode ->
                        SettingsScreen(
                            themeMode = uiState.themeMode,
                            colorSource = uiState.colorSource,
                            customColorShade = uiState.customColorShade,
                            callingMode = uiState.callingMode,
                            isDefaultDialer = uiState.isDefaultDialer,
                            sipFeatureEnabled = uiState.effectiveSipEnabled,
                            activeSimCount = activeSims.size,
                            configuredAccountCount = configuredAccounts.size,
                            autoRecordEnabled = uiState.autoRecordCalls,
                            noiseCancellationEnabled = uiState.noiseCancellationEnabled,
                            universalSipBalanceEnabled = universalSipBalanceEnabled,
                            recordingsCount = recordings.size,
                            hasOverlayPermission = uiState.hasOverlayPermission,
                            isFloatingOverlayEnabled = uiState.isFloatingOverlayEnabled,
                            dialpadHeightScale = uiState.dialpadHeightScale,
                            dualSimCallButtonStyle = uiState.dualSimCallButtonStyle,
                            navigationBarStyle = uiState.navigationBarStyle,
                            recentCallsInfoStyle = uiState.recentCallsInfoStyle,
                            screenPrivacyLockEnabled = uiState.screenPrivacyLockEnabled,
                            selectedSection = settingsDetailDestination.rootSection(),
                            isSplitPane = splitMode,
                            onBack = viewModel::closeSettingsScreen,
                            onOpenThemeCustomizationHub = {
                                showDiagnosticLogsScreen = false
                                viewModel.openThemeCustomizationHub()
                            },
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
                            onOpenCallingAccounts = {
                                showDiagnosticLogsScreen = false
                                viewModel.openCallingAccountsScreen(fromSettings = true)
                            },
                            onOpenCallRecording = {
                                showDiagnosticLogsScreen = false
                                viewModel.openCallRecordingScreen()
                            },
                            onToggleNoiseCancellation = viewModel::setNoiseCancellationEnabled,
                            simBalanceEnabled = simBalanceEnabled,
                            onOpenBalanceSettings = {
                                showDiagnosticLogsScreen = false
                                viewModel.openBalanceSettingsScreen()
                            },
                            onOpenBalanceOverview = {
                                showDiagnosticLogsScreen = false
                                viewModel.openBalanceOverviewScreen(openSettingsShell = true)
                            },
                            callerIdSessionState = callerIdSessionState,
                            onOpenCallerIdSpam = {
                                showDiagnosticLogsScreen = false
                                viewModel.openCallerIdSpamScreen()
                            },
                            upcomingScheduledCallsCount = upcomingScheduledCallsCount,
                            onOpenScheduledCalls = {
                                showDiagnosticLogsScreen = false
                                viewModel.openScheduledCallsScreen(openSettingsShell = true)
                            },
                            onOpenUsageStatistics = {
                                showDiagnosticLogsScreen = false
                                viewModel.openUsageStatisticsScreen()
                            },
                            onOpenFloatingOverlay = {
                                showDiagnosticLogsScreen = false
                                viewModel.openFloatingOverlayScreen()
                            },
                            onOpenSoundNotification = {
                                showDiagnosticLogsScreen = false
                                viewModel.openSoundNotificationScreen()
                            },
                            onOpenBlocklist = ::openSystemBlocklist,
                            onOpenAdditionalSettings = ::openSystemCallSettings,
                            backupCount = backupUiState.previousBackups.size,
                            onOpenBackupRestore = {
                                showDiagnosticLogsScreen = false
                                viewModel.openBackupRestoreScreen()
                            },
                            appUpdateState = appUpdateState,
                            onOpenDiagnosticLogs = {
                                viewModel.clearActiveSettingsSubScreen()
                                showDiagnosticLogsScreen = true
                            },
                            onOpenAppInfo = {
                                showDiagnosticLogsScreen = false
                                viewModel.openAppInfoScreen()
                            },
                            onToggleScreenPrivacyLock = viewModel::setScreenPrivacyLockEnabled,
                            onNotify = viewModel::notifyMessage
                        )
                    }

                    val renderDiagnosticLogs: @Composable () -> Unit = {
                        DiagnosticLogsScreen(
                            onBack = closeRootOrSettings { showDiagnosticLogsScreen = false },
                            onNotify = viewModel::notifyMessage
                        )
                    }
                    val renderScheduledCalls: @Composable () -> Unit = {
                        ScheduledCallsSettingsScreen(
                            scheduledCalls = scheduledCalls,
                            onBack = closeRootOrSettings(viewModel::closeScheduledCallsScreen),
                            onCallNow = { item ->
                                viewModel.markScheduledCallCompleted(item.id)
                                if (uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
                                    viewModel.initiateSmartCall(item.number, item.displayName)
                                } else {
                                    runWithSipMicPermission(PendingCallAction.SmartCall(item.number, item.displayName))
                                }
                            },
                            onUpdateSchedule = { existing, scheduledAtMillis, note, offsets ->
                                viewModel.saveScheduledCall(
                                    number = existing.number,
                                    displayName = existing.displayName,
                                    scheduledAtMillis = scheduledAtMillis,
                                    note = note,
                                    reminderOffsetsMinutes = offsets,
                                    editingId = existing.id
                                )
                            },
                            onDeleteSchedule = viewModel::deleteScheduledCall
                        )
                    }
                    val renderBalanceOverview: @Composable () -> Unit = {
                        BalanceOverviewScreen(
                            callingMode = uiState.callingMode,
                            sipFeatureEnabled = uiState.effectiveSipEnabled,
                            accounts = configuredAccounts,
                            accountStates = accountStates,
                            billingStates = billingStates,
                            universalSipBalanceEnabled = universalSipBalanceEnabled,
                            mizuBalanceStates = mizuBalanceStates,
                            simBalanceEnabled = simBalanceEnabled,
                            simBalanceStates = simBalanceStates,
                            onBack = closeRootOrSettings(viewModel::closeBalanceOverviewScreen),
                            onOpenBalanceSettings = viewModel::openBalanceSettingsScreen,
                            onRefreshSimBalance = { storageKey ->
                                runWithSimBalanceUssdPermissions(PendingSimBalanceAction.RefreshSim(storageKey))
                            },
                            onOpenSimBalanceDetail = viewModel::openSimBalanceDetail,
                            onRetrySipBalance = viewModel::retryAccountBalance,
                            onOpenSipBalanceOptIn = viewModel::openBalanceOptInPrompt,
                            onOpenSipBalanceUnavailable = viewModel::openBalanceUnavailableDialog,
                            onOpenMizuBalanceDialog = viewModel::openMizuBalanceDialog,
                            refreshCooldownUntilByKey = balanceRefreshCooldowns,
                            onCooldownsExpired = viewModel::pruneExpiredBalanceRefreshCooldowns
                        )
                    }
                    val renderBalanceSettings: @Composable () -> Unit = {
                        BalanceSettingsScreen(
                            callingMode = uiState.callingMode,
                            sipFeatureEnabled = uiState.effectiveSipEnabled,
                            universalSipBalanceEnabled = universalSipBalanceEnabled,
                            sipNotificationDisplayMode = uiState.sipNotificationDisplayMode,
                            hideSipUsernameInNotification = uiState.hideSipUsernameInNotification,
                            simBalanceEnabled = simBalanceEnabled,
                            simBalanceStates = simBalanceStates,
                            showSimBalanceOnNotification = uiState.showSimBalanceOnNotification,
                            includeSimPacksOnNotification = uiState.includeSimPacksOnNotification,
                            onBack = viewModel::closeBalanceSettingsScreen,
                            onToggleUniversalSipBalance = viewModel::setUniversalSipBalanceEnabled,
                            onSetSipNotificationDisplayMode = viewModel::setSipNotificationDisplayMode,
                            onToggleHideSipUsernameInNotification = viewModel::setHideSipUsernameInNotification,
                            onToggleSimBalance = { enabled ->
                                if (enabled && !viewModel.hasUssdPermissionsForSimBalance()) {
                                    runWithSimBalanceUssdPermissions(PendingSimBalanceAction.OpenCarrierPicker)
                                } else {
                                    viewModel.setSimBalanceEnabled(enabled)
                                }
                            },
                            onToggleShowSimBalanceOnNotification = viewModel::setShowSimBalanceOnNotification,
                            onToggleIncludeSimPacksOnNotification = viewModel::setIncludeSimPacksOnNotification,
                            onOpenSimOperatorPicker = {
                                runWithSimBalanceUssdPermissions(PendingSimBalanceAction.OpenCarrierPicker)
                            },
                            onRefreshSimBalance = { storageKey ->
                                runWithSimBalanceUssdPermissions(PendingSimBalanceAction.RefreshSim(storageKey))
                            },
                            onOpenSimBalanceDetail = viewModel::openSimBalanceDetail
                        )
                    }
                    val renderCallerIdSpam: @Composable () -> Unit = {
                        CallerIdSpamScreen(
                            sessionState = callerIdSessionState,
                            otpStage = callerIdOtpStage,
                            lookupState = callerIdLookupState,
                            cachedEntries = callerIdEntries,
                            supportsCallScreeningRole = uiState.supportsCallScreeningRole,
                            isDefaultCallScreeningApp = uiState.isDefaultCallScreeningApp,
                            onRefreshCallScreeningRole = viewModel::refreshCallScreeningRoleState,
                            onRequestCallScreeningRole = ::requestCallScreeningRole,
                            onSelectCountry = viewModel::selectCallerIdCountry,
                            onRequestOtp = viewModel::requestCallerIdOtp,
                            onVerifyOtp = viewModel::verifyCallerIdOtp,
                            onSignInWithManualToken = viewModel::signInCallerIdWithManualToken,
                            onSaveClientConfig = viewModel::saveCallerIdClientConfig,
                            onResetClientConfig = viewModel::resetCallerIdClientConfig,
                            onRetryAfterUpgradePause = viewModel::retryCallerIdAfterUpgradePause,
                            onSignOut = viewModel::signOutCallerId,
                            onSetAutoLookupEnabled = viewModel::setCallerIdAutoLookup,
                            onSetSpamHandlingMode = viewModel::setSpamHandlingMode,
                            onLookupNumber = viewModel::lookupCallerIdManual,
                            onCallNumber = { number ->
                                if (uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
                                    viewModel.initiateSmartCall(number, null)
                                } else {
                                    runWithSipMicPermission(PendingCallAction.SmartCall(number, null))
                                }
                            },
                            onDeleteCachedEntry = viewModel::deleteCallerIdCacheEntry,
                            onClearCache = viewModel::clearCallerIdCache,
                            onBack = closeRootOrSettings(viewModel::closeCallerIdSpamScreen)
                        )
                    }
                    val renderAppInfo: @Composable () -> Unit = {
                        AppInfoScreen(
                            updateState = appUpdateState,
                            onCheckForUpdates = { AppUpdateManager.triggerManualCheck(context) },
                            onDownloadUpdate = ::startUpdateDownloadWithPermission,
                            onCancelDownload = AppUpdateManager::cancelDownload,
                            onOpenGitHub = ::handleOpenUpdateOnGitHub,
                            onOpenInFiles = ::handleOpenDownloadedFiles,
                            onBack = closeRootOrSettings(viewModel::closeAppInfoScreen),
                            onNotify = viewModel::notifyMessage
                        )
                    }
                    val renderBackupRestore: @Composable () -> Unit = {
                        BackupRestoreScreen(
                            state = backupUiState,
                            onBack = closeRootOrSettings(viewModel::closeBackupRestoreScreen),
                            onToggleCallLogs = viewModel::setBackupCategoryCallLogs,
                            onToggleSipAccounts = viewModel::setBackupCategorySipAccounts,
                            onToggleAppSettings = viewModel::setBackupCategoryAppSettings,
                            onBaseNameChange = viewModel::updateBackupBaseName,
                            onChooseFolder = {
                                runCatching {
                                    backupFolderTreeLauncher.launch(null)
                                }.onFailure {
                                    viewModel.notifyMessage("Unable to open folder picker")
                                }
                            },
                            onResetFolder = viewModel::resetBackupFolderToDefault,
                            onOpenCreatePasswordDialog = viewModel::requestCreateBackup,
                            onDismissCreatePasswordDialog = viewModel::dismissCreateBackupPasswordDialog,
                            onConfirmBackupPassword = viewModel::submitCreateBackupPassword,
                            onRefreshList = viewModel::refreshPreviousBackups,
                            onPickExternalBackup = {
                                runCatching {
                                    backupFilePickerLauncher.launch(arrayOf("*/*"))
                                }.onFailure {
                                    viewModel.notifyMessage("Unable to open file picker")
                                }
                            },
                            onRequestUnlockBackup = viewModel::requestRestoreBackup,
                            onDismissUnlockDialog = viewModel::dismissUnlockBackupDialog,
                            onSubmitUnlockPassword = viewModel::submitUnlockBackupPassword,
                            onDismissRestoreModeDialog = viewModel::dismissRestoreModeDialog,
                            onConfirmRestoreMode = viewModel::confirmRestoreMode,
                            onRequestDeleteBackup = viewModel::requestDeleteBackup,
                            onDismissDeleteDialog = viewModel::dismissDeleteBackupDialog,
                            onConfirmDeleteBackup = viewModel::confirmDeleteBackup
                        )
                    }
                    val renderThemeCustomizationHub: @Composable () -> Unit = {
                        ThemeCustomizationHubScreen(
                            themeMode = uiState.themeMode,
                            colorSource = uiState.colorSource,
                            customColorShade = uiState.customColorShade,
                            dialpadHeightScale = uiState.dialpadHeightScale,
                            navigationBarStyle = uiState.navigationBarStyle,
                            recentCallsInfoStyle = uiState.recentCallsInfoStyle,
                            onBack = closeRootOrSettings(viewModel::closeThemeCustomizationHub),
                            onOpenThemes = viewModel::openThemeSettingsScreen,
                            onOpenDialerCustomize = viewModel::openDialerCustomizeScreen,
                            onOpenNavigationSettings = viewModel::openNavigationSettingsScreen,
                            onOpenRecentCallsInfoSettings = viewModel::openRecentCallsInfoScreen
                        )
                    }
                    val renderThemeSettings: @Composable () -> Unit = {
                        ThemeSettingsScreen(
                            themeMode = uiState.themeMode,
                            colorSource = uiState.colorSource,
                            customColorShade = uiState.customColorShade,
                            surfaceTheme = uiState.surfaceTheme,
                            realThemeEffectsEnabled = uiState.realThemeEffectsEnabled,
                            onBack = viewModel::closeThemeSettingsScreen,
                            onSelectThemeMode = viewModel::setThemeMode,
                            onSelectColorSource = viewModel::setColorSource,
                            onSelectCustomShade = viewModel::setCustomColorShade,
                            onSelectSurfaceTheme = viewModel::setSurfaceTheme,
                            onSetRealThemeEffectsEnabled = viewModel::setRealThemeEffectsEnabled
                        )
                    }
                    val renderDialerCustomize: @Composable () -> Unit = {
                        DialerCustomizeScreen(
                            callingMode = uiState.callingMode,
                            sipFeatureEnabled = uiState.effectiveSipEnabled,
                            activeSimCount = activeSims.size,
                            configuredAccountCount = configuredAccounts.size,
                            dialpadHeightScale = uiState.dialpadHeightScale,
                            dualSimCallButtonStyle = uiState.dualSimCallButtonStyle,
                            onDialpadHeightScaleChange = viewModel::setDialpadHeightScale,
                            onResetDialpadHeightScale = viewModel::resetDialpadHeightScale,
                            onDualSimCallButtonStyleChange = viewModel::setDualSimCallButtonStyle,
                            onBack = viewModel::closeDialerCustomizeScreen
                        )
                    }
                    val renderNavigationSettings: @Composable () -> Unit = {
                        NavigationSettingsScreen(
                            navigationBarStyle = uiState.navigationBarStyle,
                            onBack = viewModel::closeNavigationSettingsScreen,
                            onSelectNavigationBarStyle = viewModel::setNavigationBarStyle
                        )
                    }
                    val renderRecentCallsInfo: @Composable () -> Unit = {
                        RecentCallsInfoSettingsScreen(
                            recentCallsInfoStyle = uiState.recentCallsInfoStyle,
                            onBack = viewModel::closeRecentCallsInfoScreen,
                            onSelectRecentCallsInfoStyle = viewModel::setRecentCallsInfoStyle
                        )
                    }
                    val renderSoundNotification: @Composable () -> Unit = {
                        com.clros.ui.screens.SoundNotificationScreen(
                            incomingVibrationEnabled = uiState.incomingCallVibrationEnabled,
                            incomingVibrationStyle = uiState.incomingCallVibrationStyle,
                            callEventVibrationEnabled = uiState.callEventVibrationEnabled,
                            callEventVibrationStyle = uiState.callEventVibrationStyle,
                            noiseCancellationEnabled = uiState.noiseCancellationEnabled,
                            micBoostDb = uiState.micBoostDb,
                            onBack = closeRootOrSettings(viewModel::closeSoundNotificationScreen),
                            onToggleNoiseCancellation = viewModel::setNoiseCancellationEnabled,
                            onSelectMicBoostDb = viewModel::setMicBoostDb,
                            onToggleIncomingVibration = viewModel::setIncomingCallVibrationEnabled,
                            onSelectIncomingVibrationStyle = viewModel::setIncomingCallVibrationStyle,
                            onToggleCallEventVibration = viewModel::setCallEventVibrationEnabled,
                            onSelectCallEventVibrationStyle = viewModel::setCallEventVibrationStyle,
                            onNotify = viewModel::notifyMessage
                        )
                    }
                    val renderFloatingOverlay: @Composable () -> Unit = {
                        FloatingOverlaySettingsScreen(
                            hasOverlayPermission = uiState.hasOverlayPermission,
                            isFloatingOverlayEnabled = uiState.isFloatingOverlayEnabled,
                            selectedStyle = uiState.floatingOverlayStyle,
                            selectedThemeMode = uiState.floatingOverlayThemeMode,
                            onBack = closeRootOrSettings(viewModel::closeFloatingOverlayScreen),
                            onToggleFloatingOverlay = viewModel::toggleFloatingOverlay,
                            onRequestOverlayPermission = {
                                if (!uiState.hasOverlayPermission) {
                                    viewModel.markOverlayPromptVisited()
                                }
                                launchOverlayPermissionSettings()
                            },
                            onRecheckPermission = viewModel::recheckOverlayPermissionWithFeedback,
                            onOpenOverlayStyle = viewModel::openFloatingOverlayStyleScreen
                        )
                    }
                    val renderFloatingOverlayStyle: @Composable () -> Unit = {
                        FloatingOverlayStyleScreen(
                            selectedStyle = uiState.floatingOverlayStyle,
                            selectedThemeMode = uiState.floatingOverlayThemeMode,
                            onBack = viewModel::closeFloatingOverlayStyleScreen,
                            onSelectStyle = viewModel::setFloatingOverlayStyle,
                            onSelectThemeMode = viewModel::setFloatingOverlayThemeMode
                        )
                    }
                    val renderCallingAccounts: @Composable () -> Unit = {
                        CallingAccountsScreen(
                            callingMode = uiState.callingMode,
                            sipFeatureEnabled = uiState.isSipFeatureEnabled,
                            accounts = configuredAccounts,
                            accountStates = accountStates,
                            displayNameHistory = uiState.displayNameHistory,
                            serverSuggestionHistory = uiState.serverSuggestionHistory,
                            onBack = closeRootOrSettings(viewModel::closeCallingAccountsScreen),
                            onSetSipFeatureEnabled = viewModel::setSipFeatureEnabled,
                            onUpdateAccountCallOptions = viewModel::updateSipAccountCallOptions,
                            onAddAccount = { customName, username, authUsername, password, serverDomain, rawPort, transport, outboundProxy ->
                                viewModel.addCallingAccount(
                                    customName = customName,
                                    rawUsername = username,
                                    rawAuthUsername = authUsername,
                                    password = password,
                                    serverDomain = serverDomain,
                                    rawPort = rawPort,
                                    transport = transport,
                                    rawOutboundProxy = outboundProxy
                                )
                            },
                            onEditAccount = { accountId, customName, username, authUsername, password, serverDomain, rawPort, transport, outboundProxy ->
                                viewModel.updateCallingAccount(
                                    accountId = accountId,
                                    customName = customName,
                                    rawUsername = username,
                                    rawAuthUsername = authUsername,
                                    password = password,
                                    serverDomain = serverDomain,
                                    rawPort = rawPort,
                                    transport = transport,
                                    rawOutboundProxy = outboundProxy
                                )
                            },
                            onRemoveAccount = viewModel::removeCallingAccount,
                            onReorderAccounts = viewModel::reorderCallingAccounts,
                            onOpenCallLogImporter = viewModel::openCallLogImporterScreen,
                            onOpenAudioCodecs = viewModel::openAudioCodecsScreen,
                            onOpenMissedCallsSettings = viewModel::openMissedCallsSettingsScreen,
                            universalSipBalanceEnabled = universalSipBalanceEnabled,
                            mizuBalanceStates = mizuBalanceStates,
                            onOpenMizuBalanceDialog = viewModel::openMizuBalanceDialog,
                            simBalanceEnabled = simBalanceEnabled,
                            simBalanceStates = simBalanceStates,
                            onConfigureSimOperators = {
                                runWithSimBalanceUssdPermissions(PendingSimBalanceAction.OpenCarrierPicker)
                            },
                            onRefreshSimBalance = { storageKey ->
                                runWithSimBalanceUssdPermissions(PendingSimBalanceAction.RefreshSim(storageKey))
                            },
                            onOpenSimBalanceDetail = viewModel::openSimBalanceDetail
                        )
                    }
                    val renderUsageStatistics: @Composable () -> Unit = {
                        UsageStatisticsScreen(
                            summary = weeklyUsageSummary,
                            activeFilter = uiState.usageStatsFilter,
                            onSelectFilter = viewModel::setUsageStatsFilter,
                            onBack = closeRootOrSettings(viewModel::closeUsageStatisticsScreen)
                        )
                    }
                    val renderAudioCodecs: @Composable () -> Unit = {
                        AudioCodecsScreen(
                            codecs = audioCodecs,
                            networkQualityMode = uiState.networkQualityMode,
                            effectiveNetworkProfile = effectiveNetworkProfile,
                            onSelectNetworkQualityMode = viewModel::setNetworkQualityMode,
                            onBack = viewModel::closeAudioCodecsScreen,
                            onToggleCodec = viewModel::toggleAudioCodec,
                            onMoveCodec = viewModel::moveAudioCodec,
                            onResetToDefaults = viewModel::resetAudioCodecsToDefaults
                        )
                    }
                    val renderMissedCalls: @Composable () -> Unit = {
                        OfflineMissedCallsSettingsScreen(
                            enabled = uiState.offlineMissedCheckEnabled,
                            selectedMinutes = uiState.offlineMissedCheckMinutes,
                            accountStatuses = uiState.offlineMissedAccountStatuses,
                            onBack = viewModel::closeMissedCallsSettingsScreen,
                            onToggleEnabled = viewModel::setOfflineMissedCheckEnabled,
                            onSelectMinutes = viewModel::setOfflineMissedCheckMinutes,
                            onResumeAccount = viewModel::resumeOfflineMissedCheckForAccount,
                            onNotify = viewModel::notifyMessage
                        )
                    }
                    val renderCallLogImporter: @Composable () -> Unit = {
                        CallLogImporterScreen(
                            accounts = configuredAccounts,
                            billingStates = billingStates,
                            importingAccountIds = uiState.importingCdrAccountIds,
                            authPromptAccountId = uiState.callLogImporterAuthAccountId,
                            onBack = viewModel::closeCallLogImporterScreen,
                            onImportAccountLogs = { accountId ->
                                viewModel.importAccountCallLogsFromImporter(accountId)
                            },
                            onRequestPasswordPrompt = viewModel::openCallLogImporterPasswordPrompt,
                            onSubmitBillingPassword = { accountId, password ->
                                viewModel.submitCallLogImporterPassword(
                                    accountId = accountId,
                                    password = password
                                )
                            },
                            onDismissAuthPrompt = viewModel::dismissCallLogImporterAuthPrompt,
                            onNotify = viewModel::notifyMessage
                        )
                    }
                    val renderCallRecording: @Composable () -> Unit = {
                        CallRecordingScreen(
                            autoRecordEnabled = uiState.autoRecordCalls,
                            hasPrivilegedSimRecording = uiState.hasPrivilegedSimRecording,
                            recordings = recordings,
                            playbackState = playbackState,
                            onBack = closeRootOrSettings(viewModel::closeCallRecordingScreen),
                            onToggleAutoRecord = viewModel::setAutoRecordCalls,
                            onTogglePlay = viewModel::togglePlayRecording,
                            onSeek = viewModel::seekRecording,
                            onDismissReceiverTip = viewModel::dismissReceiverModeTip,
                            onDeleteRecording = viewModel::deleteRecording
                        )
                    }

                    if (useSplitPaneShell) {
                        SplitPaneSettingsShell(
                            detailDestination = settingsDetailDestination,
                            reducedMotion = reducedMotion,
                            leftPane = { renderRootSettingsPane(true) },
                            detailPane = { dest ->
                                when (dest) {
                                    SettingsDetailDestination.NONE -> renderThemeCustomizationHub()
                                    SettingsDetailDestination.THEME_CUSTOMIZATION_HUB -> renderThemeCustomizationHub()
                                    SettingsDetailDestination.THEMES -> renderThemeSettings()
                                    SettingsDetailDestination.DIALER_CUSTOMIZE -> renderDialerCustomize()
                                    SettingsDetailDestination.NAVIGATION -> renderNavigationSettings()
                                    SettingsDetailDestination.RECENT_CALLS_INFO -> renderRecentCallsInfo()
                                    SettingsDetailDestination.FLOATING_OVERLAY -> renderFloatingOverlay()
                                    SettingsDetailDestination.FLOATING_OVERLAY_STYLE -> renderFloatingOverlayStyle()
                                    SettingsDetailDestination.CALLING_ACCOUNTS -> renderCallingAccounts()
                                    SettingsDetailDestination.AUDIO_CODECS -> renderAudioCodecs()
                                    SettingsDetailDestination.MISSED_CALLS -> renderMissedCalls()
                                    SettingsDetailDestination.CALL_LOG_IMPORTER -> renderCallLogImporter()
                                    SettingsDetailDestination.BALANCE_OVERVIEW -> renderBalanceOverview()
                                    SettingsDetailDestination.BALANCE_SETTINGS -> renderBalanceSettings()
                                    SettingsDetailDestination.SOUND_NOTIFICATION -> renderSoundNotification()
                                    SettingsDetailDestination.CALL_RECORDING -> renderCallRecording()
                                    SettingsDetailDestination.SCHEDULED_CALLS -> renderScheduledCalls()
                                    SettingsDetailDestination.CALLER_ID_SPAM -> renderCallerIdSpam()
                                    SettingsDetailDestination.USAGE_STATISTICS -> renderUsageStatistics()
                                    SettingsDetailDestination.BACKUP_RESTORE -> renderBackupRestore()
                                    SettingsDetailDestination.DIAGNOSTIC_LOGS -> renderDiagnosticLogs()
                                    SettingsDetailDestination.APP_INFO -> renderAppInfo()
                                }
                            }
                        )
                    } else {
                        AnimatedVisibility(
                            visible = uiState.showSettingsScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderRootSettingsPane(false) }

                        AnimatedVisibility(
                            visible = showDiagnosticLogsScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderDiagnosticLogs() }

                        AnimatedVisibility(
                            visible = uiState.showScheduledCallsScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderScheduledCalls() }

                        AnimatedVisibility(
                            visible = uiState.showBalanceOverviewScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderBalanceOverview() }

                        AnimatedVisibility(
                            visible = uiState.showBalanceSettingsScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderBalanceSettings() }

                        AnimatedVisibility(
                            visible = com.clros.callerid.CALLER_ID_FEATURE_ENABLED && uiState.showCallerIdSpamScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderCallerIdSpam() }

                        AnimatedVisibility(
                            visible = uiState.showAppInfoScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderAppInfo() }

                        AnimatedVisibility(
                            visible = uiState.showBackupRestoreScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderBackupRestore() }

                        AnimatedVisibility(
                            visible = uiState.showThemeCustomizationHub,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderThemeCustomizationHub() }

                        AnimatedVisibility(
                            visible = uiState.showThemeSettingsScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderThemeSettings() }

                        AnimatedVisibility(
                            visible = uiState.showDialerCustomizeScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderDialerCustomize() }

                        AnimatedVisibility(
                            visible = uiState.showNavigationSettingsScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderNavigationSettings() }

                        AnimatedVisibility(
                            visible = uiState.showRecentCallsInfoScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderRecentCallsInfo() }

                        AnimatedVisibility(
                            visible = uiState.showSoundNotificationScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderSoundNotification() }

                        AnimatedVisibility(
                            visible = uiState.showFloatingOverlayScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderFloatingOverlay() }

                        AnimatedVisibility(
                            visible = uiState.showFloatingOverlayStyleScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderFloatingOverlayStyle() }

                        AnimatedVisibility(
                            visible = uiState.showCallingAccountsScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderCallingAccounts() }

                        AnimatedVisibility(
                            visible = uiState.showUsageStatisticsScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderUsageStatistics() }

                        AnimatedVisibility(
                            visible = uiState.showAudioCodecsScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderAudioCodecs() }

                        AnimatedVisibility(
                            visible = uiState.showMissedCallsSettingsScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderMissedCalls() }

                        AnimatedVisibility(
                            visible = uiState.showCallLogImporterScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderCallLogImporter() }

                        AnimatedVisibility(
                            visible = uiState.showCallRecordingScreen,
                            enter = AppMotion.screenEnter(reducedMotion),
                            exit = AppMotion.screenExit(reducedMotion)
                        ) { renderCallRecording() }
                    }
                }
            }
        }

        // Account Picker: Centered 3-Account Dial Dialog (from dialpad SIP pill) or SIM+SIP Bottom Sheet
        uiState.pendingAccountPickerTarget?.let { target ->
            val activeSipAccounts = if (uiState.effectiveSipEnabled) configuredAccounts else emptyList()
            if (target.useCenteredDialog) {
                SipAccountDialDialog(
                    target = target,
                    accounts = activeSipAccounts,
                    accountStates = accountStates,
                    billingStates = billingStates,
                    universalSipBalanceEnabled = universalSipBalanceEnabled,
                    mizuBalanceStates = mizuBalanceStates,
                    onSelectAccount = { idx ->
                        runWithSipMicPermission(PendingCallAction.PickerSipConfirm(idx))
                    },
                    onBalancePillClick = viewModel::openBalanceOptInPrompt,
                    onMizuBalancePillClick = viewModel::openMizuBalanceDialog,
                    onDismiss = viewModel::dismissAccountPicker
                )
            } else {
                AccountPickerBottomSheet(
                    target = target,
                    activeSims = activeSims,
                    accounts = activeSipAccounts,
                    accountStates = accountStates,
                    billingStates = billingStates,
                    universalSipBalanceEnabled = universalSipBalanceEnabled,
                    mizuBalanceStates = mizuBalanceStates,
                    simBalanceEnabled = simBalanceEnabled && uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
                    simBalanceStates = simBalanceStates,
                    onSelectSim = { simInfo ->
                        runWithSimCallPermission(PendingCallAction.PickerSimConfirm(simInfo))
                    },
                    onSelectAccount = { idx ->
                        runWithSipMicPermission(PendingCallAction.PickerSipConfirm(idx))
                    },
                    onBalancePillClick = viewModel::openBalanceOptInPrompt,
                    onMizuBalancePillClick = viewModel::openMizuBalanceDialog,
                    onSimBalancePillClick = viewModel::openSimBalanceDetail,
                    onDismiss = viewModel::dismissAccountPicker
                )
            }
        }

        // Isolated MizuDroid-style Balance Detail & API URL Setup Dialog (other SIP providers only)
        if (universalSipBalanceEnabled) {
            mizuBalanceDialogAccountId?.let { accountId ->
                mizuBalanceStates[accountId]?.let { mizuState ->
                    MizuBalanceSetupDialog(
                        state = mizuState,
                        onSaveApiUrl = { url -> viewModel.saveMizuBalanceApiUrl(accountId, url) },
                        onRefreshNow = { viewModel.refreshMizuBalanceNow(accountId) },
                        onClearApiUrl = { viewModel.clearMizuBalanceApiUrl(accountId) },
                        onDismiss = viewModel::dismissMizuBalanceDialog
                    )
                }
            }
        }

        // Bangladeshi SIM Card Balance Setup Flow & Detail Dialog (Default Dialer + SIP mode only)
        when (simBalanceSetupStep) {
            SimBalanceSetupStep.OPT_IN -> {
                SimBalanceOptInDialog(
                    onConfirmYes = {
                        runWithSimBalanceUssdPermissions(PendingSimBalanceAction.OpenCarrierPicker)
                    },
                    onDeclineNo = viewModel::declineSimBalanceOptIn,
                    onDismiss = viewModel::dismissSimBalanceSetupDialog
                )
            }
            SimBalanceSetupStep.CARRIER_PICKER -> {
                SimOperatorPickerDialog(
                    activeSims = activeSims,
                    draftOperators = simOperatorDrafts,
                    draftModes = simModeDrafts,
                    onSelectMode = viewModel::updateDraftSimMode,
                    highlightedNewSimKeys = simPickerHighlightedKeys,
                    highlightedHeadline = simPickerDetectedHeadline,
                    onSaveAndContinue = viewModel::confirmSimOperatorSelections,
                    onDismiss = viewModel::dismissSimBalanceSetupDialog
                )
            }
            SimBalanceSetupStep.NONE -> Unit
        }

        if (simBalanceSetupStep == SimBalanceSetupStep.NONE && simOperatorAuthState == null) {
            simBalanceDetailKey?.let { detailKey ->
                simBalanceStates.firstOrNull { it.storageKey == detailKey }?.let { detailState ->
                    SimBalanceDetailDialog(
                        state = detailState,
                        onRefreshNow = {
                            runWithSimBalanceUssdPermissions(PendingSimBalanceAction.RefreshSim(detailKey))
                        },
                        onSelectMode = { mode ->
                            if (mode == SimBalanceMode.OFFLINE_USSD) {
                                runWithSimBalanceUssdPermissions(PendingSimBalanceAction.SwitchToOfflineMode(detailKey))
                            } else {
                                viewModel.updateSingleSimMode(detailKey, mode)
                            }
                        },
                        onCheckViaUssdFallback = {
                            runWithSimBalanceUssdPermissions(PendingSimBalanceAction.OneShotUssdFallback(detailKey))
                        },
                        onSignIn = {
                            viewModel.openSimOperatorAuth(detailKey, detailState.operator)
                        },
                        onSignOut = {
                            viewModel.signOutSimOperatorAccount(detailKey)
                        },
                        onDismiss = viewModel::dismissSimBalanceDetail,
                        isAirtelAccessibilityEnabled = isAirtelAccessibilityEnabled
                    )
                }
            }
        }

        // Prominent Airtel (*1#) & Banglalink (*124#) Offline Accessibility Consent Dialog
        LaunchedEffect(airtelAccessibilityConsentKey, isAirtelAccessibilityEnabled) {
            if (airtelAccessibilityConsentKey != null && isAirtelAccessibilityEnabled) {
                viewModel.dismissAirtelAccessibilityConsent()
                viewModel.notifyMessage(context.getString(R.string.ussd_consent_enabled_toast))
            }
        }
        airtelAccessibilityConsentKey?.let { consentKey ->
            val targetSimState = simBalanceStates.firstOrNull { it.storageKey == consentKey }
            if (targetSimState != null && !isAirtelAccessibilityEnabled) {
                AirtelAccessibilityConsentDialog(
                    slotIndex = targetSimState.slotIndex,
                    operator = targetSimState.operator,
                    onOpenAccessibilitySettings = {
                        runCatching {
                            context.startActivity(
                                AirtelUssdSessionCoordinator.createAccessibilitySettingsIntent()
                            )
                        }.onFailure {
                            viewModel.notifyMessage(context.getString(R.string.airtel_settings_open_error))
                        }
                    },
                    onOpenAppInfoSettings = {
                        runCatching {
                            context.startActivity(
                                AirtelUssdSessionCoordinator.createAppInfoSettingsIntent(context)
                            )
                        }.onFailure {
                            viewModel.notifyMessage(context.getString(R.string.airtel_settings_open_error))
                        }
                    },
                    onDismiss = viewModel::dismissAirtelAccessibilityConsent
                )
            }
        }

        // Online Carrier Sign-In Dialog (MyBL, Cirkle, MyRobi, MyGP, MyTeletalk)
        simOperatorAuthState?.let { authState ->
            SimOperatorAuthDialog(
                state = authState,
                onPhoneChange = viewModel::updateSimOperatorAuthPhone,
                onOtpChange = viewModel::updateSimOperatorAuthOtp,
                onPasswordChange = viewModel::updateSimOperatorAuthPassword,
                onSelectUsePassword = viewModel::setSimOperatorAuthUsePassword,
                onSendOtp = viewModel::sendSimOperatorOtp,
                onVerifyOtp = viewModel::verifySimOperatorOtp,
                onLoginWithPassword = viewModel::loginSimOperatorWithPassword,
                onChangeNumber = viewModel::backToSimOperatorNumberStep,
                onDismiss = viewModel::dismissSimOperatorAuth
            )
        }

        // Floating Call Overlay Permission Dialog (single-shot after runtime permissions or from Settings toggle)
        if (uiState.showOverlayPermissionDialog &&
            !uiState.hasOverlayPermission &&
            (uiState.callingMode != AppCallingMode.ONLY_SIP || uiState.isLoggedIn)
        ) {
            OverlayPermissionDialog(
                onEnableOverlay = {
                    viewModel.markOverlayPromptVisited()
                    launchOverlayPermissionSettings()
                },
                onDismiss = viewModel::dismissOverlayPermissionDialog
            )
        }

        if (uiState.showAddContactDialog) {
            NewContactBottomSheet(
                initialPhone = uiState.addContactPrefillPhone,
                onDismiss = viewModel::closeAddContactDialog,
                onSave = { name, phone, phoneType ->
                    val hasWritePermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.WRITE_CONTACTS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasWritePermission) {
                        viewModel.saveNewSystemContact(
                            name = name,
                            phone = phone,
                            phoneType = phoneType,
                            onFallbackToSystemApp = {
                                openSystemContactsInsert(name, phone, phoneType)
                            }
                        )
                    } else {
                        pendingWriteContactsAction = PendingWriteContactsAction.CreateNew(name, phone, phoneType)
                        writeContactsPermissionLauncher.launch(Manifest.permission.WRITE_CONTACTS)
                    }
                },
                onAddMoreInfo = { name, phone, phoneType ->
                    viewModel.closeAddContactDialog()
                    openSystemContactsInsert(name, phone, phoneType)
                }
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

        // 5-second Bottom Undo Delete Contact Bar
        AnimatedVisibility(
            visible = uiState.undoDeleteContact != null,
            enter = AppMotion.bannerEnter(reducedMotion),
            exit = AppMotion.bannerExit(reducedMotion),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s200)
        ) {
            uiState.undoDeleteContact?.let { deletedContact ->
                val c = LocalAppColors.current
                val t = LocalAppTextStyles.current
                TranslucentBottomBannerSurface(
                    modifier = Modifier.testTag("undo_delete_contact_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = AppSpacing.s200,
                                end = AppSpacing.s75,
                                top = AppSpacing.s50,
                                bottom = AppSpacing.s50
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Deleted ${deletedContact.name}",
                            style = t.body4,
                            color = c.bannerText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = viewModel::undoPendingDeleteContact,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .pressScale()
                                .testTag("undo_delete_contact_button")
                        ) {
                            Text(
                                text = stringResource(R.string.action_undo),
                                style = t.buttonMd,
                                color = c.mint
                            )
                        }
                    }
                }
            }
        }

        // 5-second Bottom Undo Delete Call Note Bar
        AnimatedVisibility(
            visible = uiState.undoDeleteNote != null,
            enter = AppMotion.bannerEnter(reducedMotion),
            exit = AppMotion.bannerExit(reducedMotion),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    start = AppSpacing.s200,
                    end = AppSpacing.s200,
                    bottom = if (uiState.undoDeleteContact != null) 80.dp else AppSpacing.s200
                )
        ) {
            uiState.undoDeleteNote?.let {
                val c = LocalAppColors.current
                val t = LocalAppTextStyles.current
                TranslucentBottomBannerSurface(
                    modifier = Modifier.testTag("undo_delete_note_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = AppSpacing.s200,
                                end = AppSpacing.s75,
                                top = AppSpacing.s50,
                                bottom = AppSpacing.s50
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.call_note_deleted_undo),
                            style = t.body4,
                            color = c.bannerText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = viewModel::undoPendingDeleteCallNote,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .pressScale()
                                .testTag("undo_delete_note_button")
                        ) {
                            Text(
                                text = stringResource(R.string.action_undo),
                                style = t.buttonMd,
                                color = c.mint
                            )
                        }
                    }
                }
            }
        }

        // One-time Floating Feature Suggestion Banner (Setup on restriction / Auto-Record / Floating Overlay)
        val canShowSuggestionBanner = uiState.activeFeatureSuggestion != null &&
            uiState.callingMode != AppCallingMode.UNSET &&
            (uiState.callingMode != AppCallingMode.ONLY_SIP || uiState.isLoggedIn) &&
            !uiState.showSettingsScreen &&
            !uiState.showThemeCustomizationHub &&
            !uiState.showThemeSettingsScreen &&
            !uiState.showDialerCustomizeScreen &&
            !uiState.showNavigationSettingsScreen &&
            !uiState.showRecentCallsInfoScreen &&
            !uiState.showSoundNotificationScreen &&
            !uiState.showFloatingOverlayScreen &&
            !uiState.showFloatingOverlayStyleScreen &&
            !uiState.showCallingAccountsScreen &&
            !uiState.showAudioCodecsScreen &&
            !uiState.showMissedCallsSettingsScreen &&
            !uiState.showUsageStatisticsScreen &&
            !uiState.showCallLogImporterScreen &&
            !uiState.showCallRecordingScreen &&
            !uiState.showBalanceOverviewScreen &&
            !uiState.showBalanceSettingsScreen &&
            !uiState.showCallerIdSpamScreen &&
            !uiState.showScheduledCallsScreen &&
            !uiState.showAppInfoScreen &&
            !uiState.showBackupRestoreScreen &&
            !showDiagnosticLogsScreen &&
            uiState.callDetailNumber == null &&
            uiState.contactDetailId == null &&
            !uiState.isDialpadOpen &&
            !uiState.isEditMode &&
            uiState.undoDeleteContact == null &&
            uiState.undoDeleteNote == null &&
            !callState.isActive
        AnimatedVisibility(
            visible = canShowSuggestionBanner,
            enter = AppMotion.bannerEnter(reducedMotion),
            exit = AppMotion.bannerExit(reducedMotion),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = AppSpacing.s200, end = AppSpacing.s200, bottom = 92.dp)
        ) {
            uiState.activeFeatureSuggestion?.let { suggestion ->
                FloatingFeatureSuggestionBanner(
                    suggestion = suggestion,
                    onAction = viewModel::onAcceptFeatureSuggestion,
                    onDismiss = viewModel::onDismissFeatureSuggestion
                )
            }
        }

        // In-app Update Available popup shown on launch when a newer stable GitHub release is found
        val canShowUpdatePopup = appUpdateState.showLaunchPopup &&
            appUpdateState.activeRelease != null &&
            !callState.isActive &&
            !uiState.showAppInfoScreen &&
            uiState.callingMode != AppCallingMode.UNSET &&
            (uiState.callingMode != AppCallingMode.ONLY_SIP || uiState.isLoggedIn)
        if (canShowUpdatePopup) {
            AppUpdatePopupDialog(
                updateState = appUpdateState,
                onDownload = ::startUpdateDownloadWithPermission,
                onCancelDownload = AppUpdateManager::cancelDownload,
                onOpenGitHub = ::handleOpenUpdateOnGitHub,
                onOpenInFiles = ::handleOpenDownloadedFiles,
                onOpenAppInfo = {
                    AppUpdateManager.dismissLaunchPopup(context)
                    viewModel.openAppInfoScreen()
                },
                onDismiss = { AppUpdateManager.dismissLaunchPopup(context) }
            )
        }

        // Translucent Rounded Snackbar Host
        val anyUndoVisible = uiState.undoDeleteContact != null || uiState.undoDeleteNote != null
        AppBottomSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (anyUndoVisible) 76.dp else 12.dp)
        )
        }
    }
}
