package com.localtg.ui

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.provider.Settings
import android.util.Rational
import android.widget.Toast
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.localtg.AppContainer
import com.localtg.AppLog
import com.localtg.data.Item
import com.localtg.ui.tg.LocalSettings
import com.localtg.ui.tg.TgIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloat

/** 查看器级别的界面状态,所有页共享(控制条显示、锁定、方向、睡眠定时)。 */
class ViewerUi {
    /** 当前这一页的视频正在用的转码码率(bps);null = 没在转码。查看器底部的信息条据此显示转码后的预估体积。 */
    val slides = com.localtg.data.SlideshowPlayback()
    val slideshowMode get() = slides.active
    var slideshowPlaying: Boolean
        get() = slides.playing
        set(value) { if (value) slides.resume() else slides.pause() }
    var menuOpen by mutableStateOf(false)
    var photoZoomed by mutableStateOf(false)
    var videoRemaining by mutableFloatStateOf(1f)
    var touching by mutableStateOf(false)
    var dismissMenus by mutableIntStateOf(0)
    var restartVideo by mutableIntStateOf(0)
    var startSlides: (com.localtg.data.SlideshowOptions) -> Unit = {}
    var stopSlides: () -> Unit = {}
    var toggleSlides: () -> Unit = {}
    var nextSlide: () -> Unit = {}
    var slideSource: com.localtg.data.SlideSource? = null
    var capturePosition: () -> Pair<String, Long>? = { null }
    var slideResume: Pair<String, Long>? = null
    var transcodeBps by mutableStateOf<Int?>(null)
    var chrome by mutableStateOf(true)
    var locked by mutableStateOf(false)
    /** 0 = 跟随系统,1 = 横屏,2 = 竖屏 */
    var orientation by mutableIntStateOf(0)
    /** 当前的横屏是"横向视频自动转横屏"设置触发的(翻页时要恢复) */
    var autoRotated = false
    /** 睡眠定时:0 = 未设置,-1 = 当前视频播完后停止,>0 = elapsedRealtime 到点停止 */
    var sleepAt by mutableLongStateOf(0L)
    /** 打开查看器时控制栏的入场已经播过了(之后翻页新出现的页面直接显示) */
    var chromeIntroDone = false
    /** 应用自己转屏之前调用:当前是视频页时把画面截下来,给转屏过渡当替身(见 ViewerRotation.kt)。 */
    var beforeRotate: suspend () -> Unit = {}
}

/** 转屏过渡用的视频画面替身:截图、画面在截图里的位置(增强渲染的表面铺满屏幕,画面居中在里面)、画面宽高比、截图时屏幕是不是横的。 */
internal class RotSnap(val id: String, val img: androidx.compose.ui.graphics.ImageBitmap, val src: androidx.compose.ui.unit.IntRect, val aspect: Float, val landscape: Boolean, val at: Long)

/** 按设置给字幕上样式:大小、描边 / 阴影 / 黑底、离底部的距离。 */
private fun styleSubtitles(v: PlayerView, cfg: com.localtg.data.AppSettings) {
    val sv = v.subtitleView ?: return
    if (cfg.subtitleScale == 1f) sv.setUserDefaultTextSize() else sv.setFractionalTextSize(androidx.media3.ui.SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * cfg.subtitleScale)
    val white = android.graphics.Color.WHITE
    val clear = android.graphics.Color.TRANSPARENT
    when (cfg.subtitleStyle) {
        "outline" -> sv.setStyle(androidx.media3.ui.CaptionStyleCompat(white, clear, clear, androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE, android.graphics.Color.BLACK, null))
        "shadow" -> sv.setStyle(androidx.media3.ui.CaptionStyleCompat(white, clear, clear, androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW, android.graphics.Color.BLACK, null))
        "box" -> sv.setStyle(androidx.media3.ui.CaptionStyleCompat(white, 0xB0000000.toInt(), clear, androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_NONE, white, null))
        "yellow" -> sv.setStyle(androidx.media3.ui.CaptionStyleCompat(0xFFFFE600.toInt(), clear, clear, androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE, android.graphics.Color.BLACK, null))
        else -> sv.setUserDefaultStyle()
    }
    sv.setBottomPaddingFraction(cfg.subtitleBottom / 100f)
}

