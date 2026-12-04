# 30 · 参照 ColdP/HyperChanger 的原生 Jetpack Compose UI 与动效全面重构设计（LocalBrowse 7.0.0）

> 对应版本：LocalBrowse 7.0.0 / 7.1.0（`versionCode = 108`）  
> 核心参考：[ColdP/HyperChanger](https://github.com/ColdP/HyperChanger)  
> 设计目标：彻底移除旧版 WebView 前端（`android/web`、`assets/web`）、多 Activity 壳（`TgActivity`/`WebPageActivity`）、`ui.tg` 及全部 `androidx.compose.material3` 依赖，用 **单 Activity（`MainActivity : ComponentActivity()`）+ 100% 原生 Jetpack Compose + MIUIX 0.9.5-rc03 + Kyant0 Backdrop 2.0.1 + Kyant0 Shapes 1.2.0** 重写全套 UI 与查看器/播放器控件。

---

## 1. 对 ColdP/HyperChanger 的核心架构与动效研读结论

通过深度研读 `ColdP/HyperChanger` 源码，其流畅度与高级质感并非依赖复杂静态贴图，而是由以下 6 项核心工程实践共同构成：

1. **100% 原生 Jetpack Compose 单 Activity 栈内动画体系**：所有 Tab 切换与子页堆栈在同一 Compose 树内完成，彻底消除 WebView 桥接延迟与多 Activity 交接白闪。
2. **MIUIX 0.9.5（HyperOS 4）与 ColorOS 连续曲率双风格**：
   - `Hyper` 风格使用 MIUIX 原生 `TopAppBar` / `SmallTopAppBar`、`Card`、`ArrowPreference`、`SwitchPreference`；
   - `Color` 风格使用 `SquircleShape(22.5.dp)` 连续曲率分组卡片、细分隔线动态裁剪与轻压反馈。
3. **双玻璃材质引擎（`Glass` vs `HyperOS Glass`）**：
   - `Glass`：基于 `io.github.kyant0:backdrop:2.0.1` 的实时 GPU 折射管线（`vibrancy()` + `blur()` + `lens(depthEffect = true, chromaticAberration = true)`），Android 13 以下自动退回半透明圆角表面；
   - `HyperOS Glass`：基于 `miuix-glass-android` 原生 `glassPanel` + `translucentHyperGlass(blurScale = 0.5f, opacityScale = 0.5f)` 柔光玻璃面板。
   - **RenderNode 零环路规范**：页面内容容器挂载 `layerBackdrop` / `miuixLayerBackdrop`，顶栏、玻璃圆钮、底部导航栏及搜索浮层严格置于兄弟节点，绝不自采样触发渲染死锁。
4. **物理动效参数**：
   - **一镜到底无缝动画（`SeamlessPageFrame`）**：打开弹簧 `dampingRatio = 0.94f, stiffness = 340f`，关闭弹簧 `dampingRatio = 0.96f, stiffness = 390f`，位置阈值 `0.0002f`。支持源卡片到屏幕圆角实时插值、飞行中段 3D 倾角（`tiltX 4.5° / tiltY 6.5°`）、细节层与录制源层交叉高斯模糊（`14dp / 6dp`）、底层页面联动缩放至 `0.91f` + `26dp` 圆角 + `18dp` 模糊，且全程可随时打断并继承实时速度。
   - **3D 动量预测性返回（`rememberMomentumPredictiveBack` + `momentumBackTransform`）**：跟手拖动时 `scale = 1 - p * 0.12f`、`rotationY = dir * p * 7.5f`、`rotationX = -followNormY * 4.5f`、`cameraDistance = 22f`，取消后按 `dampingRatio = 0.88f, stiffness = 360f` 弹性恢复。
   - **渐进式毛玻璃顶栏（`ProgressiveTopBarMaterial`）**：使用 `progressiveTextureBlur(radius = 3.6f, fadeStart = 0.60f)` 与 `0.94 -> 0` 竖向表面渐变，随 `collapsedFraction` 平滑显隐；`46.dp` 玻璃返回/操作圆钮集成 `DampedDragAnimation`（按压 `1.08f`）与 `InteractiveHighlight` 镜面高光。
5. **底栏搜索浮层形变（`HyperBottomBar` + `HomeSearchOverlay`）**：在首页「文件夹」标签页，底栏平滑左移让位（`480ms FastOutSlowInEasing`）并在右侧滑出独立圆形玻璃搜索钮；点击触发 `HomeSearchOverlay` 后底栏下沉并模糊 `10.dp`，顶部通过 `BlendMode.DstIn` 渐隐遮罩实现结果卡片穿过玻璃搜索条的自然观感，右下角关闭钮沿弧线平滑飞向设备同心圆角位。
6. **主题与 Monet 取色体系**：内置 10 套莫兰迪预设种子色、系统默认与自定义 RGB/HEX 实时预览色，结合 MIUIX `ThemeController` 的 9 种 `ThemePaletteStyle` 与 `2021 Material 3 / 2025 Expressive` 双规范。
7. **AGSL 流光网格背景（`AboutMeshBackground`）**：在 Android 13+ 使用 4 点 Perlin 噪点动态 `RuntimeShader`，随当前主题主色做 `tween(600)` 渐变，用于登录引导页顶部品牌区与「关于」页头图。

---

## 2. LocalBrowse 7.0.0 代码落地映射

| 模块 | 新增 / 修改文件 | 职责说明 |
| --- | --- | --- |
| 构建与设置数据 | `android/app/build.gradle.kts`、`proguard-rules.pro`、`data/Settings.kt` | 接入 MIUIX `0.9.5-rc03` 6 模块，移除 WebView 打包依赖，扩展 12 个 HyperChanger 外观/动效字段，升级为 `7.0.0` |
| 主题与色彩引擎 | `ui/hyper/HyperTheme.kt` | `HyperTheme`、`ThemeController`、10 莫兰迪预设、9 种 Monet 调色盘、同步 `LocalTg` 与 `ThemeColors` |
| 一镜到底与动量返回 | `ui/hyper/HyperMotion.kt` | `SeamlessCard`、`SeamlessOrigin`、`SeamlessPageFrame`、`SeamlessPredictiveBack`、`rememberMomentumPredictiveBack` |
| 顶栏与设置控件 | `ui/hyper/HyperChrome.kt` | `HyperPage`、`ProgressiveTopBarMaterial`、`GlassToolbarIconButton`、`GlassBackButton`、`HyperGroup`、`HyperArrowRow`、`HyperSwitchRow`、`HyperSliderRow`、`HyperDropdownRow` |
| 玻璃弹窗与流光背景 | `ui/hyper/HyperGlassOverlays.kt` | `HyperGlassBottomSheet`、`HyperGlassDialog`、`AboutMeshBackground` |
| 5 套底部导航与搜索浮层 | `ui/hyper/HyperBottomBar.kt`、`HomeSearchOverlay.kt` | 5 套导航样式 + 3 种标签模式 + 独立玻璃搜索钮与形变浮层 |
| 核心媒体浏览页面 | `ui/hyper/HyperMediaTile.kt`、`OnboardingScreen.kt`、`FoldersScreen.kt`、`FolderDetailScreen.kt`、`RandomScreen.kt`、`SearchScreen.kt` | 100% 原生 Compose 业务页面，直接连接 `AppContainer`、`Api`、`ViewStateStore` 与 `ViewerNavHost` |
| 完整设置体系 | `ui/hyper/SettingsScreens.kt`、`SettingsSubPages.kt`、`SettingsSystemPages.kt` | 设置首页、外观与主题配色页，以及文件夹/浏览/查看器/图片/视频/编解码/画质增强/网络/测速/存储/服务器管理/远程配置/日志/关于全套 14+ 子页 |
| 主入口与 Activity 接入 | `ui/hyper/HyperApp.kt`、`MainActivity.kt` | 单 Activity 主入口壳、`pageStack` 一镜到底调度与崩溃提示 |
