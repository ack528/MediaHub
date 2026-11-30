import { LatencyChip } from "../../components/LinkQuality";
import { Avatar, Card, Chip } from "@heroui/react";
import { CircleInfo, Cpu, Database, Display, FileText, Folder, Globe, LayoutCellsLarge, MagicWand, Moon, Picture, Play, Server, Sliders, Speedometer, Sun } from "@gravity-ui/icons";
import { haptic } from "../../lib/bridge";
import { useApp, useUi } from "../../lib/app";
import { PALETTES, styleOf, type PaletteId } from "../../lib/theme";
import { type Tone } from "../../lib/tones";
import { useNav } from "../../lib/nav";
import { ListGroup, ListRow } from "../../components/List";
import { PageHeader } from "../../components/PageHeader";
import { TAB_BAR_SPACE } from "../Home";

export const SECTIONS: Record<string, { title: string; desc: string; icon: typeof Sun; tone: Tone }> = {
  appearance: { title: "外观", desc: "8 套界面风格、主题配色、深色模式、文字大小与底部导航", icon: Sun, tone: "violet" },
  folders: { title: "文件夹列表", desc: "排序、隐藏小文件夹、头像与第二行内容", icon: Folder, tone: "accent" },
  browse: { title: "浏览", desc: "默认排序、网格间距与清晰度、时间线", icon: LayoutCellsLarge, tone: "success" },
  viewer: { title: "图片查看器", desc: "预加载、清晰度、缩放、幻灯片全屏提示", icon: Picture, tone: "warning" },
  image: { title: "图片", desc: "HEIC 显示方式", icon: Display, tone: "cyan" },
  video: { title: "视频播放", desc: "自动播放、循环、倍速、手势、字幕样式", icon: Play, tone: "danger" },
  codec: { title: "编解码器", desc: "硬解 / 软解、缓冲、转码、音轨字幕", icon: Cpu, tone: "accent" },
  enhance: { title: "画质增强(实验)", desc: "补帧、SDR 转 HDR、硬件检测", icon: MagicWand, tone: "pink" },
  network: { title: "网络", desc: "内网直连、连接与读取超时", icon: Globe, tone: "cyan" },
  speedtest: { title: "网络测速", desc: "服务器延迟、下载 / 上传速度", icon: Speedometer, tone: "warning" },
  storage: { title: "存储与缓存", desc: "本地缓存上限与智能分配、清理缓存和记录、恢复默认设置", icon: Database, tone: "success" },
  account: { title: "服务器管理", desc: "已保存的服务器、切换、添加、退出登录", icon: Server, tone: "accent" },
  "server-config": { title: "服务器状态与配置", desc: "运行状态、媒体库、转码与后台参数", icon: Sliders, tone: "violet" },
  log: { title: "日志与诊断", desc: "日志级别、查看、复制、分享给开发者", icon: FileText, tone: "neutral" },
  about: { title: "关于", desc: "版本、检查更新、更新说明", icon: CircleInfo, tone: "accent" },
};

const GROUPS: [string, string[]][] = [
  ["界面与浏览", ["appearance", "folders", "browse", "viewer", "image"]],
  ["播放", ["video", "codec", "enhance"]],
  ["网络与存储", ["network", "speedtest", "storage"]],
  ["服务器与支持", ["account", "server-config", "log", "about"]],
];

