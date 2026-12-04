package com.localtg.ui.hyper

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.localtg.AppContainer
import com.localtg.data.Dialog
import com.localtg.data.Item
import com.localtg.data.friendlyError
import com.localtg.ui.tg.toItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val SEARCH_TYPES = listOf(
    "all" to ("全部" to "photo,video,gif"),
    "photo" to ("照片" to "photo,gif"),
    "video" to ("视频" to "video"),
)

/**
 * 原生 Compose 搜索页:
 *  - 文件夹内搜索(`dialogId != null`):点结果回到文件夹定位该项，长按直接打开查看器；
 *  - 全局搜索:同时匹配文件夹名/路径 + 服务器文件名防抖搜索 + 最近 8 条搜索历史。
 */
@Composable
fun SearchScreen(
    c: AppContainer,
    dialogId: String? = null,
    dialogTitle: String? = null,
    onBack: () -> Unit,
    onOpenDialog: (Dialog) -> Unit,
    onLocateInDialog: (dialogId: String, itemId: String) -> Unit,
    onOpenViewer: (Int) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by c.settings.state.collectAsState()
    val scheme = MiuixTheme.colorScheme

    var query by rememberSaveable { mutableStateOf("") }
    var typeKey by rememberSaveable { mutableStateOf("all") }
    var items by remember { mutableStateOf<List<Item>>(emptyList()) }
    var nextCursor by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var searched by remember { mutableStateOf("") }
    var gen by remember { mutableIntStateOf(0) }

    val historyPrefs = remember(ctx) { ctx.getSharedPreferences("hyper_search_history", Context.MODE_PRIVATE) }
    var history by remember {
        mutableStateOf(historyPrefs.getString("items", "")?.split('\n')?.filter { it.isNotBlank() }.orEmpty())
    }

    fun recordHistory(term: String) {
        val clean = term.trim()
        if (clean.isEmpty()) return
        val next = (listOf(clean) + history.filter { it != clean }).take(8)
        history = next
        historyPrefs.edit().putString("items", next.joinToString("\n")).apply()
    }

    val typesParam = SEARCH_TYPES.first { it.first == typeKey }.second.second

    val matchedDialogs = remember(query, dialogId, c.dialogCache.size) {
        if (dialogId != null || query.isBlank()) emptyList()
        else {
            val q = query.trim().lowercase()
            c.dialogCache.values.filter { it.title.lowercase().contains(q) || it.pathDisplay.lowercase().contains(q) }.take(12)
        }
    }

    suspend fun search(text: String, cursor: String?) {
        val clean = text.trim()
        val my = if (cursor == null) ++gen else gen
        if (clean.isEmpty()) {
            items = emptyList(); nextCursor = null; searched = ""; loading = false; error = null
            return
        }
        loading = true; error = null
        try {
            val r = c.api.search(clean, typesParam, cursor, 60, dialogId)
            if (my != gen) return
            items = if (cursor == null) r.items else items + r.items
            nextCursor = r.nextCursor
            searched = clean
            if (cursor == null && r.items.isNotEmpty()) recordHistory(clean)
        } catch (e: Exception) {
            if (my == gen) error = friendlyError(e)
        } finally {
            if (my == gen) loading = false
        }
    }

    LaunchedEffect(query, typeKey) {
        delay(280)
        search(query, null)
    }

    LaunchedEffect(Unit) {
        HyperMediaEvents.deletedIds.collect { ids ->
            val gone = ids.toHashSet()
            items = items.filterNot { it.id in gone }
        }
    }

    val listState = rememberLazyListState()
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            nextCursor != null && info.totalItemsCount > 0 && last >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(nearEnd) {
        val cursor = nextCursor
        if (nearEnd && cursor != null && !loading) search(searched, cursor)
    }

    fun openViewer(item: Item) {
        val idx = items.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        c.viewerFeed = buildSearchViewerFeed(c, searched, typesParam, dialogId, nextCursor, items)
        onOpenViewer(idx)
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    HyperPage(
        title = if (dialogId != null) "在「${dialogTitle ?: "文件夹"}」中搜索" else "搜索",
        compactTopBar = true,
        onBack = onBack,
        header = {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    label = if (dialogId != null) "按文件名搜索" else "搜索文件名或文件夹",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SEARCH_TYPES.forEach { (k, pair) ->
                        HyperFilterPill(
                            label = pair.first,
                            selected = typeKey == k,
                            onClick = { typeKey = k },
                        )
                    }
                }
            }
        },
    ) { padding, scroll ->
        val cols = settings.defaultColumns.coerceIn(2, 4)
        val spacing = settings.gridSpacing.dp.coerceAtLeast(2.dp)

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().imePadding().nestedScroll(scroll.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = navBottom + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (query.isBlank() && history.isNotEmpty()) {
                item("history") {
                    SeamlessCard(Modifier.fillMaxWidth(), insideMargin = PaddingValues(14.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("最近搜索", style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary, modifier = Modifier.weight(1f))
                                Text(
                                    "清空",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = scheme.primary,
                                    modifier = Modifier.clickable {
                                        history = emptyList()
                                        historyPrefs.edit().remove("items").apply()
                                    },
                                )
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(history, key = { it }) { term ->
                                    HyperFilterPill(label = term, selected = false, onClick = { query = term })
                                }
                            }
                        }
                    }
                }
            }

            if (matchedDialogs.isNotEmpty()) {
                item("dialogs") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("匹配的文件夹 (${matchedDialogs.size})", style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(matchedDialogs, key = { it.id }) { dlg ->
                                SeamlessOrigin(onClick = {
                                    recordHistory(query)
                                    onOpenDialog(dlg)
                                }) { trigger ->
                                    SeamlessCard(
                                        Modifier.width(196.dp),
                                        cornerRadius = 18.dp,
                                        insideMargin = PaddingValues(10.dp),
                                        onClick = trigger,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Box(
                                                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(scheme.surfaceVariant),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                val cover = if (settings.avatarCover) dlg.last?.toItem(dlg.id) else null
                                                if (cover != null) {
                                                    val url = if (cover.isVideo) c.api.posterUrl(cover.id) else c.api.imageUrl(cover, 240)
                                                    AsyncImage(
                                                        model = ImageRequest.Builder(ctx).data(url).build(),
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize(),
                                                    )
                                                } else {
                                                    Image(
                                                        androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Rounded.Folder),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp),
                                                        colorFilter = ColorFilter.tint(scheme.onSurfaceVariantSummary),
                                                    )
                                                }
                                            }
                                            Column(Modifier.weight(1f)) {
                                                Text(dlg.title, style = MiuixTheme.textStyles.body2, fontWeight = FontWeight.SemiBold, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${dlg.mediaCount} 项", style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (items.isEmpty()) {
                if (loading) {
                    item("loading") {
                        Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(28.dp), color = scheme.primary)
                        }
                    }
                } else if (error != null) {
                    item("err") {
                        HyperStateCard(error.orEmpty(), actionLabel = "重试", onAction = { scope.launch { search(query, null) } }, isError = true)
                    }
                } else if (searched.isNotEmpty() && matchedDialogs.isEmpty()) {
                    item("none") {
                        HyperStateCard("没有找到「$searched」")
                    }
                } else if (query.isBlank()) {
                    item("tip") {
                        HyperStateCard(
                            if (dialogId != null) "输入文件名，点结果回到文件夹定位（长按直接全屏查看）"
                            else "输入文件名或文件夹名的一部分开始搜索",
                        )
                    }
                }
            } else {
                item("count") {
                    Text(
                        if (nextCursor != null) "已显示 ${items.size} 项（向下滚动继续加载）" else "共 ${items.size} 项",
                        style = MiuixTheme.textStyles.footnote1,
                        color = scheme.onSurfaceVariantSummary,
                    )
                }
                val chunked = items.chunked(cols)
                items(chunked.size, key = { "sr:$it:${chunked[it].firstOrNull()?.id}" }) { rIdx ->
                    val row = chunked[rIdx]
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                        for (i in 0 until cols) {
                            val it = row.getOrNull(i)
                            if (it != null) {
                                CommonMediaTile(
                                    item = it,
                                    api = c.api,
                                    corner = 8.dp,
                                    showName = true,
                                    onClick = {
                                        if (dialogId != null) onLocateInDialog(dialogId, it.id)
                                        else openViewer(it)
                                    },
                                    onLongClick = {
                                        if (dialogId != null) openViewer(it)
                                        else onLocateInDialog(it.dialogId, it.id)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                if (loading) {
                    item("more") {
                        Box(Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = scheme.primary)
                        }
                    }
                }
            }
        }
    }
}
