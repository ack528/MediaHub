// 全局状态:启动信息、登录状态、设置、服务端能力、安全区、主题
import { createContext, useCallback, useContext, useEffect, useLayoutEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { call, inApp, on } from "./bridge";
import { setMediaEnv } from "./media";
import { applyTheme, buildTheme, styleOf, themeInput, viewerAccent, type UiStyle } from "./theme";
import type { BootInfo, Insets, ServerCaps, SessionState, Settings } from "./types";

interface AppState {
  boot: BootInfo;
  session: SessionState;
  settings: Settings;
  caps: ServerCaps;
  dark: boolean;
  route: string;
  notice: string;
  /** 合并修改设置(立即生效,原生负责保存)。 */
  update: (patch: Partial<Settings>) => void;
  setSettings: (s: Settings) => void;
  refreshCaps: () => void;
}

const Ctx = createContext<AppState | null>(null);

export function useApp(): AppState {
  const v = useContext(Ctx);
  if (!v) throw new Error("useApp outside provider");
  return v;
}

export function useSettings(): [Settings, (patch: Partial<Settings>) => void] {
  const a = useApp();
  return [a.settings, a.update];
}

/** 当前的界面风格;grid = 首页文件夹用卡片/网格排布(风格默认,或者「首页布局」单独指定)。 */
export function useUi(): UiStyle & { grid: boolean } {
  const { settings } = useApp();
  const st = styleOf(settings.uiStyle);
  const grid = settings.homeLayout === "grid" || (settings.homeLayout !== "list" && st.home !== "list");
  return useMemo(() => ({ ...st, grid }), [st, grid]);
}

function applyInsets(i: Insets | null) {
  if (!i) return;
  const r = document.documentElement.style;
  r.setProperty("--sat", `${i.top}px`);
  r.setProperty("--sab", `${i.bottom}px`);
  r.setProperty("--sal", `${i.left}px`);
  r.setProperty("--sar", `${i.right}px`);
}

export function AppProvider({ boot, children }: { boot: BootInfo; children: ReactNode }) {
  const [session, setSession] = useState(boot.session);
  const [settings, setSettings] = useState(boot.settings);
  const [caps, setCaps] = useState(boot.caps);
  const [route, setRoute] = useState(boot.route);
  const [notice, setNotice] = useState(boot.notice);
  const [systemDark, setSystemDark] = useState(() => window.matchMedia?.("(prefers-color-scheme: dark)").matches ?? boot.systemDark);
  const settingsRef = useRef(settings);
  settingsRef.current = settings;

  useEffect(() => {
    applyInsets(boot.insets);
    const offs = [
      on("session", (s: SessionState) => setSession(s)),
      on("settings", (s: Settings) => setSettings(s)),
      on("route", (r: string) => setRoute(r)),
      on("notice", (n: string) => setNotice(n)),
      on("insets", (i: Insets) => applyInsets(i)),
    ];
    const mq = window.matchMedia?.("(prefers-color-scheme: dark)");
    const onMq = (e: MediaQueryListEvent) => setSystemDark(e.matches);
    mq?.addEventListener("change", onMq);
    return () => { offs.forEach((o) => o()); mq?.removeEventListener("change", onMq); };
  }, [boot.insets]);

  const refreshCaps = useCallback(() => {
    if (!session.loggedIn || session.local) return;
    call<ServerCaps>("caps").then(setCaps).catch(() => {});
  }, [session.loggedIn, session.local]);

  // 登录 / 切换服务器后重新取服务端能力(缩略图是否用 WebP 等)
  useEffect(() => { refreshCaps(); }, [session.activeId, session.baseUrl, refreshCaps]);

  useEffect(() => {
    setMediaEnv({ caps, local: session.local, renderHeic: settings.heicMode !== "native", mock: !inApp });
  }, [caps, session.local, settings.heicMode]);

  const dark = settings.theme === "dark" || (settings.theme === "system" && systemDark);
  // 第一帧之前套上(避免先画默认配色再跳)
  useLayoutEffect(() => {
    const el = document.documentElement;
    el.classList.toggle("dark", dark);
    el.classList.toggle("light", !dark);
    el.dataset.theme = dark ? "dark" : "light";
    if (inApp) call("app.bars", { light: !dark }).catch(() => {});
  }, [dark]);

  // 界面风格 + 主题配色:算出全部颜色变量写到 <html> 上;再把浅色 / 深色两套页面底色和查看器的强调色告诉原生
  // (冷启动的窗口底色、查看器关闭时露出来的底色、查看器里的进度条 / 开关),见 docs/28
  const dyn = boot.dynamicColors ?? null;
  const themeKey = [settings.uiStyle, settings.palette, settings.customHue, settings.darkTone].join("|");
  useLayoutEffect(() => {
    applyTheme(themeInput(settings, dark, dyn));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [themeKey, dark, dyn]);
  useEffect(() => {
    if (!inApp) return;
    const light = buildTheme(themeInput(settings, false, dyn)), night = buildTheme(themeInput(settings, true, dyn));
    call("app.theme", { light: light.background, dark: night.background, accent: viewerAccent(night.accent) }).catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [themeKey, dyn]);

  // 设置里关掉动画:网页里的装饰动画(入场、按压缩放)一起关掉(见 index.css 的 .motion-off)
  useEffect(() => { document.documentElement.classList.toggle("motion-off", settings.motion === "off"); }, [settings.motion]);

  const update = useCallback((patch: Partial<Settings>) => {
    setSettings((s) => ({ ...s, ...patch }) as Settings);
    call<Settings>("settings.update", { patch }).then(setSettings).catch(() => {});
  }, []);

  // 浏览器预览(不在 App 里):控制台可以直接 __update({ uiStyle: "glass" }) 切换设置,方便对比各种风格
  useEffect(() => { if (!inApp) (window as unknown as { __update?: typeof update }).__update = update; }, [update]);

  const value = useMemo<AppState>(
    () => ({ boot, session, settings, caps, dark, route, notice, update, setSettings, refreshCaps }),
    [boot, session, settings, caps, dark, route, notice, update, refreshCaps],
  );
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
}
