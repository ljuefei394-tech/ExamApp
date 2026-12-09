# ExamApp 工程目录与文件导览

ExamApp 是一个 Java 原生 Android 刷题应用，只有一个应用模块 `:app`。界面由 Java 页面控制器和 XML 布局组成，题库、错题、对战记录和 AI 会话保存在设备的 SQLite 数据库中。在 Android Studio 选择 **File → Open**，打开包含 `settings.gradle.kts` 的工程根目录即可。

本文按工程目录介绍各文件的用途。表格中的文件名可以直接打开源码。页面与列表项的布局放在对应 Java 文件旁，便于同时定位界面和行为。

日常开发约定见[编码规范](CODING-STANDARDS.md)。查功能改动可先看下表，再沿类注释和关键方法进入实现。

## 常用功能从哪里读代码

| 功能 | 从入口沿调用顺序阅读 |
| --- | --- |
| 练习、结算与记错题 | [PracticeFragment](../app/src/main/java/com/example/examapp/fragment/PracticeFragment.java) 传标签 → [PracticeSettingActivity](../app/src/main/java/com/example/examapp/activity/PracticeSettingActivity.java) 传题型和配额 → [PracticeActivity](../app/src/main/java/com/example/examapp/activity/PracticeActivity.java) 加载、判题及结算 → `ResultActivity` 显示结果。 |
| 导入题库 | [LibraryFragment](../app/src/main/java/com/example/examapp/fragment/LibraryFragment.java) → [ImportQuestionsActivity](../app/src/main/java/com/example/examapp/activity/ImportQuestionsActivity.java) 选文件或粘贴 → [QuestionImportParser](../app/src/main/java/com/example/examapp/importer/QuestionImportParser.java) 解析校验 → 预览、勾选、确认 → [DatabaseHelper](../app/src/main/java/com/example/examapp/database/DatabaseHelper.java) 按重复策略写入。 |
| 导出题库 | [LibraryFragment](../app/src/main/java/com/example/examapp/fragment/LibraryFragment.java) 选择范围 → `DatabaseHelper` 查询题库 → [QuestionBankExporter](../app/src/main/java/com/example/examapp/importer/QuestionBankExporter.java) 生成可重新导入的 JSON。 |
| 批量错题复练或删除 | [MistakeFragment](../app/src/main/java/com/example/examapp/fragment/MistakeFragment.java) → [MistakeSelectActivity](../app/src/main/java/com/example/examapp/activity/MistakeSelectActivity.java) 选择错题。复练传题目 ID 给 `PracticeActivity`，删除使用错题记录 ID。 |
| 首页问 AI | [AiChatActivity](../app/src/main/java/com/example/examapp/activity/AiChatActivity.java) 保存消息和题目引用 → [AiPromptBuilder](../app/src/main/java/com/example/examapp/ai/AiPromptBuilder.java) 组织消息 → [DeepSeekClient](../app/src/main/java/com/example/examapp/ai/DeepSeekClient.java) 发请求并回调 → 保存响应。 |
| 双人对战 | [BattleActivity](../app/src/main/java/com/example/examapp/battle/BattleActivity.java) 处理房间握手和逐题同步。消息由 [MessageProtocol](../app/src/main/java/com/example/examapp/battle/MessageProtocol.java) 定义，房主调用 [ScoringEngine](../app/src/main/java/com/example/examapp/battle/ScoringEngine.java) 判分，两端各自保存本地记录。 |

## 目录总览

```text
ExamApp/
├─ app/                        Android 应用模块
│  └─ src/
│     ├─ main/                 随应用打包的清单、源码和资源
│     │  ├─ AndroidManifest.xml
│     │  ├─ assets/            按原始文件名读取的内置题库
│     │  ├─ java/com/example/examapp/
│     │  │  ├─ MainActivity.java
│     │  │  ├─ fragment/       首页、错题集、题库三个主标签页
│     │  │  ├─ activity/       练习、题库管理、错题与 AI 的独立页面
│     │  │  ├─ adapter/        将数据绑定到可滚动列表的每一行
│     │  │  ├─ ai/             DeepSeek 请求、提示词和响应处理
│     │  │  ├─ battle/         联机对战页面、通信协议与计分
│     │  │  ├─ database/       SQLite 表结构、初始数据与部分读写方法
│     │  │  ├─ importer/       文件解析、题目校验、导入模板与 JSON 导出
│     │  │  ├─ model/          题目、标签、错题、用户与 AI 数据对象
│     │  │  └─ utils/          共用常量
│     │  └─ res/               布局、菜单、图标、样式和系统配置
│     ├─ test/                 在开发机上运行的单元测试
│     └─ androidTest/          在设备或模拟器上运行的测试
├─ gradle/                     依赖版本、构建用 Java 版本与 Gradle 启动器
└─ docs/                       项目开发文档，本文件为目录导览
```

