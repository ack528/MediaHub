package com.localtg.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.localtg.data.AppSettings
import com.localtg.data.Item
import com.localtg.data.Last
import top.yukonga.miuix.kmp.theme.MiuixTheme

val LocalSettings = compositionLocalOf { AppSettings() }

fun Last.toItem(dialogId: String): Item = Item(
    id = id,
    dialogId = dialogId,
    name = name,
    ext = name.substringAfterLast('.', "").lowercase(),
    type = type,
    w = w,
    h = h,
)

fun View.hostWindow(): Window? {
    var c: Context? = context
    while (c is ContextWrapper) {
        if (c is Activity) return c.window
        c = c.baseContext
    }
    return null
}

private fun setBarIcons(view: View, dark: Boolean) {
    val w = view.hostWindow() ?: return
    val ctl = WindowCompat.getInsetsController(w, view)
    ctl.isAppearanceLightStatusBars = dark
    ctl.isAppearanceLightNavigationBars = dark
}

@Composable
fun BarIconsEffect(dark: Boolean) {
    val view = LocalView.current
    SideEffect { if (!view.isInEditMode) setBarIcons(view, dark) }
    val themeDark = MiuixTheme.colorScheme.surface.luminance() >= 0.5f
    DisposableEffect(themeDark) { onDispose { if (!view.isInEditMode) setBarIcons(view, themeDark) } }
}
