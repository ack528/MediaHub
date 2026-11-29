import { useEffect, useState } from "react";
import { api, query } from "../lib/bridge";
import { imageUrl, posterUrl } from "../lib/media";
import type { Dialog, DialogView, HistoryResp, Item } from "../lib/types";

export interface RecentView { dialogId: string; view: DialogView }

const VIDEO_EXT = new Set(["mp4", "m4v", "mov", "mkv", "webm", "avi", "wmv", "flv", "ts", "m2ts", "mts", "3gp", "mpg", "mpeg", "rmvb", "rm"]);

/** 浏览记录里只有条目 id 和文件名:按扩展名猜类型,拼出缩略图地址(和列表里同一个地址,多半已经缓存)。 */
function coverOf(d: Dialog, v: DialogView): string | null {
  if (!v.itemId) return null;
  const name = v.itemName ?? "";
  const ext = name.includes(".") ? name.slice(name.lastIndexOf(".") + 1).toLowerCase() : "jpg";
  const item: Item = { id: v.itemId, dialogId: d.id, name, ext, type: VIDEO_EXT.has(ext) ? "video" : ext === "gif" ? "gif" : "photo", v: d.version };
  return item.type === "video" ? posterUrl(item) : imageUrl(item, 640);
}

/** 上次看到的位置在整个文件夹(按那次的排序和筛选)里是第几项:取 2 项的 around 请求,带 firstRank / total。结果在内存里记住。 */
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
 * 首页最上面的"继续浏览":最近看过的几个文件夹,横向的大封面卡片(封面 = 上次看到的那一张),
 * 下面是名称和"看到第几 / 共几",封面底边一条进度。参考 Jellyfin / Plex 的"继续观看"、Apple 照片的"最近"。
 * 用真实照片做首页的视觉,而不是装饰性的渐变和标签。没有浏览记录时整条不显示。
 */
export function ContinueStrip({ items, dialogs, onOpen }: { items: RecentView[]; dialogs: Map<string, Dialog>; onOpen: (d: Dialog) => void }) {
  const list = items.filter((r) => r.view.itemId && dialogs.has(r.dialogId)).slice(0, 6);
  if (list.length === 0) return null;
  return (
    <section aria-label="继续浏览" className="pt-1 pb-3">
      <h2 className="px-4 pb-2 text-[13px] font-medium text-muted">继续浏览</h2>
      <div className="no-scrollbar flex snap-x snap-mandatory gap-3 overflow-x-auto scroll-px-4 px-4">
        {list.map((r, i) => <Card key={r.dialogId} r={r} d={dialogs.get(r.dialogId)!} order={i} onOpen={onOpen} />)}
      </div>
    </section>
  );
}

function Card({ r, d, order, onOpen }: { r: RecentView; d: Dialog; order: number; onOpen: (d: Dialog) => void }) {
  const cover = coverOf(d, r.view);
  const p = useProgress(d.id, r.view);
  const [loaded, setLoaded] = useState(false);
  return (
    <button type="button" data-press="card" onClick={() => onOpen(d)}
      className="continue-card w-[48vw] max-w-[220px] shrink-0 snap-start text-left" style={{ animationDelay: `${order * 40}ms` }}>
      <div className="continue-cover relative aspect-[4/3] overflow-hidden rounded-xl bg-surface-tertiary">
        {cover && <img src={cover} alt="" loading="lazy" decoding="async" onLoad={() => setLoaded(true)}
          className={`absolute inset-0 size-full object-cover transition-opacity duration-200 ${loaded ? "opacity-100" : "opacity-0"}`} />}
        {p && (
          <span className="absolute inset-x-0 bottom-0 h-[3px] bg-black/25">
            <span className="block h-full bg-accent" style={{ width: `${Math.max(2, Math.min(100, ((p.rank + 1) / p.total) * 100))}%` }} />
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
