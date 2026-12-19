# ADR-087 · 基于 Android 17 重构通知渠道与展示

- 状态：已接受
- 日期：2026-12-19
- 关联：[ADR-033](ADR-033-daily-reminder-and-notification-channels.md)、[ADR-039](ADR-039-notification-master-random-window.md)、[ADR-068](ADR-068-daily-question-replaces-save-memory.md)、[ADR-077](ADR-077-agp9-build-chain-upgrade.md)

## 背景

现有通知实现把渠道、权限、调度、通知构建和 PendingIntent 都放在
`AndroidNotificationFeature` 一个类里，并且仍按 Android 8 的渠道模型组织：

- 提醒使用 `*.v2` 渠道，没有显式的「悬浮通知」开关；
- 更新下载与提醒共用一套「是否可发」判断，无法分别说明哪个渠道被系统关闭；
- 每日一问的 PendingIntent 用问题 id 的哈希做 request code，通知 id 也做哈希，
  极端情况下会互相覆盖；
- `meteor.ai_messages` 渠道从 ADR-033 起只为「未来 AI 消息」预留，应用从未发送过
  任何通知，却在所有用户的系统通知设置里留下一个空渠道；
- 构建目标是 Android 16 / API 36，尚未按 Android 17 的适配要求验证。

Android 17（API 37）下，标准通知仍是本地提醒最可靠的载体；自定义
`RemoteViews` 会因内存限制被系统降级。小米澎湃 OS（HyperOS）及 MIUI 遵循
Android 渠道模型，但对重要程度、通知过滤、自启动和后台限制有额外行为；其
「焦点通知 / 超级岛」属于需要向小米申请权限的专有能力，不是普通本地提醒可依赖的
公共 API。目标是使用公开的 Android API，把能控制的做扎实，把系统保留的最终决定权
如实呈现给用户，而不是绕过用户的系统设置。

## 决定

### 1. 构建目标升级到 Android 17

`gradle/libs.versions.toml` 的 `compileSdk` 与 `targetSdk` 从 36 升到 37。
AGP 9.5 支持到 API 37；本次不升级 AGP / Kotlin / Gradle / Compose BOM（按
AGENTS §5 单独提交）。

通知继续使用标准样式（`BigTextStyle`、默认进度样式、文本 action），不设置
`setCustomContentView` / `setCustomHeadsUpContentView`，避免 Android 17 的
自定义视图降级。更新进度通知保持非 ongoing：下载没有前台服务保活，进程被杀后
残留的常驻通知无法清理，因此不申请 Android 16+ 的 promoted ongoing / Live
Updates 资格。若将来下载迁移到前台服务，再单独评估。

两个提醒接收器同时监听 Android 17 新增的
`android.intent.action.TIMEZONE_OFFSET_CHANGED`（用字符串字面量，旧系统忽略），
在夏令时切换但时区 id 不变时也会重建下一次闹钟。

### 2. 每个提醒拥有「悬浮」与「仅通知栏」两个渠道

`ReminderKind` 分 `DAILY_REMINDER` 与 `QUESTIONS`，`ReminderChannelPolicy` 为每个
种类生成一对版本化渠道：

- `meteor.daily_reminder.heads_up.v3` / `meteor.daily_reminder.quiet.v3`
- `meteor.questions.heads_up.v3` / `meteor.questions.quiet.v3`

`headsUpNotificationsEnabled` 默认 `true`，应用据此选择 `heads_up` 或 `quiet`
渠道。`heads_up` 使用 `IMPORTANCE_HIGH` + 默认提示音 + 振动；`quiet` 最高为
`IMPORTANCE_DEFAULT`，仍会响铃/振动但不弹出顶部横幅。

Android 8+ 的渠道重要程度创建后不可由应用提高；HyperOS 同样如此。因此不能靠
重复调用 `createNotificationChannel` 打开悬浮通知，也不能把旧渠道删掉重建来
覆盖用户选择。迁移时读取旧的 `*.v2`（不存在时再读无版本号旧 id）作为唯一来源：

- 旧渠道为 `IMPORTANCE_NONE`（用户已屏蔽）→ 两个新渠道都保持 `NONE`；
- 旧渠道为 `HIGH` → 悬浮渠道 `HIGH`，普通渠道 `DEFAULT`；
- 旧渠道被用户调低为 `DEFAULT` / `LOW` / `MIN` → 悬浮渠道保持该较低级别，
  普通渠道取 `min(DEFAULT, 旧级别)`，绝不把用户主动关掉的横幅重新打开；
- 新安装没有旧渠道 → 悬浮 `HIGH`、普通 `DEFAULT`。

同时复制旧渠道的提示音、音频属性、振动及图案、指示灯、角标和锁屏可见性。只有
两个替代渠道都创建成功后才删除旧渠道。更新渠道保持 `meteor.updates` 不变，
`IMPORTANCE_LOW`、静音、无振动、无角标；已有用户对该渠道的设置继续有效。

系统最终拥有否决权：用户可在系统设置中关闭应用通知、关闭某个渠道、单独关闭
「悬浮通知」、开启勿扰，或在 HyperOS 中把通知归入不重要通知。应用内开关只决定
提交到哪个渠道，不声称能覆盖这些系统选择。

### 3. 移除 AI 通知

删除 `meteor.ai_messages` 渠道的创建代码、常量与全部文案，并在每次启动时调用
`deleteNotificationChannel` 清理旧版本遗留的空渠道。该渠道从未发送过通知，
因此没有消息、偏好或档案数据需要迁移；AI 功能本身不受影响。

