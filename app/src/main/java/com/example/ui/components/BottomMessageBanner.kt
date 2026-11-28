package com.example.ui.components

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppTextStyles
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
 * Shared rounded-corner, subtly translucent (`82%` opacity) surface for all in-app bottom banners
 * (status snackbars and undo bars) so underlying UI stays softly visible while text stays crisp.
 */
@Composable
fun TranslucentBottomBannerSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val c = LocalAppColors.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = BottomMessageBannerDefaults.MaxWidth),
        shape = RoundedCornerShape(BottomMessageBannerDefaults.CornerRadius),
        color = c.bannerBg.copy(alpha = BottomMessageBannerDefaults.SURFACE_ALPHA),
        contentColor = c.bannerText,
        border = BorderStroke(
            width = 1.dp,
            color = c.bannerText.copy(alpha = BottomMessageBannerDefaults.BORDER_ALPHA)
        ),
        tonalElevation = 0.dp,
        shadowElevation = BottomMessageBannerDefaults.ShadowElevation,
        content = content
    )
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
