# ADR-077 · AGP 9 构建链路升级与构建时间优化

> 状态：已采纳。关联：[ADR-076](ADR-076-app-lock-crypto-binding-and-ci-split.md)（CI 拆出 R8 作业、打开配置缓存）。
> 直接动因：AGP 8.9.3 工具链整体老化；Dependabot 55 条 open 告警全部来自其内部构建依赖；
> media3 被 compileSdk 35 锁在 1.9.x。

## 一、问题

1. **工具链老化，构建时间吃不到新工具链的红利**。AGP 8.9.3 / Gradle 8.11.1 /
   Kotlin 2.0.21 / KSP1（2.0.21-1.0.28）/ Hilt 2.52 是一条 2025 年上半年的组合：
   KSP 还是旧实现，Kotlin 2.2 的 K2 收益、AGP 9 的新 R8、Gradle 9 的配置缓存改进都享受不到。
2. **Dependabot 55 条告警全是构建工具链噪声**。按 §8.4 的分类判据，`io.netty`（41 条）、
   `org.bouncycastle`（6 条）、`commons-compress`（2 条）、`jose4j`、`jdom2`、
   `kotlin-gradle-plugin`、`guava 33.0.0-jre`、`protobuf-java/kotlin` 都只在构建 JVM 里跑，
   不进 APK；它们随 AGP 8.9.3 与 Dagger SPI 的内部依赖被解析进依赖图，只能靠升级
   AGP / Kotlin / Gradle 消掉。
3. **media3 被锁在 1.9.x**。1.10.0 起 `minCompileSdk = 36`，而本项目 compileSdk 35
   （见原 §17.3 约束），只能拿 1.9.4。

## 二、决定

### 二.0 版本矩阵

| 组件 | 原 | 新 | 依据 |
|---|---|---|---|
| AGP | 8.9.3 | **9.5.3** | 9.x 线最新稳定（9.6 仅 alpha）；9.0–9.5 共享同一 KGP 钉定 |
| Gradle（四个 workflow 同步） | 8.11.1 | **9.6.0** | AGP 9.5 的最低与默认要求 |
| Kotlin（KGP） | 2.0.21 | **2.2.10** | AGP 9.0–9.5 内置 Kotlin 钉死 KGP 2.2.10 |
| KSP | 2.0.21-1.0.28（KSP1） | **2.3.14**（KSP2） | 见 二.2 的版本线取舍 |
| Hilt | 2.52 | **2.59.2** | Dagger 2.59 起 Hilt Gradle Plugin 才支持 AGP 9 |
| Compose BOM | 2025.12.01 | **2026.06.01** | ui 1.11.4（minCompileSdk 35）；2026.08+ 的 ui 1.12 要 compileSdk 37 |
| compileSdk / targetSdk | 35 / 35 | **36 / 36** | 解锁 media3 1.10.x；AGP 9.5 支持到 API 37 |
| media3 | 1.9.4 | **1.10.1** | 解锁后的既定升级；仍传 guava 33.3.1-android，约束保留 |

**Hilt 取 2.59.2 而不是 2.60.x**：2.60 线用 Kotlin 2.3.21 构建，与 AGP 9.0–9.5 钉死的
KGP 2.2.10 不齐；2.59.2 正好落在「支持 AGP 9 + Kotlin 2.2.x 元数据」的交点上。
**Compose BOM 取 2026.06.01**：逐个核对过 AAR 元数据（`aar-metadata.properties`），
ui 1.12.x 的 `minCompileSdk=37`，是 compileSdk 36 够不到的最新一档；2026.06.01 是
compileSdk 36 下能用的最新 BOM。**Gradle 取 9.6.0 而不是最新的 9.9.x**：9.6.0 是 AGP 9.5
文档的默认配对值，首发求稳；9.6→9.9 的收益值得后续单独一次提交去吃。

### 二.1 原子提交例外（对 AGENTS.md §5）

AGENTS.md §5 字面上要求「AGP / Kotlin / Gradle / Compose BOM 升级各自单独成一次提交」。
本次把 **AGP / Gradle / Kotlin / KSP / Hilt 合并为一个原子提交**
（「chore(build): 构建链路原子升级到 AGP 9.5.3」），Compose BOM 仍按 §5 单独成提交。
合并的理由是它们物理上不可拆，拆开必然产生编不过的中间提交，违背「可追溯、可回滚」
这条规则的本意：

1. AGP 9.5 要求 **Gradle ≥ 9.6.0**——Gradle 不先行到位，AGP 一落地就构建失败；
2. AGP 9 默认启用**内置 Kotlin**，`org.jetbrains.kotlin.android` 与新 DSL 不兼容，
   必须在同一次改动里移除该插件，KGP 钉在 AGP 附带的 2.2.10——「升 Kotlin」与
   「升 AGP」在 AGP 9 里本来就是同一个动作；
3. AGP 9 强制 **KSP2**：KSP1 不能与 KGP 2.2.10 共存，且 KSP 的生成源码注册方式
   必须换成内置 Kotlin 兼容的 API（见 二.2），一步到位；
