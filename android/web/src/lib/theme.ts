// 界面风格 + 主题配色(6.1.0,设计见 docs/29-UI重构与八大风格设计文档.md)。
//
// 两条互相独立的轴 + 精选预设:
//  - 界面风格(uiStyle, 8 套):决定表面材质、圆角/描边/阴影、字体气质、底部导航、首页顶栏、盘符切换、继续浏览、
//    文件夹排布、内页工具条、设置首页头部、列表画法、图标容器。
//  - 主题配色(palette + darkTone, 12 预设 + 壁纸取色 + 自定义 OKLCH 色相):决定强调色与深浅底色倾向。
// 所有中性色与强调色通过 OKLCH 与 WCAG 2.1 公式计算/校验,任意组合保持可读性与层次感。

import type { Settings } from "./types";

export type UiStyleId = "glass" | "material" | "classic" | "cinema" | "editorial" | "bento" | "monolith" | "gallery";
export type PaletteId = "blue" | "green" | "sky" | "pink" | "red" | "orange" | "amber" | "teal" | "indigo" | "purple" | "terracotta" | "mono" | "dynamic" | "custom";
export type DarkTone = "auto" | "black" | "tinted";
export type HomeLayout = "auto" | "list" | "grid";

export interface UiStyle {
  id: UiStyleId;
  name: string;
  tag: string;
  desc: string;
  ref: string;
  tabBar: "glass" | "m3" | "docked" | "cinema" | "editorial" | "bento" | "monolith" | "pill";
  homeHeader: "large" | "search" | "center" | "cinema" | "editorial" | "bento" | "monolith";
  pageTitle: "left" | "center";
  list: "card" | "inset" | "segmented" | "plain" | "editorial" | "bento" | "monolith";
  home: "list" | "grid" | "poster" | "bento" | "gallery";
  driveStyle: "pill" | "chip" | "underline" | "frame";
  continueStyle: "glass" | "tonal" | "compact" | "hero" | "editorial" | "bento" | "monolith" | "memories";
  iconStyle: "solid" | "tonal" | "wire" | "badge" | "editorial" | "frame";
  tint: boolean;
}

export const UI_STYLES: UiStyle[] = [
  {
    id: "glass", name: "液态玻璃", tag: "iOS 26/27",
    desc: "34px 粗体大标题、玻璃圆钮、26px 插入式卡片与液态折射底栏",
    ref: "iOS 26/27 · Apple Music · Podcasts · Telegram 13",
    tabBar: "glass", homeHeader: "large", pageTitle: "center", list: "inset", home: "list",
    driveStyle: "pill", continueStyle: "glass", iconStyle: "solid", tint: false,
  },
  {
    id: "material", name: "Material 3", tag: "Android 16",
    desc: "色调微染表面、顶部搜索药丸、分段圆角列表与弹簧胶囊底栏",
    ref: "Android 16 Expressive · Google 相册 · Gmail · Drive",
    tabBar: "m3", homeHeader: "search", pageTitle: "left", list: "segmented", home: "list",
    driveStyle: "chip", continueStyle: "tonal", iconStyle: "tonal", tint: true,
  },
  {
    id: "classic", name: "国民经典", tag: "微信 / QQ",
    desc: "零色相纯灰底、居中顶栏与搜索框、紧凑通栏列表与贴底实心导航",
    ref: "微信 8.0 · QQ 9.3 · 飞书 8.8 · 钉钉 9.0",
    tabBar: "docked", homeHeader: "center", pageTitle: "center", list: "plain", home: "list",
    driveStyle: "underline", continueStyle: "compact", iconStyle: "wire", tint: false,
  },
  {
    id: "cinema", name: "暗影影院", tag: "流媒体海报",
    desc: "环境光晕、16:9 焦点横幅、2 列竖版海报墙与暗色光晕悬浮底栏",
    ref: "Netflix 26 · Infuse 8.5 · Plex · Spotify 9.2 · 剪映 22",
    tabBar: "cinema", homeHeader: "cinema", pageTitle: "left", list: "card", home: "poster",
    driveStyle: "pill", continueStyle: "hero", iconStyle: "badge", tint: false,
  },
  {
    id: "editorial", name: "暖纸杂志", tag: "人文书房",
    desc: "暖燕麦纸质感、衬线展示大标题、1px 暖框画幅卡片与细墨线悬浮条",
    ref: "微信读书 10.3 · 豆瓣 7.138 · 少数派 · Bear · Craft",
    tabBar: "editorial", homeHeader: "editorial", pageTitle: "left", list: "editorial", home: "list",
    driveStyle: "underline", continueStyle: "editorial", iconStyle: "editorial", tint: false,
  },
  {
    id: "bento", name: "轻盈便当", tag: "Bento 瓷砖",
    desc: "云雾底抬升白卡、顶部媒体库三联统计瓷砖、双列便当卡与圆角浮条",
    ref: "阿里云盘 6.22 · 夸克 10.20 · 哔哩哔哩 · HarmonyOS 6",
    tabBar: "bento", homeHeader: "bento", pageTitle: "left", list: "bento", home: "bento",
    driveStyle: "pill", continueStyle: "bento", iconStyle: "badge", tint: false,
  },
  {
    id: "monolith", name: "工业极简", tag: "Nothing / Linear",
    desc: "极高对比度、纯 1px 刚性边框、锐利直角、等宽技术数据与顶条导航",
    ref: "Nothing OS 3/4 · Linear 1.11 · Threads · X · Obsidian",
    tabBar: "monolith", homeHeader: "monolith", pageTitle: "left", list: "monolith", home: "list",
    driveStyle: "frame", continueStyle: "monolith", iconStyle: "frame", tint: false,
  },
  {
    id: "gallery", name: "沉浸相册", tag: "全出血封面",
    desc: "3:4 竖版回忆卡片、1:1 全出血相册封面墙压字与 Google 相册悬浮胶囊",
    ref: "一刻相册 6.41 · Google 相册 · Immich 3.4 · 美图秀秀",
    tabBar: "pill", homeHeader: "large", pageTitle: "left", list: "card", home: "gallery",
    driveStyle: "pill", continueStyle: "memories", iconStyle: "badge", tint: false,
  },
];

