# NotePad 记事本

移动软件开发期中实验项目。沿用课程示例的 Java、SQLite 和 ContentProvider，在原有笔记数据上加入搜索、时间戳和分类等功能。

## 功能与操作

| 功能 | 操作 |
| --- | --- |
| 显示时间戳 | 首页每条笔记按「年、月、日、时、分」显示最近修改时间。修改标题或正文会更新时间。移动、加锁、设置重要度和置顶会保留原时间。 |
| 搜索标题和正文 | 点首页右上角的放大镜进入搜索页，可在全部、标题和正文之间切换。结果会随输入刷新，首页选中的分类可作为搜索条件。 |
| 文件夹 | 点首页左上角的当前分类打开侧栏。长按文件夹可重命名、更换颜色、新建子文件夹、移动和删除。删除文件夹时，里面的笔记会移到「未分类」。新建或编辑笔记时可选择已有文件夹。 |
| 笔记快捷操作 | 右滑笔记可设置或清除 1 至 5 级重要度。左滑可置顶、编辑标签、加锁或删除，「更多」可移动到文件夹或设置重要度。 |
| 笔记加锁 | 加锁和打开加锁笔记时使用 Android 的设备屏幕锁验证。此功能需要 Android 5.0 或以上版本以及已设置的设备屏幕锁。 |
| 置顶与排序 | 在编辑页勾选置顶，或左滑点击图钉。置顶笔记用暖黄色卡片底色标记。点首页右上角的排序图标，可按修改时间或创建时间升序、降序排列。默认按修改时间从新到旧，置顶笔记始终在前，排序选择会保留到下次打开。 |
| 多选与导出 | 长按笔记后可继续勾选或全选。点底部「更多 → 导出」，可将已选笔记合并为一个 Word（DOCX）、纯文本（TXT）或 Markdown（MD）文件，并通过系统文件选择器保存。已加锁笔记需先解锁。编辑页仍可导出 TXT 或分享当前笔记。 |
| 编辑与删除 | 点右下角的圆形加号进入编辑页。有标题或正文即可保存。只填写正文时，会用第一行生成标题。返回时保存有内容的更改，新建空笔记不会入库。删除前会确认。 |

## 待办与语音助手

- **待办**。使用底栏进入待办页，可以新建、编辑、设置截止日、搜索、排序及标记完成。
- **数字人**。点笔记页左下角的数字人即可开始语音记笔记。说出正文，确认草稿后点「保存笔记」。在底栏「AI语音助手」中点麦克风开始对话，或点纸飞机发送文字。「更换形象」可下拉预览并选择形象。
- **本地整理**。可以输入「分析待办」「总结笔记」或「查找笔记 项目」。支持「新建笔记：会议｜记录讨论结果」「置顶笔记 会议」「把笔记《会议》重命名为《会议纪要》」「给笔记《会议》追加：确认交付日期」「把笔记《会议》移动到项目」。操作前会显示确认，加锁笔记会被排除。
- **语音与联网分析**。有系统语音服务的设备可使用系统识别或朗读。当前测试模拟器可以用文字，另可在「我的 → 连接百炼语音与分析」填写对应地域的百炼域名和 API Key，开启录音识别、Qwen 分析和云端朗读。启用说明会列出发送到百炼的数据，新版 APK 中没有预置密钥。
- **我的**。包含昵称、本地创作统计、首页数字人和自动朗读开关。

GitHub 仓库可直接构建。需要显示动态形象时，请按下方说明下载 Live2D 资源。未安装资源时，语音助手入口仍可使用。前端使用 PixiJS 6.5.10 和 pixi-live2d-display 0.4.0。

