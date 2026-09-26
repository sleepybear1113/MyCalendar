# MyCalendar 项目复刻指南

> 目的：在删除 `app/sample` 后，保留一份可以让开发者或代码生成 Agent **按当前真实实现完整复刻项目** 的工程级指南。
>
> 与旧版本不同，本文件不再只写“至少包含什么”，而是尽量写清楚：
>
> - 页面进入后显示什么
> - 用户点击某个控件后会发生什么
> - 状态如何变化
> - 数据如何读写
> - 最终界面与交互效果如何形成
>
> 功能边界请配合 `PROJECT_SPEC.md` 阅读；本文件重点解决“怎么按现在的项目做出来”。

---

## 1. 先明确：要复刻的是“当前仓库”，不是历史草案

复刻目标不是早期的理想原型，也不是单纯对 `sample` 的翻译，而是 **当前仓库已经实现出来的 Android 工程**。

也就是说，复刻后的结果必须尽量和当前项目一致：

- 包名：`cn.sleepystar.mycalendar`
- 单模块：`app`
- Kotlin + Jetpack Compose + Material 3
- MVVM + Repository
- Room + DataStore
- 手动 `AppContainer` 依赖组织（**不是 Hilt**）
- 系统日历读取，且支持经授权的写入、编辑、删除
- 重复事件首版只删除当前实例
- Widget 使用真实 `AppWidgetProvider + WidgetConfigActivity`
- 删除后支持应用内撤销

如果旧原型、旧规范或你脑中的设计，与当前仓库冲突，以**当前仓库行为**为准。

---

## 2. 复刻前先建立“整体运行图”

当前项目运行时的大致关系如下：

```text
MainActivity
  └─ MyCalendarTheme(settings)
      └─ CalendarAppRoot(nav)
          ├─ HomeScreen -> HomeViewModel
          ├─ AgendaScreen -> AgendaViewModel
          ├─ SettingsScreen -> SettingsViewModel
          ├─ EventDetailScreen
          ├─ EditEventScreen
          └─ WidgetConfigScreen

CalendarAppContainer
  ├─ AppSettingsRepository (DataStore)
  ├─ AppDatabase (Room)
  ├─ SystemCalendarDataSource
  ├─ CalendarDataAssetProvider
  ├─ ReminderScheduler
  └─ CalendarRepository
```

核心思想是：

1. `MainActivity` 只负责：初始化依赖、读取设置、应用主题、承载导航。
2. 页面通过 `CalendarAppContainer` 拿到 Repository / Settings。
3. 首页、Agenda、设置页用 `ViewModel` 管状态。
4. 详情页、编辑页、Widget 配置页为了简化，直接在页面内部做较多状态处理。
5. Repository 是“本地事件 + 系统事件 + 节假日 + Widget 配置”的统一数据出口。

---

## 3. 环境与版本：按当前仓库来，不要猜

### 3.1 开发环境

当前已验证环境：

- Android Studio 稳定版
- JDK 21
- 已验证路径：`C:\Program Files\Java\21.0.7`

### 3.2 工程参数

必须保持：

- `namespace = "cn.sleepystar.mycalendar"`
- `applicationId = "cn.sleepystar.mycalendar"`
- `compileSdk = 35`
- `targetSdk = 35`
- `minSdk = 26`
- Java target = `17`
- Kotlin JVM target = `17`

### 3.3 依赖版本（以当前 `gradle/libs.versions.toml` 为准）

- AGP：`9.2.1`
- Kotlin：`2.2.10`
- Compose BOM：`2026.02.01`
- Navigation Compose：`2.8.0`
- Lifecycle：`2.8.0`
- Room：`2.7.0`
- DataStore：`1.1.1`
- Coroutines：`1.9.0`
- WorkManager：`2.9.1`
- desugar：`2.1.4`

### 3.4 当前依赖结构的一个关键事实

虽然早期资料里提过 Hilt，但**当前项目没有使用 Hilt**。复刻时请保持当前风格：

- `AppContainer` 手动初始化依赖
- `ViewModel` 通过 `simpleViewModelFactory` 构造

如果你擅自换成 Hilt，理论上也能实现功能，但那就不是“复刻当前项目”，而是“基于当前项目重构”。

---

## 4. 工程结构：按现有项目分层复刻

建议直接保持以下目录：

```text
app/src/main/java/cn/sleepystar/mycalendar/
├─ AppContainer.kt
├─ CalendarApp.kt
├─ MainActivity.kt
├─ data/
│  ├─ local/
│  │  └─ CalendarDatabase.kt
│  ├─ model/
│  │  └─ Models.kt
│  ├─ provider/
│  │  └─ CalendarDataAssetProvider.kt
│  └─ repository/
│     ├─ AppSettingsRepository.kt
│     └─ CalendarRepository.kt
├─ reminder/
│  └─ ReminderComponents.kt
├─ system/
│  └─ SystemCalendarDataSource.kt
├─ ui/
│  ├─ components/
│  │  └─ CalendarViews.kt
│  ├─ navigation/
│  │  └─ CalendarAppRoot.kt
│  ├─ screens/
│  │  └─ CalendarScreens.kt
│  ├─ theme/
│  └─ viewmodel/
│     └─ CalendarViewModels.kt
├─ util/
│  └─ CalendarAlgorithms.kt
└─ widget/
   └─ CalendarWidgetProvider.kt
```

对应的资源文件至少包括：

```text
app/src/main/res/
├─ layout/
│  ├─ widget_calendar.xml
│  └─ widget_calendar_month.xml
└─ xml/
   └─ calendar_widget_info.xml
```

---

## 5. 应用启动：真实启动顺序要这样实现

### 5.1 `CalendarApp`

职责：

- 在应用启动时调用 `AppContainer.init(applicationContext)`
- 确保全局依赖在 Activity 或 Receiver 使用前可用
- 在 `onCreate` 中调用 `calendarRepository.seedIfEmpty()`，确保首次启动时种子事件与节假日样例数据入库

### 5.2 `AppContainer`

当前项目的依赖初始化逻辑是：

1. 创建 `AppSettingsRepository`
2. 创建 `Room.databaseBuilder(...).addMigrations(MIGRATION_1_2, MIGRATION_2_3).fallbackToDestructiveMigration(dropAllTables = true)`
3. 创建 `SystemCalendarDataSource`
4. 创建 `CalendarDataAssetProvider`
5. 创建 `ReminderScheduler`
6. 创建 `DefaultCalendarRepository`
7. 在 `init` 中调用 `NotificationHelper.ensureChannel(context)`

### 5.3 一个非常重要的真实细节

当前数据库构建时使用了：

- `addMigrations(MIGRATION_1_2, MIGRATION_2_3)`
- `fallbackToDestructiveMigration(dropAllTables = true)`

其中：

- `MIGRATION_1_2`：`widget_configs` 增加 `fontScale` / `dateFontScale` 列
- `MIGRATION_2_3`：`holiday_info` 增加 `traditionalFestivalText` / `gregorianFestivalText` 列

这意味着：

- 已写明的两个 migration 会保护老用户数据升级
- 未覆盖到的版本差异（如更老的版本或意外组合）会退化为重建表
- 如果你要“忠实复刻当前项目”，也应该保留这个行为

### 5.4 `MainActivity` 的真实行为

`MainActivity` 需要做这些事：

1. `enableEdgeToEdge()`
2. `AppContainer.init(applicationContext)`
3. 收集 `settingsRepository.settingsFlow`
4. 将设置对象传给 `MyCalendarTheme`
5. 进入 `CalendarAppRoot`

另外还有两个重要行为：

#### 处理深链

应用自定义 scheme：

- `mycalendar://...`

通过：

- `createDeepLinkIntent(context, route)` 创建深链 Intent
- `parseRoute(intent)` 解析成导航路由字符串

#### 处理新 Intent

`onNewIntent(intent)` 里调用 `setIntent(intent)`，这样当 Widget 或通知再次打开应用时，新的深链能被当前 Activity 感知。

---

## 6. 主题系统：设置如何真实影响 UI

当前主题入口在 `MyCalendarTheme(settings)`。

### 6.1 深色 / 浅色判定逻辑

- 如果 `settings.themeMode == DARK`，强制深色
- 如果 `LIGHT`，强制浅色
- 如果 `SYSTEM`，跟随系统

### 6.2 颜色映射逻辑

