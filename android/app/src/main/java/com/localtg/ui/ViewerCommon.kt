package com.localtg.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.localtg.AppContainer
import com.localtg.AppLog
import com.localtg.data.Item
import com.localtg.ui.hyper.HyperButton
import com.localtg.ui.hyper.HyperGlassDialog
import com.localtg.ui.hyper.HyperMediaEvents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.io.File

/*
 * 图片查看器和视频播放器共用的"文件操作"(菜单底部同一组、同一顺序)和"信息"开头的通用几行:
 * 以前图片菜单只有 保存 / 幻灯片 / 图片信息,视频把保存和信息藏在「更多」里,两边位置、名字都不一样。
 */

/** 菜单底部的通用操作:分享 / 保存到手机 / 在文件夹中定位 / 复制文件名 / 信息。 */
@Composable
internal fun CommonFileRows(c: AppContainer, item: Item, onClose: () -> Unit, onBack: () -> Unit, onInfo: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val remote = !c.isLocal && item.size > 0L && !item.flags.corrupt
    if (remote) {
        MenuRow("分享", arrow = false) { onClose(); scope.launch { shareItem(ctx, c, item) } }
        MenuRow("保存到手机", arrow = false) { onClose(); scope.launch { com.localtg.data.saveToPhoneWithToast(ctx, c.http, c.api, item) } }
    }
    MenuRow("在文件夹中定位", arrow = false) { onClose(); locateInFolder(ctx, c, item, onBack) }
    MenuRow("复制文件名", arrow = false) {
        onClose()
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.setPrimaryClip(ClipData.newPlainText("文件名", item.name))
        Toast.makeText(ctx, "已复制文件名", Toast.LENGTH_SHORT).show()
    }
    MenuRow("信息") { onInfo() }
    // 管理员账号:删除 = 服务端移进回收区(可在电脑上的管理程序里还原)
    var confirmDelete by remember { mutableStateOf(false) }
    if (!c.isLocal && c.api.caps.phoneDelete) MenuRow("删除", arrow = false) { confirmDelete = true }
    HyperGlassDialog(
        show = confirmDelete,
        title = "删除这个文件?",
        summary = "「${item.name}」会被移到服务器所在盘的回收区,之后可以在电脑上的管理程序里还原。",
        onDismissRequest = { confirmDelete = false },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HyperButton("取消", { confirmDelete = false }, primary = false, modifier = Modifier.weight(1f))
            HyperButton(
                "删除",
                {
                    confirmDelete = false; onClose()
                    scope.launch {
                        val ok = runCatching { c.api.deleteMedia(listOf(item.id)) }
                        ok.onSuccess { r ->
                            val ids = r["ids"]?.jsonArray?.map { it.jsonPrimitive.content } ?: listOf(item.id)
                            HyperMediaEvents.notify(ids)
                            Toast.makeText(ctx, "已移到回收区", Toast.LENGTH_SHORT).show(); onBack()
                        }.onFailure { Toast.makeText(ctx, "删除失败:" + com.localtg.data.friendlyError(it), Toast.LENGTH_LONG).show() }
                    }
                },
                danger = true,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 「信息」开头的通用几行:名称、所在文件夹、大小、时间。之后各自接图片 / 视频特有的内容。 */
@Composable
internal fun CommonInfoRows(c: AppContainer, item: Item, size: String = "${formatSize(item.size)}(${"%,d".format(item.size)} 字节)") {
    var folder by remember(item.dialogId) { mutableStateOf<String?>(null) }
    LaunchedEffect(item.dialogId) {
        if (item.dialogId.isNotEmpty()) folder = runCatching { c.api.dialog(item.dialogId).pathDisplay }.getOrNull()
    }
    MenuInfo("名称", item.name)
    MenuInfo("位置", folder ?: "…")
    MenuInfo("大小", size)
    formatDateTime(item.takenAt).takeIf { it.isNotEmpty() }?.let { MenuInfo("拍摄", it) }
    formatDateTime(item.modifiedAt).takeIf { it.isNotEmpty() && it != formatDateTime(item.takenAt) }?.let { MenuInfo("修改", it) }
    MenuInfo("格式", listOf(item.ext.uppercase(), item.mime).filter { it.isNotEmpty() }.joinToString(" · "))
}

/**
 * 在文件夹中定位:从这个文件夹打开的查看器直接关掉(列表已经跟着滚到了这一项,返回动画落在它上面);
 * 从随机浏览 / 搜索打开的,关掉查看器再打开它所在的文件夹,定位到这一项。
 */
private fun locateInFolder(ctx: Context, c: AppContainer, item: Item, onBack: () -> Unit) {
    if (c.viewerFeed.originDialogId == item.dialogId) { onBack(); return }
    onBack()
    c.viewerLocate.value = item.dialogId to item.id
}

/** 分享:先把原文件下载到缓存(cache/shared/media/,每次分享前清空),再交给系统分享面板。 */
private suspend fun shareItem(ctx: Context, c: AppContainer, item: Item) {
    Toast.makeText(ctx, if (item.size > 50L * 1024 * 1024) "正在准备分享(${formatSize(item.size)},请稍候)…" else "正在准备分享…", Toast.LENGTH_SHORT).show()
    val result = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(ctx.cacheDir, "shared/media")
            dir.deleteRecursively()
            dir.mkdirs()
            val name = item.name.substringAfterLast('/').substringAfterLast('\\').ifEmpty { "${item.id}.${item.ext}" }
            val out = File(dir, name)
            c.http.newCall(Request.Builder().url(c.api.fileUrl(item)).build()).execute().use { r ->
                if (!r.isSuccessful) error(if (r.code == 404) "文件已不存在" else "下载失败(${r.code})")
                out.outputStream().use { o -> r.body.byteStream().copyTo(o, 128 * 1024) }
            }
            out
        }
    }
    val file = result.getOrElse {
        AppLog.w("viewer", "分享失败 ${item.name}: ${it.message}")
        Toast.makeText(ctx, "分享失败:${it.message}", Toast.LENGTH_LONG).show()
        return
    }
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(item.ext.lowercase()) ?: if (item.isVideo) "video/*" else "image/*"
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".logs", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(send, "分享 ${item.name}").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}
