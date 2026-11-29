package com.localtg.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * 网页界面当前配色里原生也要用的几个颜色(界面风格 / 主题配色,docs/28 §9.2)。配色由网页(lib/theme.ts)算,
 * 每次变化通过 `app.theme` 发过来;这里存一份(SharedPreferences),下次冷启动第一帧之前就能用上:
 *  - 页面底色(浅色 / 深色各一个):MainActivity / WebPageActivity 的窗口底色(系统转场开头、WebView 第一帧之前看到的就是它),
 *    查看器关闭时四周露出来的底色;和网页的 --background 一样,不闪;
 *  - 查看器的强调色:查看器总是深色,用配色的深色强调色(进度条、开关、主按钮)。
 * 都是 Compose 状态:换配色后已经打开的界面跟着重组。
 */
object ThemeColors {
    private const val PREFS = "theme_colors"
    private const val DEFAULT_LIGHT = 0xFFF2F2F7.toInt()
    private const val DEFAULT_DARK = 0xFF0B0B0E.toInt()
    private const val DEFAULT_ACCENT = 0xFF429AFE.toInt()

    @Volatile private var loaded = false

    /** 浅色主题的页面底色(网页 --background) */
    var light by mutableIntStateOf(DEFAULT_LIGHT)
        private set
    /** 深色主题的页面底色 */
    var dark by mutableIntStateOf(DEFAULT_DARK)
        private set
    /** 查看器里的强调色 */
    var accent by mutableStateOf(Color(DEFAULT_ACCENT))
        private set

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        light = p.getInt("light", DEFAULT_LIGHT)
        dark = p.getInt("dark", DEFAULT_DARK)
        accent = Color(p.getInt("accent", DEFAULT_ACCENT))
    }

    fun background(night: Boolean): Int = if (night) dark else light

    /** 网页算好的颜色(#rrggbb);解析不了的忽略。返回是否有变化。 */
    fun update(ctx: Context, lightHex: String?, darkHex: String?, accentHex: String?): Boolean {
        load(ctx)
        val l = parse(lightHex) ?: light
        val d = parse(darkHex) ?: dark
        val a = parse(accentHex) ?: accent.toArgb()
        if (l == light && d == dark && a == accent.toArgb()) return false
        light = l; dark = d; accent = Color(a)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("light", l).putInt("dark", d).putInt("accent", a).apply()
        return true
    }

    private fun parse(hex: String?): Int? = hex?.let { runCatching { android.graphics.Color.parseColor(it) }.getOrNull() }
}