当前不是只换一个 primary，而是把设置里的颜色映射到 Compose `ColorScheme` 中：

- `themePrimaryArgb` -> `primary`
- `selectedCellArgb` -> `primaryContainer`
- `accentArgb` -> `secondary` / `tertiary`
- `surfaceContainerArgb` -> `surface` / `surfaceVariant` / `background`

另外两个真实细节：

- 当主题模式为 `SYSTEM` 且系统是 Android 12+ 时，会改用 Material You 动态取色（`dynamicDarkColorScheme` / `dynamicLightColorScheme`）
- 深色模式下对部分角色做了暗化处理（`darkened(0.13f)` / `darkened(0.28f)`）

这意味着：

- 首页日期选中态
- 设置页卡片背景
- 提示卡片
- 某些按钮与强调信息

都会随着设置项变化而变化。

### 6.3 字号缩放如何实现

不是页面里单独改文字大小，而是通过：

- `CompositionLocalProvider(LocalDensity provides Density(..., fontScale = settings.fontScale))`

把整个 Compose 树的全局字体缩放改掉；日期数字另有独立倍率，字体样式可选系统、无衬线、衬线或等宽。Compose 和 Android 的系统字体回退负责中英文混排。

这意味着：

- 全局文本大小一起变化
- 复刻时不要只在个别 `Text` 上手动乘倍数

---

## 7. 导航结构：当前项目的路由必须逐个复刻

当前实际路由：

- `home?date={date}`
- `agenda`
- `settings`
- `event/detail/{eventId}?occurrenceDate={occurrenceDate}`
- `event/edit?eventId={eventId}&selectedDate={selectedDate}`
- `widget/config/{widgetId}`

### 7.1 底部导航的真实行为

底部栏只有在以下三个 route 显示：

- `home`
- `agenda`
- `settings`

详情页、编辑页、Widget 配置页都不显示底部栏。

### 7.2 切换底部 Tab 时的行为

底部点击使用：

- `launchSingleTop = true`
- `restoreState = true`
- `popUpTo("home") { saveState = true }`

效果是：

- 重复点同一个 tab，不会一直叠栈
- Home / Agenda / Settings 尽量保留之前状态

### 7.3 启动时的深链跳转逻辑

`CalendarAppRoot` 在 `LaunchedEffect(startIntent)` 中：

1. 调用 `MainActivity.parseRoute(startIntent)`
2. 如果解析到 route，就 `navController.navigate(route)`

因此：

- Widget 打开首页或详情页时，会直接定位到对应界面
- 通知打开事件详情时，也走同一套路由逻辑

---

## 8. 首页：这是整个项目最核心的页面，必须按真实交互复刻

首页是 `HomeScreen`，状态来自 `HomeViewModel`。

### 8.1 首页状态怎么组成

`HomeViewModel.uiState` 是由这些数据组合出来的：

- `settingsRepository.settingsFlow`
- `calendarRepository.eventsFlow`
- `selectedDate`
- `currentViewMode`
- `monthHolidayMap`

也就是说，以下任一变化都会刷新首页：

- 用户改设置
- 事件新增 / 删除 / 编辑
- 用户切换日期
- 用户切换视图
- 当前月份的节假日缓存重新加载

### 8.2 首页中的“当前月份”并不是独立可编辑状态

当前实现里：

- `currentMonth = selectedDate.withDayOfMonth(1)`

这意味着：

- 选中日期一旦跨月，顶部月份标题会自动变化
- 页面不存在“选中日期没变但顶部月份单独漂移”的第二套状态

复刻时建议保持这个模型，否则容易在月 / 周 / 日切换时出现状态不同步。

### 8.3 默认视图模式如何决定

当前实现有两层规则：

1. 首次进入时，默认取 `settings.defaultHomeViewMode`
2. 如果用户在本次会话中手动切过视图，则 `manualViewMode = true`
3. 一旦用户手动切视图，后续设置变化不会强制把当前页面视图改回去

这个细节很重要：

- 设置项负责“默认进入哪个视图”
- 但用户当前会话中的主动选择优先级更高

### 8.4 首页进入时会做什么

如果通过深链带了 `date` 参数：

- `LaunchedEffect(initialSelectedDate)` 调用 `viewModel.setSelectedDate(date)`

效果：

- Widget 或深链可以直接打开某一天
- 打开后月 / 周 / 日视图都围绕这个日期展开

### 8.5 首页顶部栏的真实结构

顶部栏使用 `CenterAlignedTopAppBar`，内容如下：

#### 标题区

- 显示 `monthLabel(state.currentMonth)`，例如 `2026年5月`
- 标题本身可点击
- 点击后打开“跳转月份”底部弹层

#### 左侧

- 固定一个 `TextButton("今天")`
- 点击后调用 `viewModel.goToday()`
- 效果：`selectedDate` 变成今天，页面整体切回今天所在日期/月份

#### 右侧

有三个文字按钮：

1. `日程`
   - 打开 `AgendaScreen`
2. `设置`
   - 打开 `SettingsScreen`
3. `新增`
   - 打开 `EditEventScreen`
   - 并把当前 `selectedDate` 作为 `selectedDate` 参数传入

### 8.6 月 / 周 / 日切换栏的真实交互

切换栏使用 `SingleChoiceSegmentedButtonRow`。

- `月`
- `周`
- `日`

点击某个按钮：

1. 调用 `viewModel.setViewMode(mode)`
2. 设置 `manualViewMode = true`
3. UI 刷新为对应主体区

**选中日期不会丢失。**

### 8.7 左右滑动切换周期的真实实现

主页主体外层套了一个 `SwipeNavigationContainer`。

内部逻辑：

- 容器会记录当前拖拽偏移 `dragOffsetPx`
- 用户拖动时，当前主体内容会直接按这个偏移量做水平位移，所以视觉上是“跟手滑动”
- 同时记录总拖拽位移 `totalDrag`
- 松手后用容器宽度的 `5%` 作为翻页阈值：
  - 向右超过阈值 -> 切上一周期
  - 向左超过阈值 -> 切下一周期
  - 未超过阈值 -> 内容回弹到原位

不同视图下含义不同：

- 月视图：切换上一月 / 下一月
- 周视图：切换上一周 / 下一周
- 日视图：切换前一天 / 后一天

达到阈值后的完成动画是：

- 先把当前页继续推出屏幕外
- 再切换数据源到新周期
- 新周期内容从反方向带一点偏移回到中间

也就是说，当前实现已经不是“松手后页面才开始动”，而是：

- **拖动中就跟手移动**
- **松手后再决定翻页或回弹**

### 8.8 顶部“跳转月份”弹层的真实行为

点击标题后，打开 `ModalBottomSheet`。

弹层先显示月份选择网格和当前年份入口。点击年份入口后显示虚拟化年份列表：

- 每行 4 个年份
- 可滚动选择 `1–9999` 年，不限制在当前年份附近
- 选择年份后回到 12 个月网格；选择月份即调用 `viewModel.jumpToMonth(...)` 并关闭弹层

`jumpToMonth()` 的真实逻辑：

- 保留原先的 day-of-month
- 但如果目标月没有这么多天，自动裁切到该月最后一天

例如：

- 当前选中 `2026-05-31`
- 跳到 `2026-02`
- 结果选中 `2026-02-28`

### 8.9 月视图 `MonthGrid` 的真实渲染逻辑

#### 结构

- 顶部一行 `WeekHeader`
- 下面 6 周，每周渲染：
  1. 一行日期格
  2. 如果该周有事件条带，则渲染 `WeekBandRows`

#### 星期标题

根据设置中的 `weekStartDay` 变化：

- 周一开头：`一 二 三 四 五 六 日`
- 周日开头：`日 一 二 三 四 五 六`

#### 周号

当 `showWeekNumber = true` 时：

- 标题行最左补 32dp 空位
- 每周日期行最左显示周号，默认不带 `W` 前缀（是否带前缀由设置项 `showWeekNumberPrefix` 决定）

#### 每个日期格 `MonthDateCell`

点击格子：

- 调用 `onDateClick(date)`
- 实际效果就是更新 `selectedDate`

视觉状态：

- 如果是选中日期：背景用 `primaryContainer`
- 如果是今天：背景用 `secondaryContainer`，并带 primary 边框
- 如果是非当前月：
  - 日期文字透明度变浅
  - 背景改用 `surfaceColorAtElevation(3.dp)`

