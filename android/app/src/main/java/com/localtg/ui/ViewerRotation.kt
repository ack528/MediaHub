package com.localtg.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 查看器里转屏的过渡(照 iOS 相册):系统自带的转屏动画关掉(窗口 rotationAnimation = JUMPCUT),
 * 画面从"转之前在屏幕上的样子"出发 —— 相对新方向歪着 ±90°、还是原来的大小 —— 转正并缩放到新方向下的位置。
 *
 * 以前是系统截一张旧画面转过来再淡出,视频的 SurfaceView 在转屏的头几帧里还是旧尺寸的画面被拉伸到新尺寸(抽动 + 变形),
 * 增强渲染(OpenGL)的画面要等渲染线程按新尺寸重画一帧才对。现在转屏期间视频用一张提前截好的画面替身做动画,
 * 真画面在下面按新尺寸画好,动画结束后替身淡出。
 *
 * 检测放在查看器根部的 BoxWithConstraints 里:新尺寸第一次测量的那一帧就把起点状态设好,不会先闪一帧转好的样子。
 */
class RotationFx {
    var oldW = 0f; private set
    var oldH = 0f; private set
    var newW = 0f; private set
    var newH = 0f; private set
    /** 起点的角度(度,Compose 里顺时针为正)。 */
    var angle = 0f; private set
    /** 进度 0 → 1;1 = 没在过渡。只在绘制阶段读(graphicsLayer / drawBehind),不引起重组。 */
    var t by mutableFloatStateOf(1f)
    /** 视频页盖住 SurfaceView 的替身层不透明度:转动结束后再淡出,露出下面按新尺寸画好的真画面。 */
    var cover by mutableFloatStateOf(0f)
    var seq by mutableIntStateOf(0); private set
    /** 最近一次转屏过渡开始的时间(uptimeMillis):刚转完屏就返回时,要等列表报回这一格的新位置 */
    var lastAt = 0L; private set

    internal var lastW = 0
    internal var lastH = 0
    internal var lastRotation = -1

    val active get() = t < 1f

    private fun eased() = EASE.transform(t.coerceIn(0f, 1f))
    fun angleNow() = angle * (1f - eased())

    /** 宽高比 a 的内容现在的缩放(相对它在新布局里的大小)。 */
    fun scaleNow(a: Float): Float {
        if (!active || newW <= 0f) return 1f
        val s0 = fitWidth(a, oldW, oldH) / fitWidth(a, newW, newH).coerceAtLeast(1f)
        return s0 + (1f - s0) * eased()
    }

    /** 顶栏 / 底栏:转动期间先藏着,后半段淡入到新位置(不跟着画面转)。 */
    fun chromeAlpha() = if (!active) 1f else ((eased() - 0.55f) / 0.45f).coerceIn(0f, 1f)

    /**
     * 每次查看器根部重新测量时调用(组合阶段):尺寸从竖变横 / 从横变竖、屏幕方向变了 90° 时开始一次过渡。返回是否开始了。
     * rotation = Display.getRotation()(画面相对自然方向顺时针转过的角度 / 90)。
     */
    internal fun onSize(w: Int, h: Int, rotation: Int, enabled: Boolean): Boolean {
        val pw = lastW; val ph = lastH; val pr = lastRotation
        lastW = w; lastH = h; lastRotation = rotation
        if (!enabled || pw <= 0 || ph <= 0 || pr < 0 || (pw == w && ph == h)) return false
        val d = ((rotation - pr) % 4 + 4) % 4
        if ((pw > ph) == (w > h) || (d != 1 && d != 3)) return false
        oldW = pw.toFloat(); oldH = ph.toFloat(); newW = w.toFloat(); newH = h.toFloat()
        // 设备逆时针转了 90°(rotation +1):转之前的画面在新方向看是逆时针歪着的 → 从 -90° 转正;反之从 +90°
        angle = if (d == 1) -90f else 90f
        t = 0f; cover = 1f; seq++
        lastAt = android.os.SystemClock.uptimeMillis()
        return true
    }

    /** 屏幕翻转 180°(尺寸不变,不会重新测量):只更新记下的方向,下次 90° 转动的方向才算得对。 */
    internal fun onDisplayRotation(rotation: Int) {
        if (lastRotation >= 0 && ((rotation - lastRotation) % 4 + 4) % 4 == 2) lastRotation = rotation
    }

    companion object {
        /** 前段快、后段柔和地落定(Material 的 emphasized decelerate 近似) */
        val EASE = CubicBezierEasing(0.2f, 0f, 0f, 1f)
        const val DURATION_MS = 380
        const val COVER_FADE_MS = 140
        fun fitWidth(a: Float, w: Float, h: Float): Float = if (a > w / h) w else h * a
    }
}

val LocalRotationFx = staticCompositionLocalOf<RotationFx?> { null }

/** 图片页:跟着转屏过渡转动 / 缩放(以页面中心为轴;页面内容就是居中适应的图片)。 */
fun Modifier.rotationFx(fx: RotationFx?, aspect: () -> Float): Modifier =
    if (fx == null) this else this.graphicsLayer {
        if (fx.active) {
            val s = fx.scaleNow(aspect())
            rotationZ = fx.angleNow(); scaleX = s; scaleY = s
        } else { rotationZ = 0f; scaleX = 1f; scaleY = 1f }
    }

/** 顶栏 / 底栏在转屏过渡里先藏起来再淡入。 */
fun Modifier.rotationChromeFade(fx: RotationFx?): Modifier =
    if (fx == null) this else this.graphicsLayer { alpha = fx.chromeAlpha() }

/** 标题栏上左右拖动 = 拖着翻页:跟手移动,松手按速度 / 拖过的距离吸附到上一页 / 下一页(和直接在图片上滑一样)。 */
val LocalTitleSwipe = staticCompositionLocalOf<Modifier> { Modifier }

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.pagerDragHandle(pager: PagerState, reverse: Boolean, enabled: Boolean): Modifier {
    val scope = rememberCoroutineScope()
    val fling = PagerDefaults.flingBehavior(pager)
    val rev by rememberUpdatedState(reverse)
    val on by rememberUpdatedState(enabled)
    val hap = LocalHaptics.current
    return this.pointerInput(pager, fling) {
        val vt = VelocityTracker()
        var settle: Job? = null
        var dragging = false
        var buzzed = false
        detectHorizontalDragGestures(
            onDragStart = { _ ->
                dragging = on; buzzed = false
                if (dragging) { settle?.cancel(); vt.resetTracking() }
            },
            onDragEnd = {
                if (dragging) {
                    dragging = false
                    val v = vt.calculateVelocity().x
                    settle = scope.launch { pager.scroll { with(fling) { performFling(if (rev) v else -v) } } }
                }
            },
            onDragCancel = {
                if (dragging) { dragging = false; settle = scope.launch { pager.animateScrollToPage(pager.currentPage) } }
            },
        ) { change, dx ->
            if (!dragging) return@detectHorizontalDragGestures
            change.consume()
            vt.addPosition(change.uptimeMillis, change.position)
            val consumed = pager.dispatchRawDelta(if (rev) dx else -dx)
            // 拖到头了(第一张 / 最后一张):轻轻提示一下,和翻页到头的手感一致
            if (!buzzed && consumed == 0f && kotlin.math.abs(dx) > 0.5f && kotlin.math.abs(pager.currentPageOffsetFraction) < 0.001f) { buzzed = true; hap.perform(Hap.Reject) }
        }
    }
}
