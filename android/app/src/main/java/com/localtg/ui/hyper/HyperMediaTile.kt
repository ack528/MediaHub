package com.localtg.ui.hyper

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localtg.AppContainer
import com.localtg.AppLog
import com.localtg.data.Api
import com.localtg.data.Item
import com.localtg.data.SlideGroupOrder
import com.localtg.data.SlideScope
import com.localtg.data.SlideSource
import com.localtg.data.ViewerFeed
import com.localtg.ui.MediaThumb
import com.localtg.ui.heroSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

object HyperMediaEvents {
    val deletedIds = MutableSharedFlow<List<String>>(extraBufferCapacity = 16)
    fun notify(ids: List<String>) {
        if (ids.isNotEmpty()) deletedIds.tryEmit(ids)
    }
}

/** 通用媒体缩略图格(对齐 HyperChanger 按压缩放反馈 + 原生 Hero 转场追踪)。 */
@Composable
fun CommonMediaTile(
    item: Item,
    api: Api,
    modifier: Modifier = Modifier,
    aspectRatio: Float = 1f,
    corner: Dp = 10.dp,
    loadEnabled: Boolean = true,
    showName: Boolean = false,
    selecting: Boolean = false,
    selected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val hap = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 600f),
        label = "tilePressScale",
    )
    val shape = RoundedCornerShape(corner)
    val scheme = MiuixTheme.colorScheme

    Box(
        modifier
            .aspectRatio(aspectRatio)
            .heroSource(item.id, corner)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .border(0.5.dp, scheme.onSurface.copy(alpha = 0.08f), shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick?.let { cb ->
                    {
                        hap.performHapticFeedback(HapticFeedbackType.LongPress)
                        cb()
                    }
                },
            ),
    ) {
        MediaThumb(
            item = item,
            api = api,
            modifier = Modifier.fillMaxSize(),
            loadEnabled = loadEnabled,
            showName = showName,
        )
        if (selecting) {
            Box(
                Modifier.fillMaxSize()
                    .background(if (selected) scheme.primary.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.14f)),
            ) {
                Box(
                    Modifier.align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (selected) scheme.primary else Color.Black.copy(alpha = 0.45f))
                        .border(1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) Text("✓", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun HyperFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MiuixTheme.colorScheme
    val hap = LocalHapticFeedback.current
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) scheme.primary else scheme.surfaceContainer)
            .clickable {
                hap.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 13.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) scheme.onPrimary else scheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 瀑布流按列均衡分栏算法(FolderDetailScreen 与 RandomScreen 共用)。 */
fun splitMasonryRows(items: List<Item>, cols: Int): List<List<Item>> {
    val safeCols = cols.coerceIn(2, 6)
    val columns = Array(safeCols) { ArrayList<Item>() }
    val heights = FloatArray(safeCols)
    for (item in items) {
        var best = 0
        for (i in 1 until safeCols) {
            if (heights[i] < heights[best] - 0.01f) best = i
        }
        columns[best].add(item)
        val ratio = (item.aspect ?: 1f).coerceIn(0.5f, 2f)
        heights[best] += 1f / ratio + 0.16f
    }
    return columns.toList()
}

@Composable
fun HyperMasonryRow(
    items: List<Item>,
    cols: Int,
    api: Api,
    spacing: Dp,
    loadEnabled: Boolean = true,
    showName: Boolean = false,
    selecting: Boolean = false,
    selectedIds: Set<String> = emptySet(),
    onItemClick: (Item) -> Unit,
    onItemLongClick: ((Item) -> Unit)? = null,
) {
    val columns = remember(items, cols) { splitMasonryRows(items, cols) }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.Top,
    ) {
        columns.forEach { colItems ->
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(spacing),
            ) {
                colItems.forEach { it ->
                    val ratio = (it.aspect ?: 1f).coerceIn(0.5f, 2f)
                    CommonMediaTile(
                        item = it,
                        api = api,
                        aspectRatio = ratio,
                        corner = 12.dp,
                        loadEnabled = loadEnabled,
                        showName = showName,
                        selecting = selecting,
                        selected = it.id in selectedIds,
                        onClick = { onItemClick(it) },
                        onLongClick = onItemLongClick?.let { cb -> { cb(it) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
fun HyperButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    danger: Boolean = false,
    enabled: Boolean = true,
    busy: Boolean = false,
) {
    val scheme = MiuixTheme.colorScheme
    val bg = when {
        danger -> Color(0xFFE53935).copy(alpha = if (primary) 1f else 0.14f)
        primary -> scheme.primary
        else -> scheme.surfaceVariant
    }
    val fg = when {
        danger -> if (primary) Color.White else Color(0xFFE53935)
        primary -> scheme.onPrimary
        else -> scheme.onSurface
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(0.85f, 650f), label = "btnScale")

    Box(
        modifier
            .heightIn(min = 48.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else 0.45f }
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(enabled = enabled && !busy, interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = fg, strokeWidth = 2.dp)
        } else {
            Text(text, style = MiuixTheme.textStyles.headline1, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
        }
    }
}

@Composable
fun HyperStateCard(
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    isError: Boolean = false,
) {
    val scheme = MiuixTheme.colorScheme
    SeamlessCard(Modifier.fillMaxWidth(), insideMargin = PaddingValues(24.dp)) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                message,
                style = MiuixTheme.textStyles.body2,
                color = if (isError) Color(0xFFE53935) else scheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                HyperButton(actionLabel, onAction, primary = false, modifier = Modifier.fillMaxWidth(0.5f))
            }
        }
    }
}

/** 构造文件夹 ViewerFeed 并打开全屏查看器(支持前后双向无缝加载 + rank 统计)。 */
fun buildDialogViewerFeed(
    c: AppContainer,
    scope: CoroutineScope,
    dialogId: String,
    sort: String,
    dir: String,
    types: String,
    items: List<Item>,
): ViewerFeed {
    lateinit var feed: ViewerFeed
    fun note(r: com.localtg.data.HistoryResp) {
        val known = feed.items.mapTo(HashSet()) { it.id }
        val i = r.items.indexOfFirst { it.id in known }
        if (i >= 0) feed.noteRank(r.items[i].id, r.firstRank + i, r.total)
    }
    feed = ViewerFeed(
        initial = items,
        originDialogId = dialogId,
        slideSource = SlideSource(SlideScope(types, dialog = dialogId), SlideGroupOrder(sort, dir)),
        prevLoader = { cursor, firstId ->
            if (cursor == null) {
                val r = c.api.history(dialogId, sort, dir, types, null, 61, around = firstId)
                note(r)
                val i = r.items.indexOfFirst { it.id == firstId }
                (if (i >= 0) r.items.take(i) else emptyList()) to (if (i >= 0) r.prevCursor else null)
            } else {
                c.api.history(dialogId, sort, dir, types, cursor, 60).let { note(it); it.items to it.prevCursor }
            }
        },
        loader = { cursor, lastId ->
            if (cursor == null) {
                val r = c.api.history(dialogId, sort, dir, types, null, 61, around = lastId)
                note(r)
                val i = r.items.indexOfFirst { it.id == lastId }
                (if (i >= 0) r.items.drop(i + 1) else r.items) to r.nextCursor
            } else {
                c.api.history(dialogId, sort, dir, types, cursor, 60).let { note(it); it.items to it.nextCursor }
            }
        },
    )
    items.firstOrNull()?.let { first ->
        scope.launch {
            delay(420)
            runCatching { c.api.history(dialogId, sort, dir, types, null, 2, around = first.id) }.getOrNull()?.let { r ->
                val i = r.items.indexOfFirst { it.id == first.id }
                if (i >= 0) feed.noteRank(first.id, r.firstRank + i, r.total)
            }
        }
    }
    return feed
}

fun buildRandomViewerFeed(
    c: AppContainer,
    types: String,
    roots: String?,
    seed: Long,
    startBatch: Int,
    items: List<Item>,
): ViewerFeed {
    var batch = startBatch
    return ViewerFeed(
        initial = items,
        originDialogId = "random",
        slideSource = SlideSource(SlideScope(types, roots = roots)),
        loader = { _, _ ->
            try {
                c.api.random(types, 60, roots, seed, batch++).items to "more"
            } catch (e: Exception) {
                AppLog.w("random", "随机查看器续页失败", e)
                emptyList<Item>() to null
            }
        },
    )
}

fun buildSearchViewerFeed(
    c: AppContainer,
    q: String,
    types: String,
    dialogId: String?,
    nextCursor: String?,
    items: List<Item>,
): ViewerFeed {
    val src = SlideSource(SlideScope(types, dialog = dialogId, search = q))
    return if (nextCursor == null) {
        ViewerFeed(items, slideSource = src)
    } else {
        ViewerFeed(items, slideSource = src) { cursor, _ ->
            c.api.search(q, types, cursor ?: nextCursor, 60, dialogId).let { it.items to it.nextCursor }
        }
    }
}
