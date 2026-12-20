package com.clros.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.clros.BuildConfig
import com.clros.R
import com.clros.ui.components.openTelegramSupportLink
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.pressScale
import com.clros.update.AppUpdateUiState

/**
 * Dedicated App Info screen launched from Settings.
 * Displays App Name, Version, installed APK architecture, GitHub Release Update controls
 * (Check, Download, GitHub link, Open in Files), Developer info, and Telegram support contact.
 */
@Composable
fun AppInfoScreen(
    updateState: AppUpdateUiState = AppUpdateUiState(installedVersion = BuildConfig.VERSION_NAME),
    onCheckForUpdates: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    onCancelDownload: () -> Unit = {},
    onOpenGitHub: () -> Unit = {},
    onOpenFdroid: () -> Unit = {},
    onOpenInFiles: () -> Unit = {},
    onBack: () -> Unit,
    onNotify: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val context = LocalContext.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
            .testTag("app_info_screen")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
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
                        .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s100),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .pressScale()
                            .testTag("app_info_back_button")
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
                        text = stringResource(R.string.app_info_title),
                        style = t.heading6,
                        color = c.inkPrimary
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s100),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s200)
                ) {
                    // App identity hero card (App Icon + App Name + Version + Installed Architecture)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_info_identity_card"),
                        shape = RoundedCornerShape(AppRadius.xxl),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.s300, vertical = AppSpacing.s300),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(RoundedCornerShape(22.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_launcher_background),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Image(
                                    painter = painterResource(R.drawable.ic_launcher_foreground),
                                    contentDescription = stringResource(R.string.app_name),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .scale(1.42f)
                                )
                            }

                            Text(
                                text = stringResource(R.string.app_name),
                                style = t.heading5,
                                color = c.inkPrimary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("app_info_name_text")
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = c.surfaceMuted,
                                    border = BorderStroke(1.dp, c.outline),
                                    modifier = Modifier.testTag("app_info_version_pill")
                                ) {
                                    Text(
                                        text = stringResource(R.string.app_info_version_format, BuildConfig.VERSION_NAME),
                                        style = t.monoCaption,
                                        color = c.inkSecondary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = c.surfaceMuted,
                                    border = BorderStroke(1.dp, c.outline),
                                    modifier = Modifier.testTag("app_info_variant_pill")
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.app_update_variant_pill,
                                            updateState.installedVariant.shortLabel
                                        ),
                                        style = t.monoCaption,
                                        color = c.inkSecondary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Updates card: F-Droid build links to GitHub & F-Droid; standard build includes GitHub updater
                    if (BuildConfig.FDROID_BUILD) {
                        FdroidUpdateInfoCard(
                            onOpenGitHub = onOpenGitHub,
                            onOpenFdroid = onOpenFdroid
                        )
                    } else {
                        AppUpdateInfoCard(
                            updateState = updateState,
                            onCheckForUpdates = onCheckForUpdates,
                            onDownloadUpdate = onDownloadUpdate,
                            onCancelDownload = onCancelDownload,
                            onOpenGitHub = onOpenGitHub,
                            onOpenInFiles = onOpenInFiles
                        )
                    }

                    // Developer info & Contact card
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_info_developer_card"),
                        shape = RoundedCornerShape(AppRadius.xxl),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.s200),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s200)
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.app_info_developer_label),
                                    style = t.caption5,
                                    color = c.inkSecondary
                                )
                                Text(
                                    text = stringResource(R.string.settings_developer_credit_name),
                                    style = t.body3,
                                    color = c.inkPrimary,
                                    modifier = Modifier.testTag("app_info_developer_name")
                                )
                            }

                            HorizontalDivider(color = c.outline)

                            Button(
                                onClick = { openTelegramSupportLink(context, onNotify) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = c.mint,
                                    contentColor = c.onAccent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .pressScale()
                                    .testTag("app_info_contact_button")
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.TelegramLogo,
                                    contentDescription = stringResource(R.string.settings_developer_telegram_cd),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.s75))
                                Text(
                                    text = stringResource(R.string.app_info_contact_button),
                                    style = t.buttonMd
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.s200))
                }
            }
        }
    }
}
