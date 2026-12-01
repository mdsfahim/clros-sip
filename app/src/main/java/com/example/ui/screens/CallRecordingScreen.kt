package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.RecordingPlaybackState
import com.example.data.local.CallDirection
import com.example.data.local.CallRecordingEntity
import com.example.telecom.AccessibilityHelperHealth
import com.example.telecom.AccessibilityHelperSignals
import com.example.telecom.OemRecordingReadiness
import com.example.telecom.RecordingStorageHelper
import com.example.telecom.SimRecordAudioSource
import com.example.ui.theme.AppMotion
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.pressScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallRecordingScreen(
    autoRecordEnabled: Boolean,
    simSpeakerAssistEnabled: Boolean,
    simRecordAudioSource: SimRecordAudioSource,
    oemReadiness: OemRecordingReadiness,
    hasLinkedOemFolder: Boolean,
    recordings: List<CallRecordingEntity>,
    playbackState: RecordingPlaybackState,
    onBack: () -> Unit,
    onToggleAutoRecord: (Boolean) -> Unit,
    onToggleSimSpeakerAssist: (Boolean) -> Unit,
    onSelectSimAudioSource: (SimRecordAudioSource) -> Unit,
    onRequestDefaultDialer: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onOpenOemBackgroundPermissions: () -> Unit,
    onOpenAccessibilityHelper: () -> Unit,
    onRecheckAccessibilityHelper: () -> Unit = {},
    onOpenAppInfoForRestrictedSettings: () -> Unit,
    onPickOemRecordingsFolder: () -> Unit,
    onResyncOemRecordingsFolder: () -> Unit,
    onTogglePlay: (CallRecordingEntity) -> Unit,
    onSeek: (Int) -> Unit,
    onDismissReceiverTip: () -> Unit,
    onDeleteRecording: (CallRecordingEntity) -> Unit,
    initialExpandAdvanced: Boolean = false,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }
    val dateFormatter = remember { SimpleDateFormat("MMM dd, h:mm a", Locale.getDefault()) }
    var showSourcePickerSheet by remember { mutableStateOf(false) }
    val isSipOnlyEdition = BuildConfig.SIP_ONLY_EDITION
    val isHelperMalfunctioning = !isSipOnlyEdition &&
        oemReadiness.accessibilityHealth == AccessibilityHelperHealth.MALFUNCTIONING &&
        !oemReadiness.hasPrivilegedVoiceCallGrant
    var advancedExpanded by remember(initialExpandAdvanced, isHelperMalfunctioning) {
        mutableStateOf(!isSipOnlyEdition && (initialExpandAdvanced || isHelperMalfunctioning))
    }

    val cardRadius = AppRadius.xxl
    val nestedIconRadius = AppRadius.nested(cardRadius, metrics.cardPaddingHorizontal)
    val simStatusPositive = isSipOnlyEdition ||
        oemReadiness.hasPrivilegedVoiceCallGrant ||
        oemReadiness.isAccessibilityHelperEnabled ||
        hasLinkedOemFolder
    val simStatusLabel = when {
        isSipOnlyEdition -> "SIP Ready"
        oemReadiness.hasPrivilegedVoiceCallGrant -> "Ready"
        oemReadiness.isAccessibilityHelperEnabled -> "Ready"
        oemReadiness.accessibilityHealth == AccessibilityHelperHealth.MALFUNCTIONING -> "Fix Helper"
        oemReadiness.accessibilityHealth == AccessibilityHelperHealth.REBINDING -> "Starting"
        hasLinkedOemFolder -> "Auto-Sync"
        else -> "Setup"
    }
    val simStatusBg = when {
        isHelperMalfunctioning -> c.destructiveSoft
        simStatusPositive -> c.mintSoft
        else -> c.warningSoft
    }
    val simStatusFg = when {
        isHelperMalfunctioning -> c.destructive
        simStatusPositive -> c.mintOnSoft
        else -> c.warning
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s75),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .pressScale()
                            .testTag("call_recording_back_button")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.ArrowLeft,
                            contentDescription = "Back",
                            tint = c.inkPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.s50))
                    Text(
                        text = stringResource(R.string.settings_call_recording),
                        style = t.heading6,
                        color = c.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = c.destructiveSoft,
                    border = BorderStroke(1.dp, c.destructive.copy(alpha = 0.28f)),
                    modifier = Modifier.padding(end = AppSpacing.s100)
                ) {
                    Text(
                        text = "${recordings.size} saved",
                        style = t.monoCaption,
                        color = c.destructive,
                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = metrics.horizontalGutter,
                    end = metrics.horizontalGutter,
                    top = AppSpacing.s50,
                    bottom = if (playbackState.showReceiverModeTip) 112.dp else AppSpacing.s400
                ),
                verticalArrangement = Arrangement.spacedBy(metrics.sectionSpacing)
            ) {
                // 1. Compact everyday controls: Auto-record toggle + storage & status summary
                item(key = "auto_record_card") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(cardRadius),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = metrics.cardPaddingHorizontal,
                                    vertical = metrics.cardPaddingVertical
                                ),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(nestedIconRadius.coerceAtLeast(AppRadius.md)))
                                            .background(c.destructiveSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = PhosphorIcons.Record,
                                            contentDescription = null,
                                            tint = c.destructive,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(AppSpacing.s100))
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Auto record all calls",
                                            style = t.body1,
                                            color = c.inkPrimary
                                        )
                                        Text(
                                            text = if (isSipOnlyEdition) {
                                                "Record incoming & outgoing SIP calls"
                                            } else {
                                                "Record incoming & outgoing SIM and SIP calls"
                                            },
                                            style = t.caption5,
                                            color = c.inkSecondary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.s75))
                                Switch(
                                    checked = autoRecordEnabled,
                                    onCheckedChange = onToggleAutoRecord,
                                    modifier = Modifier.testTag("auto_record_switch"),
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = c.onAccent,
                                        checkedTrackColor = c.mint,
                                        uncheckedThumbColor = c.surface,
                                        uncheckedTrackColor = c.surfaceRaised,
                                        uncheckedBorderColor = c.outline
                                    )
                                )
                            }

                            HorizontalDivider(color = c.outline)

                            // Compact storage & readiness summary line
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.FolderOpen,
                                        contentDescription = null,
                                        tint = c.mintOnSoft,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(
                                            text = "${RecordingStorageHelper.PUBLIC_DISPLAY_FOLDER} • .awb",
                                            style = t.body5,
                                            color = c.inkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "HD voice • Accessible anytime",
                                            style = t.caption5,
                                            color = c.inkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.s75))
                                Surface(
                                    shape = CircleShape,
                                    color = simStatusBg
                                ) {
                                    Text(
                                        text = simStatusLabel,
                                        style = t.caption3,
                                        color = simStatusFg,
                                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                                    )
                                }
                            }
                        }
                    }
                }

                // Prominent top alert card whenever Accessibility Helper is detected as malfunctioning
                if (isHelperMalfunctioning) {
                    item(key = "accessibility_malfunction_alert_card") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("call_recording_accessibility_malfunction_card"),
                            shape = RoundedCornerShape(cardRadius),
                            color = c.destructiveSoft,
                            border = BorderStroke(1.dp, c.destructive.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = metrics.cardPaddingHorizontal,
                                        vertical = AppSpacing.s100
                                    ),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.Prohibit,
                                        contentDescription = null,
                                        tint = c.destructive,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.accessibility_malfunction_banner_title),
                                        style = t.body3,
                                        color = c.destructive
                                    )
                                }
                                Text(
                                    text = "Android still shows the toggle ON, but the Accessibility service is not bound. SIM calls will record silently until you open Accessibility settings, toggle CLros Phone Call Recording Helper OFF, then back ON.",
                                    style = t.caption5,
                                    color = c.inkPrimary
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                ) {
                                    OutlinedButton(
                                        onClick = onRecheckAccessibilityHelper,
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, c.destructive.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .pressScale()
                                            .testTag("call_recording_malfunction_recheck_button")
                                    ) {
                                        Icon(
                                            imageVector = PhosphorIcons.ArrowsClockwise,
                                            contentDescription = null,
                                            tint = c.destructive,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.accessibility_recheck_action),
                                            style = t.buttonSm,
                                            color = c.destructive
                                        )
                                    }
                                    Surface(
                                        onClick = onOpenAccessibilityHelper,
                                        shape = CircleShape,
                                        color = c.destructive,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .pressScale()
                                            .testTag("call_recording_malfunction_fix_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = stringResource(R.string.accessibility_malfunction_fix_action),
                                                style = t.buttonSm,
                                                color = c.onAccent
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Collapsible Advanced & setup card (SIM recording setup — hidden in CLros Sip edition)
                if (!isSipOnlyEdition) {
                item(key = "oem_setup_card") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(cardRadius),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .clickable { advancedExpanded = !advancedExpanded }
                                    .padding(
                                        horizontal = metrics.cardPaddingHorizontal,
                                        vertical = AppSpacing.s100
                                    )
                                    .testTag("call_recording_advanced_toggle"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(nestedIconRadius.coerceAtLeast(AppRadius.md)))
                                            .background(if (simStatusPositive) c.surfaceMuted else c.warningSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = PhosphorIcons.SlidersHorizontal,
                                            contentDescription = null,
                                            tint = if (simStatusPositive) c.inkSecondary else c.warning,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(
                                            text = "Advanced & setup",
                                            style = t.body4,
                                            color = c.inkPrimary
                                        )
                                        Text(
                                            text = if (simStatusPositive) {
                                                "Helper, audio source, permissions & OEM sync"
                                            } else {
                                                "Enable SIM Call Recording Helper or OEM folder sync"
                                            },
                                            style = t.caption5,
                                            color = c.inkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.s75))
                                Icon(
                                    imageVector = if (advancedExpanded) PhosphorIcons.CaretUp else PhosphorIcons.CaretDown,
                                    contentDescription = if (advancedExpanded) "Collapse advanced setup" else "Expand advanced setup",
                                    tint = c.inkSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            AnimatedVisibility(
                                visible = advancedExpanded,
                                enter = AppMotion.gentleExpandEnter(reducedMotion),
                                exit = AppMotion.gentleExpandExit(reducedMotion)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            start = metrics.cardPaddingHorizontal,
                                            end = metrics.cardPaddingHorizontal,
                                            bottom = metrics.cardPaddingVertical
                                        ),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                                ) {
                                    HorizontalDivider(color = c.outline)

                                    // Concise status summary for SIM & SIP
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(AppRadius.lg),
                                        color = c.surfaceMuted,
                                        border = BorderStroke(1.dp, c.outline)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "SIP: Two-way active • SIM (${oemReadiness.oemFamily.displayName}): ${
                                                    when {
                                                        oemReadiness.hasPrivilegedVoiceCallGrant -> "Direct VOICE_CALL"
                                                        oemReadiness.isAccessibilityHelperEnabled -> "Helper Verified & Bound"
                                                        oemReadiness.accessibilityHealth == AccessibilityHelperHealth.MALFUNCTIONING -> "Helper Malfunctioning"
                                                        oemReadiness.accessibilityHealth == AccessibilityHelperHealth.REBINDING -> "Helper Starting"
                                                        hasLinkedOemFolder -> "OEM Folder Auto-Sync"
                                                        else -> "Needs Helper or OEM Sync"
                                                    }
                                                }",
                                                style = t.caption3,
                                                color = if (isHelperMalfunctioning) c.destructive else c.inkPrimary
                                            )
                                            Text(
                                                text = when (oemReadiness.accessibilityHealth) {
                                                    AccessibilityHelperHealth.HEALTHY_CONNECTED ->
                                                        "Live Accessibility audio bridge is active and ready for two-way SIM capture."
                                                    AccessibilityHelperHealth.MALFUNCTIONING ->
                                                        "Android stopped the Accessibility service. Toggle it Off & On in Accessibility settings, then tap Recheck."
                                                    AccessibilityHelperHealth.REBINDING ->
                                                        "System enabled the service and is connecting it. Tap Recheck in a second to verify."
                                                    AccessibilityHelperHealth.DISABLED ->
                                                        "Enable Call Recording Helper below to unblock Android 10–17 SIM recording."
                                                },
                                                style = t.caption5,
                                                color = c.inkSecondary
                                            )
                                        }
                                    }

                                    AccessibilityHelperHealthCard(
                                        health = oemReadiness.accessibilityHealth,
                                        signals = oemReadiness.accessibilitySignals,
                                        onOpenSettings = onOpenAccessibilityHelper,
                                        onRecheck = onRecheckAccessibilityHelper
                                    )

                                    if (!oemReadiness.isAccessibilityHelperEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(AppRadius.lg),
                                            color = c.surfaceMuted,
                                            border = BorderStroke(1.dp, c.outline)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(
                                                        horizontal = AppSpacing.s100,
                                                        vertical = AppSpacing.s75
                                                    ),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "Android 13–17 \"Restricted setting\"? Open App Info → ⋮ → Allow restricted settings.",
                                                    style = t.caption5,
                                                    color = c.inkSecondary,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = AppSpacing.s75)
                                                )
                                                TextButton(
                                                    onClick = onOpenAppInfoForRestrictedSettings,
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .pressScale()
                                                        .testTag("open_app_info_restricted_settings_button")
                                                ) {
                                                    Text(
                                                        text = "App Info",
                                                        style = t.buttonSm,
                                                        color = c.mintOnSoft
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    OemPermissionCheckRow(
                                        title = "Default phone app",
                                        subtitle = "Required for SIM InCallService and in-call record button",
                                        granted = oemReadiness.isDefaultDialer,
                                        actionLabel = "Set",
                                        onAction = onRequestDefaultDialer,
                                        testTag = "oem_perm_default_dialer"
                                    )

                                    OemPermissionCheckRow(
                                        title = "Microphone permission",
                                        subtitle = "Foreground call audio capture while recording",
                                        granted = oemReadiness.hasMicPermission,
                                        actionLabel = "Allow",
                                        onAction = onRequestMicPermission,
                                        testTag = "oem_perm_microphone"
                                    )

                                    OemPermissionCheckRow(
                                        title = "${oemReadiness.oemFamily.displayName} background",
                                        subtitle = oemReadiness.oemFamily.backgroundPermissionLabel,
                                        granted = oemReadiness.isBatteryUnrestricted,
                                        actionLabel = "Open",
                                        onAction = onOpenOemBackgroundPermissions,
                                        testTag = "oem_perm_background"
                                    )

                                    HorizontalDivider(color = c.outline)

                                    // SIM audio source selector row
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(AppRadius.lg))
                                            .pressScale()
                                            .clickable { showSourcePickerSheet = true }
                                            .padding(vertical = AppSpacing.s75)
                                            .testTag("sim_audio_source_row"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = PhosphorIcons.SlidersHorizontal,
                                                contentDescription = null,
                                                tint = c.mintOnSoft,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = "SIM capture source",
                                                    style = t.body4,
                                                    color = c.inkPrimary
                                                )
                                                Text(
                                                    text = simRecordAudioSource.label,
                                                    style = t.caption4,
                                                    color = c.mintOnSoft
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Change",
                                            style = t.buttonSm,
                                            color = c.mintOnSoft
                                        )
                                    }

                                    HorizontalDivider(color = c.outline)

                                    // Optional SIM speaker assist toggle
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = PhosphorIcons.SpeakerHigh,
                                                contentDescription = null,
                                                tint = c.inkSecondary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = "SIM speaker assist",
                                                    style = t.body4,
                                                    color = c.inkPrimary
                                                )
                                                Text(
                                                    text = "Routes audio to speaker while recording; restores earpiece on stop",
                                                    style = t.caption5,
                                                    color = c.inkSecondary
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(AppSpacing.s75))
                                        Switch(
                                            checked = simSpeakerAssistEnabled,
                                            onCheckedChange = onToggleSimSpeakerAssist,
                                            modifier = Modifier.testTag("sim_speaker_assist_switch"),
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = c.onAccent,
                                                checkedTrackColor = c.mint,
                                                uncheckedThumbColor = c.surface,
                                                uncheckedTrackColor = c.surfaceRaised,
                                                uncheckedBorderColor = c.outline
                                            )
                                        )
                                    }

                                    HorizontalDivider(color = c.outline)

                                    // Built-in OEM recorder folder auto-sync via SAF
                                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
                                        Text(
                                            text = if (hasLinkedOemFolder) {
                                                "Built-in OEM recorder sync (Linked)"
                                            } else {
                                                "Built-in OEM recorder sync (Optional)"
                                            },
                                            style = t.body4,
                                            color = c.inkPrimary
                                        )
                                        Text(
                                            text = "Link your phone's built-in recorder folder (${oemReadiness.oemFamily.suggestedRecordingsFolderHint}) to auto-import recordings.",
                                            style = t.caption5,
                                            color = c.inkSecondary
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                        ) {
                                            OutlinedButton(
                                                onClick = onPickOemRecordingsFolder,
                                                contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .pressScale()
                                                    .testTag("pick_oem_recordings_folder_button"),
                                                shape = CircleShape,
                                                border = BorderStroke(1.dp, c.mint)
                                            ) {
                                                Icon(
                                                    imageVector = PhosphorIcons.FolderOpen,
                                                    contentDescription = null,
                                                    tint = c.mintOnSoft,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(AppSpacing.s75))
                                                Text(
                                                    text = if (hasLinkedOemFolder) "Change folder" else "Link OEM folder",
                                                    style = t.buttonSm,
                                                    color = c.mintOnSoft,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (hasLinkedOemFolder) {
                                                OutlinedButton(
                                                    onClick = onResyncOemRecordingsFolder,
                                                    contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .pressScale()
                                                        .testTag("resync_oem_recordings_folder_button"),
                                                    shape = CircleShape,
                                                    border = BorderStroke(1.dp, c.outline)
                                                ) {
                                                    Icon(
                                                        imageVector = PhosphorIcons.ArrowsClockwise,
                                                        contentDescription = "Resync OEM folder",
                                                        tint = c.inkPrimary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(AppSpacing.s50))
                                                    Text("Sync now", style = t.buttonSm, color = c.inkPrimary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }

                // 3. Saved recordings list or empty state
                if (recordings.isEmpty()) {
                    item(key = "recordings_empty") {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.s300, vertical = AppSpacing.s400)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(c.surfaceMuted)
                                    .border(1.dp, c.outline, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Waveform,
                                    contentDescription = null,
                                    tint = c.inkSecondary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(AppSpacing.s100))
                            Text(
                                text = stringResource(R.string.empty_recordings_title),
                                style = t.title3,
                                color = c.inkPrimary
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.s75))
                            Text(
                                text = stringResource(R.string.empty_recordings_subtitle),
                                style = t.body6,
                                color = c.inkSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    item(key = "recordings_section_header") {
                        Row(
                            modifier = Modifier.padding(top = AppSpacing.s50, start = AppSpacing.s50),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                        ) {
                            Text(
                                text = "Saved recordings",
                                style = t.caption1,
                                color = c.inkSecondary
                            )
                            Text(
                                text = "(${recordings.size})",
                                style = t.monoCaption,
                                color = c.inkTertiary
                            )
                        }
                    }

                    items(recordings, key = { it.id }) { rec ->
                        val isActive = playbackState.activeRecordingId == rec.id
                        val isPlaying = isActive && playbackState.isPlaying
                        val title = rec.callerName?.takeIf { it.isNotBlank() } ?: rec.callerNumber
                        val titleIsNumber = rec.callerName.isNullOrBlank()
                        val dirIcon = if (rec.callDirection == CallDirection.INCOMING) {
                            PhosphorIcons.PhoneIncoming
                        } else {
                            PhosphorIcons.PhoneOutgoing
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("recording_card_${rec.id}"),
                            shape = RoundedCornerShape(cardRadius),
                            color = c.surface,
                            border = BorderStroke(
                                width = if (isActive) 1.5.dp else 1.dp,
                                color = if (isActive) c.mint else c.outline
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = metrics.cardPaddingHorizontal,
                                        vertical = metrics.cardPaddingVertical
                                    )
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(if (isPlaying) c.mint else c.mintSoft)
                                            .pressScale()
                                            .clickable { onTogglePlay(rec) }
                                            .testTag("recording_play_${rec.id}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) PhosphorIcons.Pause else PhosphorIcons.Play,
                                            contentDescription = if (isPlaying) "Pause recording" else "Play recording",
                                            tint = if (isPlaying) c.onAccent else c.mintOnSoft,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(AppSpacing.s100))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = title,
                                            style = if (titleIsNumber) t.monoBody else t.body1,
                                            color = c.inkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(AppSpacing.s25))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                        ) {
                                            Icon(
                                                imageVector = dirIcon,
                                                contentDescription = null,
                                                tint = c.inkTertiary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(AppRadius.sm),
                                                color = c.mintSoft
                                            ) {
                                                Text(
                                                    text = "${rec.accountSlot} ${rec.accountLabel}",
                                                    style = t.monoCaption,
                                                    color = c.mintOnSoft,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(
                                                        horizontal = AppSpacing.s50,
                                                        vertical = AppSpacing.s25
                                                    )
                                                )
                                            }
                                            Text(
                                                text = dateFormatter.format(Date(rec.createdAtMillis)),
                                                style = t.caption5,
                                                color = c.inkSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(AppSpacing.s25))
                                        val displayedDurationSec = if (isActive && playbackState.durationMs > 0) {
                                            ((playbackState.durationMs + 500) / 1000).coerceAtLeast(1)
                                        } else {
                                            rec.durationSeconds
                                        }
                                        Text(
                                            text = "${formatSeconds(displayedDurationSec)} • ${formatFileSize(rec.fileSizeBytes)}",
                                            style = t.monoCaption,
                                            color = c.inkTertiary
                                        )
                                    }

                                    IconButton(
                                        onClick = { onDeleteRecording(rec) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .pressScale()
                                            .testTag("recording_delete_${rec.id}")
                                    ) {
                                        Icon(
                                            imageVector = PhosphorIcons.Trash,
                                            contentDescription = "Delete recording",
                                            tint = c.destructive,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                if (isActive) {
                                    Spacer(modifier = Modifier.height(AppSpacing.s75))
                                    if (playbackState.isEarpieceMode) {
                                        Surface(
                                            shape = CircleShape,
                                            color = c.mintSoft,
                                            border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f)),
                                            modifier = Modifier.padding(bottom = AppSpacing.s75)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(
                                                    horizontal = AppSpacing.s100,
                                                    vertical = AppSpacing.s50
                                                ),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                                            ) {
                                                Icon(
                                                    imageVector = PhosphorIcons.Ear,
                                                    contentDescription = null,
                                                    tint = c.mintOnSoft,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = stringResource(R.string.receiver_mode_active_badge),
                                                    style = t.caption3,
                                                    color = c.mintOnSoft
                                                )
                                            }
                                        }
                                    }
                                    SlimDarkThumbRecordingScrubber(
                                        recordingId = rec.id,
                                        positionMs = playbackState.positionMs,
                                        durationMs = if (playbackState.durationMs > 0) {
                                            playbackState.durationMs
                                        } else {
                                            (rec.durationSeconds * 1000).coerceAtLeast(1)
                                        },
                                        onSeek = onSeek
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating receiver mode tip banner
        AnimatedVisibility(
            visible = playbackState.showReceiverModeTip,
            enter = AppMotion.bannerEnter(reducedMotion),
            exit = AppMotion.bannerExit(reducedMotion),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 560.dp)
                .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s200)
        ) {
            ReceiverModeTipBanner(onDismiss = onDismissReceiverTip)
        }
    }

    if (showSourcePickerSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSourcePickerSheet = false },
            sheetState = sheetState,
            containerColor = c.surface,
            shape = RoundedCornerShape(topStart = AppRadius.xxl, topEnd = AppRadius.xxl)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = AppSpacing.s300, vertical = AppSpacing.s75),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                Text(
                    text = "SIM recording audio source",
                    style = t.heading6,
                    color = c.inkPrimary
                )
                Text(
                    text = "CLros Phone automatically falls back if your phone restricts direct VOICE_CALL audio.",
                    style = t.caption5,
                    color = c.inkSecondary
                )
                Spacer(modifier = Modifier.height(AppSpacing.s50))

                SimRecordAudioSource.entries.forEach { source ->
                    val selected = source == simRecordAudioSource
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadius.lg))
                            .background(if (selected) c.mintSoft else Color.Transparent)
                            .pressScale()
                            .clickable {
                                onSelectSimAudioSource(source)
                                showSourcePickerSheet = false
                            }
                            .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s100)
                            .testTag("sim_source_option_${source.name}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = {
                                onSelectSimAudioSource(source)
                                showSourcePickerSheet = false
                            },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = c.mint,
                                unselectedColor = c.inkTertiary
                            )
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.s75))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = source.label,
                                style = t.body4,
                                color = c.inkPrimary
                            )
                            Text(
                                text = source.subtitle,
                                style = t.caption5,
                                color = c.inkSecondary
                            )
                        }
                    }
                }

                TextButton(
                    onClick = { showSourcePickerSheet = false },
                    contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .pressScale()
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = t.buttonSm,
                        color = c.inkSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun AccessibilityHelperHealthCard(
    health: AccessibilityHelperHealth,
    signals: AccessibilityHelperSignals,
    onOpenSettings: () -> Unit,
    onRecheck: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    val isHealthy = health == AccessibilityHelperHealth.HEALTHY_CONNECTED
    val isMalfunctioning = health == AccessibilityHelperHealth.MALFUNCTIONING
    val isRebinding = health == AccessibilityHelperHealth.REBINDING

    val containerColor = when {
        isMalfunctioning -> c.destructive.copy(alpha = 0.08f)
        isHealthy -> c.mintSoft.copy(alpha = 0.45f)
        else -> c.surfaceMuted
    }
    val borderColor = when {
        isMalfunctioning -> c.destructive.copy(alpha = 0.45f)
        isHealthy -> c.mint.copy(alpha = 0.35f)
        isRebinding -> c.warning.copy(alpha = 0.40f)
        else -> c.outline
    }
    val statusText = when (health) {
        AccessibilityHelperHealth.HEALTHY_CONNECTED -> "Connected"
        AccessibilityHelperHealth.REBINDING -> "Starting"
        AccessibilityHelperHealth.MALFUNCTIONING -> "Malfunctioning"
        AccessibilityHelperHealth.DISABLED -> "Off"
    }
    val statusBg = when (health) {
        AccessibilityHelperHealth.HEALTHY_CONNECTED -> c.mintSoft
        AccessibilityHelperHealth.REBINDING -> c.warningSoft
        AccessibilityHelperHealth.MALFUNCTIONING -> c.destructiveSoft
        AccessibilityHelperHealth.DISABLED -> c.surface
    }
    val statusFg = when (health) {
        AccessibilityHelperHealth.HEALTHY_CONNECTED -> c.mintOnSoft
        AccessibilityHelperHealth.REBINDING -> c.warning
        AccessibilityHelperHealth.MALFUNCTIONING -> c.destructive
        AccessibilityHelperHealth.DISABLED -> c.inkSecondary
    }
    val subtitleText = when (health) {
        AccessibilityHelperHealth.HEALTHY_CONNECTED ->
            "Verified live service binding. Android 10–17 SIM call recording is active."
        AccessibilityHelperHealth.REBINDING ->
            "Enabled in Android Accessibility and starting up. Tap Recheck in a moment to verify live binding."
        AccessibilityHelperHealth.MALFUNCTIONING ->
            "System toggle is ON, but Android unbound or marked the service malfunctioning. Turn it Off and back On in Accessibility settings to prevent silent recordings."
        AccessibilityHelperHealth.DISABLED ->
            "Recommended for Android 10–17 two-way SIM capture without speakerphone."
    }
    val actionLabel = when (health) {
        AccessibilityHelperHealth.HEALTHY_CONNECTED -> "Settings"
        AccessibilityHelperHealth.REBINDING -> "Open Settings"
        AccessibilityHelperHealth.MALFUNCTIONING -> stringResource(R.string.accessibility_malfunction_fix_action)
        AccessibilityHelperHealth.DISABLED -> "Enable"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("accessibility_helper_health_card"),
        shape = RoundedCornerShape(AppRadius.xl),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s200),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                ) {
                    Icon(
                        imageVector = when {
                            isHealthy -> PhosphorIcons.CheckCircle
                            isMalfunctioning -> PhosphorIcons.Prohibit
                            else -> PhosphorIcons.SparkleGear
                        },
                        contentDescription = null,
                        tint = when {
                            isHealthy -> c.mint
                            isMalfunctioning -> c.destructive
                            else -> c.warning
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Call Recording Helper (Android 10–17)",
                        style = t.body5,
                        color = c.inkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(AppSpacing.s75))

                Surface(
                    shape = CircleShape,
                    color = statusBg
                ) {
                    Text(
                        text = statusText,
                        style = t.caption3,
                        color = statusFg,
                        modifier = Modifier.padding(
                            horizontal = AppSpacing.s100,
                            vertical = AppSpacing.s25
                        )
                    )
                }
            }

            Text(
                text = subtitleText,
                style = t.caption5,
                color = if (isMalfunctioning) c.inkPrimary else c.inkSecondary
            )

            // 3-layer live diagnostic breakdown
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                AccessibilitySignalChip(
                    label = "System toggle",
                    passed = signals.isListedInSecureSettings,
                    isError = false,
                    modifier = Modifier.weight(1f)
                )
                AccessibilitySignalChip(
                    label = "Service active",
                    passed = signals.isManagerEnabled && signals.isListedInManager,
                    isError = isMalfunctioning,
                    modifier = Modifier.weight(1f)
                )
                AccessibilitySignalChip(
                    label = "Live bridge",
                    passed = signals.isServiceBound,
                    isError = isMalfunctioning,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onRecheck,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, c.outline),
                    contentPadding = PaddingValues(horizontal = AppSpacing.s200, vertical = AppSpacing.s75),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .pressScale()
                        .testTag("accessibility_helper_recheck_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.ArrowsClockwise,
                        contentDescription = null,
                        tint = c.inkPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.s50))
                    Text(
                        text = stringResource(R.string.accessibility_recheck_action),
                        style = t.buttonXsm,
                        color = c.inkPrimary
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = when {
                        isMalfunctioning -> c.destructive
                        isHealthy -> c.surface
                        else -> c.mint
                    },
                    border = if (isHealthy) BorderStroke(1.dp, c.outline) else null,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .pressScale()
                        .clickable(onClick = onOpenSettings)
                        .testTag("oem_perm_accessibility_helper")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s75)
                    ) {
                        Text(
                            text = actionLabel,
                            style = t.buttonXsm,
                            color = when {
                                isMalfunctioning -> c.onAccent
                                isHealthy -> c.inkPrimary
                                else -> c.onAccent
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccessibilitySignalChip(
    label: String,
    passed: Boolean,
    isError: Boolean,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val dotColor = when {
        passed -> c.mint
        isError -> c.destructive
        else -> c.inkTertiary
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(AppRadius.md),
        color = c.surface,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                passed -> c.mint.copy(alpha = 0.30f)
                isError -> c.destructive.copy(alpha = 0.35f)
                else -> c.outline
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
        ) {
            if (passed) {
                Icon(
                    imageVector = PhosphorIcons.Check,
                    contentDescription = null,
                    tint = c.mint,
                    modifier = Modifier.size(12.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Text(
                text = label,
                style = t.caption5,
                color = if (passed) c.inkPrimary else c.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OemPermissionCheckRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    testTag: String
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.s25),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = if (granted) PhosphorIcons.CheckCircle else PhosphorIcons.SparkleGear,
                contentDescription = null,
                tint = if (granted) c.mint else c.warning,
                modifier = Modifier.size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s25)) {
                Text(
                    text = title,
                    style = t.body5,
                    color = c.inkPrimary
                )
                Text(
                    text = subtitle,
                    style = t.caption5,
                    color = c.inkSecondary
                )
            }
        }

        Spacer(modifier = Modifier.width(AppSpacing.s75))

        if (granted) {
            Text(
                text = "Active",
                style = t.caption3,
                color = c.mintOnSoft
            )
        } else {
            Surface(
                shape = CircleShape,
                color = c.mintSoft,
                border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .pressScale()
                    .clickable(onClick = onAction)
                    .testTag(testTag)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s75)
                ) {
                    Text(
                        text = actionLabel,
                        style = t.buttonXsm,
                        color = c.mintOnSoft
                    )
                }
            }
        }
    }
}

private fun formatSeconds(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    return "%02d:%02d".format(safe / 60, safe % 60)
}

private fun formatFileSize(bytes: Long): String {
    return when {
        bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
        bytes >= 1024L -> "${bytes / 1024L} KB"
        else -> "$bytes B"
    }
}
