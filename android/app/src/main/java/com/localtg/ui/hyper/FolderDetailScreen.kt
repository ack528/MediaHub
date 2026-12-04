package com.localtg.ui.hyper

import android.os.Build
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import com.localtg.AppContainer
import com.localtg.AppLog
import com.localtg.data.BrowseCheckpoint
import com.localtg.data.BrowseHistoryResult
import com.localtg.data.Dialog
import com.localtg.data.DialogView
import com.localtg.data.HistoryResp
import com.localtg.data.Item
import com.localtg.data.friendlyError
import com.localtg.ui.VideoCache
import com.localtg.ui.formatDate
import com.localtg.ui.formatDateTime
import com.localtg.ui.formatSize
import com.localtg.ui.preloadThumb
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private data class FolderOpts(
    val sort: String,
    val asc: Boolean,
    val mode: Int, // 0 时间线 / 1 网格 / 2 瀑布流
    val types: List<String>,
    val columns: Int,
) {
    fun dir() = if (asc) "asc" else "desc"
    fun typesParam() = types.ifEmpty { listOf("photo", "video", "gif") }.joinToString(",")
}

private val SORT_OPTIONS = listOf("taken" to "时间", "name" to "名称", "size" to "大小", "type" to "类型")
private val TYPE_FILTERS = listOf(
    "all" to "全部",
    "photo" to "照片",
    "video" to "视频",
    "gif" to "动图",
)

/**
 * 原生 Compose 文件夹详情页(100% 保留原有功能):
 *  - 时间线 / 网格 / 瀑布流 三种视图无缝切换;
 *  - 双向游标分页加载 + 磁盘缓存优先 + 后台位置多端同步(仅接受他机更新);
 *  - 右上角玻璃操作钮:文件夹内搜索 / 视图排序与日期跳转、浏览历史弹窗;
 *  - 管理员长按多选移入服务端回收区;
 *  - 原生 `CommonMediaTile` heroSource 一镜到底打开 `ViewerNavHost` 并精准滚回最后查看项。
 */
