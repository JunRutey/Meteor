# ADR-076 · 应用锁绑定 CryptoObject，CI 拆分 R8 作业

> 状态：已采纳。关联：[ADR-072](ADR-072-app-update-prompt-and-mirror-sources.md)（同为维护性改动）。
> 直接动因：CodeQL 告警 `java/android/insecure-local-authentication`（CWE-287）自
> 2026-11-07 起一直 open，同时 CI 单次 PR 反馈接近 5 分钟。

## 一、问题

三件事被放在一起处理，因为它们的证据来自同一次排查：

1. **应用锁可被绕过**。`EncryptedPrefsAppLock.onAuthenticationSucceeded` 只判断
   "回调被调用"，从未读 `result.cryptoObject`。系统 prompt 只是"被展示过"，并不等于
   "平台真的验证了人"：hook 工具直接调用回调即可放行。CodeQL 的 CWE-287 查询判定的正是
   这一点（查询实现见 `AuthenticationSuccessCallback` / `getAResultUse`）。
2. **CI 关键路径被 R8 占住**。`:app:assembleRelease` 与 debug 构建串在同一条 Gradle 命令里，
   而开 `isMinifyEnabled` + `isShrinkResources` 的 release 变体单独要 3 分钟以上（实测
   `minifyReleaseWithR8` → `packageRelease` 之间的间隔为 208–211 秒），于是每个 PR 都要等
   收缩器跑完才出结论。
3. **依赖漏洞这条链是空的**。仓库依赖图里只有 GitHub Actions 与仓库自己，
   没有任何 Gradle 依赖，Dependabot 因此永远没有比对材料，"没有告警"只是"没被分析"。

## 二、决定

### 二.1 应用锁改用 Keystore 绑定的 CryptoObject

新增一把独立密钥 `meteor_app_lock_key`（`setUserAuthenticationRequired(true)`，
无有效期窗口，即 per-use；`setInvalidatedByBiometricEnrollment(true)`），
prompt 以 `CryptoObject` 启动，解锁 = "用这把密钥解开 `app_lock_proof`"。

- 首次在 API 30+ 解锁时顺手 `ENROLL`：加密一段已知明文存进 `meteor_app_lock` 命名空间。
- 之后 `VERIFY`：只有解出同一段明文才放行。
- 关闭应用锁时删除证明，避免重新开启时跳过登记。

**不复用 `meteor_file_key`**：那把密钥没有用户认证约束，档案的加解密不能因为多了一次
身份验证而被拖慢或被打断；应用锁是界面门禁，两者边界不能混（§6.1）。

### 二.2 绑定不可用时降级，而不是失败

per-use 的设备凭据授权从 API 30 开始，`CryptoObject` 也不接受 Class 2 生物识别。
硬要求绑定会让"只设了锁屏密码的 Android 10 手机"永远解不开自己的档案。

所以 `chooseAuthMode(sdkInt, cryptoAuthenticatorsAvailable, hasBinding)` 是一张纯函数决策表
（模块内可见、JVM 可单测）：

| 条件 | 模式 |
|---|---|
| SDK < 30 | `PLAIN` |
| 只有 Class 2 生物识别 | `PLAIN` |
| SDK ≥ 30 且未存证明 | `ENROLL` |
| SDK ≥ 30 且已存证明 | `VERIFY` |

`KeyPermanentlyInvalidatedException`（新增录入作废了密钥）不清空锁、不报错：清掉旧证明与
旧密钥，按当前录入重新 `ENROLL` 一次。**降级永远好过把主人挡在档案外面。**

### 二.3 CI 拆出独立的 `shrink` 作业

`CI` 变成三个 job：`module-graph` → (`verify` ‖ `shrink`)。`verify` 只做
`assembleDebug + testDebugUnitTest + lintDebug`；`shrink` 单独做 `assembleRelease`，
另加一步校验 `app/proguard-rules.pro` 仍保留 `-keepclassmembers enum *`（§8.3）。

覆盖面没有减少 —— R8 仍然在每个 PR 上跑 —— 只是它不再阻塞 `verify` 的结论。

### 二.4 打开配置缓存

`org.gradle.configuration-cache=true`，配 `problems=warn`。
配置缓存是优化项，第三方插件暂时不兼容时应该少一次复用，而不是让流水线红掉。

### 二.5 依赖漏洞链路补全

新增 `dependency-submission.yml`：推 `main` 与每周一各提交一次 Gradle 依赖图
（`contents: write` 是 Dependency Submission API 的要求，因此只在 `main` 上跑 ——
fork 的 PR 拿不到写权限，为一个单人维护的仓库搭 `workflow_run` 中转不值得）。

新增 `dependabot.yml`，**只自动升级 GitHub Actions**：AGENTS.md §5 要求
AGP / Kotlin / Gradle / Compose BOM 的升级单独提交并写明理由，机器人写不了那个理由；
依赖库的安全告警仍会经依赖图到达。

## 三、R1 四问

1. **属于哪个模块？** 全部落在 `core-crypto` 与 CI 配置，不新增模块。
   `LockAuthMode` 是 `internal`，不进公开 API。
2. **依赖谁？是否成环？** `core-crypto` 仍是叶子（§3.1）。新代码只用已有的
   `androidx.biometric` 与 `androidx.security-crypto`，未新增依赖边。
3. **对外接口是否够窄？** 冻结接口 `AppLock` 一个签名未动；新增的只有模块内可见的
   `chooseAuthMode` 与两个 `private` 内部类型。
4. **数据格式变更？** 新增偏好键 `app_lock_proof`（同命名空间）。它是"可重建的本地状态"：
   丢失、损坏或版本不匹配都只会导致重新 `ENROLL`，不会丢档案内容，也不进备份。

## 四、后果

- hook 直接调用成功回调不再能打开应用；CodeQL CWE-287 告警应当转为 closed。
- API 26–29 与"仅弱生物识别"的设备行为不变（仍走纯系统 prompt），这是有意的取舍。
- PR 的 `Build / Test / Lint` 不再等 R8；`Release shrink (R8)` 必须绿，否则仍算 CI 红。
- 依赖图首次提交后，Dependabot 可能一次性报出一批既有依赖的已知漏洞 ——
  这是把原先看不见的问题变可见，不是新增风险。
- 仓库当前没有分支保护，job 改名不受约束；将来配保护时须同步三处 `name:`。

## 五、不变量

- 没有服务端；依赖图提交只发往 GitHub 的 Dependency Submission API。
- 应用锁仍只是身份门禁，不是加密边界（§6.3）；档案密钥不绑定生物识别。
- 面向用户的文案全部走 `strings.xml`；本次未新增文案。
