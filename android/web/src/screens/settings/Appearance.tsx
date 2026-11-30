import { ToggleButton, ToggleButtonGroup } from "@heroui/react";
import { Check } from "@gravity-ui/icons";
import { useEffect, useMemo, useRef, useState, type CSSProperties, type Key } from "react";
import { useApp } from "../../lib/app";
import { haptic } from "../../lib/bridge";
import { ListGroup } from "../../components/List";
import { PALETTES, STYLE_PRESETS, UI_STYLES, accentOf, applyTheme, buildTheme, contrast, styleOf, themeInput, type PaletteId, type UiStyle } from "../../lib/theme";

/**
 * 设置 → 外观(6.1.0, docs/29):
 *  1. 一键精选搭配(5 套风格 × 配色 × 明暗预设);
 *  2. 8 套界面风格横向实时预览卡片(高精细度微缩手机,忠实绘制各风格差异);
 *  3. 12 套精选主题配色 + 壁纸取色 + 自定义 OKLCH 色相滑条;
 *  4. 明暗与首页布局。
 */
export function AppearanceSection() {
  const { settings, update, boot, dark } = useApp();
  const style = styleOf(settings.uiStyle);
  const palette = (settings.palette as PaletteId) || "blue";
  const dyn = boot.dynamicColors ?? null;
  const set = (patch: Record<string, unknown>) => { haptic("Segment"); update(patch); };

  return (
    <>
      <ListGroup title="精选搭配" footer="一键应用风格、配色与明暗组合；也可在下方自由混搭。">
        <div className="no-scrollbar -mx-1 flex snap-x gap-2 overflow-x-auto px-2 py-1.5">
          {STYLE_PRESETS.map((p) => {
            const on = style.id === p.uiStyle && palette === p.palette && settings.theme === p.theme && (settings.darkTone ?? "auto") === p.darkTone;
            const c = accentOf(p.palette, 250, dyn);
            const isDark = p.theme === "dark" || (p.theme === "system" && dark);
            return (
              <button key={p.id} type="button" data-press="card"
                onClick={() => set({ uiStyle: p.uiStyle, palette: p.palette, theme: p.theme, darkTone: p.darkTone })}
                className={`flex shrink-0 snap-start items-center gap-2.5 border px-3 py-2 text-left transition-all ${
                  style.id === "monolith" ? "rounded-[6px]" : "rounded-2xl"
                } ${on ? "border-accent bg-accent-soft/60" : "border-border bg-surface-secondary/70"}`}>
                <span className="size-6 shrink-0 rounded-full shadow-[inset_0_0_0_0.5px_rgb(0_0_0/0.15)]"
                  style={{ background: `linear-gradient(135deg, ${isDark ? c.dark : c.light} 0 55%, ${isDark ? "#141418" : "#f7f5f0"} 55% 100%)` }} />
                <span className="min-w-0">
                  <span className="block text-xs font-semibold text-foreground">{p.name}</span>
                  <span className="block text-[10px] text-muted">{p.desc}</span>
                </span>
              </button>
            );
          })}
        </div>
      </ListGroup>

      <ListGroup title="界面风格 (8 套)" footer={`${style.name}（${style.tag}）：${style.desc}。参考 ${style.ref}`}>
        <div className="no-scrollbar -mx-1 flex snap-x gap-3 overflow-x-auto px-1.5 py-1.5">
          {UI_STYLES.map((s) => (
            <StyleCard key={s.id} s={s} on={s.id === style.id} onPick={() => s.id !== style.id && set({ uiStyle: s.id })} />
          ))}
        </div>
      </ListGroup>

      <ListGroup title="主题配色" footer={palette === "dynamic" ? "跟随系统壁纸的颜色(Material You);换了壁纸回到应用就会跟着变" : undefined}>
        <PaletteGrid palette={palette} hue={typeof settings.customHue === "number" ? settings.customHue : 250} dyn={dyn} onPick={(id) => set({ palette: id })} />
        {palette === "custom" && <HueSlider />}
      </ListGroup>

      <ListGroup title="明暗与布局">
        <Segmented label="颜色主题" value={String(settings.theme)} options={[["system", "跟随系统"], ["light", "浅色"], ["dark", "深色"]]} onChange={(v) => set({ theme: v })} />
        <Segmented label="深色模式" hint={dark ? undefined : "切到深色主题时生效"} value={String(settings.darkTone ?? "auto")}
          options={[["auto", "跟随风格"], ["black", "纯黑"], ["tinted", "带主题色"]]} onChange={(v) => set({ darkTone: v })} />
        <Segmented label="首页布局" value={String(settings.homeLayout ?? "auto")} options={[["auto", "跟随风格"], ["list", "列表"], ["grid", "封面网格"]]} onChange={(v) => set({ homeLayout: v })} />
      </ListGroup>
    </>
  );
}

