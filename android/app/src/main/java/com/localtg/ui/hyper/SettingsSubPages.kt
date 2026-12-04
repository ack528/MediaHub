package com.localtg.ui.hyper

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localtg.AppContainer
import com.localtg.data.AppJson
import com.localtg.data.DEFAULT_SLIDE_BAR_COLOR
import com.localtg.data.slideBarArgb
import com.localtg.render.HardwareProbe
import com.localtg.render.HwReport
import com.localtg.render.Lsfg
import com.localtg.render.LsfgNative
import com.localtg.ui.CodecGroup
import com.localtg.ui.formatDateTime
import com.localtg.ui.probeDeviceCodecs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

// ---------------------------------------------------------------- 文件夹列表 / 浏览 / 查看器 / 图片

@Composable
fun FoldersSettingsPage(c: AppContainer, onBack: () -> Unit) {
    val s by c.settings.state.collectAsState()
    HyperPage(title = "文件夹列表", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            item("sort") {
                HyperGroup(title = "排序与过滤") {
                    HyperChoiceRow(
                        title = "文件夹排序",
                        summary = "首页与盘符标签页共用",
                        current = s.dialogSort,
                        options = listOf("recent" to "最近更新（默认）", "name" to "名称 A → Z", "count" to "媒体数量（多 → 少）", "path" to "路径"),
                        onSelect = { v -> c.settings.update { copy(dialogSort = v) } },
                    )
                    HyperChoiceRow(
                        title = "隐藏小文件夹",
                        summary = "搜索结果不受影响",
                        current = s.dialogMinCount,
                        options = listOf(0 to "不隐藏", 2 to "少于 2 个", 5 to "少于 5 个", 10 to "少于 10 个", 30 to "少于 30 个"),
                        onSelect = { v -> c.settings.update { copy(dialogMinCount = v) } },
                    )
                }
            }
            item("row") {
                HyperGroup(title = "每一行") {
                    HyperChoiceRow(
                        title = "第二行内容",
                        current = s.dialogSubtitle,
                        options = listOf("last" to "最近浏览的文件名", "path" to "所在路径", "none" to "不显示"),
                        onSelect = { v -> c.settings.update { copy(dialogSubtitle = v) } },
                    )
                    HyperSwitchRow(
                        checked = s.avatarCover,
                        onCheckedChange = { v -> c.settings.update { copy(avatarCover = v) } },
                        title = "头像使用文件夹封面",
                        summary = "关闭后只显示文件夹图标，更省流量",
                    )
                }
            }
        }
    }
}