这样当月历中出现上个月 / 下个月的残留日期时，用户不只靠文字明暗区分，还能直接靠容器底色区分。

格子内容从上到下：

1. 顶部同一行：公历日期 + 摘要信息 + `休/班` 徽标
2. 底部：如果有溢出，显示 `+N`

#### 摘要文案选择逻辑

`daySummary()` 的真实顺序（按优先级从高到低）：

1. 如果允许显示节假日且当天为放假/调休，取 `holidayName`（徽标已显示 `休/班`）
2. 没有假期则取 `traditionalFestivalText`（传统节日）
3. 没有传统节日则取 `gregorianFestivalText`（公历节日）
4. 没有公历节日则取 `solarTermText`（节气）
5. 如果允许显示农历，则取 `lunarText`
6. 都没有则空字符串

> 传统节日与公历节日在数据解析阶段就分开存储为独立字段，公历节日优先级低于传统节日。

#### 右上角徽标逻辑

`dayBadge()` 的真实顺序：

- 如果 `showHoliday` 且 `holidayType == HOLIDAY`，显示 `holidayLabel`，无 label 则默认 `休`
- 否则如果 `showWorkday` 且 `holidayType == WORKDAY` 或 `workdayOverride == true`，显示 `holidayLabel`，无 label 则默认 `班`
- 否则不显示

### 8.10 月 / 周视图跨天事件条带：必须按当前算法复刻

当前条带不是简单的“每一天下面画一个 tag”，而是通过 `buildWeekBandLayout()` 形成同周连续区段。

真实步骤：

1. 先筛出和该周有交集的事件实例
2. 按事件时长降序排序，再按开始时间排序
3. 对每个事件求：
   - `startIndex`
   - `endIndex`
4. 在 lane 中寻找一个该区间没有被占用的位置
5. 找到就放进去，找不到就开新 lane
6. 只显示前 `maxVisibleLanes` 条 lane
7. 其余溢出的 segment 对覆盖到的每个日期累加 `+1`

因此复刻结果必须满足：

- 长事件优先占上方 lane
- 同一周内事件条连续横跨多天
- 溢出计数是按“每个日期被多少隐藏 segment 覆盖”来累计

### 8.11 周视图 `WeekStrip` 的真实交互

周视图分两部分：

1. 上方 7 天日期卡片
2. 下方连续条带区 `WeekBandRows`

日期卡片点击：

- 更新 `selectedDate`
- 但不会自动进入日视图

视觉上：

- 今天会用 `secondaryContainer` 高亮
- 当前实现没有专门给“选中日期”做和月视图一样的强高亮表现，这是当前仓库的真实行为

如果本周没有事件：

- 直接显示文案 `本周暂无日程`

### 8.12 日视图 `DayTimeline` 的真实结构和布局

日视图由以下内容组成：

1. 顶部一句摘要文字
   - 优先显示当天节日 / 节气 / 农历摘要
   - 没有就显示完整日期文案
2. 全天事件区（如果有）
3. 时间轴区

#### 全天事件区

如果 `instances.filter { it.allDay }` 非空：

- 显示标题 `全天事件`
- 每条事件用 `CalendarEventCard`

#### 时间轴区

- 使用 24 行，每行 64dp 高
- 左侧显示 `00:00` 到 `23:00`
- 右侧画横向 divider

#### 普通事件卡片怎么定位

每个事件的位置信息来自 `placeOverlappingEvents()`。

真实规则：

- `topMinutes = start.hour * 60 + start.minute`
- `topDp = topMinutes / 2`
- 最小显示高度为 48dp
- 正常高度为 `durationMinutes / 2`
- 卡片横向会根据 `laneIndex` 向右偏移：`70dp + laneIndex * 18dp`

因此多个重叠事件不是左右均分列，而是简单错开。

#### 当前时间红线

只有当 `selectedDate == LocalDate.now()` 时显示。

绘制方式：

- 计算当前时间占整天高度的比例
- 在一个 1536dp 高的 Canvas 上画红线

### 8.13 首页底部“当日日程区”的真实行为

这个区域**无论当前是月视图、周视图还是日视图都会显示**，所以当切到日视图时，会形成“上方时间轴 + 下方当天列表”的双重信息结构。这是当前项目的真实形态，不要擅自删掉。

该区域包含：

- 左侧：选中日期 + 当天事件数量
- 右侧：`快速新建`

点击“快速新建”：

- 打开编辑页
- 带入当前 `selectedDate`

如果当天无事件：

- 显示提示卡片 `当天暂无日程`

如果有事件：

- 按开始时间排序显示 `EventCard`

### 8.14 首页顶部系统提示卡片

当 `settings.readSystemCalendarEnabled == false` 时：

- 首页顶部会出现提示卡片
- 文案提示用户去设置页开启系统日历读取
- 同时首页和 Agenda 会把系统/第三方导入事件从可见列表中过滤掉（关闭读取后缓存仍保留，重新开启后恢复）

---

## 9. Agenda 页面：要完整复刻它的筛选状态同步方式

`AgendaScreen` 使用 `AgendaViewModel`，但页面层自己也保留了一份本地输入状态：

- `query`
- `startDateText`
- `endDateText`
- `sourceFilter`
- `kindFilter`
- `colorFilter`

### 9.1 为什么页面里有本地状态

因为用户输入的是文本：

- 搜索词
- 日期字符串
- 颜色字符串

而 `ViewModel` 里用的是规范化过滤条件。两者之间通过 `LaunchedEffect` 同步。

### 9.2 页面一打开会显示什么

顶部栏：

- 标题：`日程列表`
- 左侧：返回
- 右侧：新增

正文第一块是筛选区，包含：

1. 搜索输入框：`搜索标题 / 地点 / 备注`
2. 开始日期输入框
3. 结束日期输入框
4. 来源下拉
5. 类型下拉
6. 颜色输入框
7. 结果数 + 重置筛选按钮

### 9.3 各个输入控件如何驱动过滤

#### 搜索框

`LaunchedEffect(query)` 调用：

- `viewModel.updateQuery(query)`

#### 日期输入框

`LaunchedEffect(startDateText, endDateText)`：

- 把字符串转成 `LocalDate?`
- 再调用 `updateDateRange(start, end)`

非法字符串会被 `toLocalDateOrNull()` 变成 `null`。

#### 来源下拉

- `ALL`：不过滤
- `LOCAL`：只留本地事件
- `SYSTEM`：只留系统事件

#### 类型下拉

当前实现支持：

- `ALL`
- `ALL_DAY`
- `NORMAL`
- `BIRTHDAY`
- `ANNIVERSARY`
- `HOLIDAY`

#### 颜色输入

颜色要求输入形如：

- `#AARRGGBB`

转换失败则等同于不筛选。

### 9.4 “重置筛选”的真实行为

点击后，不只是调用 `viewModel.resetFilters()`，还会同时清空页面本地输入：

- `query = ""`
- `startDateText = ""`
- `endDateText = ""`
- `sourceFilter = "ALL"`
- `kindFilter = "ALL"`
- `colorFilter = ""`

这一点必须保留，否则 UI 会和 ViewModel 过滤条件不同步。

### 9.5 `AgendaViewModel` 的真实过滤顺序

1. 先确定查询范围：
   - 无开始时间则默认 `当前日期 - 1 年`
   - 无结束时间则默认 `当前日期 + 1 年`
2. 先对事件按范围展开成 occurrence 列表
3. 再逐条 occurrence 做过滤：
   - 来源
   - 类型
   - 颜色
   - 搜索词（标题 + 描述 + 地点）
   - occurrenceDate 是否落在范围内
4. 最后按 occurrenceDate 分组

### 9.6 分组卡片的真实结构

每组对应一天：

- 大标题：`yyyy年M月d日`
- 小标题：星期几
- 右侧按钮：`新建`
- 下方是这一天的事件卡片列表

点击“新建”：

- 打开编辑页
- 选中日期带入该组日期

---

## 10. 设置页：要照着真实权限流和实时联动复刻

`SettingsScreen` 使用 `SettingsViewModel`，当前设置项全部实时写入 DataStore。

### 10.1 页面结构

页面分 5 组卡片：

1. 主题与视图
2. 日期信息
3. 颜色与字号
4. 系统联动
5. Widget

### 10.2 主题与视图组

包含：

