package com.clros.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.clros.R
import com.clros.ui.theme.AppMotion
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.pressScale
import com.clros.update.AppUpdatePolicy
import com.clros.update.AppUpdateStatus
import com.clros.update.AppUpdateUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Top-right dialer action button that renders the standard Settings gear icon when up to date,
 * and smoothly morphs into an accent-tinted Update icon whenever a newer GitHub release is found.
 */
@Composable
fun TopSettingsOrUpdateIconButton(
    hasUpdate: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val contentDesc = if (hasUpdate) {
        stringResource(R.string.app_update_top_icon_cd)
    } else {
        stringResource(R.string.settings_title)
    }

    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(AppSpacing.s600)
            .pressScale()
            .testTag("open_settings_button")
    ) {
        AnimatedContent(
            targetState = hasUpdate,
            transitionSpec = {
                (fadeIn(AppMotion.stateSpec()) + scaleIn(AppMotion.stateSpec(), initialScale = 0.85f)) togetherWith
                    (fadeOut(AppMotion.stateSpec()) + scaleOut(AppMotion.stateSpec(), targetScale = 0.85f))
            },
            label = "top_settings_or_update_icon"
        ) { updateAvailable ->
            if (updateAvailable) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("top_update_icon"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(c.mintSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.ArrowCircleDown,
                            contentDescription = contentDesc,
                            tint = c.mintOnSoft,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(c.mint)
                            .border(1.5.dp, c.background, CircleShape)
                    )
                }
            } else {
                Icon(
                    imageVector = PhosphorIcons.GearSix,
                    contentDescription = contentDesc,
                    tint = c.inkPrimary,
                    modifier = Modifier
                        .size(22.dp)
                        .testTag("top_settings_gear_icon")
                )
            }
        }
    }
}

/**
 * Highlighted update banner shown at the top of Settings when an update is available, guiding the
 * user straight into Settings -> App Info.
 */
