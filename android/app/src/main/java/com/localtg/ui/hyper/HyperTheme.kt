package com.localtg.ui.hyper

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.localtg.data.AppSettings
import com.localtg.ui.ThemeColors
import com.localtg.ui.tg.LocalSettings
import com.localtg.ui.tg.LocalTg
import com.localtg.ui.tg.TgDark
import com.localtg.ui.tg.TgLight
import top.yukonga.miuix.kmp.blur.Backdrop as MiuixBackdrop
import top.yukonga.miuix.kmp.material.GlassMaterial
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

enum class HyperInterfaceStyle(val id: String, val label: String) {
    HYPER("hyper", "HyperOS 4"),
    COLOR("color", "ColorOS 连续曲率");

    companion object {
        fun from(value: String?) = entries.firstOrNull { it.id == value } ?: HYPER
    }
}

enum class HyperGlassMaterial(val id: String, val label: String) {
    GLASS("glass", "液态折射玻璃 (Glass)"),
    HYPER_OS_GLASS("hyper_os_glass", "原生柔光玻璃 (HyperOS Glass)");

    companion object {
        fun from(value: String?) = entries.firstOrNull { it.id == value } ?: GLASS
    }
}

data class HyperColorPreset(val id: String, val name: String, val seed: Int)

/** 对齐 HyperChanger 的 10 套莫兰迪预设种子色。 */
val HYPER_COLOR_PRESETS = listOf(
    HyperColorPreset("mist_blue", "雾岚蓝", 0xFF557FA8.toInt()),
    HyperColorPreset("jade", "青玉", 0xFF448575.toInt()),
    HyperColorPreset("moss", "苔庭绿", 0xFF71854C.toInt()),
    HyperColorPreset("amber", "暖琥珀", 0xFFB0833D.toInt()),
    HyperColorPreset("apricot", "杏霞", 0xFFC17C5B.toInt()),
    HyperColorPreset("rose", "玫瑰砂", 0xFFAD6E85.toInt()),
    HyperColorPreset("wisteria", "藤烟紫", 0xFF8973B0.toInt()),
    HyperColorPreset("indigo", "暮靛", 0xFF6376B5.toInt()),
    HyperColorPreset("slate", "岩雾", 0xFF73858A.toInt()),
    HyperColorPreset("mono", "黑白极简", 0xFF777777.toInt()),
)

enum class HyperMonetPalette(val id: String, val label: String, val style: ThemePaletteStyle) {
    TONAL_SPOT("tonal_spot", "柔和彩调", ThemePaletteStyle.TonalSpot),
    NEUTRAL("neutral", "中性", ThemePaletteStyle.Neutral),
    VIBRANT("vibrant", "鲜艳", ThemePaletteStyle.Vibrant),
    EXPRESSIVE("expressive", "丰富表现", ThemePaletteStyle.Expressive),
    RAINBOW("rainbow", "彩虹", ThemePaletteStyle.Rainbow),
    FRUIT_SALAD("fruit_salad", "水果沙拉", ThemePaletteStyle.FruitSalad),
    MONOCHROME("monochrome", "单色", ThemePaletteStyle.Monochrome),
    FIDELITY("fidelity", "保真", ThemePaletteStyle.Fidelity),
    CONTENT("content", "内容", ThemePaletteStyle.Content);

    companion object {
        fun from(value: String?, colorTheme: String): HyperMonetPalette =
            entries.firstOrNull { it.id == value }
                ?: if (colorTheme == "mono") MONOCHROME else TONAL_SPOT
    }
}

enum class HyperMonetSpec(val id: String, val label: String, val spec: ThemeColorSpec) {
    MATERIAL_3("2021", "Material 3 (2021)", ThemeColorSpec.Spec2021),
    EXPRESSIVE("2025", "Expressive (2025)", ThemeColorSpec.Spec2025);

    companion object {
        fun from(value: String?) = entries.firstOrNull { it.id == value } ?: MATERIAL_3
    }
}

enum class HyperNavStyle(val id: String, val label: String) {
    HYPER_OS_FLOATING("hyper_os_floating", "HyperOS 悬浮导航栏"),
    HYPER_OS("hyper_os", "HyperOS 底部导航栏"),
    HARMONY_OS_FLOATING("harmony_os_floating", "Harmony 悬浮导航栏"),
    COLOR_OS("color_os", "ColorOS 底部导航栏"),
    LIQUID_GLASS("liquid_glass", "液态玻璃底部导航栏");

    companion object {
        fun from(value: String?) = entries.firstOrNull { it.id == value } ?: HYPER_OS_FLOATING
    }
}

enum class HyperNavLabelMode(val id: String, val label: String) {
    ICON_AND_TEXT("icon_and_text", "图标和文本"),
    ICON_ONLY("icon_only", "仅图标"),
    TEXT_ONLY("text_only", "仅文本");

    companion object {
        fun from(value: String?) = entries.firstOrNull { it.id == value } ?: ICON_AND_TEXT
    }
}

