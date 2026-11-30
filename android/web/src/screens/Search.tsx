import { SearchField, Spinner, toast } from "@heroui/react";
import { ClockArrowRotateLeft, Folder, Magnifier } from "@gravity-ui/icons";
import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { api, call, errorText, haptic, on, peek, query } from "../lib/bridge";
import { useShortVideoPreload } from "../lib/preload";
import { useApp, useUi } from "../lib/app";
import { dialogCover, mediaCount } from "../lib/media";
import { useNav } from "../lib/nav";
import type { Dialog, DialogsResp, HistoryResp, Item } from "../lib/types";
import { PageHeader } from "../components/PageHeader";
import { StateView } from "../components/List";
import { MediaTile } from "../components/Thumb";
import { adaptiveColumns, useViewportWidth } from "../components/Windowed";
import { heroArgs } from "../lib/hero";
import { dialogCache } from "./Folders";

const TYPE_TABS = [["all", "全部", "photo,video,gif"], ["photo", "照片", "photo,gif"], ["video", "视频", "video"]] as const;
const HIST_KEY = "lb_search_history_v1";
const FIRST_DIALOGS = "/api/v1/dialogs" + query({ group: "all", sort: "last", limit: 100 });

function loadHistory(): string[] {
  try {
    const arr = JSON.parse(localStorage.getItem(HIST_KEY) || "[]");
    return Array.isArray(arr) ? arr.filter((x): x is string => typeof x === "string").slice(0, 8) : [];
  } catch { return []; }
}

function saveHistory(list: string[]) {
  try { localStorage.setItem(HIST_KEY, JSON.stringify(list.slice(0, 8))); } catch { /* ignore */ }
}

/**
 * 按文件名与文件夹双维度搜索。
 * 全局搜索同步匹配文件夹名称/路径并持久化最近 8 条搜索词；文件夹内搜索点击直接回跳定位。
 */
