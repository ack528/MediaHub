import { Button } from "@heroui/react";
import { ArrowLeft, ChevronLeft } from "@gravity-ui/icons";
import type { ReactNode } from "react";
import { useUi } from "../lib/app";

/**
 * 页面顶栏:吸顶、实色背景(避免 WebView 转场时模糊闪白)。
 * 随 8 套界面风格自动调整对齐、字阶、字体与返回按钮形态(docs/29)。
 */
export function PageHeader({
  title, subtitle, onBack, actions, large, children, leading,
}: {
  title: ReactNode;
  subtitle?: ReactNode;
  onBack?: () => void;
  actions?: ReactNode;
  large?: boolean;
  children?: ReactNode;
  leading?: ReactNode;
}) {
  const ui = useUi();
  const centered = ui.pageTitle === "center" && (!large || ui.id === "classic");
  const back = onBack && (
    <Button isIconOnly variant="ghost" aria-label="返回" onPress={onBack}>
      {ui.pageTitle === "center" ? <ChevronLeft className="size-6" /> : <ArrowLeft className="size-5" />}
    </Button>
  );
  if (centered) {
    return (
      <header className="page-header sticky top-0 z-20 bg-background pt-safe">
        <div className="hdr grid grid-cols-[1fr_minmax(0,auto)_1fr] items-center gap-1 px-2">
          <div className="flex min-w-0 items-center justify-self-start">{back}{leading}</div>
          <div className="min-w-0 max-w-[62vw] text-center">
            <h1 className="truncate text-[17px] leading-tight font-semibold text-foreground">{title}</h1>
            {subtitle && <p className="truncate text-[11px] text-muted">{subtitle}</p>}
          </div>
          <div className="flex min-w-0 items-center gap-0.5 justify-self-end">{actions}</div>
        </div>
        {children}
      </header>
    );
  }
  const big = ui.id === "glass" ? "text-[34px] leading-[41px] font-bold tracking-tight"
    : ui.id === "material" ? "text-[28px] leading-9 font-medium"
    : ui.id === "editorial" ? "font-display text-[28px] leading-9 font-bold tracking-tight"
    : ui.id === "monolith" ? "text-[24px] leading-8 font-bold tracking-tight uppercase"
    : ui.id === "cinema" ? "text-[28px] leading-9 font-bold tracking-tight"
    : "text-[26px] leading-8 font-bold tracking-tight";
  const small = ui.id === "material" ? "text-xl leading-tight font-medium"
    : ui.id === "editorial" ? "font-display text-[18px] leading-tight font-semibold"
    : ui.id === "monolith" ? "text-[15px] leading-tight font-bold tracking-wide uppercase"
    : "text-base leading-tight font-semibold";
  return (
    <header className="page-header sticky top-0 z-20 bg-background pt-safe">
      <div className={`hdr flex items-center gap-1 px-2 ${large ? "hdr-lg" : ""}`}>
        {back}
        {leading}
        <div className={`min-w-0 flex-1 ${onBack || leading ? "px-1" : "px-3"}`}>
          <h1 className={`truncate text-foreground ${large ? `hdr-title-lg ${big}` : small}`}>{title}</h1>
          {subtitle && <p className={`truncate text-xs text-muted ${ui.id === "monolith" ? "font-tech text-[11px]" : ""}`}>{subtitle}</p>}
        </div>
        {actions && <div className="flex shrink-0 items-center gap-0.5">{actions}</div>}
      </div>
      {children}
    </header>
  );
}

export function HeaderAction({ label, onPress, children }: { label: string; onPress: () => void; children: ReactNode }) {
  return (
    <Button isIconOnly variant="ghost" aria-label={label} onPress={onPress}>
      {children}
    </Button>
  );
}
