package com.localtg.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/** 震动反馈的种类:按"这个操作的分量"选,不要所有点击都用同一种。 */
enum class Hap {
    /** 最轻:翻页 / 切换一项 / 步进(连续出现也不烦) */
    Tick,
    /** 普通点击:按钮、标签页、开关、打开文件 */
    Click,
    /** 长按被识别 / 进入某种模式(倍速、跳转) */
    Long,
    /** 操作完成:保存成功、刷新完成、重新生成完毕 */
    Confirm,
    /** 被拒绝 / 到头了(已经是第一个 / 最后一个、失败) */
    Reject,
    /** 分段 / 单选 / 拖动中的刻度(音量每 10%、进度每 10 秒):最轻,连续出现也不烦(SEGMENT_TICK) */
    Segment,
    /** 开关打开 / 关闭:开比关稍重(TOGGLE_ON / TOGGLE_OFF) */
    ToggleOn, ToggleOff,
    /** 拖动越过"松手就会生效"的阈值 / 又退回阈值以内(下拉刷新、拖拽关闭;GESTURE_THRESHOLD_ACTIVATE / DEACTIVATE) */
    Threshold, ThresholdOff,
}

/**
 * 应用内的震动反馈(设置 → 外观 → 交互 → 震动反馈:关闭 / 轻 / 标准)。
 * 用 Vibrator 的预定义效果(Android 10+,马达调校过,比自己拼时长的手感好),低版本退回短促的单次振动。
 * 不走 View.performHapticFeedback:它会受系统「触感反馈」总开关限制,关了系统开关应用里就完全没有震动;
 * 这里由应用自己的开关决定。level 在每次触发时现读,设置改了马上生效。
 */
class Haptics(context: Context, private val level: () -> Int) {
    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= 31) (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        else @Suppress("DEPRECATION") context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }.getOrNull()?.takeIf { it.hasVibrator() }

    private var last = 0L

    /** 马达支持的基元(Android 11+;设备不支持的基元会被静音,所以先查一遍)。 */
    private val primitives: Set<Int> = runCatching {
        if (Build.VERSION.SDK_INT < 31) emptySet() else {
            val all = intArrayOf(VibrationEffect.Composition.PRIMITIVE_CLICK, VibrationEffect.Composition.PRIMITIVE_TICK, VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
            val ok = vibrator?.arePrimitivesSupported(*all) ?: BooleanArray(0)
            all.filterIndexed { i, _ -> ok.getOrElse(i) { false } }.toSet()
        }
    }.getOrDefault(emptySet())

    fun perform(kind: Hap) {
        val lv = level()
        if (lv <= 0) return
        val v = vibrator ?: return
        val now = android.os.SystemClock.uptimeMillis()
        // 同一瞬间的多个事件(例如点击 + 翻页)只震一次;连续的刻度(Segment)间隔再大一点,快速拖动时不会连成"嗡嗡"
        if (now - last < (if (kind == Hap.Segment) 50 else 35)) return
        last = now
        runCatching { v.vibrate(effect(kind, lv)) }
    }

    /** 新增的几种(开关、刻度、阈值)优先用基元合成:比预定义效果更干脆、更轻,可以调力度。 */
    private fun composed(kind: Hap, lv: Int): VibrationEffect? {
        if (Build.VERSION.SDK_INT < 31) return null
        val k = if (lv >= 2) 1f else 0.7f
        val (prim, scale) = when (kind) {
            Hap.Segment -> VibrationEffect.Composition.PRIMITIVE_LOW_TICK to 0.55f
            Hap.ToggleOn -> VibrationEffect.Composition.PRIMITIVE_CLICK to 0.75f
            Hap.ToggleOff -> VibrationEffect.Composition.PRIMITIVE_TICK to 0.7f
            Hap.Threshold -> VibrationEffect.Composition.PRIMITIVE_TICK to 0.85f
            Hap.ThresholdOff -> VibrationEffect.Composition.PRIMITIVE_LOW_TICK to 0.6f
            else -> return null
        }
        val p = if (prim in primitives) prim else if (VibrationEffect.Composition.PRIMITIVE_TICK in primitives) VibrationEffect.Composition.PRIMITIVE_TICK else return null
        return VibrationEffect.startComposition().addPrimitive(p, (scale * k).coerceIn(0f, 1f)).compose()
    }

    private fun effect(kind: Hap, lv: Int): VibrationEffect {
        val strong = lv >= 2
        composed(kind, lv)?.let { return it }
        if (Build.VERSION.SDK_INT >= 29) {
            val id = when (kind) {
                Hap.Tick -> VibrationEffect.EFFECT_TICK
                Hap.Click -> if (strong) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK
                Hap.Long -> if (strong) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_CLICK
                Hap.Confirm -> VibrationEffect.EFFECT_DOUBLE_CLICK
                Hap.Reject -> if (strong) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_CLICK
                Hap.ToggleOn -> if (strong) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK
                Hap.Segment, Hap.ToggleOff, Hap.Threshold, Hap.ThresholdOff -> VibrationEffect.EFFECT_TICK
            }
            return VibrationEffect.createPredefined(id)
        }
        val (ms, amp) = when (kind) {
            Hap.Tick -> 8L to 60
            Hap.Click -> (if (strong) 14L else 9L) to (if (strong) 140 else 80)
            Hap.Long -> (if (strong) 28L else 18L) to (if (strong) 220 else 140)
            Hap.Confirm -> 30L to 160
            Hap.Reject -> (if (strong) 40L else 25L) to (if (strong) 255 else 180)
            Hap.ToggleOn -> 10L to 100
            Hap.Segment, Hap.ToggleOff, Hap.Threshold, Hap.ThresholdOff -> 6L to 50
        }
        return VibrationEffect.createOneShot(ms, amp)
    }
}

/** 页面里用:`val hap = LocalHaptics.current` → `hap.perform(Hap.Click)`。没有提供时(预览)什么都不做。 */
val LocalHaptics = staticCompositionLocalOf<Haptics?> { null }

fun Haptics?.perform(kind: Hap) { this?.perform(kind) }

/** 点击时先震一下再执行:`Modifier.hapticClickable { ... }`。 */
@Composable
fun Modifier.hapticClickable(kind: Hap = Hap.Click, onClick: () -> Unit): Modifier {
    val hap = LocalHaptics.current
    return this.clickable { hap.perform(kind); onClick() }
}
