package com.clros.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.clros.R
import com.clros.ui.theme.LocalSurfaceEffectPolicy
import com.clros.data.BangladeshNumberUtils
import com.clros.data.local.CallDirection
import com.clros.data.local.CallLogEntity
import com.clros.ui.theme.AppColorSource
import com.clros.ui.theme.LocalAppColorSource
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.avatarColorForName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Six semantic avatar variants matching the CLros visual identity guide:
 * - 1a [SAVED_INITIAL]: Saved contact with a displayable initial letter (Latin or Bangla)
 * - 1b [SAVED_SILHOUETTE]: Saved contact with no letter (digits/symbols only)
 * - 2 [UNSAVED]: Unsaved unknown caller
 * - 3a [WARNING]: Unsaved caller with suspicious short/missed ring burst
 * - 3b [WARNING_MANY_CALLS]: Unsaved caller with high-frequency repeated calls
 * - 4 [SPAM]: Blocked or manually marked Spam caller
 */
enum class CallerAvatarKind {
    SAVED_INITIAL,
    SAVED_SILHOUETTE,
    UNSAVED,
    WARNING,
    WARNING_MANY_CALLS,
    SPAM
}

/**
 * Script family used to choose the matching bundled display font for [CallerAvatarKind.SAVED_INITIAL].
 */
enum class AvatarLetterScript {
    LATIN_SERIF,
    BANGLA,
    OTHER
}

data class CallerAvatarSpec(
    val kind: CallerAvatarKind,
    val initial: String? = null,
    val repeatCountLabel: String? = null
)

data class CallerBurstStats(
    val totalCalls24h: Int = 0,
    val missedOrShortCalls24h: Int = 0
)

object CallerAvatarColors {
    val CreamForeground = Color(0xFFFFFDF4)
    val UnsavedSlate = Color(0xFF5F6B7A)
    val WarningAmber = Color(0xFFC98200)
    val ManyCallsOrange = Color(0xFFE4571B)
    val SpamRed = Color(0xFFC62828)
}

object CallerAvatarResolver {
    const val SUSPICIOUS_MISSED_OR_SHORT_THRESHOLD = 3
    const val MANY_CALLS_THRESHOLD = 6
    const val MANY_CALLS_CAP = 25
    const val SHORT_CALL_MAX_SECONDS = 10
    const val WINDOW_24H_MILLIS = 24L * 60L * 60L * 1000L

    /**
     * Extracts the first displayable alphabetic character (Latin, Bangla, or other Unicode letter).
     * Returns `null` for digit-only or symbol-only contact names so [CallerAvatarKind.SAVED_SILHOUETTE]
     * is used cleanly.
     */
    fun extractDisplayInitial(displayName: String?): String? {
        val trimmed = displayName?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val first = trimmed.first()
        if (!first.isLetter()) return null
        return if (first in 'a'..'z' || first in 'A'..'Z') {
            first.uppercaseChar().toString()
        } else {
            first.toString()
        }
    }

    /**
     * Classifies the display initial's script so English letters use Noto Serif and
     * Bangla letters (U+0980..U+09FF) use Noto Serif Bengali.
     */
    fun detectLetterScript(initial: String?): AvatarLetterScript {
        val ch = initial?.trim()?.firstOrNull() ?: return AvatarLetterScript.OTHER
        return when {
            ch in '\u0980'..'\u09FF' -> AvatarLetterScript.BANGLA
            ch in 'A'..'Z' || ch in 'a'..'z' -> AvatarLetterScript.LATIN_SERIF
            else -> AvatarLetterScript.OTHER
        }
    }

    /**
     * Returns true for avatar variants that use the 5-layer wave-cutout weave & soft drop shadow
     * (saved-contact letters and saved-contact silhouette). Unsaved, Warning, Many-Calls, and Spam
     * intentionally keep their original crisp safety rendering.
     */
    fun usesWaveCutoutStyle(kind: CallerAvatarKind): Boolean {
        return kind == CallerAvatarKind.SAVED_INITIAL || kind == CallerAvatarKind.SAVED_SILHOUETTE
    }

    /**
     * Derives a subtle darkened drop-shadow tint matching the SVG `<feDropShadow>` (`38%` alpha)
     * adapted dynamically to any background hue in the default, system, or custom color palette.
     */
    fun computeAdaptiveShadowColor(bgColor: Color): Color {
        return Color(
            red = (bgColor.red * 0.28f).coerceIn(0f, 1f),
            green = (bgColor.green * 0.28f).coerceIn(0f, 1f),
            blue = (bgColor.blue * 0.28f).coerceIn(0f, 1f),
            alpha = 0.38f
        )
    }

    /**
     * Resolves the avatar kind and badge metadata for a contact or call log entry.
     */
    fun resolve(
        isSavedContact: Boolean,
        displayName: String?,
        isBlockedOrSpam: Boolean = false,
        recentCallCount24h: Int = 0,
        recentMissedOrShortCount24h: Int = 0
    ): CallerAvatarSpec {
        if (isBlockedOrSpam) {
            return CallerAvatarSpec(kind = CallerAvatarKind.SPAM)
        }
        if (isSavedContact) {
            val initial = extractDisplayInitial(displayName)
            return if (initial != null) {
                CallerAvatarSpec(kind = CallerAvatarKind.SAVED_INITIAL, initial = initial)
            } else {
                CallerAvatarSpec(kind = CallerAvatarKind.SAVED_SILHOUETTE)
            }
        }
        if (recentCallCount24h >= MANY_CALLS_THRESHOLD) {
            val label = if (recentCallCount24h >= MANY_CALLS_CAP) {
                "${MANY_CALLS_CAP}+"
            } else {
                "${recentCallCount24h}+"
            }
            return CallerAvatarSpec(
                kind = CallerAvatarKind.WARNING_MANY_CALLS,
                repeatCountLabel = label
            )
        }
        if (recentMissedOrShortCount24h >= SUSPICIOUS_MISSED_OR_SHORT_THRESHOLD) {
            return CallerAvatarSpec(kind = CallerAvatarKind.WARNING)
        }
        return CallerAvatarSpec(kind = CallerAvatarKind.UNSAVED)
    }

