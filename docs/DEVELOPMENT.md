# Meteor 开发手册

本文是 Meteor 的**唯一规范文档**。代码注释里出现的 `Meteor archive §N`、`档案 §N`、
`archive R1/R2` 全部指向本文的对应章节。若注释与本文冲突，以本文为准，并修正注释。

面向读者的分层：

| 你想做什么 | 读哪几节 |
|---|---|
| 第一次跑起来 / 提交代码 | §1、§2、§17、§18 |
| 新增一个功能 | §3、§8、§13、§14 |
| 改动磁盘格式 | §4、§5、§6、§7 |
| 改 UI / 动效 | §15 |
| 改 AI | §9、§16、`docs/AI.md` |

> 本文替代此前散落在各处的架构说明。历史决策仍在 [`docs/adr/`](adr/)，
> 但**ADR 是"当时为什么这么选"，本文是"现在必须怎么做"**。两者冲突时以本文为准。

---

## §1 项目定位与不变量

Meteor 是本地优先的个人记忆档案。以下不变量**任何改动都不得破坏**：

1. **没有服务端**。没有账号、没有自建后端、没有埋点、没有崩溃上报。
2. **档案内容静态加密**。正文 AES-256-GCM，密钥由 Android Keystore 保管、不可导出。
3. **密钥绑定设备**。换机后旧密钥不可恢复——这是设计，不是缺陷；换机唯一路径是明文备份（§7）。
4. **AI 默认关闭**，且只有用户显式开启并同意后才联网（`docs/AI.md`）。
5. **`allowBackup=false`**，不参与系统云备份。
6. **面向用户的文案一律中文**，且全部走 `strings.xml`（§17.1）。

改动若触及以上任一条，必须先写 ADR 并更新本文。

---

## §2 环境与验证闭环

### §2.1 本仓库不含 Gradle Wrapper

`gradle/` 下只有 `libs.versions.toml`，**没有** `gradlew`、`gradlew.bat`、`gradle/wrapper/`。
这是有意的：CI 通过 `gradle/actions/setup-gradle` 注入固定版本。

- CI 使用的 Gradle 版本：**9.9.4**（`.github/workflows/` 下 `ci.yml`、`shrink.yml`、
  `codeql.yml`、`release.yml`、`dependency-submission.yml` 五处一致；
  `prerelease.yml` 不含 Gradle）。
- AGP 9.5.x 的最低要求是 Gradle 9.6.0（升级记录见 [ADR-077](adr/ADR-077-agp9-build-chain-upgrade.md)），
  升级 AGP 时必须同步核对这五个 workflow。
- 本地想构建的话，自行安装 ≥9.9.4 的 Gradle 并直接执行 `gradle <task>`。

### §2.2 验证以 CI 为准

**合并前的唯一验收标准是 GitHub Actions 绿灯。**

```bash
gh run list --limit 5
gh run view <run-id> --log-failed
```

- CI 未绿**不允许**声称改动完成。
- 本地构建只是开发期辅助手段，不能替代 CI 结论。
- 维护者本机（JDK 17 / 仅 android-35）与 CI 环境不一致，因此**在那台机器上不启动 Gradle**；
  这条是个人环境限制，不是仓库级规范，其他开发者可自由本地构建。

### §2.3 六个工作流分别做什么

Actions 页面上看到的就是这六个（外加 `Dependabot Updates`，它由
`.github/dependabot.yml` 驱动，不是我们写的工作流）。工作流的显示名都带中文后缀，
这样列表里不用点进去就能看懂：

| 工作流（显示名） | 一句话用途 | 什么时候跑 | 产出 |
| --- | --- | --- | --- |
| `CI · 快速校验` | 开发期快速反馈 | 任意分支推送、PR、手动 | 调试包 + 测试/lint 报告 |
| `Shrink · R8 收缩与签名` | 真正的发包前验证 | **仅** PR（含草稿）、`main` 推送、手动 | R8 签名包 + `build-info.json` |
| `Prerelease · 预发行发布` | 把 Prerelease 发出去 | `Shrink` 成功后自动 | 一条 `prerelease: true` 的 Release |
| `Release · 正式版发布` | 发正式版 | 推 `v<major>.<minor>.<patch>` tag、手动 | 正式 Release（累积保留） |
| `CodeQL · 安全扫描` | 静态安全扫描 | 推 `main`、PR、每周定时、手动 | CodeQL 告警 |
| `Dependency submission · 依赖图提交` | 给 Dependabot 喂材料 | 推 `main`、每周定时、手动 | 提交到依赖图 |

下面三节是各自的细节。为什么 R8 不放在 `CI` 里，见 §2.5。

#### `CI · 快速校验` 的三个 job（[ADR-079](adr/ADR-079-branch-ci-and-prerelease-channels.md)）

1. `module-graph`（显示名 `Module graph`）— 只跑 `tools/check-module-graph.sh`，不启动 Gradle。
   校验 §3 的依赖边。
2. `workflow-lint`（显示名 `Workflow lint`）— 用 `actionlint` 检查 `.github/workflows/` 自身。
   一个写错的 `if:`/`needs:` 以前表现为「作业被静默跳过」，现在会红。
3. `verify`（显示名 `Build / Test / Lint`）— 一条 Gradle 命令，`needs: module-graph`：

```bash
gradle :app:assembleDebug testDebugUnitTest :app:lintDebug --stacktrace --no-daemon
```

R8 那条线在**另一个工作流** `Shrink · R8 收缩与签名` 里（[ADR-079](adr/ADR-079-branch-ci-and-prerelease-channels.md) §二.2）：

`release-shrink`（显示名 `Release shrink (R8)`）— **只在 PR、`main` 推送与手动派发时触发**，
开发分支推送根本不启动这个工作流：

```bash
gradle :app:assembleRelease -Pmeteor.versionName=<预发行或正式版版本号> --stacktrace --no-daemon
```

随后依次校验：`app/proguard-rules.pro` 仍保留 `-keepclassmembers enum *`（§8.3）、
APK 里读回的 `versionName` 与注入值一致、`main` 上必须已签名；
最后把 APK 与 `build-info.json` 作为 `meteor-release-apk` 构件上传。

`Prerelease · 预发行发布` 依赖的是 `Shrink` 的成功（不是 `CI`）：它要的就是那个 R8 构件，
而「`Shrink` 绿」本身就等价于「R8 在这个 commit 上跑通了」。
改名时必须同步改 `prerelease.yml` 里的 `on.workflow_run.workflows`，否则预发行会静默停摆。

### §2.4 分支、PR 与门禁

`main` 受分支保护（[ADR-079](adr/ADR-079-branch-ci-and-prerelease-channels.md)）：

- 只能经 PR 合入，且 **PR 必须与 `main` 同步**（`required_status_checks.strict`）。
  这条由平台强制，意味着「基于最新 main 再过一遍 CI」不需要靠自觉。
- 必选检查：`Module graph`、`Build / Test / Lint`、`Release shrink (R8)`。
  **改这三处 `name:` 之前必须先改保护规则**，否则 `main` 会直接推不上去。
- 管理员可绕过（`enforce_admins: false`），仅供 CI 自身故障时救火。
- 不允许强推、不允许删除 `main`。

功能分支（`feat/<name>`）的流程：

1. 推分支 → 只跑 `CI · 快速校验`（`Module graph` + `Workflow lint` + `Build / Test / Lint`），不等 R8；
2. 开 **草稿** PR → `Shrink · R8 收缩与签名` 照常跑 R8（草稿不发预发行，但要验证收缩规则）；
3. 转**正式** PR → `Prerelease · 预发行发布` 在 `Shrink` 绿了之后自动生成一条预发行（§18.4）；
4. 合并后 `main` 上再跑一次全量（含 R8），且必须签名。

### §2.5 为什么 R8 必须是独立工作流

这一节记的是**实测踩到的坑**，不是设计偏好。

第一版把 R8 写成 `ci.yml` 里带 `if:` 的作业（草稿、分支推送都跳过）。实测结果是：
**被 `if:` 跳过的作业仍然会发布一条 check run，而 GitHub 把 `skipped` 算作必选检查通过。**
于是同一个 commit 上同时出现了 `Release shrink (R8)` 的 `skipped`（来自分支推送）
和 `success`（来自 PR）两条记录——门槛可以被那条跳过记录满足。

因此 `Release shrink (R8)` 挪进「分支推送根本不触发」的 `shrink.yml`：
这个检查名只可能由一次真实的 R8 运行产生。

同一条语义还决定了两处细节：

- **PR 触发不设 `paths-ignore`**：被路径过滤掉的 PR 会让必选检查**从未上报**，
  停在 `Expected` 一直卡住合并。`skipped` 算通过、`Expected` 算卡住，两个都不能用。
- **草稿 PR 也跑 R8**：草稿跳过一次，就会在同一个 SHA 上留下可被利用的记录。

> 推论：以后新增必选检查时，先确认它在**每一条能合入的路径**上都会产生一条
> 真实结论，而不是靠 `if:` 跳过。

### §2.6 配置缓存的取舍

`gradle.properties` 里 `org.gradle.configuration-cache=true`，并用
`org.gradle.configuration-cache.problems=warn` 兜底：配置缓存是优化项，不是正确性要求，
某个第三方插件暂时不兼容时应该只是少一次复用，而不是让整条流水线红掉。
若某次改动确实需要关闭（例如排查奇怪的任务图差异），用命令行 `--no-configuration-cache` 临时关，
不要改仓库里的默认值。

同一取舍下的另外两个开关（[ADR-077](adr/ADR-077-agp9-build-chain-upgrade.md)）：
`org.gradle.configuration-cache.parallel=true` 让缓存条目并行存取（Gradle 9.x 孵化特性），
`org.gradle.tooling.parallel=true` 并行化 Tooling API 动作（只影响 IDE sync）。
两者都是纯优化，出问题时同样降级处理而不是硬撑。
**Isolated Projects 暂不启用**：Gradle 9.9 里仍属实验性、违规即硬失败，
不适合无人值守的 CI 首发；启用与否需另写 ADR。

---

## §3 模块图与依赖方向（R1）

### §3.1 允许的依赖边

**这张表是唯一的真相来源**，由 `tools/check-module-graph.sh` 在 CI 第一步强制。
新增任何一条边 = 改架构 = 先写 ADR 并更新本节。

```
app                 → feature-settings, feature-calendar, feature-editor, feature-people,
                      feature-gallery, feature-media, feature-question, feature-ai,
                      core-backup, core-storage, core-crypto, core-time, core-notify,
                      core-log, core-index, core-ui
feature-settings    → core-crypto, core-backup, core-ui
feature-calendar    → core-storage, core-ui
feature-editor      → core-storage, feature-media, core-ui
feature-people      → core-storage, feature-editor, feature-media, core-ui
feature-question    → feature-editor, core-ui
feature-ai          → core-storage, core-ui
feature-media       → core-storage, core-ui
feature-gallery     → feature-media, core-ui
core-backup         → core-storage, core-crypto
core-index          → core-storage
core-storage        → core-crypto, core-time
core-crypto         → （叶子）
core-time           → （叶子）
core-notify         → （叶子）
core-log            → （叶子）
core-ui             → （叶子）
```

