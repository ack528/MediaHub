package com.localtg.ui.hyper

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localtg.AppContainer
import com.localtg.data.AppSettings
import com.localtg.data.friendlyError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import top.yukonga.miuix.kmp.basic.ColorPalette
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private data class SettingsSectionMeta(
    val id: String,
    val title: String,
    val desc: String,
    val icon: ImageVector,
    val tint: Color,
)

private val SECTION_GROUPS: List<Pair<String, List<SettingsSectionMeta>>> = listOf(
    "界面与浏览" to listOf(
        SettingsSectionMeta("appearance", "外观", "Hyper / Color 风格、主题配色、液态玻璃与导航栏", Icons.Rounded.Palette, Color(0xFF8973B0)),
        SettingsSectionMeta("folders", "文件夹列表", "排序、隐藏小文件夹、头像与第二行内容", Icons.Rounded.Folder, Color(0xFF557FA8)),
        SettingsSectionMeta("browse", "浏览", "默认排序、网格间距与清晰度、气泡宽度与预加载", Icons.Rounded.GridView, Color(0xFF448575)),
        SettingsSectionMeta("viewer", "图片查看器", "预加载、清晰度、缩放、幻灯片全屏提示", Icons.Rounded.PhotoLibrary, Color(0xFFB0833D)),
        SettingsSectionMeta("image", "图片", "HEIC 兼容转换、硬件位图与淡入动画", Icons.Rounded.Image, Color(0xFF4C8BA8)),
    ),
    "播放" to listOf(
        SettingsSectionMeta("video", "视频播放", "自动播放、循环、倍速、手势、字幕样式", Icons.Rounded.PlayCircle, Color(0xFFC17C5B)),
        SettingsSectionMeta("codec", "编解码器", "硬解 / 软解、缓冲、转码、音轨字幕", Icons.Rounded.Memory, Color(0xFF6376B5)),
        SettingsSectionMeta("enhance", "画质增强（实验）", "LSFG 补帧、SDR 转 HDR、硬件支持检测", Icons.Rounded.AutoFixHigh, Color(0xFFAD6E85)),
    ),
    "网络与存储" to listOf(
        SettingsSectionMeta("network", "网络", "实时连接质量、内网直连与超时设置", Icons.Rounded.Public, Color(0xFF448575)),
        SettingsSectionMeta("speedtest", "网络测速", "服务器延迟、下载与上传稳定速度", Icons.Rounded.Speed, Color(0xFFB0833D)),
        SettingsSectionMeta("storage", "存储与缓存", "智能分配缓存配额、清理缓存和记录、恢复默认", Icons.Rounded.Storage, Color(0xFF71854C)),
    ),
    "服务器与支持" to listOf(
        SettingsSectionMeta("account", "服务器管理", "已保存服务器、切换、添加、退出登录", Icons.Rounded.Dns, Color(0xFF557FA8)),
        SettingsSectionMeta("server-config", "服务器状态与配置", "运行状态、媒体库、转码与后台参数", Icons.Rounded.Tune, Color(0xFF8973B0)),
        SettingsSectionMeta("log", "日志与诊断", "日志级别、查看、复制、分享给开发者", Icons.Rounded.Terminal, Color(0xFF73858A)),
        SettingsSectionMeta("about", "关于", "流光头图、版本信息、检查更新与更新说明", Icons.Rounded.Info, Color(0xFF6376B5)),
    ),
)

/**
 * 原生 Compose 设置首页(参照 HyperChanger SettingsPage):
 *  - 顶部服务器状态 SeamlessCard(实时延迟探针 + TLS/本地标签 + 点击一镜到底进入服务器管理);
 *  - 4 个 HyperGroup 分组卡片,每一项用 HyperArrowRow 触发一镜到底无缝展开。
 */