- 主题模式下拉
- 默认首页视图下拉
- 每周起始日下拉
- 显示周号开关
- 周号带 `W` 前缀开关（默认关闭；关闭时周号只显示数字）

用户每改一项：

- 直接调用 `SettingsViewModel` 的对应更新函数
- DataStore 立即写入
- 首页因为订阅 `settingsFlow`，会自动刷新

### 10.3 日期信息组

包含：

- 显示农历
- 显示节假日
- 显示调休 / 工作日

联动效果：

- 月视图的摘要和徽标会变
- 周视图的日期卡摘要会变
- 日视图顶部摘要会变

### 10.4 颜色与字号组

包含三种交互：

1. 预设色板与可视色块 `ColorPalettePicker`
2. 十六进制输入框 `HexColorField`
3. 可展开的 RGB 通道与不透明度 Slider

每个颜色字段都有这两种入口：

- 主题主色
- 容器背景色
- 选中态色
- 强调色
- 系统日历默认色
- 第三方日历默认色

此外还有：

- 全局字号与日期字号 Slider，范围 `0.8f..1.4f`、步进 `0.01f`
- 字体样式下拉选择

注意：

- DataStore 会将字号裁切到 `0.8f..1.4f` 并归一化至两位小数，所以即使 UI 外部传入非法值，最终仍会是有效的 `0.01f` 步进

### 10.5 系统联动组：这是最容易复刻错的地方

#### 读取系统日历开关

当用户把开关从关闭改为开启时：

1. **不会直接申请系统权限**
2. 而是先显示 `PermissionRationaleSheet`
3. 用户点“继续授权”后：
   - Android 6+ 走 `READ_CALENDAR` 权限申请
   - 更低版本直接视为授予
4. 如果授权成功：
   - `systemCalendarPermission = GRANTED`
   - `readSystemCalendarEnabled = true`
5. 如果拒绝：
   - `systemCalendarPermission = DENIED`
   - `readSystemCalendarEnabled = false`

当用户把开关从开启改为关闭时：

- 不弹说明
- 直接把 `readSystemCalendarEnabled = false`

#### 通知提醒开关

通知权限状态

其文案由 `PermissionState.toPermissionStatusText(...)` 生成：

- `GRANTED` -> 已授予说明
- `DENIED` -> 已拒绝说明
- `UNKNOWN` -> 尚未确认说明

当通知提醒开关被关闭时：

- 会批量取消全部已排定的闹钟
- 后续保存事件不再排定新闹钟

权限弹层的真实行为：

- 用户点“继续授权”走权限申请，结果写入 `GRANTED` / `DENIED`
- 用户直接取消（下滑/点外部）也写入 `DENIED`

#### 写入系统日历行

当前实现为实际功能开关：

- 标题：`写入系统日历`
- 开启前展示用途说明，并同时请求 `READ_CALENDAR` 与 `WRITE_CALENDAR`
- 授权后新建和已有本地事件会写入系统日历；后续编辑、删除会同步提供方
- 导入的系统事件在未授权时保持只读，授权后可以编辑、删除
- 系统事件缓存 ID 保持与真实 `systemEventId` 分离，不能覆盖本地事件

### 10.6 Widget 组

这里不直接配置每个字段，而是提供一个入口：

- `打开 Widget 配置`

点击时读取已保存的真实实例配置：单个实例直接进入对应 `widgetId`；多个实例显示列表供选择；没有实例时才打开 `widget/config/0` 预览。

---

## 11. 详情页：必须按当前“可删除、可撤销、按 occurrence 显示”的逻辑复刻

`EventDetailScreen` 当前没有独立 ViewModel，而是页面自己加载事件并管理删除状态。

### 11.1 页面进入时发生什么

通过 `LaunchedEffect(eventId)`：

- `event = app.calendarRepository.getEvent(eventId)`

因此：

- 当前详情页以 `eventId` 为主要查询条件
- `occurrenceDate` 只影响显示和删除范围，不影响取哪条基准事件

### 11.2 顶部栏逻辑

- 左侧：返回
- 右侧：如果 `event?.canEdit == true`，显示 `编辑`

也就是说：

- 本地事件显示编辑
- 系统或第三方日历事件仅在未获写权限时不显示编辑；授权后可编辑

### 11.3 事件不存在时的空状态

如果加载结果为空：

- 显示提示卡片 `没有找到对应事件`
- 文案说明可能已删除或系统缓存未同步

### 11.4 当前 occurrence 的时间如何计算

这是详情页最关键的细节之一。

如果带了 `occurrenceDate`：

1. 用 `expandEventsForRange(listOf(current), targetDate, targetDate)` 展开这一天的 occurrence
2. 找到 `occurrenceDate == targetDate` 的实例
3. 用这个实例的 `start/end` 做展示

否则：

- 回退为事件本身的 `start/end`

这保证了：

- 对重复事件点开某一次 occurrence 时，详情显示的是那一次，而不是第一条基准时间

### 11.5 页面信息分组

当前详情页分成：

1. 顶部卡片
   - 标题
   - 来源标签
   - 如果系统/第三方事件未获写权限，则显示只读提示
2. `时间与提醒`
   - 时间
   - 时长
   - 提醒
3. `详细信息`
   - 标签
   - 来源
   - 地点
   - 重复
   - 同步状态
   - 颜色
   - 备注
4. 底部删除按钮（若可删）

### 11.6 时长显示规则

- 如果是全天事件：显示 `X 天`
- 否则：显示 `Y 分钟`

### 11.7 删除确认弹层

点击“删除事件”后：

- 打开 `PermissionRationaleSheet` 风格的底部弹层

文案根据是否重复而变化：

#### 非重复事件

- `确认后会删除当前事件`
- 确认按钮文案：`删除`

#### 重复事件

- `当前策略只删除当前实例，不影响其他重复实例`
- 按钮文案：`仅删除当前实例`

### 11.8 删除执行后的真实流程

点击确认后：

1. 如果是重复事件，且传入了 `occurrenceDate`：
   - 调用 `deleteOccurrence(event.id, occurrenceDate)`
2. 否则：
   - 调用 `deleteEvent(event.id)`
3. 删除失败（返回 `null`，如系统日历事件未获写权限）时：
   - 显示 Snackbar：`无法删除该事件：系统日历事件需要先开启“写入系统日历”并授权，或事件已不存在。`
   - 不再执行后续跳转
4. 删除成功后显示 Snackbar：
   - 普通事件：`事件已删除`
   - 重复事件：`已仅删除当前这一次，未来重复实例保留`
5. Snackbar 带 `撤销` 按钮，并启用了 `withDismissAction = true`（点击时会把“事件已删除/未删除”的最终结果回传给 `SavedStateHandle`，供返回后页面刷新）

### 11.9 撤销逻辑

如果用户点击 `撤销`：

- 调用 `calendarRepository.restoreEvent(current)`
- 页面内的 `event` 恢复为原事件

如果用户没有点撤销，而是让 Snackbar 消失：

- 执行 `onBack()`
- 返回上一页

### 11.10 为什么 `restoreEvent()` 必须特别注意

因为删除后恢复时，会拿着原来的 `event.id` 再保存一次。

如果 DAO 的 `upsertFull()` 在“`id != 0` 但数据库里该行已不存在”时只执行 `update`，那恢复会失败。

当前仓库已经修正为：

- 如果 `id == 0` -> 插入
- 如果 `id != 0` 但数据库里找不到 -> 也插入
- 否则才更新

复刻时这一点必须保留，否则删除撤销功能是假的。

---

## 12. 编辑页：这是当前项目里交互最密集的页面之一

`EditEventScreen` 同样没有独立 ViewModel，主要由页面本地状态驱动。

### 12.1 页面打开时的数据加载

在 `LaunchedEffect(eventId)` 中：

- `initialEvent = getEvent(eventId)`
- `historyEvents = getAllEvents().filter { it.id != eventId }`
- `loaded = true`

这里的 `historyEvents` 用于后续“历史事件联想”。

### 12.2 新建页的默认日期与时间

先确定 `baseDate`：

- 优先用传入的 `selectedDate`
- 否则用 `initialEvent.start.toLocalDate()`
- 否则用 `LocalDate.now()`

然后构造 `draft`：

#### 如果是新建，且 `baseDate == 今天`

- 当前时间向上取整到最近 30 分钟
- 作为开始时间
- 结束时间 = 开始时间 + 1 小时