## 根目录与构建配置

| 文件 | 用途 |
| --- | --- |
| [settings.gradle.kts](../settings.gradle.kts) | 定义工程名 `ExamAPP`，引入 `:app`，配置插件和依赖仓库，以及 Java 工具链解析插件。 |
| [build.gradle.kts](../build.gradle.kts) | 声明 Android 应用插件别名，实际应用该插件的地方在 `app/`。 |
| [gradle.properties](../gradle.properties) | 配置 Gradle 内存、AndroidX、资源类及联网代理。仓库的代理端口为 `65532`，开发机可根据本地代理配置调整。 |
| [gradlew](../gradlew) | 在 macOS 和 Linux 上启动工程指定版本的 Gradle。 |
| [gradlew.bat](../gradlew.bat) | Windows 对应的启动脚本。在工程根目录运行 `.\gradlew.bat :app:assembleDebug` 可构建调试 APK。 |
| [.env.example](../.env.example) | GoEasy 对战配置样例。需要联调时复制为根目录 `.env`，填写 `GOEASY_HOST`、`GOEASY_APPKEY`，构建时读取。DeepSeek 密钥另在应用内设置。 |
| [.gitignore](../.gitignore) | 排除本机 SDK 路径、`.env`、构建输出和部分 IDE 文件。 |
| [libs.versions.toml](../gradle/libs.versions.toml) | 集中声明插件和依赖的版本及别名，Android Gradle Plugin 为 `9.0.0`。模块也直接声明了部分依赖。 |
| [gradle-daemon-jvm.properties](../gradle/gradle-daemon-jvm.properties) | 指定 Gradle 后台进程使用 Java 21，并提供各平台的工具链下载地址。 |
| [gradle-wrapper.properties](../gradle/wrapper/gradle-wrapper.properties) | 指定 Gradle `9.2.1` 压缩包、下载地址、校验值和缓存位置。 |
| [gradle-wrapper.jar](../gradle/wrapper/gradle-wrapper.jar) | 由两个启动脚本调用，负责获取并启动指定的 Gradle 发行版。 |
| [build.gradle.kts](../app/build.gradle.kts) | 配置应用 ID `com.example.examapp`、编译 SDK 36.1、最低 API 21、目标 API 33，以及 Java 11 源码兼容级别。读取 `.env` 或环境变量，把 GoEasy 配置写入 `BuildConfig`。 |
| [proguard-rules.pro](../app/proguard-rules.pro) | 预留模块专用的代码压缩和混淆规则，目前只有模板注释，release 配置关闭了代码压缩。 |
| [.gitignore](../app/.gitignore) | 排除模块内的 `build/` 构建产物。 |

本机的 `local.properties` 记录 SDK 路径，目前指向 `D:/Android/SDK`。`.idea/` 保存 Android Studio 工程元数据，`.gradle/` 保存 Gradle 本地状态，`.git/` 保存版本历史。根目录 `build/` 可包含构建报告，`app/build/` 包含模块的中间文件和产物，调试 APK 位于 `app/build/outputs/apk/debug/`。

## 应用入口与三个主标签页

[AndroidManifest.xml](../app/src/main/AndroidManifest.xml) 注册启动页、各功能页面和对战页，声明网络及外部存储读写权限，并指定应用名称、图标和主题。主标签切换由 `MainActivity` 管理，首次进入默认显示练习首页。

| Java 文件 | 界面布局 | 用途 |
| --- | --- | --- |
| [MainActivity.java](../app/src/main/java/com/example/examapp/MainActivity.java) | [activity_main.xml](../app/src/main/res/layout/activity_main.xml) | 承载页面容器与底部导航。根据选中的菜单项添加、显示或隐藏三个 Fragment。 |

