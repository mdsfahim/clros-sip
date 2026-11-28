package com.example.ui.screens

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.graphics.PathParser
import com.example.R
import com.example.ui.theme.AppMotion
import com.example.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * Pure-Kotlin timeline math for the CLros Phone animated logo splash screen.
 * Scales the original 10.2-second motion choreography cleanly into a crisp 2.2-second launch
 * experience (2.08s active choreography + 0.12s settle) with zero initial dead frame.
 */
object LaunchLogoTimeline {
    const val TOTAL_DURATION_MS: Long = 2_200L
    const val ACTIVE_PLAYBACK_MS: Long = 2_080L
    const val REDUCED_MOTION_HOLD_MS: Long = 900L

    const val START_T: Float = 0.22f
    const val END_T: Float = 10.2f
    const val MOBILE_SCALE_FACTOR: Float = 0.70f

    fun computeViewportScale(widthPx: Float, heightPx: Float): Float {
        if (widthPx <= 0f || heightPx <= 0f) return 0f
        return minOf(widthPx / 760f, heightPx / 860f) * MOBILE_SCALE_FACTOR
    }

    private const val SQUARE_START = 0.30f
    private const val SQUARE_END = 1.35f
    private const val DRAW_START = 1.40f
    private const val DRAW_END = 2.90f
    private const val SOLID_START = 2.65f
    private const val SOLID_END = 3.35f
    const val LINES_START = 3.45f
    private const val LINE_TRAVEL = 1.70f
    private const val LIFT_START = 5.70f
    private const val LIFT_END = 6.55f
    private const val WRITE_START = 6.45f
    const val DASH_PERIOD = 23f

    private val lineDelays = floatArrayOf(0f, 0.10f, 0.22f, 0.32f, 0.42f, 0.50f, 0.56f, 0.06f)
    private val letterDurations = floatArrayOf(0.40f, 0.34f, 0.24f, 0.34f, 0.34f, 0.40f, 0.38f, 0.32f, 0.30f, 0.40f)
    private val letterSpans: List<Pair<Float, Float>> = buildList {
        var acc = WRITE_START
        letterDurations.forEachIndexed { i, d ->
            if (i == 5) acc += 0.18f
            val start = acc
            acc += d * 0.82f
            add(start to (start + d))
        }
    }

    fun timelineSecondsForElapsedMs(elapsedMs: Long): Float {
        if (elapsedMs <= 0L) return START_T
        val fraction = (elapsedMs.toFloat() / ACTIVE_PLAYBACK_MS.toFloat()).coerceIn(0f, 1f)
        return lerp(START_T, END_T, fraction)
    }

    fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)

    fun prog(t: Float, start: Float, end: Float): Float = clamp01((t - start) / (end - start))

    fun lerp(a: Float, b: Float, p: Float): Float = a + (b - a) * p

    fun inOutCubic(p: Float): Float {
        val c = clamp01(p)
        return if (c < 0.5f) 4f * c * c * c else 1f - (-2f * c + 2f).pow(3) / 2f
    }

    fun smoothstep(p: Float): Float {
        val c = clamp01(p)
        return c * c * (3f - 2f * c)
    }

    fun easeOutBack(p: Float): Float {
        val c = clamp01(p)
        val x = c - 1f
        return 1f + 2.4f * x * x * x + 1.4f * x * x
    }

    fun iconOffsetY(t: Float, centerY: Float, shift: Float): Float {
        return lerp(512f - centerY, shift, inOutCubic(prog(t, LIFT_START, LIFT_END)))
    }

    fun squareHalf(t: Float, half: Float): Float {
        val sp = prog(t, SQUARE_START, SQUARE_END)
        return half * if (sp <= 0f) 0f else easeOutBack(sp)
    }

    fun squareCornerRadius(t: Float, currentHalf: Float, innerRadius: Float, half: Float): Float {
        val sp = prog(t, SQUARE_START, SQUARE_END)
        return currentHalf * lerp(1f, innerRadius / half, smoothstep((sp - 0.25f) / 0.65f))
    }

    fun phoneDrawProgress(t: Float): Float = prog(t, DRAW_START, DRAW_END)

    fun phonePartOutlineProgress(t: Float, partIndex: Int): Float {
        val dp = phoneDrawProgress(t)
        return inOutCubic(clamp01((dp - partIndex * 0.18f) / 0.64f))
    }

    fun phoneFillProgress(t: Float): Float = inOutCubic(prog(t, SOLID_START, SOLID_END))

    fun lineProgress(t: Float, lineIndex: Int): Float {
        val delay = lineDelays.getOrElse(lineIndex) { 0f }
        val p = prog(t, LINES_START + delay, LINES_START + delay + LINE_TRAVEL)
        return 0.5f * p + 0.5f * smoothstep(p)
    }

    fun areAllLinesDone(t: Float): Boolean {
        for (i in lineDelays.indices) {
            val a = LINES_START + lineDelays[i]
            if (prog(t, a, a + LINE_TRAVEL) < 1f) return false
        }
        return true
    }

    fun dashFlow(t: Float): Float {
        val p = prog(t, LINES_START, END_T - 0.4f)
        val inv = 1f - p
        return 8f * DASH_PERIOD * (1f - inv * inv)
    }

    fun letterProgress(t: Float, letterIndex: Int): Float {
        val (a, b) = letterSpans.getOrNull(letterIndex) ?: return 0f
        return prog(t, a, b)
    }
}

private data class MeasuredContour(
    val measure: PathMeasure,
    val length: Float
)

private data class MeasuredMultiPath(
    val contours: List<MeasuredContour>,
    val totalLength: Float
)

private data class WeightedPoint(val x: Float, val y: Float, val w: Float)

private data class DashedWavePolyline(
    val points: List<WeightedPoint>,
    val cumulativeLengths: FloatArray,
    val totalLength: Float,
    val firstOffset: Float,
    val dashCount: Int
) {
    fun sampleAt(s: Float): WeightedPoint {
        if (points.size <= 1) return points.firstOrNull() ?: WeightedPoint(0f, 0f, 0f)
        var i = 1
        while (i < points.size - 1 && cumulativeLengths[i] < s) {
            i++
        }
        val prevLen = cumulativeLengths[i - 1]
        val segLen = (cumulativeLengths[i] - prevLen).coerceAtLeast(1e-4f)
        val u = ((s - prevLen) / segLen).coerceIn(0f, 1f)
        val a = points[i - 1]
        val b = points[i]
        return WeightedPoint(
            x = a.x + (b.x - a.x) * u,
            y = a.y + (b.y - a.y) * u,
            w = a.w + (b.w - a.w) * u
        )
    }
}

private data class PhonePartGeometry(
    val fillPath: Path,
    val outlineContours: List<MeasuredMultiPath>
)

private data class PassLineGeometry(
    val mainPath: MeasuredMultiPath,
    val wideUpperLeftPath: MeasuredMultiPath?
)

private data class LaunchLogoGeometry(
    val innerRect: RectF,
    val innerRadius: Float,
    val centerX: Float,
    val centerY: Float,
    val half: Float,
    val shift: Float,
    val insideClipPath: Path,
    val waveLinesPath: Path,
    val waveJoinsPath: Path,
    val knockPath: Path,
    val phoneParts: List<PhonePartGeometry>,
    val passLines: List<PassLineGeometry>,
    val dashedLines: List<DashedWavePolyline>,
    val letterShapes: List<Path>,
    val letterPens: List<MeasuredMultiPath>
)

private object LaunchLogoAssetCache {
    @Volatile
    private var cached: LaunchLogoGeometry? = null

