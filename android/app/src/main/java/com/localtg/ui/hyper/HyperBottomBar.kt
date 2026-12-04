package com.localtg.ui.hyper

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur as backdropBlur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.localtg.ui.glass.DampedDragAnimation
import com.localtg.ui.glass.InteractiveHighlight
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassFloatingActionButtonDefaults
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.sign

data class HyperTabSpec(
    val id: String,
    val label: String,
    val icon: ImageVector,
)

/**
 * 严格参照 HyperChanger MainActivity.BottomBar + GlassNavigation.kt:
 *  - 5 套底部导航栏风格:HyperOS 悬浮 / HyperOS 贴底 / Harmony 悬浮 / ColorOS 贴底 / 液态玻璃;
 *  - 3 种标签模式:图标和文本 / 仅图标 / 仅文本;
 *  - 首页「文件夹」标签下底栏平滑左移让位,右侧滑出独立圆形玻璃搜索钮;
 *  - 触发搜索展开时底栏跟随下沉、淡出并模糊 10dp。
 */
@Composable
fun HyperBottomBar(
    tabs: List<HyperTabSpec>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    navStyle: HyperNavStyle,
    labelMode: HyperNavLabelMode,
    backdrop: LayerBackdrop,
    showSearchButton: Boolean,
    onSearch: () -> Unit,
    onSearchPositioned: (Rect) -> Unit,
    searchMounted: Boolean,
    searchProgress: Float,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val scheme = MiuixTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.5f
    val monetAccent by animateColorAsState(scheme.primary, tween(420, easing = FastOutSlowInEasing), label = "navMonetAccent")
    val reveal by animateFloatAsState(if (showSearchButton) 1f else 0f, tween(480, easing = FastOutSlowInEasing), label = "navSearchReveal")
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val docked = navStyle == HyperNavStyle.HYPER_OS || navStyle == HyperNavStyle.COLOR_OS
    val liquid = navStyle == HyperNavStyle.LIQUID_GLASS
    val barHeight = (72f * .82f * .95f).dp
    val navExit = searchPhase(searchProgress, 0f, .65f)

    BoxWithConstraints(
        modifier.fillMaxWidth().height(if (docked) 132.dp + navInset else 100.dp + navInset),
    ) {
        val barWidth = if (docked) maxWidth else maxOf(220.dp, maxWidth * 0.62f)
        val gap = 10.dp
        val buttonSize = if (docked) 56.dp else barHeight
        val shift = if (docked) 0.dp else -(buttonSize + gap) / 2 * reveal
        val right = maxWidth / 2 + barWidth / 2 + shift
        val centerY = maxHeight - navInset - 8.dp - barHeight / 2
        val buttonLeft = if (docked) maxWidth - 20.dp - buttonSize else right + gap + 24.dp * (1f - reveal)
        val buttonTop = if (docked) maxHeight - navInset - 72.dp - buttonSize else centerY - buttonSize / 2

        // 底部导航本体
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                translationX = shift.toPx()
                translationY = navExit * (barHeight + navInset + 24.dp).toPx()
                alpha = 1f - navExit
            }.then(if (navExit > 0.01f) Modifier.blur((navExit * 10f).dp) else Modifier),
            contentAlignment = Alignment.BottomCenter,
        ) {
            when (navStyle) {
                HyperNavStyle.HYPER_OS_FLOATING,
                HyperNavStyle.HARMONY_OS_FLOATING -> FloatingHyperNavBar(
                    tabs = tabs,
                    selectedIndex = selectedIndex,
                    onSelect = { i -> if (!searchMounted) { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); onSelect(i) } },
                    barWidth = barWidth,
                    barHeight = barHeight,
                    navInset = navInset,
                    harmony = navStyle == HyperNavStyle.HARMONY_OS_FLOATING,
                    labelMode = labelMode,
                    accent = monetAccent,
                    isDark = isDark,
                    backdrop = backdrop,
                )

                HyperNavStyle.LIQUID_GLASS -> LiquidGlassNavBar(
                    tabs = tabs,
                    selectedIndex = selectedIndex,
                    onSelect = { i -> if (!searchMounted) { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); onSelect(i) } },
                    barWidth = barWidth,
                    barHeight = barHeight,
                    navInset = navInset,
                    labelMode = labelMode,
                    accent = monetAccent,
                    isDark = isDark,
                    backdrop = backdrop,
                )

                HyperNavStyle.HYPER_OS,
                HyperNavStyle.COLOR_OS -> DockedNavBar(
                    tabs = tabs,
                    selectedIndex = selectedIndex,
                    onSelect = { i -> if (!searchMounted) { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); onSelect(i) } },
                    navInset = navInset,
                    colorOs = navStyle == HyperNavStyle.COLOR_OS,
                    labelMode = labelMode,
                    accent = monetAccent,
                    isDark = isDark,
                    backdrop = backdrop,
                )
            }
        }

        // 右侧独立圆形玻璃搜索钮(仅文件夹标签页滑入显现)
        val searchBtnAlpha = reveal * (1f - searchPhase(searchProgress, 0f, .25f))
        if (reveal > 0.01f && !searchMounted) {
            DetachedSearchCircle(
                size = buttonSize,
                isDark = isDark,
                liquid = liquid,
                backdrop = backdrop,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    onSearch()
                },
                modifier = Modifier
                    .offset(x = buttonLeft, y = buttonTop)
                    .graphicsLayer {
                        alpha = searchBtnAlpha
                        val s = 0.72f + 0.28f * reveal
                        scaleX = s; scaleY = s
                    }
                    .onGloballyPositioned { coords ->
                        if (!searchMounted && reveal > 0.85f) {
                            onSearchPositioned(coords.boundsInWindow())
                        }
                    },
            )
        }
    }
}