`core-ui` 是 [ADR-085](adr/ADR-085-core-ui-depth-module.md) 新增的共享层级 / 阴影模块：
只有层级 token、两个绘制 modifier 与一组背景模糊原语（[ADR-088](adr/ADR-088-floating-bar-and-backdrop-blur.md)），
是叶子，不依赖任何 Meteor 模块。

### §3.2 准入四问

新增任何功能前，先书面回答；答不上来就不写代码：

1. 属于哪个模块？新增模块还是并入现有模块？
2. 依赖谁？谁依赖它？是否单向？是否成环？
3. 对外接口是什么？是否足够窄？
4. 是否有数据格式变更？是否向后兼容？

**目标不是"每个模块都能被整体摘掉"，而是"单个功能的改动不要把整个应用弄坏"。**

判据：依赖单向、无环；跨模块只走窄接口；不出现一个 feature 直接摸另一个 feature 的内部实现。

### §3.3 已知的边界瑕疵

这些是**现存**问题，改动相关代码时不要扩大它们：

- `feature-media` 事实上是共享 UI 工具包（`MediaThumb`、`VideoPlayerCard`、
  `AudioPlayerCard`、`MediaGlyph` 被 `feature-gallery`/`feature-editor`/`feature-people`
  共同依赖），但仍叫 `feature-*`。它的 Composable 签名改动会同时影响三个模块。
  ADR-078 之后 `MediaGlyph`/`MediaGlyphKind` 与 `formatMediaDuration` 是**唯一**的手绘
  图标与时长格式化来源：`feature-gallery` 原有的 `GalleryIcons.kt` 已删除，
  不要再在别的模块里复制一套同形图标。
- `feature-people` 直接 import `feature-editor` 的 `MarkdownPreview`/`MediaBlockState`，
  这是渲染实现细节而非窄接口。
- `feature-question` 同样为了「回答像记日记一样有编辑 / 预览」而 import `feature-editor`
  的 `MarkdownField`/`MarkdownPreview`，性质与上一条相同，是既有瑕疵的又一例而非新问题。
- `feature-settings` 在 `build.gradle.kts` 里以 `api(...)` 声明了 `core-crypto` 与
  `core-backup`，但模块内**没有任何** `AppLock`/`BackupModule`/`FileCrypto` 类型引用
  （它只存了一个 `appLockEnabled: Boolean` 偏好）。这两条边是声明了却没用的，
  删掉它们是安全的（`check-module-graph.sh` 只校验"用到的边必须已声明"，
  不校验"声明的边必须被用到"），但属于改架构，要单独一次提交。
- `:app` 承担了约三分之一的 Kotlin 代码量，其中 `ui/life/ChineseLunarCalendar.kt` 与
  `ui/life/LunarYearTable.kt` 是纯历法算法，按职责应属 `core-time`。

### §3.4 已废止：R3「模块必须可整体移除」

不再要求任何模块能被摘掉，CI 也不验证。为它服务的 `-Pmeteor.excludeModules` 开关、
条件源码集与替身实现已全部删除，模块一律无条件参与构建。将来若确实需要按需裁剪的构建，
另写 ADR 重新引入。

---

## §4 档案布局

物理布局由 `StorageLayout`（`core-storage`）定义，纯路径运算、无 IO。

```
filesDir/
├── 我的人生/                          ← StorageLayout.ROOT_NAME
│   ├── 记忆档案/                      ← ARCHIVE
│   │   ├── 自己/                      ← SELF
│   │   │   ├── profile.md
│   │   │   └── birth_profile.bin      ← 出生日期密文（ADR-040）
│   │   └── 人际关系/<person_id>/       ← RELATIONS
│   │       └── profile.md
│   ├── 时光轴/心情/                    ← TIMELINE / MOOD
│   │   ├── <yyyy-MM-dd>.md            ← 当天心情
│   │   └── 日记/<yyyy>/<yyyy-MM-dd>.md ← 日记正文
│   ├── 每日一问/<id>.bin              ← QUESTIONS（ADR-068，加密 JSON，非记录）
│   ├── 数字遗产/                      ← LEGACY
│   │   ├── 聊天记录/<person_id>/<yyyy-MM-dd>.md
│   │   ├── 图片/<owner>/<uuid>.enc     ← 编辑器插图；v3 分块帧（ADR-067），旧整文件密文仍可读
│   │   ├── 附件/<owner>/<id>.{data,meta,text}.enc
│   │   ├── 媒体/<owner>/<id>.{data,meta,thumb}.enc  ← ADR-052 起的新媒体
│   │   ├── 数字人格/<person_id>/persona.md
│   │   └── AI对话/                     ← sessions/<id>.bin、旧版 <scope>.bin
│   └── 设置/                          ← SETTINGS
│       ├── backup-settings.json       ← 加密设置快照（ADR-040）
│       └── media-manifest.json        ← 仅存在于导出 zip 内（§7）
├── logs/meteor-<yyyy-MM-dd>.log
├── media_key.bin                      ← 媒体数据密钥的 Keystore 包裹体（ADR-063）
└── bak/meteor-<yyyyMMdd-HHmmss>.zip   ← 滚动快照
```

### §4.1 路径安全

- `person_id` 必须是 `^[A-Za-z0-9_-]{1,64}$`，否则 `require` 失败。这是防目录穿越的唯一关口，
  `StorageLayout.requirePerson` 是唯一实现。
- 媒体/附件 id 必须是 32 位小写十六进制。
- `owner` 目录名为 `_self` 表示不属于任何人物。

### §4.2 为什么目录用随机 id

ADR-014：冻结的 `StorageRouter.route(personId, type, date)` 没有"显示名"参数，
所以人物目录只能用 `person_id`。`display_name` 只存在于密文里——这是唯一不把通讯录
泄漏到文件系统的放法。

---

## §5 数据格式

### §5.1 记录文件与 frontmatter

记录文件 = `---` 围栏 + **恰好五个明文键** + `---` 围栏 + payload。实现：`Frontmatter`、`DocumentCodec`。

```
---
meteor-enc: aes-gcm-v1
person_id: 3f2a9c1e8b7d4a5f6c0e9d8b7a6f5e4d
type: diary
timestamp: 2025-03-14T13:30:07Z
source: user
---
<base64 的 AES-GCM 密文>
```

键：

| 键 | 必填 | 说明 |
|---|---|---|
| `meteor-enc` | 是 | `aes-gcm-v1`（应用内）或 `plaintext`（备份 zip 内） |
| `person_id` | 否 | 空串解析为 `null`；非空必须是合法 id |
| `type` | 是 | `profile` / `chat_log` / `diary` / `persona` / `mood` |
| `timestamp` | 是 | `ISO_OFFSET_DATE_TIME`，**归一化到 UTC** |
| `source` | 是 | `user` / `meteor-ai` |

**除这五个键以外，任何字段都不得进入 frontmatter。** 显示名、关系、正文一律进密文。

- `Frontmatter.split` 对"不是我们的文件"返回 `null`（缺围栏、缺必填键、未知 scheme、
  时间戳无法解析），调用方把 `null` 当作"不是我们的"处理，**不做修复尝试**。
- `type`/`source` 存的是 `wire` 值（英文），不是枚举名——枚举名会被 R8 重命名（§8.3）。
- `DocumentCodec.encode` **每次写入都重新打时间水印**，所以相同正文不会产生相同密文。

### §5.2 不带 frontmatter 的二进制

图片、媒体、附件、AI 会话、出生日期、设置快照都**没有** frontmatter——它们的归属由目录决定，
文件名是随机 token，路径本身不泄漏内容。

**图片**（`ImageStore`，`meteor://image/<token>`，ADR-067）：
`数字遗产/图片/<owner>/<uuid>.enc`，**v3 分块帧**（magic `0x494D4147`（`"IMAG"`）），
无元数据侧车。读取先嗅探前 4 字节：`IMAG` 走分块帧并按版本选密钥，否则按旧版整文件
AES-GCM 密文用 Keystore 主密钥解。写入用同目录 `.part` 临时文件后原子改名。

**媒体**（`MediaStore`，ADR-052，`meteor://media/<id>`）：
`数字遗产/媒体/<owner>/` 下三件套

| 文件 | 内容 |
|---|---|
| `<id>.data.enc` | 分块加密的原始字节，magic `0x4D454449`（`"MEDI"`） |
| `<id>.meta.enc` | 元数据，magic `0x4D4D4554`（`"MMET"`），version 2 |
| `<id>.thumb.enc` | 可选 PNG 缩略图 |

写入用 `.data.part` / `.meta.part` / `.thumb.part` 临时文件后 rename。

**附件**（`AttachmentStore`，`meteor://file/<id>`，ADR-067）：
`数字遗产/附件/<owner>/` 下 `<id>.data.enc`（magic `"MATT"`，**v3 分块帧**）、
`<id>.meta.enc`（magic `"MAMD"`）、`<id>.text.enc`（导入时抽取的文本，上限 2 MiB）。

**载荷与派生文件的密钥边界**（ADR-067）：三类载荷（`data.enc` 与图片 `.enc`）都用
**媒体数据密钥** + v3 分块帧；**派生小文件**（`.meta.enc`、`.thumb.enc`、`.text.enc`）
与全部文本内容继续用 **Keystore 主密钥**。理由见 [ADR-067 §三.2](adr/ADR-067-unified-binary-payload-encryption.md)。

### §5.3 分块加密帧

`ChunkedEncryptedFile`（`internal`，但格式必须稳定）：

```
int magic | int version
repeat: int encryptedSize | AES-GCM(int chunkIndex | chunkBytes)
int 0                     ← 结束标记
```

| version | 分块大小 | 密钥 | 写入方 |
|---|---|---|---|
| 1 | 1 MiB | Keystore 主密钥 | 旧附件（只读） |
| 2 | 10 MiB | Keystore 主密钥 | 旧媒体（只读） |
| 3 | 10 MiB | 媒体二级密钥（§6.1） | 媒体、附件、图片 |

`MIN_ENCRYPTED_CHUNK_SIZE = 29`（1 字节 nonce 长度 + 12 nonce + 16 tag）。
读取时必须同时支持 v1/v2/v3——**新增版本号可以，改旧版本语义不行**。

**读缓冲按需增长**（ADR-067）：逻辑分块大小由版本决定，但写入侧缓冲从 256 KiB 起翻倍，
最多到逻辑大小。小载荷（一张插图）不会预留整块 10 MiB，而大文件的分块边界与固定缓冲完全一致。