export interface Palette { id: PaletteId; name: string; ref: string; light: string; dark: string }

export const PALETTES: Palette[] = [
  { id: "blue", name: "经典蓝", ref: "iOS 系统蓝 / TDesign", light: "#0a6fe8", dark: "#429afe" },
  { id: "green", name: "翡翠绿", ref: "微信 #07C160", light: "#05a457", dark: "#07c160" },
  { id: "sky", name: "晴空蓝", ref: "QQ #0099FF / 飞书", light: "#0089ea", dark: "#3aabff" },
  { id: "pink", name: "樱花粉", ref: "哔哩哔哩 #FF6699", light: "#e8457a", dark: "#ff6f9f" },
  { id: "red", name: "朱砂红", ref: "小红书 / Netflix / Nothing", light: "#e5223c", dark: "#ff4d63" },
  { id: "orange", name: "活力橙", ref: "淘宝 / Craft", light: "#e25600", dark: "#ff7a2e" },
  { id: "amber", name: "琥珀金", ref: "Plex / 高端音频", light: "#b36a00", dark: "#f5ae3d" },
  { id: "teal", name: "青瓷碧", ref: "剪映 / 豆瓣青", light: "#00857a", dark: "#2ad1c2" },
  { id: "indigo", name: "靛蓝夜", ref: "夸克 / Linear", light: "#434de8", dark: "#7e86ff" },
  { id: "purple", name: "星紫", ref: "Discord / 钉钉 AI", light: "#6a55e8", dark: "#9d8bff" },
  { id: "terracotta", name: "陶土棕", ref: "暖纸杂志 / Airbnb", light: "#9e4b2e", dark: "#e58e6d" },
  { id: "mono", name: "黑白", ref: "Threads / X / QQ 简洁", light: "#1a1a1d", dark: "#ececef" },
];

export interface StylePreset {
  id: string;
  name: string;
  desc: string;
  uiStyle: UiStyleId;
  palette: PaletteId;
  theme: "light" | "dark" | "system";
  darkTone: DarkTone;
}

