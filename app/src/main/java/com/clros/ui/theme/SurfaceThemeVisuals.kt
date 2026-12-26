package com.clros.ui.theme

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Returns the effective translucent or opaque fill color for floating chrome under [policy].
 */
fun resolveChromeContainerColor(
    baseColor: Color,
    policy: SurfaceEffectPolicy,
    isDark: Boolean
): Color {
    return when (policy.theme) {
        AppSurfaceTheme.DEFAULT -> baseColor
        AppSurfaceTheme.FROSTED_GLASS -> {
            val tinted = if (isDark) lerp(baseColor, Color.White, 0.06f) else lerp(baseColor, Color.White, 0.42f)
            tinted.copy(alpha = policy.chromeOpacity)
        }
        AppSurfaceTheme.LIQUID_GLASS -> {
            val tinted = lerp(baseColor, Color(0xFF1B5749), 0.24f)
            tinted.copy(alpha = policy.chromeOpacity)
        }
        AppSurfaceTheme.CLAY -> {
            if (isDark) lerp(baseColor, Color.White, 0.06f) else lerp(baseColor, Color.White, 0.35f)
        }
    }
}

/**
 * Returns the crisp perimeter border for floating chrome and cards under [policy].
 */
fun resolveChromeBorder(
    colors: AppColorPalette,
    policy: SurfaceEffectPolicy,
    width: Dp = 1.dp
): BorderStroke {
    return when (policy.theme) {
        AppSurfaceTheme.DEFAULT -> BorderStroke(width, colors.outline)
        AppSurfaceTheme.FROSTED_GLASS -> {
            val rimColor = if (colors.isDark) {
                Color.White.copy(alpha = 0.20f)
            } else {
                Color.White.copy(alpha = 0.88f)
            }
            BorderStroke(width, rimColor)
        }
        AppSurfaceTheme.LIQUID_GLASS -> {
            val lg = resolveLiquidGlassTokens(colors.mint)
            val brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.56f),
                    lg.rimGlow.copy(alpha = 0.44f),
                    lg.emeraldGlow.copy(alpha = 0.28f),
                    lg.accent.copy(alpha = 0.42f),
                    Color.White.copy(alpha = 0.34f)
                )
            )
            BorderStroke(width = if (policy.realThemeEffectsEnabled) 1.25.dp else 1.dp, brush = brush)
        }
        AppSurfaceTheme.CLAY -> {
            val brush = Brush.linearGradient(
                colors = if (colors.isDark) {
                    listOf(
                        Color.White.copy(alpha = 0.22f),
                        Color.Black.copy(alpha = 0.32f)
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.94f),
                        Color(0xFFC5CBE0).copy(alpha = 0.52f)
                    )
                }
            )
            BorderStroke(1.dp, brush)
        }
    }
}

/**
 * Draws the full-screen atmospheric ambient backdrop for the active [AppSurfaceTheme]:
 * - [AppSurfaceTheme.DEFAULT]: flat solid background unchanged.
 * - [AppSurfaceTheme.FROSTED_GLASS]: airy light canvas with soft colorful blurred blobs (smoky slate in Dark).
 * - [AppSurfaceTheme.LIQUID_GLASS]: deep forest teal -> emerald green gradient adapting to the active palette.
 * - [AppSurfaceTheme.CLAY]: soft cool matte lavender-grey (or plum-charcoal) canvas with subtle tonal depth.
 *
 * Purely static when "Real theme effects" is Off; gently drifting luminous orbs when On.
 */
