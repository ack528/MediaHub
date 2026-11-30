import { Button, Spinner, toast } from "@heroui/react";
import { LayoutCellsLarge, LayoutColumns, Shuffle } from "@gravity-ui/icons";
import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { api, BridgeError, call, errorText, haptic, on, query } from "../lib/bridge";
import { useShortVideoPreload } from "../lib/preload";
import { useApp, useUi } from "../lib/app";
import { aspectOf, formatDuration, formatShortTime, stripExt } from "../lib/media";
import { useNav } from "../lib/nav";
import type { HistoryResp, Item } from "../lib/types";
import { PageHeader } from "../components/PageHeader";
import { StateView } from "../components/List";
import { MediaTile, Thumb } from "../components/Thumb";
import { Chunk, adaptiveColumns, gridChunk, useChunks, useViewportWidth } from "../components/Windowed";
import { GridSkeleton, MasonrySkeleton } from "../components/Skeleton";
import { heroArgs, prewarmThumb } from "../lib/hero";
import { TAB_BAR_SPACE } from "./Home";

const SLOTS = 12;
function newSeed(cur: number): number {
  const slot = cur <= 0 ? -1 : (cur - 1) % SLOTS;
  let n = Math.floor(Math.random() * (SLOTS - (slot >= 0 ? 1 : 0)));
  if (slot >= 0 && n >= slot) n++;
  return n + 1;
}

const TYPE_TABS = [["0", "全部", "photo,video,gif"], ["1", "图片", "photo,gif"], ["2", "视频", "video"]] as const;
const VIEW_KEY = "lb_random_view_v1";