    /**
     * Resolves the avatar background color according to the active theme color source:
     * - [CallerAvatarKind.UNSAVED], [CallerAvatarKind.WARNING], [CallerAvatarKind.WARNING_MANY_CALLS],
     *   and [CallerAvatarKind.SPAM] ALWAYS retain their fixed semantic safety colors.
     * - Saved contacts use varied multi-color backgrounds when [colorSource] is [AppColorSource.DEFAULT],
     *   and adopt the single active theme accent color when set to [AppColorSource.SYSTEM] or
     *   [AppColorSource.CUSTOM].
     */
    fun resolveBackgroundColor(
        spec: CallerAvatarSpec,
        seedKey: String,
        colorSource: AppColorSource,
        themeAccentColor: Color
    ): Color {
        return when (spec.kind) {
            CallerAvatarKind.UNSAVED -> CallerAvatarColors.UnsavedSlate
            CallerAvatarKind.WARNING -> CallerAvatarColors.WarningAmber
            CallerAvatarKind.WARNING_MANY_CALLS -> CallerAvatarColors.ManyCallsOrange
            CallerAvatarKind.SPAM -> CallerAvatarColors.SpamRed
            CallerAvatarKind.SAVED_INITIAL,
            CallerAvatarKind.SAVED_SILHOUETTE -> when (colorSource) {
                AppColorSource.DEFAULT -> avatarColorForName(seedKey)
                AppColorSource.SYSTEM,
                AppColorSource.CUSTOM -> themeAccentColor
            }
        }
    }

    /**
     * Computes 24-hour call frequency stats per canonical number key for local repeated-call
     * warning detection without any network requests.
     */
    fun computeRecentBurstStats(
        logs: List<CallLogEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): Map<String, CallerBurstStats> {
        val cutoff = nowMillis - WINDOW_24H_MILLIS
        val totals = HashMap<String, Int>()
        val suspicious = HashMap<String, Int>()
        logs.forEach { log ->
            if (log.timestampMillis < cutoff) return@forEach
            val key = BangladeshNumberUtils.canonicalKey(log.number).ifBlank { log.number.trim() }
            if (key.isEmpty()) return@forEach
            totals[key] = (totals[key] ?: 0) + 1
            val isSuspicious = log.callDirection == CallDirection.MISSED ||
                (log.callDirection == CallDirection.INCOMING && log.durationSeconds in 0..SHORT_CALL_MAX_SECONDS)
            if (isSuspicious) {
                suspicious[key] = (suspicious[key] ?: 0) + 1
            }
        }
        return totals.mapValues { (key, count) ->
            CallerBurstStats(
                totalCalls24h = count,
                missedOrShortCalls24h = suspicious[key] ?: 0
            )
        }
    }
}

private data class GlyphLayoutMetrics(
    val textSize512: Float,
    val drawX512: Float,
    val baselineY512: Float
)

/**
 * Process-wide cache for bundled avatar display fonts and optically centered glyph layout metrics
 * (computed in the 512×512 virtual SVG canvas so list scrolling stays allocation-free).
 */
private object AvatarDisplayFontCache {
    @Volatile
    private var notoSerif: Typeface? = null

    @Volatile
    private var notoSerifBengali: Typeface? = null

    private val layoutCache = ConcurrentHashMap<String, GlyphLayoutMetrics>()

    fun typefaceFor(context: Context, script: AvatarLetterScript): Typeface {
        return when (script) {
            AvatarLetterScript.BANGLA -> {
                notoSerifBengali ?: synchronized(this) {
                    notoSerifBengali ?: loadBundledFont(
                        context = context,
                        fontResId = R.font.noto_serif_bengali,
                        fallback = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    ).also { notoSerifBengali = it }
                }
            }
            AvatarLetterScript.LATIN_SERIF,
            AvatarLetterScript.OTHER -> {
                notoSerif ?: synchronized(this) {
                    notoSerif ?: loadBundledFont(
                        context = context,
                        fontResId = R.font.noto_serif,
                        fallback = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                    ).also { notoSerif = it }
                }
            }
        }
    }

    private fun loadBundledFont(context: Context, fontResId: Int, fallback: Typeface): Typeface {
        val loaded = runCatching { ResourcesCompat.getFont(context, fontResId) }.getOrNull()
        val base = loaded ?: return fallback
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(base, 700, false)
        } else {
            Typeface.create(base, Typeface.BOLD)
        }
    }

    fun resolveGlyphMetrics(
        letter: String,
        script: AvatarLetterScript,
        typeface: Typeface
    ): GlyphLayoutMetrics {
        val cacheKey = "${script.name}:$letter"
        layoutCache[cacheKey]?.let { return it }

        // Measure in 512×512 SVG reference units and optically fit & center to match the SVG guide
        val baseTextSize = when (script) {
            AvatarLetterScript.BANGLA -> 268f
            AvatarLetterScript.LATIN_SERIF -> 296f
            AvatarLetterScript.OTHER -> 270f
        }
        val maxInkWidth = 258f
        val maxInkHeight = 232f

        val measurePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = baseTextSize
            textAlign = Paint.Align.LEFT
            style = Paint.Style.FILL_AND_STROKE
            strokeWidth = boldStrokeWidth512(script)
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }

        val bounds = Rect()
        measurePaint.getTextBounds(letter, 0, letter.length, bounds)
        val rawWidth = bounds.width().toFloat().coerceAtLeast(1f)
        val rawHeight = bounds.height().toFloat().coerceAtLeast(1f)

        val fitScale = minOf(
            1f,
            maxInkWidth / rawWidth,
            maxInkHeight / rawHeight
        )
        val finalSize = baseTextSize * fitScale
        if (fitScale < 0.999f) {
            measurePaint.textSize = finalSize
            measurePaint.getTextBounds(letter, 0, letter.length, bounds)
        }

        val targetCenterX = 256f
        val targetCenterY = if (script == AvatarLetterScript.BANGLA) 258f else 256f
        val drawX = targetCenterX - (bounds.left + bounds.right) / 2f
        val baselineY = targetCenterY - (bounds.top + bounds.bottom) / 2f

        val computed = GlyphLayoutMetrics(
            textSize512 = finalSize,
            drawX512 = drawX,
            baselineY512 = baselineY
        )
        layoutCache[cacheKey] = computed
        return computed
    }

    fun boldStrokeWidth512(script: AvatarLetterScript): Float {
        return when (script) {
            AvatarLetterScript.BANGLA -> 10.5f
            AvatarLetterScript.LATIN_SERIF -> 9.5f
            AvatarLetterScript.OTHER -> 8.5f
        }
    }
}