**`fragment/` · 主标签页**

| Java 文件 | 界面布局 | 用途 |
| --- | --- | --- |
| [PracticeFragment.java](../app/src/main/java/com/example/examapp/fragment/PracticeFragment.java) | [fragment_practice.xml](../app/src/main/res/layout/fragment_practice.xml) | 练习首页。按所选标签统计题量，并提供开始练习、联机对战和「问 AI」入口。 |
| [MistakeFragment.java](../app/src/main/java/com/example/examapp/fragment/MistakeFragment.java) | [fragment_mistake.xml](../app/src/main/res/layout/fragment_mistake.xml) | 展示错题与错误次数，可按标签筛选、打开详情，或进入批量复练和删除。 |
| [LibraryFragment.java](../app/src/main/java/com/example/examapp/fragment/LibraryFragment.java) | [fragment_library.xml](../app/src/main/res/layout/fragment_library.xml) | 按置顶和普通标签浏览题库，管理标签的改名、置顶与删除，提供录题和搜索入口。 |

## 功能页面 · `activity/`

下表的 XML 都在 `app/src/main/res/layout/`。改变按钮排布先看布局，改变点击后的查询、保存或跳转先看同一行的 Java 文件。

| Java 文件 | 界面布局 | 用途 |
| --- | --- | --- |
| [PracticeSettingActivity.java](../app/src/main/java/com/example/examapp/activity/PracticeSettingActivity.java) | [activity_practice_setting.xml](../app/src/main/res/layout/activity_practice_setting.xml) | 接收首页选中的标签，让用户设置题量、题型和随机或顺序出题，再启动练习。 |
| [PracticeActivity.java](../app/src/main/java/com/example/examapp/activity/PracticeActivity.java) | [activity_practice.xml](../app/src/main/res/layout/activity_practice.xml) | 按练习条件或错题 ID 加载题目，处理作答、翻题、本地判题、可选的 AI 评分或解析，结算时写入错题记录。 |
| [ResultActivity.java](../app/src/main/java/com/example/examapp/activity/ResultActivity.java) | [activity_result.xml](../app/src/main/res/layout/activity_result.xml) | 从上个页面接收总题数和答对数，显示答对、答错、正确率及返回首页按钮。 |
| [TagQuestionsActivity.java](../app/src/main/java/com/example/examapp/activity/TagQuestionsActivity.java) | [activity_tag_questions.xml](../app/src/main/res/layout/activity_tag_questions.xml) | 展示标签下的题目，提供题型筛选、搜索和题目详情入口。 |
| [QuestionDetailActivity.java](../app/src/main/java/com/example/examapp/activity/QuestionDetailActivity.java) | [activity_question_detail.xml](../app/src/main/res/layout/activity_question_detail.xml) | 展示题干、选项、答案、解析、知识点。编辑会打开录题页，删除会一并清理该题的标签关联和错题记录。 |
| [QuestionDetailViews.java](../app/src/main/java/com/example/examapp/activity/QuestionDetailViews.java) | [activity_question_detail.xml](../app/src/main/res/layout/activity_question_detail.xml) | 将题目内容填入详情布局，供题库详情和 AI 只读预览共用。 |
| [AddQuestionActivity.java](../app/src/main/java/com/example/examapp/activity/AddQuestionActivity.java) | [activity_add_question.xml](../app/src/main/res/layout/activity_add_question.xml) | 新建与编辑题目共用的表单。按五种题型切换选项或答案控件，保存题目和标签关系，也能就地新增标签。 |
| [ImportQuestionsActivity.java](../app/src/main/java/com/example/examapp/activity/ImportQuestionsActivity.java) | [activity_import_questions.xml](../app/src/main/res/layout/activity_import_questions.xml) | 从文件、粘贴或 AI 整理得到题目预览，按用户勾选、标签和重复策略写入题库。 |
| [AddTagActivity.java](../app/src/main/java/com/example/examapp/activity/AddTagActivity.java) | [activity_add_tag.xml](../app/src/main/res/layout/activity_add_tag.xml) | 校验并保存新标签，成功后发出 `TAG_DATA_CHANGED` 通知相关页面刷新。 |
| [SearchActivity.java](../app/src/main/java/com/example/examapp/activity/SearchActivity.java) | [activity_search.xml](../app/src/main/res/layout/activity_search.xml) | 根据搜索模式查询题干、答案、解析和知识点，也按标签名查找关联题目，点击结果打开详情。 |
| [MistakeDetailActivity.java](../app/src/main/java/com/example/examapp/activity/MistakeDetailActivity.java) | [activity_mistake_detail.xml](../app/src/main/res/layout/activity_mistake_detail.xml) | 展示单条错题的题目、答案、解析与错误次数。「AI答疑」将当前题目带入聊天草稿，用户点发送后才提交。 |
| [MistakeSelectActivity.java](../app/src/main/java/com/example/examapp/activity/MistakeSelectActivity.java) | [activity_mistake_select.xml](../app/src/main/res/layout/activity_mistake_select.xml) | 按当前标签列出错题，顶部提供总全选和按题型批量勾选。按钮高亮和总全选文案随手动勾选实时更新。练习与删除共用同一套选择逻辑。 |
| [AiChatActivity.java](../app/src/main/java/com/example/examapp/activity/AiChatActivity.java) | [activity_ai_chat.xml](../app/src/main/res/layout/activity_ai_chat.xml) | 管理当前会话和发送草稿。题目作为只读引用随用户消息发送，发送后清空草稿。 |
| [AiQuestionPickerDialog.java](../app/src/main/java/com/example/examapp/activity/AiQuestionPickerDialog.java) | [activity_search.xml](../app/src/main/res/layout/activity_search.xml) | 默认打开完整题目列表，标签和题型都可多选，也可叠加关键词。同组命中任一已选项即可，标签、题型和关键词之间取交集。点击题干加入草稿，点「预览题目」打开只读详情。 |
| [AiHistoryActivity.java](../app/src/main/java/com/example/examapp/activity/AiHistoryActivity.java) | [activity_ai_history.xml](../app/src/main/res/layout/activity_ai_history.xml) | 列出本地保存的首页问答与刷题问答会话，提供重命名和删除，选择会话后返回原聊天页切换。 |
| [AiSettingsActivity.java](../app/src/main/java/com/example/examapp/activity/AiSettingsActivity.java) | [activity_ai_settings.xml](../app/src/main/res/layout/activity_ai_settings.xml) | 管理 DeepSeek API Key，并单独设置每次提问携带的历史消息条数。默认 25 条，用户和助手各算一条，设为 0 时跳过历史。 |

