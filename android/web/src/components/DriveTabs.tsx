import { useLayoutEffect, useRef } from "react";
import { haptic } from "../lib/bridge";

/**
 * 盘符分类:左对齐的文字标签 + 下划线(Telegram 文件夹、QQ / 微信读书分类的样式),代替以前灰色轨道的分段控件 ——
 * 分段控件适合"同一内容的两三种视图",用来放数量会变的分类既重又像组件库示例。
 *  - 选中:字重 600、主文字色;未选:500、次级色;字号 15px。
 *  - 下划线宽度等于文字宽度,切换时滑过去(260ms,emphasized 曲线;第一次显示不动画),盘符多时自动把选中项滚到看得见的地方。
 *  - 外层带 no-scrollbar:首页左右滑动切换盘符的手势不在这一条上触发(这里是横向滚动)。
 */
export function DriveTabs({ items, value, onChange }: { items: { id: string; label: string }[]; value: string; onChange: (id: string) => void }) {
  const row = useRef<HTMLDivElement>(null);
  const bar = useRef<HTMLSpanElement>(null);
  const first = useRef(true);

  useLayoutEffect(() => {
    const r = row.current, b = bar.current;
    if (!r || !b) return;
    const el = r.querySelector<HTMLElement>(`[data-tab="${CSS.escape(value)}"] .tab-text`);
    if (!el) { b.style.opacity = "0"; return; }
    // 外层是 relative:文字的 offsetLeft 就是相对这一条(含滚动内容)的位置;"D:" 这种很短的标签下划线至少 18px,居中
    const w = Math.max(18, el.offsetWidth);
    const x = el.offsetLeft + (el.offsetWidth - w) / 2;
    b.style.transition = first.current ? "none" : "";
    b.style.opacity = "1";
    b.style.width = `${w}px`;
    b.style.transform = `translateX(${x}px)`;
    first.current = false;
    // 选中项滚进可视区(两边留一点余量)
    const tab = el.closest<HTMLElement>("[data-tab]");
    if (tab) {
      const left = tab.offsetLeft - 16, right = tab.offsetLeft + tab.offsetWidth + 16;
      if (left < r.scrollLeft) r.scrollTo({ left, behavior: "smooth" });
      else if (right > r.scrollLeft + r.clientWidth) r.scrollTo({ left: right - r.clientWidth, behavior: "smooth" });
    }
  }, [value, items]);

  return (
    <div ref={row} role="tablist" aria-label="盘符" className="no-scrollbar relative flex overflow-x-auto px-2">
      {items.map((t) => {
        const on = t.id === value;
        return (
          <button
            key={t.id} type="button" role="tab" aria-selected={on} data-tab={t.id} data-press="dim"
            onClick={() => { if (!on) { haptic("Segment"); onChange(t.id); } }}
            className={`shrink-0 px-2.5 pt-1.5 pb-2.5 text-[15px] whitespace-nowrap transition-colors duration-200 ${on ? "font-semibold text-foreground" : "font-medium text-muted"}`}
          >
            <span className="tab-text inline-block">{t.label}</span>
          </button>
        );
      })}
      <span ref={bar} aria-hidden className="drive-tab-bar pointer-events-none absolute bottom-0 left-0 h-[2.5px] rounded-full bg-accent" />
    </div>
  );
}
