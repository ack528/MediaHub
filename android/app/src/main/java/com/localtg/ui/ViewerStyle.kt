package com.localtg.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 查看器 / 播放器的设计令牌:和软件主体(网页界面,HeroUI 深色主题 + android/web/src/index.css 的覆盖)同一套颜色、圆角和字号。
 * 查看器的背景永远是黑的,所以浮在上面的菜单、提示都用深色主题的值,不随系统浅色 / 深色变化。
 *
 *   网页令牌              这里
 *   --accent(深色)       Accent    #429AFE(6.0.0:深色主题提亮的蓝,黑底上更清楚)
 *   --overlay(深色)      Overlay   #2A2A2E(比黑色画面亮,菜单和画面分得开)
 *   轨道                  Surface2  #38383D(浮层里的分段轨道、次要按钮,比浮层再亮一档)
 *   --segment(深色)      Segment   #56565C(分段选择的选中块)
 *   --muted(深色)        Muted     #96969C
 *   --separator(深色)    Separator #3A3A3E
 *   rounded-3xl / 2xl     卡片 24dp / 行 16dp;按钮、胶囊全圆
 *   text-base / sm / xs   16 / 14 / 12sp
 */
internal object Vx {
    /** 当前主题配色的深色强调色(网页算好发来,见 [ThemeColors];默认经典蓝 #429AFE) */
    val Accent: Color get() = ThemeColors.accent
    val Fg = Color(0xFFFAFAFA)
    val Muted = Color(0xFF96969C)
    /** 媒体上方(渐变遮罩上)的次要文字:比 Muted 亮一点,压在画面上也看得清 */
    val OnMediaMuted = Color(0xCCFFFFFF)
    /** 菜单浮层:比黑色画面亮,轨道 / 选中块再依次亮一档(层级越高越亮,和网页深色主题一致) */
    val Overlay = Color(0xF72A2A2E)
    val Surface2 = Color(0xFF38383D)
    val Segment = Color(0xFF56565C)
    val Separator = Color(0xFF3A3A3E)
    val Success = Color(0xFF17C964)
    val Warning = Color(0xFFF7B750)
    val Danger = Color(0xFFFF383C)
    /** 媒体上的半透明胶囊(网页缩略图上的时长、GIF 标记:bg-black/55) */
    val Glass = Color(0x8C000000)

    val CardShape = RoundedCornerShape(24.dp)
    val RowShape = RoundedCornerShape(16.dp)

    val Title = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp)
    val Body = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
    val BodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
    val Small = TextStyle(fontSize = 12.sp, lineHeight = 16.sp)
    /** 时间、计数:等宽数字(网页的 tabular-nums),数字变化时不左右抖 */
    val Num = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
}

/** 顶栏 / 控制栏上的图标按钮(网页 Button isIconOnly variant="ghost"):圆形,按下有浅色底,图标 22dp。 */
@Composable
internal fun VxIconButton(icon: ImageVector, desc: String, enabled: Boolean = true, tint: Color = Color.White, size: Dp = 44.dp, onClick: () -> Unit) {
    val hap = LocalHaptics.current
    val src = remember { MutableInteractionSource() }
    Box(
        Modifier.size(size).pressScale(src, 0.12f).clip(CircleShape)
            .clickable(interactionSource = src, indication = androidx.compose.foundation.LocalIndication.current, enabled = enabled) { hap.perform(Hap.Click); onClick() },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = if (enabled) tint else Color(0x55FFFFFF), modifier = Modifier.size(size * 0.5f)) }
}

/** 浮在画面中央的大按钮(播放 / 重播 / 解锁):半透明黑底的圆(网页时间线视频上的播放标记同款)。 */
@Composable
internal fun VxGlassButton(icon: ImageVector, desc: String, size: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(
        modifier.size(size).pressScale(src, 0.1f).clip(CircleShape).background(Color(0x66000000)).hapticClickable(src, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = Color.White, modifier = Modifier.size(size * 0.42f)) }
}

/** 文字按钮(网页 Button):primary = 强调色实底,否则 = 次级灰底。都是全圆胶囊、14sp 中粗。 */
@Composable
internal fun VxButton(text: String, modifier: Modifier = Modifier, primary: Boolean = false, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(
        modifier.heightIn(min = 40.dp).pressScale(src, 0.06f).clip(CircleShape)
            .background(if (primary) Vx.Accent else Vx.Surface2).hapticClickable(src, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Color.White, style = Vx.BodyMedium, maxLines = 1) }
}

/** 媒体上的小胶囊(页码、倒计时等):半透明黑底、全圆、12sp 中粗等宽数字。 */
@Composable
internal fun VxGlassPill(text: String, modifier: Modifier = Modifier) {
    Text(
        text, color = Color.White, style = Vx.Small.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"), maxLines = 1,
        modifier = modifier.clip(CircleShape).background(Vx.Glass).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** 滑块(网页 Slider):填充强调色、白色圆滑块、深灰轨道。 */
@Composable
internal fun vxSliderColors(): SliderColors = SliderDefaults.colors(
    thumbColor = Color.White, activeTrackColor = Vx.Accent, inactiveTrackColor = Vx.Segment,
    activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent,
)

/**
 * 查看器顶栏 / 底栏的出现和隐藏(Material 3 的 emphasized 曲线,数值取自 material3 1.4.0 的 MotionTokens):
 * 出现 = 淡入 200ms + 滑入 240ms,emphasized-decelerate(0.05, 0.7, 0.1, 1)—— 一开始就快、后面柔和地落定;
 * 隐藏 = 淡出 + 滑出 150ms,emphasized-accelerate(0.3, 0, 0.8, 0.15)—— 离开比出现快,不拖泥带水。
 * top = 顶栏(从上面进出),否则底栏。
 */
internal object VxMotion {
    val Decelerate = androidx.compose.animation.core.CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val Accelerate = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    fun barEnter(top: Boolean) =
        androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200, easing = Decelerate)) +
            androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(240, easing = Decelerate)) { if (top) -it / 2 else it / 2 }
    fun barExit(top: Boolean) =
        androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150, easing = Accelerate)) +
            androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(150, easing = Accelerate)) { if (top) -it / 3 else it / 3 }
}