export const STYLE_PRESETS: StylePreset[] = [
  { id: "ios-glass", name: "iOS 液态玻璃", desc: "通透玻璃与插入式卡片", uiStyle: "glass", palette: "blue", theme: "system", darkTone: "auto" },
  { id: "dark-cinema", name: "暗影影院", desc: "深邃海报墙与环境光", uiStyle: "cinema", palette: "red", theme: "dark", darkTone: "auto" },
  { id: "warm-study", name: "暖纸书房", desc: "燕麦纸底与衬线排版", uiStyle: "editorial", palette: "terracotta", theme: "light", darkTone: "auto" },
  { id: "airy-bento", name: "轻盈便当", desc: "模块化瓷砖与统计概览", uiStyle: "bento", palette: "sky", theme: "light", darkTone: "auto" },
  { id: "tech-monolith", name: "工业极简", desc: "纯黑线框与等宽数字", uiStyle: "monolith", palette: "red", theme: "dark", darkTone: "black" },
];

export interface DynamicColors { light: string; dark: string; seed: string }

// ---------------------------------------------------------------- 颜色换算(sRGB ↔ OKLab / OKLCH)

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

// ---------------------------------------------------------------- 中性色体系(8 套独立表面性格)

interface Neutrals {
  background: string; listBg: string; surface: string; surface2: string; surface3: string; overlay: string;
  def: string; field: string; segment: string; foreground: string; muted: string; border: string; separator: string;
}

const GLASS_LIGHT: Neutrals = {
  background: "#f2f2f7", listBg: "#f2f2f7", surface: "#ffffff", surface2: "#f5f5f9", surface3: "#e8e8ee", overlay: "#ffffff",
  def: "#e9e9ef", field: "#f2f2f7", segment: "#ffffff", foreground: "#1a1a1d", muted: "#686870", border: "#d6d6dc", separator: "#dcdce2",
};
const GLASS_DARK: Neutrals = {
  background: "#0b0b0e", listBg: "#0b0b0e", surface: "#18181c", surface2: "#222227", surface3: "#2a2a30", overlay: "#28282e",
  def: "#2c2c32", field: "#26262c", segment: "#46464e", foreground: "#ededf0", muted: "#9898a0", border: "#393940", separator: "#303036",
};

const CLASSIC_LIGHT: Neutrals = {
  background: "#ededed", listBg: "#ffffff", surface: "#ffffff", surface2: "#f7f7f7", surface3: "#e6e6e6", overlay: "#ffffff",
  def: "#e7e7e7", field: "#f5f5f5", segment: "#ffffff", foreground: "#191919", muted: "#6e6e6e", border: "#d5d5d5", separator: "#e2e2e2",
};
const CLASSIC_DARK: Neutrals = {
  background: "#111111", listBg: "#191919", surface: "#191919", surface2: "#202020", surface3: "#262626", overlay: "#2c2c2c",
  def: "#2c2c2c", field: "#262626", segment: "#474747", foreground: "#dadada", muted: "#8f8f8f", border: "#353535", separator: "#2a2a2a",
};

const CINEMA_LIGHT: Neutrals = {
  background: "#eaedf2", listBg: "#eaedf2", surface: "#f8f9fc", surface2: "#eef1f6", surface3: "#e0e4ec", overlay: "#ffffff",
  def: "#e2e6ee", field: "#eef1f6", segment: "#ffffff", foreground: "#141821", muted: "#5b6270", border: "#cfd5e0", separator: "#d8dde6",
};
const CINEMA_DARK: Neutrals = {
  background: "#08090c", listBg: "#08090c", surface: "#13161d", surface2: "#1b1f29", surface3: "#232834", overlay: "#222734",
  def: "#252a36", field: "#1d222c", segment: "#3b4254", foreground: "#f0f2f7", muted: "#939aad", border: "#2f3545", separator: "#242936",
};

const EDITORIAL_LIGHT: Neutrals = {
  background: "#f7f3eb", listBg: "#f7f3eb", surface: "#fdfbf6", surface2: "#f0eadf", surface3: "#e6ded0", overlay: "#fffdf9",
  def: "#ebe4d6", field: "#f2ece1", segment: "#fffdf9", foreground: "#231e18", muted: "#6a6054", border: "#dcd2c2", separator: "#e3dacb",
};
const EDITORIAL_DARK: Neutrals = {
  background: "#171411", listBg: "#171411", surface: "#211d19", surface2: "#29241f", surface3: "#322b25", overlay: "#332d27",
  def: "#332c25", field: "#29231d", segment: "#4c433a", foreground: "#ede6dc", muted: "#a69a8c", border: "#403830", separator: "#342d26",
};

