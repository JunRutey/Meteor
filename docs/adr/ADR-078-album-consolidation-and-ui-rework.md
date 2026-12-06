# ADR-078 · 相册功能收敛与界面重排

- 状态：已采纳（实施中）
- 日期：2026-12-05
- 关联：[ADR-052](ADR-052-media-album-hub.md)（媒体总纲）、
  [ADR-054](ADR-054-album-hub-and-sort-toggle.md)（相册总入口与排序开关）、
  [ADR-060](ADR-060-merged-bottom-quick-entries.md)（快捷入口合并）、
  [ADR-065](ADR-065-delete-records-page-and-merge-files-into-album.md)（记录页并入相册）、
  [ADR-068](ADR-068-daily-question-replaces-save-memory.md)（添加媒体）

## 一、问题

相册在 ADR-054 → 065 → 068 三轮里一路吸收了新能力，每一轮都是「再加一个入口 /
再加一条状态通道」，没人回头收口。维护者反馈「相册部分功能有些杂乱」。审计确认
杂乱有五处，其中三处是**同一个功能有两份实现**：

| # | 现象 | 性质 |
|---|---|---|
| 1 | 顶栏并排两个文字入口「添加媒体」与「导入文件」 | 同一动作（把设备里的东西导入相册）两处入口，用户要先理解两条管线的区别才能选 |
| 2 | `GalleryViewModel` 六条 flow、`GalleryScreen` 两个横幅 | 同一件事（导入的进度与结果）两套状态，且两张横幅能同时出现、互相不说话 |
| 3 | `GalleryIcons.kt` 与 `feature-media` 的 `MediaGlyph.kt` 各画一套图标 | Back / Check / Video / Audio / File 五个图标逐条重复 |
| 4 | 筛选胶囊固定渲染五个「全部/图片/视频/音频/文件」 | 空分类也给胶囊，点进去是空网格——这正是 ADR-065 里的原始投诉形态 |
| 5 | 筛选胶囊横向排布不滚动、日分组头是实心胶囊、空态只有一句纯文字 | 窄屏上末位胶囊被裁掉；日头与筛选胶囊同色同形；空态没有行动入口 |

另外两个静默问题：

6. `MAX_ITEMS = 120` 截断后**没有任何提示**，用户以为老照片丢了。
7. 从日历带 `?date=` 进来后，日期是标题文字，**没有清除入口**，只能退出重进。

## 二、决策

### 2.1 导入入口：合并为一个「导入」，来源选择放进底部表

顶栏只留一个「＋ 导入」。点击后弹出 `ModalBottomSheet`，两行：

- **照片 · 视频 · 音频** → 设备媒体选择器 → `MediaImporter`（ADR-068 管线）
- **文件** → 文档选择器 → `AttachmentImportCoordinator`（ADR-065 管线）

理由：用户真正的决策是「照片还是文件」，不是「我该点哪个按钮」。两条管线的差别
（是否有正文、是否进搜索索引、大小上限）是**实现细节**，用副标题一行说明即可，
不该变成顶栏两个并列入口。媒体排在前面，因为它是绝大多数情况。

**两个来源各自用哪个选择器，规则不同：**

- **照片 · 视频 · 音频** → **跟随设置**里的 `MediaPickerMode`（ADR-059）。
  `IN_APP` 开内置选择器（独占路由 `media-picker`，结果经上一个 back stack entry 的
  `savedStateHandle` 回传），`SYSTEM` 走系统文档选择器。与日记编辑器、人物页用的是
  **同一个判断**，用户在哪改设置相册都跟着变。内置选择器值得保留的理由是它带
  EXIF 拍摄时间与时长——「按源数据排序」依赖这些元数据，系统选择器拿不到。
- **文件** → **固定**系统文档选择器，不跟随设置。内建选择器只列 `MediaStore` 里的
  图片/视频/音频，文档（txt、聊天记录、压缩包）根本不在它的索引里；让它「跟随」
  只会得到一个永远选不到文档的选择器。

注意：`@OptIn(ExperimentalMaterial3Api::class)` +
`rememberModalBottomSheetState`，与 `feature-ai` 的会话抽屉同一套用法，不引入新依赖。

### 2.2 导入状态：六条 flow 合成三条

```kotlin
// 旧
importingFile: StateFlow<Boolean>          addingMedia: StateFlow<Boolean>
importProgress: StateFlow<Pair<Int,Int>?>  addMediaProgress: StateFlow<Pair<Int,Int>?>
importSummary: StateFlow<AttachmentImportSummary?>  addMediaSummary: StateFlow<Pair<Int,Int>?>

// 新
importing: StateFlow<GalleryImportSource?>      // MEDIA | FILES | null
importProgress: StateFlow<Pair<Int,Int>?>
importSummary: StateFlow<GalleryImportSummary?>
```

`GalleryImportSummary` 把 `AttachmentImportSummary` 的四个字段（含 `skipped`、
`indexFailed`）与媒体导入的 `(imported, failed)` 合成**一个**类型；媒体导入把
`skipped` / `indexFailed` 留在默认值。两者之所以能共用，是因为**相册同一时刻只跑
一次导入**：`importFiles` / `importMedia` 都在入口处 `_importing.value != null` 时
直接返回，第二个来源在第一个跑完前被拒绝。这比「两条通道互不覆盖」更符合用户看到
的事实——同一个相册不可能同时从两个选择器往里搬东西。

`GalleryImportSource` 的另一个用处是失败文案：文件导入失败要说「检查文件」，
媒体导入失败要说「没有可导入的媒体」。

### 2.3 图标：`feature-media` 的 `MediaGlyph` 是唯一来源