#### 如果是新建，且不是今天

- 默认 `09:00 - 10:00`

### 12.3 表单字段

页面当前维护这些状态：

- `title`
- `description`
- `location`
- `startDateText`
- `startTimeText`
- `endDateText`
- `endTimeText`
- `allDay`
- `kind`
- `repeatRule`
- `reminderMinutes`
- `colorText`
- `warning`
- `error`
- `autoAdjustedAllDay`
- `showDiscardSheet`

### 12.4 未授权系统事件的拦截逻辑

如果打开的是未获写权限的系统或第三方日历事件：

- 页面主体不显示表单
- 只显示一张提示卡：`系统事件只读`
- 下方只给一个按钮：`返回详情`

写入权限已授予时，系统和第三方日历事件进入正常编辑表单，并通过 `systemEventId` 更新提供方。

因此未授权复刻时：

- 系统事件不是“字段禁用但仍显示表单”
- 而是直接切到只读说明界面

### 12.5 顶部栏行为

顶部栏：

- 左侧：返回
- 右侧：保存（只在非只读事件时显示）

点击返回：

- 如果表单已脏，打开放弃确认弹层
- 否则直接返回

### 12.6 表单是否“脏”的判定方式

当前不是逐字段 boolean 比较，而是做快照字符串：

- 把所有关键字段 `joinToString("|")`
- 当前快照与初始快照不同，则视为脏

### 12.7 模板区的真实逻辑

模板有四个，标题为中文，预设为：`普通事件` / `全天事件` / `生日` / `纪念日`。

点击模板后的效果：

#### 生日

- `kind = BIRTHDAY`
- `repeatRule = YEARLY`
- `allDay = true`

#### 纪念日

- `kind = ANNIVERSARY`
- `repeatRule = YEARLY`

#### 全天事件

- 只打开 `allDay` 开关（kind 保持当前值）

#### 普通事件

- 只改 `kind = NORMAL`

> `HOLIDAY` 类型仍然保留在类型下拉框中可选，但不再作为模板出现。

### 12.8 跨天时自动取消全天

页面有一段 `LaunchedEffect(startDateText, endDateText, allDay)`。

逻辑：

- 如果 `allDay = true`，但开始日期和结束日期不同
- 自动把 `allDay` 改成 `false`
- 并把 `autoAdjustedAllDay = true`

视觉效果：

- 页面会显示提示卡：`全天已自动取消`

### 12.9 历史事件联想的真实行为

当标题输入后：

1. 从 `historyEvents` 中筛选 `title.contains(query, ignoreCase = true)`
2. 按标题去重后全部展示（不限制条数）
3. 渲染为按钮列表

点击某条历史联想：

- 用当前编辑日期作为目标日期
- 保留原事件的开始时刻和时长
- 把标题、备注、地点、类型、重复、提醒、颜色一起带入

这是当前页面减少重复录入的重要体验点，复刻时不要省略。

### 12.10 日期 / 时间输入控件的真实形式

当前 Android 版使用：

- `DatePickerDialog`
- `TimePickerDialog`

不是网页原型里的 `datetime-local`。

也就是说，复刻时要实现：

- 点击按钮打开日期选择器 / 时间选择器
- 选完后更新文本
- 文本再参与后续解析与校验

### 12.11 保存时的真实校验顺序

顶部保存按钮和底部保存按钮本质执行的是同一套逻辑，顺序如下：

1. 解析开始日期时间
   - 失败则 `error = "请输入合法的开始时间"`
2. 解析结束日期时间
   - 失败则 `error = "请输入合法的结束时间"`
3. 标题去空格后判空
   - 为空则 `error = "标题必填"`
4. 判断结束是否晚于开始
   - 否则 `error = "结束时间必须晚于开始时间"`
5. 解析提醒分钟数
   - 非法则视为空提醒
6. 计算提醒时间是否已经过去
   - 如果过去，则 `warning = "提醒时间已过，保存后不会触发本次提醒。"`
7. 计算 `effectiveAllDay`
   - 只有 `allDay = true` 且开始/结束同一天时，最终才保存为全天
8. 构造事件对象并保存
9. 保存成功后跳转完成

### 12.12 保存时事件对象如何构造

无论新建还是编辑，最终都会构造：

- `sourceType = LOCAL`
- `readOnly = false`
- `reminderMinutesBefore = listOf(reminder)` 或空列表
- `updatedAtEpochMillis = System.currentTimeMillis()`

如果是编辑：

- 保留原 `id`

如果是新建：

- `id = 0`，让数据库自增

### 12.13 放弃编辑弹层

当表单脏并返回时，弹层文案是：

- 标题：`放弃本次编辑？`
- 原因：`你有尚未保存的修改，离开后将不会保留。`
- 按钮：`放弃更改` / `继续编辑`

点击 `放弃更改`：

- 执行 `onBack()`

---

## 13. Repository：要按当前“真实数据闭环”来复刻，不要只写空接口

### 13.1 `eventsFlow`

当前首页和 Agenda 都依赖这个 Flow。

真实含义：

- 订阅数据库里的全部事件（含本地和系统缓存）
- 再统一转成 `CalendarEvent`

### 13.2 首次种子数据 `seedIfEmpty()`

如果数据库为空，当前项目会插入几条示例事件：

1. `产品评审`
   - 当天 10:30 - 12:00
   - 本地事件
   - 提前 15 分钟提醒
2. `五一假期`
   - 2026-05-01 到 2026-05-03 23:59
   - 系统导入风格只读事件
   - 年重复
3. `跨天发布值守`
   - 2026-05-04 20:00 到 2026-05-05 09:00
   - 用于演示跨天事件
4. `妈妈生日`
   - 2026-05-10 全天
   - 年重复

种子完成后还会：

- 自动确保节假日样例数据入库

### 13.3 保存事件 `saveEvent()` 的真实闭环

保存时的真实步骤：

1. 读设置，计算 `canWriteSystemCalendar = writeSystemCalendarEnabled && hasWritePermission()`
2. 做系统日历写入同步，得到 `synchronizedEvent`：
   - 导入事件且无写权限 -> 直接返回原 `event.id`（不写库、不排提醒、不刷 Widget）
   - 导入事件且有写权限 -> 写入系统日历，成功则 `copy(systemEventId = 新 provider id, readOnly = false)`，失败同样直接返回
   - 本地事件且有写权限 -> 写入系统日历，拿到 provider id 则存入 `systemEventId`
   - 其他情况 -> 事件原样
3. 如果是编辑（`id != 0`），先读出旧提醒分钟数集合
4. 转成 `EventEntity`，调用 `upsertFull()`（主事件 + 提醒/排除日期从表全量重建）
5. 先取消“旧提醒 ∪ 新提醒”集合里已排定的闹钟（去重）
6. 条件性调度提醒：只有 `sourceType == LOCAL && !readOnly && settings.notificationsEnabled` 同时成立才调用 `scheduleEvent(event.copy(id = eventId))`
7. 调用 `CalendarWidgetProvider.requestUpdate(context)`
8. 返回 `eventId`

复刻时少掉任何一步，最终行为都会和当前项目不同。

### 13.4 删除整条事件 `deleteEvent()`

前置条件：

- 如果是系统导入事件（`sourceType.isCalendarImport()`）但应用没有系统日历写权限，直接返回 `null`，不做任何删除

真实步骤：

1. 先把当前事件快照查出来（用于撤销）
2. 删除提醒关系
3. 删除排除日期关系
4. 删除主事件
5. 若为可写的本地事件，同时删除对应系统日历提供方事件（若曾写入）
6. 取消提醒
7. 刷新 Widget
8. 返回删除前快照；前置条件不满足时返回 `null`

> 详情页收到 `null` 时会提示“无法删除该事件：系统日历事件需要先开启“写入系统日历”并授权，或事件已不存在。”

### 13.5 删除重复事件的某一次 `deleteOccurrence()`

真实步骤：

1. 读取当前 `EventEntity`
2. 读取当前提醒和排除日期
3. 转为领域模型 `domain`
4. 如果 `repeatRule == NONE` 或 `readOnly == true`：
   - 回退为整条删除 / 忽略
5. 把 `occurrenceDate` 加入排除集合
6. 调用 `upsertFull()` 回写主事件 + 原提醒 + 新排除集合
7. 刷新 Widget
8. 返回更新后的事件快照