private const val HANDSET_SVG_PATH =
    "M298.9 200l69.8 147.2 29.3 63.4c5.5-1.9 11.5-6.5 16.4-9.8 5.3-3.5 10.7-6.6 15.6-10.6 " +
        "11.9-9.7 19.5-24.1 21.3-39.3 2.2-17.3-5.3-32.6-12.3-47.9l-14.7-31.7-17-36.5" +
        "c-4.8-10.2-9.7-22.8-16.1-32-14.7-20.8-39.7-28.2-63.1-18.1l-19.3 9.4" +
        "c-3.2 1.7-7.3 3.3-9.9 5.9z" +
        "M769.7 785.4c-1.2-1.4-3-2.3-4.5-3.4l-9.2-6.6-37.9-27.9" +
        "c-31-23.1-62-46.1-93.2-68.9l-26-19.3c-3.8-2.7-7.7-5.7-12-7.7l-7.2 6.8" +
        "c-8.3 7-18.7 11.1-29.7 10.1-16.7-1.5-31.4-12.5-44.4-22.2" +
        "-18.3-13.7-34.7-29.4-50-46.4-6.5-7.2-13.2-14.4-19.2-22.1" +
        "-19.5-24.9-36.7-51.6-51.3-79.8-7-13.7-15.8-30-16.2-45.7" +
        "-.3-11.8 5.6-21.8 13.5-30.2-.4-5-5.4-13.8-7.7-18.5l-9.9-20.6-21.4-46.3-37.8-79.6" +
        "-21.3-44.8-2-.9c-5.3 3.5-10 8.3-14.6 12.7-15.5 15-28.7 31.7-38.4 51.1" +
        "-22.2 44.2-24.6 95.3-16.4 143.4 13.9 81.6 51.6 158.2 99.1 225.4" +
        " 11.5 16.3 24.4 31.5 37.4 46.6 14.5 16.9 30.1 32.7 46.5 47.6l15.3 14 17.2 13.7" +
        "c38.2 30 81.2 55.6 127.7 70.2 47.8 15 98.4 19.1 145.5-.6" +
        " 22.7-9.5 42.9-23 60.2-40.5 2.5-2.5 7.1-6.3 7.9-9.6z" +
        "M598.7 636.7l84.8 62.2 61 45.2 27.3 20.5 7.1 5.5c1.1 .8 2.1 .7 3.4 .7l6.2-8.3" +
        "c5.8-7.7 12-15.5 15.4-24.6 8.2-21.4 2.1-46.2-13.7-62.4-5.7-5.7-12.5-10.3-19-15" +
        "l-30.1-22.1-31.8-23.4c-8.1-5.9-16-12.2-25-16.7-16.4-8.1-36-9.4-51.9 .9" +
        "-4.8 3.1-9 7-12.9 11.2l-12.4 14.8-7.6 9.4-.8 2.1z"

private val parsedHandsetPath: Path by lazy {
    PathParser().parsePathString(HANDSET_SVG_PATH).toPath()
}

/**
 * Precomputed 512×512 Android paths for the 4 continuous wave-cutout ribbons (from SVG line 14,
 * already shifted by `translate(0, -14)` so draw passes stay allocation-free).
 */
private val waveCutoutPaths512: List<Pair<AndroidPath, Float>> by lazy {
    val shiftY = -14f
    listOf(
        AndroidPath().apply {
            moveTo(-10f, 88f + shiftY)
            cubicTo(40f, 228f + shiftY, 100f, 304f + shiftY, 160f, 307f + shiftY)
            cubicTo(180f, 309f + shiftY, 198f, 308f + shiftY, 215f, 306f + shiftY)
            cubicTo(262f, 300f + shiftY, 285f, 272f + shiftY, 320f, 246f + shiftY)
            cubicTo(370f, 208f + shiftY, 440f, 188f + shiftY, 522f, 206f + shiftY)
        } to 11f,
        AndroidPath().apply {
            moveTo(-10f, 170f + shiftY)
            cubicTo(50f, 268f + shiftY, 105f, 330f + shiftY, 168f, 338f + shiftY)
            cubicTo(188f, 341f + shiftY, 208f, 340f + shiftY, 228f, 337f + shiftY)
            cubicTo(275f, 329f + shiftY, 300f, 310f + shiftY, 335f, 290f + shiftY)
            cubicTo(385f, 260f + shiftY, 460f, 268f + shiftY, 522f, 330f + shiftY)
        } to 9f,
        AndroidPath().apply {
            moveTo(-10f, 244f + shiftY)
            cubicTo(60f, 328f + shiftY, 118f, 364f + shiftY, 180f, 369f + shiftY)
            cubicTo(200f, 371f + shiftY, 222f, 370f + shiftY, 245f, 367f + shiftY)
            cubicTo(290f, 359f + shiftY, 315f, 343f + shiftY, 345f, 332f + shiftY)
            cubicTo(400f, 312f + shiftY, 450f, 340f + shiftY, 485f, 420f + shiftY)
        } to 7f,
        AndroidPath().apply {
            moveTo(-10f, 312f + shiftY)
            cubicTo(70f, 378f + shiftY, 130f, 396f + shiftY, 195f, 400f + shiftY)
            cubicTo(215f, 402f + shiftY, 240f, 401f + shiftY, 265f, 397f + shiftY)
            cubicTo(300f, 391f + shiftY, 320f, 380f + shiftY, 352f, 368f + shiftY)
            cubicTo(380f, 358f + shiftY, 410f, 372f + shiftY, 428f, 410f + shiftY)
        } to 5f
    )
}

/**
 * Precomputed 512×512 Android path for the saved-contact person shoulders silhouette.
 */
private val personShouldersAndroidPath512: AndroidPath by lazy {
    AndroidPath().apply {
        moveTo(120f, 390f)
        cubicTo(120f, 322f, 180f, 278f, 256f, 278f)
        cubicTo(332f, 278f, 392f, 322f, 392f, 390f)
        quadTo(392f, 412f, 370f, 417f)
        quadTo(256f, 442f, 142f, 417f)
        quadTo(120f, 412f, 120f, 390f)
        close()
    }
}

private val srcAtopXfermode: PorterDuffXfermode by lazy {
    PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
}

