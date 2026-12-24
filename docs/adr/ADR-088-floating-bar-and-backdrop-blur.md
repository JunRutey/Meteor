# ADR-088 · 悬浮底栏与背景模糊（`:core-ui` 模糊原语 + 「模糊效果」开关）

- 状态：已接受
- 影响：`core-ui` 新增背景模糊原语（`LocalBlurEnabled`、`rememberMeteorBackdropState`、
  `Modifier.meteorBackdropSource`、`Modifier.meteorBackdropBlur`）；`:app` 新增共享组件
  `MeteorFloatingBar`，首页底栏改为浮在内容之上；`AppSettings` 新增 `blurEnabled`
  （DataStore 键 `blur_enabled`、备份快照键 `blurEnabled`，均向后兼容）；
  `CalendarScreen` / `LifeClockScreen` 新增带默认值的 `contentBottomInset` 参数。
  **不新增任何模块依赖边**，不涉及冻结接口。

## 一、问题

首页底栏在 1.7.x 已经是「离屏边的一张卡片」，但它仍然是 `Column` 的最后一行：它**排在内容下面**，
内容永远不会从它背后经过。于是两件事做不了：

1. **模糊没有意义。** 用户要的是「悬浮底栏 + 模糊」。底栏背后只有页面底色与极光，
   把一块柔和渐变模糊掉等于什么都没做。要让模糊可见，底栏必须**浮在内容之上**，
   内容从它背后滚过。
2. **底栏与页面互相将就。** 底栏占了 72dp 的版面高度，内容区被压缩；底栏的选中态是
   「每个 tab 各自淡入一个胶囊」，两个胶囊此消彼长，切换时没有一个连续移动的东西。

同时模糊必须是**可开关**的：它每帧多一次离屏渲染，而且 Android 12 以下根本没有
`RenderEffect`。

## 二、决定

### 2.1 底栏浮在内容之上

`HomeTabsScreen` 里底栏从 `Column` 的最后一行变成根 `Box` 的一个兄弟，叠在内容之上；
内容区作为模糊的**源**。内容末尾留出 `FloatingBarInset`（76 + 12 + 8 dp），
所以最后一屏内容仍然能滚出底栏的遮挡。

**R1 四问：**

1. **属于哪个模块？** 表面容器 `MeteorFloatingBar` 并入 `:app` 现有的 `ui/components`
   （与 `MeteorCard` / `MeteorChip` 同一层）；模糊原语并入 `:core-ui`。
   没有新增模块。
2. **依赖谁？谁依赖它？** `:core-ui` 仍是叶子（只多声明了一个外部库 `compose.ui.graphics`，
   它本来就由 `compose.ui` 传递带来）；只有 `:app` 用到模糊原语。单向、无环，模块图不变。
3. **对外接口是什么？** `rememberMeteorBackdropState(radius)`、
   `Modifier.meteorBackdropSource(state)`、`Modifier.meteorBackdropBlur(state)`、
   `MeteorBackdropState.active`、`LocalBlurEnabled`。没有 feature 类型出现在签名里。
4. **数据格式变更？** `AppSettings` 多一个带默认值的布尔字段；旧备份缺这个键时回落到默认值。
   向前向后都兼容。

### 2.2 模糊是自己录、自己画，不引第三方库

`:core-ui` 的做法是：

- **源**（`meteorBackdropSource`）在 `drawWithContent` 里用 `DrawScope` 的
  `GraphicsLayer.record` 把内容**再录一份**到共享的 `GraphicsLayer`，然后照常画一遍；
- **表面**（`meteorBackdropBlur`）在 `drawBehind` 里给这个 layer 挂上 `BlurEffect`，
  按「源相对自己的偏移」把 layer 画出来，再由调用点自己的半透明底色盖在上面。

`record` 只录**表面实际覆盖的区域**（多个表面取并集）再外扩 3σ，所以离屏缓冲只有底栏那么大，
不是整屏；没有表面时什么都不录。录制区域的裁剪几何是纯函数 `backdropRegion`，有单测。

必须用 `DrawScope` 上的 `record` 而不是 `GraphicsLayer` 的成员 `record`：只有前者会
把画布重定向到 layer 并保持「正在画的是哪个节点」，`drawContent()` 才会落进 layer
而不是落回屏幕（框架源码里那条 `Attempting to drawContent for a null node` 的提示就是在说这件事）。

### 2.3 开关与降级

- `LocalBlurEnabled`（`staticCompositionLocalOf { true }`）定义在 `:core-ui`，由 `MeteorTheme`
  用设置值 provide，与 `LocalShadowsEnabled` 同一个形状。
- **Android 12 以下**（`isBackdropBlurSupported`）：`RenderEffect` 会被框架静默忽略，
  那会把「没模糊的页面副本」画在半透明表面下面，看起来像 bug。所以整个特性在这一档直接关闭：
  state 不带 layer，两个 modifier 都返回 `this`，表面保持不透明——与今天一模一样。