export function SearchScreen({ dialogId, dialogTitle }: { dialogId?: string; dialogTitle?: string }) {
  const { settings: s } = useApp();
  const ui = useUi();
  const nav = useNav();
  const [q, setQ] = useState("");
  const [tab, setTab] = useState<string>("all");
  const [items, setItems] = useState<Item[]>([]);
  const [next, setNext] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [searched, setSearched] = useState("");
  const [history, setHistory] = useState<string[]>(() => loadHistory());
  const [cachedDialogs, setCachedDialogs] = useState<Dialog[]>(() => [...dialogCache.values()]);
  const gen = useRef(0);
  const types = TYPE_TABS.find((t) => t[0] === tab)![2];
  const cols = adaptiveColumns(3, useViewportWidth());

  useEffect(() => {
    if (dialogId || cachedDialogs.length > 0) return;
    peek<DialogsResp>(FIRST_DIALOGS).then((r) => {
      if (r?.dialogs?.length) setCachedDialogs(r.dialogs);
    }).catch(() => {});
  }, [dialogId, cachedDialogs.length]);

  const matchedDialogs = useMemo(() => {
    if (dialogId) return [];
    const term = q.trim().toLowerCase();
    if (!term) return [];
    return cachedDialogs.filter((d) => d.title.toLowerCase().includes(term) || d.pathDisplay.toLowerCase().includes(term)).slice(0, 10);
  }, [dialogId, q, cachedDialogs]);

  const pushHistory = useCallback((term: string) => {
    const clean = term.trim();
    if (!clean) return;
    setHistory((cur) => {
      const nextList = [clean, ...cur.filter((x) => x !== clean)].slice(0, 8);
      saveHistory(nextList);
      return nextList;
    });
  }, []);

  const run = useCallback(async (text: string, cursor: string | null) => {
    const my = cursor ? gen.current : ++gen.current;
    if (!text.trim()) { setItems([]); setNext(null); setSearched(""); return; }
    setLoading(true); setError(null);
    try {
      const r = await api<HistoryResp>("/api/v1/search" + query({ q: text.trim(), types, limit: 60, dialog: dialogId, cursor }));
      if (my !== gen.current) return;
      setItems((cur) => (cursor ? [...cur, ...r.items] : r.items));
      setNext(r.nextCursor ?? null);
      setSearched(text.trim());
      if (!cursor && r.items.length > 0) pushHistory(text.trim());
    } catch (e) {
      if (my === gen.current) setError(errorText(e));
    } finally {
      if (my === gen.current) setLoading(false);
    }
  }, [types, dialogId, pushHistory]);

  useEffect(() => {
    const t = setTimeout(() => run(q, null), 320);
    return () => clearTimeout(t);
  }, [q, run]);

  const bottom = useRef<HTMLDivElement>(null);
  const scroller = useRef<HTMLDivElement>(null);
  useShortVideoPreload(scroller, items);
  useEffect(() => {
    if (!next || !bottom.current) return;
    const io = new IntersectionObserver(([e]) => { if (e.isIntersecting && !loading) run(searched, next); }, { root: scroller.current, rootMargin: "1200px 0px" });
    io.observe(bottom.current);
    return () => io.disconnect();
  }, [next, loading, run, searched]);

  const st = useRef({ items, searched, next });
  st.current = { items, searched, next };
  useEffect(() => on("mediaDeleted", (ids: string[]) => { const gone = new Set(ids); setItems((cur) => cur.filter((x) => !gone.has(x.id))); }), []);
  const open = (it: Item) => {
    const { items, searched, next } = st.current;
    call("viewer.open", {
      items, index: Math.max(0, items.findIndex((x) => x.id === it.id)), ...heroArgs(it.id),
      source: { kind: "search", q: searched, types, dialog: dialogId ?? null, cursor: next },
    }).catch((e) => toast.danger(errorText(e)));
  };

  const pick = (it: Item) => {
    if (!dialogId) return open(it);
    call("app.broadcast", { name: "jumpTo", data: { dialogId, itemId: it.id } }).catch(() => {});
    nav.pop();
  };

  const longPress = (it: Item) => {
    if (dialogId) return open(it);
    nav.push({ name: "chat", params: { id: it.dialogId, focus: it.id } });
  };

  const mono = ui.id === "monolith";

  return (
    <div ref={scroller} className="page">
      <PageHeader title={dialogId ? `在「${dialogTitle ?? "文件夹"}」中搜索` : "搜索"} onBack={nav.pop}>
        <div className="px-4 pb-2">
          <SearchField value={q} onChange={setQ} aria-label="搜索文件名" autoFocus>
            <SearchField.Group className={mono ? "!rounded-[6px] !border !border-border" : ""}>
              <SearchField.SearchIcon />
              <SearchField.Input placeholder={dialogId ? "按文件名搜索" : "搜文件名或文件夹"} />
              <SearchField.ClearButton />
            </SearchField.Group>
          </SearchField>
        </div>
        <div className="flex items-center gap-1.5 px-4 pb-2.5">
          {TYPE_TABS.map(([id, label]) => {
            const onTab = tab === id;
            return (
              <button key={id} type="button" data-press="dim" onClick={() => { haptic("Segment"); setTab(id); }}
                className={`px-3 py-1 text-xs font-medium transition-colors ${
                  mono
                    ? `font-tech rounded-[4px] border uppercase ${onTab ? "border-foreground bg-foreground text-background" : "border-border bg-surface text-muted"}`
                    : `rounded-full ${onTab ? "bg-accent text-accent-foreground" : "bg-surface-secondary text-muted"}`
                }`}>
                {label}
              </button>
            );
          })}
        </div>
      </PageHeader>

      {matchedDialogs.length > 0 && (
        <section className="pt-2 pb-1">
          <p className={`px-4 pb-2 text-xs text-muted ${mono ? "font-tech uppercase tracking-wider" : "font-medium"}`}>
            匹配的文件夹 ({matchedDialogs.length})
          </p>
          <div className="no-scrollbar flex gap-2.5 overflow-x-auto px-4 pb-2">
            {matchedDialogs.map((d) => (
              <SearchDialogChip key={d.id} d={d} cover={s.avatarCover ? dialogCover(d) : undefined} mono={mono}
                onOpen={() => { pushHistory(q); nav.push({ name: "chat", params: { id: d.id, title: d.title } }); }} />
            ))}
          </div>
        </section>
      )}

      {!q.trim() && history.length > 0 && (
        <section className="px-4 pt-3 pb-1">
          <div className="flex items-center justify-between pb-2">
            <span className={`flex items-center gap-1.5 text-xs text-muted ${mono ? "font-tech uppercase tracking-wider" : "font-medium"}`}>
              <ClockArrowRotateLeft className="size-3.5" />最近搜索
            </span>
            <button type="button" className="text-xs text-muted active:opacity-60" onClick={() => { setHistory([]); saveHistory([]); }}>
              清空
            </button>
          </div>
          <div className="flex flex-wrap gap-2">
            {history.map((term) => (
              <button key={term} type="button" data-press="dim" onClick={() => setQ(term)}
                className={`bg-surface px-3 py-1.5 text-xs text-foreground shadow-surface ${mono ? "font-tech rounded-[4px] border border-border" : "rounded-full"}`}>
                {term}
              </button>
            ))}
          </div>
        </section>
      )}

      {items.length === 0 ? (
        matchedDialogs.length > 0 && !loading && !error ? (
          <p className="px-4 py-4 text-center text-xs text-muted">
            {searched ? `没有文件名包含「${searched}」的文件` : "正在查找匹配的文件名…"}
          </p>
        ) : (
          <StateView
            loading={loading}
            error={error}
            onRetry={() => run(q, null)}
            icon={<Magnifier className="size-8" />}
            empty={searched ? `没有找到「${searched}」` : dialogId ? "输入文件名,点结果回到文件夹里的那一条(长按直接打开)" : "输入文件名或文件夹名的一部分"}
          />
        )
      ) : (
        <div className="pb-safe">
          <p className={`px-4 py-2 text-xs text-muted ${mono ? "font-tech uppercase" : ""}`}>
            {next ? `已显示 ${items.length} 项` : `共 ${items.length} 项`}
          </p>
          <div className="grid" style={{ gap: s.gridSpacing, gridTemplateColumns: `repeat(${cols}, minmax(0, 1fr))` }}>
            {items.map((it) => (
              <MediaTile key={it.id} item={it} width={s.gridThumbWidth} showName showDuration={s.showDuration} className="aspect-square"
                onOpen={() => pick(it)} onLongPress={() => longPress(it)} />
            ))}
          </div>
          <div ref={bottom} className="grid h-16 place-items-center">{loading && <Spinner size="sm" />}</div>
        </div>
      )}
    </div>
  );
}

function SearchDialogChip({ d, cover, mono, onOpen }: { d: Dialog; cover?: string; mono: boolean; onOpen: () => void }) {
  const [broken, setBroken] = useState(false);
  useEffect(() => { setBroken(false); }, [cover]);
  return (
    <button type="button" data-press="card" onClick={onOpen}
      className={`flex w-44 shrink-0 items-center gap-2.5 bg-surface p-2 text-left shadow-surface ${mono ? "rounded-[6px] border border-border" : "rounded-2xl"}`}>
      <span className={`cover-rim relative grid size-10 shrink-0 place-items-center overflow-hidden bg-default text-muted ${mono ? "rounded-[4px]" : "rounded-xl"}`}>
        {cover && !broken ? <img src={cover} alt="" onError={() => setBroken(true)} className="size-full object-cover" /> : <Folder className="size-4" />}
      </span>
      <span className="min-w-0 flex-1">
        <span className="block truncate text-xs font-semibold text-foreground">{d.title}</span>
        <span className={`block truncate text-[11px] text-muted tabular-nums ${mono ? "font-tech" : ""}`}>{mediaCount(d)} 项</span>
      </span>
    </button>
  );
}