@Composable
fun BrowseSettingsPage(c: AppContainer, onBack: () -> Unit) {
    val s by c.settings.state.collectAsState()
    HyperPage(title = "浏览", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            item("open") {
                HyperGroup(title = "打开文件夹") {
                    HyperSwitchRow(s.swipeGroups, { v -> c.settings.update { copy(swipeGroups = v) } }, "左右滑动切换盘符")
                    HyperSwitchRow(s.rememberPosition, { v -> c.settings.update { copy(rememberPosition = v) } }, "记住浏览位置", "再次打开文件夹时回到上次退出位置，并记住视图和排序")
                }
            }
            item("sort") {
                HyperGroup(title = "默认排序") {
                    HyperChoiceRow(
                        "排序依据", null, s.defaultSort,
                        listOf("auto" to "自动", "name" to "文件名称", "taken" to "文件时间", "size" to "文件大小", "type" to "文件类型"),
                    ) { v -> c.settings.update { copy(defaultSort = v) } }
                    HyperChoiceRow(
                        "排序方向", null, s.defaultSortDir,
                        listOf("auto" to "自动", "asc" to "升序", "desc" to "降序"),
                    ) { v -> c.settings.update { copy(defaultSortDir = v) } }
                }
            }
            item("grid") {
                HyperGroup(title = "网格与时间线") {
                    HyperChoiceRow("默认列数", null, s.defaultColumns, listOf(2 to "2 列", 3 to "3 列", 4 to "4 列", 5 to "5 列", 6 to "6 列")) { v ->
                        c.settings.update { copy(defaultColumns = v) }
                    }
                    HyperChoiceRow("格子间距", null, s.gridSpacing, listOf(0 to "无", 1 to "1 dp（默认）", 2 to "2 dp", 4 to "4 dp", 8 to "8 dp")) { v ->
                        c.settings.update { copy(gridSpacing = v) }
                    }
                    HyperChoiceRow("缩略图清晰度", null, s.gridThumbWidth, listOf(320 to "标准", 480 to "高（默认）", 720 to "很高", 960 to "最高")) { v ->
                        c.settings.update { copy(gridThumbWidth = v) }
                    }
                    HyperSwitchRow(s.showVideoName, { v -> c.settings.update { copy(showVideoName = v) } }, "显示文件名")
                    HyperSwitchRow(s.showDuration, { v -> c.settings.update { copy(showDuration = v) } }, "显示视频时长")
                    HyperChoiceRow("时间线间距", null, s.chatSpacing, listOf(1 to "紧凑 1 dp", 3 to "标准 3 dp", 6 to "宽松 6 dp", 12 to "很宽 12 dp")) { v ->
                        c.settings.update { copy(chatSpacing = v) }
                    }
                    HyperChoiceRow("时间线卡片宽度", null, s.bubbleWidth, listOf(60 to "60%", 72 to "72%（默认）", 85 to "85%", 100 to "撑满")) { v ->
                        c.settings.update { copy(bubbleWidth = v) }
                    }
                    HyperChoiceRow("时间线图片清晰度", null, s.chatImageWidth, listOf(480 to "标准", 720 to "高", 960 to "很高（默认）", 1280 to "最高")) { v ->
                        c.settings.update { copy(chatImageWidth = v) }
                    }
                }
            }
            item("preload") {
                HyperGroup(title = "预加载") {
                    HyperChoiceRow("预加载附近缩略图", null, s.preloadCount, listOf(0 to "关闭", 24 to "24 张", 48 to "48 张（默认）", 96 to "96 张", 192 to "192 张")) { v ->
                        c.settings.update { copy(preloadCount = v) }
                    }
                    HyperSwitchRow(s.pauseThumbsWhenFast, { v -> c.settings.update { copy(pauseThumbsWhenFast = v) } }, "快速滑动时暂停加载缩略图")
                }
            }
        }
    }
}

private val SLIDE_COLORS = listOf("#CCCCCC", "#FFFFFF", "#000000", "#4DA6FF", "#48C153", "#FF6B6B", "#FFB74D", "#B39DDB")

