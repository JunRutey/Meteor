# ADR-079 · 分支 CI、预发行通道与应用内双更新渠道

> 状态：已采纳。关联：[ADR-072](ADR-072-app-update-prompt-and-mirror-sources.md)（应用内更新链路）、
> [ADR-076](ADR-076-app-lock-crypto-binding-and-ci-split.md)（CI 拆分 R8 作业）、
> [ADR-066](ADR-066-in-app-changelog-sync-guard.md)（正式版发布说明的机器校验）。
>
> 本 ADR 只改 CI 配置、上架产物与 `:app` 的更新链路；档案格式、加密密钥、备份快照结构
> 与冻结接口一个字节未动（备份 JSON 只新增一个可选字段）。

## 一、问题

三件事被放在一起处理，因为它们的根因是同一个：仓库只有一条「push main + 打 tag」的路径。

1. **构建被重复执行**。同一个提交在一次评审里被编译三次：`CI` 的 debug 变体、
   `CI` 的 release 变体、`CodeQL` 的 `clean :app:assembleDebug --no-build-cache`；
   发版时 `Release` 再从零编译第四次。
2. **开发分支没有任何保护**。`ci.yml` 原先只在 `push: main` 时触发，功能分支在开 PR 之前
   完全不过 CI；`main` 也没有分支保护，可以直接推。R8 规则写错只有在 PR 才暴露，
   而 PR 可能根本没人开。
3. **只有一条发布通道**。要么发正式版，要么没有包可给测试用户。想验证一个修复，
   唯一路径是打正式版 tag 并写好发布说明——重了；而「打 tag 试一下」会把半成品
   推到所有人的自动更新里。

## 二、决定

### 二.1 三条构建通道，职责单一

> 本文用短名（`CI`/`Shrink`/`Prerelease`/`Release`/`CodeQL`/`Dependency submission`）指代工作流；
> 它们在 Actions 页面上的显示名带中文后缀，便于不点进去就能看懂：
> `CI · 快速校验`、`Shrink · R8 收缩与签名`、`Prerelease · 预发行发布`、
> `Release · 正式版发布`、`CodeQL · 安全扫描`、`Dependency submission · 依赖图提交`。
> 分支保护用的是 **job** 级显示名（`Module graph` 等），与工作流名无关，改名不影响门禁；
> 但 `prerelease.yml` 的 `on.workflow_run.workflows` 必须与 `shrink.yml` 的 `name:` 逐字一致。
>
> **§二.3 与 §二.6 的版本号基线已被 [ADR-080](ADR-080-prerelease-baseline-must-outrank-stable.md) 修正**：
> 预发行改用「下一个正式版号」作基线（`1.8.2-rc.87.x` 而不是 `1.8.1-rc.87.x`），
> 因为后者让预览渠道永远收不到自己的构建。本文其余结论仍然有效。

| 工作流 | 触发 | 产物 | 会不会发布 |
| --- | --- | --- | --- |
| `CI` | 任意分支 push、PR → main、手动 | debug APK、测试与 lint 报告 | 否 |
| `Shrink` | **仅** PR → main、`main` push、手动 | **R8 签名包** + `build-info.json` | 否（只上传构件） |
| `Prerelease` | `Shrink` 完成（`workflow_run`） | 复用上一环的构件 | 是，`prerelease: true` |
| `Release` | 推正式 tag、手动 | 从 tag 独立重建的签名包 | 是，正式版 |

**关键改动：预发行的包不是新建的，是 `Shrink` 已经产出的那一个。** `Prerelease` 只做
「验签 → 改名 → 建 Release」，因此一个 PR 在一次评审里只编译一次（debug + release），
而不再是「CI 编两次 + 发布再编一次」。

`CodeQL` 的重复构建**保留**：它需要追踪自己的编译过程（`build-mode: manual` +
`--no-build-cache`），复用一个已经编译好的构件拿不到任何数据。这是本次唯一承认的
无法消除的重复，代价是一次 `clean assembleDebug`。
`Dependency submission` 同样**保持独立**：它需要 `contents: write`，而 PR 触发的工作流
文件取自 PR 自身，把写权限作业放进一个 PR 可编辑的文件会破坏安全边界。

