package com.localtg.ui.hyper

import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.kyant.shapes.Capsule
import com.localtg.AppContainer
import com.localtg.data.Api
import com.localtg.data.Dialog
import com.localtg.data.DialogView
import com.localtg.data.Item
import com.localtg.data.friendlyError
import com.localtg.ui.formatDate
import com.localtg.ui.toItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs

private enum class QuickFilter(val label: String) { ALL("全部"), FRESH("有更新"), VIDEO("含视频") }

/**
 * 原生 Compose 首页文件夹列表:
 *  - MIUIX 大标题渐进式毛玻璃顶栏 + 玻璃排序/随机按钮;
 *  - 盘符横向胶囊切换(支持列表区左右滑动手势切换盘符);
 *  - 下拉刷新 + 「继续浏览」横滑进度条 + 「全部 / 有更新 / 含视频」快捷筛选;
 *  - SeamlessCard 列表或 2-4 列封面网格,点击通过一镜到底无缝展开进入详情页;
 *  - 接入 [HomeSearchOverlay] 玻璃搜索浮层。
 */
@Composable
fun FoldersScreen(
    c: AppContainer,
    activeTab: Boolean,
    searchMounted: Boolean,
    searchExpanded: Boolean,
    searchAnchor: Rect,
    onSearchExpandedChange: (Boolean) -> Unit,
    onSearchClosed: () -> Unit,
    onSearchProgress: (Float) -> Unit,
    onOpenDialog: (Dialog) -> Unit,
    onOpenRandom: (String?, String?) -> Unit,
    onOpenViewerItem: (List<Item>, Int, Item) -> Unit,
    onLocateInDialog: (String, String) -> Unit,
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val settings by c.settings.state.collectAsState()
    val session by c.session.session.collectAsState()
    val activeId by c.session.activeId.collectAsState()
    val scheme = MiuixTheme.colorScheme

    var all by remember { mutableStateOf<List<Dialog>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var offline by remember { mutableStateOf(false) }
    var selectedDrive by rememberSaveable { mutableStateOf("all") }
    var quickFilter by rememberSaveable { mutableStateOf(QuickFilter.ALL) }
    var sortSheetOpen by remember { mutableStateOf(false) }
    var recentViews by remember { mutableStateOf<List<Pair<String, DialogView>>>(emptyList()) }
    val progressMap = remember { mutableStateMapOf<String, Pair<Int, Int>>() }

    suspend fun loadDialogs(isRefresh: Boolean = false) {
        if (!isRefresh && all.isEmpty()) loading = true
        error = null
        try {
            val acc = ArrayList<Dialog>()
            var cursor: String? = null
            do {
                val r = c.api.dialogs(group = "all", sort = "last", cursor = cursor, limit = 100) { cached ->
                    if (cursor == null && acc.isEmpty() && all.isEmpty()) all = cached.dialogs
                }
                acc.addAll(r.dialogs)
                all = acc.toList()
                cursor = r.nextCursor
            } while (cursor != null)
            c.dialogCache = acc.associateBy { it.id }
            offline = false
        } catch (e: Exception) {
            error = friendlyError(e)
            if (!c.isLocal) offline = true
        } finally {
            loading = false
            refreshing = false
        }
    }

    LaunchedEffect(activeId, session?.baseUrl) {
        all = emptyList()
        loadDialogs()
    }

    LaunchedEffect(activeTab, activeId) {
        if (activeTab) {
            recentViews = c.viewState.recentViews()
        }
    }

    val viewOf = remember(recentViews) { recentViews.toMap() }
    val labels = remember(all) { all.map { it.rootLabel }.filter { it.isNotEmpty() }.distinct().sorted() }
    LaunchedEffect(labels) {
        if (selectedDrive != "all" && selectedDrive !in labels) selectedDrive = "all"
    }

    val freshCount = remember(all, viewOf) {
        all.count { d ->
            val seen = viewOf[d.id]?.seenTotal ?: 0
            seen > 0 && d.mediaCount > seen
        }
    }

    val shown = remember(all, selectedDrive, settings.dialogMinCount, settings.dialogSort, quickFilter, viewOf) {
        var list = if (selectedDrive == "all") all else all.filter { it.rootLabel == selectedDrive }
        if (settings.dialogMinCount > 0) list = list.filter { it.mediaCount >= settings.dialogMinCount }
        when (quickFilter) {
            QuickFilter.FRESH -> list = list.filter { d ->
                val seen = viewOf[d.id]?.seenTotal ?: 0
                seen > 0 && d.mediaCount > seen
            }
            QuickFilter.VIDEO -> list = list.filter { it.counts.video > 0 }
            QuickFilter.ALL -> {}
        }
        when (settings.dialogSort) {
            "name" -> list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            "path" -> list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.pathDisplay })
            "count" -> list.sortedByDescending { it.mediaCount }
            else -> list
        }
    }

    // 搜索浮层状态
    var searchProgress by remember { mutableFloatStateOf(0f) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchItems by remember { mutableStateOf<List<Item>>(emptyList()) }
    var searchingFiles by remember { mutableStateOf(false) }
    val historyPrefs = remember(ctx) { ctx.getSharedPreferences("hyper_search_history", Context.MODE_PRIVATE) }
    var searchHistory by remember {
        mutableStateOf(
            historyPrefs.getString("items", "")?.split('\n')?.filter { it.isNotBlank() }.orEmpty(),
        )
    }

    fun recordHistory(term: String) {
        val clean = term.trim()
        if (clean.isEmpty()) return
        val next = (listOf(clean) + searchHistory.filter { it != clean }).take(8)
        searchHistory = next
        historyPrefs.edit().putString("items", next.joinToString("\n")).apply()
    }

    LaunchedEffect(searchQuery, searchMounted) {
        if (!searchMounted || searchQuery.isBlank()) {
            searchItems = emptyList()
            searchingFiles = false
            return@LaunchedEffect
        }
        searchingFiles = true
        delay(280)
        try {
            val r = c.api.search(searchQuery.trim(), "photo,video,gif", cursor = null, limit = 60)
            searchItems = r.items
            if (r.items.isNotEmpty()) recordHistory(searchQuery)
        } catch (_: Exception) {
            searchItems = emptyList()
        } finally {
            searchingFiles = false
        }
    }

    val matchedDialogs = remember(searchQuery, all) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else all.filter { it.title.lowercase().contains(q) || it.pathDisplay.lowercase().contains(q) }.take(10)
    }

    val isGrid = settings.homeLayout == "grid"
    val roots = remember(all, selectedDrive) {
        if (selectedDrive == "all") null
        else all.filter { it.rootLabel == selectedDrive }.map { it.rootId }.distinct().joinToString(",").ifEmpty { null }
    }
    val driveOrder = remember(labels) { listOf("all") + labels }
    var swipeAcc by remember { mutableFloatStateOf(0f) }

    HyperPage(
        title = "本地浏览",
        coveredBlur = (3f * searchProgress).dp,
        actions = {
            if (selectedDrive != "all") {
                GlassToolbarIconButton(
                    icon = Icons.Rounded.Casino,
                    description = "随机浏览 $selectedDrive",
                    onClick = { onOpenRandom(selectedDrive, roots) },
                )
            }
            GlassToolbarIconButton(
                icon = Icons.AutoMirrored.Rounded.Sort,
                description = "排序与筛选",
                onClick = { sortSheetOpen = true },
            )
        },
        overlay = {
            if (searchMounted && searchAnchor.width > 0f) {
                HomeSearchOverlay(
                    expanded = searchExpanded,
                    anchorInWindow = searchAnchor,
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    matchedDialogs = matchedDialogs,
                    matchedItems = searchItems,
                    searching = searchingFiles,
                    history = searchHistory,
                    onPickHistory = { searchQuery = it },
                    onClearHistory = {
                        searchHistory = emptyList()
                        historyPrefs.edit().remove("items").apply()
                    },
                    onOpenDialog = { dlg ->
                        recordHistory(searchQuery)
                        onSearchExpandedChange(false)
                        onOpenDialog(dlg)
                    },
                    onOpenItem = { item ->
                        recordHistory(searchQuery)
                        val idx = searchItems.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                        onOpenViewerItem(searchItems, idx, item)
                    },
                    onLocateItem = { item ->
                        onSearchExpandedChange(false)
                        onLocateInDialog(item.dialogId, item.id)
                    },
                    api = c.api,
                    avatarCover = settings.avatarCover,
                    onDismiss = { onSearchExpandedChange(false) },
                    onClosed = {
                        onSearchClosed()
                        searchProgress = 0f
                        searchQuery = ""
                    },
                    onProgress = { searchProgress = it; onSearchProgress(it) },
                )
            }
        },
    ) { padding, scroll ->
        val listState = rememberLazyListState()
        val swipeMod = if (driveOrder.size >= 2) {
            Modifier.pointerInput(driveOrder, selectedDrive) {
                detectHorizontalDragGestures(
                    onDragStart = { swipeAcc = 0f },
                    onDragEnd = {
                        if (abs(swipeAcc) > 110f) {
                            val cur = driveOrder.indexOf(selectedDrive)
                            val next = cur + if (swipeAcc < 0) 1 else -1
                            if (next in driveOrder.indices) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                selectedDrive = driveOrder[next]
                            } else {
                                view.performHapticFeedback(HapticFeedbackConstants.REJECT)
                            }
                        }
                        swipeAcc = 0f
                    },
                    onDragCancel = { swipeAcc = 0f },
                    onHorizontalDrag = { _, dragAmount -> swipeAcc += dragAmount },
                )
            }
        } else Modifier

        PullToRefresh(
            isRefreshing = refreshing,
            onRefresh = {
                refreshing = true
                scope.launch {
                    loadDialogs(isRefresh = true)
                    recentViews = c.viewState.recentViews()
                }
            },
            contentPadding = PaddingValues(top = padding.calculateTopPadding()),
            topAppBarScrollBehavior = scroll,
            modifier = Modifier.fillMaxSize().then(swipeMod),
        ) {
            HyperList(padding, scroll, state = listState, verticalGap = 12.dp) {
                if (offline) {
                    item("offline") {
                        SeamlessCard(Modifier.fillMaxWidth(), insideMargin = PaddingValues(14.dp)) {
                            Text("连接不到服务器，显示的是缓存内容", style = MiuixTheme.textStyles.body2, color = Color(0xFFE53935))
                        }
                    }
                }

                // 盘符横向胶囊切换条
                if (labels.size > 1) {
                    item("drives") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp),
                        ) {
                            items(driveOrder, key = { it }) { drv ->
                                val on = drv == selectedDrive
                                Box(
                                    Modifier.clip(Capsule())
                                        .background(if (on) scheme.primary else scheme.surfaceContainer)
                                        .clickable {
                                            if (!on) {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                selectedDrive = drv
                                            }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        if (drv == "all") "全部" else drv,
                                        style = MiuixTheme.textStyles.body2,
                                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (on) scheme.onPrimary else scheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                        }
                    }
                }

                // 继续浏览横条
                val continueList = if (selectedDrive == "all" && quickFilter == QuickFilter.ALL) {
                    val map = all.associateBy { it.id }
                    recentViews.mapNotNull { (id, v) ->
                        val d = map[id]
                        if (d != null && !v.itemId.isNullOrEmpty()) d to v else null
                    }.take(6)
                } else emptyList()

                if (continueList.isNotEmpty()) {
                    item("continue") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmallTitle("继续浏览", insideMargin = PaddingValues(horizontal = 4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(continueList, key = { it.first.id }) { (dlg, rv) ->
                                    val cacheKey = "${dlg.id}|${rv.itemId}"
                                    LaunchedEffect(cacheKey) {
                                        if (cacheKey !in progressMap && !rv.itemId.isNullOrEmpty()) {
                                            runCatching {
                                                val asc = if (rv.grid) rv.ascGrid else rv.ascChat
                                                val r = c.api.history(
                                                    dlg.id, rv.sort, if (asc) "asc" else "desc",
                                                    rv.types.ifEmpty { listOf("photo", "video", "gif") }.joinToString(","),
                                                    cursor = null, limit = 2, around = rv.itemId,
                                                )
                                                val i = r.items.indexOfFirst { it.id == rv.itemId }
                                                if (i >= 0 && r.total > 0) progressMap[cacheKey] = (r.firstRank + i) to r.total
                                            }
                                        }
                                    }
                                    ContinueCard(
                                        dialog = dlg,
                                        view = rv,
                                        progress = progressMap[cacheKey],
                                        api = c.api,
                                        onClick = { onOpenDialog(dlg) },
                                    )
                                }
                            }
                        }
                    }
                }

                // 快捷筛选条(有更新或正在筛选时出现)
                if (freshCount > 0 || quickFilter != QuickFilter.ALL) {
                    item("quick_filter") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val opts = buildList {
                                add(QuickFilter.ALL to "全部")
                                if (freshCount > 0) add(QuickFilter.FRESH to "有更新 $freshCount")
                                add(QuickFilter.VIDEO to "含视频")
                            }
                            opts.forEach { (qf, title) ->
                                val on = qf == quickFilter
                                Box(
                                    Modifier.clip(Capsule())
                                        .background(if (on) scheme.primary.copy(alpha = 0.16f) else scheme.surfaceContainer)
                                        .clickable {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            quickFilter = qf
                                        }
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                ) {
                                    Text(
                                        title,
                                        style = MiuixTheme.textStyles.footnote1,
                                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (on) scheme.primary else scheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                        }
                    }
                }

                if (shown.isEmpty()) {
                    item("empty") {
                        HyperStateCard(
                            message = when {
                                loading && error == null -> "正在加载媒体库…"
                                error != null -> error.orEmpty()
                                quickFilter != QuickFilter.ALL -> "当前筛选下没有文件夹"
                                else -> "没有可显示的文件夹"
                            },
                            actionLabel = when {
                                error != null -> "重试"
                                quickFilter != QuickFilter.ALL -> "显示全部"
                                else -> null
                            },
                            onAction = {
                                if (quickFilter != QuickFilter.ALL) quickFilter = QuickFilter.ALL
                                else scope.launch { loadDialogs() }
                            },
                            isError = error != null,
                        )
                    }
                } else if (isGrid) {
                    item("grid_head") {
                        SmallTitle("全部文件夹", insideMargin = PaddingValues(horizontal = 4.dp))
                    }
                    val gridRows = shown.chunked(2)
                    items(gridRows.size, key = { "gr:$it" }) { rowIdx ->
                        val pair = gridRows[rowIdx]
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (k in 0 until 2) {
                                val dlg = pair.getOrNull(k)
                                if (dlg != null) {
                                    FolderGridCard(
                                        dialog = dlg,
                                        view = viewOf[dlg.id],
                                        api = c.api,
                                        avatarCover = settings.avatarCover,
                                        showDrive = selectedDrive == "all" && labels.size > 1,
                                        onClick = { onOpenDialog(dlg) },
                                        modifier = Modifier.weight(1f),
                                    )
                                } else Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    item("folders_card") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SmallTitle("全部文件夹 (${shown.size})", insideMargin = PaddingValues(horizontal = 4.dp))
                            SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp)) {
                                shown.forEachIndexed { idx, dlg ->
                                    FolderRowItem(
                                        dialog = dlg,
                                        view = viewOf[dlg.id],
                                        api = c.api,
                                        subtitleMode = settings.dialogSubtitle,
                                        avatarCover = settings.avatarCover,
                                        showDrive = selectedDrive == "all" && labels.size > 1,
                                        showDivider = idx < shown.lastIndex,
                                        onClick = { onOpenDialog(dlg) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    HyperGlassBottomSheet(
        show = sortSheetOpen,
        title = "排序与筛选",
        onDismissRequest = { sortSheetOpen = false },
    ) {
        val sorts = listOf("recent" to "最近更新", "name" to "名称", "path" to "路径", "count" to "数量")
        val mins = listOf(0 to "不隐藏", 5 to "少于 5 项", 10 to "少于 10 项", 30 to "少于 30 项")
        val layouts = listOf("auto" to "列表", "grid" to "封面网格")

        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            OptionChipSection("排序方式", sorts, settings.dialogSort) { k ->
                c.settings.update { copy(dialogSort = k) }
            }
            OptionChipSection("隐藏小文件夹", mins.map { it.first.toString() to it.second }, settings.dialogMinCount.toString()) { k ->
                c.settings.update { copy(dialogMinCount = k.toIntOrNull() ?: 0) }
            }
            OptionChipSection("首页布局", layouts, if (settings.homeLayout == "grid") "grid" else "auto") { k ->
                c.settings.update { copy(homeLayout = k) }
            }
        }
    }
}

@Composable
private fun OptionChipSection(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (id, label) ->
                val on = id == selected
                Box(
                    Modifier.weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) scheme.primary else scheme.surfaceVariant)
                        .clickable { onSelect(id) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (on) scheme.onPrimary else scheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinueCard(
    dialog: Dialog,
    view: DialogView,
    progress: Pair<Int, Int>?,
    api: Api,
    onClick: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    SeamlessOrigin(onClick = onClick) { trigger ->
        Column(
            Modifier.width(172.dp).clickable(onClick = trigger),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val coverItem = remember(dialog.id, view.itemId, view.itemName) {
                val id = view.itemId ?: return@remember null
                val name = view.itemName.ifEmpty { "IMG.jpg" }
                val ext = name.substringAfterLast('.', "jpg").lowercase()
                val type = if (ext in setOf("mp4", "m4v", "mov", "mkv", "webm", "avi", "ts")) "video" else if (ext == "gif") "gif" else "photo"
                Item(id = id, dialogId = dialog.id, name = name, ext = ext, type = type, v = dialog.version)
            }
            Box(
                Modifier.fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(scheme.surfaceContainer),
            ) {
                if (coverItem != null) {
                    val url = if (coverItem.isVideo) api.posterUrl(coverItem) else api.imageUrl(coverItem, 640)
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current).data(url).build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (progress != null && progress.second > 0) {
                    val frac = ((progress.first + 1).toFloat() / progress.second).coerceIn(0.03f, 1f)
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = 0.25f))) {
                        Box(Modifier.fillMaxWidth(frac).height(3.dp).background(scheme.primary))
                    }
                }
            }
            Text(dialog.title, style = MiuixTheme.textStyles.body2, fontWeight = FontWeight.SemiBold, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (progress != null) "看到第 ${progress.first + 1} / ${progress.second} 项" else view.itemName.ifEmpty { "上次位置" },
                style = MiuixTheme.textStyles.footnote1,
                color = scheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FolderRowItem(
    dialog: Dialog,
    view: DialogView?,
    api: Api,
    subtitleMode: String,
    avatarCover: Boolean,
    showDrive: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val seen = view?.itemName?.takeIf { it.isNotEmpty() }
    val total = dialog.mediaCount
    val fresh = view?.seenTotal?.let { if (it > 0 && total > it) total - it else 0 } ?: 0
    val sub = when (subtitleMode) {
        "path" -> dialog.pathDisplay
        "none" -> null
        else -> if (seen != null) "看到 $seen" else compositionText(dialog)
    }

    SeamlessOrigin(onClick = onClick) { trigger ->
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth()
                    .clickable(onClick = trigger)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(scheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    val coverItem = if (avatarCover) dialog.last?.toItem(dialog.id) else null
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
                            modifier = Modifier.size(22.dp),
                            colorFilter = ColorFilter.tint(scheme.onSurfaceVariantSummary),
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(dialog.title, style = MiuixTheme.textStyles.headline1, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (showDrive) {
                            Box(Modifier.clip(RoundedCornerShape(4.dp)).background(scheme.surfaceVariant).padding(horizontal = 5.dp, vertical = 1.dp)) {
                                Text(dialog.rootLabel, fontSize = 10.sp, color = scheme.onSurfaceVariantSummary)
                            }
                        }
                        val t = dialog.last?.takenAt?.let { formatDate(it) }.orEmpty()
                        if (t.isNotEmpty()) Text(t, style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(sub.orEmpty(), style = MiuixTheme.textStyles.body2, color = scheme.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (fresh > 0) {
                            Box(
                                Modifier.clip(CircleShape).background(scheme.primary).padding(horizontal = 7.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(if (fresh > 999) "999+" else "$fresh", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = scheme.onPrimary)
                            }
                        } else if (seen != null) {
                            Text(total.toString(), style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary)
                        }
                    }
                }
                Image(
                    rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    colorFilter = ColorFilter.tint(scheme.onSurfaceVariantSummary.copy(alpha = 0.6f)),
                )
            }
            if (showDivider) HyperDivider()
        }
    }
}

@Composable
private fun FolderGridCard(
    dialog: Dialog,
    view: DialogView?,
    api: Api,
    avatarCover: Boolean,
    showDrive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MiuixTheme.colorScheme
    val seen = view?.itemName?.takeIf { it.isNotEmpty() }
    val total = dialog.mediaCount
    val fresh = view?.seenTotal?.let { if (it > 0 && total > it) total - it else 0 } ?: 0

    SeamlessOrigin(onClick = onClick) { trigger ->
        SeamlessCard(modifier, cornerRadius = 18.dp, insideMargin = PaddingValues(0.dp), onClick = trigger) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).background(scheme.surfaceVariant)) {
                val coverItem = if (avatarCover) dialog.last?.toItem(dialog.id) else null
                if (coverItem != null) {
                    val url = if (coverItem.isVideo) api.posterUrl(coverItem.id) else api.imageUrl(coverItem, 480)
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
                        modifier = Modifier.size(34.dp).align(Alignment.Center),
                        colorFilter = ColorFilter.tint(scheme.onSurfaceVariantSummary),
                    )
                }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.72f))))
                if (showDrive) {
                    Box(Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 7.dp, vertical = 2.dp)) {
                        Text(dialog.rootLabel, fontSize = 10.sp, color = Color.White)
                    }
                }
                if (fresh > 0) {
                    Box(Modifier.align(Alignment.TopEnd).padding(8.dp).clip(CircleShape).background(scheme.primary).padding(horizontal = 7.dp, vertical = 2.dp)) {
                        Text("+$fresh", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = scheme.onPrimary)
                    }
                }
                Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                    Text(dialog.title, style = MiuixTheme.textStyles.headline1, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (seen != null) "看到 $seen" else compositionText(dialog), style = MiuixTheme.textStyles.footnote1, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
                }
            }
        }
    }
}

private fun compositionText(d: Dialog): String {
    val c = d.counts
    val parts = buildList {
        if (c.photo > 0) add("${c.photo} 张照片")
        if (c.video > 0) add("${c.video} 个视频")
        if (c.gif > 0) add("${c.gif} 个动图")
    }
    return if (parts.isEmpty()) "${d.mediaCount} 项" else parts.joinToString(" · ")
}
