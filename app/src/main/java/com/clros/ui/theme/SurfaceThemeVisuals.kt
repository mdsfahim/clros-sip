package com.clros.ui.theme

import android.os.Build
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

    val shadowDp = policy.cardShadowElevationDp.dp
    val shadowModifier = if (shadowDp > 0.dp && (policy.useClayDepth || policy.realThemeEffectsEnabled)) {
        Modifier.shadow(
            elevation = shadowDp,
            shape = shape,
            clip = false,
            ambientColor = when (policy.theme) {
                AppSurfaceTheme.CLAY -> if (colors.isDark) Color.Black.copy(alpha = 0.50f) else Color(0xFF9EA6C8).copy(alpha = 0.34f)
                else -> if (colors.isDark) Color.Black.copy(alpha = 0.40f) else Color(0xFF8C97B5).copy(alpha = 0.22f)
            },
            spotColor = when (policy.theme) {
                AppSurfaceTheme.CLAY -> if (colors.isDark) Color.Black.copy(alpha = 0.62f) else Color(0xFF8F98BF).copy(alpha = 0.40f)
                else -> if (colors.isDark) Color.Black.copy(alpha = 0.45f) else Color(0xFF7B87A6).copy(alpha = 0.24f)
            }
        )
    } else {
        Modifier
    }

    val fillBrush = remember(baseColor, colors.isDark, policy, selected, selectedAccent) {
        when (policy.theme) {
            AppSurfaceTheme.FROSTED_GLASS -> {
                val baseTop = if (selected) lerp(baseColor, selectedAccent, 0.14f) else baseColor
                val top = (if (colors.isDark) lerp(baseTop, Color.White, 0.08f) else lerp(baseTop, Color.White, 0.50f))
                    .copy(alpha = (policy.cardOpacity + 0.06f).coerceAtMost(0.98f))
                val bottom = baseTop.copy(alpha = policy.cardOpacity)
                Brush.verticalGradient(listOf(top, bottom))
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

    val effectiveShadow = elevationOverride ?: policy.dynamicShadowElevationDp.dp
    val shadowModifier = if (effectiveShadow > 0.dp) {
        Modifier.shadow(
            elevation = effectiveShadow,
            shape = shape,
            clip = false,
            ambientColor = when (policy.theme) {
                AppSurfaceTheme.CLAY -> if (colors.isDark) Color.Black.copy(alpha = 0.52f) else Color(0xFF98A0C4).copy(alpha = 0.36f)
                else -> if (colors.isDark) Color.Black.copy(alpha = 0.45f) else Color(0xFF7D87A6).copy(alpha = 0.22f)
            },
            spotColor = when (policy.theme) {
                AppSurfaceTheme.CLAY -> if (colors.isDark) Color.Black.copy(alpha = 0.62f) else Color(0xFF8892BA).copy(alpha = 0.42f)
                else -> if (colors.isDark) Color.Black.copy(alpha = 0.50f) else Color(0xFF7580A2).copy(alpha = 0.26f)
            }
        )
    } else {
        Modifier
    }

    val bgBrush: Brush = remember(baseColor, colors.isDark, policy) {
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
 * Active navigation pill styling aligned to the surface theme presets:
 * - [AppSurfaceTheme.DEFAULT]: flat `mintSoft` fill.
 * - [AppSurfaceTheme.FROSTED_GLASS]: solid vivid user accent circle/pill.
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
 * recognize Frosted Glass blobs and puffy pastel Clay.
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
