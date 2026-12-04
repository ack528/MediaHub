package com.localtg.ui.hyper

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.localtg.AppContainer
import com.localtg.AppLog
import com.localtg.data.LocalMedia
import com.localtg.ui.ViewerNavHost
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop as miuixLayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop as rememberMiuixLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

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
    val seamlessEntry: SeamlessEntry?,
)

/**
 * LocalBrowse 7.0.0 原生 Compose 主入口(严格对齐 ColdP/HyperChanger 单 Activity 架构):
 *  - HyperTheme (MIUIX ThemeController + Monet 9 调色盘 + 10 莫兰迪预设);
 *  - 原生 ViewerNavHost(从任意缩略图 Hero 展开/收回);
 *  - 登录引导页 <-> 主界面 560ms 模糊滑入转场;
 *  - 主界面 3 Tab + 5 套风格底部导航栏 + 搜索浮层形变 + 一镜到底堆栈导航 + 3D 动量预测性返回。
 */
@Composable
fun HyperApp(c: AppContainer) {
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
                label = "oobeMainTransition",
                modifier = Modifier.fillMaxSize().background(surface),
            ) { oobeVisible ->
                val blurDp by animateDpAsState(
                    targetValue = if (transition.currentState == transition.targetState) 0.dp else 14.dp,
                    animationSpec = tween(320),
                    label = "rootTransitionBlur",
                )
                Box(Modifier.fillMaxSize().then(if (blurDp > 0.2.dp) Modifier.blur(blurDp) else Modifier)) {
                    if (oobeVisible) {
                        OnboardingScreen(c = c, requestMediaPermission = requestMediaPermission)
                    } else {
                        HyperMainShell(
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

@Composable
private fun HyperMainShell(
    c: AppContainer,
    openViewer: (Int) -> Unit,
    onPreviewColor: (Int?) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by c.settings.state.collectAsState()
    val scheme = MiuixTheme.colorScheme
    val seamlessNav = remember { SeamlessNavigationState() }
    val pageStack = remember { mutableStateListOf<StackedPage>() }
    val closingEntries = remember { mutableStateListOf<StackedPage>() }
    var nextSeq by remember { mutableIntStateOf(1) }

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
        val entry = seamlessNav.createEntry(enabled = settings.sharedViewAnimation)
        if (entry != null) entry.launch(scope)
        pageStack.add(StackedPage(nextSeq++, route, entry))
    }

    fun popRoute() {
        val top = pageStack.lastOrNull() ?: return
        pageStack.removeAt(pageStack.lastIndex)
        if (top.seamlessEntry != null) {
            closingEntries.add(top)
            top.seamlessEntry.close(scope) {
                closingEntries.removeAll { it.seq == top.seq }
            }
        }
    }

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

    // 计算底层 Tab 容器因压栈页面产生的联动缩放/圆角/模糊(严格对齐 HyperChanger)
    val topPage = pageStack.lastOrNull()
    val activeSeamless = topPage?.seamlessEntry
    val topEnterAnim = remember { Animatable(0f) }
    LaunchedEffect(pageStack.size) {
        if (pageStack.isNotEmpty() && topPage?.seamlessEntry == null) {
            topEnterAnim.snapTo(0f)
            topEnterAnim.animateTo(1f, tween(252, easing = FastOutSlowInEasing))
        } else if (pageStack.isEmpty()) {
            topEnterAnim.snapTo(0f)
        }
    }

    val baseScaleTarget = when {
        pageStack.isEmpty() && closingEntries.isEmpty() -> 1f
        activeSeamless != null -> 1f - 0.09f * activeSeamless.progress.value.coerceIn(0f, 1f)
        closingEntries.isNotEmpty() -> {
            val cEntry = closingEntries.last().seamlessEntry
            1f - 0.09f * (cEntry?.progress?.value ?: 0f)
        }
        else -> 0.94f
    }
    val baseBlurTarget = when {
        pageStack.isEmpty() && closingEntries.isEmpty() -> 0f
        activeSeamless != null -> 18f * activeSeamless.progress.value.coerceIn(0f, 1f)
        closingEntries.isNotEmpty() -> {
            val cEntry = closingEntries.last().seamlessEntry
            18f * (cEntry?.progress?.value ?: 0f)
        }
        else -> 12f
    }

    CompositionLocalProvider(
        LocalSeamlessNavigation provides seamlessNav,
        LocalSeamlessLevel provides 0,
        LocalBottomNavPadding provides bottomPad,
    ) {
        seamlessNav.setLevelScale(0, baseScaleTarget)
        Box(
            Modifier.fillMaxSize()
                .background(scheme.surface)
                .onGloballyPositioned { seamlessNav.rootCoordinates = it }
                .onSizeChanged { rootSize = it },
        ) {
            // 底层：3 个主 Tab + 底部导航栏
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        scaleX = baseScaleTarget
                        scaleY = baseScaleTarget
                    }
                    .then(if (baseBlurTarget > 0.2f) Modifier.blur(baseBlurTarget.dp) else Modifier),
            ) {
                Box(
                    Modifier.fillMaxSize()
                        .layerBackdrop(tabBackdrop)
                        .miuixLayerBackdrop(tabMiuixBackdrop),
                ) {
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            val dir = if (targetState > initialState) 1 else -1
                            (slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { dir * it / 7 } +
                                fadeIn(tween(210)) + scaleIn(tween(280), initialScale = 0.985f)) togetherWith
                                (slideOutHorizontally(tween(230, easing = FastOutSlowInEasing)) { -dir * it / 3 } +
                                    fadeOut(tween(180)) + scaleOut(tween(230), targetScale = 0.975f))
                        },
                        label = "tabSwitch",
                        modifier = Modifier.fillMaxSize(),
                    ) { tabIdx ->
                        when (tabIdx) {
                            0 -> FoldersScreen(
                                c = c,
                                activeTab = selectedTab == 0 && pageStack.isEmpty(),
                                searchMounted = searchMounted,
                                searchExpanded = searchExpanded,
                                searchAnchor = searchAnchor,
                                onSearchExpandedChange = { searchExpanded = it },
                                onSearchClosed = { searchMounted = false },
                                onSearchProgress = { searchProgress = it },
                                onOpenDialog = { dlg ->
                                    pushRoute(HyperRoute.FolderDetail(dlg.id, dlg.title))
                                },
                                onOpenRandom = { lbl, roots ->
                                    pushRoute(HyperRoute.Random(lbl, roots))
                                },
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

                // 底部导航栏置于 backdrop 兄弟层(绝不形成 RenderNode 循环)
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

            // 压栈页面(含正打开页与正在收回的一镜到底页面)
            val allOverlayPages = remember(pageStack.toList(), closingEntries.toList()) {
                (pageStack + closingEntries).distinctBy { it.seq }
            }
            allOverlayPages.forEachIndexed { idx, stacked ->
                key(stacked.seq) {
                    val isTop = idx == allOverlayPages.lastIndex && stacked in pageStack
                    val level = idx + 1
                    val covered = pageStack.indexOfFirst { it.seq == stacked.seq }.let { pos ->
                        pos in 0 until pageStack.lastIndex
                    }
                    val coveredByEntry = if (covered) pageStack.lastOrNull()?.seamlessEntry else null
                    val cScale = if (coveredByEntry != null) 1f - 0.09f * coveredByEntry.progress.value else if (covered) 0.94f else 1f
                    val cBlur = if (coveredByEntry != null) 18f * coveredByEntry.progress.value else if (covered) 12f else 0f
                    val cCorner = if (coveredByEntry != null) 26f * coveredByEntry.progress.value else 0f
                    val cDim = if (coveredByEntry != null) 0.16f * coveredByEntry.progress.value else 0f

                    val momentumState = rememberMomentumPredictiveBack(
                        enabled = isTop && stacked.seamlessEntry == null && settings.predictiveBackEnabled,
                        onBack = ::popRoute,
                        maxProgress = (settings.predictiveBackProgress.coerceIn(10, 100) / 100f),
                    )
                    if (stacked.seamlessEntry != null) {
                        SeamlessPredictiveBack(
                            entry = stacked.seamlessEntry,
                            enabled = isTop && settings.predictiveBackEnabled,
                            maxProgress = (settings.predictiveBackProgress.coerceIn(10, 100) / 100f),
                            onBack = ::popRoute,
                        )
                    } else if (isTop) {
                        BackHandler(enabled = !settings.predictiveBackEnabled, onBack = ::popRoute)
                    }

                    CompositionLocalProvider(LocalSeamlessLevel provides level) {
                        seamlessNav.setLevelScale(level, cScale)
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
                            val slideProgress = if (isTop) topEnterAnim.value else 1f
                            Box(
                                Modifier.fillMaxSize()
                                    .then(if (isTop) Modifier.momentumBackTransform(momentumState) else Modifier)
                                    .graphicsLayer {
                                        val w = rootSize.width.toFloat().coerceAtLeast(1f)
                                        translationX = if (isTop) (1f - slideProgress) * w * 0.28f else 0f
                                        alpha = if (isTop) slideProgress.coerceIn(0f, 1f) else 1f
                                        scaleX = cScale
                                        scaleY = cScale
                                    }
                                    .then(if (cBlur > 0.2f) Modifier.blur(cBlur.dp) else Modifier)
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
