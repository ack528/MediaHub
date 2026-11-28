// 按压反馈:给标了 data-press 的元素在按下时加上 data-pressing(样式见 index.css)。
//
// 为什么不用 CSS 的 :active:Android WebView(Chrome)要先判断这次触摸是不是滚动,:active 要等约 100ms 才加上,
// 抬起就去掉 —— 快速点按(大多数点击只有 50~120ms)基本看不到任何反馈;而刚开始滚动的那一下又会闪一下。
// 做法参考 Material Web 的 md-ripple(TOUCH_DELAY 150ms、MINIMUM_PRESS 225ms)、Framework7 的 activeState
// (延迟一小段再高亮、移动超过 5px 不算点击)和 iOS 列表的高亮:
//  - 手指按下 60ms 后还没开始滑动,才显示按下的样子(滑动列表时不会一闪一闪);
//  - 60ms 内就抬起(快速点按):抬起时补上,至少显示 120ms,保证每一次点击都看得见;
//  - 手指移动超过 8px、页面开始滚动、触摸被系统取消:马上撤掉,不算按下;
//  - 鼠标 / 笔没有延迟。
// 撤掉时的淡出比按下慢(CSS 里按下 60~90ms,松开 200ms 左右),和原生列表的手感一致。

const SHOW_DELAY = 60;
const MIN_SHOW = 120;
const MOVE_CANCEL = 8;

let el: HTMLElement | null = null;
let pointer = -1;
let sx = 0, sy = 0;
let shownAt = 0;
let showTimer = 0;
let hideTimer = 0;

function show(t: HTMLElement) {
  t.setAttribute("data-pressing", "");
  shownAt = performance.now();
}

function hide(t: HTMLElement) { t.removeAttribute("data-pressing"); }

/** 立即撤掉(滑动 / 取消 / 换了一个按下的元素)。 */
function cancel() {
  clearTimeout(showTimer);
  if (el) hide(el);
  el = null; pointer = -1;
}

function release() {
  const t = el;
  clearTimeout(showTimer);
  el = null; pointer = -1;
  if (!t) return;
  if (!t.hasAttribute("data-pressing")) show(t); // 快速点按:抬起时补上
  const left = Math.max(0, MIN_SHOW - (performance.now() - shownAt));
  clearTimeout(hideTimer);
  hideTimer = window.setTimeout(() => hide(t), left);
}

export function installPressFeedback() {
  const opts = { capture: true, passive: true } as const;
  document.addEventListener("pointerdown", (e) => {
    if (!e.isPrimary || (e.pointerType === "mouse" && e.button !== 0)) return;
    // data-press:自己的列表行 / 格子;.button:HeroUI 按钮(它自己的按下状态松手就没了,这里补上最短显示时长)
    const t = (e.target as Element | null)?.closest?.<HTMLElement>("[data-press], .button");
    if (!t || t.matches(":disabled, [aria-disabled='true']")) return;
    cancel();
    el = t; pointer = e.pointerId; sx = e.clientX; sy = e.clientY;
    if (e.pointerType === "touch") showTimer = window.setTimeout(() => { if (el === t) show(t); }, SHOW_DELAY);
    else show(t);
  }, opts);
  document.addEventListener("pointermove", (e) => {
    if (e.pointerId !== pointer || !el) return;
    if (Math.hypot(e.clientX - sx, e.clientY - sy) > MOVE_CANCEL) cancel();
  }, opts);
  document.addEventListener("pointerup", (e) => { if (e.pointerId === pointer) release(); }, opts);
  document.addEventListener("pointercancel", (e) => { if (e.pointerId === pointer) cancel(); }, opts);
  // 页面开始滚动(浏览器接管了这次触摸,会发 pointercancel,但有的版本先发 scroll):也撤掉
  document.addEventListener("scroll", () => { if (el) cancel(); }, opts);
}
