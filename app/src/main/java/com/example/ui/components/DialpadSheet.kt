package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Voicemail
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.BrandMint
import com.example.ui.theme.BrandMintOnSoft
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.PlusJakartaSansFamily
import com.example.ui.theme.SurfaceWhite

private data class DialKeySpec(
    val primary: Char,
    val subLabel: String,
    val longPressChar: Char? = null
)

private val DialpadRows = listOf(
    listOf(
        DialKeySpec('1', ""),
        DialKeySpec('2', "ABC"),
        DialKeySpec('3', "DEF")
    ),
    listOf(
        DialKeySpec('4', "GHI"),
        DialKeySpec('5', "JKL"),
        DialKeySpec('6', "MNO")
    ),
    listOf(
        DialKeySpec('7', "PQRS"),
        DialKeySpec('8', "TUV"),
        DialKeySpec('9', "WXYZ")
    ),
    listOf(
        DialKeySpec('*', ","),
        DialKeySpec('0', "+", longPressChar = '+'),
        DialKeySpec('#', ";")
    )
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DialpadSheet(
    dialedNumber: String,
    matchedContactLabel: String?,
    onDigitPress: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
    onCallClick: () -> Unit,
    onCollapseClick: () -> Unit,
    onSaveNumberClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(20.dp, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = SurfaceWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Drag Handle Pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onCollapseClick)
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFD8D8DC))
                )
            }

            // Expandable Dialed Number Preview
            AnimatedVisibility(
                visible = dialedNumber.isNotEmpty(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onSaveNumberClick(dialedNumber) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("dialpad_add_contact_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.add_contact),
                                tint = BrandMint
                            )
                        }

                        Text(
                            text = dialedNumber,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialpad_number_display"),
                            textAlign = TextAlign.Center,
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = if (dialedNumber.length > 13) 22.sp else 30.sp,
                            fontWeight = FontWeight.Normal,
                            color = InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.size(48.dp))
                    }

                    if (!matchedContactLabel.isNullOrBlank()) {
                        Text(
                            text = matchedContactLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = BrandMintOnSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 3x4 T9 Keypad Grid
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DialpadRows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        row.forEach { key ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(62.dp)
                                    .padding(horizontal = 6.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .combinedClickable(
                                        onClick = { onDigitPress(key.primary) },
                                        onLongClick = {
                                            key.longPressChar?.let { onDigitPress(it) }
                                        }
                                    )
                                    .testTag("dial_key_${key.primary}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = key.primary.toString(),
                                        fontFamily = PlusJakartaSansFamily,
                                        fontSize = 29.sp,
                                        lineHeight = 32.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = InkPrimary
                                    )
                                    if (key.primary == '1') {
                                        Icon(
                                            imageVector = Icons.Rounded.Voicemail,
                                            contentDescription = "Voicemail",
                                            tint = InkTertiary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    } else {
                                        Text(
                                            text = key.subLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 10.sp,
                                            letterSpacing = 1.2.sp,
                                            color = InkTertiary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Bottom Action Row: Collapse | Single Green Bangla Call Button | Backspace
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconButton(
                    onClick = onCollapseClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("dialpad_collapse_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Dialpad,
                        contentDescription = "Hide dialpad",
                        tint = InkPrimary
                    )
                }

                // Confirmed Single Mint-Green Bangla Call Button
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .shadow(
                            elevation = 8.dp,
                            shape = RoundedCornerShape(18.dp),
                            ambientColor = BrandMint,
                            spotColor = BrandMint
                        )
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onCallClick)
                        .testTag("dialpad_call_button"),
                    shape = RoundedCornerShape(18.dp),
                    color = BrandMint
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.provider_name),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .combinedClickable(
                            onClick = onBackspace,
                            onLongClick = onClearAll
                        )
                        .testTag("dialpad_backspace_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                        contentDescription = "Delete digit",
                        tint = if (dialedNumber.isNotEmpty()) InkSecondary else Color(0xFFD0D0D6),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
