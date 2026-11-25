package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.LoginUiState
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.pressScale

/**
 * Login SIP Account screen using flat non-pure surfaces, Manrope + Geist Mono typography,
 * Phosphor geometric icons, strict nested radii, and adaptive Light/Dark tokens.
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
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val innerFieldRadius = AppRadius.nested(AppRadius.xxl, AppSpacing.s200)

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = c.surface,
        unfocusedContainerColor = c.surfaceMuted,
        focusedBorderColor = c.mint,
        unfocusedBorderColor = c.outline,
        errorBorderColor = c.destructive,
        focusedTextColor = c.inkPrimary,
        unfocusedTextColor = c.inkPrimary,
        cursorColor = c.mint
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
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
                .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s300),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(AppSpacing.s75))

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
                text = "Sign in to SIP account",
                style = t.heading5,
                color = c.inkPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(AppSpacing.s50))
            Text(
                text = "${stringResource(R.string.app_name)} · ${stringResource(R.string.provider_subtitle)}",
                style = t.caption2,
                color = c.inkSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(AppSpacing.s300))

            Surface(
                modifier = Modifier.fillMaxWidth(),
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
                    // 1. SIP Server Input
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)) {
                        Text(
                            text = stringResource(R.string.sip_server_label),
                            style = t.caption4,
                            color = c.inkSecondary
                        )
                        OutlinedTextField(
                            value = state.serverDomain,
                            onValueChange = onServerChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sip_server_input"),
                            textStyle = t.monoBodySm,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.sip_server_placeholder),
                                    style = t.monoBodySm,
                                    color = c.inkTertiary
                                )
                            },
                            singleLine = true,
                            isError = state.serverError != null,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(innerFieldRadius),
                            colors = fieldColors
                        )
                        if (state.serverError != null) {
                            Text(
                                text = state.serverError,
                                style = t.caption5,
                                color = c.destructive,
                                modifier = Modifier
                                    .padding(start = AppSpacing.s50)
                                    .testTag("sip_server_error")
                            )
                        }
                    }

                    // 2. Optional Account Name Field
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Account name (optional)",
                                style = t.caption4,
                                color = c.inkSecondary
                            )
                            Text(
                                text = "Default: last 3 digits",
                                style = t.caption5,
                                color = c.inkTertiary
                            )
                        }
                        OutlinedTextField(
                            value = state.accountName,
                            onValueChange = onAccountNameChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sip_account_name_input"),
                            textStyle = t.body6,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.sip_account_name_placeholder),
                                    style = t.body6,
                                    color = c.inkTertiary
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(innerFieldRadius),
                            colors = fieldColors
                        )
                    }

                    // 3. Username Input
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)) {
                        Text(
                            text = stringResource(R.string.sip_username_label),
                            style = t.caption4,
                            color = c.inkSecondary
                        )
                        OutlinedTextField(
                            value = state.username,
                            onValueChange = onUsernameChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sip_username_input"),
                            textStyle = t.monoBodySm,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.sip_username_placeholder),
                                    style = t.monoBodySm,
                                    color = c.inkTertiary
                                )
                            },
                            singleLine = true,
                            isError = state.usernameError != null,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Phone,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(innerFieldRadius),
                            colors = fieldColors
                        )
                        if (state.usernameError != null) {
                            Text(
                                text = state.usernameError,
                                style = t.caption5,
                                color = c.destructive,
                                modifier = Modifier
                                    .padding(start = AppSpacing.s50)
                                    .testTag("sip_username_error")
                            )
                        }
                    }

                    // 4. Auth Secret Input with Visibility Toggle
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)) {
                        Text(
                            text = stringResource(R.string.sip_password_label),
                            style = t.caption4,
                            color = c.inkSecondary
                        )
                        OutlinedTextField(
                            value = state.password,
                            onValueChange = onPasswordChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sip_password_input"),
                            textStyle = t.monoBodySm,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.sip_password_placeholder),
                                    style = t.body6,
                                    color = c.inkTertiary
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
                                            PhosphorIcons.EyeSlash
                                        } else {
                                            PhosphorIcons.Eye
                                        },
                                        contentDescription = if (passwordVisible) {
                                            "Hide auth secret"
                                        } else {
                                            "Show auth secret"
                                        },
                                        tint = c.inkSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                            shape = RoundedCornerShape(innerFieldRadius),
                            colors = fieldColors
                        )
                        if (state.passwordError != null) {
                            Text(
                                text = state.passwordError,
                                style = t.caption5,
                                color = c.destructive,
                                modifier = Modifier
                                    .padding(start = AppSpacing.s50)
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
                            style = t.body5,
                            color = c.inkPrimary
                        )
                        Switch(
                            checked = state.rememberMe,
                            onCheckedChange = onRememberMeChange,
                            modifier = Modifier.testTag("remember_me_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = c.onAccent,
                                checkedTrackColor = c.mint,
                                uncheckedThumbColor = c.surface,
                                uncheckedTrackColor = c.surfaceRaised,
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
                            .pressScale()
                            .testTag("sip_login_button"),
                        shape = RoundedCornerShape(innerFieldRadius),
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
                            text = stringResource(R.string.sip_sign_in_button),
                            style = t.buttonSm
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.s100))

            TextButton(
                onClick = onSwitchToDefaultDialer,
                modifier = Modifier
                    .heightIn(min = AppSpacing.s600)
                    .pressScale()
                    .testTag("login_switch_to_default_mode_button")
            ) {
                Text(
                    text = "Use as default dialer + SIP instead",
                    style = t.buttonSm,
                    color = c.mintOnSoft
                )
            }

            Spacer(modifier = Modifier.weight(1f, fill = true))
            Spacer(modifier = Modifier.height(AppSpacing.s75))

            Text(
                text = stringResource(R.string.sip_footer_note),
                style = t.caption5,
                color = c.inkTertiary,
                textAlign = TextAlign.Center
            )
        }
    }
}