@Composable
fun Modifier.surfaceAmbientBackground(
    colors: AppColorPalette = LocalAppColors.current,
    policy: SurfaceEffectPolicy = LocalSurfaceEffectPolicy.current
): Modifier {
    if (policy.theme == AppSurfaceTheme.DEFAULT) {
        return this.background(colors.background)
    }

    val drift = if (policy.useAmbientMotion) {
        val transition = rememberInfiniteTransition(label = "surface_ambient_drift")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "surface_ambient_phase"
        ).value
    } else {
        0f
    }

    return this.drawBehind {
        val w = size.width
        val h = size.height
        val angle = drift * 2f * PI.toFloat()
        val dx = sin(angle) * w * 0.045f
        val dy = cos(angle) * h * 0.035f

        when (policy.theme) {
            AppSurfaceTheme.FROSTED_GLASS -> {
                if (colors.isDark) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF131726),
                                Color(0xFF1A1E30),
                                Color(0xFF151925)
                            )
                        )
                    )
                    drawAmbientBlob(
                        center = Offset(w * 0.16f + dx, h * 0.12f + dy),
                        radius = w * 0.62f,
                        color = Color(0xFF6366F1).copy(alpha = 0.28f)
                    )
                    drawAmbientBlob(
                        center = Offset(w * 0.88f - dx, h * 0.26f - dy),
                        radius = w * 0.56f,
                        color = Color(0xFFFB923C).copy(alpha = 0.18f)
                    )
                    drawAmbientBlob(
                        center = Offset(w * 0.22f - dy, h * 0.72f + dx),
                        radius = w * 0.64f,
                        color = Color(0xFF38BDF8).copy(alpha = 0.20f)
                    )
                    drawAmbientBlob(
                        center = Offset(w * 0.80f + dx, h * 0.86f - dy),
                        radius = w * 0.58f,
                        color = colors.mint.copy(alpha = 0.18f)
                    )
                } else {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFECEFF6),
                                Color(0xFFF3F2F8),
                                Color(0xFFE7ECF5)
                            )
                        )
                    )
                    drawAmbientBlob(
                        center = Offset(w * 0.12f + dx, h * 0.10f + dy),
                        radius = w * 0.66f,
                        color = Color(0xFFA78BFA).copy(alpha = 0.34f)
                    )
                    drawAmbientBlob(
                        center = Offset(w * 0.90f - dx, h * 0.24f - dy),
                        radius = w * 0.58f,
                        color = Color(0xFFFDAD6B).copy(alpha = 0.30f)
                    )
                    drawAmbientBlob(
                        center = Offset(w * 0.18f - dy, h * 0.58f + dx),
                        radius = w * 0.62f,
                        color = Color(0xFF7DD3FC).copy(alpha = 0.30f)
                    )
                    drawAmbientBlob(
                        center = Offset(w * 0.84f + dx, h * 0.74f - dy),
                        radius = w * 0.64f,
                        color = Color(0xFFC4B5FD).copy(alpha = 0.32f)
                    )
                    drawAmbientBlob(
                        center = Offset(w * 0.45f - dx, h * 0.92f + dy),
                        radius = w * 0.54f,
                        color = colors.mint.copy(alpha = 0.22f)
                    )
                }
            }

            AppSurfaceTheme.LIQUID_GLASS -> {
                val lg = resolveLiquidGlassTokens(colors.mint)
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            lg.bgTop,
                            lg.bgMid,
                            lg.bgBottom,
                            lg.bgTop
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(w, h)
                    )
                )
                drawAmbientBlob(
                    center = Offset(w * 0.16f + dx, h * 0.16f + dy),
                    radius = w * 0.68f,
                    color = lg.orbSecondary.copy(alpha = 0.36f)
                )
                drawAmbientBlob(
                    center = Offset(w * 0.86f - dx, h * 0.22f - dy),
                    radius = w * 0.66f,
                    color = lg.orbPrimary.copy(alpha = 0.40f)
                )
                drawAmbientBlob(
                    center = Offset(w * 0.50f + dy, h * 0.48f - dx),
                    radius = w * 0.72f,
                    color = lg.orbTertiary.copy(alpha = 0.24f)
                )
                drawAmbientBlob(
                    center = Offset(w * 0.18f - dx, h * 0.84f + dy),
                    radius = w * 0.66f,
                    color = lg.accent.copy(alpha = 0.32f)
                )
                drawAmbientBlob(
                    center = Offset(w * 0.82f + dx, h * 0.86f - dy),
                    radius = w * 0.58f,
                    color = lg.emeraldGlow.copy(alpha = 0.28f)
                )
            }

            AppSurfaceTheme.CLAY -> {
                if (colors.isDark) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF222436),
                                Color(0xFF1C1E2C)
                            )
                        )
                    )
                    drawAmbientBlob(
                        center = Offset(w * 0.18f + dx * 0.5f, h * 0.14f),
                        radius = w * 0.70f,
                        color = Color(0xFF6D5BD0).copy(alpha = 0.12f)
                    )
                    drawAmbientBlob(
                        center = Offset(w * 0.84f - dx * 0.5f, h * 0.82f),
                        radius = w * 0.66f,
                        color = colors.mint.copy(alpha = 0.08f)
                    )
                } else {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFF0F1F8),
                                Color(0xFFE8EAF3),
                                Color(0xFFECEBF5)
                            )
                        )
                    )
                    drawAmbientBlob(
                        center = Offset(w * 0.14f + dx * 0.4f, h * 0.10f),
                        radius = w * 0.72f,
                        color = Color(0xFFD8D4FA).copy(alpha = 0.45f)
                    )
                    drawAmbientBlob(
                        center = Offset(w * 0.88f - dx * 0.4f, h * 0.30f),
                        radius = w * 0.62f,
                        color = Color(0xFFFDE2D0).copy(alpha = 0.36f)
                    )
                    drawAmbientBlob(
                        center = Offset(w * 0.24f, h * 0.86f),
                        radius = w * 0.68f,
                        color = Color(0xFFD4F3E8).copy(alpha = 0.34f)
                    )
                }
            }

            AppSurfaceTheme.DEFAULT -> Unit
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAmbientBlob(
    center: Offset,
    radius: Float,
    color: Color
) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                color,
                color.copy(alpha = color.alpha * 0.42f),
                Color.Transparent
            ),
            center = center,
            radius = radius
        ),
        radius = radius,
        center = center
    )
}

