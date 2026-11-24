package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import com.example.ui.LoginUiState
import com.example.ui.theme.BrandMintOnSoft
import com.example.ui.theme.CallHangupRed
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceLight
import com.example.ui.theme.SurfaceMuted
import com.example.ui.theme.SurfaceWhite

private val LoginAccentGreen = Color(0xFF28C76F)

/**
 * Compact Login SIP Account screen matching Login_SIP_Account_CLros.html:
 * Editable SIP Server, optional Account Name, Username, Auth Secret with visibility toggle,
 * Remember account switch, and UDP 5060 Sign In action.
 */
@Composable
fun LoginScreen(
    state: LoginUiState,
    onServerChange: (String) -> Unit,
    onAccountNameChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onRememberMeChange: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    onSwitchToDefaultDialer: () -> Unit,
    modifier: Modifier = Modifier
) {
    var passwordVisible by remember { mutableStateOf(false) }
    val metrics = LocalAppDisplayMetrics.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceLight)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = metrics.horizontalGutter, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            // Minimal Brand Header
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .shadow(6.dp, RoundedCornerShape(16.dp), ambientColor = LoginAccentGreen, spotColor = LoginAccentGreen)
                    .clip(RoundedCornerShape(16.dp))
                    .background(LoginAccentGreen),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = stringResource(R.string.app_name),
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Login SIP Account",
                style = MaterialTheme.typography.titleLarge,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = InkPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${stringResource(R.string.app_name)} • ${stringResource(R.string.provider_subtitle)}",
                style = MaterialTheme.typography.bodySmall,
                fontSize = 12.5.sp,
                color = InkSecondary
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Compact Login Card (UDP 5060 Only)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = SurfaceWhite,
                border = BorderStroke(1.dp, SurfaceDivider.copy(alpha = 0.85f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(13.dp)
                ) {
                    // 1. SIP Server Input
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = stringResource(R.string.sip_server_label),
                            style = MaterialTheme.typography.labelMedium,
                            fontSize = 12.sp,
                            color = Color(0xFF6E6E73)
                        )
                        OutlinedTextField(
                            value = state.serverDomain,
                            onValueChange = onServerChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sip_server_input"),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.sip_server_placeholder),
                                    color = InkTertiary
                                )
                            },
                            singleLine = true,
                            isError = state.serverError != null,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = SurfaceWhite,
                                unfocusedContainerColor = SurfaceMuted,
                                focusedBorderColor = LoginAccentGreen,
                                unfocusedBorderColor = Color.Transparent,
                                errorBorderColor = CallHangupRed,
                                focusedTextColor = InkPrimary,
                                unfocusedTextColor = InkPrimary
                            )
                        )
                        if (state.serverError != null) {
                            Text(
                                text = state.serverError,
                                style = MaterialTheme.typography.bodySmall,
                                color = CallHangupRed,
                                modifier = Modifier
                                    .padding(start = 4.dp)
                                    .testTag("sip_server_error")
                            )
                        }
                    }

                    // 2. Optional Account Name Field
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Account Name (Optional)",
                                style = MaterialTheme.typography.labelMedium,
                                fontSize = 12.sp,
                                color = Color(0xFF6E6E73)
                            )
                            Text(
                                text = "Default: last 3 digits",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.5.sp,
                                color = InkTertiary
                            )
                        }
                        OutlinedTextField(
                            value = state.accountName,
                            onValueChange = onAccountNameChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sip_account_name_input"),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.sip_account_name_placeholder),
                                    color = InkTertiary
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = SurfaceWhite,
                                unfocusedContainerColor = SurfaceMuted,
                                focusedBorderColor = LoginAccentGreen,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = InkPrimary,
                                unfocusedTextColor = InkPrimary
                            )
                        )
                    }

                    // 3. Username Input
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = stringResource(R.string.sip_username_label),
                            style = MaterialTheme.typography.labelMedium,
                            fontSize = 12.sp,
                            color = Color(0xFF6E6E73)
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
                                keyboardType = KeyboardType.Phone,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = SurfaceWhite,
                                unfocusedContainerColor = SurfaceMuted,
                                focusedBorderColor = LoginAccentGreen,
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

                    // 4. Auth Secret Input with Visibility Toggle
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = stringResource(R.string.sip_password_label),
                            style = MaterialTheme.typography.labelMedium,
                            fontSize = 12.sp,
                            color = Color(0xFF6E6E73)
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
                                            "Hide auth secret"
                                        } else {
                                            "Show auth secret"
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
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = SurfaceWhite,
                                unfocusedContainerColor = SurfaceMuted,
                                focusedBorderColor = LoginAccentGreen,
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

                    // 5. Remember Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.sip_remember_me),
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 13.sp,
                            color = Color(0xFF3A3A3C)
                        )
                        Switch(
                            checked = state.rememberMe,
                            onCheckedChange = onRememberMeChange,
                            modifier = Modifier.testTag("remember_me_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = LoginAccentGreen,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = Color(0xFFD6D8DE),
                                uncheckedBorderColor = Color.Transparent
                            )
                        )
                    }

                    // 6. Primary Sign In Button
                    Button(
                        onClick = onSubmit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = metrics.primaryButtonMinHeight)
                            .testTag("sip_login_button"),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LoginAccentGreen,
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.sip_sign_in_button),
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            TextButton(
                onClick = onSwitchToDefaultDialer,
                modifier = Modifier.testTag("login_switch_to_default_mode_button")
            ) {
                Text(
                    text = "Use as Default Dialer + SIP instead",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = BrandMintOnSoft
                )
            }

            Spacer(modifier = Modifier.weight(1f, fill = true))
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.sip_footer_note),
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.5.sp,
                color = InkTertiary,
                textAlign = TextAlign.Center
            )
        }
    }
}
