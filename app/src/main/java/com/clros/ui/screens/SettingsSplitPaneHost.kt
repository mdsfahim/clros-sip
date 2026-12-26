package com.clros.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.clros.callerid.CALLER_ID_FEATURE_ENABLED
import com.clros.ui.DialerUiState
import com.clros.ui.theme.AppMotion
import com.clros.ui.theme.AppSurfaceTheme
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalSettingsSplitPane
import com.clros.ui.theme.LocalSurfaceEffectPolicy
import com.clros.ui.theme.surfaceAmbientBackground

enum class SettingsDetailDestination {
    NONE,
    THEME_CUSTOMIZATION_HUB,
    THEMES,
    DIALER_CUSTOMIZE,
    NAVIGATION,
    RECENT_CALLS_INFO,
    FLOATING_OVERLAY,
    FLOATING_OVERLAY_STYLE,
    CALLING_ACCOUNTS,
    AUDIO_CODECS,
    MISSED_CALLS,
    CALL_LOG_IMPORTER,
    BALANCE_OVERVIEW,
    BALANCE_SETTINGS,
    SOUND_NOTIFICATION,
    CALL_RECORDING,
    SCHEDULED_CALLS,
    CALLER_ID_SPAM,
    USAGE_STATISTICS,
    BACKUP_RESTORE,
    DIAGNOSTIC_LOGS,
    APP_INFO;

    fun rootSection(): SettingsRootSection? = when (this) {
        NONE -> null
        THEME_CUSTOMIZATION_HUB,
        THEMES,
        DIALER_CUSTOMIZE,
        NAVIGATION,
        RECENT_CALLS_INFO -> SettingsRootSection.THEME_CUSTOMIZATION
        FLOATING_OVERLAY,
        FLOATING_OVERLAY_STYLE -> SettingsRootSection.FLOATING_OVERLAY
        CALLING_ACCOUNTS,
        AUDIO_CODECS,
        MISSED_CALLS,
        CALL_LOG_IMPORTER -> SettingsRootSection.CALLING_ACCOUNTS
        BALANCE_OVERVIEW,
        BALANCE_SETTINGS -> SettingsRootSection.BALANCE
        SOUND_NOTIFICATION -> SettingsRootSection.SOUND_NOTIFICATION
        CALL_RECORDING -> SettingsRootSection.CALL_RECORDING
        SCHEDULED_CALLS -> SettingsRootSection.SCHEDULED_CALLS
        CALLER_ID_SPAM -> SettingsRootSection.CALLER_ID_SPAM
        USAGE_STATISTICS -> SettingsRootSection.USAGE_STATISTICS
        BACKUP_RESTORE -> SettingsRootSection.BACKUP_RESTORE
        DIAGNOSTIC_LOGS -> SettingsRootSection.DIAGNOSTIC_LOGS
        APP_INFO -> SettingsRootSection.APP_INFO
    }
}

fun resolveSettingsDetailDestination(
    uiState: DialerUiState,
    showDiagnosticLogsScreen: Boolean
): SettingsDetailDestination = when {
    uiState.showThemeSettingsScreen -> SettingsDetailDestination.THEMES
    uiState.showDialerCustomizeScreen -> SettingsDetailDestination.DIALER_CUSTOMIZE
    uiState.showNavigationSettingsScreen -> SettingsDetailDestination.NAVIGATION
    uiState.showRecentCallsInfoScreen -> SettingsDetailDestination.RECENT_CALLS_INFO
    uiState.showThemeCustomizationHub -> SettingsDetailDestination.THEME_CUSTOMIZATION_HUB
    uiState.showFloatingOverlayStyleScreen -> SettingsDetailDestination.FLOATING_OVERLAY_STYLE
    uiState.showFloatingOverlayScreen -> SettingsDetailDestination.FLOATING_OVERLAY
    uiState.showAudioCodecsScreen -> SettingsDetailDestination.AUDIO_CODECS
    uiState.showMissedCallsSettingsScreen -> SettingsDetailDestination.MISSED_CALLS
    uiState.showCallLogImporterScreen -> SettingsDetailDestination.CALL_LOG_IMPORTER
    uiState.showCallingAccountsScreen -> SettingsDetailDestination.CALLING_ACCOUNTS
    uiState.showBalanceSettingsScreen -> SettingsDetailDestination.BALANCE_SETTINGS
    uiState.showBalanceOverviewScreen -> SettingsDetailDestination.BALANCE_OVERVIEW
    uiState.showSoundNotificationScreen -> SettingsDetailDestination.SOUND_NOTIFICATION
    uiState.showCallRecordingScreen -> SettingsDetailDestination.CALL_RECORDING
    uiState.showScheduledCallsScreen -> SettingsDetailDestination.SCHEDULED_CALLS
    CALLER_ID_FEATURE_ENABLED && uiState.showCallerIdSpamScreen -> SettingsDetailDestination.CALLER_ID_SPAM
    uiState.showUsageStatisticsScreen -> SettingsDetailDestination.USAGE_STATISTICS
    uiState.showBackupRestoreScreen -> SettingsDetailDestination.BACKUP_RESTORE
    showDiagnosticLogsScreen -> SettingsDetailDestination.DIAGNOSTIC_LOGS
    uiState.showAppInfoScreen -> SettingsDetailDestination.APP_INFO
    else -> SettingsDetailDestination.NONE
}

@Composable
fun SplitPaneSettingsShell(
    detailDestination: SettingsDetailDestination,
    reducedMotion: Boolean,
    leftPane: @Composable () -> Unit,
    detailPane: @Composable (SettingsDetailDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val surfacePolicy = LocalSurfaceEffectPolicy.current
    Row(
        modifier = modifier
            .fillMaxSize()
            .surfaceAmbientBackground(colors = c, policy = surfacePolicy)
            .statusBarsPadding()
            .navigationBarsPadding()
            .windowInsetsPadding(
                WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
            )
            .testTag("settings_split_pane_container")
    ) {
        Box(
            modifier = Modifier
                .weight(0.38f)
                .widthIn(min = 240.dp, max = 360.dp)
                .fillMaxHeight()
                .testTag("settings_split_left_pane")
        ) {
            leftPane()
        }

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(1.dp)
                .background(c.outline)
        )

        CompositionLocalProvider(LocalSettingsSplitPane provides true) {
            Box(
                modifier = Modifier
                    .weight(0.62f)
                    .fillMaxHeight()
                    .then(if (surfacePolicy.theme == AppSurfaceTheme.DEFAULT) Modifier.background(c.background) else Modifier)
                    .testTag("settings_split_right_pane")
            ) {
                AnimatedContent(
                    targetState = detailDestination,
                    transitionSpec = {
                        if (reducedMotion) {
                            fadeIn() togetherWith fadeOut()
                        } else {
                            fadeIn(AppMotion.stateSpec()) togetherWith fadeOut(AppMotion.stateSpec())
                        }
                    },
                    label = "settings_split_detail_content"
                ) { target ->
                    detailPane(target)
                }
            }
        }
    }
}