    private val PEN_PATHS = listOf(
        "M268 741.8H230C213 741.8 206 752 206 767C206 783 214 793 230 793H269",
        "M281 734V780C281 790 287 793 298 793H335",
        "M344 800V765C344 757 350 755 360 755H372",
        "M402 755.5C386 755.5 380 763 380 774.5C380 787 387 793 402 793C417 793 424 786 424 774.5C424 762 417 755.5 402 755.5Z",
        "M484 755H451C443 755 442.5 759 442.5 764C442.5 771 447 773.8 456 773.8H467C477 774 478.8 778 478.8 783C478.8 791 474 793.3 464 793.3H435",
        "M525 800V742H560C572 742 576 748 576 757C576 767 571 773 558 773H536",
        "M596 730V800M596 769C599 758 606 755.3 615 755.3C630 755.3 635.7 761 635.7 773V800",
        "M677 755.5C661 755.5 655 763 655 774.5C655 787 662 793 677 793C692 793 699 786 699 774.5C699 762 692 755.5 677 755.5Z",
        "M719 800V768C719 757 727 755.3 739 755.3C752 755.3 758 761 758 773V800",
        "M787 774.5H817.5V770C817.5 759 810 755 799 755C784 755 778 763 778 774.5C778 787 786 793.3 801 793.3L826 792.3"
    )

    suspend fun load(context: Context): LaunchLogoGeometry {
        cached?.let { return it }
        return withContext(Dispatchers.Default) {
            cached?.let { return@withContext it }
            val jsonText = context.resources.openRawResource(R.raw.clros_launch_logo_data)
                .bufferedReader()
                .use { it.readText() }
            val built = parseGeometry(JSONObject(jsonText))
            cached = built
            built
        }
    }

