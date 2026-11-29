import { Button } from "@heroui/react";
import { ArrowLeft, ChevronLeft } from "@gravity-ui/icons";
import type { ReactNode } from "react";
import { useUi } from "../lib/app";

/**
 * 页面顶栏:吸顶、和页面一样的实色背景(不用 backdrop-filter:标签切换淡入时 WebView 画不出模糊,顶栏会先消失再闪出来)。左侧返回,中间标题 / 副标题,右侧操作按钮。
 * large = 首页标签页的大标题样式(没有返回键)。
 *
 * 跟着界面风格(docs/28 §5):
 *  - 玻璃:二级页标题居中、返回是 ‹ 玻璃圆钮,大标题 34px 粗体;顶栏下沿渐隐(iOS 的滚动边缘效果,index.css);
 *  - 经典:标题一律居中(微信的标签页也是居中小标题),灰底;
 *  - Material:左对齐,大标题 28px;
 *  - 简洁 / 相册:左对齐,大标题 24px。
 */
export function PageHeader({
  title, subtitle, onBack, actions, large, children, leading,
}: {
  title: ReactNode;
  subtitle?: ReactNode;
  onBack?: () => void;
  actions?: ReactNode;
  large?: boolean;
  /** 顶栏下方附加的一行(标签栏、搜索框…) */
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
    : "text-2xl font-semibold";
  const small = ui.id === "material" ? "text-xl leading-tight font-medium" : "text-base leading-tight font-semibold";
  return (
    <header className="page-header sticky top-0 z-20 bg-background pt-safe">
      <div className={`hdr flex items-center gap-1 px-2 ${large ? "hdr-lg" : ""}`}>
        {back}
        {leading}
        <div className={`min-w-0 flex-1 ${onBack || leading ? "px-1" : "px-3"}`}>
          <h1 className={`truncate text-foreground ${large ? `hdr-title-lg ${big}` : small}`}>{title}</h1>
          {subtitle && <p className="truncate text-xs text-muted">{subtitle}</p>}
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
