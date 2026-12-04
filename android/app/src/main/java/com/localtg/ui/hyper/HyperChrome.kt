package com.localtg.ui.hyper

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur as backdropBlur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.localtg.ui.glass.DampedDragAnimation
import com.localtg.ui.glass.InteractiveHighlight
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.TopAppBarDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop as MiuixLayerBackdrop
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.layerBackdrop as miuixLayerBackdrop
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop as rememberMiuixLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassFloatingActionButtonDefaults
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs

val LocalToolbarBackdrop = compositionLocalOf<LayerBackdrop?> { null }
val LocalDialogBackdrop = compositionLocalOf<LayerBackdrop?> { null }
private val LocalToolbarCollapsed = compositionLocalOf { 1f }
val LocalBottomNavPadding = compositionLocalOf { 0.dp }

private const val PROGRESSIVE_TOP_BAR_BLUR_RADIUS = 3.6f
private const val PROGRESSIVE_TOP_BAR_BLUR_FADE_START = 0.60f
private const val PROGRESSIVE_TOP_BAR_OVERLAY_ALPHA = 0.94f
private const val PROGRESSIVE_TOP_BAR_OVERLAY_END = 0.80f
private const val PROGRESSIVE_TOP_BAR_MINIMUM_CONTENT_HEIGHT = 56f
private const val PROGRESSIVE_TOP_BAR_HEIGHT_FACTOR = 1.22f
private const val TOOLBAR_GLASS_SURFACE_ALPHA = .80f
private val TOOLBAR_GLASS_BLUR_RADIUS = 2.dp
private val TOOLBAR_GLASS_LENS_HEIGHT = 16.dp
private val TOOLBAR_GLASS_LENS_AMOUNT = 32.dp

/**
 * 严格对齐 HyperChanger AppPage:
 *  - MIUIX TopAppBar(largeTitle) / SmallTopAppBar + 折叠后居中标题;
 *  - ProgressiveTopBarMaterial: progressiveTextureBlur + 0.94 -> 0 渐变遮罩;
 *  - 内容层仅作为被采样源 (layerBackdrop + miuixLayerBackdrop),顶栏/浮层为兄弟节点,绝不形成 RenderNode 环;
 *  - 玻璃返回钮与玻璃操作钮(DampedDragAnimation + InteractiveHighlight)。
 */