    private fun parseGeometry(root: JSONObject): LaunchLogoGeometry {
        val outer = root.getJSONArray("outer")
        val oy1 = outer.getDouble(3).toFloat()

        val inner = root.getJSONArray("inner")
        val ix0 = inner.getDouble(0).toFloat()
        val iy0 = inner.getDouble(1).toFloat()
        val ix1 = inner.getDouble(2).toFloat()
        val iy1 = inner.getDouble(3).toFloat()
        val iR = inner.getDouble(4).toFloat()

        val innerRect = RectF(ix0, iy0, ix1, iy1)
        val cx = (ix0 + ix1) / 2f
        val cy = (iy0 + iy1) / 2f
        val half = (ix1 - ix0) / 2f
        val shift = 681.25f - oy1

        val insideClipPath = Path().apply {
            addRoundRect(innerRect, iR, iR, Path.Direction.CW)
        }

        val waveLinesPath = buildPolygonsPath(root.getJSONArray("waves")).apply {
            fillType = Path.FillType.EVEN_ODD
        }
        val waveJoinsPath = buildPolygonsPath(root.getJSONArray("bridges"))
        val knockPath = parseSvgPath(root.getString("knock")).apply {
            fillType = Path.FillType.EVEN_ODD
        }

        val phoneArr = root.getJSONArray("phone")
        val phoneParts = List(phoneArr.length()) { idx ->
            val d = phoneArr.getString(idx)
            val fillPath = parseSvgPath(d).apply { fillType = Path.FillType.EVEN_ODD }
            val contours = d.split('Z')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { sub -> measureMultiPath(parseSvgPath("${sub}Z")) }
            PhonePartGeometry(fillPath = fillPath, outlineContours = contours)
        }

        val fullArr = root.getJSONArray("full")
        val passLines = List(fullArr.length()) { idx ->
            val ptsArr = fullArr.getJSONArray(idx)
            val pts = List(ptsArr.length()) { pIdx ->
                val p = ptsArr.getJSONArray(pIdx)
                p.getDouble(0).toFloat() to p.getDouble(1).toFloat()
            }
            val mainPath = measureMultiPath(buildPolylinePath(pts))
            val widePath = if (idx == 0) {
                val widePts = buildList {
                    add(301f to 318f)
                    add(301f to 345f)
                    pts.forEach { pt ->
                        if (pt.first < 392f) add(pt)
                    }
                }
                measureMultiPath(buildPolylinePath(widePts))
            } else {
                null
            }
            PassLineGeometry(mainPath = mainPath, wideUpperLeftPath = widePath)
        }

        val rightArr = root.getJSONArray("rightLines")
        val dashedLines = List(rightArr.length()) { idx ->
            val lineArr = rightArr.getJSONArray(idx)
            val pts = List(lineArr.length()) { pIdx ->
                val p = lineArr.getJSONArray(pIdx)
                WeightedPoint(
                    x = p.getDouble(0).toFloat(),
                    y = p.getDouble(1).toFloat(),
                    w = p.getDouble(2).toFloat()
                )
            }
            val lengths = FloatArray(pts.size)
            for (i in 1 until pts.size) {
                lengths[i] = lengths[i - 1] + hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
            }
            val total = lengths.lastOrNull() ?: 0f
            val first = if (idx == 4) 30f else 18f
            val count = ceil(((total - first) / LaunchLogoTimeline.DASH_PERIOD).toDouble())
                .toInt()
                .coerceAtLeast(1)
            DashedWavePolyline(
                points = pts,
                cumulativeLengths = lengths,
                totalLength = total,
                firstOffset = first,
                dashCount = count
            )
        }

        val lettersArr = root.getJSONArray("letters")
        val letterShapes = List(lettersArr.length()) { idx ->
            parseSvgPath(lettersArr.getString(idx)).apply {
                fillType = Path.FillType.EVEN_ODD
            }
        }
        val letterPens = PEN_PATHS.map { d -> measureMultiPath(parseSvgPath(d)) }

        return LaunchLogoGeometry(
            innerRect = innerRect,
            innerRadius = iR,
            centerX = cx,
            centerY = cy,
            half = half,
            shift = shift,
            insideClipPath = insideClipPath,
            waveLinesPath = waveLinesPath,
            waveJoinsPath = waveJoinsPath,
            knockPath = knockPath,
            phoneParts = phoneParts,
            passLines = passLines,
            dashedLines = dashedLines,
            letterShapes = letterShapes,
            letterPens = letterPens
        )
    }

    private fun parseSvgPath(pathData: String): Path {
        return runCatching {
            PathParser.createPathFromPathData(pathData)
        }.getOrElse { Path() }
    }

    private fun buildPolygonsPath(polys: JSONArray): Path {
        val path = Path()
        for (i in 0 until polys.length()) {
            val poly = polys.getJSONArray(i)
            if (poly.length() == 0) continue
            val first = poly.getJSONArray(0)
            path.moveTo(first.getDouble(0).toFloat(), first.getDouble(1).toFloat())
            for (j in 1 until poly.length()) {
                val pt = poly.getJSONArray(j)
                path.lineTo(pt.getDouble(0).toFloat(), pt.getDouble(1).toFloat())
            }
            path.close()
        }
        return path
    }

    private fun buildPolylinePath(pts: List<Pair<Float, Float>>): Path {
        val path = Path()
        if (pts.isEmpty()) return path
        path.moveTo(pts[0].first, pts[0].second)
        for (i in 1 until pts.size) {
            path.lineTo(pts[i].first, pts[i].second)
        }
        return path
    }

    private fun measureMultiPath(path: Path): MeasuredMultiPath {
        val contours = mutableListOf<MeasuredContour>()
        val probe = PathMeasure(path, false)
        var total = 0f
        do {
            val len = probe.length
            if (len > 0f) {
                val copy = Path()
                probe.getSegment(0f, len, copy, true)
                contours.add(MeasuredContour(PathMeasure(copy, false), len))
                total += len
            }
        } while (probe.nextContour())
        return MeasuredMultiPath(contours = contours, totalLength = total)
    }
}

