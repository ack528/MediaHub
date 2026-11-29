// 界面风格 + 主题配色(6.0.0,设计见 docs/28-界面风格与主题设计.md)。
//
// 两条互相独立的轴:
//  - 界面风格(uiStyle):结构 —— 底部导航、顶栏、列表 / 分组、首页文件夹的排布、圆角。由 index.css 里 html[data-ui] 的规则
//    和少数组件(底部导航、顶栏、首页)读 useUi() 实现;
//  - 主题配色(palette + darkTone):颜色 —— 强调色和中性色(页面底、卡片、浮层、文字、分隔线)。这里按 OKLCH 算出全部
//    颜色变量,直接写到 <html> 的内联样式上(覆盖 index.css 里的默认值和 HeroUI 的默认值);HeroUI 派生出来的颜色
//    (accent-soft、hover……)都是 color-mix(var(--accent)),跟着变。
// 默认组合(简洁 + 经典蓝 + 深色跟随风格)算出来的颜色和 6.0.0 第一版配色完全一样。

import type { Settings } from "./types";

export type UiStyleId = "clean" | "glass" | "material" | "classic" | "gallery";
export type PaletteId = "blue" | "green" | "sky" | "pink" | "red" | "orange" | "purple" | "mono" | "dynamic" | "custom";
export type DarkTone = "auto" | "black" | "tinted";
export type HomeLayout = "auto" | "list" | "grid";

export interface UiStyle {
  id: UiStyleId;
  name: string;
  desc: string;
  /** 参考的 App(写进设计文档,也显示在设置里) */
  ref: string;
  /** 底部导航:glass = 液态玻璃胶囊;docked = 贴底整条(微信);m3 = Material 导航栏(胶囊指示器);pill = 悬浮胶囊(Google 相册 2026) */
  tabBar: "glass" | "docked" | "m3" | "pill";
  /** 首页顶栏:large = 大标题跟着滚走;search = 顶部搜索条(Google 系);center = 居中小标题 + 搜索框(微信) */
  homeHeader: "large" | "search" | "center";
  /** 二级页面顶栏的标题:left = 左对齐;center = 居中(iOS / 微信) */
  pageTitle: "left" | "center";
  /** 分组列表:card = 大圆角卡片(组标题在卡片里);inset = iOS 插入式分组;segmented = Android 16 分段;plain = 通栏(微信) */
  list: "card" | "inset" | "segmented" | "plain";
  /** 首页文件夹默认的排布 */
  home: "list" | "grid";
  /** 浅色 / 深色的中性色要不要带一点强调色的色相(Material 的 tonal surface) */
  tint: boolean;
}

export const UI_STYLES: UiStyle[] = [
  { id: "clean", name: "简洁", desc: "白底列表、大标题、液态玻璃导航", ref: "6.0.0 默认 · Telegram / Google 相册", tabBar: "glass", homeHeader: "large", pageTitle: "left", list: "card", home: "list", tint: false },
  { id: "glass", name: "玻璃", desc: "iOS 26/27 液态玻璃:插入式分组、居中标题、玻璃按钮", ref: "Apple 音乐 · Telegram 13 · Netflix", tabBar: "glass", homeHeader: "large", pageTitle: "center", list: "inset", home: "list", tint: false },
  { id: "material", name: "Material", desc: "Android 16 Expressive:顶部搜索条、分段列表、带色调的表面", ref: "Google 相册 · Gmail · Google Drive", tabBar: "m3", homeHeader: "search", pageTitle: "left", list: "segmented", home: "list", tint: true },
  { id: "classic", name: "经典", desc: "国民 App 的样子:居中标题、灰底通栏列表、贴底导航", ref: "微信 · QQ · 钉钉 · 飞书", tabBar: "docked", homeHeader: "center", pageTitle: "center", list: "plain", home: "list", tint: false },
  { id: "gallery", name: "相册", desc: "封面墙:文件夹是大封面卡片,悬浮胶囊导航", ref: "一刻相册 · Google 相册 · Infuse", tabBar: "pill", homeHeader: "large", pageTitle: "left", list: "card", home: "grid", tint: false },
];

export interface Palette { id: PaletteId; name: string; ref: string; light: string; dark: string }

/**
 * 预设配色:浅色下的强调色都调到和白色的对比度 ≥ 3:1(WCAG 1.4.11 图形 / 组件),深色下提亮到和近黑底 ≥ 4.5:1。
 * 品牌色本身对比度不够的(微信绿 2.6、B 站粉 2.6)浅色下压暗一档,深色下直接用品牌色。
 */
