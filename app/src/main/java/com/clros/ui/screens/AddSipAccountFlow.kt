package com.clros.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.clros.R
import com.clros.data.BangladeshNumberUtils
import com.clros.sip.SIP_DEFAULT_DOMAIN
import com.clros.sip.SipAccountConfig
import com.clros.sip.SipServerSuggestion
import com.clros.sip.SipTransportProtocol
import com.clros.sip.buildDisplayNameSuggestions
import com.clros.sip.buildServerSuggestions
import com.clros.ui.theme.AppMotion
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.pressScale

/**
 * Shared draft state for adding a SIP account across the compact/swipe-expandable bottom sheet
 * and the dedicated full-screen "More options" form so typed inputs are never lost between views.
 */
data class AddSipAccountDraft(
    val displayName: String = "",
    val username: String = "",
    val authUsername: String = "",
    val password: String = "",
    val server: String = SIP_DEFAULT_DOMAIN,
    val port: String = "",
    val transport: SipTransportProtocol = SipTransportProtocol.UDP,
    val outboundProxy: String = ""
) {
    val hasQuickRequiredFields: Boolean
        get() = username.isNotBlank() && password.isNotBlank() && server.isNotBlank()

    fun applyServerSuggestion(suggestion: SipServerSuggestion): AddSipAccountDraft = copy(
        server = suggestion.serverDomain,
        transport = suggestion.transport,
        port = if (suggestion.serverPort == suggestion.transport.defaultPort) {
            ""
        } else {
            suggestion.serverPort.toString()
        },
        outboundProxy = if (suggestion.outboundProxy.isNotBlank()) {
            suggestion.outboundProxy
        } else {
            outboundProxy
        }
    )
}

fun defaultAddSipAccountDraft(accounts: List<SipAccountConfig>): AddSipAccountDraft {
    return AddSipAccountDraft(
        server = accounts.lastOrNull()?.serverDomain ?: SIP_DEFAULT_DOMAIN
    )
}

fun SipAccountConfig.toAddSipAccountDraft(): AddSipAccountDraft {
    return AddSipAccountDraft(
        displayName = displayName,
        username = username,
        authUsername = authUsername,
        password = password,
        server = serverDomain,
        port = if (effectivePort == transport.defaultPort) "" else effectivePort.toString(),
        transport = transport,
        outboundProxy = outboundProxy
    )
}

/**
 * Gesture-driven bottom sheet for adding or editing a SIP account:
 * - In Add mode (`isEditMode = false`), enters smoothly in compact mode (Username, Password,
 *   Server + More options) and swipes up to expand all advanced SIP options in place.
 * - In Edit mode (`isEditMode = true`, `startExpanded = true`), opens pre-expanded ("swiped up")
 *   with all SIP options visible immediately and keyboard-safe smooth scrolling.
 * - Swipe down or Back button closes the popup cleanly.
 */
