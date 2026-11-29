import { Play } from "@gravity-ui/icons";
import { useEffect, useState } from "react";
import { useUi } from "../lib/app";
import { api, query } from "../lib/bridge";
import { imageUrl, posterUrl } from "../lib/media";
import type { Dialog, DialogView, HistoryResp, Item } from "../lib/types";

export interface RecentView { dialogId: string; view: DialogView }

const VIDEO_EXT = new Set(["mp4", "m4v", "mov", "mkv", "webm", "avi", "wmv", "flv", "ts", "m2ts", "mts", "3gp", "mpg", "mpeg", "rmvb", "rm"]);

function coverOf(d: Dialog, v: DialogView): string | null {
  if (!v.itemId) return null;
  const name = v.itemName ?? "";
  const ext = name.includes(".") ? name.slice(name.lastIndexOf(".") + 1).toLowerCase() : "jpg";
  const item: Item = { id: v.itemId, dialogId: d.id, name, ext, type: VIDEO_EXT.has(ext) ? "video" : ext === "gif" ? "gif" : "photo", v: d.version };
  return item.type === "video" ? posterUrl(item) : imageUrl(item, 640);
}

const progressCache = new Map<string, { rank: number; total: number }>();
function useProgress(dialogId: string, v: DialogView) {
  const key = `${dialogId}|${v.itemId}|${v.sort}|${v.types?.join(",")}`;
  const [p, setP] = useState(() => progressCache.get(key) ?? null);
  useEffect(() => {
    if (!v.itemId || progressCache.has(key)) return;
    let alive = true;
    const asc = v.grid ? v.ascGrid : (v.ascChat ?? v.ascGrid);
    api<HistoryResp>(`/api/v1/dialogs/${dialogId}/history` + query({ sort: v.sort, dir: asc ? "asc" : "desc", types: (v.types?.length ? v.types : ["photo", "video", "gif"]).join(","), limit: 2, around: v.itemId }), { cache: true })
      .then((r) => {
        const i = r.items.findIndex((x) => x.id === v.itemId);
        if (i < 0 || !r.total) return;
        const val = { rank: (r.firstRank ?? 0) + i, total: r.total };
        progressCache.set(key, val);
        if (alive) setP(val);
      })
      .catch(() => {});
    return () => { alive = false; };
  }, [key, dialogId, v]);
  return p;
}

function when(ms?: number): string {
  if (!ms) return "";
  const diff = Date.now() - ms;
  if (diff < 60_000) return "刚刚";
  if (diff < 3_600_000) return `${Math.floor(diff / 60_000)} 分钟前`;
  if (diff < 86_400_000) return `${Math.floor(diff / 3_600_000)} 小时前`;
  if (diff < 2 * 86_400_000) return "昨天";
  if (diff < 7 * 86_400_000) return `${Math.floor(diff / 86_400_000)} 天前`;
  const d = new Date(ms);
  return `${d.getMonth() + 1}月${d.getDate()}日`;
}

/**
 * 首页「继续浏览」:按 8 套界面风格分别采用各自标志性的视觉形态(docs/29):
 *  - hero(cinema):首项 16:9 Spotlight 宽屏焦点横幅 + 其余横向卡片;
 *  - memories(gallery):3:4 竖版「回忆」故事卡片(标题/进度压在底部微渐变上);
 *  - compact(classic):微信/飞书紧凑横向小卡;
 *  - editorial:暖纸 1px 画框卡片 + 衬线标题;
 *  - bento:纯白便当卡片 + 彩色进度条胶囊;
 *  - monolith:1px 锐角线框 + 等宽进度角标;
 *  - glass / tonal:圆角大封面 + 精细内描边。
 */
