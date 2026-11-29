// 点缀色:图标底色用 HeroUI 的语义柔和色(浅色 / 深色主题自动适配),头像占位用彩色渐变(参考 HeroUI 官方示例的头像组)。

export type Tone = "accent" | "success" | "warning" | "danger" | "violet" | "cyan" | "pink" | "neutral";

/** 圆形图标底:柔和底色 + 同色系图标。 */
export const TONE_BADGE: Record<Tone, string> = {
  accent: "bg-accent-soft text-accent",
  success: "bg-success-soft text-success",
  warning: "bg-warning-soft text-warning",
  danger: "bg-danger-soft text-danger",
  violet: "bg-violet-500/15 text-violet-600 dark:text-violet-300",
  cyan: "bg-cyan-500/15 text-cyan-600 dark:text-cyan-300",
  pink: "bg-pink-500/15 text-pink-600 dark:text-pink-300",
  neutral: "bg-default text-default-foreground",
};

/** 实色圆角方块(玻璃风格的设置图标,iOS 设置的样子):实色底 + 白色图形。 */
export const TONE_SOLID: Record<Tone, string> = {
  accent: "bg-accent text-accent-foreground",
  success: "bg-[#34c759] text-white",
  warning: "bg-[#ff9500] text-white",
  danger: "bg-[#ff3b30] text-white",
  violet: "bg-[#8e5cf7] text-white",
  cyan: "bg-[#32ade6] text-white",
  pink: "bg-[#ff2d55] text-white",
  neutral: "bg-[#8e8e93] text-white",
};

/** 只有颜色的图形(经典风格的设置图标,微信「我」页的样子)。 */
export const TONE_TEXT: Record<Tone, string> = {
  accent: "text-accent",
  success: "text-success",
  warning: "text-warning",
  danger: "text-danger",
  violet: "text-violet-500",
  cyan: "text-cyan-500",
  pink: "text-pink-500",
  neutral: "text-muted",
};
