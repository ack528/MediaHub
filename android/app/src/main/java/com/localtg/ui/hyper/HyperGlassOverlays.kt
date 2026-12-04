package com.localtg.ui.hyper

import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.captionBarPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.anim.DecelerateEasing
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassBottomSheetDefaults
import top.yukonga.miuix.kmp.glass.GlassDialogDefaults
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.layout.DialogDefaults
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.LocalDismissState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.DialogLayout

@Composable
private fun glassForeground(): Color =
    if (MiuixTheme.colorScheme.surface.luminance() > .5f) Color(0xFF191919) else Color.White

@Composable
private fun Modifier.glassSheetMaterial(backdrop: Backdrop?): Modifier {
    if (isHyperOsGlassEnabled()) {
        val miuixBackdrop = LocalHyperMiuixBackdrop.current
        val glassShape = remember {
            GlassShape(
                topStart = CornerSize(40.dp),
                topEnd = CornerSize(40.dp),
                bottomEnd = CornerSize(0.dp),
                bottomStart = CornerSize(0.dp),
            )
        }
        val fallbackColor = GlassBottomSheetDefaults.containerColor()
        return glassPanel(
            backdrop = miuixBackdrop,
            shape = glassShape,
            material = GlassBottomSheetDefaults.material().translucentHyperGlass(),
            stroke = GlassBottomSheetDefaults.stroke(),
            shadow = null,
            shading = false,
            fallback = Modifier.clip(glassShape).background(fallbackColor, glassShape),
        )
    }
    val light = MiuixTheme.colorScheme.surface.luminance() > .5f
    val solidSurface = if (light) Color(0xFFF5F5F5) else Color(0xFF202022)
    val tint = solidSurface.copy(alpha = .86f)
    val shape = RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp)
    val activeBackdrop = if (Build.VERSION.SDK_INT >= 33) backdrop else null
    return if (activeBackdrop == null) {
        clip(shape).background(tint, shape)
    } else {
        drawBackdrop(
            backdrop = activeBackdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(14.dp.toPx())
                lens(14.dp.toPx(), 22.dp.toPx(), chromaticAberration = false)
            },
            highlight = { Highlight.Default.copy(alpha = .55f) },
            onDrawSurface = { drawRect(tint) },
        )
    }
}