/**
 * Process-wide bounded memory cache for contact avatar bitmaps decoded from Android Contacts
 * `photoUri` strings. Keeps list scrolling smooth (60fps) without allocating or re-decoding on
 * the main thread.
 */
object ContactPhotoCache {
    private const val DEFAULT_MAX_CACHE_KB = 4 * 1024

    private val cache = object : LruCache<String, Bitmap>(DEFAULT_MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    private val missingUris: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())

    fun applyBudgetKb(maxKb: Int) {
        runCatching { cache.resize(maxKb.coerceIn(512, 12 * 1024)) }
    }

    fun trimMemory(clearAll: Boolean) {
        if (clearAll) {
            cache.evictAll()
            missingUris.clear()
        } else {
            runCatching { cache.trimToSize((cache.size() / 2).coerceAtLeast(0)) }
        }
    }

    fun getCached(uri: String): Bitmap? = cache.get(uri)

    fun isKnownMissing(uri: String): Boolean = missingUris.contains(uri)

    suspend fun load(context: Context, uriString: String, maxEdgePx: Int = 160): Bitmap? {
        cache.get(uriString)?.let { return it }
        if (missingUris.contains(uriString)) return null
        val decoded = withContext(Dispatchers.IO) {
            decodeSampledContactPhoto(context.applicationContext, uriString, maxEdgePx)
        }
        if (decoded != null) {
            cache.put(uriString, decoded)
            missingUris.remove(uriString)
        } else {
            missingUris.add(uriString)
        }
        return decoded
    }

    private fun decodeSampledContactPhoto(context: Context, uriString: String, maxEdgePx: Int): Bitmap? {
        return runCatching {
            val uri = Uri.parse(uriString)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            var sampleSize = 1
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            if (maxDim > maxEdgePx && maxEdgePx > 0) {
                while ((maxDim / (sampleSize * 2)) >= maxEdgePx) {
                    sampleSize *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }.getOrNull()
    }
}

@Composable
fun rememberContactPhotoBitmap(
    photoUri: String?,
    maxEdgePx: Int = com.clros.data.DevicePerformanceProfile.current.avatarMaxEdgePx
): Bitmap? {
    val cleanUri = photoUri?.takeIf { it.isNotBlank() } ?: return null
    val context = LocalContext.current
    var bitmap by remember(cleanUri) { mutableStateOf(ContactPhotoCache.getCached(cleanUri)) }
    LaunchedEffect(cleanUri) {
        if (bitmap == null && !ContactPhotoCache.isKnownMissing(cleanUri)) {
            bitmap = ContactPhotoCache.load(context, cleanUri, maxEdgePx)
        }
    }
    return bitmap
}

/**
 * Coordinates memory sizing and background trimming across avatar bitmap caches.
 */
object AvatarCacheManager {
    fun applyBudgets(photoCacheKb: Int, waveAvatarCacheKb: Int) {
        ContactPhotoCache.applyBudgetKb(photoCacheKb)
        WaveAvatarBitmapCache.applyBudgetKb(waveAvatarCacheKb)
    }

    fun trimMemory(clearAll: Boolean) {
        ContactPhotoCache.trimMemory(clearAll)
        WaveAvatarBitmapCache.trimMemory(clearAll)
    }
}

/**
 * Process-wide bounded memory cache for rendered wave-motif avatar [ImageBitmap]s.
 * Eliminates per-frame Bezier [Path] allocations, shadow blur shaders, and offscreen `saveLayer`
 * FBO switches during LazyColumn scrolling on Android 11 ARM64 while keeping pixels identical.
 */
private object WaveAvatarBitmapCache {
    private const val DEFAULT_MAX_CACHE_KB = 3 * 1024

    private val cache = object : LruCache<String, ImageBitmap>(DEFAULT_MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return ((value.width * value.height * 4) / 1024).coerceAtLeast(1)
        }
    }

    fun applyBudgetKb(maxKb: Int) {
        runCatching { cache.resize(maxKb.coerceIn(512, 8 * 1024)) }
    }

    fun trimMemory(clearAll: Boolean) {
        if (clearAll) {
            cache.evictAll()
        } else {
            runCatching { cache.trimToSize((cache.size() / 2).coerceAtLeast(0)) }
        }
    }

    fun getOrRender(
        spec: CallerAvatarSpec,
        initialScript: AvatarLetterScript,
        letterTypeface: Typeface?,
        bgColor: Color,
        targetPx: Int,
        density: Density,
        layoutDirection: LayoutDirection
    ): ImageBitmap? {
        val clampedPx = targetPx.coerceIn(48, 256)
        val key = "${spec.kind.ordinal}|${spec.initial.orEmpty()}|${spec.repeatCountLabel.orEmpty()}|${bgColor.toArgb()}|$clampedPx"
        cache.get(key)?.let { return it }

        return runCatching {
            val androidBitmap = Bitmap.createBitmap(clampedPx, clampedPx, Bitmap.Config.ARGB_8888)
            val imageBitmap = androidBitmap.asImageBitmap()
            val composeCanvas = ComposeCanvas(imageBitmap)
            val drawSize = Size(clampedPx.toFloat(), clampedPx.toFloat())
            CanvasDrawScope().draw(
                density = density,
                layoutDirection = layoutDirection,
                canvas = composeCanvas,
                size = drawSize
            ) {
                drawWaveAvatarLayers(
                    spec = spec,
                    initialScript = initialScript,
                    letterTypeface = letterTypeface,
                    bgColor = bgColor
                )
            }
            cache.put(key, imageBitmap)
            imageBitmap
        }.getOrNull()
    }
}

private fun DrawScope.drawWaveAvatarLayers(
    spec: CallerAvatarSpec,
    initialScript: AvatarLetterScript,
    letterTypeface: Typeface?,
    bgColor: Color
) {
    val s = this.size.minDimension / 512f
    // 1. Base circle fill
    drawRect(color = bgColor)

    // 2. Signature wave motif (exact 9-wave cutout geometry for saved contacts;
    //    existing motif preserved unchanged for Unsaved, Warning, Many-Calls, Spam)
    if (CallerAvatarResolver.usesWaveCutoutStyle(spec.kind)) {
        drawSavedAvatarWaveMotif(s)
    } else {
        drawSignatureWaveMotif(s)
    }

    // 3. Foreground glyph in #FFFDF4
    when (spec.kind) {
        CallerAvatarKind.SAVED_INITIAL -> {
            drawWaveCutoutInitialGlyph(
                letter = spec.initial ?: "?",
                script = initialScript,
                typeface = letterTypeface ?: Typeface.create(Typeface.SERIF, Typeface.BOLD),
                bgColor = bgColor,
                s = s
            )
        }
        CallerAvatarKind.SAVED_SILHOUETTE -> {
            drawWaveCutoutPersonSilhouette(
                bgColor = bgColor,
                s = s
            )
        }
        CallerAvatarKind.UNSAVED -> {
            drawPersonSilhouette(bgColor = bgColor, s = s)
            drawQuestionBadge(bgColor = bgColor, s = s)
        }
        CallerAvatarKind.WARNING -> {
            drawWarningTriangle(bgColor = bgColor, s = s)
        }
        CallerAvatarKind.WARNING_MANY_CALLS -> {
            drawManyCallsGlyph(
                countLabel = spec.repeatCountLabel ?: "25+",
                bgColor = bgColor,
                s = s
            )
        }
        CallerAvatarKind.SPAM -> {
            drawSpamGlyph(bgColor = bgColor, s = s)
        }
    }
}

/**
 * Renders the circular wave-motif caller avatar across Contacts, Recents, T9 Suggestions,
 * Call/Contact Details, and Active/Incoming Call screens.
 */
@Composable
fun CallerWaveAvatar(
    spec: CallerAvatarSpec,
    seedKey: String,
    size: Dp,
    modifier: Modifier = Modifier,
    photoBitmap: Bitmap? = null,
    photoUri: String? = null,
    contentDescriptionText: String? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val resolvedPhotoBitmap = photoBitmap
        ?: if (spec.kind != CallerAvatarKind.SPAM && !photoUri.isNullOrBlank()) {
            rememberContactPhotoBitmap(photoUri = photoUri)
        } else {
            null
        }
    val c = LocalAppColors.current
    val colorSource = LocalAppColorSource.current
    val bgColor = remember(spec.kind, seedKey, colorSource, c.mint) {
        CallerAvatarResolver.resolveBackgroundColor(
            spec = spec,
            seedKey = seedKey,
            colorSource = colorSource,
            themeAccentColor = c.mint
        )
    }

    val initialScript = remember(spec.kind, spec.initial) {
        if (spec.kind == CallerAvatarKind.SAVED_INITIAL) {
            CallerAvatarResolver.detectLetterScript(spec.initial)
        } else {
            AvatarLetterScript.LATIN_SERIF
        }
    }
    val letterTypeface = remember(spec.kind, initialScript, context) {
        if (spec.kind == CallerAvatarKind.SAVED_INITIAL) {
            AvatarDisplayFontCache.typefaceFor(context, initialScript)
        } else {
            null
        }
    }

    val targetPx = remember(size, density) {
        with(density) { size.roundToPx().coerceIn(48, 256) }
    }
    val cachedWaveBitmap = remember(spec, initialScript, letterTypeface, bgColor, targetPx, resolvedPhotoBitmap) {
        if (resolvedPhotoBitmap != null && spec.kind != CallerAvatarKind.SPAM) {
            null
        } else {
            WaveAvatarBitmapCache.getOrRender(
                spec = spec,
                initialScript = initialScript,
                letterTypeface = letterTypeface,
                bgColor = bgColor,
                targetPx = targetPx,
                density = density,
                layoutDirection = layoutDirection
            )
        }
    }

    val desc = contentDescriptionText ?: when (spec.kind) {
        CallerAvatarKind.SAVED_INITIAL -> "Contact avatar"
        CallerAvatarKind.SAVED_SILHOUETTE -> "Contact avatar"
        CallerAvatarKind.UNSAVED -> "Unsaved caller avatar"
        CallerAvatarKind.WARNING -> "Suspicious caller warning avatar"
        CallerAvatarKind.WARNING_MANY_CALLS -> "Repeated calls warning avatar"
        CallerAvatarKind.SPAM -> "Spam caller avatar"
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center
    ) {
        if (resolvedPhotoBitmap != null && spec.kind != CallerAvatarKind.SPAM) {
            Image(
                bitmap = resolvedPhotoBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (cachedWaveBitmap != null) {
            Image(
                bitmap = cachedWaveBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawWaveAvatarLayers(
                    spec = spec,
                    initialScript = initialScript,
                    letterTypeface = letterTypeface,
                    bgColor = bgColor
                )
            }
        }
        val surfacePolicy = LocalSurfaceEffectPolicy.current
        if (surfacePolicy.useClayDepth) {
            // Static zero-shadow inner bevel highlight so avatars stay lightweight in LazyColumn rows.
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 1.5.dp.toPx()
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (c.isDark) 0.28f else 0.58f),
                            Color.Transparent,
                            Color.Black.copy(alpha = if (c.isDark) 0.30f else 0.14f)
                        )
                    ),
                    radius = (this.size.minDimension / 2f) - (strokePx / 2f),
                    style = Stroke(width = strokePx)
                )
            }
        }
    }
}