internal fun Context.findActivity(): Activity? {
    var c: Context = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

private data class TrackOpt(val group: Tracks.Group, val index: Int, val label: String, val selected: Boolean)
private data class Hud(val icon: ImageVector?, val text: String, val progress: Float? = null)

private fun langName(l: String?): String? =
    if (l.isNullOrEmpty() || l == "und") null else Locale.forLanguageTag(l).getDisplayLanguage(Locale.CHINESE).ifEmpty { l }

private fun codecName(mime: String?): String? = mime?.substringAfter('/')?.removePrefix("x-")?.uppercase()

private fun trackOpts(tracks: Tracks, type: Int): List<TrackOpt> {
    val out = mutableListOf<TrackOpt>()
    var n = 0
    tracks.groups.filter { it.type == type }.forEach { g ->
        for (i in 0 until g.length) {
            val f = g.getTrackFormat(i)
            n++
            val parts = listOfNotNull(
                f.label, langName(f.language), codecName(f.sampleMimeType ?: f.codecs),
                if (type == C.TRACK_TYPE_AUDIO && f.channelCount > 0) "${f.channelCount}ch" else null,
                if (type == C.TRACK_TYPE_VIDEO && f.height > 0) "${f.height}p" else null,
            ).distinct()
            out += TrackOpt(g, i, parts.joinToString(" · ").ifEmpty { "轨道 $n" }, g.isTrackSelected(i))
        }
    }
    return out
}

/** 视频分辨率(短边像素)对应的默认转码码率(bps)。转码不改分辨率,只按这个码率压缩。 */
private fun bitrateFor(h: Int): Int = when {
    h <= 480 -> 1_500_000
    h <= 720 -> 3_000_000
    else -> 6_000_000 // 只提供 6 Mbps 及以下的转码档位;更高分辨率的也按 6M 转(码率再高不如直接播原文件)
}

/** 转码码率:设置里指定了就用,否则按原视频分辨率自动。 */
private fun autoBitrate(item: Item, s: com.localtg.data.AppSettings): Int =
    if (s.maxBitrateMbps > 0) minOf(s.maxBitrateMbps, 6) * 1_000_000
    else bitrateFor(minOf(item.w ?: 1920, item.h ?: 1080).let { if (it <= 0) 1080 else it })

private fun fmt(ms: Long): String {
    val s = (ms.coerceAtLeast(0)) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/** 视频页:操作方式参照 VLC —— 左半屏上下滑调亮度、右半屏上下滑调音量、水平滑动快进快退、
 *  双击两侧 ±N 秒(连续点击累加)、双击中间暂停、长按倍速、双指捏合切换画面比例。 */
@Composable
fun VideoPage(
    item: Item, c: AppContainer, isCurrent: Boolean, ui: ViewerUi,
    onBack: () -> Unit, onPrev: (() -> Unit)?, onNext: (() -> Unit)?, onEnded: () -> Unit, onSlideError: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val act = remember(ctx) { ctx.findActivity() }
    val cfg = LocalSettings.current
    val hap = LocalHaptics.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val inPip by c.inPip.collectAsState()

    val ns = remember { c.session.ns() }
    val base0 = remember { c.session.session.value?.baseUrl } // 打开时是哪台服务器(进度要同步回它)
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    androidx.compose.runtime.SideEffect {
        if (isCurrent) {
            ui.capturePosition = { item.id to (player?.currentPosition ?: 0L) }
            if (player != null && !ui.slides.preparing && ui.slideResume?.first == item.id) ui.slideResume = null
        }
    }
    var firstFrame by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var useSoftware by remember(item.id) { mutableStateOf(false) }       // 硬解失败后自动改软解重试一次
    var modeOverride by remember(item.id) { mutableStateOf<String?>(null) } // 用户手动指定解码方式
    var forceTry by remember(item.id) { mutableStateOf(false) } // 服务端判定文件损坏时,用户选择"仍然尝试播放"
    val blocked = item.brokenLabel() != null && (item.size == 0L || !forceTry)
    // null = 直接播放原文件;否则请服务端按这个码率(bps)转码,分辨率不变。
    // 开了「记住画质」:上一个视频选了 1.5M 转码,切到下一个视频就直接用 1.5M(服务端也已经在预热它了),不用再手动选。
    // Adjacent pages are composed before a manual choice. Re-entering a page must read the latest preference.
    var transcodeBitrate by remember(item.id, isCurrent) { mutableStateOf<Int?>(initialTranscode(c, item)) }
    var manuallySelectedQuality by remember(item.id, isCurrent) { mutableStateOf(com.localtg.data.hasRememberedQuality(c.settings.value)) }
    // 兼容版本(服务端 3.2.0 起):视频手机能解、只是音轨 / 容器不行的,服务端做一份"视频原样复制 + 音频转 AAC"的 MP4,之后直放。
    var compatUrl by remember(item.id) { mutableStateOf<String?>(null) }
    // 需要兼容版本的视频,先查服务端有没有、没查完不创建播放器(免得先试直放,再切)
    var compatChecked by remember(item.id) { mutableStateOf(!(cfg.useCompat && !c.isLocal && c.api.caps.compat && com.localtg.data.DeviceMedia.needsCompat(item.video))) }
    var audioBroken by remember(item.id) { mutableStateOf(false) }   // 有音轨但手机一条都解不了:会"有画面没声音",也走兼容版本
    val sid = remember(item.id) { c.hlsSid(item.id) } // 每个视频固定一个会话标识:服务端预热的转码,播放时才能接上
    val stalls = remember(item.id) { com.localtg.data.StallTracker() }      // 自动画质:卡顿统计
    val lastSeek = remember(item.id) { longArrayOf(0L) }                    // 最近一次用户拖动进度的时间:拖动引起的缓冲不算卡顿
    var tCodec by remember(item.id, isCurrent) { mutableStateOf(com.localtg.data.DeviceCodecs.resolveCodec(c.settings.value.playerCodec, c.api.caps.codecs)) }
    var resumeMs by remember(item.id) { mutableLongStateOf(-1L) }        // -1 = 还没读取保存的进度
    var preservePosition by remember { mutableStateOf(false) }
    var appliedRestart by remember { mutableIntStateOf(ui.restartVideo) }

    var stats by remember { mutableStateOf("") }
    var enhStats by remember { mutableStateOf("") }
    var frcText by remember { mutableStateOf("") }
    val meter = remember { LoadMeter() }
    /** 当前播放器的自动音量均衡处理器(菜单里显示 ×系数、开关) */
    var normalizer by remember { mutableStateOf<LoudnessNormalizer?>(null) }
    LaunchedEffect(cfg.volumeNormalize, normalizer) { normalizer?.enabled = cfg.volumeNormalize }
    var loadLine1 by remember { mutableStateOf("") } // 加载提示:速度
    var loadLine2 by remember { mutableStateOf("") } // 加载提示:预计剩余时间
    var enhView by remember { mutableStateOf<com.localtg.render.EnhancedVideoView?>(null) }
    val decoderName = remember { arrayOf("") }
    val dropped = remember { longArrayOf(0) }

    // 播放状态(监听器更新)
    var playing by remember { mutableStateOf(false) }
    var state by remember { mutableIntStateOf(Player.STATE_IDLE) }
    var speed by remember { mutableFloatStateOf(cfg.speed) }
    var tracks by remember { mutableStateOf(Tracks.EMPTY) }
    var loop by remember { mutableStateOf(cfg.loop && !ui.slideshowMode) }
    var resize by remember(cfg.resizeMode) { mutableStateOf(cfg.resizeMode) }
    var abA by remember(item.id) { mutableStateOf<Long?>(null) }
    var abB by remember(item.id) { mutableStateOf<Long?>(null) }
    var hud by remember { mutableStateOf<Hud?>(null) }
    var hudTick by remember { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf("") }   // audio / text / speed / sleep / jump / info
    var panel by remember { mutableStateOf("") }   // 右上角菜单:"" 关闭 / main / speed / sub / audio / loop / enhance / quality / sleep / more
    androidx.compose.runtime.SideEffect { if (isCurrent) ui.menuOpen = panel.isNotEmpty() }
    LaunchedEffect(ui.dismissMenus) { panel = "" }

    var remaining by remember { mutableStateOf(false) }

    fun showHud(h: Hud) { hud = h; hudTick++ }
    LaunchedEffect(hudTick) { if (hud != null) { delay(900); hud = null } }

    // 兼容版本:服务端有做好的就直放它(画质无损、可随意拖动);没有就请求制作,这一次先用转码播放,下次直放。
    suspend fun applyCompat(positionMs: Long?) {
        val st = c.api.compatStatus(item)
        if (st.ready) {
            positionMs?.let { resumeMs = it }
            compatUrl = c.api.compatUrl(item)
            AppLog.i("player", "使用兼容版本(视频原样复制,音频 AAC) ${item.name}")
            showHud(Hud(HeroIcons.Speed, "已使用兼容版本(画质无损)"))
            return
        }
        val prep = if (st.state == "preparing") st else c.api.compatPrepare(item)
        AppLog.i("player", "兼容版本还没有(${prep.state}${if (prep.err.isNotEmpty()) ": " + prep.err else ""}),这次先转码播放")
        if (transcodeBitrate == null && cfg.autoTranscode && c.api.transcodeOk) {
            positionMs?.let { resumeMs = it }
            transcodeBitrate = autoBitrate(item, cfg)
            showHud(Hud(HeroIcons.Speed, if (prep.state == "failed") "手机无法直接播放,已改用服务端转码" else "音轨 / 容器手机不支持,先用转码播放;服务端正在后台生成兼容版本,下次直接播放"))
        }
    }
    LaunchedEffect(isCurrent, item.id, compatChecked) {
        if (isCurrent && !compatChecked) { runCatching { applyCompat(null) }; compatChecked = true }
    }
    LaunchedEffect(audioBroken) {
        if (audioBroken && isCurrent && transcodeBitrate == null && compatUrl == null && cfg.useCompat && !c.isLocal && c.api.caps.compat) {
            runCatching { applyCompat(player?.currentPosition) }
        }
    }

    // 读取上次播放进度(只在成为当前页时读一次)
    LaunchedEffect(isCurrent, item.id) {
        if (isCurrent && resumeMs < 0) {
            // 服务器和本机各有一份进度时,以"最后更新的时间"为准(哪个终端最后看的就接着哪个);没有记录或连不上就用本机的
            val carry = ui.slideResume?.takeIf { it.first == item.id }
            resumeMs = if (carry != null) { ui.slideResume = null; preservePosition = true; carry.second } else if (ui.slideshowMode || !cfg.resume) 0L else {
                val (lp, lt) = c.playback.getWithTime(item.id, ns)
                val remote = if (c.isLocal) null else kotlinx.coroutines.withTimeoutOrNull(2000) { c.api.getPlaybackRemote(item.id) }
                when {
                    remote != null && remote.savedAt >= lt -> remote.posMs
                    remote != null -> { c.scope.launch { runCatching { c.api.putPlayback(item.id, lp, lt) } }; lp } // 本机的更新 → 同步上去
                    else -> lp
                }
            }
        }
    }

    DisposableEffect(isCurrent, item.id, useSoftware, modeOverride, transcodeBitrate, tCodec, blocked, resumeMs >= 0, compatChecked, compatUrl) {
        var p: ExoPlayer? = null
        var disposed = false
        val loudness = arrayOfNulls<android.media.audiofx.LoudnessEnhancer>(1)
        if (isCurrent && resumeMs >= 0 && !blocked && compatChecked) {
            meter.reset()
            // 自动音量均衡:这个视频上次测好的系数直接拿来用(从第一帧起就固定);没有就开头约 3 秒有声内容测一次、之后固定
            val norm = LoudnessNormalizer(LoudnessMemory.get(ctx, item.id)).apply { enabled = c.settings.value.volumeNormalize }
            normalizer = norm
            val pl = createPlayer(ctx, c, c.settings.value, useSoftware, modeOverride, meter, norm)
            p = pl
            pl.addListener(object : Player.Listener {
                // 音量增益:挂在播放器的音频会话上
                override fun onAudioSessionIdChanged(audioSessionId: Int) {
                    val mb = c.settings.value.volumeBoostMb
                    runCatching { loudness[0]?.release() }
                    loudness[0] = null
                    if (mb > 0 && audioSessionId != C.AUDIO_SESSION_ID_UNSET) runCatching {
                        loudness[0] = android.media.audiofx.LoudnessEnhancer(audioSessionId).apply { setTargetGain(mb); enabled = true }
                    }.onFailure { AppLog.w("player", "音量增益不可用: ${it.message}") }
                }
            })
            var netRetries = 0 // 网络中断后自动恢复的次数(出了首帧清零)
            pl.playbackParameters = pl.playbackParameters.withSpeed(speed)
            pl.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            pl.addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() { if (disposed) return; firstFrame = true; error = null; netRetries = 0; AppLog.i("player", "首帧 ${item.name}") }
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    if (!disposed && ui.slideshowMode && isCurrent && !ui.menuOpen && !ui.slides.preparing && pl.playbackState != Player.STATE_ENDED) {
                        if (!playWhenReady) ui.slides.pause() else ui.slides.resume()
                    }
                }
                override fun onIsPlayingChanged(isPlaying: Boolean) { if (disposed) return; playing = isPlaying; c.videoPlaying = isPlaying }
                override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                    if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) lastSeek[0] = android.os.SystemClock.elapsedRealtime()
                }
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (disposed) return
                    state = playbackState
                    // 自动画质:出过首帧之后又进入缓冲(不是用户拖动进度)= 一次卡顿
                    val nowMs = android.os.SystemClock.elapsedRealtime()
                    if (playbackState == Player.STATE_BUFFERING && firstFrame && nowMs - lastSeek[0] > 4000) stalls.onStallStart(nowMs)
                    else if (playbackState == Player.STATE_READY) stalls.onStallEnd(nowMs)
                    AppLog.d("player", "状态=${when (playbackState) { 1 -> "IDLE"; 2 -> "BUFFERING"; 3 -> "READY"; 4 -> "ENDED"; else -> "?" }}")
                    if (playbackState == Player.STATE_ENDED) onEnded()
                }
                override fun onTracksChanged(t: Tracks) {
                    tracks = t
                    // 有音轨但手机一条都解不了(ExoPlayer 不报错,只是静音播放):改走兼容版本 / 转码
                    val ag = t.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                    if (ag.isNotEmpty() && ag.none { it.isSupported(false) } && transcodeBitrate == null && compatUrl == null) {
                        AppLog.w("player", "音轨手机解不了(${trackOpts(t, C.TRACK_TYPE_AUDIO).joinToString { it.label }}),会没有声音")
                        audioBroken = true
                    }
                    AppLog.i("player", "轨道 视频=${trackOpts(t, C.TRACK_TYPE_VIDEO).joinToString { it.label }} 音频=${trackOpts(t, C.TRACK_TYPE_AUDIO).joinToString { it.label }} 字幕=${trackOpts(t, C.TRACK_TYPE_TEXT).size}")
                }
                override fun onVideoSizeChanged(v: androidx.media3.common.VideoSize) {
                    if (v.height > 0) c.videoAspect = v.width * v.pixelWidthHeightRatio / v.height
                    if (c.settings.value.autoLandscape && v.width > v.height && ui.orientation == 0) { ui.orientation = 1; ui.autoRotated = true }
                }
                override fun onPlayerError(e: PlaybackException) {
                    if (disposed) return
                    AppLog.e("player", "播放错误 ${e.errorCodeName} item=${item.name} 软解重试=$useSoftware", e)
                    // 网络类错误(断网 / 连接超时,ExoPlayer 已经按退避重试了十次):不当作"播放错误"弹出来,等网络回来自动继续
                    val netErr = e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                        e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
                    if (netErr && netRetries < 6) {
                        netRetries++
                        showHud(Hud(HeroIcons.Warning, "网络中断,恢复后自动继续($netRetries / 6)"))
                        scope.launch {
                            delay(1500)
                            com.localtg.data.Net.awaitOnline(30_000)
                            if (player === pl) runCatching { pl.prepare() }
                        }
                        return
                    }
                    val codecProblem = e.errorCode in setOf(
                        PlaybackException.ERROR_CODE_DECODING_FAILED,
                        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
                    )
                    val formatProblem = e.errorCode in setOf(
                        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
                        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
                    )
                    val cs = c.settings.value
                    if (codecProblem && !useSoftware && modeOverride == null && cs.autoSoftwareFallback) {
                        resumeMs = pl.currentPosition
                        useSoftware = true // 触发本 Effect 重建播放器(软解优先)
                    } else if (transcodeBitrate == null && cs.autoTranscode && !c.isLocal && (formatProblem || codecProblem)) {
                        // 手机解不了:改用服务端转码(服务端 ffmpeg / Jellyfin → H.264 / AAC 的 HLS)
                        val br = autoBitrate(item, cs)
                        AppLog.i("player", "自动改用服务端转码 ${br / 1000}kbps,分辨率不变(原因 ${e.errorCodeName})")
                        resumeMs = pl.currentPosition
                        useSoftware = false
                        transcodeBitrate = br
                        showHud(Hud(HeroIcons.Speed, "手机无法直接播放,已改用服务端转码(${"%.1f".format(br / 1_000_000f)} Mbps,分辨率不变)"))
                    } else {
                        error = if (transcodeBitrate != null) {
                            if (e.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) "服务端转码失败(多半是服务端的 ffmpeg 无法处理这个文件,详情见服务端日志)"
                            else "转码播放失败:${e.errorCodeName}"
                        } else friendlyPlayerError(e, item)
                    }
                }
            })
            pl.addAnalyticsListener(object : AnalyticsListener {
                override fun onVideoDecoderInitialized(eventTime: AnalyticsListener.EventTime, decoderName0: String, initializedTimestampMs: Long, initializationDurationMs: Long) {
                    decoderName[0] = decoderName0
                    AppLog.i("player", "视频解码器 $decoderName0 (${initializationDurationMs}ms)")
                }
                override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
                    dropped[0] += droppedFrames
                    if (c.settings.value.frcTrace && c.settings.value.enhFrc != "off") AppLog.i("frc", "! 解码器丢帧 $droppedFrames 帧 / ${elapsedMs}ms(来源:播放器解码 / 释放,不是补帧)") else AppLog.d("player", "丢帧 $droppedFrames / ${elapsedMs}ms")
                }
            })
            val br = transcodeBitrate
            if (br != null) {
                pl.setMediaItem(MediaItem.Builder().setUri(c.api.hlsUrl(item, br, sid, codec = tCodec)).setMimeType(MimeTypes.APPLICATION_M3U8).build())
                AppLog.i("player", "服务端转码 ${br / 1000}kbps ${tCodec.uppercase()}(分辨率不变)")
            } else {
                pl.setMediaItem(MediaItem.fromUri(compatUrl ?: c.api.fileUrl(item)))
            }
            if (resumeMs > 0) pl.seekTo(if (preservePosition) resumeMs else (resumeMs - c.settings.value.resumeRewindSec * 1000L).coerceAtLeast(0L))
            preservePosition = false
            pl.prepare()
            pl.playWhenReady = if (ui.slideshowMode) ui.slideshowPlaying else c.settings.value.autoplay
            player = pl
            AppLog.i("player", "播放 ${item.name} (${item.ext}, ${item.w}x${item.h}) 从 ${resumeMs}ms")
        }
        onDispose {
            disposed = true
            runCatching { loudness[0]?.release() }
            normalizer?.let { n -> n.memoryDb()?.let { LoudnessMemory.put(ctx, item.id, it) } }
            normalizer = null
            p?.let { pl ->
                // 保存进度:播放不足 5 秒或快播完时视为没看,清除记录
                val pos = pl.currentPosition
                if (ui.slideResume?.first == item.id) { resumeMs = pos; preservePosition = true }
                val dur = pl.duration
                val keep = pos > 5000 && (dur <= 0 || pos < dur - 5000)
                if (c.settings.value.resume && firstFrame) c.scope.launch {
                    val v = if (keep) pos else 0L
                    val now = System.currentTimeMillis()
                    c.playback.set(item.id, v, ns, now)
                    if (!c.isLocal && c.session.session.value?.baseUrl == base0) runCatching { c.api.putPlayback(item.id, v, now) }
                }
                pl.release()
                if (transcodeBitrate != null) c.scope.launch { c.api.stopHls(item, sid) } // 通知服务端结束转码
                c.releaseHlsSid(item.id)
            }
            player = null; firstFrame = false; playing = false
            if (p != null) c.videoPlaying = false
        }
    }

    LaunchedEffect(ui.slideshowMode) {
        if (ui.slideshowMode) { loop = false; abA = null; abB = null; player?.repeatMode = Player.REPEAT_MODE_OFF }
    }
    LaunchedEffect(player, ui.slideshowMode, ui.slideshowPlaying, ui.menuOpen, ui.slides.preparing, ui.restartVideo) {
        if (ui.slideshowMode) {
            player?.repeatMode = Player.REPEAT_MODE_OFF
            if (ui.slideshowPlaying && !ui.menuOpen && !ui.slides.preparing) player?.play() else player?.pause()
        }
    }
    LaunchedEffect(isCurrent, blocked, error) {
        if (ui.slideshowMode && isCurrent && (blocked || error != null)) onSlideError()
    }

    LaunchedEffect(player, ui.restartVideo) {
        if (player != null && appliedRestart != ui.restartVideo && isCurrent && ui.slideshowMode) {
            player?.seekTo(0); appliedRestart = ui.restartVideo
        }
    }
    LaunchedEffect(error, blocked) { if (error == null && !blocked && isCurrent) ui.slides.ready() }

    LaunchedEffect(player, isCurrent, ui.slideshowMode) {
        if (isCurrent && ui.slideshowMode) {
            ui.videoRemaining = 1f
            while (true) {
                val p = player
                val duration = p?.duration?.takeIf { it > 0 } ?: item.durationMs ?: 0L
                if (duration > 0) ui.videoRemaining = (1f - (p?.currentPosition ?: 0L).toFloat() / duration).coerceIn(0f, 1f)
                delay(50)
            }
        }
    }

    // 自动画质:网速不够时自动降一档转码。卡顿中每秒检查一次:45 秒内第二次卡顿,或者一次卡了超过 8 秒 → 降档。
    // 降档只是这个视频的临时调整,不改「记住的播放设置」;一个视频最多降 3 次,降完 25 秒内不再动。
    fun stepDown() {
        if (!com.localtg.data.allowAutoQuality(c.settings.value, manuallySelectedQuality)) return
        val pl = player ?: return
        val est = com.localtg.data.NetEstimate.fresh
        val cur = (transcodeBitrate?.toLong() ?: com.localtg.data.originalBps(item)).takeIf { it > 0 }
        val limit = when {
            cur != null -> minOf(if (est > 0) est * 7 / 10 else Long.MAX_VALUE, cur * 3 / 4)
            est > 0 -> est * 7 / 10
            else -> return
        }
        val tier = com.localtg.data.tierAtMost(limit, c.api.caps.maxTranscodeBitrate)
        val now = android.os.SystemClock.elapsedRealtime()
        val curT = transcodeBitrate
        if (tier == null || (curT != null && tier >= curT)) {
            if (stalls.stepsDone < 3) showHud(Hud(HeroIcons.Warning, "网络太慢,已经是最低的转码档位了"))
            stalls.switched(now)
            return
        }
        AppLog.i("player", "自动降档:卡顿 → 转码 ${tier / 1000}kbps(网速估计 ${est / 1000}kbps,当前 ${(cur ?: 0L) / 1000}kbps)")
        resumeMs = pl.currentPosition
        useSoftware = false
        transcodeBitrate = tier
        stalls.switched(now)
        showHud(Hud(HeroIcons.Speed, "网络较慢,已自动降到 ${com.localtg.data.QualityTiers.label(tier)} 转码(可在画质菜单里改回)"))
    }
    LaunchedEffect(player, state, firstFrame, manuallySelectedQuality, cfg.playerQuality, cfg.rememberPlayback, cfg.autoQuality) {
        if (player == null || !isCurrent || !firstFrame || state != Player.STATE_BUFFERING) return@LaunchedEffect
        if (!com.localtg.data.allowAutoQuality(c.settings.value, manuallySelectedQuality) || c.isLocal || !c.api.transcodeOk) return@LaunchedEffect
        while (true) {
            delay(1000)
            val now = android.os.SystemClock.elapsedRealtime()
            if (stalls.shouldStepDown(now, stalls.ongoingMs(now))) { stepDown(); break }
        }
    }

    // 把本页的转码码率告诉查看器(底部信息条显示转码后的预估体积);翻走时清掉
    LaunchedEffect(isCurrent, transcodeBitrate) { if (isCurrent) ui.transcodeBps = transcodeBitrate }
    DisposableEffect(isCurrent) { onDispose { if (isCurrent) ui.transcodeBps = null } }

    // 不完整的视频:提醒一下,播放到被截断处会停止
    LaunchedEffect(isCurrent, item.id) {
        if (isCurrent && item.flags.truncated && !blocked) showHud(Hud(HeroIcons.Warning, "文件不完整(下载可能中断),播放到被截断处会停止"))
    }

    // 加载提示:点开视频到出画面(以及中途卡住缓冲)超过 3 秒后,显示下载速度和预计还要多久。
    // 预计剩余 = 还差多少秒的缓冲才能开始 / 恢复播放 × 每秒媒体占多少字节 ÷ 下载速度;每秒媒体多少字节优先用 文件大小 / 时长,
    // 其次文件记录的码率,转码用转码码率,都没有就用已经下载的字节数 / 已缓冲的时长实测。
    LaunchedEffect(player, firstFrame, state, transcodeBitrate) {
        val pl = player
        if (pl == null || (firstFrame && state != Player.STATE_BUFFERING) || state == Player.STATE_ENDED) { loadLine1 = ""; loadLine2 = ""; return@LaunchedEffect }
        val bm = c.settings.value.bufferMode
        val targetMs = if (!firstFrame) (if (bm == "small") 1000L else 2500L) else (if (bm == "small") 2000L else if (bm == "large") 5000L else 5000L)
        var lastBytes = meter.bytes
        var lastT = android.os.SystemClock.elapsedRealtime()
        var speed = 0.0 // 字节 / 秒
        val t0 = lastT
        while (true) {
            delay(500)
            val now = android.os.SystemClock.elapsedRealtime()
            val b = meter.bytes
            val inst = (b - lastBytes) * 1000.0 / (now - lastT).coerceAtLeast(1)
            speed = if (speed == 0.0) inst else speed * 0.6 + inst * 0.4
            lastBytes = b; lastT = now
            if (b > 0 && speed > 0 && now - t0 > 1000) com.localtg.data.NetEstimate.update((speed * 8).toLong()) // 缓冲不够、全速下载期间的速度 = 当前网速的估计
            val bufMs = pl.totalBufferedDuration
            val durMs = pl.duration.takeIf { it > 0 } ?: item.durationMs ?: 0L
            val bytesPerMs = when {
                transcodeBitrate != null -> transcodeBitrate!! / 8000.0
                item.size > 0 && durMs > 0 -> item.size.toDouble() / durMs
                (item.video?.bitrateKbps ?: 0L) > 0 -> item.video!!.bitrateKbps / 8.0
                bufMs > 0 && b > 0 -> b.toDouble() / bufMs
                else -> 0.0
            }
            fun spd(v: Double) = if (v >= 1024 * 1024) "%.1f MB/s".format(v / 1024 / 1024) else "%.0f KB/s".format(v / 1024)
            // 加载不到 3 秒就不显示速度和预计时间(大多数视频几百毫秒就开始了,一闪而过的数字反而烦人)
            if (now - t0 < 3000) { loadLine1 = ""; loadLine2 = ""; continue }
            loadLine1 = if (b == 0L) "正在连接…" else "加载中 · " + spd(speed)
            val needMs = (targetMs - bufMs).coerceAtLeast(0L)
            loadLine2 = when {
                b == 0L -> ""
                needMs == 0L -> "即将开始"
                bytesPerMs <= 0.0 || speed < 1024 -> "已加载 ${formatSize(b)} · 正在估算剩余时间"
                else -> {
                    val sec = (needMs * bytesPerMs / speed).toLong().coerceAtLeast(1)
                    "已加载 ${formatSize(b)} · 预计还需 " + (if (sec >= 60) "${sec / 60} 分 ${sec % 60} 秒" else "$sec 秒")
                }
            }
        }
    }

    // 播放中每 10 秒把进度存到本机:应用被系统杀掉 / 崩溃 / 没电时,至少能接上 10 秒前的位置(服务器同步仍在退出时做)
    LaunchedEffect(player, firstFrame) {
        val pl = player ?: return@LaunchedEffect
        if (!firstFrame || !c.settings.value.resume || ui.slideshowMode) return@LaunchedEffect
        while (true) {
            delay(10_000)
            val pos = pl.currentPosition; val dur = pl.duration
            if (pl.isPlaying && pos > 5000 && (dur <= 0 || pos < dur - 5000)) runCatching { c.playback.set(item.id, pos, ns, System.currentTimeMillis()) }
        }
    }

    // 睡眠定时 / A-B 循环 / 技术信息
    LaunchedEffect(player, ui.sleepAt, ui.slideshowMode) {
        if (ui.slideshowMode) return@LaunchedEffect
        val pl = player ?: return@LaunchedEffect
        val at = ui.sleepAt
        if (at > 0) {
            val wait = at - android.os.SystemClock.elapsedRealtime()
            if (wait > 0) delay(wait)
            pl.pause(); ui.sleepAt = 0
            showHud(Hud(HeroIcons.Timer, "睡眠定时:已暂停"))
            AppLog.i("player", "睡眠定时到点,已暂停")
        }
    }
    LaunchedEffect(player, abA, abB) {
        val pl = player ?: return@LaunchedEffect
        val a = abA; val b = abB
        if (a == null || b == null) return@LaunchedEffect
        while (true) { if (pl.currentPosition >= b) pl.seekTo(a); delay(100) }
    }
    LaunchedEffect(player, cfg.showStats) {
        val pl = player
        if (pl == null || !cfg.showStats) { stats = ""; return@LaunchedEffect }
        while (true) {
            val v = pl.videoFormat
            val a = pl.audioFormat
            stats = buildString {
                append("解码器:").append(decoderName[0].ifEmpty { "—" }).append('\n')
                if (v != null) {
                    append("视频:").append(codecName(v.sampleMimeType) ?: "?")
                    append("  ${v.width}×${v.height}")
                    if (v.frameRate > 0) append("  ${"%.1f".format(v.frameRate)}fps")
                    if (v.bitrate > 0) append("  ${v.bitrate / 1000}kbps")
                    append('\n')
                }
                if (a != null) append("音频:").append(codecName(a.sampleMimeType) ?: "?").append("  ${a.channelCount}ch ${a.sampleRate}Hz\n")
                transcodeBitrate?.let { append("服务端转码:${it / 1000}kbps(分辨率不变)\n") }
                append("丢帧:${dropped[0]}   缓冲:${pl.totalBufferedDuration / 1000}s   速度:${pl.playbackParameters.speed}x")
            }
            delay(1000)
        }
    }

    // 增强渲染的实时信息(输出帧率 / 处理耗时 / 补帧状态)
    LaunchedEffect(enhView, cfg.showStats, cfg.enhFrc, cfg.enhFpsOverlay) {
        while (true) {
            enhStats = if (cfg.showStats) enhView?.stats.orEmpty() else ""
            frcText = if (cfg.enhFpsOverlay && cfg.enhFrc != "off") enhView?.fpsText.orEmpty() else ""
            delay(1000)
        }
    }

    // 画中画:更新自动小窗所需信息
    LaunchedEffect(isCurrent) { if (!isCurrent) c.videoPlaying = false }

    fun enterPip() {
        val a = act ?: return
        val r = (c.videoAspect.takeIf { it > 0f } ?: (16f / 9f)).coerceIn(0.5f, 2.3f)
        runCatching {
            a.enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational((r * 1000).toInt(), 1000)).build())
        }.onFailure { AppLog.w("player", "进入小窗失败", it) }
    }

    // ---- 手势用的系统量
    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    fun curBrightness(): Float {
        val w = act?.window?.attributes?.screenBrightness ?: -1f
        if (w >= 0f) return w
        return runCatching { Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f)
    }
    DisposableEffect(Unit) {
        onDispose { act?.window?.let { w -> w.attributes = w.attributes.also { it.screenBrightness = -1f } } }
    }

    val pl by rememberUpdatedState(player)
    val seekStep = cfg.seekForwardSec
    var tapAccum by remember { mutableIntStateOf(0) }
    var tapSide by remember { mutableIntStateOf(0) }
    var tapUntil by remember { mutableLongStateOf(0L) }
    var longPress by remember { mutableStateOf(false) }

    // 双击快进快退的波纹(VLC 的做法):点的那一侧出现半圆的浅色区域、从手指处扩散的波纹、三个依次亮起的箭头和累计秒数
    var seekFx by remember { mutableStateOf<SeekFx?>(null) }
    LaunchedEffect(seekFx?.seq) { if (seekFx != null) { delay(750); seekFx = null } } // 最后一次点击 750ms 后收起

    /**
     * 每点一次跳一步(seekStep 秒),显示的是这一串连续点击的累计秒数。
     * 以前第 n 次点击跳 n 步(1 + 2 + 3…),提示写着 "+30 秒" 实际跳了 60 秒。
     */
    fun seekBy(sign: Int, total: Int, at: androidx.compose.ui.geometry.Offset) {
        val p = pl ?: return
        hap.perform(Hap.Tick)
        val dur = p.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val target = (p.currentPosition + sign * seekStep * 1000L).coerceIn(0, dur)
        p.seekTo(target)
        hud = null
        seekFx = SeekFx(sign, total * seekStep, at, (seekFx?.seq ?: 0) + 1)
    }

    val showControls = ui.chrome && !inPip
    // ---- 退出动画:SurfaceView 不会跟着页面一起缩放 / 淡出(它在窗口后面"挖洞"显示),
    // 所以页面开始退出(返回手势一开始 / 点返回)时,把当前画面截成一张位图盖在上面,再把 SurfaceView 藏起来,
    // 缩放和淡出就作用在这张位图上,效果和别的页面一致。手势取消时恢复。
    val exiting = com.localtg.ui.LocalViewerExiting.current
    var snap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var snapRect by remember { mutableStateOf(android.graphics.Rect()) }
    var surfaceView by remember { mutableStateOf<android.view.SurfaceView?>(null) }
    var snapTried by remember { mutableStateOf(false) }
    val exitReady = com.localtg.ui.LocalViewerExitReady.current
    LaunchedEffect(exiting) {
        if (!exiting) { snap = null; snapTried = false; return@LaunchedEffect }
        val sv = surfaceView
        if (sv == null || snap != null || sv.width <= 0 || sv.height <= 0 || !sv.holder.surface.isValid) { snapTried = true; exitReady(item.id); return@LaunchedEffect }
        val bmp = android.graphics.Bitmap.createBitmap(maxOf(sv.width / 2, 1), maxOf(sv.height / 2, 1), android.graphics.Bitmap.Config.ARGB_8888)
        val ok = kotlinx.coroutines.suspendCancellableCoroutine<Boolean> { cont ->
            runCatching {
                android.view.PixelCopy.request(sv, bmp, { r -> if (cont.isActive) cont.resumeWith(Result.success(r == android.view.PixelCopy.SUCCESS)) }, android.os.Handler(android.os.Looper.getMainLooper()))
            }.onFailure { if (cont.isActive) cont.resumeWith(Result.success(false)) }
        }
        if (ok) {
            snapRect = android.graphics.Rect(sv.left, sv.top, sv.right, sv.bottom)
            snap = bmp
        }
        snapTried = true
        exitReady(item.id)
    }
    // ---- 转屏过渡(见 ViewerRotation.kt):SurfaceView 不能跟着转,转屏期间用一张提前截好的画面替身做动画,
    // 真画面在替身下面按新尺寸画好(增强渲染要等渲染线程按新尺寸重画),动画结束后替身淡出。
    // 什么时候截:手机开始侧过来(离当前方向超过 35°,还没真的转屏)时截一张;应用自己转屏(方向按钮 / 自动横屏)前截一张。
    val rotFx = LocalRotationFx.current
    var rotSnap by remember { mutableStateOf<RotSnap?>(null) }
    val hostView = androidx.compose.ui.platform.LocalView.current
    val currentNow by rememberUpdatedState(isCurrent)
    suspend fun captureRot(): Boolean {
        val sv = surfaceView ?: return false
        if (!firstFrame || rotFx?.active == true || sv.width <= 0 || sv.height <= 0 || !sv.holder.surface.isValid) return false
        val bw = maxOf(sv.width / 2, 1); val bh = maxOf(sv.height / 2, 1)
        val bmp = android.graphics.Bitmap.createBitmap(bw, bh, android.graphics.Bitmap.Config.ARGB_8888)
        val ok = kotlinx.coroutines.suspendCancellableCoroutine<Boolean> { cont ->
            runCatching {
                android.view.PixelCopy.request(sv, bmp, { r -> if (cont.isActive) cont.resumeWith(Result.success(r == android.view.PixelCopy.SUCCESS)) }, android.os.Handler(android.os.Looper.getMainLooper()))
            }.onFailure { if (cont.isActive) cont.resumeWith(Result.success(false)) }
        }
        if (!ok) return false
        val vs = player?.videoSize
        val a = if (vs != null && vs.width > 0 && vs.height > 0) vs.width * vs.pixelWidthHeightRatio / vs.height else item.aspect ?: (bw.toFloat() / bh)
        // 画面在截图里的位置:普通播放的 SurfaceView 就是画面本身(按比例缩放好的),增强渲染的铺满屏幕、画面居中适应
        val fw: Int; val fh: Int
        if (a > bw.toFloat() / bh) { fw = bw; fh = (bw / a).roundToInt().coerceIn(1, bh) } else { fh = bh; fw = (bh * a).roundToInt().coerceIn(1, bw) }
        val fit = resize == "fit"
        val src = if (fit) androidx.compose.ui.unit.IntRect((bw - fw) / 2, (bh - fh) / 2, (bw - fw) / 2 + fw, (bh - fh) / 2 + fh) else androidx.compose.ui.unit.IntRect(0, 0, bw, bh)
        rotSnap = RotSnap(item.id, bmp.asImageBitmap(), src, if (fit) a else bw.toFloat() / bh, hostView.width > hostView.height, android.os.SystemClock.elapsedRealtime())
        return true
    }
    androidx.compose.runtime.SideEffect { if (isCurrent) ui.beforeRotate = { if (currentNow) captureRot() } }
    DisposableEffect(isCurrent, firstFrame, ui.orientation, rotFx) {
        val autoRotate = runCatching { android.provider.Settings.System.getInt(ctx.contentResolver, android.provider.Settings.System.ACCELEROMETER_ROTATION, 0) == 1 }.getOrDefault(true)
        if (!isCurrent || !firstFrame || rotFx == null || ui.orientation != 0 || !autoRotate) return@DisposableEffect onDispose { }
        var last = 0L
        val l = object : android.view.OrientationEventListener(ctx, android.hardware.SensorManager.SENSOR_DELAY_UI) {
            override fun onOrientationChanged(deg: Int) {
                if (deg == ORIENTATION_UNKNOWN || rotFx.active) return
                val r = hostView.display?.rotation ?: return
                val nominal = (360 - r * 90) % 360 // 屏幕方向 r 对应的设备角度(OrientationEventListener 的角度和画面旋转方向相反)
                var diff = abs(deg - nominal) % 360
                if (diff > 180) diff = 360 - diff
                if (diff < 35) return
                val now = android.os.SystemClock.elapsedRealtime()
                if (now - last < 1200) return // 一直斜着拿(躺着看)也只是隔一会儿截一张半分辨率的小图
                last = now
                scope.launch { captureRot() }
            }
        }
        if (l.canDetectOrientation()) l.enable()
        onDispose { l.disable() }
    }

    // 退出中:截到图就盖图,没截到(还没出首帧等)也把 SurfaceView 藏起来,底下垫缩略图
    val hideSurface = exiting && (snap != null || snapTried)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val enh = com.localtg.render.EnhanceConfig(frc = if (com.localtg.render.Lsfg.deviceSupported) cfg.enhFrc else "off", frcMultiplier = cfg.enhFrcMultiplier, lsfgFlowScale = cfg.lsfgFlowScale, lsfgPerf = cfg.lsfgPerf, lsfgFp32 = cfg.lsfgFp32, trace = cfg.frcTrace, frcAdaptive = cfg.enhFrcAdaptive, hdr = cfg.enhHdr, hdrPeakNits = cfg.enhPeak)
        var enhFailed by remember(item.id) { mutableStateOf(false) }
        // HDR 片源本身不处理;转码播放的是 H.264 SDR,可以处理
        val useEnh = enh.active && !enhFailed && item.video?.hdr.isNullOrEmpty() && android.os.Build.VERSION.SDK_INT >= 26
        pl?.let { p ->
          if (useEnh) {
            // HDR 表面只能在渲染器创建时决定:播放中开 / 关「SDR 转 HDR」要重建画面视图,否则一直显示"表面不支持"
            androidx.compose.runtime.key(cfg.enhHdr != "off") {
            AndroidView(
                factory = { com.localtg.render.EnhancedVideoView(it).apply {
                    onFailure = { enhFailed = true; showHud(Hud(HeroIcons.Warning, "画质增强不可用,已改回普通播放")) }
                    enhView = this
                    surfaceView = this
                } },
                update = { v ->
                    v.visibility = if (hideSurface) android.view.View.INVISIBLE else android.view.View.VISIBLE
                    v.keepScreenOn = cfg.keepScreenOn
                    v.setEnhance(enh, resize)
                    v.setPlayer(p)
                },
                onRelease = { v -> v.release() },
                modifier = Modifier.fillMaxSize(),
            )
            }
            // 字幕:PlayerView(不带画面表面)只负责画字幕
            AndroidView(
                factory = { ctx2 -> android.view.LayoutInflater.from(ctx2).inflate(com.localtg.R.layout.player_subtitles, null) as PlayerView },
                update = { it.player = p; styleSubtitles(it, cfg) },
                modifier = Modifier.fillMaxSize(),
            )
          } else {
            AndroidView(
                factory = { PlayerView(it).apply {
                    useController = false; setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    surfaceView = videoSurfaceView as? android.view.SurfaceView
                } },
                update = {
                    it.videoSurfaceView?.visibility = if (hideSurface) android.view.View.INVISIBLE else android.view.View.VISIBLE
                    it.player = p
                    styleSubtitles(it, cfg)
                    it.keepScreenOn = cfg.keepScreenOn
                    it.resizeMode = when (resize) {
                        "fill" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        "zoom" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
          }
        }
        snap?.let { b ->
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.foundation.Image(
                b.asImageBitmap(), null,
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                modifier = Modifier
                    .offset { androidx.compose.ui.unit.IntOffset(snapRect.left, snapRect.top) }
                    .size(with(d) { snapRect.width().toDp() }, with(d) { snapRect.height().toDp() }),
            )
        }
        if (hideSurface && snap == null && firstFrame) ViewerBaseThumb(item) // 没截到图:藏起来的 SurfaceView 那里垫缩略图
        val ready = LocalViewerReady.current
        LaunchedEffect(firstFrame) { if (firstFrame) ready(item.id) }
        if (!firstFrame) { // 封面先显示,首帧到达后消失
            // 封面底下先垫内存里的缩略图(同步拿到):封面还在加载时不是黑的,打开动画可以马上交接
            if (ViewerBaseThumb(item)) LaunchedEffect(item.id) { ready(item.id) }
            AsyncImage(
                // 占位的缩略图 / 封面画出来了:告诉打开动画可以交接了
                onState = { s -> if (s is coil3.compose.AsyncImagePainter.State.Success || (s is coil3.compose.AsyncImagePainter.State.Loading && s.painter != null)) ready(item.id) },
                model = coil3.request.ImageRequest.Builder(ctx).data(c.api.posterUrl(item))
                    .placeholderMemoryCacheKey(thumbKey(item)) // 点开前的缩略图先顶上,封面解码好前不黑屏
                    .memoryCacheKey(thumbKey(item))
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
            )
        }

        // 转屏过渡的替身层:盖住 SurfaceView(黑底),截图 / 缩略图从转之前的样子转正、缩放到新位置(只在过渡期间画)
        if (rotFx != null && isCurrent) {
            val fallback = remember(item.id) { memoryThumb(ctx, item) }
            androidx.compose.foundation.layout.Spacer(Modifier.fillMaxSize().drawBehind {
                val alpha = rotFx.cover
                if (alpha <= 0f) return@drawBehind
                drawRect(Color.Black, alpha = alpha)
                val rs = rotSnap?.takeIf { it.id == item.id && it.landscape == (rotFx.oldW > rotFx.oldH) && android.os.SystemClock.elapsedRealtime() - it.at < 8000 }
                val img = rs?.img ?: fallback ?: return@drawBehind
                val src = rs?.src ?: androidx.compose.ui.unit.IntRect(0, 0, img.width, img.height)
                val a = rs?.aspect ?: (item.aspect ?: (img.width.toFloat() / img.height.coerceAtLeast(1)))
                val fw: Float; val fh: Float
                if (a > size.width / size.height) { fw = size.width; fh = size.width / a } else { fh = size.height; fw = size.height * a }
                val sc = rotFx.scaleNow(a)
                withTransform({ rotate(rotFx.angleNow(), center); scale(sc, sc, center) }) {
                    drawImage(
                        img, srcOffset = src.topLeft, srcSize = src.size,
                        dstOffset = androidx.compose.ui.unit.IntOffset(((size.width - fw) / 2).roundToInt(), ((size.height - fh) / 2).roundToInt()),
                        dstSize = androidx.compose.ui.unit.IntSize(fw.roundToInt(), fh.roundToInt()), alpha = alpha,
                        filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                    )
                }
            })
        }

        // ---------------- 手势层
        val locked = ui.locked
        val gestures = cfg.gestures && !locked
        Box(
            Modifier.fillMaxSize()
                .pointerInput(locked, gestures, seekStep) {
                    detectTapGestures(
                        onTap = { off ->
                            val now = android.os.SystemClock.elapsedRealtime()
                            // VLC / NewPipe:双击之后继续点同一侧,每点一次再跳一步(连击窗口 600ms,每点一次重新计时)
                            val sameSide = (tapSide < 0 && off.x < size.width / 2f) || (tapSide > 0 && off.x >= size.width / 2f)
                            if (gestures && tapSide != 0 && now < tapUntil && sameSide) {
                                tapAccum++; tapUntil = now + 600; seekBy(tapSide, tapAccum, off)
                            } else ui.chrome = !ui.chrome
                        },
                        onDoubleTap = { off ->
                            if (!gestures) return@detectTapGestures
                            val w = size.width
                            val side = when { off.x < w / 3f -> -1; off.x > w * 2f / 3f -> 1; else -> 0 }
                            if (side == 0) {
                                hap.perform(Hap.Click)
                                pl?.let { if (it.playWhenReady) it.pause() else it.play() }
                                showHud(Hud(if (pl?.isPlaying == true) HeroIcons.Play else HeroIcons.Pause, if (pl?.isPlaying == true) "播放" else "暂停"))
                            } else {
                                tapSide = side; tapAccum = 1; tapUntil = android.os.SystemClock.elapsedRealtime() + 600
                                seekBy(side, 1, off)
                            }
                        },
                        onLongPress = {
                            if (!gestures) return@detectTapGestures
                            pl?.let {
                                longPress = true
                                hap.perform(Hap.Long)
                                it.playbackParameters = it.playbackParameters.withSpeed(cfg.longPressSpeed)
                                showHud(Hud(HeroIcons.Speed, "${cfg.longPressSpeed}x 倍速播放中"))
                                hudTick = Int.MAX_VALUE / 2 // 长按期间一直显示
                            }
                        },
                        onPress = {
                            tryAwaitRelease()
                            if (longPress) {
                                longPress = false
                                hap.perform(Hap.Tick)
                                pl?.let { it.playbackParameters = it.playbackParameters.withSpeed(speed) }
                                hud = null
                            }
                        },
                    )
                }
                .pointerInput(gestures, cfg.swipeSeek, cfg.swipeSpanSec, cfg.gestureSense) {
                    if (!gestures) return@pointerInput
                    // VLC:左半屏上下 = 亮度,右半屏上下 = 音量,水平滑动 = 快进快退
                    var axis = 0 // 0 未定,1 水平,2 垂直,-1 从屏幕边缘开始(不处理)
                    var left = true
                    var startPos = 0L
                    var dx = 0f
                    var acc = 0f
                    var startVal = 0f
                    var lastStep = 0      // 亮度 / 音量上一次所在的 10% 刻度
                    var atBound = false   // 已经顶到 0% / 100% 提示过了
                    var lastBucket = 0L   // 横滑快进:上一次所在的 10 秒刻度
                    val edge = 24.dp.toPx()
                    detectDragGestures(
                        onDragStart = { off ->
                            axis = 0; dx = 0f; acc = 0f; left = off.x < size.width / 2f; atBound = false
                            // 从左右 24dp 以内(系统返回手势的区域)、上下 5% 以内(状态栏 / 导航栏)开始的不算(VLC、mpv 的做法)
                            if (off.x < edge || off.x > size.width - edge || off.y < size.height * 0.05f || off.y > size.height * 0.95f) axis = -1
                            startPos = pl?.currentPosition ?: 0L
                            lastBucket = startPos / 10_000
                            startVal = if (left) curBrightness() else audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                            lastStep = (startVal * 10).toInt()
                        },
                        onDragEnd = {
                            if (axis == 1 && cfg.swipeSeek) pl?.let { p ->
                                val dur = p.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
                                p.seekTo((startPos + (dx / size.width * cfg.swipeSpanSec * 1000f).toLong()).coerceIn(0, dur))
                            }
                            hud = null; axis = 0
                        },
                        onDragCancel = { hud = null; axis = 0 },
                    ) { change, d ->
                        if (axis == -1) return@detectDragGestures
                        if (axis == 0) {
                            dx += d.x; acc += d.y
                            if (abs(dx) > 24f || abs(acc) > 24f) {
                                axis = if (abs(dx) > abs(acc)) 1 else 2
                                dx = if (axis == 1) dx else 0f; acc = if (axis == 2) acc else 0f
                            }
                        } else if (axis == 1) {
                            if (cfg.swipeSeek) {
                                dx += d.x
                                val dur = pl?.duration ?: 0L
                                val target = (startPos + (dx / size.width * cfg.swipeSpanSec * 1000f).toLong()).coerceIn(0, if (dur > 0) dur else Long.MAX_VALUE)
                                val delta = target - startPos
                                // 每跨过一个 10 秒刻度轻轻一下(SEGMENT_FREQUENT_TICK 的手感),拖得快时由 Haptics 限频
                                val bucket = target / 10_000
                                if (bucket != lastBucket) { lastBucket = bucket; hap.perform(Hap.Segment) }
                                showHud(Hud(null, (if (delta >= 0) "+" else "−") + fmt(abs(delta)) + "   " + fmt(target) + " / " + fmt(dur)))
                                hudTick = Int.MAX_VALUE / 2 - 1
                            }
                        } else {
                            acc -= d.y
                            val raw = startVal + acc / size.height * cfg.gestureSense
                            val v = raw.coerceIn(0f, 1f)
                            // 每过一个 10% 刻度轻震;推到 0% / 100% 之外再推一下时提示到头了(一次)
                            val step = (v * 10).toInt()
                            if (step != lastStep) { lastStep = step; hap.perform(Hap.Segment) }
                            val beyond = raw < -0.02f || raw > 1.02f
                            if (beyond && !atBound) { atBound = true; hap.perform(Hap.Reject) } else if (!beyond) atBound = false
                            if (left) {
                                act?.window?.let { w -> w.attributes = w.attributes.also { it.screenBrightness = v.coerceAtLeast(0.01f) } }
                                showHud(Hud(HeroIcons.Brightness, "亮度 ${(v * 100).roundToInt()}%", v))
                            } else {
                                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v * max).roundToInt(), 0)
                                showHud(Hud(HeroIcons.Volume, "音量 ${(v * 100).roundToInt()}%", v))
                            }
                            hudTick = Int.MAX_VALUE / 2 - 2
                        }
                        change.consume()
                    }
                }
                .pointerInput(gestures) {
                    if (!gestures) return@pointerInput
                    // 双指捏合:放大 → 填满裁剪,缩小 → 适应屏幕(VLC 的做法)
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var zoom = 1f
                        do {
                            val ev = awaitPointerEvent()
                            if (ev.changes.size >= 2) zoom *= ev.calculateZoom()
                        } while (ev.changes.any { it.pressed })
                        if (zoom > 1.15f && resize != "zoom") { resize = "zoom"; showHud(Hud(HeroIcons.AspectRatio, "画面:裁剪填满")) }
                        else if (zoom < 0.87f && resize != "fit") { resize = "fit"; showHud(Hud(HeroIcons.AspectRatio, "画面:适应屏幕")) }
                    }
                },
        )

        // 服务端判定损坏(0 字节 / 无法解析):不创建播放器,直接说明原因
        if (blocked && isCurrent) {
            Column(Modifier.align(Alignment.Center).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(Vx.Warning.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                    Icon(HeroIcons.Warning, null, tint = Vx.Warning, modifier = Modifier.size(26.dp))
                }
                Text(item.problem ?: "文件已损坏", color = Vx.Fg, style = Vx.Title, modifier = Modifier.padding(top = 12.dp))
                Text(
                    formatSize(item.size) + " · " + item.name, color = Vx.Muted, style = Vx.Small,
                    modifier = Modifier.padding(top = 4.dp), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                if (item.size > 0L) VxButton("仍然尝试播放", Modifier.padding(top = 16.dp)) { forceTry = true }
            }
        }

        // 缓冲圈
        if (player != null && !blocked && error == null && state != Player.STATE_ENDED && (state == Player.STATE_BUFFERING || !firstFrame)) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                // 网页 Spinner 同款:细圆环、强调色,底下一圈浅色轨道
                CircularProgressIndicator(Modifier.size(40.dp), color = Vx.Accent, strokeWidth = 3.dp, trackColor = Color(0x33FFFFFF))
                if (loadLine1.isNotEmpty()) {
                    Column(
                        Modifier.padding(top = 14.dp).clip(Vx.RowShape).background(Vx.Overlay).padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(loadLine1, color = Vx.Fg, style = Vx.BodyMedium)
                        if (loadLine2.isNotEmpty()) Text(loadLine2, color = Vx.Muted, style = Vx.Small, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }

        // 双击快进快退的波纹(在提示条下面一层)
        SeekRipple(seekFx)

        // HUD(手势提示):出现时从 0.92 放大淡入(120~160ms),消失时淡出(140ms),不再是硬切
        val lastHud = remember { arrayOfNulls<Hud>(1) }
        if (hud != null) lastHud[0] = hud
        AnimatedVisibility(
            hud != null, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 72.dp),
            enter = fadeIn(androidx.compose.animation.core.tween(120)) + androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(160, easing = VxMotion.Decelerate), initialScale = 0.92f),
            exit = fadeOut(androidx.compose.animation.core.tween(140)) + androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(140), targetScale = 0.96f),
        ) {
          lastHud[0]?.let { h ->
            // 网页 Toast 同款:深色浮层胶囊、14sp 中粗、进度用强调色
            Row(
                Modifier.shadow(12.dp, CircleShape).clip(CircleShape).background(Vx.Overlay).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                h.icon?.let { Icon(it, null, tint = Vx.Fg, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
                Text(h.text, color = Vx.Fg, style = Vx.BodyMedium.copy(fontFeatureSettings = "tnum"))
                h.progress?.let { p ->
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.width(88.dp).height(4.dp).clip(CircleShape).background(Vx.Segment)) {
                        Box(Modifier.fillMaxWidth(p).height(4.dp).clip(CircleShape).background(Vx.Accent))
                    }
                }
            }
          }
        }

        // 播完提示
        if (state == Player.STATE_ENDED && !loop && showControls) {
            RoundBtn(HeroIcons.Replay, "重播", 64.dp, Modifier.align(Alignment.Center)) { pl?.let { it.seekTo(0); it.play() } }
        }

        // ---------------- 顶栏(返回、标题、字幕(有才显示)、更多;其余选项都在「更多」的右上角浮层里)
        AnimatedVisibility(
            rememberChromeState(ui, showControls), Modifier.align(Alignment.TopStart).rotationChromeFade(rotFx),
            enter = VxMotion.barEnter(top = true), exit = VxMotion.barExit(top = true),
        ) {
            Row(
                // 标题栏上左右拖动 = 拖着翻页(画面上的横滑是快进快退;锁定时不翻)
                Modifier.fillMaxWidth().then(if (locked) Modifier else LocalTitleSwipe.current).background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                    .statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CtrlIcon(HeroIcons.Back, "返回") { onBack() }
                Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    // 网页 PageHeader 同款:标题 16sp 半粗,副标题 12sp 弱化
                    Text(item.name, color = Color.White, style = Vx.Title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(item.w?.let { "${item.w}×${item.h}" }, sizeLabel(item, transcodeBitrate, player?.duration?.takeIf { it > 0 } ?: 0L, short = true), transcodeBitrate?.let { "转码 ${"%.1f".format(it / 1_000_000f)}M" }, decoderName[0].takeIf { it.isNotEmpty() }?.let { if (it.startsWith("c2.android") || it.startsWith("OMX.google")) "软解" else "硬解" }).joinToString(" · "),
                        color = Vx.OnMediaMuted, style = Vx.Small, maxLines = 1,
                    )
                }
                if (!locked) {
                    val accent = Vx.Accent
                    val enhOn = cfg.enhFrc != "off" || cfg.enhHdr != "off"
                    if (trackOpts(tracks, C.TRACK_TYPE_TEXT).isNotEmpty()) CtrlIcon(HeroIcons.Subtitles, "字幕") { panel = "sub" }
                    CtrlIcon(HeroIcons.More, "更多", tint = if (enhOn) accent else Color.White) { panel = if (panel.isEmpty()) "main" else "" }
                }
            }
        }

        // ---------------- 底部(VLC:进度条 + 锁 / 上一个 / 快退 / 播放 / 快进 / 下一个 / 比例)
        AnimatedVisibility(
            rememberChromeState(ui, showControls), Modifier.align(Alignment.BottomStart).rotationChromeFade(rotFx),
            enter = VxMotion.barEnter(top = false), exit = VxMotion.barExit(top = false),
        ) {
            Column(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                    .navigationBarsPadding().padding(horizontal = 12.dp).padding(top = 24.dp, bottom = 6.dp),
            ) {
                if (!locked) {
                    pl?.let { SeekBar(it, remaining, backBufferMs(cfg.bufferMode), cfg.seekBarSensitivity.toFloat()) { remaining = !remaining } }
                    // 功能条(进度条下面这一排)上左右滑动 = 切换到上一个 / 下一个媒体。视频页的横向滑动被"快进快退"手势占着、翻页被关掉了,
                    // 所以在功能条上滑动来翻页(滑动方向和设置里「右滑上一个」一致)。翻页没被关掉(没开滑动快进)时,整个页面本来就能滑,这里不重复处理。
                    val barSwipe = cfg.gestures && cfg.swipeSeek
                    val rsp = cfg.rightSwipePrev
                    val prevNow by rememberUpdatedState(onPrev)
                    val nextNow by rememberUpdatedState(onNext)
                    Row(
                        Modifier.fillMaxWidth().pointerInput(barSwipe, rsp, cfg.barSwipeDp) {
                            if (!barSwipe) return@pointerInput
                            var dx = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { dx = 0f },
                                onDragEnd = {
                                    if (abs(dx) > cfg.barSwipeDp.dp.toPx()) {
                                        val goPrev = if (dx > 0) rsp else !rsp
                                        val act = if (goPrev) prevNow else nextNow
                                        if (act != null) { hap.perform(Hap.Tick); act() } else { hap.perform(Hap.Reject); showHud(Hud(null, if (goPrev) "已经是第一个" else "已经是最后一个")) }
                                    }
                                },
                                onDragCancel = { dx = 0f },
                            ) { change, d -> dx += d; change.consume() }
                        },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        CtrlIcon(HeroIcons.Lock, "锁定控制") { ui.locked = true; ui.chrome = false; showHud(Hud(HeroIcons.Lock, "已锁定,点击屏幕解锁")) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CtrlIcon(HeroIcons.SkipPrev, "上一个", enabled = onPrev != null) { onPrev?.invoke() }
                            TextCtrl("−${cfg.seekBackSec}") { pl?.let { it.seekTo((it.currentPosition - cfg.seekBackSec * 1000L).coerceAtLeast(0)) } }
                            RoundBtn(if (playing) HeroIcons.Pause else HeroIcons.Play, if (playing) "暂停" else "播放", 56.dp) {
                                pl?.let { if (it.playbackState == Player.STATE_ENDED) { it.seekTo(0); it.play() } else if (it.playWhenReady) it.pause() else it.play() }
                            }
                            TextCtrl("+${cfg.seekForwardSec}") { pl?.let { it.seekTo(it.currentPosition + cfg.seekForwardSec * 1000L) } }
                            CtrlIcon(HeroIcons.SkipNext, "下一个", enabled = onNext != null) { onNext?.invoke() }
                        }
                        Row {
                            CtrlIcon(HeroIcons.Rotate, "屏幕方向") {
                                ui.orientation = (ui.orientation + 1) % 3
                                ui.autoRotated = false
                                showHud(Hud(HeroIcons.Rotate, listOf("方向:自动", "方向:横屏", "方向:竖屏")[ui.orientation]))
                            }
                            CtrlIcon(HeroIcons.AspectRatio, "画面比例") {
                                resize = when (resize) { "fit" -> "zoom"; "zoom" -> "fill"; else -> "fit" }
                                showHud(Hud(HeroIcons.AspectRatio, "画面:" + when (resize) { "fit" -> "适应屏幕"; "zoom" -> "裁剪填满"; else -> "拉伸填满" }))
                            }
                        }
                    }
                }
            }
        }
        // 锁定后只留一个解锁按钮
        if (locked && ui.chrome && !inPip) {
            RoundBtn(HeroIcons.LockOpen, "解锁", 52.dp, Modifier.align(Alignment.CenterStart).padding(start = 16.dp)) { ui.locked = false; ui.chrome = true }
        }

        if ((stats.isNotEmpty() || enhStats.isNotEmpty()) && !inPip) {
            Text(
                listOf(stats, enhStats).filter { it.isNotEmpty() }.joinToString("\n"), color = Color(0xFFB9F6CA), fontSize = 11.sp, lineHeight = 14.sp,
                modifier = Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 8.dp, bottom = 140.dp)
                    .background(Color(0x99000000)).padding(6.dp),
            )
        }

        // 补帧时右上角的帧率小字(控制条显示时让到顶栏下面)
        if (frcText.isNotEmpty() && !inPip) {
            Text(
                frcText, color = Color.White, style = Vx.Small.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = if (showControls) 56.dp else 4.dp, end = 10.dp)
                    .clip(CircleShape).background(Vx.Glass).padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }

        error?.let { msg ->
            // 网页出错提示同款:危险色图标圈 + 说明,下面一排胶囊按钮(主操作强调色)
            Column(
                Modifier.align(Alignment.Center).padding(24.dp).clip(Vx.CardShape).background(Vx.Overlay).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(Vx.Danger.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                    Icon(HeroIcons.Warning, null, tint = Vx.Danger, modifier = Modifier.size(22.dp))
                }
                Text(msg, color = Vx.Fg, style = Vx.BodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 12.dp, bottom = 16.dp))
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (transcodeBitrate == null) VxButton("服务端转码", primary = true) { error = null; resumeMs = 0L; transcodeBitrate = autoBitrate(item, c.settings.value) }
                    else VxButton("直接播放", primary = true) { error = null; resumeMs = 0L; transcodeBitrate = null }
                    VxButton("软解重试") { error = null; resumeMs = 0L; modeOverride = "sw_first" }
                    VxButton("硬解重试") { error = null; resumeMs = 0L; modeOverride = "hw_first" }
                    VxButton("复制日志") {
                        val n = AppLog.copyRecent(ctx)
                        Toast.makeText(ctx, "已复制 $n 字日志", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        // ---------------- 右上角「更多」菜单(⋮ 按钮下面弹出的小浮层:一级是纯文字行,二级在同一个浮层里换内容)
        run {
            val lastPage = remember { arrayOf("main") }
            if (panel.isNotEmpty()) lastPage[0] = panel
            val page = panel.ifEmpty { lastPage[0] }
            val subOpts = trackOpts(tracks, C.TRACK_TYPE_TEXT)
            val audioOpts = trackOpts(tracks, C.TRACK_TYPE_AUDIO)
            val pp = pl
            val subOff = pp?.trackSelectionParameters?.disabledTrackTypes?.contains(C.TRACK_TYPE_TEXT) != false || subOpts.none { it.selected }
            val soft = decoderName[0].let { it.startsWith("c2.android") || it.startsWith("OMX.google") }
            val speedText = "${"%.2f".format(speed).trimEnd('0').trimEnd('.')}x"
            PlayerMenuHost(
                open = panel.isNotEmpty() && !inPip,
                title = when (page) {
                    "slides" -> "幻灯片播放";
                    "speed" -> "倍速"; "sub" -> "字幕"; "audio" -> "音轨"; "loop" -> "循环"; "enhance" -> "画质增强"
                    "quality" -> "画质与解码"; "more" -> "更多"; "sleep" -> "睡眠定时"; "info" -> "信息"; else -> null
                },
                onBack = { panel = "main" },
                onClose = { panel = "" },
            ) {
                when (page) {
                    "slides" -> SlideshowMenu(c, ui, ui.slideSource)
                    "speed" -> {
                        val row1 = listOf(0.5f, 0.75f, 1f, 1.25f); val row2 = listOf(1.5f, 2f, 3f, 4f)
                        Spacer(Modifier.height(4.dp))
                        MenuChips(row1.map { "${it.toString().removeSuffix(".0")}x" }, row1.indexOfFirst { abs(it - speed) < 0.01f }) { i -> speed = row1[i]; pp?.let { it.playbackParameters = it.playbackParameters.withSpeed(speed) } }
                        Spacer(Modifier.height(4.dp))
                        MenuChips(row2.map { "${it.toString().removeSuffix(".0")}x" }, row2.indexOfFirst { abs(it - speed) < 0.01f }) { i -> speed = row2[i]; pp?.let { it.playbackParameters = it.playbackParameters.withSpeed(speed) } }
                        MenuDivider()
                        MenuRow("自定义…", "当前 $speedText") { panel = ""; dialog = "speed" }
                    }
                    "sub" -> {
                        if (subOpts.isEmpty()) MenuNote("此视频没有内嵌字幕")
                        else MenuOptions(listOf("关闭" to subOff) + subOpts.map { it.label to (it.selected && !subOff) }) { i ->
                            if (pp != null) {
                                if (i == 0) pp.trackSelectionParameters = pp.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                                else selectTrack(pp, subOpts[i - 1])
                            }
                            panel = ""
                        }
                    }
                    "audio" -> {
                        if (audioOpts.isEmpty()) MenuNote("没有可选音轨")
                        else MenuOptions(audioOpts.map { it.label to it.selected }) { i ->
                            if (pp != null) { selectTrack(pp, audioOpts[i]); AppLog.i("player", "选择音轨 ${audioOpts[i].label}") }
                            panel = ""
                        }
                    }
                    "loop" -> if (ui.slideshowMode) {
                        MenuNote("幻灯片中视频播完后切换，不启用单个或 A-B 循环")
                    } else {
                        val abText = when { abA == null -> "A-B 循环:设置起点 A"; abB == null -> "A-B 循环:设置终点 B"; else -> "A-B 循环:取消(${fmt(abA!!)} – ${fmt(abB!!)})" }
                        MenuOptions(listOf("不循环" to (!loop && abA == null), "单个循环" to loop, abText to (abA != null))) { i ->
                            when (i) {
                                0, 1 -> {
                                    loop = i == 1; abA = null; abB = null
                                    pp?.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                                }
                                else -> {
                                    val now = pp?.currentPosition ?: 0L
                                    when {
                                        abA == null -> { abA = now; showHud(Hud(HeroIcons.Repeat, "起点 A ${fmt(now)}")) }
                                        abB == null -> if (now > abA!!) { abB = now; loop = false; pp?.repeatMode = Player.REPEAT_MODE_OFF; showHud(Hud(HeroIcons.Repeat, "循环 ${fmt(abA!!)} – ${fmt(now)}")) } else showHud(Hud(HeroIcons.Repeat, "终点要在起点之后"))
                                        else -> { abA = null; abB = null; showHud(Hud(HeroIcons.Repeat, "已取消 A-B 循环")) }
                                    }
                                }
                            }
                            panel = ""
                        }
                    }
                    "enhance" -> {
                        val frcs = listOf("off", "lsfg_low", "lsfg")
                        MenuLabel("补帧(LSFG)")
                        if (!com.localtg.render.Lsfg.deviceSupported) {
                            MenuNote(com.localtg.render.Lsfg.UNSUPPORTED_TEXT, Vx.Danger)
                        } else {
                        MenuChips(listOf("关闭", "低功耗", "标准"), frcs.indexOf(cfg.enhFrc).coerceAtLeast(0)) { i -> c.settings.update { copy(enhFrc = frcs[i]) } }
                        MenuNote(
                            when (cfg.enhFrc) {
                                "lsfg_low" -> "低功耗:目标 60 帧,省电发热小,精度自动调整。"
                                "lsfg" -> "标准:补到屏幕最高刷新率(≤120Hz),最顺滑,最费电。"
                                else -> "把 24 / 30 帧视频补到更高帧率。"
                            },
                        )
                        }
                        if (cfg.enhFrc != "off" && com.localtg.render.Lsfg.deviceSupported) {
                            when (com.localtg.render.Lsfg.state) {
                                1 -> MenuNote("正在提取着色器(只有第一次需要几秒)…", Vx.Warning)
                                3 -> MenuNote("LSFG 不可用:" + com.localtg.render.Lsfg.error, Vx.Danger)
                                else -> {}
                            }
                        }
                        MenuDivider()
                        MenuSwitch("SDR 转 HDR", cfg.enhHdr != "off") { on -> c.settings.update { copy(enhHdr = if (on) "auto" else "off") } }
                        MenuDivider()
                        MenuRow("关闭全部增强", arrow = false) { c.settings.update { copy(enhFrc = "off", enhHdr = "off") } }
                    }
                    "quality" -> {
                        // 转码只改码率,不改分辨率;只提供 6M 及以下的档位(再高不如直接播原文件),低码率档位给得更密
                        val srvMax = c.api.caps.maxTranscodeBitrate
                        val rates = listOf<Int?>(null) + com.localtg.data.QualityTiers.tiers(srvMax)
                        val names = listOf("原画") + com.localtg.data.QualityTiers.tiers(srvMax).map { com.localtg.data.QualityTiers.label(it) }
                        val cur = rates.indexOf(transcodeBitrate)
                        fun pick(i: Int) {
                            panel = ""
                            manuallySelectedQuality = true
                            // Clicking the already active automatic tier is still an explicit choice to remember.
                            rememberPlaybackChoice(c, rates[i], tCodec)
                            if (rates[i] != transcodeBitrate) {
                                resumeMs = pp?.currentPosition ?: 0L
                                useSoftware = false
                                transcodeBitrate = rates[i]
                                AppLog.i("player", "手动切换画质:" + (rates[i]?.let { "转码 ${it / 1000}kbps" } ?: "原画"))
                            }
                        }
                        MenuLabel("播放画质(转码只调码率,分辨率不变)")
                        rates.chunked(4).forEachIndexed { row, group ->
                            if (row > 0) Spacer(Modifier.height(4.dp))
                            MenuChips(names.subList(row * 4, row * 4 + group.size), cur - row * 4) { i -> pick(row * 4 + i) }
                        }
                        MenuLabel("转码编码")
                        val codecs = c.api.caps.codecs
                        val prefIdx = when (cfg.playerCodec) { "h264" -> 1; "h265" -> 2; else -> 0 }
                        MenuChips(listOf("自动", "H.264", "H.265"), prefIdx) { i ->
                            val pref = listOf("auto", "h264", "h265")[i]
                            val resolved = com.localtg.data.DeviceCodecs.resolveCodec(pref, codecs)
                            c.settings.update { copy(playerCodec = pref) }
                            if (resolved != tCodec) {
                                tCodec = resolved
                                if (transcodeBitrate != null) { resumeMs = pp?.currentPosition ?: 0L; panel = "" }
                            }
                            rememberPlaybackChoice(c, com.localtg.data.qualityForCodecChange(c.settings.value, transcodeBitrate), resolved)
                        }
                        MenuNote(
                            when {
                                "h265" !in codecs -> "服务端没有 H.265 硬件编码(需要 Intel QSV),只能转成 H.264。当前编码:${tCodec.uppercase()}"
                                !com.localtg.data.DeviceCodecs.hevcHardware -> "手机没有 H.265 硬解,自动会选 H.264。当前编码:${tCodec.uppercase()}"
                                else -> "H.265 在相同码率下画质更好、相同画质更省流量。自动 = 手机能硬解就用 H.265。当前编码:${tCodec.uppercase()}"
                            },
                        )
                        if (cfg.rememberPlayback) MenuNote("已开启「记住播放设置」:手动选择的画质和编码会用于后面的视频，不会被自动降档覆盖，并同步到服务器(可在 设置 → 视频播放 里关闭)。")
                        MenuLabel("解码方式")
                        MenuChips(listOf("硬件解码", "软件解码"), if (decoderName[0].isEmpty()) -1 else if (soft) 1 else 0) { i ->
                            panel = ""
                            resumeMs = pp?.currentPosition ?: 0L
                            modeOverride = if (i == 0) "hw_first" else "sw_first"
                        }
                        MenuNote("当前解码器:${decoderName[0].ifEmpty { "—" }}。切换后从当前位置重新加载;硬解失败时也会自动改用软解。")
                    }
                    "sleep" -> MenuOptions(
                        listOf("关闭" to (ui.sleepAt == 0L), "15 分钟" to false, "30 分钟" to false, "45 分钟" to false, "60 分钟" to false, "90 分钟" to false, "播完当前视频后停止" to (ui.sleepAt == -1L)),
                    ) { i ->
                        ui.sleepAt = when (i) {
                            0 -> 0L; 6 -> -1L
                            else -> android.os.SystemClock.elapsedRealtime() + listOf(0, 15, 30, 45, 60, 90)[i] * 60_000L
                        }
                        panel = ""
                    }
                    "info" -> {
                        val v = pp?.videoFormat
                        // 开头几行和图片信息一样(名称、位置、大小、时间、格式),下面是视频特有的
                        CommonInfoRows(c, item, size = sizeLabel(item, transcodeBitrate, pp?.duration ?: 0L))
                        if (transcodeBitrate != null) MenuInfo("原文件", formatSize(item.size))
                        MenuDivider()
                        MenuInfo("时长", fmt(pp?.duration ?: 0L))
                        MenuInfo("解码器", decoderName[0].ifEmpty { "—" })
                        if (v != null) {
                            MenuDivider()
                            MenuInfo("视频", listOfNotNull(codecName(v.sampleMimeType), v.codecs?.let { "($it)" }).joinToString(" "))
                            MenuInfo("分辨率", "${v.width}×${v.height}" + (if (v.frameRate > 0) "  ${"%.2f".format(v.frameRate)} fps" else ""))
                            if (v.bitrate > 0) MenuInfo("码率", "${v.bitrate / 1000} kbps")
                            if (v.colorInfo != null) MenuInfo("色彩", v.colorInfo.toString())
                        }
                        if (audioOpts.isNotEmpty() || subOpts.isNotEmpty()) MenuDivider()
                        audioOpts.forEachIndexed { i, o -> MenuInfo(if (i == 0) "音轨" else "", (if (o.selected) "● " else "○ ") + o.label) }
                        subOpts.forEachIndexed { i, o -> MenuInfo(if (i == 0) "字幕" else "", o.label) }
                        item.video?.let { vi ->
                            MenuDivider()
                            MenuInfo("容器", vi.container.ifEmpty { "—" })
                            MenuInfo("HDR", vi.hdr.ifEmpty { "无" })
                        }
                    }
                    "more" -> {
                        MenuRow("跳转到指定时间", arrow = false) { panel = ""; dialog = "jump" }
                        MenuRow("小窗播放", arrow = false) { panel = ""; enterPip() }
                        MenuRow("睡眠定时", if (ui.sleepAt != 0L) "已设置" else "关闭") { panel = "sleep" }
                    }
                    else -> {
                        MenuRow("幻灯片播放", slideshowSummary(ui)) { panel = "slides" }
                        MenuRow("倍速", speedText) { panel = "speed" }
                        MenuRow("字幕", if (subOpts.isEmpty()) "无" else if (subOff) "关闭" else subOpts.firstOrNull { it.selected }?.label) { panel = "sub" }
                        MenuRow("音轨", audioOpts.firstOrNull { it.selected }?.label ?: "—") { panel = "audio" }
                        // 自动音量均衡:标题后面是这个视频固定下来的系数(×1.0 = 原样;和系统音量无关,调音量时不会变);开头几秒还在测时显示"测量中"
                        val gain = normalizer?.let { n -> if (!cfg.volumeNormalize) "" else n.lockedDb?.let { "  ×" + "%.1f".format(LoudnessNormalizer.dbToLin(it)) } ?: "  测量中" } ?: ""
                        MenuSwitch("音量均衡$gain", cfg.volumeNormalize) { on -> c.settings.update { copy(volumeNormalize = on) } }
                        MenuDivider()
                        MenuRow("画面比例", when (resize) { "fit" -> "适应屏幕"; "zoom" -> "裁剪填满"; else -> "拉伸填满" }, arrow = false) {
                            resize = when (resize) { "fit" -> "zoom"; "zoom" -> "fill"; else -> "fit" }
                        }
                        MenuRow("循环", when { abA != null -> "A-B"; loop -> "单个循环"; else -> "关闭" }) { panel = "loop" }
                        MenuDivider()
                        MenuRow(
                            "画质增强",
                            listOfNotNull(
                                when (cfg.enhFrc) { "lsfg" -> "补帧"; "lsfg_low" -> "补帧·低功耗"; else -> null },
                                if (cfg.enhHdr != "off") "HDR" else null,
                            ).joinToString(" · ").ifEmpty { "关闭" },
                        ) { panel = "enhance" }
                        MenuRow("画质与解码", (transcodeBitrate?.let { "转码 ${"%.1f".format(it / 1_000_000f)}M" } ?: "原画") + if (decoderName[0].isEmpty()) "" else if (soft) " · 软解" else " · 硬解") { panel = "quality" }
                        MenuRow("更多", "跳转 · 小窗 · 睡眠") { panel = "more" }
                        MenuDivider()
                        // 和图片菜单同一组、同一顺序的文件操作
                        CommonFileRows(c, item, onClose = { panel = "" }, onBack = onBack, onInfo = { panel = "info" })
                    }
                }
            }
        }
    }

    // ---------------- 对话框
    val p = player
    when (dialog) {
        "speed" -> SpeedDialog(speed, { dialog = "" }) { v ->
            speed = v; p?.let { it.playbackParameters = it.playbackParameters.withSpeed(v) }
            AppLog.i("player", "倍速 ${v}x")
        }
        "jump" -> JumpDialog(p?.duration ?: 0L, { dialog = "" }) { ms -> p?.seekTo(ms); dialog = "" }
    }
}

/** 把 ExoPlayer 的错误翻译成人话:区分下载中断的不完整文件、网络问题、文件已不存在等。 */
private fun friendlyPlayerError(e: PlaybackException, item: Item): String {
    var c: Throwable? = e
    var http: Int? = null
    var eof = false
    while (c != null) {
        if (c is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) http = c.responseCode
        if (c is java.io.EOFException) eof = true
        c = c.cause
    }
    return when {
        http == 416 || eof || e.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ->
            "视频文件不完整(多半是下载中断留下的),无法播放到被截断处之后"
        http == 404 -> "文件已不存在,可能被移动或删除了(服务端下次扫描会更新)"
        http == 422 -> "文件大小为 0 字节(下载失败留下的空文件)"
        http == 401 || http == 403 -> "登录已失效,请重新登录"
        e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "连接服务器失败或超时,请检查网络和服务端是否在运行"
        e.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED -> "视频文件已损坏,无法解析"
        else -> "无法播放:${e.errorCodeName}"
    }
}

private fun selectTrack(p: ExoPlayer, o: TrackOpt) {
    p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(o.group.type, false)
        .setOverrideForType(TrackSelectionOverride(o.group.mediaTrackGroup, o.index))
        .build()
}

// ---------------------------------------------------------------- 组件

// 控制按钮统一用 ViewerStyle.kt 里和网页一致的样式(ghost 圆形图标按钮 / 半透明圆形大按钮)
@Composable
private fun CtrlIcon(icon: ImageVector, desc: String, enabled: Boolean = true, tint: Color = Color.White, onClick: () -> Unit) =
    VxIconButton(icon, desc, enabled, tint, onClick = onClick)

/** 快退 / 快进的秒数按钮:14sp 中粗等宽数字。 */
@Composable
private fun TextCtrl(text: String, onClick: () -> Unit) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(Modifier.size(44.dp).pressScale(src, 0.12f).clip(CircleShape).hapticClickable(src, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, style = Vx.BodyMedium.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun RoundBtn(icon: ImageVector, desc: String, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, onClick: () -> Unit) =
    VxGlassButton(icon, desc, size, modifier, onClick)

/**
 * 进度条(重做):
 *  - 三层轨道:底(白 24%)/ **已缓冲**(白 55%,从"还留在缓冲里的最早位置"到 ExoPlayer 的 bufferedPosition)/ 已播放(强调色),
 *    圆角、拖动时变粗、滑块变大;
 *  - 点一下轨道任意位置直接跳过去;在进度条任意位置按住左右拖动 = **相对拖动**:从当前进度开始,按"滑动距离 / 轨道宽度 × 灵敏度"增减(不跳到手指位置);拖动时暂停、画面实时跟着走(已缓冲区域每 70ms、没缓冲的每 150ms 按关键帧跳一次),
 *    松手后精确定位到那一帧、恢复原来的播放状态;拖过的地方都进视频缓存,来回拖不会重复下载;
 *  - 拖动时上方浮出时间气泡("目标时间 / 总时长",带相对当前位置的 ±偏移);
 *  - 左边已播放时间,右边总时长(点一下切换成剩余时间)。
 *
 * 已缓冲区域:ExoPlayer 只告诉我们"当前位置往后缓冲到哪",往回还保留多少取决于后向缓冲(见 createPlayer 的 setBackBuffer),
 * 所以这里自己记一个"缓冲起点":连续播放时起点跟着往前挪(只保留 backMs 的后向缓冲);用户跳到缓冲之外时,起点重置为新位置。
 */
@Composable
private fun SeekBar(player: ExoPlayer, remaining: Boolean, backMs: Long, sensitivity: Float, onToggleRemaining: () -> Unit) {
    val accent = Vx.Accent
    val hapS = LocalHaptics.current
    var lastBucket by remember { mutableLongStateOf(-1L) }
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var buf by remember { mutableLongStateOf(0L) }
    var bufStart by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(0f) }
    // 相对拖动:按下时的手指位置和当时的播放进度(不管手指按在进度条哪里,都从当前进度开始加减)
    var dragStartX by remember { mutableFloatStateOf(0f) }
    var dragStartFrac by remember { mutableFloatStateOf(0f) }
    var lastLiveSeek by remember { mutableLongStateOf(0L) }
    var wasPlaying by remember { mutableStateOf(false) }
    var widthPx by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(player) {
        var lastBuf = 0L
        while (true) {
            val p = player.currentPosition
            val d = player.duration.coerceAtLeast(0)
            val b = maxOf(player.bufferedPosition, p)
            if (!dragging) pos = p
            dur = d
            buf = b
            // 缓冲起点:跳到缓冲之外(向前超过已缓冲的末尾,或向后超过起点)就重置;否则只保留 backMs 的后向缓冲
            bufStart = if (p > lastBuf + 1500 || p < bufStart - 500) p else maxOf(bufStart, p - backMs).coerceAtLeast(0)
            lastBuf = b
            delay(100)
        }
    }

    fun fracAt(x: Float, pad: Float): Float = ((x - pad) / (widthPx - 2 * pad).coerceAtLeast(1f)).coerceIn(0f, 1f)
    val shown = if (dragging) (dragFrac * dur).toLong() else pos
    val frac = if (dur > 0) (if (dragging) dragFrac else pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    val trackH by androidx.compose.animation.core.animateDpAsState(if (dragging) 8.dp else 4.dp, label = "trackH")
    val thumbR by androidx.compose.animation.core.animateDpAsState(if (dragging) 10.dp else 6.dp, label = "thumbR")

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(fmt(shown), color = Color.White, style = Vx.Num, modifier = Modifier.width(52.dp))
        Box(Modifier.weight(1f).height(40.dp)) {
            val padPx = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.toPx() }
            androidx.compose.foundation.Canvas(
                Modifier.fillMaxSize()
                    .onSizeChanged { widthPx = it.width.toFloat() }
                    // 点一下:直接跳到那个位置
                    .pointerInput(dur) {
                        detectTapGestures { off ->
                            if (dur > 0) {
                                val t = (fracAt(off.x, padPx) * dur).toLong()
                                player.seekTo(t)
                                pos = t
                            }
                        }
                    }
                    // 拖动:画面实时跟着走(已缓冲区域每 70ms、其它每 150ms 按关键帧跳),松手精确定位
                    .pointerInput(dur) { // 不能把 bufStart / buf 当 key:它们每 100ms 变一次,会把正在进行的拖动打断
                        detectHorizontalDragGestures(
                            // 按住进度条滑动 = 相对、高灵敏度的搓动(单手握平板时拇指够不到当前播放点也能用):
                            //  - 在进度条上任何位置按下都不跳,从**当前进度**开始;
                            //  - 左右滑动按"滑动距离 / 进度条宽度 × 灵敏度"增减百分比(灵敏度 ×3 = 滑进度条宽度的 1/3 走完整个视频);
                            //  - 拖动期间暂停播放、按关键帧快速跳(画面实时跟着走),松手精确定位并恢复原来的播放状态;
                            //  - 拖过的地方都进视频缓存,来回拖不会重复下载。轻点进度条仍是直接跳到点的位置。
                            onDragStart = { off ->
                                if (dur > 0) {
                                    lastBucket = -1L
                                    dragging = true
                                    dragStartX = off.x
                                    dragStartFrac = (pos.toFloat() / dur).coerceIn(0f, 1f)
                                    dragFrac = dragStartFrac
                                    wasPlaying = player.playWhenReady
                                    player.playWhenReady = false
                                    player.setSeekParameters(androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC)
                                }
                            },
                            onDragEnd = {
                                if (dragging) {
                                    val t = (dragFrac * dur).toLong()
                                    player.setSeekParameters(androidx.media3.exoplayer.SeekParameters.EXACT)
                                    player.seekTo(t); pos = t
                                    player.playWhenReady = wasPlaying
                                }
                                dragging = false
                            },
                            onDragCancel = {
                                if (dragging) { player.setSeekParameters(androidx.media3.exoplayer.SeekParameters.EXACT); player.playWhenReady = wasPlaying }
                                dragging = false
                            },
                        ) { change, _ ->
                            change.consume()
                            val trackW = (widthPx - 2 * padPx).coerceAtLeast(1f)
                            dragFrac = (dragStartFrac + (change.position.x - dragStartX) / trackW * sensitivity).coerceIn(0f, 1f)
                            val t = (dragFrac * dur).toLong()
                            // 每跨过 10 秒一个很轻的刻度(拖得快时由 Haptics 限频,不会连成嗡嗡声)
                            val bucket = t / 10_000
                            if (lastBucket >= 0 && bucket != lastBucket) hapS.perform(Hap.Segment)
                            lastBucket = bucket
                            val now = android.os.SystemClock.elapsedRealtime()
                            // 已缓冲的区域跟得更紧(每 70ms);没缓冲的每 150ms 跳一次关键帧(网络请求不至于太密)
                            val gap = if (t in bufStart..buf) 70 else 150
                            if (now - lastLiveSeek > gap) { lastLiveSeek = now; player.seekTo(t) }
                        }
                    },
            ) {
                val cy = size.height / 2
                val x0 = padPx
                val x1 = size.width - padPx
                val w = (x1 - x0).coerceAtLeast(1f)
                val th = trackH.toPx()
                val r = androidx.compose.ui.geometry.CornerRadius(th / 2, th / 2)
                fun xs(ms: Long) = x0 + w * (if (dur > 0) (ms.toFloat() / dur).coerceIn(0f, 1f) else 0f)
                fun bar(a: Float, b: Float, c: Color) {
                    if (b > a) drawRoundRect(c, androidx.compose.ui.geometry.Offset(a, cy - th / 2), androidx.compose.ui.geometry.Size(b - a, th), r)
                }
                bar(x0, x1, Color(0x3DFFFFFF))                                   // 底
                if (dur > 0) bar(xs(bufStart), xs(maxOf(buf, bufStart)), Color(0x8CFFFFFF)) // 已缓冲
                val px = x0 + w * frac
                bar(x0, px, accent)                                              // 已播放
                // 滑块:网页 Slider 同款的白色圆点 + 柔和阴影(不再是中间带强调色小点的双圈)
                val tr = thumbR.toPx()
                drawCircle(Color(0x33000000), tr + 3.dp.toPx(), androidx.compose.ui.geometry.Offset(px, cy + 1.dp.toPx()))
                drawCircle(Color.White, tr, androidx.compose.ui.geometry.Offset(px, cy))
            }
            if (dragging && dur > 0) {
                val delta = shown - pos
                Row(
                    Modifier.align(Alignment.TopCenter).offset(y = (-40).dp)
                        .shadow(10.dp, CircleShape).clip(CircleShape).background(Vx.Overlay)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(fmt(shown), color = Vx.Fg, style = Vx.Num.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold))
                    Text(
                        "  " + (if (delta >= 0) "+" else "−") + fmt(kotlin.math.abs(delta)),
                        color = if (delta >= 0) Vx.Success else Vx.Danger, style = Vx.Small.copy(fontFeatureSettings = "tnum"),
                    )
                    if (shown !in bufStart..buf) Text("  加载中", color = Vx.Muted, style = Vx.Small)
                }
            }
        }
        Text(
            if (remaining) "-" + fmt(dur - shown) else fmt(dur), color = Color.White, style = Vx.Num,
            modifier = Modifier.width(60.dp).clickable(onClick = onToggleRemaining), textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}

@Composable
private fun SpeedDialog(current: Float, onDismiss: () -> Unit, onSet: (Float) -> Unit) {
    var v by remember { mutableFloatStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Vx.Overlay, shape = Vx.CardShape, titleContentColor = Vx.Fg, textContentColor = Vx.Fg,
        title = { Text("播放速度  ${"%.2f".format(v)}x", style = Vx.Title.copy(fontFeatureSettings = "tnum")) },
        text = {
            Column {
                Slider(value = v, onValueChange = { v = (it * 20).roundToInt() / 20f; onSet(v) }, valueRange = 0.25f..4f, colors = vxSliderColors())
                val presets = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f)
                MenuChips(presets.map { "${it}x".replace(".0x", "x") }, presets.indexOfFirst { kotlin.math.abs(it - v) < 0.01f }) { i -> v = presets[i]; onSet(presets[i]) }
            }
        },
        confirmButton = { VxButton("完成", primary = true, onClick = onDismiss) },
    )
}

@Composable
private fun JumpDialog(durationMs: Long, onDismiss: () -> Unit, onJump: (Long) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Vx.Overlay, shape = Vx.CardShape, titleContentColor = Vx.Fg, textContentColor = Vx.Fg,
        title = { Text("跳转到指定时间", style = Vx.Title) },
        text = {
            Column {
                // 网页输入框同款:圆角 12dp、次级表面底色、聚焦时强调色描边
                androidx.compose.material3.OutlinedTextField(
                    value = text, onValueChange = { text = it.filter { ch -> ch.isDigit() || ch == ':' } }, singleLine = true,
                    placeholder = { Text("例如 12:30 或 1:02:30", color = Vx.Muted, style = Vx.Body) },
                    textStyle = Vx.Body.copy(color = Vx.Fg, fontFeatureSettings = "tnum"),
                    shape = RoundedCornerShape(12.dp),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Vx.Accent, unfocusedBorderColor = Color.Transparent, cursorColor = Vx.Accent,
                        focusedContainerColor = Vx.Surface2, unfocusedContainerColor = Vx.Surface2,
                    ),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Text(
                    "格式 分:秒 或 时:分:秒" + if (durationMs > 0) ",总时长 ${fmt(durationMs)}" else "",
                    color = Vx.Muted, style = Vx.Small, modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            VxButton("跳转", primary = true) {
                val parts = text.split(':').mapNotNull { it.toLongOrNull() }
                val sec = when (parts.size) { 1 -> parts[0]; 2 -> parts[0] * 60 + parts[1]; 3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]; else -> -1L }
                if (sec >= 0) onJump((sec * 1000).coerceAtMost(if (durationMs > 0) durationMs else Long.MAX_VALUE))
            }
        },
        dismissButton = { VxButton("取消", onClick = onDismiss) },
    )
}

/**
 * 「记住画质」:使用手动选择的转码档位，不按原视频码率悄悄改回原画。
 */
internal fun rememberedTranscode(c: com.localtg.AppContainer, item: Item): Int? {
    return com.localtg.data.rememberedVideoBitrate(c.settings.value, c.api.caps.maxTranscodeBitrate, c.isLocal, item.brokenLabel() != null)
}

/** 用户在播放器里选了画质 / 编码:记在本机并同步到服务器(服务端据此给后续请求做默认值、预热下一个视频)。 */
internal fun rememberPlaybackChoice(c: com.localtg.AppContainer, bitrate: Int?, codec: String) {
    val s = c.settings.value
    if (!s.rememberPlayback || c.isLocal) return
    val now = System.currentTimeMillis()
    val q = bitrate ?: 0
    c.settings.update { copy(playerQuality = q, playerPrefAt = now) }
    if (c.api.caps.playerPrefs) c.scope.launch {
        runCatching { c.api.putPlayerPref(com.localtg.data.PlayerPref(bitrate = q, codec = codec, direct = q == 0, savedAt = now)) }
    }
}

/**
 * 转码后的预估体积:时长 × (视频码率 + 约 128 kbps 的音频)/ 8。码率是上限(服务端 maxrate),实际可能更小;
 * 不会超过原文件(原码率本来就比目标低时转码不会变大)。拿不到时长(索引里没有、播放器也还没读到)返回 null。
 */
internal fun transcodeEstimate(item: Item, bps: Int?, playerDurMs: Long): Long? {
    if (bps == null || bps <= 0) return null
    val dur = (item.durationMs ?: 0L).takeIf { it > 0 } ?: playerDurMs.takeIf { it > 0 } ?: return null
    return minOf(item.size.takeIf { it > 0 } ?: Long.MAX_VALUE, dur * (bps + 128_000L) / 8000)
}

/** 体积显示:没转码是文件大小;转码中是「≈预估体积」(完整写法带上原文件大小)。 */
internal fun sizeLabel(item: Item, bps: Int?, playerDurMs: Long, short: Boolean = false): String {
    val est = transcodeEstimate(item, bps, playerDurMs) ?: return formatSize(item.size)
    return if (short) "≈${formatSize(est)}(原 ${formatSize(item.size)})" else "≈${formatSize(est)}(转码后预估,原 ${formatSize(item.size)})"
}

/**
 * 新打开视频时的初始转码码率:先看「记住的播放设置」;没有明确选过(没选过 / 没开记住)时,「自动画质」按网速估计决定 ——
 * 视频码率明显高于网速的 70%(经内网穿透 / 云中继时常见)就直接转码到网速扛得住的最高档,不用先卡一次再降。
 * 用户明确选过原画(记住的是 0)时尊重他的选择,只靠播放中的卡顿检测兜底。
 */
internal fun initialTranscode(c: com.localtg.AppContainer, item: Item): Int? {
    // 已经完整预加载到手机上的短视频:直接读本地缓存播放(点开就出画面),不转码
    com.localtg.render.Assets.app?.let { ctx -> if (VideoCache.isShort(item) && VideoCache.isFullyCached(ctx, c, item)) return null }
    rememberedTranscode(c, item)?.let { return it }
    val s = c.settings.value
    if (!s.autoQuality || c.isLocal || !c.api.transcodeOk || item.brokenLabel() != null) return null
    if (s.rememberPlayback && s.playerQuality >= 0) return null
    val est = com.localtg.data.NetEstimate.fresh
    val orig = com.localtg.data.originalBps(item)
    if (est <= 0 || orig <= 0 || orig <= est * 7 / 10) return null
    return com.localtg.data.tierAtMost(est * 7 / 10, c.api.caps.maxTranscodeBitrate)
}

/** 双击快进快退的一次显示:side -1 左 / 1 右,seconds 这一串累计的秒数,at 最后一次点击的位置,seq 每点一次 +1。 */
private class SeekFx(val side: Int, val seconds: Int, val at: androidx.compose.ui.geometry.Offset, val seq: Int)

/**
 * VLC 式的双击快进快退反馈:点的那一侧出现一块半圆的浅色区域(弧边朝屏幕中间),从手指处扩散一圈波纹(450ms),
 * 中间三个箭头依次亮起,下面是累计秒数("+30 秒")。连续点击时波纹重新扩散、秒数累加;最后一次点击 750ms 后淡出。
 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.SeekRipple(fx: SeekFx?) {
    val last = remember { arrayOfNulls<SeekFx>(1) }
    if (fx != null) last[0] = fx
    val alpha by androidx.compose.animation.core.animateFloatAsState(if (fx != null) 1f else 0f, androidx.compose.animation.core.tween(if (fx != null) 120 else 220), label = "seekFx")
    val f = last[0] ?: return
    if (fx == null && alpha <= 0.01f) return
    val ripple = remember(f.seq) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(f.seq) { ripple.animateTo(1f, androidx.compose.animation.core.tween(450, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) }
    val phase by androidx.compose.animation.core.rememberInfiniteTransition(label = "chev").animateFloat(
        0f, 3f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.LinearEasing)), label = "chevPhase",
    )
    Box(
        Modifier.matchParentSize().graphicsLayer { this.alpha = alpha }.drawBehind {
            val rw = size.width * 0.42f
            val oval = if (f.side < 0) androidx.compose.ui.geometry.Rect(-rw, -size.height * 0.2f, rw, size.height * 1.2f)
            else androidx.compose.ui.geometry.Rect(size.width - rw, -size.height * 0.2f, size.width + rw, size.height * 1.2f)
            val path = androidx.compose.ui.graphics.Path().apply { addOval(oval) }
            clipPath(path) {
                drawRect(Color.White.copy(alpha = 0.10f))
                drawCircle(Color.White.copy(alpha = 0.22f * (1f - ripple.value)), rw * 1.3f * ripple.value, f.at)
            }
        },
    ) {
        Column(
            Modifier.align(if (f.side < 0) Alignment.CenterStart else Alignment.CenterEnd).fillMaxWidth(0.3f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row {
                for (i in 0 until 3) {
                    val lit = phase.toInt() == (if (f.side > 0) i else 2 - i)
                    Icon(
                        HeroIcons.ChevronRight, null, tint = Color.White.copy(alpha = if (lit) 1f else 0.35f),
                        modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = if (f.side < 0) 180f else 0f },
                    )
                }
            }
            Text(
                (if (f.side > 0) "+" else "−") + f.seconds + " 秒", color = Color.White,
                style = Vx.BodyMedium.copy(fontFeatureSettings = "tnum", shadow = androidx.compose.ui.graphics.Shadow(Color(0x66000000), blurRadius = 6f)),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
