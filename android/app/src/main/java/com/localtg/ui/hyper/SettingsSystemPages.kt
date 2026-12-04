package com.localtg.ui.hyper

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import com.localtg.AppContainer
import com.localtg.AppLog
import com.localtg.data.AppUpdater
import com.localtg.data.CacheBudget
import com.localtg.data.Route
import com.localtg.data.ServerConfigField
import com.localtg.data.ServerConfiguration
import com.localtg.data.Session
import com.localtg.data.SpeedTest
import com.localtg.data.friendlyError
import com.localtg.data.inlineClean
import com.localtg.ui.VideoCache
import com.localtg.ui.formatSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

// ---------------------------------------------------------------- 网络

@Composable
fun NetworkSettingsPage(c: AppContainer, onBack: () -> Unit, onRestart: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by c.settings.state.collectAsState()
    val session by c.session.session.collectAsState()
    val isLocal by c.session.local.collectAsState()
    val route by Route.current.collectAsState()
    val scheme = MiuixTheme.colorScheme

    var probing by remember { mutableStateOf(false) }
    val samples = remember { mutableStateListOf<Double?>() }
    var lastProto by remember { mutableStateOf("") }

    LaunchedEffect(isLocal, session?.baseUrl) {
        if (isLocal || session == null) return@LaunchedEffect
        val pingHttp = c.apiHttp.newBuilder().callTimeout(4, TimeUnit.SECONDS).build()
        while (isActive) {
            val base = c.session.session.value?.baseUrl ?: break
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val t0 = System.nanoTime()
                    pingHttp.newCall(Request.Builder().url("$base/api/v1/speedtest/ping").build()).execute().use { r ->
                        if (r.isSuccessful) ((System.nanoTime() - t0) / 1_000_000.0) to r.protocol.toString() else null
                    }
                }.getOrNull()
            }
            if (samples.size >= 20) samples.removeAt(0)
            samples.add(res?.first)
            if (res != null) lastProto = res.second
            delay(2000)
        }
    }

    val line = when {
        isLocal -> "本地媒体（不连服务器）"
        route != null -> "内网直连：${route!!.removePrefix("https://").removePrefix("http://")}"
        else -> "服务器地址：${session?.baseUrl?.removePrefix("https://")?.removePrefix("http://") ?: "未连接"}"
    }

    HyperPage(title = "网络", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            if (!isLocal) {
                item("quality") {
                    val ok = samples.filterNotNull()
                    val avg = if (ok.isEmpty()) 0.0 else ok.average()
                    val lost = samples.count { it == null }
                    SeamlessCard(Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("实时连接质量", style = MiuixTheme.textStyles.headline1, color = scheme.onSurface, modifier = Modifier.weight(1f))
                                if (lastProto.isNotEmpty()) {
                                    Text(lastProto.uppercase(), style = MiuixTheme.textStyles.footnote1, color = scheme.primary)
                                }
                            }
                            Row(Modifier.fillMaxWidth().height(36.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                                val maxV = (ok.maxOrNull() ?: 100.0).coerceAtLeast(50.0)
                                samples.forEach { v ->
                                    val hFrac = if (v == null) 1f else (v / maxV).toFloat().coerceIn(0.15f, 1f)
                                    val barCol = when {
                                        v == null -> Color(0xFFE53935)
                                        v < 80 -> Color(0xFF4CAF50)
                                        v < 250 -> Color(0xFFFFA726)
                                        else -> Color(0xFFE53935)
                                    }
                                    Box(Modifier.weight(1f).height(36.dp * hFrac).clip(RoundedCornerShape(2.dp)).background(barCol))
                                }
                            }
                            Text(
                                if (ok.isEmpty()) "等待采样…" else "平均 ${avg.roundToInt()} ms · 丢包 $lost/${samples.size}",
                                style = MiuixTheme.textStyles.footnote1,
                                color = scheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            }
            item("route") {
                HyperGroup(title = "连接线路") {
                    HyperInfoRow("当前线路", line)
                    HyperActionRow(
                        title = if (probing) "正在探测线路…" else "重新检测线路",
                        summary = "重新探测服务器的内网 / IPv6 地址",
                        enabled = !probing && !isLocal,
                    ) {
                        probing = true
                        scope.launch {
                            runCatching { c.probeRoute() }
                            val r = Route.current.value
                            Toast.makeText(ctx, if (r != null) "已改走内网直连 ${r.removePrefix("https://")}" else "没有更快的内网线路", Toast.LENGTH_SHORT).show()
                            probing = false
                        }
                    }
                    HyperSwitchRow(s.lanFirst, { v -> c.settings.update { copy(lanFirst = v) } }, "内网直连优先", "同局域网下自动切换更快的直连地址")
                }
            }
            item("timeout") {
                HyperGroup(title = "超时（重启应用后生效）") {
                    HyperChoiceRow("连接超时", null, s.connectTimeoutSec, listOf(3 to "3 秒", 5 to "5 秒", 10 to "10 秒", 20 to "20 秒")) { v ->
                        c.settings.update { copy(connectTimeoutSec = v) }
                    }
                    HyperChoiceRow("读取超时", null, s.readTimeoutSec, listOf(15 to "15 秒", 30 to "30 秒", 60 to "60 秒", 120 to "120 秒")) { v ->
                        c.settings.update { copy(readTimeoutSec = v) }
                    }
                    HyperActionRow("立即重启应用", "让新的超时设置马上生效", onAction = onRestart)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 网络测速

@Composable
fun SpeedTestPage(c: AppContainer, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val s by c.settings.state.collectAsState()
    val session by c.session.session.collectAsState()
    val isLocal by c.session.local.collectAsState()
    val scheme = MiuixTheme.colorScheme
    val secs = maxOf(15, s.speedSeconds)

    var phase by remember { mutableStateOf("") }
    var latDone by remember { mutableIntStateOf(0) }
    var latRes by remember { mutableStateOf<SpeedTest.Latency?>(null) }
    var liveElapsed by remember { mutableStateOf(0L) }
    var liveNow by remember { mutableStateOf(0.0) }
    var liveAvg by remember { mutableStateOf(0.0) }
    var downRes by remember { mutableStateOf<SpeedTest.Flow?>(null) }
    var upRes by remember { mutableStateOf<SpeedTest.Flow?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    val running = job?.isActive == true
    DisposableEffect(Unit) { onDispose { job?.cancel() } }

    fun mbpsText(m: Double) = "%.1f Mbps (%.2f MB/s)".format(m, m / 8.0)

    HyperPage(title = "网络测速", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            if (isLocal) {
                item("local") { HyperNoteCard("本地媒体模式没有服务器，无法测速。") }
                return@HyperList
            }
            item("cfg") {
                HyperGroup(title = "测速设置") {
                    HyperInfoRow("服务器", session?.baseUrl?.removePrefix("https://")?.removePrefix("http://").orEmpty())
                    HyperChoiceRow("测速时长", null, secs, listOf(15 to "15 秒（最短）", 20 to "20 秒", 30 to "30 秒", 60 to "60 秒")) { v ->
                        c.settings.update { copy(speedSeconds = v) }
                    }
                    HyperChoiceRow("连接数", null, if (s.speedThreads == 4) 4 else 1, listOf(1 to "单连接（最接近播放）", 4 to "4 连接（测最大带宽）")) { v ->
                        c.settings.update { copy(speedThreads = v) }
                    }
                }
            }
            item("btn") {
                HyperButton(
                    text = if (running) "停止（$phase）" else "开始测速（约 ${secs * 2 + 5} 秒）",
                    danger = running,
                    onClick = {
                        if (running) {
                            job?.cancel()
                            phase = "已停止"
                            return@HyperButton
                        }
                        error = null; latRes = null; downRes = null; upRes = null; latDone = 0
                        job = scope.launch {
                            val st = SpeedTest(c)
                            try {
                                phase = "测量延迟"
                                latRes = st.latency { i, _ -> latDone = i + 1 }
                                phase = "下载测速"
                                downRes = st.download(secs, s.speedThreads) { el, now, avg ->
                                    liveElapsed = el; liveNow = now; liveAvg = avg
                                }
                                phase = "上传测速"
                                liveElapsed = 0; liveNow = 0.0; liveAvg = 0.0
                                upRes = st.upload(secs, s.speedThreads) { el, now, avg ->
                                    liveElapsed = el; liveNow = now; liveAvg = avg
                                }
                                phase = "完成"
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                phase = "已停止"
                            } catch (e: Exception) {
                                error = friendlyError(e)
                                phase = ""
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (error != null) {
                item("err") { HyperStateCard(error.orEmpty(), isError = true) }
            }
            if (latRes != null || phase == "测量延迟") {
                item("lat") {
                    HyperGroup(title = "延迟") {
                        val lr = latRes
                        if (lr == null) HyperInfoRow("测量中…", "$latDone / 12")
                        else {
                            HyperInfoRow("平均 / 最小 / 最大", "${lr.avg.roundToInt()} / ${lr.min} / ${lr.max} ms")
                            HyperInfoRow("抖动", "%.1f ms".format(lr.jitter))
                            HyperInfoRow("丢包", "${lr.lost} / ${lr.samples.size + lr.lost}")
                        }
                    }
                }
            }
            if (phase == "下载测速" || downRes != null) {
                item("down") {
                    SpeedResultCard("下载（服务器 → 手机）", phase == "下载测速", liveNow, liveAvg, liveElapsed, secs, downRes, ::mbpsText)
                }
            }
            if (phase == "上传测速" || upRes != null) {
                item("up") {
                    SpeedResultCard("上传（手机 → 服务器）", phase == "上传测速", liveNow, liveAvg, liveElapsed, secs, upRes, ::mbpsText)
                }
            }
        }
    }
}

@Composable
private fun SpeedResultCard(
    title: String,
    live: Boolean,
    now: Double,
    avg: Double,
    elapsedMs: Long,
    secs: Int,
    flow: SpeedTest.Flow?,
    fmt: (Double) -> String,
) {
    val scheme = MiuixTheme.colorScheme
    HyperGroup(title = title) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (live || flow == null) {
                Text("%.1f Mbps".format(now), style = MiuixTheme.textStyles.title2, fontWeight = FontWeight.Bold, color = scheme.primary)
                Text("平均 %.1f Mbps · 已测 %d / %d 秒".format(avg, elapsedMs / 1000, secs), style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary)
                LinearProgressIndicator(
                    progress = (elapsedMs / (secs * 1000f)).coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text("稳定速度 ${fmt(flow.stableMbps)}", style = MiuixTheme.textStyles.title4, fontWeight = FontWeight.SemiBold, color = scheme.primary)
                Text("全程平均 ${fmt(flow.avgMbps)} · 峰值 ${fmt(flow.peakMbps)}", style = MiuixTheme.textStyles.body2, color = scheme.onSurface)
                Text("共 ${formatSize(flow.bytes)} · %.1f 秒".format(flow.ms / 1000.0), style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary)
            }
        }
    }
}

// ---------------------------------------------------------------- 存储与缓存

private val CACHE_LIMITS = listOf(512, 1024, 2048, 3072)

@Composable
fun StorageSettingsPage(c: AppContainer, onBack: () -> Unit, onRestart: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by c.settings.state.collectAsState()
    val isLocal by c.session.local.collectAsState()
    val scheme = MiuixTheme.colorScheme

    var usedMap by remember { mutableStateOf<Map<CacheBudget.Kind, Long>>(emptyMap()) }
    var demandMap by remember { mutableStateOf<Map<CacheBudget.Kind, Double>>(emptyMap()) }
    var playbackCount by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }

    LaunchedEffect(tick) {
        withContext(Dispatchers.IO) {
            val u = CacheBudget.measure(ctx).toMutableMap()
            u[CacheBudget.Kind.Image] = SingletonImageLoader.get(ctx).diskCache?.size ?: u[CacheBudget.Kind.Image] ?: 0L
            u[CacheBudget.Kind.Video] = runCatching { VideoCache.size(ctx) }.getOrDefault(u[CacheBudget.Kind.Video] ?: 0L)
            val d = CacheBudget.demand(ctx)
            val pb = c.playback.count()
            usedMap = u; demandMap = d; playbackCount = pb
        }
    }

    val plan = CacheBudget.current
    val totalUsed = usedMap.values.sum()
    val imagesBytes = (usedMap[CacheBudget.Kind.Thumb] ?: 0L) + (usedMap[CacheBudget.Kind.Image] ?: 0L)
    val videoBytes = usedMap[CacheBudget.Kind.Video] ?: 0L

    HyperPage(title = "存储与缓存", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            item("budget") {
                HyperGroup(title = "本地缓存占用") {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(formatSize(totalUsed), style = MiuixTheme.textStyles.title2, fontWeight = FontWeight.Bold, color = scheme.onSurface)
                            Text("/ ${formatSize(plan.total)}", style = MiuixTheme.textStyles.body2, color = scheme.onSurfaceVariantSummary)
                        }
                        val kindColors = mapOf(
                            CacheBudget.Kind.Thumb to scheme.primary,
                            CacheBudget.Kind.Image to Color(0xFF22B8CF),
                            CacheBudget.Kind.Video to Color(0xFFA855F7),
                            CacheBudget.Kind.Api to Color(0xFFFFA726),
                        )
                        CacheBudget.Kind.entries.forEach { k ->
                            val u = usedMap[k] ?: 0L
                            val q = plan[k].coerceAtLeast(1L)
                            val col = kindColors[k] ?: scheme.primary
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(col))
                                    Spacer(Modifier.size(8.dp))
                                    Text(k.label, style = MiuixTheme.textStyles.body2, color = scheme.onSurface, modifier = Modifier.weight(1f))
                                    Text("${formatSize(u)} / ${formatSize(q)}", style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary)
                                }
                                LinearProgressIndicator(
                                    progress = (u.toFloat() / q.toFloat()).coerceIn(0f, 1f),
                                    colors = ProgressIndicatorDefaults.progressIndicatorColors(foregroundColor = col),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
            item("limit") {
                HyperGroup(title = "缓存上限") {
                    HyperChoiceRow(
                        "本地缓存总上限", "重启应用后生效", s.cacheLimitMb.coerceIn(512, 3072),
                        CACHE_LIMITS.map { m -> m to ((if (m >= 1024) "${m / 1024} GB" else "$m MB") + if (m == 3072) "（最大）" else "") },
                    ) { v -> c.settings.update { copy(cacheLimitMb = v) } }
                    if (s.cacheLimitMb * 1024L * 1024L != plan.limit) {
                        HyperActionRow("立即重启应用", "应用新的缓存上限", onAction = onRestart)
                    }
                }
            }
            item("clear") {
                HyperGroup(title = "清理缓存与记录") {
                    HyperActionRow("清除图片缓存", "当前占用 ${formatSize(imagesBytes)}", confirmText = "删除已缓存的缩略图与图片？") {
                        scope.launch(Dispatchers.IO) {
                            val l = SingletonImageLoader.get(ctx)
                            l.diskCache?.clear(); l.memoryCache?.clear()
                            java.io.File(ctx.cacheDir, "web-thumbs").deleteRecursively()
                            tick++
                        }
                    }
                    HyperActionRow("清除视频缓存", "当前占用 ${formatSize(videoBytes)}", confirmText = "删除已缓存的视频片段？") {
                        scope.launch(Dispatchers.IO) { VideoCache.clear(ctx); tick++ }
                    }
                    HyperActionRow("清除全部缓存", "共 ${formatSize(totalUsed)}", danger = true, confirmText = "删除所有图片、视频和列表缓存？") {
                        scope.launch(Dispatchers.IO) {
                            val l = SingletonImageLoader.get(ctx)
                            l.diskCache?.clear(); l.memoryCache?.clear()
                            java.io.File(ctx.cacheDir, "web-thumbs").deleteRecursively()
                            VideoCache.clear(ctx)
                            CacheBudget.dir(ctx, CacheBudget.Kind.Api).listFiles()?.forEach { it.delete() }
                            tick++
                        }
                    }
                    HyperActionRow("清除浏览位置记录", "所有文件夹下次从开头打开", confirmText = "清除所有浏览位置记录？") {
                        scope.launch { c.viewState.clearAll(); if (!isLocal) runCatching { c.api.clearSyncedViews() }; Toast.makeText(ctx, "已清除浏览位置", Toast.LENGTH_SHORT).show() }
                    }
                    HyperActionRow("清除播放进度记录", "本机 $playbackCount 条", confirmText = "清除所有视频播放进度？") {
                        scope.launch { c.playback.clearAll(); if (!isLocal) runCatching { c.api.clearSyncedPlayback() }; tick++; Toast.makeText(ctx, "已清除播放进度", Toast.LENGTH_SHORT).show() }
                    }
                    if (!isLocal) {
                        HyperActionRow("重新生成随机序列", "让服务端重新生成随机序列", confirmText = "清除服务端随机序列并重新生成？") {
                            scope.launch {
                                runCatching { c.api.randomReset(); c.settings.update { copy(randomSeed = 0) } }
                                Toast.makeText(ctx, "已重置随机序列", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    HyperActionRow("恢复默认设置", "不影响登录状态和浏览记录", danger = true, confirmText = "恢复全部设置为默认值？") {
                        c.settings.reset()
                        Toast.makeText(ctx, "已恢复默认设置", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 服务器管理 & 远程配置

@Composable
fun AccountSettingsPage(c: AppContainer, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val servers by c.session.servers.collectAsState()
    val activeId by c.session.activeId.collectAsState()
    val isLocal by c.session.local.collectAsState()
    val pin by c.session.pin.collectAsState()
    val scheme = MiuixTheme.colorScheme

    var renameTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var renameText by remember { mutableStateOf("") }

    HyperPage(title = "服务器管理", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            item("servers") {
                HyperGroup(title = "已保存的服务器") {
                    servers.forEach { entry ->
                        val active = entry.id == activeId
                        Column(Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Column(Modifier.weight(1f)) {
                                        Text(entry.name, style = MiuixTheme.textStyles.headline1, color = scheme.onSurface)
                                        Text(entry.host, style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary)
                                    }
                                    if (active) {
                                        Box(Modifier.clip(RoundedCornerShape(50)).background(scheme.primary.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                                            Text("当前使用", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = scheme.primary)
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (!active) {
                                        HyperFilterPill("切换", false, onClick = {
                                            scope.launch { c.session.switchTo(entry.id) }
                                        })
                                    }
                                    if (!entry.isLocal) {
                                        HyperFilterPill("重命名", false, onClick = {
                                            renameText = entry.name
                                            renameTarget = entry.id to entry.name
                                        })
                                    }
                                    if (entry.loggedIn && !entry.isLocal) {
                                        HyperFilterPill("退出登录", false, onClick = {
                                            scope.launch {
                                                if (active) runCatching { c.api.logout() }
                                                c.session.forget(entry.id)
                                            }
                                        })
                                    }
                                    HyperFilterPill("删除", false, onClick = {
                                        scope.launch { c.session.remove(entry.id) }
                                    })
                                }
                            }
                            HyperDivider()
                        }
                    }
                    HyperActionRow("添加服务器", "连接另一台 MediaHub 服务器") {
                        scope.launch { c.session.deactivate() }
                    }
                }
            }
            if (!isLocal) {
                val cur = servers.firstOrNull { it.id == activeId }
                if (cur != null) {
                    item("cur") {
                        HyperGroup(title = "当前服务器") {
                            HyperInfoRow("名称", cur.name)
                            HyperInfoRow("地址", cur.baseUrl)
                            if (cur.user.isNotEmpty()) HyperInfoRow("账号", cur.user)
                            if (!pin.isNullOrEmpty()) HyperInfoRow("证书指纹 (SHA-256)", pin.orEmpty(), monoValue = true)
                        }
                    }
                }
            }
        }
    }

    HyperGlassDialog(
        show = renameTarget != null,
        title = "重命名服务器",
        onDismissRequest = { renameTarget = null },
    ) {
        TextField(value = renameText, onValueChange = { renameText = it }, label = "显示名称", singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HyperButton("取消", { renameTarget = null }, primary = false, modifier = Modifier.weight(1f))
            HyperButton("保存", {
                val id = renameTarget?.first
                renameTarget = null
                if (id != null && renameText.isNotBlank()) {
                    scope.launch { c.session.rename(id, renameText); Toast.makeText(ctx, "已重命名", Toast.LENGTH_SHORT).show() }
                }
            }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun ServerConfigPage(c: AppContainer, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val isLocal by c.session.local.collectAsState()
    val scheme = MiuixTheme.colorScheme

    var status by remember { mutableStateOf<JsonObject?>(null) }
    var config by remember { mutableStateOf<ServerConfiguration?>(null) }
    val changes = remember { mutableStateMapOf<String, JsonElement>() }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<ServerConfigField?>(null) }
    var editText by remember { mutableStateOf("") }

    fun refresh() {
        if (isLocal) return
        busy = true; message = ""
        scope.launch {
            try {
                status = c.api.serverManagementStatus()
                config = runCatching { c.api.serverConfiguration() }.getOrNull()
            } catch (e: Exception) {
                message = friendlyError(e)
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) { refresh() }

    HyperPage(title = "服务器状态与配置", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            if (isLocal) {
                item("local") { HyperNoteCard("本地媒体模式没有服务器配置。") }
                return@HyperList
            }
            if (message.isNotEmpty()) {
                item("msg") { HyperNoteCard(message) }
            }
            val st = status
            if (st != null) {
                item("st") {
                    val jobs = st["jobs"]?.jsonObject
                    HyperGroup(title = "运行状态") {
                        HyperInfoRow("服务版本", st["version"]?.jsonPrimitive?.content.orEmpty())
                        HyperInfoRow("运行时间", "${(st["uptimeSec"]?.jsonPrimitive?.intOrNull ?: 0) / 60} 分钟")
                        HyperInfoRow("媒体 / 文件夹", "${st["media"]?.jsonPrimitive?.intOrNull ?: 0} / ${st["dialogs"]?.jsonPrimitive?.intOrNull ?: 0}")
                        if (jobs != null) {
                            HyperInfoRow("存储优化", "排队 ${jobs["queued"]?.jsonPrimitive?.intOrNull ?: 0} · 待替换 ${jobs["done"]?.jsonPrimitive?.intOrNull ?: 0}")
                        }
                    }
                }
            }
            item("ops") {
                HyperGroup(title = "操作") {
                    HyperActionRow("刷新状态", enabled = !busy && changes.isEmpty()) { refresh() }
                    HyperActionRow("重新扫描媒体库", enabled = !busy) {
                        scope.launch {
                            busy = true
                            runCatching { c.api.rescanServer() }.onSuccess { message = "已请求重新扫描" }.onFailure { message = friendlyError(it) }
                            busy = false
                        }
                    }
                    if (st?.get("restartAvailable")?.jsonPrimitive?.booleanOrNull == true) {
                        HyperActionRow("重启服务器", "连接将短暂断开", danger = true, confirmText = "确定要重启服务器吗？", enabled = !busy && changes.isEmpty()) {
                            scope.launch {
                                busy = true
                                runCatching { c.api.restartServer() }.onSuccess { message = "重启请求已提交" }.onFailure { message = friendlyError(it) }
                                busy = false
                            }
                        }
                    }
                }
            }
            val cfg = config
            if (cfg != null) {
                val grouped = cfg.fields.groupBy { it.group }
                grouped.forEach { (groupName, fields) ->
                    item("cfg:$groupName") {
                        HyperGroup(title = groupName) {
                            fields.forEach { f ->
                                val curVal = changes[f.key] ?: f.value
                                if (f.kind == "bool") {
                                    HyperSwitchRow(
                                        checked = curVal.jsonPrimitive.booleanOrNull == true,
                                        onCheckedChange = { on -> changes[f.key] = JsonPrimitive(on) },
                                        title = f.title,
                                        enabled = !busy,
                                    )
                                } else {
                                    val label = when (f.kind) {
                                        "roots" -> "${(curVal as? JsonArray)?.size ?: 0} 个目录"
                                        "lines" -> "${(curVal as? JsonArray)?.size ?: 0} 项"
                                        else -> (curVal as? JsonPrimitive)?.content ?: "未设置"
                                    }
                                    HyperArrowRow(title = f.title, endText = label, seamless = false, enabled = !busy) {
                                        editText = when (f.kind) {
                                            "lines" -> (curVal as? JsonArray)?.joinToString("\n") { it.jsonPrimitive.content }.orEmpty()
                                            "roots" -> (curVal as? JsonArray)?.joinToString("\n") { el ->
                                                val o = el.jsonObject
                                                "${o["path"]?.jsonPrimitive?.content.orEmpty()} | ${o["label"]?.jsonPrimitive?.content.orEmpty()}"
                                            }.orEmpty()
                                            else -> (curVal as? JsonPrimitive)?.content.orEmpty()
                                        }
                                        editing = f
                                    }
                                }
                            }
                        }
                    }
                }
                if (changes.isNotEmpty()) {
                    item("save_cfg") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            HyperButton("放弃", { changes.clear() }, primary = false, modifier = Modifier.weight(1f))
                            HyperButton("保存配置 (${changes.size})", {
                                busy = true
                                scope.launch {
                                    try {
                                        c.api.saveServerConfiguration(cfg.revision, changes.toMap())
                                        changes.clear()
                                        message = "配置已保存，重启服务端后生效"
                                        Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show()
                                        refresh()
                                    } catch (e: Exception) {
                                        message = friendlyError(e)
                                    } finally {
                                        busy = false
                                    }
                                }
                            }, busy = busy, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    val ef = editing
    HyperGlassDialog(show = ef != null, title = ef?.title, onDismissRequest = { editing = null }) {
        if (ef != null) {
            if (ef.kind == "choice" && ef.options.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ef.options.forEach { opt ->
                        val on = editText == opt
                        Box(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(if (on) scheme.primary.copy(alpha = 0.16f) else scheme.surfaceVariant)
                                .clickable {
                                    changes[ef.key] = JsonPrimitive(opt)
                                    editing = null
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Text(opt, color = if (on) scheme.primary else scheme.onSurface, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                }
            } else {
                TextField(value = editText, onValueChange = { editText = it }, label = ef.title, singleLine = ef.kind != "roots" && ef.kind != "lines", modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HyperButton("取消", { editing = null }, primary = false, modifier = Modifier.weight(1f))
                    HyperButton("确定", {
                        when (ef.kind) {
                            "number" -> editText.toIntOrNull()?.let { changes[ef.key] = JsonPrimitive(it) }
                            "lines" -> changes[ef.key] = JsonArray(editText.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { JsonPrimitive(it) })
                            "roots" -> changes[ef.key] = JsonArray(
                                editText.lines().filter { it.isNotBlank() }.map { line ->
                                    val parts = line.split("|", limit = 2)
                                    JsonObject(mapOf("path" to JsonPrimitive(parts[0].trim()), "label" to JsonPrimitive(parts.getOrElse(1) { "" }.trim())))
                                },
                            )
                            else -> changes[ef.key] = JsonPrimitive(editText.trim())
                        }
                        editing = null
                    }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 日志与诊断 & 关于

@Composable
fun LogSettingsPage(c: AppContainer, onBack: () -> Unit, onOpenLogView: () -> Unit) {
    val ctx = LocalContext.current
    val s by c.settings.state.collectAsState()
    var sizeBytes by remember { mutableStateOf(AppLog.sizeBytes()) }
    var crashes by remember { mutableStateOf(AppLog.crashFiles()) }

    HyperPage(title = "日志与诊断", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            item("lvl") {
                HyperGroup(title = "记录") {
                    HyperChoiceRow("日志级别", "排查问题时可切到调试模式", s.logLevel, listOf("off" to "关闭", "warn" to "仅错误与警告", "info" to "信息（默认）", "debug" to "调试（详细）")) { v ->
                        c.settings.update { copy(logLevel = v) }
                    }
                    HyperArrowRow("查看日志", "已占用 ${formatSize(sizeBytes)}", onClick = onOpenLogView)
                }
            }
            item("share") {
                HyperGroup(title = "发给开发者") {
                    HyperActionRow("分享日志文件", "打包 zip：设备信息、应用日志、崩溃报告") { AppLog.share(ctx) }
                    HyperActionRow("复制最近日志", "复制到剪贴板") {
                        val n = AppLog.copyRecent(ctx)
                        Toast.makeText(ctx, "已复制 $n 字", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            item("crash") {
                HyperGroup(title = "崩溃报告与清理") {
                    HyperInfoRow("崩溃记录", if (crashes.isEmpty()) "无" else "${crashes.size} 份 · ${crashes.last().name}")
                    HyperActionRow("清除日志", "删除应用日志和崩溃报告", danger = true, confirmText = "清除所有日志和崩溃报告？") {
                        AppLog.clear()
                        sizeBytes = AppLog.sizeBytes()
                        crashes = AppLog.crashFiles()
                        Toast.makeText(ctx, "日志已清除", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
}

@Composable
fun LogViewPage(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val scheme = MiuixTheme.colorScheme
    var text by remember { mutableStateOf<String?>(null) }
    var warnOnly by remember { mutableStateOf(false) }

    fun reload() {
        text = null
        scope.launch(Dispatchers.IO) { text = AppLog.tail(200_000) }
    }
    LaunchedEffect(Unit) { reload() }

    val lines = remember(text, warnOnly) {
        val raw = text?.lines().orEmpty()
        if (!warnOnly) raw else raw.filter { it.contains(" W/") || it.contains(" E/") || it.startsWith(" ") || it.startsWith("\tat ") }
    }

    HyperPage(title = "日志详情", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            item("toolbar") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    HyperFilterPill("全部", !warnOnly, onClick = { warnOnly = false })
                    HyperFilterPill("仅警告和错误", warnOnly, onClick = { warnOnly = true })
                    HyperFilterPill("刷新", false, onClick = ::reload)
                    Spacer(Modifier.weight(1f))
                    Text("${lines.size} 行", style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary)
                }
            }
            if (text == null) {
                item("loading") {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        InfiniteProgressIndicator(Modifier.size(24.dp), color = scheme.primary)
                    }
                }
            } else {
                item("logbox") {
                    SeamlessCard(Modifier.fillMaxWidth(), insideMargin = PaddingValues(12.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            lines.takeLast(600).forEach { line ->
                                val col = when {
                                    line.contains(" E/") -> Color(0xFFE53935)
                                    line.contains(" W/") -> Color(0xFFFFA726)
                                    else -> scheme.onSurface
                                }
                                Text(line.ifEmpty { " " }, fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 14.sp, color = col)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AboutPage(c: AppContainer, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val s by c.settings.state.collectAsState()
    val session by c.session.session.collectAsState()
    val isLocal by c.session.local.collectAsState()
    val dlState by AppUpdater.downloadState.collectAsState()
    val scheme = MiuixTheme.colorScheme

    val ver = remember(ctx) { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty() }.getOrDefault("7.0.0") }
    var serverLabel by remember { mutableStateOf("未连接") }
    var checking by remember { mutableStateOf(false) }
    var latestRel by remember { mutableStateOf<AppUpdater.Release?>(null) }
    var pendingFile by remember { mutableStateOf(AppUpdater.store(ctx).pending(ver)) }
    var sources by remember { mutableStateOf<List<AppUpdater.SourceStatus>?>(null) }
    var expandHistory by remember { mutableStateOf(false) }

    val changelog = remember(ctx) { parseAndroidChangelog(ctx) }

    LaunchedEffect(isLocal, session?.baseUrl) {
        serverLabel = if (isLocal || session == null) "本地媒体" else runCatching {
            val info = c.api.serverInfo(session!!.baseUrl)
            "${info.name} v${info.version}"
        }.getOrDefault("无法连接")
    }
    LaunchedEffect(dlState.file) {
        pendingFile = withContext(Dispatchers.IO) { AppUpdater.store(ctx).pending(ver) }
    }

    HyperPage(
        title = "关于",
        pageBackground = {
            Box(Modifier.fillMaxWidth().height(340.dp)) {
                AboutMeshBackground(Modifier.fillMaxWidth().height(340.dp), monetEnabled = s.monetEnabled || s.colorTheme != "system")
                Box(
                    Modifier.fillMaxWidth().height(340.dp)
                        .background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color.Transparent, 1f to scheme.surface)),
                )
            }
        },
        onBack = onBack,
    ) { padding, scroll ->
        HyperList(padding, scroll) {
            item("hero") {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("本地浏览", style = MiuixTheme.textStyles.title1, fontWeight = FontWeight.Bold, color = scheme.onSurface)
                    Box(Modifier.clip(RoundedCornerShape(50)).background(scheme.primary.copy(alpha = 0.16f)).padding(horizontal = 12.dp, vertical = 4.dp)) {
                        Text("v$ver", style = MiuixTheme.textStyles.footnote1, fontWeight = FontWeight.SemiBold, color = scheme.primary)
                    }
                }
            }
            item("info") {
                HyperGroup {
                    HyperInfoRow("服务端", serverLabel)
                    HyperInfoRow("系统", "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
                    HyperInfoRow("设备", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
                    HyperActionRow("项目主页", "github.com/ack528/MediaHub") {
                        runCatching {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/ack528/MediaHub")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                    HyperActionRow("复制版本信息") {
                        clipboard.setText(AnnotatedString("本地浏览 v$ver · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}"))
                        Toast.makeText(ctx, "已复制版本信息", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            item("update") {
                val rel = latestRel
                val newer = rel != null && AppUpdater.compare(rel.version, ver) > 0
                val summary = when {
                    checking -> "正在同时询问服务端与 GitHub…"
                    rel == null -> "点击检查最新版本"
                    newer -> "发现新版本 v${rel.version}"
                    else -> "已是最新版本 (v$ver)"
                }
                HyperGroup(title = "软件更新") {
                    HyperActionRow(if (checking) "正在检查…" else "检查更新", summary, enabled = !checking) {
                        checking = true
                        scope.launch {
                            try {
                                latestRel = AppUpdater.latest(
                                    server = if (isLocal) null else suspend {
                                        val i = c.api.appUpdate(true)
                                        if (i.latest.isEmpty()) null else {
                                            val base = "https://github.com/${AppUpdater.REPO}/releases/latest/download/"
                                            AppUpdater.Release(
                                                tag = "", version = i.latest, notes = i.notes,
                                                apkUrl = base + "LocalBrowse-${i.latest}.apk", sumUrl = base + "SHA256SUMS.txt",
                                                size = i.size, sha = i.sha256.takeIf { i.ready },
                                                server = AppUpdater.ServerSrc(c.api.appUpdateApkUrl(), i.latest, i.sha256, i.ready, i.progress, i.size),
                                            )
                                        }
                                    },
                                    installed = ver,
                                )
                            } catch (e: Exception) {
                                Toast.makeText(ctx, "检查失败：${friendlyError(e)}", Toast.LENGTH_SHORT).show()
                            } finally {
                                checking = false
                            }
                        }
                    }
                    if (dlState.progress in 0..99) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("正在下载 v${dlState.version} (${dlState.progress}%)", style = MiuixTheme.textStyles.body2, color = scheme.onSurface)
                            LinearProgressIndicator(progress = dlState.progress / 100f, modifier = Modifier.fillMaxWidth())
                        }
                        HyperDivider()
                    }
                    if (pendingFile != null) {
                        val pf = pendingFile!!
                        HyperActionRow("安装已下载的 v${pf.version}", "校验通过，点击调起系统安装器") {
                            val ok = AppUpdater.install(ctx, pf.file)
                            if (!ok) Toast.makeText(ctx, "请允许安装未知应用后再次点击", Toast.LENGTH_SHORT).show()
                        }
                    } else if (newer && rel != null && dlState.progress < 0) {
                        HyperActionRow("下载 v${rel.version}", "支持断点续传与 SHA-256 校验") {
                            AppUpdater.startDownload(c.scope, ctx, rel, c.apiHttp) { null }
                        }
                    }
                    val srcList = listOf("" to "自动（最快）", AppUpdater.DIRECT to "直连 GitHub") +
                        AppUpdater.MIRRORS.map { it to it.removePrefix("https://").trimEnd('/') }
                    HyperChoiceRow("优先下载源", null, s.updateSource, srcList) { v ->
                        c.settings.update { copy(updateSource = v) }
                    }
                    HyperActionRow("测试各下载源速度") {
                        scope.launch {
                            sources = AppUpdater.probeSources { sources = it }
                        }
                    }
                    sources?.forEach { st ->
                        HyperInfoRow(
                            st.name,
                            when {
                                st.testing -> "测试中…"
                                st.ok -> "${st.ms} ms"
                                else -> st.note.ifEmpty { "不通" }
                            },
                        )
                    }
                }
            }
            if (changelog.isNotEmpty()) {
                item("changelog") {
                    val shown = if (expandHistory) changelog else changelog.take(1)
                    HyperGroup(title = "更新说明") {
                        shown.forEach { (vTitle, items) ->
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(vTitle, style = MiuixTheme.textStyles.headline1, color = scheme.onSurface)
                                items.forEach { line ->
                                    Text("• $line", style = MiuixTheme.textStyles.body2, color = scheme.onSurfaceVariantSummary)
                                }
                            }
                            HyperDivider()
                        }
                        if (changelog.size > 1) {
                            HyperActionRow(if (expandHistory) "收起历史版本" else "查看历史版本 (${changelog.size - 1})") {
                                expandHistory = !expandHistory
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun parseAndroidChangelog(ctx: android.content.Context): List<Pair<String, List<String>>> {
    val text = runCatching { ctx.assets.open("changelog.md").bufferedReader(Charsets.UTF_8).use { it.readText() } }.getOrNull() ?: return emptyList()
    val out = ArrayList<Pair<String, MutableList<String>>>()
    var inSection = false
    for (raw in text.lines()) {
        val l = raw.trimEnd()
        when {
            l.startsWith("## ") -> inSection = l.removePrefix("## ").contains("手机端")
            inSection && l.startsWith("### ") -> out += l.removePrefix("### ").trim() to mutableListOf()
            inSection && out.isNotEmpty() && Regex("^\\s*[-*]\\s+").containsMatchIn(l) ->
                out.last().second += inlineClean(l.replace(Regex("^\\s*[-*]\\s+"), "").trim())
        }
    }
    return out
}