/**
 * Unified styled surface treatment for scrolling list cards, grouped settings panels,
 * and secondary cards (lightweight static drawing when "Real theme effects" is Off;
 * richer translucency, layered shadows, and glow when On).
 */
@Composable
fun Modifier.surfaceCardContainer(
    shape: Shape,
    baseColor: Color,
    colors: AppColorPalette = LocalAppColors.current,
    policy: SurfaceEffectPolicy = LocalSurfaceEffectPolicy.current,
    selected: Boolean = false,
    selectedAccent: Color = colors.mint,
    cornerRadiusDp: Dp? = null
): Modifier {
    if (policy.theme == AppSurfaceTheme.DEFAULT) return this

    val liquidTokens = remember(colors.mint, policy.theme) {
        if (policy.theme == AppSurfaceTheme.LIQUID_GLASS) resolveLiquidGlassTokens(colors.mint) else null
    }
    val shadowDp = policy.cardShadowElevationDp.dp
    val shadowModifier = if (shadowDp > 0.dp && (policy.useClayDepth || policy.realThemeEffectsEnabled)) {
        Modifier.shadow(
            elevation = shadowDp,
            shape = shape,
            clip = false,
            ambientColor = when (policy.theme) {
                AppSurfaceTheme.CLAY -> if (colors.isDark) Color.Black.copy(alpha = 0.50f) else Color(0xFF9EA6C8).copy(alpha = 0.34f)
                AppSurfaceTheme.LIQUID_GLASS -> (liquidTokens?.shadowTint ?: Color(0xFF041916)).copy(alpha = 0.55f)
                else -> if (colors.isDark) Color.Black.copy(alpha = 0.40f) else Color(0xFF8C97B5).copy(alpha = 0.22f)
            },
            spotColor = when (policy.theme) {
                AppSurfaceTheme.CLAY -> if (colors.isDark) Color.Black.copy(alpha = 0.62f) else Color(0xFF8F98BF).copy(alpha = 0.40f)
                AppSurfaceTheme.LIQUID_GLASS -> if (selected) selectedAccent.copy(alpha = 0.42f) else (liquidTokens?.emeraldGlow ?: Color(0xFF10B981)).copy(alpha = 0.38f)
                else -> if (colors.isDark) Color.Black.copy(alpha = 0.45f) else Color(0xFF7B87A6).copy(alpha = 0.24f)
            }
        )
    } else {
        Modifier
    }

    val fillBrush = remember(baseColor, colors.isDark, policy, selected, selectedAccent, liquidTokens) {
        when (policy.theme) {
            AppSurfaceTheme.FROSTED_GLASS -> {
                val baseTop = if (selected) lerp(baseColor, selectedAccent, 0.14f) else baseColor
                val top = (if (colors.isDark) lerp(baseTop, Color.White, 0.08f) else lerp(baseTop, Color.White, 0.50f))
                    .copy(alpha = (policy.cardOpacity + 0.06f).coerceAtMost(0.98f))
                val bottom = baseTop.copy(alpha = policy.cardOpacity)
                Brush.verticalGradient(listOf(top, bottom))
            }
            AppSurfaceTheme.LIQUID_GLASS -> {
                val lg = liquidTokens ?: resolveLiquidGlassTokens(colors.mint)
                val base = if (selected) lerp(baseColor, selectedAccent, 0.22f) else baseColor
                val top = lerp(base, lg.cardTopTint, 0.36f).copy(alpha = (policy.cardOpacity + 0.08f).coerceAtMost(0.96f))
                val mid = base.copy(alpha = policy.cardOpacity)
                val bottom = lerp(base, lg.cardBottomTint, 0.40f).copy(alpha = (policy.cardOpacity + 0.04f).coerceAtMost(0.96f))
                Brush.linearGradient(listOf(top, mid, bottom))
            }
            AppSurfaceTheme.CLAY -> {
                val base = if (selected) lerp(baseColor, selectedAccent, 0.18f) else baseColor
                val top = if (colors.isDark) lerp(base, Color.White, 0.10f) else lerp(base, Color.White, 0.65f)
                val bottom = if (colors.isDark) lerp(base, Color.Black, 0.18f) else lerp(base, Color(0xFFD5D9EC), 0.42f)
                Brush.linearGradient(listOf(top, base, bottom))
            }
            AppSurfaceTheme.DEFAULT -> Brush.verticalGradient(listOf(baseColor, baseColor))
        }
    }

    val innerHighlightModifier = when (policy.theme) {
        AppSurfaceTheme.LIQUID_GLASS -> Modifier.drawWithContent {
            drawContent()
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (policy.realThemeEffectsEnabled) 0.18f else 0.11f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.38f
                )
            )
        }
        AppSurfaceTheme.CLAY -> Modifier.drawWithContent {
            drawContent()
            val strokePx = (if (policy.realThemeEffectsEnabled) 2.dp else 1.5.dp).toPx()
            val inset = strokePx / 2f
            val r = (cornerRadiusDp?.toPx() ?: 24.dp.toPx()).coerceAtMost(size.minDimension / 2f)
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = if (colors.isDark) {
                        listOf(
                            Color.White.copy(alpha = 0.18f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.28f)
                        )
                    } else {
                        listOf(
                            Color.White.copy(alpha = 0.88f),
                            Color.Transparent,
                            Color(0xFFB8C0DC).copy(alpha = 0.42f)
                        )
                    }
                ),
                topLeft = Offset(inset, inset),
                size = Size(
                    width = (size.width - strokePx).coerceAtLeast(0f),
                    height = (size.height - strokePx).coerceAtLeast(0f)
                ),
                cornerRadius = CornerRadius(r, r),
                style = Stroke(width = strokePx)
            )
        }
        else -> Modifier
    }

    val borderStroke = if (selected) {
        BorderStroke(
            width = 1.5.dp,
            brush = Brush.linearGradient(
                listOf(
                    selectedAccent.copy(alpha = 0.92f),
                    lerp(selectedAccent, Color.White, 0.45f).copy(alpha = 0.72f)
                )
            )
        )
    } else {
        resolveChromeBorder(colors, policy, width = 1.dp)
    }

    return this
        .then(shadowModifier)
        .clip(shape)
        .background(fillBrush, shape)
        .then(innerHighlightModifier)
        .border(borderStroke, shape)
}

