package com.localtg.ui.hyper

import android.os.Build
import android.view.RoundedCorner
import android.view.ViewTreeObserver
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardColors
import top.yukonga.miuix.kmp.basic.CardDefaults
import com.kyant.shapes.RoundedRectangle
import top.yukonga.miuix.kmp.squircle.isSquircleEnabled
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// 严格对齐 HyperChanger SharedViewTransitions & MomentumPredictiveBack 的弹簧参数与时长
private const val SEAMLESS_VISIBILITY_THRESHOLD = 0.0002f
private const val SEAMLESS_OPEN_STIFFNESS = 340f
private const val SEAMLESS_CLOSE_STIFFNESS = 390f

private val seamlessOpenSpring = spring<Float>(
    dampingRatio = 0.94f,
    stiffness = SEAMLESS_OPEN_STIFFNESS,
    visibilityThreshold = SEAMLESS_VISIBILITY_THRESHOLD,
)

private val seamlessCloseSpring = spring<Float>(
    dampingRatio = 0.96f,
    stiffness = SEAMLESS_CLOSE_STIFFNESS,
    visibilityThreshold = SEAMLESS_VISIBILITY_THRESHOLD,
)

private val seamlessOffsetSpring = spring<Offset>(
    dampingRatio = 0.92f,
    stiffness = SEAMLESS_CLOSE_STIFFNESS,
)

private val momentumRecoverSpring = spring<Float>(
    dampingRatio = 0.88f,
    stiffness = 360f,
    visibilityThreshold = 0.0005f,
)

val ColorCardCornerRadius = 22.5.dp

class SeamlessCardGeometry {
    var coordinates: LayoutCoordinates? = null
    var radius by mutableFloatStateOf(0f)
    var color by mutableStateOf(Color.Transparent)
    var squircle by mutableStateOf(false)
    var bottomPaddingPx = 0f
    fun bounds() = coordinates?.takeIf { it.isAttached }?.boundsInWindow(clipBounds = false)
}

val LocalSeamlessCard = staticCompositionLocalOf<SeamlessCardGeometry?> { null }

/** 连续曲率卡片:兼容 Hyper(MIUIX Card)与 Color(Squircle 22.5dp 卡片),同时记录窗口坐标给一镜到底转场用。 */
@Composable
fun SeamlessCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = CardDefaults.CornerRadius,
    insideMargin: PaddingValues = CardDefaults.InsideMargin,
    colors: CardColors = CardDefaults.defaultColors(),
    pressFeedbackType: PressFeedbackType = PressFeedbackType.None,
    showIndication: Boolean = false,
    holdDownState: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val geometry = remember { SeamlessCardGeometry() }
    val style = LocalHyperStyle.current
    val effectiveRadius = if (style == HyperInterfaceStyle.COLOR) ColorCardCornerRadius else cornerRadius
    val density = LocalDensity.current
    geometry.radius = with(density) { effectiveRadius.toPx() }
    geometry.bottomPaddingPx = with(density) { insideMargin.calculateBottomPadding().toPx() }
    geometry.color = colors.color
    geometry.squircle = isSquircleEnabled() || style == HyperInterfaceStyle.COLOR
    CompositionLocalProvider(LocalSeamlessCard provides geometry) {
        val tracked = modifier.onGloballyPositioned { geometry.coordinates = it }
        if (style == HyperInterfaceStyle.COLOR) {
            val shape = remember(effectiveRadius) { RoundedRectangle(effectiveRadius) }
            Column(
                tracked.fillMaxWidth().clip(shape).background(colors.color)
                    .then(
                        if (onClick != null || onLongPress != null) {
                            Modifier.combinedClickable(onClick = { onClick?.invoke() }, onLongClick = onLongPress)
                        } else Modifier,
                    )
                    .padding(insideMargin),
                content = content,
            )
            return@CompositionLocalProvider
        }
        if (onClick == null && onLongPress == null && pressFeedbackType == PressFeedbackType.None &&
            !showIndication && !holdDownState
        ) {
            MiuixCard(tracked, cornerRadius, insideMargin, colors, content)
        } else {
            MiuixCard(
                tracked, cornerRadius, insideMargin, colors,
                pressFeedbackType, showIndication, holdDownState, onClick, onLongPress, content,
            )
        }
    }
}