function Segmented({ label, hint, value, options, onChange }: { label: string; hint?: string; value: string; options: [string, string][]; onChange: (v: string) => void }) {
  return (
    <div className="flex flex-col gap-2 px-3 py-2.5">
      <span className="flex items-baseline gap-2 text-sm font-medium text-foreground">{label}{hint && <span className="text-xs font-normal text-muted">{hint}</span>}</span>
      <ToggleButtonGroup fullWidth selectionMode="single" disallowEmptySelection selectedKeys={new Set([value])}
        onSelectionChange={(k: Set<Key>) => { const v = [...k][0]; if (v != null && String(v) !== value) onChange(String(v)); }}>
        {options.map(([k, l], i) => <ToggleButton key={k} id={k}>{i > 0 && <ToggleButtonGroup.Separator />}{l}</ToggleButton>)}
      </ToggleButtonGroup>
    </div>
  );
}

// ------------------------------------------------------------------ 配色

const RAINBOW = "conic-gradient(from 0deg, #ff4d6d, #ffb020, #c8d400, #2fd27a, #1fc8d8, #3a7bff, #9b5cff, #ff4dc4, #ff4d6d)";

function PaletteGrid({ palette, hue, dyn, onPick }: { palette: PaletteId; hue: number; dyn: { light: string; dark: string; seed: string } | null; onPick: (id: PaletteId) => void }) {
  const items: { id: PaletteId; name: string; bg: string; ink: string }[] = useMemo(() => {
    const half = (a: string, b: string) => `linear-gradient(135deg, ${a} 0 50%, ${b} 50% 100%)`;
    const list = PALETTES.map((p) => ({ id: p.id, name: p.name, bg: half(p.light, p.dark), ink: contrast(p.light, "#fff") >= 2.4 ? "#fff" : "#111" }));
    if (dyn) list.push({ id: "dynamic", name: "壁纸取色", bg: `conic-gradient(${dyn.light} 0 33%, ${dyn.seed} 0 66%, ${dyn.dark} 0)`, ink: "#fff" });
    const c = accentOf("custom", hue);
    list.push({ id: "custom", name: "自定义", bg: palette === "custom" ? half(c.light, c.dark) : RAINBOW, ink: contrast(c.light, "#fff") >= 2.4 ? "#fff" : "#111" });
    return list;
  }, [dyn, hue, palette]);
  return (
    <div className="grid grid-cols-5 gap-y-3 px-1 py-2">
      {items.map((p) => {
        const on = p.id === palette || (palette === "dynamic" && !dyn && p.id === "blue");
        return (
          <button key={p.id} type="button" data-press="dim" aria-pressed={on} aria-label={p.name} onClick={() => !on && onPick(p.id)} className="flex min-w-0 flex-col items-center gap-1.5">
            <span className={`grid size-11 place-items-center rounded-full shadow-[inset_0_0_0_0.5px_rgb(0_0_0/0.12)] transition-[box-shadow] duration-200 ${on ? "ring-2 ring-accent ring-offset-2 ring-offset-surface" : ""}`}
              style={{ background: p.bg }}>
              {on && <Check className="size-5 drop-shadow" style={{ color: p.ink }} />}
            </span>
            <span className={`max-w-full truncate text-[11px] ${on ? "font-semibold text-foreground" : "text-muted"}`}>{p.name}</span>
          </button>
        );
      })}
    </div>
  );
}

