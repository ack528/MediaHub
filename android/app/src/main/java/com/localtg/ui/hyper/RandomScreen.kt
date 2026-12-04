package com.localtg.ui.hyper

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.ViewAgenda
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import com.localtg.AppContainer
import com.localtg.data.ApiException
import com.localtg.data.Item
import com.localtg.data.friendlyError
import com.localtg.ui.VideoCache
import com.localtg.ui.preloadThumb
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.random.Random

private const val RANDOM_SLOTS = 12
private val RANDOM_TYPES = listOf(
    0 to ("全部" to "photo,video,gif"),
    1 to ("图片" to "photo,gif"),
    2 to ("视频" to "video"),
)

private fun nextRandomSeed(cur: Long): Long {
    val slot = if (cur <= 0L) -1 else ((cur - 1) % RANDOM_SLOTS).toInt()
    var n = Random.nextInt(RANDOM_SLOTS - if (slot >= 0) 1 else 0)
    if (slot >= 0 && n >= slot) n++
    return (n + 1).toLong()
}

/**
 * 原生 Compose 随机浏览页(对齐 HyperChanger 渐进玻璃顶栏 + 网格/瀑布流一键切换 + 一镜到底查看器)。
 */
@Composable
fun RandomScreen(
    c: AppContainer,
    label: String? = null,
    roots: String? = null,
    asTab: Boolean = true,
    onBack: (() -> Unit)? = null,
    onOpenViewer: (Int) -> Unit,
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val settings by c.settings.state.collectAsState()
    val scheme = MiuixTheme.colorScheme

    val tabIndex = settings.randomType.coerceIn(0, 2)
    val types = RANDOM_TYPES[tabIndex].second.second
    val seed = settings.randomSeed

    var masonry by rememberSaveable { mutableStateOf(false) }
    var items by remember(label, roots) { mutableStateOf<List<Item>>(emptyList()) }
    var loading by remember(label, roots) { mutableStateOf(false) }
    var error by remember(label, roots) { mutableStateOf<String?>(null) }
    var batch by remember(label, roots) { mutableIntStateOf(0) }
    var gen by remember(label, roots) { mutableIntStateOf(0) }

    val listState = rememberLazyListState()
    val imageLoader = remember { SingletonImageLoader.get(ctx) }

    LaunchedEffect(seed) {
        if (seed == 0L) c.settings.update { copy(randomSeed = nextRandomSeed(0)) }
    }

    LaunchedEffect(Unit) {
        HyperMediaEvents.deletedIds.collect { ids ->
            val gone = ids.toHashSet()
            items = items.filterNot { it.id in gone }
        }
    }

    suspend fun loadBatch(replace: Boolean) {
        if (seed == 0L) return
        if (!replace && loading) return
        val my = if (replace) ++gen else gen
        loading = true
        error = null
        try {
            val b = if (replace) 0 else batch
            val r = c.api.random(types = types, limit = 60, roots = roots, seed = seed, batch = b)
            if (my != gen) return
            batch = b + 1
            val known = if (replace) HashSet() else items.mapTo(HashSet()) { it.id }
            val fresh = r.items.filter { known.add(it.id) }
            items = if (replace) fresh else items + fresh
            if (replace) listState.scrollToItem(0)
            fresh.take(24).forEach {
                preloadThumb(ctx, imageLoader, c.api, it, settings.gridThumbWidth)
                VideoCache.preloadShort(ctx, c, it)
            }
        } catch (e: Exception) {
            if (my == gen) {
                error = if (e is ApiException && e.http == 404) "服务端版本太旧，不支持随机浏览，请更新服务端" else friendlyError(e)
            }
        } finally {
            if (my == gen) loading = false
        }
    }

    LaunchedEffect(seed, types, roots) {
        if (seed != 0L) loadBatch(replace = true)
    }

    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            items.isNotEmpty() && info.totalItemsCount > 0 && last >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(nearEnd) {
        if (nearEnd && !loading) loadBatch(replace = false)
    }

    fun openItem(item: Item) {
        val idx = items.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        c.viewerFeed = buildRandomViewerFeed(c, types, roots, seed, batch, items)
        onOpenViewer(idx)
    }

    val bottomSpace = maxOf(
        if (asTab) LocalBottomNavPadding.current else 0.dp,
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
    ) + 16.dp

    HyperPage(
        title = if (label != null) "随机 · $label" else "随机浏览",
        compactTopBar = !asTab,
        onBack = if (asTab) null else onBack,
        actions = {
            GlassToolbarIconButton(
                icon = if (masonry) Icons.Rounded.GridView else Icons.Rounded.ViewAgenda,
                description = if (masonry) "切换网格" else "切换瀑布流",
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    masonry = !masonry
                },
            )
            GlassToolbarIconButton(
                icon = Icons.Rounded.Casino,
                description = "换一批",
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    c.settings.update { copy(randomSeed = nextRandomSeed(seed)) }
                },
            )
        },
        header = {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RANDOM_TYPES.forEach { (idx, pair) ->
                    HyperFilterPill(
                        label = pair.first,
                        selected = tabIndex == idx,
                        onClick = { c.settings.update { copy(randomType = idx) } },
                    )
                }
                Spacer(Modifier.weight(1f))
                if (items.isNotEmpty()) {
                    Text(
                        "已加载 ${items.size} 项",
                        style = MiuixTheme.textStyles.footnote1,
                        color = scheme.onSurfaceVariantSummary,
                    )
                }
            }
        },
    ) { padding, scroll ->
        val cols = settings.defaultColumns.coerceIn(2, 4)
        val spacing = settings.gridSpacing.dp.coerceAtLeast(2.dp)
        val loadEnabled = !(settings.pauseThumbsWhenFast && listState.isScrollInProgress)

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = spacing,
                end = spacing,
                top = padding.calculateTopPadding() + 6.dp,
                bottom = bottomSpace,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            if (items.isEmpty()) {
                item("empty") {
                    Box(Modifier.fillMaxWidth().padding(14.dp)) {
                        if (loading && error == null) {
                            SeamlessCard(Modifier.fillMaxWidth(), insideMargin = PaddingValues(32.dp)) {
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(Modifier.size(28.dp), color = scheme.primary)
                                }
                            }
                        } else {
                            HyperStateCard(
                                message = error ?: "没有可显示的文件",
                                actionLabel = "重试",
                                onAction = { scope.launch { loadBatch(true) } },
                                isError = error != null,
                            )
                        }
                    }
                }
            } else if (masonry) {
                item("masonry") {
                    HyperMasonryRow(
                        items = items,
                        cols = cols.coerceAtMost(3),
                        api = c.api,
                        spacing = spacing.coerceAtLeast(4.dp),
                        loadEnabled = loadEnabled,
                        showName = settings.showVideoName,
                        onItemClick = ::openItem,
                    )
                }
            } else {
                val chunked = items.chunked(cols)
                items(chunked.size, key = { "r:$it:${chunked[it].firstOrNull()?.id}" }) { rIdx ->
                    val row = chunked[rIdx]
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                        for (i in 0 until cols) {
                            val it = row.getOrNull(i)
                            if (it != null) {
                                CommonMediaTile(
                                    item = it,
                                    api = c.api,
                                    corner = 8.dp,
                                    loadEnabled = loadEnabled,
                                    showName = settings.showVideoName,
                                    onClick = { openItem(it) },
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            if (loading && items.isNotEmpty()) {
                item("more") {
                    Box(Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = scheme.primary)
                    }
                }
            }
        }
    }
}