@Composable
fun AddSipAccountBottomSheet(
    visible: Boolean,
    draft: AddSipAccountDraft,
    onDraftChange: (AddSipAccountDraft) -> Unit,
    accounts: List<SipAccountConfig>,
    displayNameHistory: List<String>,
    serverSuggestionHistory: List<SipServerSuggestion>,
    onDismiss: () -> Unit,
    onOpenFullPage: () -> Unit = {},
    onSave: (AddSipAccountDraft) -> String?,
    isEditMode: Boolean = false,
    startExpanded: Boolean = isEditMode
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var isExpanded by remember { mutableStateOf(startExpanded) }
    var dragDeltaPx by remember { mutableFloatStateOf(0f) }
    var formError by remember { mutableStateOf<String?>(null) }
    var passwordVisible by remember { mutableStateOf(false) }
    var showRestrictedConfirmDialog by remember { mutableStateOf(false) }

    LaunchedEffect(visible, startExpanded) {
        if (visible) {
            isExpanded = startExpanded
            dragDeltaPx = 0f
            formError = null
            passwordVisible = false
            showRestrictedConfirmDialog = false
        } else {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        }
    }

    val performSave: () -> Unit = {
        val err = onSave(draft)
        if (err != null) {
            formError = err
        }
    }

    val attemptSave: () -> Unit = {
        if (draft.hasQuickRequiredFields && BangladeshNumberUtils.isRestrictedAppOnlySipUsername(draft.username)) {
            showRestrictedConfirmDialog = true
        } else {
            performSave()
        }
    }

    if (visible) {
        BackHandler(onBack = onDismiss)
    }

    val expandThresholdPx = with(density) { 56.dp.toPx() }
    val dismissThresholdPx = with(density) { 72.dp.toPx() }

    val scrimAlpha by animateFloatAsState(
        targetValue = if (visible) 0.42f else 0f,
        animationSpec = tween(
            durationMillis = if (reducedMotion) 1 else AppMotion.StateDurationMs,
            easing = AppMotion.GentleDecelerate
        ),
        label = "add_sip_sheet_scrim"
    )

    val topCornerRadius by animateDpAsState(
        targetValue = if (isExpanded) 18.dp else AppRadius.xxl,
        animationSpec = tween(
            durationMillis = if (reducedMotion) 1 else AppMotion.StateDurationMs,
            easing = AppMotion.GentleDecelerate
        ),
        label = "add_sip_sheet_corner"
    )

    val canSave = draft.hasQuickRequiredFields
    val saveIconTint by animateColorAsState(
        targetValue = if (canSave) c.mint else c.inkTertiary,
        animationSpec = AppMotion.stateSpec(),
        label = "add_sip_save_tint"
    )

    val handleDragGesture: Modifier = Modifier.pointerInput(isExpanded) {
        detectVerticalDragGestures(
            onVerticalDrag = { change, dragAmount ->
                change.consume()
                val next = dragDeltaPx + dragAmount
                dragDeltaPx = if (isExpanded) {
                    next.coerceAtLeast(0f)
                } else {
                    next.coerceIn(-420f, 420f)
                }
            },
            onDragCancel = {
                dragDeltaPx = 0f
            },
            onDragEnd = {
                val total = dragDeltaPx
                dragDeltaPx = 0f
                when {
                    !isExpanded && total < -expandThresholdPx -> {
                        isExpanded = true
                    }
                    total > dismissThresholdPx -> {
                        onDismiss()
                    }
                }
            }
        )
    }

    if (visible || scrimAlpha > 0.01f) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .testTag("add_sip_bottom_sheet_host")
        ) {
            val maxSheetHeight = maxHeight

            // Dimmed tap-to-close backdrop
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha))
                    .clickable(
                        enabled = visible,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )

            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(
                    animationSpec = tween(
                        durationMillis = if (reducedMotion) 1 else AppMotion.LayoutDurationMs,
                        easing = AppMotion.GentleDecelerate
                    ),
                    initialOffsetY = { it }
                ) + fadeIn(
                    animationSpec = tween(
                        durationMillis = if (reducedMotion) 1 else AppMotion.StateDurationMs,
                        easing = AppMotion.GentleDecelerate
                    )
                ),
                exit = slideOutVertically(
                    animationSpec = tween(
                        durationMillis = if (reducedMotion) 1 else AppMotion.StateDurationMs,
                        easing = AppMotion.GentleDecelerate
                    ),
                    targetOffsetY = { it }
                ) + fadeOut(
                    animationSpec = tween(
                        durationMillis = if (reducedMotion) 1 else 160,
                        easing = AppMotion.GentleDecelerate
                    )
                ),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                val sheetShape = RoundedCornerShape(
                    topStart = topCornerRadius,
                    topEnd = topCornerRadius
                )
                val targetHeightModifier = if (isExpanded) {
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .height(maxSheetHeight)
                        .statusBarsPadding()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .heightIn(max = maxSheetHeight)
                }

                Surface(
                    modifier = targetHeightModifier
                        .graphicsLayer {
                            translationY = dragDeltaPx.coerceAtLeast(0f)
                        }
                        .animateContentSize(
                            animationSpec = tween(
                                durationMillis = if (reducedMotion) 1 else AppMotion.LayoutDurationMs,
                                easing = AppMotion.GentleDecelerate
                            )
                        )
                        .then(if (!isExpanded) handleDragGesture else Modifier)
                        .testTag("add_sip_bottom_sheet"),
                    shape = sheetShape,
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline),
                    shadowElevation = 10.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                    ) {
                        // Drag handle + header (always draggable to expand up or swipe down to close)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(handleDragGesture)
                                .testTag("add_sip_sheet_drag_zone"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = AppSpacing.s100, bottom = AppSpacing.s50)
                                    .size(width = 36.dp, height = 4.dp)
                                    .clip(CircleShape)
                                    .background(c.outline)
                            )

                            AnimatedVisibility(
                                visible = !isExpanded,
                                enter = AppMotion.gentleExpandEnter(reducedMotion),
                                exit = AppMotion.gentleExpandExit(reducedMotion)
                            ) {
                                Text(
                                    text = stringResource(R.string.add_sip_swipe_up_hint),
                                    style = t.caption5,
                                    color = c.inkTertiary,
                                    modifier = Modifier.padding(bottom = AppSpacing.s25)
                                )
                            }

                            // Header matching NewContactBottomSheet: Close (X) | Title | Save (Check)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s25),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .pressScale()
                                        .testTag("add_account_cancel_button")
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.X,
                                        contentDescription = stringResource(R.string.action_cancel),
                                        tint = c.inkPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }

                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = stringResource(
                                            if (isEditMode) R.string.edit_sip_account_title else R.string.add_sip_account_title
                                        ),
                                        style = t.heading6,
                                        color = c.inkPrimary
                                    )
                                    if (isExpanded) {
                                        Text(
                                            text = "${draft.transport.label} · ${draft.port.ifBlank { draft.transport.defaultPort.toString() }}",
                                            style = t.monoCaption,
                                            color = c.mintOnSoft
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = attemptSave,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .pressScale()
                                        .testTag(if (isEditMode) "edit_account_submit_button" else "add_account_submit_button")
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.Check,
                                        contentDescription = stringResource(
                                            if (isEditMode) R.string.edit_sip_save_action else R.string.add_sip_save_action
                                        ),
                                        tint = saveIconTint,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = c.outline, thickness = 1.dp)

                        // Scrollable form body
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (isExpanded) Modifier.weight(1f) else Modifier)
                                .verticalScroll(rememberScrollState())
                                .padding(
                                    horizontal = AppSpacing.s300,
                                    vertical = AppSpacing.s200
                                )
                                .testTag("add_account_popup_form"),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                        ) {
                            SipAccountFormFields(
                                draft = draft,
                                onDraftChange = { updated ->
                                    onDraftChange(updated)
                                    formError = null
                                },
                                showAllOptions = isExpanded,
                                passwordVisible = passwordVisible,
                                onTogglePasswordVisible = { passwordVisible = !passwordVisible },
                                accounts = accounts,
                                displayNameHistory = displayNameHistory,
                                serverSuggestionHistory = serverSuggestionHistory,
                                formError = formError
                            )

                            // Compact mode: "More options" action opening the dedicated full-screen page
                            AnimatedVisibility(
                                visible = !isExpanded,
                                enter = AppMotion.gentleExpandEnter(reducedMotion),
                                exit = AppMotion.gentleExpandExit(reducedMotion)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = AppSpacing.s50),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(
                                        onClick = onOpenFullPage,
                                        contentPadding = PaddingValues(
                                            horizontal = AppSpacing.s50,
                                            vertical = AppSpacing.s75
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .pressScale()
                                            .testTag("add_account_more_options_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.add_sip_more_options),
                                            style = t.body3,
                                            color = c.mint
                                        )
                                        Spacer(modifier = Modifier.width(AppSpacing.s50))
                                        Icon(
                                            imageVector = PhosphorIcons.CaretRight,
                                            contentDescription = null,
                                            tint = c.mint,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    Button(
                                        onClick = attemptSave,
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = c.mint,
                                            contentColor = c.onAccent
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .pressScale()
                                            .testTag("add_account_quick_save_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.add_sip_save_action),
                                            style = t.buttonMd
                                        )
                                    }
                                }
                            }

                            // Expanded full-height sheet: bottom full-width Save button
                            AnimatedVisibility(
                                visible = isExpanded,
                                enter = AppMotion.gentleExpandEnter(reducedMotion),
                                exit = AppMotion.gentleExpandExit(reducedMotion)
                            ) {
                                Button(
                                    onClick = attemptSave,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = c.mint,
                                        contentColor = c.onAccent
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = AppSpacing.s100)
                                        .heightIn(min = 50.dp)
                                        .pressScale()
                                        .testTag(if (isEditMode) "edit_account_save_button" else "add_account_expanded_save_button")
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (isEditMode) R.string.edit_sip_save_action else R.string.add_sip_save_action
                                        ),
                                        style = t.buttonMd
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRestrictedConfirmDialog) {
        RestrictedSipProviderConfirmDialog(
            onEdit = { showRestrictedConfirmDialog = false },
            onContinue = {
                showRestrictedConfirmDialog = false
                performSave()
            }
        )
    }
}