## 列表展示 · `adapter/`

| Java 文件 | 界面布局 | 用途 |
| --- | --- | --- |
| [TagAdapter.java](../app/src/main/java/com/example/examapp/adapter/TagAdapter.java) | [item_tag.xml](../app/src/main/res/layout/item_tag.xml) | 显示标签名和可选题数，区分普通、已选、置顶状态，将点击或长按交给当前页面。 |
| [QuestionAdapter.java](../app/src/main/java/com/example/examapp/adapter/QuestionAdapter.java) | [item_question.xml](../app/src/main/res/layout/item_question.xml) | 把题目绑定到列表行，供标签题目列表、搜索或选题使用，点击事件交给调用页面。 |
| [MistakeAdapter.java](../app/src/main/java/com/example/examapp/adapter/MistakeAdapter.java) | [item_mistake.xml](../app/src/main/res/layout/item_mistake.xml) | 把错题记录及关联题目绑定到列表行，展示题目与错误次数，提供详情入口的点击回调。 |
| [AiHistoryAdapter.java](../app/src/main/java/com/example/examapp/adapter/AiHistoryAdapter.java) | [item_ai_session.xml](../app/src/main/res/layout/item_ai_session.xml) | 显示会话标题、来源（首页或练习）和时间，处理历史会话选择。 |
| [AiMessageAdapter.java](../app/src/main/java/com/example/examapp/adapter/AiMessageAdapter.java) | [item_ai_message.xml](../app/src/main/res/layout/item_ai_message.xml) | 按用户或助手角色显示消息，在提问上方直接显示引用题目。有判分数据时同时显示分数和对错。 |