### 4. 把策略与展示拆开

- `core-notify`：`ReminderChannelPolicy`（纯 Kotlin，可单测）决定渠道 id 与重要
  程度迁移；`NotificationChannels` 只负责用 Android API 创建/清理渠道。
- `:app` 的 `AndroidNotificationFeature`：缓存开关、权限/渠道检查、闹钟重排、
  选择悬浮或普通渠道；`NotificationPresenter`：构建通知、PendingIntent、发送和
  取消。两者之间没有新的模块依赖边。
- 通知使用应用自带的单色矢量小图标，不再借用 `android.R.drawable` 的系统图标，
  避免不同 ROM 上显示为空白或风格不一致。
- 提醒通知设置 `CATEGORY_REMINDER`，日记提醒锁屏公开（正文不含隐私），问题提醒
  锁屏隐藏正文；更新通知使用 `CATEGORY_PROGRESS` / `CATEGORY_STATUS`，保持静默。

### 5. 每日一问的通知身份不再依赖哈希

通知 id 固定为 4000，问题 id 作为 notification tag；取消时同时清理旧版本按哈希
生成的通知 id。点击通知的 PendingIntent 把问题 id 放进
`meteor://notification-question/<id>` 的 data URI，MainActivity 优先读 extra，
缺失时从 URI 恢复；两个稍后提醒按钮继续使用既有的
`meteor://question-reminder/<id>/<epochMillis>` data URI。`Intent.filterEquals`
比较 action/data/component，因此 request code 可以共用而不会互相覆盖。

### 6. 权限与系统设置入口按层级给出

- `canPostNotifications()` 只检查应用级通知开关与 Android 13+
  `POST_NOTIFICATIONS`；
- `canPostDailyReminder()` / `canPostQuestionReminder()` 在此基础上检查**当前实际
  选择的渠道**是否被屏蔽；
- 设置页区分「系统通知权限未开启」与某个提醒渠道被关闭，分别跳应用通知页或
  对应渠道页；渠道页 / 应用通知页不可用时依次退回应用详情页，不让 OEM 缺失的
  Settings Activity 导致崩溃；
- 精确闹钟未授权仍只影响提醒精度，继续提供授权入口；
- 增加「后台设置」说明与入口（系统电池优化列表），明确提示 HyperOS 等系统可能
  还需允许自启动、关闭省电限制。不调用未公开的厂商 Activity，不申请
  `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`，也不伪造焦点通知扩展参数。

### 7. 数据格式

`AppSettings` 新增 `headsUpNotificationsEnabled: Boolean = true`；DataStore 键
`heads_up_notifications_enabled` 缺失时默认为 `true`，不需要一次性迁移。
设置备份快照新增同名字段，旧快照缺失时同样回退为 `true`，保持向后兼容。
没有修改档案、数据库或通知身份之外的数据格式。

## R1 模块准入四问

1. **属于哪个模块？** 渠道策略与渠道创建留在既有 `:core-notify`；通知展示、权限
   与调度留在 `:app`；偏好键与设置 UI 留在 `:feature-settings`。不新增模块。
2. **依赖谁、谁依赖它？** 不新增依赖边：`app → core-notify`、
   `app → feature-settings` 保持不变；`core-notify` 仍是叶子，不依赖设置、存储或
   Hilt。`ReminderChannelPolicy` 不引用 Android 框架类型，JVM 单测可直接运行。
3. **对外接口是什么？** `core-notify` 新增窄的渠道 id / 重要程度策略；
   `NotificationFeature` 只增加三个打开系统设置页的方法；设置仓库新增一个布尔
   字段及其 setter。没有暴露 `NotificationPresenter` 或内部 PendingIntent 细节。
4. **是否有数据格式变更？** 只有新增一个带默认值的设置键及快照字段，旧安装和
   旧备份都默认开启悬浮通知；不涉及档案格式、冻结接口或备份版本升级。

## 后果与限制

- 新安装与升级后，应用内悬浮通知默认开启，提醒提交到高重要程度渠道；但系统/
  ROM 的用户设置始终优先，不能保证在勿扰或用户关闭横幅时仍弹出。
- 旧的 `*.v2` 提醒渠道会被删除，设置列表只保留新 v3 的悬浮/仅通知栏渠道及更新
  渠道；旧渠道的用户设置已迁移，但系统“已删除渠道”历史里可能仍可见。
- 不接入小米焦点通知、超级岛或厂商自启动私有接口；这些能力需要白名单或私有
  协议，不适合作为本地日记提醒的硬依赖。
- 更新下载通知保持非 ongoing，因此不申请 Live Updates 提升；下载期间应用进程被
  杀时仍可能没有进度通知，这是既有行为。
- 本次验证以 GitHub Actions 的构建、单测、Lint 与 R8 为准；没有在真实 HyperOS
  设备上执行界面测试，系统级悬浮开关与自启动限制需真机确认。

## 参考

- [Android 17 应用适配指南 · 小米澎湃 OS 开发者平台](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2297)
- [Android 17 QPR2 is live in AOSP](https://developer.android.com/blog/posts/android-17-qpr-2-is-live-in-aosp?hl=zh-cn)
- [NotificationChannel API](https://developer.android.com/reference/kotlin/android/app/NotificationChannel)
- [小米澎湃 OS 焦点通知常见 Q&A](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2146)