/** 对齐 HyperChanger GlassBottomSheet: 顶部 40dp 圆角 + 双玻璃材质(Glass / HyperOS Glass)。 */
@Composable
fun HyperGlassBottomSheet(
    show: Boolean,
    title: String? = null,
    subtitle: String? = null,
    onDismissRequest: () -> Unit,
    onDismissFinished: (() -> Unit)? = null,
    headerEndAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val backdrop = LocalDialogBackdrop.current
    val foreground = glassForeground()
    OverlayBottomSheet(
        show = show,
        onDismissRequest = onDismissRequest,
        onDismissFinished = onDismissFinished,
        modifier = Modifier.glassSheetMaterial(backdrop),
        backgroundColor = Color.Transparent,
        insideMargin = DpSize(0.dp, 0.dp),
        dragHandleColor = foreground.copy(alpha = .45f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
        ) {
            if (title != null || subtitle != null || headerEndAction != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        title?.let {
                            Text(
                                text = it,
                                style = MiuixTheme.textStyles.title3,
                                fontWeight = FontWeight.SemiBold,
                                color = foreground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        subtitle?.let {
                            Text(
                                text = it,
                                style = MiuixTheme.textStyles.body2,
                                color = foreground.copy(alpha = .68f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    headerEndAction?.invoke()
                }
            }
            content()
        }
    }
}

/** 同 Compose 树内渲染的 40dp 液态玻璃弹窗:无延迟采样背景 + 弹簧进出 + 预测性返回手势。 */
@Composable
fun HyperGlassDialog(
    show: Boolean,
    modifier: Modifier = Modifier,
    title: String? = null,
    summary: String? = null,
    enableWindowDim: Boolean = true,
    onDismissRequest: (() -> Unit)? = null,
    onDismissFinished: (() -> Unit)? = null,
    outsideMargin: DpSize = DialogDefaults.outsideMargin,
    insideMargin: DpSize = DialogDefaults.insideMargin,
    titleTextAlign: TextAlign = TextAlign.Center,
    summaryTextAlign: TextAlign = TextAlign.Center,
    content: @Composable ColumnScope.() -> Unit,
) {
    val backdrop = LocalDialogBackdrop.current
    val activeBackdrop = if (Build.VERSION.SDK_INT >= 33) backdrop else null
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isLargeScreen = windowInfo.containerDpSize.height >= 480.dp && windowInfo.containerDpSize.width >= 840.dp
    val animationProgress = remember { Animatable(0f, visibilityThreshold = 0.0001f) }
    val dimProgress = remember { Animatable(0f) }
    val internalVisible = remember { mutableStateOf(false) }
    val currentOnDismissFinished by rememberUpdatedState(onDismissFinished)
    val imeInsets = WindowInsets.ime

    LaunchedEffect(show) {
        if (show) {
            internalVisible.value = true
            if (enableWindowDim) launch { dimProgress.animateTo(1f, tween(340, easing = DecelerateEasing(1.5f))) }
            animationProgress.animateTo(
                1f,
                if (isLargeScreen) spring(dampingRatio = 0.9f, stiffness = 438.6f, visibilityThreshold = 0.0001f)
                else spring(dampingRatio = 0.88f, stiffness = 450f, visibilityThreshold = 0.0001f),
            )
        } else {
            if (!internalVisible.value) return@LaunchedEffect
            if (imeInsets.getBottom(density) > 0) keyboardController?.hide()
            if (enableWindowDim) launch { dimProgress.animateTo(0f, tween(340, easing = DecelerateEasing(1.5f))) }
            animationProgress.animateTo(0f, tween(340, easing = DecelerateEasing(1.5f)))
            dimProgress.snapTo(0f)
            internalVisible.value = false
            currentOnDismissFinished?.invoke()
        }
    }

    if (!show && !internalVisible.value) return

    val coroutineScope = rememberCoroutineScope()
    val dimAlpha = remember { Animatable(1f) }
    val dialogHeightPx = remember { mutableIntStateOf(0) }
    val backProgress = remember { Animatable(0f) }
    val dialogOffsetPx = with(density) { 6.dp.toPx() }
    val navigationBottomInsetPx = with(density) {
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().toPx()
    }
    val currentOnDismissRequest by rememberUpdatedState(onDismissRequest)
    val requestDismiss: () -> Unit = remember { { currentOnDismissRequest?.invoke() } }
    val resetGesture: suspend () -> Unit = remember {
        {
            backProgress.animateTo(0f, tween(150))
            dimAlpha.animateTo(1f, tween(150))
        }
    }

    DialogLayout(
        visible = internalVisible,
        enableWindowDim = false,
        enterTransition = EnterTransition.None,
        exitTransition = ExitTransition.None,
        enableAutoLargeScreen = false,
    ) {
        val navigationEventState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
        NavigationBackHandler(
            state = navigationEventState,
            isBackEnabled = show,
            onBackCancelled = { coroutineScope.launch { resetGesture() } },
            onBackCompleted = requestDismiss,
        )
        LaunchedEffect(Unit) {
            snapshotFlow { navigationEventState.transitionState }.collect { ts ->
                if (ts is NavigationEventTransitionState.InProgress &&
                    ts.direction == NavigationEventTransitionState.TRANSITIONING_BACK
                ) {
                    val p = ts.latestEvent.progress
                    backProgress.snapTo(p)
                    dimAlpha.snapTo(1f - p)
                }
            }
        }

        if (enableWindowDim) {
            val baseColor = MiuixTheme.colorScheme.windowDimming
            Box(
                Modifier.fillMaxSize().drawBehind {
                    drawRect(baseColor.copy(alpha = baseColor.alpha * 0.28f * dimAlpha.value * dimProgress.value))
                },
            )
        }

        val topInset = maxOf(
            WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
            WindowInsets.captionBar.asPaddingValues().calculateTopPadding(),
            WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
        )
        val dialogShape = RoundedCornerShape(40.dp)
        val contentAlignment = if (isLargeScreen) Alignment.Center else Alignment.BottomCenter
        val light = MiuixTheme.colorScheme.surface.luminance() > .5f
        val tint = (if (light) Color(0xFFF5F5F5) else Color(0xFF222226)).copy(alpha = 0.84f)
        val dialogSurfaceModifier = if (isHyperOsGlassEnabled()) {
            val glassShape = remember { GlassShape(40.dp) }
            val fallbackColor = GlassDialogDefaults.containerColor()
            Modifier.glassPanel(
                backdrop = LocalHyperMiuixBackdrop.current,
                shape = glassShape,
                material = GlassDialogDefaults.material().translucentHyperGlass(),
                stroke = GlassDialogDefaults.stroke(),
                shadow = GlassShadows.Float,
                shading = false,
                fallback = Modifier.clip(glassShape).background(fallbackColor, glassShape),
            )
        } else {
            Modifier.clip(dialogShape).then(
                if (activeBackdrop != null) {
                    Modifier.drawBackdrop(
                        backdrop = activeBackdrop,
                        shape = { dialogShape },
                        effects = {
                            vibrancy()
                            blur(8.dp.toPx())
                            lens(16.dp.toPx(), 16.dp.toPx(), chromaticAberration = true)
                        },
                        highlight = { Highlight.Default.copy(alpha = .70f) },
                        onDrawSurface = { drawRect(tint) },
                    )
                } else Modifier.background(tint, dialogShape),
            )
        }

        val foreground = glassForeground()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .navigationBarsPadding()
                .captionBarPadding()
                .padding(horizontal = outsideMargin.width, vertical = outsideMargin.height)
                .padding(top = topInset)
                .pointerInput(Unit) { detectTapGestures(onTap = { requestDismiss() }) },
            contentAlignment = contentAlignment,
        ) {
            CompositionLocalProvider(LocalDismissState provides requestDismiss) {
                Column(
                    modifier = modifier
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                        .heightIn(max = windowInfo.containerDpSize.height - topInset - outsideMargin.height * 2)
                        .onGloballyPositioned { dialogHeightPx.intValue = it.size.height }
                        .graphicsLayer {
                            val p = animationProgress.value
                            val bp = backProgress.value
                            if (isLargeScreen) {
                                val s = (0.86f + 0.14f * p) * (1f - 0.1f * bp)
                                scaleX = s; scaleY = s; alpha = p
                            } else {
                                val h = dialogHeightPx.intValue.toFloat().coerceAtLeast(300f)
                                translationY = (1f - p) * (h + navigationBottomInsetPx + dialogOffsetPx) + bp * (h * 0.25f)
                                val s = 1f - 0.06f * bp
                                scaleX = s; scaleY = s; alpha = p.coerceIn(0f, 1f)
                            }
                        }
                        .then(dialogSurfaceModifier)
                        .pointerInput(Unit) { detectTapGestures { } }
                        .padding(horizontal = insideMargin.width, vertical = insideMargin.height),
                ) {
                    title?.let {
                        Text(
                            text = it,
                            modifier = Modifier.fillMaxWidth().padding(bottom = if (summary != null) 8.dp else 16.dp),
                            style = MiuixTheme.textStyles.title4,
                            fontWeight = FontWeight.Bold,
                            color = foreground,
                            textAlign = titleTextAlign,
                        )
                    }
                    summary?.let {
                        Text(
                            text = it,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                            style = MiuixTheme.textStyles.body1,
                            color = foreground.copy(alpha = 0.72f),
                            textAlign = summaryTextAlign,
                        )
                    }
                    content()
                }
            }
        }
    }
}

/** 严格移植 HyperChanger AboutMaterialBackground 的 AGSL 4 点 Perlin 噪点动态流光背景(API < 33 退回柔和多色渐变)。 */
@Composable
fun AboutMeshBackground(modifier: Modifier = Modifier, monetEnabled: Boolean = true) {
    val scheme = MiuixTheme.colorScheme
    val dark = scheme.surface.luminance() < .5f
    val targets = if (monetEnabled) {
        listOf(
            lerp(scheme.surface, scheme.primary, if (dark) .64f else .42f),
            lerp(scheme.surface, scheme.primaryContainer, .90f),
            lerp(scheme.surface, scheme.secondaryVariant, .86f),
            lerp(scheme.surface, scheme.primary, if (dark) .40f else .22f),
        )
    } else {
        if (dark) {
            listOf(Color(0.07f, 0.15f, 0.79f, 0.5f), Color(0.62f, 0.21f, 0.67f, 0.5f), Color(0.06f, 0.25f, 0.84f, 0.5f), Color(0f, 0.2f, 0.78f, 0.5f))
        } else {
            listOf(Color(0.58f, 0.74f, 1f), Color(1f, 0.9f, 0.93f), Color(0.74f, 0.76f, 1f), Color(0.97f, 0.77f, 0.84f))
        }
    }
    val animatedColors = targets.mapIndexed { idx, c ->
        animateColorAsState(c, tween(600), label = "meshColor$idx").value
    }

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Box(
            modifier.background(
                Brush.linearGradient(listOf(animatedColors[0], animatedColors[1], animatedColors[2], scheme.surface)),
            ),
        )
        return
    }

    val colorArray = remember(animatedColors) {
        FloatArray(16).apply {
            animatedColors.forEachIndexed { index, color ->
                this[index * 4] = color.red
                this[index * 4 + 1] = color.green
                this[index * 4 + 2] = color.blue
                this[index * 4 + 3] = 1f
            }
        }
    }
    val shader = remember { RuntimeShader(ABOUT_BACKGROUND_SHADER) }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader } }
    var animationTime by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var lastFrame = withFrameNanos { it }
        var direction = 1f
        while (isActive) {
            val frame = withFrameNanos { it }
            animationTime += ((frame - lastFrame) * 1e-9f).coerceIn(0f, .05f) * direction
            if (animationTime >= 120f) direction = -1f else if (animationTime <= 0f) direction = 1f
            lastFrame = frame
        }
    }
    Canvas(modifier) {
        shader.setFloatUniform("uResolution", size.width, size.height)
        shader.setFloatUniform("uAnimTime", animationTime)
        shader.setFloatUniform("uPoints", ABOUT_POINTS)
        shader.setFloatUniform("uColors", colorArray)
        shader.setFloatUniform("uNoiseScale", 1.5f)
        shader.setFloatUniform("uPointOffset", if (dark) .4f else .2f)
        shader.setFloatUniform("uSaturateOffset", if (dark) .17f else .2f)
        shader.setFloatUniform("uLightOffset", if (dark) 0f else .1f)
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
        }
    }
}

