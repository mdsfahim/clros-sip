package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.sip.SIP_DEFAULT_DOMAIN
import com.example.sip.SIP_PROVIDER_NAME
import com.example.sip.SipTransportProtocol
import com.example.ui.LoginUiState
import com.example.ui.theme.BrandMint
import com.example.ui.theme.BrandMintOnSoft
import com.example.ui.theme.BrandMintSoft
import com.example.ui.theme.CallHangupRed
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceLight
import com.example.ui.theme.SurfaceMuted
import com.example.ui.theme.SurfaceWhite

@Composable
fun LoginScreen(
    state: LoginUiState,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onTransportSelect: (SipTransportProtocol) -> Unit,
    onRememberMeChange: (Boolean) -> Unit,
    onFillSample: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    var passwordVisible by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFFF3FBF7), SurfaceLight, SurfaceLight)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // Mint ColorOS Brand Badge
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .shadow(
                        elevation = 16.dp,
                        shape = RoundedCornerShape(24.dp),
                        ambientColor = BrandMint,
                        spotColor = BrandMint
                    )
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF2CE294), BrandMint, Color(0xFF1BB371))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = stringResource(R.string.provider_name),
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.provider_name),
                style = MaterialTheme.typography.headlineMedium,
                color = InkPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${stringResource(R.string.app_name)} • ${stringResource(R.string.provider_subtitle)}",
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Main Login Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = SurfaceWhite,
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, SurfaceDivider.copy(alpha = 0.8f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Provider Locked Banner
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.sip_provider_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = InkSecondary
                            )
                            Surface(
                                shape = CircleShape,
                                color = BrandMintSoft
                            ) {
                                Text(
                                    text = stringResource(R.string.sip_provider_default_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = BrandMintOnSoft,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = SurfaceMuted,
                            border = BorderStroke(1.dp, SurfaceDivider)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "$SIP_DEFAULT_DOMAIN — $SIP_PROVIDER_NAME",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = InkPrimary
                                    )
                                    Text(
                                        text = "Server: $SIP_DEFAULT_DOMAIN • ${state.transport.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSecondary
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = "Verified SIP provider",
                                    tint = BrandMint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // UDP / TCP 5060 Transport Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SipTransportProtocol.entries.forEach { protocol ->
                            val selected = state.transport == protocol
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onTransportSelect(protocol) }
                                    .testTag("transport_${protocol.name.lowercase()}"),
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
                                        fontSize = 13.sp,
                                        color = if (selected) BrandMintOnSoft else InkSecondary
                                    )
                                }
                            }
                        }
                    }

                    // 11-Digit Username Input
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.sip_username_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = InkSecondary
                        )
                        OutlinedTextField(
                            value = state.username,
                            onValueChange = onUsernameChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sip_username_input"),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.sip_username_placeholder),
                                    color = InkTertiary
                                )
                            },
                            singleLine = true,
                            isError = state.usernameError != null,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = SurfaceWhite,
                                unfocusedContainerColor = SurfaceMuted,
                                focusedBorderColor = BrandMint,
                                unfocusedBorderColor = Color.Transparent,
                                errorBorderColor = CallHangupRed,
                                focusedTextColor = InkPrimary,
                                unfocusedTextColor = InkPrimary
                            )
                        )
                        if (state.usernameError != null) {
                            Text(
                                text = state.usernameError,
                                style = MaterialTheme.typography.bodySmall,
                                color = CallHangupRed,
                                modifier = Modifier
                                    .padding(start = 4.dp)
                                    .testTag("sip_username_error")
                            )
                        }
                    }

                    // SIP Password Input with Visibility Toggle
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.sip_password_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = InkSecondary
                        )
                        OutlinedTextField(
                            value = state.password,
                            onValueChange = onPasswordChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sip_password_input"),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.sip_password_placeholder),
                                    color = InkTertiary
                                )
                            },
                            singleLine = true,
                            isError = state.passwordError != null,
                            visualTransformation = if (passwordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { passwordVisible = !passwordVisible },
                                    modifier = Modifier.testTag("toggle_password_visibility")
                                ) {
                                    Icon(
                                        imageVector = if (passwordVisible) {
                                            Icons.Rounded.VisibilityOff
                                        } else {
                                            Icons.Rounded.Visibility
                                        },
                                        contentDescription = if (passwordVisible) {
                                            "Hide password"
                                        } else {
                                            "Show password"
                                        },
                                        tint = InkSecondary
                                    )
                                }
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = SurfaceWhite,
                                unfocusedContainerColor = SurfaceMuted,
                                focusedBorderColor = BrandMint,
                                unfocusedBorderColor = Color.Transparent,
                                errorBorderColor = CallHangupRed,
                                focusedTextColor = InkPrimary,
                                unfocusedTextColor = InkPrimary
                            )
                        )
                        if (state.passwordError != null) {
                            Text(
                                text = state.passwordError,
                                style = MaterialTheme.typography.bodySmall,
                                color = CallHangupRed,
                                modifier = Modifier
                                    .padding(start = 4.dp)
                                    .testTag("sip_password_error")
                            )
                        }
                    }

                    // Remember Me Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.sip_remember_me),
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkPrimary
                        )
                        Switch(
                            checked = state.rememberMe,
                            onCheckedChange = onRememberMeChange,
                            modifier = Modifier.testTag("remember_me_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = BrandMint,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = Color(0xFFD6D8DE),
                                uncheckedBorderColor = Color.Transparent
                            )
                        )
                    }

                    // Primary Sign In Button
                    Button(
                        onClick = onSubmit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("sip_login_button"),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrandMint,
                            contentColor = Color.White
                        ),
                        elevation = ButtonDefaults.buttonElevation(
                            defaultElevation = 4.dp,
                            pressedElevation = 1.dp
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.sip_sign_in_button),
                            style = MaterialTheme.typography.labelLarge,
                            fontSize = 15.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Quick Sample Fill Helper Button
            TextButton(
                onClick = onFillSample,
                modifier = Modifier.testTag("fill_sample_button")
            ) {
                Text(
                    text = stringResource(R.string.sip_fill_sample),
                    style = MaterialTheme.typography.labelLarge,
                    color = BrandMintOnSoft
                )
            }

            Spacer(modifier = Modifier.weight(1f, fill = true))
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.sip_footer_note),
                style = MaterialTheme.typography.bodySmall,
                color = InkTertiary,
                textAlign = TextAlign.Center
            )
        }
    }
}
