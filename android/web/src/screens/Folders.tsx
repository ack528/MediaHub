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

/** 文件夹在列表上的顺序(聊天页里不再使用,但搜索 / 随机按盘符过滤要用)。 */
export let dialogCache: Map<string, Dialog> = new Map();

/** 文件夹列表:一个母文件夹 = 一行。顶部标签按盘符过滤(全部 / C: / D: …),"全部"页最上面是「继续浏览」。 */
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
  const gen = useRef(0);

  const load = useCallback(async () => {
    const my = ++gen.current;
    setLoading(true); setError(null);
    try {
      // 先显示上次缓存的列表,再按页取最新的(每到一页就更新)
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
  // 回到这一页(从文件夹里返回)时刷新"最近浏览"和"继续浏览"
  const [views, setViews] = useState<RecentView[]>([]);
  useEffect(() => {
    if (!active) return;
    call<Record<string, string>>("view.recent").then(setRecent).catch(() => {});
    call<RecentView[]>("view.recentList").then(setViews).catch(() => {});
  }, [active]);

  const labels = useMemo(() => [...new Set(all.map(rootLabel))].filter(Boolean).sort(), [all]);
  useEffect(() => { if (label !== "all" && !labels.includes(label)) setLabel("all"); }, [labels, label]);

  const shown = useMemo(() => {
    let list = label === "all" ? all : all.filter((d) => rootLabel(d) === label);
    if (settings.dialogMinCount > 0) list = list.filter((d) => mediaCount(d) >= settings.dialogMinCount);
    const cmp = (a: string, b: string) => a.localeCompare(b, "zh-CN", { numeric: true, sensitivity: "base" });
    switch (settings.dialogSort) {
      case "name": return [...list].sort((a, b) => cmp(a.title, b.title));
      case "path": return [...list].sort((a, b) => cmp(a.pathDisplay, b.pathDisplay));
      case "count": return [...list].sort((a, b) => mediaCount(b) - mediaCount(a));
      default: return list;
    }
  }, [all, label, settings.dialogMinCount, settings.dialogSort]);

  const chunks = useChunks(shown, 40);
  const roots = label === "all" ? null : [...new Set(all.filter((d) => rootLabel(d) === label).map((d) => d.rootId))].join(",");

  // 左右滑动切换盘符(左滑下一个、右滑上一个):整页都能滑(顶部的标签条除外),明显是横向的滑动才算,不影响上下滚动
  const pageRef = useRef<HTMLDivElement>(null);
  const listRef = useRef<HTMLDivElement>(null);
  const order = useMemo(() => ["all", ...labels], [labels]);
  const orderRef = useRef(order);
  orderRef.current = order;
  const labelRef = useRef(label);
  labelRef.current = label;
  /*
   * 手势:
   *  - 页面声明 touch-action: pan-y,浏览器只接管上下滚动,横向的手指移动完整交给这里;
   *  - 移动 8px 内判定方向:横向比纵向大 10% 就是横滑;判成横向后列表跟手移动(带阻尼,只改 transform,不改透明度、不重绘整页),判成纵向就不再管;
   *  - 抬手:横向超过 max(40px, 屏宽 10%),或者轻快一甩(超过 16px 且速度 > 0.25 px/ms)就切换;不够就弹回;
   *  - 切换是两段连续的动画:旧列表顺着手指的方向从手指位置滑出并淡出(110ms),换成新盘符的列表后,新列表从另一侧滑入(230ms),
   *    换内容那一下发生在完全透明的时候,看不到卡顿;
   *  - 已经是第一个 / 最后一个盘符:跟手的阻尼更大,抬手弹回并轻震提示。
   */
  useEffect(() => {
    const page = pageRef.current, el = listRef.current;
    if (!page || !el) return;
    let x0 = 0, y0 = 0, axis: "" | "x" | "y" = "", track = false, dx = 0, busy = false;
    let samples: { x: number; t: number }[] = [];
    const ease = "cubic-bezier(0.05, 0.7, 0.1, 1)";
    const target = (d: number) => { const o = orderRef.current, j = o.indexOf(labelRef.current) + (d < 0 ? 1 : -1); return o.length >= 2 && j >= 0 && j < o.length ? o[j] : null; };
    // 收尾动画的时长跟着手势走(Telegram 的做法:动画是手势的延续):离终点越近、甩得越快就越短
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
      el.style.transform = `translate3d(${dx * (target(dx) ? 0.5 : 0.18)}px,0,0)`; // 跟手:有下一个盘符时阻尼 0.5,到头了阻尼更大
    };
    const end = () => {
      if (!track) return;
      track = false;
      if (axis !== "x") return;
      const last = samples[samples.length - 1], first = samples[0];
      const v = last && first && last.t > first.t ? (last.x - first.x) / (last.t - first.t) : 0; // px/ms
      const next = target(dx);
      const shown = dx * (next ? 0.5 : 0.18);
      const far = Math.abs(dx) > Math.max(40, (el.clientWidth || 360) * 0.1);
      const go = far || (Math.abs(dx) > 16 && Math.abs(v) > 0.25 && Math.sign(v) === Math.sign(dx));
      if (!go || !next) {
        if (go && !next) haptic("Reject"); // 已经是第一个 / 最后一个
        settle(shown);
        return;
      }
      haptic("Tick");
      commit(next, shown, dx < 0 ? -1 : 1, Math.abs(v));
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

  // ---- 顶栏:大标题跟着内容滚走,滚过之后顶栏里出现小标题和一条细线(iOS / Google 相册的做法)。
  // 用 IntersectionObserver 直接改 DOM 属性,不触发整页重渲染。
  const headerRef = useRef<HTMLElement>(null);
  const bigTitle = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const page = pageRef.current, t = bigTitle.current, h = headerRef.current;
    if (!page || !t || !h) return;
    const io = new IntersectionObserver(([e]) => { if (e.isIntersecting) h.removeAttribute("data-collapsed"); else h.setAttribute("data-collapsed", ""); },
      { root: page, rootMargin: `-${Math.round(h.getBoundingClientRect().height)}px 0px 0px 0px`, threshold: 0 });
    io.observe(t);
    return () => io.disconnect();
  }, [ui.homeHeader]);

  // ---- 下拉刷新(代替以前顶栏的刷新按钮)
  const pull = usePullToRefresh(pageRef, async () => {
    await Promise.all([load(), call<RecentView[]>("view.recentList").then(setViews).catch(() => {})]);
  });

  const skeletonShown = useRef(false);
  const [sortOpen, setSortOpen] = useState(false);
  useBackHandler(sortOpen, () => setSortOpen(false));
  const dialogsById = useMemo(() => new Map(all.map((d) => [d.id, d])), [all]);
  const viewOf = useMemo(() => new Map(views.map((r) => [r.dialogId, r.view])), [views]);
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

  return (
    <div ref={pageRef} className="page bg-list" style={{ paddingBottom: TAB_BAR_SPACE, touchAction: "pan-y" }}>
      {ui.homeHeader === "search" ? (
        // Material(Google 相册 / Gmail / Drive):顶部一条全圆角搜索框代替标题,右边随机 / 排序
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
        // 经典(微信):灰底顶栏,标题居中;下面一条搜索框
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
            <p className="home-bar-title min-w-0 flex-1 truncate px-3 text-[17px] font-semibold text-foreground">本地浏览{offlineTag}</p>
            {shuffleBtn}{sortBtn}
            <Button isIconOnly variant="ghost" aria-label="搜索" onPress={openSearch}>
              <Magnifier className="size-5" />
            </Button>
          </div>
        </header>
      )}

      {ui.homeHeader === "large" && (
        <div ref={bigTitle} className="home-big-title px-4 pt-0.5 pb-2">
          <h1 className="home-big-title-text text-[28px] leading-9 font-semibold tracking-tight text-foreground">本地浏览</h1>
          {/* 只在异常时出现:正常在线什么都不显示(微信、Telegram 的做法) */}
          {offline && (
            <p className="flex items-center gap-1.5 pt-0.5 text-[13px] text-danger">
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

      {labels.length > 1 && (
        <div className="home-tabs sticky z-10 bg-list">
          <DriveTabs items={tabs} value={label} onChange={setLabel} />
        </div>
      )}
      <PullIndicator refEl={pull} />

      <div ref={listRef} className="mx-auto flex min-h-[60vh] w-full max-w-5xl flex-col pt-2">
        {label === "all" && <ContinueStrip items={views} dialogs={dialogsById} onOpen={openDialog} />}
        {shown.length === 0 ? (
          loading && !error ? ((skeletonShown.current = true) && <RowsSkeleton />) : <StateView error={error} empty="没有可显示的文件夹" onRetry={load} />
        ) : (
          // 骨架屏之后才出现的列表淡入;缓存命中直接显示的不淡入
          <div className={skeletonShown.current ? "fade-in-150" : ""}>
            {label === "all" && views.some((r) => r.view.itemId && dialogsById.has(r.dialogId)) && <h2 className="folder-heading px-4 pt-1 pb-1 text-[13px] font-medium text-muted">全部文件夹</h2>}
            {ui.grid ? (
              // 封面网格(相册风格 / 首页布局选了封面网格):一刻相册的相册宫格、Google 相册的收藏
              <div className="flex flex-col gap-[18px] px-4 pt-1 pb-2">
                {chunks.map((c) => {
                  const part = shown.slice(c.start, c.end);
                  return (
                    <Chunk key={c.key} ids={part.map((d) => d.id)} className="grid grid-cols-2 gap-x-3 gap-y-[18px] sm:grid-cols-3 lg:grid-cols-4">
                      {part.map((d) => <FolderCard key={d.id} d={d} view={viewOf.get(d.id)} recent={recent[d.id]} onOpen={() => openDialog(d)} />)}
                    </Chunk>
                  );
                })}
              </div>
            ) : (
              // 列表:简洁 / 经典是通栏行;玻璃放进一张插入式分组卡片;Material 每行一个圆角块(index.css 的 .folder-list)
              <div className="folder-list">
                {chunks.map((c, ci) => {
                  const part = shown.slice(c.start, c.end);
                  return (
                    <Chunk key={c.key} ids={part.map((d) => d.id)} className="folder-chunk grid grid-cols-[minmax(0,1fr)] md:grid-cols-[repeat(2,minmax(0,1fr))] md:gap-x-4">
                      {part.map((d, i) => (
                        <DialogRow key={d.id} d={d} first={ci === 0 && i === 0} last={ci === chunks.length - 1 && i === part.length - 1}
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

/**
 * 服务器真实的连接状态:进入页面时、每 20 秒(页面在前台时)请求一次 /api/v1/server/info。
 * 走和其它请求一样的线路(内网直连 / 原地址、证书指纹、令牌),请求成功 = 在线,连不上 / 超时 = 离线。
 */
function useServerStatus(local: boolean, active: boolean, activeId: string): Status {
  const [status, setStatus] = useState<Status>("checking");
  useEffect(() => { setStatus("checking"); }, [activeId]);
  useEffect(() => {
    if (local || !active) return;
    let alive = true;
    // 服务器回了 HTTP 错误(比如 401)也说明连得上;只有连不上 / 超时才算离线
    const check = () => api("/api/v1/server/info")
      .then(() => alive && setStatus("online"))
      .catch((e: unknown) => alive && setStatus((e as { http?: number })?.http ? "online" : "offline"));
    check();
    const t = setInterval(check, 20000);
    return () => { alive = false; clearInterval(t); };
  }, [local, active, activeId]);
  return status;
}

/** "243 张照片 · 17 个视频":没有浏览记录时的第二行(以前是一屏重复的「暂无浏览记录」)。 */
function composition(d: Dialog): string {
  const c = d.counts;
  const parts = [c?.photo && `${c.photo.toLocaleString()} 张照片`, c?.video && `${c.video.toLocaleString()} 个视频`, c?.gif && `${c.gif.toLocaleString()} 个动图`].filter(Boolean);
  return parts.length ? parts.join(" · ") : `${mediaCount(d).toLocaleString()} 项`;
}

/**
 * 一个文件夹 = 一行(对齐 Telegram 会话行 / Material 双行列表 72dp):
 * 52px 封面(最新一张照片,圆角 10px;没有封面时中性灰底 + 文件夹图标,不再用彩色渐变)、名称、右上时间;
 * 第二行:看过的显示"看到 xxx",没看过的显示照片 / 视频数量;右下:上次离开之后新增了几项才显示强调色角标(像未读数),
 * 看过但没有新增的显示灰色总数。分隔线 0.5px,从文字处开始,第一行不画。
 */
function DialogRow({ d, view, recent, first, last, onOpen }: { d: Dialog; view?: DialogView; recent?: string; first: boolean; last: boolean; onOpen: () => void }) {
  const { settings } = useApp();
  const cover = settings.avatarCover ? dialogCover(d) : undefined;
  const [broken, setBroken] = useState(false);
  const seen = view?.itemName || recent;
  const total = mediaCount(d);
  const fresh = view?.seenTotal && total > view.seenTotal ? total - view.seenTotal : 0;
  const sub = settings.dialogSubtitle === "path" ? d.pathDisplay
    : settings.dialogSubtitle === "none" ? null
    : seen ? `看到 ${seen}` : composition(d);
  return (
    <button type="button" onClick={onOpen} data-press="row" data-first={first || undefined} data-last={last || undefined} className="folder-row flex w-full min-w-0 items-center gap-3 pl-4 text-left">
      <span className="folder-cover relative grid size-[52px] shrink-0 place-items-center overflow-hidden rounded-[10px] bg-default text-muted">
        {cover && !broken
          ? <img src={cover} alt="" loading="lazy" decoding="async" onError={() => setBroken(true)} className="absolute inset-0 size-full object-cover" />
          : FolderIcon(false)}
      </span>
      <span className={`folder-body flex min-h-[72px] min-w-0 flex-1 flex-col justify-center gap-0.5 pr-4 ${first ? "" : "hairline-t"}`}>
        <span className="flex items-baseline gap-2">
          <span className="min-w-0 flex-1 truncate text-base font-medium text-foreground">{d.title}</span>
          <span className="shrink-0 text-xs text-muted tabular-nums">{formatShortTime(d.last?.takenAt)}</span>
        </span>
        <span className="flex items-center gap-2">
          <span className="min-w-0 flex-1 truncate text-sm text-muted">{sub}</span>
          {fresh > 0
            ? <span className="grid h-5 min-w-5 shrink-0 place-items-center rounded-full bg-accent px-1.5 text-[11px] leading-none font-semibold text-accent-foreground tabular-nums" aria-label={`新增 ${fresh} 项`}>{fresh > 999 ? "999+" : fresh}</span>
            : seen && <span className="shrink-0 text-xs text-muted tabular-nums">{total.toLocaleString()}</span>}
        </span>
      </span>
    </button>
  );
}

/**
 * 封面网格里的一个文件夹(相册风格):方形大封面(圆角 16px,最新一张,480px 宽的缩略图)、下面名称 + 第二行;
 * 上次离开之后有新增时封面右上角强调色角标。参考一刻相册的设备相册宫格、Google 相册的收藏、Infuse / Plex 的海报墙。
 */
function FolderCard({ d, view, recent, onOpen }: { d: Dialog; view?: DialogView; recent?: string; onOpen: () => void }) {
  const { settings } = useApp();
  const cover = settings.avatarCover ? dialogCover(d, 480) : undefined;
  const [broken, setBroken] = useState(false);
  const [loaded, setLoaded] = useState(false);
  const seen = view?.itemName || recent;
  const total = mediaCount(d);
  const fresh = view?.seenTotal && total > view.seenTotal ? total - view.seenTotal : 0;
  return (
    <button type="button" onClick={onOpen} data-press="card" className="folder-card min-w-0 text-left">
      <span className="folder-card-cover relative block aspect-square overflow-hidden rounded-2xl bg-surface-tertiary">
        {cover && !broken
          ? <img src={cover} alt="" loading="lazy" decoding="async" onLoad={() => setLoaded(true)} onError={() => setBroken(true)}
              className={`absolute inset-0 size-full object-cover transition-opacity duration-200 ${loaded ? "opacity-100" : "opacity-0"}`} />
          : <span className="absolute inset-0 grid place-items-center text-muted"><span className="block size-10">{FolderIcon(false)}</span></span>}
        {fresh > 0 && (
          <span className="absolute top-2 right-2 grid h-5 min-w-5 place-items-center rounded-full bg-accent px-1.5 text-[11px] leading-none font-semibold text-accent-foreground tabular-nums shadow-sm" aria-label={`新增 ${fresh} 项`}>
            {fresh > 999 ? "999+" : fresh}
          </span>
        )}
      </span>
      <span className="block truncate pt-2 text-[15px] font-medium text-foreground">{d.title}</span>
      <span className="block truncate pt-0.5 text-[13px] text-muted tabular-nums">{seen ? `看到 ${seen}` : composition(d)}</span>
    </button>
  );
}

const SORTS = [["recent", "最近更新"], ["name", "名称"], ["path", "路径"], ["count", "数量"]] as const;
const MIN_COUNTS = [[0, "不隐藏"], [5, "少于 5 个"], [10, "少于 10 个"], [30, "少于 30 个"]] as const; // 和设置里的选项一致(设置里另有"少于 2 个")

/** 排序与筛选(以前要进设置里改):排序方式、隐藏小文件夹。 */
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