@Composable
fun SettingsHome(
    c: AppContainer,
    onOpenSection: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val settings by c.settings.state.collectAsState()
    val servers by c.session.servers.collectAsState()
    val activeId by c.session.activeId.collectAsState()
    val session by c.session.session.collectAsState()
    val isLocal by c.session.local.collectAsState()
    val scheme = MiuixTheme.colorScheme
    val cur = servers.firstOrNull { it.id == activeId }

    var rttMs by remember(activeId, isLocal) { mutableStateOf<Double?>(null) }
    LaunchedEffect(activeId, isLocal, session?.baseUrl) {
        if (isLocal || session == null) { rttMs = null; return@LaunchedEffect }
        val pingHttp = c.apiHttp.newBuilder().callTimeout(4, TimeUnit.SECONDS).build()
        while (isActive) {
            val base = c.session.session.value?.baseUrl
            if (base != null) {
                val ms = withContext(Dispatchers.IO) {
                    runCatching {
                        val t0 = System.nanoTime()
                        pingHttp.newCall(Request.Builder().url("$base/api/v1/speedtest/ping").build()).execute().use { r ->
                            if (r.isSuccessful) (System.nanoTime() - t0) / 1_000_000.0 else null
                        }
                    }.getOrNull()
                }
                rttMs = ms
            }
            delay(3000)
        }
    }

    val ver = remember(ctx) {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty() }.getOrDefault("7.0.0")
    }
    val styleLabel = HyperInterfaceStyle.from(settings.interfaceStyle).label
    val colorLabel = when (settings.colorTheme) {
        "system" -> "系统默认"
        "custom" -> "自定义"
        else -> HYPER_COLOR_PRESETS.firstOrNull { it.id == settings.colorTheme }?.name ?: "雾岚蓝"
    }

    HyperPage(title = "设置") { padding, scroll ->
        HyperList(padding, scroll, verticalGap = 14.dp) {
            item("server_card") {
                val statusOk = isLocal || rttMs != null
                val statusCol = if (isLocal) scheme.primary else if (rttMs != null) Color(0xFF34C759) else Color(0xFFFF9F0A)
                SeamlessOrigin(onClick = { onOpenSection("account") }) { trigger ->
                    SeamlessCard(
                        Modifier.fillMaxWidth(),
                        cornerRadius = 22.5.dp,
                        insideMargin = PaddingValues(16.dp),
                        onClick = trigger,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    Modifier.size(48.dp).clip(CircleShape).background(scheme.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        (cur?.name ?: "本").take(1),
                                        style = MiuixTheme.textStyles.title4,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.primary,
                                    )
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(Modifier.size(8.dp).clip(CircleShape).background(statusCol))
                                        Text(cur?.name ?: "本地媒体", style = MiuixTheme.textStyles.headline1, fontWeight = FontWeight.SemiBold, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(
                                        if (isLocal) "本机相册与视频库" else cur?.user?.takeIf { it.isNotEmpty() }?.let { "@$it · ${cur.host}" } ?: cur?.host.orEmpty(),
                                        style = MiuixTheme.textStyles.body2,
                                        color = scheme.onSurfaceVariantSummary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (rttMs != null) {
                                    val ms = rttMs!!
                                    val badgeColor = when {
                                        ms < 80 -> Color(0xFF34C759)
                                        ms < 250 -> Color(0xFFFF9F0A)
                                        else -> Color(0xFFFF3B30)
                                    }
                                    Box(Modifier.clip(RoundedCornerShape(50)).background(badgeColor.copy(alpha = 0.14f)).padding(horizontal = 9.dp, vertical = 4.dp)) {
                                        Text("${ms.roundToInt()} ms", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = badgeColor)
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.clip(RoundedCornerShape(8.dp))
                                        .background(scheme.primary.copy(alpha = if (statusOk) 0.10f else 0.06f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                ) {
                                    Text(
                                        if (isLocal) "本地媒体" else if (session?.baseUrl?.startsWith("https://") == true) "HTTPS 已加密" else "HTTP 未加密",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = scheme.primary,
                                    )
                                }
                                Text(
                                    "${servers.size} 个服务器 · ${servers.count { it.loggedIn }} 已登录",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = scheme.onSurfaceVariantSummary,
                                    modifier = Modifier.weight(1f),
                                )
                                Text("管理 ›", style = MiuixTheme.textStyles.footnote1, fontWeight = FontWeight.Medium, color = scheme.primary)
                            }
                        }
                    }
                }
            }

            SECTION_GROUPS.forEach { (groupTitle, items) ->
                val visibleItems = items.filter { !(isLocal && (it.id == "server-config" || it.id == "speedtest")) }
                item("group:$groupTitle") {
                    HyperGroup(title = groupTitle) {
                        visibleItems.forEach { meta ->
                            HyperArrowRow(
                                title = meta.title,
                                summary = meta.desc,
                                endText = if (meta.id == "appearance") "$styleLabel · $colorLabel" else null,
                                startAction = {
                                    Box(
                                        Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(meta.tint.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Image(
                                            rememberVectorPainter(meta.icon),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            colorFilter = ColorFilter.tint(meta.tint),
                                        )
                                    }
                                },
                                onClick = { onOpenSection(meta.id) },
                            )
                        }
                    }
                }
            }

            item("footer_version") {
                Text(
                    "本地浏览 v$ver · HyperOS 原生架构",
                    style = MiuixTheme.textStyles.footnote1,
                    color = scheme.onSurfaceVariantSummary,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

/** 外观设置页(对齐 HyperChanger AppAppearancePage)。 */
@Composable
fun AppearancePage(
    c: AppContainer,
    onBack: () -> Unit,
    onOpenThemeColor: () -> Unit,
) {
    val settings by c.settings.state.collectAsState()
    val styles = HyperInterfaceStyle.entries
    val materials = HyperGlassMaterial.entries
    val navStyles = HyperNavStyle.entries
    val labelModes = HyperNavLabelMode.entries

    val fontScales = listOf(0.85f to "85%", 1f to "100%（默认）", 1.15f to "115%", 1.3f to "130%", 1.5f to "150%")
    val avatarShapes = listOf("round" to "圆角方形（默认）", "circle" to "圆形", "square" to "方形")
    val haptics = listOf(0 to "关闭", 1 to "轻", 2 to "标准（默认）")
    val homeLayouts = listOf("auto" to "列表（默认）", "grid" to "封面网格")

    var backProgressSlider by remember(settings.predictiveBackProgress) {
        mutableStateOf(settings.predictiveBackProgress.coerceIn(10, 100).toFloat())
    }

    val colorDesc = buildString {
        append(when (settings.theme) { "light" -> "浅色模式"; "dark" -> "深色模式"; else -> "跟随系统" })
        append(" · ")
        append(
            when (settings.colorTheme) {
                "system" -> "系统默认"
                "custom" -> "自定义颜色"
                else -> HYPER_COLOR_PRESETS.firstOrNull { it.id == settings.colorTheme }?.name ?: "雾岚蓝"
            },
        )
        if (settings.monetEnabled) append(" · Monet 已开启")
    }

    HyperPage(title = "外观与动效", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            item("style_theme") {
                HyperGroup(title = "界面风格与主题") {
                    HyperDropdownRow(
                        title = "界面风格",
                        summary = "切换 HyperOS 4 (MIUIX) 与 ColorOS 连续曲率卡片风格",
                        items = styles.map { it.label },
                        selectedIndex = styles.indexOfFirst { it.id == settings.interfaceStyle }.coerceAtLeast(0),
                        onSelectedIndexChange = { idx -> c.settings.update { copy(interfaceStyle = styles[idx].id) } },
                    )
                    HyperArrowRow(
                        title = "主题与配色",
                        summary = colorDesc,
                        startAction = {
                            Box(
                                Modifier.size(30.dp).clip(CircleShape).background(MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(rememberVectorPainter(Icons.Rounded.ColorLens), null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.primary))
                            }
                        },
                        onClick = onOpenThemeColor,
                    )
                    HyperDropdownRow(
                        title = "玻璃材质",
                        summary = "切换 Kyant 液态折射玻璃与 MIUIX 原生柔光玻璃",
                        items = materials.map { it.label },
                        selectedIndex = materials.indexOfFirst { it.id == settings.glassMaterial }.coerceAtLeast(0),
                        onSelectedIndexChange = { idx -> c.settings.update { copy(glassMaterial = materials[idx].id) } },
                    )
                }
            }

            item("nav_bar") {
                HyperGroup(title = "底部导航栏") {
                    HyperDropdownRow(
                        title = "导航栏样式",
                        items = navStyles.map { it.label },
                        selectedIndex = navStyles.indexOfFirst { it.id == settings.navStyle }.coerceAtLeast(0),
                        onSelectedIndexChange = { idx -> c.settings.update { copy(navStyle = navStyles[idx].id) } },
                    )
                    HyperDropdownRow(
                        title = "导航标签显示",
                        items = labelModes.map { it.label },
                        selectedIndex = labelModes.indexOfFirst { it.id == settings.navLabelMode }.coerceAtLeast(0),
                        onSelectedIndexChange = { idx -> c.settings.update { copy(navLabelMode = labelModes[idx].id) } },
                    )
                    HyperDropdownRow(
                        title = "首页布局",
                        items = homeLayouts.map { it.second },
                        selectedIndex = if (settings.homeLayout == "grid") 1 else 0,
                        onSelectedIndexChange = { idx -> c.settings.update { copy(homeLayout = homeLayouts[idx].first) } },
                    )
                }
            }

            item("motion") {
                HyperGroup(title = "动效与手势") {
                    HyperSwitchRow(
                        checked = settings.sharedViewAnimation,
                        onCheckedChange = { v -> c.settings.update { copy(sharedViewAnimation = v) } },
                        title = "一镜到底无缝动画",
                        summary = "点击列表卡片或设置行时从原位置连续形变展开，支持 3D 倾角与实时模糊",
                    )
                    HyperSwitchRow(
                        checked = settings.predictiveBackEnabled,
                        onCheckedChange = { v -> c.settings.update { copy(predictiveBackEnabled = v) } },
                        title = "动量预测性返回",
                        summary = "侧滑返回时实时 3D 透视倾斜与底层解模糊，松手按动量接续收尾",
                    )
                    if (settings.predictiveBackEnabled) {
                        HyperSliderRow(
                            value = backProgressSlider,
                            onValueChange = { backProgressSlider = it },
                            title = "预测性返回最大进度",
                            valueText = "${backProgressSlider.roundToInt()}%",
                            valueRange = 10f..100f,
                            steps = 8,
                            defaultValue = 90f,
                            onValueChangeFinished = {
                                c.settings.update { copy(predictiveBackProgress = backProgressSlider.roundToInt()) }
                            },
                        )
                    }
                    HyperSwitchRow(
                        checked = settings.fineMotion,
                        onCheckedChange = { v -> c.settings.update { copy(fineMotion = v) } },
                        title = "细节微动效",
                        summary = "缩略图按压回弹、玻璃按钮阻尼拖拽反馈",
                    )
                }
            }

            item("display_privacy") {
                HyperGroup(title = "显示、屏幕与隐私") {
                    HyperDropdownRow(
                        title = "界面文字大小",
                        summary = "在系统字号基础上再缩放",
                        items = fontScales.map { it.second },
                        selectedIndex = fontScales.indexOfFirst { kotlin.math.abs(it.first - settings.fontScale) < 0.05f }.coerceAtLeast(1),
                        onSelectedIndexChange = { idx -> c.settings.update { copy(fontScale = fontScales[idx].first) } },
                    )
                    HyperDropdownRow(
                        title = "头像形状",
                        items = avatarShapes.map { it.second },
                        selectedIndex = avatarShapes.indexOfFirst { it.first == settings.avatarShape }.coerceAtLeast(0),
                        onSelectedIndexChange = { idx -> c.settings.update { copy(avatarShape = avatarShapes[idx].first) } },
                    )
                    HyperSwitchRow(
                        checked = settings.forceHighRefresh,
                        onCheckedChange = { v -> c.settings.update { copy(forceHighRefresh = v) } },
                        title = "强制保持 120 Hz 及以上",
                        summary = "应用在前台时请求同分辨率下最高刷新率",
                    )
                    HyperDropdownRow(
                        title = "震动反馈",
                        items = haptics.map { it.second },
                        selectedIndex = haptics.indexOfFirst { it.first == settings.hapticLevel }.coerceAtLeast(2),
                        onSelectedIndexChange = { idx -> c.settings.update { copy(hapticLevel = haptics[idx].first) } },
                    )
                    HyperSwitchRow(
                        checked = settings.showDatePills,
                        onCheckedChange = { v -> c.settings.update { copy(showDatePills = v) } },
                        title = "时间线显示日期胶囊",
                    )
                    HyperSwitchRow(
                        checked = settings.screenSecure,
                        onCheckedChange = { v -> c.settings.update { copy(screenSecure = v) } },
                        title = "禁止截屏和录屏",
                        summary = "最近任务里也不显示画面预览（立即生效）",
                    )
                }
            }
        }
    }
}

/** 主题与配色页(对齐 HyperChanger ThemeAndColorSettingsPage): 10 莫兰迪预设 + Monet + 9 调色盘 + 2021/2025 + 自定义色。 */
@Composable
fun ThemeAndColorPage(
    c: AppContainer,
    onBack: () -> Unit,
    onPreviewColor: (Int?) -> Unit,
) {
    val ctx = LocalContext.current
    val settings by c.settings.state.collectAsState()
    val scheme = MiuixTheme.colorScheme
    val colorModes = listOf("system" to "跟随系统", "light" to "浅色模式", "dark" to "深色模式")
    val palettes = HyperMonetPalette.entries
    val specs = HyperMonetSpec.entries

    var customDialogOpen by remember { mutableStateOf(false) }
    var draftColor by remember { mutableStateOf(settings.customColor) }
    var hexInput by remember { mutableStateOf(String.format("#%06X", settings.customColor and 0xFFFFFF)) }

    HyperPage(title = "主题与配色", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            item("mode") {
                HyperGroup(title = "颜色模式") {
                    HyperDropdownRow(
                        title = "深浅色模式",
                        items = colorModes.map { it.second },
                        selectedIndex = colorModes.indexOfFirst { it.first == settings.theme }.coerceAtLeast(0),
                        onSelectedIndexChange = { idx -> c.settings.update { copy(theme = colorModes[idx].first) } },
                    )
                    HyperSwitchRow(
                        checked = settings.monetEnabled,
                        onCheckedChange = { v -> c.settings.update { copy(monetEnabled = v) } },
                        title = "启用 Monet 动态取色",
                        summary = "根据主题种子色自动生成全套表面色、容器色与强调色",
                    )
                }
            }

            item("presets") {
                HyperGroup(
                    title = "莫兰迪主题色与自定义",
                    footer = "支持壁纸/系统取色、10 套莫兰迪主题色及自定义 HEX 种子色。",
                ) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            item("sys") {
                                ThemeSwatchCard(
                                    name = "系统",
                                    color = scheme.primary,
                                    selected = settings.colorTheme == "system",
                                    onClick = { c.settings.update { copy(colorTheme = "system") } },
                                )
                            }
                            items(HYPER_COLOR_PRESETS, key = { it.id }) { preset ->
                                ThemeSwatchCard(
                                    name = preset.name,
                                    color = Color(preset.seed),
                                    selected = settings.colorTheme == preset.id,
                                    onClick = { c.settings.update { copy(colorTheme = preset.id) } },
                                )
                            }
                            item("custom") {
                                ThemeSwatchCard(
                                    name = "自定义",
                                    color = Color(settings.customColor),
                                    selected = settings.colorTheme == "custom",
                                    onClick = {
                                        draftColor = settings.customColor
                                        hexInput = String.format("#%06X", settings.customColor and 0xFFFFFF)
                                        customDialogOpen = true
                                    },
                                )
                            }
                        }
                    }
                    if (settings.colorTheme == "custom") {
                        HyperArrowRow(
                            title = "调整自定义颜色",
                            summary = String.format("#%06X", settings.customColor and 0xFFFFFF),
                            seamless = false,
                            onClick = {
                                draftColor = settings.customColor
                                hexInput = String.format("#%06X", settings.customColor and 0xFFFFFF)
                                customDialogOpen = true
                            },
                        )
                    }
                }
            }

            item("monet") {
                AnimatedVisibility(
                    visible = settings.monetEnabled,
                    enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = .96f),
                    exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = .96f),
                ) {
                    HyperGroup(
                        title = "Monet 调色盘与规范",
                        footer = if (settings.monetColorSpec == "2025") "2025 规范适用于柔和彩调、中性、鲜艳和丰富表现，其余调色盘使用 2021 规范。" else null,
                    ) {
                        HyperDropdownRow(
                            title = "调色盘风格",
                            items = palettes.map { it.label },
                            selectedIndex = palettes.indexOfFirst { it.id == settings.monetPalette }.coerceAtLeast(0),
                            onSelectedIndexChange = { idx -> c.settings.update { copy(monetPalette = palettes[idx].id) } },
                        )
                        HyperDropdownRow(
                            title = "颜色规范",
                            items = specs.map { it.label },
                            selectedIndex = specs.indexOfFirst { it.id == settings.monetColorSpec }.coerceAtLeast(0),
                            onSelectedIndexChange = { idx -> c.settings.update { copy(monetColorSpec = specs[idx].id) } },
                        )
                    }
                }
            }
        }
    }

    HyperGlassDialog(
        show = customDialogOpen,
        title = "自定义种子色",
        summary = "点选 MIUIX 调色盘或输入 HEX 颜色值实时预览",
        onDismissRequest = {
            onPreviewColor(null)
            customDialogOpen = false
        },
    ) {
        ColorPalette(
            color = Color(draftColor),
            onColorChanged = { picked ->
                val argb = picked.toArgb() or 0xFF000000.toInt()
                draftColor = argb
                hexInput = String.format("#%06X", argb and 0xFFFFFF)
                onPreviewColor(argb)
            },
            showPreview = false,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color(draftColor)).border(1.dp, scheme.outline, CircleShape))
            TextField(
                value = hexInput,
                onValueChange = { txt ->
                    hexInput = txt
                    val clean = txt.trim().removePrefix("#")
                    if (Regex("[0-9a-fA-F]{6}").matches(clean)) {
                        val parsed = (0xFF000000L or clean.toLong(16)).toInt()
                        draftColor = parsed
                        onPreviewColor(parsed)
                    }
                },
                label = "HEX (#RRGGBB)",
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HyperButton("取消", { onPreviewColor(null); customDialogOpen = false }, primary = false, modifier = Modifier.weight(1f))
            HyperButton(
                "应用",
                {
                    val chosen = draftColor
                    onPreviewColor(null)
                    c.settings.update { copy(colorTheme = "custom", customColor = chosen) }
                    Toast.makeText(ctx, "已应用自定义主题色", Toast.LENGTH_SHORT).show()
                    customDialogOpen = false
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ThemeSwatchCard(
    name: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Column(
        Modifier.width(70.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) scheme.primary.copy(alpha = 0.14f) else scheme.surfaceVariant.copy(alpha = 0.6f))
            .border(
                width = if (selected) 1.5.dp else 0.dp,
                color = if (selected) scheme.primary else Color.Transparent,
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            if (selected) {
                Image(rememberVectorPainter(Icons.Rounded.Check), null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(Color.White))
            }
        }
        Text(name, fontSize = 11.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------------------------------------------------------------- 公共设置行组件

@Composable
fun HyperInfoRow(
    title: String,
    value: String,
    monoValue: Boolean = false,
) {
    val scheme = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MiuixTheme.textStyles.headline1, color = scheme.onSurface, modifier = Modifier.weight(1f))
            Text(
                value,
                style = MiuixTheme.textStyles.body2,
                fontFamily = if (monoValue) FontFamily.Monospace else FontFamily.Default,
                color = scheme.onSurfaceVariantSummary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HyperDivider()
    }
}

@Composable
fun HyperActionRow(
    title: String,
    summary: String? = null,
    danger: Boolean = false,
    confirmText: String? = null,
    enabled: Boolean = true,
    onAction: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    var asking by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = 54.dp)
                .clickable(enabled = enabled) {
                    if (confirmText != null) asking = true else onAction()
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MiuixTheme.textStyles.headline1,
                    color = (if (danger) Color(0xFFE53935) else scheme.onSurface).copy(alpha = if (enabled) 1f else 0.38f),
                )
                if (!summary.isNullOrEmpty()) {
                    Text(
                        summary,
                        style = MiuixTheme.textStyles.body2,
                        color = scheme.onSurfaceVariantSummary.copy(alpha = if (enabled) 1f else 0.38f),
                    )
                }
            }
        }
        HyperDivider()
    }

    HyperGlassDialog(
        show = asking,
        title = title,
        summary = confirmText,
        onDismissRequest = { asking = false },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HyperButton("取消", { asking = false }, primary = false, modifier = Modifier.weight(1f))
            HyperButton(
                "确定",
                { asking = false; onAction() },
                danger = danger,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
fun HyperNoteCard(text: String) {
    val scheme = MiuixTheme.colorScheme
    SeamlessCard(Modifier.fillMaxWidth(), insideMargin = PaddingValues(14.dp)) {
        Text(text, style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary)
    }
}

@Composable
fun <T> HyperChoiceRow(
    title: String,
    summary: String? = null,
    current: T,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
) {
    val idx = options.indexOfFirst { it.first == current }.coerceAtLeast(0)
    HyperDropdownRow(
        title = title,
        summary = summary,
        items = options.map { it.second },
        selectedIndex = idx,
        onSelectedIndexChange = { i -> onSelect(options[i].first) },
    )
}