### §5.4 密文信封

`AesGcmFileCrypto`：`[ivLength:1][iv:12][ciphertext‖tag]`。GCM tag 128 位，
读取时接受 12–16 字节 nonce。`transformation = "AES/GCM/NoPadding"`。

### §5.5 其他格式

| 内容 | 位置 | 格式 |
|---|---|---|
| 人物档案正文 | `profile.md` 密文内 | `name:` / `relation:` / `note:` / `tags:` 四行，`---` 后是 Markdown 正文 |
| 心情 | `时光轴/心情/<date>.md` | 一行一个 code，最多 3 个 |
| 时间水印 | 正文密文内 | `<!-- meteor-sig: <ISO_OFFSET_DATE_TIME> -->` |
| AI 会话 | `AI对话/sessions/<id>.bin` | 加密 JSON，`{"version":2,...}` |
| AI 旧会话 | `AI对话/<scope>.bin` | `v1 \t u\|a \t <epochMillis> \t <Base64(UTF-8)>` |
| 每日一问 | `每日一问/<id>.bin` | 加密 JSON，`{"version":1,"id","text","createdAt","askedOn","reminders","answers"}`（ADR-068 / ADR-070） |
| 索引库 | `databases/meteor_index.db` | §9.3 |

**每日一问（`QuestionStore`，ADR-068）**：一问题一文件，随机 32 位十六进制 id，
用 **Keystore 主密钥**（不是媒体数据密钥——它是几百字节文本，没有并行收益）。
`reminders` 只存**待触发**的时刻：闹钟投递即移除，通知按钮追加新的。`.bin` 后缀让它
不进 `RecordScanner`（只认 `.md`），所以问题与回答**不进搜索索引，也不成为 AI 档案证据**。

`askedOn` 是问题**所属的日期**（ADR-070）：日历日卡片按这一天决定打开已有问题还是
带日期的新建（可补写过去某天），与 `createdAt`（真正写下的时刻）分开。它是 JSON 里
的可选字段；旧文件没有它，读取时按 `createdAt` 在设备时区派生，写入时补上，**格式版本
仍是 1**。同一天可以有多条问题：日历入口取最后创建的一条，其余在侧边栏的总览里。

---

## §6 密钥与凭据

### §6.1 密钥层级

```
Android Keystore（不可导出）
└── meteor_file_key（AES-256-GCM）      ← KeystoreKeyStore.DEFAULT_ALIAS
    ├── 直接加密：记录正文、AI 会话、出生日期、设置快照
    ├── 直接加密：媒体/附件的派生小文件（.meta.enc、.thumb.enc、.text.enc）
    └── 包裹 media_key.bin（32 字节随机密钥）  ← MediaKeyStore
        └── 加密：媒体、附件、图片的载荷（v3 分块帧，ADR-067）
```

二级媒体密钥（ADR-063）的意义：二进制载荷量大、分块多，用非 Keystore 密钥可并行加解密，
避免每次分块都走 Keystore 往返。[ADR-067](adr/ADR-067-unified-binary-payload-encryption.md)
把它的适用范围从「仅媒体」扩展到**全部二进制载荷**（媒体、附件、旧版图片）。

**派生小文件与文本内容不走 MK**：边车和缩略图很小，并行无收益；更重要的是，相册要列条目
就得先解边车，若边车也用 MK，`media_key.bin` 损坏会让整个相册连条目都列不出来。

**`MediaKeyStore.key()` 遇到损坏的密钥文件会抛 `IllegalStateException`，绝不重新生成**——
重新生成会让所有既有载荷永久无法解密。

### §6.2 命名空间隔离

不同用途的凭据必须放在**不同的** `EncryptedSharedPreferences` 命名空间，
否则清理一处会误删另一处：

| 命名空间 | 常量 | 用途 |
|---|---|---|
| `meteor_ai_credentials_v2` | `PrefsStringStore.DEFAULT_PREFS_NAME` | AI API Key（当前） |
| `meteor_ai_credentials` | 旧版 | AI API Key（仅迁移用） |
| `meteor_app_lock` | `EncryptedPrefsAppLock.PREFS_NAME` | 应用锁开关 `app_lock_enabled` 与加密证明 `app_lock_proof` |

新增凭据类型必须新建命名空间，不得复用上面任何一个。

### §6.3 线程与错误约定

| API | 线程 | 失败行为 |
|---|---|---|
| `FileCrypto.encrypt/decrypt` | 调用方决定，阻塞 | `decrypt` 抛 `CryptoException`，绝不返回部分数据 |
| `KeyStoreSecretStore.get` | 任意 | 返回 `null`，**从不抛** |
| `AppLock.unlock` | **必须主线程** | 返回 `false`，绝不静默放行 |
| `MediaKeyStore.key` | 任意，线程安全 | 损坏时抛异常，绝不重生成 |
| 媒体/附件/图片的 `copyDecrypted` | 调用方决定，阻塞 | 找不到载荷时抛异常；`load` 类方法返回 `null` |

**应用锁是身份门禁，不是加密边界**：文件密钥不绑定生物识别，应用锁只决定谁能看到界面。
没有可用生物识别时回退到锁屏 PIN/图案/密码；两者都没有时应用锁无法开启。

**应用锁的密钥绑定（CWE-287）**：`EncryptedPrefsAppLock` 用一把
`setUserAuthenticationRequired(true)` 的 Keystore 密钥（别名 `meteor_app_lock_key`，
与 `meteor_file_key` 无关、也不参与文件加密），把 prompt 的 `CryptoObject` 与一次真实的
Keystore 操作绑在一起：解锁等于"用这把密钥解开 `app_lock_proof`"，而不等于
"回调说成功了"。这样 hook 直接调用回调拿不到任何东西，CodeQL 的
`java/android/insecure-local-authentication` 也随之消失。

绑定只在 API 30+ 可用（per-use 设备凭据授权从 API 30 开始），降级规则集中在
`LockAuthMode.chooseAuthMode`，有单测覆盖：

| 条件 | 模式 | 后果 |
|---|---|---|
| SDK < 30 | `PLAIN` | 不绑 `CryptoObject`，只用系统 prompt。设备凭据在旧版本无法参与 per-use 授权，绑了就等于锁死没录指纹的用户 |
| 设备只有 Class 2 生物识别 | `PLAIN` | `CryptoObject` 不接受弱生物识别 |
| SDK ≥ 30 且未存证明 | `ENROLL` | 首次解锁顺手把证明加密存进 `app_lock_proof` |
| SDK ≥ 30 且已存证明 | `VERIFY` | 只有解出已知明文才放行 |

密钥被新录入的生物识别作废时（`KeyPermanentlyInvalidatedException`）不报错、不锁死：
清掉旧证明与原密钥，按当前录入重新 `ENROLL` 一次。**降级永远好过把主人挡在自己档案外面。**
关闭应用锁会一并删除证明，避免重新开启时跳过登记。

---

## §7 备份

### §7.1 为什么是明文

密钥绑定设备、不可导出，所以跨设备恢复只能靠明文 zip。UI **必须**在导出前警告
（`backup_warning_body`），这是硬要求。

### §7.2 冻结契约

`BackupModule` 是冻结接口（§8）。三个 suspend 方法都在内部切到 `Dispatchers.IO`，
**返回 `Failure` 而不是抛异常**。`listBackups()` 是阻塞的非 suspend 方法，调用方自己挪到 IO。

### §7.3 导出 zip 结构

```
我的人生/<archive-relative path>              ← StorageRouter 写的记录，plaintext scheme
我的人生/数字遗产/媒体/<owner>/<id>.<ext>       ← 媒体解密为明文（有媒体时）
我的人生/数字遗产/媒体/<owner>/<id>.thumb.png
我的人生/设置/media-manifest.json              ← 有媒体时才写
```

**兼容性判据**：只有当 zip 内存在**精确名为** `设置/media-manifest.json` 的条目时，
才走媒体感知的恢复路径；否则完全走旧路径。没有媒体的旧备份结构一字不变。

### §7.4 恢复顺序

**先恢复记录，再恢复媒体**（从剥掉媒体的副本恢复记录）。顺序反了的话，冻结的
`StorageRouter` 会把解密后的 payload 重新加密一遍。

### §7.5 清单格式

```json
{"version": 1, "media": [{"id", "kind", "fileName", "mimeType", "personId",
                          "sourceDate", "durationMs", "width", "height",
                          "path", "thumbnailPath"}]}
```

`path` / `thumbnailPath` 是档案根相对路径，**必须以 `数字遗产/媒体/` 开头**，
否则拒绝（防穿越）。恢复上限：清单 16 MiB、单缩略图 4 MiB、缩略图总量 64 MiB。

### §7.6 不进备份的东西

API Key、应用锁、禁止截屏、AI 同意状态。它们要么是本机凭据，要么是设备绑定行为。

### §7.7 滚动快照

`filesDir/bak/meteor-yyyyMMdd-HHmmss.zip`，保留条数由 `BackupRetentionProvider` 提供
（`core-backup` 不能依赖 `feature-settings`，所以用注入的函数式接口）。

---

## §8 冻结接口（R2）

### §8.1 冻结清单

以下**签名不得修改**。新增能力只能：新增模块，或新增**带默认实现**的方法。改签名必须先写 ADR。

| 接口 | 文件 | 标记行 |
|---|---|---|
| `FileCrypto` | `core/crypto/.../CryptoContracts.kt` | §8 标记 |
| `AppLock` | `core/crypto/.../CryptoContracts.kt` | §8 标记 |
| `StorageRouter` | `core/storage/.../StorageRouter.kt:8` | §8 标记 |
| `BackupModule` | `core/backup/.../BackupModule.kt:26` | §8 标记 |
| `IndexModule` | `core/index/.../IndexModule.kt:9` | §8 标记 |
| `EditorModule` | `feature/editor/.../EditorModule.kt:8` | §8 标记 |
| `AiModule` | `feature/ai/.../AiModule.kt:8` | §8 标记 |

> **待办**：`BackupModule.kt:26` 的注释写的是 `§7`，与其余六处的 `§8` 不一致。
> 本节是权威编号，代码注释应统一为 `§8`。

### §8.2 合规的扩展方式

已经这样用过的先例：

- `AppLock.isAuthenticationAvailable()` 与 `AppLock.lock()` —— 带默认实现的新增方法。
- `AiModule.chatStreaming` —— 带默认体。
- `IndexUpdater` —— 新增独立接口，而非改 `IndexModule`。
- `MediaStore.findByHash` / `restore` / `openDecrypted` —— 带默认实现的新增方法。
- `ImageStore.copyDecrypted` / `restore`、`AttachmentStore.openDecrypted` —— 带默认实现的
  新增方法（ADR-067），七个冻结接口的签名一个字符未动。

### §8.3 R8 与持久化枚举名