@OptIn(FlowPreview::class)
@Composable
fun FolderDetailScreen(
    c: AppContainer,
    dialogId: String,
    titleHint: String? = null,
    focusItemId: String? = null,
    onBack: () -> Unit,
    onOpenSearch: (dialogId: String, title: String) -> Unit,
    onOpenViewer: (Int) -> Unit,
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val settings by c.settings.state.collectAsState()
    val scheme = MiuixTheme.colorScheme

    var dialog by remember(dialogId) { mutableStateOf(c.dialogCache[dialogId]) }
    LaunchedEffect(dialogId) {
        if (dialog == null) {
            runCatching { c.api.dialog(dialogId) }.onSuccess { dialog = it }
        }
    }

    fun defaultOpts(): FolderOpts {
        var sort = if (c.isLocal) "taken" else "name"
        if (settings.defaultSort != "auto") sort = settings.defaultSort
        var asc = sort == "name" || sort == "type"
        if (settings.defaultSortDir == "asc") asc = true
        if (settings.defaultSortDir == "desc") asc = false
        if (c.isLocal && settings.defaultSort == "auto" && settings.defaultSortDir == "auto") asc = false
        return FolderOpts(
            sort = sort,
            asc = asc,
            mode = 0,
            types = listOf("photo", "video", "gif"),
            columns = settings.defaultColumns.coerceIn(2, 6),
        )
    }

    var opts by remember(dialogId) { mutableStateOf(defaultOpts()) }
    var items by remember(dialogId) { mutableStateOf<List<Item>>(emptyList()) }
    var prevCursor by remember(dialogId) { mutableStateOf<String?>(null) }
    var nextCursor by remember(dialogId) { mutableStateOf<String?>(null) }
    var total by remember(dialogId) { mutableIntStateOf(0) }
    var loading by remember(dialogId) { mutableStateOf(true) }
    var edgeBusy by remember(dialogId) { mutableStateOf("") } // "" / "prev" / "next"
    var error by remember(dialogId) { mutableStateOf<String?>(null) }
    var gen by remember(dialogId) { mutableIntStateOf(0) }
    var restored by remember(dialogId) { mutableStateOf(false) }

    // 多选删除
    var selecting by remember(dialogId) { mutableStateOf(false) }
    var selectedIds by remember(dialogId) { mutableStateOf<Set<String>>(emptySet()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    BackHandler(enabled = selecting) { selecting = false; selectedIds = emptySet() }

    // 底部面板状态
    var optionsSheetOpen by remember { mutableStateOf(false) }
    var historySheetOpen by remember { mutableStateOf(false) }
    var dateDialogOpen by remember { mutableStateOf(false) }
    var dateInput by remember { mutableStateOf(LocalDate.now().toString()) }

    val listState = rememberLazyListState()

    fun buildRows(sourceItems: List<Item>, mode: Int, cols: Int): List<Any> {
        return when (mode) {
            0 -> {
                if (opts.sort == "taken" && settings.showDatePills) {
                    val out = ArrayList<Any>(sourceItems.size + 12)
                    var lastDay = ""
                    for (it in sourceItems) {
                        val dk = dayKeyOf(it)
                        if (dk.isNotEmpty() && dk != lastDay) {
                            lastDay = dk
                            out.add(DayHeader(dk, formatDayLabel(dk)))
                        }
                        out.add(it)
                    }
                    out
                } else sourceItems
            }
            1 -> sourceItems.chunked(cols).mapIndexed { idx, chunk -> GridRowItem("gr:$idx:${chunk.firstOrNull()?.id}", chunk) }
            else -> listOf(MasonryAllItem("masonry:${sourceItems.size}:${sourceItems.firstOrNull()?.id}", sourceItems))
        }
    }

    val rows = remember(items, opts.mode, opts.columns, opts.sort, settings.showDatePills) {
        buildRows(items, opts.mode, opts.columns)
    }

    fun scrollToItemId(targetId: String, offsetPx: Int = 0) {
        val rowIndex = rows.indexOfFirst { row ->
            when (row) {
                is Item -> row.id == targetId
                is GridRowItem -> row.items.any { it.id == targetId }
                is MasonryAllItem -> row.items.any { it.id == targetId }
                else -> false
            }
        }
        if (rowIndex >= 0) {
            scope.launch {
                listState.scrollToItem(rowIndex, offsetPx.coerceAtLeast(0))
            }
        }
    }

    fun topVisibleItem(): Pair<String, Int>? {
        val first = listState.layoutInfo.visibleItemsInfo.firstOrNull() ?: return null
        val row = rows.getOrNull(first.index) ?: return null
        val itemId = when (row) {
            is Item -> row.id
            is GridRowItem -> row.items.firstOrNull()?.id
            is MasonryAllItem -> row.items.firstOrNull()?.id
            else -> rows.drop(first.index).filterIsInstance<Item>().firstOrNull()?.id
        } ?: return null
        return itemId to (-first.offset).coerceAtLeast(0)
    }

    fun currentDialogView(): DialogView {
        val top = topVisibleItem()
        val item = top?.first?.let { id -> items.firstOrNull { it.id == id } } ?: items.firstOrNull()
        return DialogView(
            itemId = item?.id,
            itemName = item?.name.orEmpty(),
            offsetPx = top?.second ?: 0,
            sort = opts.sort,
            ascChat = opts.asc,
            ascGrid = opts.asc,
            grid = opts.mode != 0,
            feed = opts.mode == 2,
            types = opts.types,
            columns = opts.columns,
            device = Build.MODEL,
            seenTotal = total.coerceAtLeast(dialog?.mediaCount ?: 0),
        )
    }

    fun persistView(now: Boolean = false) {
        if (!settings.rememberPosition || !restored || items.isEmpty()) return
        val dv = currentDialogView()
        if (dv.itemId == null) return
        val at = System.currentTimeMillis()
        c.scope.launch {
            c.viewState.save(dialogId, dv, at)
            if (c.isLocal) {
                c.viewState.checkpoint(dialogId, dv)
            } else {
                if (!now) delay(400)
                runCatching { c.api.putDialogView(dialogId, dv, at) }
            }
        }
    }

    suspend fun reload(anchorId: String? = null, anchorOffset: Int = 0, targetOpts: FolderOpts = opts, aroundDate: String? = null) {
        val my = ++gen
        loading = true
        error = null
        restored = false
        try {
            val r = try {
                c.api.history(
                    dialogId = dialogId,
                    sort = targetOpts.sort,
                    dir = targetOpts.dir(),
                    types = targetOpts.typesParam(),
                    cursor = null,
                    limit = 60,
                    around = anchorId,
                    aroundDate = aroundDate,
                )
            } catch (e: com.localtg.data.ApiException) {
                if (anchorId != null && e.http == 404) {
                    c.api.history(dialogId, targetOpts.sort, targetOpts.dir(), targetOpts.typesParam(), null, 60)
                } else throw e
            }
            if (my != gen) return
            items = r.items
            prevCursor = r.prevCursor
            nextCursor = r.nextCursor
            total = r.total.coerceAtLeast(r.items.size)
            val targetScrollId = when {
                anchorId != null && r.items.any { it.id == anchorId } -> anchorId
                else -> null
            }
            if (targetScrollId != null) {
                delay(16)
                val idx = buildRows(r.items, targetOpts.mode, targetOpts.columns).indexOfFirst { row ->
                    when (row) {
                        is Item -> row.id == targetScrollId
                        is GridRowItem -> row.items.any { it.id == targetScrollId }
                        else -> false
                    }
                }
                if (idx >= 0) listState.scrollToItem(idx, anchorOffset.coerceAtLeast(0))
            } else {
                listState.scrollToItem(0, 0)
            }
            restored = true
        } catch (e: Exception) {
            if (my == gen) error = friendlyError(e)
        } finally {
            if (my == gen) loading = false
        }
    }

    suspend fun loadMore(direction: String) {
        if (edgeBusy.isNotEmpty() || loading) return
        val cursor = if (direction == "prev") prevCursor else nextCursor
        if (cursor == null) return
        val curGen = gen
        edgeBusy = direction
        try {
            val r = c.api.history(dialogId, opts.sort, opts.dir(), opts.typesParam(), cursor, 60)
            if (curGen != gen) return
            val known = items.mapTo(HashSet()) { it.id }
            val fresh = r.items.filter { known.add(it.id) }
            if (direction == "prev") {
                if (fresh.isNotEmpty()) {
                    val anchorBefore = topVisibleItem()
                    items = fresh + items
                    if (anchorBefore != null) {
                        delay(16)
                        scrollToItemId(anchorBefore.first, anchorBefore.second)
                    }
                }
                prevCursor = r.prevCursor
            } else {
                if (fresh.isNotEmpty()) items = items + fresh
                nextCursor = r.nextCursor
            }
            if (r.total > 0) total = r.total
        } catch (e: Exception) {
            AppLog.w("folder", "分页加载失败", e)
        } finally {
            edgeBusy = ""
        }
    }

    // 初始化读取本地与远程浏览位置
    LaunchedEffect(dialogId) {
        val localView = if (settings.rememberPosition) c.viewState.load(dialogId) else null
        fun viewToOpts(v: DialogView?): FolderOpts {
            if (v == null) return defaultOpts()
            val mode = if (!v.grid) 0 else if (v.feed) 2 else 1
            return FolderOpts(
                sort = v.sort,
                asc = if (v.grid) v.ascGrid else v.ascChat,
                mode = mode,
                types = v.types.ifEmpty { listOf("photo", "video", "gif") },
                columns = v.columns.coerceIn(2, 6),
            )
        }
        val startOpts = viewToOpts(localView).let { if (focusItemId != null) it.copy(types = listOf("photo", "video", "gif")) else it }
        opts = startOpts
        val startAnchor = focusItemId ?: localView?.itemId
        val startOffset = if (focusItemId != null) 0 else (localView?.offsetPx ?: 0)
        reload(startAnchor, startOffset, startOpts)

        if (settings.rememberPosition && !c.isLocal && focusItemId == null) {
            val remote = kotlinx.coroutines.withTimeoutOrNull(2500) { c.api.getDialogViewRemote(dialogId) }
            if (remote != null && remote.savedAt > (localView?.savedAt ?: 0L) &&
                remote.view.device.isNotEmpty() && remote.view.device != Build.MODEL
            ) {
                val nextOpts = viewToOpts(remote.view)
                Toast.makeText(ctx, "已接着「${remote.view.device}」上次的浏览位置", Toast.LENGTH_SHORT).show()
                opts = nextOpts
                reload(remote.view.itemId, remote.view.offsetPx, nextOpts)
            }
        }
    }

    // 监听搜索跳转与查看器返回定位
    val viewerReturn by c.viewerReturn.collectAsState()
    LaunchedEffect(viewerReturn) {
        val ret = viewerReturn ?: return@LaunchedEffect
        if (ret.first == dialogId) {
            c.viewerReturn.value = null
            if (items.any { it.id == ret.second }) {
                scrollToItemId(ret.second, 0)
            } else {
                reload(ret.second, 0, opts)
            }
        }
    }

    // 监听删除事件
    LaunchedEffect(Unit) {
        HyperMediaEvents.deletedIds.collect { ids ->
            val gone = ids.toHashSet()
            items = items.filterNot { it.id in gone }
            total = (total - ids.size).coerceAtLeast(0)
        }
    }

    // 滚动停下时自动保存位置 + 预加载短视频与附近缩略图
    val loader = remember { SingletonImageLoader.get(ctx) }
    LaunchedEffect(listState, items, opts) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.isScrollInProgress }
            .distinctUntilChanged()
            .debounce(600)
            .collect { (_, scrolling) ->
                if (!scrolling && items.isNotEmpty()) {
                    persistView(now = false)
                    val firstIdx = listState.firstVisibleItemIndex
                    val firstRow = rows.getOrNull(firstIdx)
                    val curItemIdx = when (firstRow) {
                        is Item -> items.indexOfFirst { it.id == firstRow.id }
                        is GridRowItem -> firstRow.items.firstOrNull()?.let { f -> items.indexOfFirst { it.id == f.id } } ?: 0
                        else -> 0
                    }.coerceAtLeast(0)
                    val preloadN = settings.preloadCount
                    if (preloadN > 0) {
                        val end = (curItemIdx + preloadN).coerceAtMost(items.lastIndex)
                        for (i in curItemIdx..end) {
                            val it = items[i]
                            preloadThumb(ctx, loader, c.api, it, settings.gridThumbWidth)
                            VideoCache.preloadShort(ctx, c, it)
                        }
                    }
                }
            }
    }

    DisposableEffect(dialogId) {
        onDispose { persistView(now = true) }
    }

    // 滚近顶部/底部自动分页
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 6
        }
    }
    val nearStart by remember {
        derivedStateOf { listState.firstVisibleItemIndex <= 3 && prevCursor != null }
    }
    LaunchedEffect(nearEnd, nextCursor) {
        if (nearEnd && nextCursor != null) loadMore("next")
    }
    LaunchedEffect(nearStart, prevCursor) {
        if (nearStart && prevCursor != null) loadMore("prev")
    }

    val loadEnabled = !(settings.pauseThumbsWhenFast && listState.isScrollInProgress)
    val pageTitle = dialog?.title ?: titleHint ?: "文件夹"

    fun openItemViewer(item: Item) {
        val idx = items.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        c.viewerFeed = buildDialogViewerFeed(c, scope, dialogId, opts.sort, opts.dir(), opts.typesParam(), items)
        onOpenViewer(idx)
    }

    HyperPage(
        title = if (selecting) "已选 ${selectedIds.size} 项" else pageTitle,
        compactTopBar = true,
        onBack = if (selecting) {
            { selecting = false; selectedIds = emptySet() }
        } else onBack,
        actions = {
            if (selecting) {
                if (selectedIds.isNotEmpty()) {
                    GlassToolbarIconButton(
                        icon = Icons.Rounded.DeleteOutline,
                        description = "移入回收区",
                        onClick = { confirmDelete = true },
                    )
                }
                GlassToolbarIconButton(
                    icon = Icons.Rounded.Close,
                    description = "取消多选",
                    onClick = { selecting = false; selectedIds = emptySet() },
                )
            } else {
                GlassToolbarIconButton(
                    icon = Icons.Rounded.Search,
                    description = "文件夹内搜索",
                    onClick = { onOpenSearch(dialogId, pageTitle) },
                )
                GlassToolbarIconButton(
                    icon = Icons.Rounded.History,
                    description = "浏览历史",
                    onClick = { historySheetOpen = true },
                )
                GlassToolbarIconButton(
                    icon = Icons.Rounded.Tune,
                    description = "视图与排序",
                    onClick = { optionsSheetOpen = true },
                )
            }
        },
        header = {
            // 紧凑类型筛选 + 视图模式 + 排序方向条
            Row(
                Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val activeTypeKey = if (opts.types.size >= 3) "all" else opts.types.firstOrNull() ?: "all"
                TYPE_FILTERS.forEach { (k, label) ->
                    HyperFilterPill(
                        label = label,
                        selected = activeTypeKey == k,
                        onClick = {
                            val nextTypes = if (k == "all") listOf("photo", "video", "gif") else listOf(k)
                            if (nextTypes != opts.types) {
                                val nextOpts = opts.copy(types = nextTypes)
                                opts = nextOpts
                                scope.launch { reload(null, 0, nextOpts) }
                            }
                        },
                    )
                }
                Spacer(Modifier.width(4.dp))
                val modeIcon = when (opts.mode) {
                    1 -> Icons.Rounded.GridView
                    2 -> Icons.Rounded.ViewAgenda
                    else -> Icons.Rounded.ViewStream
                }
                val modeLabel = when (opts.mode) {
                    1 -> "网格 ${opts.columns}列"
                    2 -> "瀑布流"
                    else -> "时间线"
                }
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(scheme.surfaceContainer)
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            opts = opts.copy(mode = (opts.mode + 1) % 3)
                            persistView(now = true)
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Image(
                            androidx.compose.ui.graphics.vector.rememberVectorPainter(modeIcon),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            colorFilter = ColorFilter.tint(scheme.onSurface),
                        )
                        Text(modeLabel, style = MiuixTheme.textStyles.footnote1, color = scheme.onSurface)
                    }
                }
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(scheme.surfaceContainer)
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            val anchor = topVisibleItem()
                            val nextOpts = opts.copy(asc = !opts.asc)
                            opts = nextOpts
                            scope.launch { reload(anchor?.first, anchor?.second ?: 0, nextOpts) }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Image(
                            androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Rounded.SwapVert),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            colorFilter = ColorFilter.tint(scheme.onSurface),
                        )
                        Text(if (opts.asc) "升序" else "降序", style = MiuixTheme.textStyles.footnote1, color = scheme.onSurface)
                    }
                }
            }
        },
    ) { padding, scroll ->
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val canDelete = !c.isLocal && c.api.caps.phoneDelete

        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection),
                contentPadding = PaddingValues(
                    start = if (opts.mode == 0) 12.dp else settings.gridSpacing.dp.coerceAtLeast(2.dp),
                    end = if (opts.mode == 0) 12.dp else settings.gridSpacing.dp.coerceAtLeast(2.dp),
                    top = padding.calculateTopPadding() + 6.dp,
                    bottom = navBottom + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(
                    when (opts.mode) {
                        0 -> settings.chatSpacing.dp.coerceAtLeast(4.dp)
                        else -> settings.gridSpacing.dp.coerceAtLeast(1.dp)
                    },
                ),
            ) {
                if (edgeBusy == "prev") {
                    item("loading_prev") {
                        Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = scheme.primary)
                        }
                    }
                }

                if (items.isEmpty()) {
                    item("state") {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 24.dp)) {
                            if (loading && error == null) {
                                SeamlessCard(Modifier.fillMaxWidth(), insideMargin = PaddingValues(32.dp)) {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(Modifier.size(28.dp), color = scheme.primary)
                                    }
                                }
                            } else {
                                HyperStateCard(
                                    message = error ?: "当前筛选下没有媒体文件",
                                    actionLabel = if (error != null) "重试" else "重置筛选",
                                    onAction = {
                                        if (error != null) scope.launch { reload(null, 0, opts) }
                                        else {
                                            val reset = opts.copy(types = listOf("photo", "video", "gif"))
                                            opts = reset
                                            scope.launch { reload(null, 0, reset) }
                                        }
                                    },
                                    isError = error != null,
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = rows,
                        key = { row ->
                            when (row) {
                                is DayHeader -> "day:${row.key}"
                                is Item -> row.id
                                is GridRowItem -> row.key
                                is MasonryAllItem -> row.key
                                else -> row.hashCode()
                            }
                        },
                    ) { row ->
                        when (row) {
                            is DayHeader -> {
                                Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                    Box(
                                        Modifier.clip(RoundedCornerShape(50))
                                            .background(scheme.surfaceContainer)
                                            .padding(horizontal = 12.dp, vertical = 4.dp),
                                    ) {
                                        Text(row.label, style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary)
                                    }
                                }
                            }
                            is Item -> {
                                val widthFrac = (settings.bubbleWidth.coerceIn(55, 100) / 100f)
                                val ratio = (row.aspect ?: (4f / 3f)).coerceIn(0.45f, 2.4f)
                                BoxWithConstraints(Modifier.fillMaxWidth()) {
                                    Column(
                                        Modifier.fillMaxWidth(widthFrac),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        CommonMediaTile(
                                            item = row,
                                            api = c.api,
                                            aspectRatio = ratio,
                                            corner = 16.dp,
                                            loadEnabled = loadEnabled,
                                            showName = settings.showVideoName,
                                            selecting = selecting,
                                            selected = row.id in selectedIds,
                                            onClick = {
                                                if (selecting) {
                                                    selectedIds = if (row.id in selectedIds) selectedIds - row.id else selectedIds + row.id
                                                } else openItemViewer(row)
                                            },
                                            onLongClick = if (canDelete) {
                                                {
                                                    selecting = true
                                                    selectedIds = selectedIds + row.id
                                                }
                                            } else null,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Row(
                                            Modifier.padding(horizontal = 6.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                row.name,
                                                style = MiuixTheme.textStyles.footnote1,
                                                color = scheme.onSurfaceVariantSummary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (row.size > 0) {
                                                Text(
                                                    formatSize(row.size),
                                                    style = MiuixTheme.textStyles.footnote1,
                                                    color = scheme.onSurfaceVariantSummary.copy(alpha = 0.7f),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            is GridRowItem -> {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(settings.gridSpacing.dp.coerceAtLeast(1.dp)),
                                ) {
                                    for (i in 0 until opts.columns) {
                                        val it = row.items.getOrNull(i)
                                        if (it != null) {
                                            CommonMediaTile(
                                                item = it,
                                                api = c.api,
                                                aspectRatio = 1f,
                                                corner = 8.dp,
                                                loadEnabled = loadEnabled,
                                                showName = settings.showVideoName,
                                                selecting = selecting,
                                                selected = it.id in selectedIds,
                                                onClick = {
                                                    if (selecting) {
                                                        selectedIds = if (it.id in selectedIds) selectedIds - it.id else selectedIds + it.id
                                                    } else openItemViewer(it)
                                                },
                                                onLongClick = if (canDelete) {
                                                    {
                                                        selecting = true
                                                        selectedIds = selectedIds + it.id
                                                    }
                                                } else null,
                                                modifier = Modifier.weight(1f),
                                            )
                                        } else {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                            is MasonryAllItem -> {
                                HyperMasonryRow(
                                    items = row.items,
                                    cols = opts.columns.coerceIn(2, 4),
                                    api = c.api,
                                    spacing = settings.gridSpacing.dp.coerceAtLeast(4.dp),
                                    loadEnabled = loadEnabled,
                                    showName = settings.showVideoName,
                                    selecting = selecting,
                                    selectedIds = selectedIds,
                                    onItemClick = { it ->
                                        if (selecting) {
                                            selectedIds = if (it.id in selectedIds) selectedIds - it.id else selectedIds + it.id
                                        } else openItemViewer(it)
                                    },
                                    onItemLongClick = if (canDelete) {
                                        { it ->
                                            selecting = true
                                            selectedIds = selectedIds + it.id
                                        }
                                    } else null,
                                )
                            }
                        }
                    }
                }

                if (edgeBusy == "next") {
                    item("loading_next") {
                        Box(Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = scheme.primary)
                        }
                    }
                }
            }
        }
    }

    // 视图与排序设置面板
    HyperGlassBottomSheet(
        show = optionsSheetOpen,
        title = "视图、排序与日期跳转",
        subtitle = if (total > 0) "共 $total 项" else null,
        onDismissRequest = { optionsSheetOpen = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("排序方式", style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SORT_OPTIONS.forEach { (k, label) ->
                    val on = opts.sort == k
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (on) scheme.primary else scheme.surfaceVariant)
                            .clickable {
                                val nextAsc = k == "name" || k == "type"
                                val nextOpts = opts.copy(sort = k, asc = nextAsc)
                                opts = nextOpts
                                optionsSheetOpen = false
                                scope.launch { reload(null, 0, nextOpts) }
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, style = MiuixTheme.textStyles.footnote1, fontWeight = FontWeight.Medium, color = if (on) scheme.onPrimary else scheme.onSurface)
                    }
                }
            }
            if (opts.mode != 0) {
                Text("网格列数", style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (2..6).forEach { col ->
                        val on = opts.columns == col
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .background(if (on) scheme.primary else scheme.surfaceVariant)
                                .clickable {
                                    opts = opts.copy(columns = col)
                                    persistView(now = true)
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${col}列", style = MiuixTheme.textStyles.footnote1, fontWeight = FontWeight.Medium, color = if (on) scheme.onPrimary else scheme.onSurface)
                        }
                    }
                }
            }
            if (opts.sort == "taken") {
                HyperButton(
                    text = "按日期跳转",
                    onClick = { optionsSheetOpen = false; dateDialogOpen = true },
                    primary = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (!c.isLocal && c.api.caps.phoneDelete) {
                HyperButton(
                    text = "多选管理（移入回收区）",
                    onClick = { optionsSheetOpen = false; selecting = true },
                    primary = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    // 浏览历史面板
    FolderHistorySheet(
        open = historySheetOpen,
        onDismiss = { historySheetOpen = false },
        c = c,
        dialogId = dialogId,
        snapshot = ::currentDialogView,
        onRestore = { v ->
            val mode = if (!v.grid) 0 else if (v.feed) 2 else 1
            val nextOpts = FolderOpts(
                sort = v.sort,
                asc = if (v.grid) v.ascGrid else v.ascChat,
                mode = mode,
                types = v.types.ifEmpty { listOf("photo", "video", "gif") },
                columns = v.columns.coerceIn(2, 6),
            )
            opts = nextOpts
            scope.launch { reload(v.itemId, v.offsetPx, nextOpts) }
        },
    )

    // 按日期跳转弹窗
    HyperGlassDialog(
        show = dateDialogOpen,
        title = "按日期跳转",
        summary = "输入目标日期 (YYYY-MM-DD)，将定位到最接近该日期的条目",
        onDismissRequest = { dateDialogOpen = false },
    ) {
        TextField(
            value = dateInput,
            onValueChange = { dateInput = it },
            label = "日期 (例如 2026-08-15)",
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HyperButton("取消", { dateDialogOpen = false }, primary = false, modifier = Modifier.weight(1f))
            HyperButton(
                "跳转",
                {
                    val d = dateInput.trim()
                    if (Regex("""\d{4}-\d{2}-\d{2}""").matches(d)) {
                        dateDialogOpen = false
                        scope.launch { reload(null, 0, opts, aroundDate = d) }
                    } else {
                        Toast.makeText(ctx, "请按 YYYY-MM-DD 格式输入日期", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
    }

    // 多选删除确认弹窗
    HyperGlassDialog(
        show = confirmDelete,
        title = "移入回收区？",
        summary = "选中的 ${selectedIds.size} 个文件将被服务端移入回收区，可在电脑端管理程序里还原。",
        onDismissRequest = { if (!deleting) confirmDelete = false },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HyperButton("取消", { confirmDelete = false }, primary = false, enabled = !deleting, modifier = Modifier.weight(1f))
            HyperButton(
                "确定删除",
                {
                    val ids = selectedIds.toList()
                    deleting = true
                    scope.launch {
                        try {
                            val r = c.api.deleteMedia(ids)
                            val deleted = r["ids"]?.jsonArray?.map { it.jsonPrimitive.content } ?: ids
                            HyperMediaEvents.notify(deleted)
                            Toast.makeText(ctx, "已移入回收区（${deleted.size} 个）", Toast.LENGTH_SHORT).show()
                            selecting = false
                            selectedIds = emptySet()
                            confirmDelete = false
                        } catch (e: Exception) {
                            Toast.makeText(ctx, friendlyError(e), Toast.LENGTH_LONG).show()
                        } finally {
                            deleting = false
                        }
                    }
                },
                danger = true,
                busy = deleting,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun FolderHistorySheet(
    open: Boolean,
    onDismiss: () -> Unit,
    c: AppContainer,
    dialogId: String,
    snapshot: () -> DialogView,
    onRestore: (DialogView) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MiuixTheme.colorScheme
    var result by remember { mutableStateOf<BrowseHistoryResult?>(null) }
    var loading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun load() {
        loading = true; error = null
        scope.launch {
            try {
                result = if (c.isLocal) BrowseHistoryResult(c.viewState.history(dialogId)) else c.api.browseHistory(dialogId)
            } catch (e: Exception) {
                error = friendlyError(e)
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(open, dialogId) {
        if (open) load()
    }

    HyperGlassBottomSheet(
        show = open,
        title = "浏览历史",
        subtitle = "自动或手动保存的浏览位置，点击回到当时排序与视图",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HyperButton(
                text = "保存当前位置",
                busy = busy,
                onClick = {
                    val v = snapshot()
                    if (v.itemId == null) return@HyperButton
                    busy = true
                    scope.launch {
                        try {
                            if (c.isLocal) c.viewState.checkpoint(dialogId, v, manual = true)
                            else c.api.saveBrowseHistory(dialogId, v)
                            Toast.makeText(ctx, "已保存当前位置", Toast.LENGTH_SHORT).show()
                            load()
                        } catch (e: Exception) {
                            Toast.makeText(ctx, friendlyError(e), Toast.LENGTH_SHORT).show()
                        } finally {
                            busy = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (loading) {
                Box(Modifier.fillMaxWidth().padding(18.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(22.dp), color = scheme.primary)
                }
            } else if (error != null) {
                Text(error.orEmpty(), style = MiuixTheme.textStyles.body2, color = Color(0xFFE53935))
            } else {
                val entries = result?.entries.orEmpty()
                if (entries.isEmpty()) {
                    Text(
                        "还没有浏览历史记录",
                        style = MiuixTheme.textStyles.body2,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    entries.take(15).forEach { entry ->
                        HistoryEntryRow(entry, onClick = {
                            scope.launch {
                                try {
                                    val dv = entry.view
                                    val r = c.api.history(
                                        dialogId, dv.sort, if (dv.ascGrid) "asc" else "desc",
                                        dv.types.ifEmpty { listOf("photo", "video", "gif") }.joinToString(","),
                                        cursor = null, limit = 3, around = dv.itemId,
                                    )
                                    if (r.items.none { it.id == dv.itemId }) {
                                        Toast.makeText(ctx, "文件已删除、移动或不在筛选范围内", Toast.LENGTH_SHORT).show()
                                    } else {
                                        onDismiss()
                                        onRestore(dv)
                                    }
                                } catch (e: Exception) {
                                    Toast.makeText(ctx, friendlyError(e), Toast.LENGTH_SHORT).show()
                                }
                            }
                        }, onDelete = {
                            scope.launch {
                                runCatching {
                                    if (c.isLocal) c.viewState.deleteHistory(dialogId, entry.savedAt)
                                    else c.api.deleteBrowseHistory(dialogId, entry.savedAt)
                                }
                                load()
                            }
                        })
                    }
                    HyperButton(
                        text = "清除全部历史",
                        danger = true,
                        primary = false,
                        onClick = {
                            scope.launch {
                                runCatching {
                                    if (c.isLocal) c.viewState.deleteHistory(dialogId, null)
                                    else c.api.deleteBrowseHistory(dialogId, null)
                                }
                                load()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryEntryRow(
    entry: BrowseCheckpoint,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val view = entry.view
    val timeStr = remember(entry.savedAt) {
        OffsetDateTime.ofInstant(Instant.ofEpochMilli(entry.savedAt), ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("MM/dd HH:mm"))
    }
    val modeLabel = if (!view.grid) "时间线" else if (view.feed) "瀑布流" else "网格"
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.7f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(view.itemName.ifEmpty { "(未知文件)" }, style = MiuixTheme.textStyles.body1, fontWeight = FontWeight.Medium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "$timeStr · $modeLabel · ${view.device.ifEmpty { "本机" }}",
                style = MiuixTheme.textStyles.footnote1,
                color = scheme.onSurfaceVariantSummary,
                maxLines = 1,
            )
        }
        Image(
            androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Rounded.DeleteOutline),
            contentDescription = "删除历史",
            modifier = Modifier.size(20.dp).clickable(onClick = onDelete),
            colorFilter = ColorFilter.tint(Color(0xFFE53935)),
        )
    }
}

private class DayHeader(val key: String, val label: String)
private class GridRowItem(val key: String, val items: List<Item>)
private class MasonryAllItem(val key: String, val items: List<Item>)

private fun dayKeyOf(it: Item): String {
    val raw = it.takenAt.ifEmpty { it.modifiedAt.ifEmpty { it.createdAt } }
    if (raw.length < 10) return ""
    return runCatching {
        OffsetDateTime.parse(raw).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate().toString()
    }.getOrElse { raw.take(10) }
}

private fun formatDayLabel(day: String): String = runCatching {
    val d = LocalDate.parse(day)
    val today = LocalDate.now()
    when (d) {
        today -> "今天"
        today.minusDays(1) -> "昨天"
        else -> if (d.year == today.year) "${d.monthValue}月${d.dayOfMonth}日" else "${d.year}年${d.monthValue}月${d.dayOfMonth}日"
    }
}.getOrDefault(day)