export function ContinueStrip({ items, dialogs, onOpen }: { items: RecentView[]; dialogs: Map<string, Dialog>; onOpen: (d: Dialog) => void }) {
  const ui = useUi();
  const list = items.filter((r) => r.view.itemId && dialogs.has(r.dialogId)).slice(0, 6);
  if (list.length === 0) return null;

  const headingCls = ui.id === "editorial" ? "font-display px-4 pb-2 text-[13px] text-muted"
    : ui.id === "monolith" ? "font-tech px-4 pb-2 text-[11px] tracking-widest uppercase text-muted"
    : "px-4 pb-2 text-[13px] font-medium text-muted";

  if (ui.continueStyle === "hero") {
    const [lead, ...rest] = list;
    return (
      <section aria-label="继续浏览" className="pt-1 pb-4">
        <h2 className={headingCls}>继续观看</h2>
        <div className="px-4">
          <HeroCard r={lead} d={dialogs.get(lead.dialogId)!} onOpen={onOpen} />
        </div>
        {rest.length > 0 && (
          <div className="no-scrollbar mt-2.5 flex snap-x snap-mandatory gap-2.5 overflow-x-auto scroll-px-4 px-4">
            {rest.map((r, i) => <Card key={r.dialogId} r={r} d={dialogs.get(r.dialogId)!} order={i + 1} variant="compact" onOpen={onOpen} />)}
          </div>
        )}
      </section>
    );
  }

  return (
    <section aria-label="继续浏览" className="pt-1 pb-3">
      <h2 className={headingCls}>{ui.id === "gallery" ? "最近回忆" : ui.id === "monolith" ? "RECENT SESSIONS" : "继续浏览"}</h2>
      <div className="no-scrollbar flex snap-x snap-mandatory gap-3 overflow-x-auto scroll-px-4 px-4">
        {list.map((r, i) => <Card key={r.dialogId} r={r} d={dialogs.get(r.dialogId)!} order={i} variant={ui.continueStyle} onOpen={onOpen} />)}
      </div>
    </section>
  );
}

function HeroCard({ r, d, onOpen }: { r: RecentView; d: Dialog; onOpen: (d: Dialog) => void }) {
  const cover = coverOf(d, r.view);
  const p = useProgress(d.id, r.view);
  const [loaded, setLoaded] = useState(false);
  const pct = p ? Math.max(2, Math.min(100, Math.round(((p.rank + 1) / p.total) * 100))) : 0;
  return (
    <button type="button" data-press="card" onClick={() => onOpen(d)}
      className="continue-card cover-rim relative block aspect-[16/9] w-full overflow-hidden rounded-[20px] bg-surface-tertiary text-left shadow-overlay">
      {cover && <img src={cover} alt="" loading="lazy" decoding="async" onLoad={() => setLoaded(true)}
        className={`absolute inset-0 size-full object-cover transition-opacity duration-200 ${loaded ? "opacity-100" : "opacity-0"}`} />}
      <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-black/85 via-black/25 to-transparent" />
      <div className="absolute inset-x-0 bottom-0 flex items-end justify-between gap-3 p-4">
        <div className="min-w-0 flex-1">
          <span className="inline-block rounded-full bg-white/18 px-2 py-0.5 text-[10px] font-medium text-white backdrop-blur-sm">
            {r.view.savedAt ? `${when(r.view.savedAt)}看过` : "继续浏览"}
          </span>
          <p className="mt-1.5 truncate text-lg leading-tight font-bold text-white">{d.title}</p>
          <p className="mt-0.5 truncate text-xs text-white/75 tabular-nums">
            {p ? `看到第 ${(p.rank + 1).toLocaleString()} / ${p.total.toLocaleString()} 项 (${pct}%)` : r.view.itemName || "上次的位置"}
          </p>
        </div>
        <span className="flex shrink-0 items-center gap-1 rounded-full bg-white px-3.5 py-1.5 text-xs font-semibold text-[#111] shadow">
          <Play className="size-3.5" />继续
        </span>
      </div>
      {p && (
        <span className="absolute inset-x-0 bottom-0 h-[3px] bg-white/20">
          <span className="block h-full bg-accent" style={{ width: `${pct}%` }} />
        </span>
      )}
    </button>
  );
}