@Composable
fun HyperPage(
    title: String,
    onBack: (() -> Unit)? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    compactTopBar: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    showLargeTitle: Boolean = true,
    onLargeTitleClick: (() -> Unit)? = null,
    pageBackground: (@Composable BoxScope.() -> Unit)? = null,
    header: @Composable () -> Unit = {},
    overlay: @Composable BoxScope.() -> Unit = {},
    coveredBlur: Dp = 0.dp,
    content: @Composable (PaddingValues, ScrollBehavior) -> Unit,
) {
    val scroll = MiuixScrollBehavior()
    val backdrop = rememberLayerBackdrop()
    val surface = MiuixTheme.colorScheme.surface
    val progressiveBackdrop = rememberMiuixLayerBackdrop {
        drawRect(surface)
        drawContent()
    }
    val collapsedFraction = scroll.state.collapsedFraction.coerceIn(0f, 1f)
    val topBarMaterialProgress by animateFloatAsState(
        targetValue = collapsedFraction,
        animationSpec = tween(280, easing = FastOutSlowInEasing),
        label = "topBarMaterialProgress",
    )
    CompositionLocalProvider(
        LocalToolbarBackdrop provides backdrop,
        LocalToolbarCollapsed provides collapsedFraction,
        LocalDialogBackdrop provides backdrop,
        LocalHyperMiuixBackdrop provides progressiveBackdrop,
    ) {
        Box(Modifier.fillMaxSize().background(surface)) {
            pageBackground?.let {
                Box(Modifier.fillMaxSize().layerBackdrop(backdrop).miuixLayerBackdrop(progressiveBackdrop)) { it() }
            }
            Scaffold(
                modifier = if (coveredBlur > 0.dp) Modifier.blur(coveredBlur) else Modifier,
                containerColor = Color.Transparent,
                topBar = {
                    ProgressiveTopBarMaterial(
                        backdrop = progressiveBackdrop,
                        collapsedFraction = if (compactTopBar) 1f else topBarMaterialProgress,
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            if (compactTopBar) {
                                SmallTopAppBar(
                                    title = title,
                                    color = Color.Transparent,
                                    navigationIcon = {
                                        navigationIcon?.invoke() ?: onBack?.let { GlassBackButton(backdrop, 1f, it) }
                                    },
                                    actions = actions,
                                )
                            } else {
                                Box(Modifier.fillMaxWidth()) {
                                    TopAppBar(
                                        title = "",
                                        largeTitle = if (showLargeTitle) title else "",
                                        color = Color.Transparent,
                                        scrollBehavior = scroll,
                                        navigationIcon = {
                                            navigationIcon?.invoke() ?: onBack?.let { GlassBackButton(backdrop, collapsedFraction, it) }
                                        },
                                        actions = actions,
                                    )
                                    Box(Modifier.matchParentSize()) {
                                        if (showLargeTitle && onLargeTitleClick != null && collapsedFraction < 1f / 3f) {
                                            Box(
                                                Modifier.matchParentSize()
                                                    .windowInsetsPadding(WindowInsets.statusBars)
                                                    .padding(top = TopAppBarDefaults.CollapsedHeight)
                                                    .padding(horizontal = TopAppBarDefaults.TitlePadding)
                                                    .clickable(
                                                        interactionSource = null,
                                                        indication = null,
                                                        onClickLabel = title,
                                                        onClick = onLargeTitleClick,
                                                    ),
                                            )
                                        }
                                        Box(
                                            Modifier.windowInsetsPadding(WindowInsets.statusBars)
                                                .height(52.dp)
                                                .fillMaxWidth()
                                                .graphicsLayer { alpha = collapsedFraction }
                                                .padding(horizontal = 64.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(title, style = MiuixTheme.textStyles.title3, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                            header()
                        }
                    }
                },
            ) { padding ->
                val contentModifier = Modifier.fillMaxSize().layerBackdrop(backdrop)
                Box(
                    if (pageBackground == null) contentModifier.miuixLayerBackdrop(progressiveBackdrop) else contentModifier,
                ) {
                    content(padding, scroll)
                }
            }
            overlay()
        }
    }
}

@Composable
private fun ProgressiveTopBarMaterial(
    backdrop: MiuixLayerBackdrop,
    collapsedFraction: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val surface = MiuixTheme.colorScheme.surface
    val minHeightPx = with(density) { PROGRESSIVE_TOP_BAR_MINIMUM_CONTENT_HEIGHT.dp.toPx() }
    val progress = collapsedFraction.coerceIn(0f, 1f)
    Layout(
        modifier = modifier,
        content = {
            if (progress > 0f) {
                Box(Modifier.graphicsLayer { alpha = progress }) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Box(
                            Modifier.matchParentSize().progressiveTextureBlur(
                                backdrop = backdrop,
                                shape = RectangleShape,
                                blurRadius = PROGRESSIVE_TOP_BAR_BLUR_RADIUS,
                                gradient = ProgressiveBlur.Top.copy(startFraction = PROGRESSIVE_TOP_BAR_BLUR_FADE_START),
                            ),
                        )
                    }
                    Box(
                        Modifier.matchParentSize().background(
                            Brush.verticalGradient(
                                0f to surface.copy(alpha = PROGRESSIVE_TOP_BAR_OVERLAY_ALPHA),
                                PROGRESSIVE_TOP_BAR_OVERLAY_END to Color.Transparent,
                                1f to Color.Transparent,
                            ),
                        ),
                    )
                }
            } else {
                Spacer(Modifier)
            }
            content()
        },
    ) { measurables, constraints ->
        val bg = measurables[0]
        val fg = measurables.drop(1).map { it.measure(constraints) }
        val fgW = fg.maxOfOrNull { it.width } ?: constraints.minWidth
        val fgH = fg.maxOfOrNull { it.height } ?: constraints.minHeight
        val matH = (maxOf(fgH.toFloat(), minHeightPx) * PROGRESSIVE_TOP_BAR_HEIGHT_FACTOR).toInt()
        val bgPlace = bg.measure(constraints.copy(minWidth = fgW, maxWidth = fgW, minHeight = matH, maxHeight = matH))
        layout(fgW, fgH) {
            bgPlace.placeRelative(0, 0)
            fg.forEach { it.placeRelative(0, 0) }
        }
    }
}

fun BackdropEffectScope.toolbarGlassLens(progress: Float = 0f) {
    val clamped = progress.coerceIn(0f, 1f)
    lens(
        (TOOLBAR_GLASS_LENS_HEIGHT + 4.dp * clamped).toPx(),
        (TOOLBAR_GLASS_LENS_AMOUNT + 8.dp * clamped).toPx(),
        depthEffect = true,
        chromaticAberration = true,
    )
}

fun toolbarGlassHighlight(progress: Float = 0f): Highlight = Highlight.Default.copy(
    width = .75.dp,
    blurRadius = .4.dp,
    alpha = .76f + progress.coerceIn(0f, 1f) * .24f,
)

@Composable
fun GlassBackButton(backdrop: LayerBackdrop? = LocalToolbarBackdrop.current, collapsedFraction: Float = LocalToolbarCollapsed.current, onClick: () -> Unit) {
    GlassToolbarIconButton(
        icon = MiuixIcons.Symbol.ChevronBackward,
        description = "返回",
        backdrop = backdrop,
        collapsedFraction = collapsedFraction,
        containerPadding = PaddingValues(start = 8.dp),
        iconTranslationX = (-1.15).dp,
        onClick = onClick,
    )
}

@Composable
fun GlassToolbarIconButton(
    icon: VariableSymbol,
    description: String,
    backdrop: LayerBackdrop? = LocalToolbarBackdrop.current,
    collapsedFraction: Float = LocalToolbarCollapsed.current,
    containerPadding: PaddingValues = PaddingValues(horizontal = 2.dp),
    iconTranslationX: Dp = 0.dp,
    onClick: () -> Unit,
) {
    val painter = rememberSymbolPainter(icon)
    GlassToolbarIconButtonImpl(painter, description, backdrop, collapsedFraction, containerPadding, iconTranslationX, onClick)
}

@Composable
fun GlassToolbarIconButton(
    icon: ImageVector,
    description: String,
    backdrop: LayerBackdrop? = LocalToolbarBackdrop.current,
    collapsedFraction: Float = LocalToolbarCollapsed.current,
    containerPadding: PaddingValues = PaddingValues(horizontal = 2.dp),
    iconTranslationX: Dp = 0.dp,
    onClick: () -> Unit,
) {
    val painter = rememberVectorPainter(icon)
    GlassToolbarIconButtonImpl(painter, description, backdrop, collapsedFraction, containerPadding, iconTranslationX, onClick)
}

@Composable
private fun GlassToolbarIconButtonImpl(
    painter: androidx.compose.ui.graphics.painter.Painter,
    description: String,
    backdrop: LayerBackdrop?,
    collapsedFraction: Float,
    containerPadding: PaddingValues,
    iconTranslationX: Dp,
    onClick: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val drag = remember(scope) {
        DampedDragAnimation(
            animationScope = scope,
            initialValue = 0f,
            valueRange = -1f..1f,
            visibilityThreshold = .001f,
            initialScale = 1f,
            pressedScale = 1.08f,
            onDragStarted = {},
            onDragStopped = { animateToValue(0f) },
            onDrag = { size, amount -> updateValue((targetValue + amount.x / size.width.coerceAtLeast(1)).coerceIn(-1f, 1f)) },
        )
    }
    val highlight = remember(scope) {
        InteractiveHighlight(scope) { size, offset ->
            Offset(offset.x.coerceIn(0f, size.width), offset.y.coerceIn(0f, size.height))
        }
    }
    val glassTint = MiuixTheme.colorScheme.surface.copy(alpha = TOOLBAR_GLASS_SURFACE_ALPHA)
    val iconColor = MiuixTheme.colorScheme.onSurface
    val glassAlpha by animateFloatAsState(collapsedFraction, tween(180), label = "toolbarButtonGlassAlpha")
    val hyperOsGlass = isHyperOsGlassEnabled()

    Box(
        Modifier.padding(containerPadding)
            .size(46.dp)
            .then(highlight.gestureModifier)
            .then(drag.modifier)
            .clickable(interactionSource = null, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val circleGlass = if (hyperOsGlass) {
            val circleShape = remember { GlassShape(CornerSize(50), CornerSize(50), CornerSize(50), CornerSize(50)) }
            val fallbackFill = GlassTopAppBarDefaults.buttonFill()
            Modifier
                .graphicsLayer {
                    alpha = glassAlpha
                    scaleX = drag.scaleX
                    scaleY = drag.scaleY
                    val v = abs(drag.velocity.coerceIn(-1f, 1f))
                    scaleX *= 1f + v * .12f
                    scaleY /= 1f + v * .08f
                    translationX = drag.value * 5.dp.toPx()
                }
                .glassPanel(
                    backdrop = LocalHyperMiuixBackdrop.current,
                    shape = circleShape,
                    material = GlassTopAppBarDefaults.buttonMaterial().translucentHyperGlass(),
                    stroke = GlassTopAppBarDefaults.buttonStroke(),
                    shadow = GlassShadows.Float,
                    shading = false,
                    fallback = Modifier.clip(circleShape).background(fallbackFill, circleShape),
                )
        } else {
            Modifier
                .graphicsLayer { alpha = glassAlpha }
                .then(
                    if (backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Modifier.drawBackdrop(
                            backdrop = backdrop,
                            shape = { CircleShape },
                            effects = {
                                vibrancy()
                                backdropBlur(TOOLBAR_GLASS_BLUR_RADIUS.toPx())
                                toolbarGlassLens(drag.pressProgress)
                            },
                            highlight = { toolbarGlassHighlight(drag.pressProgress) },
                            shadow = { Shadow.Default.copy(radius = 5.dp, color = Color.Black, alpha = .24f) },
                            innerShadow = null,
                            layerBlock = {
                                scaleX = drag.scaleX
                                scaleY = drag.scaleY
                                val v = abs(drag.velocity.coerceIn(-1f, 1f))
                                scaleX *= 1f + v * .12f
                                scaleY /= 1f + v * .08f
                                translationX = drag.value * 5.dp.toPx()
                            },
                            onDrawSurface = { drawCircle(glassTint) },
                        )
                    } else Modifier.clip(CircleShape).background(glassTint, CircleShape),
                )
        }
        Box(Modifier.matchParentSize().then(circleGlass).then(highlight.modifier))
        Image(
            painter = painter,
            contentDescription = description,
            modifier = Modifier.size(22.dp).graphicsLayer { translationX = iconTranslationX.toPx() },
            colorFilter = ColorFilter.tint(iconColor),
        )
    }
}

@Composable
fun GlassActionButton(
    enabled: Boolean = true,
    onClick: () -> Unit,
    size: Dp = 46.dp,
    surfaceColor: Color? = null,
    icon: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val drag = remember(scope) {
        DampedDragAnimation(
            animationScope = scope,
            initialValue = 0f,
            valueRange = -1f..1f,
            visibilityThreshold = .001f,
            initialScale = 1f,
            pressedScale = 1.08f,
            onDragStarted = {},
            onDragStopped = { animateToValue(0f) },
            onDrag = { s, amount -> updateValue((targetValue + amount.x / s.width.coerceAtLeast(1)).coerceIn(-1f, 1f)) },
        )
    }
    val highlight = remember(scope) {
        InteractiveHighlight(scope) { s, offset ->
            Offset(offset.x.coerceIn(0f, s.width), offset.y.coerceIn(0f, s.height))
        }
    }
    val tint = (surfaceColor ?: MiuixTheme.colorScheme.surface).copy(alpha = TOOLBAR_GLASS_SURFACE_ALPHA)
    val backdrop = LocalToolbarBackdrop.current
    val circleGlass = if (isHyperOsGlassEnabled()) {
        val shape = remember { GlassShape(CornerSize(50), CornerSize(50), CornerSize(50), CornerSize(50)) }
        Modifier.glassPanel(
            backdrop = LocalHyperMiuixBackdrop.current,
            shape = shape,
            material = (if (surfaceColor != null) GlassFloatingActionButtonDefaults.material() else GlassTopAppBarDefaults.buttonMaterial()).translucentHyperGlass(),
            stroke = GlassFloatingActionButtonDefaults.stroke(),
            shadow = GlassShadows.Float,
            shading = false,
            fallback = Modifier.clip(shape).background(tint, shape),
        )
    } else if (backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { CircleShape },
            effects = {
                vibrancy()
                backdropBlur(TOOLBAR_GLASS_BLUR_RADIUS.toPx())
                toolbarGlassLens(drag.pressProgress)
            },
            highlight = { toolbarGlassHighlight(drag.pressProgress) },
            shadow = { Shadow.Default.copy(radius = 5.dp, color = Color.Black, alpha = .24f) },
            innerShadow = null,
            onDrawSurface = { drawCircle(tint) },
        )
    } else Modifier.clip(CircleShape).background(tint, CircleShape)

    Box(
        Modifier.padding(end = 4.dp)
            .size(size)
            .then(if (enabled) highlight.gestureModifier else Modifier)
            .then(if (enabled) drag.modifier else Modifier)
            .clip(CircleShape)
            .then(circleGlass)
            .then(highlight.modifier)
            .clickable(enabled = enabled, interactionSource = null, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { icon() }
}

/** 通用滚动列表容器(自动适配顶栏 padding + 底部导航留白 + 嵌套滚动)。 */
@Composable
fun HyperList(
    padding: PaddingValues,
    scroll: ScrollBehavior,
    bottomPadding: Dp = LocalBottomNavPadding.current,
    state: LazyListState = rememberLazyListState(),
    verticalGap: Dp = 12.dp,
    content: LazyListScope.() -> Unit,
) {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val effectiveBottom = maxOf(padding.calculateBottomPadding(), bottomPadding, navBottom) + 16.dp
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection),
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = effectiveBottom,
        ),
        verticalArrangement = Arrangement.spacedBy(verticalGap),
        content = content,
    )
}

@Composable
fun HyperGroup(
    title: String? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        if (!title.isNullOrEmpty()) {
            SmallTitle(title, insideMargin = PaddingValues(start = 12.dp, top = 4.dp, end = 12.dp, bottom = 6.dp))
        }
        SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp), content = content)
        if (!footer.isNullOrEmpty()) {
            Text(
                footer,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp),
            )
        }
    }
}