`GalleryIcons.kt` 删除，`GalleryIconKind` 的八种图标收敛进 `MediaGlyphKind`
（新增 `Plus`/`Share`/`Delete`/`Sort`，其余五种本已存在）。`MediaGlyph` 与
`MediaGlyphKind` 由 `internal` 提升为 `public`——这是**导出面变宽**，不是新依赖边：
`feature-gallery → feature-media` 早已登记。

顺带把 `GalleryScreen` 里私有复制的 `formatDuration` 换成 `feature-media` 的
`formatMediaDuration`（`MediaImportLogic.formatDuration` 的公开别名），相册、选择器
音频行、音频播放器从此共用一条格式化规则。

### 2.4 筛选胶囊：只给有内容的分类

`GalleryScreen` 新增必填参数 `counts: GalleryCounts`（`:app` 由 `AlbumMapping.counts`
从**全量**条目算出）。`GalleryCounts.available` 决定渲染哪些胶囊：

- 恒有「全部」；
- 其余分类**只有计数 > 0 时**才出现。

计数必须来自未筛选的全集：若按当前筛选取计数，其它胶囊会一起读成 0，整行塌掉。

`:app` 侧还有一条配合：一次 `albumRepository.entries()` 同时喂给 counts 和网格
（过去是 `entries(kinds)` 一次 + 隐式再来一次），窄化改在内存里做。若刷新后发现
当前筛选的胶囊已经不存在（最后一篇文件被删），自动退回「全部」并重启一次刷新，
避免停在没有选中项的空网格上。

### 2.5 界面重排

- **顶栏**：`返回 | 标题（20sp）+ 一行副标题 | ＋导入 | 排序`。原来两行小字
  （常驻「长按媒体可选择」+ 计数）合成一行：有选中时显示「已选 N 项」，否则显示
  「共 N 项 · 长按可选择」，加载中或空相册时不显示副标题。
- **筛选行**：改为 `horizontalScroll`，窄屏不再裁掉末位胶囊；日期窄化从标题变成
  **可点的胶囊**（点它 = 清除日期），与分类胶囊并列，因为二者都是筛选。
- **日分组头**：从实心 `primaryContainer` 胶囊改成「日期 + 右侧项数」的普通分隔行。
  它与筛选胶囊处在上下相邻的两行，同色同形会被读成同一类控件。
- **空态**：分两种。真空相册给「相册还是空的」+ 说明 + 一个「导入」按钮；
  有内容但当前筛选/日期为空给一句「这个分类下还没有内容」。真空相册时**不渲染
  筛选行**（没有可筛的东西）。
- **截断提示**：网格末尾追加一行「只显示最近 %1$d 项，更早的内容可以到搜索里找」。
- **排序菜单**：当前排序项加粗，从「看不出来现在是哪种」变成一眼可见。

## 三、R1 四问

1. **属于哪个模块？** 不新增模块。UI 在既有 `:feature-gallery`；图标与时长格式化
   在既有 `:feature-media`；状态合并与导航接线在 `:app`（`ui/gallery`、
   `MeteorNavHost`）。
2. **依赖谁？谁依赖它？** **无新增模块边**，`tools/check-module-graph.sh` 的白名单
   不变。`feature-gallery → feature-media` 是既有边；本次只是让 `feature-media`
   多导出两个符号。`feature-gallery` 仍不依赖 `:core-storage`。
3. **对外接口是什么？**
   - `feature-media`：`MediaGlyph` / `MediaGlyphKind`（`internal` → `public`，
     枚举新增 `Plus`/`Share`/`Delete`/`Sort`）、新增 `formatMediaDuration(Long?)`。
   - `feature-gallery`：`GalleryScreen` 参数收敛——删掉 `onImportFile`/`importingFile`/
     `importProgress`/`importSummary: FileImportSummary`/`onDismissImportSummary`(旧签名)/
     `onAddMedia`/`addingMedia`/`addMediaProgress`/`addMediaSummary`/
     `onDismissAddMediaSummary`/`filterLabel`，新增 `counts`（必填）、`dateLabel`、
     `onClearDate`、`truncated`、`truncatedLimit`、`onImportMedia`、`onImportFiles`、
     `importing`、`importSummary: GalleryImportSummary`；新增
     `GalleryCounts`、`GalleryImportSource`、`GalleryImportSummary`；
     `FileImportSummary` 删除。
   - `:app`：`GalleryViewModel` 的状态通道重构（`filterLabel`→`dateLabel`，
     六条导入 flow→三条，新增 `counts`/`truncated`/`clearDateFilter`）；
     `AlbumMapping.counts()` 新增。
   - 全部调用方只有 `:app` 一处，同步修改。
4. **数据格式变更？** **无**。不触碰 `AlbumRepository`、`AttachmentStore`、
   `MediaStore`、备份格式、密钥或通知渠道；`MAX_ITEMS` 仍为 120，只是现在会说明
   自己截断了。没有新的 DataStore 偏好键。

## 四、代价与已知限制

- `GalleryScreen` 的一次性破坏性签名变更（30 个参数里的 11 个）。这是有意的：
  保留旧参数只会让「两条通道」继续活在接口上。调用方仅 `:app`。
- 导入按钮在导入进行中变为不可点，但**没有**「取消」入口：取消语义要贯穿
  `MediaImporter` 与 `AttachmentImportCoordinator` 的批处理，属于另一件事。
- 媒体导入的上限（`MAX_ATTACHMENT_BYTES` 256 MB）只对文件生效；媒体导入没有大小
  上限，超大的视频仍会一直导入到成功或失败。
- 分类胶囊按计数隐藏，所以「导入第一个文件之前看不到『文件』分类」——这是刻意的，
  但意味着分类行会随内容增减而变化位置。