function Card({ r, d, order, variant, onOpen }: { r: RecentView; d: Dialog; order: number; variant: string; onOpen: (d: Dialog) => void }) {
  const cover = coverOf(d, r.view);
  const p = useProgress(d.id, r.view);
  const [loaded, setLoaded] = useState(false);
  const pct = p ? Math.max(2, Math.min(100, ((p.rank + 1) / p.total) * 100)) : 0;

  if (variant === "memories") {
    return (
      <button type="button" data-press="card" onClick={() => onOpen(d)}
        className="continue-card cover-rim relative aspect-[3/4] w-[38vw] max-w-[164px] shrink-0 snap-start overflow-hidden rounded-[20px] bg-surface-tertiary text-left"
        style={{ animationDelay: `${order * 40}ms` }}>
        {cover && <img src={cover} alt="" loading="lazy" decoding="async" onLoad={() => setLoaded(true)}
          className={`absolute inset-0 size-full object-cover transition-opacity duration-200 ${loaded ? "opacity-100" : "opacity-0"}`} />}
        <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-black/80 via-black/15 to-transparent" />
        <div className="absolute inset-x-0 bottom-0 p-3">
          <p className="truncate text-[14px] font-semibold text-white">{d.title}</p>
          <p className="mt-0.5 truncate text-[11px] text-white/80 tabular-nums">
            {p ? `${(p.rank + 1).toLocaleString()} / ${p.total.toLocaleString()}` : when(r.view.savedAt) || "继续"}
          </p>
        </div>
        {p && (
          <span className="absolute inset-x-3 top-2.5 h-[2.5px] overflow-hidden rounded-full bg-white/25">
            <span className="block h-full rounded-full bg-white" style={{ width: `${pct}%` }} />
          </span>
        )}
      </button>
    );
  }

  if (variant === "compact") {
    return (
      <button type="button" data-press="card" onClick={() => onOpen(d)}
        className="continue-card flex w-[66vw] max-w-[248px] shrink-0 snap-start items-center gap-2.5 rounded-[8px] bg-surface p-2 text-left shadow-surface"
        style={{ animationDelay: `${order * 35}ms` }}>
        <span className="cover-rim relative size-12 shrink-0 overflow-hidden rounded-[6px] bg-surface-tertiary">
          {cover && <img src={cover} alt="" loading="lazy" decoding="async" onLoad={() => setLoaded(true)}
            className={`absolute inset-0 size-full object-cover transition-opacity duration-200 ${loaded ? "opacity-100" : "opacity-0"}`} />}
        </span>
        <span className="min-w-0 flex-1">
          <span className="block truncate text-[14px] font-medium text-foreground">{d.title}</span>
          <span className="mt-0.5 block truncate text-[11px] text-muted tabular-nums">
            {p ? `${p.rank + 1}/${p.total}` : r.view.itemName || "上次位置"}{r.view.savedAt ? ` · ${when(r.view.savedAt)}` : ""}
          </span>
          {p && (
            <span className="mt-1 block h-[2px] w-full overflow-hidden rounded-full bg-default">
              <span className="block h-full bg-accent" style={{ width: `${pct}%` }} />
            </span>
          )}
        </span>
      </button>
    );
  }

  if (variant === "bento") {
    return (
      <button type="button" data-press="card" onClick={() => onOpen(d)}
        className="continue-card w-[48vw] max-w-[214px] shrink-0 snap-start overflow-hidden rounded-[18px] bg-surface p-1.5 text-left shadow-surface"
        style={{ animationDelay: `${order * 40}ms` }}>
        <div className="cover-rim relative aspect-[16/10] overflow-hidden rounded-[13px] bg-surface-tertiary">
          {cover && <img src={cover} alt="" loading="lazy" decoding="async" onLoad={() => setLoaded(true)}
            className={`absolute inset-0 size-full object-cover transition-opacity duration-200 ${loaded ? "opacity-100" : "opacity-0"}`} />}
        </div>
        <div className="px-1.5 pt-2 pb-1">
          <p className="truncate text-[14px] font-semibold text-foreground">{d.title}</p>
          <p className="mt-0.5 truncate text-[11px] text-muted tabular-nums">
            {p ? `第 ${(p.rank + 1).toLocaleString()} / ${p.total.toLocaleString()} 项` : r.view.itemName || "继续"}
          </p>
          {p && (
            <span className="mt-1.5 block h-1 w-full overflow-hidden rounded-full bg-default">
              <span className="block h-full rounded-full bg-accent" style={{ width: `${pct}%` }} />
            </span>
          )}
        </div>
      </button>
    );
  }

  if (variant === "editorial") {
    return (
      <button type="button" data-press="card" onClick={() => onOpen(d)}
        className="continue-card w-[48vw] max-w-[216px] shrink-0 snap-start rounded-[12px] border border-border bg-surface p-2 text-left"
        style={{ animationDelay: `${order * 40}ms` }}>
        <div className="cover-rim relative aspect-[4/3] overflow-hidden rounded-[8px] bg-surface-tertiary">
          {cover && <img src={cover} alt="" loading="lazy" decoding="async" onLoad={() => setLoaded(true)}
            className={`absolute inset-0 size-full object-cover transition-opacity duration-200 ${loaded ? "opacity-100" : "opacity-0"}`} />}
        </div>
        <p className="font-display truncate pt-2 text-[15px] font-semibold text-foreground">{d.title}</p>
        <p className="truncate pt-0.5 text-[11px] text-muted tabular-nums">
          {p ? `${(p.rank + 1).toLocaleString()} / ${p.total.toLocaleString()}` : r.view.itemName || "上次阅读"}
          {r.view.savedAt ? ` · ${when(r.view.savedAt)}` : ""}
        </p>
        {p && (
          <span className="mt-1.5 block h-[2px] w-full bg-default">
            <span className="block h-full bg-accent" style={{ width: `${pct}%` }} />
          </span>
        )}
      </button>
    );
  }

  if (variant === "monolith") {
    return (
      <button type="button" data-press="card" onClick={() => onOpen(d)}
        className="continue-card w-[46vw] max-w-[208px] shrink-0 snap-start rounded-[6px] border border-border bg-surface p-1.5 text-left"
        style={{ animationDelay: `${order * 40}ms` }}>
        <div className="relative aspect-[4/3] overflow-hidden rounded-[4px] border border-border bg-surface-tertiary">
          {cover && <img src={cover} alt="" loading="lazy" decoding="async" onLoad={() => setLoaded(true)}
            className={`absolute inset-0 size-full object-cover transition-opacity duration-200 ${loaded ? "opacity-100" : "opacity-0"}`} />}
          {p && (
            <span className="font-tech absolute top-1.5 right-1.5 rounded-[3px] bg-black/80 px-1.5 py-0.5 text-[10px] font-semibold text-white tabular-nums">
              {Math.round(pct)}%
            </span>
          )}
        </div>
        <p className="truncate pt-1.5 text-[13px] font-semibold text-foreground">{d.title}</p>
        <p className="font-tech truncate pt-0.5 text-[10px] text-muted uppercase tabular-nums">
          {p ? `${p.rank + 1}/${p.total}` : "RESUME"}{r.view.savedAt ? ` · ${when(r.view.savedAt)}` : ""}
        </p>
      </button>
    );
  }

  return (
    <button type="button" data-press="card" onClick={() => onOpen(d)}
      className="continue-card w-[48vw] max-w-[220px] shrink-0 snap-start text-left" style={{ animationDelay: `${order * 40}ms` }}>
      <div className="continue-cover cover-rim relative aspect-[4/3] overflow-hidden rounded-xl bg-surface-tertiary">
        {cover && <img src={cover} alt="" loading="lazy" decoding="async" onLoad={() => setLoaded(true)}
          className={`absolute inset-0 size-full object-cover transition-opacity duration-200 ${loaded ? "opacity-100" : "opacity-0"}`} />}
        {p && (
          <span className="absolute inset-x-0 bottom-0 h-[3px] bg-black/25">
            <span className="block h-full bg-accent" style={{ width: `${pct}%` }} />
          </span>
        )}
      </div>
      <p className="truncate pt-2 text-[15px] font-medium text-foreground">{d.title}</p>
      <p className="truncate pt-0.5 text-xs text-muted tabular-nums">
        {p ? `看到第 ${(p.rank + 1).toLocaleString()} / ${p.total.toLocaleString()} 项` : r.view.itemName || "上次的位置"}
        {r.view.savedAt ? ` · ${when(r.view.savedAt)}` : ""}
      </p>
    </button>
  );
}
