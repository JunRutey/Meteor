# 发布说明目录

本目录存放**正式发布**的中文发布说明。Release 工作流把它们作为 GitHub Release 正文。

> **预发行不写在这里。** `v1.8.1-rc.82.ec8c49e` 这类预发行由
> [`Prerelease`](../../.github/workflows/prerelease.yml) 工作流自动发布，正文是 CI 生成的中文
> 模板（提交列表），不对应本目录下的文件。见 [ADR-079](../adr/ADR-079-branch-ci-and-prerelease-channels.md)。

## 约定

1. **文件名必须等于 git tag**：`v0.7.0.md` ↔ tag `v0.7.0`。
   Release 工作流按 `${tag}.md` 查找，找不到直接失败（不允许用 GitHub 自动生成的英文 PR 列表）。
2. **正文用中文手写**，包含「新增 / 修复 / 变更 / 已知限制」四节；
   写用户能感知的变化，不要把没进过正式版的内部分改动写成升级收益。
3. **内容要与应用内 `app/src/main/assets/changelog.md` 对齐**，
   那份是「关于」页里用户能看到的历史。
4. **这条同步现在由 CI 强制**：`Release` 工作流在发布前检查 `app/src/main/assets/changelog.md`
   里是否存在 `## <tag>` 段落（见 [ADR-066](../adr/ADR-066-in-app-changelog-sync-guard.md)），
   缺失会让发布任务直接失败。

## 发布流程

1. 功能分支开 PR，转正式后 CI 三项全绿（草稿 PR 不跑 R8，无法合并）。
2. 单独一次提交改 `app/build.gradle.kts` 的 `versionCode` 与 `versionName`。
3. 单独一次提交写 `docs/releases/<tag>.md`，并同步 `assets/changelog.md`。
4. 推 `main`，确认 CI 绿灯（`AGENTS.md` §2：CI 未绿不得视为完成）。
5. 打附注标签（`git tag -a v0.x.y -m "v0.x.y: 一句话概括"`）并推送标签，触发 Release。
   标签必须指向 `main` 上的提交，且形状必须是 `v<major>.<minor>.<patch>`——
   预发行形状的标签会被 `Release` 直接拒绝。

## 例外：v0.6.0 / v0.6.1 / v0.6.2

这三份是**调试期构建**的说明，当时没有打 tag、也没有发布 GitHub Release
（远端标签只有 v0.1.0 / v0.3.0 / v0.4.0 / v0.6.3 / v0.7.0）。
保留它们只是留个历史记录，**不要用它们对外发布**；
将来若要补发，先确认对应代码状态，再按上面的流程重新写。