function HueSlider() {
  const { settings, update, dark, boot } = useApp();
  const saved = typeof settings.customHue === "number" ? settings.customHue : 250;
  const [h, setH] = useState(saved);
  const dragging = useRef(false);
  useEffect(() => { if (!dragging.current) setH(saved); }, [saved]);
  const preview = (v: number) => { setH(v); applyTheme(themeInput({ ...settings, palette: "custom", customHue: v }, dark, boot.dynamicColors ?? null)); };
  const commit = () => { if (!dragging.current) return; dragging.current = false; if (h !== saved) { haptic("Tick"); update({ customHue: h }); } };
  const c = accentOf("custom", h);
  const track = `linear-gradient(to right, ${Array.from({ length: 13 }, (_, i) => accentOf("custom", i * 30)[dark ? "dark" : "light"]).join(", ")})`;
  return (
    <div className="flex flex-col gap-2 px-3 pt-1 pb-3">
      <div className="flex items-center justify-between text-sm">
        <span className="font-medium text-foreground">色相</span>
        <span className="flex items-center gap-2 text-xs text-muted tabular-nums">
          <span className="size-3.5 rounded-full" style={{ background: c.light }} />{c.light}
          <span className="size-3.5 rounded-full" style={{ background: c.dark }} />{c.dark}
        </span>
      </div>
      <input type="range" min={0} max={359} step={1} value={h} aria-label="自定义配色的色相" className="hue-slider"
        style={{ "--hue-track": track, "--hue-thumb": dark ? c.dark : c.light } as CSSProperties}
        onPointerDown={() => { dragging.current = true; }}
        onChange={(e) => { dragging.current = true; preview(Number(e.target.value)); }}
        onPointerUp={commit} onPointerCancel={commit} onKeyUp={commit} onBlur={commit} />
    </div>
  );
}

// ------------------------------------------------------------------ 8 套高精细度风格预览卡

const PHOTOS = [
  "linear-gradient(135deg, #f7b267, #f25f5c)", "linear-gradient(135deg, #70c1b3, #247ba0)",
  "linear-gradient(135deg, #b8b5ff, #7868e6)", "linear-gradient(135deg, #ffd166, #06d6a0)",
  "linear-gradient(135deg, #ef476f, #ffd6e0)", "linear-gradient(135deg, #8ecae6, #219ebc)",
];

function StyleCard({ s, on, onPick }: { s: UiStyle; on: boolean; onPick: () => void }) {
  const { settings, dark, boot } = useApp();
  const vars = useMemo(() => buildTheme(themeInput({ ...settings, uiStyle: s.id }, dark, boot.dynamicColors ?? null)).vars as CSSProperties,
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [s.id, settings.palette, settings.customHue, settings.darkTone, dark, boot.dynamicColors]);
  return (
    <button type="button" data-press="card" aria-pressed={on} onClick={onPick} className="flex w-[112px] shrink-0 snap-start flex-col items-center gap-1.5">
      <span className={`relative block rounded-[20px] p-[3px] transition-[box-shadow] duration-200 ${on ? "shadow-[0_0_0_2px_var(--accent)]" : "shadow-[0_0_0_1px_var(--separator)]"}`}>
        <span className="relative block h-[192px] w-[104px] overflow-hidden rounded-[17px]" style={{ ...vars, background: s.id === "classic" || s.id === "gallery" ? "var(--list-bg)" : "var(--background)" }}>
          <MiniPhone s={s} />
        </span>
        {on && <span className="absolute -top-1 -right-1 grid size-5 place-items-center rounded-full bg-accent text-accent-foreground shadow"><Check className="size-3.5" /></span>}
      </span>
      <span className={`text-xs ${on ? "font-semibold text-foreground" : "text-muted"}`}>{s.name}</span>
      <span className="text-[10px] leading-none text-muted">{s.tag}</span>
    </button>
  );
}

const bar = (w: string, cls = "bg-foreground/75", h = "h-[3px]") => <span className={`block ${h} rounded-full ${cls}`} style={{ width: w }} />;