@Composable
private fun FloatingHyperNavBar(
    tabs: List<HyperTabSpec>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    barWidth: Dp,
    barHeight: Dp,
    navInset: Dp,
    harmony: Boolean,
    labelMode: HyperNavLabelMode,
    accent: Color,
    isDark: Boolean,
    backdrop: LayerBackdrop,
) {
    val capsule = RoundedCornerShape(50)
    val scheme = MiuixTheme.colorScheme
    val surfaceColor = when {
        harmony && isDark -> Color.Black.copy(alpha = 0.38f)
        harmony -> Color(0xFFF5F5F5).copy(alpha = 0.56f)
        isDark -> Color.Black.copy(alpha = 0.34f)
        else -> Color(0xFFF5F5F5).copy(alpha = 0.50f)
    }
    val miuixBackdrop = LocalHyperMiuixBackdrop.current
    val hyperOsGlass = isHyperOsGlassEnabled()

    Box(
        Modifier
            .padding(bottom = navInset + 8.dp)
            .width(barWidth)
            .height(barHeight),
    ) {
        if (hyperOsGlass && miuixBackdrop != null) {
            val shape = remember { GlassShape(CornerSize(50), CornerSize(50), CornerSize(50), CornerSize(50)) }
            Box(
                Modifier.fillMaxSize().glassPanel(
                    backdrop = miuixBackdrop,
                    shape = shape,
                    material = GlassNavigationBarDefaults.material().translucentHyperGlass(),
                    stroke = GlassNavigationBarDefaults.stroke(),
                    shadow = GlassShadows.Float,
                    shading = false,
                    fallback = Modifier.clip(capsule).background(scheme.surfaceContainer.copy(alpha = 0.92f), capsule),
                ),
            ) {
                NavTabRow(tabs, selectedIndex, onSelect, labelMode, accent, scheme.onSurface, harmony = harmony)
            }
        } else {
            val glassMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Modifier.drawBackdrop(
                    backdrop = backdrop,
                    shape = { capsule },
                    effects = {
                        vibrancy()
                        backdropBlur((if (harmony) 8.dp else 6.dp).toPx())
                        lens(16.dp.toPx(), 26.dp.toPx(), depthEffect = true, chromaticAberration = false)
                    },
                    highlight = { Highlight.Default.copy(alpha = if (isDark) 0.72f else 0.92f) },
                    shadow = { Shadow(radius = 18.dp, color = Color.Black.copy(alpha = if (isDark) 0.34f else 0.14f)) },
                    onDrawSurface = { drawRect(surfaceColor) },
                )
            } else {
                Modifier.shadow(10.dp, capsule).clip(capsule).background(scheme.surfaceContainer.copy(alpha = 0.94f), capsule)
            }
            Box(Modifier.fillMaxSize().then(glassMod)) {
                NavTabRow(tabs, selectedIndex, onSelect, labelMode, accent, scheme.onSurface, harmony = harmony)
            }
        }
    }
}