4. **Hilt Gradle Plugin 2.52 不支持 AGP 9**（Dagger 2.59 起才支持），不随行升级则
   `:app` 直接配置失败。

§5 的本意是「版本升级不要和功能混在一次提交里」，本次以独立的原子提交满足该本意；
compileSdk、media3、Compose BOM、构建优化、文档仍然各自成提交并逐个等 CI 绿。

### 二.2 内置 Kotlin 迁移与 KSP 版本线

- 全部 17 个 build 文件移除 `kotlin-android` 插件声明，`libs.versions.toml` 删除对应条目；
  `kotlin = 2.2.10` 只剩 `org.jetbrains.kotlin.plugin.compose` 引用（Compose 编译器插件
  仍需显式应用；声明与 KGP 同版本可让 Gradle 自动对齐 KGP）。
- 移除各模块 `android.kotlinOptions { jvmTarget = "17" }`：该 DSL 已被 AGP 9 移除，
  内置 Kotlin 的 `jvmTarget` 默认取 `compileOptions.targetCompatibility`（= 17），行为不变。
- **KSP 取 2.3.14 而不是 2.2.10-2.0.2**：后者按旧的「Kotlin 版本-KSP 版本」配对，
  但其生成源码是经 `kotlin.sourceSets` 注册的，被 AGP 9 内置 Kotlin 直接判错
  （`android.disallowKotlinSourceSets`）。KSP 2.3.0 起版本号与 Kotlin 解耦，
  2.3.x 用内置 Kotlin 兼容的方式注册生成源码（2.3.10 还专门修了
  「AGP 9 built-in Kotlin 下的 R 类解析」），Google 的 KSP 迁移文档也以 2.3.x 为推荐线；
  AGP 9.0–9.5 对 KSP 的运行时约束（≥ 2.2.10-2.0.2）同样被满足。
- 不设置 `android.builtInKotlin=false`：AGP 10 将移除停用开关，没有理由走回头路。

### 二.3 compileSdk 36、media3 1.10.1 与 Compose BOM 适配

- media3 1.10.1 的 POM 仍然传递 `guava 33.3.1-android`（带反序列化资源耗尽通告），
  `feature/media` 里的 guava 约束**原样保留**：版本号留在 `libs.versions.toml`
  （33.7.2-android），构建脚本只引用坐标，符合 AGENTS.md §5。
- compileSdk/targetSdk 35→36 独立成提交：AGP 9.5 本身不要求 36（API 35 仅需 AGP ≥ 8.6），
  所以它可以是一个独立的绿提交，媒体栈解锁放在它之后。
- **Compose BOM 升级带出一个真实的 lint 修复**：Compose UI 1.11 新增
  `NonObservableLocale` 检查，把「可组合函数里 `Locale.getDefault()`」判为 error
  （locale 读取不可观察，系统换语言不会触发重组）。`:app` 三处调用点
  （`ui/life/BirthDatePicker.kt`、`ui/diary/DiaryScreenHeader.kt`、`ui/life/LifeClockScreen.kt`）
  改用官方推荐的 `LocalLocale.current.platformLocale`（可观察，返回 `java.util.Locale`，
  下游格式化代码不变），随 Compose BOM 提交一并落地以保证该提交独立绿灯。
  只动 `:app` 的 UI 层，不碰任何 FROZEN INTERFACE。

### 二.4 构建时间优化：应用了什么、为什么

| 优化 | 状态 | 为什么 |
|---|---|---|
| 内置 Kotlin + K2（KGP 2.2.10） | 随 AGP 9 自动生效 | 少一层 kotlin-android 插件适配与兼容垫片；AGP 官方称部分场景更快；Kotlin 2.x 仅剩 K2 编译器 |
| KSP2（2.3.14） | 随 AGP 9 强制切换 | KSP1 停止维护线；KSP2 增量与并行处理更好，Hilt 处理器自 Dagger 2.54 起兼容 KSP2 |
| 新一代 R8 | 随 AGP 9.5.3 自动生效 | 资源缩减并入 R8 编译器（旧实现已删除）；`android.r8.optimizedResourceShrinking` 默认开启，类+资源联合缩减能删掉更多资源 |
| `org.gradle.configuration-cache.parallel=true` | 显式开启（Gradle 9.6） | 配置缓存条目并行存取；沿用开发手册 §2.6 的「缓存是优化项」哲学，配 `problems=warn` 兜底 |
| `org.gradle.tooling.parallel=true` | 显式开启（Gradle 9.4+） | Tooling API 动作（IDE sync）并行化；不影响 CLI 构建，纯收益 |
| Gradle 8.11.1 → 9.6.0 | 生效 | Gradle 9 系列把配置缓存作为首选执行模式，任务执行与内存管理持续优化 |
| **Isolated Projects** | **不启用** | Gradle 9.6 文档标注仍为 experimental（尚未 incubating），违规是硬失败；`problems=warn` 虽能降级为警告，但并发异常仍可能炸构建。无人值守 CI 不适合首发，启用需另写 ADR |
| **Kotlin Build Tools API**（`kotlin.compiler.runViaBuildToolsApi`） | **不启用** | Kotlin 2.2 的实验特性，收益集中在 in-process 编译策略支持增量；本项目默认 daemon 策略，收益不明确 |
| Gradle 9.9.x / Compose BOM 2026.08+ / media3 1.11.x / Hilt 2.60.x | **本次不追新** | 各有明确的阻塞或不齐（KGP 2.3、compileSdk 37），见 二.0；后续按 §5 单独提交 |