/**
 * Exact 9-wave background motif from the uploaded English & Bangla SVG templates
 * (`translate(0, -14)` inside the 512×512 viewport: 4 solid white left-to-center curves
 * flowing into 5 fading dashed right curves).
 */
private fun DrawScope.drawSavedAvatarWaveMotif(s: Float) {
    withTransform({
        translate(left = 0f, top = -14f * s)
    }) {
        val leftCurves = listOf(
            Path().apply {
                moveTo(-10f * s, 88f * s)
                cubicTo(40f * s, 228f * s, 100f * s, 304f * s, 160f * s, 307f * s)
                cubicTo(180f * s, 309f * s, 198f * s, 308f * s, 215f * s, 306f * s)
                cubicTo(262f * s, 300f * s, 285f * s, 272f * s, 320f * s, 246f * s)
            } to 13f,
            Path().apply {
                moveTo(-10f * s, 170f * s)
                cubicTo(50f * s, 268f * s, 105f * s, 330f * s, 168f * s, 338f * s)
                cubicTo(188f * s, 341f * s, 208f * s, 340f * s, 228f * s, 337f * s)
                cubicTo(275f * s, 329f * s, 300f * s, 310f * s, 335f * s, 290f * s)
            } to 9f,
            Path().apply {
                moveTo(-10f * s, 244f * s)
                cubicTo(60f * s, 328f * s, 118f * s, 364f * s, 180f * s, 369f * s)
                cubicTo(200f * s, 371f * s, 222f * s, 370f * s, 245f * s, 367f * s)
                cubicTo(290f * s, 359f * s, 315f * s, 343f * s, 345f * s, 332f * s)
            } to 6f,
            Path().apply {
                moveTo(-10f * s, 312f * s)
                cubicTo(70f * s, 378f * s, 130f * s, 396f * s, 195f * s, 400f * s)
                cubicTo(215f * s, 402f * s, 240f * s, 401f * s, 265f * s, 397f * s)
                cubicTo(300f * s, 391f * s, 320f * s, 380f * s, 352f * s, 368f * s)
            } to 3.5f
        )
        leftCurves.forEach { (path, width) ->
            drawPath(
                path = path,
                color = Color.White,
                style = Stroke(width = width * s, cap = StrokeCap.Round)
            )
        }

        val rightFadeBrush = Brush.horizontalGradient(
            colors = listOf(Color.White, Color.White.copy(alpha = 0.36f)),
            startX = 300f * s,
            endX = 512f * s
        )
        val rightCurves = listOf(
            Triple(
                Path().apply {
                    moveTo(320f * s, 246f * s)
                    cubicTo(370f * s, 208f * s, 440f * s, 188f * s, 522f * s, 206f * s)
                },
                10.4f,
                floatArrayOf(23f * s, 18.4f * s)
            ),
            Triple(
                Path().apply {
                    moveTo(335f * s, 290f * s)
                    cubicTo(385f * s, 260f * s, 460f * s, 268f * s, 522f * s, 330f * s)
                },
                7.2f,
                floatArrayOf(19f * s, 15.2f * s)
            ),
            Triple(
                Path().apply {
                    moveTo(345f * s, 332f * s)
                    cubicTo(400f * s, 312f * s, 450f * s, 340f * s, 485f * s, 420f * s)
                },
                4.8f,
                floatArrayOf(16f * s, 12.8f * s)
            ),
            Triple(
                Path().apply {
                    moveTo(352f * s, 368f * s)
                    cubicTo(380f * s, 358f * s, 410f * s, 372f * s, 428f * s, 410f * s)
                },
                2.8f,
                floatArrayOf(13.5f * s, 10.8f * s)
            ),
            Triple(
                Path().apply {
                    moveTo(296f * s, 250f * s)
                    cubicTo(330f * s, 168f * s, 410f * s, 100f * s, 522f * s, 122f * s)
                },
                3.5f,
                floatArrayOf(14f * s, 11f * s)
            )
        )
        rightCurves.forEach { (path, width, dash) ->
            drawPath(
                path = path,
                brush = rightFadeBrush,
                style = Stroke(
                    width = width * s,
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(dash, 0f)
                )
            )
        }
    }
}