**枚举名是数据格式，不是实现细节。** 以下枚举按 `valueOf(name)` 字符串读写磁盘：

`MediaKind`、`SearchBackend`、`DarkMode`、`FontScale`、`MediaPickerMode`。

因此 `app/proguard-rules.pro` **必须**保留：

```proguard
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    <fields>;
}
```

删掉这条 = 升级后所有旧档案与旧偏好静默读不回来。新增任何"按名字存盘"的枚举，
都必须确认这条规则仍在。

### §8.4 依赖漏洞扫描链路

两件事容易混在一起看，其实是两条完全不同的链路：

- **源码级**问题看 `Security → Code scanning`，由 `.github/workflows/codeql.yml` 产出。
- **依赖级**问题看 `Security → Dependabot alerts`，需要先把依赖图提交上去，也就是下表。

下表描述后者：

| 环节 | 由谁负责 | 说明 |
|---|---|---|
| 产出依赖图 | `.github/workflows/dependency-submission.yml` | 每次推 `main`、每周一各跑一次，提交 Gradle 解析出的完整依赖图 |
| 比对漏洞库 | GitHub Dependabot | 依赖图里出现已知漏洞时给出 alert |
| 升级依赖 | 人工 | 见下 |

**为什么 Gradle 依赖不由 Dependabot 提 PR**：AGENTS.md §5 要求 AGP / Kotlin / Gradle /
Compose BOM 的升级单独成一次提交并写明理由，机器人写不了那个理由。`.github/dependabot.yml`
因此只自动升级 GitHub Actions —— 那类改动是机械的，只影响 CI。

判据：`Security → Code scanning` 为空不等于"没有漏洞"，只等于"源码没查出问题"；
依赖漏洞要看 `Security → Dependabot alerts`，而它只有在依赖图被提交过之后才有内容。
新增依赖后若怀疑没被扫到，先确认依赖图里有这个包。

**告警分类：先分清"进 APK 的"还是"只在构建机器上的"。**
依赖图把项目配置与构建工具链（AGP、KSP/Hilt 处理器、Gradle 插件）一起解析，
所以一次性能冒出几十条告警，绝大多数不进 APK。收到告警先问一句：

| 归属 | 例子 | 处理路径 |
|---|---|---|
| **运行时**（进 APK） | `guava`←media3、`tink`←security-crypto | 直接升版本或加约束；这是真正会影响用户的风险 |
| **仅测试** | `org.json`←`testImplementation` | 升版本即可，不进 APK |
| **构建工具链** | `netty`/`bouncycastle`/`commons-compress`←AGP、`kotlin-gradle-plugin` | 只在构建 JVM 里跑，不进 APK；只能靠升 AGP/Kotlin/Gradle 消掉，而那按 AGENTS.md §5 必须单独提交 |

判断"进不进 APK"的方法：在依赖图里从该包沿 `DEPENDS_ON` 反向追到
`com.github.JunRutey/Meteor`，看路径上有没有 `com.android.tools.*`、
`io.grpc`、`dagger-spi` 这类构建期坐标 —— 有就基本是工具链噪声。
`core-crypto` 与 `feature-media` 的运行时依赖（`guava`、`tink`）是例外，它们确实进 APK。

---

## §9 索引

### §9.1 定位

索引是**派生数据**，不是真相来源。删掉数据库永远不会丢数据，`rebuild()` 会重建。

`MeteorIndex` 通过 `RecordScanner` 拿 `Document`，**从不直接读文件、从不碰密钥**。

### §9.2 重建策略

- 重建在解锁后由 `IndexSearchService` 触发，串行化在 `Mutex` 上。
- 连续失败采用指数退避（`consecutiveFailures` / `blockedUntilMillis`）。
- `upsert`/`remove` 有 `Mutex`；`search`/`overview` 没有。

### §9.3 库格式

`meteor_index.db`，schema `VERSION = 2`。表：`records`、`meta`、`records_fts`（虚拟表）。
升级**和降级**都直接 drop 重建。

- `record_id` = `SHA-256(sourcePath)` 的前 32 位十六进制，稳定且幂等。
- FTS5 用 `unicode61`；FTS4 用 `notindexed=record_id, tokenize=unicode61`；
  实际后端记在 `meta` 表的 `backend` 键里。
- **排序在 Kotlin 里算**（`TextMatcher.countMatches`），不在 SQL 里，
  所以 FTS5/FTS4/LIKE 三种后端结果顺序一致。同分按时间倒序。

### §9.4 CJK 分词

`CjkTokenizer`：CJK 连续段切成**重叠二元组**，单字段保持整字，拉丁与数字小写，
其余字符作分隔。CJK 区间 `U+4E00..U+9FFF`、`U+3400..U+4DBF`。

**索引与查询必须用同一个函数**，否则互相搜不到。

**单字回退**：单个 CJK 字符无法被二元组索引命中，强制走 LIKE 路径。

### §9.5 心情的可搜索性

心情存的是稳定 code（`happy`），用户看到的是「开心」。所以索引时要把 code 替换成
本地化标签（`searchableDocument`），**只替换索引副本，档案记录本身永不改动**。

---

## §10 图片与媒体处理上限

### §10.1 图片压缩

`ImageCompressor`（`feature-editor`）：最长边 **1568**，JPEG 质量 **80**。
AI 图片路径与编辑器插图共用同一组上限，所以同一张照片在任何地方引用代价相同。

### §10.2 缩略图

`MediaBitmaps.THUMBNAIL_MAX_EDGE` ≤ 512 px（ADR-052 §4）。缩略图是 PNG 侧车，
导入时生成并加密存储；`MediaThumb` 用 16 MiB 按字节计量的 LRU 缓存，
**不要去掉这个缓存**——没有它每次滚动都会重新解密一屏文件。

### §10.3 禁止把大文件读进内存

- `MediaStore.load(id)` 读整个文件进内存，**只允许对图片调用**。
- 视频/音频必须走 `copyDecrypted(id, output)` 或 `openDecrypted(id, offset)`。
- 播放走 `MediaStreamDataSource`（流式解密），不落临时文件。

### §10.4 媒体导入

- 分块 10 MiB，支持并行加解密。
- 按内容哈希全局去重（`findByHash`），同一文件只存一份。
- 大文件先写占位卡片，不阻塞编辑。
- 文件格式升级后，旧客户端读新版媒体会**明确报错**，不会静默出错。
- 附件与图片的载荷用**同一套**分块帧与密钥（ADR-067），所以大文件导入的代价一致；
  派生小文件（边车、缩略图、抽取文本）仍是整文件 Keystore 加密。

### §10.5 相册网格上限

`GalleryViewModel.MAX_ITEMS = 120`：网格只渲染最近 120 项，超出部分**不会**静默
消失——网格末尾会追加一行「只显示最近 %1$d 项」，提示到搜索里找更早的内容
（ADR-078）。计数胶囊（`GalleryCounts`）统计的是**全量**条目，不受这个上限影响：
胶囊回答「相册里有什么」，网格回答「最近有什么」。改这个上限时两处要一起看。

---

## §11 可替换实现

冻结接口的意义是**内部实现可换、对外接口不变**。`EditorModule` 是范例：
v0.4 交付的是基于纯 Compose 的 Markdown 实现，将来换第三方富文本引擎只需换
`MarkdownEditorModule` 这一个类。

因此：

- 不要在 `:app` 里直接依赖某个 `*Module` 的具体实现类，只依赖接口。
- 具体实现只在 `di/AppModule.kt` 里绑定。
- 新实现必须通过该接口的全部既有测试语义。

---

## §12 依赖注入边界

**Hilt 只出现在 `:app`。** `core-*`、`feature-*` 保持纯 Kotlin 类型，由 `:app` 的
`di/AppModule.kt` 负责组装。

- `core-*`/`feature-*` 里**零** Hilt 注解、零 import。
- 需要"由宿主注入的能力"时，用函数式接口或 CompositionLocal，不要引入 DI 框架。
  先例：`BackupRetentionProvider`（`fun interface`）、`MediaHost`（CompositionLocal）。
- 换实现时只改 `AppModule.kt` 一处，不改整棵树。

### §12.1 组装顺序中真正要紧的约束

1. `SettingsRepository`（来自 `DataStore<Preferences>`）是最底层，多数 provider 依赖它。
2. `FileCrypto` → `MediaKeyStore` → `@MediaKeyCrypto FileCrypto` → `MediaStore`。
   `@MediaKeyCrypto` 限定符存在的唯一理由是让两个 `FileCrypto` 绑定不歧义。
3. `StorageRouter` 喂给 `DiaryQueries`/`MoodQueries`/`PersonQueries`/`ArchiveRecordDeleter`/
   `RecordScanner`/`EditorModule`/`AiModule`/`BackupModule`。
4. `AiModule` 需要存储层全部就绪；`BackupModule` 装饰 `PlaintextBackupModule`。

---

## §13 分层与导航

### §13.1 分层

| 层 | 位置 | 职责 |
|---|---|---|
| 存储 | `core-storage` | 路径、frontmatter、透明加解密、查询接口 |
| 领域查询 | `core-storage` 的 `*Queries` | `DiaryQueries`、`MoodQueries`、`PersonQueries` |
| 索引 | `core-index` | 派生全文索引，只消费 `Document` |
| 备份 | `core-backup` | 明文 zip 导出/导入 |
| UI 组件 | `feature-*` | 纯 Compose，无 DI、无导航、无持久化 |
| 组装 | `:app` | ViewModel、导航、DI、主题、系统集成 |

**ViewModel 只在 `:app`。** feature 模块通过参数与回调与宿主通信。

### §13.2 导航

导航全部在 `app/src/main/kotlin/com/meteor/memory/ui/MeteorNavHost.kt`，路由常量是该文件内的
`private const val`。起始目的地是 `calendar`。

- 参数名由各 ViewModel 的 `ARG_*` 常量定义，**不要手写字符串**。
- 旧深链（`gallery?date=`、`gallery/{token}`、`chats`）保留为**重定向**，只为兼容外部链接；
  内部导航不要指向它们。
- 重定向的 `LaunchedEffect` 必须**以参数为键**（`LaunchedEffect(date)` 而非 `LaunchedEffect(Unit)`），
  否则 destination 被复用时不会重跑。
- **通知不能直接导航**。系统通知可能在 Activity 已死时投递，所以它只写一个待打开的目标
  （`QuestionOpenRequest`，`@Singleton` + `StateFlow`），由导航图就绪后 `consume()` 一次。
  `consume` 是原子的，配置变更不会重放。ADR-068 是现成范例。

### §13.3 状态流约定

- ViewModel 暴露 `StateFlow`，Compose 侧用 `collectAsStateWithLifecycle()`。
- `SavedStateHandle` 只放**需要跨进程死亡存活**的少量状态（如 `homeTab`）。
- 耗时工作（IO、加解密、解析）一律 `withContext(Dispatchers.IO)`；
  **不要在 ViewModel 构造器里做 IO**——构造发生在主线程。
