import type { TabBarItem } from "./TabBar";

export type DockVariant = "m3" | "docked" | "pill" | "cinema" | "editorial" | "bento" | "monolith";

/**
 * 7 种不透明 / 风格化底部导航(加上 TabBar 液态玻璃胶囊,共 8 套与风格精准匹配,docs/29):
 *  - m3(Material 3):贴底 64px,56×32 胶囊指示器弹簧展开;
 *  - docked(国民经典):贴底 56px,实心强调色图标 + 顶部细线;
 *  - pill(沉浸相册):不透明全圆悬浮胶囊 + 滑动柔和强调色胶囊;
 *  - cinema(暗影影院):深邃暗胶囊 + 柔和强调光晕 + 底部发光圆点;
 *  - editorial(暖纸杂志):暖纸 1px 线框浮岛胶囊 + 底部 16px 细墨线;
 *  - bento(轻盈便当):圆角矩形(22px)悬浮停靠条 + 平滑圆角滑块;
 *  - monolith(工业极简):贴底全宽平面条 + 顶部 2.5px 实心强调条 + 等宽标签。
 */
export function DockBar({ items, value, onChange, variant }: {
  items: TabBarItem[]; value: string; onChange: (id: string) => void; variant: DockVariant;
}) {
  const index = Math.max(0, items.findIndex((t) => t.id === value));

  if (variant === "pill" || variant === "bento") {
    const w = variant === "bento" ? 78 : 76;
    const shape = variant === "bento" ? "rounded-[22px]" : "rounded-full";
    const indShape = variant === "bento" ? "rounded-[18px]" : "rounded-full";
    return (
      <nav className={`dockbar dockbar-${variant} pointer-events-none absolute inset-x-0 bottom-0 z-30 flex justify-center`} style={{ paddingBottom: "calc(var(--sab) + 12px)" }}>
        <div role="tablist" aria-label="主导航" className={`dockbar-row pointer-events-auto relative flex ${shape} p-1`}>
          <span aria-hidden className={`dockbar-slide absolute top-1 bottom-1 left-1 ${indShape} bg-accent-soft`} style={{ width: w, transform: `translateX(${index * w}px)` }} />
          {items.map((t) => {
            const on = t.id === value;
            return (
              <button key={t.id} type="button" role="tab" aria-selected={on} data-press="dim" onClick={() => onChange(t.id)}
                className="relative flex flex-col items-center justify-center gap-1" style={{ width: w }}>
                <span className={`block size-6 transition-colors duration-200 ${on ? "text-accent" : "text-muted"}`}>{t.icon(on)}</span>
                <span className={`text-[11px] leading-none transition-colors duration-200 ${on ? "font-semibold text-foreground" : "font-medium text-muted"}`}>{t.label}</span>
              </button>
            );
          })}
        </div>
      </nav>
    );
  }

  if (variant === "cinema" || variant === "editorial") {
    const w = 78;
    const shape = variant === "cinema" ? "rounded-full" : "rounded-[18px]";
    return (
      <nav className={`dockbar dockbar-${variant} pointer-events-none absolute inset-x-0 bottom-0 z-30 flex justify-center`} style={{ paddingBottom: "calc(var(--sab) + 12px)" }}>
        <div role="tablist" aria-label="主导航" className={`dockbar-row pointer-events-auto relative flex ${shape} px-1.5`}>
          {items.map((t) => {
            const on = t.id === value;
            return (
              <button key={t.id} type="button" role="tab" aria-selected={on} data-press="dim" onClick={() => onChange(t.id)}
                className="relative flex flex-col items-center justify-center gap-1" style={{ width: w }}>
                <span className={`block size-[22px] transition-colors duration-200 ${on ? "text-accent" : "text-muted"}`}>{t.icon(on)}</span>
                <span className={`text-[11px] leading-none transition-colors duration-200 ${variant === "editorial" ? "font-display" : ""} ${on ? "font-semibold text-foreground" : "font-medium text-muted"}`}>{t.label}</span>
                {on && (
                  variant === "cinema"
                    ? <span aria-hidden className="absolute bottom-1 size-1 rounded-full bg-accent shadow-[0_0_8px_var(--accent)]" />
                    : <span aria-hidden className="absolute bottom-0.5 h-[1.5px] w-4 rounded-full bg-accent" />
                )}
              </button>
            );
          })}
        </div>
      </nav>
    );
  }

  if (variant === "monolith") {
    return (
      <nav className="dockbar dockbar-monolith absolute inset-x-0 bottom-0 z-30" style={{ paddingBottom: "var(--sab)" }}>
        <div role="tablist" aria-label="主导航" className="dockbar-row mx-auto flex max-w-lg">
          {items.map((t) => {
            const on = t.id === value;
            return (
              <button key={t.id} type="button" role="tab" aria-selected={on} data-press="dim" onClick={() => onChange(t.id)}
                className="relative flex min-w-0 flex-1 flex-col items-center justify-center gap-1">
                <span aria-hidden className={`absolute top-0 h-[2.5px] w-10 transition-opacity duration-150 ${on ? "bg-accent opacity-100" : "opacity-0"}`} />
                <span className={`block size-[22px] ${on ? "text-foreground" : "text-muted"}`}>{t.icon(on)}</span>
                <span className={`font-tech text-[10px] leading-none tracking-wider ${on ? "font-semibold text-foreground" : "text-muted"}`}>{t.label}</span>
              </button>
            );
          })}
        </div>
      </nav>
    );
  }

  return (
    <nav className={`dockbar dockbar-${variant} absolute inset-x-0 bottom-0 z-30`} style={{ paddingBottom: "var(--sab)" }}>
      <div role="tablist" aria-label="主导航" className="dockbar-row mx-auto flex max-w-lg">
        {items.map((t) => {
          const on = t.id === value;
          return (
            <button key={t.id} type="button" role="tab" aria-selected={on} data-press="dim" onClick={() => onChange(t.id)}
              className="flex min-w-0 flex-1 flex-col items-center justify-center gap-1">
              {variant === "m3" ? (
                <span className="relative grid h-8 w-14 place-items-center">
                  <span aria-hidden className={`dockbar-ind absolute inset-0 rounded-full bg-accent-soft ${on ? "is-on" : ""}`} />
                  <span className={`relative block size-6 ${on ? "text-accent" : "text-muted"}`}>{t.icon(on)}</span>
                </span>
              ) : (
                <span className={`block size-[26px] ${on ? "text-accent" : "text-foreground/80"}`}>{t.icon(on)}</span>
              )}
              <span className={`text-[11px] leading-none ${variant === "m3"
                ? on ? "font-bold text-foreground" : "font-medium text-muted"
                : on ? "font-medium text-accent" : "text-foreground/80"}`}>{t.label}</span>
            </button>
          );
        })}
      </div>
    </nav>
  );
}