### 二.2 R8 单独成一个工作流，而不是 `CI` 里的一个条件作业

| 事件 | `CI`（light） | `Shrink`（R8） |
| --- | --- | --- |
| 开发分支 push | ✅ | **不触发** |
| PR（含草稿） | ✅ | ✅ |
| 合并到 `main` | ✅ | ✅（**必须签名**，缺 secret 直接失败） |
| 手动派发 | ✅ | ✅ |

第一版把 R8 写成 `ci.yml` 里带 `if:` 的作业，条件是「非草稿 PR / main / 手动」。
在真实 CI 里验证后发现这不成立，原因值得记下来：

**被 `if:` 跳过的作业仍然会发布一条 check run，而 GitHub 把 skipped 算作必选检查通过。**
于是「推开发分支 → 该作业被跳过」会在那个 commit 上留下 `Release shrink (R8) = skipped`；
之后基于同一 commit 开 PR 时，重复记录里只要有一条 skipped，分支保护在「跳过=通过」的语义下
就不再有意义（实测同一 SHA 上同时出现 `Release shrink (R8)` 的 `skipped` 与 `success` 两条记录）。

拆成独立工作流后，分支推送**根本不触发**这个工作流，因此**这个检查名只可能由一次真实的
R8 运行产生**，不存在歧义。代价是多一个 workflow 文件，换来的是门槛可以被证明。

草稿 PR 同样跑 R8：草稿是评审的预演，收缩规则与签名同样值得在那时验证，而它已经不再是
「省 3 分钟就会漏掉验证」的那种省法。

`Prerelease` 在 `Shrink` 绿了之后才触发（`workflow_run.conclusion == 'success'`），
所以「CI 绿了才发预发行」不是约定，而是链路结构。草稿仍然不发预发行——
那是「要不要对外发布」的问题，与「要不要验证」是两件事。

> **首次上线的一次性限制**：`workflow_run` 只对**默认分支上已存在**的工作流触发。
> 因此引入 `Prerelease` 的那一次 PR 本身不会产出预发行——它必须先合并到 `main`，
> 之后的每个 ready PR 才会走通这条链。这是一次性的引导成本，不是缺陷；
> 反过来看，这也保证了「发布逻辑」永远来自一个已经评审过、已在 `main` 上的文件。

### 二.3 版本协议：预发行的版本号由 CI 生成，`versionCode` 仍是手写

`app/build.gradle.kts` 接受 `-Pmeteor.versionName=`，并用与 `ReleaseVersion` 同形的正则校验：

| 通道 | tag | `versionName` | `versionCode` |
| --- | --- | --- | --- |
| 开发分支 | 无 | 文件中的值 | 文件中的值 |
| 预发行 | `v1.8.2-rc.82.ec8c49e` | `1.8.2-rc.82.ec8c49e` | 文件中的值（47） |
| 正式版 | `v1.8.2` | `1.8.2` | 文件中的值（48） |

- `base` 取构建时文件里的 `versionName` **再加一个 patch**（`1.8.1` → `1.8.2`，
  见 [ADR-080](ADR-080-prerelease-baseline-must-outrank-stable.md)），
  `rc.<PR 号>.<sha 前 7 位>` 由 CI 计算，写进 `build-info.json` 后由 `Prerelease`
  **重算并比对**，两边算错都会红。
- **`versionCode` 不用「提交数」。** 参考实现用 `git rev-list --count HEAD`，但这个仓库有
  多条功能分支：`main` 上的提交数与分支上的提交数不可比，合并、rebase 会让它**回退**，
  而 Android 拒绝降级安装。手写递增与 §18 的纪律一致，也没有这些问题。
- **由此得到最重要的一条不变量**：功能分支禁止改 `versionCode`/`versionName`（AGENTS.md §5 已有）。
  于是预发行与它基于的正式版**共享同一个 `versionCode`**，两者可以互相覆盖安装；
  装了预发行随时装得回正式版，而不是被系统以「降级」拒绝。