export const PALETTES: Palette[] = [
  { id: "blue", name: "经典蓝", ref: "iOS 系统蓝 / TDesign", light: "#0a6fe8", dark: "#429afe" },
  { id: "green", name: "翡翠绿", ref: "微信 #07C160", light: "#05a457", dark: "#07c160" },
  { id: "sky", name: "晴空蓝", ref: "QQ #0099FF / 飞书", light: "#0089ea", dark: "#3aabff" },
  { id: "pink", name: "樱花粉", ref: "哔哩哔哩 #FF6699", light: "#e8457a", dark: "#ff6f9f" },
  { id: "red", name: "朱砂红", ref: "小红书 #FF2442 / 网易云", light: "#f0243f", dark: "#ff4d63" },
  { id: "orange", name: "活力橙", ref: "淘宝 #FF5000 / 闲鱼", light: "#eb5a00", dark: "#ff7a2e" },
  { id: "purple", name: "星紫", ref: "Discord / 钉钉 AI", light: "#6a55e8", dark: "#9d8bff" },
  { id: "mono", name: "黑白", ref: "Threads / X / QQ 简洁模式", light: "#1a1a1d", dark: "#ececef" },
];

export interface DynamicColors { light: string; dark: string; seed: string }

// ---------------------------------------------------------------- 颜色换算(sRGB ↔ OKLab / OKLCH,Björn Ottosson)

type Rgb = [number, number, number];
const toLin = (c: number) => (c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4);
const fromLin = (c: number) => (c <= 0.0031308 ? 12.92 * c : 1.055 * c ** (1 / 2.4) - 0.055);

export function hexToRgb(hex: string): Rgb {
  let h = hex.replace("#", "");
  if (h.length === 3) h = h.split("").map((x) => x + x).join("");
  const n = parseInt(h.slice(0, 6), 16);
  return [((n >> 16) & 255) / 255, ((n >> 8) & 255) / 255, (n & 255) / 255];
}

function rgbToHex([r, g, b]: Rgb): string {
  const x = (v: number) => Math.round(Math.min(1, Math.max(0, v)) * 255).toString(16).padStart(2, "0");
  return `#${x(r)}${x(g)}${x(b)}`;
}

export function hexToOklch(hex: string): [number, number, number] {
  const [r, g, b] = hexToRgb(hex).map(toLin);
  const l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
  const m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
  const s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
  const L = 0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s;
  const A = 1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s;
  const B = 0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s;
  const C = Math.hypot(A, B);
  return [L, C, ((Math.atan2(B, A) * 180) / Math.PI + 360) % 360];
}

function oklchToLinear(L: number, C: number, h: number): Rgb {
  const a = C * Math.cos((h * Math.PI) / 180), b = C * Math.sin((h * Math.PI) / 180);
  const l = (L + 0.3963377774 * a + 0.2158037573 * b) ** 3;
  const m = (L - 0.1055613458 * a - 0.0638541728 * b) ** 3;
  const s = (L - 0.0894841775 * a - 1.291485548 * b) ** 3;
  return [
    4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
    -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
    -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s,
  ];
}

/** OKLCH → #rrggbb;超出 sRGB 色域时保持明度和色相、降低彩度(二分)。 */
export function oklch(L: number, C: number, h: number): string {
  const inGamut = (c: number) => oklchToLinear(L, c, h).every((v) => v >= -1e-4 && v <= 1 + 1e-4);
  let c = C;
  if (!inGamut(c)) {
    let lo = 0, hi = C;
    for (let i = 0; i < 20; i++) { const mid = (lo + hi) / 2; if (inGamut(mid)) lo = mid; else hi = mid; }
    c = lo;
  }
  return rgbToHex(oklchToLinear(L, c, h).map(fromLin) as Rgb);
}

/** WCAG 2 对比度。 */
export function contrast(a: string, b: string): number {
  const lum = (hex: string) => { const [r, g, bl] = hexToRgb(hex).map(toLin); return 0.2126 * r + 0.7152 * g + 0.0722 * bl; };
  const x = lum(a), y = lum(b);
  return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
}

// ---------------------------------------------------------------- 中性色

