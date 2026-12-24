# ADR-091 · 预测性返回动画：系统开关、顺序页面过渡与抽屉跟手预览

- 状态：已接受
- 关联：[ADR-071](ADR-071-home-drawer.md)（侧边抽屉与排序返回）、
  [ADR-088](ADR-088-floating-bar-and-backdrop-blur.md)（首页不透明录制层）、
  [ADR-090](ADR-090-sequential-page-fade-through.md)（整屏先退后进，不叠字）
- 影响：`app/src/main/AndroidManifest.xml`、`MeteorNavHost.kt`、`HomeTabsScreen.kt`、
  新增 `DrawerPredictiveBackMotion.kt` 与其单元测试。不新增模块或 `project` 依赖边，
  不修改冻结接口（R2），不涉及任何数据格式变更。

## 一、问题

Android 的预测性返回包含两层：系统级的「返回桌面 / 跨任务」动画，以及应用内自定义
返回回调收到的手势进度流（开始、进度、提交、取消）。当前工程在 Navigation Compose 2.10
下有两处缺口：

1. `AndroidManifest.xml` 没有显式声明 `android:enableOnBackInvokedCallback="true"`。
   新版系统虽对高 `targetSdk` 默认开启，但 Android 13 / 14 的设备与部分 ROM 行为依赖
   显式声明，无法保证从 API 26 到 37 的一致开启语义。
2. `MeteorNavHost` 只传了 `popEnterTransition` / `popExitTransition`。Navigation Compose
   在手指拖动期间把 `inPredictiveBack` 置为 true，**不读** `popEnter` / `popExit`，而是读
   `predictivePopEnterTransition` / `predictivePopExitTransition`；未传时回落到库默认的
   `fadeIn(spring)` + `scaleOut(0.7f)`：既不检查 `animationsEnabled`，又把透明页面叠在
   上一级页面上（正是 ADR-090 要消除的重影）。
3. 首页侧边抽屉使用普通 `BackHandler`：只有松手后的 `onBackCompleted` 才触发关闭，
   手势拖动过程抽屉停在原地，没有跟手预览。若粗暴换成高优先级 `PredictiveBackHandler`
   并放在抽屉内容之后，还会抢走 `HomeDrawer` 排序模式下 `BackHandler` 的优先级，
   使一次返回手势跳过「退出排序」直接关掉整个抽屉。

## 二、准入四问（R1）

1. **属于哪个模块？** 全部落在现有 `:app` 模块，不新增模块。
2. **依赖谁？谁依赖它？是否单向？** 只用 `:app` 已声明的 `activity-compose`、
   `navigation-compose` 与 `kotlinx-coroutines-android` 能力，不新增依赖边、不成环。
3. **对外接口是什么？是否够窄？** 不新增跨模块接口；`HomeTabsScreen` 签名不变；
   纯数学函数仅 `internal` 供同模块与单元测试调用。
4. **是否有数据格式变更？是否向后兼容？** 无持久化、备份或文件格式变更；不支持或关闭
   系统预测性返回的设备仍走原有 `onBackCompleted` 路径。

## 三、决定

### 3.1 系统开关

在 `<application>` 上显式声明 `android:enableOnBackInvokedCallback="true"`，统一 Android
13/14 与后续版本的开启语义，同时启用系统「返回桌面」预览和应用内 `OnBackInvokedCallback`
分发。首页起始目的地（返回栈只有一项）不拦截返回，交还系统播放返回桌面动画。

### 3.2 页面级预测性返回沿用先退后进

`MeteorNavHost` 显式传入 `predictivePopEnterTransition` / `predictivePopExitTransition`，
直接委托给已有的 `popEnter` / `popExit`：

- 拖动、松手提交、取消回弹与按钮返回共享同一组转场与 `animationsEnabled` 判断；关掉
  「界面动画」时预测性返回同样是 `EnterTransition.None` / `ExitTransition.None`。
- 退出侧用 `pageOut()`（200ms）淡到 `MeteorRoot` 的主题极光，进入侧用
  `delayMillis = Short4` 延迟进入，SeekableTransitionState 按手势进度 seek 时，进入页在
  退出页完全淡出前保持 alpha 0，任何手势进度都不会叠出两页文字。
