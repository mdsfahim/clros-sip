package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.RecordingPlaybackState
import com.example.data.local.CallDirection
import com.example.data.local.CallRecordingEntity
import com.example.ui.theme.BrandMint
import com.example.ui.theme.BrandMintOnSoft
import com.example.ui.theme.BrandMintSoft
import com.example.ui.theme.CallHangupRed
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.StatusRedBg
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceLight
import com.example.ui.theme.SurfaceMuted
import com.example.ui.theme.SurfaceWhite
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CallRecordingScreen(
    autoRecordEnabled: Boolean,
    recordings: List<CallRecordingEntity>,
    playbackState: RecordingPlaybackState,
    onBack: () -> Unit,
    onToggleAutoRecord: (Boolean) -> Unit,
    onTogglePlay: (CallRecordingEntity) -> Unit,
    onSeek: (Int) -> Unit,
    onDeleteRecording: (CallRecordingEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val dateFormatter = remember { SimpleDateFormat("MMM dd, h:mm a", Locale.getDefault()) }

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
            // Top Bar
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
                            .testTag("call_recording_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = InkPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.settings_call_recording),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = InkPrimary
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = StatusRedBg,
                    modifier = Modifier.padding(end = 12.dp)
                ) {
                    Text(
                        text = "${recordings.size} saved",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = CallHangupRed,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Auto-Record Master Switch Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                shape = RoundedCornerShape(22.dp),
                color = SurfaceWhite,
                shadowElevation = 1.dp,
                border = BorderStroke(1.dp, SurfaceDivider)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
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
                                .clip(RoundedCornerShape(14.dp))
                                .background(StatusRedBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FiberManualRecord,
                                contentDescription = null,
                                tint = CallHangupRed,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Auto-Record All Calls",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = InkPrimary
                            )
                            Text(
                                text = "Automatically record both sides of every incoming & outgoing SIP call",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = autoRecordEnabled,
                        onCheckedChange = onToggleAutoRecord,
                        modifier = Modifier.testTag("auto_record_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = BrandMint,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Color(0xFFD6D8DE),
                            uncheckedBorderColor = Color.Transparent
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (recordings.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp, vertical = 48.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(top = 36.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(SurfaceMuted),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = InkSecondary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.empty_recordings_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = InkPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.empty_recordings_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(recordings, key = { it.id }) { rec ->
                        val isActive = playbackState.activeRecordingId == rec.id
                        val isPlaying = isActive && playbackState.isPlaying
                        val title = rec.callerName?.takeIf { it.isNotBlank() } ?: rec.callerNumber
                        val dirIcon = if (rec.callDirection == CallDirection.INCOMING) {
                            Icons.AutoMirrored.Rounded.CallReceived
                        } else {
                            Icons.AutoMirrored.Rounded.CallMade
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("recording_card_${rec.id}"),
                            shape = RoundedCornerShape(22.dp),
                            color = SurfaceWhite,
                            shadowElevation = if (isActive) 3.dp else 1.dp,
                            border = BorderStroke(
                                width = if (isActive) 1.5.dp else 1.dp,
                                color = if (isActive) BrandMint else SurfaceDivider
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Play / Pause Circular Button
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(if (isPlaying) BrandMint else BrandMintSoft)
                                            .clickable { onTogglePlay(rec) }
                                            .testTag("recording_play_${rec.id}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isPlaying) "Pause recording" else "Play recording",
                                            tint = if (isPlaying) Color.White else BrandMintOnSoft,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = dirIcon,
                                                contentDescription = null,
                                                tint = InkTertiary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = BrandMintSoft
                                            ) {
                                                Text(
                                                    text = "${rec.accountSlot} ${rec.accountLabel}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = BrandMintOnSoft,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                            Text(
                                                text = dateFormatter.format(Date(rec.createdAtMillis)),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = InkSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "${formatSeconds(rec.durationSeconds)} • ${formatFileSize(rec.fileSizeBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = InkTertiary
                                        )
                                    }

                                    IconButton(
                                        onClick = { onDeleteRecording(rec) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("recording_delete_${rec.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete recording",
                                            tint = CallHangupRed,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }

                                // Expandable In-App Audio Scrubber when active
                                if (isActive) {
                                    val durationMs = playbackState.durationMs.coerceAtLeast(1)
                                    val posMs = playbackState.positionMs.coerceIn(0, durationMs)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Slider(
                                        value = posMs.toFloat(),
                                        onValueChange = { onSeek(it.toInt()) },
                                        valueRange = 0f..durationMs.toFloat(),
                                        colors = SliderDefaults.colors(
                                            thumbColor = BrandMint,
                                            activeTrackColor = BrandMint,
                                            inactiveTrackColor = SurfaceDivider
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("recording_slider_${rec.id}")
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = formatMillis(posMs),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BrandMintOnSoft,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = formatMillis(durationMs),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = InkSecondary
                                        )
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

private fun formatSeconds(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    return "%02d:%02d".format(safe / 60, safe % 60)
}

private fun formatMillis(ms: Int): String = formatSeconds(ms / 1000)

private fun formatFileSize(bytes: Long): String {
    return when {
        bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
        bytes >= 1024L -> "${bytes / 1024L} KB"
        else -> "$bytes B"
    }
}