- 从 tag 发布正式版时，`versionName` 由 tag 去掉 `v` 得到，而不是读文件：
  重发旧 tag 必须复现当时的版本号。

### 二.4 多个预发行共存，每个 PR 一个

参考实现只保留**一个**全局滚动的预发行（新建前删旧的）。本仓库需要同时存在多个
（同时在评审的功能各有一个候选），所以改成**每个 PR 一个，PR 内只留最新**：

- 新构建发布前，按 `^v.*-rc\.<PR>\.[0-9a-f]{7,}$` 删除同一 PR 的旧 tag；
- 顺带清理**已关闭 PR** 的预发行（每次最多 20 个，避免把一次运行拖死）；
- 正则锚定在预发行的 tag 形状上，正式 tag（`v1.8.2`）永远匹配不到，**不可能被误删**。

### 二.5 安全不变量

1. **fork 的代码永不签名、永不发布。** `Prerelease` 要求
   `workflow_run.head_repository.full_name == github.repository`；`CI` 里签名步骤以
   `HAS_KEYSTORE` 探针为条件，fork PR 拿不到 secret 便只做 R8 验证。
2. **发布逻辑不受评审代码影响。** `Prerelease` 由 `workflow_run` 触发，取的是默认分支上的
   工作流文件，而不是 PR 里的版本。
3. **写权限作业不进 PR 可编辑的工作流。** 因此 `dependency-submission` 保持独立。
4. **预发行不进入正式更新链路。** `make_latest: false`；应用侧 `parseReleaseMetadata`
   在稳定渠道上拒绝 `prerelease`（既有行为，本次收紧为「按渠道」）。
5. **签名证书指纹集中在一处。** `tools/expected-signer.sha256` 由两条发布通道共同读取，
   不再各自硬编码——两份硬编码漂移时，症状是「某条通道静默发布错证书的包」。

### 二.6 应用内双渠道：运行期设置，不是编译期 flavour

参考实现用 Gradle flavour 把「Unstable / Preview / Stable」烧进 `BuildConfig`。
本仓库不这么做，原因是需求不同：**同一台设备需要在两个集合之间来回切换**，
而 flavour 意味着换渠道要换 APK——恰恰是更新功能本身无法完成的动作。

于是渠道是 DataStore 里的一项设置：

```kotlin
enum class UpdateChannel { STABLE, PRERELEASE }   // feature-settings
```

- `AppSettings.updateChannel` 默认 `STABLE`，**加法式**：升级后行为与之前完全一致。
- 稳定渠道仍打 `/releases/latest`（一次请求，语义正好是「最新的非草稿非预发行发布」）。
- 预发行渠道打 `/releases?per_page=50`，用 `selectBestRelease` 按**版本号**取最大，
  而不是按发布时间。列表端点按发布时间排序，两者不是一回事。
- 未知/损坏的存储值回落 `STABLE`；备份快照缺失该字段也回落 `STABLE`
  （一份 ADR-079 之前的备份不应把新设备带进预发行）。
- 该枚举按 `name` 持久化，因此依赖 `app/proguard-rules.pro` 的 `-keepclassmembers enum *`
  （§8.3 已在 CI 里校验）。`UpdateChannel` 是这条规则的第二个真实使用者。

**排序**（`1.8.1` < `1.8.2-rc.82.x` < `1.8.2`）：

- 「正式版用户不会被推荐预发行」由**渠道过滤**保证，不靠排序；
- 装了 `1.8.1` 的人切到预览渠道会收到 `1.8.2-rc.82`（这正是他要的）；
- 装了 `1.8.2-rc.82` 的人会收到 `1.8.2` 正式版（同一个 `versionCode`，可覆盖安装）。

> 最初这里写的是 `1.8.1-rc.82.x < 1.8.1`，并声称这是「有意的安全性」。
> 实测发现它同时让**预览渠道收不到自己的构建**——见
> [ADR-080](ADR-080-prerelease-baseline-must-outrank-stable.md)。

### 二.7 分支保护

`main` 启用保护（此前完全开放）：

- `required_status_checks.strict: true` —— **必须与 `main` 同步才能合并**，即用户要求的
  「基于 main 最新代码再过一遍 CI」由平台保证，而不是靠自觉；