const BENTO_LIGHT: Neutrals = {
  background: "#eef1f7", listBg: "#eef1f7", surface: "#ffffff", surface2: "#f5f7fb", surface3: "#e3e8f2", overlay: "#ffffff",
  def: "#e6ebf4", field: "#f3f5fa", segment: "#ffffff", foreground: "#161b26", muted: "#60697d", border: "#dae0ec", separator: "#e4e9f2",
};
const BENTO_DARK: Neutrals = {
  background: "#0d1017", listBg: "#0d1017", surface: "#171c28", surface2: "#202736", surface3: "#262e40", overlay: "#262e40",
  def: "#283144", field: "#202736", segment: "#3d4963", foreground: "#edf1f7", muted: "#939db4", border: "#323c52", separator: "#283044",
};

const MONOLITH_LIGHT: Neutrals = {
  background: "#f4f4f1", listBg: "#f4f4f1", surface: "#ffffff", surface2: "#ebebea", surface3: "#e1e1de", overlay: "#ffffff",
  def: "#e6e6e2", field: "#f0f0ec", segment: "#ffffff", foreground: "#111111", muted: "#58585e", border: "#c4c4bd", separator: "#dcdcd5",
};
const MONOLITH_DARK: Neutrals = {
  background: "#08080a", listBg: "#08080a", surface: "#121215", surface2: "#1a1a1f", surface3: "#222228", overlay: "#202026",
  def: "#232329", field: "#1b1b20", segment: "#3a3a44", foreground: "#f4f4f6", muted: "#92929a", border: "#2f2f36", separator: "#232329",
};

const GALLERY_LIGHT: Neutrals = {
  background: "#f6f6f8", listBg: "#ffffff", surface: "#ffffff", surface2: "#f3f3f6", surface3: "#eaeaf0", overlay: "#ffffff",
  def: "#ebebef", field: "#f4f4f7", segment: "#ffffff", foreground: "#161618", muted: "#66666e", border: "#dcdce3", separator: "#e6e6ec",
};
const GALLERY_DARK: Neutrals = {
  background: "#09090b", listBg: "#09090b", surface: "#16161a", surface2: "#202026", surface3: "#27272e", overlay: "#27272e",
  def: "#2a2a32", field: "#202026", segment: "#41414b", foreground: "#f2f2f5", muted: "#94949e", border: "#34343e", separator: "#292932",
};

const BLACK: Neutrals = {
  background: "#000000", listBg: "#000000", surface: "#131315", surface2: "#1b1b1e", surface3: "#202023", overlay: "#202024",
  def: "#232327", field: "#1d1d20", segment: "#3a3a40", foreground: "#e8e8eb", muted: "#8f8f95", border: "#2d2d31", separator: "#242427",
};

function tinted(h: number, dark: boolean, k = 1): Neutrals {
  const n = (L: number, C: number) => oklch(L, C * k, h);
  return dark ? {
    background: n(0.205, 0.02), listBg: n(0.205, 0.02), surface: n(0.25, 0.024), surface2: n(0.275, 0.024), surface3: n(0.295, 0.024), overlay: n(0.305, 0.026),
    def: n(0.315, 0.024), field: n(0.295, 0.022), segment: n(0.43, 0.026), foreground: n(0.94, 0.008), muted: n(0.74, 0.02), border: n(0.37, 0.022), separator: n(0.33, 0.02),
  } : {
    background: n(0.958, 0.011), listBg: n(0.958, 0.011), surface: n(0.993, 0.004), surface2: n(0.965, 0.009), surface3: n(0.925, 0.013), overlay: n(0.99, 0.005),
    def: n(0.93, 0.016), field: n(0.95, 0.011), segment: "#ffffff", foreground: n(0.22, 0.012), muted: n(0.49, 0.02), border: n(0.87, 0.014), separator: n(0.895, 0.012),
  };
}

function styleNeutrals(style: UiStyle, dark: boolean): Neutrals {
  switch (style.id) {
    case "classic": return dark ? CLASSIC_DARK : CLASSIC_LIGHT;
    case "cinema": return dark ? CINEMA_DARK : CINEMA_LIGHT;
    case "editorial": return dark ? EDITORIAL_DARK : EDITORIAL_LIGHT;
    case "bento": return dark ? BENTO_DARK : BENTO_LIGHT;
    case "monolith": return dark ? MONOLITH_DARK : MONOLITH_LIGHT;
    case "gallery": return dark ? GALLERY_DARK : GALLERY_LIGHT;
    default: return dark ? GLASS_DARK : GLASS_LIGHT;
  }
}