/**
 * Renders any English, Bangla, or Unicode initial using the exact 5-layer SVG wave-cutout recipe:
 * outer bg halo stroke -> adaptive soft drop shadow -> isolated `saveLayer` containing the bold
 * cream letter + 4 continuous `bgColor` wave ribbons composited via `SRC_ATOP`.
 */
private fun DrawScope.drawWaveCutoutInitialGlyph(
    letter: String,
    script: AvatarLetterScript,
    typeface: Typeface,
    bgColor: Color,
    s: Float
) {
    val metrics = AvatarDisplayFontCache.resolveGlyphMetrics(letter, script, typeface)
    val boldStroke512 = AvatarDisplayFontCache.boldStrokeWidth512(script)
    val haloStroke512 = boldStroke512 + 24f
    val bgArgb = bgColor.toArgb()
    val creamArgb = CallerAvatarColors.CreamForeground.toArgb()
    val shadowArgb = CallerAvatarResolver.computeAdaptiveShadowColor(bgColor).toArgb()

    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas

        // Layer 3: Outer bgColor halo stroke breaking background white waves cleanly
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgArgb
            style = Paint.Style.STROKE
            strokeWidth = haloStroke512 * s
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            textAlign = Paint.Align.LEFT
            textSize = metrics.textSize512 * s
            this.typeface = typeface
        }
        val drawX = metrics.drawX512 * s
        val baselineY = metrics.baselineY512 * s
        native.drawText(letter, drawX, baselineY, haloPaint)

        // Layer 4: Soft adaptive drop shadow beneath the cream glyph (drawn outside saveLayer
        // so SRC_ATOP wave cutouts only slice crisp foreground pixels, never shadow blur)
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgArgb
            style = Paint.Style.FILL_AND_STROKE
            strokeWidth = boldStroke512 * s
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            textAlign = Paint.Align.LEFT
            textSize = metrics.textSize512 * s
            this.typeface = typeface
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                setShadowLayer((7f * s).coerceAtLeast(1f), 0f, (6f * s).coerceAtLeast(1f), shadowArgb)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            native.drawText(letter, drawX, baselineY, shadowPaint)
        } else {
            shadowPaint.color = shadowArgb
            native.drawText(letter, drawX, baselineY + 5f * s, shadowPaint)
        }

        // Layer 5: Isolated compositing layer for cream fill + SRC_ATOP background wave cutouts
        val layerId = native.saveLayer(0f, 0f, this.size.width, this.size.height, null)
        try {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = creamArgb
                style = Paint.Style.FILL_AND_STROKE
                strokeWidth = boldStroke512 * s
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                textAlign = Paint.Align.LEFT
                textSize = metrics.textSize512 * s
                this.typeface = typeface
            }
            native.drawText(letter, drawX, baselineY, fillPaint)

            drawCutoutWavesOnNativeCanvas(native = native, bgArgb = bgArgb, s = s)
        } finally {
            native.restoreToCount(layerId)
        }
    }
}

/**
 * Renders the saved-contact person silhouette with the exact same 5-layer wave-cutout weave
 * and adaptive drop shadow as [drawWaveCutoutInitialGlyph].
 */
