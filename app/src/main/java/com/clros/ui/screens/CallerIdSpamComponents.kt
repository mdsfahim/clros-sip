package com.clros.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.clros.R
import com.clros.callerid.CALLER_ID_COUNTRY_PRESETS
import com.clros.callerid.CallerIdClientConfig
import com.clros.callerid.CallerIdCountryPreset
import com.clros.callerid.CallerIdEntry
import com.clros.callerid.CallerIdLookupState
import com.clros.callerid.CallerIdOtpStage
import com.clros.callerid.CallerIdSessionState
import com.clros.callerid.CallerIdUtils
import com.clros.callerid.SpamHandlingMode
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.pressScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Atmospheric Protection Hub hero card summarizing sign-in status, system screening role,
 * cached count, and inline Auto-Lookup control.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CallerIdProtectionHeroCard(
    sessionState: CallerIdSessionState,
    cachedCount: Int,
    supportsCallScreeningRole: Boolean,
    isDefaultCallScreeningApp: Boolean,
    onSetAutoLookupEnabled: (Boolean) -> Unit,
    onRequestCallScreeningRole: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

    val isActive = sessionState.isLoggedIn && sessionState.autoLookupEnabled
    val needsRoleAttention = supportsCallScreeningRole && !isDefaultCallScreeningApp
    val heroTintTop = when {
        isActive -> c.mintSoft
        needsRoleAttention || !sessionState.isLoggedIn -> c.warningSoft
        else -> c.surfaceMuted
    }
    val heroAccent = when {
        isActive -> c.mint
        needsRoleAttention || !sessionState.isLoggedIn -> c.warning
        else -> c.inkSecondary
    }
    val heroOnTint = when {
        isActive -> c.mintOnSoft
        needsRoleAttention || !sessionState.isLoggedIn -> c.warning
        else -> c.inkSecondary
    }

    val heroHeadline = when {
        !sessionState.isLoggedIn -> stringResource(R.string.caller_id_hero_setup_title)
        sessionState.autoLookupEnabled -> stringResource(R.string.caller_id_hero_active_title)
        else -> stringResource(R.string.caller_id_hero_paused_title)
    }
    val heroSubtitle = when {
        !sessionState.isLoggedIn -> stringResource(R.string.settings_caller_id_subtitle_sign_in)
        !sessionState.autoLookupEnabled -> stringResource(R.string.caller_id_auto_lookup_desc)
        else -> when (sessionState.spamHandlingMode) {
            SpamHandlingMode.WARN -> stringResource(R.string.caller_id_spam_warn_desc)
            SpamHandlingMode.SILENCE -> stringResource(R.string.caller_id_spam_silence_desc)
            SpamHandlingMode.AUTO_BLOCK -> stringResource(R.string.caller_id_spam_block_desc)
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("caller_id_role_card"),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = c.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isActive) c.mint.copy(alpha = 0.35f) else c.outline
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(heroTintTop.copy(alpha = 0.72f), c.surface)
                    )
                )
                .padding(
                    horizontal = metrics.cardPaddingHorizontal,
                    vertical = metrics.cardPaddingVertical + AppSpacing.s25
                ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
        ) {
            // Top row: Glowing shield emblem + Headline + Inline Auto-lookup switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(heroAccent.copy(alpha = 0.16f))
                        .border(1.5.dp, heroAccent.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PhosphorIcons.ShieldCheck,
                        contentDescription = null,
                        tint = heroOnTint,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = heroHeadline,
                        style = t.heading6,
                        color = c.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = heroSubtitle,
                        style = t.caption5,
                        color = c.inkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (sessionState.isLoggedIn) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .toggleable(
                                value = sessionState.autoLookupEnabled,
                                role = Role.Switch,
                                onValueChange = onSetAutoLookupEnabled
                            )
                            .testTag("caller_id_auto_lookup_row")
                    ) {
                        Switch(
                            checked = sessionState.autoLookupEnabled,
                            onCheckedChange = null,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = c.onAccent,
                                checkedTrackColor = c.mint,
                                uncheckedThumbColor = c.inkSecondary,
                                uncheckedTrackColor = c.surfaceMuted,
                                uncheckedBorderColor = c.outline
                            ),
                            modifier = Modifier.testTag("caller_id_auto_lookup_switch")
                        )
                    }
                }
            }

            // Status chips strip
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)
            ) {
                if (sessionState.isLoggedIn && sessionState.phoneNumber.isNotBlank()) {
                    StatusMetaChip(
                        icon = PhosphorIcons.CheckCircle,
                        text = "+${sessionState.dialingCode} ${sessionState.phoneNumber}",
                        containerColor = c.mintSoft,
                        contentColor = c.mintOnSoft,
                        mono = true
                    )
                }

                val (roleChipText, roleChipBg, roleChipFg) = when {
                    supportsCallScreeningRole && isDefaultCallScreeningApp -> Triple(
                        stringResource(R.string.caller_id_hero_role_chip_on),
                        c.mintSoft,
                        c.mintOnSoft
                    )
                    supportsCallScreeningRole -> Triple(
                        stringResource(R.string.caller_id_hero_role_chip_off),
                        c.warningSoft,
                        c.warning
                    )
                    else -> Triple(
                        stringResource(R.string.caller_id_hero_role_chip_inapp),
                        c.surfaceMuted,
                        c.inkSecondary
                    )
                }
                StatusMetaChip(
                    icon = PhosphorIcons.DeviceMobile,
                    text = roleChipText,
                    containerColor = roleChipBg,
                    contentColor = roleChipFg
                )

                StatusMetaChip(
                    icon = PhosphorIcons.ClockCounterClockwise,
                    text = stringResource(R.string.caller_id_hero_cache_chip_format, cachedCount),
                    containerColor = c.surfaceMuted,
                    contentColor = c.inkSecondary,
                    mono = true
                )
            }

            // Inline one-tap system screening CTA when supported and not yet default
            if (needsRoleAttention) {
                Surface(
                    shape = RoundedCornerShape(AppRadius.xl),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.warning.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                    ) {
                        Text(
                            text = stringResource(R.string.caller_id_role_prompt_desc),
                            style = t.caption5,
                            color = c.inkSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = onRequestCallScreeningRole,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = AppSpacing.s200, vertical = AppSpacing.s50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.mint,
                                contentColor = c.onAccent
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .pressScale()
                                .testTag("caller_id_role_request_button")
                        ) {
                            Text(
                                text = stringResource(R.string.caller_id_role_set_default_cta),
                                style = t.caption3
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusMetaChip(
    icon: ImageVector,
    text: String,
    containerColor: Color,
    contentColor: Color,
    mono: Boolean = false
) {
    val t = LocalAppTextStyles.current
    Surface(
        shape = CircleShape,
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = text,
                style = if (mono) t.monoCaption else t.caption3,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Integrated pill search dock with full edge-to-edge keyboard safety:
 * - Brings itself smoothly into view when focused or when the soft keyboard opens.
 * - Immediately hides the keyboard and clears focus on Search submit so results show clearly.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CallerIdInstantSearchDock(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    lookupState: CallerIdLookupState,
    isImeVisible: Boolean,
    reducedMotion: Boolean,
    onLookupNumber: (query: String, forceRefresh: Boolean) -> Unit,
    onCallNumber: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val coroutineScope = rememberCoroutineScope()
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(isFocused, isImeVisible) {
        if (isFocused && isImeVisible) {
            delay(120L)
            bringIntoViewRequester.bringIntoView()
        }
    }

    fun submitSearch() {
        val trimmed = searchQuery.trim()
        if (trimmed.isEmpty() || lookupState is CallerIdLookupState.Loading) return
        keyboardController?.hide()
        focusManager.clearFocus()
        onLookupNumber(trimmed, false)
    }

    val pillBorderColor by animateColorAsState(
        targetValue = if (isFocused) c.mint else c.outline,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 160),
        label = "search_dock_border"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
            .testTag("caller_id_search_card"),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
    ) {
        // Integrated Pill Search Input
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            color = c.surface,
            border = BorderStroke(if (isFocused) 1.5.dp else 1.dp, pillBorderColor)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(start = AppSpacing.s200, end = AppSpacing.s50, top = AppSpacing.s25, bottom = AppSpacing.s25),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                Icon(
                    imageVector = PhosphorIcons.MagnifyingGlass,
                    contentDescription = null,
                    tint = if (isFocused) c.mintOnSoft else c.inkTertiary,
                    modifier = Modifier.size(20.dp)
                )

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.caller_id_search_hint_signed_in),
                            style = t.body4,
                            color = c.inkTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = t.body3.copy(color = c.inkPrimary),
                        cursorBrush = SolidColor(c.mint),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Phone,
                            imeAction = ImeAction.Search
                        ),
                        keyboardActions = KeyboardActions(
                            onSearch = { submitSearch() }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusEvent { state ->
                                isFocused = state.isFocused
                                if (state.isFocused) {
                                    coroutineScope.launch {
                                        delay(180L)
                                        bringIntoViewRequester.bringIntoView()
                                    }
                                }
                            }
                            .testTag("caller_id_search_input")
                    )
                }

                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("caller_id_search_clear_button")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.X,
                            contentDescription = stringResource(R.string.caller_id_search_clear_cd),
                            tint = c.inkSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Button(
                    onClick = { submitSearch() },
                    enabled = searchQuery.isNotBlank() && lookupState !is CallerIdLookupState.Loading,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = AppSpacing.s200, vertical = AppSpacing.s75),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.mint,
                        contentColor = c.onAccent
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .pressScale()
                        .testTag("caller_id_search_button")
                ) {
                    if (lookupState is CallerIdLookupState.Loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = c.onAccent
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.caller_id_search_cta),
                            style = t.caption3
                        )
                    }
                }
            }
        }

        // Animated Lookup Feedback & Result Card
        AnimatedVisibility(
            visible = lookupState !is CallerIdLookupState.Idle,
            enter = fadeIn(tween(if (reducedMotion) 0 else 180)) + expandVertically(),
            exit = fadeOut(tween(if (reducedMotion) 0 else 140)) + shrinkVertically()
        ) {
            when (lookupState) {
                CallerIdLookupState.Idle -> Unit
                is CallerIdLookupState.Loading -> {
                    Surface(
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100),
                            modifier = Modifier.padding(AppSpacing.s200)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = c.mint
                            )
                            Text(
                                text = "Looking up ${lookupState.query}…",
                                style = t.body4,
                                color = c.inkSecondary
                            )
                        }
                    }
                }
                is CallerIdLookupState.Result -> {
                    CallerIdLookupResultCard(
                        entry = lookupState.entry,
                        fromCache = lookupState.fromCache,
                        onCall = { onCallNumber(lookupState.entry.displayNumber) },
                        onRefresh = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            onLookupNumber(lookupState.entry.displayNumber, true)
                        }
                    )
                }
                is CallerIdLookupState.NotFound -> {
                    Surface(
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("caller_id_search_not_found")
                    ) {
                        Row(
                            modifier = Modifier.padding(AppSpacing.s100),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Info,
                                contentDescription = null,
                                tint = c.inkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = lookupState.message,
                                style = t.caption5,
                                color = c.inkSecondary
                            )
                        }
                    }
                }
                is CallerIdLookupState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.destructiveSoft,
                        border = BorderStroke(1.dp, c.destructive.copy(alpha = 0.3f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("caller_id_search_error")
                    ) {
                        Row(
                            modifier = Modifier.padding(AppSpacing.s100),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Prohibit,
                                contentDescription = null,
                                tint = c.destructive,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = lookupState.message,
                                style = t.caption5,
                                color = c.destructive
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CallerIdLookupResultCard(
    entry: CallerIdEntry,
    fromCache: Boolean,
    onCall: () -> Unit,
    onRefresh: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val spamSubtitle = CallerIdUtils.formatSpamSubtitle(entry.spamType, entry.spamScore)

    Surface(
        shape = RoundedCornerShape(AppRadius.xxl),
        color = if (entry.isSpam) c.destructiveSoft else c.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (entry.isSpam) c.destructive.copy(alpha = 0.45f) else c.mint.copy(alpha = 0.35f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caller_id_search_result_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.s200),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
        ) {
            if (entry.isSpam) {
                Surface(
                    shape = CircleShape,
                    color = c.destructive.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.Prohibit,
                            contentDescription = null,
                            tint = c.destructive,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = buildString {
                                append(stringResource(R.string.caller_id_spam_banner_title))
                                if (spamSubtitle.isNotBlank()) {
                                    append(" · ")
                                    append(spamSubtitle)
                                }
                            },
                            style = t.caption3,
                            color = c.destructive,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (entry.isSpam) c.destructive.copy(alpha = 0.16f) else c.mintSoft),
                    contentAlignment = Alignment.Center
                ) {
                    if (entry.isSpam) {
                        Icon(
                            imageVector = PhosphorIcons.ShieldCheck,
                            contentDescription = null,
                            tint = c.destructive,
                            modifier = Modifier.size(22.dp)
                        )
                    } else {
                        Text(
                            text = entry.callerName.firstOrNull()?.uppercase() ?: "?",
                            style = t.heading6,
                            color = c.mintOnSoft
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = entry.callerName,
                        style = t.body3,
                        color = if (entry.isSpam) c.destructive else c.inkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = entry.displayNumber,
                        style = t.monoCaption,
                        color = c.inkSecondary
                    )
                    if (entry.address.isNotBlank()) {
                        Text(
                            text = entry.address,
                            style = t.caption5,
                            color = c.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = if (fromCache) c.surfaceMuted else c.mintSoft
                ) {
                    Text(
                        text = stringResource(
                            if (fromCache) R.string.caller_id_cached_pill else R.string.caller_id_live_pill
                        ),
                        style = t.caption4,
                        color = if (fromCache) c.inkSecondary else c.mintOnSoft,
                        modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s25)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                Button(
                    onClick = onCall,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (entry.isSpam) c.destructive else c.mint,
                        contentColor = c.onAccent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .pressScale()
                ) {
                    Icon(
                        imageVector = PhosphorIcons.Phone,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.s50))
                    Text("Call", style = t.caption3)
                }

                OutlinedButton(
                    onClick = onRefresh,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, c.outline),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .pressScale()
                        .testTag("caller_id_search_refresh_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.ArrowsClockwise,
                        contentDescription = null,
                        tint = c.inkPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.s50))
                    Text(
                        text = stringResource(R.string.caller_id_refresh_cta),
                        style = t.caption3,
                        color = c.inkPrimary
                    )
                }
            }
        }
    }
}

/**
 * Tactile horizontal 3-tile selector for Spam Protection mode (Warn / Silence / Auto-block)
 * with a dynamic single-line explanation footer underneath.
 */
@Composable
internal fun SpamModeTileSelector(
    selectedMode: SpamHandlingMode,
    reducedMotion: Boolean,
    onSelectMode: (SpamHandlingMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("caller_id_spam_mode_card"),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
    ) {
        Text(
            text = stringResource(R.string.caller_id_protection_section),
            style = t.caption3,
            color = c.inkSecondary,
            modifier = Modifier.padding(horizontal = AppSpacing.s50)
        )

        Surface(
            shape = RoundedCornerShape(AppRadius.xxl),
            color = c.surface,
            border = BorderStroke(1.dp, c.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.s100),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                Surface(
                    shape = RoundedCornerShape(AppRadius.xl),
                    color = c.surfaceMuted,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SpamTileItem(
                            icon = PhosphorIcons.Info,
                            label = stringResource(R.string.caller_id_spam_tile_warn),
                            selected = selectedMode == SpamHandlingMode.WARN,
                            destructive = false,
                            reducedMotion = reducedMotion,
                            onClick = { onSelectMode(SpamHandlingMode.WARN) },
                            testTag = "spam_mode_warn",
                            modifier = Modifier.weight(1f)
                        )
                        SpamTileItem(
                            icon = PhosphorIcons.BellSlash,
                            label = stringResource(R.string.caller_id_spam_tile_silence),
                            selected = selectedMode == SpamHandlingMode.SILENCE,
                            destructive = false,
                            reducedMotion = reducedMotion,
                            onClick = { onSelectMode(SpamHandlingMode.SILENCE) },
                            testTag = "spam_mode_silence",
                            modifier = Modifier.weight(1f)
                        )
                        SpamTileItem(
                            icon = PhosphorIcons.Prohibit,
                            label = stringResource(R.string.caller_id_spam_tile_block),
                            selected = selectedMode == SpamHandlingMode.AUTO_BLOCK,
                            destructive = true,
                            reducedMotion = reducedMotion,
                            onClick = { onSelectMode(SpamHandlingMode.AUTO_BLOCK) },
                            testTag = "spam_mode_auto_block",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Dynamic description footer for active mode
                val activeDescription = when (selectedMode) {
                    SpamHandlingMode.WARN -> stringResource(R.string.caller_id_spam_warn_desc)
                    SpamHandlingMode.SILENCE -> stringResource(R.string.caller_id_spam_silence_desc)
                    SpamHandlingMode.AUTO_BLOCK -> stringResource(R.string.caller_id_spam_block_desc)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = metrics.cardPaddingHorizontal - AppSpacing.s75),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (selectedMode == SpamHandlingMode.AUTO_BLOCK) c.destructive else c.mint
                            )
                    )
                    Text(
                        text = activeDescription,
                        style = t.caption5,
                        color = c.inkSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun SpamTileItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    destructive: Boolean,
    reducedMotion: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val animDuration = if (reducedMotion) 0 else 160

    val containerColor by animateColorAsState(
        targetValue = when {
            selected && destructive -> c.destructiveSoft
            selected -> c.surface
            else -> Color.Transparent
        },
        animationSpec = tween(animDuration),
        label = "spam_tile_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            selected && destructive -> c.destructive
            selected -> c.mintOnSoft
            else -> c.inkSecondary
        },
        animationSpec = tween(animDuration),
        label = "spam_tile_fg"
    )
    val borderColor = when {
        selected && destructive -> c.destructive.copy(alpha = 0.45f)
        selected -> c.mint.copy(alpha = 0.45f)
        else -> Color.Transparent
    }

    Surface(
        shape = RoundedCornerShape(AppRadius.lg),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = if (selected) 1.dp else 0.dp,
        modifier = modifier
            .heightIn(min = 66.dp)
            .clip(RoundedCornerShape(AppRadius.lg))
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s50, vertical = AppSpacing.s75),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = t.caption3,
                color = if (selected) contentColor else c.inkPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Compact 2-step OTP sign-in card shown prominently when signed out and hidden completely once signed in.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CallerIdOnboardingCard(
    sessionState: CallerIdSessionState,
    otpStage: CallerIdOtpStage,
    selectedCountry: CallerIdCountryPreset,
    phoneInput: String,
    onPhoneInputChange: (String) -> Unit,
    otpInput: String,
    onOtpInputChange: (String) -> Unit,
    isImeVisible: Boolean,
    reducedMotion: Boolean,
    onSelectCountry: (iso: String, dialingCode: Int) -> Unit,
    onRequestOtp: (phoneNumber: String, iso: String, dialingCode: Int) -> Unit,
    onVerifyOtp: (otpCode: String) -> Unit,
    onSignInWithManualToken: (token: String) -> String?,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val coroutineScope = rememberCoroutineScope()
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var countryMenuExpanded by remember { mutableStateOf(false) }
    var anyInputFocused by remember { mutableStateOf(false) }
    var manualTokenExpanded by remember { mutableStateOf(false) }
    var manualTokenInput by remember { mutableStateOf("") }
    var manualTokenVisible by remember { mutableStateOf(false) }
    var manualTokenError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(anyInputFocused, isImeVisible) {
        if (anyInputFocused && isImeVisible) {
            delay(120L)
            bringIntoViewRequester.bringIntoView()
        }
    }

    val isSendingOtp = otpStage is CallerIdOtpStage.SendingOtp
    val isVerifyingOtp = otpStage is CallerIdOtpStage.VerifyingOtp
    val showOtpField = otpStage is CallerIdOtpStage.OtpSent || isVerifyingOtp

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
            .testTag("caller_id_account_card"),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = c.surface,
        border = BorderStroke(1.dp, c.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = metrics.cardPaddingHorizontal,
                    vertical = metrics.cardPaddingVertical + AppSpacing.s25
                ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
        ) {
            if (!sessionState.hasClientSecret) {
                Surface(
                    shape = RoundedCornerShape(AppRadius.lg),
                    color = c.warningSoft,
                    border = BorderStroke(1.dp, c.warning.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caller_id_secret_missing_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(AppSpacing.s100),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.Lock,
                            contentDescription = null,
                            tint = c.warning,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.caller_id_secret_missing_notice),
                            style = t.caption5,
                            color = c.inkPrimary
                        )
                    }
                }
            }

            // Step 1 header
            Text(
                text = stringResource(R.string.caller_id_step_phone_label),
                style = t.caption3,
                color = c.mintOnSoft
            )

            // Country pill + Phone number input side by side
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                Box {
                    Surface(
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline),
                        modifier = Modifier
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(AppRadius.xl))
                            .clickable { countryMenuExpanded = true }
                            .testTag("caller_id_country_selector")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = AppSpacing.s100),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${selectedCountry.iso} +${selectedCountry.dialingCode}",
                                style = t.monoCaption,
                                color = c.inkPrimary
                            )
                            Icon(
                                imageVector = PhosphorIcons.CaretDown,
                                contentDescription = null,
                                tint = c.inkSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = countryMenuExpanded,
                        onDismissRequest = { countryMenuExpanded = false }
                    ) {
                        CALLER_ID_COUNTRY_PRESETS.forEach { preset ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${preset.name} (${preset.iso} +${preset.dialingCode})",
                                        style = t.body4
                                    )
                                },
                                onClick = {
                                    countryMenuExpanded = false
                                    onSelectCountry(preset.iso, preset.dialingCode)
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = phoneInput,
                    onValueChange = { next ->
                        onPhoneInputChange(next.filter { it.isDigit() || it == '+' || it == ' ' || it == '-' }.take(18))
                    },
                    placeholder = { Text(stringResource(R.string.caller_id_phone_placeholder)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (phoneInput.isNotBlank() && !isSendingOtp) {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                                onRequestOtp(phoneInput, selectedCountry.iso, selectedCountry.dialingCode)
                            }
                        }
                    ),
                    shape = RoundedCornerShape(AppRadius.xl),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.mint,
                        unfocusedBorderColor = c.outline,
                        focusedTextColor = c.inkPrimary,
                        unfocusedTextColor = c.inkPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .onFocusEvent { state ->
                            anyInputFocused = state.isFocused
                            if (state.isFocused) {
                                coroutineScope.launch {
                                    delay(180L)
                                    bringIntoViewRequester.bringIntoView()
                                }
                            }
                        }
                        .testTag("caller_id_phone_input")
                )
            }

            Button(
                onClick = {
                    keyboardController?.hide()
                    focusManager.clearFocus()
                    onRequestOtp(phoneInput, selectedCountry.iso, selectedCountry.dialingCode)
                },
                enabled = !isSendingOtp && phoneInput.isNotBlank(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.mint,
                    contentColor = c.onAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .pressScale()
                    .testTag("caller_id_send_otp_button")
            ) {
                if (isSendingOtp) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = c.onAccent
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.s75))
                    Text(stringResource(R.string.caller_id_sending_otp), style = t.body4)
                } else {
                    Text(stringResource(R.string.caller_id_send_otp_cta), style = t.body4)
                }
            }

            // Step 2: OTP Verification
            AnimatedVisibility(
                visible = showOtpField,
                enter = fadeIn(tween(if (reducedMotion) 0 else 180)) + expandVertically(),
                exit = fadeOut(tween(if (reducedMotion) 0 else 140)) + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
                    HorizontalDivider(color = c.outline)
                    Text(
                        text = stringResource(R.string.caller_id_step_otp_label),
                        style = t.caption3,
                        color = c.mintOnSoft
                    )
                    if (otpStage is CallerIdOtpStage.OtpSent && otpStage.message.isNotBlank()) {
                        Text(
                            text = otpStage.message,
                            style = t.caption5,
                            color = c.inkSecondary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                    ) {
                        OutlinedTextField(
                            value = otpInput,
                            onValueChange = { next -> onOtpInputChange(next.filter { it.isDigit() }.take(10)) },
                            placeholder = { Text(stringResource(R.string.caller_id_otp_placeholder)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (otpInput.isNotBlank() && !isVerifyingOtp) {
                                        keyboardController?.hide()
                                        focusManager.clearFocus()
                                        onVerifyOtp(otpInput)
                                    }
                                }
                            ),
                            shape = RoundedCornerShape(AppRadius.xl),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = c.mint,
                                unfocusedBorderColor = c.outline,
                                focusedTextColor = c.inkPrimary,
                                unfocusedTextColor = c.inkPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusEvent { state ->
                                    anyInputFocused = state.isFocused
                                    if (state.isFocused) {
                                        coroutineScope.launch {
                                            delay(180L)
                                            bringIntoViewRequester.bringIntoView()
                                        }
                                    }
                                }
                                .testTag("caller_id_otp_input")
                        )

                        Button(
                            onClick = {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                                onVerifyOtp(otpInput)
                            },
                            enabled = !isVerifyingOtp && otpInput.isNotBlank(),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.mint,
                                contentColor = c.onAccent
                            ),
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .pressScale()
                                .testTag("caller_id_verify_otp_button")
                        ) {
                            if (isVerifyingOtp) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = c.onAccent
                                )
                            } else {
                                Text(stringResource(R.string.caller_id_verify_otp_cta), style = t.caption3)
                            }
                        }
                    }
                }
            }

            if (otpStage is CallerIdOtpStage.Error) {
                Surface(
                    shape = RoundedCornerShape(AppRadius.lg),
                    color = c.destructiveSoft,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caller_id_otp_error")
                ) {
                    Text(
                        text = otpStage.message,
                        style = t.caption5,
                        color = c.destructive,
                        modifier = Modifier.padding(AppSpacing.s100)
                    )
                }
            }

            HorizontalDivider(color = c.outline)

            // Secondary escape hatch: optional manual session token sign-in when OTP is blocked
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(AppRadius.lg))
                    .clickable {
                        manualTokenExpanded = !manualTokenExpanded
                        manualTokenError = null
                    }
                    .padding(horizontal = AppSpacing.s50, vertical = AppSpacing.s50)
                    .testTag("caller_id_manual_token_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                Icon(
                    imageVector = PhosphorIcons.Lock,
                    contentDescription = null,
                    tint = c.inkSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.caller_id_manual_token_toggle),
                    style = t.caption3,
                    color = c.inkPrimary,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (manualTokenExpanded) PhosphorIcons.CaretUp else PhosphorIcons.CaretDown,
                    contentDescription = null,
                    tint = c.inkTertiary,
                    modifier = Modifier.size(16.dp)
                )
            }

            AnimatedVisibility(
                visible = manualTokenExpanded,
                enter = fadeIn(tween(if (reducedMotion) 0 else 160)) + expandVertically(),
                exit = fadeOut(tween(if (reducedMotion) 0 else 120)) + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
                    Text(
                        text = stringResource(R.string.caller_id_manual_token_help),
                        style = t.caption5,
                        color = c.inkSecondary
                    )
                    OutlinedTextField(
                        value = manualTokenInput,
                        onValueChange = {
                            manualTokenInput = it
                            if (manualTokenError != null) manualTokenError = null
                        },
                        placeholder = { Text(stringResource(R.string.caller_id_manual_token_placeholder)) },
                        singleLine = true,
                        visualTransformation = if (manualTokenVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { manualTokenVisible = !manualTokenVisible },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("caller_id_manual_token_visibility_button")
                            ) {
                                Icon(
                                    imageVector = if (manualTokenVisible) PhosphorIcons.EyeSlash else PhosphorIcons.Eye,
                                    contentDescription = stringResource(
                                        if (manualTokenVisible) {
                                            R.string.caller_id_manual_token_hide_cd
                                        } else {
                                            R.string.caller_id_manual_token_show_cd
                                        }
                                    ),
                                    tint = c.inkSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        textStyle = t.monoCaption.copy(color = c.inkPrimary),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                                val err = onSignInWithManualToken(manualTokenInput)
                                manualTokenError = err
                                if (err == null) {
                                    manualTokenInput = ""
                                }
                            }
                        ),
                        shape = RoundedCornerShape(AppRadius.xl),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = c.mint,
                            unfocusedBorderColor = c.outline,
                            focusedTextColor = c.inkPrimary,
                            unfocusedTextColor = c.inkPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusEvent { state ->
                                anyInputFocused = state.isFocused
                                if (state.isFocused) {
                                    coroutineScope.launch {
                                        delay(180L)
                                        bringIntoViewRequester.bringIntoView()
                                    }
                                }
                            }
                            .testTag("caller_id_manual_token_input")
                    )

                    if (!manualTokenError.isNullOrBlank()) {
                        Text(
                            text = manualTokenError.orEmpty(),
                            style = t.caption5,
                            color = c.destructive,
                            modifier = Modifier.testTag("caller_id_manual_token_error")
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            val err = onSignInWithManualToken(manualTokenInput)
                            manualTokenError = err
                            if (err == null) {
                                manualTokenInput = ""
                            }
                        },
                        enabled = manualTokenInput.isNotBlank(),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, c.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .pressScale()
                            .testTag("caller_id_manual_token_submit_button")
                    ) {
                        Text(
                            text = stringResource(R.string.caller_id_manual_token_cta),
                            style = t.body4,
                            color = c.inkPrimary
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact expandable Saved Lookups drawer listing cached unknown callers with spam status dots,
 * one-tap calling, single-item delete, and Clear All.
 */
@Composable
internal fun CallerIdSavedLookupsDrawer(
    cachedEntries: List<CallerIdEntry>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onCallNumber: (String) -> Unit,
    onDeleteCachedEntry: (String) -> Unit,
    onClearCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("caller_id_cache_card"),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = c.surface,
        border = BorderStroke(1.dp, c.outline)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = metrics.cardPaddingHorizontal, vertical = AppSpacing.s75),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(c.surfaceMuted),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PhosphorIcons.ClockCounterClockwise,
                        contentDescription = null,
                        tint = c.inkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(AppSpacing.s100))
                Text(
                    text = stringResource(R.string.caller_id_saved_lookups_title),
                    style = t.body3,
                    color = c.inkPrimary,
                    modifier = Modifier.weight(1f)
                )
                Surface(shape = CircleShape, color = c.surfaceMuted) {
                    Text(
                        text = "${cachedEntries.size}",
                        style = t.monoCaption,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = 2.dp)
                    )
                }
                if (cachedEntries.isNotEmpty()) {
                    TextButton(
                        onClick = onClearCache,
                        modifier = Modifier.testTag("caller_id_clear_cache_button")
                    ) {
                        Text(
                            text = stringResource(R.string.caller_id_cache_clear_cta),
                            style = t.caption3,
                            color = c.destructive
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(AppSpacing.s50))
                }
                Icon(
                    imageVector = if (expanded) PhosphorIcons.CaretUp else PhosphorIcons.CaretDown,
                    contentDescription = null,
                    tint = c.inkTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = c.outline)
                    if (cachedEntries.isEmpty()) {
                        Text(
                            text = stringResource(R.string.caller_id_cache_empty),
                            style = t.caption5,
                            color = c.inkSecondary,
                            modifier = Modifier.padding(
                                horizontal = metrics.cardPaddingHorizontal,
                                vertical = AppSpacing.s100
                            )
                        )
                    } else {
                        cachedEntries.take(25).forEachIndexed { idx, entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onCallNumber(entry.displayNumber) }
                                    .padding(
                                        start = metrics.cardPaddingHorizontal,
                                        end = AppSpacing.s50,
                                        top = AppSpacing.s75,
                                        bottom = AppSpacing.s75
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (entry.isSpam) c.destructive else c.mint)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                                    ) {
                                        Text(
                                            text = entry.callerName,
                                            style = t.body4,
                                            color = if (entry.isSpam) c.destructive else c.inkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (entry.isSpam) {
                                            Surface(shape = CircleShape, color = c.destructiveSoft) {
                                                Text(
                                                    text = stringResource(R.string.caller_id_spam_badge),
                                                    style = t.caption4,
                                                    color = c.destructive,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = buildString {
                                            append(entry.displayNumber)
                                            if (entry.address.isNotBlank()) {
                                                append(" · ")
                                                append(entry.address)
                                            }
                                        },
                                        style = t.monoCaption,
                                        color = c.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteCachedEntry(entry.normalizedKey) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.Trash,
                                        contentDescription = "Delete cached caller",
                                        tint = c.inkTertiary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            if (idx < cachedEntries.take(25).lastIndex) {
                                HorizontalDivider(
                                    color = c.outline,
                                    modifier = Modifier.padding(horizontal = metrics.cardPaddingHorizontal)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Calm amber banner shown whenever HTTP 426 ("Client must be upgraded") pauses lookups.
 * Reassures the user their session stays signed in and routes directly to Client compatibility.
 */
@Composable
internal fun CallerIdUpgradeRequiredBanner(
    message: String,
    onUpdateVersion: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val compactText = message
        .replace("Your session is safe—update the version under Client compatibility.", "Session safe · Update version")
        .replace("Your session is safe and lookups are paused.", "Session safe · Update version")
        .trim()
        .ifBlank { stringResource(R.string.caller_id_upgrade_banner_fallback) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("caller_id_upgrade_banner"),
        shape = RoundedCornerShape(AppRadius.lg),
        color = c.warningSoft,
        border = BorderStroke(1.dp, c.warning.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            Icon(
                imageVector = PhosphorIcons.Info,
                contentDescription = null,
                tint = c.warning,
                modifier = Modifier.size(18.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = stringResource(R.string.caller_id_upgrade_banner_title),
                    style = t.caption2,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = compactText,
                    style = t.caption5,
                    color = c.inkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s25)
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .pressScale()
                        .clickable(role = Role.Button, onClick = onUpdateVersion)
                        .testTag("caller_id_upgrade_update_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = c.mint
                    ) {
                        Text(
                            text = stringResource(R.string.caller_id_upgrade_update_cta),
                            style = t.caption3,
                            color = c.onAccent,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = 7.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onRetry,
                    modifier = Modifier
                        .pressScale()
                        .testTag("caller_id_upgrade_retry_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.ArrowsClockwise,
                        contentDescription = stringResource(R.string.caller_id_upgrade_retry_cta),
                        tint = c.inkPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Expandable drawer allowing users to override reported Truecaller client and Android OS versions
 * if the upstream server raises its minimum client version (HTTP 426).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CallerIdClientCompatibilityDrawer(
    clientConfig: CallerIdClientConfig,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    isImeVisible: Boolean,
    reducedMotion: Boolean,
    onSaveConfig: (onboardingVersion: String, searchVersion: String, androidOsVersion: String) -> String?,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val coroutineScope = rememberCoroutineScope()
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    var searchVersionInput by remember(clientConfig.searchVersion) {
        mutableStateOf(clientConfig.searchVersion)
    }
    var onboardingVersionInput by remember(clientConfig.onboardingVersion) {
        mutableStateOf(clientConfig.onboardingVersion)
    }
    var osVersionInput by remember(clientConfig.androidOsVersion) {
        mutableStateOf(clientConfig.androidOsVersion)
    }
    var validationError by remember { mutableStateOf<String?>(null) }
    var anyFieldFocused by remember { mutableStateOf(false) }

    LaunchedEffect(expanded) {
        if (expanded) {
            delay(200L)
            bringIntoViewRequester.bringIntoView()
        }
    }

    LaunchedEffect(anyFieldFocused, isImeVisible) {
        if (anyFieldFocused && isImeVisible) {
            delay(120L)
            bringIntoViewRequester.bringIntoView()
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
            .testTag("caller_id_compat_card"),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = c.surface,
        border = BorderStroke(1.dp, c.outline)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = metrics.cardPaddingHorizontal, vertical = AppSpacing.s75)
                    .testTag("caller_id_compat_toggle"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(c.surfaceMuted),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PhosphorIcons.SlidersHorizontal,
                        contentDescription = null,
                        tint = c.inkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(AppSpacing.s100))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.caller_id_compat_title),
                        style = t.body3,
                        color = c.inkPrimary
                    )
                    Text(
                        text = "v${clientConfig.searchVersion} · Android ${clientConfig.androidOsVersion}",
                        style = t.monoCaption,
                        color = c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (clientConfig.isCustom) c.mintSoft else c.surfaceMuted
                ) {
                    Text(
                        text = stringResource(
                            if (clientConfig.isCustom) {
                                R.string.caller_id_compat_badge_custom
                            } else {
                                R.string.caller_id_compat_badge_default
                            }
                        ),
                        style = t.caption4,
                        color = if (clientConfig.isCustom) c.mintOnSoft else c.inkSecondary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(AppSpacing.s50))
                Icon(
                    imageVector = if (expanded) PhosphorIcons.CaretUp else PhosphorIcons.CaretDown,
                    contentDescription = null,
                    tint = c.inkTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(if (reducedMotion) 0 else 160)) + expandVertically(),
                exit = fadeOut(tween(if (reducedMotion) 0 else 120)) + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = metrics.cardPaddingHorizontal,
                            vertical = AppSpacing.s100
                        ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                ) {
                    HorizontalDivider(color = c.outline)
                    Text(
                        text = stringResource(R.string.caller_id_compat_subtitle),
                        style = t.caption5,
                        color = c.inkSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                    ) {
                        OutlinedTextField(
                            value = searchVersionInput,
                            onValueChange = {
                                searchVersionInput = it.filter { ch -> ch.isDigit() || ch == '.' }.take(11)
                                validationError = null
                            },
                            label = { Text(stringResource(R.string.caller_id_compat_search_version_label)) },
                            singleLine = true,
                            textStyle = t.monoCaption.copy(color = c.inkPrimary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(AppRadius.xl),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = c.mint,
                                unfocusedBorderColor = c.outline,
                                focusedTextColor = c.inkPrimary,
                                unfocusedTextColor = c.inkPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusEvent { state ->
                                    anyFieldFocused = state.isFocused
                                    if (state.isFocused) {
                                        coroutineScope.launch {
                                            delay(180L)
                                            bringIntoViewRequester.bringIntoView()
                                        }
                                    }
                                }
                                .testTag("caller_id_compat_search_input")
                        )
                        OutlinedTextField(
                            value = osVersionInput,
                            onValueChange = {
                                osVersionInput = it.filter { ch -> ch.isDigit() || ch == '.' }.take(5)
                                validationError = null
                            },
                            label = { Text(stringResource(R.string.caller_id_compat_os_version_label)) },
                            singleLine = true,
                            textStyle = t.monoCaption.copy(color = c.inkPrimary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(AppRadius.xl),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = c.mint,
                                unfocusedBorderColor = c.outline,
                                focusedTextColor = c.inkPrimary,
                                unfocusedTextColor = c.inkPrimary
                            ),
                            modifier = Modifier
                                .weight(0.75f)
                                .onFocusEvent { state ->
                                    anyFieldFocused = state.isFocused
                                    if (state.isFocused) {
                                        coroutineScope.launch {
                                            delay(180L)
                                            bringIntoViewRequester.bringIntoView()
                                        }
                                    }
                                }
                                .testTag("caller_id_compat_os_input")
                        )
                    }

                    OutlinedTextField(
                        value = onboardingVersionInput,
                        onValueChange = {
                            onboardingVersionInput = it.filter { ch -> ch.isDigit() || ch == '.' }.take(11)
                            validationError = null
                        },
                        label = { Text(stringResource(R.string.caller_id_compat_onboarding_version_label)) },
                        singleLine = true,
                        textStyle = t.monoCaption.copy(color = c.inkPrimary),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                                validationError = onSaveConfig(
                                    onboardingVersionInput,
                                    searchVersionInput,
                                    osVersionInput
                                )
                            }
                        ),
                        shape = RoundedCornerShape(AppRadius.xl),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = c.mint,
                            unfocusedBorderColor = c.outline,
                            focusedTextColor = c.inkPrimary,
                            unfocusedTextColor = c.inkPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusEvent { state ->
                                anyFieldFocused = state.isFocused
                                if (state.isFocused) {
                                    coroutineScope.launch {
                                        delay(180L)
                                        bringIntoViewRequester.bringIntoView()
                                    }
                                }
                            }
                            .testTag("caller_id_compat_onboarding_input")
                    )

                    if (!validationError.isNullOrBlank()) {
                        Text(
                            text = validationError.orEmpty(),
                            style = t.caption5,
                            color = c.destructive,
                            modifier = Modifier.testTag("caller_id_compat_error")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                                validationError = onSaveConfig(
                                    onboardingVersionInput,
                                    searchVersionInput,
                                    osVersionInput
                                )
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.mint,
                                contentColor = c.onAccent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .pressScale()
                                .testTag("caller_id_compat_save_button")
                        ) {
                            Text(
                                text = stringResource(R.string.caller_id_compat_save_cta),
                                style = t.caption3
                            )
                        }
                        TextButton(
                            onClick = {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                                validationError = null
                                onResetDefaults()
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("caller_id_compat_reset_button")
                        ) {
                            Text(
                                text = stringResource(R.string.caller_id_compat_reset_cta),
                                style = t.caption3,
                                color = c.inkSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}
