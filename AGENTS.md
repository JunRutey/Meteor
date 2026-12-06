# AGENTS.md — Meteor 开发约定

本文件是**硬约束**。任何自动化代理或协作者在本仓库工作前必须读完。

**配套文档**：[`docs/DEVELOPMENT.md`](docs/DEVELOPMENT.md)（开发手册）是本仓库唯一的规范文档，
包含模块依赖边表、数据格式、各模块公开 API、编码规范与发布流程。
本文件只列最容易被违反、违反代价最高的硬规则；其余细节以开发手册为准。

---

## 1. 环境说明：这台机器不构建（仅限当前维护者环境）

> **适用范围**：本条只约束**当前维护者的这台开发机**，以及在这台机器上工作的自动化代理。
> 它不是仓库级的通用规则，其他开发者可以按各自习惯在本地构建，不受此条限制。

- 在这台机器上**禁止**执行 `gradle`、`gradlew`、`./gradlew assemble*`、`test*`、`lint*`、`build`、`install*`。
- 在这台机器上**禁止**执行 `gradle --dry-run`、`gradle tasks`、`gradle help` 等任何会启动 Gradle 守护进程的命令。
- 在这台机器上只做：读写源码、读写配置、`git` 操作、阅读文档。
- 在这台机器上，构建与验证一律交给 **GitHub Actions**。

原因：这台机器 JDK/SDK 版本与 CI 不一致（本机 JDK 17、仅 android-35），本地构建结果不可信，且会污染工作区与耗时。这是个人环境限制，不是对项目构建方式的规范。

**对其他开发者**：欢迎使用本机 Gradle / IDE 进行迭代。无论是否本地构建过，合并前都必须以 CI 结果为准。

## 2. 验证闭环：以 CI 为准

**合并前的最终验收标准是 GitHub Actions 通过**。本地构建只是开发期的辅助手段（是否执行由各开发者自行决定），不能替代 CI。

- 失败时读取日志：`gh run list --limit 5` → `gh run view <run-id> --log-failed`
- 修复后再推，直到 `CI` 工作流绿灯。
- **不允许**在 CI 未绿的情况下声称某项改动「已完成」。

### 2.1 两条发布通道

| 通道 | 谁产出 | 何时 |
| --- | --- | --- |
| **正式版** | `Release` 工作流 | 推送 `v<major>.<minor>.<patch>` 标签，且标签必须在 `main` 上 |
| **预发行** | `Prerelease · 预发行发布` | **自动**，转正式 PR 且 R8 绿了之后 |

- R8 在 `Shrink · R8 收缩与签名` 工作流里：只有 PR（含草稿）、合并到 `main`、手动派发触发，
  开发分支推送根本不启动它。它必须是**独立工作流**——被 `if:` 跳过的作业仍会发布
  check run，而 GitHub 把 skipped 算作必选检查通过，门槛会被一条跳过记录满足。