这个机制就是当前“仅删除当前实例”的根本来源。

### 13.6 恢复删除 `restoreEvent()`

当前实现：

- 若事件是系统导入事件，先转换为本地可编辑事件（清空 `systemEventId`、`readOnly = false`）
- 然后直接再次 `saveEvent(event)`

所以只要 `saveEvent()` 和 DAO 正确，删除撤销就能工作。

### 13.7 系统日历同步 `syncSystemEvents()`

真实逻辑：

1. 如果设置里没打开系统日历读取，直接返回
2. 调 `systemCalendarDataSource.loadEvents(start, end)` 读取范围内系统事件
3. 收集 `locallyManagedSystemIds` = 所有本地事件（`LOCAL`）非空的 `systemEventId` 集合（即本地事件写出的镜像 id）
4. 计算 `writable = writeSystemCalendarEnabled && hasWritePermission()`
5. 调 `replaceSystemEventsInRange()` 把范围内的导入缓存替换为本次读取结果：
   - 过滤掉 `systemEventId` 在 `locallyManagedSystemIds` 中的事件，避免本地事件写出的镜像被当作外部导入重复出现
   - 颜色覆盖：第三方导入用 `thirdPartyCalendarColorArgb`，系统导入用 `systemCalendarColorArgb`
   - `readOnly = !writable`
6. 如果 `notifyWidgets` 为 true，刷新 Widget

注意：

- 当前不是做增量 diff
- 而是“范围内替换 + 排除本地写出的镜像 + 颜色覆盖”

### 13.8 节假日缓存 `getHolidayInfo()`

每次查询前先 `ensureHolidaySeeded()`：

- 如果 `holiday_info` 里已有数据，则直接查范围
- 如果没有，则从资产文件导入

### 13.9 Widget 配置保存

调用 `upsertWidgetConfig()` 时：

- 保存 `widget_configs`
- 立刻请求刷新全部 Widget

---

## 14. 数据库：不仅要有表，还要按当前关系型结构做

### 14.1 `events`

当前 `EventEntity` 包含：

- `id`
- `title`
- `description`
- `location`
- `startIso`
- `endIso`
- `allDay`
- `colorArgb`
- `kind`
- `repeatRule`
- `sourceType`
- `readOnly`
- `systemEventId`
- `createdAtEpochMillis`
- `updatedAtEpochMillis`

索引：

- `startIso`
- `endIso`
- `sourceType`
- `systemEventId`

### 14.2 `event_reminders`

字段：

- `id`
- `eventId`
- `minutesBefore`
- `method`

### 14.3 `event_excluded_dates`

字段：

- `id`
- `eventId`
- `dateIso`

并且 `(eventId, dateIso)` 唯一。

### 14.4 `holiday_info`

字段：

- `dateIso`
- `lunarText`
- `festivalText`（兼容字段，等于传统节日或公历节日的优先级最高者）
- `traditionalFestivalText`（传统节日主显示值）
- `gregorianFestivalText`（公历节日主显示值）
- `solarTermText`
- `holidayType`
- `holidayLabel`
- `holidayName`
- `workdayOverride`
- `source`

### 14.5 `widget_configs`

字段：

- `widgetId`
- `viewMode`
- `sizePreset`
- `transparency`
- `showLunar`
- `showHoliday`
- `showWeekNumber`
- `clickBehavior`
- `targetDateIso`
- `accentColorArgb`
- `fontScale`（正文字号缩放）
- `dateFontScale`（日期字号缩放）
- `updatedAtEpochMillis`

### 14.6 DAO 中最重要的方法：`upsertFull()`

当前关键逻辑是：

1. 如果 `event.id == 0` -> 插入
2. 如果 `event.id != 0` 但数据库里不存在这条 -> 也插入
3. 否则更新
4. 然后总是删掉旧提醒和旧排除日期
5. 再插入新的提醒和新的排除日期

你可以把它理解成：

- 事件主表是一条主记录
- 提醒和排除日期是“全量重建”的从表

---

## 15. 系统日历：读取缓存与可选读写同步

### 15.1 权限判断

`SystemCalendarDataSource.hasReadPermission()` 使用：

- `ContextCompat.checkSelfPermission(READ_CALENDAR)`

写入同时使用：

- `ContextCompat.checkSelfPermission(WRITE_CALENDAR)`

### 15.2 查询方式

当前查询的是：

- `CalendarContract.Instances`

并按以下范围生成 URI：

- `start.atStartOfDay()`
- `end.plusDays(1).atStartOfDay()`

### 15.3 字段映射逻辑

从系统读取：

- `EVENT_ID`
- `TITLE`
- `BEGIN`
- `END`
- `ALL_DAY`
- `EVENT_COLOR`
- `EVENT_LOCATION`
- `DESCRIPTION`
- `CALENDAR_ID`，并由日历账户类型区分系统原生与第三方来源

映射规则：

- 标题为空时用 `未命名事件`
- 全天事件的开始规范化到当天 `00:00`
- 全天事件的结束规范化到当天 `23:59`
- 导入事件按来源使用设置页中的系统日历 / 第三方日历默认颜色
- `kind` 固定 `NORMAL`
- `repeatRule` 当前固定 `NONE`
- `sourceType = SYSTEM_IMPORTED` 或 `THIRD_PARTY_IMPORTED`
- 未获写权限时 `readOnly = true`；获授权后可编辑、删除
- `systemEventId = 原系统 EVENT_ID`

### 15.4 缓存 ID 与提供方 ID

系统导入实例使用稳定负数 Room ID（结合 `EVENT_ID` 与实例开始时间），真实提供方 ID 存放在 `systemEventId`。这样本地正数 ID 永远不会被系统导入覆盖，重复实例也可独立展示。

当写入开关开启时，本地事件会保存自己的 `systemEventId`，后续修改和删除使用该提供方 ID；同步导入时会排除这些已由本地管理的事件，避免重复显示。

---

## 16. 节假日数据：要按当前 JSON 解析与落表逻辑复刻

### 16.1 当前资产文件

- `app/src/main/assets/calendar_data_sample.json`

### 16.2 解析流程

`CalendarDataAssetProvider` 负责：

1. 读取 JSON 文本
2. 解析顶层 `version / generatedAt / range / days / displayPriority / notes`
3. 逐个把 `days[]` 解析成 `HolidayDayDto`
4. 再映射成 `HolidayInfoEntity`

### 16.3 节日文本如何选主显示值

当前映射到数据库时：

- 传统节日（`type` 含 `traditional`）按 priority 排序取第一个存入 `traditionalFestivalText`
- 其余（公历节日）按 priority 排序取第一个存入 `gregorianFestivalText`
- `festivalText` 作为兼容字段，等于传统节日或公历节日的优先级最高者

也就是说：

- 多个节日时，priority 越小越优先显示
- 传统节日与公历节日分开存储，UI 才能按“传统 > 公历”的优先级展示

### 16.4 `holiday.type` 到本地枚举的转换规则

- `holiday` -> `HolidayType.HOLIDAY`
- `workday` -> `HolidayType.WORKDAY`
- 其他 -> `HolidayType.NONE`

### 16.5 UI 最终使用哪几个字段

当前首页 / 周视图 / 日视图主要用：

- `lunarText`
- `holidayType` / `holidayName`（放假/调休优先展示假期名称）
- `traditionalFestivalText`（传统节日）
- `gregorianFestivalText`（公历节日）
- `solarTermText`
- `holidayLabel`
- `workdayOverride`

复刻时不必把 DTO 设计得更复杂，按当前字段闭环即可。

---

## 17. 提醒与通知：要按当前基础能力复刻，不要过度设计

### 17.1 通知渠道

必须创建：

- `calendar_reminder_channel`

显示名：

- `日程提醒`

重要性：

- `IMPORTANCE_HIGH`

### 17.2 保存事件后如何调度提醒

当前 `ReminderScheduler.scheduleEvent(event)` 的逻辑：

1. 如果 `reminderMinutesBefore` 为空，直接返回
2. 遍历每个提醒分钟数
3. 计算 `trigger = event.start.minusMinutes(minutes)`
4. 如果触发时间已经过去，则跳过这一条提醒
5. 构造 `AlarmReceiver` 的广播 PendingIntent
6. 调 `alarmManager.setAndAllowWhileIdle(...)`

### 17.3 删除事件后如何取消提醒

