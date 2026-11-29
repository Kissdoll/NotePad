# NotePad 记事本应用实验报告

本项目是《移动软件开发》期中实验。在课程 NotePad 示例上增加了**笔记时间戳**和**标题、正文查询**，并实现富文本编辑、图片插入、文件夹、排序与置顶、批量导出、待办、文档索引、最近删除、偏好设置和 AI 语音笔记。笔记、待办和文档索引保存在本机，配置百炼后可使用 AI 写作、联网分析及语音服务。

[需求分析](#一需求分析) · [功能演示](#二功能演示与实现) · [系统设计](#三系统设计与数据存储) · [运行与验收](#四运行与验收) · [项目亮点](#五项目亮点) · [实验总结](#六实验总结)

## 一、需求分析

课程任务书《期中实验 NotePad 记事本应用》第 2～3 页要求在笔记列表显示时间戳，并能根据标题或正文查询，另需完成至少两项扩展。评分细则要求 README 能用页面截图和技术说明完整反映基本功能与扩展功能。本报告把每项功能的操作入口、结果和实现放在一起，便于按场景复现。

### 基本要求

| 编号 | 需求 | 实现说明 | 完成情况 |
| :---: | --- | --- | :---: |
| B1 | 笔记时间戳 | 笔记卡片显示中文日期和时分。编辑标题或正文后更新时间，置顶、移动等整理操作保留原时间。 | √ |
| B2 | 标题与正文查询 | 搜索支持「全部」「标题」「正文」三个范围，显示命中结果和条数，也可限定在当前文件夹内查询。 | √ |

### 扩展要求

| 编号 | 需求 | 实现说明 | 完成情况 |
| :---: | --- | --- | :---: |
| A1 | 富文本与 AI 写作 | 支持文字样式、段落、清单及相册或拍照插图，保存后可重新编辑。AI 稿件可先预览，再插入或替换。 | √ |
| A2 | 分类与整理 | 支持多级文件夹、分类筛选、批量移动、标签、置顶和重要度。 | √ |
| A3 | 导出与文档 | 支持将单条或多条笔记导出为 DOCX、TXT 或 Markdown，导出记录可在「文档」页查找和预览。 | √ |
| A4 | 待办事项 | 支持新建和编辑待办、设置截止日期、切换完成状态及排序。 | √ |
| A5 | 偏好设置与外观 | 可调整背景色、默认字号及字数显示，重启后设置仍保留。 | √ |
| A6 | 隐私与恢复 | 加锁笔记须经设备凭据验证。可在「最近删除」恢复 60 天内误删的笔记。 | √ |
| A7 | AI 语音助手 | 点击首页数字人听写，先预览草稿再确认保存。助手也支持用文字查询和整理笔记。 | √ |

### 设计约束

- **数据连续性。** 从课程示例升级时保留既有笔记及其创建、修改时间。历史分类迁移为文件夹。
- **误操作保护。** 删除前确认，笔记支持恢复。助手的写入类操作先展示要做的事，再由用户确认。
- **本地使用与联网边界。** 基础功能可离线操作。系统语音能力受设备支持情况影响，百炼服务需要用户自己的 API Key 和网络。
- **操作入口。** 首页把新建、搜索和排序放在固定位置。底栏按「笔记、待办、文档、AI 语音助手、我的」划分工作区。

## 二、功能演示与实现

截图来自 Android 14 模拟器。课程演示数据包含 7 条笔记、5 条待办和 4 个文件夹，覆盖置顶、父子文件夹、多选、截止日期和完成状态。点击图片可查看大图。

### 2.1 笔记首页、编辑与时间戳

| 图 1 首页与时间戳 | 图 2 笔记编辑 |
| :---: | :---: |
| [<img src="docs/screenshots/report-home.png" alt="移动开发演示文件夹中的笔记列表，第一条为置顶笔记，卡片显示摘要和时间戳" width="230">](docs/screenshots/report-home.png) | [<img src="docs/screenshots/report-editor.png" alt="置顶的实验总览笔记显示时间、字数、分类和三条可勾选清单项" width="230">](docs/screenshots/report-editor.png) |

在「笔记」首页，卡片显示标题、正文摘要和最近修改时间。有修改时间时显示修改时间，否则使用创建时间。图中的「移动开发实验总览」置顶后出现在列表首位，打开可查看含完成标记的正文清单。点右下角「＋」新建，点已有卡片进入编辑。编辑器在标题下方依次显示日期、实时字数、分类和置顶复选框。顶部有返回、撤销、重做、更多和保存。只填写正文时，应用取首行前 48 个 Unicode 字符作为标题。点击保存或从有内容的编辑页返回即可保存，空白新建页不会写入数据库。更多菜单提供复制、分享和单篇导出。

[NoteEditor](app/src/main/java/com/example/android/notepad/NoteEditor.java) 收集表单内容，[NoteStore](app/src/main/java/com/example/android/notepad/NoteStore.java) 比较修改前后的值后提交，[NotePadProvider](app/src/main/java/com/example/android/notepad/NotePadProvider.java) 记录标题、正文或富文本样式的修改时间。单独移动、置顶、加锁、改标签或重要度时，仍可看到原来的内容编辑时间。

#### 正文工具栏与 AI 写作

| 图 2a 字体与颜色面板 | 图 2b AI 写作面板 |
| :---: | :---: |
| [<img src="docs/screenshots/report-editor-format.png" alt="编辑器底部展开字体、字号和颜色面板" width="230">](docs/screenshots/report-editor-format.png) | [<img src="docs/screenshots/report-editor-writing.png" alt="AI 写作底部面板含关闭按钮、圆角创作输入框和按两张、两张、三张排列的功能卡片" width="230">](docs/screenshots/report-editor-writing.png) |

| 底部工具 | 用法 |
| --- | --- |
| AI 写作 | 输入自定义要求，或用总结、润色、缩写、扩写、续写、语法修正和智能排版。生成结果先预览，再插入或替换选区或正文 |
| 正文格式 | 应用文字样式，插入符号、分割线或带图片占位的图文模板 |
| 字体 | 调整字体、字号和颜色，也可使用粗体、斜体、下划线、删除线和高亮 |
| 段落格式 | 设置左对齐、居中或右对齐，或为所选行添加圆点、数字、字母编号 |
| 勾选框 | 在当前行开头加入复选框，点击行首可切换勾选状态 |
| 插入图片 | 从系统相册选图或拍照，图片嵌入正文并在保存后恢复 |

点底栏的 AI 写作图标打开底部面板。面板顶部显示百炼配置状态和关闭按钮，下方是创作要求输入框。三排卡片依次是「总结／润色」「缩写／扩写」「续写／修正语法／智能排版」。AI 写作复用「我的」里配置的百炼连接，使用选中文字或当前正文作为素材。加锁笔记只在本地编辑。应用把文字范围和样式存为富文本记录，照片放在应用私有目录。导出文件以「[图片]」标记图片位置。

#### 段落格式与插入图片

| 图 2c 段落格式 | 图 2d 插入图片 |
| :---: | :---: |
| [<img src="docs/screenshots/report-editor-paragraph.png" alt="正文工具栏的段落格式面板提供左对齐、居中、右对齐和三种编号" width="230">](docs/screenshots/report-editor-paragraph.png) | [<img src="docs/screenshots/report-editor-image.png" alt="正文工具栏的插入图片菜单提供从相册选择和拍照" width="230">](docs/screenshots/report-editor-image.png) |

**段落格式。** 将光标放在正文的一行，或选中多行，再点工具栏的段落图标。上排可选择左对齐、居中或右对齐，下排可添加圆点、数字或字母编号。

**插入图片。** 点工具栏的图片图标，选择「从相册选择」或「拍照」。确认后图片嵌入当前笔记，保存后可重新打开查看。

### 2.2 标题和正文查询与排序

| 图 3 正文查询 | 图 4 笔记排序 |
| :---: | :---: |
| [<img src="docs/screenshots/report-search.png" alt="在移动开发演示文件夹的正文范围搜索 SQLite，结果命中笔记搜索验收" width="230">](docs/screenshots/report-search.png) | [<img src="docs/screenshots/report-sort.png" alt="移动开发演示文件夹的排序弹层显示按修改时间或创建时间排序的四种选项" width="230">](docs/screenshots/report-sort.png) |

点击首页放大镜打开独立搜索页。「全部」匹配标题或正文，「标题」「正文」分别限制字段。从具体文件夹进入时，会先在该文件夹内查找。点分类条件可以移除该限制。清空关键词后，界面收起结果列表。在「移动开发演示」中搜索 SQLite，选「标题」可找到「SQLite 数据库迁移」，选「正文」可找到「笔记搜索验收」，选「全部」可以看到两条。

搜索在输入后等待约 160 毫秒，再用 CursorLoader 执行查询。[NotesSearch](app/src/main/java/com/example/android/notepad/NotesSearch.java) 负责范围切换和结果页，[NoteStore](app/src/main/java/com/example/android/notepad/NoteStore.java) 用参数化 SQL 构建查询，并转义百分号、下划线和反斜杠，使这些字符能按原样匹配。加锁和已删除笔记都不会被普通搜索返回。

首页排序按钮支持按修改时间或创建时间的新到旧、旧到新，共四种选择。默认按修改时间新到旧，置顶条目始终排在普通条目前面，同一时间的条目再以笔记 ID 排序。首页与设置页使用同一份排序偏好，搜索沿用进入时的笔记排序。

### 2.3 文件夹、快捷操作与加锁

| 图 5 文件夹侧栏 | 图 6 笔记多选模式 |
| :---: | :---: |
| [<img src="docs/screenshots/report-folders.png" alt="文件夹侧栏显示三个顶层文件夹，验收记录缩进在移动开发演示下方" width="230">](docs/screenshots/report-folders.png) | [<img src="docs/screenshots/report-selection.png" alt="已选中两条实验笔记，底部显示置顶、加锁、删除和移动等批量操作" width="230">](docs/screenshots/report-selection.png) |

- **文件夹**。点首页左上角当前分类打开侧栏，可查看全部、未分类、已加锁及自建文件夹。点文件夹加号创建，长按可重命名、改色、新建子文件夹、移动或删除。编辑页可以指定分类。删除文件夹会把它及子文件夹内的笔记移入「未分类」。
- **快捷操作**。右滑卡片可以设置或清除 1～5 级重要度，左滑可置顶、编辑标签、加锁或删除，「更多」有移动等操作。置顶笔记以暖黄色卡片突出显示。重要度和标签是笔记属性，列表仍按照所选时间规则排序。
- **批量处理**。长按一条笔记进入多选模式，可继续勾选或全选。底栏提供置顶、加锁、删除和移动，「更多」下可以填写标签或批量导出。
- **加锁**。已设置设备屏幕锁且具备系统验证功能时，应用用 Android 的设备凭据验证加锁、解锁和访问。可在一般列表显示占位，也可配置为只在「已加锁」中显示。普通搜索、助手和批量导出会排除加锁正文，需先解锁才能将该笔记批量导出。

[FolderStore](app/src/main/java/com/example/android/notepad/FolderStore.java) 用父文件夹 ID 表示层级，在事务中移动、删除文件夹和更新相关笔记，避免文件夹循环嵌套和孤立记录。[NoteSwipeList](app/src/main/java/com/example/android/notepad/NoteSwipeList.java) 判断手势方向，[NoteSelection](app/src/main/java/com/example/android/notepad/NoteSelection.java) 管理选中条目及批量操作，加锁验证由 [NoteLock](app/src/main/java/com/example/android/notepad/NoteLock.java) 处理。

#### 单条笔记的左右滑动

| 图 6a 左滑快捷操作 | 图 6b 右滑设置重要度 |
| :---: | :---: |
| [<img src="docs/screenshots/report-swipe-left.png" alt="左滑后当前笔记卡片显示置顶、标签、加锁、删除和更多按钮" width="230">](docs/screenshots/report-swipe-left.png) | [<img src="docs/screenshots/report-swipe-right.png" alt="右滑后当前笔记卡片显示 1 至 5 级重要度按钮" width="230">](docs/screenshots/report-swipe-right.png) |

图 6a 和图 6b 以首页的「SQLite 数据库迁移」为例。两种手势都只展开当前笔记的操作面板。

- **向左滑。** 面板显示置顶、标签、加锁、删除和更多。「更多」中可移动笔记，也可进入重要度设置。
- **向右滑。** 面板直接显示 1 至 5 级重要度。点选数字即可设置。已设置重要度时，也可以清除。

### 2.4 导出笔记与管理文档

| 图 7 导出格式选择 | 图 8 文档列表 |
| :---: | :---: |
| [<img src="docs/screenshots/report-export.png" alt="选择实验总览笔记后可导出为 Word、纯文本或 Markdown" width="230">](docs/screenshots/report-export.png) | [<img src="docs/screenshots/report-documents.png" alt="文档页显示两条独立的导出记录，分别为移动开发实验总览的 Word 文件和 SQLite 数据库迁移的 Markdown 文件" width="230">](docs/screenshots/report-documents.png) |

1. 长按笔记并勾选要导出的条目，点「更多 → 导出」，选择 Word（DOCX）、纯文本（TXT）或 Markdown（MD）。
2. 在 Android 系统文件选择器指定文件名和保存位置。选中多条时，应用按这些笔记在列表中的顺序写入同一个文件。
3. 打开底栏「文档」，可以查看登记的导出记录，也可点「＋」添加已有文件。列表支持按文件名搜索、按类型筛选、按添加时间排序。
4. TXT、Markdown 和 DOCX 可在应用内预览文本。PDF、表格、演示文稿等可交给设备上支持该格式的应用打开。移出文档只是从当前索引移走记录，实际文件仍保存在原位置。

[NoteExport](app/src/main/java/com/example/android/notepad/NoteExport.java) 用系统文件选择器获得可写 URI，在后台生成 UTF-8 文本或包含相应 XML 部件的 DOCX。保存成功后，[DocumentStore](app/src/main/java/com/example/android/notepad/DocumentStore.java) 按 URI 记录名称、格式、大小和添加时间。预览会限制读取量。如果系统授权失效或原文件被移动，可在文档页重新添加。

图中文档列表有两条独立的导出记录。分别导出「移动开发实验总览」为 DOCX 和「SQLite 数据库迁移」为 Markdown 后，在「全部」中可以同时看到两份文件，点击文件可预览其内容。

### 2.5 待办事项

| 图 9 待办列表 | 图 10 编辑截止日期 |
| :---: | :---: |
| [<img src="docs/screenshots/report-tasks.png" alt="待办列表显示三条未完成事项和两条已完成事项，部分事项有截止日期" width="230">](docs/screenshots/report-tasks.png) | [<img src="docs/screenshots/report-task-editor.png" alt="整理移动开发实验截图的待办编辑对话框显示名称和已设置的截止日期" width="230">](docs/screenshots/report-task-editor.png) |

点「待办 → ＋」输入事项名称，可选截止日期。点条目编辑，勾选后标记为完成，再次操作可恢复为未完成。更多菜单可删除事项。列表支持关键词搜索，按截止日排序时会优先显示有日期的未完成事项，也可按新建顺序查看。设置中的「隐藏已完成待办」只改变显示范围。

待办保存在独立的 SQLite 数据库，由 [TaskStore](app/src/main/java/com/example/android/notepad/TaskStore.java) 记录名称、截止日与完成状态，[TaskPage](app/src/main/java/com/example/android/notepad/TaskPage.java) 负责操作和渲染。截止日用于列表显示、排序和分析。

### 2.6 AI 助手、语音记笔记与 Live2D

| 图 11 AI 语音助手 | 图 12 形象预览与切换 |
| :---: | :---: |
| [<img src="docs/screenshots/report-assistant.png" alt="AI 语音助手页展示数字人、七张用法提示卡片、麦克风和发送图标" width="230">](docs/screenshots/report-assistant.png) | [<img src="docs/screenshots/report-avatar.png" alt="Live2D 形象预览下方有下拉菜单和选择按钮" width="230">](docs/screenshots/report-avatar.png) |

**从首页语音记笔记。** 点击左下角透明数字人启动听写。配置百炼时，允许麦克风权限，说完点方形停止图标。应用显示识别得到的正文和自动生成的标题，确认后点「保存笔记」，也可再点麦克风说「保存笔记」。例如，说「明天下午三点开会，带上实验报告」，确认后可回到首页搜索「实验报告」。设备无语音服务时，在听写模式下输入正文也可生成草稿。

**从底栏使用助手。** 点击麦克风可语音输入，点纸飞机可发送文字。「用法提示」提供七张图标卡片。点击「分析待办」「总结笔记」直接提问，点击「语音记笔记」进入听写。「查找笔记」「新建笔记」「新建待办」「置顶笔记」会填入可编辑的示例，发送后才提交指令。默认展开提示，开始输入或发送时会收起，点击标题可重新展开。助手也支持重命名、补充、移动和删除笔记。写入类操作先显示确认，修改已有笔记时会核对记录是否自确认前发生变化。

**选择显示形象。** 在助手页点「更换形象」，或在设置里打开「Live2D 示例形象」。下拉选择后会立即预览，点右边「选择」才应用。可选 Wankoromochi、Mark-kun、桃濑日和、伊普西隆、千岁、山药泥、羊栖菜。首页形象使用透明画布并等比放大，仍能作为语音入口。

| 模块 | 职责 |
| --- | --- |
| [AssistantPage](app/src/main/java/com/example/android/notepad/AssistantPage.java) | 管理会话、语音记笔记模式、草稿和确认操作 |
| [AssistantEngine](app/src/main/java/com/example/android/notepad/AssistantEngine.java) | 匹配本地指令、构造摘要或草稿，通过现有仓储保存笔记和待办 |
| [AssistantVoice](app/src/main/java/com/example/android/notepad/AssistantVoice.java) 与 [DashScopeAssistant](app/src/main/java/com/example/android/notepad/DashScopeAssistant.java) | 调用设备端语音能力，或向百炼请求识别、分析和朗读 |
| [NoteAvatar](app/src/main/java/com/example/android/notepad/NoteAvatar.java) 与 [avatar.js](app/src/main/assets/live2d/avatar.js) | 用 WebView 加载本地 Live2D 资源，通过 PixiJS 渲染形象，并在助手朗读时驱动嘴部动画 |

连接百炼后，语音识别会发送录音，联网分析会发送问题和相关的未加锁笔记摘录或待办，云端朗读会发送回复文本。支持 Android Keystore 的设备会加密保存密钥。仓库没有内置 API Key，新设备需在「我的 → 连接百炼语音与分析」自行配置。

### 2.7 个人页、最近删除和偏好设置

| 图 13 个人页 | 图 14 最近删除 |
| :---: | :---: |
| [<img src="docs/screenshots/report-profile.png" alt="个人页展示本地创作统计、数字人和朗读开关及百炼配置入口" width="230">](docs/screenshots/report-profile.png) | [<img src="docs/screenshots/report-trash.png" alt="最近删除有笔记和文档两个标签，并提示保留 60 天" width="230">](docs/screenshots/report-trash.png) |

「我的」显示笔记、待办、文档、文件夹数量，支持修改本地昵称、开关首页数字人和自动朗读，以及管理百炼连接。「我的 → 其它 → 最近删除」把笔记与移出的文档记录分开显示，支持搜索。删除后 60 天内可在条目上查看删除时间、剩余天数，并选择恢复或永久删除。恢复笔记会保留原有内容和属性。如果原文件夹已经删除，笔记会回到「未分类」。恢复文档会重新显示其索引，能否打开仍取决于原文件及系统授权。

#### 设置与个性化

| 图 15 设置页面 | 图 16 背景颜色 |
| :---: | :---: |
| [<img src="docs/screenshots/report-settings.png" alt="设置包含笔记偏好、外观、待办和其它选项" width="230">](docs/screenshots/report-settings.png) | [<img src="docs/screenshots/report-theme.png" alt="主题背景颜色可选薄荷绿、暖米色、浅天蓝、淡紫色" width="230">](docs/screenshots/report-theme.png) |

「我的 → 其它 → 设置」可修改笔记排序、加锁笔记显示方式、列表皮肤、正文显示字数、默认字号和待办显示规则。「外观」提供薄荷绿、暖米色、浅天蓝、淡紫色四种背景。选择后立即应用，之后打开对应页面仍沿用该设置。

[WorkspacePrefs](app/src/main/java/com/example/android/notepad/WorkspacePrefs.java) 使用 SharedPreferences 保存用户偏好。最近删除由 [NoteTrash](app/src/main/java/com/example/android/notepad/NoteTrash.java) 和 DocumentStore 管理，以删除时间区分正常记录与回收记录，应用回到前台时会清理到期记录。

## 三、系统设计与数据存储

### 3.1 功能如何协作

[![笔记、待办、文档与助手界面调用各自的数据模块，助手经用户确认后复用笔记和待办模块](docs/report-architecture.png)](docs/report-architecture.png)

图 17 功能模块与数据流

- **查询和刷新。** Activity 管理入口及编辑和选择状态，列表通过 CursorLoader 在后台读取，卡片适配器负责渲染。数据变化通知让首页与搜索结果刷新，不必每次重新打开页面。
- **存储边界。** 笔记以 ContentProvider 的 URI 为读写入口。导出的实体文件由系统文档服务管理，数据库只登记索引。助手通过已有的数据访问层保存确认后的操作。
- **体验与保护。** 查询、文本导出和联网处理各有后台执行路径。加锁通过设备凭据控制应用内访问，锁定状态独立于内容字段。

### 3.2 数据结构与升级

| 存储 | 主要内容 | 设计取舍 |
| --- | --- | --- |
| `note_pad.db` 的 `notes` | 标题、正文、富文本格式、创建和修改时间、文件夹 ID、置顶、重要度、标签、加锁、删除时间 | 正文存为纯文本，样式及图片引用独立记录。日常列表过滤已删除记录 |
| 应用私有图片目录 | 相册或拍照插入的笔记图片 | 笔记保存在回收站期间保留其图片。永久删除或到期清理时移除失去引用的图片 |
| `note_pad.db` 的 `folders` | 父 ID、名称、颜色 | 父 ID 支持多级分类。移动和删除在事务中维护引用 |
| `note_pad.db` 的 `documents` | URI、名称、MIME 类型、大小、登记时间、删除时间 | 用 URI 对同一来源去重，恢复时重新显示登记记录 |
| `note_tasks.db` 的 `tasks` | 标题、截止日期、完成状态 | 待办独立维护，助手可在生成计划时读取 |
| SharedPreferences 与 Android Keystore | 排序、主题、字号、数字人、联网配置 | 偏好与笔记分开储存，支持 Keystore 时以其保护 API Key |

第 4 版新增文件夹、重要度、标签和加锁，并把历史分类迁移为顶层文件夹。第 5 版加入软删除字段和文档索引。第 6 版新增 `body_formatting`，用于记录样式范围和图片引用。旧笔记的格式字段默认为空，可直接打开编辑。应用按正文校验格式范围，助手追加内容后可恢复原有样式。搜索和导出继续读取纯文本正文。 [富文本存储实现](app/src/main/java/com/example/android/notepad/NoteFormatting.java)

## 四、运行与验收

### 4.1 本地运行

1. 在 Android Studio 中打开包含 `settings.gradle` 和 `gradlew.bat` 的项目目录。Windows 路径含中文时，可先复制项目到纯英文路径。
2. 安装 Android SDK Platform 23 和构建工具。本项目使用 Gradle 8.13、Android Gradle Plugin 8.12.2，Gradle JDK 选 17 或 21。实验使用 Android 14（API 34）模拟器。
3. 同步 Gradle，选择 `app` 和模拟器，点 **Run**。应用沿用 `targetSdkVersion 23`，在更新版本的 Android 上安装受系统最低目标版本限制。 [Android 安装限制](https://developer.android.com/about/versions/15/behavior-changes-all#minimum-target-api-level)
4. 也可以在 Windows PowerShell 构建。第二行是连接测试设备后运行已有仪器测试的命令。

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:connectedDebugAndroidTest
```

### 配置 Live2D 形象

从 GitHub 拉取项目后可直接构建。动态形象使用另行下载的官方资源，语音入口在缺少形象文件时仍可使用。将资源放到以下位置后重新构建。保留模型资源内部的目录结构。

| 官方资源 | 放置路径 |
| --- | --- |
| [Cubism Core for Web 5.2](https://cubism.live2d.com/sdk-web/core/05/live2dcubismcore.min.js) | `app/src/main/assets/live2d/vendor/live2dcubismcore.min.js` |
| [CubismWebSamples 的 Wanko、Mark、Hiyori](https://github.com/Live2D/CubismWebSamples/tree/b1de66b0b1f1cb881d95fb6158622aeb6a2827bd/Samples/Resources) | 将三个文件夹复制到 `app/src/main/assets/live2d/models/` |
| [伊普西隆 FREE 版](https://www.live2d.com/en/learn/sample/epsilon/)、[千岁](https://www.live2d.com/zh-CHS/learn/sample/chitose/)、[山药泥与羊栖菜](https://www.live2d.com/zh-CHS/learn/sample/tororo-hijiki/) | 分别复制各自 `runtime` 的内容至 `models/Epsilon/`、`models/Chitose/`、`models/Tororo/`、`models/Hijiki/`，使 `.model3.json` 和同名 `.moc3` 位于同一层 |

This content uses sample data owned and copyrighted by Live2D Inc. 渲染使用 PixiJS 6.5.10 和 pixi-live2d-display 0.4.0。 [模型来源及署名](app/src/main/assets/live2d/NOTICE-LIVE2D-SAMPLES.md) · [Live2D 示例素材条款](https://www.live2d.com/eula/live2d-sample-model-terms_en.html)

### 4.3 验收步骤与已有验证

| 验收重点 | 可复现操作与预期结果 |
| --- | --- |
| 创建与更新时间 | 先保存一条新笔记，间隔至少一分钟修改正文后再看首页。修改时间刷新。只置顶时，检查显示时间保持原值 |
| 搜索及权限 | 让标题和正文各含一个独有词。切换查询范围核对命中差异。加锁后，普通搜索无法找到该笔记正文 |
| 迁移与分类 | 用旧版本创建笔记后覆盖安装新版，核对标题、正文、日期及分类。移动文件夹或删除文件夹后，核对笔记仍可查到 |
| 导出与文档 | 多选两条含中文的笔记，分别导出三种格式。检查内容完整、顺序正确，文档页里能找到已登记的文件 |
| 删除与恢复 | 删除演示笔记，在首页及搜索中确认没有命中，再到「最近删除」恢复。核对正文和原有时间 |
| 待办与偏好 | 新建有截止日的待办，标记完成后打开「隐藏已完成待办」。修改背景和默认字号，重新进入页面核对偏好 |
| 语音与助手 | 先用文字指令确认新建流程，再在具有系统语音服务或已经配置百炼的设备测试听写、草稿与保存 |
| 富文本与图片 | 修改正文颜色和对齐，添加并勾选清单项，从相册或相机插入图片。保存后重新打开，核对样式、勾选与图片 |
| AI 写作 | 确认输入框下方三排卡片按 2＋2＋3 排列。配置百炼后选择「总结」，检查预览，并试用插入或替换 |
| 助手用法提示 | 展开「用法提示」，点击「新建待办」核对可编辑的示例，再发送，查看确认提示。点击「分析待办」可直接提问 |

项目的仪器测试覆盖 Provider 查询和写入、关键词边界、置顶顺序、历史库升级、文件夹操作、三种导出的中文文本、回收站过期与恢复、加锁隔离和助手确认。Android 14 模拟器曾用于核对旧版升级后保存的笔记，并演示新建、查找、筛选、导出、主题切换和形象加载。百炼接入时，应用内文字对话和合成音频的识别均得到过响应。录音效果仍取决于设备麦克风、权限和网络情况。 [仪器测试源码](app/src/androidTest/java/com/example/android/notepad)

本次富文本更新在 Android 14 模拟器通过 22 项回归测试，覆盖旧库迁移、格式保存、助手追加后恢复原样式、回收和导出。另用演示笔记手动检查了勾选状态重开、相册选图、拍照、图片撤销与重做，以及百炼生成预览。

写作面板和助手用法提示更新后，27 项仪器测试通过。另在 Android 14 模拟器核对了卡片行序、写作预览，以及助手示例填入、提交确认和提示重新展开。

## 五、项目亮点

- **从课堂记录到实验提交。** 笔记可归入多级文件夹，通过标题或正文找回，也可多选导出。生成的文件在「文档」页可筛选和预览。
- **富文本与旧数据兼容。** 新旧笔记可使用同一编辑器。样式范围与图片引用单独存储，正文仍可直接搜索和导出。
- **AI 写作和语音都支持确认。** 百炼写作生成后先预览，语音记笔记先生成草稿，用户确认后再应用到笔记。
- **分类管理与误删恢复。** 置顶突出当前重点，加锁笔记需设备验证，误删的笔记可在 60 天内恢复。

## 六、实验总结

**完成情况。** 两项课程必做功能都落实到了可操作的页面。打开首页就能看到修改时间，进入搜索页可用同一个词比较标题与正文的匹配结果。使用时可以用文字或语音记下内容，按文件夹和标签整理，通过搜索找回，再批量转成可提交的文件。误删的笔记也可从最近删除中找回。

**时间语义和数据迁移是实验中的重点。** 笔记被置顶、移动或锁定时，内容本身并没有变化。若这些操作统一刷新修改时间，按修改时间排序就会混入整理动作，降低时间戳的参考价值。把正文变更和条目状态分开后，列表才能回答「内容最近什么时候编辑过」。同样，增加文件夹或删除字段时，升级路径要同时解释旧分类如何迁移、原内容如何保留，以及升级过程中重复打开数据库如何处理。建立旧版本的数据样例比只检查新安装更有价值。

**文件导出与回收有不同的恢复边界。** 导出文件写到用户通过系统选择的目录，应用再维护文档索引。因此清理索引、移到最近删除和恢复记录，都能在不改动实体文件的情况下完成。笔记回收则保留原记录，用删除时间控制可见范围和保留期限。分别处理这两类数据，可以明确说明用户恢复的是笔记正文还是文档入口。

**语音交互要把识别与保存分开。** 识别可能听错人名、数字或日期，直接写入笔记会增加返工。因此首页语音入口把识别结果先转成可见草稿，再由用户确认。联网分析、本地命令和数据修改也有清晰边界，用户能看到助手打算做什么，且加锁笔记不会进入普通搜索或分析上下文。

**富文本编辑涉及正文、样式和图片的保存。** 独立存储样式范围，让旧笔记可直接编辑，搜索也能继续在正文中匹配。相册和拍照插入的图片由应用本地保存，记笔记时可以离线重开。AI 结果先显示为预览，用户可以核对语义后再应用到正文。

**当前范围与改进方向。** 项目支持本地富文本和图片笔记，语音输入会转成文本。导出文件使用文本和图片占位符。后续可完善保留富文本的导出、语音识别失败后的草稿重试和实机兼容验证。

## 参考资料

- 课程资料《期中实验 NotePad 记事本应用》和《期中考核评分细则》。
- [课程 NotePad 源码](https://github.com/fjnu-cse/NotePad) · [课程指定的 NotePad 源码分析](https://blog.csdn.net/llfjfz/article/details/67638499)
- [Android SQLite 指南](https://developer.android.com/training/data-storage/sqlite) · [ContentProvider 基础](https://developer.android.com/guide/topics/providers/content-provider-basics) · [系统文档选择器](https://developer.android.com/training/data-storage/shared/documents-files)
- [Live2D Cubism SDK](https://www.live2d.com/en/sdk/download/web/) · [百炼语音识别 API](https://www.alibabacloud.com/help/en/model-studio/qwen-asr-api-reference)