/**
 * Applies background surface treatment strictly to floating chrome (pills, rails, dialpad bar,
 * incoming call card, and overlays) while keeping inner text and icons 100% opaque and sharp.
 */
@Composable
fun Modifier.surfaceChromeBackground(
    shape: Shape,
    baseColor: Color,
    colors: AppColorPalette = LocalAppColors.current,
    policy: SurfaceEffectPolicy = LocalSurfaceEffectPolicy.current,
    elevationOverride: Dp? = null
): Modifier {
    if (policy.theme == AppSurfaceTheme.DEFAULT) return this

    val liquidTokens = remember(colors.mint, policy.theme) {
        if (policy.theme == AppSurfaceTheme.LIQUID_GLASS) resolveLiquidGlassTokens(colors.mint) else null
    }
    val effectiveShadow = elevationOverride ?: policy.dynamicShadowElevationDp.dp
    val shadowModifier = if (effectiveShadow > 0.dp) {
        Modifier.shadow(
            elevation = effectiveShadow,
            shape = shape,
            clip = false,
            ambientColor = when (policy.theme) {
                AppSurfaceTheme.CLAY -> if (colors.isDark) Color.Black.copy(alpha = 0.52f) else Color(0xFF98A0C4).copy(alpha = 0.36f)
                AppSurfaceTheme.LIQUID_GLASS -> (liquidTokens?.shadowTint ?: Color(0xFF041916)).copy(alpha = 0.62f)
                else -> if (colors.isDark) Color.Black.copy(alpha = 0.45f) else Color(0xFF7D87A6).copy(alpha = 0.22f)
            },
            spotColor = when (policy.theme) {
                AppSurfaceTheme.CLAY -> if (colors.isDark) Color.Black.copy(alpha = 0.62f) else Color(0xFF8892BA).copy(alpha = 0.42f)
                AppSurfaceTheme.LIQUID_GLASS -> (liquidTokens?.emeraldGlow ?: Color(0xFF10B981)).copy(alpha = 0.46f)
                else -> if (colors.isDark) Color.Black.copy(alpha = 0.50f) else Color(0xFF7580A2).copy(alpha = 0.26f)
            }
        )
    } else {
        Modifier
    }

    val livePhase = if (policy.useLiveShader || policy.useAnimatedGradient) {
        val transition = rememberInfiniteTransition(label = "liquid_glass_phase")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4800, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "liquid_glass_shimmer"
        ).value
    } else {
        0.35f
    }

    val bgBrush: Brush = remember(baseColor, colors.isDark, colors.mint, policy, livePhase, liquidTokens) {
        when (policy.theme) {
            AppSurfaceTheme.FROSTED_GLASS -> {
                val top = resolveChromeContainerColor(
                    if (colors.isDark) lerp(baseColor, Color.White, 0.12f) else lerp(baseColor, Color.White, 0.54f),
                    policy,
                    colors.isDark
                )
                val bottom = resolveChromeContainerColor(baseColor, policy, colors.isDark)
                Brush.verticalGradient(listOf(top, bottom))
            }
            AppSurfaceTheme.LIQUID_GLASS -> {
                val lg = liquidTokens ?: resolveLiquidGlassTokens(colors.mint)
                if (policy.useLiveShader && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    buildLiquidGlassAgslBrush(
                        baseColor = baseColor,
                        accentColor = lg.rimGlow,
                        isDark = true,
                        alpha = policy.chromeOpacity,
                        phase = livePhase
                    )
                } else {
                    val shift = if (policy.useAnimatedGradient) (livePhase - 0.5f) * 0.22f else 0f
                    val c1 = lerp(baseColor, lg.chromeHighlightTint, 0.34f + shift.coerceAtLeast(0f))
                        .copy(alpha = (policy.chromeOpacity + 0.08f).coerceAtMost(0.96f))
                    val c2 = lerp(baseColor, lg.bgMid, 0.38f)
                        .copy(alpha = policy.chromeOpacity)
                    val c3 = lerp(baseColor, lg.cardBottomTint, 0.48f)
                        .copy(alpha = (policy.chromeOpacity + 0.05f).coerceAtMost(0.96f))
                    Brush.linearGradient(listOf(c1, c2, c3))
                }
            }
            AppSurfaceTheme.CLAY -> {
                val top = if (colors.isDark) lerp(baseColor, Color.White, 0.12f) else lerp(baseColor, Color.White, 0.70f)
                val bottom = if (colors.isDark) lerp(baseColor, Color.Black, 0.20f) else lerp(baseColor, Color(0xFFD2D7EB), 0.44f)
                Brush.linearGradient(listOf(top, baseColor, bottom))
            }
            AppSurfaceTheme.DEFAULT -> Brush.verticalGradient(listOf(baseColor, baseColor))
        }
    }

    val specularOverlayModifier = if (policy.useSpecularRim) {
        Modifier.drawWithContent {
            drawContent()
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (policy.realThemeEffectsEnabled) 0.24f else 0.15f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.42f
                )
            )
        }
    } else {
        Modifier
    }

    val clayInnerHighlightModifier = if (policy.useClayDepth) {
        Modifier.drawWithContent {
            drawContent()
            val inset = 1.dp.toPx()
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = if (colors.isDark) {
                        listOf(
                            Color.White.copy(alpha = 0.18f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.28f)
                        )
                    } else {
                        listOf(
                            Color.White.copy(alpha = 0.88f),
                            Color.Transparent,
                            Color(0xFFB5BCD8).copy(alpha = 0.42f)
                        )
                    }
                ),
                topLeft = Offset(inset, inset),
                size = Size(
                    width = (size.width - inset * 2f).coerceAtLeast(0f),
                    height = (size.height - inset * 2f).coerceAtLeast(0f)
                ),
                cornerRadius = CornerRadius(size.minDimension / 2f, size.minDimension / 2f),
                style = Stroke(width = 1.75.dp.toPx())
            )
        }
    } else {
        Modifier
    }

    val borderStroke = resolveChromeBorder(colors, policy)

    return this
        .then(shadowModifier)
        .clip(shape)
        .background(bgBrush, shape)
        .then(specularOverlayModifier)
        .then(clayInnerHighlightModifier)
        .border(borderStroke, shape)
}

