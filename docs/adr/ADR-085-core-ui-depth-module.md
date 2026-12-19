# ADR-085 · 共享阴影 / 层级模块 `:core-ui`

- 状态：已接受
- 影响：新增模块 `:core-ui`（`core/ui`）；新增 9 条依赖边（`:app` 与 8 个 feature 模块）；
  `tools/check-module-graph.sh`、`settings.gradle.kts`、开发手册 §3.1 / §19.4 / §19.5 同步更新；
  `:app` 原有的 `ui/theme/MeteorDepth.kt` 删除。不涉及数据格式与冻结接口。

## 一、问题

上一版（`d9e77e1`）只在 `:app` 里加了一个 `Modifier.meteorRaised(elevation, shape, tint)`，
并把它挂到 `MeteorCard` / `MeteorChip` / `MeteorIconTile` / 日记保存按钮 / 底部导航上。
用户反馈三条：

1. **生辰页的阴影是错的**。`LifeClockScreen` 的倒计时卡是 4 个 `MeteorCard` **嵌在**另一张
   `MeteorCard` 里，内外各挂 2dp 阴影，阴影落在自己已经躺着的卡片上，只会把那张卡弄脏；
   `BirthDatePicker` 的滚轮面板、按钮又完全没有层级，于是整页「局部粗糙、位置不对」。
2. **覆盖严重不全**。日历页、人物、相册、每日一问、AI、媒体选择器、设置页里大量
   `Surface` / `Card` 没有任何层级，而抽屉、弹层还在用平台 `shadowElevation`（死黑）。
3. **必须可开关**，并且要随配色 / 动态取色 / 动态流光 / 深浅模式自适应。

结构上的根因是：`meteorRaised` 住在 `:app`，而 8 个 feature 模块里都有 Compose 界面
（`CalendarScreen`、`GalleryScreen`、`PeopleListScreen`、`QuestionListScreen`、`AiScreen`、
`MediaPickerScreen`、`EditorToolbar`、`SettingsScreen`）。`:app` 的代码 feature 模块不能反向依赖，
所以这些页面要么没有阴影，要么各自复制一份——复制一份正是 AGENTS.md §3 要避免的。

## 二、决定

### 2.1 新增一个很小的共享模块 `:core-ui`

`core/ui`，namespace `com.meteor.memory.core.ui`，只有两个源文件 + 一个测试文件，
依赖只有 `compose.ui`（`api`，因为 `Color` / `Shape` / `Modifier` 出现在公开签名里）与
`compose.material3`（`implementation`，只有默认参数读 `MaterialTheme`）。

它**不是**第二个 `feature-media`（§3.3 已登记的那个「事实上是共享 UI 工具包」的瑕疵）：
这里没有任何业务概念，只有层级 token 与两个绘制 modifier，接口窄到一屏能读完。

**R1 四问：**

1. **属于哪个模块？** 新增模块。既有模块都装不下：feature 模块之间互相依赖会成环，
   `core-storage` 是数据层且没有 Compose，`:app` 又不能被 feature 反向依赖。
2. **依赖谁？谁依赖它？** `:core-ui` 不依赖任何 Meteor 模块（叶子）；`:app` 与
   `feature-settings / calendar / editor / people / gallery / media / question / ai`
   依赖它。单向、无环，已登记进 `tools/check-module-graph.sh` 并由 CI 第一步强制。
3. **对外接口是什么？** `LocalShadowsEnabled`、`MeteorDepthLevel`（4 档）、
   `meteorDepthSpec` / `meteorShadowColor` / `meteorRimColor`（纯函数，可单测）、
   `Modifier.meteorDepth(level, shape, tint, strength)`、`Modifier.meteorRimLight(shape, level, tint)`。
   没有任何一个 feature 类型出现在签名里。
4. **数据格式变更？** 没有。纯绘制，不落盘、不进备份、不进 `SettingsSnapshot`。

### 2.2 层级是一把四档的梯子，不是 `Dp` 参数

`MeteorDepthLevel`：`Flat` / `Control` / `Card` / `Floating`。

- **Flat**：内容面、阅读面、以及**任何嵌在另一张卡片里的卡片**。上一版生辰页的毛病就是
  这一条没写进规范。
- **Control**：贴在页面上的小控件与「本身是卡片的列表行」——胶囊、图标砖、选中块、滚轮行。
- **Card**：承载内容、躺在背景上的卡片。
- **Floating**：浮在页面之上的东西——底部导航、悬浮按钮、抽屉、弹层。

调用点**不能**自造 dp 值，这是这套系统与上一版最大的区别：上一版每个控件自己挑一个
1~3dp，于是相邻两个控件一个 1dp 一个 2dp，看起来像失误。

### 2.3 颜色从主题派生，不从黑色派生

- 浅色模式：`lerp(colorScheme.onSurface, tint, 0.34)`——页面自己的墨色（已经带配色的色相）
  混入控件的强调色，再按层给 alpha。阴影因此是「这一页的颜色」，不是灰。
- 深色模式：`lerp(tint, White, 0.12)`，几乎不下沉、模糊更宽、alpha 更低——深色页面上没有
  阴影可投，改成低强度同色辉光把表面托起来，也就不会把页面弄脏。
- 顶部受光边（`meteorRimLight`）：浅色是白，深色是提亮的强调色；只给 `Card` / `Floating`
  用，并且**只用在没有描边的表面上**——有 1dp 描边的卡片上再画一条白边会把描边吃掉。

### 2.4 自己画，不用 `Modifier.shadow`