private val ABOUT_POINTS = floatArrayOf(.8f, .2f, 1f, .8f, .9f, 1f, .2f, .9f, 1f, .2f, .2f, 1f)

private const val ABOUT_BACKGROUND_SHADER = """
uniform float2 uResolution;
uniform float uAnimTime;
uniform float3 uPoints[4];
uniform half4 uColors[4];
uniform float uNoiseScale;
uniform float uPointOffset;
uniform float uSaturateOffset;
uniform float uLightOffset;

float hash(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.13);
    p3 += dot(p3, p3.yzx + 3.333);
    return fract((p3.x + p3.y) * p3.z);
}
float perlin(float2 x) {
    float2 i = floor(x); float2 f = fract(x);
    float a = hash(i); float b = hash(i + float2(1.0, 0.0));
    float c = hash(i + float2(0.0, 1.0)); float d = hash(i + float2(1.0, 1.0));
    float2 u = f * f * (3.0 - 2.0 * f);
    return mix(a, b, u.x) + (c - a) * u.y * (1.0 - u.x) + (d - b) * u.x * u.y;
}
float gradientNoise(float2 uv) {
    return fract(52.9829189 * fract(dot(uv, float2(0.06711056, 0.00583715))));
}
half4 main(float2 fragCoord) {
    float2 uv = fragCoord / uResolution; uv.y = 1.0 - uv.y;
    float noiseValue = perlin(uv * uNoiseScale + float2(-uAnimTime));
    half4 color = half4(0.0);
    for (int i = 0; i < 4; i++) {
        half4 pointColor = uColors[i]; pointColor.rgb *= pointColor.a;
        float2 point = uPoints[i].xy;
        point.x += sin(uAnimTime + point.y) * uPointOffset;
        point.y += cos(uAnimTime + point.x) * uPointOffset;
        float pct = smoothstep(uPoints[i].z, 0.0, distance(uv, point));
        color.rgb = mix(color.rgb, pointColor.rgb, pct);
        color.a = mix(color.a, pointColor.a, pct);
    }
    color.rgb /= max(color.a, 0.001);
    float gray = dot(color.rgb, half3(.299, .587, .114));
    color.rgb = mix(color.rgb, half3(gray), noiseValue * uSaturateOffset);
    color.rgb += noiseValue * uLightOffset;
    color.rgb += (10.0 / 255.0) * gradientNoise(fragCoord) - (5.0 / 255.0);
    return half4(color.rgb, 1.0);
}
"""
