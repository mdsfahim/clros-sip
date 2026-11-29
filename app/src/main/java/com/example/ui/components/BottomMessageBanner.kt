package com.example.ui.components

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.FeatureSuggestion
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.pressScale
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * Visual and behavioral defaults for CLros Phone's translucent floating bottom banners.
 */
object BottomMessageBannerDefaults {
    const val SURFACE_ALPHA = 0.82f
    const val BORDER_ALPHA = 0.14f
    const val DUPLICATE_COOLDOWN_MS = 2_500L
    val CornerRadius = AppRadius.xl
    val MaxWidth = 560.dp
    val ShadowElevation = 6.dp
}

/**
 * Suppresses repeated triggers of the same bottom message while it is already visible or within
 * a short cooldown window, while allowing distinct messages to immediately replace the active one.
 */
class BottomMessageDeduplicator(
    private val cooldownMs: Long = BottomMessageBannerDefaults.DUPLICATE_COOLDOWN_MS
) {
    private var activeMessage: String? = null
    private var lastShownMessage: String? = null
    private var lastShownAtMs: Long = Long.MIN_VALUE

    /**
     * Returns the trimmed message if it should be displayed now, or `null` if it is blank or a
     * short-term duplicate of the active / recently shown message.
     */
    fun offer(rawMessage: String, nowMs: Long): String? {
        val normalized = rawMessage.trim()
        if (normalized.isEmpty()) return null
        if (normalized == activeMessage) return null

        val withinCooldown = normalized == lastShownMessage &&
            lastShownAtMs != Long.MIN_VALUE &&
            (nowMs - lastShownAtMs) in 0L until cooldownMs
        if (withinCooldown) return null

        activeMessage = normalized
        lastShownMessage = normalized
        lastShownAtMs = nowMs
        return normalized
    }

    /**
     * Marks a displayed message as finished without clobbering a newer replacement message.
     */
    fun onDismissed(message: String) {
        if (activeMessage == message) {
            activeMessage = null
        }
    }
}

/**
 * Collects bottom message emissions without blocking the upstream flow:
 * - Same message triggered repeatedly while visible or within [BottomMessageBannerDefaults.DUPLICATE_COOLDOWN_MS]
 *   is dropped so only one message is shown.
 * - Distinct messages dismiss the current snackbar and appear immediately.
 */
suspend fun collectDeduplicatedBottomMessages(
    messages: Flow<String>,
    snackbarHostState: SnackbarHostState,
    deduplicator: BottomMessageDeduplicator = BottomMessageDeduplicator(),
    clockMs: () -> Long = SystemClock::elapsedRealtime
) = coroutineScope {
    var activeDisplayJob: Job? = null
    messages.collect { raw ->
        val accepted = deduplicator.offer(raw, clockMs()) ?: return@collect
        activeDisplayJob?.cancel()
        snackbarHostState.currentSnackbarData?.dismiss()
        activeDisplayJob = launch {
            try {
                snackbarHostState.showSnackbar(
                    message = accepted,
                    duration = SnackbarDuration.Short
                )
            } finally {
                deduplicator.onDismissed(accepted)
            }
        }
    }
}

/**
 * Shared rounded-corner, subtly translucent (`82%` opacity) floating container for all in-app
 * bottom banners. Intentionally built with a plain [Box] (no Material [Surface] pointer-input
 * interceptor) so touches and scrolls pass straight through to the screen underneath, while any
 * explicit interactive buttons placed inside remain tappable.
 */
@Composable
fun TranslucentBottomBannerSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val c = LocalAppColors.current
    val shape = RoundedCornerShape(BottomMessageBannerDefaults.CornerRadius)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = BottomMessageBannerDefaults.MaxWidth)
            .shadow(
                elevation = BottomMessageBannerDefaults.ShadowElevation,
                shape = shape,
                clip = false
            )
            .clip(shape)
            .background(c.bannerBg.copy(alpha = BottomMessageBannerDefaults.SURFACE_ALPHA))
            .border(
                border = BorderStroke(
                    width = 1.dp,
                    color = c.bannerText.copy(alpha = BottomMessageBannerDefaults.BORDER_ALPHA)
                ),
                shape = shape
            )
    ) {
        CompositionLocalProvider(LocalContentColor provides c.bannerText) {
            content()
        }
    }
}

