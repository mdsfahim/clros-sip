package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.simbalance.SimBalanceCheckMethod
import com.example.simbalance.SimOperatorAuthStep
import com.example.simbalance.SimOperatorAuthUiState
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.pressScale

/**
 * Dedicated sign-in dialog for Online SIM balance carriers:
 * - Banglalink (MyBL OTP + Password fallback)
 * - Airtel (Cirkle 6-digit OTP)
 * - Robi (MyRobi 6-digit OTP)
 * - Grameenphone (MyGP OTP)
 * - Teletalk (MyTeletalk mobile number + password)
 */
@Composable
fun SimOperatorAuthDialog(
    state: SimOperatorAuthUiState,
    onPhoneChange: (String) -> Unit,
    onOtpChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSelectUsePassword: (Boolean) -> Unit,
    onSendOtp: () -> Unit,
    onVerifyOtp: () -> Unit,
    onLoginWithPassword: () -> Unit,
    onChangeNumber: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val onlineMethod = state.operator.onlineCheckMethod
    val isMyBl = onlineMethod == SimBalanceCheckMethod.MYBL_API
    val isTeletalk = onlineMethod == SimBalanceCheckMethod.TELETALK_API
    val showPasswordForm = isTeletalk || (isMyBl && state.usePasswordFallback)
    var passwordVisible by remember(state.storageKey, state.operator) { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.mint,
        unfocusedBorderColor = c.outline,
        focusedLabelColor = c.mintOnSoft,
        unfocusedLabelColor = c.inkSecondary,
        cursorColor = c.mint,
        focusedTextColor = c.inkPrimary,
        unfocusedTextColor = c.inkPrimary,
        focusedContainerColor = c.surfaceMuted,
        unfocusedContainerColor = c.surfaceMuted
    )

    Dialog(onDismissRequest = { if (!state.isLoading) onDismiss() }) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sim_operator_auth_dialog"),
            shape = RoundedCornerShape(AppRadius.xxl),
            color = c.surface,
            border = BorderStroke(1.dp, c.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.s200)
                    .verticalScroll(rememberScrollState()),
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
                                imageVector = PhosphorIcons.SimCard,
                                contentDescription = null,
                                tint = c.mintOnSoft,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Text(
                            text = stringResource(
                                R.string.sim_auth_title_format,
                                state.slotIndex,
                                state.operator.displayName
                            ),
                            style = t.heading6,
                            color = c.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        enabled = !state.isLoading,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("sim_operator_auth_close")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.X,
                            contentDescription = stringResource(R.string.action_close),
                            tint = c.inkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(
                        when (onlineMethod) {
                            SimBalanceCheckMethod.MYBL_API -> R.string.sim_auth_mybl_subtitle
                            SimBalanceCheckMethod.CIRKLE_API -> R.string.sim_auth_airtel_subtitle
                            SimBalanceCheckMethod.ROBI_API -> R.string.sim_auth_robi_subtitle
                            SimBalanceCheckMethod.GP_API -> R.string.sim_auth_gp_subtitle
                            SimBalanceCheckMethod.TELETALK_API -> R.string.sim_auth_teletalk_subtitle
                            else -> R.string.sim_auth_airtel_subtitle
                        }
                    ),
                    style = t.caption5,
                    color = c.inkSecondary
                )

                // Banglalink supports OTP login with Password fallback toggle
                if (isMyBl) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AuthMethodTabChip(
                                label = stringResource(R.string.sim_auth_tab_otp),
                                selected = !state.usePasswordFallback,
                                enabled = !state.isLoading,
                                onClick = { onSelectUsePassword(false) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sim_auth_tab_otp")
                            )
                            AuthMethodTabChip(
                                label = stringResource(R.string.sim_auth_tab_password),
                                selected = state.usePasswordFallback,
                                enabled = !state.isLoading,
                                onClick = { onSelectUsePassword(true) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sim_auth_tab_password")
                            )
                        }
                    }
                }

                if (showPasswordForm) {
                    OutlinedTextField(
                        value = state.phoneInput,
                        onValueChange = onPhoneChange,
                        enabled = !state.isLoading,
                        singleLine = true,
                        label = { Text(stringResource(R.string.sim_auth_phone_label)) },
                        placeholder = { Text(stringResource(R.string.sim_auth_phone_placeholder)) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Phone,
                            imeAction = ImeAction.Next
                        ),
                        shape = RoundedCornerShape(AppRadius.lg),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sim_auth_phone_input")
                    )

                    OutlinedTextField(
                        value = state.passwordInput,
                        onValueChange = onPasswordChange,
                        enabled = !state.isLoading,
                        singleLine = true,
                        label = {
                            Text(
                                stringResource(
                                    if (isTeletalk) R.string.sim_auth_teletalk_password_label
                                    else R.string.sim_auth_password_label
                                )
                            )
                        },
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { passwordVisible = !passwordVisible },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (passwordVisible) PhosphorIcons.EyeSlash else PhosphorIcons.Eye,
                                    contentDescription = stringResource(
                                        if (passwordVisible) R.string.sim_auth_hide_password else R.string.sim_auth_show_password
                                    ),
                                    tint = c.inkSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { onLoginWithPassword() }),
                        shape = RoundedCornerShape(AppRadius.lg),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sim_auth_password_input")
                    )
                } else if (state.step == SimOperatorAuthStep.ENTER_NUMBER) {
                    OutlinedTextField(
                        value = state.phoneInput,
                        onValueChange = onPhoneChange,
                        enabled = !state.isLoading,
                        singleLine = true,
                        label = { Text(stringResource(R.string.sim_auth_phone_label)) },
                        placeholder = { Text(stringResource(R.string.sim_auth_phone_placeholder)) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Phone,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { onSendOtp() }),
                        shape = RoundedCornerShape(AppRadius.lg),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sim_auth_phone_input")
                    )
                } else {
                    state.statusMessage?.takeIf { it.isNotBlank() }?.let { statusMsg ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(AppRadius.lg),
                            color = c.mintSoft,
                            border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = statusMsg,
                                style = t.caption4,
                                color = c.mintOnSoft,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = state.otpInput,
                        onValueChange = onOtpChange,
                        enabled = !state.isLoading,
                        singleLine = true,
                        label = { Text(stringResource(R.string.sim_auth_otp_label)) },
                        placeholder = { Text(stringResource(R.string.sim_auth_otp_placeholder)) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { onVerifyOtp() }),
                        shape = RoundedCornerShape(AppRadius.lg),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sim_auth_otp_input")
                    )
                }

                state.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sim_auth_error_banner"),
                        shape = RoundedCornerShape(AppRadius.lg),
                        color = c.destructiveSoft,
                        border = BorderStroke(1.dp, c.destructive.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = err,
                            style = t.caption5,
                            color = c.destructive,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                // Primary & secondary action controls
                if (showPasswordForm) {
                    Button(
                        onClick = onLoginWithPassword,
                        enabled = !state.isLoading && state.phoneInput.isNotBlank() && state.passwordInput.isNotBlank(),
                        shape = RoundedCornerShape(AppRadius.xl),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.mint,
                            contentColor = c.onAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .pressScale()
                            .testTag("sim_auth_password_submit")
                    ) {
                        if (state.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = c.onAccent
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = stringResource(
                                if (isTeletalk) R.string.sim_auth_teletalk_submit_cta
                                else R.string.sim_auth_password_login_cta
                            ),
                            style = t.buttonSm
                        )
                    }
                } else if (state.step == SimOperatorAuthStep.ENTER_NUMBER) {
                    Button(
                        onClick = onSendOtp,
                        enabled = !state.isLoading && state.phoneInput.isNotBlank(),
                        shape = RoundedCornerShape(AppRadius.xl),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.mint,
                            contentColor = c.onAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .pressScale()
                            .testTag("sim_auth_send_otp_button")
                    ) {
                        if (state.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = c.onAccent
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = stringResource(R.string.sim_auth_send_otp),
                            style = t.buttonSm
                        )
                    }
                } else {
                    val otpReady = when (onlineMethod) {
                        SimBalanceCheckMethod.GP_API -> state.otpInput.isNotEmpty()
                        SimBalanceCheckMethod.CIRKLE_API,
                        SimBalanceCheckMethod.ROBI_API -> state.otpInput.length == 6
                        else -> state.otpInput.length >= 4
                    }
                    Button(
                        onClick = onVerifyOtp,
                        enabled = !state.isLoading && otpReady,
                        shape = RoundedCornerShape(AppRadius.xl),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.mint,
                            contentColor = c.onAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .pressScale()
                            .testTag("sim_auth_verify_otp_button")
                    ) {
                        if (state.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = c.onAccent
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = stringResource(R.string.sim_auth_verify_cta),
                            style = t.buttonSm
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onChangeNumber,
                            enabled = !state.isLoading,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sim_auth_change_number_button")
                        ) {
                            Text(
                                text = stringResource(R.string.sim_auth_change_number),
                                style = t.caption3,
                                color = c.inkSecondary
                            )
                        }
                        TextButton(
                            onClick = onSendOtp,
                            enabled = !state.isLoading,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sim_auth_resend_otp_button")
                        ) {
                            Text(
                                text = stringResource(R.string.sim_auth_resend_otp),
                                style = t.caption3,
                                color = c.mintOnSoft
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthMethodTabChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Surface(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(AppRadius.lg))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(AppRadius.lg),
        color = if (selected) c.surface else c.surfaceMuted,
        border = if (selected) BorderStroke(1.dp, c.mint.copy(alpha = 0.5f)) else null
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = t.caption3,
                color = if (selected) c.mintOnSoft else c.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