错题选择页的全选和题型控件共用同一种按钮布局，背景和文字颜色随全选状态切换。[按钮布局](../app/src/main/res/layout/item_mistake_quick_button.xml) · [背景颜色](../app/src/main/res/color/mistake_quick_button_background.xml) · [文字颜色](../app/src/main/res/color/mistake_quick_button_text.xml)

## AI 与联机对战 · `ai/`、`battle/`

| 文件 | 用途 |
| --- | --- |
| [AiPromptBuilder.java](../app/src/main/java/com/example/examapp/ai/AiPromptBuilder.java) | 组织评分和问答的提示词，组合题干、选项、标准答案与解析。首页问答和练习追问按设置截取最近的历史消息，本次提问和绑定题目单独加入。 |
| [DeepSeekClient.java](../app/src/main/java/com/example/examapp/ai/DeepSeekClient.java) | 从应用的 SharedPreferences 读写 API Key，向 DeepSeek 的 `/chat/completions` 发送异步请求，解析聊天文本或结构化评分结果，并回调给页面。 |
| [BattleActivity.java](../app/src/main/java/com/example/examapp/battle/BattleActivity.java) | 管理用户名、GoEasy 连接与频道订阅、建房和入房、同步题目、倒计时、提交答案与结算，保存对战明细并展示历史。 |
| [GoEasyConfig.java](../app/src/main/java/com/example/examapp/battle/GoEasyConfig.java) | 从模块生成的 `BuildConfig` 取出 GoEasy 服务地址与 AppKey，供对战页连接使用。 |
| [MessageProtocol.java](../app/src/main/java/com/example/examapp/battle/MessageProtocol.java) | 定义房间、开局、题目、答案、分数与结束消息的数据格式，使用 Gson 在 Java 对象和 JSON 之间转换。 |
| [ScoringEngine.java](../app/src/main/java/com/example/examapp/battle/ScoringEngine.java) | 计算答题得分、累计分数及正确率。单题分包含时间奖励，最终按总分决定胜负，同分为平局。 |

对战主界面使用 [battle.xml](../app/src/main/res/layout/battle.xml)，在同一布局中切换大厅、答题区和历史区。输入对战用户名的弹窗单独使用 [dialog_username.xml](../app/src/main/res/layout/dialog_username.xml)。房主开局发送本局题目 ID 顺序和首题的题干、题型、选项，后续题目逐题发送。加入方按房主发来的题目作答，并按房主回执更新分数。关联本机错题前会核对题目 ID 和内容。

普通练习的 AI 开关按题型区分功能。单选、多选和判断题可以请求 AI 重新评分并解析，缺少密钥或请求失败时使用本地判题结果，填空和问答题提供 AI 解析与追问。相关界面逻辑集中在 `PracticeActivity`。

首页「问 AI」把引用保存到发送它的用户消息中，聊天列表通过 [item_ai_reference.xml](../app/src/main/res/layout/item_ai_reference.xml) 直接显示每道引用的完整文本。发送时，题干、选项、答案和解析与用户文字一起进入请求。后续提问只携带设置允许的最近历史，滚出范围的引用仍能在本地历史中查看。旧会话若只有题目 ID，聊天页会从当前题库读取该题，并在第一条用户消息中注明这是旧会话关联题目。

## 本地数据库、内置题库与数据对象

[DatabaseHelper.java](../app/src/main/java/com/example/examapp/database/DatabaseHelper.java) 管理 `exam_app.db`（版本 6）。首次建库时创建表、写入默认标签和代码内的示例题，再导入两份资源题库。旧库按版本补齐资源题库和 AI 表。涉及历史消息表的迁移会检查 `question_references` 字段，已有列保留，缺失列使用 `[]` 作为默认值。

| 数据用途 | SQLite 表 | 去哪里看读写 |
| --- | --- | --- |
| 题库和标签 | `questions`、`tags`、`question_tag` | `question_tag` 保存题目与标签的对应关系。建表和初始数据在 `DatabaseHelper`，增删改查还分布在录题页、详情页和题库页面中。 |
| 错题集 | `mistakes` | 按题目保存错误次数与最近出错时间。普通练习结算、对战答错都涉及写入，错题页负责筛选、展示与删除。 |
| 联机对战 | `user`、`battle_record`、`battle_detail` | 保存本机对战用户、每局结果及逐题作答记录。查找调用入口可从 `BattleActivity` 开始。 |
| AI 历史 | `ai_sessions`、`ai_messages` | 会话保存来源、标题和旧版关联题目。消息保存角色、内容、题目引用快照及可选的判分数据。首页聊天和练习内问答共用。 |