val LocalHyperStyle = staticCompositionLocalOf { HyperInterfaceStyle.HYPER }
val LocalHyperGlass = staticCompositionLocalOf { HyperGlassMaterial.GLASS }
val LocalHyperMiuixBackdrop = compositionLocalOf<MiuixBackdrop?> { null }

@Composable
@ReadOnlyComposable
fun isHyperOsGlassEnabled(): Boolean = LocalHyperGlass.current == HyperGlassMaterial.HYPER_OS_GLASS

@Composable
fun GlassMaterial.translucentHyperGlass(
    blurScale: Float = 0.5f,
    opacityScale: Float = 0.5f,
): GlassMaterial = remember(this, blurScale, opacityScale) {
    val alphaFactor = opacityScale.coerceIn(0f, 1f)
    copy(
        blurRadius = blurRadius * blurScale.coerceIn(0f, 1f),
        first = first.copy(color = first.color.copy(alpha = (first.color.alpha * alphaFactor).coerceIn(0f, 1f))),
        second = second?.let { it.copy(color = it.color.copy(alpha = (it.color.alpha * alphaFactor).coerceIn(0f, 1f))) },
        third = third?.let { it.copy(color = it.color.copy(alpha = (it.color.alpha * alphaFactor).coerceIn(0f, 1f))) },
    )
}

fun resolveSeedColor(settings: AppSettings, previewColor: Int? = null): Int? = when (settings.colorTheme) {
    "custom" -> (previewColor ?: settings.customColor) or 0xFF000000.toInt()
    "system" -> null
    else -> HYPER_COLOR_PRESETS.firstOrNull { it.id == settings.colorTheme }?.seed
}

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

private fun Int.toHex(): String = String.format("#%06X", this and 0xFFFFFF)

/**
 * 全应用根主题:严格使用 HyperChanger 的 ThemeController(标准浅/深/跟随系统 + Monet 9 调色盘 × 2021/2025 规范),
 * 并同步提供 [LocalHyperStyle]、[LocalHyperGlass] 以及查看器兼容的 [LocalTg] 与 [ThemeColors]。
 */
@Composable
fun HyperTheme(
    settings: AppSettings,
    previewColor: Int? = null,
    content: @Composable () -> Unit,
) {
    val ctx = LocalContext.current
    val style = HyperInterfaceStyle.from(settings.interfaceStyle)
    val glassMaterial = HyperGlassMaterial.from(settings.glassMaterial)
    val seed = resolveSeedColor(settings, previewColor)
    val monetPalette = HyperMonetPalette.from(settings.monetPalette, settings.colorTheme)
    val monetSpec = HyperMonetSpec.from(settings.monetColorSpec)
    val controller = remember(settings.theme, settings.monetEnabled, seed, monetPalette, monetSpec) {
        val standardMode = when (settings.theme) {
            "light" -> ColorSchemeMode.Light
            "dark" -> ColorSchemeMode.Dark
            else -> ColorSchemeMode.System
        }
        val monetMode = when (settings.theme) {
            "light" -> ColorSchemeMode.MonetLight
            "dark" -> ColorSchemeMode.MonetDark
            else -> ColorSchemeMode.MonetSystem
        }
        ThemeController(
            colorSchemeMode = if (settings.monetEnabled) monetMode else standardMode,
            keyColor = seed?.let { Color(it) },
            paletteStyle = monetPalette.style,
            colorSpec = monetSpec.spec,
        )
    }

    CompositionLocalProvider(
        LocalHyperStyle provides style,
        LocalHyperGlass provides glassMaterial,
    ) {
        MiuixTheme(controller = controller) {
            val scheme = MiuixTheme.colorScheme
            val isDark = scheme.surface.luminance() < 0.5f
            val view = LocalView.current
            val activity = remember(ctx) { ctx.findActivity() }
            SideEffect {
                @Suppress("DEPRECATION")
                activity?.window?.apply {
                    statusBarColor = AndroidColor.TRANSPARENT
                    navigationBarColor = AndroidColor.TRANSPARENT
                }
                if (activity != null && !view.isInEditMode) {
                    WindowCompat.getInsetsController(activity.window, view).apply {
                        isAppearanceLightStatusBars = !isDark
                        isAppearanceLightNavigationBars = !isDark
                    }
                }
                val surfaceHex = scheme.surface.toArgb().toHex()
                val accentHex = scheme.primary.toArgb().toHex()
                ThemeColors.update(
                    ctx,
                    if (isDark) null else surfaceHex,
                    if (isDark) surfaceHex else null,
                    accentHex,
                )
            }
            val bridgedTg = remember(scheme, isDark) {
                (if (isDark) TgDark else TgLight).copy(
                    dark = isDark,
                    bar = scheme.surface,
                    barText = scheme.onSurface,
                    barSub = scheme.onSurfaceVariantSummary,
                    bg = scheme.surface,
                    name = scheme.onSurface,
                    message = scheme.onSurfaceVariantSummary,
                    divider = scheme.dividerLine,
                    accent = scheme.primary,
                    gray = scheme.background,
                    sheet = scheme.surfaceContainer,
                    barIconsDark = !isDark,
                )
            }
            CompositionLocalProvider(LocalTg provides bridgedTg) {
                content()
            }
        }
    }
}