@Composable
fun SettingsUpdateHighlightCard(
    updateState: AppUpdateUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val release = updateState.activeRelease ?: return
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val cardRadius = AppRadius.xxl
    val nestedIconRadius = AppRadius.nested(cardRadius, metrics.cardPaddingHorizontal)

    val subtitle = when (val s = updateState.status) {
        is AppUpdateStatus.Downloading -> {
            val pct = ((s.progressFraction ?: 0f) * 100f).roundToInt()
            stringResource(R.string.app_update_settings_banner_subtitle_downloading, pct)
        }
        is AppUpdateStatus.Verifying -> stringResource(R.string.app_update_status_verifying)
        is AppUpdateStatus.ReadyToInstall -> stringResource(R.string.app_update_settings_banner_subtitle_ready)
        else -> stringResource(R.string.app_update_settings_banner_subtitle_available)
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .pressScale()
            .testTag("settings_update_banner_card"),
        shape = RoundedCornerShape(cardRadius),
        color = c.mintSoft,
        border = BorderStroke(1.dp, c.mint.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = metrics.cardPaddingHorizontal,
                    vertical = metrics.cardPaddingVertical
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(nestedIconRadius))
                    .background(c.mint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_stat_app_update),
                    contentDescription = null,
                    tint = c.onAccent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(AppSpacing.s100))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.app_update_settings_banner_title, release.versionName),
                    style = t.body3,
                    color = c.inkPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = t.caption5,
                    color = c.mintOnSoft,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(AppSpacing.s75))
            Icon(
                imageVector = PhosphorIcons.CaretRight,
                contentDescription = null,
                tint = c.mintOnSoft,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Full Update Checker, Downloader, GitHub link, and Open in Files card rendered inside Settings -> App Info.
 */
@Composable
fun AppUpdateInfoCard(
    updateState: AppUpdateUiState,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenGitHub: () -> Unit = {},
    onOpenInFiles: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val status = updateState.status
    val release = updateState.activeRelease
    val timeFormatter = remember { SimpleDateFormat("dd MMM, h:mm a", Locale.getDefault()) }

    val statusHeadline = when (status) {
        AppUpdateStatus.Idle -> stringResource(R.string.app_update_status_idle)
        AppUpdateStatus.Checking -> stringResource(R.string.app_update_status_checking)
        AppUpdateStatus.UpToDate -> stringResource(R.string.app_update_status_up_to_date)
        is AppUpdateStatus.UpdateAvailable ->
            stringResource(R.string.app_update_status_available, status.release.versionName)
        is AppUpdateStatus.Downloading ->
            stringResource(R.string.app_update_status_downloading, status.release.versionName)
        is AppUpdateStatus.Verifying -> stringResource(R.string.app_update_status_verifying)
        is AppUpdateStatus.ReadyToInstall -> stringResource(R.string.app_update_status_ready)
        is AppUpdateStatus.Error -> status.message
    }

    val isHighlight = updateState.isUpdateAvailable
    val iconBg = when {
        status is AppUpdateStatus.Error -> c.destructiveSoft
        isHighlight -> c.mintSoft
        else -> c.surfaceMuted
    }
    val iconTint = when {
        status is AppUpdateStatus.Error -> c.destructive
        isHighlight -> c.mintOnSoft
        else -> c.inkSecondary
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("app_info_update_card"),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = c.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isHighlight) c.mint.copy(alpha = 0.45f) else c.outline
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.s200),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    if (status is AppUpdateStatus.Checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = c.mint
                        )
                    } else if (status is AppUpdateStatus.UpToDate) {
                        Icon(
                            imageVector = PhosphorIcons.CheckCircle,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_stat_app_update),
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.app_update_card_title),
                        style = t.body3,
                        color = c.inkPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = statusHeadline,
                        style = t.caption5,
                        color = if (status is AppUpdateStatus.Error) c.destructive else c.inkSecondary
                    )
                }

                if (status !is AppUpdateStatus.Checking &&
                    status !is AppUpdateStatus.Downloading &&
                    status !is AppUpdateStatus.Verifying &&
                    release != null
                ) {
                    IconButton(
                        onClick = onCheckForUpdates,
                        modifier = Modifier
                            .size(48.dp)
                            .pressScale()
                            .testTag("app_info_recheck_update_button")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.ArrowsClockwise,
                            contentDescription = stringResource(R.string.app_update_action_check),
                            tint = c.inkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (updateState.lastCheckedAtMillis > 0L && status !is AppUpdateStatus.Checking) {
                Text(
                    text = stringResource(
                        R.string.app_update_last_checked,
                        timeFormatter.format(Date(updateState.lastCheckedAtMillis))
                    ),
                    style = t.monoCaption,
                    color = c.inkTertiary
                )
            }

            if (release != null) {
                Surface(
                    shape = RoundedCornerShape(AppRadius.xl),
                    color = c.surfaceMuted,
                    border = BorderStroke(1.dp, c.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.s100),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "v${release.versionName}",
                                style = t.title3,
                                color = c.inkPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Surface(
                                shape = CircleShape,
                                color = c.mintSoft
                            ) {
                                val sizePart = if (release.apkSizeBytes > 0L) {
                                    " • ${AppUpdatePolicy.formatByteSize(release.apkSizeBytes)}"
                                } else {
                                    ""
                                }
                                Text(
                                    text = "${release.variant.shortLabel}$sizePart",
                                    style = t.monoCaption,
                                    color = c.mintOnSoft,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }

                        if (release.releaseNotes.isNotBlank()) {
                            Text(
                                text = release.releaseNotes,
                                style = t.caption5,
                                color = c.inkSecondary
                            )
                        }

                        Text(
                            text = release.apkAssetName,
                            style = t.monoCaption,
                            color = c.inkTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            when (status) {
                AppUpdateStatus.Idle,
                AppUpdateStatus.UpToDate,
                AppUpdateStatus.Checking -> {
                    OutlinedButton(
                        onClick = onCheckForUpdates,
                        enabled = status !is AppUpdateStatus.Checking,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, c.outline),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = c.inkPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .pressScale()
                            .testTag("app_info_check_update_button")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.ArrowsClockwise,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.app_update_action_check),
                            style = t.buttonSm
                        )
                    }
                }

                is AppUpdateStatus.UpdateAvailable -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                    ) {
                        OutlinedButton(
                            onClick = onOpenGitHub,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, c.outline),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = c.inkPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .pressScale()
                                .testTag("app_info_github_button")
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Globe,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.app_update_action_github),
                                style = t.buttonSm,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = onDownloadUpdate,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.mint,
                                contentColor = c.onAccent
                            ),
                            modifier = Modifier
                                .weight(1.15f)
                                .heightIn(min = 48.dp)
                                .pressScale()
                                .testTag("app_info_download_update_button")
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.DownloadSimple,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.app_update_action_download),
                                style = t.buttonMd,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                is AppUpdateStatus.Downloading -> {
                    UpdateDownloadProgressSection(
                        bytesDownloaded = status.bytesDownloaded,
                        totalBytes = status.totalBytes,
                        onCancel = onCancelDownload,
                        cancelTestTag = "app_info_cancel_download_button"
                    )
                }

                is AppUpdateStatus.Verifying -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = c.mint,
                            trackColor = c.surfaceMuted,
                            strokeCap = StrokeCap.Round
                        )
                        Text(
                            text = stringResource(R.string.app_update_status_verifying),
                            style = t.caption5,
                            color = c.inkSecondary
                        )
                    }
                }

                is AppUpdateStatus.ReadyToInstall -> {
                    Text(
                        text = stringResource(R.string.app_update_saved_location, status.downloaded.displayPath),
                        style = t.monoCaption,
                        color = c.mintOnSoft
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                    ) {
                        OutlinedButton(
                            onClick = onOpenGitHub,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, c.outline),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = c.inkPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .pressScale()
                                .testTag("app_info_github_button")
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Globe,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.app_update_action_github),
                                style = t.buttonSm,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = onOpenInFiles,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.mint,
                                contentColor = c.onAccent
                            ),
                            modifier = Modifier
                                .weight(1.25f)
                                .heightIn(min = 48.dp)
                                .pressScale()
                                .testTag("app_info_open_files_button")
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.app_update_action_open_files),
                                style = t.buttonSm,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                is AppUpdateStatus.Error -> {
                    if (status.release != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            OutlinedButton(
                                onClick = onOpenGitHub,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, c.outline),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = c.inkPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .pressScale()
                                    .testTag("app_info_github_button")
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Globe,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.app_update_action_github),
                                    style = t.buttonSm,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Button(
                                onClick = onDownloadUpdate,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = c.mint,
                                    contentColor = c.onAccent
                                ),
                                modifier = Modifier
                                    .weight(1.15f)
                                    .heightIn(min = 48.dp)
                                    .pressScale()
                                    .testTag("app_info_download_update_button")
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.DownloadSimple,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.app_update_action_download),
                                    style = t.buttonMd,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = onCheckForUpdates,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, c.outline),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = c.inkPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .pressScale()
                                .testTag("app_info_check_update_button")
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.ArrowsClockwise,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.app_update_action_retry),
                                style = t.buttonSm
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clean Updates card rendered inside Settings -> App Info on F-Droid builds.
 * Performs no in-app update checks or APK downloads; links out to GitHub Releases and F-Droid.
 */