[xi_question_bank.json](../app/src/main/assets/xi_question_bank.json) 是随包分发的「习概选择题库」，包含 85 道单选和 85 道判断题。顶层的 `tagName` 指定导入标签，`questions` 保存题目数组。维护内置题库时要同时看 `insertAssetQuestionBank` 及其调用时机。[default_tag_questions.json](../app/src/main/assets/default_tag_questions.json) 以 `tagBanks` 分组保存默认标签的题目，用于新建库及符合条件的版本 6 升级。

**`model/` 和 `utils/`**

| 文件 | 用途 |
| --- | --- |
| [Question.java](../app/src/main/java/com/example/examapp/model/Question.java) | 题目 ID、题干、题型、选项、答案、解析和知识点。`getTypeString()` 将 0～4 映射为单选、多选、判断、填空、问答。 |
| [Tag.java](../app/src/main/java/com/example/examapp/model/Tag.java) | 标签 ID、名称、置顶标志及关联题目数量。 |
| [MistakeRecord.java](../app/src/main/java/com/example/examapp/model/MistakeRecord.java) | 错题记录与对应的 `Question`，包括错误次数和最近出错时间。 |
| [User.java](../app/src/main/java/com/example/examapp/model/User.java) | 对战用户的数据对象，保存本地用户 ID、用户名和创建时间。 |
| [AiSession.java](../app/src/main/java/com/example/examapp/model/AiSession.java) | AI 会话的来源、标题、关联题目及创建、更新时间。 |
| [AiMessage.java](../app/src/main/java/com/example/examapp/model/AiMessage.java) | 单条会话消息的角色、内容和时间，另带可选分数与判定结果。 |
| [AiScoreResult.java](../app/src/main/java/com/example/examapp/model/AiScoreResult.java) | AI 返回的分数、对错、分析、建议和原始文本，并拼出页面展示内容。 |
| [Constants.java](../app/src/main/java/com/example/examapp/utils/Constants.java) | 对战代码使用的单选、多选、判断三类题型编号。完整五种题型的显示名称见 `Question.java`。 |

## 其他界面与系统资源 · `app/src/main/res/`

`layout/` 中的全部页面、弹窗和列表项已在前文与对应 Java 文件配对。其余资源按 Android 的资源目录分类如下。

| 文件 | 用途 |
| --- | --- |
| [bottom_nav_menu.xml](../app/src/main/res/menu/bottom_nav_menu.xml) | 底部导航的三个菜单项及图标，菜单 ID 对应 `MainActivity` 中的切换分支。 |
| [bottom_nav_color.xml](../app/src/main/res/color/bottom_nav_color.xml) | 底部导航文字在选中与未选中状态下的颜色。 |
| [bottom_nav_icon_color.xml](../app/src/main/res/color/bottom_nav_icon_color.xml) | 底部导航图标在选中与未选中状态下的颜色。 |
| [border.xml](../app/src/main/res/drawable/border.xml) | 白底描边背景，在 AI 聊天、练习和对战等布局中复用。 |
| [ic_add_white.xml](../app/src/main/res/drawable/ic_add_white.xml) | 白色加号矢量图标。 |
| [tag_normal_bg.xml](../app/src/main/res/drawable/tag_normal_bg.xml) | 普通标签的灰色背景。 |
| [tag_selected_bg.xml](../app/src/main/res/drawable/tag_selected_bg.xml) | 已选标签的蓝色背景。 |
| [tag_top_bg.xml](../app/src/main/res/drawable/tag_top_bg.xml) | 置顶标签的橙色背景，题库的「全部」也可使用。 |
| [ic_launcher_background.xml](../app/src/main/res/drawable/ic_launcher_background.xml) | 自适应启动图标的背景图层。 |
| [ic_launcher_foreground.xml](../app/src/main/res/drawable/ic_launcher_foreground.xml) | 自适应启动图标的前景，也用作单色图层。 |
| [colors.xml](../app/src/main/res/values/colors.xml) | 应用配色，包括主色、强调色及导航相关颜色。 |
| [dimens.xml](../app/src/main/res/values/dimens.xml) | 间距、字号、按钮高度和圆角等尺寸资源。 |
| [strings.xml](../app/src/main/res/values/strings.xml) | 应用名、练习、题库和错题等界面文案。部分页面也在布局或 Java 中直接写文案。 |
| [styles.xml](../app/src/main/res/values/styles.xml) | 定义 `AppTheme` 以及标签、标题、按钮和输入框样式。 |
| [themes.xml](../app/src/main/res/values/themes.xml) | 定义 `Base.Theme.ExamAPP` 与 `Theme.ExamAPP`。应用清单使用 `Theme.ExamAPP`，主题选择由 `ThemeManager` 配合 `AppCompatDelegate` 应用。 |
| [themes.xml](../app/src/main/res/values-night/themes.xml) | 夜间资源限定目录下的 `Base.Theme.ExamAPP` 定义。 |
| [backup_rules.xml](../app/src/main/res/xml/backup_rules.xml) | 旧式自动备份范围模板，当前清单未显式引用。 |
| [data_extraction_rules.xml](../app/src/main/res/xml/data_extraction_rules.xml) | 云备份与设备迁移规则模板，当前清单未显式引用。 |

