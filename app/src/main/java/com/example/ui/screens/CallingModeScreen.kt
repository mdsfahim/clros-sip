package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.sip.AppCallingMode
import com.example.ui.theme.AppMotion
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.pressScale

/**
 * First-launch Calling Mode selector using flat non-pure surfaces, Manrope typography,
 * Phosphor geometric icons, nested radii, and weighted decelerating transitions.
 */
@Composable
fun CallingModeScreen(
    initialSelection: AppCallingMode = AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
    onContinue: (AppCallingMode) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedMode by remember {
        mutableStateOf(
            if (initialSelection == AppCallingMode.ONLY_SIP) {
                AppCallingMode.ONLY_SIP
            } else {
                AppCallingMode.DEFAULT_DIALER_PLUS_SIP
            }
        )
    }
    val isDefaultSelected = selectedMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s300),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s300, Alignment.CenterVertically)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = AppSpacing.s100)
            ) {
                Box(
                    modifier = Modifier
                        .size(AppSpacing.s600 + AppSpacing.s50)
                        .clip(RoundedCornerShape(AppRadius.xl))
                        .background(c.mint),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PhosphorIcons.PhoneFilled,
                        contentDescription = stringResource(R.string.app_name),
                        tint = c.onAccent,
                        modifier = Modifier.size(AppSpacing.s300)
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.s200))

                Text(
                    text = stringResource(R.string.calling_mode_title),
                    style = t.heading5,
                    color = c.inkPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(AppSpacing.s50))
                Text(
                    text = stringResource(R.string.calling_mode_subtitle),
                    style = t.body6,
                    color = c.inkSecondary,
                    textAlign = TextAlign.Center
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                CallingModeOptionCard(
                    title = stringResource(R.string.calling_mode_default_title),
                    subtitle = stringResource(R.string.calling_mode_default_desc),
                    icon = PhosphorIcons.Phone,
                    selected = isDefaultSelected,
                    onClick = { selectedMode = AppCallingMode.DEFAULT_DIALER_PLUS_SIP },
                    testTag = "mode_option_default_plus_sip"
                )

                CallingModeOptionCard(
                    title = stringResource(R.string.calling_mode_sip_only_title),
                    subtitle = stringResource(R.string.calling_mode_sip_only_desc),
                    icon = PhosphorIcons.Globe,
                    selected = !isDefaultSelected,
                    onClick = { selectedMode = AppCallingMode.ONLY_SIP },
                    testTag = "mode_option_only_sip"
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Button(
                    onClick = { onContinue(selectedMode) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = metrics.primaryButtonMinHeight)
                        .pressScale()
                        .testTag("calling_mode_continue_button"),
                    shape = RoundedCornerShape(AppRadius.xl),
                    contentPadding = PaddingValues(
                        horizontal = AppSpacing.s100,
                        vertical = AppSpacing.s75
                    ),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.mint,
                        contentColor = c.onAccent
                    )
                ) {
                    Text(
                        text = stringResource(
                            if (isDefaultSelected) R.string.calling_mode_cta_default
                            else R.string.calling_mode_cta_sip_only
                        ),
                        style = t.buttonSm
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.s100))

                Text(
                    text = stringResource(R.string.calling_mode_footer),
                    style = t.caption5,
                    color = c.inkTertiary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun CallingModeOptionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val innerIconRadius = AppRadius.nested(AppRadius.xxl, AppSpacing.s200)

    val borderColor by animateColorAsState(
        targetValue = if (selected) c.mint else c.outline,
        animationSpec = AppMotion.stateSpec(),
        label = "mode_card_border"
    )
    val iconContainerColor by animateColorAsState(
        targetValue = if (selected) c.mintSoft else c.surfaceMuted,
        animationSpec = AppMotion.stateSpec(),
        label = "mode_icon_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) c.mintOnSoft else c.inkSecondary,
        animationSpec = AppMotion.stateSpec(),
        label = "mode_icon_tint"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale()
            .clip(RoundedCornerShape(AppRadius.xxl))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = c.surface,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.s200),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(AppSpacing.s500)
                    .clip(RoundedCornerShape(innerIconRadius))
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(AppSpacing.s200))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = t.body1,
                    color = c.inkPrimary
                )
                Spacer(modifier = Modifier.height(AppSpacing.s25))
                Text(
                    text = subtitle,
                    style = t.caption5,
                    color = c.inkSecondary
                )
            }

            Spacer(modifier = Modifier.width(AppSpacing.s100))

            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (selected) c.mint else c.surface)
                    .border(
                        width = 1.5.dp,
                        color = if (selected) c.mint else c.outline,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = PhosphorIcons.Check,
                        contentDescription = "Selected",
                        tint = c.onAccent,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}