调用 `cancelForEvent(eventId, reminderMinutes)`：

- 用相同 requestCode 重新构造 PendingIntent
- 再 `alarmManager.cancel(...)`

### 17.4 通知点击后的跳转

通知点击后会打开：

- `event/detail/{event.id}?occurrenceDate={event.start.toLocalDate()}`

也就是说当前通知直接打开事件详情页。

`AlarmReceiver` 收到广播后的真实检查：

1. `notificationsEnabled` 开关必须开启
2. 系统通知权限（Android 13+ `POST_NOTIFICATIONS`）必须已授予
3. 事件必须存在且为本地可编辑事件（`LOCAL && canEdit`）

任一不满足则直接返回，不弹通知。

### 17.5 开机重建提醒

`BootCompletedReceiver` 的逻辑：

1. 拿到 `AppContainer.instance`
2. 检查 `notificationsEnabled` 开关，关闭则直接返回
3. 检查系统通知权限（Android 13+），未授予则直接返回
4. 遍历 `getAllEvents()`
5. 只对本地可编辑事件（`LOCAL && canEdit`）再次 `scheduleEvent(event)`

---

## 18. Widget：这是当前项目里第二复杂的系统能力

### 18.1 当前只有一个 Widget Provider

- `CalendarWidgetProvider`

对应配置：

- `res/xml/calendar_widget_info.xml`

特点：

- `updatePeriodMillis = 0`，不依赖系统定时轮询
- 通过应用主动广播触发刷新
- 支持水平 + 垂直调整大小
- 配置页为 `WidgetConfigActivity`

### 18.2 Provider 会响应哪些 action

除了系统的 `APPWIDGET_UPDATE`，当前还定义了：

- `ACTION_REFRESH`
- `ACTION_PREVIOUS_MONTH`
- `ACTION_NEXT_MONTH`
- `ACTION_TODAY`

### 18.3 Provider 收到刷新广播后的逻辑

当收到 `ACTION_REFRESH`：

1. 取出所有当前 Widget id
2. 对每个 id 调 `buildRemoteViews(context, app, widgetId)`
3. 更新对应 Widget

### 18.4 月份切换按钮的真实行为

当收到：

- `ACTION_PREVIOUS_MONTH`
- `ACTION_NEXT_MONTH`
- `ACTION_TODAY`

会这样做：

1. 读当前这个 widgetId 的配置
2. 取 `targetDate`；没有则用今天
3. 根据 action 算新的 `targetDate`
   - 上一月：`minusMonths(1).withDayOfMonth(1)`
   - 下一月：`plusMonths(1).withDayOfMonth(1)`
   - 今天：`LocalDate.now().withDayOfMonth(1)`
4. 把新配置保存回数据库
5. 保存时会触发 Widget 刷新

### 18.5 `buildRemoteViews()` 的分支逻辑

先做两件事：

1. 读取当前 `widgetId` 的配置，没有则用默认配置
2. 若设置中开启了系统日历读取，先调 `syncSystemEvents()` 把系统事件同步进缓存
3. 读取全部事件列表

然后根据 `config.viewMode` 分支：

- `MONTH` -> `buildMonthRemoteViews(...)`
- 其他 -> `buildListRemoteViews(...)`

也就是说当前：

- 月视图单独走位图布局
- 周 / 日视图都走紧凑列表布局

### 18.6 周 / 日 Widget 列表布局的真实行为

布局文件：`widget_calendar.xml`

包含：

- 标题
- 副标题
- 最多 3 条事件文本

具体逻辑：

1. 用 `expandEventsForRange(allEvents, focusDate, focusDate).take(3)` 取当天最多 3 条 occurrence
2. 标题：
   - 周视图：`{月}月 第{日}日周视图`
   - 日视图：`{月}月{日}日`
3. 副标题根据点击行为变化
4. 根布局点击：
   - `TODAY` -> 打开今天首页
   - `SPECIFIC_DATE` -> 打开指定日期首页
   - 其他 -> 打开首页
5. 每条事件文本点击：
   - 打开事件详情页

如果某一条事件不存在：

- 对应 `TextView` 设为 `GONE`

### 18.7 月 Widget 的真实结构

布局文件：`widget_calendar_month.xml`

顶部一排：

- 今天按钮（居左）
- 上一月箭头
- 居中年月标题
- 下一月箭头
- 设置按钮（居右）

下方仅保留月历位图 `ImageView`，没有副标题；位图横条紧随日期信息，使用 Widget 独立正文/日期字号和无衬线常规字重。

### 18.8 月 Widget 位图如何生成

`renderMonthBitmap()` 的核心步骤：

1. 按真实 Widget 尺寸决定 Bitmap 尺寸：
   - 优先从 `AppWidgetManager.getAppWidgetOptions(widgetId)` 拿真实像素尺寸动态计算
   - 拿不到真实尺寸时（如 `widget/config/0` 预览），才回退到 `sizePreset` 映射的预设尺寸
2. 计算：
   - 总宽高
   - 单元格宽高
   - header 高度
3. 画星期标题
4. 对每周：
   - 画日期格边框
   - 今天画特殊底色
   - 画公历日期
   - 按设置决定画节日 / 农历摘要
   - 画 `+N`
5. 调 `buildWeekBandLayout()` 算连续条带
6. 将可见条带按 lane 画成横条

当前版本额外有一个明确要求：

- 日期格外框不再做内缩留白
- 也就是说每个 cell 的 `RectF` 直接贴着网格边界绘制
- 连续条带也不再在左右两端额外留出缝隙

最终效果是：

- 月 Widget 不再看到方格之间明显的空隙
- 更像一整块连续日历板，而不是一堆分离卡片

### 18.9 Widget 的透明度语义如何落地

当前实现：

- `transparency` 取值 0~100
- 转成背景 alpha：`255 * (1 - transparency / 100)`
- 再用这个 alpha 与 `accentColorArgb` 合成背景色
- alpha 的最小值允许到 `0`

所以语义确实是：

- `0` 最不透明
- `100` 最透明，并且背景可以完全透明

### 18.10 Widget 配置页 `WidgetConfigScreen` 的真实行为

页面打开时：

- 如果数据库里已有该 widgetId 的配置，就加载它
- 没有则构造默认配置：
  - `viewMode = MONTH`
  - `sizePreset = 4x4`
  - `transparency = 24`
  - `showLunar = true`
  - `showHoliday = true`
  - `showWeekNumber = true`
  - `clickBehavior = HOME`
  - `targetDate = LocalDate.now()`
  - `accentColorArgb = 默认紫色`

页面字段：

- 视图模式
- 尺寸预设
- 透明度 Slider
- 显示农历
- 显示节假日
- 显示周号
- 点击行为
- 指定日期（仅指定日期时显示）
- 强调色

透明度当前不是文本输入框，而是：

- 一行标题：`透明度：xx%`
- 下方一个 `Slider`
- 再显示说明文案：`0% = 最不透明，100% = 完全透明。`

点击“保存配置”：

1. 组装新的 `WidgetInstanceConfig`
2. `Slider` 产生 `Float`，保存前转成 `Int`
3. 透明度会再 `coerceIn(0, 100)`
4. 颜色字符串解析失败则回退当前颜色
5. 保存到数据库
6. 刷新 Widget
7. `WidgetConfigActivity` 设置 `RESULT_OK`
8. 关闭配置页

### 18.11 Widget 删除时要做什么

当用户把 Widget 从桌面移除：

- `onDeleted()` 会把对应 `widgetId` 的配置删掉

---

## 19. 算法：不是抽象建议，而是当前实现细节

### 19.1 月历网格 `buildMonthGrid()`

输入：

- 某个月份中的任意 `LocalDate`
- 周起始日

步骤：

1. 取该月第一天 `firstDay`
2. 计算这一天相对于周起始日的偏移 `weekOffset`
3. 计算网格起点 `gridStart = firstDay - offset`
4. 生成 6 周 * 7 天，共 42 格

输出一定是：

- 6 行
- 每行 7 天

### 19.2 周起始日偏移 `weekOffset()`

- 如果周一开头：`dayOfWeek - 1`
- 如果周日开头：`dayOfWeek % 7`

### 19.3 重复事件展开 `expandEventsForRange()`

#### 非重复事件

- 如果开始日期落在范围内，或事件本身与范围有交叉，就加入结果