function MiniPhone({ s }: { s: UiStyle }) {
  const rows = [0, 1, 2, 3];
  return (
    <span className="absolute inset-0 flex flex-col text-left">
      {s.id === "cinema" && (
        <span className="pointer-events-none absolute inset-x-0 top-0 h-16"
          style={{ background: "radial-gradient(85% 64px at 50% 0, color-mix(in oklab, var(--accent) 28%, transparent), transparent)" }} />
      )}
      {/* 顶栏 */}
      {s.homeHeader === "search" ? (
        <span className="mx-1.5 mt-2.5 flex h-4 items-center gap-1 rounded-full bg-default px-1.5">{bar("7px", "bg-muted", "h-[4px]")}{bar("30px", "bg-muted/60", "h-[2px]")}</span>
      ) : s.homeHeader === "center" ? (
        <span className="block bg-background px-1.5 pt-2 pb-1.5">
          <span className="mx-auto mb-1 block h-[3px] w-7 rounded-full bg-foreground/85" />
          <span className="block h-3 rounded-[2px] bg-surface" />
        </span>
      ) : s.id === "editorial" ? (
        <span className="mx-2 mt-2.5 border-b border-separator pb-1.5">
          {bar("28px", "bg-muted/60", "h-[2px]")}
          <span className="mt-1 block h-[6px] w-12 rounded-[1px] bg-foreground/85" />
        </span>
      ) : s.id === "monolith" ? (
        <span className="border-b border-border px-2 pt-2.5 pb-1.5">
          <span className="flex items-center justify-between">
            <span className="block h-[5px] w-11 rounded-[1px] bg-foreground/90" />
            <span className="block h-[3px] w-5 rounded-[1px] bg-accent" />
          </span>
        </span>
      ) : (
        <span className="flex items-center justify-between px-2 pt-2.5 pb-1">
          {bar(s.id === "glass" ? "46px" : "42px", "bg-foreground/85", s.id === "glass" ? "h-[6px]" : "h-[5px]")}
          <span className="size-2.5 rounded-full bg-surface shadow-sm" />
        </span>
      )}

      {/* Bento 统计瓷砖 / 盘符条 */}
      {s.id === "bento" ? (
        <span className="grid grid-cols-3 gap-1 px-2 pt-1 pb-1">
          {[0, 1, 2].map((i) => (
            <span key={i} className="rounded-[5px] bg-surface p-1 shadow-sm">
              <span className="block h-[2px] w-3 rounded bg-muted/60" />
              <span className={`mt-1 block h-[3.5px] w-4 rounded ${i === 1 ? "bg-accent" : "bg-foreground/75"}`} />
            </span>
          ))}
        </span>
      ) : (
        <span className="flex gap-1 px-2 pt-1 pb-1">
          <span className={`h-[6px] w-5 ${s.driveStyle === "frame" ? "rounded-[1px] bg-foreground" : s.driveStyle === "underline" ? "border-b-[1.5px] border-accent bg-transparent" : "rounded-full bg-accent"}`} />
          <span className={`h-[6px] w-4 ${s.driveStyle === "frame" ? "rounded-[1px] border border-border" : "rounded-full bg-default"}`} />
          <span className={`h-[6px] w-4 ${s.driveStyle === "frame" ? "rounded-[1px] border border-border" : "rounded-full bg-default"}`} />
        </span>
      )}

      {/* 主内容 */}
      {s.id === "cinema" ? (
        <span className="flex flex-col gap-1.5 px-2 pt-0.5">
          <span className="relative block h-11 overflow-hidden rounded-[7px]" style={{ background: PHOTOS[0] }}>
            <span className="absolute inset-x-0 bottom-0 h-5 bg-gradient-to-t from-black/80 to-transparent" />
            <span className="absolute right-1.5 bottom-1.5 h-2.5 w-6 rounded-full bg-white" />
          </span>
          <span className="grid grid-cols-2 gap-1.5">
            {[1, 2].map((i) => (
              <span key={i} className="relative block aspect-[3/4] overflow-hidden rounded-[6px]" style={{ background: PHOTOS[i] }}>
                <span className="absolute inset-x-0 bottom-0 h-4 bg-gradient-to-t from-black/85 to-transparent" />
              </span>
            ))}
          </span>
        </span>
      ) : s.id === "gallery" ? (
        <span className="grid grid-cols-2 gap-1.5 px-2 pt-1">
          {rows.map((i) => (
            <span key={i} className="relative block aspect-square overflow-hidden rounded-[8px]" style={{ background: PHOTOS[i] }}>
              <span className="absolute inset-x-0 bottom-0 h-5 bg-gradient-to-t from-black/75 to-transparent" />
              <span className="absolute bottom-1 left-1 h-[2.5px] w-6 rounded-full bg-white/90" />
            </span>
          ))}
        </span>
      ) : s.id === "bento" ? (
        <span className="grid grid-cols-2 gap-1.5 px-2 pt-0.5">
          {rows.map((i) => (
            <span key={i} className="rounded-[7px] bg-surface p-1 shadow-sm">
              <span className="block aspect-[4/3] rounded-[4px]" style={{ background: PHOTOS[i + 1] }} />
              <span className="mt-1 block">{bar("72%", "bg-foreground/75", "h-[2.5px]")}</span>
            </span>
          ))}
        </span>
      ) : (
        <span className={`mt-0.5 flex flex-col ${s.list === "inset" ? "mx-1.5 overflow-hidden rounded-[10px] bg-surface" : s.list === "segmented" ? "mx-1.5 gap-[1.5px]" : s.list === "editorial" || s.list === "monolith" ? "mx-1.5 gap-1" : ""}`}>
          {rows.map((i) => (
            <span key={i} className={`flex items-center gap-1.5 px-1.5 py-[4.5px] ${
              s.list === "segmented" ? `bg-surface ${i === 0 ? "rounded-t-[9px] rounded-b-[2px]" : i === rows.length - 1 ? "rounded-t-[2px] rounded-b-[9px]" : "rounded-[2px]"}`
                : s.list === "editorial" ? "rounded-[5px] border border-border bg-surface"
                : s.list === "monolith" ? "rounded-[2px] border border-border bg-surface"
                : ""
            }`}>
              <span className={`size-[14px] shrink-0 ${s.id === "classic" ? "rounded-[2px]" : s.id === "monolith" ? "rounded-[1px]" : "rounded-[4px]"}`} style={{ background: PHOTOS[i + 1] }} />
              <span className={`flex min-w-0 flex-1 flex-col gap-[3px] ${i > 0 && (s.list === "inset" || s.list === "plain") ? "border-t-[0.5px] border-separator pt-[3px]" : ""}`}>
                {bar(`${70 - i * 8}%`, "bg-foreground/70", "h-[2.5px]")}{bar("45%", "bg-muted/60", "h-[2px]")}
              </span>
            </span>
          ))}
        </span>
      )}

      <MiniBar s={s} />
    </span>
  );
}