/**
 * Active navigation pill styling aligned to the 3 reference pictures:
 * - [AppSurfaceTheme.DEFAULT]: flat `mintSoft` fill.
 * - [AppSurfaceTheme.FROSTED_GLASS]: solid vivid user accent circle/pill (matches bold orange pill).
 * - [AppSurfaceTheme.LIQUID_GLASS]: glowing user-accent + emerald gradient pill with crisp reflective rim.
 * - [AppSurfaceTheme.CLAY]: puffy raised 3D molded accent button with soft inner bevel and drop shadow.
 */
@Composable
fun Modifier.activeNavPillBackground(
    selected: Boolean,
    shape: Shape,
    colors: AppColorPalette = LocalAppColors.current,
    policy: SurfaceEffectPolicy = LocalSurfaceEffectPolicy.current
): Modifier {
    if (!selected) return this
    return when (policy.theme) {
        AppSurfaceTheme.DEFAULT -> this.background(colors.mintSoft, shape)
        AppSurfaceTheme.FROSTED_GLASS -> this
            .then(
                if (policy.realThemeEffectsEnabled) {
                    Modifier.shadow(
                        elevation = 6.dp,
                        shape = shape,
                        ambientColor = colors.mint.copy(alpha = 0.40f),
                        spotColor = colors.mint.copy(alpha = 0.45f)
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(colors.mint, shape)
        AppSurfaceTheme.LIQUID_GLASS -> {
            val endHue = lerp(colors.mint, Color(0xFF10B981), 0.48f)
            this
                .shadow(
                    elevation = if (policy.realThemeEffectsEnabled) 10.dp else 4.dp,
                    shape = shape,
                    ambientColor = endHue.copy(alpha = 0.55f),
                    spotColor = colors.mint.copy(alpha = 0.55f)
                )
                .clip(shape)
                .background(
                    brush = Brush.linearGradient(
                        listOf(
                            lerp(colors.mint, Color.White, 0.14f),
                            colors.mint,
                            endHue
                        )
                    ),
                    shape = shape
                )
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.72f),
                            Color(0xFF6EE7B7).copy(alpha = 0.38f),
                            Color.White.copy(alpha = 0.18f)
                        )
                    ),
                    shape = shape
                )
        }
        AppSurfaceTheme.CLAY -> this.clayInteractiveSurface(
            shape = shape,
            baseColor = colors.mint,
            isDark = colors.isDark,
            policy = policy,
            elevationDp = if (policy.realThemeEffectsEnabled) 8.dp else 4.dp
        )
    }
}