/**
 * Styled floating [SnackbarHost] matching CLros Phone's rounded-corner translucent bottom banners.
 */
@Composable
fun AppBottomSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    SnackbarHost(
        hostState = hostState,
        modifier = modifier
    ) { snackbarData ->
        val actionLabel = snackbarData.visuals.actionLabel
        TranslucentBottomBannerSurface(
            modifier = Modifier
                .padding(horizontal = AppSpacing.s200)
                .testTag("bottom_message_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = AppSpacing.s200,
                        end = if (actionLabel != null) AppSpacing.s75 else AppSpacing.s200,
                        top = if (actionLabel != null) AppSpacing.s50 else AppSpacing.s100,
                        bottom = if (actionLabel != null) AppSpacing.s50 else AppSpacing.s100
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = snackbarData.visuals.message,
                    style = t.body4,
                    color = c.bannerText,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (actionLabel != null) {
                    TextButton(
                        onClick = { snackbarData.performAction() },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .pressScale()
                            .testTag("bottom_message_action_button")
                    ) {
                        Text(
                            text = actionLabel,
                            style = t.buttonMd,
                            color = c.mint
                        )
                    }
                }
            }
        }
    }
}

/**
 * One-time floating suggestion banner displayed on the main dialer screen for Call Recording setup
 * (when OS restricts recording), Auto Call Recording (after 3 recordings), and Floating Call
 * Overlay (after 3 completed calls).
 */
@Composable
fun FloatingFeatureSuggestionBanner(
    suggestion: FeatureSuggestion,
    onAction: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    val icon: ImageVector
    val iconTint = when (suggestion) {
        FeatureSuggestion.CALL_RECORDING_SETUP -> c.warning
        FeatureSuggestion.AUTO_CALL_RECORDING -> c.mint
        FeatureSuggestion.FLOATING_CALL_OVERLAY -> c.mint
    }
    val title: String
    val body: String
    val actionLabel: String
    when (suggestion) {
        FeatureSuggestion.CALL_RECORDING_SETUP -> {
            icon = PhosphorIcons.Record
            title = stringResource(R.string.suggestion_rec_setup_title)
            body = stringResource(R.string.suggestion_rec_setup_body)
            actionLabel = stringResource(R.string.suggestion_rec_setup_action)
        }
        FeatureSuggestion.AUTO_CALL_RECORDING -> {
            icon = PhosphorIcons.Record
            title = stringResource(R.string.suggestion_auto_record_title)
            body = stringResource(R.string.suggestion_auto_record_body)
            actionLabel = stringResource(R.string.suggestion_auto_record_action)
        }
        FeatureSuggestion.FLOATING_CALL_OVERLAY -> {
            icon = PhosphorIcons.Stack
            title = stringResource(R.string.suggestion_floating_overlay_title)
            body = stringResource(R.string.suggestion_floating_overlay_body)
            actionLabel = stringResource(R.string.suggestion_floating_overlay_action)
        }
    }

    TranslucentBottomBannerSurface(
        modifier = modifier.testTag("feature_suggestion_banner_${suggestion.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppSpacing.s100,
                    end = AppSpacing.s50,
                    top = AppSpacing.s75,
                    bottom = AppSpacing.s75
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(AppSpacing.s100))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = t.body4,
                    color = c.bannerText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = body,
                    style = t.caption5,
                    color = c.bannerText.copy(alpha = 0.82f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onAction,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pressScale()
                    .testTag("feature_suggestion_action_button")
            ) {
                Text(
                    text = actionLabel,
                    style = t.buttonSm,
                    color = c.mint
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(48.dp)
                    .pressScale()
                    .testTag("feature_suggestion_dismiss_button")
            ) {
                Icon(
                    imageVector = PhosphorIcons.X,
                    contentDescription = stringResource(R.string.suggestion_dismiss_cd),
                    tint = c.bannerText.copy(alpha = 0.72f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