/** 随机浏览:支持网格 / 瀑布流一键切换并记忆偏好(docs/29)。 */
export function RandomScreen({ label, roots, asTab }: { label: string | null; roots: string | null; asTab?: boolean }) {
  const { settings: s, update } = useApp();
  const ui = useUi();
  const nav = useNav();
  const tab = String(Math.min(2, Math.max(0, s.randomType)));
  const types = TYPE_TABS[Number(tab)][2];
  const seed = s.randomSeed;
  const [masonry, setMasonry] = useState<boolean>(() => {
    try { return localStorage.getItem(VIEW_KEY) === "masonry"; } catch { return false; }
  });
  const [items, setItems] = useState<Item[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const batch = useRef(0);
  const gen = useRef(0);
  const busy = useRef(false);
  const scroller = useRef<HTMLDivElement>(null);
  useShortVideoPreload(scroller, items);
  const bottom = useRef<HTMLDivElement>(null);
  const itemsRef = useRef(items);
  itemsRef.current = items;

  useEffect(() => on("mediaDeleted", (ids: string[]) => { const gone = new Set(ids); setItems((cur) => cur.filter((x) => !gone.has(x.id))); }), []);
  useEffect(() => { if (!seed) update({ randomSeed: newSeed(0) }); }, [seed, update]);

  const more = useCallback(async (replace: boolean) => {
    if (!seed) return;
    if (!replace && busy.current) return;
    const my = replace ? ++gen.current : gen.current;
    busy.current = true;
    setLoading(true); setError(null);
    try {
      const b = replace ? 0 : batch.current;
      const r = await api<HistoryResp>("/api/v1/random" + query({ types, limit: 60, roots, seed, batch: b }));
      if (my !== gen.current) return;
      batch.current = b + 1;
      setItems((cur) => {
        const known = new Set(replace ? [] : cur.map((x) => x.id));
        const fresh = r.items.filter((x) => !known.has(x.id) && known.add(x.id));
        return replace ? fresh : [...cur, ...fresh];
      });
      if (replace) scroller.current?.scrollTo({ top: 0 });
    } catch (e) {
      if (my === gen.current) setError(e instanceof BridgeError && e.http === 404 ? "服务端版本太旧,不支持随机浏览,请更新服务端" : errorText(e));
    } finally {
      if (my === gen.current) { setLoading(false); busy.current = false; }
    }
  }, [types, roots, seed]);

  useEffect(() => { more(true); }, [more]);

  useEffect(() => {
    if (!bottom.current || items.length === 0) return;
    const io = new IntersectionObserver(([e]) => { if (e.isIntersecting) more(false); }, { root: scroller.current, rootMargin: "1200px 0px" });
    io.observe(bottom.current);
    return () => io.disconnect();
  }, [items.length, more]);

  useEffect(() => on("viewerClosed", (d: { origin: string; itemId: string; items: Item[] | null }) => {
    if (d.origin !== "random") return;
    if (d.items && d.items.length > itemsRef.current.length) {
      setItems((cur) => { const known = new Set(cur.map((x) => x.id)); return [...cur, ...d.items!.filter((x) => !known.has(x.id))]; });
      batch.current = Math.max(batch.current, Math.ceil(d.items.length / 60));
    }
  }), []);

  const vw = useViewportWidth();
  const cols = adaptiveColumns(3, vw);
  const chunks = useChunks(items, gridChunk(cols));

  const mCols = vw > 600 ? Math.min(6, Math.max(2, Math.round((2 * vw) / 420))) : 2;
  const masonryCols = useMemo(() => {
    if (!masonry) return [];
    const out: Item[][] = Array.from({ length: mCols }, () => []);
    const h = new Array(mCols).fill(0);
    for (const it of items) {
      let k = 0;
      for (let i = 1; i < mCols; i++) if (h[i] < h[k] - 0.01) k = i;
      out[k].push(it);
      h[k] += 1 / Math.min(2, Math.max(0.5, aspectOf(it))) + 0.18;
    }
    return out;
  }, [items, mCols, masonry]);

  const srcRef = useRef({ types, roots, seed });
  srcRef.current = { types, roots, seed };
  const open = (it: Item) => call("viewer.open", {
    items: itemsRef.current, index: Math.max(0, itemsRef.current.findIndex((x) => x.id === it.id)), ...heroArgs(it.id),
    source: { kind: "random", ...srcRef.current, batch: batch.current },
  }).catch((e) => toast.danger(errorText(e)));

  const toggleMasonry = () => {
    haptic("Segment");
    setMasonry((v) => {
      const next = !v;
      try { localStorage.setItem(VIEW_KEY, next ? "masonry" : "grid"); } catch { /* ignore */ }
      return next;
    });
  };
  const mono = ui.id === "monolith";

  return (
    <div ref={scroller} className="page" style={asTab ? { paddingBottom: TAB_BAR_SPACE } : undefined}>
      <PageHeader
        large={asTab}
        title={label ? `随机浏览 · ${label}` : "随机浏览"}
        subtitle={items.length ? `已加载 ${items.length} 项 · 滑到底自动加载更多` : label ? `从 ${label} 里随机挑选` : "从整个库里随机挑选"}
        onBack={asTab ? undefined : nav.pop}
        actions={
          <div className="flex items-center gap-1">
            <Button isIconOnly variant="ghost" aria-label={masonry ? "切换网格" : "切换瀑布流"} onPress={toggleMasonry}>
              {masonry ? <LayoutCellsLarge className="size-5" /> : <LayoutColumns className="size-5" />}
            </Button>
            <Button variant="secondary" size="sm" onPress={() => { haptic("Click"); update({ randomSeed: newSeed(seed) }); }}>
              <Shuffle className="size-4" />换一批
            </Button>
          </div>
        }
      >
        <div className="flex items-center gap-1.5 px-4 pb-2.5">
          {TYPE_TABS.map(([id, l]) => {
            const onTab = tab === id;
            return (
              <button key={id} type="button" data-press="dim" onClick={() => { haptic("Segment"); update({ randomType: Number(id) }); }}
                className={`px-3.5 py-1 text-xs font-medium transition-colors ${
                  mono
                    ? `font-tech rounded-[4px] border uppercase ${onTab ? "border-foreground bg-foreground text-background" : "border-border bg-surface text-muted"}`
                    : `rounded-full ${onTab ? "bg-accent text-accent-foreground" : "bg-surface-secondary text-muted"}`
                }`}>
                {l}
              </button>
            );
          })}
        </div>
      </PageHeader>
      {items.length === 0 ? (
        (loading || !seed) && !error ? (masonry ? <MasonrySkeleton columns={mCols} /> : <GridSkeleton columns={cols} gap={s.gridSpacing} />)
          : <StateView error={error} onRetry={() => more(true)} empty="没有可显示的文件" />
      ) : masonry ? (
        <>
          <div className="flex items-start gap-1.5 px-1.5 pt-1">
            {masonryCols.map((col, i) => (
              <RandomMasonryColumn key={i} items={col} width={s.gridThumbWidth} showName={s.showVideoName} showDuration={s.showDuration} onOpen={open} />
            ))}
          </div>
          <div ref={bottom} className="grid h-16 place-items-center pb-safe">
            {loading ? <Spinner size="sm" /> : error ? <Button size="sm" variant="tertiary" onPress={() => more(false)}>加载失败,重试</Button> : null}
          </div>
        </>
      ) : (
        <>
          <div className="flex flex-col" style={{ gap: s.gridSpacing }}>
            {chunks.map((c) => {
              const part = items.slice(c.start, c.end);
              return (
                <Chunk key={c.key} ids={part.map((x) => x.id)} className="grid" style={{ gridTemplateColumns: `repeat(${cols}, minmax(0, 1fr))`, gap: s.gridSpacing }}>
                  {part.map((it) => (
                    <MediaTile key={it.id} item={it} width={s.gridThumbWidth} showName={s.showVideoName} showDuration={s.showDuration} className="aspect-square" onOpen={() => open(it)} />
                  ))}
                </Chunk>
              );
            })}
          </div>
          <div ref={bottom} className="grid h-16 place-items-center pb-safe">
            {loading ? <Spinner size="sm" /> : error ? <Button size="sm" variant="tertiary" onPress={() => more(false)}>加载失败,重试</Button> : null}
          </div>
        </>
      )}
    </div>
  );
}

function RandomMasonryColumn({ items, width, showName, showDuration, onOpen }: {
  items: Item[]; width: number; showName: boolean; showDuration: boolean; onOpen: (i: Item) => void;
}) {
  const chunks = useChunks(items, 16);
  return (
    <div className="flex min-w-0 flex-1 flex-col gap-1.5">
      {chunks.map((c) => {
        const part = items.slice(c.start, c.end);
        return (
          <Chunk key={c.key} ids={part.map((x) => x.id)} className="flex flex-col gap-1.5">
            {part.map((it) => {
              const ratio = Math.min(2, Math.max(0.5, aspectOf(it)));
              const badge = it.type === "video"
                ? (showDuration ? formatDuration(it.durationMs) || "视频" : "视频")
                : it.type === "gif" ? "GIF" : formatShortTime(it.takenAt);
              return (
                <button key={it.id} type="button" data-item={it.id} data-hero data-press="card"
                  onClick={() => onOpen(it)} onPointerDown={(e) => prewarmThumb(it, e.currentTarget)} className="block w-full text-left">
                  <div className="feed-card-box cover-rim relative overflow-hidden rounded-xl bg-surface-tertiary" style={{ aspectRatio: String(ratio) }}>
                    <Thumb item={it} width={width} className="absolute inset-0" />
                    {badge && (
                      <span className="pointer-events-none absolute right-1 bottom-1 rounded-full bg-black/55 px-1.5 py-0.5 text-[10px] leading-none text-white tabular-nums">
                        {badge}
                      </span>
                    )}
                  </div>
                  {showName && <p className="truncate px-0.5 pt-0.5 pb-1 text-[11px] leading-tight text-muted">{stripExt(it.name)}</p>}
                </button>
              );
            })}
          </Chunk>
        );
      })}
    </div>
  );
}
