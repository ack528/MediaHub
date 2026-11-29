// 点缀色与不同界面风格的设置图标外观(6.1.0, docs/29)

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

/** 暖纸杂志风格:细边框圆环 + 柔和色调图形。 */
export const TONE_EDITORIAL: Record<Tone, string> = {
  accent: "border border-border bg-surface-secondary text-accent",
  success: "border border-border bg-surface-secondary text-success",
  warning: "border border-border bg-surface-secondary text-warning",
  danger: "border border-border bg-surface-secondary text-danger",
  violet: "border border-border bg-surface-secondary text-violet-600 dark:text-violet-300",
  cyan: "border border-border bg-surface-secondary text-cyan-600 dark:text-cyan-300",
  pink: "border border-border bg-surface-secondary text-pink-600 dark:text-pink-300",
  neutral: "border border-border bg-surface-secondary text-muted",
};

/** 工业极简风格:1px 线框直角方框 + 高对比度主色(危险操作用红色)。 */
export const TONE_FRAME: Record<Tone, string> = {
  accent: "border border-border bg-surface-secondary text-accent",
  success: "border border-border bg-surface-secondary text-foreground",
  warning: "border border-border bg-surface-secondary text-foreground",
  danger: "border border-danger/50 bg-danger/10 text-danger",
  violet: "border border-border bg-surface-secondary text-foreground",
  cyan: "border border-border bg-surface-secondary text-foreground",
  pink: "border border-border bg-surface-secondary text-foreground",
  neutral: "border border-border bg-surface-secondary text-muted",
};