fun resolveActiveNavIconTint(
    selected: Boolean,
    colors: AppColorPalette,
    theme: AppSurfaceTheme
): Color {
    if (!selected) return colors.inkSecondary
    return when (theme) {
        AppSurfaceTheme.DEFAULT -> colors.mintOnSoft
        AppSurfaceTheme.FROSTED_GLASS,
        AppSurfaceTheme.LIQUID_GLASS,
        AppSurfaceTheme.CLAY -> colors.onAccent
    }
}

/**
 * Soft matte raised 3D static gradient style strictly for key interactive controls
 * (floating dialpad circle, call/end-call buttons, active nav pill, and avatars).
 */
@Composable
fun Modifier.clayInteractiveSurface(
    shape: Shape,
    baseColor: Color,
    isDark: Boolean = LocalAppColors.current.isDark,
    policy: SurfaceEffectPolicy = LocalSurfaceEffectPolicy.current,
    elevationDp: Dp? = null
): Modifier {
    if (policy.theme == AppSurfaceTheme.DEFAULT) {
        return this
    }
    if (policy.theme == AppSurfaceTheme.FROSTED_GLASS) {
        return this
            .then(
                if (policy.realThemeEffectsEnabled) {
                    Modifier.shadow(
                        elevation = elevationDp ?: 8.dp,
                        shape = shape,
                        ambientColor = baseColor.copy(alpha = 0.35f),
                        spotColor = baseColor.copy(alpha = 0.40f)
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(
                brush = Brush.linearGradient(
                    listOf(
                        lerp(baseColor, Color.White, 0.14f),
                        baseColor
                    )
                ),
                shape = shape
            )
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = if (isDark) 0.32f else 0.72f),
                shape = shape
            )
    }
    if (policy.theme == AppSurfaceTheme.LIQUID_GLASS) {
        val endTone = lerp(baseColor, Color(0xFF10B981), 0.36f)
        return this
            .shadow(
                elevation = elevationDp ?: if (policy.realThemeEffectsEnabled) 12.dp else 6.dp,
                shape = shape,
                ambientColor = endTone.copy(alpha = 0.48f),
                spotColor = baseColor.copy(alpha = 0.52f)
            )
            .clip(shape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        lerp(baseColor, Color.White, 0.20f).copy(alpha = 0.94f),
                        baseColor.copy(alpha = 0.90f),
                        endTone.copy(alpha = 0.94f)
                    )
                ),
                shape = shape
            )
            .border(
                width = 1.1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.72f),
                        Color(0xFF6EE7B7).copy(alpha = 0.42f),
                        Color.White.copy(alpha = 0.22f)
                    )
                ),
                shape = shape
            )
    }

    val shadowDepth = elevationDp ?: if (policy.realThemeEffectsEnabled) 11.dp else 6.dp
    val highlightTop = lerp(baseColor, Color.White, if (isDark) 0.22f else 0.42f)
    val shadowBottom = lerp(baseColor, Color.Black, if (isDark) 0.26f else 0.18f)

    return this
        .shadow(
            elevation = shadowDepth,
            shape = shape,
            clip = false,
            ambientColor = if (isDark) Color.Black.copy(alpha = 0.50f) else shadowBottom.copy(alpha = 0.30f),
            spotColor = if (isDark) Color.Black.copy(alpha = 0.60f) else shadowBottom.copy(alpha = 0.38f)
        )
        .clip(shape)
        .background(
            brush = Brush.linearGradient(
                colors = listOf(highlightTop, baseColor, shadowBottom)
            ),
            shape = shape
        )
        .border(
            width = 1.25.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isDark) 0.36f else 0.80f),
                    Color.Black.copy(alpha = if (isDark) 0.34f else 0.14f)
                )
            ),
            shape = shape
        )
}

