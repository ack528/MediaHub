import { Check } from "@gravity-ui/icons";
import { useLayoutEffect, useRef } from "react";
import { useUi } from "../lib/app";
import { haptic } from "../lib/bridge";

/**
 * 盘符分类切换条:随界面风格提供 4 种视觉形态(docs/29):
 *  - underline(classic / editorial):文字 + 滑动细下划线(editorial 使用衬线微距与 1.5px 墨线);
 *  - pill(glass / cinema / bento / gallery):圆润胶囊按钮(bento 使用抬升卡片阴影,cinema 使用半透明暗胶囊);
 *  - chip(material):Android 16 M3 Filter Chip(10px 圆角 + 边框 + 选中微勾);
 *  - frame(monolith):Nothing / Linear 1px 锐角方框 + 等宽大写 + 选中反色填充。
 */
export function DriveTabs({ items, value, onChange }: { items: { id: string; label: string }[]; value: string; onChange: (id: string) => void }) {
  const ui = useUi();
  const row = useRef<HTMLDivElement>(null);
  const bar = useRef<HTMLSpanElement>(null);
  const first = useRef(true);

  useLayoutEffect(() => {
    const r = row.current;
    if (!r) return;
    const el = r.querySelector<HTMLElement>(`[data-tab="${CSS.escape(value)}"]`);
    if (el) {
      const left = el.offsetLeft - 16, right = el.offsetLeft + el.offsetWidth + 16;
      if (left < r.scrollLeft) r.scrollTo({ left, behavior: "smooth" });
      else if (right > r.scrollLeft + r.clientWidth) r.scrollTo({ left: right - r.clientWidth, behavior: "smooth" });
    }
    const b = bar.current;
    if (ui.driveStyle !== "underline" || !b) { first.current = true; return; }
    const txt = r.querySelector<HTMLElement>(`[data-tab="${CSS.escape(value)}"] .tab-text`);
    if (!txt) { b.style.opacity = "0"; return; }
    const w = Math.max(18, txt.offsetWidth);
    const x = txt.offsetLeft + (txt.offsetWidth - w) / 2;
    b.style.transition = first.current ? "none" : "";
    b.style.opacity = "1";
    b.style.width = `${w}px`;
    b.style.transform = `translateX(${x}px)`;
    first.current = false;
  }, [value, items, ui.driveStyle]);

  if (ui.driveStyle === "underline") {
    const editorial = ui.id === "editorial";
    return (
      <div ref={row} role="tablist" aria-label="盘符" className="no-scrollbar relative flex overflow-x-auto px-2">
        {items.map((t) => {
          const on = t.id === value;
          return (
            <button
              key={t.id} type="button" role="tab" aria-selected={on} data-tab={t.id} data-press="dim"
              onClick={() => { if (!on) { haptic("Segment"); onChange(t.id); } }}
              className={`shrink-0 px-2.5 pt-1.5 pb-2.5 text-[15px] whitespace-nowrap transition-colors duration-200 ${editorial ? "font-display" : ""} ${on ? "font-semibold text-foreground" : "font-medium text-muted"}`}
            >
              <span className="tab-text inline-block">{t.label}</span>
            </button>
          );
        })}
        <span ref={bar} aria-hidden className={`drive-tab-bar pointer-events-none absolute bottom-0 left-0 rounded-full bg-accent ${editorial ? "h-[1.5px]" : "h-[2.5px]"}`} />
      </div>
    );
  }

  return (
    <div ref={row} role="tablist" aria-label="盘符" className="no-scrollbar flex items-center gap-1.5 overflow-x-auto px-4 py-2">
      {items.map((t) => {
        const on = t.id === value;
        if (ui.driveStyle === "frame") {
          return (
            <button key={t.id} type="button" role="tab" aria-selected={on} data-tab={t.id} data-press="dim"
              onClick={() => { if (!on) { haptic("Segment"); onChange(t.id); } }}
              className={`font-tech shrink-0 rounded-[4px] border px-2.5 py-1 text-[11px] font-medium tracking-wider uppercase whitespace-nowrap transition-colors duration-150 ${
                on ? "border-foreground bg-foreground text-background" : "border-border bg-surface text-muted"
              }`}>
              {t.label}
            </button>
          );
        }
        if (ui.driveStyle === "chip") {
          return (
            <button key={t.id} type="button" role="tab" aria-selected={on} data-tab={t.id} data-press="dim"
              onClick={() => { if (!on) { haptic("Segment"); onChange(t.id); } }}
              className={`flex shrink-0 items-center gap-1 rounded-[10px] border px-3 py-1.5 text-[13px] font-medium whitespace-nowrap transition-colors duration-150 ${
                on ? "border-transparent bg-accent-soft text-accent" : "border-border bg-surface text-muted"
              }`}>
              {on && <Check className="size-3.5" />}
              {t.label}
            </button>
          );
        }
        const bento = ui.id === "bento";
        return (
          <button key={t.id} type="button" role="tab" aria-selected={on} data-tab={t.id} data-press="dim"
            onClick={() => { if (!on) { haptic("Segment"); onChange(t.id); } }}
            className={`shrink-0 rounded-full px-3.5 py-1.5 text-[13px] font-medium whitespace-nowrap transition-all duration-200 ${
              on
                ? "bg-accent text-accent-foreground shadow-sm"
                : bento ? "bg-surface text-muted shadow-surface" : "bg-default text-muted"
            }`}>
            {t.label}
          </button>
        );
      })}
    </div>
  );
}