/** 一套中性色(都是 #rrggbb,方便原生也能用)。 */
interface Neutrals {
  background: string; listBg: string; surface: string; surface2: string; surface3: string; overlay: string;
  def: string; field: string; segment: string; foreground: string; muted: string; border: string; separator: string;
}

// 6.0.0 定下来的两套(index.css 里的默认值):浅色灰底白卡片、深色近黑底层级越高越亮
const LIGHT: Neutrals = {
  background: "#f2f2f5", listBg: "#ffffff", surface: "#ffffff", surface2: "#f5f5f7", surface3: "#e9e9ed", overlay: "#ffffff",
  def: "#ebebef", field: "#f2f2f5", segment: "#ffffff", foreground: "#1a1a1d", muted: "#6c6c72", border: "#d9d9de", separator: "#dcdce1",
};
const DARK: Neutrals = {
  background: "#0f0f11", listBg: "#0f0f11", surface: "#1c1c1f", surface2: "#252529", surface3: "#2a2a2e", overlay: "#2a2a2e",
  def: "#2e2e33", field: "#2e2e33", segment: "#48484e", foreground: "#e8e8eb", muted: "#96969c", border: "#3a3a3f", separator: "#333337",
};
// 微信(WeUI 的 BG-0 #EDEDED / BG-2 #FFFFFF,深色 #111111 / #191919,文字 0.9 / 0.5 不透明度);完全不带色相
const CLASSIC_LIGHT: Neutrals = {
  background: "#ededed", listBg: "#ffffff", surface: "#ffffff", surface2: "#f7f7f7", surface3: "#e6e6e6", overlay: "#ffffff",
  def: "#e7e7e7", field: "#f5f5f5", segment: "#ffffff", foreground: "#191919", muted: "#6e6e6e", border: "#d5d5d5", separator: "#e2e2e2",
};
const CLASSIC_DARK: Neutrals = {
  background: "#111111", listBg: "#191919", surface: "#191919", surface2: "#202020", surface3: "#262626", overlay: "#2c2c2c",
  def: "#2c2c2c", field: "#262626", segment: "#474747", foreground: "#dadada", muted: "#8f8f8f", border: "#353535", separator: "#2a2a2a",
};
// 纯黑(OLED):X 的 Lights out / Spotify / Netflix;卡片和浮层仍然一层比一层亮,不然菜单和内容分不开
const BLACK: Neutrals = {
  background: "#000000", listBg: "#000000", surface: "#131315", surface2: "#1b1b1e", surface3: "#202023", overlay: "#202024",
  def: "#232327", field: "#1d1d20", segment: "#3a3a40", foreground: "#e8e8eb", muted: "#8f8f95", border: "#2d2d31", separator: "#242427",
};

/** 带色调的中性色(Material 3 的 tonal surface;深色就是 Telegram「夜间蓝」那一类):明度固定,色相跟强调色,彩度很低。 */
function tinted(h: number, dark: boolean, k = 1): Neutrals {
  const n = (L: number, C: number) => oklch(L, C * k, h);
  return dark ? {
    background: n(0.205, 0.02), listBg: n(0.205, 0.02), surface: n(0.25, 0.024), surface2: n(0.275, 0.024), surface3: n(0.295, 0.024), overlay: n(0.305, 0.026),
    def: n(0.315, 0.024), field: n(0.295, 0.022), segment: n(0.43, 0.026), foreground: n(0.94, 0.008), muted: n(0.74, 0.02), border: n(0.37, 0.022), separator: n(0.33, 0.02),
  } : {
    background: n(0.958, 0.011), listBg: n(0.985, 0.005), surface: n(0.993, 0.004), surface2: n(0.965, 0.009), surface3: n(0.925, 0.013), overlay: n(0.99, 0.005),
    def: n(0.93, 0.016), field: n(0.95, 0.011), segment: "#ffffff", foreground: n(0.22, 0.012), muted: n(0.49, 0.02), border: n(0.87, 0.014), separator: n(0.895, 0.012),
  };
}

// ---------------------------------------------------------------- 组合

export interface ThemeInput {
  style: UiStyleId; palette: PaletteId; customHue: number; darkTone: DarkTone; dark: boolean; dynamic?: DynamicColors | null;
}

export interface Theme {
  vars: Record<string, string>;
  background: string; listBg: string; accent: string;
}

export function styleOf(id: unknown): UiStyle {
  return UI_STYLES.find((s) => s.id === id) ?? UI_STYLES[0];
}