/**
 * Dedicated full-screen Add SIP Account page opened when tapping "More options" in the bottom sheet.
 * Pre-populates with the user's draft Username, Password, and Server and presents all 7 fields + UDP/TCP/TLS.
 */
@Composable
fun AddSipAccountFullScreen(
    draft: AddSipAccountDraft,
    onDraftChange: (AddSipAccountDraft) -> Unit,
    accounts: List<SipAccountConfig>,
    displayNameHistory: List<String>,
    serverSuggestionHistory: List<SipServerSuggestion>,
    onBack: () -> Unit,
    onSave: (AddSipAccountDraft) -> String?,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val safeBack: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        onBack()
    }
    BackHandler(onBack = safeBack)
    DisposableEffect(Unit) {
        onDispose {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        }
    }
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

    var passwordVisible by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var showRestrictedConfirmDialog by remember { mutableStateOf(false) }

    val performSave: () -> Unit = {
        val err = onSave(draft)
        if (err != null) {
            formError = err
        }
    }

    val attemptSave: () -> Unit = {
        if (draft.hasQuickRequiredFields && BangladeshNumberUtils.isRestrictedAppOnlySipUsername(draft.username)) {
            showRestrictedConfirmDialog = true
        } else {
            performSave()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("add_sip_full_page"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            // Top bar: Back | Add SIP account | Transport/Port pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s100),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .pressScale()
                            .testTag("add_sip_full_back_button")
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
                        text = stringResource(R.string.add_sip_account_title),
                        style = t.heading6,
                        color = c.inkPrimary
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = c.mintSoft,
                    modifier = Modifier.padding(end = AppSpacing.s100)
                ) {
                    Text(
                        text = "${draft.transport.label} · ${draft.port.ifBlank { draft.transport.defaultPort.toString() }}",
                        style = t.monoCaption,
                        color = c.mintOnSoft,
                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                    )
                }
            }

            HorizontalDivider(color = c.outline, thickness = 1.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s200)
                    .testTag("add_sip_full_form"),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                SipAccountFormFields(
                    draft = draft,
                    onDraftChange = { updated ->
                        onDraftChange(updated)
                        formError = null
                    },
                    showAllOptions = true,
                    passwordVisible = passwordVisible,
                    onTogglePasswordVisible = { passwordVisible = !passwordVisible },
                    accounts = accounts,
                    displayNameHistory = displayNameHistory,
                    serverSuggestionHistory = serverSuggestionHistory,
                    formError = formError
                )

                Spacer(modifier = Modifier.height(AppSpacing.s100))

                Button(
                    onClick = attemptSave,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.mint,
                        contentColor = c.onAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .pressScale()
                        .testTag("add_sip_full_save_button")
                ) {
                    Text(
                        text = stringResource(R.string.add_sip_save_action),
                        style = t.buttonMd
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }

    if (showRestrictedConfirmDialog) {
        RestrictedSipProviderConfirmDialog(
            onEdit = { showRestrictedConfirmDialog = false },
            onContinue = {
                showRestrictedConfirmDialog = false
                performSave()
            }
        )
    }
}

@Composable
private fun SipAccountFormFields(
    draft: AddSipAccountDraft,
    onDraftChange: (AddSipAccountDraft) -> Unit,
    showAllOptions: Boolean,
    passwordVisible: Boolean,
    onTogglePasswordVisible: () -> Unit,
    accounts: List<SipAccountConfig>,
    displayNameHistory: List<String>,
    serverSuggestionHistory: List<SipServerSuggestion>,
    formError: String?
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    val showPreviousSuggestions = accounts.isNotEmpty()
    val isRestrictedUsername = remember(draft.username) {
        BangladeshNumberUtils.isRestrictedAppOnlySipUsername(draft.username)
    }
    val providerNameSuggestions = remember(draft.username) {
        BangladeshNumberUtils.suggestSipOperatorDisplayNames(draft.username)
    }
    val nameSuggestions = remember(accounts, displayNameHistory, draft.displayName, draft.username, showPreviousSuggestions) {
        buildDisplayNameSuggestions(
            existingAccounts = if (showPreviousSuggestions) accounts else emptyList(),
            historyNames = if (showPreviousSuggestions) displayNameHistory else emptyList(),
            query = draft.displayName,
            username = draft.username
        )
    }
    val serverSuggestions = remember(accounts, serverSuggestionHistory, draft.server, draft.username, showPreviousSuggestions) {
        buildServerSuggestions(
            existingAccounts = if (showPreviousSuggestions) accounts else emptyList(),
            historyServers = if (showPreviousSuggestions) serverSuggestionHistory else emptyList(),
            query = draft.server,
            username = draft.username
        )
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.mint,
        unfocusedBorderColor = c.outline,
        focusedLabelColor = c.mintOnSoft,
        unfocusedLabelColor = c.inkSecondary,
        focusedContainerColor = c.surface,
        unfocusedContainerColor = c.surfaceMuted,
        cursorColor = c.mint
    )

    // Advanced top field: Display name + 11-digit provider & history suggestion chips
    AnimatedVisibility(
        visible = showAllOptions,
        enter = AppMotion.gentleExpandEnter(reducedMotion),
        exit = AppMotion.gentleExpandExit(reducedMotion)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
            OutlinedTextField(
                value = draft.displayName,
                onValueChange = { onDraftChange(draft.copy(displayName = it.take(24))) },
                label = { Text(stringResource(R.string.sip_account_name_label), style = t.caption1) },
                placeholder = { Text("Default: last 3 digits", style = t.body6, color = c.inkTertiary) },
                textStyle = t.body3.copy(color = c.inkPrimary),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(AppRadius.lg),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_account_name_input")
            )

            if (nameSuggestions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                ) {
                    nameSuggestions.forEachIndexed { chipIdx, suggestion ->
                        SuggestionChipPill(
                            text = suggestion,
                            selected = draft.displayName.equals(suggestion, ignoreCase = true),
                            onClick = { onDraftChange(draft.copy(displayName = suggestion)) },
                            testTag = "name_suggestion_chip_$chipIdx"
                        )
                    }
                }
            }
        }
    }

    // Quick field 1: Username
    OutlinedTextField(
        value = draft.username,
        onValueChange = { raw ->
            onDraftChange(draft.copy(username = raw.filter { !it.isWhitespace() }.take(32)))
        },
        label = { Text(stringResource(R.string.sip_username_label), style = t.caption1) },
        placeholder = { Text(stringResource(R.string.sip_username_placeholder), style = t.monoBodySm, color = c.inkTertiary) },
        textStyle = t.monoBody.copy(color = c.inkPrimary),
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Text,
            imeAction = ImeAction.Next
        ),
        shape = RoundedCornerShape(AppRadius.lg),
        colors = fieldColors,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("add_account_username_input")
    )

    // Restricted app-only SIP prefix indicator: never reveal provider name, show "Invalid"
    AnimatedVisibility(
        visible = isRestrictedUsername,
        enter = AppMotion.gentleExpandEnter(reducedMotion),
        exit = AppMotion.gentleExpandExit(reducedMotion)
    ) {
        RestrictedInvalidUsernameBadge()
    }

    // Compact mode: show immediate tap-to-fill Display Name chips once an 11-digit SIP number is entered
    AnimatedVisibility(
        visible = !showAllOptions && !isRestrictedUsername && providerNameSuggestions.isNotEmpty(),
        enter = AppMotion.gentleExpandEnter(reducedMotion),
        exit = AppMotion.gentleExpandExit(reducedMotion)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)) {
            Text(
                text = if (draft.displayName.isNotBlank()) {
                    "${stringResource(R.string.sip_suggested_name_label)} · ${draft.displayName}"
                } else {
                    stringResource(R.string.sip_suggested_name_label)
                },
                style = t.caption5,
                color = c.inkSecondary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                providerNameSuggestions.forEachIndexed { chipIdx, suggestion ->
                    SuggestionChipPill(
                        text = suggestion,
                        selected = draft.displayName.equals(suggestion, ignoreCase = true),
                        onClick = { onDraftChange(draft.copy(displayName = suggestion)) },
                        testTag = "compact_name_suggestion_chip_$chipIdx"
                    )
                }
            }
        }
    }

    // Advanced field: Authentication username ("If needed")
    AnimatedVisibility(
        visible = showAllOptions,
        enter = AppMotion.gentleExpandEnter(reducedMotion),
        exit = AppMotion.gentleExpandExit(reducedMotion)
    ) {
        OutlinedTextField(
            value = draft.authUsername,
            onValueChange = { raw ->
                onDraftChange(draft.copy(authUsername = raw.filter { !it.isWhitespace() }.take(48)))
            },
            label = { Text(stringResource(R.string.sip_auth_username_label), style = t.caption1) },
            placeholder = { Text(stringResource(R.string.sip_auth_username_hint), style = t.body6, color = c.inkTertiary) },
            supportingText = {
                Text(
                    text = stringResource(R.string.sip_auth_username_hint),
                    style = t.caption5,
                    color = c.inkTertiary
                )
            },
            textStyle = t.monoBodySm.copy(color = c.inkPrimary),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Next
            ),
            shape = RoundedCornerShape(AppRadius.lg),
            colors = fieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("add_account_auth_username_input")
        )
    }

    // Quick field 2: Password
    OutlinedTextField(
        value = draft.password,
        onValueChange = { onDraftChange(draft.copy(password = it)) },
        label = { Text(stringResource(R.string.sip_password_label), style = t.caption1) },
        textStyle = t.body3.copy(color = c.inkPrimary),
        singleLine = true,
        visualTransformation = if (passwordVisible) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
        trailingIcon = {
            IconButton(onClick = onTogglePasswordVisible) {
                Icon(
                    imageVector = if (passwordVisible) PhosphorIcons.EyeSlash else PhosphorIcons.Eye,
                    contentDescription = "Toggle password",
                    tint = c.inkSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Next
        ),
        shape = RoundedCornerShape(AppRadius.lg),
        colors = fieldColors,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("add_account_password_input")
    )

    // Quick field 3: Server (+ right-side Port input when expanded)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
        verticalAlignment = Alignment.Top
    ) {
        OutlinedTextField(
            value = draft.server,
            onValueChange = { onDraftChange(draft.copy(server = it.trim())) },
            label = { Text(stringResource(R.string.sip_server_label), style = t.caption1) },
            placeholder = { Text(SIP_DEFAULT_DOMAIN, style = t.monoBodySm, color = c.inkTertiary) },
            textStyle = t.monoBodySm.copy(color = c.inkPrimary),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = if (showAllOptions) ImeAction.Next else ImeAction.Done
            ),
            shape = RoundedCornerShape(AppRadius.lg),
            colors = fieldColors,
            modifier = Modifier
                .weight(1f)
                .testTag("add_account_server_input")
        )

        if (showAllOptions) {
            OutlinedTextField(
                value = draft.port,
                onValueChange = { raw ->
                    onDraftChange(draft.copy(port = raw.filter { it.isDigit() }.take(5)))
                },
                label = { Text(stringResource(R.string.sip_port_label), style = t.caption1) },
                placeholder = {
                    Text(
                        text = draft.transport.defaultPort.toString(),
                        style = t.monoBodySm,
                        color = c.inkTertiary
                    )
                },
                textStyle = t.monoBodySm.copy(color = c.inkPrimary),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(AppRadius.lg),
                colors = fieldColors,
                modifier = Modifier
                    .width(92.dp)
                    .testTag("add_account_port_input")
            )
        }
    }

    if (serverSuggestions.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            serverSuggestions.forEachIndexed { chipIdx, suggestion ->
                SuggestionChipPill(
                    text = suggestion.displayLabel(),
                    selected = draft.server.equals(suggestion.serverDomain, ignoreCase = true),
                    onClick = { onDraftChange(draft.applyServerSuggestion(suggestion)) },
                    testTag = "server_suggestion_chip_$chipIdx"
                )
            }
        }
    }

    // Advanced bottom fields: Transport selector (UDP/TCP/TLS) + Outbound proxy
    AnimatedVisibility(
        visible = showAllOptions,
        enter = AppMotion.gentleExpandEnter(reducedMotion),
        exit = AppMotion.gentleExpandExit(reducedMotion)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)) {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)) {
                Text(
                    text = stringResource(R.string.sip_transport_label),
                    style = t.caption4,
                    color = c.inkSecondary
                )
                SipTransportSelectorRow(
                    selected = draft.transport,
                    onSelect = { selectedProto ->
                        onDraftChange(draft.copy(transport = selectedProto))
                    },
                    radius = AppRadius.lg,
                    tagPrefix = "add_account_transport"
                )
            }

            OutlinedTextField(
                value = draft.outboundProxy,
                onValueChange = { onDraftChange(draft.copy(outboundProxy = it.trim().take(96))) },
                label = { Text(stringResource(R.string.sip_outbound_proxy_label), style = t.caption1) },
                placeholder = { Text(stringResource(R.string.sip_outbound_proxy_placeholder), style = t.monoBodySm, color = c.inkTertiary) },
                textStyle = t.monoBodySm.copy(color = c.inkPrimary),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done
                ),
                shape = RoundedCornerShape(AppRadius.lg),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_account_outbound_proxy_input")
            )
        }
    }

    if (!formError.isNullOrBlank()) {
        Text(
            text = formError,
            style = t.caption5,
            color = c.destructive,
            modifier = Modifier.testTag("add_account_error_text")
        )
    }
}

