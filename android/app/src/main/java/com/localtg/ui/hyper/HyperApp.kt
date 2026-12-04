package com.localtg.ui.hyper

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.shapes.RoundedRectangle
import com.localtg.AppContainer
import com.localtg.AppLog
import com.localtg.data.LocalMedia
import com.localtg.ui.ViewerNavHost
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Settings
import top.yukonga.miuix.kmp.blur.layerBackdrop as miuixLayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop as rememberMiuixLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

sealed interface HyperRoute {
    val key: String

    data class FolderDetail(
        val dialogId: String,
        val titleHint: String? = null,
        val focusItemId: String? = null,
        override val key: String = "folder:$dialogId:${focusItemId.orEmpty()}",
    ) : HyperRoute

    data class Random(
        val label: String?,
        val roots: String?,
        override val key: String = "random:${label.orEmpty()}:${roots.orEmpty()}",
    ) : HyperRoute

    data class Search(
        val dialogId: String? = null,
        val dialogTitle: String? = null,
        override val key: String = "search:${dialogId.orEmpty()}",
    ) : HyperRoute

    data class Settings(
        val section: String,
        override val key: String = "settings:$section",
    ) : HyperRoute
}

private data class StackedPage(
    val seq: Int,
    val route: HyperRoute,
    val stackIndex: Int,
    val seamlessEntry: SeamlessEntry?,
)

/**
 * 严格对齐 ColdP/HyperChanger MainActivity.Root:
 *  - 单 Activity 内托管 HyperTheme、ViewerNavHost、OOBE <-> Shell 560ms 模糊滑入转场、崩溃提示弹窗；
 *  - 无 WebView、无多 Activity、无 Material3。
 */