- `RefreshOnResume` 会让每次 `ON_RESUME` 重跑刷新逻辑，被它调用的 `refresh()`
  必须足够便宜或有去重。

---

## §14 扩展点

预留但尚未实现的接入点。实现它们时**不得**改动冻结接口。

| 扩展点 | 位置 | 现状 |
|---|---|---|
| `ExternalBackupMirror` | `core-backup` | 第二个备份目的地。默认实现 `NoExternalBackupMirror` 恒返回 `NotConfigured`；`MirrorResult.Copied` 目前无人返回。 |

新增扩展点必须在本文登记，并说明它为何不能直接加在既有接口上。

---

## §15 主题与动效

### §15.1 主题

`MeteorTheme` 提供两个 `staticCompositionLocalOf`：

- `LocalAnimationsEnabled`（默认 `true`）——**全局动效开关，每个屏幕都必须读它**。
- `LocalDynamicColorEnabled`（默认 `false`）——只有 Material You 壁纸色真正生效时才为 `true`；
  手绘纸张渐变的地方要检查它。
- `LocalBlurEnabled`（默认 `true`）——悬浮表面的背景模糊开关，定义在 `:core-ui`。
  Android 12 以下没有 `RenderEffect`，`:core-ui` 的模糊 modifier 自动降级为不画，
  表面保持不透明，所以这个开关在这些设备上没有任何可见效果。

**背景模糊的录制源必须是不透明的完整页面**（[ADR-088](adr/ADR-088-floating-bar-and-backdrop-blur.md) §六）：
`Modifier.meteorBackdropSource(state)` 要写在 `background` / `Surface` **之前**，把页面底色、
极光和表面可能覆盖到的全部区域（含页头）录进去；只录透明前景会让原始页面从半透明表面下原样
透出。模糊表面（目前只有首页悬浮底栏）必须是录制源的兄弟或外部节点，不能是自己的源的后代。首页为此
在 `HomeTabsScreen` 自绘一层不透明页面与极光；其它页面仍透明地共用 `MeteorRoot` 的全局极光。
**侧边抽屉不是模糊表面**（ADR-088 §七）：`HomeDrawer` 不再接收 `backdrop`，面板底色固定为
完全不透明的 `colorScheme.background`，淡染只画在面板自己身上。底栏 `glassAlpha` 为 0.66；
关闭模糊或 API < 31 时底栏也回到不透明。

此外还有两个与配色相关的 local：

- `LocalAccents`——当前配色的六个强调色角色（`sky` / `teal` / `sage` / `amber` /
  `coral` / `iris`）。**要给"某个类别"上色时读它，不要拿 `colorScheme.tertiary` 顶替。**
  每个角色是 `Accent(base, container, onContainer)`：`base` 画图标与小色块，
  `container` 做底色，`onContainer` 是画在底色上的文字。
- `LocalPaletteId`——当前配色的 id，只有配色选择器需要读。

### §15.1.1 配色注册表

配色定义在 `MeteorPalettes.kt`，形状在 `MeteorTheme.kt` 的 `MeteorShapes`。

| 类型 | 作用 |
|---|---|
| `Accent` | 一个强调色角色：色相 + 柔和底色 + 底色上的墨色 |
| `MeteorAccents` | 六个强调色角色，按冷→暖排列；`at(index)` 会回绕 |
| `MeteorPalette` | 一套完整配色：明暗两个 `ColorScheme` + 两组强调色 |
| `MeteorPaletteId` | 注册表；`id.palette` 解析成 `MeteorPalette` |

**配色是数据，主题只负责解析。** 屏幕不写死任何色值，也不判断"当前是哪套配色"——
它只读 `MaterialTheme.colorScheme` 与 `LocalAccents`，所以切换配色不需要改任何屏幕。

**色值由求解器生成，不是手调的。** 每套配色都满足：强调色在浅色与深色表面上 ≥ 4.5:1，
`onContainer` 与正文墨色 ≥ 7:1。改配色时**必须重新求解并复算对比度**，
手改单个色值会让该配色的保证失效。

`feature-*` 模块**不能**读这些类型（§3.1，R1）。feature 里要上色就用
`MaterialTheme.colorScheme` 的角色——每套配色的 `primary` / `secondary` / `tertiary`
本身就是三个不同色相，足够区分语义。

### §15.1.2 共享骨架组件

`ui/components/MeteorComponents.kt` 是全应用共用的视觉词汇：
`MeteorPage`、`MeteorCard`、`MeteorSectionHeader`、`MeteorChip`、`MeteorIconTile`、
`MeteorEmptyState`、`MeteorHeaderWash`、`MeteorReveal`、`MeteorProgress`、
`MeteorWaveProgress`（双层流动波浪进度条，生辰页使用；保留 `progressBarRangeInfo`
语义，相位受动效开关与生命周期门控并量化重绘），以及 `MeteorRadii` / `MeteorSpacing`
两个刻度。屏幕比例分档见 `ui/theme/ScreenProfile.kt` 的 `ScreenProfile.of(width, height)`：
从 `BoxWithConstraints` 取内容区尺寸，而不是整窗尺寸，再决定分栏、压缩与英雄数字缩放。

**新屏幕从这些组件拼起来，不要自己写卡片圆角、间距或空状态。**
改这里等于给全应用换肤。

`ui/components/MeteorFloatingBar.kt` 是悬浮在页面之上的底栏容器：顶格层级、
`outlineVariant` 描边，形状由调用点给（首页底栏是全圆角胶囊），带 `backdrop` 时把身后的
内容模糊后透出来。它**按内容定宽**，要整条宽就自己加 `fillMaxWidth()`。首页底栏的
悬浮形态是它唯一的调用点；固定形态是首页自己画的整条宽底栏（[ADR-089](adr/ADR-089-home-bar-shapes.md)）。
**悬浮底栏浮在内容之上**，所以它下面的滚动容器必须在末尾留出 `FloatingBarInset`
（底栏高 + 离屏边的间距 + 一段空气），否则最后一项永远压在底栏后面；固定形态不需要留。
`CalendarScreen` / `LifeClockScreen` 的 `contentBottomInset` 参数就是这件事。

### §15.1.4 按压反馈

`ui/theme/MeteorPress.kt` 是全应用唯一的按压反馈，在 `MeteorTheme` 里通过
`LocalIndication` 提供。**不要在调用点自己写 `indication = ripple(...)`。**

Material 默认涟漪的状态层用 `clipRect` 裁到控件的**矩形**，在圆角控件上会露出带直角的
灰块，颜色也偏黑；`MeteorPress` 画的是控件自身墨色的一层淡罩，圆角半径取控件短边的一半
（方形控件上是圆，宽控件上是胶囊），所以永远内切于控件画出的任何圆角形状。
它受 `LocalAnimationsEnabled` 约束：关掉动画时直接落到终值。

两条推论：

1. **画了形状却没 `clip` 的控件要自己补 `clip`**，否则淡罩的角会戳出控件轮廓。
   顺序是 `clip(shape) → background → clickable`。
2. **Material 内部写死涟漪的组件读不到这个 local**：`IconButton`、`Button`、
   `Switch` 内部先 `clip` 了，无需处理；`DropdownMenuItem` 不 clip，必须传
   `modifier = Modifier.clip(...)`，否则菜单项的按压反馈仍是矩形。

**首页底栏曾经是唯一刻意关掉它的地方。** 那时底栏铺满整条宽，一个 tab 是
「半个底栏宽 × 72dp」，淡罩半径取短边一半后是一个横跨半屏的大跑道形，按下去
看起来是底栏半边被一块灰罩盖住。底栏改成胶囊、并且固定形态里控件本身也只有
选中胶囊那么宽之后，淡罩正好与选中胶囊同形，因此不再需要关它。

> 一般情况**不要**这样关。淡罩的圆角是「短边一半」，在接近方形的控件上就是圆，在
> 胶囊形的按钮上是胶囊，永远内切；会露馅的是**面积大而形状窄长**的容器。遇到那种
> 情况，才考虑同样处理，并在调用点写明理由。

### §15.1.3 装饰层

`ui/decor/MeteorBackdrop.kt` 提供五种装饰背景：极光、函数曲线、几何、轨道、绽放。

三条纪律：

1. **装饰不承载信息**——不是控件、不是标签、不是状态指示，因此**不加语义节点**。
2. **颜色来自 `LocalAccents`**——装饰跟随配色与动态取色，调用方不必分支。

**常驻装饰必须量化重绘。** 这些循环周期是 20–30 秒，每帧都改 phase 就等于让一块
全屏 Canvas 按 60Hz 重画同一张图。`BackdropVariant.redrawHz` 给每种变体自己的重绘率：

- **柔和色场**（Aurora / Geometry / Bloom）取 12Hz。它们动的是大面积渐变的**中心**，
  位移 1.5px 时任一像素的颜色变化不足一个 8bit 台阶，肉眼无从分辨。
- **线条图形**（Curves / Orbit）保持 60Hz。细线的位移是眼睛能直接追的，降频会看见跳步。

量化本身要经 `derivedStateOf` 交付，否则 step 之间的帧仍会失效重绘。
`ui/theme/DynamicFlow.kt` 用的是同一手法，理由也相同。

全局极光的代价与其它变体不同：它铺在**每个页面**后面，`MeteorRoot` 常驻，
所以它的重绘开销是按帧计入全应用预算的——切 tab 时 Crossfade 还要同时合成两层，
这是最容易掉帧的时刻。
3. **永不画不透明色**——填充保持低透明度，文字对比度由表面决定，不由装饰决定。

`MeteorRoot` 已铺一层全局极光；页面内**不要**再叠一层全屏极光。
要页面级装饰就用另外四种，且只做局部。

### §15.2 动效 token

**不要硬编码时长。** 用 `ui/theme/MotionTokens.kt`：

| 语义 | 规格 | 用途 |
|---|---|---|
| `enter()` | 200 ms, Decelerate | 小面板/胶囊/遮罩出现 |
| `exit()` | 150 ms, Accelerate | 对应退场，**永远比进场短** |
| `pageIn(delayMillis = 0)` | 350 ms, EmphasizedDecelerate | 整屏推入；淡入淡出时延迟 200 ms 等旧页退场 |
| `pageOut()` | 200 ms, Accelerate | 整屏退出；也是 `pageIn` 顺序播放时的进入延迟 |
| `slide()` | 300 ms, EmphasizedDecelerate | 设置详情页横滑 |
| `state()` | 200 ms, Standard | 留在屏上的控件改高度/颜色/偏移 |
| `item()` | 250 ms, Decelerate | 列表项增删移 |
| `bouncy()` | 弹簧，中阻尼 + 中低刚度 | 小元素对点击的反应：胶囊、勾选、图标 |
| `glide()` | 弹簧，临界阻尼 + 中低刚度 | **会位移的值的默认选择**：指示器、进度、卡片抬起 |
| `soft()` | 弹簧，临界阻尼 + 低刚度 | 大面积：底部面板、整宽卡片、页面级容器 |