// ---------------------------------------------------------------- 组合

export interface ThemeInput {
  style: UiStyleId; palette: PaletteId; customHue: number; darkTone: DarkTone; dark: boolean; dynamic?: DynamicColors | null;
}

export interface Theme {
  vars: Record<string, string>;
  background: string; listBg: string; accent: string;
}

const STYLE_ALIASES: Record<string, UiStyleId> = { clean: "glass" };

export function styleOf(id: unknown): UiStyle {
  const key = typeof id === "string" && STYLE_ALIASES[id] ? STYLE_ALIASES[id] : id;
  return UI_STYLES.find((s) => s.id === key) ?? UI_STYLES[0];
}

export function accentOf(palette: PaletteId, customHue: number, dynamic?: DynamicColors | null): { light: string; dark: string; hue: number; mono: boolean } {
  if (palette === "dynamic" && dynamic) return { light: dynamic.light, dark: dynamic.dark, hue: hexToOklch(dynamic.seed)[2], mono: false };
  if (palette === "custom") {
    const h = ((customHue % 360) + 360) % 360;
    const yellowish = h > 70 && h < 150;
    return { light: oklch(yellowish ? 0.5 : 0.56, 0.2, h), dark: oklch(0.76, 0.15, h), hue: h, mono: false };
  }
  const p = PALETTES.find((x) => x.id === palette) ?? PALETTES[0];
  return { light: p.light, dark: p.dark, hue: hexToOklch(p.light)[2], mono: p.id === "mono" };
}

export function buildTheme(t: ThemeInput): Theme {
  const style = styleOf(t.style);
  const a = accentOf(t.palette, t.customHue, t.dynamic);
  const hue = a.mono ? 270 : a.hue;
  const k = a.mono ? 0.25 : 1;
  let n: Neutrals;
  if (t.dark) {
    n = t.darkTone === "black" ? BLACK
      : t.darkTone === "tinted" || style.tint ? tinted(hue, true, k)
      : styleNeutrals(style, true);
  } else {
    n = style.tint ? tinted(hue, false, k) : styleNeutrals(style, false);
  }
  let accent = t.dark ? a.dark : a.light;
  // 保障浅色下强调色在各自风格卡片上的最低图形对比度 ≥ 3.1:1
  if (!t.dark && !a.mono && contrast(accent, n.surface) < 3.1) {
    const [L, C, h] = hexToOklch(accent);
    accent = oklch(Math.max(0.42, L - 0.07), C, h);
  }
  // 保障深色下强调色在各自风格卡片上的对比度 ≥ 4.5:1
  if (t.dark && !a.mono && contrast(accent, n.surface) < 4.5) {
    const [L, C, h] = hexToOklch(accent);
    accent = oklch(Math.min(0.82, L + 0.08), C, h);
  }
  const onAccent = contrast(accent, "#ffffff") >= 2.4 ? "#ffffff" : "#111113";
  const vars: Record<string, string> = {
    "--background": n.background, "--list-bg": n.listBg,
    "--surface": n.surface, "--surface-secondary": n.surface2, "--surface-tertiary": n.surface3,
    "--overlay": n.overlay, "--default": n.def, "--field-background": n.field, "--segment": n.segment,
    "--foreground": n.foreground, "--muted": n.muted, "--border": n.border, "--separator": n.separator,
    "--accent": accent, "--accent-foreground": onAccent,
    "--tabbar-cut": t.dark ? n.overlay : "#ffffff",
  };
  return { vars, background: n.background, listBg: n.listBg, accent };
}

export function viewerAccent(hex: string): string {
  if (contrast(hex, "#ffffff") >= 2.4) return hex;
  const [L, C, h] = hexToOklch(hex);
  return oklch(Math.min(L, 0.62), C, h);
}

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
export function applyTheme(t: ThemeInput): Theme {
  const theme = buildTheme(t);
  const key = `${JSON.stringify(theme.vars)}|${t.style}|${t.palette}|${t.darkTone}`;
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
