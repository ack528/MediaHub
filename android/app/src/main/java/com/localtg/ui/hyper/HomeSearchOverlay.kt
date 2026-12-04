package com.localtg.ui.hyper

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.SizeTransform
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur as contentBlur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.localtg.data.Api
import com.localtg.data.Dialog
import com.localtg.data.Item
import com.localtg.ui.tg.toItem
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 严格参照 HyperChanger HomeSearchOverlay.kt:
 *  - 480ms FastOutSlowInEasing 展开与收起,底层模糊过渡;
 *  - 顶部渐隐 DstIn 遮罩让搜索卡片自然从玻璃搜索条后面穿行;
 *  - 右下圆形关闭钮从底栏搜索钮的 window anchor 平滑飞到设备屏幕同心圆角位置;
 *  - 支持实时文件夹名称/路径匹配 + 最近 8 条搜索词 + 服务器文件防抖网格检索。
 */
@Composable
fun HomeSearchOverlay(
    expanded: Boolean,
    anchorInWindow: Rect,
    query: String,
    onQueryChange: (String) -> Unit,
    matchedDialogs: List<Dialog>,
    matchedItems: List<Item>,
    searching: Boolean,
    history: List<String>,
    onPickHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onOpenDialog: (Dialog) -> Unit,
    onOpenItem: (Item) -> Unit,
    onLocateItem: (Item) -> Unit,
    api: Api,
    avatarCover: Boolean,
    onDismiss: () -> Unit,
    onClosed: () -> Unit,
    onProgress: (Float) -> Unit,
) {
    val motion = remember { Animatable(0f) }
    val latestOnClosed by rememberUpdatedState(onClosed)
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(expanded) {
        if (!expanded) {
            focus.clearFocus()
            keyboard?.hide()
        }
        motion.animateTo(if (expanded) 1f else 0f, tween(480, easing = FastOutSlowInEasing))
        if (expanded) runCatching { focusRequester.requestFocus() }
        if (!expanded) latestOnClosed()
    }
    BackHandler(enabled = expanded) { onDismiss() }

    val base = LocalToolbarBackdrop.current ?: rememberLayerBackdrop()
    val resultsBackdrop = rememberLayerBackdrop()
    val foregroundBackdrop = rememberCombinedBackdrop(base, resultsBackdrop)
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    val progress = motion.value
    SideEffect { onProgress(progress) }
    val contentAlpha = searchPhase(progress, .08f, .95f)
    val scheme = MiuixTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.5f
    val tint = scheme.surfaceContainer.copy(alpha = if (isDark) .65f else .75f)
    val deviceCorner = rememberBottomScreenCornerRadius(28.dp)

    BoxWithConstraints(
        Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }
            .semantics { paneTitle = "搜索" },
    ) {
        val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val fieldTop = topInset + 58.dp
        val fieldWidth = minOf(maxWidth - 32.dp, 560.dp)
        val fieldLeft = (maxWidth - fieldWidth) / 2
        val source = anchorInWindow.translate(-origin)
        val buttonSize = with(density) { source.minDimension.toDp().coerceIn(44.dp, 58.dp) }
        val cornerInset = maxOf(18.dp, navInset, deviceCorner - buttonSize / 2)
        val targetLeft = maxWidth - cornerInset - buttonSize
        val targetTop = maxHeight - cornerInset - buttonSize
        val sourceLeft = with(density) { source.center.x.toDp() } - buttonSize / 2
        val sourceTop = with(density) { source.center.y.toDp() } - buttonSize / 2

        // 暗化蒙层
        Box(
            Modifier.fillMaxSize()
                .background(Color.Black.copy(alpha = .14f * progress))
                .clickable(interactionSource = null, indication = null, onClick = onDismiss)
                .clearAndSetSemantics {},
        )

        // 搜索结果层(顶部 DstIn 渐隐 + 被搜索栏/关闭钮采样)
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    alpha = contentAlpha
                    translationY = (1f - contentAlpha) * 18.dp.toPx()
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .then(if (contentAlpha < 0.99f) Modifier.contentBlur(((1f - contentAlpha) * 6f).dp) else Modifier)
                .drawWithContent {
                    drawContent()
                    val start = with(density) { (fieldTop - 16.dp).toPx() } / size.height
                    val end = with(density) { (fieldTop + 72.dp).toPx() } / size.height
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            start.coerceIn(0f, 1f) to Color.Transparent,
                            end.coerceIn(0f, 1f) to Color.White,
                            1f to Color.White,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                }
                .layerBackdrop(resultsBackdrop),
        ) {
            AnimatedContent(
                targetState = Triple(query, searching, matchedDialogs.size to matchedItems.size),
                transitionSpec = {
                    (fadeIn(tween(260)) + slideInVertically(tween(320, easing = FastOutSlowInEasing)) { with(density) { 18.dp.roundToPx() } })
                        .togetherWith(fadeOut(tween(180)) + slideOutVertically(tween(240, easing = FastOutSlowInEasing)) { with(density) { -8.dp.roundToPx() } })
                        .using(SizeTransform(clip = false))
                },
                label = "searchResults",
                modifier = Modifier.fillMaxSize(),
            ) { (qSnapshot, busySnapshot, _) ->
                val listState = rememberLazyListState()
                val blurVal by transition.animateFloat(transitionSpec = { tween(260) }, label = "resBlur") {
                    if (it == EnterExitState.Visible) 0f else 6f
                }
                LazyColumn(
                    Modifier.fillMaxSize().imePadding().then(if (blurVal > 0.05f) Modifier.contentBlur(blurVal.dp) else Modifier),
                    state = listState,
                    userScrollEnabled = expanded && contentAlpha > .95f,
                    contentPadding = PaddingValues(start = fieldLeft, end = fieldLeft, top = fieldTop + 68.dp, bottom = 140.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (qSnapshot.isBlank()) {
                        if (history.isNotEmpty()) {
                            item("history") {
                                SearchGlassSurfaceCard {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Text("最近搜索", style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary, modifier = Modifier.weight(1f))
                                            Text(
                                                "清空",
                                                style = MiuixTheme.textStyles.footnote1,
                                                color = scheme.primary,
                                                modifier = Modifier.clickable(onClick = onClearHistory).padding(horizontal = 4.dp),
                                            )
                                        }
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(history, key = { it }) { term ->
                                                Box(
                                                    Modifier.clip(RoundedCornerShape(50))
                                                        .background(scheme.primary.copy(alpha = 0.12f))
                                                        .clickable { onPickHistory(term) }
                                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                                ) {
                                                    Text(term, style = MiuixTheme.textStyles.body2, color = scheme.primary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            item("hint") {
                                SearchGlassSurfaceCard {
                                    Text(
                                        "输入文件夹名称或文件名的一部分",
                                        modifier = Modifier.padding(20.dp),
                                        style = MiuixTheme.textStyles.body2,
                                        color = scheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                        }
                    } else {
                        if (matchedDialogs.isNotEmpty()) {
                            item("folders_head") {
                                Text(
                                    "匹配的文件夹 (${matchedDialogs.size})",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = scheme.onSurfaceVariantSummary,
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                            items(matchedDialogs, key = { "dlg:${it.id}" }) { dlg ->
                                SearchGlassSurfaceCard {
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .clickable { onOpenDialog(dlg) }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        val coverItem = if (avatarCover) dlg.last?.toItem(dlg.id) else null
                                        Box(
                                            Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))
                                                .background(scheme.surfaceVariant),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (coverItem != null) {
                                                val url = if (coverItem.isVideo) api.posterUrl(coverItem.id) else api.imageUrl(coverItem, 240)
                                                AsyncImage(
                                                    model = ImageRequest.Builder(LocalContext.current).data(url).build(),
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            } else {
                                                Image(
                                                    rememberSymbolPainter(MiuixIcons.Symbol.Folder),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(20.dp),
                                                    colorFilter = ColorFilter.tint(scheme.onSurfaceVariantSummary),
                                                )
                                            }
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(dlg.title, style = MiuixTheme.textStyles.headline1, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${dlg.mediaCount} 项 · ${dlg.rootLabel}", style = MiuixTheme.textStyles.body2, color = scheme.onSurfaceVariantSummary, maxLines = 1)
                                        }
                                        Image(
                                            rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            colorFilter = ColorFilter.tint(scheme.onSurfaceVariantSummary),
                                        )
                                    }
                                }
                            }
                        }

                        if (matchedItems.isNotEmpty()) {
                            item("files_head") {
                                Text(
                                    "匹配的文件 (${matchedItems.size})",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = scheme.onSurfaceVariantSummary,
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                            val rows = matchedItems.chunked(3)
                            items(rows.size, key = { "row:$it" }) { rIdx ->
                                val rowItems = rows[rIdx]
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    for (i in 0 until 3) {
                                        val it = rowItems.getOrNull(i)
                                        if (it != null) {
                                            CommonMediaTile(
                                                item = it,
                                                api = api,
                                                corner = 10.dp,
                                                onClick = { onOpenItem(it) },
                                                onLongClick = { onLocateItem(it) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        } else {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        } else if (!busySnapshot && matchedDialogs.isEmpty()) {
                            item("empty") {
                                SearchGlassSurfaceCard {
                                    Text(
                                        "没有找到匹配「$qSnapshot」的文件或文件夹",
                                        modifier = Modifier.padding(20.dp),
                                        style = MiuixTheme.textStyles.body2,
                                        color = scheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                        } else if (busySnapshot && matchedItems.isEmpty()) {
                            item("searching") {
                                SearchGlassSurfaceCard {
                                    Text(
                                        "正在搜索…",
                                        modifier = Modifier.padding(20.dp),
                                        style = MiuixTheme.textStyles.body2,
                                        color = scheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 顶部标题 + 悬浮玻璃搜索框
        Text(
            "搜索",
            modifier = Modifier
                .offset(y = topInset + 10.dp)
                .fillMaxWidth()
                .height(40.dp)
                .graphicsLayer { alpha = contentAlpha; translationY = (1f - contentAlpha) * 8.dp.toPx() }
                .wrapContentSize(Alignment.Center),
            style = MiuixTheme.textStyles.title3,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
        )

        val searchPillShape = RoundedCornerShape(50)
        val searchBoxMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Modifier.drawBackdrop(
                backdrop = foregroundBackdrop,
                shape = { searchPillShape },
                effects = {
                    vibrancy()
                    blur(8.dp.toPx())
                    lens(16.dp.toPx(), 28.dp.toPx(), depthEffect = true)
                },
                highlight = { Highlight.Default.copy(alpha = if (isDark) 0.72f else 0.92f) },
                shadow = { Shadow(radius = 12.dp, color = Color.Black.copy(alpha = if (isDark) 0.30f else 0.12f)) },
                onDrawSurface = { drawRect(tint) },
            )
        } else {
            Modifier.shadow(8.dp, searchPillShape).clip(searchPillShape).background(scheme.surfaceContainer, searchPillShape)
        }

        Row(
            Modifier
                .offset(x = fieldLeft, y = fieldTop)
                .width(fieldWidth)
                .height(50.dp)
                .graphicsLayer { alpha = contentAlpha; translationY = (1f - contentAlpha) * 12.dp.toPx() }
                .then(searchBoxMod)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Image(
                rememberSymbolPainter(MiuixIcons.Symbol.Search),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                colorFilter = ColorFilter.tint(scheme.onSurfaceVariantSummary),
            )
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text("搜索文件夹名称或文件名", style = MiuixTheme.textStyles.body1, color = scheme.onSurfaceVariantSummary)
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = scheme.onSurface, fontSize = 15.sp),
                    cursorBrush = SolidColor(scheme.primary),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )
            }
            if (query.isNotEmpty()) {
                Image(
                    rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                    contentDescription = "清空",
                    modifier = Modifier.size(18.dp).clickable { onQueryChange("") },
                    colorFilter = ColorFilter.tint(scheme.onSurfaceVariantSummary),
                )
            }
        }

        // 右下角独立圆形玻璃关闭钮(从底栏搜索按钮位置飞到右下角同心圆角位)
        val curX = sourceLeft + (targetLeft - sourceLeft) * progress
        val curY = sourceTop + (targetTop - sourceTop) * progress
        val closeCircleMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Modifier.drawBackdrop(
                backdrop = foregroundBackdrop,
                shape = { CircleShape },
                effects = {
                    vibrancy()
                    blur(8.dp.toPx())
                    lens(16.dp.toPx(), 28.dp.toPx(), depthEffect = true)
                },
                highlight = { Highlight.Default.copy(alpha = if (isDark) 0.78f else 0.96f) },
                shadow = { Shadow(radius = 16.dp, color = Color.Black.copy(alpha = if (isDark) 0.36f else 0.16f)) },
                onDrawSurface = { drawRect(tint) },
            )
        } else {
            Modifier.shadow(8.dp, CircleShape).clip(CircleShape).background(scheme.surfaceContainer, CircleShape)
        }

        Box(
            Modifier
                .offset(x = curX, y = curY)
                .size(buttonSize)
                .then(closeCircleMod)
                .clip(CircleShape)
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                contentDescription = "关闭搜索",
                modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = 90f * (1f - progress) },
                colorFilter = ColorFilter.tint(scheme.onSurface),
            )
        }
    }
}

@Composable
private fun SearchGlassSurfaceCard(content: @Composable () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(scheme.surfaceContainer.copy(alpha = 0.88f)),
    ) { content() }
}