class SeamlessSource(
    val level: Int,
    val unscaledBounds: () -> Rect?,
    val unscaledCardBounds: () -> Rect?,
    val backgroundScale: () -> Float,
    val layer: GraphicsLayer,
    val card: SeamlessCardGeometry?,
)

data class RegisteredSeamlessTarget(
    val level: Int,
    val source: SeamlessSource,
    val onClick: () -> Unit,
)

private data class SeamlessCorners(
    val topLeft: Float,
    val topRight: Float,
    val bottomRight: Float,
    val bottomLeft: Float,
) {
    constructor(radius: Float) : this(radius, radius, radius, radius)
}

@Composable
fun rememberBottomScreenCornerRadius(fallback: Dp = 28.dp, position: Int = RoundedCorner.POSITION_BOTTOM_RIGHT): Dp {
    val view = LocalView.current
    val density = LocalDensity.current
    var radius by remember { mutableStateOf(fallback) }
    LaunchedEffect(view, position) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            var insets = view.rootWindowInsets
            if (insets == null) {
                delay(100)
                insets = view.rootWindowInsets
            }
            val px = insets?.getRoundedCorner(position)?.radius ?: 0
            if (px > 0) radius = with(density) { px.toDp() }
        }
    }
    return radius
}

@Composable
private fun rememberScreenCorners(): SeamlessCorners {
    val view = LocalView.current
    val fallback = with(LocalDensity.current) { 28.dp.toPx() }
    fun read(): SeamlessCorners {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return SeamlessCorners(fallback)
        val insets = view.rootWindowInsets ?: return SeamlessCorners(fallback)
        fun radius(pos: Int) = insets.getRoundedCorner(pos)?.radius?.toFloat() ?: 0f
        return SeamlessCorners(
            radius(RoundedCorner.POSITION_TOP_LEFT),
            radius(RoundedCorner.POSITION_TOP_RIGHT),
            radius(RoundedCorner.POSITION_BOTTOM_RIGHT),
            radius(RoundedCorner.POSITION_BOTTOM_LEFT),
        )
    }
    var corners by remember(view, fallback) { mutableStateOf(read()) }
    DisposableEffect(view, fallback) {
        val listener = ViewTreeObserver.OnGlobalLayoutListener { corners = read() }
        val obs = view.viewTreeObserver
        obs.addOnGlobalLayoutListener(listener)
        corners = read()
        onDispose { if (obs.isAlive) obs.removeOnGlobalLayoutListener(listener) }
    }
    return corners
}

private fun mix(start: Float, end: Float, progress: Float) = start + (end - start) * progress

private fun mix(start: Rect, end: Rect, progress: Float) = Rect(
    mix(start.left, end.left, progress),
    mix(start.top, end.top, progress),
    mix(start.right, end.right, progress),
    mix(start.bottom, end.bottom, progress),
)

fun scaleRectAroundCenter(rect: Rect, center: Offset, scale: Float): Rect = Rect(
    center.x + (rect.left - center.x) * scale,
    center.y + (rect.top - center.y) * scale,
    center.x + (rect.right - center.x) * scale,
    center.y + (rect.bottom - center.y) * scale,
)

fun unscaleRectAroundCenter(rect: Rect, center: Offset, scale: Float): Rect {
    val s = scale.coerceAtLeast(0.01f)
    return Rect(
        center.x + (rect.left - center.x) / s,
        center.y + (rect.top - center.y) / s,
        center.x + (rect.right - center.x) / s,
        center.y + (rect.bottom - center.y) / s,
    )
}

private fun Path.seamlessMask(rect: Rect, corners: SeamlessCorners, squircle: Float) {
    reset()
    val limit = min(rect.width, rect.height).coerceAtLeast(0f) / 2f
    val extension = mix(1f, 1.1f, squircle)
    val control = mix(.5522848f, .643f, squircle)
    val tl = (corners.topLeft * extension).coerceIn(0f, limit)
    val tr = (corners.topRight * extension).coerceIn(0f, limit)
    val br = (corners.bottomRight * extension).coerceIn(0f, limit)
    val bl = (corners.bottomLeft * extension).coerceIn(0f, limit)
    val l = rect.left; val t = rect.top; val r = rect.right; val b = rect.bottom
    moveTo(l + tl, t)
    lineTo(r - tr, t)
    cubicTo(r - tr * (1f - control), t, r, t + tr * (1f - control), r, t + tr)
    lineTo(r, b - br)
    cubicTo(r, b - br * (1f - control), r - br * (1f - control), b, r - br, b)
    lineTo(l + bl, b)
    cubicTo(l + bl * (1f - control), b, l, b - bl * (1f - control), l, b - bl)
    lineTo(l, t + tl)
    cubicTo(l, t + tl * (1f - control), l + tl * (1f - control), t, l + tl, t)
    close()
}