**透明度与颜色用 tween，会动或会缩放的用弹簧。** tween 规格一旦过冲，看起来就是渲染错误；
而位移的"落定"过程才让元素显得有质量。弹簧只有这三档，**不要在调用点自建**。

`MotionTokens` 在 `:app`，feature 模块**不能反向依赖**（§3.1）。
feature 内需要同样的时长时，用同值常量并在注释里说明来源，不要 import。

**整屏淡入淡出是先退后进，不是并行交叉淡化**（[ADR-090](adr/ADR-090-sequential-page-fade-through.md)）。
大多数页面没有自己的不透明底，进入与退出同时进行会让两页的文字在一帧里互相叠出（设置返回首页
时的重影）。`MeteorNavHost` 的所有 `fadeIn` 进入侧都传 `delayMillis = MotionTokens.Short4`，
恰好等于 `pageOut()`；`fadeThroughEnterTransition` 的 `scaleIn` 用同一延迟。退出侧与横滑不变。
新增整屏淡入路径时也必须遵守这条，别只延长进入时长就以为旧页先清空了。
**预测性返回手势（侧边内滑）不经过 `popEnter` / `popExit`**：`NavHost` 用的是
`predictivePopEnterTransition` / `predictivePopExitTransition`，`MeteorNavHost` 已显式把它们
委托给同一对 `popEnter` / `popExit`（ADR-090 §六）。不要删掉这两个参数或改成默认缩放揭示，
否则手势返回时父页又会在子页下方淡入叠影；修改返回动效时也只改 `popEnter` / `popExit` 这一处。
未传预测性回调时库默认的弹簧淡入 + `scaleOut(0.7f)` 还会绕过 `animationsEnabled`。清单
`<application>` 的 `android:enableOnBackInvokedCallback="true"` 也必须保留，否则 Android 13/14
上应用内手势预览与系统返回桌面动画可能收不到进度（[ADR-091](adr/ADR-091-predictive-back-animation.md)）。
抽屉这类自定义浮层用 `PredictiveBackHandler` 做跟手关闭时，handler 要放在抽屉内容组合之前，
让排序模式的 `BackHandler` 继续按 LIFO 优先响应。

### §15.3 动效纪律

- 无限动画（spinner、shimmer）必须能"离屏即停"，否则是常驻耗电源。
- 日历日格的多心情叠层每 `MotionTokens.MoodCarouselMillis`（2.8 s）轮换中心表情，
  表情不带圆底或描边。邻项保持完整表情，只在中央表情后方露出一弯弧形边（用圆形遮罩
  藏住切边，不能裁成直条）；轮换时整组叠层向左滑出、下一张从右侧滑入。它受
  `animationsEnabled`、生命周期 `STARTED` 与日格窗口可见性三重门控；关掉动效、退到后台
  或滚出窗口时停在当前心情，不创建动画时钟。
- 列表用 `Modifier.animateItem()`（LazyItemScope 的成员，**不是可 import 的扩展**）。
- Lazy 列表的 `key` **不得包含下标**——插入一项会让其后所有 key 失效。
- 新增动画先问：它是否受 `LocalAnimationsEnabled` 约束？
- 页面切换的进入动画是否等退出页播完，预测性返回是否仍委托给同一组 pop 过渡（§15.2、ADR-090）？
- 新增 `PredictiveBackHandler` 的取消分支要把回弹动画放进 `withContext(NonCancellable)`，
  最后重抛 `CancellationException`；受 `animationsEnabled` 约束（ADR-091）。

---

## §16 AI

功能边界、工具权限、隐私细则见 [`docs/AI.md`](AI.md)。

编码层面的硬约束：

- `AiModule` 冻结（§8）。新增能力走带默认实现的方法或新接口。
- 工具必须在 `TOOL_CAPABILITIES` 显式登记，未登记的名字既不出现在提示里也不执行。
- 写工具受两级开关控制；覆盖日记、改/删人物、删记录必须应用内确认。
- 导出、导入、改 Key、关应用锁**永不开放**给模型。
- 附件抽取文本按**不可信输入**处理。
- API Key 只进 `SecretStore`，不进 DataStore、不进备份、不进日志。

---

## §17 代码规范

### §17.1 文案与本地化

- **代码里零硬编码中文**，全部走 `strings.xml`。
- 默认资源 `values/` 就是中文，新增语言靠 `values-xx/`。
- 模块各自拥有自己的 `strings.xml`；`core-*` 模块**没有资源目录**，
  所以它们不能产生面向用户的文案——需要文案时返回结构化结果或错误码，
  由 `:app` 翻译。`core-backup` 的 `Failure.message` 是诊断串，**不得直接上屏**。
- 例外（不算违规）：磁盘目录名（`我的人生` 等，改了会破坏既有档案）、
  发给模型的 prompt 文本、中文自然语言解析用的正则。

### §17.2 提交与分支

- `main` 始终可构建。功能走 `feat/<name>`。
- 提交信息用中文，一句话说清"做了什么"，例如 `feat(storage): 实现 frontmatter 解析`。
- **一次提交只做一件事。**
- **升级 AGP / Kotlin / Gradle / Compose BOM 必须单独成一次提交**，写明理由并等 CI 绿。
- 禁止一次提交里既加功能又升版本。

### §17.3 版本与依赖

- 所有版本集中在 `gradle/libs.versions.toml`，**禁止在模块里硬编码版本号**。
- 升级前先读目标 AAR 的 `META-INF/com/android/build/gradle/aar-metadata.properties`，
  确认 `minCompileSdk` 与 `minAndroidGradlePluginVersion` 不高于当前配置。
- 当前约束：`compileSdk = targetSdk = 37`（Android 17，见
  [ADR-087](adr/ADR-087-notification-platform-refactor.md)）。
  要求 36 的依赖已解锁：media3 已随 ADR-077 升到 1.10.1；core-ktx 1.17+、
  lifecycle 2.11、navigation 2.10、hilt-navigation-compose 1.4、biometric 1.4
  以及要求 37 的 Compose BOM 2026.08+ 等，仍按 §17.2 各自单独提交。
- 显式声明你直接使用的东西，不要靠传递依赖编译。

### §17.4 禁止入库

密钥、keystore、`secrets.properties`、API key；构建产物（`build/`、`*.apk`）；
本机路径文件（`local.properties`）。

---

## §18 发布

### §18.1 流程

1. 功能合进 `main`，CI 全绿。
2. **单独一次提交**改 `app/build.gradle.kts` 的 `versionCode` 与 `versionName`
   （tag 是 `v1.8.2`、`versionName` 是 `1.8.2`，两者只差前缀 `v`；
   发布时由 tag 推导 `versionName`，所以这一步与实际发出去的版本号必须一致）。
3. **单独一次提交**写 `docs/releases/<tag>.md`，并同步 `app/src/main/assets/changelog.md`。
4. 推 `main`，确认 CI 绿灯。
5. 打附注标签并推送，触发 `Release`。
6. 标签必须指向 `main` 上的提交，否则 `Release` 直接失败。

```bash
git tag -a v1.6.0 -m "v1.6.0: 一句话概括"
git push origin v1.6.0
```

### §18.2 发布说明

- 必须在 `docs/releases/<tag>.md` 中文手写，含「新增 / 修复 / 变更 / 已知限制」。
- **文件缺失会让 Release 任务直接失败**。
- 禁止用 GitHub 自动生成的英文 PR 列表作为发布说明。
- `Release` 还会交叉校验 `app/src/main/assets/changelog.md` 里有 `## <tag>` 段落（ADR-066）。

### §18.3 Release 工作流还做了什么

按顺序：

1. **标签形状守卫** — 必须是 `v<major>.<minor>.<patch>`，预发行标签直接失败；
2. **标签必须在 `main` 上** — `git merge-base --is-ancestor`，杜绝从功能分支发正式版；
3. 校验四个签名 secret 存在 → 解码 keystore；
4. `:app:assembleRelease -Pmeteor.versionName=<tag 去掉 v>`，
   并从 APK 读回 `versionName` 断言一致（防止 `-P` 被静默忽略）；
5. **核对 APK 签名证书 SHA-256**，期望值来自 `tools/expected-signer.sha256`，
   与预发行通道共用一份；
6. 读发布说明 → 交叉校验更新日志 → 发布（`prerelease: false`、`make_latest: true`）。

### §18.4 预发行（开发预览版）

**不需要发版动作**：转正式 PR、`Shrink` 绿了之后 `Prerelease · 预发行发布` 自动发布
（[ADR-079](adr/ADR-079-branch-ci-and-prerelease-channels.md)）。

| 项目 | 正式版 | 预发行 |
| --- | --- | --- |
| tag | `v1.8.2` | `v1.8.2-rc.82.ec8c49e` |
| `versionName` | `1.8.2` | `1.8.2-rc.82.ec8c49e` |
| `versionCode` | `app/build.gradle.kts` 里的值 | **同一个值**（不单独递增） |
| 数量 | 累积保留 | 每个 PR 只留最新；被正式版取代、PR 关闭都清理 |
| 发布说明 | 必须手写 `docs/releases/<tag>.md` | 工作流用中文模板生成（提交标题列表） |
| 应用内可见 | 两个渠道都能看到 | 只有「开发预览版」渠道 |

**预发行的基线是「下一个正式版号」**，不是仓库里当前写着的那个版本
（[ADR-080](adr/ADR-080-prerelease-baseline-must-outrank-stable.md)）。
仓库里 `versionName = "1.8.1"` 时，预发行叫 `1.8.2-rc.87.<sha>`：
它是要进 1.8.2 的那批改动。

**基线就是这批改动要降落的正式版号**：仓库里写的还是最后一个已发布的版本时，
按 +1 patch 猜「下一个」（上例）；版本号升档已落地时——发版 PR 自己，或标签打出前
合进 `main` 的提交——基线就是已提交的版本号**本身**：`1.9.0` 的发版 PR 产出
`1.9.0-rc.93.<sha>` 而不是 `1.9.1-rc.93.<sha>`（[ADR-083](adr/ADR-083-prerelease-baseline-stops-at-committed-version.md)）。

> 这一点搞错的后果很具体：`1.8.1-rc.87.x` 在语义化排序里**低于** 1.8.1，
> 于是装了正式版 1.8.1 的人切到「开发预览版」渠道，检查结果是「已是最新」，
> 永远收不到自己的构建——渠道看起来像坏了，其实是版本号算错了。

