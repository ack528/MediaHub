import { Button, Sheet, ToggleButton, ToggleButtonGroup } from "@heroui/react";
import { BarsDescendingAlignLeft, Magnifier } from "@gravity-ui/icons";
import { useCallback, useEffect, useMemo, useRef, useState, type Key } from "react";
import { flushSync } from "react-dom";
import { api, call, errorText, haptic, peek, query } from "../lib/bridge";
import { useApp, useUi } from "../lib/app";
import { dialogCover, formatShortTime, mediaCount, rootLabel } from "../lib/media";
import { useBackHandler, useNav, usePageActive } from "../lib/nav";
import type { Dialog, DialogView, DialogsResp } from "../lib/types";
import { StateView } from "../components/List";
import { DriveTabs } from "../components/DriveTabs";
import { PullIndicator, usePullToRefresh } from "../components/PullRefresh";
import { DiceIcon, FolderIcon } from "../components/TabBar";
import { ContinueStrip, type RecentView } from "./ContinueStrip";
import { Chunk, useChunks } from "../components/Windowed";
import { RowsSkeleton } from "../components/Skeleton";
import { TAB_BAR_SPACE } from "./Home";

const FIRST = "/api/v1/dialogs" + query({ group: "all", sort: "last", limit: 100 });

export let dialogCache: Map<string, Dialog> = new Map();

type QuickFilter = "all" | "fresh" | "video";