private fun seamlessSmoothStep(start: Float, end: Float, value: Float): Float {
    val t = ((value - start) / (end - start)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

fun searchPhase(progress: Float, start: Float, end: Float): Float =
    ((progress - start) / (end - start)).coerceIn(0f, 1f)

class SeamlessEntry(
    val id: Long,
    var source: SeamlessSource,
    val fallbackUnscaledBounds: Rect,
) {
    val progress = Animatable(0f, visibilityThreshold = SEAMLESS_VISIBILITY_THRESHOLD)
    val gestureOffset = Animatable(Offset.Zero, Offset.VectorConverter)
    var gesturing by mutableStateOf(false)
    var closing by mutableStateOf(false)
    var releaseVelocity = 0f
    private var activeJob: Job? = null

    fun stopAnimations() {
        activeJob?.cancel()
        activeJob = null
    }

    fun launch(scope: CoroutineScope) {
        val currentVelocity = progress.velocity
        stopAnimations()
        closing = false
        gesturing = false
        activeJob = scope.launch {
            coroutineScope {
                launch { progress.animateTo(1f, seamlessOpenSpring, initialVelocity = currentVelocity) }
                launch { gestureOffset.animateTo(Offset.Zero, seamlessOffsetSpring) }
            }
        }
    }

    fun close(scope: CoroutineScope, initialVelocity: Float = 0f, onFinished: (SeamlessEntry) -> Unit) {
        val velocity = if (initialVelocity != 0f) initialVelocity else progress.velocity
        stopAnimations()
        closing = true
        gesturing = false
        activeJob = scope.launch {
            val clampedVelocity = velocity.coerceIn(
                -sqrt(SEAMLESS_CLOSE_STIFFNESS) * progress.value.coerceAtLeast(0f),
                sqrt(SEAMLESS_CLOSE_STIFFNESS) * 0.25f,
            )
            coroutineScope {
                launch { progress.animateTo(0f, seamlessCloseSpring, initialVelocity = clampedVelocity) }
                launch { gestureOffset.animateTo(Offset.Zero, seamlessOffsetSpring) }
            }
            if (closing) onFinished(this@SeamlessEntry)
        }
    }

    suspend fun recoverAfterCancelledGesture() {
        if (closing) return
        val velocity = releaseVelocity.coerceIn(-1f, sqrt(SEAMLESS_OPEN_STIFFNESS) * 0.3f)
        coroutineScope {
            launch { progress.animateTo(1f, seamlessOpenSpring, initialVelocity = velocity) }
            launch { gestureOffset.animateTo(Offset.Zero, seamlessOffsetSpring) }
        }
    }
}

class SeamlessNavigationState {
    var rootCoordinates: LayoutCoordinates? = null
    val levelScales = mutableStateMapOf<Int, Float>()
    val entries = mutableStateMapOf<Int, SeamlessEntry>()
    val targets = mutableStateMapOf<Any, RegisteredSeamlessTarget>()
    var pendingSource: SeamlessSource? = null
    private var nextId = 1L

    fun rootBounds(): Rect? = rootCoordinates?.takeIf { it.isAttached }?.boundsInWindow()

    fun setLevelScale(level: Int, scale: Float) {
        if (levelScales[level] != scale) levelScales[level] = scale
    }

    fun scaleForLevel(level: Int): Float = levelScales[level] ?: 1f

    fun createEntry(enabled: Boolean): SeamlessEntry? {
        val source = pendingSource
        val bounds = if (enabled) source?.unscaledBounds() else null
        return if (source != null && bounds != null && bounds.width > 0f && bounds.height > 0f) {
            SeamlessEntry(nextId++, source, bounds)
        } else null
    }
}

val LocalSeamlessNavigation = compositionLocalOf<SeamlessNavigationState?> { null }
val LocalSeamlessLevel = compositionLocalOf { 0 }

/** 一镜到底页面容器:源矩形到全屏连续形变、3D 透视倾角、交叉高斯模糊、底层联动缩放。 */
@Composable
fun SeamlessPageFrame(
    entry: SeamlessEntry?,
    rootSize: IntSize,
    coveredBlurDp: Float = 0f,
    coveredScale: Float = 1f,
    coveredCornerDp: Float = 0f,
    coveredDimAlpha: Float = 0f,
    content: @Composable () -> Unit,
) {
    if (entry == null) {
        content()
        return
    }
    if (rootSize.width <= 0 || rootSize.height <= 0) return
    val p = entry.progress.value.coerceIn(0f, 1f)
    if (p <= 0.0005f && entry.closing) return

    val density = LocalDensity.current
    val screenCorners = rememberScreenCorners()
    val fallbackCardRadius = with(density) { 26.dp.toPx() }
    val clipPath = remember { Path() }
    val surfaceColor = MiuixTheme.colorScheme.surface

    val fullBounds = Rect(0f, 0f, rootSize.width.toFloat(), rootSize.height.toFloat())
    val center = Offset(fullBounds.width * 0.5f, fullBounds.height * 0.5f)
    val bgScale = entry.source.backgroundScale()
    val baseUnscaled = entry.source.unscaledBounds() ?: entry.fallbackUnscaledBounds
    val targetSourceBounds = scaleRectAroundCenter(baseUnscaled, center, bgScale)
    val rect = mix(targetSourceBounds, fullBounds, p).translate(entry.gestureOffset.value * p)

    val card = entry.source.card
    val sourceRadius = card?.radius ?: with(density) { 18.dp.toPx() }
    val cardUnscaled = entry.source.unscaledCardBounds() ?: baseUnscaled
    val targetCardBounds = scaleRectAroundCenter(cardUnscaled, center, bgScale)
    val sourceMask = mix(targetCardBounds, targetSourceBounds, seamlessSmoothStep(0f, 0.2f, p))
    val maskBounds = mix(sourceMask, fullBounds, p).translate(entry.gestureOffset.value * p)

    val minFlightRadius = if (p < 0.992f) fallbackCardRadius * (1f - p) else 0f
    val corners = SeamlessCorners(
        mix(sourceRadius, maxOf(screenCorners.topLeft, minFlightRadius), p),
        mix(sourceRadius, maxOf(screenCorners.topRight, minFlightRadius), p),
        mix(sourceRadius, maxOf(screenCorners.bottomRight, minFlightRadius), p),
        mix(sourceRadius, maxOf(screenCorners.bottomLeft, minFlightRadius), p),
    )

    val detailAlpha = seamlessSmoothStep(0.05f, 0.44f, p)
    val detailBlur = 14f * (1f - seamlessSmoothStep(0.05f, 0.56f, p))
    val sourceAlpha = 1f - seamlessSmoothStep(0.02f, 0.34f, p)
    val sourceBlur = 6f * seamlessSmoothStep(0.04f, 0.34f, p)

    val normX = ((targetSourceBounds.center.x - center.x) / (fullBounds.width * 0.5f)).coerceIn(-1f, 1f)
    val normY = ((targetSourceBounds.center.y - center.y) / (fullBounds.height * 0.5f)).coerceIn(-1f, 1f)
    val tiltEnvelope = sin(PI * p.toDouble().pow(0.85)).toFloat().coerceIn(0f, 1f)
    val maxGestureDx = with(density) { 26.dp.toPx() }.coerceAtLeast(1f)
    val maxGestureDy = with(density) { 28.dp.toPx() }.coerceAtLeast(1f)
    val gestureNormX = (entry.gestureOffset.value.x / maxGestureDx).coerceIn(-1f, 1f)
    val gestureNormY = (entry.gestureOffset.value.y / maxGestureDy).coerceIn(-1f, 1f)
    val tiltX = normY * tiltEnvelope * 4.5f - gestureNormY * 3.5f * p
    val tiltY = normX * tiltEnvelope * 6.5f + gestureNormX * 4.5f * p
    val tiltZ = gestureNormX * 1.4f * p

    Box(
        Modifier
            .fillMaxSize()
            .then(if (coveredBlurDp > 0.05f) Modifier.blur(coveredBlurDp.dp) else Modifier)
            .graphicsLayer {
                val pivotX = (rect.center.x / fullBounds.width).coerceIn(0f, 1f)
                val pivotY = (rect.center.y / fullBounds.height).coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(pivotX, pivotY)
                rotationX = tiltX
                rotationY = tiltY
                rotationZ = tiltZ
                cameraDistance = 22f
                scaleX = coveredScale
                scaleY = coveredScale
            }
            .drawWithContent {
                val effectiveCorners = if (coveredCornerDp > 0.5f) {
                    val c = coveredCornerDp.dp.toPx()
                    SeamlessCorners(
                        maxOf(corners.topLeft, c),
                        maxOf(corners.topRight, c),
                        maxOf(corners.bottomRight, c),
                        maxOf(corners.bottomLeft, c),
                    )
                } else corners
                clipPath.seamlessMask(maskBounds, effectiveCorners, if (card?.squircle == true) 1f - p * 0.65f else 0f)
                drawContext.canvas.save()
                drawContext.canvas.clipRect(rect.left, rect.top, rect.right, rect.bottom)
                drawContext.canvas.clipPath(clipPath)
                drawRect(color = surfaceColor, topLeft = rect.topLeft, size = rect.size)
                drawContent()
                if (coveredDimAlpha > 0.002f) {
                    drawRect(color = Color.Black.copy(alpha = coveredDimAlpha))
                }
                drawContext.canvas.restore()
            },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val scale = (rect.width / fullBounds.width).coerceAtLeast(0.01f)
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = scale
                    scaleY = scale
                    translationX = rect.left
                    translationY = rect.top
                    alpha = detailAlpha
                }
                .then(if (detailBlur > 0.05f) Modifier.blur(detailBlur.dp) else Modifier),
        ) {
            content()
        }
        if (sourceAlpha > 0.005f) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = sourceAlpha }
                    .then(if (sourceBlur > 0.05f) Modifier.blur(sourceBlur.dp) else Modifier),
            ) {
                val layer = entry.source.layer
                if (layer.size.width > 0 && layer.size.height > 0 && !layer.isReleased) {
                    val scale = rect.width / layer.size.width
                    drawContext.canvas.save()
                    drawContext.canvas.translate(rect.left, rect.top)
                    drawContext.canvas.scale(scale, scale)
                    drawLayer(layer)
                    drawContext.canvas.restore()
                }
            }
        }
    }
}

