package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.sip.AppCallingMode
import com.example.ui.theme.BrandMint
import com.example.ui.theme.BrandMintSoft
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.SurfaceLight
import com.example.ui.theme.SurfaceMuted
import com.example.ui.theme.SurfaceWhite

private val ModeAccentGreen = Color(0xFF28C76F)

/**
 * First-launch Calling Mode selector matching Dialer_Mode_Selection_Compact.html:
 * Lets the user choose between "Default Dialer + SIP Account" (SIM + SIP calling)
 * or "Only SIP Account" (SIP calling only, keeping the system dialer).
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
    val metrics = LocalAppDisplayMetrics.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceLight)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = metrics.horizontalGutter, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically)
        ) {
            // Compact Top Header
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .shadow(6.dp, RoundedCornerShape(16.dp), ambientColor = ModeAccentGreen, spotColor = ModeAccentGreen)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ModeAccentGreen),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = stringResource(R.string.app_name),
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = stringResource(R.string.calling_mode_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.calling_mode_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 13.sp,
                    color = InkSecondary,
                    textAlign = TextAlign.Center
                )
            }

            // Compact Mode Cards
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CallingModeOptionCard(
                    title = stringResource(R.string.calling_mode_default_title),
                    subtitle = stringResource(R.string.calling_mode_default_desc),
                    icon = Icons.Rounded.Call,
                    selected = isDefaultSelected,
                    onClick = { selectedMode = AppCallingMode.DEFAULT_DIALER_PLUS_SIP },
                    testTag = "mode_option_default_plus_sip"
                )

                CallingModeOptionCard(
                    title = stringResource(R.string.calling_mode_sip_only_title),
                    subtitle = stringResource(R.string.calling_mode_sip_only_desc),
                    icon = Icons.Rounded.Public,
                    selected = !isDefaultSelected,
                    onClick = { selectedMode = AppCallingMode.ONLY_SIP },
                    testTag = "mode_option_only_sip"
                )
            }

            // Bottom Action CTA
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Button(
                    onClick = { onContinue(selectedMode) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = metrics.primaryButtonMinHeight)
                        .testTag("calling_mode_continue_button"),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ModeAccentGreen,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = stringResource(
                            if (isDefaultSelected) R.string.calling_mode_cta_default
                            else R.string.calling_mode_cta_sip_only
                        ),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.calling_mode_footer),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.5.sp,
                    color = InkTertiary,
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
    val borderColor by animateColorAsState(
        targetValue = if (selected) ModeAccentGreen else Color(0xFFE2E8F0),
        label = "mode_card_border"
    )
    val iconContainerColor by animateColorAsState(
        targetValue = if (selected) BrandMintSoft else SurfaceMuted,
        label = "mode_icon_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) ModeAccentGreen else Color(0xFF6E6E73),
        label = "mode_icon_tint"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        color = SurfaceWhite,
        border = BorderStroke(2.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(21.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkPrimary,
                    lineHeight = 20.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = InkSecondary,
                    lineHeight = 16.sp
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (selected) ModeAccentGreen else SurfaceWhite)
                    .border(
                        width = 2.dp,
                        color = if (selected) ModeAccentGreen else Color(0xFFD1D1D6),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}
