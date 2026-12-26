# ADR-091 · 生辰页波浪进度条与屏幕比例适配

- 状态：已采纳
- 关联：ADR-085（核心阴影层级）、ADR-086（文字层次与日历控件）、开发手册 §15.1.2 / §15.1.3 / §15.3

## 背景

生辰页的「这一岁已走过 X%」原先用共享的 `MeteorProgress`：一条 8dp 高的水平渐变条，
只有数值变化时才动。年龄的小数部分每秒只前进约 0.00000003，因此进度条在人的观察
时间尺度上几乎静止，看不出「时间正在流动」。

另一方面，应用不锁旋转、也没有使用 `WindowSizeClass`：生辰页是一条固定间距、固定
字号的纵向滚动列。在 320dp 分屏下 76sp 的年龄数字会被挤掉；在横屏和 600dp+ 的
平板上，四格倒计时与整宽卡片被拉得又扁又长，纵向空间却仍然不够。

## 决策

### 一、动态波浪进度条

在 `ui/components/MeteorWaveProgress.kt` 新增 `MeteorWaveProgress`，只替换生辰页的
调用点；`MeteorProgress` 原样保留，继续作为全应用的平直进度条词汇。

- 两层不同波长与速度的正弦波叠加，前层带一条 1dp 的浪尖高光；颜色继续读
  `LocalAccents` / `MaterialTheme`，不写死色值。
- 波幅按 `min(height * 0.22f, surfaceY, height - surfaceY)` 收敛：进度为 0 时完全
  空白，为 100% 时完全填满，波浪不会穿出圆角轨道。
- 水位跟随 `animateFloatAsState(MotionTokens.glide())` 平滑过渡，关闭动效时 `snap()`。
- 波浪相位由 `rememberInfiniteTransition` 驱动，经 `derivedStateOf` 量化为每周期
  72 步（3200 ms ≈ 22.5 Hz），避免每帧重组；同时受 `LocalAnimationsEnabled` 与
  生命周期 `STARTED` 双重门控，离屏即停。
- 波浪承载信息，因此保留 `progressBarRangeInfo` 无障碍语义，不按纯装饰处理。

### 二、屏幕比例适配

在 `ui/theme/ScreenProfile.kt` 新增 `ScreenProfile.of(width, height)`，由
`BoxWithConstraints` 提供**内容区**（而非整窗）尺寸，得出四个正交标志：
`wide`（≥600dp，或 ≥480dp 且宽高比 ≥1.05）、`short`（高度 <520dp）、
`narrow`（宽度 <340dp）、`tall`（≥720dp 且非宽屏）。

生辰页据此分三种形态：

| 形态 | 布局 |
| --- | --- |
| 普通竖屏 | 原设计稿的纵向层级，高屏额外补一点顶部呼吸空间 |
| 窄屏 / 矮屏 | 英雄数字按可用列宽缩放到 0.70–0.90 倍，收紧间距与倒计时格；既窄又矮时倒计时改 2×2 |
| 宽屏 | 英雄区与倒计时卡左右并排，内容上限 960dp 居中，避免平板上的整宽拉伸 |

## R1 模块耦合准入四问

1. **属于哪个模块？** 全部在 `:app` 的 `ui/components`、`ui/theme`、`ui/life`，无新模块。
2. **依赖谁？谁依赖它？是否单向？是否成环？** 只复用 `:app` 既有的 `MotionTokens`、
   `LocalAccents`、`LocalAnimationsEnabled`、`MeteorCard` 等，及 AndroidX / Lifecycle；
   不新增任何模块依赖边，无环。
3. **对外接口是什么？是否足够窄？** `MeteorWaveProgress(progress, modifier, accent, height)`
   与 `ScreenProfile.of(width, height)` 两个纯 UI API，不涉及业务状态或存储。
4. **是否有数据格式变更？是否向后兼容？** 无。档案格式、设置快照、导出格式与冻结接口
   均未改动；仅视觉与无障碍语义变化，旧设置与旧档案完全兼容。

## 验证

本机不启动 Gradle（AGENTS.md §1），以 GitHub Actions 的 `Module graph`、
`Build / Test / Lint`、`Release shrink (R8)` 为准。
