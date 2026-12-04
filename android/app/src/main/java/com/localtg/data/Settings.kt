package com.localtg.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

private val Context.settingsDataStore by preferencesDataStore(name = "app_settings")
private val Context.playbackDataStore by preferencesDataStore(name = "playback_positions")

/**
 * 全部可调设置。字段加默认值,升级时新增字段不会破坏旧数据(解析时忽略未知字段、缺失字段取默认)。
 * 标注"重启生效"的项在创建 HTTP 客户端 / 图片加载器时读取。
 */
@Serializable
data class AppSettings(
	val slideshowSeconds: Float = 5f,
	val slideshowOrder: String = "forward",
    val slideshowBarThickness: Float = 4f,
    val slideshowBarColor: String = DEFAULT_SLIDE_BAR_COLOR,
    val slideshowBarPosition: String = "top",
    val slideshowPhotoIndicator: String = "bar",
    // ---- 外观
    val theme: String = "light",               // light(默认,HeroUI 浅色界面)/ dark / system
    val chatBackground: String = "gradient",   // gradient / plain
    val motion: String = "slide",              // 界面动画:slide(系统风格,默认) / parallax(整屏滑动+视差) / axis(Material 共享轴) / fade(淡入淡出) / off(关闭)
    val darkDefaultApplied: Boolean = false,   // 4.0.0 起默认深色:老用户原来的"跟随系统"(当时的默认值)升级时改成深色,只做一次
    val heroLightApplied: Boolean = false,     // 5.0.0 起界面换成 HeroUI,默认浅色:老用户升级时改一次浅色,之后自己改的不受影响
    val glass: String = "on",                 // 液态玻璃:on(按设备能力,默认) / frosted(只要毛玻璃) / off(关,只画半透明膜)
    // 界面风格与主题配色(6.1.0,docs/29;配色由网页 lib/theme.ts 计算,原生只存设置、用 ThemeColors 里网页发来的结果)
    val uiStyle: String = "glass",             // 界面风格:glass(液态玻璃,默认)/ material / classic / cinema / editorial / bento / monolith / gallery
    val palette: String = "blue",              // 主题配色:blue / green / sky / pink / red / orange / amber / teal / indigo / purple / terracotta / mono / dynamic / custom
    val customHue: Int = 250,                  // 自定义配色的色相 0–359
    val darkTone: String = "auto",             // 深色模式:auto(跟随风格) / black(纯黑) / tinted(带主题色)
    val homeLayout: String = "auto",           // 首页布局:auto(跟随风格) / list / grid(封面网格)
    val fineMotion: Boolean = true,            // 细节动效:弹簧按压回弹、列表入场、标签指示条跟手滑动、登录页入场(页面转场不受影响;界面动画选关闭时也一并关闭)
    val fontScale: Float = 1f,                 // 界面文字缩放(在系统字号之上再乘)
    val avatarShape: String = "round",         // 头像形状:round(圆角方形,默认) / circle / square
    val screenSecure: Boolean = false,         // 禁止截屏 / 录屏,最近任务里不显示画面预览
    // ---- 文件夹列表
    val dialogSort: String = "recent",         // recent(服务端顺序:最近更新) / name / count(媒体数量) / path
    val dialogMinCount: Int = 0,               // 隐藏媒体数少于这个值的文件夹(0 = 不隐藏)
    val dialogSubtitle: String = "last",       // 每行第二行显示:last(最近浏览的文件名，保留旧键兼容) / path(所在路径) / none
    val avatarCover: Boolean = true,           // 头像用文件夹封面;关闭则只显示首字母
    // ---- 浏览
    val defaultSort: String = "auto",          // 文件夹默认排序:auto(服务器按名称、本地按时间) / name / taken / size / type
    val defaultSortDir: String = "auto",       // auto / asc(升序) / desc(降序)
    val gridSpacing: Int = 1,                  // 网格间距(dp)
    val gridThumbWidth: Int = 480,             // 网格缩略图宽度(像素),越大越清晰也越费流量
    val swipeGroups: Boolean = true,           // 主界面左右滑动切换盘符(全部 / C: / D: …)
    val showVideoName: Boolean = true,         // 视频缩略图左下角显示文件名(小字)
    val showDuration: Boolean = true,          // 视频缩略图上显示时长
    val chatSpacing: Int = 3,                  // 聊天流里相邻气泡的间距(dp)
    val bubbleWidth: Int = 72,                 // 聊天流里媒体气泡占屏幕宽度的百分比
    val chatImageWidth: Int = 960,             // 聊天流里图片的清晰度(像素宽度)
    val defaultColumns: Int = 3,               // 网格默认列数(各文件夹自己记住的优先)
    val newestAtBottom: Boolean = true,        // 旧字段，仅保留设置兼容；各模式现统一使用 defaultSortDir
    val rememberPosition: Boolean = true,      // 记住每个文件夹的浏览位置
    val preloadCount: Int = 48,                // 滑动 / 跳到某处停下后,预加载附近这么多张缩略图(0 = 关闭)
    val pauseThumbsWhenFast: Boolean = true,   // 快速滑动时暂停加载缩略图
    val showDatePills: Boolean = true,         // 聊天流里显示日期胶囊
    // ---- 图片(重启生效)
    val imageDiskCacheMb: Int = 512,           // 旧设置,已不使用:缓存大小由 cacheLimitMb + 智能分配决定(CacheBudget)
    val cacheLimitMb: Int = 3072,              // 本地缓存总上限(MB,最大 3072):缩略图 / 查看器图片 / 视频 / 列表数据按使用情况自动分配
    val imageMemPercent: Int = 20,
    val hardwareBitmaps: Boolean = true,
    val crossfade: Boolean = true,
    val heicMode: String = "server",           // HEIC / HEIF / AVIF 的显示方式:server = 服务端转换(推荐) / native = 手机直接解码
    // ---- 图片查看器
    val viewerPreload: Int = 1,                // 左右各预加载几页
    val viewerImageWidth: Int = 2880,          // 全屏查看时加载的图片宽度(像素)
    val maxZoom: Float = 2f,
    val rightSwipePrev: Boolean = true,        // 查看器里向右滑 = 上一个(和聊天里"上面那条"一致);关闭则向右滑 = 下一个                   // 双击 / 双指放大的上限
    // ---- 视频播放
    val autoplay: Boolean = true,
    val loop: Boolean = false,
    val muted: Boolean = false,
    val speed: Float = 1f,
    val seekBackSec: Int = 10,
    val seekForwardSec: Int = 10,
    val resume: Boolean = true,                // 记住每个视频的播放进度
    val resizeMode: String = "fit",            // fit / fill / zoom
    val controllerTimeoutSec: Int = 4,
    val keepScreenOn: Boolean = true,
    val swipeSeek: Boolean = true,             // 视频页水平滑动 = 快进快退(VLC 方式);关闭则水平滑动切换上 / 下一项
    val randomSeed: Long = 0,                  // 随机浏览用服务端预先准备的第几份随机序列(1..12):不点「重新洗牌」就一直用它,序列不变(0 = 还没选)
    val randomType: Int = 0,                   // 随机浏览:0 全部 / 1 图片 / 2 视频(记住上次的选择)
    // ---- 播放器记住的转码偏好(同步到服务器)、网络测速、更新下载源
    val lanFirst: Boolean = true,              // 内网直连优先:和服务器在同一个局域网时自动改走内网地址(比经过内网穿透快得多),离开再切回
    val autoQuality: Boolean = true,           // 自动画质:网速不够时自动降一档转码(连续卡顿 / 开播前网速明显低于视频码率)
    val rememberPlayback: Boolean = true,      // 记住播放设置(设置 → 视频播放):播放器里选的转码画质 / 编码,切到下一个视频直接用,并同步到服务器(多台手机共用)
    val playerQuality: Int = -1,               // 记住的画质:-1 = 还没选过;0 = 原画(直接播放);>0 = 转码码率(bps,最高 6 Mbps)
    val playerCodec: String = "auto",          // 转码输出编码:auto(服务端能出 H.265 且手机硬解就用 H.265)/ h264 / h265
    val playerPrefAt: Long = 0,                // 这份偏好最后修改的时间(毫秒):和服务器上的比,新的覆盖旧的
    val updateSource: String = "",             // 检查更新的下载源:空 = 自动(直连和镜像里最快的);否则是指定的镜像前缀
    val speedSeconds: Int = 15,                // 测速时长(秒),最少 15
    val speedThreads: Int = 1,                 // 测速连接数:1 = 单连接(最接近播放视频),4 = 多连接(测最大带宽)
    val hapticLevel: Int = 2,                  // 震动反馈:0 关闭 / 1 轻 / 2 标准
    val forceHighRefresh: Boolean = true,      // 应用在前台时强制屏幕保持 120 Hz 及以上(屏幕没有这样的模式就不起作用)
    val barSwipeDp: Int = 40,                  // 功能条上左右滑动切换媒体所需的滑动距离(dp)
    val gestures: Boolean = true,              // 手势:双击快进快退、长按倍速、上下滑动调亮度 / 音量
    val longPressSpeed: Float = 2f,            // 长按画面时的临时倍速
    val swipeSpanSec: Int = 90,                // 手指横扫整个屏幕宽度对应的快进秒数
    val gestureSense: Float = 1.3f,            // 上下滑动调亮度 / 音量的灵敏度(滑满屏幕高度变化 N 倍)
    val resumeRewindSec: Int = 0,              // 续播时往回退几秒,方便接上剧情
    val pauseOnUnplug: Boolean = true,         // 拔掉耳机 / 蓝牙断开时暂停
    val volumeNormalize: Boolean = true,       // 自动音量均衡:不同视频的响度拉到差不多(应用内部乘系数,不改系统音量)
    val seekBarSensitivity: Int = 3,           // 拖动进度条的灵敏度:滑动距离 / 进度条宽度 × 这个数 = 进度变化的比例(相对拖动,不管按在进度条哪里)
    val shortVideoPreload: String = "always",  // 20 秒以内的短视频预加载整个文件:always 总是 / wifi 仅 Wi-Fi / off 关闭
    val shortVideoSeconds: Int = 20,           // 预加载的短视频时长上限(秒)
    val transcodeMaxHeight: Int = 0,          // 服务端转码输出高度上限(0 = 保持原分辨率,只缩小不放大)
    val autoLandscape: Boolean = false,        // 横向视频自动转横屏
    val volumeBoostMb: Int = 0,                // 音量增益(毫贝,1000 = +10 dB),0 = 关闭
    val subtitleScale: Float = 1f,
    val subtitleStyle: String = "system",      // system / outline(描边) / shadow(阴影) / box(黑底) / yellow(黄字描边)
    val subtitleBottom: Int = 8,               // 字幕离底部的距离(占画面高度的百分比)
    val autoNext: Boolean = false,             // 播放完自动切到下一项
    val autoPip: Boolean = false,              // 离开应用时自动进入小窗播放
    val showStats: Boolean = false,            // 播放时显示解码器 / 码率等技术信息
    // ---- 编解码器
    val decoderMode: String = "auto",          // auto / hw_first / sw_first / hw_only / sw_only
    val autoSoftwareFallback: Boolean = true,  // 解码失败时自动改用软解重试
    val decoderFallback: Boolean = true,       // 首选解码器初始化失败时尝试下一个
    val useCompat: Boolean = true,             // 视频能解、只是音轨 / 容器不行时,让服务端做一份兼容版本(视频原样复制、音频转 AAC),之后直接播放,不整条转码
    val videoCacheMb: Int = 1024,              // 旧设置,已不使用:视频缓存的上限由 cacheLimitMb + 智能分配决定(CacheBudget)
    val autoTranscode: Boolean = true,         // 手机解不了(格式 / 编码不支持)时,自动改用服务端转码播放
    val asyncQueueing: String = "auto",        // auto / on / off:MediaCodec 异步队列
    val tunneling: Boolean = false,            // 隧道播放(部分电视 / 手机的硬解可降低功耗,不稳定)
    val maxBitrateMbps: Int = 0,               // 服务端转码的视频码率(Mbps),0 = 自动(按原分辨率);转码只改码率,不改分辨率
    val bufferMode: String = "standard",       // small / standard / large
    val audioLanguage: String = "",            // "" = 跟随系统
    val showSubtitles: Boolean = false,
    val subtitleLanguage: String = "",
    // ---- 画质增强(实验):用自己的 OpenGL 渲染器显示视频,可实时超分 / 补帧 / SDR→HDR
    val enhUpscale: String = "off",            // 旧设置,已不使用:实时超分在 5.1.1 删除(手机上看不出区别)
    val enhFrc: String = "off",                // off / lsfg(LSFG 标准:补到屏幕最高刷新率)/ lsfg_low(LSFG 低功耗:补到 60fps)
    val enhFrcMultiplier: Int = 0,             // 标准模式的补帧倍率:0 = 自动(补到屏幕刷新率),2 ~ 5 = 固定倍数(源 24fps × 3 = 72fps)
    val hwReport: String = "",                 // 最近一次"硬件支持检测"的结果(JSON)
    val lsfgFlowScale: Float = 0.5f,           // LSFG 内部光流精度(越小越快,画质略降)
    val lsfgFp32: Boolean = false,             // LSFG 强制 FP32 着色器(默认 FP16 优先,失败自动退回)
    val lsfgPerf: Boolean = true,              // LSFG 性能模式(3.1P;低功耗模式强制开启)
    val frcTrace: Boolean = true,              // 补帧详细日志(每 2 秒一组汇总 + 异常事件,排查卡顿用)
    val enhFrcAdaptive: Boolean = true,        // 补帧跟不上时自动降低光流精度,最低还不够就停用
    val enhFpsOverlay: Boolean = true,         // 补帧时在画面右上角显示 源帧率 → 输出帧率
    val enhHdr: String = "off",                // off / auto(显示器支持 HDR 才启用)/ on
    val enhPeak: Int = 600,                    // SDR→HDR 的高光峰值亮度(nit)
    val enhAuto: Boolean = true,               // 旧设置,已不使用(超分已删除)
    val enhMaxH: Int = 1080,                   // 旧设置,已不使用(超分已删除)
    // ---- 日志
    val logLevel: String = "info",             // off / warn / info / debug
    // ---- 网络(重启生效)
    val connectTimeoutSec: Int = 5,
    val readTimeoutSec: Int = 30,
    // ---- HyperChanger 风格原生 UI 与动效(7.0.0)
    val interfaceStyle: String = "hyper",             // hyper(MIUIX HyperOS 4) / color(ColorOS 连续曲率)
    val glassMaterial: String = "glass",              // glass(Kyant Backdrop 折射玻璃) / hyper_os_glass(MIUIX 柔光玻璃)
    val monetEnabled: Boolean = false,                // Monet 动态取色
    val colorTheme: String = "system",                // system / 10 套莫兰迪预设 / custom
    val customColor: Int = 0xFF6376B5.toInt(),        // 自定义种子色
    val monetPalette: String = "tonal_spot",          // 9 种 ThemePaletteStyle
    val monetColorSpec: String = "2021",              // 2021(Material 3) / 2025(Expressive)
    val navStyle: String = "hyper_os_floating",       // hyper_os_floating / hyper_os / harmony_os_floating / color_os / liquid_glass
    val navLabelMode: String = "icon_and_text",       // icon_and_text / icon_only / text_only
    val predictiveBackEnabled: Boolean = true,        // 动量预测性返回
    val predictiveBackProgress: Int = 90,             // 预测性返回最大进度(10..100)
    val sharedViewAnimation: Boolean = true,          // 一镜到底无缝展开/收回动画
)