- 必选检查：`Module graph`、`Build / Test / Lint`、`Release shrink (R8)`；
- `enforce_admins: false` —— 管理员可绕过（CI 自身故障时仍能救火）；
- 不允许强推、不允许删除分支。

> **「跳过」的语义**：GitHub 把 `success`、`skipped`、`neutral` 都算作通过必选检查，
> 只有**从未上报**（停在 `Expected`/`pending`）才会拦住合并。这是本次两处设计的根因：
>
> - **PR 触发不设 `paths-ignore`**：被路径过滤掉的 PR 会让必选检查永远停在 `Expected`，
>   把本该合入的 PR 卡死；
> - **R8 拆成独立工作流**（§二.2）：只要一个必经触发的作业能被 `if:` 跳过，
>   就会被跳过的那次「通过」污染门槛。不让它出现在会被跳过的工作流里，是唯一干净的做法。

## 三、R1 四问

1. **属于哪个模块？** 新增设置项落在 `:feature-settings`（与 `MediaPickerMode` 同位置），
   选版逻辑落在 `:app` 的 `update` 包，其余是 CI 配置。**不新增模块。**
2. **依赖谁？谁依赖它？是否单向、是否成环？** 依赖边零变化：
   `:app → :feature-settings` 早已存在，`ReleaseMetadata`/`UpdateService` 新增对
   `UpdateChannel` 的引用属于该既有边之内。`check-module-graph.sh` 只统计
   `project(":x")`，本次没有任何构建脚本的依赖改动。
3. **对外接口是否够窄？** `UpdateService` 的两个公开入口只是**加了带默认值的参数**
   （`checkOnLaunch(channel = STABLE)`、`checkForUpdate(manual, channel = STABLE)`），
   现有调用点不写参数也照常编译。`selectBestRelease`、`isPrereleaseVersionName` 都是
   `internal`。冻结接口（`core-crypto`/`core-storage`/`core-backup`/`feature-editor`/
   `feature-ai`/`core-index`）一个签名未动。
4. **数据格式变更？是否向后兼容？** DataStore 新增键 `update_channel`（缺省 `STABLE`）；
   备份快照新增可选字段 `updateChannel`（缺失回落 `STABLE`，旧备份仍可导入）；
   档案文件、加密格式、ProGuard 规则文字均不变。GitHub API 的解析新增 `channel` 字段，
   对外部数据只读不写。

## 四、后果

- PR 反馈更快：草稿与分支推送不再等 3 分钟以上的 R8；R8 仍然在每次转正式与本仓库合并时跑。
- 评审者拿到可直接安装的包：R8 收缩 + 签名，与实际发布会得到的东西一致。
- Releases 页面会多出预发行条目。清理是自动的（同 PR 替换 + 关闭 PR 清理），
  但页面确实比过去更"吵"。这是「允许多个预发行共存」的直接代价。
- 预发行与正式版**同包名**，因此**不能同时安装**。想要两套并存需要另立 ADR
  改 `applicationId`，那会分裂档案目录，不在本次范围内。
- 一个提交若既在分支上推、又开了 PR，light 会跑两次（约 3–4 分钟）。
  这是刻意的：`concurrency` 按事件分桶，避免 PR 的必选检查被分支推送的运行"取消"掉。
  无法保证取消方向的场景里，宁可多跑一次，也不让门槛变成不确定的。
- 发布正式版前必须先合入 `main` 并让 tag 指向 `main` 上的提交，否则 `Release` 直接失败。

## 五、不变量

- 没有服务端；预发行与正式版都只是 GitHub Releases。
- 应用内更新仍然只认 `github.com` 与本仓库的下载路径前缀，镜像只影响速度。
- 下载完整性三道门不变：GitHub digest → 同包名 → 同签名证书。
- 面向用户的新文案全部走 `strings.xml`，默认资源即中文。
- 预发行正文由 CI 用中文模板生成（提交标题取自本仓库的中文提交信息），
  **正式版仍必须手写 `docs/releases/<tag>.md`** 并通过 ADR-066 的交叉校验。
