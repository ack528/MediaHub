import { ToggleButton, ToggleButtonGroup } from "@heroui/react";
import { Check } from "@gravity-ui/icons";
import { useEffect, useMemo, useRef, useState, type CSSProperties, type Key } from "react";
import { useApp } from "../../lib/app";
import { haptic } from "../../lib/bridge";
import { ListGroup } from "../../components/List";
import { PALETTES, UI_STYLES, accentOf, applyTheme, buildTheme, contrast, styleOf, themeInput, type PaletteId, type UiStyle } from "../../lib/theme";

/**
 * 设置 → 外观最上面的三块(docs/28 §8):
 *  1. 界面风格:横向滑动的预览卡片,每张用当前配色画一个小手机(顶栏 / 列表或封面 / 底部导航都按那种风格的样子);
 *  2. 主题配色:色块(左上浅色强调色 / 右下深色强调色),壁纸取色(Android 12+)、自定义(色相滑条,拖动实时预览,松手保存);
 *  3. 明暗:颜色主题、深色模式、首页布局三组分段按钮。
 * 改了立刻作用到整个 App(包括已经打开的二级页面)。
 */
export function AppearanceSection() {
  const { settings, update, boot, dark } = useApp();
  const style = styleOf(settings.uiStyle);
  const palette = (settings.palette as PaletteId) || "blue";
  const dyn = boot.dynamicColors ?? null;
  const set = (patch: Record<string, unknown>) => { haptic("Segment"); update(patch); };

  return (
    <>
      <ListGroup title="界面风格" footer={`${style.name}:${style.desc}。参考 ${style.ref}`}>
        <div className="no-scrollbar -mx-1 flex snap-x gap-3 overflow-x-auto px-1 py-1">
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
    list.push({ id: "custom", name: "自定义", bg: palette === "custom" ? half(c.light, c.dark) : RAINBOW, ink: "#fff" });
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

/** 自定义色相:拖动时只在本页实时预览(直接改 CSS 变量),松手才保存,不每一帧都写设置。 */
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

// ------------------------------------------------------------------ 风格预览卡

/** 预览里的"照片":几种柔和的渐变,代替真实封面。 */
const PHOTOS = [
  "linear-gradient(135deg, #f7b267, #f25f5c)", "linear-gradient(135deg, #70c1b3, #247ba0)", "linear-gradient(135deg, #b8b5ff, #7868e6)",
  "linear-gradient(135deg, #ffd166, #06d6a0)", "linear-gradient(135deg, #ef476f, #ffd6e0)", "linear-gradient(135deg, #8ecae6, #219ebc)",
];

function StyleCard({ s, on, onPick }: { s: UiStyle; on: boolean; onPick: () => void }) {
  const { settings, dark, boot } = useApp();
  // 预览用这种风格 + 当前配色算出来的颜色变量:小手机里的 bg-background / bg-surface…… 都解析成那种风格的颜色
  const vars = useMemo(() => buildTheme(themeInput({ ...settings, uiStyle: s.id }, dark, boot.dynamicColors ?? null)).vars as CSSProperties,
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [s.id, settings.palette, settings.customHue, settings.darkTone, dark, boot.dynamicColors]);
  return (
    <button type="button" data-press="card" aria-pressed={on} onClick={onPick} className="flex w-[104px] shrink-0 snap-start flex-col items-center gap-1.5">
      <span className={`relative block rounded-[18px] p-[3px] transition-[box-shadow] duration-200 ${on ? "shadow-[0_0_0_2px_var(--accent)]" : "shadow-[0_0_0_1px_var(--separator)]"}`}>
        <span className="relative block h-[176px] w-[96px] overflow-hidden rounded-[15px]" style={{ ...vars, background: s.list === "card" || s.id === "classic" ? "var(--list-bg)" : "var(--background)" }}>
          <MiniPhone s={s} />
        </span>
        {on && <span className="absolute -top-1 -right-1 grid size-5 place-items-center rounded-full bg-accent text-accent-foreground shadow"><Check className="size-3.5" /></span>}
      </span>
      <span className={`text-xs ${on ? "font-semibold text-foreground" : "text-muted"}`}>{s.name}</span>
    </button>
  );
}

const line = (w: string, cls = "bg-foreground/70", h = "h-[3px]") => <span className={`block ${h} rounded-full ${cls}`} style={{ width: w }} />;

/** 小手机:96 × 176。 */
function MiniPhone({ s }: { s: UiStyle }) {
  const rows = [0, 1, 2, 3];
  return (
    <span className="absolute inset-0 flex flex-col text-left">
      {/* 顶栏 */}
      {s.homeHeader === "search" ? (
        <span className="mx-1.5 mt-3 flex h-4 items-center gap-1 rounded-full bg-default px-1.5">{line("8px", "bg-muted", "h-[4px]")}{line("26px", "bg-muted/60", "h-[2px]")}</span>
      ) : s.homeHeader === "center" ? (
        <span className="block bg-background px-1.5 pt-2.5 pb-1.5">
          <span className="mx-auto mb-1.5 block h-[3px] w-6 rounded-full bg-foreground/80" />
          <span className="block h-3 rounded-[3px] bg-surface" />
        </span>
      ) : (
        <span className="block px-2 pt-3 pb-1.5">{line(s.id === "glass" ? "46px" : "40px", "bg-foreground/85", s.id === "glass" ? "h-[6px]" : "h-[5px]")}</span>
      )}
      {/* 盘符标签 */}
      <span className="flex gap-1.5 px-2 pb-1">{line("12px", "bg-foreground/80", "h-[2px]")}{line("8px", "bg-muted/60", "h-[2px]")}{line("8px", "bg-muted/60", "h-[2px]")}</span>
      {/* 内容 */}
      {s.home === "grid" ? (
        <span className="grid grid-cols-2 gap-1.5 px-2 pt-1">
          {rows.map((i) => (
            <span key={i} className="block">
              <span className="block aspect-square rounded-[6px]" style={{ background: PHOTOS[i] }} />
              <span className="mt-0.5 block">{line("70%", "bg-foreground/60", "h-[2px]")}</span>
            </span>
          ))}
        </span>
      ) : (
        <span className={`mt-0.5 flex flex-col ${s.list === "inset" ? "mx-1.5 overflow-hidden rounded-[9px] bg-surface" : s.list === "segmented" ? "mx-1.5 gap-[1.5px]" : ""}`}>
          {rows.map((i) => (
            <span key={i} className={`flex items-center gap-1.5 px-1.5 py-[5px] ${s.list === "segmented" ? `bg-surface ${i === 0 ? "rounded-t-[8px] rounded-b-[2px]" : i === rows.length - 1 ? "rounded-t-[2px] rounded-b-[8px]" : "rounded-[2px]"}` : ""}`}>
              <span className={`size-[15px] shrink-0 ${s.id === "classic" ? "rounded-[2px]" : s.id === "material" ? "rounded-[5px]" : "rounded-[4px]"}`} style={{ background: PHOTOS[i + 1] }} />
              <span className={`flex min-w-0 flex-1 flex-col gap-[3px] ${i > 0 && (s.list === "inset" || s.list === "plain" || s.list === "card") ? "border-t-[0.5px] border-separator pt-[3px]" : ""}`}>
                {line(`${70 - i * 8}%`, "bg-foreground/70", "h-[2.5px]")}{line("45%", "bg-muted/60", "h-[2px]")}
              </span>
            </span>
          ))}
        </span>
      )}
      {/* 底部导航 */}
      <MiniBar s={s} />
    </span>
  );
}

function MiniBar({ s }: { s: UiStyle }) {
  const dots = (on: number, cls = "") => [0, 1, 2].map((i) => <span key={i} className={`block size-[7px] rounded-[2px] ${i === on ? "bg-accent" : "bg-muted/70"} ${cls}`} />);
  if (s.tabBar === "glass") {
    return (
      <span className="absolute bottom-2 left-1/2 flex h-[18px] w-[58px] -translate-x-1/2 items-center justify-around rounded-full px-1"
        style={{ background: "color-mix(in oklab, var(--surface) 70%, transparent)", boxShadow: "0 2px 8px rgb(0 0 0 / 0.18), inset 0 0 0 0.5px rgb(255 255 255 / 0.6)" }}>
        <span className="absolute top-[2px] left-[3px] h-[14px] w-[18px] rounded-full bg-foreground/10" />{dots(0, "relative")}
      </span>
    );
  }
  if (s.tabBar === "pill") {
    return (
      <span className="absolute bottom-2 left-1/2 flex h-[18px] w-[60px] -translate-x-1/2 items-center justify-around rounded-full bg-overlay px-1 shadow-[0_2px_8px_rgb(0_0_0/0.2)]">
        <span className="absolute top-[2px] left-[2px] h-[14px] w-[19px] rounded-full bg-accent-soft" />{dots(0, "relative")}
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