class SettingsStore(private val ctx: Context, private val scope: CoroutineScope) {
    private val key = stringPreferencesKey("v1")

    /** 启动时同步读一次(文件很小),这样图片加载器和 HTTP 客户端创建时就能用上用户的设置。 */
    val state = MutableStateFlow(loadBlocking())

    init { com.localtg.ui.VideoCache.shortMs = state.value.shortVideoSeconds.coerceIn(1, 3600) * 1000L }

    private fun loadBlocking(): AppSettings = runCatching {
        runBlocking { ctx.settingsDataStore.data.first()[key]?.let { AppJson.decodeFromString<AppSettings>(it) } }
    }.getOrNull()?.let { s ->
        // 补帧只保留 LSFG:旧版本的 blend / mc* / flow 等值一律回到"关闭"
        // 非高通处理器不支持补帧:一律关闭
        if (s.enhFrc in setOf("off", "lsfg", "lsfg_low") && (s.enhFrc == "off" || com.localtg.render.Lsfg.deviceSupported)) s else s.copy(enhFrc = "off")
    }?.let { s ->
        // 4.0.0 起默认深色主题:以前的默认值是"跟随系统",没改过的老用户升级后也换成深色(只做一次,之后用户自己改回跟随系统不受影响)
        if (!s.darkDefaultApplied) s.copy(theme = if (s.theme == "system") "dark" else s.theme, darkDefaultApplied = true) else s
    }?.let { s ->
        // 5.0.0 起新界面(HeroUI)默认浅色:只改一次
        if (!s.heroLightApplied) s.copy(theme = "light", heroLightApplied = true) else s
    }?.let { it.copy(
        slideshowSeconds = slideSeconds(it.slideshowSeconds),
        slideshowBarThickness = slideBarThickness(it.slideshowBarThickness),
        slideshowBarColor = parseSlideBarColor(it.slideshowBarColor) ?: DEFAULT_SLIDE_BAR_COLOR,
        slideshowBarPosition = slideBarPosition(it.slideshowBarPosition),
        slideshowPhotoIndicator = slidePhotoIndicator(it.slideshowPhotoIndicator),
    ) } ?: AppSettings(darkDefaultApplied = true, heroLightApplied = true)