@Composable
fun SeamlessPredictiveBack(
    entry: SeamlessEntry?,
    enabled: Boolean,
    maxProgress: Float,
    onBack: () -> Unit,
) {
    val currentEntry by rememberUpdatedState(entry)
    val currentBack by rememberUpdatedState(onBack)
    val density = LocalDensity.current
    val maxDx = with(density) { 26.dp.toPx() }
    val maxDy = with(density) { 28.dp.toPx() }
    PredictiveBackHandler(enabled = enabled && entry != null && !entry.closing) { events ->
        val active = currentEntry ?: return@PredictiveBackHandler
        active.stopAnimations()
        val startProgress = active.progress.value.coerceIn(0.05f, 1f)
        active.releaseVelocity = 0f
        active.gesturing = true
        var firstTouchY: Float? = null
        var lastProgress = startProgress
        var lastTime = 0L
        try {
            events.collect { event ->
                val baseTouchY = firstTouchY ?: event.touchY
                if (firstTouchY == null) firstTouchY = baseTouchY
                val p = event.progress.coerceIn(0f, 1f)
                val next = (startProgress * (1f - 0.44f * maxProgress.coerceIn(0.1f, 1f) * p)).coerceIn(0.05f, 1f)
                val dir = if (event.swipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
                val dx = dir * p * maxDx
                val dy = ((event.touchY - baseTouchY) * 0.22f).coerceIn(-maxDy, maxDy)
                val now = System.nanoTime()
                if (lastTime != 0L) {
                    val seconds = (now - lastTime) / 1_000_000_000f
                    if (seconds > 0.001f) {
                        val inst = (next - lastProgress) / seconds
                        active.releaseVelocity = (active.releaseVelocity * 0.6f + inst * 0.4f).coerceIn(-4f, 4f)
                    }
                }
                lastTime = now
                lastProgress = next
                active.progress.snapTo(next)
                active.gestureOffset.snapTo(Offset(dx, dy))
            }
            active.gesturing = false
            currentBack()
        } catch (_: CancellationException) {
            withContext(NonCancellable) {
                active.gesturing = false
                active.recoverAfterCancelledGesture()
            }
        } finally {
            active.gesturing = false
        }
    }
}

/** 录制任意可点击区域(卡片/列表行)作为一镜到底无缝展开起点。 */
@Composable
fun SeamlessOrigin(
    enabled: Boolean = true,
    onClick: () -> Unit,
    content: @Composable (triggerClick: () -> Unit) -> Unit,
) {
    val navigation = LocalSeamlessNavigation.current
    if (navigation == null || !enabled) {
        content(onClick)
        return
    }
    val level = LocalSeamlessLevel.current
    val layer = rememberGraphicsLayer()
    val card = LocalSeamlessCard.current
    val cardColor = card?.color ?: CardDefaults.defaultColors().color
    val sourceClip = remember { Path() }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    fun unscaledWindowRect(windowRect: Rect?): Rect? {
        val target = windowRect ?: return null
        if (target.width <= 0f || target.height <= 0f) return null
        val root = navigation.rootBounds() ?: return target
        val local = target.translate(Offset(-root.left, -root.top))
        val center = Offset(root.width * 0.5f, root.height * 0.5f)
        return unscaleRectAroundCenter(local, center, navigation.scaleForLevel(level))
    }

    val source = remember(navigation, level, layer, card) {
        SeamlessSource(
            level = level,
            unscaledBounds = { unscaledWindowRect(coordinates?.takeIf { it.isAttached }?.boundsInWindow(clipBounds = false)) },
            unscaledCardBounds = { unscaledWindowRect(card?.bounds()) },
            backgroundScale = { navigation.scaleForLevel(level) },
            layer = layer,
            card = card,
        )
    }

    val targetKey = remember { Any() }
    val currentOnClick by rememberUpdatedState(onClick)
    val invokeClick: () -> Unit = remember(navigation, source) {
        {
            navigation.pendingSource = source
            try { currentOnClick() } finally { navigation.pendingSource = null }
        }
    }

    DisposableEffect(navigation, level, source, enabled) {
        if (enabled) navigation.targets[targetKey] = RegisteredSeamlessTarget(level, source, invokeClick)
        else navigation.targets.remove(targetKey)
        onDispose { navigation.targets.remove(targetKey) }
    }

    Box(
        Modifier
            .onGloballyPositioned { coordinates = it }
            .drawWithContent {
                layer.record {
                    val rowBounds = coordinates?.takeIf { it.isAttached }?.boundsInWindow(clipBounds = false)
                    val cardBounds = card?.bounds()
                    drawContext.canvas.save()
                    if (rowBounds != null && cardBounds != null) {
                        sourceClip.seamlessMask(
                            cardBounds.translate(Offset(-rowBounds.left, -rowBounds.top)),
                            SeamlessCorners(card.radius),
                            if (card.squircle) 1f else 0f,
                        )
                        drawContext.canvas.clipPath(sourceClip)
                    }
                    drawRect(cardColor)
                    this@drawWithContent.drawContent()
                    drawContext.canvas.restore()
                }
                drawLayer(layer)
            },
    ) {
        content(invokeClick)
    }
}

@Stable
class MomentumBackState {
    private val animProgress = Animatable(0f, visibilityThreshold = 0.0005f)
    private val animVerticalOffset = Animatable(0f)

    val progress: Float get() = animProgress.value
    var gestureProgress by mutableFloatStateOf(0f); private set
    val verticalOffsetPx: Float get() = animVerticalOffset.value
    var isSwiping by mutableStateOf(false); private set
    var swipeEdge by mutableIntStateOf(BackEventCompat.EDGE_LEFT); private set
    private var hasGestureEvent = false
    private var firstTouchY: Float? = null
    private var activeJob: Job? = null

    val exitDirection: Int
        get() = if (isSwiping && hasGestureEvent && swipeEdge == BackEventCompat.EDGE_LEFT) 1 else -1

    fun stopAnimations() {
        activeJob?.cancel()
        activeJob = null
    }

    suspend fun reset() {
        stopAnimations()
        animProgress.snapTo(0f)
        animVerticalOffset.snapTo(0f)
        gestureProgress = 0f
        isSwiping = false
        hasGestureEvent = false
        firstTouchY = null
    }

    fun begin() {
        stopAnimations()
        hasGestureEvent = false
        firstTouchY = null
        isSwiping = true
    }

    suspend fun update(event: BackEventCompat, maxProgress: Float) {
        hasGestureEvent = true
        val baseY = firstTouchY ?: event.touchY
        if (firstTouchY == null) firstTouchY = baseY
        val p = min(event.progress, maxProgress).coerceIn(0f, 1f)
        animProgress.snapTo(p)
        animVerticalOffset.snapTo(event.touchY - baseY)
        gestureProgress = p
        swipeEdge = event.swipeEdge
    }

    fun commit(scope: CoroutineScope) {
        stopAnimations()
        activeJob = scope.launch { animVerticalOffset.animateTo(0f, momentumRecoverSpring) }
    }

    suspend fun recoverAfterCancel() {
        stopAnimations()
        try {
            coroutineScope {
                launch { animProgress.animateTo(0f, momentumRecoverSpring) }
                launch { animVerticalOffset.animateTo(0f, momentumRecoverSpring) }
            }
        } finally {
            gestureProgress = 0f
            isSwiping = false
            hasGestureEvent = false
            firstTouchY = null
        }
    }
}

@Composable
fun rememberMomentumPredictiveBack(
    enabled: Boolean,
    onBack: () -> Unit,
    maxProgress: Float = 0.9f,
    resetDelayMillis: Long = 280L,
): MomentumBackState {
    val state = remember { MomentumBackState() }
    val latestOnBack by rememberUpdatedState(onBack)
    val scope = rememberCoroutineScope()

    PredictiveBackHandler(enabled = enabled) { events ->
        state.begin()
        var committed = false
        try {
            events.collect { event -> state.update(event, maxProgress.coerceIn(0.1f, 1f)) }
            committed = true
            state.commit(scope)
            latestOnBack()
        } catch (_: CancellationException) {
            withContext(NonCancellable) {
                if (!committed) state.recoverAfterCancel()
            }
        } finally {
            if (!committed && !state.isSwiping) {
                withContext(NonCancellable) { state.reset() }
            }
        }
    }
    LaunchedEffect(enabled) {
        if (!enabled) {
            delay(resetDelayMillis)
            state.reset()
        }
    }
    return state
}

@Composable
private fun rememberDeviceCornerRadius(): Dp {
    val view = LocalView.current
    val density = LocalDensity.current
    var radius by remember { mutableStateOf(28.dp) }
    LaunchedEffect(view) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            var insets = view.rootWindowInsets
            if (insets == null) {
                delay(100)
                insets = view.rootWindowInsets
            }
            val px = insets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
            if (px > 0) radius = with(density) { px.toDp() }
        }
    }
    return radius
}