@Composable
internal fun RestrictedInvalidUsernameBadge(modifier: Modifier = Modifier) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sip_restricted_invalid_badge"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(AppRadius.sm),
            color = c.destructiveSoft,
            border = BorderStroke(1.dp, c.destructive.copy(alpha = 0.40f))
        ) {
            Text(
                text = stringResource(R.string.sip_restricted_invalid_badge),
                style = t.caption4,
                color = c.destructive,
                modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s25)
            )
        }
    }
}

@Composable
internal fun RestrictedSipProviderConfirmDialog(
    onEdit: () -> Unit,
    onContinue: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    AlertDialog(
        onDismissRequest = onEdit,
        containerColor = c.surface,
        titleContentColor = c.inkPrimary,
        textContentColor = c.inkSecondary,
        shape = RoundedCornerShape(AppRadius.xxl),
        modifier = Modifier.testTag("sip_restricted_confirm_dialog"),
        title = {
            Text(
                text = stringResource(R.string.sip_restricted_confirm_title),
                style = t.heading6,
                color = c.inkPrimary
            )
        },
        text = {
            Text(
                text = stringResource(R.string.sip_restricted_confirm_body),
                style = t.body5,
                color = c.inkSecondary
            )
        },
        dismissButton = {
            TextButton(
                onClick = onEdit,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("sip_restricted_confirm_edit_button")
            ) {
                Text(
                    text = stringResource(R.string.sip_restricted_confirm_edit),
                    style = t.buttonSm,
                    color = c.mint
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onContinue,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.mint,
                    contentColor = c.onAccent
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("sip_restricted_confirm_continue_button")
            ) {
                Text(
                    text = stringResource(R.string.sip_restricted_confirm_continue),
                    style = t.buttonSm
                )
            }
        }
    )
}
