# MyCalendar 实现与维护指南

本文件描述当前代码，不再保留旧版“仅删除单次”“提醒只有结构”“月小组件整图点击”等过时约束。产品操作见 [README](README.md)。

## 1. 本轮确认的规则与修复原因

| 问题 | 已采用的行为 | 原因 |
| --- | --- | --- |
| 系统事件被错误当作本地单次记录 | 使用 Provider 的 Instances 读取；保留系列 ID、原发生时间和规则，目标日历必须明确选择 | 系统展开实例不等于整个系列；不能根据当前实例的时间覆盖系列起点 |
| 重复事件修改 / 删除范围不完整 | 单次例外、整个系列、这次及以后 | 防止修改一次误改全部，也避免只能逐条删 |
| 月末递增和闰年日期漂移 | 从锚点按固定日号生成，不存在的日期跳过 | 1 月 31 日不能先夹到 2 月末再漂移到 3 月 28 日 |
| 农历规则散落在 UI 与导出 | 统一 RecurrenceEngine，按 LunarMonth 推进，包含负数表示的闰月 | 多处推算会造成页面、提醒和 Widget 不一致 |
| 全天事件的日期边界混乱 | UI 包含结束日，内部使用次日零点的排他结束边界 | 避免多显示一天、少显示一天，以及 00:00 提醒误用 |
| 重复提醒只排首次或 PendingIntent 冲突 | 每事件独立 URI，触发后续排最近一次，检查数据修订号 | 编辑、排除和删除后不能继续弹旧提醒 |
| 提醒渠道混在保存流程 | 应用通知默认，系统日历可选，时钟单独确认导出一次 | 时钟闹钟不具备可靠的日历式修改 / 撤销能力 |
| 重叠时间块上下堆叠 | 按真实时间定位，连通重叠组分列 | 上下堆叠会让用户误读开始时间 |
| 跨周横条续段像独立事件 | 同色、标题、前后延续标记 | 不能只靠颜色或用户记住上一行 |
| Widget 整图只有一个跳转目标 | 完整月图上叠加 42 个固定日期点击区域 | 点击某一天应进入那一天 |
| 调休日与普通周末不一致 | 统一 DayPresentation，导入覆盖优先于星期规则 | 周末调休上班不能仍然看起来是休息日 |
| 页面和仓库过长 | 按页面、用例、Provider 操作、提醒和渲染拆分 | 降低交叉修改和重复规则造成的维护成本 |

时区选择不在本轮产品范围内。内部仍遵守 Android 全天事件的 UTC 存储要求，普通事件使用设备时间；这属于 Provider 格式适配。

## 2. 依赖与入口

单 app 模块，手工依赖组织，不使用 Hilt。

~~~text
CalendarApp / MainActivity
  └─ AppContainer → CalendarAppContainer
      ├─ AppSettingsRepository → DataStore
      ├─ AppDatabase → Room
      ├─ DefaultCalendarRepository
      │   ├─ EventRepository
      │   └─ HolidayRepository
      ├─ SystemCalendarDataSource
      └─ ReminderScheduler
~~~

MainActivity 接收深链并使用 singleTop 更新导航。CalendarAppRoot 维护三栏首页导航和详情 / 编辑 / Widget 配置路由。编辑保存后若从详情进入，会打开实际保存后的事件，避免单次例外新建 ID 后仍停在原系列详情。

AppDeepLinks 仅放行已知路由和合法参数，并兼容旧版 widget/id/date、widget/id/event 与通知 event/id/date 地址。PendingIntent 唯一身份写入 URI fragment，不得覆盖首页或详情的 URI 路径，否则导航会把身份编号当成不存在的页面并抛异常。旧的 root 链接丢失了目标配置，只能安全回到首页；刷新小组件后使用完整的新链接。

## 3. 文件职责

所有 Kotlin 文件位于 `app/src/main/java/cn/sleepystar/mycalendar/`。

