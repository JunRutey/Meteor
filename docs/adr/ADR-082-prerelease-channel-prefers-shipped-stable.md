# ADR-082 · 开发版渠道优先提示「你手上这个预览版已经正式发布了」

> 状态：已采纳。关联：[ADR-079](ADR-079-branch-ci-and-prerelease-channels.md)（双渠道机制）、
> [ADR-080](ADR-080-prerelease-baseline-must-outrank-stable.md)（预发行基线抬高）、
> [ADR-081](ADR-081-stable-channel-offers-rollback.md)（正式渠道提供回退）。
>
> 本 ADR 只改**预览渠道选哪个候选**与相应文案；版本号算法、发布链路、数据格式未动。

## 一、问题

维护者在开发版渠道下提了一个很具体的诉求：

> 当更新渠道选择开发版时，当有比这个开发版更新的正式版本时，也弹窗显示。

按 ADR-079 的实现，预览渠道打 `/releases?per_page=50`，`selectBestRelease` 把
**预发行和正式版放进同一个池子按版本号取最大**。这条规则在大多数时候是对的，
但漏掉了一个真实场景：

```
已安装   1.8.2-rc.89.1a3c681   ← 一批改动，正在为 1.8.2 做候选
已发布   1.8.2                 ← 那批改动正式发布了
已发布   1.8.3-rc.91.684602f   ← 另一个 PR 的新候选
```

`1.8.3-rc.91 > 1.8.2`，排名取到的是 `1.8.3-rc.91`。于是：

- 手上这个是**已经死掉的候选版**（它要进的那个版本已经变成正式版了）；
- 正式版 `1.8.2` 已经存在，且 `1.8.2 > 1.8.2-rc.89`，本该提示；
- 但弹窗只说「发现新版本 1.8.3-rc.91」，人完全不知道自己的批次已经出货。

这不是「检查更新不工作」——它工作得很好，只是**给人指了错的方向**：
从一批已经完成的改动，跳到另一批还在评审的改动，永远登不上正式版。

## 二、决定

### 二.1 定义一个「毕业」候选，让它压过排名结果

> **毕业（graduation）**：已安装的是预发行，且某个**正式版**的版本号高于它。
> 这意味着手上这个候选版服务的那批改动已经正式发布了。

```kotlin
internal fun isStableGraduation(candidate: ReleaseMetadata, current: ReleaseVersion): Boolean =
    current.isPrerelease &&
        candidate.channel == UpdateChannel.STABLE &&
        candidate.version > current
```

两个条件都必要：

- **必须是正式版**。另一个 `-rc` 不是出货，不能算毕业；
- **必须高于当前**。正式的比手上低，说明那一批还没发（ADR-081 的回退场景），不是毕业。

`selectBestRelease` 在遍历时同时维护两个结果，最后**毕业优先于排名**：

```kotlin
val graduating = graduation?.takeIf { it.version.toString() != skipVersion }
return graduating ?: best
```

### 二.2 为什么毕业要压过排名，而不是在调用方处理

放在 `selectBestRelease` 里，是因为「哪个候选该被提供」本来就是这个函数的职责。
在调用方比较两个候选，会让 `UpdateService` 需要知道「毕业」这个概念，而它连
`ReleaseVersion` 的排序规则都不该关心。把规则留在纯函数里，也正是它能被单测覆盖的原因。

### 二.3 「忽略此版本」不能把预览渠道永久关掉

ADR-072 的「忽略此版本」会持久化一个版本号。如果人在毕业弹窗上按了忽略，
而毕业候选又压过排名，那么：

> 之后每次检查都算出毕业 → 每次都被 skip 掉 → 永远不提示任何东西。

预览渠道等于**被一条 skip 记录彻底关死**，连真正更新的 `1.8.3-rc.91` 也收不到。
所以 `skipVersion` 只抑制**毕业偏好**，不抑制正常排名：

```kotlin
val graduating = graduation?.takeIf { it.version.toString() != skipVersion }
return graduating ?: best      // ← 忽略毕业后落回排名结果
```

忽略 `1.8.2` 之后，检查更新会提示 `1.8.3-rc.91`。想回正式版仍然有一条路：
切到「正式版」渠道（ADR-081），或者下次正式版发布时再来一次毕业提示——
那时有更高版本的正式版，`skipVersion` 已经对不上了。

设置页的**状态行**不受影响：它读的是 `UpdateState`，忽略只作用于弹窗。

### 二.4 文案：毕业既不是「更新」也不是「退回」

三种提示现在是三个方向，措辞必须能区分：

| 场景 | 弹窗标题 | 含义 |
| --- | --- | --- |
| 普通更新 | 发现新版本 1.8.3-rc.91 | 有更新的东西 |
| 回退（ADR-081） | 退回正式版 1.8.1 | 我要离开预览序列 |
| **毕业（本 ADR）** | **正式版 1.8.2 已发布** | **我这个预览版的批次出货了** |

正文说明三件事：手上这个构建是该版本的候选版、装成正式版不会丢内容、
之后仍然可以继续接收更新的预览构建（否则人会以为换成正式版就退出预览渠道了）。
最后一句很重要：毕业**不是**渠道切换，设置里的「开发预览版」保持不变。

`UpdateState.Available` 与 `UpdatePrompt` 各新增 `isGraduation`（默认 `false`），
优先级高于 `isRollback`——两者互斥（一个要求候选更高，一个要求更低），
但判定的顺序必须固定，避免将来有人把它们写成并列分支。

## 三、R1 四问

1. **属于哪个模块？** 不新增模块。判定在既有 `update` 包（`:app`）；文案在 `:app` 的
   `strings.xml` 与 `:feature-settings` 的 `strings.xml`（设置页状态行）。
2. **依赖谁？谁依赖它？** 无新增模块依赖边。`tools/check-module-graph.sh` 的白名单不变。
3. **对外接口是什么？**
   - `selectBestRelease(json, channel, current, skipVersion)`：新增两个参数，`current` 必填。
     唯一生产调用方是 `UpdateService.fetchBestReleaseFromList`（已同步）。
   - 新增 `isStableGraduation(candidate, current)`。
   - `UpdateService.checkForUpdate` / `checkOnLaunch`：新增可选参数 `skipVersion`。
   - `UpdateState.Available` / `UpdatePrompt`：新增 `isGraduation`（带默认值，加法式）。
   - `UpdatePromptDialog`：新增 `isGraduation`（带默认值）。
4. **数据格式变更？** **无**。不触碰 DataStore 键、备份快照、发布链路、`versionCode`。
   `skipVersion` 复用既有的 `KEY_SKIPPED_UPDATE_VERSION`，语义收窄但键与类型不变。

## 四、代价与已知限制

- **`skipVersion` 现在要跟着每次检查走。** 它由调用方（`RootViewModel` / `SettingsViewModel`）
  读出来传进去，`UpdateService` 仍然不依赖存储。代价是两个调用点都要记得传，漏传的
  症状是「忽略过的毕业版本又弹出来」——比静默关死渠道轻，但仍是可感知的偏差。
- **毕业只在预览渠道发生。** 正式渠道的候选来自 `/releases/latest`，永远是正式版，
  没有 `current.isPrerelease` 的组合，这条规则对它恒为假——不影响 ADR-081。
- **一次毕业提示可能被跳过多次。** 忽略某个正式版后，直到出现更高的正式版才会再提。
  这是「忽略此版本」应有的语义，不是缺陷。
- **没有做「同时列出两个候选」的 UI。** 弹窗保持一次一个候选。选了优先提示正式版，
  就意味着在装上它之前看不到更新的预发行；装上之后下一次检查马上就能看到。
