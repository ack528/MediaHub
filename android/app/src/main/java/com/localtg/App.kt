package com.localtg

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowHardware
import coil3.request.crossfade
import com.localtg.data.Api
import com.localtg.data.Item
import com.localtg.data.SessionStore
import com.localtg.data.buildHttpClients
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import okhttp3.HttpUrl.Companion.toHttpUrl
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath

/** 手写的依赖容器(个人自用,不引入 Hilt)。 */
class AppContainer(app: Application) {
    /** 应用级协程域:界面销毁后仍要完成的保存(例如退出群组时保存浏览位置)用它。 */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
        // 后台任务里漏掉的异常:记日志,不让整个应用崩掉(取消不算错误)
        if (e !is kotlinx.coroutines.CancellationException) AppLog.e("app", "后台任务出错", e)
    })
    val session = SessionStore(app)
    val viewState = com.localtg.data.ViewStateStore(app) { session.ns() }
    val settings = com.localtg.data.SettingsStore(app, scope)
    /** 震动反馈(强度现读设置,改了马上生效)。 */
    val haptics = com.localtg.ui.Haptics(app) { settings.value.hapticLevel }
    /** 每个视频本次运行里固定用一个转码会话标识:切到它之前服务端预热过的转码,播放时才能接上。 */
    private val hlsSids = java.util.concurrent.ConcurrentHashMap<String, String>()
    fun hlsSid(itemId: String): String = hlsSids.getOrPut(itemId) { java.util.UUID.randomUUID().toString().take(8) }
    fun releaseHlsSid(itemId: String) { hlsSids.remove(itemId) }
    val playback = com.localtg.data.PlaybackStore(app) { session.ns() }
    val local = com.localtg.data.LocalMedia(app)
    private val clients = buildHttpClients(session, local, settings.value.connectTimeoutSec, settings.value.readTimeoutSec) { s -> scope.launch { session.clearTokenIf(s.baseUrl) } }
    /** 图片 / 视频 / 播放器用的客户端(大流量)。 */
    val http: OkHttpClient = clients.media
    /** 浏览接口用的客户端:独立的连接池和调度器,不会被缩略图 / 视频流量拖住。 */
    val apiHttp: OkHttpClient = clients.api
    val api = Api(apiHttp, session).also { it.serverRenderHeic = settings.value.heicMode == "server"; it.transcodeMaxHeight = settings.value.transcodeMaxHeight }
    init {
        scope.launch(Dispatchers.IO) {
            val installed = app.packageManager.getPackageInfo(app.packageName, 0).versionName.orEmpty()
            com.localtg.data.AppUpdater.store(app).cleanupInstalled(installed)
            com.localtg.data.UpdatePackageStore(java.io.File(app.cacheDir, "updates")).cleanupInstalled(installed)
        }
        // 设置改变后立即生效的项
        scope.launch { settings.state.map { it.lanFirst }.distinctUntilChanged().drop(1).collect { runCatching { probeRoute() } } } // 开关变了马上生效
        scope.launch { settings.state.collect { api.serverRenderHeic = it.heicMode == "server"; api.transcodeMaxHeight = it.transcodeMaxHeight; com.localtg.data.NetTimeouts.connectSec = it.connectTimeoutSec; com.localtg.data.NetTimeouts.readSec = it.readTimeoutSec; com.localtg.data.AppUpdater.preferred = it.updateSource } }
        // 登录 / 切换服务器后:取服务端能力、预热连接、同步播放器偏好
        scope.launch {
            session.loaded.first { it }
            session.session.map { s -> s?.takeIf { !session.local.value }?.baseUrl }.distinctUntilChanged().collect { base ->
                api.resetCaps()
                com.localtg.data.Route.current.value = null
                com.localtg.data.NetEstimate.reset()
                if (base != null) onServerReady()
            }
        }
        // 旧版本登录的是 http:// 地址;服务器升级为 HTTPS 后原地址连不上,提示重新连接(确认证书指纹)
        scope.launch {
            session.loaded.first { it }
            val s = session.session.value ?: return@launch
            if (!s.baseUrl.startsWith("http://")) return@launch
            if (runCatching { api.serverInfo(s.baseUrl) }.isSuccess) return@launch
            val hu = runCatching { s.baseUrl.toHttpUrl() }.getOrNull() ?: return@launch
            if (runCatching { com.localtg.data.Tls.probe(hu.host, hu.port) }.isSuccess) {
                AppLog.i("app", "服务器已升级为 HTTPS,旧的 http 登录失效,需要重新连接")
                notice.value = "服务器已升级为加密传输(HTTPS),请重新连接并核对证书指纹"
                session.clearToken()
            }
        }
    }

    /**
     * 登录 / 切换服务器后:取服务端能力(同时预热连接),并同步播放器记住的转码偏好(谁最后改的听谁的)。
     * 本地媒体模式没有服务端,什么都不做。
     */
    private val routeMutex = kotlinx.coroutines.sync.Mutex()

    /**
     * 内网直连优先:取服务器的内网 / IPv6 地址,并发探测(TLS 指纹校验通过才算通),比原地址明显更快就切过去;都不通就用原地址。
     * 服务器必须是 HTTPS(内网地址同样要过证书指纹校验,令牌才不会发给冒充这个 IP 的设备)。离开 / 换网络时由 [Net] 回调重新探测。
     */
    suspend fun probeRoute() = routeMutex.withLock {
        val s = session.session.value
        val entry = session.active
        if (isLocal || s == null || entry == null || !settings.value.lanFirst || !s.baseUrl.startsWith("https://")) { com.localtg.data.Route.current.value = null; return@withLock }
        com.localtg.data.Route.current.value = null // 先回到原地址:下面要量原地址的延迟
        var cands = entry.lan
        runCatching { api.addresses() }.onSuccess { a -> cands = a.lan + a.ipv6; session.setLan(entry.id, cands) }
        val base = s.baseUrl.trimEnd('/')
        val urls = cands.map { "https://$it" }.filter { !it.equals(base, ignoreCase = true) }
        if (urls.isEmpty()) return@withLock
        val client = apiHttp.newBuilder().callTimeout(2500, java.util.concurrent.TimeUnit.MILLISECONDS)
            .connectTimeout(1200, java.util.concurrent.TimeUnit.MILLISECONDS).readTimeout(1500, java.util.concurrent.TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false).build()
        suspend fun rtt(u: String): Long? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val t0 = System.nanoTime()
                client.newCall(okhttp3.Request.Builder().url("$u/api/v1/server/info").build()).execute().use { r -> if (r.isSuccessful) (System.nanoTime() - t0) / 1_000_000 else null }
            }.getOrNull()
        }
        val (canon, best) = kotlinx.coroutines.coroutineScope {
            val c0 = async { rtt(base) }
            val rs = urls.map { u -> async { u to rtt(u) } }.awaitAll().filter { it.second != null }.minByOrNull { it.second!! }
            c0.await() to rs
        }
        if (best != null && (canon == null || best.second!! + 3 < canon * 0.85)) {
            com.localtg.data.Route.current.value = best.first
            AppLog.i("route", "内网直连:${best.first.substringAfter("://")} ${best.second}ms(原地址 ${canon?.let { "${it}ms" } ?: "不通"})")
        } else {
            AppLog.i("route", "没有更快的内网线路(候选 ${urls.size} 个,原地址 ${canon?.let { "${it}ms" } ?: "不通"})")
        }
    }

    suspend fun onServerReady() {
        runCatching { api.refreshCaps(true) }.onFailure { AppLog.w("net", "取服务端能力失败(服务端太旧或网络问题)", it); return }
        syncPlayerPrefs()
        runCatching { probeRoute() }
    }

    suspend fun syncPlayerPrefs() {
        if (isLocal || !api.caps.playerPrefs) return
        val namespace = session.ns()
        val server = session.session.value?.baseUrl
        val remote = api.getPlayerPrefRemote()
        if (isLocal || session.ns() != namespace || session.session.value?.baseUrl != server) return
        // The user may have selected a newer quality while this request was in flight.
        val s = settings.value
        if (remote != null && remote.savedAt > s.playerPrefAt) {
            // 服务器上的更新:采用(别的手机选过画质)
            settings.update { copy(playerQuality = if (remote.direct || remote.bitrate <= 0) 0 else remote.bitrate, playerCodec = remote.codec, playerPrefAt = remote.savedAt) }
            AppLog.i("player", "采用服务器上记住的播放画质:${if (remote.direct || remote.bitrate <= 0) "原画" else "转码 ${remote.bitrate / 1000}kbps ${remote.codec}"}")
        } else if (s.playerQuality >= 0 && s.playerPrefAt > (remote?.savedAt ?: 0L)) {
            // 本机的更新:推给服务器,服务端据此做默认值和预热
            runCatching {
                api.putPlayerPref(com.localtg.data.PlayerPref(bitrate = s.playerQuality, codec = if (s.playerCodec == "h265") "h265" else "h264", direct = s.playerQuality == 0, savedAt = s.playerPrefAt))
            }
        }
    }

    /** 聊天页点开查看器时,把当前已加载的条目快照交给查看器。 */
    /** 本地媒体模式(读取手机自己的照片和视频)。 */
    val isLocal: Boolean get() = session.local.value

    /** 登录页顶部的提示(例如服务器升级为加密传输后,旧的 http 登录需要重新连接)。 */
    val notice = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    @Volatile var viewerFeed: com.localtg.data.ViewerFeed = com.localtg.data.ViewerFeed(emptyList())
    /** 查看器里当前停在哪一项:(群组 id, 条目 id)。群组页据此在退出查看器后定位到那一项,处理完置空。 */
    val viewerReturn = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, String>?>(null)
    /** 查看器「在文件夹中定位」:(群组 id, 条目 id),由 HyperShell 响应压栈打开对应文件夹。 */
    val viewerLocate = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, String>?>(null)

    /** 画中画(小窗)状态与播放信息,供 MainActivity 在按 Home 键时判断是否自动进入小窗。 */
    val inPip = kotlinx.coroutines.flow.MutableStateFlow(false)
    @Volatile var videoPlaying: Boolean = false
    @Volatile var videoAspect: Float = 0f

    /** 对话列表缓存,聊天页用来取标题。 */
    /** 已经提示过"服务端版本太旧,不支持同步"(每次启动只提示一次) */
    @Volatile var syncWarned: Boolean = false

    /** 点开群时文件夹列表上的显示顺序(含盘符标签过滤 / 排序 / 隐藏小文件夹),聊天页据此左右滑动切换上一个 / 下一个群 */
    @Volatile var chatSiblings: List<String> = emptyList()

    @Volatile var dialogCache: Map<String, com.localtg.data.Dialog> = emptyMap()
}