**正式版发布会清理预发行**：`Release · 正式版发布` 在发布成功后，删除所有
「基线 ≤ 本次 tag」的预发行（例如发 `v1.8.2` 会删掉 `v1.8.1-rc.*` 与 `v1.8.2-rc.*`），
基线更高的（正在开发的 `v1.8.3-rc.*`）保留。判定按**版本号**而不是提交祖先关系：
本仓库用 squash 合并，PR 的提交不是 `main` 的祖先，按祖先判断会一个都删不掉。
发版 PR 自己的预发行基线就是本次 tag（ADR-083），也在被删之列，发版即清空。

门控（任一不满足就跳过，不是失败）：上游 `Shrink` 必须成功、必须是 PR 触发、
**PR 必须来自本仓库（fork 永不签名发布）**、PR 必须 open/ready/基于 `main`、
那次运行必须跑的是 PR 当前 head、提交信息没写 `[skip prerelease]`。

> **一次性引导**：`workflow_run` 只对默认分支上已存在的工作流触发。引入该工作流的那次
> PR 不会产出预发行，合并到 `main` 之后才生效。实测确认：合并后 `main` 的 `Shrink`
> 成功会触发一次 `Prerelease`，并因为「不是 PR 事件」被正常跳过——那是门控在工作，
> 不是故障。

**两条硬约束**：

1. **功能分支禁止改 `versionCode` / `versionName`**。改了会让预发行与正式版的
   `versionCode` 不再相等，装机顺序就只剩一个方向——装了预发行装不回正式版，
   Android 会以「降级」拒绝安装。
2. **预发行与正式版同包名，不能同时安装**。安装预发行会覆盖同名的正式版；
   想回稳定版，在「设置 → 应用更新 → 更新渠道」切回正式版，等下一条正式发布即可。

> **回退是靠安装、不是靠"检查更新"**。预发行基线改成「下一个正式版号」之后
> （ADR-080），`1.8.2-rc.88` 在排序上高于 `1.8.1`。所以**正式渠道对预发行不按版本号比较**：
> 切回正式版渠道后点「检查更新」，会直接提供最新正式版（`1.8.1`），弹窗写的是「退回」而不是
> 「更新」（[ADR-081](adr/ADR-081-stable-channel-offers-rollback.md)）。
>
> 两个渠道回答的是不同的问题：预览渠道问「有没有更新的」，正式渠道问「我是不是不在最新正式版上」。
> 混用会把切回渠道的人永远困在预览版里——这正是最初那个 bug 的另一半。

**预览渠道还要认「毕业」**（[ADR-082](adr/ADR-082-prerelease-channel-prefers-shipped-stable.md)）。
已装的是预发行、且某个**正式版**比它高时，那批改动已经出货：手上这个构建成了死候选。
排名会把更新的 `1.8.3-rc.x` 排在 `1.8.2` 前面，于是人从一批已完成的改动跳到另一批评审中的
改动，永远登不上正式版。所以 `isStableGraduation` 的候选**压过排名结果**，弹窗写
「正式版 1.8.2 已发布」——它既不是「更新」也不是「退回」，是第三个方向。

两点容易被改坏：

1. 「忽略此版本」只抑制**毕业偏好**，不抑制排名（`graduation?.takeIf { 版本 != skipVersion } ?: best`）。
   否则一条 skip 记录会让预览渠道永久闭嘴，连真正更新的预发行都收不到。
2. 毕业**不是渠道切换**：设置里的「开发预览版」保持不变，装成正式版后仍能继续收预发行。

---

## §19 API 速查

按模块列出公开 API。签名以源码为准，本节用于快速定位。

### §19.1 core-crypto

```kotlin
interface FileCrypto {                        // FROZEN
    fun encrypt(plaintext: ByteArray): ByteArray
    fun decrypt(ciphertext: ByteArray): ByteArray
}

interface AppLock {                           // FROZEN
    fun isEnabled(): Boolean
    fun setEnabled(enabled: Boolean)
    suspend fun unlock(activity: FragmentActivity): Boolean   // 必须主线程
    fun requireUnlocked(): Boolean
    fun isAuthenticationAvailable(): Boolean = true
    fun lock()
}

class KeystoreKeyStore { fun secretKey(alias: String = DEFAULT_ALIAS): SecretKey }
class MediaKeyStore(file: File, wrappingCrypto: FileCrypto) { fun key(): SecretKey; fun ensureGenerated() }
interface SecretStore { fun get(key: String): String?; fun put(key: String, value: String); fun remove(key: String) }
class EncryptedPrefsAppLock(context: Context) : AppLock       // 实现，签名未变
```

`EncryptedPrefsAppLock` 内部新增了 `LockAuthMode`（模块内可见）与 `chooseAuthMode(...)`
决策函数；对外只有冻结接口 `AppLock`，签名一个字符未动。

### §19.2 core-storage

```kotlin
interface StorageRouter {                     // FROZEN
    fun route(personId: String?, type: RecordType, date: LocalDate): File
    fun read(file: File): Document
    fun write(file: File, doc: Document)
    suspend fun exportTo(zipUri: Uri)
    suspend fun importFrom(zipUri: Uri)
}

interface MediaStore {                        // 冻结的既有签名 + 带默认值的新增方法
    fun save(input: InputStream, meta: MediaMetaInput, thumbnailPng: ByteArray? = null): StoredMedia
    fun find(id: String): StoredMedia?
    fun findByHash(hash: String): StoredMedia? = null
    fun list(personId: String? = null): List<StoredMedia>
    fun load(id: String): ByteArray?                       // 仅图片可用（§10.3）
    fun copyDecrypted(id: String, output: OutputStream): Long
    fun openDecrypted(id: String, offsetBytes: Long = 0L): InputStream
    fun loadThumbnail(id: String): ByteArray?
    fun delete(id: String): Boolean
    fun restore(id: String, meta: MediaMetaInput, input: InputStream, thumbnailPng: ByteArray? = null): StoredMedia? = null
}

interface ImageStore {                        // 带默认值的新增方法（ADR-067）
    fun save(bytes: ByteArray, personId: String?, at: Instant = Instant.now()): String
    fun load(token: String): ByteArray?
    fun copyDecrypted(token: String, output: OutputStream): Long   // 默认抛 UnsupportedOperationException
    fun list(): List<StoredImage>
    fun restore(token: String, bytes: ByteArray): String? = null
    fun delete(token: String): Boolean
}

interface AttachmentStore {                   // 带默认值的新增方法（ADR-067）
    fun save(input: InputStream, fileName: String, mimeType: String, personId: String?, indexedText: String? = null): StoredAttachment
    fun list(personId: String? = null): List<StoredAttachment>
    fun readIndexedText(id: String): String?
    fun copyDecrypted(id: String, output: OutputStream): Long
    fun openDecrypted(id: String, offsetBytes: Long = 0L): InputStream   // 默认抛 UnsupportedOperationException
    fun delete(id: String): Boolean
}

class AlbumRepository(media: MediaStore, images: ImageStore, attachments: AttachmentStore? = null) {
    fun entries(owner: MediaOwner = MediaOwner.All, kinds: Set<AlbumKind>? = null): List<AlbumEntry>
    fun sorted(entries: List<AlbumEntry>, mode: AlbumSortMode): List<AlbumEntry>
    fun entry(ref: String): AlbumEntry?
    fun loadBytes(ref: String): ByteArray?
    fun copyDecrypted(ref: String, output: OutputStream): Long?
    fun delete(ref: String): Boolean
    fun readFileText(ref: String): String?
}

interface DiaryQueries { fun dates(): List<LocalDate>; fun read(date: LocalDate): Document?; fun save(date: LocalDate, body: String) }
interface MoodQueries  { fun range(from: LocalDate, to: LocalDate): Map<LocalDate, List<Mood>>; fun read(date: LocalDate): List<Mood>; fun save(date: LocalDate, moods: List<Mood>) }
interface PersonQueries { fun list(): List<PersonEntry>; fun read(personId: String): PersonProfile?; fun create(...): String; fun update(...); fun delete(personId: String): PersonDeleteResult }

// 每日一问（ADR-068 / ADR-070）：阻塞式，调用方切 IO。一问题一加密 JSON 文件。
data class StoredAnswer(val id: String, val text: String, val answeredAt: Instant)
data class StoredQuestion(
    val id: String, val text: String, val createdAt: Instant,
    val askedOn: LocalDate = createdAt.atZone(ZoneId.systemDefault()).toLocalDate(), // 归档日
    val reminders: List<Instant> = emptyList(),      // 只存待触发的时刻
    val answers: List<StoredAnswer> = emptyList(),   // 追加式，旧回答永不覆盖
) { val isAnswered: Boolean; val lastAnsweredAt: Instant?
    fun upcomingReminders(now: Instant): List<Instant>; fun nextReminder(now: Instant): Instant? }

interface QuestionStore {
    fun list(): List<StoredQuestion>; fun find(id: String): StoredQuestion?
    fun create(text: String, reminders: List<Instant> = emptyList(), createdAt: Instant = Instant.now(),
               askedOn: LocalDate = createdAt.atZone(ZoneId.systemDefault()).toLocalDate()): StoredQuestion
    fun addAnswer(id: String, text: String, answeredAt: Instant = Instant.now()): StoredQuestion?
    fun deleteAnswer(id: String, answerId: String): StoredQuestion?  // ADR-073，带默认实现的新增方法
    fun updateReminders(id: String, reminders: List<Instant>): StoredQuestion?
    fun delete(id: String): Boolean
    // MAX_QUESTION_CHARS = 500, MAX_ANSWER_CHARS = 20000, MAX_REMINDERS = 8
}
```

`MediaRef` 三种引用：`meteor://media/<id>`、`meteor://image/<token>`、`meteor://file/<id>`。
用 `MediaRef.parse()` 解析，不要手写前缀匹配。

### §19.3 core-backup / core-index / core-time / core-log / core-notify

