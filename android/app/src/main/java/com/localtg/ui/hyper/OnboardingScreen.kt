package com.localtg.ui.hyper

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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Storage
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localtg.AppContainer
import com.localtg.data.LocalMedia
import com.localtg.data.ServerInfo
import com.localtg.data.Session
import com.localtg.data.Tls
import com.localtg.data.friendlyError
import com.localtg.data.normalizeAddress
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrl
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 参照 HyperChanger OobeFlow / AboutMaterialHeader 重构的登录与引导页:
 *  - 顶部 AGSL 动态流光网格背景 + 品牌图标;
 *  - 已保存服务器 SeamlessCard 快速切换;
 *  - 服务器地址探测 + HTTPS TLS 指纹 HyperGlassDialog 确认 + 账密登录 / 本地媒体一键进入。
 */
@Composable
fun OnboardingScreen(
    c: AppContainer,
    requestMediaPermission: suspend () -> Boolean,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MiuixTheme.colorScheme
    val servers by c.session.servers.collectAsState()
    val notice by c.notice.collectAsState()

    var address by remember { mutableStateOf("") }
    var serverInfo by remember { mutableStateOf<ServerInfo?>(null) }
    var resolvedUrl by remember { mutableStateOf("") }
    var fingerprint by remember { mutableStateOf("") }
    var pendingFp by remember { mutableStateOf<String?>(null) }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val last = c.session.lastAddress()
        if (last.isNotEmpty() && address.isEmpty()) address = last
    }

    fun verify(url: String) {
        scope.launch {
            busy = true; error = null
            try {
                serverInfo = c.api.serverInfo(url)
                resolvedUrl = url
            } catch (e: Exception) {
                error = friendlyError(e)
            } finally {
                busy = false
            }
        }
    }

    fun connect() {
        if (address.isBlank() || busy) return
        scope.launch {
            busy = true; error = null
            try {
                val url = normalizeAddress(address)
                var fp = ""
                if (url.startsWith("https://")) {
                    val hu = url.toHttpUrl()
                    fp = Tls.probe(hu.host, hu.port)
                }
                if (fp.isNotEmpty() && !c.session.isTrusted(fp)) {
                    pendingFp = fp
                    resolvedUrl = url
                    busy = false
                    return@launch
                }
                fingerprint = fp
                serverInfo = c.api.serverInfo(url)
                resolvedUrl = url
            } catch (e: Exception) {
                error = friendlyError(e)
            } finally {
                busy = false
            }
        }
    }

    fun login() {
        if (user.isBlank() || pass.isEmpty() || busy) return
        scope.launch {
            busy = true; error = null
            try {
                val r = c.api.login(resolvedUrl, user.trim(), pass, "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
                c.session.save(Session(resolvedUrl, r.token), address, user.trim(), fingerprint.ifEmpty { null })
                c.notice.value = null
                pass = ""
            } catch (e: Exception) {
                error = friendlyError(e)
            } finally {
                busy = false
            }
        }
    }

    fun enterLocal() {
        if (busy) return
        scope.launch {
            busy = true; error = null
            try {
                val ok = LocalMedia.hasPermission(ctx) || requestMediaPermission()
                if (!ok) {
                    error = "需要允许读取照片和视频权限才能浏览本地媒体"
                } else {
                    c.session.enterLocal()
                    c.local.preload()
                }
            } catch (e: Exception) {
                error = friendlyError(e)
            } finally {
                busy = false
            }
        }
    }

    val topPad = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val botPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize().background(scheme.surface)) {
        // 顶部 AGSL 动态流光网格背景(随主题色变色并向底部融入 surface)
        Box(Modifier.fillMaxWidth().height(260.dp + topPad)) {
            AboutMeshBackground(Modifier.fillMaxSize(), monetEnabled = true)
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color.Transparent, 1f to scheme.surface),
                ),
            )
        }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(start = 16.dp, end = 16.dp, top = topPad + 36.dp, bottom = botPad + 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier.size(68.dp).clip(RoundedCornerShape(22.dp)).background(scheme.surfaceContainer.copy(alpha = 0.88f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        rememberVectorPainter(Icons.Rounded.PhotoLibrary),
                        contentDescription = null,
                        modifier = Modifier.size(34.dp),
                        colorFilter = ColorFilter.tint(scheme.primary),
                    )
                }
                Text("本地浏览", style = MiuixTheme.textStyles.title1, fontWeight = FontWeight.Bold, color = scheme.onSurface)
                Text("连接 MediaHub 服务器或直接浏览本机媒体", style = MiuixTheme.textStyles.body2, color = scheme.onSurfaceVariantSummary)
            }

            if (!notice.isNullOrEmpty()) {
                SeamlessCard(Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                    Text(notice.orEmpty(), style = MiuixTheme.textStyles.body2, color = scheme.primary)
                }
            }

            if (serverInfo == null && servers.isNotEmpty()) {
                HyperGroup("已保存的服务器") {
                    servers.forEach { entry ->
                        HyperArrowRow(
                            title = entry.name,
                            summary = "${entry.host} · ${if (entry.isLocal) "本地媒体" else if (entry.loggedIn) "已登录" else "需要重新登录"}",
                            seamless = false,
                            startAction = {
                                Box(
                                    Modifier.size(36.dp).clip(CircleShape).background(scheme.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(
                                        rememberVectorPainter(if (entry.isLocal) Icons.Rounded.PhotoLibrary else Icons.Rounded.Storage),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        colorFilter = ColorFilter.tint(scheme.primary),
                                    )
                                }
                            },
                            onClick = {
                                error = null
                                if (!entry.loggedIn) address = entry.address.ifEmpty { entry.baseUrl }
                                scope.launch {
                                    runCatching { c.session.switchTo(entry.id) }
                                        .onFailure { error = friendlyError(it) }
                                }
                            },
                        )
                    }
                }
            }

            SeamlessCard(Modifier.fillMaxWidth(), insideMargin = PaddingValues(20.dp)) {
                val info = serverInfo
                if (info == null) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("连接服务器", style = MiuixTheme.textStyles.title4, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                        Text("输入 MediaHub 服务器地址（默认端口 8480、TLS 加密传输）", style = MiuixTheme.textStyles.body2, color = scheme.onSurfaceVariantSummary)
                        TextField(
                            value = address,
                            onValueChange = { address = it; error = null },
                            label = "服务器地址（如 192.168.1.20:8480）",
                            singleLine = true,
                            enabled = !busy,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { connect() }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        HyperButton(
                            text = "连接",
                            onClick = ::connect,
                            enabled = address.isNotBlank(),
                            busy = busy,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        HyperButton(
                            text = "读取本地媒体（不连接服务器）",
                            onClick = ::enterLocal,
                            primary = false,
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(info.name, style = MiuixTheme.textStyles.title4, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                        Text("v${info.version} · ${resolvedUrl.removePrefix("https://").removePrefix("http://")}", style = MiuixTheme.textStyles.body2, color = scheme.onSurfaceVariantSummary)
                        TextField(
                            value = user,
                            onValueChange = { user = it; error = null },
                            label = "账号",
                            singleLine = true,
                            enabled = !busy,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        TextField(
                            value = pass,
                            onValueChange = { pass = it; error = null },
                            label = "密码",
                            singleLine = true,
                            enabled = !busy,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { login() }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text("密码仅用于换取加密令牌，不会保存在本机。", style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary)
                        HyperButton(
                            text = "登录",
                            onClick = ::login,
                            enabled = user.isNotBlank() && pass.isNotEmpty(),
                            busy = busy,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        HyperButton(
                            text = "更换服务器",
                            onClick = { serverInfo = null; error = null },
                            primary = false,
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (!error.isNullOrEmpty()) {
                SeamlessCard(Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                    Text(error.orEmpty(), style = MiuixTheme.textStyles.body2, color = Color(0xFFE53935))
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }

    val fp = pendingFp
    HyperGlassDialog(
        show = fp != null,
        title = "确认服务器证书",
        summary = "首次连接这台服务器（或证书已更换），请核对电脑端 MediaHub「网络」页的 SHA-256 指纹：",
        onDismissRequest = { pendingFp = null },
    ) {
        if (fp != null) {
            Box(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.surfaceVariant)
                    .padding(12.dp),
            ) {
                Text(fp, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = scheme.onSurface)
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HyperButton("取消", { pendingFp = null }, primary = false, modifier = Modifier.weight(1f))
                HyperButton(
                    "信任并连接",
                    {
                        val trusted = fp
                        pendingFp = null
                        scope.launch {
                            c.session.trust(trusted)
                            fingerprint = trusted
                            verify(resolvedUrl)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