@Composable
fun FdroidUpdateInfoCard(
    onOpenGitHub: () -> Unit,
    onOpenFdroid: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("app_info_fdroid_update_card"),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = c.surface,
        border = BorderStroke(1.dp, c.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.s200),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(c.mintSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_stat_app_update),
                        contentDescription = null,
                        tint = c.mintOnSoft,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.app_update_card_title),
                        style = t.body3,
                        color = c.inkPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.app_update_fdroid_card_subtitle),
                        style = t.caption5,
                        color = c.inkSecondary
                    )
                }
            }

            Text(
                text = stringResource(R.string.app_update_fdroid_card_body),
                style = t.caption5,
                color = c.inkSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                OutlinedButton(
                    onClick = onOpenGitHub,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, c.outline),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = c.inkPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .pressScale()
                        .testTag("app_info_fdroid_github_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.Globe,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.app_update_action_github),
                        style = t.buttonSm,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = onOpenFdroid,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.mint,
                        contentColor = c.onAccent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .pressScale()
                        .testTag("app_info_fdroid_link_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.DownloadSimple,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.app_update_action_fdroid),
                        style = t.buttonMd,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * In-app Update Available popup shown on app launch whenever a newer stable release is detected.
 * Offers Download beside a direct GitHub release link, and transitions cleanly into GitHub +
 * Open in Files controls when complete so users install from their file manager.
 */
@Composable
fun AppUpdatePopupDialog(
    updateState: AppUpdateUiState,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenGitHub: () -> Unit = {},
    onOpenInFiles: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onDismiss: () -> Unit
) {
    val release = updateState.activeRelease ?: return
    val status = updateState.status
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = status !is AppUpdateStatus.Downloading)
    ) {
        Surface(
            shape = RoundedCornerShape(AppRadius.xxl),
            color = c.surface,
            border = BorderStroke(1.dp, c.outline),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .testTag("app_update_popup_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.s200),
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
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(c.mintSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_stat_app_update),
                                contentDescription = null,
                                tint = c.mintOnSoft,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.app_update_popup_title),
                                style = t.title2,
                                color = c.inkPrimary
                            )
                            val sizeSuffix = if (release.apkSizeBytes > 0L) {
                                " • ${AppUpdatePolicy.formatByteSize(release.apkSizeBytes)}"
                            } else {
                                ""
                            }
                            Text(
                                text = stringResource(
                                    R.string.app_update_popup_version_line,
                                    release.versionName,
                                    "${release.variant.shortLabel}$sizeSuffix"
                                ),
                                style = t.monoCaption,
                                color = c.mintOnSoft
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("update_popup_close_button")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.X,
                            contentDescription = stringResource(R.string.action_close),
                            tint = c.inkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (release.releaseNotes.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(AppSpacing.s100),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.app_update_whats_new_label),
                                style = t.caption4,
                                color = c.inkPrimary
                            )
                            Text(
                                text = release.releaseNotes,
                                style = t.caption5,
                                color = c.inkSecondary
                            )
                        }
                    }
                }

                when (status) {
                    is AppUpdateStatus.Downloading -> {
                        UpdateDownloadProgressSection(
                            bytesDownloaded = status.bytesDownloaded,
                            totalBytes = status.totalBytes,
                            onCancel = onCancelDownload,
                            cancelTestTag = "update_popup_cancel_button"
                        )
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_popup_hide_button")
                        ) {
                            Text(
                                text = stringResource(R.string.app_update_action_hide),
                                style = t.buttonSm,
                                color = c.inkSecondary
                            )
                        }
                    }

                    is AppUpdateStatus.Verifying -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape),
                                color = c.mint,
                                trackColor = c.surfaceMuted,
                                strokeCap = StrokeCap.Round
                            )
                            Text(
                                text = stringResource(R.string.app_update_status_verifying),
                                style = t.caption5,
                                color = c.inkSecondary
                            )
                        }
                    }

                    is AppUpdateStatus.ReadyToInstall -> {
                        Text(
                            text = stringResource(R.string.app_update_saved_location, status.downloaded.displayPath),
                            style = t.monoCaption,
                            color = c.mintOnSoft
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            OutlinedButton(
                                onClick = onOpenGitHub,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, c.outline),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = c.inkPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .pressScale()
                                    .testTag("update_popup_github_button")
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Globe,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.app_update_action_github),
                                    style = t.buttonSm,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Button(
                                onClick = onOpenInFiles,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = c.mint,
                                    contentColor = c.onAccent
                                ),
                                modifier = Modifier
                                    .weight(1.25f)
                                    .heightIn(min = 48.dp)
                                    .pressScale()
                                    .testTag("update_popup_open_files_button")
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.app_update_action_open_files),
                                    style = t.buttonSm,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    is AppUpdateStatus.Error -> {
                        Text(
                            text = status.message,
                            style = t.caption5,
                            color = c.destructive
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            OutlinedButton(
                                onClick = onOpenGitHub,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, c.outline),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = c.inkPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .pressScale()
                                    .testTag("update_popup_github_button")
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Globe,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.app_update_action_github),
                                    style = t.buttonSm,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = onDownload,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = c.mint,
                                    contentColor = c.onAccent
                                ),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .heightIn(min = 48.dp)
                                    .pressScale()
                                    .testTag("update_popup_download_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.app_update_action_retry),
                                    style = t.buttonSm,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            OutlinedButton(
                                onClick = onOpenGitHub,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, c.outline),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = c.inkPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .pressScale()
                                    .testTag("update_popup_github_button")
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Globe,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.app_update_action_github),
                                    style = t.buttonSm,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = onDownload,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = c.mint,
                                    contentColor = c.onAccent
                                ),
                                modifier = Modifier
                                    .weight(1.25f)
                                    .heightIn(min = 48.dp)
                                    .pressScale()
                                    .testTag("update_popup_download_button")
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.DownloadSimple,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.app_update_action_download),
                                    style = t.buttonSm,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        HorizontalDivider(color = c.outline)

                        TextButton(
                            onClick = onOpenAppInfo,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_popup_open_app_info_button")
                        ) {
                            Text(
                                text = stringResource(R.string.app_update_action_view_in_app_info),
                                style = t.caption4,
                                color = c.inkSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateDownloadProgressSection(
    bytesDownloaded: Long,
    totalBytes: Long,
    onCancel: () -> Unit,
    cancelTestTag: String
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val fraction = if (totalBytes > 0L) {
        (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (fraction != null) {
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = c.mint,
                trackColor = c.surfaceMuted,
                strokeCap = StrokeCap.Round
            )
        } else {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = c.mint,
                trackColor = c.surfaceMuted,
                strokeCap = StrokeCap.Round
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val sizeText = if (totalBytes > 0L) {
                val pct = ((fraction ?: 0f) * 100f).roundToInt()
                "${AppUpdatePolicy.formatByteSize(bytesDownloaded)} / ${AppUpdatePolicy.formatByteSize(totalBytes)} • $pct%"
            } else {
                AppUpdatePolicy.formatByteSize(bytesDownloaded)
            }
            Text(
                text = sizeText,
                style = t.monoCaption,
                color = c.inkSecondary
            )
            TextButton(
                onClick = onCancel,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(cancelTestTag)
            ) {
                Text(
                    text = stringResource(R.string.app_update_action_cancel),
                    style = t.buttonSm,
                    color = c.destructive
                )
            }
        }
    }
}