@Composable
private fun LiquidGlassNavBar(
    tabs: List<HyperTabSpec>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    barWidth: Dp,
    barHeight: Dp,
    navInset: Dp,
    labelMode: HyperNavLabelMode,
    accent: Color,
    isDark: Boolean,
    backdrop: LayerBackdrop,
) {
    val capsule = RoundedCornerShape(50)
    val count = tabs.size.coerceAtLeast(1)
    val scheme = MiuixTheme.colorScheme
    val container = if (isDark) Color(0xFF141418).copy(alpha = 0.46f) else Color(0xFFFAFAFC).copy(alpha = 0.56f)
    val onSelectNow by rememberUpdatedState(onSelect)
    val scope = rememberCoroutineScope()

    BoxWithConstraints(
        Modifier
            .padding(bottom = navInset + 8.dp)
            .width(barWidth)
            .height(barHeight),
        contentAlignment = Alignment.CenterStart,
    ) {
        val density = LocalDensity.current
        val padH = 6.dp
        val tabW = with(density) { (maxWidth.toPx() - padH.toPx() * 2) / count }
        var current by remember { mutableIntStateOf(selectedIndex) }
        val offsetAnim = remember { Animatable(0f) }
        val panelShift by remember(density) {
            derivedStateOf {
                val frac = (offsetAnim.value / with(density) { maxWidth.toPx() }).fastCoerceIn(-1f, 1f)
                with(density) { 4.dp.toPx() * frac.sign * EaseOut.transform(abs(frac)) }
            }
        }
        val damped = remember(scope) {
            DampedDragAnimation(
                animationScope = scope,
                initialValue = selectedIndex.toFloat(),
                valueRange = 0f..(count - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 1.12f,
                onDragStarted = {},
                onDragStopped = {
                    val t = targetValue.fastRoundToInt().fastCoerceIn(0, count - 1)
                    current = t
                    animateToValue(t.toFloat())
                    onSelectNow(t)
                    scope.launch { offsetAnim.animateTo(0f, spring(1f, 300f, 0.5f)) }
                },
                onDrag = { _, drag ->
                    updateValue((targetValue + drag.x / tabW.coerceAtLeast(1f)).fastCoerceIn(0f, (count - 1).toFloat()))
                    scope.launch { offsetAnim.snapTo(offsetAnim.value + drag.x) }
                },
            )
        }
        LaunchedEffect(selectedIndex) {
            if (current != selectedIndex) {
                current = selectedIndex
                damped.animateToValue(selectedIndex.toFloat())
            }
        }
        val highlight = remember(scope) {
            InteractiveHighlight(scope) { s, _ -> Offset((damped.value + 0.5f) * tabW + panelShift, s.height / 2f) }
        }

        val barSurface = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { capsule },
                effects = {
                    vibrancy()
                    backdropBlur(6.dp.toPx())
                    lens(14.dp.toPx(), 18.dp.toPx(), chromaticAberration = true)
                },
                highlight = { Highlight.Default.copy(alpha = if (isDark) 0.7f else 0.92f) },
                shadow = { Shadow(radius = 20.dp, color = Color.Black.copy(alpha = if (isDark) 0.34f else 0.16f)) },
                layerBlock = {
                    val s = lerp(1f, 1.035f, damped.pressProgress)
                    scaleX = s; scaleY = s
                },
                onDrawSurface = { drawRect(container) },
            )
        } else {
            Modifier.shadow(12.dp, capsule).clip(capsule).background(scheme.surfaceContainer.copy(alpha = 0.92f), capsule)
        }

        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { translationX = panelShift }
                .then(barSurface)
                .then(highlight.modifier),
        ) {
            // 滑动的液态玻璃透镜选中块
            val puckW = with(density) { tabW.toDp() }
            Box(
                Modifier
                    .padding(horizontal = padH, vertical = 4.dp)
                    .graphicsLayer {
                        translationX = damped.value * tabW
                        scaleX = damped.scaleX
                        scaleY = damped.scaleY
                        val v = damped.velocity / 10f
                        scaleX /= 1f - (v * 0.6f).fastCoerceIn(-0.18f, 0.18f)
                        scaleY *= 1f - (v * 0.22f).fastCoerceIn(-0.18f, 0.18f)
                    }
                    .then(highlight.gestureModifier)
                    .then(damped.modifier)
                    .width(puckW)
                    .fillMaxHeight()
                    .clip(capsule)
                    .background(accent.copy(alpha = (if (isDark) 0.24f else 0.16f) * (1f - damped.pressProgress * 0.4f)), capsule)
                    .border(
                        width = 0.8.dp,
                        color = Color.White.copy(alpha = 0.45f * damped.pressProgress),
                        shape = capsule,
                    ),
            )
            NavTabRow(
                tabs = tabs,
                selectedIndex = selectedIndex,
                onSelect = { i -> current = i; onSelect(i) },
                labelMode = labelMode,
                accent = accent,
                idleColor = scheme.onSurface,
                harmony = true,
                drawPill = false,
            )
        }
    }
}