**桌面启动图标。** 各密度目录保留标准版与圆形版，Android 根据系统版本和屏幕密度选取资源。

| 目录 | 标准图标 | 圆形图标 |
| --- | --- | --- |
| `mipmap-anydpi-v26/` （API 26+ 自适应图标定义） | [ic_launcher.xml](../app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml) | [ic_launcher_round.xml](../app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml) |
| `mipmap-mdpi/` （位图） | [ic_launcher.webp](../app/src/main/res/mipmap-mdpi/ic_launcher.webp) | [ic_launcher_round.webp](../app/src/main/res/mipmap-mdpi/ic_launcher_round.webp) |
| `mipmap-hdpi/` （位图） | [ic_launcher.webp](../app/src/main/res/mipmap-hdpi/ic_launcher.webp) | [ic_launcher_round.webp](../app/src/main/res/mipmap-hdpi/ic_launcher_round.webp) |
| `mipmap-xhdpi/` （位图） | [ic_launcher.webp](../app/src/main/res/mipmap-xhdpi/ic_launcher.webp) | [ic_launcher_round.webp](../app/src/main/res/mipmap-xhdpi/ic_launcher_round.webp) |
| `mipmap-xxhdpi/` （位图） | [ic_launcher.webp](../app/src/main/res/mipmap-xxhdpi/ic_launcher.webp) | [ic_launcher_round.webp](../app/src/main/res/mipmap-xxhdpi/ic_launcher_round.webp) |
| `mipmap-xxxhdpi/` （位图） | [ic_launcher.webp](../app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp) | [ic_launcher_round.webp](../app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.webp) |

## 测试目录

| 文件 | 用途 |
| --- | --- |
| [ExampleUnitTest.java](../app/src/test/java/com/example/examapp/ExampleUnitTest.java) | 开发机上的 JUnit 示例，仅断言 `2 + 2 == 4`。 |
| [ExampleInstrumentedTest.java](../app/src/androidTest/java/com/example/examapp/ExampleInstrumentedTest.java) | 设备端 AndroidJUnit4 示例，读取目标应用上下文并核对包名 `com.example.examapp`。 |
| [AiChatRegressionTest.java](../app/src/androidTest/java/com/example/examapp/AiChatRegressionTest.java) | 验证旧数据库升级、多题引用保存、会话切换、错题进入未发送草稿，以及引用列表的组合筛选。 |
| [MistakeQuickSelectionTest.java](../app/src/androidTest/java/com/example/examapp/MistakeQuickSelectionTest.java) | 验证题型快捷勾选与手动勾选联动、多个标签匹配同一道题时去重、重建页面后保留勾选，以及复练和删除范围。 |

AI 回归测试通过本地题库和测试会话验证存储与交互。真实 DeepSeek 请求、练习判题和双端对战仍需另外验证。