class App : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        com.localtg.data.ClientInfo.init(this)
        com.localtg.data.ApiDiskCache.init(this)
        container = AppContainer(this)
        com.localtg.render.Assets.app = applicationContext
        // 网络监听:断网时请求等网络回来;默认网络切换时清掉旧连接、取消卡在旧网络上的接口请求(接口请求会自动重试)
        com.localtg.data.Net.init(this)
        com.localtg.data.Net.onChange = {
            container.http.connectionPool.evictAll()
            container.apiHttp.connectionPool.evictAll()
            container.apiHttp.dispatcher.cancelAll()
            // 新网络上马上建好到服务器的连接(同时刷新能力),之后第一次浏览不用再等握手
            // 换了网络:内网直连的线路和网速估计都作废,稍后重新探测(刚连上 Wi-Fi 时路由器要一会儿才通)
            com.localtg.data.Route.current.value = null
            com.localtg.data.NetEstimate.reset()
            if (!container.isLocal && container.session.session.value != null) container.scope.launch {
                runCatching { container.api.refreshCaps(true) }
                kotlinx.coroutines.delay(800)
                runCatching { container.probeRoute() }
            }
        }
        // 内置了 Lossless.dll 的话,启动时就在后台提取着色器(只有第一次要几秒;之后读缓存),播放补帧时不用再等
        // 带 DLL 的安装包:把 Lossless.dll 保存一份到应用私有目录(之后通过检查更新装发布版,私有数据保留,DLL 还在)
        Thread({ com.localtg.render.Lsfg.keepDll(this) }, "lsfg-keepdll").start()
        if (com.localtg.render.Lsfg.deviceSupported && com.localtg.render.Lsfg.dllBundled(this)) com.localtg.render.Lsfg.prepareAsync(this)
        AppLog.init(this, container.settings.value.logLevel)
        AppLog.installCrashHandler()
        if (container.isLocal && com.localtg.data.LocalMedia.hasPermission(this)) container.local.preload()
        AppLog.i("app", "启动\n" + AppLog.deviceInfo().trimEnd() + "\n设置: " + container.settings.value)
        // 本地缓存:按总上限和近期使用情况给各缓存分配上限(在任何缓存创建之前),之后在后台量一次实际占用;需求统计每 2 分钟写盘一次
        com.localtg.data.CacheBudget.plan(this, container.settings.value.cacheLimitMb)
        com.localtg.data.CacheBudget.measureAsync(this)
        container.scope.launch {
            while (true) { kotlinx.coroutines.delay(120_000); runCatching { com.localtg.data.CacheBudget.flush(this@App) } }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // 退到后台:把还没写盘的缓存需求统计存下来(进程随时可能被回收)
        if (level >= TRIM_MEMORY_UI_HIDDEN) runCatching { com.localtg.data.CacheBudget.flush(this) }
    }

    /** 查看器大图走的网络请求:只有 Coil 磁盘缓存没命中才会到这里,记作"查看器图片"的需求。 */
    private val imageHttp by lazy {
        container.http.newBuilder().addNetworkInterceptor { chain ->
            chain.proceed(chain.request()).also { r -> com.localtg.data.CacheBudget.record(com.localtg.data.CacheBudget.Kind.Image, r.body.contentLength()) }
        }.build()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val s = container.settings.value
        return ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { imageHttp })) }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, s.imageMemPercent / 100.0).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("img").toOkioPath())
                    .maxSizeBytes(com.localtg.data.CacheBudget.current[com.localtg.data.CacheBudget.Kind.Image])
                    .build()
            }
            .eventListenerFactory { _ ->
                object : coil3.EventListener() {
                    override fun onError(request: coil3.request.ImageRequest, result: coil3.request.ErrorResult) {
                        AppLog.w("image", "加载失败 ${request.data}: ${result.throwable.javaClass.simpleName}: ${result.throwable.message}")
                    }
                }
            }
            .allowHardware(s.hardwareBitmaps)
            .crossfade(s.crossfade)
            .build()
    }
}