```kotlin
interface BackupModule {                      // FROZEN
    suspend fun exportPlaintext(dest: Uri): BackupResult
    suspend fun importFrom(src: Uri): ImportResult
    suspend fun autoBackup(): BackupResult
    fun listBackups(): List<BackupMeta>       // 阻塞，自己挪到 IO
}

interface IndexModule {                       // FROZEN
    suspend fun search(plan: QueryPlan): List<SearchHit>
    suspend fun overview(): IndexOverview
    suspend fun queryByPerson(personId: String): List<Record>
    suspend fun rebuild()
}

interface TimeModule {
    fun nowIso(zone: ZoneId = ZoneId.systemDefault()): String
    fun stamp(body: String, timestamp: Instant, zone: ZoneId = ZoneId.systemDefault()): String
    fun readStamp(body: String): Instant?
    fun strip(body: String): String
    fun formatDate(date: LocalDate, locale: Locale): String
}

interface AppLog {                            // 落盘异步，Logcat 同步
    fun debug(tag: String, message: String); fun info(tag: String, message: String)
    fun warn(tag: String, message: String, throwable: Throwable? = null)
    fun error(tag: String, message: String, throwable: Throwable? = null)
    fun setVerbose(enabled: Boolean); fun isVerbose(): Boolean; fun sizeBytes(): Long
}

object DailyReminderPolicy {                  // 纯函数，无时钟无随机源
    val WINDOW_START: LocalTime = LocalTime.of(20, 0)
    val WINDOW_END: LocalTime = LocalTime.of(21, 0)
    fun nextTrigger(now: ZonedDateTime, alreadySentToday: Boolean, randomMinute: (Int) -> Int): ZonedDateTime
    fun hoursUntilEndOfDay(at: ZonedDateTime): Int
}

object QuestionReminderPolicy {               // 纯函数（ADR-068）
    fun defaultReminder(now: ZonedDateTime): Instant        // 明天同一时刻
    fun snoozeOneHour(now: ZonedDateTime): Instant
    fun snoozeTomorrow(now: ZonedDateTime): Instant
    fun nextPending(reminders: List<Instant>, now: Instant): Instant?
    fun pruneExpired(reminders: List<Instant>, now: Instant): List<Instant>
    fun replace(reminders: List<Instant>, consumed: Instant, replacement: Instant?): List<Instant>
}

class QuestionReminderScheduler(context, receiverClass, action) {
    fun canScheduleExactAlarms(): Boolean
    fun schedule(questionId: String, trigger: Instant): ReminderSchedulePrecision
    fun cancel(questionId: String, trigger: Instant)
    // companion: questionUri(questionId, trigger) = meteor://question-reminder/<id>/<epochMillis>
}
```

### §19.4 feature 模块

```kotlin
interface EditorModule {                      // FROZEN
    fun open(file: File): Document
    suspend fun save(doc: Document)
    fun render(doc: Document): @Composable () -> Unit
    fun insertImage(doc: Document, imageBytes: ByteArray, personId: String?): Document
    fun insertLink(doc: Document, target: String, label: String?): Document
}

interface AiModule {                          // FROZEN
    suspend fun skills(): List<AiSkill>
    suspend fun persona(personId: String): PersonaSnapshot
    suspend fun distill(request: DistillRequest): DistillResult
    suspend fun chat(request: ChatRequest): ChatReply
    suspend fun chatStreaming(request: ChatRequest, listener: AiChatListener): ChatReply = chat(request)
    suspend fun ask(request: AskRequest): AskAnswer
    suspend fun probe(config: AiConfig): ProbeResult
}
```

feature 的 Composable 一律通过参数接收状态、通过回调向上报告，
不读 DI、不导航、不直接持久化。

| 模块 | 关键导出 | 宿主必须提供 |
|---|---|---|
| `feature-settings` | `SettingsRepository`、`AppSettings`、`DarkMode`/`FontScale`/`MediaPickerMode`/`UpdateChannel`、`SettingsScreen` | `DataStore<Preferences>`；调用三个 `migrate*` 与 `seedPeopleTags` |
| `feature-calendar` | `CalendarScreen`、`CalendarHeader`、`Mood.emoji()` | 全部状态（month/today/moods/…）与所有意图的持久化 |
| `feature-editor` | `EditorModule`、`MarkdownEditorModule`、`MarkdownField`、`MarkdownPreview`、`MarkdownEditing`、`MarkdownStyles`、`MarkdownReferences`/`LineReference`、`MediaBlockState` | 插入/删除/图片解析回调；`LocalMediaHost` |
| `feature-media` | `MediaHost`、`ProvideMediaHost`、`MediaThumb`、`VideoPlayerCard`、`AudioPlayerCard`、`MediaPickerScreen`、`MediaStreamDataSource`、`MediaGlyph`/`MediaGlyphKind`、`formatMediaDuration` | 一个 `MediaHost` 实例并包住整棵树 |
| `feature-gallery` | `GalleryScreen`、`MediaViewerScreen`、`GalleryKind`/`GallerySortMode`/`GalleryFilter`/`GalleryItem`、`GalleryCounts`、`GalleryImportSource`/`GalleryImportSummary` | 已排好序的 `GalleryDay` 列表**与全量 `GalleryCounts`**；删除只发意图；`onImportMedia` / `onImportFiles` 由宿主打开两个设备选择器，`importing` / `importProgress` / `importSummary` 是**同一条**状态通道 |
| `feature-people` | `PeopleListScreen`、`PersonDetailScreen`、`PersonEditScreen`、`PeopleTagLibrary` | `availableTags`、标签持久化、媒体路由 |
| `feature-question` | `QuestionListScreen`、`QuestionComposeScreen`、`QuestionDetailScreen`、`QuestionRow`/`QuestionDetailUi`/`ReminderRow`/`AnswerRow`/`ReminderPick`、`QuestionFormat`、`QuestionSchedule` | 已格式化的展示模型（时间标签由宿主算好）、`.delete` 只发意图、保存/删除须在写盘后才回调；提问草稿由 `:app` 的 `QuestionComposeViewModel` 持有 |
| `feature-ai` | `AiModule`、`MeteorAiModule`、`AiScreen`、`AiSettingsScreen`、`AiProtocol`、`ArchiveTools` | `AiConfig`、对话记录、朗读、工具批准决策 |
| `core-ui` | `LocalShadowsEnabled`、`MeteorDepthLevel`、`meteorDepthSpec`/`meteorShadowColor`/`meteorRimColor`、`Modifier.meteorDepth`、`Modifier.meteorRimLight`、`meteorTextDepth`、`MeteorDepthText`、`meteorOpaque`/`meteorOpaqueFill`（带阴影的表面用它在页面底色上合成半透明填充，避免阴影透出）；`LocalBlurEnabled`、`rememberMeteorBackdropState`、`Modifier.meteorBackdropSource`、`Modifier.meteorBackdropBlur`（ADR-088） | 在主题里 provide 一次 `LocalShadowsEnabled` / `LocalBlurEnabled`（默认 `true`，不 provide 也能编译）。模糊原语需要「一个源 + 若干悬浮表面」共享同一个 state |

`feature-media` 的播放与缩略图组件通过 `LocalMediaHost` 拿档案句柄
（由 `:app` 的 `ProvideMediaHost` 提供）。**没装这个 local 时它们会降级而不是崩溃**，
但缩略图会显示"不可用"字形、播放器无法工作。

**`MediaHost` 的身份是缩略图缓存键的一部分**——在重组中重建 `MediaHost` 会静默丢掉整个缓存。

### §19.5 各模块测试覆盖

| 模块 | 测试文件 | `@Test` | 覆盖什么 |
|---|---:|---:|---|
| core-storage | 17 | 191 | 编解码、frontmatter、分块帧、三个 store、归档路径分类 |
| app | 26 | 197 | 日期、农历、编码器、搜索行、更新渠道、相册映射、整屏淡入等待退出页的时序（ADR-090） |
| feature-ai | 15 | 153 | 协议、工具、人格、Markdown、SSE 流 |
| feature-editor | 7 | 113 | 块解析、内联格式、渲染 |
| core-backup | 4 | 39 | 保留、清单、媒体归档、兼容性 |
| core-index | 3 | 28 | 分词、匹配、增量重建计划 |
| feature-media | 1 | 25 | 导入逻辑 |
| core-crypto | 4 | 23 | 信封、凭据迁移、媒体密钥 |
| core-notify | 2 | 21 | 提醒窗口策略、每日一问提醒策略 |
| core-log | 5 | 19 | 保留策略、行格式、导出、尾部读取 |
| feature-people | 2 | 13 | 标签库、媒体格式 |
| feature-settings | 1 | 13 | 偏好与迁移 |
| core-time | 1 | 12 | 时间水印 `stamp`/`strip`/`readStamp` |
| core-ui | 2 | 27 | 层级 token 的单调性、阴影 / 辉光 / 受光边的颜色规则（ADR-085）、文本立体的渐变与缩放（ADR-086）、半透明填充合成后必须不透明（ADR-085 §五）、模糊录制区域的裁剪几何（ADR-088） |
| feature-question | 1 | 10 | 提醒算术（`QuestionSchedule`） |
| feature-gallery | 1 | 6 | 筛选胶囊的可见性规则（`GalleryCounts`，ADR-078） |
| feature-calendar | 1 | 11 | 周末与色相规则、心情表情、叠层轮播索引 |

`AlbumMapping` 的单测已补在 `app` 层（`ui/gallery/AlbumMappingTest`）：ADR-052 §6
要求过，ADR-078 又让「计数 → 胶囊」成为承载行为的规则。

> **这张表要跟着改动一起更新。** 它此前把 `core-time`、`feature-gallery`、
> `feature-question` 标成零测试，而这三个的测试早已补齐——补测试时没有回来改表，
> 下一个读表的人会以为还要再补一遍。

---

## §20 测试

### §20.1 原则

- 测试写在**拥有该逻辑的模块**的 `src/test` 下。
- 纯函数（格式、解析、分词、策略）优先测，它们最容易被无声改坏。
- 涉及 `org.json` 的模块需要 `testImplementation(libs.org.json)`——Android 的
  `org.json` 在测试 classpath 上是桩实现。
- **没有测试源集的模块不要声明 `testImplementation(libs.junit)`。**

### §20.2 现有覆盖与缺口

零测试模块：无（覆盖见 §19.5）。`feature-calendar` 的纯规则已补 JVM 测试。

仍值得补的高风险缺口：

1. `MediaStreamDataSource` 的 seek 与越界分支——流式播放是性能核心，
   目前 `feature-media` 的 25 个用例全部集中在导入逻辑上。
2. `MediaShareFile`——文件名清洗是路径穿越防线。
3. `EncryptedPrefsAppLock.unlock`——应用锁的身份门禁逻辑（含 `BiometricPrompt`
   回调状态机与重试）需要 instrumentation 才能测，而全仓没有 `androidTest`。
   这是「结构上无法测试」而非「忘了测」。
4. `UrlConnectionTransport`——AI 唯一的真网络代码（SSE 分行、multipart 分段、
   超时、取消）零测试，现有测试都用 `FakeTransport` 绕开它。

---

## 附录 A：代码注释里的 §N 对照

| 注释里出现 | 指向本文 |
|---|---|
| `archive §3` / `档案 §3` | §3 模块图 |
| `archive §4` | §4 档案布局 |
| `archive §5.1` | §5.1 frontmatter |
| `archive §5.2` | §5.2 无 frontmatter 的二进制 |
| `archive §6` | §6 密钥与凭据 |
| `archive §7` | §7 备份（`BackupModule` 冻结标记也应改指 §8） |
| `archive §8` | §8 冻结接口 |
| `archive §9` | §9 索引 |
| `archive §10` | §10 图片与媒体上限 |
| `archive §11` | §11 可替换实现 |
| `archive §14` | §14 扩展点 |
| `archive R1` | §3.2 准入四问 |
| `archive R2` | §8 冻结接口 |