/** 当前配色的强调色(浅色 / 深色)和用来给中性色上色的色相。 */
export function accentOf(palette: PaletteId, customHue: number, dynamic?: DynamicColors | null): { light: string; dark: string; hue: number; mono: boolean } {
  if (palette === "dynamic" && dynamic) return { light: dynamic.light, dark: dynamic.dark, hue: hexToOklch(dynamic.seed)[2], mono: false };
  if (palette === "custom") {
    const h = ((customHue % 360) + 360) % 360;
    // 浅色:明度 0.56 左右,黄绿色相天生很亮,压到 0.5 才够和白底拉开对比
    const yellowish = h > 70 && h < 150;
    return { light: oklch(yellowish ? 0.5 : 0.56, 0.2, h), dark: oklch(0.76, 0.15, h), hue: h, mono: false };
  }
  const p = PALETTES.find((x) => x.id === palette) ?? PALETTES[0];
  return { light: p.light, dark: p.dark, hue: hexToOklch(p.light)[2], mono: p.id === "mono" };
}

export function buildTheme(t: ThemeInput): Theme {
  const style = styleOf(t.style);
  const a = accentOf(t.palette, t.customHue, t.dynamic);
  // 黑白配色没有色相:带色调的中性色退回普通灰
  const hue = a.mono ? 270 : a.hue;
  const k = a.mono ? 0.25 : 1;
  let n: Neutrals;
  if (t.dark) {
    n = t.darkTone === "black" ? BLACK
      : t.darkTone === "tinted" || style.tint ? tinted(hue, true, k)
      : style.id === "classic" ? CLASSIC_DARK : DARK;
  } else {
    n = style.tint ? tinted(hue, false, k) : style.id === "classic" ? CLASSIC_LIGHT : LIGHT;
  }
  const accent = t.dark ? a.dark : a.light;
  // 强调色上的文字:亮的强调色(黑白配色的深色、自定义的黄色……)配深色字
  const onAccent = contrast(accent, "#ffffff") >= 2.4 ? "#ffffff" : "#111113";
  const vars: Record<string, string> = {
    "--background": n.background, "--list-bg": n.listBg,
    "--surface": n.surface, "--surface-secondary": n.surface2, "--surface-tertiary": n.surface3,
    "--overlay": n.overlay, "--default": n.def, "--field-background": n.field, "--segment": n.segment,
    "--foreground": n.foreground, "--muted": n.muted, "--border": n.border, "--separator": n.separator,
    "--accent": accent, "--accent-foreground": onAccent,
    // 底部导航实心图标里挖出来的细节色 = 导航自己的底色
    "--tabbar-cut": t.dark ? n.overlay : "#ffffff",
  };
  return { vars, background: n.background, listBg: n.listBg, accent };
}

/**
 * 查看器(原生,总是深色)用的强调色:它上面的字和滑块圆点是白的。黑白配色的深色强调色是近白色、自定义的黄色也很亮,
 * 白字看不清 —— 这种时候压暗到 L 0.62(黑白配色就成了中灰,和白字 3.3:1)。
 */
export function viewerAccent(hex: string): string {
  if (contrast(hex, "#ffffff") >= 2.4) return hex;
  const [L, C, h] = hexToOklch(hex);
  return oklch(Math.min(L, 0.62), C, h);
}

/** 设置里的组合(读 Settings,缺字段时用默认值)。 */
export function themeInput(s: Settings, dark: boolean, dynamic?: DynamicColors | null): ThemeInput {
  return {
    style: styleOf(s.uiStyle).id,
    palette: (s.palette as PaletteId) || "blue",
    customHue: typeof s.customHue === "number" ? s.customHue : 250,
    darkTone: (s.darkTone as DarkTone) || "auto",
    dark,
    dynamic,
  };
}

let applied = "";
/** 把配色写到 <html> 上(只在变化时写,避免整页重算样式)。返回本次的结果。 */
export function applyTheme(t: ThemeInput): Theme {
  const theme = buildTheme(t);
  const key = JSON.stringify(theme.vars) + t.style;
  if (key !== applied) {
    applied = key;
    const el = document.documentElement;
    for (const [k, v] of Object.entries(theme.vars)) el.style.setProperty(k, v);
    el.dataset.ui = t.style;
    el.dataset.palette = t.palette;
    el.dataset.tone = t.darkTone;
  }
  return theme;
}