- 设置项「模糊效果」默认**开**（这次要的就是这个视觉效果），备份快照照常带上它。

### 2.4 视觉

- 底栏表面统一走 `MeteorFloatingBar`：顶格层级、`outlineVariant` 描边，
  玻璃态下底色半透明、描边略微加深以保住边缘对比。
- 选中态从「各 tab 自己的胶囊」改成**一个会滑动的胶囊**，位置用 `MotionTokens.glide()`，
  颜色用 `MotionTokens.state()` 跟随选中 tab 的强调色；图标与文字的着色、图标的小幅弹跳保留。
  切换因此有了一个连续移动的东西，而不只是两处颜色此消彼长。
- ~~侧边抽屉共用同一个 state，开启模糊后同样变成玻璃~~（初版底色 86%，§六 曾提高到
  92%；§七 已撤销抽屉的玻璃态，改为完全不透明，模糊只留给悬浮底栏）。

底栏的**形态**（尺寸、图标与文字的排布、悬浮与固定两种版本）在开发中又调整过两次，
最终形态与理由见 [ADR-089](ADR-089-home-bar-shapes.md)，本节只保留与模糊相关的部分。

## 三、被否掉的方案

- **引入 Haze 之类的第三方模糊库**：能省掉录制的代码，但多一个外部依赖与一条版本兼容线，
  而且它在 API 31 以下同样没有真模糊；这套原语只有一百多行，接口只有四个。
- **只把表面做成半透明、不模糊**：便宜、任何 API 都能用，但那是「透明」不是「模糊」，
  文字背后会透出可读的正文，正是用户不想看到的。
- **用 `Modifier.blur` 模糊表面自己**：模糊的是底栏自己的内容，不是它背后的东西。
- **底栏继续排在内容下面**：改动最小，但模糊永远看不见，等于只做了半个需求。
- **用 `GraphicsLayer` 之后的 `backdropRenderEffect`**：Compose UI 1.11.4 还没有这个 API
  （只在 androidx-main 上），不能用。

## 四、后果与已知限制

- 模糊开启后，页面内容每帧多录一份 display list，离屏缓冲约等于「表面 ∪ 3σ」的大小。
  关闭开关即完全回到今天的成本。
- 模糊只在 Android 12+ 生效；API 26–31 的设备上开关存在但没有可见效果（设置项的副标题写明了）。
- `meteorBackdropSource` 里**不能**放任何 `meteorBackdropBlur` 的表面：表面会被录进它自己
  要画的 layer 里，底栏会把自己模糊掉。调用点自己保证这一点（首页的源只包住 tab 内容）。
- 表面必须写在 `clip` 之后、`background` 之前，否则模糊会被裁掉或被自己的底色盖住；
  语义与 `meteorDepth` 相同，写在 KDoc 里。
- 抽屉与底栏共用一个 layer，因此共用一个模糊半径；需要不同强度时要另建 state。

## 五、验收

- `core/ui` 的 6 个新单测钉住录制区域的几何（未布局、无表面、裁剪、并集、越界）。
- `feature-settings` / `:app` 的既有单测扩展到 `blurEnabled`（默认、持久化、备份往返）。
- CI 的 `Module graph`、`Build / Test / Lint`、`Shrink · R8`。
- 真机：首页底栏与抽屉在开关开/关、浅色/深色、动态取色下的观感，以及滚动到底时
  最后一项不被底栏遮挡。

## 六、修订：录制源必须是不透明的完整页面（2026-12-25）

**问题**：1.9.5-rc.118 真机截图里，侧边抽屉几乎就是一层半透明白纱：底下的「825204855
岁了」、倒计时卡片和页头 `Meteor` 都清晰可读，抽屉自己的文字与它们叠在一起。底栏则
看起来像一块不透明的白板，几乎看不出模糊。设置里「模糊效果」是开着的，设备也在
Android 12 以上，所以不是开关或 API 降级的问题。

**根因**：`meteorBackdropSource` 原来只包住首页页头下面的 tab 内容，而且是透明的。
`GraphicsLayer.record` 录下来的只有文字、卡片这些前景，背景像素是透明的：

1. 表面是半透明的，真正的原始页面仍然在它正下方，于是未模糊的原文直接透上来；
2. 录到的前景虽然也被模糊后画了一遍，但它只是叠在清晰原文之上的一层淡影，盖不住原文；
3. 抽屉比录制源高，连页头都不在录制范围里，所以顶部的 `Meteor` 也透了出来；
4. 底栏在玻璃层下垫了一层不透明 `surface`，透明的录制结果只能让底栏看起来是纯色板。

录制层的几何、模糊半径与 `RenderEffect` 本身都没有问题；问题是被录制的页面没有
不透明的底，也不是表面实际覆盖的完整区域。

**决定**：