- 不在预测性返回里另做一套横滑或双页同时可见的交叉揭示，避免违背 ADR-090 的用户约定。

### 3.3 侧边抽屉跟手关闭与排序优先级

- 用 `PredictiveBackHandler(enabled = drawerOpen)` 替换抽屉关闭的普通 `BackHandler`，
  并且**在 `HomeDrawer` 内容之前调用**（组合顺序更早）。NavigationEventDispatcher 按
  LIFO 选 handler：`HomeDrawer` 内排序模式的 `BackHandler(enabled = reorder.sorting)` 后注册，
  排序开启时先退出排序；排序结束后抽屉关闭 handler 才接管手势。硬件返回键等非手势返回
  不发出进度事件（`sawProgress == false`），直接置 `drawerOpen = false`，沿用
  `AnimatedVisibility` 原有的 200ms / 150ms 退场，不做两次动画。
- 手势拖动时 `drawerBackProgress` 直接等于夹紧后的 `event.progress`：左侧面板通过
  `graphicsLayer.translationX` 向左移回原点方向（`-progress * panelWidth`），遮罩透明度为
  `0.32f * (1 - progress)`，根页面本身不动，不会出现页面交叉叠字。
- **提交**：面板先用 `MotionTokens.exit()` 走完剩余到 `progress = 1` 的路程（此时面板已完全
  移出屏幕、遮罩 alpha 已为 0），再置 `predictiveDrawerExit = true` 和 `drawerOpen = false`，
  让 `AnimatedVisibility` 的 `exit` 用 `None` 直接移除已不可见的节点，避免面板跳回起点再退一次。
  下次点标题打开时同步重置进度与标记，首帧即是干净初始状态。
- **取消**：`PredictiveBackHandler` 取消时会 cancel 当前协程，因此回弹必须包在
  `withContext(NonCancellable)` 中执行 `animate(..., MotionTokens.state())` 回到 0，最后再
  `throw` 原 `CancellationException`。回弹完成后抽屉保持打开、状态归零。
- **关闭动画开关**：`animationsEnabled == false` 时预览位移不生效（进度变量保持 0），
  完成直接关、取消直接复位，与抽屉原有「关动画即瞬切」一致。

### 3.4 未保存草稿与对话框不强行预览

日记编辑、人物编辑、每日一问撰写/编辑中的 `BackHandler` 保持原样：它们必须在返回动作
真正发生时弹出确认框，不能因手指中途预览就打断草稿。手势完成时走原有确认弹窗，取消时
页面不动、数据不丢。对话框与底部弹窗自身的返回关闭继续由 Compose `Dialog` 与平台窗口处理。

## 四、被否掉的方案

- **让页面预测性返回默认用 `scaleOut(0.7f)` 揭示上一级页面**：库默认就是如此，也正是透明页
  叠字的来源；且默认 `fadeIn` 不受应用动效总开关控制。
- **为预测性返回单独写一套左右平行滑入滑出**：与 ADR-090 的整屏顺序淡入淡出语言不一致，
  且拖动过程两页相邻重叠区域在透明底上会互相透出文字。
- **把抽屉的 `PredictiveBackHandler` 放在组合末尾强行拿最高优先级**：会盖掉排序模式的
  返回拦截；放在内容之前即可利用 LIFO 自然分层，无需把 `reorder` 状态提升到外层。

## 五、验收

- 单元测试 `DrawerPredictiveBackMotionTest` 钉住位移方向、进度上下界 / NaN 夹紧与遮罩 alpha；
  `MotionTokensTest` 继续钉住进入延迟等于退出时长。
- CI：`Module graph`、`Workflow lint`、`Build / Test / Lint`、`Release shrink (R8)` 全绿。
- 真机：设置↔首页慢拖边缘返回（提交与取消）、左右边缘分别慢拖、未保存草稿页手势取消与提交、
  首页抽屉慢拖取消回弹与提交关闭、抽屉排序模式手势只退出排序、关闭「界面动画」后所有路径瞬切。