private fun DrawScope.drawWaveCutoutPersonSilhouette(
    bgColor: Color,
    s: Float
) {
    val bgArgb = bgColor.toArgb()
    val creamArgb = CallerAvatarColors.CreamForeground.toArgb()
    val shadowArgb = CallerAvatarResolver.computeAdaptiveShadowColor(bgColor).toArgb()

    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas

        // Layer 3: Outer bgColor halo stroke breaking background white waves cleanly
        native.save()
        native.scale(s, s)
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgArgb
            style = Paint.Style.STROKE
            strokeWidth = 24f
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        native.drawCircle(256f, 182f, 80f, haloPaint)
        native.drawPath(personShouldersAndroidPath512, haloPaint)

        // Layer 4: Adaptive soft drop shadow
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgArgb
            style = Paint.Style.FILL
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                setShadowLayer((7f * s).coerceAtLeast(1f), 0f, (6f * s).coerceAtLeast(1f), shadowArgb)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            native.drawCircle(256f, 182f, 80f, shadowPaint)
            native.drawPath(personShouldersAndroidPath512, shadowPaint)
        } else {
            shadowPaint.color = shadowArgb
            native.save()
            native.translate(0f, 5f)
            native.drawCircle(256f, 182f, 80f, shadowPaint)
            native.drawPath(personShouldersAndroidPath512, shadowPaint)
            native.restore()
        }
        native.restore()

        // Layer 5: Isolated compositing layer for cream silhouette + SRC_ATOP background wave cutouts
        val layerId = native.saveLayer(0f, 0f, this.size.width, this.size.height, null)
        try {
            native.save()
            native.scale(s, s)
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = creamArgb
                style = Paint.Style.FILL
            }
            native.drawCircle(256f, 182f, 80f, fillPaint)
            native.drawPath(personShouldersAndroidPath512, fillPaint)
            native.restore()

            drawCutoutWavesOnNativeCanvas(native = native, bgArgb = bgArgb, s = s)
        } finally {
            native.restoreToCount(layerId)
        }
    }
}

private fun drawCutoutWavesOnNativeCanvas(
    native: android.graphics.Canvas,
    bgArgb: Int,
    s: Float
) {
    native.save()
    native.scale(s, s)
    val cutoutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = bgArgb
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        xfermode = srcAtopXfermode
    }
    waveCutoutPaths512.forEach { (path, width512) ->
        cutoutPaint.strokeWidth = width512
        native.drawPath(path, cutoutPaint)
    }
    native.restore()
}

private fun DrawScope.drawSignatureWaveMotif(s: Float) {
    val leftWhite = Color.White.copy(alpha = 0.85f)
    val leftCurves = listOf(
        Pair(Path().apply { moveTo(-10f * s, 150f * s); cubicTo(40f * s, 290f * s, 100f * s, 366f * s, 220f * s, 372f * s) }, 13f),
        Pair(Path().apply { moveTo(-10f * s, 232f * s); cubicTo(50f * s, 330f * s, 120f * s, 396f * s, 232f * s, 392f * s) }, 8f),
        Pair(Path().apply { moveTo(-10f * s, 306f * s); cubicTo(60f * s, 390f * s, 140f * s, 428f * s, 250f * s, 408f * s) }, 5f),
        Pair(Path().apply { moveTo(-10f * s, 372f * s); cubicTo(80f * s, 436f * s, 170f * s, 448f * s, 270f * s, 412f * s) }, 3f)
    )
    leftCurves.forEach { (path, width) ->
        drawPath(
            path = path,
            color = leftWhite,
            style = Stroke(width = width * s, cap = StrokeCap.Round)
        )
    }

    val rightFadeBrush = Brush.horizontalGradient(
        colors = listOf(Color.White.copy(alpha = 0.90f), Color.White.copy(alpha = 0.30f)),
        startX = 280f * s,
        endX = 512f * s
    )
    val rightCurves = listOf(
        Triple(Path().apply { moveTo(290f * s, 330f * s); cubicTo(340f * s, 270f * s, 420f * s, 232f * s, 522f * s, 268f * s) }, 9f, floatArrayOf(20f * s, 18f * s)),
        Triple(Path().apply { moveTo(284f * s, 360f * s); cubicTo(350f * s, 300f * s, 450f * s, 290f * s, 522f * s, 372f * s) }, 7f, floatArrayOf(18f * s, 16f * s)),
        Triple(Path().apply { moveTo(280f * s, 390f * s); cubicTo(350f * s, 340f * s, 430f * s, 350f * s, 480f * s, 480f * s) }, 5f, floatArrayOf(16f * s, 14f * s)),
        Triple(Path().apply { moveTo(300f * s, 300f * s); cubicTo(330f * s, 212f * s, 410f * s, 152f * s, 522f * s, 176f * s) }, 3f, floatArrayOf(14f * s, 12f * s))
    )
    rightCurves.forEach { (path, width, dash) ->
        drawPath(
            path = path,
            brush = rightFadeBrush,
            style = Stroke(
                width = width * s,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(dash, 0f)
            )
        )
    }
}

private fun DrawScope.drawPersonSilhouette(bgColor: Color, s: Float) {
    val shouldersPath = Path().apply {
        moveTo(120f * s, 390f * s)
        cubicTo(120f * s, 322f * s, 180f * s, 278f * s, 256f * s, 278f * s)
        cubicTo(332f * s, 278f * s, 392f * s, 322f * s, 392f * s, 390f * s)
        quadraticTo(392f * s, 412f * s, 370f * s, 417f * s)
        quadraticTo(256f * s, 442f * s, 142f * s, 417f * s)
        quadraticTo(120f * s, 412f * s, 120f * s, 390f * s)
        close()
    }
    val headCenter = Offset(256f * s, 182f * s)
    val headRadius = 80f * s

    // Halo strokes first (paint-order: stroke)
    drawCircle(
        color = bgColor,
        radius = headRadius,
        center = headCenter,
        style = Stroke(width = 16f * s)
    )
    drawPath(
        path = shouldersPath,
        color = bgColor,
        style = Stroke(width = 16f * s, join = StrokeJoin.Round)
    )
    // Cream fill
    drawCircle(
        color = CallerAvatarColors.CreamForeground,
        radius = headRadius,
        center = headCenter
    )
    drawPath(
        path = shouldersPath,
        color = CallerAvatarColors.CreamForeground
    )
}