private class ColorDividerPosition { var coordinates: LayoutCoordinates? = null }

@Composable
fun HyperDivider() {
    if (LocalHyperStyle.current != HyperInterfaceStyle.COLOR) return
    val card = LocalSeamlessCard.current
    val pos = remember { ColorDividerPosition() }
    HorizontalDivider(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .onGloballyPositioned { pos.coordinates = it }
            .drawWithContent {
                val cardBottom = card?.bounds()?.bottom?.minus(card.bottomPaddingPx)
                val divBottom = pos.coordinates?.takeIf { it.isAttached }?.boundsInWindow()?.bottom
                if (cardBottom == null || divBottom == null || divBottom < cardBottom - 1f) drawContent()
            },
        color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.6f),
    )
}

@Composable
fun HyperArrowRow(
    title: String,
    summary: String? = null,
    enabled: Boolean = true,
    startAction: (@Composable () -> Unit)? = null,
    endText: String? = null,
    seamless: Boolean = true,
    onClick: () -> Unit,
) {
    SeamlessOrigin(enabled = seamless && enabled, onClick = onClick) { trigger ->
        if (LocalHyperStyle.current == HyperInterfaceStyle.HYPER && endText == null) {
            ArrowPreference(
                title = title,
                summary = summary,
                enabled = enabled,
                startAction = startAction,
                onClick = trigger,
            )
        } else {
            val colors = MiuixTheme.colorScheme
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(enabled = enabled, role = Role.Button, onClick = trigger)
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    startAction?.invoke()
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            title,
                            style = MiuixTheme.textStyles.headline1,
                            color = colors.onSurface.copy(alpha = if (enabled) 1f else .38f),
                        )
                        if (!summary.isNullOrEmpty()) {
                            Text(
                                summary,
                                style = MiuixTheme.textStyles.body2,
                                color = colors.onSurfaceVariantSummary.copy(alpha = if (enabled) 1f else .38f),
                            )
                        }
                    }
                    if (!endText.isNullOrEmpty()) {
                        Text(
                            endText,
                            style = MiuixTheme.textStyles.body2,
                            color = colors.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Image(
                        rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        colorFilter = ColorFilter.tint(colors.onSurfaceVariantSummary.copy(alpha = if (enabled) 1f else .38f)),
                    )
                }
                HyperDivider()
            }
        }
    }
}