/** 设置首页:顶部服务器卡片随 8 套界面风格分化(Bento 仪表盘 / 微信通栏 / Monolith 遥测 / 暖纸藏书票 / 影院聚焦…)。 */
export function SettingsHome() {
  const { session, boot, settings, dark, update } = useApp();
  const ui = useUi();
  const nav = useNav();
  const cur = session.servers.find((s) => s.id === session.activeId);
  const style = styleOf(settings.uiStyle);
  const palName = settings.palette === "dynamic" ? "壁纸取色"
    : settings.palette === "custom" ? "自定义"
    : (PALETTES.find((p) => p.id === (settings.palette as PaletteId))?.name ?? "经典蓝");

  const openAccount = () => nav.push({ name: "settings", params: { section: "account" } });
  const openAppearance = () => nav.push({ name: "settings", params: { section: "appearance" } });

  return (
    <div className="page" style={{ paddingBottom: TAB_BAR_SPACE }}>
      <PageHeader large title="设置" />
      <div className="lg-stack mx-auto flex w-full max-w-2xl flex-col gap-5 pt-2">
        {ui.id === "bento" ? (
          <div className="grid grid-cols-2 gap-2.5 px-4">
            <button type="button" data-press="card" onClick={openAccount}
              className="col-span-2 flex flex-col gap-2.5 rounded-[20px] bg-surface p-4 text-left shadow-surface">
              <span className="flex items-center gap-3">
                <Avatar size="md" className="shrink-0">
                  <Avatar.Fallback className="bg-accent-soft font-semibold text-accent">{(cur?.name ?? "本").slice(0, 1)}</Avatar.Fallback>
                </Avatar>
                <span className="min-w-0 flex-1">
                  <span className="block truncate font-semibold text-foreground">{cur?.name ?? "本地媒体"}</span>
                  <span className="block truncate text-xs text-muted">{session.local ? "本机相册与视频" : cur?.host}</span>
                </span>
                <LatencyChip />
              </span>
              <span className="flex items-center gap-3 text-xs text-muted">
                <span><b className="font-semibold text-foreground tabular-nums">{session.servers.length}</b> 服务器</span>
                <span><b className="font-semibold text-foreground tabular-nums">{session.servers.filter((x) => x.loggedIn).length}</b> 已登录</span>
                <span className="ml-auto font-medium text-accent">切换服务器 ›</span>
              </span>
            </button>
            <button type="button" data-press="card" onClick={openAppearance}
              className="flex flex-col justify-between gap-2 rounded-[18px] bg-surface p-3.5 text-left shadow-surface">
              <span className="flex items-center gap-1.5 text-xs text-muted">
                <span className="size-2.5 rounded-full bg-accent" />当前外观
              </span>
              <span className="truncate text-sm font-semibold text-foreground">{style.name} · {palName}</span>
            </button>
            <button type="button" data-press="card" onClick={() => { haptic(dark ? "ToggleOff" : "ToggleOn"); update({ theme: dark ? "light" : "dark" }); }}
              className="flex flex-col justify-between gap-2 rounded-[18px] bg-surface p-3.5 text-left shadow-surface">
              <span className="flex items-center gap-1.5 text-xs text-muted">
                {dark ? <Moon className="size-3.5" /> : <Sun className="size-3.5" />}快速切换明暗
              </span>
              <span className="truncate text-sm font-semibold text-foreground">{dark ? "当前深色 → 浅色" : "当前浅色 → 深色"}</span>
            </button>
          </div>
        ) : ui.id === "classic" ? (
          <button type="button" data-press="row" onClick={openAccount}
            className="flex w-full items-center gap-3.5 bg-surface px-4 py-4 text-left">
            <span className="grid size-14 shrink-0 place-items-center rounded-[8px] bg-accent-soft text-xl font-semibold text-accent">
              {(cur?.name ?? "本").slice(0, 1)}
            </span>
            <span className="min-w-0 flex-1">
              <span className="block truncate text-lg font-semibold text-foreground">{cur?.name ?? "本地媒体"}</span>
              <span className="mt-0.5 block truncate text-xs text-muted">{session.local ? "本地媒体库" : cur?.host}</span>
            </span>
            <LatencyChip />
            <span className="text-xs text-muted">›</span>
          </button>
        ) : ui.id === "monolith" ? (
          <div className="px-4">
            <button type="button" data-press="card" onClick={openAccount}
              className="dot-grid flex w-full flex-col gap-2.5 rounded-[6px] border border-border bg-surface p-4 text-left">
              <span className="flex items-center justify-between gap-2">
                <span className="font-tech text-[11px] tracking-widest text-muted uppercase">NODE // {session.local ? "LOCAL" : "REMOTE"}</span>
                <LatencyChip />
              </span>
              <span className="text-lg font-bold text-foreground">{cur?.name ?? "本地媒体"}</span>
              <span className="font-tech truncate text-xs text-muted">{session.local ? "DEVICE STORAGE" : cur?.host}</span>
              <span className="flex items-center gap-4 border-t border-separator pt-2 font-tech text-[11px] text-muted">
                <span>SERVERS: {session.servers.length}</span>
                <span>ACTIVE: {session.servers.filter((x) => x.loggedIn).length}</span>
                <span className="ml-auto text-accent">MANAGE →</span>
              </span>
            </button>
          </div>
        ) : ui.id === "editorial" ? (
          <div className="px-4">
            <button type="button" data-press="card" onClick={openAccount}
              className="flex w-full flex-col gap-3 rounded-[14px] border border-border bg-surface p-4 text-left">
              <span className="flex items-center gap-3">
                <span className="grid size-12 shrink-0 place-items-center rounded-full border border-border bg-surface-secondary font-display text-lg font-bold text-accent">
                  {(cur?.name ?? "本").slice(0, 1)}
                </span>
                <span className="min-w-0 flex-1">
                  <span className="font-display block truncate text-[17px] font-bold text-foreground">{cur?.name ?? "本地媒体"}</span>
                  <span className="block truncate text-xs text-muted">{session.local ? "本机照片与视频藏品" : cur?.host}</span>
                </span>
                <LatencyChip />
              </span>
              <span className="flex items-center gap-3 border-t border-separator pt-2.5 text-xs text-muted">
                <span>已保存 {session.servers.length} 台服务器</span>
                <span className="ml-auto text-accent">管理账户 ›</span>
              </span>
            </button>
          </div>
        ) : (
          <div className="px-4">
            <Card className={`rounded-3xl ${ui.id === "cinema" ? "border border-border cinema-ambient" : ""}`}>
              <button type="button" data-press="card" className="flex w-full min-w-0 flex-col gap-3 text-left" onClick={openAccount}>
                <span className="flex min-w-0 items-center gap-3">
                  <Avatar size="lg" className="shrink-0">
                    <Avatar.Fallback className="bg-accent-soft font-semibold text-accent">{(cur?.name ?? "本").slice(0, 1)}</Avatar.Fallback>
                  </Avatar>
                  <span className="min-w-0 flex-1">
                    <span className="block truncate font-semibold">{cur?.name ?? "本地媒体"}</span>
                    <span className="block truncate text-sm text-muted">{session.local ? "这部手机上的照片和视频" : cur?.user ? `@${cur.user}` : cur?.host}</span>
                  </span>
                  <LatencyChip />
                  <Chip size="sm" variant="soft" className="shrink-0" color={session.local ? "default" : session.baseUrl.startsWith("https://") ? "success" : "warning"}>
                    {session.local ? "本地" : session.baseUrl.startsWith("https://") ? "已加密" : "未加密"}
                  </Chip>
                </span>
                {!session.local && <span className="block min-w-0 truncate text-sm">{cur?.host}</span>}
                <span className="flex gap-4 text-sm text-muted">
                  <span><b className="font-semibold text-foreground tabular-nums">{session.servers.length}</b> 个服务器</span>
                  <span><b className="font-semibold text-foreground tabular-nums">{session.servers.filter((x) => x.loggedIn).length}</b> 个已登录</span>
                  <span className="ml-auto text-accent">管理 ›</span>
                </span>
              </button>
            </Card>
          </div>
        )}

        {GROUPS.map(([title, g]) => (
          <ListGroup key={title} title={title}>
            {g.filter((id) => !(session.local && (id === "server-config" || id === "speedtest"))).map((id) => {
              const sec = SECTIONS[id];
              const end = id === "appearance" ? (
                <span className="inline-flex items-center gap-1.5 text-xs">
                  <span className="size-2 rounded-full bg-accent" />
                  <span className="truncate">{style.name} · {palName}</span>
                </span>
              ) : undefined;
              return <ListRow key={id} icon={<sec.icon className="size-[18px]" />} tone={sec.tone} title={sec.title} description={sec.desc} end={end} onPress={() => nav.push({ name: "settings", params: { section: id } })} />;
            })}
          </ListGroup>
        ))}
        <p className={`pb-4 text-center text-xs text-muted ${ui.id === "monolith" ? "font-tech uppercase tracking-wider" : ""}`}>本地浏览 v{boot.version}</p>
      </div>
    </div>
  );
}
