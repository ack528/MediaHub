package com.localtg

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.localtg.render.HighRefresh
import com.localtg.ui.LocalHaptics
import com.localtg.ui.LocalSettings
import com.localtg.ui.ThemeColors
import com.localtg.ui.hyper.HyperRoot

/**
 * 唯一入口 Activity(严格对齐 ColdP/HyperChanger 单 Activity 架构):
 * 所有主标签、栈内一镜到底页面、查看器与弹窗均在同一 Compose 树内完成，彻底消除 WebView 与多 Activity 切换开销。
 */
class MainActivity : ComponentActivity() {
    private val container get() = (application as App).container
    private var displayListener: DisplayManager.DisplayListener? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        val c = container
        ThemeColors.load(this)
        applyWindowBackground(c.settings.value.theme)
        applySecure(c.settings.value.screenSecure)
        applyHighRefresh()
        displayListener = HighRefresh.register(this) { applyHighRefresh() }

        setContent {
            val st by c.settings.state.collectAsState()
            LaunchedEffect(st.theme, ThemeColors.light, ThemeColors.dark) { applyWindowBackground(st.theme) }
            LaunchedEffect(st.screenSecure) { applySecure(st.screenSecure) }
            LaunchedEffect(st.forceHighRefresh) { applyHighRefresh() }

            val base = LocalDensity.current
            val density = remember(base, st.fontScale) { Density(base.density, base.fontScale * st.fontScale) }
            CompositionLocalProvider(
                LocalSettings provides st,
                LocalHaptics provides c.haptics,
                LocalDensity provides density,
            ) {
                HyperRoot(c)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyHighRefresh()
    }

    override fun onDestroy() {
        displayListener?.let { HighRefresh.unregister(this, it) }
        super.onDestroy()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        container.inPip.value = isInPictureInPictureMode
        AppLog.i("pip", "小窗模式=$isInPictureInPictureMode")
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val c = container
        if (c.settings.value.autoPip && c.videoPlaying && c.videoAspect > 0f) {
            val r = c.videoAspect.coerceIn(0.5f, 2.3f)
            runCatching {
                enterPictureInPictureMode(
                    PictureInPictureParams.Builder().setAspectRatio(Rational((r * 1000).toInt(), 1000)).build(),
                )
            }
        }
    }

    private fun applyHighRefresh() = HighRefresh.apply(this, container.settings.value.forceHighRefresh)

    private fun applySecure(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    private fun applyWindowBackground(theme: String) {
        val night = when (theme) {
            "dark" -> true
            "light" -> false
            else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        window.setBackgroundDrawable(ColorDrawable(ThemeColors.background(night)))
    }
}