@Composable
private fun DockedNavBar(
    tabs: List<HyperTabSpec>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    navInset: Dp,
    colorOs: Boolean,
    labelMode: HyperNavLabelMode,
    accent: Color,
    isDark: Boolean,
    backdrop: LayerBackdrop,
) {
    val scheme = MiuixTheme.colorScheme
    val surfaceTint = when {
        colorOs -> scheme.surfaceContainer.copy(alpha = 0.94f)
        isDark -> Color(0xFF1E1E22).copy(alpha = 0.86f)
        else -> Color(0xFFF6F6FA).copy(alpha = 0.86f)
    }
    val mod = if (!colorOs && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { RectangleShape },
            effects = { vibrancy(); backdropBlur(16.dp.toPx()) },
            onDrawSurface = { drawRect(surfaceTint) },
        )
    } else {
        Modifier.background(surfaceTint)
    }

    Column(
        Modifier.fillMaxWidth().then(mod)
            .border(0.5.dp, scheme.dividerLine.copy(alpha = 0.5f), RectangleShape)
            .padding(bottom = navInset),
    ) {
        Box(Modifier.fillMaxWidth().height(58.dp)) {
            NavTabRow(
                tabs = tabs,
                selectedIndex = selectedIndex,
                onSelect = onSelect,
                labelMode = labelMode,
                accent = accent,
                idleColor = scheme.onSurfaceVariantSummary,
                harmony = colorOs,
            )
        }
    }
}

@Composable
private fun NavTabRow(
    tabs: List<HyperTabSpec>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    labelMode: HyperNavLabelMode,
    accent: Color,
    idleColor: Color,
    harmony: Boolean,
    drawPill: Boolean = true,
) {
    val pillColor = accent.copy(alpha = 0.14f)
    Row(
        Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { idx, tab ->
            val selected = idx == selectedIndex
            val color = if (selected) accent else idleColor.copy(alpha = 0.78f)
            val showIcon = labelMode != HyperNavLabelMode.TEXT_ONLY
            val showText = labelMode != HyperNavLabelMode.ICON_ONLY
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .then(if (selected && drawPill && harmony) Modifier.background(pillColor, RoundedCornerShape(50)) else Modifier)
                    .clickable(interactionSource = null, indication = null, role = Role.Tab) { onSelect(idx) },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
                ) {
                    if (showIcon) {
                        Image(
                            painter = rememberVectorPainter(tab.icon),
                            contentDescription = tab.label,
                            modifier = Modifier.size(if (showText) 21.dp else 24.dp),
                            colorFilter = ColorFilter.tint(color),
                        )
                    }
                    if (showText) {
                        Text(
                            text = tab.label,
                            fontSize = if (showIcon) 10.sp else 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = color,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetachedSearchCircle(
    size: Dp,
    isDark: Boolean,
    liquid: Boolean,
    backdrop: LayerBackdrop,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(stiffness = 650f, dampingRatio = 0.78f),
        label = "searchCircleScale",
    )
    val surfaceColor = if (isDark) Color.Black.copy(alpha = 0.36f) else Color(0xFFF5F5F5).copy(alpha = 0.50f)
    val glassMod = if (isHyperOsGlassEnabled() && LocalHyperMiuixBackdrop.current != null) {
        val circleShape = remember { GlassShape(CornerSize(50), CornerSize(50), CornerSize(50), CornerSize(50)) }
        Modifier.glassPanel(
            backdrop = LocalHyperMiuixBackdrop.current,
            shape = circleShape,
            material = GlassFloatingActionButtonDefaults.material().translucentHyperGlass(),
            stroke = GlassFloatingActionButtonDefaults.stroke(),
            shadow = GlassShadows.Float,
            shading = false,
            fallback = Modifier.clip(CircleShape).background(surfaceColor, CircleShape),
        )
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { CircleShape },
            effects = {
                vibrancy()
                backdropBlur((if (liquid) 6.dp else 8.dp).toPx())
                lens(16.dp.toPx(), 28.dp.toPx(), depthEffect = true, chromaticAberration = liquid)
            },
            highlight = { Highlight.Default.copy(alpha = if (isDark) 0.76f else 0.96f) },
            shadow = { Shadow(radius = 16.dp, color = Color.Black.copy(alpha = if (isDark) 0.34f else 0.14f)) },
            onDrawSurface = { drawRect(surfaceColor) },
        )
    } else {
        Modifier.shadow(8.dp, CircleShape).clip(CircleShape).background(MiuixTheme.colorScheme.surfaceContainer, CircleShape)
    }

    Box(
        modifier
            .size(size)
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .then(glassMod)
            .clip(CircleShape)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.Search),
            contentDescription = "搜索",
            modifier = Modifier.size(22.dp),
            colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurface),
        )
    }
}