export function FoldersScreen() {
  const { settings, session } = useApp();
  const ui = useUi();
  const nav = useNav();
  const active = usePageActive();
  const [all, setAll] = useState<Dialog[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [recent, setRecent] = useState<Record<string, string>>({});
  const [label, setLabel] = useState<string>("all");
  const [quickFilter, setQuickFilter] = useState<QuickFilter>("all");
  const gen = useRef(0);

  const load = useCallback(async () => {
    const my = ++gen.current;
    setLoading(true); setError(null);
    try {
      const cached = await peek<DialogsResp>(FIRST).catch(() => null);
      if (cached && my === gen.current) setAll((cur) => (cur.length ? cur : cached.dialogs));
      const acc: Dialog[] = [];
      let cursor: string | null | undefined = null;
      do {
        const r: DialogsResp = await api<DialogsResp>("/api/v1/dialogs" + query({ group: "all", sort: "last", limit: 100, cursor }), { cache: true });
        if (my !== gen.current) return;
        acc.push(...r.dialogs);
        setAll([...acc]);
        cursor = r.nextCursor;
      } while (cursor);
      dialogCache = new Map(acc.map((d) => [d.id, d]));
    } catch (e) {
      if (my === gen.current) setError(errorText(e));
    } finally {
      if (my === gen.current) setLoading(false);
    }
  }, []);

  useEffect(() => { load(); }, [load, session.activeId]);
  const status = useServerStatus(session.local, active, session.activeId);
  const [views, setViews] = useState<RecentView[]>([]);
  useEffect(() => {
    if (!active) return;
    call<Record<string, string>>("view.recent").then(setRecent).catch(() => {});
    call<RecentView[]>("view.recentList").then(setViews).catch(() => {});
  }, [active]);

  const labels = useMemo(() => [...new Set(all.map(rootLabel))].filter(Boolean).sort(), [all]);
  useEffect(() => { if (label !== "all" && !labels.includes(label)) setLabel("all"); }, [labels, label]);

  const viewOf = useMemo(() => new Map(views.map((r) => [r.dialogId, r.view])), [views]);
  const freshCount = useMemo(() => {
    let c = 0;
    for (const d of all) {
      const v = viewOf.get(d.id);
      if (v?.seenTotal && mediaCount(d) > v.seenTotal) c++;
    }
    return c;
  }, [all, viewOf]);

  const stats = useMemo(() => {
    let photos = 0, videos = 0;
    for (const d of all) { photos += (d.counts?.photo ?? 0) + (d.counts?.gif ?? 0); videos += d.counts?.video ?? 0; }
    return { folders: all.length, photos, videos, total: photos + videos };
  }, [all]);

  const shown = useMemo(() => {
    let list = label === "all" ? all : all.filter((d) => rootLabel(d) === label);
    if (settings.dialogMinCount > 0) list = list.filter((d) => mediaCount(d) >= settings.dialogMinCount);
    if (quickFilter === "fresh") list = list.filter((d) => { const v = viewOf.get(d.id); return !!(v?.seenTotal && mediaCount(d) > v.seenTotal); });
    else if (quickFilter === "video") list = list.filter((d) => (d.counts?.video ?? 0) > 0);
    const cmp = (a: string, b: string) => a.localeCompare(b, "zh-CN", { numeric: true, sensitivity: "base" });
    switch (settings.dialogSort) {
      case "name": return [...list].sort((a, b) => cmp(a.title, b.title));
      case "path": return [...list].sort((a, b) => cmp(a.pathDisplay, b.pathDisplay));
      case "count": return [...list].sort((a, b) => mediaCount(b) - mediaCount(a));
      default: return list;
    }
  }, [all, label, settings.dialogMinCount, settings.dialogSort, quickFilter, viewOf]);

  const chunks = useChunks(shown, 40);
  const roots = label === "all" ? null : [...new Set(all.filter((d) => rootLabel(d) === label).map((d) => d.rootId))].join(",");

  const pageRef = useRef<HTMLDivElement>(null);
  const listRef = useRef<HTMLDivElement>(null);
  const order = useMemo(() => ["all", ...labels], [labels]);
  const orderRef = useRef(order);
  orderRef.current = order;
  const labelRef = useRef(label);
  labelRef.current = label;

  useEffect(() => {
    const page = pageRef.current, el = listRef.current;
    if (!page || !el) return;
    let x0 = 0, y0 = 0, axis: "" | "x" | "y" = "", track = false, dx = 0, busy = false;
    let samples: { x: number; t: number }[] = [];
    const ease = "cubic-bezier(0.05, 0.7, 0.1, 1)";
    const target = (d: number) => { const o = orderRef.current, j = o.indexOf(labelRef.current) + (d < 0 ? 1 : -1); return o.length >= 2 && j >= 0 && j < o.length ? o[j] : null; };
    const settle = (from: number) => {
      el.style.transform = ""; el.style.willChange = "";
      if (from) el.animate([{ transform: `translateX(${from}px)` }, { transform: "none" }], { duration: Math.round(Math.min(320, Math.max(150, 120 + Math.abs(from) * 1.2))), easing: ease });
    };
    const commit = (next: string, from: number, dir: number, speed = 0) => {
      busy = true;
      const W = el.clientWidth || 360;
      el.style.transform = "";
      const dist = Math.abs(dir * W * 0.28 - from);
      const outMs = Math.round(Math.min(130, Math.max(60, speed > 0.05 ? dist / speed : 110)));
      const out = el.animate([{ transform: `translateX(${from}px)`, opacity: 1 }, { transform: `translateX(${dir * W * 0.28}px)`, opacity: 0 }],
        { duration: outMs, easing: "cubic-bezier(0.4, 0, 1, 1)", fill: "forwards" });
      out.finished.then(() => {
        flushSync(() => setLabel(next));
        page.scrollTo({ top: 0 });
        out.cancel();
        el.style.willChange = "";
        el.animate([{ transform: `translateX(${-dir * W * 0.2}px)`, opacity: 0 }, { transform: "none", opacity: 1 }], { duration: 230, easing: ease });
        busy = false;
      }).catch(() => { out.cancel(); busy = false; });
    };
    const start = (e: TouchEvent) => {
      const tgt = e.target as Element | null;
      track = e.touches.length === 1 && !busy && !tgt?.closest(".no-scrollbar, [data-no-swipe], input");
      if (!track) return;
      const t = e.touches[0];
      x0 = t.clientX; y0 = t.clientY; axis = ""; dx = 0;
      samples = [{ x: t.clientX, t: e.timeStamp }];
    };
    const move = (e: TouchEvent) => {
      if (!track) return;
      if (e.touches.length !== 1) { track = false; settle(dx * 0.5); return; }
      const t = e.touches[0];
      dx = t.clientX - x0;
      const dy = t.clientY - y0;
      if (!axis) {
        if (Math.abs(dx) < 8 && Math.abs(dy) < 8) return;
        axis = Math.abs(dx) > Math.abs(dy) * 1.1 ? "x" : "y";
        if (axis === "x") el.style.willChange = "transform";
      }
      if (axis !== "x") return;
      samples.push({ x: t.clientX, t: e.timeStamp });
      if (samples.length > 6) samples.shift();
      el.style.transform = `translate3d(${dx * (target(dx) ? 0.5 : 0.18)}px,0,0)`;
    };
    const end = () => {
      if (!track) return;
      track = false;
      if (axis !== "x") return;
      const last = samples[samples.length - 1], first = samples[0];
      const v = last && first && last.t > first.t ? (last.x - first.x) / (last.t - first.t) : 0;
      const next = target(dx);
      const shownDx = dx * (next ? 0.5 : 0.18);
      const far = Math.abs(dx) > Math.max(40, (el.clientWidth || 360) * 0.1);
      const go = far || (Math.abs(dx) > 16 && Math.abs(v) > 0.25 && Math.sign(v) === Math.sign(dx));
      if (!go || !next) {
        if (go && !next) haptic("Reject");
        settle(shownDx);
        return;
      }
      haptic("Tick");
      commit(next, shownDx, dx < 0 ? -1 : 1, Math.abs(v));
    };
    const cancel = () => { if (track && axis === "x") settle(dx * 0.5); track = false; };
    page.addEventListener("touchstart", start, { passive: true });
    page.addEventListener("touchmove", move, { passive: true });
    page.addEventListener("touchend", end, { passive: true });
    page.addEventListener("touchcancel", cancel, { passive: true });
    return () => {
      page.removeEventListener("touchstart", start); page.removeEventListener("touchmove", move);
      page.removeEventListener("touchend", end); page.removeEventListener("touchcancel", cancel);
    };
  }, []);

  const headerRef = useRef<HTMLElement>(null);
  const bigTitle = useRef<HTMLDivElement>(null);
  const hasBigTitle = ui.homeHeader !== "search" && ui.homeHeader !== "center";
  useEffect(() => {
    const page = pageRef.current, t = bigTitle.current, h = headerRef.current;
    if (!page || !t || !h) { h?.removeAttribute("data-collapsed"); return; }
    const io = new IntersectionObserver(([e]) => { if (e.isIntersecting) h.removeAttribute("data-collapsed"); else h.setAttribute("data-collapsed", ""); },
      { root: page, rootMargin: `-${Math.round(h.getBoundingClientRect().height)}px 0px 0px 0px`, threshold: 0 });
    io.observe(t);
    return () => { io.disconnect(); h.removeAttribute("data-collapsed"); };
  }, [ui.id, hasBigTitle]);

  const pull = usePullToRefresh(pageRef, async () => {
    await Promise.all([load(), call<RecentView[]>("view.recentList").then(setViews).catch(() => {})]);
  });

  const skeletonShown = useRef(false);
  const [sortOpen, setSortOpen] = useState(false);
  useBackHandler(sortOpen, () => setSortOpen(false));
  const dialogsById = useMemo(() => new Map(all.map((d) => [d.id, d])), [all]);
  const tabs = useMemo(() => [{ id: "all", label: "全部" }, ...labels.map((l) => ({ id: l, label: l }))], [labels]);
  const offline = !session.local && status === "offline";
  const openSearch = () => nav.push({ name: "search" });
  const shuffleBtn = label !== "all" && (
    <Button isIconOnly variant="ghost" aria-label={`随机浏览 ${label}`} onPress={() => nav.push({ name: "random", params: { label, roots } })}>
      <span className="grid size-5 place-items-center [&>svg]:size-5">{DiceIcon(false)}</span>
    </Button>
  );
  const sortBtn = (
    <Button isIconOnly variant="ghost" aria-label="排序与筛选" onPress={() => setSortOpen(true)}>
      <BarsDescendingAlignLeft className="size-5" />
    </Button>
  );
  const offlineTag = offline && <span className="ml-1.5 text-xs font-medium text-danger">离线</span>;
  const openDialog = (d: Dialog) => nav.push({ name: "chat", params: { id: d.id, title: d.title } });
  const showDriveBadge = label === "all" && labels.length > 1;
  const hasQuickFilter = freshCount > 0 || quickFilter !== "all";

  return (
    <div ref={pageRef} className="page bg-list" style={{ paddingBottom: TAB_BAR_SPACE, touchAction: "pan-y" }}>
      {ui.id === "cinema" && <div aria-hidden className="cinema-ambient pointer-events-none absolute inset-x-0 top-0 z-0 h-72" />}

      {ui.homeHeader === "search" ? (
        <header ref={headerRef} className="home-bar sticky top-0 z-20 bg-list pt-safe">
          <div className="hdr flex items-center px-3">
            <div className="flex h-12 min-w-0 flex-1 items-center rounded-full bg-default pr-1">
              <button type="button" data-press="dim" onClick={openSearch} className="flex h-full min-w-0 flex-1 items-center gap-3 rounded-full pl-4 text-left">
                <Magnifier className="size-5 shrink-0 text-muted" />
                <span className="min-w-0 flex-1 truncate text-[15px] text-muted">搜索文件夹和文件</span>
                {offlineTag}
              </button>
              {shuffleBtn}{sortBtn}
            </div>
          </div>
        </header>
      ) : ui.homeHeader === "center" ? (
        <header ref={headerRef} className="home-bar sticky top-0 z-20 bg-background pt-safe">
          <div className="hdr grid grid-cols-[1fr_auto_1fr] items-center px-2">
            <span className="flex">{shuffleBtn}</span>
            <p className="truncate text-[17px] font-semibold text-foreground">本地浏览{offlineTag}</p>
            <span className="flex justify-self-end">{sortBtn}</span>
          </div>
        </header>
      ) : (
        <header ref={headerRef} className="home-bar sticky top-0 z-20 bg-list pt-safe">
          <div className="hdr flex items-center gap-1 px-2">
            <p className={`home-bar-title min-w-0 flex-1 truncate px-3 text-[17px] font-semibold text-foreground ${ui.id === "editorial" ? "font-display" : ui.id === "monolith" ? "font-tech text-sm uppercase tracking-wider" : ""}`}>
              {ui.id === "monolith" ? "LOCALBROWSE" : "本地浏览"}{offlineTag}
            </p>
            {shuffleBtn}{sortBtn}
            <Button isIconOnly variant="ghost" aria-label="搜索" onPress={openSearch}>
              <Magnifier className="size-5" />
            </Button>
          </div>
        </header>
      )}

      {hasBigTitle && (
        <div ref={bigTitle} className={`home-big-title relative z-10 px-4 pt-0.5 pb-2 ${ui.id === "editorial" ? "border-b border-separator pb-3" : ""}`}>
          {ui.id === "editorial" ? (
            <div className="flex items-end justify-between gap-2">
              <div>
                <p className="text-[11px] tracking-[0.14em] text-muted uppercase">PERSONAL ARCHIVE</p>
                <h1 className="home-big-title-text font-display text-[30px] leading-9 font-bold tracking-tight text-foreground">本地浏览</h1>
              </div>
              {stats.folders > 0 && <span className="pb-1 text-xs text-muted tabular-nums">{stats.folders} 卷 · {stats.total.toLocaleString()} 项</span>}
            </div>
          ) : ui.id === "monolith" ? (
            <div className="dot-grid -mx-4 px-4 pt-1 pb-2.5 border-b border-border">
              <div className="flex items-baseline justify-between gap-2">
                <h1 className="home-big-title-text text-[26px] leading-8 font-bold tracking-tight text-foreground">LOCALBROWSE</h1>
                {stats.folders > 0 && <span className="font-tech text-[11px] text-accent tabular-nums">{stats.folders} DIRS · {stats.total.toLocaleString()}</span>}
              </div>
            </div>
          ) : (
            <h1 className="home-big-title-text text-[28px] leading-9 font-semibold tracking-tight text-foreground">本地浏览</h1>
          )}
          {offline && (
            <p className="flex items-center gap-1.5 pt-1 text-[13px] text-danger">
              <span className="size-1.5 rounded-full bg-danger" />连接不到服务器,显示的是上次的内容
            </p>
          )}
        </div>
      )}

      {ui.homeHeader === "center" && (
        <div className="bg-background px-2 pb-2">
          <button type="button" data-press="dim" onClick={openSearch} className="flex h-9 w-full items-center justify-center gap-1.5 rounded-md bg-surface text-[15px] text-muted">
            <Magnifier className="size-4" />搜索
          </button>
        </div>
      )}

      {/* 轻盈便当(Bento)顶部媒体库三联统计瓷砖:点击可直接按「有更新」或「含视频」筛选 */}
      {ui.id === "bento" && stats.folders > 0 && (
        <div className="relative z-10 mx-auto grid w-full max-w-5xl grid-cols-3 gap-2 px-4 pt-1 pb-2">
          <button type="button" data-press="card" onClick={() => { haptic("Tick"); setQuickFilter("all"); }}
            className="rounded-[16px] bg-surface p-3 text-left shadow-surface transition-all">
            <span className="block text-[11px] text-muted">全部目录</span>
            <span className="mt-1 block text-lg font-bold text-foreground tabular-nums">{stats.folders}</span>
          </button>
          <button type="button" data-press="card" onClick={() => { haptic("Tick"); setQuickFilter(quickFilter === "fresh" ? "all" : "fresh"); }}
            className={`rounded-[16px] bg-surface p-3 text-left shadow-surface transition-all ${quickFilter === "fresh" ? "ring-2 ring-accent" : ""}`}>
            <span className="block text-[11px] text-muted">有更新</span>
            <span className="mt-1 block text-lg font-bold text-accent tabular-nums">{freshCount}</span>
          </button>
          <button type="button" data-press="card" onClick={() => { haptic("Tick"); setQuickFilter(quickFilter === "video" ? "all" : "video"); }}
            className={`rounded-[16px] bg-surface p-3 text-left shadow-surface transition-all ${quickFilter === "video" ? "ring-2 ring-accent" : ""}`}>
            <span className="block text-[11px] text-muted">含视频</span>
            <span className="mt-1 block text-lg font-bold text-foreground tabular-nums">{stats.videos.toLocaleString()}</span>
          </button>
        </div>
      )}

      {labels.length > 1 && (
        <div className="home-tabs sticky z-10 bg-list">
          <DriveTabs items={tabs} value={label} onChange={setLabel} />
        </div>
      )}
      <PullIndicator refEl={pull} />

      <div ref={listRef} className="relative z-10 mx-auto flex min-h-[60vh] w-full max-w-5xl flex-col pt-2">
        {label === "all" && quickFilter === "all" && <ContinueStrip items={views} dialogs={dialogsById} onOpen={openDialog} />}

        {/* 快捷筛选条(非经典 / 非Bento时提供轻量过滤;classic 下仅在已筛选时允许一键清除) */}
        {hasQuickFilter && ((ui.id !== "classic" && ui.id !== "bento") || quickFilter !== "all") && (
          <div className="no-scrollbar flex items-center gap-1.5 overflow-x-auto px-4 pb-2">
            {(ui.id === "classic"
              ? ([["all", `正在筛选「${quickFilter === "fresh" ? "有更新" : "含视频"}」 · 点此显示全部`]] as [QuickFilter, string][])
              : ([["all", "全部"], ...(freshCount > 0 ? [["fresh", `有更新 ${freshCount}`]] : []), ["video", "含视频"]] as [QuickFilter, string][])
            ).map(([k, text]) => {
              const on = quickFilter === k;
              return (
                <button key={k} type="button" data-press="dim" onClick={() => { haptic("Segment"); setQuickFilter(k); }}
                  className={`shrink-0 px-3 py-1 text-xs font-medium transition-colors ${
                    ui.id === "monolith"
                      ? `font-tech rounded-[4px] border uppercase ${on ? "border-foreground bg-foreground text-background" : "border-border bg-surface text-muted"}`
                      : `rounded-full ${on ? "bg-accent text-accent-foreground" : "bg-surface text-muted shadow-surface"}`
                  }`}>
                  {text}
                </button>
              );
            })}
          </div>
        )}

        {shown.length === 0 ? (
          loading && !error ? ((skeletonShown.current = true) && <RowsSkeleton />)
            : <StateView error={error} empty={quickFilter !== "all" ? "当前筛选下没有文件夹" : "没有可显示的文件夹"} onRetry={quickFilter !== "all" ? () => setQuickFilter("all") : load} />
        ) : (
          <div className={skeletonShown.current ? "fade-in-150" : ""}>
            {label === "all" && quickFilter === "all" && views.some((r) => r.view.itemId && dialogsById.has(r.dialogId)) && (
              <h2 className={`folder-heading px-4 pt-1 pb-1.5 ${ui.id === "monolith" ? "font-tech text-[11px] tracking-widest uppercase text-muted" : ui.id === "editorial" ? "font-display text-[13px] text-muted" : "text-[13px] font-medium text-muted"}`}>
                {ui.id === "cinema" ? "全部片库" : ui.id === "monolith" ? "DIRECTORIES" : "全部文件夹"}
              </h2>
            )}
            {ui.grid ? (
              <div className="flex flex-col gap-[16px] px-4 pt-1 pb-2">
                {chunks.map((c) => {
                  const part = shown.slice(c.start, c.end);
                  return (
                    <Chunk key={c.key} ids={part.map((d) => d.id)} className="grid grid-cols-2 gap-x-3 gap-y-4 sm:grid-cols-3 lg:grid-cols-4">
                      {part.map((d) => (
                        <FolderCard key={d.id} d={d} mode={ui.home === "list" ? "grid" : ui.home} driveBadge={showDriveBadge ? rootLabel(d) : undefined}
                          view={viewOf.get(d.id)} recent={recent[d.id]} onOpen={() => openDialog(d)} />
                      ))}
                    </Chunk>
                  );
                })}
              </div>
            ) : (
              <div className="folder-list">
                {chunks.map((c, ci) => {
                  const part = shown.slice(c.start, c.end);
                  return (
                    <Chunk key={c.key} ids={part.map((d) => d.id)} className="folder-chunk grid grid-cols-[minmax(0,1fr)] md:grid-cols-[repeat(2,minmax(0,1fr))] md:gap-x-4">
                      {part.map((d, i) => (
                        <DialogRow key={d.id} d={d} first={ci === 0 && i === 0} last={ci === chunks.length - 1 && i === part.length - 1}
                          driveBadge={showDriveBadge ? rootLabel(d) : undefined}
                          view={viewOf.get(d.id)} recent={recent[d.id]} onOpen={() => openDialog(d)} />
                      ))}
                    </Chunk>
                  );
                })}
              </div>
            )}
          </div>
        )}
        {error && shown.length > 0 && <p className="px-6 pt-3 text-center text-xs text-danger">刷新失败:{error}</p>}
      </div>
      <SortSheet open={sortOpen} onOpenChange={setSortOpen} />
    </div>
  );
}

type Status = "checking" | "online" | "offline";

function useServerStatus(local: boolean, active: boolean, activeId: string): Status {
  const [status, setStatus] = useState<Status>("checking");
  useEffect(() => { setStatus("checking"); }, [activeId]);
  useEffect(() => {
    if (local || !active) return;
    let alive = true;
    const check = () => api("/api/v1/server/info")
      .then(() => alive && setStatus("online"))
      .catch((e: unknown) => alive && setStatus((e as { http?: number })?.http ? "online" : "offline"));
    check();
    const t = setInterval(check, 20000);
    return () => { alive = false; clearInterval(t); };
  }, [local, active, activeId]);
  return status;
}

function composition(d: Dialog): string {
  const c = d.counts;
  const parts = [c?.photo && `${c.photo.toLocaleString()} 张照片`, c?.video && `${c.video.toLocaleString()} 个视频`, c?.gif && `${c.gif.toLocaleString()} 个动图`].filter(Boolean);
  return parts.length ? parts.join(" · ") : `${mediaCount(d).toLocaleString()} 项`;
}

function DialogRow({ d, view, recent, first, last, driveBadge, onOpen }: {
  d: Dialog; view?: DialogView; recent?: string; first: boolean; last: boolean; driveBadge?: string; onOpen: () => void;
}) {
  const { settings } = useApp();
  const ui = useUi();
  const cover = settings.avatarCover ? dialogCover(d) : undefined;
  const [broken, setBroken] = useState(false);
  useEffect(() => { setBroken(false); }, [cover]);
  const seen = view?.itemName || recent;
  const total = mediaCount(d);
  const fresh = view?.seenTotal && total > view.seenTotal ? total - view.seenTotal : 0;
  const sub = settings.dialogSubtitle === "path" ? d.pathDisplay
    : settings.dialogSubtitle === "none" ? null
    : seen ? `看到 ${seen}` : composition(d);
  const mono = ui.id === "monolith";

  return (
    <button type="button" onClick={onOpen} data-press="row" data-first={first || undefined} data-last={last || undefined} className="folder-row flex w-full min-w-0 items-center gap-3 pl-4 text-left">
      <span className="folder-cover cover-rim relative grid size-[52px] shrink-0 place-items-center overflow-hidden rounded-[10px] bg-default text-muted">
        {cover && !broken
          ? <img src={cover} alt="" loading="lazy" decoding="async" onError={() => setBroken(true)} className="absolute inset-0 size-full object-cover" />
          : FolderIcon(false)}
      </span>
      <span className={`folder-body flex min-h-[72px] min-w-0 flex-1 flex-col justify-center gap-0.5 pr-4 ${first ? "" : "hairline-t"}`}>
        <span className="flex items-baseline gap-2">
          <span className="folder-title min-w-0 flex-1 truncate text-base font-medium text-foreground">{d.title}</span>
          {driveBadge && <span className={`shrink-0 px-1.5 py-0.5 text-[10px] leading-none text-muted ${mono ? "font-tech border border-border rounded-[3px]" : "rounded bg-default"}`}>{driveBadge}</span>}
          <span className={`folder-meta shrink-0 text-xs text-muted tabular-nums ${mono ? "font-tech" : ""}`}>{formatShortTime(d.last?.takenAt)}</span>
        </span>
        <span className="flex items-center gap-2">
          <span className={`min-w-0 flex-1 truncate text-sm text-muted ${mono ? "font-tech text-[11px]" : ""}`}>{sub}</span>
          {fresh > 0
            ? <span className={`grid h-5 min-w-5 shrink-0 place-items-center bg-accent px-1.5 text-[11px] leading-none font-semibold text-accent-foreground tabular-nums ${mono ? "font-tech rounded-[3px]" : "rounded-full"}`} aria-label={`新增 ${fresh} 项`}>{fresh > 999 ? "999+" : fresh}</span>
            : seen && <span className={`folder-meta shrink-0 text-xs text-muted tabular-nums ${mono ? "font-tech" : ""}`}>{total.toLocaleString()}</span>}
        </span>
      </span>
    </button>
  );
}

function FolderCard({ d, mode, driveBadge, view, recent, onOpen }: {
  d: Dialog; mode: "grid" | "poster" | "bento" | "gallery"; driveBadge?: string; view?: DialogView; recent?: string; onOpen: () => void;
}) {
  const { settings } = useApp();
  const ui = useUi();
  const cover = settings.avatarCover ? dialogCover(d, 480) : undefined;
  const [broken, setBroken] = useState(false);
  const [loaded, setLoaded] = useState(false);
  useEffect(() => { setBroken(false); setLoaded(false); }, [cover]);
  const seen = view?.itemName || recent;
  const total = mediaCount(d);
  const fresh = view?.seenTotal && total > view.seenTotal ? total - view.seenTotal : 0;

  if (mode === "poster") {
    return (
      <button type="button" onClick={onOpen} data-press="card"
        className="folder-card cover-rim relative block aspect-[3/4] min-w-0 overflow-hidden rounded-[18px] bg-surface-tertiary text-left shadow-overlay">
        {cover && !broken
          ? <img src={cover} alt="" loading="lazy" decoding="async" onLoad={() => setLoaded(true)} onError={() => setBroken(true)}
              className={`absolute inset-0 size-full object-cover transition-opacity duration-200 ${loaded ? "opacity-100" : "opacity-0"}`} />
          : <span className="absolute inset-0 grid place-items-center text-muted"><span className="block size-10">{FolderIcon(false)}</span></span>}
        <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-black/88 via-black/25 to-black/10" />
        <div className="absolute top-2.5 left-2.5 flex items-center gap-1">
          {driveBadge && <span className="rounded-full bg-black/55 px-2 py-0.5 text-[10px] font-medium text-white backdrop-blur-sm">{driveBadge}</span>}
          {d.counts?.video > 0 && <span className="rounded-full bg-black/55 px-2 py-0.5 text-[10px] font-medium text-white/90 tabular-nums backdrop-blur-sm">{d.counts.video} 视频</span>}
        </div>
        {fresh > 0 && (
          <span className="absolute top-2.5 right-2.5 grid h-5 min-w-5 place-items-center rounded-full bg-accent px-1.5 text-[11px] leading-none font-semibold text-accent-foreground tabular-nums shadow-sm">
            +{fresh > 99 ? "99" : fresh}
          </span>
        )}
        <div className="absolute inset-x-0 bottom-0 p-3">
          <p className="truncate text-[15px] leading-snug font-bold text-white">{d.title}</p>
          <p className="mt-0.5 truncate text-[12px] text-white/75 tabular-nums">{seen ? `看到 ${seen}` : composition(d)}</p>
        </div>
      </button>
    );
  }

  if (mode === "gallery") {
    return (
      <button type="button" onClick={onOpen} data-press="card"
        className="folder-card cover-rim relative block aspect-square min-w-0 overflow-hidden rounded-[20px] bg-surface-tertiary text-left">
        {cover && !broken
          ? <img src={cover} alt="" loading="lazy" decoding="async" onLoad={() => setLoaded(true)} onError={() => setBroken(true)}
              className={`absolute inset-0 size-full object-cover transition-opacity duration-200 ${loaded ? "opacity-100" : "opacity-0"}`} />
          : <span className="absolute inset-0 grid place-items-center text-muted"><span className="block size-10">{FolderIcon(false)}</span></span>}
        <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-black/78 via-black/15 to-transparent" />
        {driveBadge && <span className="absolute top-2.5 left-2.5 rounded-full bg-black/45 px-2 py-0.5 text-[10px] font-medium text-white">{driveBadge}</span>}
        {fresh > 0 && (
          <span className="absolute top-2.5 right-2.5 grid h-5 min-w-5 place-items-center rounded-full bg-accent px-1.5 text-[11px] leading-none font-semibold text-accent-foreground tabular-nums shadow-sm">
            {fresh > 999 ? "999+" : fresh}
          </span>
        )}
        <div className="absolute inset-x-0 bottom-0 p-3">
          <p className="truncate text-[15px] font-semibold text-white">{d.title}</p>
          <p className="mt-0.5 truncate text-[12px] text-white/80 tabular-nums">{total.toLocaleString()} 项{seen ? ` · ${seen}` : ""}</p>
        </div>
      </button>
    );
  }

  if (mode === "bento") {
    return (
      <button type="button" onClick={onOpen} data-press="card"
        className="folder-card min-w-0 overflow-hidden rounded-[18px] bg-surface p-2 text-left shadow-surface">
        <span className="cover-rim relative block aspect-[4/3] overflow-hidden rounded-[12px] bg-surface-tertiary">
          {cover && !broken
            ? <img src={cover} alt="" loading="lazy" decoding="async" onLoad={() => setLoaded(true)} onError={() => setBroken(true)}
                className={`absolute inset-0 size-full object-cover transition-opacity duration-200 ${loaded ? "opacity-100" : "opacity-0"}`} />
            : <span className="absolute inset-0 grid place-items-center text-muted"><span className="block size-9">{FolderIcon(false)}</span></span>}
          {fresh > 0 && (
            <span className="absolute top-2 right-2 grid h-5 min-w-5 place-items-center rounded-full bg-accent px-1.5 text-[11px] leading-none font-semibold text-accent-foreground tabular-nums shadow-sm">
              {fresh > 999 ? "999+" : fresh}
            </span>
          )}
        </span>
        <span className="block truncate px-1 pt-2 text-[14px] font-semibold text-foreground">{d.title}</span>
        <span className="mt-1 flex items-center gap-1 px-1 pb-0.5 text-[11px] tabular-nums">
          <span className="rounded-md bg-accent-soft px-1.5 py-0.5 font-medium text-accent">{(d.counts?.photo ?? 0) + (d.counts?.gif ?? 0)} 图</span>
          {(d.counts?.video ?? 0) > 0 && <span className="rounded-md bg-default px-1.5 py-0.5 text-muted">{d.counts.video} 影</span>}
          {driveBadge && <span className="ml-auto text-[10px] text-muted">{driveBadge}</span>}
        </span>
      </button>
    );
  }

  const cardRadius = ui.id === "monolith" ? "rounded-[4px] border border-border"
    : ui.id === "editorial" ? "rounded-[10px] border border-border"
    : ui.id === "classic" ? "rounded-[8px]"
    : "rounded-2xl";
  return (
    <button type="button" onClick={onOpen} data-press="card"
      className={`folder-card min-w-0 text-left ${ui.id === "editorial" ? "rounded-[12px] border border-border bg-surface p-2" : ui.id === "monolith" ? "rounded-[6px] border border-border bg-surface p-1.5" : ""}`}>
      <span className={`folder-card-cover cover-rim relative block aspect-square overflow-hidden bg-surface-tertiary ${cardRadius}`}>
        {cover && !broken
          ? <img src={cover} alt="" loading="lazy" decoding="async" onLoad={() => setLoaded(true)} onError={() => setBroken(true)}
              className={`absolute inset-0 size-full object-cover transition-opacity duration-200 ${loaded ? "opacity-100" : "opacity-0"}`} />
          : <span className="absolute inset-0 grid place-items-center text-muted"><span className="block size-10">{FolderIcon(false)}</span></span>}
        {fresh > 0 && (
          <span className={`absolute top-2 right-2 grid h-5 min-w-5 place-items-center bg-accent px-1.5 text-[11px] leading-none font-semibold text-accent-foreground tabular-nums shadow-sm ${ui.id === "monolith" ? "font-tech rounded-[3px]" : "rounded-full"}`}>
            {fresh > 999 ? "999+" : fresh}
          </span>
        )}
      </span>
      <span className={`block truncate pt-2 text-[15px] font-medium text-foreground ${ui.id === "editorial" ? "font-display font-semibold" : ""}`}>{d.title}</span>
      <span className={`block truncate pt-0.5 text-[13px] text-muted tabular-nums ${ui.id === "monolith" ? "font-tech text-[11px]" : ""}`}>
        {seen ? `看到 ${seen}` : composition(d)}
      </span>
    </button>
  );
}

const SORTS = [["recent", "最近更新"], ["name", "名称"], ["path", "路径"], ["count", "数量"]] as const;
const MIN_COUNTS = [[0, "不隐藏"], [5, "少于 5 个"], [10, "少于 10 个"], [30, "少于 30 个"]] as const;

function SortSheet({ open, onOpenChange }: { open: boolean; onOpenChange: (v: boolean) => void }) {
  const { settings, update } = useApp();
  const single = (k: Set<Key>) => [...k][0];
  return (
    <Sheet isOpen={open} onOpenChange={onOpenChange}>
      <Sheet.Backdrop>
        <Sheet.Content className="mx-auto max-w-lg">
          <Sheet.Dialog>
            <Sheet.Handle />
            <Sheet.Header><Sheet.Heading>排序与筛选</Sheet.Heading></Sheet.Header>
            <Sheet.Body className="flex flex-col gap-5 pb-safe">
              <div className="flex flex-col gap-2">
                <span className="text-xs font-medium text-muted">排序</span>
                <ToggleButtonGroup fullWidth selectionMode="single" disallowEmptySelection selectedKeys={new Set([settings.dialogSort])}
                  onSelectionChange={(k) => { haptic("Segment"); update({ dialogSort: String(single(k)) as typeof settings.dialogSort }); }}>
                  {SORTS.map(([k, l], i) => <ToggleButton key={k} id={k}>{i > 0 && <ToggleButtonGroup.Separator />}{l}</ToggleButton>)}
                </ToggleButtonGroup>
              </div>
              <div className="flex flex-col gap-2">
                <span className="text-xs font-medium text-muted">隐藏小文件夹</span>
                <ToggleButtonGroup fullWidth selectionMode="single" disallowEmptySelection selectedKeys={new Set([String(MIN_COUNTS.some(([n]) => n === settings.dialogMinCount) ? settings.dialogMinCount : 0)])}
                  onSelectionChange={(k) => { haptic("Segment"); update({ dialogMinCount: Number(single(k)) }); }}>
                  {MIN_COUNTS.map(([n, l], i) => <ToggleButton key={n} id={String(n)}>{i > 0 && <ToggleButtonGroup.Separator />}{l}</ToggleButton>)}
                </ToggleButtonGroup>
              </div>
            </Sheet.Body>
          </Sheet.Dialog>
        </Sheet.Content>
      </Sheet.Backdrop>
    </Sheet>
  );
}