`Modifier.shadow` 只在 API 28+ 认 `ambientColor` / `spotColor`，本应用 `minSdk` 是 26，
在 26/27 上带色阴影会静默退化成黑色；而且它的形状取决于 layer 的 outline。这里改为用
`MaskFilter` 模糊把 `shape` 的 outline 画两遍（贴地的 key + 铺开的 ambient）：

- 每一档的形状都是调用方传进来的 `shape`，不存在矩形阴影露出的问题；
- 颜色在所有 API 上一致；
- 关闭开关时 `meteorDepth` 直接返回 `this`，什么都不画。

代价是每层一次 mask-filter 模糊，直接画进节点自己的 canvas——没有 `saveLayer`、
没有 `RenderEffect`、没有离屏缓冲，圆角走 Skia 的解析式 blurred-rrect 路径；
`Flat` 与 `strength = 0f` 完全不画。层级选得对不对（列表行别用 `Floating`）是调用点的责任，
规范写在 KDoc 里。

### 2.5 开关

`LocalShadowsEnabled`（`staticCompositionLocalOf { true }`）定义在 `:core-ui`，
默认值 `true`：主代理在 `MeteorTheme` 里用设置值 provide 之前，所有页面照常显示阴影，
本分支因此能独立编译、独立通过 CI。关闭时两个 modifier 都返回 `this`，
日历心情按钮的 `moodGlow` 光晕也一并关掉（它本来就是「代替平台阴影」的东西）。

## 三、被否掉的方案

- **把阴影代码复制到每个 feature 模块**：`CalendarScreen` 已经因为 `MotionTokens` 在 `:app`
  复制了一份常量（开发手册 §15.2），再复制一套绘制逻辑等于把同一个 bug 复制八份。
- **放进 `feature-media`**：它是共享 UI 工具包，但它带 ExoPlayer 与媒体类型，
  让日历页为了一个 modifier 依赖媒体模块是把耦合面扩大，不是缩小。
- **放进 `core-storage`**：所有 feature 都传递依赖它，但它是数据层，且没有 Compose 依赖；
  往里塞 UI 会让「数据层」这个边界失效。
- **继续用 `Modifier.shadow` + 主题色**：API 26/27 上必然变黑，正是用户抱怨的「脏」。
- **给每个控件一个 `Dp` 参数**：等于回到上一版，层级仍然不成体系。
- **把开关做进 `:core-ui` 自己的设置**：`:core-ui` 不读设置、不依赖 `feature-settings`，
  否则又是一条反向边；开关只暴露成一个 local，由宿主接线。

## 四、后果与已知限制

- 模块图多 9 条边、多 1 个模块；`core-ui` 是叶子，不引入环。
- `Modifier.meteorDepth` **必须**写在 `clip` / `background` / `Surface` 之前，
  `meteorRimLight` 必须写在 `background` 之后——这是 modifier 链的语义，写在 KDoc 里，
  调错位置会得到「阴影被裁掉」或「受光边被盖住」，不会报错。
- 抽屉拖拽中的那一行仍然用 `graphicsLayer { shadowElevation = … }`：
  它的抬升量在一个每帧重算的 layer block 里，换成组合式 modifier 会让拖拽整行每帧重组。
  它是短暂的拖拽反馈，保留平台阴影。
- `DropdownMenu` / `AlertDialog` 等 Material 弹层的平台阴影没有动：它们的形状与配色由
  Material 决定，替换需要逐个改写它们的容器。
- 不改变任何布局、交互、文案与数据格式；所有改动只增加绘制。

## 五、修订：带阴影的表面不能是半透明填充（2026-12-19）

**问题**：阴影画在节点**背后**，而「一层淡淡的色相」在本仓库里通常写成
`container.copy(alpha = 0.35f)` 这样的**半透明填充**——阴影于是从卡片内部透出来，
浅色卡片中间压着一圈暗晕，看起来像脏。设置页的「用量统计」入口（`AiUsageSummaryCard`）
是用户截图反馈的那一处，同类还有 `PersonaScreen` 的人格外貌卡、`QuestionDetailScreen`
的问题卡 / 回答卡 / 引用卡 / 预览胶囊，以及 `MeteorCard(tinted = true)`。

**决定**：`core-ui` 增加 `meteorOpaque(fill, backdrop)`（纯函数）与
`meteorOpaqueFill(fill, backdrop = colorScheme.background)`（组合版）：把半透明填充
合成到页面底色上，得到**外观相同**的不透明色。调用点改用它，不再直接降 alpha。
`meteorDepth` 的 KDoc 加了「Translucent fills」一节写明这条规则。

**不采用**：

- *把这类表面的阴影去掉*：它们是入口卡与主体卡，去掉阴影等于回到「只有填充色」的
  老问题；而且半透明本身没问题，问题只是阴影透出来。
- *把阴影画在表面之上*：阴影在内容之下是它的定义。
- *在 `meteorDepth` 里自动把填充变不透明*：modifier 不知道节点接下来画什么颜色。

**范围**：全应用 60 处 `meteorDepth` / `meteorRimLight` 调用点逐一核对；除上述 6 处外，
其余填充本来就是不透明色。`MeteorFloatingBar` 的玻璃态是**有意**的半透明，它在模糊层
之下补了一层不透明底色，避免模糊内容尚未录制的那一帧透出阴影。

## 五、验收

- `tools/check-module-graph.sh`：17 个模块、无环、边全部已声明。
- `core/ui` 的单测钉住层级的单调性、「绝不出现纯黑 / 纯白 / 不透明层」，以及
  半透明填充合成后必须不透明（§五）。
- CI 的 `Build / Test / Lint` 与 `Shrink · R8`。