| 路径 | 职责 |
| --- | --- |
| data/model/Models.kt | 事件、重复规则、操作范围、设置与 Widget 模型 |
| data/local/Entities.kt | Room 持久化字段与关系 |
| data/local/CalendarDaos.kt | 查询、来源替换、原子写入 |
| data/local/AppDatabase.kt | 数据库注册及版本 |
| data/local/DatabaseMigrations.kt | 1→7 逐级升级 |
| data/local/RoomConverters.kt | 数据库类型转换 |
| data/repository/CalendarRepository.kt | 页面与后台任务的统一接口 |
| data/repository/EventRepository.kt | 事件范围操作、本地事务、系统同步、提醒重建 |
| data/repository/HolidayRepository.kt | 来源导入 / 删除、日期覆盖合并、离线节日生成 |
| data/repository/EntityMappers.kt | 持久化模型与领域模型互转 |
| data/repository/AppSettingsRepository.kt | 设置持久化 |
| data/provider/HolidayFeedClient.kt | 有界 HTTPS 下载 |
| data/provider/HolidayFeedParser.kt | 三种数据格式校验和规范化 |
| data/provider/CalendarDataAssetProvider.kt | 旧资源兼容与 LunarTextProvider |
| util/RecurrenceEngine.kt | 日期展开、发生时间、全天边界、下一次提醒 |
| util/CalendarAlgorithms.kt | 月格、周横条、重叠分列等布局算法 |
| util/DayPresentation.kt | 工作日 / 周末 / 休假 / 调休上班类别与底色 |
| system/SystemCalendarDataSource.kt | 权限、日历选择、事件写入与提醒批处理 |
| system/SystemCalendarQueries.kt | Instances 查询和导入映射 |
| system/SystemCalendarMutations.kt | 导入系列的单次、全系列、后续操作 |
| system/SystemCalendarExceptions.kt | 未同步系列例外的 Provider 兼容处理 |
| system/SystemRecurrence.kt | 公历 RRULE 和农历 RDATE 适配 |
| reminder/ReminderScheduler.kt | AlarmManager 注册、取消及重建入口 |
| reminder/ReminderReceivers.kt | 提醒广播与重建 Worker |
| reminder/NotificationHelper.kt | 通知渠道及详情跳转 |
| reminder/ClockExporter.kt | 独立的一次性系统时钟导出 |
| ui/viewmodel/*ViewModel.kt | 各页面状态；编辑表单校验与保存 |
| ui/screens/HomeScreen.kt | 首页组织、视图选择、年月选择 |
| ui/screens/CalendarPeriodContent.kt | 月 / 周 / 日内容选择和相邻页计算 |
| ui/screens/HomeCalendarBody.kt | 首页懒加载容器，按可见范围创建日程卡片 |
| ui/screens/CalendarPager.kt、util/CalendarPageAxis.kt | 系统分页组件、稳定页号和日期映射 |
| ui/screens/SelectedDaySection.kt | 所选日期事件列表与事件卡片 |
| ui/screens/AgendaScreen.kt | 查询与分组列表 |
| ui/screens/EditEventScreen.kt | 编辑界面、未保存退出提示 |
| ui/screens/EventDetailScreen.kt | 详情、范围删除、当前页撤销、时钟导出 |
| ui/screens/SettingsScreen.kt | 设置页面组织 |
| ui/screens/SystemIntegrationStatus.kt | 系统权限、目标日历、同步状态 |
| ui/screens/HolidaySettingsCard.kt | 来源预览、导入、删除 |
| ui/screens/WidgetConfigScreen.kt | 单个 Widget 配置 |
| ui/screens/ScreenControls.kt、ColorPicker.kt | 共用输入、提示、颜色控件 |
| ui/components/MonthGrid.kt、WeekStrip.kt、DayTimeline.kt | 三种日历视图 |
| ui/components/WeekBandRows.kt、CalendarViewShared.kt | 横条和日期标记共用组件 |
| widget/CalendarWidgetProvider.kt | 接收 Widget 事件，用 goAsync 执行有时限的后台更新 |
| widget/WidgetUpdateCoordinator.kt | 顺序处理用户操作、合并刷新请求 |
| widget/WidgetRenderer.kt、WidgetRenderState.kt | 串行绘制、阻止相同内容重复发送给桌面 |
| widget/WidgetUpdateWorker.kt | 兼容排空旧版本已排队任务，不再创建新任务 |
| widget/WidgetSnapshot.kt | 汇总绘制输入、生成内容指纹 |
| widget/WidgetAppearance.kt | 面板、日期底色和网格的统一背景透明度 |
| widget/WidgetViews.kt、MonthWidgetCells.kt | RemoteViews 与固定的 42 个日期点击区域 |
| widget/MonthWidgetRenderer.kt | 月图绘制 |
| widget/WidgetSizing.kt、MonthWidgetGeometry.kt | 宿主宽高、横竖屏布局、位图预算与格内排版 |
| widget/WidgetIntents.kt | 独立的日期、事件、配置跳转 |
| widget/WidgetConfigActivity.kt | 系统桌面的配置入口 |

原 CalendarScreens.kt、CalendarViewModels.kt、CalendarViews.kt、CalendarDatabase.kt、ReminderComponents.kt 已被相应职责文件替代，不应重新恢复为大文件。

## 4. 数据不变量

- 事件的 end 必须晚于 start；结束时间统一为排他边界。
- 全天 start/end 都为零点；编辑器把用户选择的末日加一天后保存。
- repeatDay 仅对指定日号 / 倒数规则生效；repeatUntil 包含截止当天。
- excludedDates 保存原发生日，不是被挪动后的日期。
- 本地单次修改的新事件使用 parentEventId、originalOccurrenceDate；被改的原发生日加入父系列排除集合。
- 系统导入记录保留 provider event ID、calendar ID、raw RRULE / RDATE、original instance time。系统例外的 parentEventId 指 Provider 原系列；本地子事件查询必须限定 sourceType=LOCAL，避免两个 ID 空间混淆。
- 本地事件为可持久化源，系统导入记录是可刷新缓存。读取失败不会先清空缓存。
- 已关联的系统事件仍归原日历；默认写入日历只用于新的关联。
- Widget 的 displayedMonth 控制显示，targetDate 只用于指定点击动作；null 显示日期代表跟随今天。

## 5. 重复事件用例

### 本地保存

EventRepository 用 Mutex 串行化事件修改与系统缓存刷新。先在 Room 事务中保存本地变化，再进行系统写入与提醒安排。

单次编辑：排除父系列原日期，新建非重复子事件。

这次及以后：父系列 repeatUntil 截到前一天，新系列从所选发生日开始；未来排除日期及已有子事件随新系列转移。所选日期等于系列首日时等价于整个系列。

整个系列：更新系列本身，保留已处理的例外。独立单次例外本身按单次事件编辑，不自动覆盖回父系列。

本地保存后同步失败会返回 SaveOutcome.warning，持久化失败原因。删除整个已关联系列先批量删除系统副本，再删除本地引用；单次排除或截断同步失败会明确提示本地与系统暂时不一致。

撤销只针对本地数据，恢复快照并重新安排提醒；已删除的系统副本用新 Provider ID 重建。外部导入事件不提供无法完整恢复外部关联信息的虚假撤销。

### 系统导入事件

系统实例的开始时间不能当作系列 DTSTART。编辑整个系列要重新读取原系列字段；编辑后续时保留原规则或由用户明确替换。

单次使用 ORIGINAL_ID / ORIGINAL_INSTANCE_TIME 例外，删除单次使用取消状态。后续操作截断原 RRULE / RDATE 并新建后半系列，重连已有例外。有限 COUNT 保留 Provider 计算的原截止边界，避免按“可见实例数”错误扣除被排除的次数。

AOSP 对无同步标识的系列有增量 Instances 刷新限制：单次操作补写 EXDATE，先刷新主系列，再刷新未取消的例外时间行；原例外关联仍保留。相关回归测试必须运行真实 Calendar Provider，纯 Kotlin 测试不足以覆盖。

系统写入使用 ContentProviderOperation 批处理，保留错误而不静默新建替代已丢失的关联事件。

## 6. 重复日期与布局

RecurrenceEngine 从原始锚点推算。每月用 YearMonth 长度检查合法日号，年度保留月日，农历用 LunarMonth.next(1) 跨越普通月和闰月。不要使用连续 plusMonths 后夹取日号的方式生成重复。

expandEventsForRange 会向前考虑事件跨度，所以跨天事件在第二天查询仍能返回。displayEndDate 对零点结束减去末日，所有页面、日程分组和 Widget 复用这个边界。

重叠分列按连通重叠组计算列数，不让互不重叠的早晚事件互相挤压。日视图按照分钟映射高度，小于可点击尺寸的事件在补充列表提供入口。

周横条每段记录 continuesBefore / continuesAfter；续段仅显示左侧“‹”，后续还有日期则显示右侧“›”，不再添加“续”字。首页和月 Widget 的箭头独立于标题布局，标题单行占满剩余宽度并直接裁切，允许边缘字形截断，不加省略号。超出横条数量的日期可进入对应日程，不把溢出项当作不存在。

首页月历每周行高为 76.8 dp，较原来 96 dp 缩短 20%，继续随日期字号放大。日期背景和横条共用同一行高；月历横条收紧行距，按可用高度计算层数，有溢出时为底部“+N”保留空间。桌面 Widget 的行高仍由宿主尺寸决定。

首页按事件集合与月格范围缓存重复日程展开结果（最多 4 个范围），日 / 周视图从月格范围的结果筛选，改选日期、加载节假日或调整颜色不再重复展开。同一实例仍保留完整起止时间，筛选使用统一的结束边界。

首页使用 HorizontalPager 和稳定的日期页号，预先创建左右各一页；连续手势可接管正在结束的翻页，年月选择和“今天”会同步分页位置。旧的自定义手势容器已删除：它在首次拖动时才创建邻页，且动画未完成前忽略新手势。首页纵向列表使用 LazyColumn，日程卡片按可见范围创建，不一次创建所有卡片。

邻页重复规则展开按实际月 / 周 / 日范围保留结果，不因“邻页变当前页”重新计算。节假日一次发布本月与相邻月的数据，不先缩成一个月再扩大，减少连续翻月时的数据替换。

HomeViewModel 的 navigationDate 独立发布用户选择，不等待后台重复规则展开。页码、标题和新建日期使用这一即时状态；日历内容使用带日期的数据快照，迟到的数据不能反向修改翻页位置。选中日期的数据未到时显示加载提示，避免把上一天日程错放到新日期下。

跨周横条布局按日期和事件缓存；只搜索可见的横条层，其他事件计入对应日期的溢出数量，不为不可见事件继续分配层。农历、节气、节日的离线结果共享一个最多 512 天的缓存；邻月后台预取，未命中时也在后台计算。

## 7. 提醒生命周期

只有本地事件安排应用通知；系统导入事件沿用 Provider 提醒，避免两边重复接管。

每个本地事件的 PendingIntent 通过 `mycalendar://reminders/<id>` 区分，Intent 附发生日期和修订号。取消不仅取消新 URI，也清理旧版整数请求码形式的提醒。

AlarmReceiver 使用 goAsync，在有界后台任务中复核事件是否存在、开关是否开启、修订号是否一致、发生日是否仍合法，再显示通知并安排下一次。超时或异常交给重建任务，保证 pending result 结束。

重建入口包括应用启动、开机、时间变化和准时提醒授权。权限被撤销时使用非精确 API，设置和保存反馈告知用户可能延迟。Android 厂商后台策略仍需实机确认。

农历的系统导出是一个滚动日期窗口；重建任务也会补齐快到期的窗口。不要把系统日历的五年窗口误当成本地重复规则的截止日期。

## 8. 节假日来源

不从旧示例资源自动导入固定年度的调休日。离线农历、传统 / 公历节日、节气由本地库计算；工作 / 休假覆盖从明确导入的来源产生。

HolidayFeedClient：
- 只接受无 URL 用户名密码的 HTTPS。
- 最多跟随 3 次重定向，每次验证协议。
- 连接 10 秒、读取 15 秒超时；响应大小上限 2 MB。
- 不依赖高于最低 SDK 的 InputStream.readNBytes。

HolidayFeedParser：
- holiday-cn：days[] 的 date/name/isOffDay。
- Timor：code=0，holiday 对象内的完整 date/name/holiday。
- MyCalendar：days[] 的 date 与 holiday.type（holiday/workday/none）。
- 拒绝空有效记录、重复日期、非法日期、超长名称和超过一万条的记录。

holiday_sources 保存 URL、格式名、导入时间和范围。holiday_overrides 以 sourceUrl+dateIso 为联合主键。替换来源和删除来源均为数据库事务。

日期分类优先级：调休上班 → 导入休假 → 普通周末 → 普通工作日。多来源重叠先按导入时间合并，最后导入者生效。删除一个来源后会回退到其他来源或星期规则，不删 events 表。

## 9. Widget 绘制与点击

月图用 Canvas 一次绘制完整六周，直接由单个 ImageView 显示；上层是固定在 XML 中的 42 个透明日期点击区域。每个区域有唯一 ID，不再动态增删行或给每格单独分配图片。周号占位随显示设置明确切换，保持命中范围一致。此调整针对用户反馈的小米 15 Pro 缺少月初行的现象降低桌面复用兼容风险，尚未在该真机上确认根因。

Android 12+ 优先使用宿主给出的精确尺寸集合生成响应式 RemoteViews；旧宿主分别使用最小宽度 + 最大高度、最大宽度 + 最小高度，不能把不同方向的最小宽高混成一个尺寸。多个布局共用总位图预算，避免超出系统传输限制。

默认建议 4×4，最小可调整到 180×180 dp。旧版更矮的小组件仍按实际高度绘制。标题按钮收紧、文字自动适配；月格按高度安排日期、农历 / 节日与 0～3 层日程横条，剩余日程显示完整数量。农历和日程文字不强行超出格子，长标题省略。日 / 周列表根据高度与字体计算可见条数，并提示点击查看全部。

日期点击区域设置日期与类别的可访问描述及独立 PendingIntent。日 / 周 Widget 的事件项直接打开事件详情。广播接收器用 goAsync 转到后台线程，7.5 秒任务超时，另有 8 秒释放广播的保护。

翻月等用户操作按广播到达顺序获取 Mutex，保存配置时关闭额外的自动刷新；250 毫秒内的绘制请求合并，只发布最新输入。绘制由独立 Mutex 串行化，发布前再次检查取消状态与请求版本。旧版排队任务保留兼容入口，执行完不再追加新任务。

不要在 onUpdate 中重新安排 WorkManager 刷新。设备验证发现，WorkManager 的 RescheduleReceiver 启停引发 PACKAGE_CHANGED，系统随之清空宿主视图并再次调用 onUpdate；如果再次排队，会形成持续刷新循环。普通 Widget 更新直接使用有界异步广播处理，空闲时没有刷新定时器或循环任务。系统要求重建宿主视图时仍完整发布一次。

WidgetSnapshot 包含日期、日程、节假日、外观、点击目标、尺寸和资源配置。持久化最后一次成功发送的内容指纹；相同内容跳过位图分配和 updateAppWidget。新增 / 恢复宿主时失效该指纹。更新渲染规则时必须提高指纹版本。

显式“保存配置”先写库（不再发送重复广播），再直接发布当前实例的本地快照，成功后才关闭配置页。此操作强制发布，即使指纹相同也允许修复丢失的宿主视图；超时或发送失败明确提示重试。系统日历同步在后台刷新路径中、且在绘图互斥锁之外执行；发布前重新读取最新配置，避免旧同步覆盖刚保存的外观。配置 Activity 返回 RESULT_OK 前已经发布视图。

透明度控制面板、当天强调底色与网格；周末、休假、调休上班的分类底色直接使用 DayPresentation 的浅色，不随面板透明度消失。月格和日 / 周列表共用该规则，节假日文字开关不参与分类，确保周末调休上班仍显示为浅橙。前景文字和日程条保持可读。配置列表只返回实际桌面仍存在的 widgetId，避免删除后重新添加时误改旧实例。

系统日历导入按实例差异新增、更新、删除；完全相同的数据不写库、不触发 Widget 更新，Room 事件流也做相等去重。读取所有日程使用关系批量查询，避免逐条查询附加数据。

显示设置按真实 widgetId 保存，不再创建 widgetId=0 的伪配置。桌面宿主的最小尺寸、缩放与厂商差异需在实际桌面验收。

## 10. 数据库升级

Room schema 输出到 `app/schemas/`，当前版本 7。

6→7 新增重复日号、重复截止、全天提醒时刻、父子例外、系统日历目标和同步状态；Widget 新增显示日期；新增来源与日期覆盖表。旧全天事件由包含末日的存储转换为排他的次日零点，旧系统关联标记为已同步。

保留 1→6 升级链，未启用 fallbackToDestructiveMigration。修改 schema 时需同时更新迁移、导出 schema 和迁移测试；不能只修改实体默认值。

## 11. 验证方式

~~~powershell
.\gradlew.bat testDebugUnitTest assembleDebug lintDebug
.\gradlew.bat connectedDebugAndroidTest
~~~

已有依赖可用 --offline。若离线缺少设备测试执行器依赖，可先 assembleDebugAndroidTest，再在设备安装两个 APK 并使用 AndroidJUnitRunner 执行；这与只编译测试 APK 不同，必须检查最终测试结果。

| 测试 | 覆盖 |
| --- | --- |
| CalendarAlgorithmsTest、LunarTextProviderTest | 月格、周布局和农历文字 |
| RecurrenceEngineTest | 月末跳过、倒数日期、闰年、农历闰月、提醒、跨天与底色 |
| EventFormValidationTest | 全天转换、输入错误、保留 / 取消系统原规则 |
| DatabaseMigrationTest | 6→7 真实 SQLite / Room 结构与数据保留 |
| EventRepositoryTest | 本地单次、后续、子事件归属、删除与撤销 |
| HolidayImportTest | 格式解析、来源覆盖和删除隔离 |
| SystemCalendarIntegrationTest | Calendar Provider 的全天、公历 / 农历导出、例外和系列拆分 |
| WidgetRenderingTest | RemoteViews 可加载且 42 个日期分别可点击 |
| WidgetRefreshTest | 真实 Widget 宿主的重复刷新、连续翻月、尺寸通知、失败后重试 |
| SwipePerformanceTest | 带重复日程的完整月历预加载、连续翻页、动画中接手势、外部日期跳转、后台数据迟到不回跳，以及 400 条日程的懒加载 |
| CalendarPageAxisTest、WidgetSizingTest | 月末和日期边界、横竖屏尺寸配对、多尺寸及大字体下的月格和日程列表边界 |
| ImportRefreshTest、EventOccurrenceCacheTest | 相同导入零 SQL 写入、差量更新隔离、缓存与跨天筛选一致性 |
| ReminderSchedulerTest | 旧请求码可能冲突的两个事件仍可分别安排与取消 |
| EditorInteractionTest | 未保存退出、继续编辑和放弃路径 |

系统测试创建独立测试日历并在 finally 删除，只操作测试记录。不要把业务断言替换为“工具调用没有抛异常”。

## 12. 明确的范围与后续验收

- 本轮未加入时区选择、多账号云服务、服务器代理、自动订阅节假日或数据源万能字段映射。
- 用户可填写支持格式的年度 HTTPS 地址，手动预览更新。
- 外部系统日历的同步适配器、远端权限和云端传播不受应用控制。
- 系统时钟导出后的生命周期属于时钟应用。
- 应用通知“准时”仍受 Android 权限和厂商后台策略约束，应在目标真机检查锁屏、重启和省电场景。
- 扩展重复选项优先在 RecurrenceEngine 增加规则和边界测试，再扩展 Provider 适配和编辑文案，不能在各 UI 重新实现日期算法。