    val value: AppSettings get() = state.value

    fun update(block: AppSettings.() -> AppSettings) {
        val old = state.value
        val n = old.block()
        state.value = n
        com.localtg.ui.VideoCache.shortMs = n.shortVideoSeconds.coerceIn(1, 3600) * 1000L
        com.localtg.AppLog.setLevel(n.logLevel)
        runCatching {
            val a = old.toString().substringAfter('(').dropLast(1).split(", ")
            val b = n.toString().substringAfter('(').dropLast(1).split(", ")
            val diff = b.filterIndexed { i, v -> a.getOrNull(i) != v }
            if (diff.isNotEmpty()) com.localtg.AppLog.i("settings", "变更: " + diff.joinToString(", "))
        }
        scope.launch { runCatching { ctx.settingsDataStore.edit { it[key] = AppJson.encodeToString(n) } } }
    }

    fun reset() = update { AppSettings() }
}

/** 每个视频上次播放到哪里(毫秒)。 */
class PlaybackStore(private val ctx: Context, private val ns: () -> String = { "" }) {
    private fun k(id: String, prefix: String) = longPreferencesKey("p_$prefix$id")
    private fun kt(id: String, prefix: String) = longPreferencesKey("pt_$prefix$id") // 这条记录的更新时间,和服务器上的比较谁更新

    suspend fun get(id: String, prefix: String = ns()): Long = runCatching { ctx.playbackDataStore.data.first()[k(id, prefix)] ?: 0L }.getOrDefault(0L)

    /** (进度毫秒, 更新时间毫秒);没有记录是 (0, 0)。 */
    suspend fun getWithTime(id: String, prefix: String = ns()): Pair<Long, Long> = runCatching {
        val d = ctx.playbackDataStore.data.first()
        (d[k(id, prefix)] ?: 0L) to (d[kt(id, prefix)] ?: 0L)
    }.getOrDefault(0L to 0L)

    suspend fun set(id: String, ms: Long, prefix: String = ns(), at: Long = System.currentTimeMillis()) {
        // 进度为 0(看完 / 重新开始)也要记下来并带上时间,换设备时才知道"这是最新的状态"
        runCatching { ctx.playbackDataStore.edit { it[k(id, prefix)] = ms; it[kt(id, prefix)] = at } }
    }

    suspend fun count(): Int = runCatching { ctx.playbackDataStore.data.first().asMap().keys.count { it.name.startsWith("p_") } }.getOrDefault(0)

    suspend fun clearAll() {
        runCatching { ctx.playbackDataStore.edit { it.clear() } }
    }
}
