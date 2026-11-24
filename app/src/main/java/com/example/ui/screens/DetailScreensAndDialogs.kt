package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ContactItem
import com.example.data.local.CallDirection
import com.example.data.local.CallLogEntity
import com.example.sip.SipAccountStatus
import com.example.sip.SipConnectionState
import com.example.sip.SipTransportProtocol
import com.example.ui.theme.BrandMint
import com.example.ui.theme.BrandMintOnSoft
import com.example.ui.theme.BrandMintSoft
import com.example.ui.theme.CallHangupRed
import com.example.ui.theme.FavoriteGold
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceLight
import com.example.ui.theme.SurfaceMuted
import com.example.ui.theme.SurfacePillNeutral
import com.example.ui.theme.SurfaceWhite
import com.example.ui.theme.avatarColorForName
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CallDetailsScreen(
    number: String,
    displayName: String?,
    logsForNumber: List<CallLogEntity>,
    onBack: () -> Unit,
    onCall: (String, String?) -> Unit,
    onSaveContact: (String) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val dateFormatter = remember { SimpleDateFormat("MM/dd/yy h:mm a", Locale.getDefault()) }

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
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("call_detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = InkPrimary
                    )
                }

                Row {
                    if (displayName.isNullOrBlank()) {
                        IconButton(
                            onClick = { onSaveContact(number) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("call_detail_save_contact")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Save to Contacts",
                                tint = InkPrimary
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            copyTextToClipboard(context, number)
                            onNotify("Number copied to clipboard")
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy number",
                            tint = InkPrimary
                        )
                    }
                }
            }

            // Avatar + Title + Action Circles
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .clip(CircleShape)
                        .background(
                            if (displayName.isNullOrBlank()) Color(0xFFD8D8DA)
                            else avatarColorForName(displayName)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (displayName.isNullOrBlank()) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(62.dp)
                        )
                    } else {
                        Text(
                            text = displayName.first().uppercase(),
                            color = Color.White,
                            fontSize = 38.sp,
                            fontWeight = FontWeight.Light
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = displayName?.takeIf { it.isNotBlank() } ?: number,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Normal,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!displayName.isNullOrBlank()) {
                    Text(
                        text = number,
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSecondary
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Audio Call / Message Action Row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(44.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DetailActionCircle(
                        icon = Icons.Rounded.Call,
                        label = stringResource(R.string.action_call),
                        enabled = true,
                        onClick = { onCall(number, displayName) },
                        testTag = "detail_action_call"
                    )
                    DetailActionCircle(
                        icon = Icons.AutoMirrored.Rounded.Message,
                        label = stringResource(R.string.action_message),
                        enabled = true,
                        onClick = { launchNativeSms(context, number, onNotify) },
                        testTag = "detail_action_message"
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp),
                color = SurfaceDivider
            )

            // Call History Section
            Text(
                text = "Call logs (${logsForNumber.size})",
                style = MaterialTheme.typography.labelLarge,
                color = InkSecondary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(logsForNumber, key = { it.id }) { log ->
                    val isMissed = log.callDirection == CallDirection.MISSED
                    val icon = when (log.callDirection) {
                        CallDirection.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade
                        CallDirection.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived
                        CallDirection.MISSED -> Icons.AutoMirrored.Rounded.CallMissed
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = dateFormatter.format(Date(log.timestampMillis)),
                                style = MaterialTheme.typography.bodyLarge,
                                color = InkPrimary
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (isMissed) CallHangupRed else InkTertiary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = log.number,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary
                                )
                            }
                        }
                        Text(
                            text = log.statusLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isMissed) CallHangupRed else InkSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ContactDetailsScreen(
    contact: ContactItem,
    onBack: () -> Unit,
    onCall: (String, String?) -> Unit,
    onToggleFavorite: (ContactItem) -> Unit,
    onDeleteLocal: (ContactItem) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val avatarColor = remember(contact.name) { avatarColorForName(contact.name) }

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("contact_detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = InkPrimary
                    )
                }

                Row {
                    if (!contact.isDeviceContact) {
                        IconButton(
                            onClick = { onToggleFavorite(contact) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("contact_detail_favorite_button")
                        ) {
                            Icon(
                                imageVector = if (contact.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = "Toggle favorite",
                                tint = if (contact.isFavorite) FavoriteGold else InkPrimary
                            )
                        }
                        IconButton(
                            onClick = { onDeleteLocal(contact) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("contact_detail_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete contact",
                                tint = CallHangupRed
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(CircleShape)
                        .background(avatarColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = contact.name.trim().firstOrNull()?.uppercase() ?: "?",
                        color = Color.White,
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Light
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = contact.name,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Normal,
                    color = InkPrimary
                )

                Spacer(modifier = Modifier.height(22.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(44.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DetailActionCircle(
                        icon = Icons.Rounded.Call,
                        label = stringResource(R.string.action_call),
                        enabled = true,
                        onClick = { onCall(contact.phoneNumber, contact.name) },
                        testTag = "contact_action_call"
                    )
                    DetailActionCircle(
                        icon = Icons.AutoMirrored.Rounded.Message,
                        label = stringResource(R.string.action_message),
                        enabled = true,
                        onClick = { launchNativeSms(context, contact.phoneNumber, onNotify) },
                        testTag = "contact_action_message"
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp),
                color = SurfaceDivider
            )

            // Phone Number Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onCall(contact.phoneNumber, contact.name) }
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = null,
                        tint = BrandMint
                    )
                    Column {
                        Text(
                            text = contact.phoneNumber,
                            style = MaterialTheme.typography.titleMedium,
                            color = InkPrimary
                        )
                        Text(
                            text = if (contact.isDeviceContact) "Device Contact • Bangla Call SIP" else "Local Contact • Bangla Call SIP",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(SurfacePillNeutral)
                        .clickable { launchNativeSms(context, contact.phoneNumber, onNotify) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Message,
                        contentDescription = "Send SMS",
                        tint = InkPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailActionCircle(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(4.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(if (enabled) SurfacePillNeutral else SurfaceMuted),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) InkPrimary else InkTertiary,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (enabled) InkSecondary else InkTertiary
        )
    }
}

@Composable
fun AccountInfoDialog(
    accountStatus: SipAccountStatus,
    onSelectTransport: (SipTransportProtocol) -> Unit,
    onReRegister: () -> Unit,
    onDismiss: () -> Unit
) {
    val statusColor = when (accountStatus.state) {
        SipConnectionState.REGISTERED -> StatusGreen
        SipConnectionState.CONNECTING -> StatusAmber
        SipConnectionState.OFFLINE, SipConnectionState.ERROR -> StatusRed
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceWhite,
        shape = RoundedCornerShape(26.dp),
        title = {
            Text(
                text = stringResource(R.string.menu_account_info),
                style = MaterialTheme.typography.titleLarge,
                color = InkPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AccountInfoRow("Provider", accountStatus.providerName)
                AccountInfoRow("SIP Username", accountStatus.username.ifBlank { "—" })
                AccountInfoRow("SIP Server", accountStatus.domain)
                AccountInfoRow("Status", accountStatus.statusMessage, valueColor = statusColor)

                HorizontalDivider(color = SurfaceDivider)

                Text(
                    text = "SIP Transport (Port 5060)",
                    style = MaterialTheme.typography.labelMedium,
                    color = InkSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SipTransportProtocol.entries.forEach { protocol ->
                        val selected = accountStatus.transport == protocol
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectTransport(protocol) }
                                .testTag("account_dialog_transport_${protocol.name.lowercase()}"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) BrandMintSoft else SurfaceMuted,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) BrandMint else Color.Transparent
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = protocol.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) BrandMintOnSoft else InkSecondary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onReRegister()
                    onDismiss()
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = BrandMint)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.menu_re_register))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = InkSecondary)
            }
        }
    )
}

@Composable
private fun AccountInfoRow(
    label: String,
    value: String,
    valueColor: Color = InkPrimary
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = InkSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = valueColor
        )
    }
}

@Composable
fun AddContactDialog(
    initialPhone: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember(initialPhone) { mutableStateOf(initialPhone) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceWhite,
        shape = RoundedCornerShape(26.dp),
        title = {
            Text(
                text = "New Contact",
                style = MaterialTheme.typography.titleLarge,
                color = InkPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandMint,
                        focusedLabelColor = BrandMintOnSoft
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_contact_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone / SIP Number") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandMint,
                        focusedLabelColor = BrandMintOnSoft
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_contact_phone_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, phone) },
                enabled = name.isNotBlank() && phone.isNotBlank(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = BrandMint),
                modifier = Modifier.testTag("add_contact_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = InkSecondary)
            }
        }
    )
}

private fun copyTextToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Phone number", text))
}

private fun launchNativeSms(context: Context, number: String, onNotify: (String) -> Unit) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}"))
    runCatching {
        context.startActivity(intent)
    }.onFailure {
        onNotify("No SMS app available on this device")
    }
}