@Composable
fun HyperSwitchRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    title: String,
    summary: String? = null,
    enabled: Boolean = true,
) {
    val hap = LocalHapticFeedback.current
    val onToggle: (Boolean) -> Unit = { v ->
        hap.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onCheckedChange(v)
    }
    if (LocalHyperStyle.current == HyperInterfaceStyle.HYPER) {
        SwitchPreference(
            title = title,
            summary = summary,
            checked = checked,
            enabled = enabled,
            onCheckedChange = onToggle,
        )
    } else {
        val colors = MiuixTheme.colorScheme
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onToggle)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = MiuixTheme.textStyles.headline1, color = colors.onSurface.copy(alpha = if (enabled) 1f else .38f))
                    if (!summary.isNullOrEmpty()) {
                        Text(summary, style = MiuixTheme.textStyles.body2, color = colors.onSurfaceVariantSummary.copy(alpha = if (enabled) 1f else .38f))
                    }
                }
                Switch(checked = checked, onCheckedChange = null, enabled = enabled)
            }
            HyperDivider()
        }
    }
}

@Composable
fun HyperSliderRow(
    value: Float,
    onValueChange: (Float) -> Unit,
    title: String,
    valueText: String,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val colors = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MiuixTheme.textStyles.headline1, color = colors.onSurface, modifier = Modifier.weight(1f))
                Text(valueText, style = MiuixTheme.textStyles.body2, color = colors.primary, fontWeight = FontWeight.Medium)
            }
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                steps = steps,
                enabled = enabled,
                onValueChangeFinished = onValueChangeFinished,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
        HyperDivider()
    }
}