- `HomeTabsScreen` 把「页面层」收进一个独立节点：先 `meteorBackdropSource`，再
  `background(colorScheme.background)`，极光作为该节点的子节点画在不透明底之上，
  页头、tab 内容与固定底栏都在里面。录制的就是一整张不透明页面，模糊副本画在表面
  之下时能真正盖住原始像素，玻璃才成为磨砂玻璃。
- 悬浮底栏、遮罩、抽屉仍然留在页面层**外面**做兄弟节点：模糊表面若被录进它自己的
  源，会把自己也录进去。
- 首页的不透明页面会盖住 `MeteorRoot` 的全局极光，所以首页在录制源内部按同一强度
  （0.55）自绘一份极光；其它页面继续用根节点那一层。代价是首页显示时有两层极光在
  跑（根节点的一层被盖住，不可见），换来的是录制层自洽、不依赖根节点的绘制顺序。
- 抽屉玻璃底色由 86% 提到 92%（`DRAWER_GLASS_ALPHA`）：即使真机在个别 ROM 上模糊
  不生效，首页的大号数字也不能再穿透导航文案。底栏的 `glassAlpha` 保持 0.66。
- `meteorBackdropSource` 的 KDoc 写清「源必须不透明、完整，且 modifier 要写在
  `background` / `Surface` 之前」，避免下一位调用者再把透明内容当源。

**不做**：

- *把抽屉改回纯不透明了事*：这会让 ADR 承诺的「底栏与抽屉同一套玻璃」只剩底栏，
  而且底栏录到透明源的问题仍然存在。先把模糊做对，再用不透明度兜底可读性。
- *在 `meteorBackdropBlur` 里给录制层补不透明底*：modifier 不知道页面底色、极光和
  页面内容，补出来的只是一块纯色，仍盖不住原文。
- *把整个 `MeteorRoot` 作为录制源*：抽屉与底栏都是它的后代，会被录进自己要画的层里。

**验收补充**：

- 设计约束由 KDoc 与本节记录；现有单测只能验证区域几何，透明度与模糊观感必须在
  真机上确认：抽屉后方应只有模糊色块、原文不可辨读，页头不再透出；底栏滚过卡片时
  应呈现磨砂而不是纯色；关闭「模糊效果」后两者回到完全不透明。

## 七、修订：侧边抽屉改为完全不透明（2026-12-25）

**问题**：§六让录制层变成不透明整页后，底栏的模糊能正常工作了；但侧边抽屉即使
是真实磨砂的 92% 玻璃，用户仍然明确要求**侧栏换不透明的**。抽屉是导航：它列出
相册、每日一问、人际关系、搜索与设置，用户要一眼读清这些入口，而不是在导航文案
背后看到被模糊的倒计时色块。把不透明度从 86% 提到 92% 只是减轻透出，没有满足
「不透明」这个要求。

**决定**：

- `HomeDrawer` 退出玻璃态：移除 `backdrop: MeteorBackdropState?` 参数、`glass`
  分支、`meteorBackdropBlur` 调用与 `DRAWER_GLASS_ALPHA`；`Surface` 的 `color`
  固定为完全不透明的 `MaterialTheme.colorScheme.background`。面板的配色淡染
  （`drawerPanelTint`）、圆角、顶格阴影与 300dp 宽度全部保留；淡染只画在面板
  自己的不透明底之上，不降低对背后页面的遮蔽。
- 模糊只服务于**首页悬浮底栏**（`MeteorFloatingBar`，`glassAlpha` 仍为 0.66）。
  `HomeTabsScreen` 的不透明录制页仍然必需：它现在是底栏模糊的源；遮罩与抽屉依旧
  是该节点外的覆盖层，只是抽屉不再消费 `backdrop` state。固定形态底栏原本就不模糊。
- 「模糊效果」开关、DataStore 键、备份字段与 API 31 降级规则全部不变；设置项副标题
  去掉侧边抽屉的承诺，改为只描述悬浮底栏。
- 本节撤销 §2.4 中「侧边抽屉同样变成玻璃」、§六 中「抽屉玻璃底色 92%」及相应
  的抽屉真机验收；§六关于录制源必须不透明完整的结论继续有效，并由底栏使用。

**不做**：

- *保留 92% 或继续微调到 95%*：只要面板底色带 alpha，首页的大号倒计时就会隐约
  透出；导航表面不参与这种取舍，直接完全不透明。
- *关闭整个模糊特性并删掉录制源*：底栏滚过卡片时仍需要磨砂，§六的不透明源修复
  不能回退；设置开关与备份兼容性也不受影响。

**验收补充**：

- 真机打开侧边抽屉时，面板内只应看到纯色主题底与面板淡染，背后的倒计时、卡片与
  页头在任何位置都不可见；开/关「模糊效果」、浅色/深色与动态取色下都保持不透明。
- 悬浮底栏在模糊开启时仍为磨砂玻璃，关闭或 API < 31 时为不透明表面。