@Composable
fun Modifier.momentumBackTransform(state: MomentumBackState): Modifier {
    val density = LocalDensity.current
    val deviceCorner = rememberDeviceCornerRadius()
    val progress = if (state.isSwiping) state.progress.coerceIn(0f, 1f) else 0f
    val direction = if (state.swipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
    val scale = 1f - progress * 0.12f
    val maxFollowY = with(density) { 80.dp.toPx() }.coerceAtLeast(1f)
    val clampedFollowY = state.verticalOffsetPx.coerceIn(-maxFollowY, maxFollowY)
    val followNormY = (clampedFollowY / maxFollowY).coerceIn(-1f, 1f)
    val translationX = direction * progress * with(density) { 44.dp.toPx() }
    val translationY = progress * with(density) { 8.dp.toPx() } + clampedFollowY * 0.45f
    val tiltY = direction * progress * 7.5f
    val tiltX = -followNormY * 4.5f * (0.35f + 0.65f * progress)
    val tiltZ = direction * progress * 1.4f + followNormY * direction * 0.8f

    return graphicsLayer {
        transformOrigin = TransformOrigin.Center
        scaleX = scale
        scaleY = scale
        this.translationX = translationX
        this.translationY = translationY
        rotationX = tiltX
        rotationY = tiltY
        rotationZ = tiltZ
        cameraDistance = 22f
    }.clip(RoundedCornerShape(deviceCorner * progress))
}