@Composable
fun HyperRoot(c: AppContainer) {
    val ctx = LocalContext.current
    val settings by c.settings.state.collectAsState()
    val loaded by c.session.loaded.collectAsState()
    val session by c.session.session.collectAsState()
    var previewColor by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        if (!c.session.loaded.value) c.session.load()
    }

    var permDeferred by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permDeferred?.complete(LocalMedia.hasPermission(ctx))
        permDeferred = null
    }
    val requestMediaPermission: suspend () -> Boolean = {
        if (LocalMedia.hasPermission(ctx)) true
        else {
            val d = CompletableDeferred<Boolean>()
            permDeferred = d
            permLauncher.launch(LocalMedia.permissions())
            d.await()
        }
    }

    var pendingCrash by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(loaded) {
        if (loaded) {
            val f = AppLog.pendingCrash()
            if (f != null) pendingCrash = f.name to AppLog.crashSummary(f)
        }
    }

    HyperTheme(settings = settings, previewColor = previewColor) {
        val surface = MiuixTheme.colorScheme.surface
        if (!loaded) {
            Box(Modifier.fillMaxSize().background(surface))
            return@HyperTheme
        }

        ViewerNavHost(
            c = c,
            onClosed = { last ->
                val feed = c.viewerFeed
                val ret = last?.let { feed.returnPosition(it) }
                if (ret != null && ret.first != "random") {
                    c.viewerReturn.value = ret
                }
            },
        ) { openViewer ->
            val showOobe = session == null
            AnimatedContent(
                targetState = showOobe,
                transitionSpec = {
                    if (targetState) {
                        (slideInHorizontally(tween(520, easing = FastOutSlowInEasing)) { -it / 3 } +
                            fadeIn(tween(380)) + scaleIn(tween(520), initialScale = 0.975f)) togetherWith
                            (slideOutHorizontally(tween(420, easing = FastOutSlowInEasing)) { it / 7 } +
                                fadeOut(tween(320)) + scaleOut(tween(420), targetScale = 0.985f))
                    } else {
                        (slideInHorizontally(tween(560, easing = FastOutSlowInEasing)) { it / 7 } +
                            fadeIn(tween(420)) + scaleIn(tween(560), initialScale = 0.985f)) togetherWith
                            (slideOutHorizontally(tween(460, easing = FastOutSlowInEasing)) { -it / 3 } +
                                fadeOut(tween(360)) + scaleOut(tween(460), targetScale = 0.975f))
                    }
                },
                label = "oobeRootTransition",
                modifier = Modifier.fillMaxSize().background(surface),
            ) { oobeVisible ->
                val rootBlurRadius by transition.animateFloat(
                    transitionSpec = { tween(560, easing = FastOutSlowInEasing) },
                    label = "oobeRootBlur",
                ) { state ->
                    if (showOobe) {
                        if (state == EnterExitState.PostExit) 14f else 0f
                    } else {
                        if (state == EnterExitState.PreEnter) 14f else 0f
                    }
                }
                Box(Modifier.fillMaxSize().then(if (rootBlurRadius > 0.1f) Modifier.blur(rootBlurRadius.dp) else Modifier)) {
                    if (oobeVisible) {
                        OnboardingScreen(c = c, requestMediaPermission = requestMediaPermission)
                    } else {
                        HyperShell(
                            c = c,
                            openViewer = openViewer,
                            onPreviewColor = { previewColor = it },
                        )
                    }
                }
            }
        }

        val crash = pendingCrash
        HyperGlassDialog(
            show = crash != null,
            title = "上次运行发生异常退出",
            summary = crash?.second?.ifEmpty { "已保存完整崩溃报告 (${crash.first})" },
            onDismissRequest = {
                AppLog.dismissPendingCrash()
                pendingCrash = null
            },
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HyperButton(
                    "忽略",
                    {
                        AppLog.dismissPendingCrash()
                        pendingCrash = null
                    },
                    primary = false,
                    modifier = Modifier.weight(1f),
                )
                HyperButton(
                    "分享日志",
                    {
                        AppLog.dismissPendingCrash()
                        pendingCrash = null
                        AppLog.share(ctx)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * 严格对齐 ColdP/HyperChanger MainActivity.Shell:
 *  - pageStack + closingOverlays + ordinaryClosingIndex (207ms 退场保活);
 *  - 收回途中再次点击同源卡片直接复用飞行中的 SeamlessEntry;
 *  - 底层缩放至 0.91f + 26dp 连续圆角 + 18dp 实时模糊 + 压暗;
 *  - 普通页面支持 3D 动量预测性返回与底层实时解模糊 (12dp -> 4dp, 252ms 收尾);
 *  - 监听 viewerLocate 实现查看器内「在文件夹中定位」原生路由压栈。
 */
@Composable
private fun HyperShell(
    c: AppContainer,
    openViewer: (Int) -> Unit,
    onPreviewColor: (Int?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val settings by c.settings.state.collectAsState()
    val scheme = MiuixTheme.colorScheme
    val seamless = remember { SeamlessNavigationState() }
    val pageStack = remember { mutableStateListOf<StackedPage>() }
    val closingOverlays = remember { mutableStateListOf<StackedPage>() }
    var nextSeq by remember { mutableIntStateOf(1) }
    var ordinaryClosingIndex by remember { mutableIntStateOf(-1) }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var searchMounted by remember { mutableStateOf(false) }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchAnchor by remember { mutableStateOf(Rect.Zero) }
    var searchProgress by remember { mutableFloatStateOf(0f) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }

    val tabs = remember {
        listOf(
            HyperTabSpec("folders", "文件夹", Icons.Rounded.Folder),
            HyperTabSpec("random", "随机", Icons.Rounded.Casino),
            HyperTabSpec("settings", "设置", Icons.Rounded.Settings),
        )
    }

    fun pushRoute(route: HyperRoute) {
        if (ordinaryClosingIndex != -1) return
        val nextIndex = pageStack.size
        val reopen = closingOverlays.lastOrNull { it.stackIndex == nextIndex && it.route.key == route.key }
        if (reopen != null) {
            closingOverlays.remove(reopen)
            seamless.pendingSource?.let { reopen.seamlessEntry?.source = it }
            val reEntry = reopen.seamlessEntry
            if (reEntry != null) {
                seamless.entries[nextIndex] = reEntry
                reEntry.launch(scope)
            }
            pageStack.add(StackedPage(reopen.seq, route, nextIndex, reEntry))
            return
        }
        val created = seamless.createEntry(enabled = settings.sharedViewAnimation)
        if (created != null) {
            seamless.entries[nextIndex] = created
            created.launch(scope)
        }
        pageStack.add(StackedPage(nextSeq++, route, nextIndex, created))
    }

    fun popRoute() {
        if (ordinaryClosingIndex != -1 || pageStack.isEmpty()) return
        val topIndex = pageStack.lastIndex
        val top = pageStack[topIndex]
        val entry = seamless.entries.remove(topIndex) ?: top.seamlessEntry
        if (entry != null) {
            pageStack.removeAt(topIndex)
            closingOverlays.add(top)
            val velocity = if (entry.gesturing) entry.releaseVelocity else 0f
            entry.close(scope, initialVelocity = velocity) { finished ->
                closingOverlays.removeAll { it.seamlessEntry === finished || it.seq == top.seq }
            }
        } else {
            ordinaryClosingIndex = topIndex
            scope.launch {
                try {
                    delay(207)
                    if (pageStack.isNotEmpty()) pageStack.removeAt(pageStack.lastIndex)
                } finally {
                    ordinaryClosingIndex = -1
                }
            }
        }
    }

    // 响应查看器内「在文件夹中定位」
    val locate by c.viewerLocate.collectAsState()
    LaunchedEffect(locate) {
        val target = locate ?: return@LaunchedEffect
        c.viewerLocate.value = null
        pushRoute(HyperRoute.FolderDetail(target.first, focusItemId = target.second))
    }

    val topPage = pageStack.lastOrNull()
    val topSeamlessEntry = topPage?.let { seamless.entries[pageStack.lastIndex] ?: it.seamlessEntry }
    val maxBackProgress = settings.predictiveBackProgress.coerceIn(10, 100) / 100f
    val backState = rememberMomentumPredictiveBack(
        enabled = topPage != null && settings.predictiveBackEnabled && topSeamlessEntry == null && ordinaryClosingIndex == -1,
        maxProgress = maxBackProgress,
        onBack = ::popRoute,
    )
    LaunchedEffect(pageStack.size) {
        if (pageStack.isNotEmpty()) backState.reset()
    }
    BackHandler(
        enabled = topPage != null && (ordinaryClosingIndex != -1 || !settings.predictiveBackEnabled),
        onBack = ::popRoute,
    )
    SeamlessPredictiveBack(
        entry = topSeamlessEntry,
        enabled = topPage != null && settings.predictiveBackEnabled && ordinaryClosingIndex == -1,
        maxProgress = maxBackProgress,
        onBack = ::popRoute,
    )
    BackHandler(enabled = pageStack.isEmpty() && selectedTab != 0 && !searchMounted) {
        selectedTab = 0
    }

    val navStyle = HyperNavStyle.from(settings.navStyle)
    val labelMode = HyperNavLabelMode.from(settings.navLabelMode)
    val docked = navStyle == HyperNavStyle.HYPER_OS || navStyle == HyperNavStyle.COLOR_OS
    val bottomPad = if (docked) 66.dp else 88.dp

    val tabBackdrop = rememberLayerBackdrop()
    val tabMiuixBackdrop = rememberMiuixLayerBackdrop {
        drawRect(scheme.surface)
        drawContent()
    }

    val rootSeamlessProgress = maxOf(
        pageStack.firstOrNull()?.seamlessEntry?.progress?.value ?: 0f,
        closingOverlays.filter { it.stackIndex == 0 }.maxOfOrNull { it.seamlessEntry?.progress?.value ?: 0f } ?: 0f,
    ).coerceIn(0f, 1f)
    val hasRootSeamless = pageStack.firstOrNull()?.seamlessEntry != null || closingOverlays.any { it.stackIndex == 0 }
    val gestureBlur = 12f - 8f * (backState.gestureProgress / maxBackProgress).coerceIn(0f, 1f)
    val revealingBase = topPage == null || ordinaryClosingIndex == 0
    val ordinaryBaseCoveredBlur by animateFloatAsState(
        targetValue = when {
            revealingBase -> 0f
            backState.isSwiping && pageStack.size == 1 -> gestureBlur
            else -> 12f
        },
        animationSpec = when {
            revealingBase -> tween(252, easing = FastOutSlowInEasing)
            backState.isSwiping && pageStack.size == 1 -> snap()
            else -> tween(252, easing = FastOutSlowInEasing)
        },
        label = "basePageCoveredBlur",
    )
    val isDarkSurface = scheme.surface.luminance() < 0.5f
    val baseCoveredBlur = if (hasRootSeamless) 18f * rootSeamlessProgress else ordinaryBaseCoveredBlur
    val baseScale = if (hasRootSeamless) 1f - 0.09f * rootSeamlessProgress else 1f
    val baseCorner = if (hasRootSeamless) (26f * rootSeamlessProgress).dp else 0.dp
    val rootBackdropColor = if (isDarkSurface) Color.Black else Color(0xFFE8E8ED)

    CompositionLocalProvider(
        LocalSeamlessNavigation provides seamless,
        LocalSeamlessLevel provides 0,
        LocalBottomNavPadding provides bottomPad,
    ) {
        seamless.setLevelScale(0, baseScale)
        Box(
            Modifier.fillMaxSize()
                .background(if (hasRootSeamless && rootSeamlessProgress > 0.005f) rootBackdropColor else scheme.surface)
                .onSizeChanged { rootSize = it }
                .onGloballyPositioned { seamless.rootCoordinates = it },
        ) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        scaleX = baseScale
                        scaleY = baseScale
                    }
                    .then(if (baseCorner > 0.5.dp) Modifier.clip(RoundedRectangle(baseCorner)) else Modifier)
                    .then(if (baseCoveredBlur > 0.05f) Modifier.blur(baseCoveredBlur.dp) else Modifier),
            ) {
                Box(
                    Modifier.fillMaxSize()
                        .layerBackdrop(tabBackdrop)
                        .miuixLayerBackdrop(tabMiuixBackdrop),
                ) {
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            val dir = if (targetState >= initialState) 1 else -1
                            (slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { dir * it / 7 } +
                                fadeIn(tween(210)) + scaleIn(tween(280), initialScale = 0.985f)) togetherWith
                                (slideOutHorizontally(tween(230, easing = FastOutSlowInEasing)) { -dir * it / 3 } +
                                    fadeOut(tween(180)) + scaleOut(tween(230), targetScale = 0.975f))
                        },
                        label = "mainTabNavigation",
                        modifier = Modifier.fillMaxSize().background(scheme.surface),
                    ) { currentTab ->
                        val tabBlurRadius by transition.animateFloat(
                            transitionSpec = { tween(280, easing = FastOutSlowInEasing) },
                            label = "mainTabBlur",
                        ) { state -> if (state == EnterExitState.Visible) 0f else 12f }
                        Box(Modifier.fillMaxSize().then(if (tabBlurRadius > 0.1f) Modifier.blur(tabBlurRadius.dp) else Modifier)) {
                            when (currentTab) {
                                0 -> FoldersScreen(
                                    c = c,
                                    activeTab = selectedTab == 0 && pageStack.isEmpty(),
                                    searchMounted = searchMounted,
                                    searchExpanded = searchExpanded,
                                    searchAnchor = searchAnchor,
                                    onSearchExpandedChange = { searchExpanded = it },
                                    onSearchClosed = { searchMounted = false },
                                    onSearchProgress = { searchProgress = it },
                                    onOpenDialog = { dlg -> pushRoute(HyperRoute.FolderDetail(dlg.id, dlg.title)) },
                                    onOpenRandom = { lbl, roots -> pushRoute(HyperRoute.Random(lbl, roots)) },
                                    onOpenViewerItem = { items, idx, _ ->
                                        c.viewerFeed = buildSearchViewerFeed(c, "", "photo,video,gif", null, null, items)
                                        openViewer(idx)
                                    },
                                    onLocateInDialog = { dlgId, itemId ->
                                        pushRoute(HyperRoute.FolderDetail(dlgId, focusItemId = itemId))
                                    },
                                )
                                1 -> RandomScreen(
                                    c = c,
                                    asTab = true,
                                    onOpenViewer = openViewer,
                                )
                                else -> SettingsHome(
                                    c = c,
                                    onOpenSection = { section -> pushRoute(HyperRoute.Settings(section)) },
                                )
                            }
                        }
                    }
                }

                CompositionLocalProvider(LocalHyperMiuixBackdrop provides tabMiuixBackdrop) {
                    Box(Modifier.align(Alignment.BottomCenter)) {
                        HyperBottomBar(
                            tabs = tabs,
                            selectedIndex = selectedTab,
                            onSelect = { idx -> selectedTab = idx },
                            navStyle = navStyle,
                            labelMode = labelMode,
                            backdrop = tabBackdrop,
                            showSearchButton = selectedTab == 0,
                            onSearch = {
                                searchMounted = true
                                searchExpanded = true
                            },
                            onSearchPositioned = { rect -> searchAnchor = rect },
                            searchMounted = searchMounted,
                            searchProgress = searchProgress,
                        )
                    }
                }
            }

            // 仅渲染栈顶与次顶页面(保活滚动位置)及正在收回的一镜到底页面
            val topIdx = pageStack.lastIndex
            val visibleStack = remember(pageStack.toList(), closingOverlays.toList()) {
                val active = pageStack.filterIndexed { i, _ -> i >= topIdx - 1 }
                (active + closingOverlays).distinctBy { it.seq }
            }
            visibleStack.forEach { stacked ->
                key(stacked.seq) {
                    val stackPos = pageStack.indexOfFirst { it.seq == stacked.seq }
                    val isTop = stackPos == topIdx && stacked.seq !in closingOverlays.map { it.seq }
                    val isCovered = stackPos in 0 until topIdx
                    val coveringEntry = if (isCovered) pageStack.lastOrNull()?.seamlessEntry else null
                    val cScale = when {
                        coveringEntry != null -> 1f - 0.09f * coveringEntry.progress.value
                        isCovered -> 0.94f
                        else -> 1f
                    }
                    val cBlur = when {
                        coveringEntry != null -> 18f * coveringEntry.progress.value
                        isCovered -> if (backState.isSwiping) gestureBlur else 12f
                        else -> 0f
                    }
                    val cCorner = if (coveringEntry != null) 26f * coveringEntry.progress.value else 0f
                    val cDim = if (coveringEntry != null) (if (isDarkSurface) 0.36f else 0.14f) * coveringEntry.progress.value else 0f
                    val level = (stackPos + 1).coerceAtLeast(1)

                    CompositionLocalProvider(LocalSeamlessLevel provides level) {
                        seamless.setLevelScale(level, cScale)
                        if (stacked.seamlessEntry != null) {
                            SeamlessPageFrame(
                                entry = stacked.seamlessEntry,
                                rootSize = rootSize,
                                coveredBlurDp = cBlur,
                                coveredScale = cScale,
                                coveredCornerDp = cCorner,
                                coveredDimAlpha = cDim,
                            ) {
                                RouteScreenContent(
                                    c = c,
                                    route = stacked.route,
                                    onBack = ::popRoute,
                                    pushRoute = ::pushRoute,
                                    openViewer = openViewer,
                                    onPreviewColor = onPreviewColor,
                                )
                            }
                        } else {
                            val enterAnim = remember { Animatable(if (isTop) 0f else 1f) }
                            LaunchedEffect(stacked.seq) {
                                if (enterAnim.value < 1f) {
                                    enterAnim.animateTo(1f, tween(252, easing = FastOutSlowInEasing))
                                }
                            }
                            val isLeaving = ordinaryClosingIndex == stackPos
                            val exitAnim by animateFloatAsState(
                                targetValue = if (isLeaving) 0f else 1f,
                                animationSpec = tween(207, easing = FastOutSlowInEasing),
                                label = "ordinaryExit",
                            )
                            val p = if (isLeaving) exitAnim else enterAnim.value
                            Box(
                                Modifier.fillMaxSize()
                                    .then(if (isTop) Modifier.momentumBackTransform(backState) else Modifier)
                                    .graphicsLayer {
                                        val w = rootSize.width.toFloat().coerceAtLeast(1f)
                                        translationX = (1f - p) * w * 0.28f
                                        alpha = p.coerceIn(0f, 1f)
                                        scaleX = cScale
                                        scaleY = cScale
                                    }
                                    .then(if (cBlur > 0.1f) Modifier.blur(cBlur.dp) else Modifier)
                                    .background(scheme.surface),
                            ) {
                                RouteScreenContent(
                                    c = c,
                                    route = stacked.route,
                                    onBack = ::popRoute,
                                    pushRoute = ::pushRoute,
                                    openViewer = openViewer,
                                    onPreviewColor = onPreviewColor,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RouteScreenContent(
    c: AppContainer,
    route: HyperRoute,
    onBack: () -> Unit,
    pushRoute: (HyperRoute) -> Unit,
    openViewer: (Int) -> Unit,
    onPreviewColor: (Int?) -> Unit,
) {
    val ctx = LocalContext.current
    val restartApp: () -> Unit = {
        val intent = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
            ?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (intent != null) {
            ctx.startActivity(intent)
            android.os.Process.killProcess(android.os.Process.myPid())
        }
    }

    when (route) {
        is HyperRoute.FolderDetail -> FolderDetailScreen(
            c = c,
            dialogId = route.dialogId,
            titleHint = route.titleHint,
            focusItemId = route.focusItemId,
            onBack = onBack,
            onOpenSearch = { id, title -> pushRoute(HyperRoute.Search(id, title)) },
            onOpenViewer = openViewer,
        )
        is HyperRoute.Random -> RandomScreen(
            c = c,
            label = route.label,
            roots = route.roots,
            asTab = false,
            onBack = onBack,
            onOpenViewer = openViewer,
        )
        is HyperRoute.Search -> SearchScreen(
            c = c,
            dialogId = route.dialogId,
            dialogTitle = route.dialogTitle,
            onBack = onBack,
            onOpenDialog = { dlg -> pushRoute(HyperRoute.FolderDetail(dlg.id, dlg.title)) },
            onLocateInDialog = { dId, itemId ->
                if (route.dialogId == dId) {
                    c.viewerReturn.value = dId to itemId
                    onBack()
                } else {
                    pushRoute(HyperRoute.FolderDetail(dId, focusItemId = itemId))
                }
            },
            onOpenViewer = openViewer,
        )
        is HyperRoute.Settings -> when (route.section) {
            "appearance" -> AppearancePage(c, onBack, onOpenThemeColor = { pushRoute(HyperRoute.Settings("theme-color")) })
            "theme-color" -> ThemeAndColorPage(c, onBack, onPreviewColor)
            "folders" -> FoldersSettingsPage(c, onBack)
            "browse" -> BrowseSettingsPage(c, onBack)
            "viewer" -> ViewerSettingsPage(c, onBack)
            "image" -> ImageSettingsPage(c, onBack)
            "video" -> VideoSettingsPage(c, onBack)
            "codec" -> CodecSettingsPage(c, onBack, onOpenCodecsInfo = { pushRoute(HyperRoute.Settings("codecs-info")) })
            "codecs-info" -> CodecsInfoPage(onBack)
            "enhance" -> EnhanceSettingsPage(c, onBack, onOpenSection = { s -> pushRoute(HyperRoute.Settings(s)) })
            "enhance-hw" -> HardwarePage(c, onBack)
            "lsfg" -> LsfgPage(c, onBack)
            "network" -> NetworkSettingsPage(c, onBack, onRestart = restartApp)
            "speedtest" -> SpeedTestPage(c, onBack)
            "storage" -> StorageSettingsPage(c, onBack, onRestart = restartApp)
            "account" -> AccountSettingsPage(c, onBack)
            "server-config" -> ServerConfigPage(c, onBack)
            "log" -> LogSettingsPage(c, onBack, onOpenLogView = { pushRoute(HyperRoute.Settings("log-view")) })
            "log-view" -> LogViewPage(onBack)
            "about" -> AboutPage(c, onBack)
            else -> HyperPage(title = "设置", compactTopBar = true, onBack = onBack) { _, _ -> }
        }
    }
}
