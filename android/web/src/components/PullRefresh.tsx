import { useEffect, useRef, type RefObject } from "react";
import { haptic } from "../lib/bridge";

/**
 * 下拉刷新(Material 的做法:圆形指示器从顶栏下面掉下来,内容不动)。手机上代替顶栏的"刷新"按钮。
 *  - 只在页面滚到顶、手指明显向下(纵向位移大于横向)时开始;阻力 0.5,最多拉下 110px;
 *  - 拉过 64px 轻震一下(越过阈值),退回去再震一下(取消);松手时过了阈值就刷新,指示器停在 56px 处转圈,刷新完收回;
 *  - 指示器的箭头随拉动转动、透明度随距离出现,让人知道"再拉一点就会刷新"。
 * 返回要放在页面里的指示器元素的 ref(放在顶栏后面、内容前面)。
 */
export function usePullToRefresh(page: RefObject<HTMLElement | null>, onRefresh: () => Promise<unknown>) {
  const ind = useRef<HTMLDivElement>(null);
  const refreshRef = useRef(onRefresh);
  refreshRef.current = onRefresh;

  useEffect(() => {
    const el = page.current;
    if (!el) return;
    const THRESHOLD = 64, MAX = 110, REST = 56;
    let y0 = 0, x0 = 0, pulling = false, armed = false, dist = 0, busy = false, tracking = false;
    const paint = (d: number, spin = false) => {
      const i = ind.current;
      if (!i) return;
      const p = Math.min(1, d / THRESHOLD);
      i.style.transform = `translate(-50%, ${d - 44}px)`;
      i.style.opacity = String(spin ? 1 : Math.min(1, p * 1.4));
      const icon = i.firstElementChild as HTMLElement | null;
      if (icon) {
        icon.style.transform = spin ? "" : `rotate(${p * 270}deg)`;
        icon.classList.toggle("ptr-spin", spin);
        icon.style.strokeDasharray = spin ? "" : `${Math.max(4, p * 44)} 60`;
      }
    };
    const back = () => {
      const i = ind.current;
      if (!i) return;
      i.style.transition = "transform 220ms cubic-bezier(0.3,0,0.8,0.15), opacity 220ms ease-out";
      paint(0);
      i.style.opacity = "0";
      window.setTimeout(() => { if (i) i.style.transition = ""; }, 240);
    };
    const start = (e: TouchEvent) => {
      tracking = e.touches.length === 1 && !busy && el.scrollTop <= 0;
      if (!tracking) return;
      y0 = e.touches[0].clientY; x0 = e.touches[0].clientX; pulling = false; armed = false; dist = 0;
    };
    const move = (e: TouchEvent) => {
      if (!tracking) return;
      const dy = e.touches[0].clientY - y0, dx = e.touches[0].clientX - x0;
      if (!pulling) {
        if (dy < 10 || Math.abs(dx) > dy || el.scrollTop > 0) { if (Math.abs(dx) > 10 || dy < -10) tracking = false; return; }
        pulling = true;
        if (ind.current) ind.current.style.transition = "";
      }
      dist = Math.min(MAX, Math.max(0, (dy - 10) * 0.5));
      const over = dist >= THRESHOLD;
      if (over !== armed) { armed = over; haptic(over ? "Threshold" : "ThresholdOff"); }
      paint(dist);
    };
    const end = async () => {
      if (!tracking) return;
      tracking = false;
      if (!pulling) return;
      pulling = false;
      if (!armed) { back(); return; }
      busy = true;
      const i = ind.current;
      if (i) i.style.transition = "transform 200ms cubic-bezier(0.2,0,0,1)";
      paint(REST, true);
      try { await refreshRef.current(); } catch { /* 页面自己显示错误 */ }
      busy = false;
      back();
    };
    el.addEventListener("touchstart", start, { passive: true });
    el.addEventListener("touchmove", move, { passive: true });
    el.addEventListener("touchend", end, { passive: true });
    el.addEventListener("touchcancel", end, { passive: true });
    return () => {
      el.removeEventListener("touchstart", start); el.removeEventListener("touchmove", move);
      el.removeEventListener("touchend", end); el.removeEventListener("touchcancel", end);
    };
  }, [page]);

  return ind;
}

/** 指示器:白色(深色模式下深灰)圆形底 + 强调色的进度弧,掉下来时弧长随拉动变长,刷新时转圈。 */
export function PullIndicator({ refEl }: { refEl: RefObject<HTMLDivElement | null> }) {
  return (
    <div className="pointer-events-none relative z-10 h-0">
      <div ref={refEl} className="absolute top-0 left-1/2 grid size-9 place-items-center rounded-full bg-overlay shadow-overlay" style={{ transform: "translate(-50%, -44px)", opacity: 0 }}>
        <svg viewBox="0 0 24 24" className="size-5 text-accent" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round">
          <circle cx="12" cy="12" r="7" />
        </svg>
      </div>
    </div>
  );
}