private fun extractPartialPath(
    measured: MeasuredMultiPath,
    progress: Float,
    outPath: Path
) {
    outPath.reset()
    val clamped = progress.coerceIn(0f, 1f)
    if (clamped <= 0f || measured.totalLength <= 0f) return
    var remaining = measured.totalLength * clamped
    for (contour in measured.contours) {
        if (remaining <= 0f) break
        val segEnd = remaining.coerceAtMost(contour.length)
        contour.measure.getSegment(0f, segEnd, outPath, true)
        remaining -= segEnd
    }
}

/**
 * Fullscreen native Compose launch animation reproducing the CLros Phone SVG logo choreography
 * at 2.2 seconds total, adapting automatically to the app's Light and Dark theme, with
 * tap-anywhere-to-skip (no visible skip or replay button).
 */
@Composable
fun LaunchSplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val c = LocalAppColors.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }
    val wordmarkArgb = c.inkPrimary.toArgb()

    var geometry by remember { mutableStateOf<LaunchLogoGeometry?>(null) }
    var timelineT by remember {
        mutableFloatStateOf(
            if (reducedMotion) LaunchLogoTimeline.END_T else LaunchLogoTimeline.START_T
        )
    }
    var finishedDispatched by remember { mutableStateOf(false) }

    fun finishOnce() {
        if (!finishedDispatched) {
            finishedDispatched = true
            onFinished()
        }
    }

    LaunchedEffect(Unit) {
        geometry = LaunchLogoAssetCache.load(context)
    }

    LaunchedEffect(geometry, reducedMotion) {
        if (geometry == null) return@LaunchedEffect
        if (reducedMotion) {
            timelineT = LaunchLogoTimeline.END_T
            delay(LaunchLogoTimeline.REDUCED_MOTION_HOLD_MS)
            finishOnce()
            return@LaunchedEffect
        }

        val startNanos = withFrameNanos { it }
        while (true) {
            val nowNanos = withFrameNanos { it }
            val elapsedMs = ((nowNanos - startNanos) / 1_000_000L).coerceAtLeast(0L)
            timelineT = LaunchLogoTimeline.timelineSecondsForElapsedMs(elapsedMs)
            if (elapsedMs >= LaunchLogoTimeline.TOTAL_DURATION_MS) {
                break
            }
        }
        finishOnce()
    }

    val squarePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = AndroidColor.parseColor("#25C16F")
        }
    }
    val wavePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = AndroidColor.WHITE
        }
    }
    val phoneFillPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = AndroidColor.parseColor("#FFFDF4")
            setShadowLayer(5f, 0f, 4f, AndroidColor.argb(97, 11, 92, 52))
        }
    }
    val phoneStrokePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = AndroidColor.parseColor("#FFFDF4")
            strokeWidth = 2.4f
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            setShadowLayer(5f, 0f, 4f, AndroidColor.argb(97, 11, 92, 52))
        }
    }
    val passMaskPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = AndroidColor.WHITE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    }
    val dashCutPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = AndroidColor.BLACK
            strokeCap = Paint.Cap.BUTT
            strokeJoin = Paint.Join.ROUND
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        }
    }
    val fadeGradientPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                500f,
                0f,
                722f,
                0f,
                AndroidColor.WHITE,
                AndroidColor.argb(92, 255, 255, 255),
                Shader.TileMode.CLAMP
            )
        }
    }
    val dstInLayerPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
    }
    val wordmarkFillPaint = remember(wordmarkArgb) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = wordmarkArgb
        }
    }
    val letterPenMaskPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = AndroidColor.WHITE
            strokeWidth = 17f
            strokeCap = Paint.Cap.BUTT
            strokeJoin = Paint.Join.ROUND
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
    }

    val scratchPath = remember { Path() }
    val phoneClipPath = remember { Path() }
    val squareRect = remember { RectF() }
    val waveLayerBounds = remember { RectF(270f, 200f, 760f, 720f) }
    val wordLayerBounds = remember { RectF(180f, 715f, 850f, 825f) }
    val dashSteps = remember { floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
            .semantics {
                contentDescription = "CLros Phone launch animation. Tap anywhere to skip."
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { finishOnce() })
            }
            .testTag("launch_splash_overlay")
    ) {
        val geom = geometry
        if (geom != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val t = timelineT
                val scale = LaunchLogoTimeline.computeViewportScale(size.width, size.height)
                if (scale <= 0f) return@Canvas

                drawIntoCanvas { composeCanvas ->
                    val nc = composeCanvas.nativeCanvas
                    nc.save()
                    nc.translate(size.width / 2f - 512f * scale, size.height / 2f - 512f * scale)
                    nc.scale(scale, scale)

                    // 1. Icon group (translated vertically during lift phase)
                    val iconOffY = LaunchLogoTimeline.iconOffsetY(t, geom.centerY, geom.shift)
                    nc.save()
                    nc.translate(0f, iconOffY)

                    // Rounded emerald square pop-in
                    val sqHalf = LaunchLogoTimeline.squareHalf(t, geom.half)
                    if (sqHalf > 0.2f) {
                        val sqRadius = LaunchLogoTimeline.squareCornerRadius(
                            t = t,
                            currentHalf = sqHalf,
                            innerRadius = geom.innerRadius,
                            half = geom.half
                        )
                        squareRect.set(
                            geom.centerX - sqHalf,
                            geom.centerY - sqHalf,
                            geom.centerX + sqHalf,
                            geom.centerY + sqHalf
                        )
                        nc.drawRoundRect(squareRect, sqRadius, sqRadius, squarePaint)
                    }

                    // Signal waves clipped inside the rounded square, masked by travel pass + flowing dashes + horizontal fade
                    if (t > LaunchLogoTimeline.LINES_START) {
                        nc.save()
                        nc.clipPath(geom.insideClipPath)

                        val revealLayer = nc.saveLayer(waveLayerBounds, null)
                        nc.drawPath(geom.waveLinesPath, wavePaint)
                        nc.drawPath(geom.waveJoinsPath, wavePaint)

                        // Apply fadeDash mask (gradient alpha + animated dash cuts)
                        val fadeDashMaskLayer = nc.saveLayer(waveLayerBounds, dstInLayerPaint)
                        nc.drawRect(waveLayerBounds, fadeGradientPaint)

                        val flow = LaunchLogoTimeline.dashFlow(t)
                        geom.dashedLines.forEach { dLine ->
                            val span = dLine.dashCount * LaunchLogoTimeline.DASH_PERIOD
                            for (k in 0 until dLine.dashCount) {
                                val s = dLine.firstOffset + ((k * LaunchLogoTimeline.DASH_PERIOD + flow) % span)
                                val gap = LaunchLogoTimeline.lerp(
                                    6f,
                                    9.5f,
                                    LaunchLogoTimeline.clamp01(s / dLine.totalLength.coerceAtLeast(1f))
                                ) * LaunchLogoTimeline.smoothstep((s - dLine.firstOffset + 3f) / 14f)
                                if (gap < 0.2f || s > dLine.totalLength - 8f) continue

                                scratchPath.reset()
                                var midWidth = 5f
                                for (stepIdx in dashSteps.indices) {
                                    val pt = dLine.sampleAt(s + gap * dashSteps[stepIdx])
                                    if (stepIdx == 0) {
                                        scratchPath.moveTo(pt.x, pt.y)
                                    } else {
                                        scratchPath.lineTo(pt.x, pt.y)
                                    }
                                    if (stepIdx == 2) midWidth = pt.w
                                }
                                dashCutPaint.strokeWidth = midWidth + 4.2f
                                nc.drawPath(scratchPath, dashCutPaint)
                            }
                        }
                        nc.restoreToCount(fadeDashMaskLayer)

                        // Apply progressive left-to-right pass reveal mask until all lines finish
                        if (!LaunchLogoTimeline.areAllLinesDone(t)) {
                            val passMaskLayer = nc.saveLayer(waveLayerBounds, dstInLayerPaint)
                            geom.passLines.forEachIndexed { idx, passLine ->
                                val q = LaunchLogoTimeline.lineProgress(t, idx)
                                if (q > 0f) {
                                    passMaskPaint.strokeWidth = 17f
                                    extractPartialPath(passLine.mainPath, q, scratchPath)
                                    nc.drawPath(scratchPath, passMaskPaint)

                                    passLine.wideUpperLeftPath?.let { wide ->
                                        val u = LaunchLogoTimeline.clamp01(q * 3.2f)
                                        if (u > 0f) {
                                            passMaskPaint.strokeWidth = 50f
                                            extractPartialPath(wide, u, scratchPath)
                                            nc.drawPath(scratchPath, passMaskPaint)
                                        }
                                    }
                                }
                            }
                            nc.restoreToCount(passMaskLayer)
                        }

                        nc.restoreToCount(revealLayer)
                        nc.restore()
                    }

                    // Emerald silhouette knockout behind phone once waves begin
                    if (t >= LaunchLogoTimeline.LINES_START) {
                        nc.drawPath(geom.knockPath, squarePaint)
                    }

                    // Ivory phone handset (progressive outline + rising liquid sine-wave fill + drop shadow)
                    val fp = LaunchLogoTimeline.phoneFillProgress(t)
                    val level = LaunchLogoTimeline.lerp(640f, 285f, fp)
                    val swell = 8f * sin(PI.toFloat() * fp)

                    if (fp > 0f) {
                        phoneClipPath.reset()
                        phoneClipPath.moveTo(340f, 660f)
                        var x = 340
                        while (x <= 680) {
                            val y = level + swell * sin(x * 0.05f - t * 9f)
                            phoneClipPath.lineTo(x.toFloat(), y)
                            x += 8
                        }
                        phoneClipPath.lineTo(680f, 660f)
                        phoneClipPath.close()

                        nc.save()
                        nc.clipPath(phoneClipPath)
                        geom.phoneParts.forEach { part ->
                            nc.drawPath(part.fillPath, phoneFillPaint)
                        }
                        nc.restore()
                    }

                    if (fp < 1f) {
                        geom.phoneParts.forEachIndexed { partIdx, part ->
                            val q = LaunchLogoTimeline.phonePartOutlineProgress(t, partIdx)
                            if (q > 0f) {
                                part.outlineContours.forEach { contour ->
                                    extractPartialPath(contour, q, scratchPath)
                                    nc.drawPath(scratchPath, phoneStrokePaint)
                                }
                            }
                        }
                    }

                    nc.restore() // end icon group

                    // 2. Sequential pen-masked "CLros Phone" wordmark in theme-adaptive inkPrimary
                    geom.letterShapes.forEachIndexed { idx, shape ->
                        val q = LaunchLogoTimeline.letterProgress(t, idx)
                        if (q <= 0f) return@forEachIndexed
                        if (q >= 1f) {
                            nc.drawPath(shape, wordmarkFillPaint)
                        } else {
                            val pen = geom.letterPens.getOrNull(idx)
                            if (pen != null) {
                                val letterLayer = nc.saveLayer(wordLayerBounds, null)
                                nc.drawPath(shape, wordmarkFillPaint)
                                extractPartialPath(pen, q, scratchPath)
                                nc.drawPath(scratchPath, letterPenMaskPaint)
                                nc.restoreToCount(letterLayer)
                            } else {
                                nc.drawPath(shape, wordmarkFillPaint)
                            }
                        }
                    }

                    nc.restore()
                }
            }
        }
    }
}