This content uses sample data owned and copyrighted by Live2D Inc. [Live2D 示例素材使用条款](https://www.live2d.com/eula/live2d-sample-model-terms_en.html) · [SDK 和示例源码](https://github.com/Live2D/CubismWebSamples) · [Cubism Core](https://www.live2d.com/en/sdk/download/web/)

## 最近删除、文档和设置

- 「我的 → 其它 → 最近删除」显示删除时间和剩余天数，笔记可在 60 天内恢复。应用回到前台时清理已过期的记录。
- 「文档」会登记升级后成功导出的文件，可按类型筛选、搜索和排序。用右下角「＋」从系统文件选择器添加旧文件。文档列表的移除和恢复操作只影响索引，原文件仍留在保存位置。
- 「我的 → 其它 → 设置」可调整笔记排序、加锁笔记的显示方式、列表皮肤、正文字数、默认字号、背景颜色和已完成待办的显示方式。
- 在设置中打开「Live2D 示例形象」可通过下拉菜单预览并选择内置形象。

## 运行截图

| 笔记列表 | 独立搜索页 | 底部排序弹层 | 笔记编辑 |
| --- | --- | --- | --- |
| <img src="docs/screenshots/notes-list.png" alt="列表展示右下角加号、排序和搜索图标与中文日期" width="195"> | <img src="docs/screenshots/notes-search.png" alt="按正文关键词 SQLite 搜索笔记" width="195"> | <img src="docs/screenshots/notes-sort.png" alt="四种时间排序选项及默认选中项" width="195"> | <img src="docs/screenshots/note-editor.png" alt="笔记标题、正文、分类与置顶状态" width="195"> |

截图来自 Android 14 模拟器，使用测试笔记。

## 在 Android Studio 中运行

1. 用 **Open** 打开包含 `settings.gradle` 和 `gradlew.bat` 的项目根目录。Windows 上若项目路径含中文，可把项目复制到全英文路径后打开。
2. 安装 **Android SDK Platform 23** 和 **Build-Tools 35.0.0**。本项目使用 Gradle 8.13、Android Gradle Plugin 8.12.2，Gradle JDK 可选 **JDK 17 或 21**。
3. 等 Gradle 同步完成，选择 **app** 和 **Android 14（API 34）** 模拟器，点击绿色 **Run**。首次启动若出现旧版应用提示，可在测试模拟器上点 **OK**。
4. 可在 PowerShell 中运行 `./gradlew.bat :app:assembleDebug` 构建，使用 `./gradlew.bat :app:connectedDebugAndroidTest` 在已启动的测试设备上运行仪器测试。

### 配置 Live2D 形象

从官方来源下载资源后，按下列路径放入项目，再构建应用。使用条款和角色署名见 [Live2D 模型说明](app/src/main/assets/live2d/NOTICE-LIVE2D-SAMPLES.md)。

- 将 [Cubism Core for Web 5.2](https://cubism.live2d.com/sdk-web/core/05/live2dcubismcore.min.js) 保存为 `app/src/main/assets/live2d/vendor/live2dcubismcore.min.js`。
- 从 [CubismWebSamples 的 Resources 目录](https://github.com/Live2D/CubismWebSamples/tree/b1de66b0b1f1cb881d95fb6158622aeb6a2827bd/Samples/Resources) 复制 `Wanko`、`Mark` 和 `Hiyori` 三个目录到 `app/src/main/assets/live2d/models/`。
- 下载 [伊普西隆](https://www.live2d.com/en/learn/sample/epsilon/)、[千岁](https://www.live2d.com/zh-CHS/learn/sample/chitose/) 和 [山药泥与羊栖菜](https://www.live2d.com/zh-CHS/learn/sample/tororo-hijiki/) 的官方样例。把各自 `runtime` 目录中的内容复制到 `models/Epsilon/`、`models/Chitose/`、`models/Tororo/` 和 `models/Hijiki/`。伊普西隆使用 FREE 版的运行资源。保留各资源目录的层级，使 `.model3.json` 与同名 `.moc3` 位于同一层。

本次按原项目保留 `targetSdkVersion 23`。Android 15 的常规安装要求目标 API 至少为 24，演示使用已验证的 Android 14。[Android 15 安装限制](https://developer.android.com/about/versions/15/behavior-changes-all#minimum-target-api-level)

## 技术实现

- **界面**。列表、编辑页和组件样式由 XML 资源定义。列表通过 `CursorLoader` 在后台查询，`CursorAdapter` 复用卡片视图。搜索输入做短暂防抖，查询结果随数据库变更刷新。
- **查询与排序**。`NoteStore` 负责查询和更新。搜索使用带参数的 `LIKE`，对 `%`、`_` 和反斜杠做转义。文件夹通过 ID 精确筛选，排序选项使用固定的 SQL 顺序，并用笔记 ID 处理并列。
- **数据迁移**。数据库沿用原有 `note_pad.db`。第 4 版将旧分类迁移到顶层文件夹，并保留原有标题、正文、置顶状态及时间戳。文件夹支持父子关系，重命名和删除会在同一事务中同步其笔记。第 5 版增加笔记删除时间和文档索引。
- **导出**。笔记通过系统文档选择器导出，后台写入选定的 URI，不需要申请广泛存储权限。ContentProvider 保留内部读写，外部应用通过系统的笔记选择结果获得单条笔记的读取授权。[Android 文件选择器](https://developer.android.com/training/data-storage/shared/documents-files)

## 验证

- 仪器测试覆盖原项目的 Provider 和 Activity，以及搜索、置顶排序、时间戳、旧库迁移、文件夹移动和删除、重要度与加锁笔记的搜索隔离。
- 从原版 APK 直接升级，核对旧笔记及其时间戳。通过模拟器验证新建、保存、搜索、筛选、导出和删除，检查导出的文本内容。

项目来源为 [课程 NotePad 源码](https://github.com/fjnu-cse/NotePad)，参考 [Android Sample--NotePad 解析](https://blog.csdn.net/llfjfz/article/details/67638499)。