- 预发行的包就是 `Shrink` 产出的那一个，`Prerelease` 不重新构建。
- 六个工作流的分工见 [开发手册 §2.3](docs/DEVELOPMENT.md#23-六个工作流分别做什么)。
- fork 的 PR 永不签名、永不发布。
- 详见 [ADR-079](docs/adr/ADR-079-branch-ci-and-prerelease-channels.md)。

## 3. 模块耦合准入（R1）

新增任何功能前，先书面回答这四问，答不上来不写代码：

1. 属于哪个模块？新增模块还是并入现有模块？
2. 依赖谁？谁依赖它？是否单向？是否成环？
3. 对外接口是什么？是否足够窄？
4. 是否有数据格式变更？是否向后兼容？

**目标不是「每个模块都能被整体摘掉」，而是「单个功能的改动不要把整个应用弄坏」。**
判断标准：依赖单向、无环，跨模块只走窄接口，不出现一个 feature 直接摸另一个 feature 的内部实现。

依赖方向由 `tools/check-module-graph.sh` 强制，CI 第一步就会跑。新增依赖边 = 改架构 = 必须先在 [开发手册 §3](docs/DEVELOPMENT.md#3-模块图与依赖方向r1) 登记。

> **已废止：R3「模块必须可整体移除」。** 不再要求任何模块能被摘掉，CI 也不再验证这一点。
> 为它服务的 `-Pmeteor.excludeModules` 开关、条件源码集（`src/indexEnabled` 等）与对应替身实现已全部删除，
> 模块一律无条件参与构建。将来若确实需要按需裁剪的构建，另写 ADR 重新引入。

## 4. 接口冻结（R2）

`core-crypto`、`core-storage`、`core-backup`、`feature-editor`、`feature-ai`、`core-index` 中标注 `FROZEN INTERFACE` 的签名**不得修改**。

新增能力只能：新增模块，或新增带默认实现的方法。改签名必须先写 ADR。

完整冻结清单（7 个接口）与合规的扩展先例见 [开发手册 §8](docs/DEVELOPMENT.md#8-冻结接口r2)。
其中包含一条容易忽略的硬要求：**`app/proguard-rules.pro` 必须保留 `-keepclassmembers enum *`**，
因为 `MediaKind`、`DarkMode` 等枚举按 `valueOf(name)` 读写磁盘，被 R8 改名后旧档案会静默读不回来。

## 5. 版本与依赖

- 所有版本集中在 `gradle/libs.versions.toml`，禁止在模块里硬编码版本号。
- **升级 AGP / Kotlin / Gradle / Compose BOM 必须单独成一次提交**，提交信息写明理由，并等 CI 绿。
- 禁止一次提交里既加功能又升版本——出问题时无法定位。

## 6. 提交与分支

- 分支：`main` 始终可构建。功能走 `feat/<name>`。
- **`main` 受分支保护**：只能经 PR 合入，PR 必须与 `main` 同步且三项必选检查全绿
  （`Module graph`、`Build / Test / Lint`、`Release shrink (R8)`）。管理员可绕过，仅限救火。
- **功能分支禁止改 `versionCode` / `versionName`**（§5、开发手册 §18.4）。
  改了会让预发行与正式版不再共享 `versionCode`，装了预发行就装不回正式版。
- 提交信息用中文，一句话说清「做了什么」，例如 `feat(storage): 实现 frontmatter 解析`。
- 一次提交只做一件事。

## 7. 禁止入库的内容

- 任何密钥、keystore、`secrets.properties`、API key。
- 构建产物（`build/`、`*.apk`）。
- 本机路径文件（`local.properties`）。

## 8. 语言与文案

- 代码里**零硬编码中文**，全部走 `strings.xml`。
- 默认资源 `values/` 即中文，后续新增语言靠 `values-xx/`。

## 8.1 发布说明必须中文手写

- 每次发版前在 `docs/releases/<tag>.md` 写好中文发布说明，包含「新增 / 修复 / 变更 / 已知限制」。
- CI 的 `Release` 工作流读取该文件作为 Release 正文；**文件缺失会让发布任务直接失败**。
- 禁止使用 GitHub 自动生成的英文 PR 列表作为发布说明。
- 面向用户的文案（Release、README、提交信息、Issue 回复）一律中文。
- **例外：预发行（`v1.8.1-rc.82.ec8c49e` 这类）不写 `docs/releases/` 文件。**
  `Prerelease` 工作流用中文模板生成正文（提交标题取自本仓库的中文提交信息），
  且这个模板只是「本次包含哪些提交」，不是对外宣布的版本。正式版仍然必须手写。

## 9. 依赖注入边界

Hilt 只出现在 `:app`。`core-*`、`feature-*` 模块保持纯 Kotlin 类型，由 `:app` 的 `di/AppModule.kt` 负责组装。这样换实现时不必改 DI 图，也不会让一个功能模块把依赖注入框架传染给整棵树。