#### 重复事件

当前支持：

- 每天
- 每周
- 每月
- 每年

真实展开方式：

1. 从基准开始日期 `cursor = event.start.toLocalDate()` 开始
2. 循环直到 `cursor > end + 1 天`
3. 对每个 cursor 算 occurrence 的开始和结束
4. 如果该 occurrence 与查询范围有交集，且 `cursor` 不在 `excludedDates` 中，则加入结果
5. `cursor = nextOccurrenceDate(cursor, repeatRule)`
6. 为防止死循环，如果超过 `end + 5 年` 直接 break

### 19.4 occurrence 的时间如何计算

#### `occurrenceStart()`

- 全天事件：当天 `00:00`
- 非全天：把原事件的时分秒纳秒平移到 occurrence 日期上

#### `occurrenceEnd()`

- 全天事件：当天 `23:59`
- 非全天：`occurrenceStart + 原事件时长`

### 19.5 日视图重叠排布 `placeOverlappingEvents()`

步骤：

1. 按开始时间排序
2. 维护一个 `activeLanes`，表示每个 lane 当前最晚结束时间
3. 找到第一个 `laneEnd <= instance.start` 的 lane
4. 找到就复用，找不到就新开一个 lane
5. 最终为每个实例输出 `TimelinePlacement(instance, laneIndex)`

### 19.6 按日期聚合 `mapInstancesByDate()`

步骤：

1. 对每条事件实例，算它在查询范围内可见的起止日期
2. 逐天把它塞到 map 里
3. 每天内部排序规则：
   - 全天优先
   - 时长更长优先
   - 更早开始优先
   - id 小的优先

这保证了月视图中跨天/全天/长事件能更稳定地排在上方。

### 19.7 周条带布局 `buildWeekBandLayout()`

这是月视图 / 周视图连续条带的共同核心。

核心排序规则：

- 时长更长的事件先排
- 再按开始时间
- 再按 id

核心 lane 分配规则：

- 同一个 lane 中，若 `[startIndex..endIndex]` 区间没有被占用，则放入该 lane
- 否则找下一个 lane
- 仍找不到就新增 lane

最终输出：

- `visibleSegments`
- `overflowCountByDate`

---

## 20. 当前实现与旧草案的差异：复刻时必须跟当前走

以下几点是最容易“被文档误导后复刻错”的地方：

1. **没有 Hilt**，用 `AppContainer`
2. **系统日历写入可选**，必须在权限说明和 `WRITE_CALENDAR` 授权后才开启
3. **详情页删除后支持撤销**
4. **重复事件固定只删除当前实例**
5. **删除第一条重复 occurrence 也不能删整条事件**
6. **首页 currentMonth 由 selectedDate 推导**，不是独立状态
7. **首页切到日视图后，下方仍保留“当日日程区”**
8. **Agenda 页面本地输入状态与 ViewModel 过滤状态并存**
9. **Widget 周 / 日当前是紧凑列表，不是复杂周网格**
10. **设置页的写入系统日历是实际功能开关**，同时支持系统与第三方日历来源默认色

---

## 21. 推荐复刻顺序：按真实依赖关系来，少返工

### 第 1 步：搭工程与基础依赖

- Gradle
- Compose
- Room
- DataStore
- Navigation
- desugar
- 测试依赖

### 第 2 步：搭应用入口

- `CalendarApp`
- `AppContainer`
- `MainActivity`
- 主题

### 第 3 步：搭数据模型与 Room

- `Models.kt`
- `CalendarDatabase.kt`
- DAO + Entity + converters

### 第 4 步：搭 Repository 与 Settings

- `AppSettingsRepository`
- `CalendarRepository`
- 节假日资产解析
- 系统日历数据源

### 第 5 步：先写算法，再写 UI

- 月历网格
- 周范围
- 重复展开
- 条带布局
- 时间轴重叠排布

### 第 6 步：实现首页

- `HomeViewModel`
- `HomeScreen`
- `MonthGrid`
- `WeekStrip`
- `DayTimeline`

### 第 7 步：实现 Agenda / Settings

这两个页面依赖较清晰，适合在首页之后补齐。

### 第 8 步：实现详情 / 编辑

- 详情页 occurrence 逻辑
- 删除撤销
- 编辑页脏状态与模板逻辑

### 第 9 步：实现提醒通知

- 渠道
- Receiver
- 调度与取消
- 开机恢复

### 第 10 步：实现 Widget

- 配置页
- Provider
- RemoteViews
- Bitmap 月视图
- 点击深链

### 第 11 步：补测试与 README

---

## 22. 最低测试要求：要验证“当前项目的关键逻辑”

至少应覆盖：

1. 月历网格始终 6x7
2. 周起始日切换正确
3. 重复事件排除日期生效
4. 重叠事件会被分到不同 lane
5. 跨天事件按天映射正确
6. 周条带连续显示与溢出计数正确

当前仓库里已经有 `CalendarAlgorithmsTest.kt`，其测试主题包括：

- `buildMonthGrid_containsSixWeeksAndSevenDaysEach`
- `weekDays_respectsSundayStart`
- `expandEventsForRange_skipsExcludedRepeatOccurrence`
- `placeOverlappingEvents_assignsDifferentLanes`
- `mapInstancesByDate_includesEveryCoveredDateForCrossDayEvents`
- `buildWeekBandLayout_createsContinuousSegmentAndOverflowCounts`

如果你要完全复刻当前项目，建议把这些测试也一并复刻。

---

## 23. 构建验证：复刻完后必须跑

当前已验证命令：

```powershell
$env:JAVA_HOME='C:\Program Files\Java\21.0.7'
$env:Path="$env:JAVA_HOME\bin;$env:Path"
Set-Location 'D:\Code\Android\MyCalendar'
.\gradlew.bat assembleDebug testDebugUnitTest --no-daemon
```

复刻完成后的最低验收标准：

- `assembleDebug` 通过
- `testDebugUnitTest` 通过
- 首页、Agenda、设置、详情、编辑、Widget 配置能实际打开
- 删除重复事件后，其他 occurrence 仍保留
- 删除后撤销可恢复
- 设置项修改后首页实时变化
- Widget 能保存配置并刷新

---

## 24. 给 AI / 新开发者的复刻提示词（升级版）

如果未来删除 `sample` 后，需要让 AI 按当前项目完整复刻，请直接使用这版提示：

```text
请严格按照当前仓库的真实实现复刻 Android 项目 MyCalendar。
唯一需求来源为：
1. README.md
2. PROJECT_SPEC.md
3. PROJECT_REBUILD_GUIDE.md

目标不是实现一个“类似日历 app”，而是复刻当前仓库已有行为，包括页面结构、交互、状态流、数据处理、算法和 Widget 行为。

硬要求：
- 包名 cn.sleepystar.mycalendar
- Kotlin + Jetpack Compose + Material 3
- MVVM + Repository
- Room + DataStore
- Navigation Compose
- 手动 AppContainer，不使用 Hilt
- 系统日历只读
- 重复事件仅删除当前实例，使用 event_excluded_dates / excludedDates 实现
- 详情页删除后支持撤销
- 首页 currentMonth 由 selectedDate 推导
- 首页支持月/周/日视图、滑动切换周期、跳转月份
- Agenda 支持搜索、日期范围、来源、类型、颜色筛选和重置筛选
- 设置页支持权限说明弹层和即时联动
- Widget 支持月/周/日、尺寸预设、透明度、首页/今天/指定日期/事件详情点击
- 节假日数据按统一 JSON 契约导入本地缓存
- 最终必须通过 assembleDebug 和 testDebugUnitTest

实现时不要只写“支持 xxx”，必须按文档中的真实交互复刻：
- 某个按钮点下去后弹什么
- 状态怎么变
- Repository 怎么处理数据
- 删除后如何撤销
- Widget 如何刷新
```

---

## 25. 删除 `sample` 后的最终文档入口

如果未来删除 `app/sample`，根目录保留以下 3 份即可：

- `README.md`
  - 项目概览
  - 当前完成项
  - 使用说明
- `PROJECT_SPEC.md`
  - 产品规则、页面边界、业务策略
- `PROJECT_REBUILD_GUIDE.md`
  - 逐步复刻指南、真实逻辑、数据流和交互细节

这三份文档组合起来，已经足以替代原 `sample` 在“理解项目”和“完整复刻项目”上的作用。
