package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.sip.AppCallingMode
import com.example.sip.MAX_SIP_ACCOUNTS
import com.example.sip.SIP_DEFAULT_DOMAIN
import com.example.sip.SIP_DEFAULT_PORT
import com.example.sip.SipAccountConfig
import com.example.sip.SipAccountRuntimeState
import com.example.sip.SipConnectionState
import com.example.telecom.TelecomSimInfo
import com.example.ui.AccountPickerTarget
import com.example.ui.theme.BrandMint
import com.example.ui.theme.BrandMintOnSoft
import com.example.ui.theme.BrandMintSoft
import com.example.ui.theme.CallHangupRed
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusGreenBg
import com.example.ui.theme.StatusRed
import com.example.ui.theme.StatusRedBg
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceLight
import com.example.ui.theme.SurfaceMuted
import com.example.ui.theme.SurfaceWhite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    callingMode: AppCallingMode,
    isDefaultDialer: Boolean,
    configuredAccountCount: Int,
    autoRecordEnabled: Boolean,
    recordingsCount: Int,
    hasOverlayPermission: Boolean,
    isFloatingOverlayEnabled: Boolean,
    onBack: () -> Unit,
    onSelectCallingMode: (AppCallingMode) -> Unit,
    onRequestDefaultDialerRole: () -> Unit,
    onOpenCallingAccounts: () -> Unit,
    onOpenCallRecording: () -> Unit,
    onToggleFloatingOverlay: (Boolean) -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onSpamShieldClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val metrics = LocalAppDisplayMetrics.current
    var showModeSwitcherSheet by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceLight)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            // Top App Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = InkPrimary
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = InkPrimary
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(metrics.sectionSpacing)
            ) {
                // 0. Calling Mode (Switch anytime between Default Dialer + SIP and Only SIP)
                val isDefaultMode = callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP
                SettingsRowCard(
                    icon = if (isDefaultMode) Icons.Rounded.PhoneAndroid else Icons.Rounded.Public,
                    iconBg = BrandMintSoft,
                    iconTint = BrandMintOnSoft,
                    title = stringResource(R.string.settings_calling_mode),
                    subtitle = if (isDefaultMode) {
                        if (isDefaultDialer) "Default Dialer + SIP • SIM & SIP calling active"
                        else "Default Dialer + SIP • Tap to switch or set default"
                    } else {
                        "Only SIP Account • SIM calling turned off"
                    },
                    onClick = { showModeSwitcherSheet = true },
                    testTag = "settings_calling_mode_row",
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = if (isDefaultMode && !isDefaultDialer) StatusAmberBg else BrandMintSoft
                            ) {
                                Text(
                                    text = when {
                                        isDefaultMode && isDefaultDialer -> "SIM + SIP"
                                        isDefaultMode -> "Set Default"
                                        else -> "SIP Only"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDefaultMode && !isDefaultDialer) StatusAmber else BrandMintOnSoft,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = InkTertiary
                            )
                        }
                    }
                )

                // 1. Calling accounts
                SettingsRowCard(
                    icon = Icons.Rounded.ManageAccounts,
                    iconBg = BrandMintSoft,
                    iconTint = BrandMintOnSoft,
                    title = stringResource(R.string.settings_calling_accounts),
                    subtitle = "$configuredAccountCount of $MAX_SIP_ACCOUNTS SIP UDP accounts configured",
                    onClick = onOpenCallingAccounts,
                    testTag = "settings_calling_accounts_row",
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = CircleShape, color = BrandMintSoft) {
                                Text(
                                    text = "$configuredAccountCount/$MAX_SIP_ACCOUNTS",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandMintOnSoft,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = InkTertiary
                            )
                        }
                    }
                )

                // 2. Call Recording
                SettingsRowCard(
                    icon = Icons.Rounded.FiberManualRecord,
                    iconBg = StatusRedBg,
                    iconTint = CallHangupRed,
                    title = stringResource(R.string.settings_call_recording),
                    subtitle = buildString {
                        append(if (autoRecordEnabled) "Auto-Record On" else "Manual Recording")
                        append(" • ")
                        append("$recordingsCount saved")
                    },
                    onClick = onOpenCallRecording,
                    testTag = "settings_call_recording_row",
                    trailing = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = InkTertiary
                        )
                    }
                )

                // 3. Floating Call Overlay (Explicit Opt-In Draw Over Other Apps)
                val overlayActive = hasOverlayPermission && isFloatingOverlayEnabled
                val overlayStatusSubtitle = when {
                    !hasOverlayPermission -> "System permission off • Using system call notifications"
                    overlayActive -> "Enabled • Top black call popup active (swipe up to hide)"
                    else -> "Disabled • Using system call notifications"
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_overlay_row"),
                    shape = RoundedCornerShape(22.dp),
                    color = SurfaceWhite,
                    shadowElevation = 1.dp,
                    border = BorderStroke(1.dp, SurfaceDivider.copy(alpha = 0.85f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .toggleable(
                                    value = overlayActive,
                                    role = Role.Switch,
                                    onValueChange = { desired -> onToggleFloatingOverlay(desired) }
                                )
                                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (overlayActive) StatusGreenBg else SurfaceMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Layers,
                                    contentDescription = null,
                                    tint = if (overlayActive) BrandMintOnSoft else InkSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_overlay_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = overlayStatusSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (!hasOverlayPermission) InkTertiary else InkSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = overlayActive,
                                onCheckedChange = null,
                                modifier = Modifier.testTag("settings_overlay_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = BrandMint,
                                    uncheckedThumbColor = Color.White,
                                    uncheckedTrackColor = SurfaceDivider
                                )
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.settings_overlay_safety_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = InkTertiary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (hasOverlayPermission) "System settings" else "Grant in Settings",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = BrandMintOnSoft,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onOpenOverlaySettings)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("settings_overlay_system_link")
                            )
                        }
                    }
                }

                // 4. Spam & Caller ID Shield (Coming soon)
                SettingsRowCard(
                    icon = Icons.Rounded.Shield,
                    iconBg = StatusAmberBg,
                    iconTint = StatusAmber,
                    title = stringResource(R.string.settings_spam_shield),
                    subtitle = stringResource(R.string.settings_spam_shield_desc),
                    onClick = onSpamShieldClick,
                    testTag = "settings_spam_shield_row",
                    trailing = {
                        Surface(
                            shape = CircleShape,
                            color = StatusAmberBg
                        ) {
                            Text(
                                text = stringResource(R.string.badge_coming_soon),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = StatusAmber,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Protocol Footer Info Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = SurfaceMuted,
                    border = BorderStroke(1.dp, SurfaceDivider)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "CLros Sip Configuration",
                            style = MaterialTheme.typography.labelLarge,
                            color = InkPrimary
                        )
                        Text(
                            text = "Transport: SIP over UDP $SIP_DEFAULT_PORT • Custom SIP Server Supported",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                    }
                }
            }
        }
    }

    // Calling Mode Switcher Bottom Sheet
    if (showModeSwitcherSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showModeSwitcherSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceWhite,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.calling_mode_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = InkPrimary
                )
                Text(
                    text = "Switch between Default Phone Dialer (SIM + SIP) and SIP-only calling anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )

                CallingModeOptionCard(
                    title = stringResource(R.string.calling_mode_default_title),
                    subtitle = stringResource(R.string.calling_mode_default_desc),
                    icon = Icons.Rounded.Call,
                    selected = callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
                    onClick = {
                        showModeSwitcherSheet = false
                        onSelectCallingMode(AppCallingMode.DEFAULT_DIALER_PLUS_SIP)
                    },
                    testTag = "settings_switch_default_plus_sip"
                )

                CallingModeOptionCard(
                    title = stringResource(R.string.calling_mode_sip_only_title),
                    subtitle = stringResource(R.string.calling_mode_sip_only_desc),
                    icon = Icons.Rounded.Public,
                    selected = callingMode == AppCallingMode.ONLY_SIP,
                    onClick = {
                        showModeSwitcherSheet = false
                        onSelectCallingMode(AppCallingMode.ONLY_SIP)
                    },
                    testTag = "settings_switch_only_sip"
                )

                if (callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP && !isDefaultDialer) {
                    Button(
                        onClick = {
                            showModeSwitcherSheet = false
                            onRequestDefaultDialerRole()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = metrics.primaryButtonMinHeight)
                            .testTag("settings_request_default_role_button"),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = BrandMint)
                    ) {
                        Text("Set CLros Sip as Default Phone App", fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun SettingsRowCard(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
    trailing: @Composable () -> Unit
) {
    val metrics = LocalAppDisplayMetrics.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(22.dp),
        color = SurfaceWhite,
        shadowElevation = 1.dp,
        border = BorderStroke(1.dp, SurfaceDivider.copy(alpha = 0.85f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = metrics.cardPaddingHorizontal, vertical = metrics.cardPaddingVertical),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun CallingAccountsScreen(
    callingMode: AppCallingMode,
    accounts: List<SipAccountConfig>,
    accountStates: List<SipAccountRuntimeState>,
    onBack: () -> Unit,
    onAddAccount: (serverDomain: String, customName: String, username: String, password: String) -> String?,
    onEditAccount: (accountId: String, serverDomain: String, customName: String, username: String, password: String) -> String?,
    onRemoveAccount: (String) -> Unit,
    onReorderAccounts: (fromIndex: Int, toIndex: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var newServer by remember { mutableStateOf(SIP_DEFAULT_DOMAIN) }
    var newName by remember { mutableStateOf("") }
    var newUsername by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var editingAccount by remember { mutableStateOf<SipAccountConfig?>(null) }

    val canRemoveLastAccount = callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP
    val stateById = remember(accountStates) { accountStates.associateBy { it.id } }
    val rowSwapThresholdPx = with(LocalDensity.current) { 78.dp.toPx() }
    var draggingAccountId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    val currentAccounts by rememberUpdatedState(accounts)
    val currentOnReorder by rememberUpdatedState(onReorderAccounts)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceLight)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            // Top Bar with X/3 Counter Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("calling_accounts_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = InkPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.settings_calling_accounts),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = InkPrimary
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = BrandMintSoft,
                    modifier = Modifier.padding(end = 12.dp)
                ) {
                    Text(
                        text = "${accounts.size} / $MAX_SIP_ACCOUNTS",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = BrandMintOnSoft,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            val metrics = LocalAppDisplayMetrics.current
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(metrics.sectionSpacing)
            ) {
                Text(
                    text = if (accounts.isEmpty()) {
                        "Add a SIP account below to enable SIP calling from the swipe-up call button."
                    } else {
                        stringResource(R.string.calling_accounts_subtitle)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                // Reorderable SIP Account Cards
                if (accounts.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        accounts.forEachIndexed { index, account ->
                            key(account.id) {
                                val runtime = stateById[account.id]
                                val isDragging = draggingAccountId == account.id
                                val statusState = runtime?.state ?: SipConnectionState.OFFLINE
                                val (badgeBg, badgeText, badgeLabel) = when (statusState) {
                                    SipConnectionState.REGISTERED -> Triple(StatusGreenBg, BrandMintOnSoft, "UDP Registered")
                                    SipConnectionState.CONNECTING -> Triple(StatusAmberBg, StatusAmber, "Connecting…")
                                    SipConnectionState.ERROR -> Triple(StatusRedBg, StatusRed, "Failed")
                                    SipConnectionState.OFFLINE -> Triple(SurfaceMuted, InkSecondary, "Offline")
                                }

                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .zIndex(if (isDragging) 10f else 0f)
                                        .graphicsLayer {
                                            translationY = if (isDragging) dragOffsetY else 0f
                                            scaleX = if (isDragging) 1.02f else 1f
                                            scaleY = if (isDragging) 1.02f else 1f
                                        }
                                        .testTag("sip_account_card_${index + 1}"),
                                    shape = RoundedCornerShape(22.dp),
                                    color = SurfaceWhite,
                                    shadowElevation = if (isDragging) 10.dp else 1.dp,
                                    border = BorderStroke(
                                        width = if (isDragging) 1.5.dp else 1.dp,
                                        color = if (isDragging) BrandMint else SurfaceDivider
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Drag Handle
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .pointerInput(account.id) {
                                                    detectDragGestures(
                                                        onDragStart = {
                                                            draggingAccountId = account.id
                                                            dragOffsetY = 0f
                                                        },
                                                        onDragCancel = {
                                                            draggingAccountId = null
                                                            dragOffsetY = 0f
                                                        },
                                                        onDragEnd = {
                                                            draggingAccountId = null
                                                            dragOffsetY = 0f
                                                        },
                                                        onDrag = { change, dragAmount ->
                                                            change.consume()
                                                            dragOffsetY += dragAmount.y
                                                            val curIdx = currentAccounts.indexOfFirst { it.id == account.id }
                                                            if (curIdx >= 0) {
                                                                if (dragOffsetY > rowSwapThresholdPx && curIdx < currentAccounts.lastIndex) {
                                                                    currentOnReorder(curIdx, curIdx + 1)
                                                                    dragOffsetY -= rowSwapThresholdPx
                                                                } else if (dragOffsetY < -rowSwapThresholdPx && curIdx > 0) {
                                                                    currentOnReorder(curIdx, curIdx - 1)
                                                                    dragOffsetY += rowSwapThresholdPx
                                                                }
                                                            }
                                                        }
                                                    )
                                                }
                                                .testTag("drag_handle_${index + 1}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DragHandle,
                                                contentDescription = "Drag to reorder ${account.displayName}",
                                                tint = if (isDragging) BrandMint else InkTertiary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }

                                        // Slot Priority Badge (1, 2, 3)
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(if (index == 0) BrandMint else BrandMintSoft),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "${index + 1}",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = if (index == 0) Color.White else BrandMintOnSoft
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = account.displayName,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = InkPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Surface(shape = CircleShape, color = badgeBg) {
                                                    Text(
                                                        text = badgeLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = badgeText,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "${account.username} • ${account.serverDomain} (UDP)",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = InkSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        // Edit Saved Account Button
                                        IconButton(
                                            onClick = { editingAccount = account },
                                            modifier = Modifier
                                                .size(40.dp)
                                                .testTag("edit_account_${index + 1}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = "Edit ${account.displayName}",
                                                tint = BrandMintOnSoft,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }

                                        if (accounts.size > 1) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                IconButton(
                                                    onClick = { onReorderAccounts(index, index - 1) },
                                                    enabled = index > 0,
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .testTag("move_up_account_${index + 1}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.KeyboardArrowUp,
                                                        contentDescription = "Move up",
                                                        tint = if (index > 0) InkSecondary else Color(0xFFD6D6DC),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { onReorderAccounts(index, index + 1) },
                                                    enabled = index < accounts.lastIndex,
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .testTag("move_down_account_${index + 1}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                                        contentDescription = "Move down",
                                                        tint = if (index < accounts.lastIndex) InkSecondary else Color(0xFFD6D6DC),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }

                                        if (accounts.size > 1 || canRemoveLastAccount) {
                                            IconButton(
                                                onClick = { onRemoveAccount(account.id) },
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .testTag("remove_account_${index + 1}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Remove ${account.displayName}",
                                                    tint = CallHangupRed,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Inline Add SIP Account Card (when < 3 accounts)
                if (accounts.size < MAX_SIP_ACCOUNTS) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        color = SurfaceWhite,
                        shadowElevation = 1.dp,
                        border = BorderStroke(1.dp, SurfaceDivider)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.add_sip_account_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = InkPrimary
                                )
                                Surface(shape = CircleShape, color = BrandMintSoft) {
                                    Text(
                                        text = "UDP $SIP_DEFAULT_PORT Only",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BrandMintOnSoft,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = newServer,
                                onValueChange = {
                                    newServer = it.trim()
                                    formError = null
                                },
                                label = { Text("SIP Server") },
                                placeholder = { Text(SIP_DEFAULT_DOMAIN) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Next
                                ),
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BrandMint,
                                    focusedLabelColor = BrandMintOnSoft,
                                    unfocusedContainerColor = SurfaceMuted,
                                    focusedContainerColor = SurfaceWhite,
                                    unfocusedBorderColor = Color.Transparent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_account_server_input")
                            )

                            OutlinedTextField(
                                value = newName,
                                onValueChange = { newName = it.take(24) },
                                label = { Text("Account Name (Optional)") },
                                placeholder = { Text("Default: last 3 digits") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Text,
                                    imeAction = ImeAction.Next
                                ),
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BrandMint,
                                    focusedLabelColor = BrandMintOnSoft,
                                    unfocusedContainerColor = SurfaceMuted,
                                    focusedContainerColor = SurfaceWhite,
                                    unfocusedBorderColor = Color.Transparent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_account_name_input")
                            )

                            OutlinedTextField(
                                value = newUsername,
                                onValueChange = { raw ->
                                    newUsername = raw.filter { !it.isWhitespace() }.take(24)
                                    formError = null
                                },
                                label = { Text("Username") },
                                placeholder = { Text("096********") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Phone,
                                    imeAction = ImeAction.Next
                                ),
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BrandMint,
                                    focusedLabelColor = BrandMintOnSoft,
                                    unfocusedContainerColor = SurfaceMuted,
                                    focusedContainerColor = SurfaceWhite,
                                    unfocusedBorderColor = Color.Transparent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_account_username_input")
                            )

                            OutlinedTextField(
                                value = newPassword,
                                onValueChange = {
                                    newPassword = it
                                    formError = null
                                },
                                label = { Text("Auth Secret") },
                                singleLine = true,
                                visualTransformation = if (passwordVisible) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                        Icon(
                                            imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = "Toggle auth secret",
                                            tint = InkSecondary
                                        )
                                    }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BrandMint,
                                    focusedLabelColor = BrandMintOnSoft,
                                    unfocusedContainerColor = SurfaceMuted,
                                    focusedContainerColor = SurfaceWhite,
                                    unfocusedBorderColor = Color.Transparent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_account_password_input")
                            )

                            if (!formError.isNullOrBlank()) {
                                Text(
                                    text = formError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CallHangupRed
                                )
                            }

                            Button(
                                onClick = {
                                    val err = onAddAccount(newServer, newName, newUsername, newPassword)
                                    if (err == null) {
                                        newName = ""
                                        newUsername = ""
                                        newPassword = ""
                                        formError = null
                                    } else {
                                        formError = err
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = metrics.primaryButtonMinHeight)
                                    .testTag("add_account_submit_button"),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BrandMint,
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save & Register UDP", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // Dialpad Multi-Account Hint Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceMuted
                ) {
                    Text(
                        text = if (callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
                            "Swipe up on the dialpad call button to access SIP calling: 1 account shows 1 Call button • 2 accounts show 2 side-by-side buttons • 3 accounts open the SIP Options picker."
                        } else {
                            "Dialpad behavior: 1 account shows 1 Call button • 2 accounts show 2 side-by-side buttons • 3 accounts open the Select Calling Account picker. Drag handles up/down to set Slot 1 priority."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                        modifier = Modifier.padding(14.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Edit Saved Account Dialog
    editingAccount?.let { account ->
        EditSipAccountDialog(
            account = account,
            onDismiss = { editingAccount = null },
            onSave = { server, name, username, password ->
                val error = onEditAccount(account.id, server, name, username, password)
                if (error == null) {
                    editingAccount = null
                }
                error
            }
        )
    }
}

@Composable
private fun EditSipAccountDialog(
    account: SipAccountConfig,
    onDismiss: () -> Unit,
    onSave: (server: String, name: String, username: String, password: String) -> String?
) {
    var server by remember(account.id) { mutableStateOf(account.serverDomain) }
    var name by remember(account.id) { mutableStateOf(account.displayName) }
    var username by remember(account.id) { mutableStateOf(account.username) }
    var password by remember(account.id) { mutableStateOf(account.password) }
    var passwordVisible by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceWhite,
        shape = RoundedCornerShape(26.dp),
        title = {
            Text(
                text = "Edit SIP Account",
                style = MaterialTheme.typography.titleLarge,
                color = InkPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Transport: UDP $SIP_DEFAULT_PORT Only",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )

                OutlinedTextField(
                    value = server,
                    onValueChange = {
                        server = it.trim()
                        errorText = null
                    },
                    label = { Text("SIP Server") },
                    placeholder = { Text(SIP_DEFAULT_DOMAIN) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandMint,
                        focusedLabelColor = BrandMintOnSoft
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_account_server_input")
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(24) },
                    label = { Text("Account Name (Optional)") },
                    placeholder = { Text("Default: last 3 digits") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandMint,
                        focusedLabelColor = BrandMintOnSoft
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_account_name_input")
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { raw ->
                        username = raw.filter { !it.isWhitespace() }.take(24)
                        errorText = null
                    },
                    label = { Text("Username") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandMint,
                        focusedLabelColor = BrandMintOnSoft
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_account_username_input")
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorText = null
                    },
                    label = { Text("Auth Secret") },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle auth secret",
                                tint = InkSecondary
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandMint,
                        focusedLabelColor = BrandMintOnSoft
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_account_password_input")
                )

                if (!errorText.isNullOrBlank()) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = CallHangupRed
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val err = onSave(server, name, username, password)
                    if (err != null) {
                        errorText = err
                    }
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = BrandMint),
                modifier = Modifier.testTag("edit_account_save_button")
            ) {
                Text("Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = InkSecondary)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountPickerBottomSheet(
    target: AccountPickerTarget,
    activeSims: List<TelecomSimInfo>,
    accounts: List<SipAccountConfig>,
    accountStates: List<SipAccountRuntimeState>,
    onSelectSim: (TelecomSimInfo) -> Unit,
    onSelectAccount: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val stateById = remember(accountStates) { accountStates.associateBy { it.id } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceWhite,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Select Calling Account",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = InkPrimary
            )
            Text(
                text = "Calling ${target.displayName?.takeIf { it.isNotBlank() } ?: target.number}",
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Native SIM options when calling from Default Dialer + SIP mode
            if (target.includeSimOptions && activeSims.isNotEmpty()) {
                activeSims.forEach { sim ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onSelectSim(sim) }
                            .testTag("sim_picker_option_${sim.slotIndex}"),
                        shape = RoundedCornerShape(18.dp),
                        color = SurfaceMuted,
                        border = BorderStroke(1.dp, SurfaceDivider)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1F2937)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SimCard,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "CALL WITH \"${sim.displayName.uppercase()}\"",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "SIM ${sim.slotIndex} • Cellular",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = "Call with ${sim.displayName}",
                                tint = BrandMint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // SIP UDP account options
            accounts.forEachIndexed { idx, acc ->
                val last3 = acc.username.takeLast(3)
                val runtimeState = stateById[acc.id]?.state ?: SipConnectionState.OFFLINE
                val dotColor = when (runtimeState) {
                    SipConnectionState.REGISTERED -> StatusGreen
                    SipConnectionState.CONNECTING -> StatusAmber
                    else -> StatusRed
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onSelectAccount(idx) }
                        .testTag("account_picker_option_${idx + 1}"),
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceMuted,
                    border = BorderStroke(1.dp, SurfaceDivider)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(BrandMint),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${idx + 1}",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "CALL WITH \"${acc.displayName.uppercase()}\" ($last3)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Text(
                                    text = "${acc.username} • ${acc.serverDomain}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = "Call with ${acc.displayName}",
                            tint = BrandMint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            HorizontalDivider(
                color = SurfaceDivider,
                modifier = Modifier.padding(top = 4.dp)
            )

            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("account_picker_cancel")
            ) {
                Text(
                    text = "CANCEL",
                    style = MaterialTheme.typography.labelLarge,
                    color = InkSecondary
                )
            }
        }
    }
}

/**
 * Centered Material 3 Dial Popup triggered when tapping the single 3-account SIP block on the dialpad.
 * Lists all configured SIP accounts with live registration indicators and a clear Cancel button.
 */
@Composable
fun SipAccountDialDialog(
    target: AccountPickerTarget,
    accounts: List<SipAccountConfig>,
    accountStates: List<SipAccountRuntimeState>,
    onSelectAccount: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val stateById = remember(accountStates) { accountStates.associateBy { it.id } }
    val calleeHeadline = target.displayName?.takeIf { it.isNotBlank() } ?: target.number

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceWhite,
        shape = RoundedCornerShape(28.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.dial_popup_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = InkPrimary
                )
                Text(
                    text = if (!target.displayName.isNullOrBlank()) {
                        "Dialing $calleeHeadline (${target.number})"
                    } else {
                        "Dialing ${target.number}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                accounts.forEachIndexed { idx, acc ->
                    val runtimeState = stateById[acc.id]?.state ?: SipConnectionState.OFFLINE
                    val (dotColor, statusText) = when (runtimeState) {
                        SipConnectionState.REGISTERED -> StatusGreen to "Online"
                        SipConnectionState.CONNECTING -> StatusAmber to "Connecting"
                        else -> StatusRed to "Offline"
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onSelectAccount(idx) }
                            .testTag("sip_dial_dialog_account_${idx + 1}"),
                        shape = RoundedCornerShape(18.dp),
                        color = SurfaceMuted,
                        border = BorderStroke(1.dp, SurfaceDivider)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(BrandMint),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = acc.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Text(
                                        text = "${acc.username} • $statusText",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(BrandMintSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Call,
                                    contentDescription = "Call with ${acc.displayName}",
                                    tint = BrandMintOnSoft,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("sip_dial_dialog_cancel")
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = InkSecondary
                )
            }
        }
    )
}

@Composable
fun OverlayPermissionDialog(
    onEnableOverlay: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceWhite,
        shape = RoundedCornerShape(26.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(BrandMintSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Layers,
                    contentDescription = null,
                    tint = BrandMintOnSoft,
                    modifier = Modifier.size(26.dp)
                )
            }
        },
        title = {
            Text(
                text = "Enable Floating Call Overlay",
                style = MaterialTheme.typography.titleLarge,
                color = InkPrimary
            )
        },
        text = {
            Text(
                text = "Allow CLros Sip to display a fixed black call popup at the top when calls arrive or are minimized (swipe up to hide into the notification shade with no duplicate banner). If you keep it off, Android's standard call notification banner will be used instead.",
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onEnableOverlay,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = BrandMint),
                modifier = Modifier.testTag("overlay_dialog_enable_button")
            ) {
                Text("Allow in Settings")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("overlay_dialog_later_button")
            ) {
                Text("Keep Off", color = InkSecondary)
            }
        }
    )
}
