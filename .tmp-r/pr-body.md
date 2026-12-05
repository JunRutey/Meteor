## 功能

日记只读预览页新增「分享」：把整篇日记生成成一张分享图——

- **左上角**：应用图标 + 应用名称（Meteor）；
- **正文**：与预览页同一套 Markdown 语义（标题 / 列表 / 分隔线 / 行内着色），内联图片按宽度铺开；
- **右下角**：日记时间水印（写入时刻 `yyyy-MM-dd HH:mm`，半透明圆角小签，正文被截断时仍完整可见）；
- **两个出口**：「保存到本地」走系统文件选择器（SAF）；「分享…」经 `cacheDir/share` + FileProvider 唤起系统分享框（与相册分享同一管线，并同样通知应用锁状态机放行这段往返）。

## R1 准入四问

1. **属于哪个模块？** 并入 `:app`（新增 `ui/share` 包）。相册分享的既有管线（`ImageShareFile` / `MediaShareFile` / FileProvider）就在 `:app`，日记分享图同性质；不新增模块。
2. **依赖谁？谁依赖它？** 依赖 `core-storage`（经既有 ViewModel 取正文与图片）、`feature-editor`（`MarkdownStyles` / `MarkdownReferences` 复用同一套行级解析）。无新依赖边、无环。
3. **对外接口？** 无跨模块新接口；`feature-editor` 仅把已有的 `MarkdownReferences` / `LineReference` 由 `internal` 放宽为 public（增量暴露，签名未变），解析规则保持一份，宿主不手写正则。
4. **数据格式变更？** 无。分享图只进系统缓存 / 用户选定的位置，不进档案、不改任何磁盘格式。

## 技术方案（参考成熟开源实现）

- 生成：Android 官方的 [GraphicsLayer 捕获方案](https://developer.android.com/develop/ui/compose/graphics/draw/modifiers#write-bitmap)（`drawWithContent` + `record {}` + `toImageBitmap()`），全高度内容按社区 [「捕获完整高度」做法](https://stackoverflow.com/questions/76405691/capture-the-full-composable-height-in-screenshot-test) 以无约束测量绕开屏幕裁剪；
- 实现上用双层 `Layout` 处处满足约束：外层报 0×0（页面零感知）、内层无界测量记录整棵子树，不依赖"子节点超约束返回尺寸"的未定义行为；
- 保存 / 分享沿用本仓库既有约定：SAF 是唯一写出口（与日志导出、备份导出一致，零存储权限）；系统分享走 `${applicationId}.share` FileProvider 缓存文件；
- 参考项目：开源日记应用 [Easy Diary](https://github.com/hanjoongcho/aaf-easydiary) 的「日记明信片」分享交互（卡片 + 图片 + 系统分享）。

## 测试

- `DiaryShareBodyTest`（6 例）：字数预算截断、媒体条数上限、超长单行、截断处空行、空正文；
- `ShareImageFileTest`（4 例）：建议文件名、缓存文件名、防覆盖、文件系统安全字符；
- 合并以 CI 绿灯为准（本机不跑 Gradle，见 AGENTS §1）。

## 已知限制

- 单张分享图高度上限 8192px（GPU 纹理 / 位图内存兜底），超长日记按字数（3200 字）与媒体条数（4 条）先截断并在图上标注；
- 视频 / 音频引用不内嵌进图（只保留文字描述）；
- 分享图跟随应用当前明暗主题；生成效果需真机冒烟（离屏录制链路无法用单测覆盖）。

[![](https://img.shields.io/badge/powered_by-dsh-4D6BFE?style=flat-square&logo=deepseek&logoColor=white)](https://github.com/deepseek-ai/deepseek-harness)