/**
 * Miniature swatch preview used inside ThemeSettingsScreen option cards so users can immediately
 * recognize Frosted Glass blobs, palette-adaptive forest-teal/emerald Liquid Glass, and puffy pastel Clay.
 */
@Composable
fun SurfacePresetSwatchPreview(
    preset: AppSurfaceTheme,
    accentColor: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val swatchShape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .size(42.dp)
            .clip(swatchShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            when (preset) {
                AppSurfaceTheme.DEFAULT -> {
                    drawRect(if (isDark) Color(0xFF272727) else Color(0xFFECEEED))
                    drawRoundRect(
                        color = accentColor,
                        topLeft = Offset(w * 0.22f, h * 0.52f),
                        size = Size(w * 0.56f, h * 0.28f),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
                AppSurfaceTheme.FROSTED_GLASS -> {
                    drawRect(if (isDark) Color(0xFF171B2B) else Color(0xFFEBEEF6))
                    drawAmbientBlob(Offset(w * 0.22f, h * 0.22f), w * 0.58f, Color(0xFFA78BFA).copy(alpha = 0.72f))
                    drawAmbientBlob(Offset(w * 0.84f, h * 0.74f), w * 0.54f, Color(0xFFFB923C).copy(alpha = 0.68f))
                    drawRoundRect(
                        color = if (isDark) Color(0x88242B42) else Color(0xBBFFFFFF),
                        topLeft = Offset(w * 0.14f, h * 0.24f),
                        size = Size(w * 0.72f, h * 0.52f),
                        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
                    )
                    drawCircle(
                        color = accentColor,
                        radius = w * 0.13f,
                        center = Offset(w * 0.34f, h * 0.50f)
                    )
                }
                AppSurfaceTheme.LIQUID_GLASS -> {
                    val lg = resolveLiquidGlassTokens(accentColor)
                    drawRect(
                        Brush.linearGradient(
                            listOf(lg.bgTop, lg.bgMid, lg.bgBottom)
                        )
                    )
                    drawAmbientBlob(Offset(w * 0.18f, h * 0.24f), w * 0.60f, lg.orbSecondary.copy(alpha = 0.72f))
                    drawAmbientBlob(Offset(w * 0.86f, h * 0.78f), w * 0.62f, lg.orbPrimary.copy(alpha = 0.70f))
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            listOf(Color(0x66FFFFFF), lg.emeraldGlow.copy(alpha = 0.20f))
                        ),
                        topLeft = Offset(w * 0.14f, h * 0.22f),
                        size = Size(w * 0.72f, h * 0.56f),
                        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
                    )
                    drawRoundRect(
                        color = lg.rimGlow.copy(alpha = 0.85f),
                        topLeft = Offset(w * 0.14f, h * 0.22f),
                        size = Size(w * 0.72f, h * 0.56f),
                        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawCircle(
                        color = lg.accent,
                        radius = w * 0.13f,
                        center = Offset(w * 0.66f, h * 0.50f)
                    )
                }
                AppSurfaceTheme.CLAY -> {
                    drawRect(if (isDark) Color(0xFF232538) else Color(0xFFEAEBF5))
                    val cardColor = if (isDark) Color(0xFF323550) else Color(0xFFF6F7FD)
                    val topTint = lerp(accentColor, Color.White, 0.35f)
                    val bottomTint = lerp(accentColor, Color.Black, 0.18f)
                    drawRoundRect(
                        color = if (isDark) Color(0x80000000) else Color(0x459DA6CC),
                        topLeft = Offset(w * 0.18f, h * 0.26f),
                        size = Size(w * 0.68f, h * 0.56f),
                        cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx())
                    )
                    drawRoundRect(
                        color = cardColor,
                        topLeft = Offset(w * 0.14f, h * 0.20f),
                        size = Size(w * 0.68f, h * 0.56f),
                        cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx())
                    )
                    drawCircle(
                        brush = Brush.linearGradient(listOf(topTint, accentColor, bottomTint)),
                        radius = w * 0.17f,
                        center = Offset(w * 0.48f, h * 0.48f)
                    )
                }
            }
        }
    }
}

