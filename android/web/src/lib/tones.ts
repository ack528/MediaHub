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