**实测（本 PR 的 CI 运行，均为冷缓存的 pull_request 运行，噪声较大）**：

| 运行内容 | Build / Test / Lint | Release shrink (R8) | CodeQL java-kotlin（`clean :app:assembleDebug`，无构建缓存） |
|---|---|---|---|
| 升级前基线（main） | 7m50s | 5m9s | 7m25s |
| 原子工具链提交 | 7m15s | 6m19s | ~7m |
| compileSdk 36 | 9m15s | 6m36s | 5m43s |
| media3 1.10.1 | 7m39s | 7m52s | 6m21s |
| Compose BOM 2026.06.01 | 9m1s | 6m36s | 6m26s |
| 并行配置缓存等 | 7m5s | 6m20s | — |

读法要诚实：冷缓存单次运行里 wall-clock 基本持平（±2 分钟都是 runner/下载噪声），
**唯一方向一致的改善是 CodeQL 的全量干净构建**（同一命令 `clean :app:assembleDebug
--no-build-cache`：7m25s → 6 分钟上下），这正是 K2/KSP2 编译与新 R8 直接作用的场景；
并行配置缓存与构建缓存的收益在**同一分支的重复构建**里才显现，冷启动首跑无从体现。
R8 作业反而比基线略慢（新 R8 的精确资源缩减做更多分析换更小的 APK），属于有意的取舍。

## 三、R1 四问

1. **属于哪个模块？** 不新增模块；除 二.3 的三处 `:app` UI 调用点适配外，
   全部落在构建脚本、`libs.versions.toml`、四个 workflow 与文档。
2. **依赖谁？谁依赖它？** 依赖边零变更（§3.1 未动，`tools/check-module-graph.sh` 照常）；
   media3 1.10.1 仍走 `feature-media` 原有的依赖位置，guava 约束仍在原处。
3. **对外接口是什么？** 六个 FROZEN INTERFACE（§8）零改动；`app/proguard-rules.pro`
   的 `-keepclassmembers enum *` 原样保留。
4. **数据格式变更？** 无。磁盘档案格式、备份格式、枚举持久化方式均不变。

## 四、后果

- **R8 规则语义变化已逐条核查**。AGP 9 默认打开 `android.r8.strictFullModeForKeepRules`：
  `-keep class A` 不再隐含保留 `<init>()`。本仓库三条 `-keep class` 规则
  （core-crypto/core-storage/media3）都显式写了 `{ *; }`，不受影响；`-keepnames`、
  `-keepclassmembers enum *` 语义不变。`shrink` 作业的枚举校验在每个 PR 上继续当回归闸。
- **targetSdk 36 的系统行为变化**（edge-to-edge 强制等）将随下一次发版到达用户，
  发布说明必须覆盖（§8.1）。
- **R 类编译期常量性变化**：AGP 9 默认 `android.enableAppCompileTimeRClass=true`，
  应用侧 R 字段不再是常量；当前代码没有把 R 字段用在 `switch`/常量表达式里，
  未来若用到需改成 if 链。
- **新 lint 规则会继续拦下同类问题**：`NonObservableLocale` 已在 二.3 修复；另有
  `ClickableText`、`hiltViewModel` 包迁移等弃用警告（各约十余处），暂不构成错误，
  留待单独提交清理。
- **Dependabot 告警预期大幅下降**：55 条告警全部来自 AGP 8.9.3/KSP1/Hilt 2.52 的内部
  构建依赖，AGP 9.5.3 + Hilt 2.59.2 的新依赖树应消掉绝大部分；以合并后
  `dependency-submission` 重新提交的依赖图为准复核（§8.4）。
- **升级窗口记录**：compileSdk 36 解锁了 core-ktx 1.17+、lifecycle 2.11、navigation 2.10、
  hilt-navigation-compose 1.4、biometric 1.4、media3 1.10.x（本次已升）；它们仍按 §5
  各自单独提交。compileSdk 37 才能解锁 Compose BOM 2026.08+（ui 1.12）。

## 五、不变量

- R2 冻结接口零改动；`app/proguard-rules.pro` 的 `-keepclassmembers enum *` 不得删除。
- 版本号全部集中在 `gradle/libs.versions.toml`，构建脚本无硬编码版本。
- 四个 workflow 的 Gradle 固定值必须永远一致（§2.1）。
- 本机不跑 Gradle；验收一律以 GitHub Actions 为准（AGENTS.md §1–§2）。
- 代码零硬编码中文；本次无 `strings.xml` 变更（locale 适配用的是 Compose API，不是文案）。