function MiniBar({ s }: { s: UiStyle }) {
  const dots = (on: number, cls = "") => [0, 1, 2].map((i) => <span key={i} className={`block size-[6.5px] rounded-[2px] ${i === on ? "bg-accent" : "bg-muted/70"} ${cls}`} />);
  if (s.tabBar === "glass") {
    return (
      <span className="absolute bottom-2 left-1/2 flex h-[18px] w-[60px] -translate-x-1/2 items-center justify-around rounded-full px-1"
        style={{ background: "color-mix(in oklab, var(--surface) 72%, transparent)", boxShadow: "0 2px 8px rgb(0 0 0 / 0.18), inset 0 0 0 0.5px rgb(255 255 255 / 0.6)" }}>
        <span className="absolute top-[2px] left-[3px] h-[14px] w-[18px] rounded-full bg-foreground/10" />{dots(0, "relative")}
      </span>
    );
  }
  if (s.tabBar === "pill" || s.tabBar === "bento") {
    return (
      <span className={`absolute bottom-2 left-1/2 flex h-[18px] w-[64px] -translate-x-1/2 items-center justify-around bg-overlay px-1 shadow-[0_2px_8px_rgb(0_0_0/0.2)] ${s.tabBar === "bento" ? "rounded-[7px]" : "rounded-full"}`}>
        <span className={`absolute top-[2px] left-[2px] h-[14px] w-[20px] bg-accent-soft ${s.tabBar === "bento" ? "rounded-[5px]" : "rounded-full"}`} />{dots(0, "relative")}
      </span>
    );
  }
  if (s.tabBar === "cinema" || s.tabBar === "editorial") {
    return (
      <span className={`absolute bottom-2 left-1/2 flex h-[18px] w-[64px] -translate-x-1/2 items-center justify-around border border-border bg-overlay px-1 shadow-md ${s.tabBar === "cinema" ? "rounded-full" : "rounded-[7px]"}`}>
        {dots(0)}
        <span className="absolute bottom-[2px] left-[10px] h-[2px] w-2 rounded-full bg-accent" />
      </span>
    );
  }
  if (s.tabBar === "monolith") {
    return (
      <span className="absolute inset-x-0 bottom-0 flex h-[18px] items-center justify-around border-t border-border bg-surface">
        <span className="absolute top-0 left-[10px] h-[2px] w-4 bg-accent" />
        {dots(0)}
      </span>
    );
  }
  return (
    <span className={`absolute inset-x-0 bottom-0 flex h-[20px] items-center justify-around ${s.tabBar === "m3" ? "bg-surface-tertiary" : "bg-surface-secondary shadow-[inset_0_0.5px_0_var(--separator)]"}`}>
      {s.tabBar === "m3"
        ? [0, 1, 2].map((i) => <span key={i} className={`grid h-[9px] w-[16px] place-items-center rounded-full ${i === 0 ? "bg-accent-soft" : ""}`}><span className={`block size-[6px] rounded-[2px] ${i === 0 ? "bg-accent" : "bg-muted/70"}`} /></span>)
        : dots(0)}
    </span>
  );
}