private fun DrawScope.drawQuestionBadge(bgColor: Color, s: Float) {
    val badgeCenter = Offset(372f * s, 370f * s)
    val badgeRadius = 72f * s
    drawCircle(
        color = bgColor,
        radius = badgeRadius,
        center = badgeCenter,
        style = Stroke(width = 18f * s)
    )
    drawCircle(
        color = CallerAvatarColors.CreamForeground,
        radius = badgeRadius,
        center = badgeCenter
    )

    // Question mark inside (372, 370) matching SVG transform: translate(372 370) scale(.36) translate(-258 -265)
    withTransform({
        translate(left = 372f * s, top = 370f * s)
        scale(scaleX = 0.36f * s, scaleY = 0.36f * s, pivot = Offset.Zero)
        translate(left = -258f, top = -265f)
    }) {
        val qPath = Path().apply {
            moveTo(188f, 188f)
            cubicTo(188f, 142f, 218f, 116f, 258f, 116f)
            cubicTo(300f, 116f, 328f, 144f, 328f, 182f)
            cubicTo(328f, 214f, 308f, 229f, 290f, 241f)
            cubicTo(268f, 256f, 258f, 268f, 258f, 298f)
        }
        drawPath(
            path = qPath,
            color = bgColor,
            style = Stroke(width = 56f, cap = StrokeCap.Round)
        )
        drawCircle(
            color = bgColor,
            radius = 37f,
            center = Offset(258f, 388f)
        )
    }
}

private fun DrawScope.drawWarningTriangle(bgColor: Color, s: Float) {
    val tri = Path().apply {
        moveTo(232f * s, 118f * s)
        quadraticTo(256f * s, 78f * s, 280f * s, 118f * s)
        lineTo(425f * s, 366f * s)
        quadraticTo(448f * s, 408f * s, 400f * s, 408f * s)
        lineTo(112f * s, 408f * s)
        quadraticTo(64f * s, 408f * s, 87f * s, 366f * s)
        close()
    }
    drawPath(
        path = tri,
        color = bgColor,
        style = Stroke(width = 22f * s, join = StrokeJoin.Round)
    )
    drawPath(
        path = tri,
        color = CallerAvatarColors.CreamForeground
    )
    drawLine(
        color = bgColor,
        start = Offset(256f * s, 195f * s),
        end = Offset(256f * s, 294f * s),
        strokeWidth = 42f * s,
        cap = StrokeCap.Round
    )
    drawCircle(
        color = bgColor,
        radius = 25f * s,
        center = Offset(256f * s, 352f * s)
    )
}

private fun DrawScope.drawManyCallsGlyph(
    countLabel: String,
    bgColor: Color,
    s: Float
) {
    // Handset matching SVG transform: translate(212 224) scale(0.37) translate(-508 -514)
    withTransform({
        translate(left = 212f * s, top = 224f * s)
        scale(scaleX = 0.37f * s, scaleY = 0.37f * s, pivot = Offset.Zero)
        translate(left = -508f, top = -514f)
    }) {
        drawPath(
            path = parsedHandsetPath,
            color = bgColor,
            style = Stroke(width = 38f, join = StrokeJoin.Round)
        )
        drawPath(
            path = parsedHandsetPath,
            color = CallerAvatarColors.CreamForeground
        )
    }

    // Three ringing arcs
    val arcs = listOf(
        Path().apply { moveTo(270f * s, 160f * s); quadraticTo(316f * s, 171f * s, 327f * s, 217f * s) },
        Path().apply { moveTo(283f * s, 116f * s); quadraticTo(358f * s, 134f * s, 372f * s, 209f * s) },
        Path().apply { moveTo(296f * s, 72f * s); quadraticTo(400f * s, 96f * s, 416f * s, 200f * s) }
    )
    arcs.forEach { arc ->
        drawPath(path = arc, color = bgColor, style = Stroke(width = 38f * s, cap = StrokeCap.Round))
        drawPath(path = arc, color = CallerAvatarColors.CreamForeground, style = Stroke(width = 21f * s, cap = StrokeCap.Round))
    }

    // Bottom count pill: rect(150, 372, 212, 94, rx=47)
    val pillTopLeft = Offset(150f * s, 372f * s)
    val pillSize = Size(212f * s, 94f * s)
    val pillCorner = CornerRadius(47f * s, 47f * s)
    drawRoundRect(
        color = bgColor,
        topLeft = pillTopLeft,
        size = pillSize,
        cornerRadius = pillCorner,
        style = Stroke(width = 16f * s)
    )
    drawRoundRect(
        color = CallerAvatarColors.CreamForeground,
        topLeft = pillTopLeft,
        size = pillSize,
        cornerRadius = pillCorner
    )

    drawIntoCanvas { canvas ->
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColor.toArgb()
            style = Paint.Style.FILL
            textAlign = Paint.Align.CENTER
            textSize = 66f * s
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val fm = textPaint.fontMetrics
        val baselineY = (372f + 47f) * s - (fm.ascent + fm.descent) / 2f
        canvas.nativeCanvas.drawText(countLabel, 256f * s, baselineY, textPaint)
    }
}

private fun DrawScope.drawSpamGlyph(bgColor: Color, s: Float) {
    val center = Offset(256f * s, 256f * s)
    val ringRadius = 160f * s

    // Outer bg halo & filled circle behind handset so waves don't cut through center
    drawCircle(
        color = bgColor,
        radius = ringRadius,
        center = center,
        style = Stroke(width = 62f * s)
    )
    drawCircle(
        color = bgColor,
        radius = ringRadius,
        center = center
    )

    // Centered handset matching SVG transform: translate(256 256) scale(0.34) translate(-508 -514)
    withTransform({
        translate(left = 256f * s, top = 256f * s)
        scale(scaleX = 0.34f * s, scaleY = 0.34f * s, pivot = Offset.Zero)
        translate(left = -508f, top = -514f)
    }) {
        drawPath(
            path = parsedHandsetPath,
            color = bgColor,
            style = Stroke(width = 41f, join = StrokeJoin.Round)
        )
        drawPath(
            path = parsedHandsetPath,
            color = CallerAvatarColors.CreamForeground
        )
    }

    // Prohibition circle + diagonal slash with halo
    drawCircle(
        color = CallerAvatarColors.CreamForeground,
        radius = ringRadius,
        center = center,
        style = Stroke(width = 32f * s, cap = StrokeCap.Round)
    )
    drawLine(
        color = bgColor,
        start = Offset(143f * s, 369f * s),
        end = Offset(369f * s, 143f * s),
        strokeWidth = 50f * s,
        cap = StrokeCap.Round
    )
    drawLine(
        color = CallerAvatarColors.CreamForeground,
        start = Offset(143f * s, 369f * s),
        end = Offset(369f * s, 143f * s),
        strokeWidth = 26f * s,
        cap = StrokeCap.Round
    )
}