/**
 * Applies a subtle soft backdrop blur decoration to a non-text background layer (Android 12+ only).
 * Never call this on a container holding text or scrolling list items.
 */
fun Modifier.optionalSurfaceBlurLayer(policy: SurfaceEffectPolicy): Modifier {
    return if (policy.blurRadiusDp > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        this.blur(policy.blurRadiusDp.dp)
    } else {
        this
    }
}

private const val LIQUID_GLASS_AGSL_SHADER = """
uniform float2 iResolution;
uniform float iTime;
uniform half4 iBaseColor;
uniform half4 iAccentColor;
uniform float iAlpha;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(iResolution, float2(1.0));
    float wave = sin((uv.x * 3.14159 * 1.4) + (uv.y * 2.2) + iTime * 6.28318) * 0.5 + 0.5;
    float rim = smoothstep(0.0, 0.42, 1.0 - uv.y) * 0.22;
    float glint = pow(clamp(1.0 - distance(uv, float2(0.18 + 0.34 * sin(iTime * 6.28318), 0.14)), 0.0, 1.0), 3.0) * 0.28;
    half3 mixed = mix(iBaseColor.rgb, iAccentColor.rgb, half(wave * 0.16));
    mixed += half3(rim + glint);
    return half4(clamp(mixed, half3(0.0), half3(1.0)), half(iAlpha));
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun buildLiquidGlassAgslBrush(
    baseColor: Color,
    accentColor: Color,
    isDark: Boolean,
    alpha: Float,
    phase: Float
): Brush {
    return runCatching {
        val shader = RuntimeShader(LIQUID_GLASS_AGSL_SHADER)
        shader.setFloatUniform("iResolution", 640f, 180f)
        shader.setFloatUniform("iTime", phase)
        shader.setColorUniform(
            "iBaseColor",
            android.graphics.Color.argb(
                255,
                (baseColor.red * 255f).toInt().coerceIn(0, 255),
                (baseColor.green * 255f).toInt().coerceIn(0, 255),
                (baseColor.blue * 255f).toInt().coerceIn(0, 255)
            )
        )
        shader.setColorUniform(
            "iAccentColor",
            android.graphics.Color.argb(
                255,
                (accentColor.red * 255f).toInt().coerceIn(0, 255),
                (accentColor.green * 255f).toInt().coerceIn(0, 255),
                (accentColor.blue * 255f).toInt().coerceIn(0, 255)
            )
        )
        shader.setFloatUniform("iAlpha", alpha.coerceIn(0.45f, 0.96f))
        ShaderBrush(shader)
    }.getOrElse {
        Brush.linearGradient(
            listOf(
                lerp(baseColor, Color.White, if (isDark) 0.18f else 0.42f).copy(alpha = alpha),
                lerp(baseColor, accentColor, 0.12f).copy(alpha = alpha),
                baseColor.copy(alpha = alpha)
            )
        )
    }
}
