import { Button, EmptyState, Spinner } from "@heroui/react";
import { ChevronRight } from "@gravity-ui/icons";
import type { ReactNode } from "react";
import { TONE_BADGE, TONE_SOLID, TONE_TEXT, type Tone } from "../lib/tones";
import { useUi } from "../lib/app";

/**
 * 一组行。四种画法跟着界面风格走(docs/28 §5;样式在 index.css 的 html[data-ui] 规则里,卡片 .lg-card 的每个直接子元素就是一行):
 *  - card(简洁 / 相册):白色大圆角卡片,组标题写在卡片里面的左上角,行之间不画线 —— HeroUI 官方示例的菜单卡片;
 *  - inset(玻璃):iOS 插入式分组,组标题在卡片外,行之间 0.5px 线从文字处开始;
 *  - segmented(Material):Android 16 分段列表,每行一个圆角块、2px 间隙,组标题强调色;
 *  - plain(经典):微信的通栏分组,没有圆角和左右边距。
 */
export function ListGroup({ title, footer, children, className = "" }: { title?: ReactNode; footer?: ReactNode; children: ReactNode; className?: string }) {
  const inside = useUi().list === "card";
  return (
    <section className={`lg mx-auto w-full max-w-2xl px-4 ${className}`}>
      {title && !inside && <h2 className="lg-title px-4 pb-1.5 text-[13px] text-muted">{title}</h2>}
      <div className="lg-card rounded-3xl bg-surface p-1.5 shadow-surface">
        {title && inside && <h2 className="px-3 pt-2 pb-1 text-xs text-muted">{title}</h2>}
        {children}
      </div>
      {footer && <p className="lg-footer px-4 pt-2 text-xs leading-relaxed text-muted">{footer}</p>}
    </section>
  );
}

/** 列表行:图标 + 标题 / 说明 + 右侧内容;可点的行按下时整行变灰,带右箭头。tone = 图标放进柔和底色的圆里。 */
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
  const list = useUi().list;
  const t = danger ? "danger" : tone;
  const body = (
    <>
      {icon && (t
        // 设置图标:玻璃 = iOS 设置的实色圆角方块 + 白色图形;经典 = 微信「我」页的彩色图形不加底;其余 = 柔和底色的圆
        ? list === "inset" ? <span className={`grid size-[30px] shrink-0 place-items-center rounded-[8px] ${TONE_SOLID[t]}`}>{icon}</span>
          : list === "plain" ? <span className={`grid size-6 shrink-0 place-items-center ${TONE_TEXT[t]}`}>{icon}</span>
          : <span className={`grid shrink-0 place-items-center rounded-full ${list === "segmented" ? "size-10" : "size-9"} ${TONE_BADGE[t]}`}>{icon}</span>
        : <span className={`grid size-5 shrink-0 place-items-center self-start pt-0.5 ${danger ? "text-danger" : "text-muted"}`}>{icon}</span>)}
      <span className="min-w-0 flex-1">
        <span className={`block text-sm font-medium ${danger ? "text-danger" : "text-foreground"}`}>{title}</span>
        {description && <span className="mt-0.5 block text-xs leading-relaxed text-muted">{description}</span>}
      </span>
      {end && <span className="max-w-[45%] shrink-0 text-right text-sm text-muted">{end}</span>}
      {onPress && chevron && <ChevronRight className="size-4 shrink-0 text-muted" />}
    </>
  );
  const cls = `flex w-full items-center gap-3 rounded-2xl px-3 py-2.5 text-left ${className}`;
  // data-icon:分隔线从文字处开始(插入式 / 通栏分组),有图标的行要多缩进一段
  const ic = icon && t ? "" : undefined;
  if (!onPress) return <div className={cls} data-icon={ic}>{body}</div>;
  return (
    <button type="button" data-press="row" data-icon={ic} disabled={disabled} onClick={onPress} className={`${cls} disabled:opacity-50`}>
      {body}
    </button>
  );
}

/** 卡片里的分隔(两组操作之间,例如「危险操作」前)。 */
export function ListDivider() {
  return <div className="lg-divider mx-3 my-1 h-px bg-separator" />;
}

/** 加载中 / 出错 / 空:用 HeroUI 的 EmptyState 统一样式。 */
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
