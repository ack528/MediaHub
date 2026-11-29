import type { TabBarItem } from "./TabBar";

/**
 * 不透明的底部导航(液态玻璃胶囊之外的三种,docs/28 §5):
 *  - m3(Material / Android 16):贴底整条,内容 64px;选中项图标后面一块 56×32 的胶囊(强调色淡底),切换时从中间展开、带一点回弹,文字变粗;
 *  - docked(经典 / 微信、飞书、钉钉):贴底整条,内容 56px,顶上 0.5px 线;选中 = 强调色 + 实心图标,没有指示器;
 *  - pill(相册 / Google 相册 2026 的悬浮导航):不透明的悬浮胶囊 + 浮层阴影,选中项后面的淡强调色胶囊滑过去。
 * 动画只用 CSS 的 transform / opacity 过渡(index.css 的 .dockbar-*),设置里关掉动画时直接切换。
 */
export function DockBar({ items, value, onChange, variant }: {
  items: TabBarItem[]; value: string; onChange: (id: string) => void; variant: "m3" | "docked" | "pill";
}) {
  const index = Math.max(0, items.findIndex((t) => t.id === value));

  if (variant === "pill") {
    return (
      <nav className="dockbar dockbar-pill pointer-events-none absolute inset-x-0 bottom-0 z-30 flex justify-center" style={{ paddingBottom: "calc(var(--sab) + 12px)" }}>
        <div role="tablist" aria-label="主导航" className="dockbar-row pointer-events-auto relative flex rounded-full p-1">
          <span aria-hidden className="dockbar-slide absolute top-1 bottom-1 left-1 w-[76px] rounded-full bg-accent-soft" style={{ transform: `translateX(${index * 76}px)` }} />
          {items.map((t) => {
            const on = t.id === value;
            return (
              <button key={t.id} type="button" role="tab" aria-selected={on} data-press="dim" onClick={() => onChange(t.id)}
                className="relative flex w-[76px] flex-col items-center justify-center gap-1">
                <span className={`block size-6 transition-colors duration-200 ${on ? "text-accent" : "text-muted"}`}>{t.icon(on)}</span>
                <span className={`text-[11px] leading-none transition-colors duration-200 ${on ? "font-semibold text-foreground" : "font-medium text-muted"}`}>{t.label}</span>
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
