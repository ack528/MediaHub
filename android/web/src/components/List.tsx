import { Button, EmptyState, Spinner } from "@heroui/react";
import { ChevronRight } from "@gravity-ui/icons";
import type { ReactNode } from "react";
import { TONE_BADGE, TONE_EDITORIAL, TONE_FRAME, TONE_SOLID, TONE_TEXT, type Tone } from "../lib/tones";
import { useUi } from "../lib/app";

/**
 * 一组行。7 种画法跟着界面风格走(docs/29;index.css 的 html[data-ui] 规则):
 *  - inset(glass):iOS 26 插入式大圆角分组,组标题在卡片外;
 *  - segmented(material):Android 16 分段列表,每行独立圆角块、2px 间隙,组标题强调色;
 *  - plain(classic):微信通栏分组,零圆角与左右边距;
 *  - editorial:暖纸 1px 线框分组 + 衬线标题;
 *  - bento:悬浮纯白模块卡片;
 *  - monolith:锐角 1px 刚性边框 + 等宽标题;
 *  - card(cinema / gallery):大圆角卡片,组标题在卡片内。
 */
export function ListGroup({ title, footer, children, className = "" }: { title?: ReactNode; footer?: ReactNode; children: ReactNode; className?: string }) {
  const list = useUi().list;
  const inside = list === "card" || list === "bento";
  return (
    <section className={`lg mx-auto w-full max-w-2xl px-4 ${className}`}>
      {title && !inside && <h2 className="lg-title px-4 pb-1.5 text-[13px] text-muted">{title}</h2>}
      <div className="lg-card rounded-3xl bg-surface p-1.5 shadow-surface">
        {title && inside && <h2 className="lg-title px-3 pt-2 pb-1 text-xs text-muted">{title}</h2>}
        {children}
      </div>
      {footer && <p className="lg-footer px-4 pt-2 text-xs leading-relaxed text-muted">{footer}</p>}
    </section>
  );
}

/** 列表行:图标 + 标题 / 说明 + 右侧内容 + 右箭头。图标容器跟着当前风格的 iconStyle 走。 */
export function ListRow({
  icon, tone, title, description, end, onPress, danger, chevron = true, disabled, className = "",
}: {
  icon?: ReactNode;
  tone?: Tone;
  title: ReactNode;
  description?: ReactNode;
  end?: ReactNode;
  onPress?: () => void;
  danger?: boolean;
  chevron?: boolean;
  disabled?: boolean;
  className?: string;
}) {
  const ui = useUi();
  const t = danger ? "danger" : tone;
  const iconBox = () => {
    if (!icon) return null;
    if (!t) return <span className={`grid size-5 shrink-0 place-items-center self-start pt-0.5 ${danger ? "text-danger" : "text-muted"}`}>{icon}</span>;
    switch (ui.iconStyle) {
      case "solid": return <span className={`grid size-[30px] shrink-0 place-items-center rounded-[8px] ${TONE_SOLID[t]}`}>{icon}</span>;
      case "wire": return <span className={`grid size-6 shrink-0 place-items-center ${TONE_TEXT[t]}`}>{icon}</span>;
      case "tonal": return <span className={`grid size-10 shrink-0 place-items-center rounded-full ${TONE_BADGE[t]}`}>{icon}</span>;
      case "editorial": return <span className={`grid size-9 shrink-0 place-items-center rounded-full ${TONE_EDITORIAL[t]}`}>{icon}</span>;
      case "frame": return <span className={`grid size-8 shrink-0 place-items-center rounded-[4px] ${TONE_FRAME[t]}`}>{icon}</span>;
      default: return <span className={`grid size-9 shrink-0 place-items-center rounded-xl ${TONE_BADGE[t]}`}>{icon}</span>;
    }
  };
  const body = (
    <>
      {iconBox()}
      <span className="min-w-0 flex-1">
        <span className={`block text-sm font-medium ${danger ? "text-danger" : "text-foreground"}`}>{title}</span>
        {description && <span className="mt-0.5 block text-xs leading-relaxed text-muted">{description}</span>}
      </span>
      {end && <span className="max-w-[45%] shrink-0 text-right text-sm text-muted">{end}</span>}
      {onPress && chevron && <ChevronRight className="size-4 shrink-0 text-muted" />}
    </>
  );
  const cls = `flex w-full items-center gap-3 rounded-2xl px-3 py-2.5 text-left ${className}`;
  const ic = icon && t ? "" : undefined;
  if (!onPress) return <div className={cls} data-icon={ic}>{body}</div>;
  return (
    <button type="button" data-press="row" data-icon={ic} disabled={disabled} onClick={onPress} className={`${cls} disabled:opacity-50`}>
      {body}
    </button>
  );
}

export function ListDivider() {
  return <div className="lg-divider mx-3 my-1 h-px bg-separator" />;
}

export function StateView({
  loading, error, empty, onRetry, icon, className = "",
}: {
  loading?: boolean;
  error?: string | null;
  empty?: ReactNode;
  onRetry?: () => void;
  icon?: ReactNode;
  className?: string;
}) {
  if (loading) return <div className={`grid min-h-64 place-items-center ${className}`}><Spinner size="lg" /></div>;
  if (error)
    return (
      <EmptyState className={`min-h-64 ${className}`}>
        <p className="max-w-80 text-center text-sm text-danger">{error}</p>
        {onRetry && <Button variant="secondary" size="sm" onPress={onRetry}>重试</Button>}
      </EmptyState>
    );
  return (
    <EmptyState className={`min-h-64 ${className}`}>
      {icon && <span className="grid size-14 place-items-center rounded-full bg-accent-soft text-accent">{icon}</span>}
      <p className="max-w-72 text-center text-sm text-muted">{empty ?? "这里什么也没有"}</p>
    </EmptyState>
  );
}