/** 样式一致的选择行:点击弹出 HyperGlassBottomSheet 单选列表,支持玻璃效果与即时反馈。 */
@Composable
fun HyperDropdownRow(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    summary: String? = null,
    enabled: Boolean = true,
    onSelectedIndexChange: (Int) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val colors = MiuixTheme.colorScheme
    val hap = LocalHapticFeedback.current
    val safeIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val currentLabel = items.getOrNull(safeIndex).orEmpty()

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(enabled = enabled && items.isNotEmpty(), role = Role.Button) { open = true }
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MiuixTheme.textStyles.headline1, color = colors.onSurface.copy(alpha = if (enabled) 1f else .38f))
                if (!summary.isNullOrEmpty()) {
                    Text(summary, style = MiuixTheme.textStyles.body2, color = colors.onSurfaceVariantSummary.copy(alpha = if (enabled) 1f else .38f))
                }
            }
            Text(
                currentLabel,
                style = MiuixTheme.textStyles.body2,
                color = colors.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Image(
                rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                colorFilter = ColorFilter.tint(colors.onSurfaceVariantSummary.copy(alpha = if (enabled) 1f else .38f)),
            )
        }
        HyperDivider()
    }

    HyperGlassBottomSheet(
        show = open,
        title = title,
        subtitle = summary,
        onDismissRequest = { open = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items.forEachIndexed { idx, label ->
                val selected = idx == safeIndex
                Row(
                    Modifier.fillMaxWidth()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                        .background(if (selected) colors.primary.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable {
                            hap.performHapticFeedback(HapticFeedbackType.Confirm)
                            onSelectedIndexChange(idx)
                            open = false
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        label,
                        style = MiuixTheme.textStyles.body1,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) colors.primary else colors.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (selected) {
                        Image(
                            rememberSymbolPainter(MiuixIcons.Symbol.Ok),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            colorFilter = ColorFilter.tint(colors.primary),
                        )
                    }
                }
            }
        }
    }
}