@Composable
fun ViewerSettingsPage(c: AppContainer, onBack: () -> Unit) {
    val s by c.settings.state.collectAsState()
    val scheme = MiuixTheme.colorScheme
    var hexText by remember(s.slideshowBarColor) { mutableStateOf(s.slideshowBarColor) }
    var thickness by remember(s.slideshowBarThickness) { mutableStateOf(s.slideshowBarThickness) }

    HyperPage(title = "图片查看器", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            item("viewer") {
                HyperGroup(title = "查看与翻页") {
                    HyperChoiceRow("预加载页数", null, s.viewerPreload, listOf(0 to "不预加载", 1 to "左右各 1 页（默认）", 2 to "左右各 2 页", 3 to "左右各 3 页")) { v ->
                        c.settings.update { copy(viewerPreload = v) }
                    }
                    HyperChoiceRow("全屏图片清晰度", null, s.viewerImageWidth, listOf(1440 to "1440 px", 2160 to "2160 px", 2880 to "2880 px（默认）", 4096 to "4096 px")) { v ->
                        c.settings.update { copy(viewerImageWidth = v) }
                    }
                    HyperSwitchRow(s.rightSwipePrev, { v -> c.settings.update { copy(rightSwipePrev = v) } }, "向右滑 = 上一个")
                    HyperChoiceRow("放大上限", null, s.maxZoom, listOf(2f to "2 倍（默认）", 3f to "3 倍", 4f to "4 倍", 6f to "6 倍", 8f to "8 倍")) { v ->
                        c.settings.update { copy(maxZoom = v) }
                    }
                }
            }
            item("slide") {
                HyperGroup(
                    title = "幻灯片全屏提示",
                    footer = "0.5–12 dp · 图片和视频幻灯片共用，保存后立即生效",
                ) {
                    HyperChoiceRow("图片全屏提示", null, s.slideshowPhotoIndicator, listOf("bar" to "进度条", "countdown" to "暂停按钮和倒计时", "none" to "不显示")) { v ->
                        c.settings.update { copy(slideshowPhotoIndicator = v) }
                    }
                    HyperChoiceRow("进度条位置", null, s.slideshowBarPosition, listOf("top" to "上", "bottom" to "下", "left" to "左", "right" to "右")) { v ->
                        c.settings.update { copy(slideshowBarPosition = v) }
                    }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val barColor = Color(slideBarArgb(s.slideshowBarColor))
                        Box(
                            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp))
                                .background(Brush.horizontalGradient(listOf(Color(0xFF262629), Color(0xFFD6D6DC)))),
                        ) {
                            val tDp = thickness.coerceIn(0.5f, 12f).dp
                            when (s.slideshowBarPosition) {
                                "bottom" -> Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(0.72f).height(tDp).background(barColor))
                                "left" -> Box(Modifier.align(Alignment.BottomStart).fillMaxHeight(0.72f).size(width = tDp, height = 40.dp).background(barColor))
                                "right" -> Box(Modifier.align(Alignment.BottomEnd).fillMaxHeight(0.72f).size(width = tDp, height = 40.dp).background(barColor))
                                else -> Box(Modifier.align(Alignment.TopStart).fillMaxWidth(0.72f).height(tDp).background(barColor))
                            }
                        }
                        HyperSliderRow(
                            value = thickness,
                            onValueChange = { thickness = it },
                            title = "进度条粗细",
                            valueText = "%.1f dp".format(thickness),
                            valueRange = 0.5f..12f,
                            steps = 22,
                            defaultValue = 4f,
                            onValueChangeFinished = { c.settings.update { copy(slideshowBarThickness = thickness) } },
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SLIDE_COLORS.forEach { hex ->
                                val parsed = Color(slideBarArgb(hex))
                                val on = s.slideshowBarColor.equals(hex, true)
                                Box(
                                    Modifier.size(28.dp).clip(CircleShape).background(parsed)
                                        .border(if (on) 2.5.dp else 1.dp, if (on) scheme.primary else scheme.outline, CircleShape)
                                        .clickable {
                                            hexText = hex
                                            c.settings.update { copy(slideshowBarColor = hex) }
                                        },
                                )
                            }
                        }
                        TextField(
                            value = hexText,
                            onValueChange = {
                                hexText = it
                                val clean = it.trim().removePrefix("#")
                                if (Regex("[0-9a-fA-F]{6}").matches(clean)) {
                                    c.settings.update { copy(slideshowBarColor = "#${clean.uppercase()}") }
                                }
                            },
                            label = "自定义进度条颜色 (#RRGGBB)",
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    HyperActionRow(
                        title = "恢复全屏提示默认设置",
                        summary = "顶部进度条 · 浅灰色 · 4 dp",
                        onAction = {
                            thickness = 4f
                            hexText = DEFAULT_SLIDE_BAR_COLOR
                            c.settings.update {
                                copy(
                                    slideshowBarThickness = 4f,
                                    slideshowBarColor = DEFAULT_SLIDE_BAR_COLOR,
                                    slideshowBarPosition = "top",
                                    slideshowPhotoIndicator = "bar",
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun ImageSettingsPage(c: AppContainer, onBack: () -> Unit) {
    val s by c.settings.state.collectAsState()
    HyperPage(title = "图片", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            item("compat") {
                HyperGroup(title = "格式与兼容") {
                    HyperChoiceRow(
                        "HEIC / HEIF / AVIF",
                        "服务端转换可避免部分机型方向和色彩异常",
                        s.heicMode,
                        listOf("server" to "服务端转换（推荐）", "native" to "手机直接解码"),
                    ) { v -> c.settings.update { copy(heicMode = v) } }
                }
            }
            item("display") {
                HyperGroup(title = "显示（重启生效）") {
                    HyperChoiceRow("内存缓存比例", "大相册快速回滚时越大越流畅", s.imageMemPercent, listOf(10 to "10%", 15 to "15%", 20 to "20%", 25 to "25%", 30 to "30%", 40 to "40%")) { v ->
                        c.settings.update { copy(imageMemPercent = v) }
                    }
                    HyperSwitchRow(s.hardwareBitmaps, { v -> c.settings.update { copy(hardwareBitmaps = v) } }, "硬件位图", "更省内存、绘制更快；个别机型花屏时关闭")
                    HyperSwitchRow(s.crossfade, { v -> c.settings.update { copy(crossfade = v) } }, "淡入动画", "图片加载完成时渐显")
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 视频 / 编解码器 / 画质增强

@Composable
fun VideoSettingsPage(c: AppContainer, onBack: () -> Unit) {
    val s by c.settings.state.collectAsState()
    HyperPage(title = "视频播放", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            item("play") {
                HyperGroup(title = "播放") {
                    HyperSwitchRow(s.rememberPlayback, { v -> c.settings.update { copy(rememberPlayback = v) } }, "记住播放设置", "记住播放器内选过的转码画质/编码并同步到服务器")
                    HyperSwitchRow(s.autoplay, { v -> c.settings.update { copy(autoplay = v) } }, "自动播放")
                    HyperSwitchRow(s.loop, { v -> c.settings.update { copy(loop = v) } }, "循环播放")
                    HyperSwitchRow(s.muted, { v -> c.settings.update { copy(muted = v) } }, "默认静音")
                    HyperChoiceRow("默认倍速", null, s.speed, listOf(0.5f to "0.5x", 0.75f to "0.75x", 1f to "1x", 1.25f to "1.25x", 1.5f to "1.5x", 2f to "2x")) { v ->
                        c.settings.update { copy(speed = v) }
                    }
                    HyperSwitchRow(s.resume, { v -> c.settings.update { copy(resume = v) } }, "记住播放进度")
                    HyperChoiceRow("续播时回退", null, s.resumeRewindSec, listOf(0 to "不回退", 3 to "3 秒", 5 to "5 秒", 10 to "10 秒")) { v ->
                        c.settings.update { copy(resumeRewindSec = v) }
                    }
                    HyperSwitchRow(s.autoLandscape, { v -> c.settings.update { copy(autoLandscape = v) } }, "横向视频自动横屏")
                }
            }
            item("gesture") {
                HyperGroup(title = "手势、预加载与小窗") {
                    HyperSwitchRow(s.gestures, { v -> c.settings.update { copy(gestures = v) } }, "手势控制", "双击快进/快退/暂停，长按倍速，上下滑亮度/音量")
                    HyperSwitchRow(s.swipeSeek, { v -> c.settings.update { copy(swipeSeek = v) } }, "水平滑动快进快退")
                    HyperChoiceRow("功能条滑动切换距离", null, s.barSwipeDp, listOf(15 to "15 dp", 25 to "25 dp", 40 to "40 dp（默认）", 60 to "60 dp", 80 to "80 dp")) { v ->
                        c.settings.update { copy(barSwipeDp = v) }
                    }
                    HyperChoiceRow("横扫快进范围", null, s.swipeSpanSec, listOf(30 to "30 秒", 60 to "60 秒", 90 to "90 秒（默认）", 180 to "3 分钟", 300 to "5 分钟")) { v ->
                        c.settings.update { copy(swipeSpanSec = v) }
                    }
                    HyperChoiceRow("进度条灵敏度", null, s.seekBarSensitivity, listOf(1 to "×1", 2 to "×2", 3 to "×3（默认）", 5 to "×5")) { v ->
                        c.settings.update { copy(seekBarSensitivity = v) }
                    }
                    HyperChoiceRow("短视频预加载", null, s.shortVideoPreload, listOf("always" to "总是（默认）", "wifi" to "仅 Wi-Fi", "off" to "关闭")) { v ->
                        c.settings.update { copy(shortVideoPreload = v) }
                    }
                    HyperChoiceRow("预加载视频时长", null, s.shortVideoSeconds, listOf(10 to "10 秒以内", 20 to "20 秒以内（默认）", 30 to "30 秒以内", 60 to "1 分钟以内", 120 to "2 分钟以内", 300 to "5 分钟以内")) { v ->
                        c.settings.update { copy(shortVideoSeconds = v) }
                    }
                    HyperChoiceRow("转码分辨率上限", null, s.transcodeMaxHeight, listOf(0 to "保持原分辨率（默认）", 1080 to "最高 1080p", 720 to "最高 720p", 480 to "最高 480p")) { v ->
                        c.settings.update { copy(transcodeMaxHeight = v) }
                    }
                    HyperChoiceRow("亮度 / 音量灵敏度", null, s.gestureSense, listOf(0.8f to "低", 1.3f to "标准（默认）", 2f to "高", 3f to "很高")) { v ->
                        c.settings.update { copy(gestureSense = v) }
                    }
                    HyperChoiceRow("长按倍速", null, s.longPressSpeed, listOf(1.5f to "1.5x", 2f to "2x", 3f to "3x", 4f to "4x")) { v ->
                        c.settings.update { copy(longPressSpeed = v) }
                    }
                    HyperSwitchRow(s.autoNext, { v -> c.settings.update { copy(autoNext = v) } }, "播放完自动下一个")
                    HyperSwitchRow(s.autoPip, { v -> c.settings.update { copy(autoPip = v) } }, "离开应用时自动小窗")
                }
            }
            item("screen_audio") {
                HyperGroup(title = "快进、画面与音频") {
                    HyperChoiceRow("快退", null, s.seekBackSec, listOf(5 to "5 秒", 10 to "10 秒", 15 to "15 秒", 30 to "30 秒")) { v ->
                        c.settings.update { copy(seekBackSec = v) }
                    }
                    HyperChoiceRow("快进", null, s.seekForwardSec, listOf(5 to "5 秒", 10 to "10 秒", 15 to "15 秒", 30 to "30 秒")) { v ->
                        c.settings.update { copy(seekForwardSec = v) }
                    }
                    HyperChoiceRow("画面缩放", null, s.resizeMode, listOf("fit" to "适应屏幕（留黑边）", "zoom" to "裁剪填满", "fill" to "拉伸填满")) { v ->
                        c.settings.update { copy(resizeMode = v) }
                    }
                    HyperChoiceRow("控制条自动隐藏", null, s.controllerTimeoutSec, listOf(2 to "2 秒", 3 to "3 秒", 4 to "4 秒", 5 to "5 秒", 8 to "8 秒", 10 to "10 秒")) { v ->
                        c.settings.update { copy(controllerTimeoutSec = v) }
                    }
                    HyperSwitchRow(s.keepScreenOn, { v -> c.settings.update { copy(keepScreenOn = v) } }, "播放时保持屏幕常亮")
                    HyperChoiceRow("音量增益", null, s.volumeBoostMb, listOf(0 to "关闭", 300 to "+3 dB", 600 to "+6 dB", 1000 to "+10 dB", 1500 to "+15 dB")) { v ->
                        c.settings.update { copy(volumeBoostMb = v) }
                    }
                    HyperSwitchRow(s.pauseOnUnplug, { v -> c.settings.update { copy(pauseOnUnplug = v) } }, "拔掉耳机时暂停")
                    HyperSwitchRow(s.volumeNormalize, { v -> c.settings.update { copy(volumeNormalize = v) } }, "自动音量均衡")
                }
            }
            item("sub_debug") {
                HyperGroup(title = "字幕样式与调试") {
                    HyperChoiceRow("字幕大小", null, s.subtitleScale, listOf(0.75f to "小", 1f to "标准（默认）", 1.25f to "大", 1.5f to "很大", 2f to "特大")) { v ->
                        c.settings.update { copy(subtitleScale = v) }
                    }
                    HyperChoiceRow("字幕样式", null, s.subtitleStyle, listOf("system" to "跟随系统", "outline" to "白字黑描边", "shadow" to "白字阴影", "box" to "白字黑底", "yellow" to "黄字黑描边")) { v ->
                        c.settings.update { copy(subtitleStyle = v) }
                    }
                    HyperChoiceRow("字幕位置", null, s.subtitleBottom, listOf(4 to "靠近底边", 8 to "默认", 14 to "稍高", 22 to "高")) { v ->
                        c.settings.update { copy(subtitleBottom = v) }
                    }
                    HyperSwitchRow(s.showStats, { v -> c.settings.update { copy(showStats = v) } }, "显示技术信息", "在画面角落显示解码器、码率、丢帧数")
                }
            }
        }
    }
}

@Composable
fun CodecSettingsPage(c: AppContainer, onBack: () -> Unit, onOpenCodecsInfo: () -> Unit) {
    val s by c.settings.state.collectAsState()
    HyperPage(title = "编解码器", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            item("probe") {
                HyperGroup {
                    HyperArrowRow("本机解码器列表", "查看这台手机支持的硬件和软件解码器", onClick = onOpenCodecsInfo)
                }
            }
            item("dec") {
                HyperGroup(title = "解码器选择") {
                    HyperChoiceRow("解码方式", null, s.decoderMode, listOf("auto" to "自动", "hw_first" to "硬件解码优先", "sw_first" to "软件解码优先", "hw_only" to "仅硬件解码", "sw_only" to "仅软件解码")) { v ->
                        c.settings.update { copy(decoderMode = v) }
                    }
                    HyperSwitchRow(s.autoSoftwareFallback, { v -> c.settings.update { copy(autoSoftwareFallback = v) } }, "解码失败自动改软解")
                    HyperSwitchRow(s.decoderFallback, { v -> c.settings.update { copy(decoderFallback = v) } }, "允许备用解码器")
                    HyperSwitchRow(s.useCompat, { v -> c.settings.update { copy(useCompat = v) } }, "兼容版本（只转音频）", "视频原样复制、仅音频转 AAC")
                    HyperSwitchRow(s.autoTranscode, { v -> c.settings.update { copy(autoTranscode = v) } }, "解不了时自动转码")
                    HyperChoiceRow("MediaCodec 异步队列", null, s.asyncQueueing, listOf("auto" to "自动", "on" to "强制开启", "off" to "强制关闭")) { v ->
                        c.settings.update { copy(asyncQueueing = v) }
                    }
                    HyperSwitchRow(s.tunneling, { v -> c.settings.update { copy(tunneling = v) } }, "隧道播放")
                }
            }
            item("transcode") {
                HyperGroup(title = "缓冲与服务端转码") {
                    HyperChoiceRow("缓冲大小", null, s.bufferMode, listOf("small" to "小（约 15 秒）", "standard" to "标准（约 50 秒）", "large" to "大（约 120 秒）")) { v ->
                        c.settings.update { copy(bufferMode = v) }
                    }
                    HyperChoiceRow("转码码率", null, s.maxBitrateMbps, listOf(0 to "自动", 6 to "6 Mbps", 5 to "5 Mbps", 4 to "4 Mbps", 3 to "3 Mbps", 2 to "2 Mbps", 1 to "1 Mbps")) { v ->
                        c.settings.update { copy(maxBitrateMbps = v) }
                    }
                    HyperSwitchRow(s.autoQuality, { v -> c.settings.update { copy(autoQuality = v) } }, "自动画质", "网速不足时自动降档转码")
                    HyperChoiceRow("转码编码", null, s.playerCodec, listOf("auto" to "自动（推荐）", "h264" to "H.264", "h265" to "H.265")) { v ->
                        c.settings.update { copy(playerCodec = v) }
                    }
                }
            }
            item("audio_sub") {
                HyperGroup(title = "音轨与字幕") {
                    HyperChoiceRow("首选音轨语言", null, s.audioLanguage, listOf("" to "跟随系统", "zh" to "中文", "en" to "English", "ja" to "日本語", "ko" to "한국어")) { v ->
                        c.settings.update { copy(audioLanguage = v) }
                    }
                    HyperSwitchRow(s.showSubtitles, { v -> c.settings.update { copy(showSubtitles = v) } }, "显示内嵌字幕")
                    HyperChoiceRow("首选字幕语言", null, s.subtitleLanguage, listOf("" to "跟随系统", "zh" to "中文", "en" to "English", "ja" to "日本語", "ko" to "한국어")) { v ->
                        c.settings.update { copy(subtitleLanguage = v) }
                    }
                }
            }
        }
    }
}

@Composable
fun CodecsInfoPage(onBack: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    var groups by remember { mutableStateOf<List<CodecGroup>?>(null) }
    LaunchedEffect(Unit) {
        groups = withContext(Dispatchers.Default) { probeDeviceCodecs() }
    }
    HyperPage(title = "本机解码器", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            item("note") { HyperNoteCard("没有解码器的格式手机无法直接播放（可由服务端转码）。") }
            val list = groups
            if (list == null) {
                item("load") {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        InfiniteProgressIndicator(Modifier.size(26.dp), color = scheme.primary)
                    }
                }
            } else {
                list.forEach { g ->
                    item("g:${g.mime}") {
                        HyperGroup(title = "${g.label} (${g.mime})") {
                            if (g.decoders.isEmpty()) {
                                HyperInfoRow("状态", "不支持")
                            } else {
                                g.decoders.forEach { d ->
                                    Column(Modifier.fillMaxWidth()) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Box(
                                                Modifier.clip(RoundedCornerShape(6.dp))
                                                    .background((if (d.hardware) Color(0xFF4CAF50) else scheme.onSurfaceVariantSummary).copy(alpha = 0.16f))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                            ) {
                                                Text(if (d.hardware) "硬件" else "软件", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = if (d.hardware) Color(0xFF4CAF50) else scheme.onSurfaceVariantSummary)
                                            }
                                            Column(Modifier.weight(1f)) {
                                                Text(d.name, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = scheme.onSurface)
                                                if (d.detail.isNotEmpty()) {
                                                    Text(d.detail, style = MiuixTheme.textStyles.footnote1, color = scheme.onSurfaceVariantSummary)
                                                }
                                            }
                                        }
                                        HyperDivider()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EnhanceSettingsPage(c: AppContainer, onBack: () -> Unit, onOpenSection: (String) -> Unit) {
    val s by c.settings.state.collectAsState()
    HyperPage(title = "画质增强（实验）", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            item("note") {
                HyperNoteCard("开启任意一项后，视频改由本应用 OpenGL 渲染器实时处理，耗电和发热会增加；处理跟不上时自动停用。")
            }
            item("tools") {
                HyperGroup {
                    HyperArrowRow("硬件支持检测", "检测补帧 / SDR 转 HDR 硬件条件并给出推荐设置", onClick = { onOpenSection("enhance-hw") })
                    HyperArrowRow("LSFG 帧生成", "Lossless Scaling 帧生成状态与着色器提取", onClick = { onOpenSection("lsfg") })
                }
            }
            item("frc") {
                HyperGroup(title = "补帧 (LSFG)") {
                    HyperChoiceRow(
                        "补帧方式", null, s.enhFrc,
                        listOf("off" to "关闭", "lsfg_low" to "LSFG 低功耗（目标 60 帧）", "lsfg" to "LSFG 标准（补到屏幕最高刷新率）"),
                    ) { v -> c.settings.update { copy(enhFrc = v) } }
                    HyperChoiceRow("补帧倍率（标准）", null, s.enhFrcMultiplier, listOf(0 to "自动", 2 to "2 倍", 3 to "3 倍", 4 to "4 倍", 5 to "5 倍", 6 to "6 倍", 8 to "8 倍")) { v ->
                        c.settings.update { copy(enhFrcMultiplier = v) }
                    }
                    HyperChoiceRow("光流精度（标准）", null, s.lsfgFlowScale, listOf(0.25f to "25%（最快）", 0.5f to "50%（默认）", 0.75f to "75%", 1f to "100%（最准）")) { v ->
                        c.settings.update { copy(lsfgFlowScale = v) }
                    }
                    HyperSwitchRow(s.lsfgPerf, { v -> c.settings.update { copy(lsfgPerf = v) } }, "LSFG 性能模式 (3.1P)")
                    HyperSwitchRow(s.lsfgFp32, { v -> c.settings.update { copy(lsfgFp32 = v) } }, "强制 FP32 着色器")
                    HyperSwitchRow(s.frcTrace, { v -> c.settings.update { copy(frcTrace = v) } }, "补帧详细日志")
                    HyperSwitchRow(s.enhFrcAdaptive, { v -> c.settings.update { copy(enhFrcAdaptive = v) } }, "跟不上时自动降级")
                    HyperSwitchRow(s.enhFpsOverlay, { v -> c.settings.update { copy(enhFpsOverlay = v) } }, "右上角显示帧率")
                }
            }
            item("hdr") {
                HyperGroup(title = "SDR 转 HDR") {
                    HyperChoiceRow("SDR → HDR", null, s.enhHdr, listOf("off" to "关闭", "auto" to "自动（屏幕支持时）", "on" to "总是开启")) { v ->
                        c.settings.update { copy(enhHdr = v) }
                    }
                    HyperChoiceRow("HDR 峰值亮度", null, s.enhPeak, listOf(400 to "400 nit", 600 to "600 nit", 800 to "800 nit", 1000 to "1000 nit")) { v ->
                        c.settings.update { copy(enhPeak = v) }
                    }
                }
            }
        }
    }
}

@Composable
fun HardwarePage(c: AppContainer, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by c.settings.state.collectAsState()
    val scheme = MiuixTheme.colorScheme
    var running by remember { mutableStateOf(false) }
    var step by remember { mutableStateOf("") }
    val report = remember(s.hwReport) {
        s.hwReport.takeIf { it.isNotEmpty() }?.let { runCatching { AppJson.decodeFromString<HwReport>(it) }.getOrNull() }
    }

    HyperPage(title = "硬件支持检测", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            item("note") { HyperNoteCard("检查 OpenGL ES / Vulkan 能力、显示器刷新率和 HDR、LSFG 补帧前提条件。") }
            item("btn") {
                HyperButton(
                    text = if (running) step.ifEmpty { "检测中…" } else if (report != null) "重新检测" else "开始检测（约 1 秒）",
                    busy = running,
                    onClick = {
                        running = true; step = ""
                        scope.launch {
                            val r = withContext(Dispatchers.Default) {
                                HardwareProbe.run(ctx.applicationContext) { p -> step = p }
                            }
                            c.settings.update { copy(hwReport = AppJson.encodeToString(HwReport.serializer(), r)) }
                            running = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (report != null) {
                item("res") {
                    HyperGroup(title = "检测结果") {
                        report.lines.forEach { line ->
                            val badge = when (line.level) {
                                2 -> "良好" to Color(0xFF4CAF50)
                                1 -> "勉强" to Color(0xFFFFA726)
                                0 -> "不支持" to Color(0xFFE53935)
                                else -> "信息" to scheme.onSurfaceVariantSummary
                            }
                            Column(Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(line.title, style = MiuixTheme.textStyles.headline1, color = scheme.onSurface)
                                        Box(Modifier.clip(RoundedCornerShape(6.dp)).background(badge.second.copy(alpha = 0.14f)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                            Text(badge.first, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = badge.second)
                                        }
                                    }
                                    Text(line.text, style = MiuixTheme.textStyles.body2, color = scheme.onSurfaceVariantSummary)
                                }
                                HyperDivider()
                            }
                        }
                    }
                }
                item("rec") {
                    HyperGroup(title = "推荐") {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Text(report.note, style = MiuixTheme.textStyles.body2, color = scheme.onSurface)
                        }
                        HyperDivider()
                        val label = when (report.recFrc) {
                            "lsfg" -> "LSFG 标准"
                            "lsfg_low" -> "LSFG 低功耗"
                            else -> "关闭"
                        }
                        HyperActionRow("应用推荐设置", "补帧设为「$label」") {
                            c.settings.update { copy(enhFrc = report.recFrc) }
                            Toast.makeText(ctx, "已应用推荐设置", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LsfgPage(c: AppContainer, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val s by c.settings.state.collectAsState()
    var st by remember { mutableStateOf(Lsfg.state) }
    var err by remember { mutableStateOf(Lsfg.error) }
    var lib by remember { mutableStateOf(false) }
    var inAssets by remember { mutableStateOf(false) }
    var bundled by remember { mutableStateOf(false) }
    var cacheReady by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (isActive) {
            lib = LsfgNative.load()
            inAssets = Lsfg.dllInAssets(ctx)
            bundled = Lsfg.dllBundled(ctx)
            cacheReady = Lsfg.cacheReady(ctx)
            st = Lsfg.state
            err = Lsfg.error
            delay(1000)
        }
    }

    val cacheText = when (st) {
        2 -> "已提取，可以使用"
        1 -> "正在提取（约几秒到几十秒）…"
        3 -> "不可用：$err"
        else -> "还没提取"
    }

    HyperPage(title = "LSFG 帧生成", compactTopBar = true, onBack = onBack) { padding, scroll ->
        HyperList(padding, scroll) {
            item("note") { HyperNoteCard("LSFG 基于 lsfg-vk Vulkan 计算着色器实现。提取的着色器缓存在应用私有目录。") }
            item("status") {
                HyperGroup(title = "状态") {
                    HyperInfoRow("原生库", if (lib) "已加载" else "未加载")
                    HyperInfoRow("Lossless.dll", when { inAssets -> "内置在安装包中"; bundled -> "私有目录已保留副本"; cacheReady -> "着色器已提取过"; else -> "未内置" })
                    HyperInfoRow("着色器缓存", cacheText)
                }
            }
            item("actions") {
                HyperGroup(title = "操作") {
                    HyperActionRow("现在提取着色器", "用于提取失败后重试") { Lsfg.prepareAsync(ctx) }
                    HyperActionRow("重新提取着色器", "清掉缓存后重新提取", confirmText = "清掉着色器缓存并重新提取？") {
                        Lsfg.reset(ctx)
                        Lsfg.prepareAsync(ctx)
                    }
                }
            }
        }
    }
}
