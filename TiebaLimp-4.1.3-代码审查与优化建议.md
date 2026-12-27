# TiebaLimp 4.1.3 全量代码审查与优化建议

> **审查基准**：`master` 分支 `4842446e`（`versionName = 4.1.3`，`versionCode = 410300`）  
> **审查方法**：基于 `agent-skills`（`code-review-and-quality` 五维审查、`security-and-hardening` STRIDE + OWASP Mobile、`performance-optimization`、`frontend-ui-engineering`、`test-driven-development`、`ci-cd-and-automation`、`documentation-and-adrs`）与 5 路 Gemini Swarm 并行协同审查（`arch-reviewer`、`ui-reviewer`、`sec-auditor`、`perf-build-auditor`、`test-verifier`），核心高危项均已由协调者对照磁盘源码二次核验，并结合 Windows 本地 Gradle 全套构建、单测、Lint 与 Release 打包实测。  
> **报告日期**：2026-12-27

---

## 1. 总体结论与本地构建实测

相比 4.1.0 审查快照，TiebaLimp 4.1.3 完成了从 Phase 1 到 Phase 6 的全栈现代化升级与体积/性能专项优化（Gradle 9.8.1 / AGP 9.5.0 / Kotlin 2.3.20 / KSP2 / Compose BOM 2026.12.00 / Material 3 / Room 2.8.5 / kotlinx.serialization 1.12.0 / OkHttp 5.5.1 / Retrofit 3.0.0 / Sketch 4.7.0 / ZoomImage 1.7.0 / Wire `android = false` / WebP 资源瘦身），并彻底解决了 4.1.0 报告中的绝大多数历史问题（含 5/6 项 Critical、`MixedTiebaApiImpl` 拆分、单文件全部收敛至 800 LOC 以内、Release APK 压缩至单 DEX `6.27 MiB`、419/419 具名可重组 Composable 全部 skippable）。

然而，**在 Phase 5a（LitePal → Room）、Phase 5b（Gson → kotlinx.serialization）、Phase 6（M2 → M3）与 `4842446e`（R8/资源裁剪）落地后，当前主干引入或遗留了若干高杠杆隐患**：

- **Critical（3 项，发版前必须阻塞修复）**：LitePal v41 → Room v1 升级静默清空全部 9 张用户数据表；`Account.toEncryptedCopy()` 丢失主键 `id` 导致 Room `@Update` 恒更新 0 行；剪贴板 `/p/` URL 未过滤非数字触发主线程 `NumberFormatException` 崩溃。
- **High（14 项，需优先排期修复）**：涵盖 `:oksign` 跨进程写 DataStore、`FlowCallAdapter` 缺少 `call.clone()`、`OKSignService` 单吧失败提前卸除 FGS 与成功通知覆写、`BaseViewModel` 事件流背压阻塞、`WebResourceInterceptor` 跨站 Cookie 与明文盘缓存、CI PR 阶段提前解码 Release Keystore 及无作用域 JitPack/Aliyun 仓库、R8 优化资源裁剪缺少 `keep.xml` 与未保留反射、主线程 Room/Keystore/WebView 预热、内存与双 ExoPlayer、图库选择器单例进程死亡丢状态、`ThreadInfo` 全量 Proto 塞入导航路由、M3 暗色/OLED Token 塌陷与对比度不达标、自定义 Serializer 丢字段以及关键测试盲区。
- **Medium / Low / Optional**：详见第 4、5 节及第 7 节分阶段修复路线。

### 1.1 本地构建、测试与 Lint 实测（`4842446e`）

| 序号 | 执行命令（`--console=plain`） | 退出码 | 耗时 | 实测结论与精确指标 |
| :---: | :--- | :---: | ---: | :--- |
| 1a | `.\gradlew.bat testDebugUnitTest` | `0` | `67.24s` | `UP-TO-DATE`（36/36 任务命中缓存） |
| 1b | `.\gradlew.bat testDebugUnitTest --rerun` | `0` | `30.59s` | **53 套件、290 测试全绿（290 passed / 0 failed / 0 skipped）**；JUnit 执行 `2.903s`（最慢：`TiebaDnsTest` `0.713s`、`SwrAndOutboxFixesTest` `0.501s`） |
| 2 | `.\gradlew.bat compileDebugAndroidTestKotlin` | `0` | `18.15s` | 编译通过（2 个 `androidTest` 文件，共 6 个 `@Test`） |
| 3 | `.\gradlew.bat lintDebug` | `0` | `16.99s` | **0 Error、45 Warning、2 Hint**；`app/lint-baseline.xml` 当前基线压制 **333 条**（含 1 Error、290 Warning、3 Hint，其中 **39 条已修复但未清理**） |
| 4 | `.\gradlew.bat assembleRelease` | `0` | `124.22s` | `lintVitalRelease` + `minifyReleaseWithR8` + `packageRelease` 全通过 |

### 1.2 Release APK 体积与 Compose 编译器指标（`release-4.1.3(410300).apk`）

- **APK 体积**：`6,572,543` 字节（`6.268 MiB` / `6.573 MB`），单 DEX（`classes.dex` 未压缩 `9.43 MiB` / 压缩 `4.72 MiB`）。
  - 组成（压缩 / 未压缩）：`dex` `4.72 / 9.43 MiB` · `res` `0.75 / 2.58 MiB` · `resources.arsc` `0.47 / 0.47 MiB` · `assets` `0.10 / 0.29 MiB` · `lib` `0.06 / 0.06 MiB` · `META-INF` `787 B`。
- **Compose 编译器指标（`app/build/compose_metrics/app_release-*`）**：
  - 开关：`StrongSkipping = true`、`IntrinsicRemember = true`、`OptimizeNonSkippingGroups = false`。
  - Composable：总计 `2,224`，`restartable = 2,100`，`skippable = 1,487`（其中 **419/419 具名可重组 Composable 100% skippable**，未跳过项为 613 个匿名 lambda）。
  - 类稳定性：总计 `1,524` 类，`1,150` 稳定（`markedStable = 101`，`inferredStable = 1,049`），`368` 不稳定，`6` 不确定。所有 MVI `UiState` 中仅 2 个不稳定：`BlockListUiState`（`List<Block>`）与 `ThreadStoreUiState`（`ThreadStoreInfo` 不稳定）。
- **迁移基线正项核验（确认干净）**：
  - `androidx.compose.material.*`（除 `icons.*`）残留为 `0`；`collectAsState(` 残留为 `0`（全部迁至 `collectAsStateWithLifecycle`）；`ConstraintLayout` / `accompanist` / `matisse` / `subsampling` / `jaredrummler` 库导入为 `0`。
  - `wire { kotlin { android = false } }` **未破坏任何 `Parcelable`/`Bundle` 传参**（全局唯一 `getParcelable` 位于 `BaseComposeActivity.kt:31`，仅承载 `@Parcelize` `PhotoViewData`）。
  - 全仓无超过 1,000 LOC 的单文件（最大：`Swipeable.kt` 796 行、`BlockFilterUtil.kt` 751 行、`WebView.kt` 751 行、`FeedCard.kt` 716 行）。

---

## 2. 4.1.0 历史审查项回归复核

| 4.1.0 编号 | 历史问题摘要 | 4.1.3 状态 | 复核证据与残余说明 |
| :--- | :--- | :---: | :--- |
| **Critical-01** | `OKSigner`/`OKSignService` 双重 `onFinish`、`mSignMax` 失效、重复触发 | **部分修复** | 顶层 `.onEmpty`/`.onCompletion`、`mSignMax` 计数（`OKSigner.kt:105-122`）、单实例 `signJob` 与 `CoroutineExceptionHandler` 已修；但单吧 `.catch` 仍提前卸除 FGS 且 `onFinish` 忽略 `success`（见 **High-03**）。 |
| **Critical-02** | `PbPageRepository` `.first {}` 空作者崩溃 | **已修复** | `PbPageRepository.kt:61-108` 已改为 `user_list.associateBy { it.id }` + 安全回退。 |
| **Critical-03** | `BaseViewModel` 上游异常致状态流永久终止 | **已修复（有隐患）** | `buildSafeUiStateFlow`（`BaseViewModel.kt:32-116`）已增加有界 `retryWhen`；但 `_internalUiEventFlow` 使用 `SUSPEND` 存在背压阻塞风险（见 **High-04**）。 |
| **Critical-04** | `MediaPlaybackCoordinator.releaseAll()` CME | **已修复** | `MediaPlaybackCoordinator.kt:76-85` 已在锁内快照清空、锁外逐一释放。 |
| **Critical-05** | `VideoPlayer` 250ms 周期重建 `ExoPlayer` | **已修复** | `VideoPlayer.kt:67` 已补 `remember(videoPlayerController)`，`DefaultVideoPlayerController.kt:85` 已加 `.distinctUntilChanged()`（仍有其它生命周期问题，见 **High-09**）。 |
| **Critical-06** | `AppMemoryManager` 主线程同步 `TRUNCATE` Checkpoint | **已修复** | `AppMemoryManager.kt:85-90, 155-160` 已改为 `scheduleCheckpoint(0L, TRUNCATE)` 异步调度。 |
| **High-01** | `AccountSecurityUtil` 硬编码回退密钥与明文 `tbs`/`zid`/Outbox | **已修复（引入回归）** | 静态回退密钥已移除、`minSdk = 26`、`encrypt()` fail-closed、`PendingReplyItem.tbs` 标 `@Transient`；但 Phase 5a 迁移后 `AccountExtensions.toEncryptedCopy()` 丢失 `id` 导致更新失效（见 **Critical-02**）。 |
| **High-02** | `WebView` `intent://` 内部重定向与域名子串绕过 | **已修复（有残余）** | `WebViewUtil.kt:16-38, 107-128` 与 `WebViewPage.kt:85` 已做严格域名边界与 `sanitizeExternalIntent`；但 `WebResourceInterceptor` 跨站 Cookie 与多匹配隐式 Intent 仍需加固（见 **High-05**、**Medium-06**）。 |
| **P0-01** | `DataStore` 写取消与 `runBlocking` | **部分修复** | `rememberPreferenceAsMutableState` 已迁至 `dataStoreScope`；`DataStore.kt:152,171,193` 与 `PreferenceSnapshotCoordinator.kt:111` 仍保留 `runBlocking`（见 **High-08**）。 |
| **P0-02** | `HistoryUtil` 乱序写与唯一索引 | **已修复** | `HistoryUtil.kt:71-145` 已串行化（`limitedParallelism(1)`）+ 进度防回退 + Room 唯一索引。 |
| **P0-03** | 回复/认证敏感日志与 `GlobalEvent` 泄露 | **基本修复** | `ReplyViewModel` 敏感日志已清除、`GlobalEvent.kt:86` 仅打 `simpleName`；残留 `Log.w/e` 与 50+ `printStackTrace()` 无脱敏（见 **Medium-04**）。 |
| **P0-04** | 账号凭据被云备份/跨机迁移纳入 | **基本修复** | `backup_descriptor.xml` / `data_extraction_rules.xml` 已排除全部已知敏感库与配置；建议改为白名单 `<include>` 防遗漏（见 **Medium-07**）。 |
| **P1-01 ~ P1-05** | 画廊第 4 次空页、阅读进度追踪、草稿识别、ReDoS 与规则导入事务 | **已修复** | `ThreadGalleryView` 单一 Effect、`ThreadReadingHistoryTracker` 键与退出刷盘、`DraftModel` 严格键集、`BlockFilterUtil` AST + 有界步数/超时、Room 事务导入均已落地（画廊重试按钮仍有二次触发小缺陷，见 **High-11**）。 |
| **4.1.0 架构债** | `MixedTiebaApiImpl` 巨石类、Outbox 持锁 I/O、SWR 配额、`collectPartialAsState` | **已修复** | `MixedTiebaApiImpl` 1,486→19 行 + 5 域 API；Outbox 改为 `inFlightIds` 释放锁；SWR 32MB/256 文件配额；`ComposeHolder` 修复。 |

---

## 3. Critical 级问题（发版前必须修复）

### [Critical-01] LitePal（`tblite.db` v41）升级至 Room 2.8.5（`version = 1`）将静默清空全部 9 张用户数据表
- **位置**：`app/src/main/java/com/huanchengfly/tieba/post/database/TiebaDatabase.kt:20-34, 46, 81`；`app/src/main/java/com/huanchengfly/tieba/post/utils/AppDatabaseManager.kt:32`；`app/build.gradle.kts:253`
- **根因**：`TiebaDatabase` 复用了原 LitePal 数据库文件名 `DB_NAME = "tblite.db"`，但声明 `@Database(..., version = 1, exportSchema = false)` 并配置了 `.fallbackToDestructiveMigration(dropAllTables = true)`，且**没有任何 `Migration`（v41 → v42）**（LitePal 历史 `user_version = 41`，表列为全小写且可空，而 Room 实体使用驼峰列名与 `NOT NULL` 约束）。同时测试套件中零迁移测试，`androidx.room.testing` 误配在 `testImplementation` 中且未被调用。
- **影响**：任何从 4.1.0 或历史 LitePal 版本覆盖升级的用户，首次冷启动即触发 Room 降级破坏性迁移（`41 -> 1`），**永久销毁全部 9 张表**——已登录账号全部清空（强制掉登）、黑名单/白名单规则、回复草稿、离线发件箱、楼层书签、浏览/搜索历史、帖内快照与置顶吧全部丢失。保留 `fallbackToDestructiveMigration(dropAllTables = true)` 与 `exportSchema = false` 也会使未来任意 schema 升级直接清空数据。
- **修复建议**：
  1. 将 `@Database(version = 42, exportSchema = true)`，在 `app/build.gradle.kts` 配置 KSP `arg("room.schemaLocation", "$projectDir/schemas")`。
  2. 编写显式 `Migration(41, 42)`：按 Room 规范创建临时表，从旧 LitePal 小写列 `COALESCE` / 去重迁移至新表后替换原表并重建索引。
  3. 生产构建移除 `.fallbackToDestructiveMigration(dropAllTables = true)`。
  4. 将 `androidx.room.testing` 移至 `androidTestImplementation`，编写基于真实 LitePal v41 `tblite.db` 夹具的 `MigrationTestHelper` 端到端测试。

### [Critical-02] `Account.toEncryptedCopy()` 丢失主键 `id`，导致 Room `@Update` 在凭据迁移与 `updateLoginInfo()` 中恒更新 0 行
- **位置**：`app/src/main/java/com/huanchengfly/tieba/post/utils/AccountExtensions.kt:9-34`；调用方 `app/src/main/java/com/huanchengfly/tieba/post/utils/AccountUtil.kt:85, 275-282`
- **根因**：`Account.toEncryptedCopy()` 手动调用 `Account(...)` 构造新实例时遗漏了 `id = this.id`，导致新对象 `id` 静默重置为默认值 `0`。LitePal 时代 `account.update(id)` 独立传入主键因此未暴露，迁入 Room 后 `AccountDao.update(encrypted)` 生成 `UPDATE account SET ... WHERE id = :id`，永远无法匹配实际行（`id >= 1`）。
- **影响**：
  1. `AccountUtil.updateLoginInfo(cookie)`（`AccountUtil.kt:275-282`）每次都返回 `rowsUpdated == 0` 进而返回 `false`，WebView/接口刷新后的 `sToken` 与 `cookie` 无法持久化。
  2. `AccountUtil.init()`（`AccountUtil.kt:85`）的明文凭据加密迁移在每次冷启动都会对 `id = 0` 执行无效更新，导致旧明文凭据永久滞留数据库。
- **修复建议**：将 `toEncryptedCopy()` 改为基于 `this.copy(...)` 构造，确保 `id` 及未来新增字段自动保留：
  ```kotlin
  fun Account.toEncryptedCopy(): Account = copy(
      bduss = AccountSecurityUtil.encrypt(bduss),
      tbs = AccountSecurityUtil.encrypt(tbs),
      sToken = AccountSecurityUtil.encrypt(sToken),
      cookie = AccountSecurityUtil.encrypt(cookie),
      zid = zid?.let { AccountSecurityUtil.encrypt(it) },
  )
  ```
  并补充 Room 内存库集成测试断言 `updateLoginInfo` 与冷启动迁移后的数据库行值与影响行数 `== 1`。

### [Critical-03] 剪贴板 `/p/` 链接触发主线程未捕获 `NumberFormatException` 崩溃
- **位置**：`app/src/main/java/com/huanchengfly/tieba/post/components/ClipBoardLinkDetector.kt:79, 113-118`；`app/src/main/java/com/huanchengfly/tieba/post/utils/QuickPreviewUtil.kt:124`；`app/src/main/java/com/huanchengfly/tieba/post/activities/BaseActivity.kt:48-51`
- **根因**：`ClipBoardLinkDetector.parseLink()` 直接取 `path.substring(3)`，未剔除尾部斜杠、非数字后缀或多余路径段。随后 `QuickPreviewUtil.getThreadPreviewInfoFlow()` 在构造 `Flow` 之前同步执行 `link.threadId.toLong()`（位于 `.catch {}` 之外），且由 `MainActivityV2` 的 `activity.launch { ... }` 在主线程执行，而 `BaseActivity.coroutineContext` 未挂载 `CoroutineExceptionHandler`。
- **影响**：用户剪贴板中只要存在形如 `https://tieba.baidu.com/p/123456/`、`https://tieba.baidu.com/p/123456/index` 或 `/p/abc` 的链接，切回应用触发 `onActivityStarted` 即立即闪退。
- **修复建议**：在 `parseLink()` 中使用正则提取首段纯数字（如 `Regex("^/p/(\\d+)").find(path)?.groupValues?.get(1)`），并在 `getThreadPreviewInfoFlow()` 改用 `link.threadId.toLongOrNull() ?: return emptyFlow()`；同时为 `BaseActivity.coroutineContext` 补齐 `AppCoroutines.exceptionHandler`。

---

## 4. High 级问题（建议作为下一迭代最高优先级修复）

### 4.1 架构、并发与服务（Architecture & Concurrency）

#### [High-01] `:oksign` 独立进程存在跨进程写 DataStore、陈旧账号缓存与未初始化 `ClientUtils` 风险
- **位置**：`app/src/main/java/com/huanchengfly/tieba/post/App.kt:94-110`；`services/OKSignService.kt:94`；`api/retrofit/interceptors/CookieInterceptor.kt:19-27`；`database/TiebaDatabase.kt:78`
- **问题机制**：
  1. `:oksign` 进程跳过了 `ClientUtils.init(this)`，导致 `ClientUtils.baiduId`/`clientId`/`sampleId` 为 `null`。当 `OKSignService` 调用 `AccountUtil.fetchAccountFlow` → `OFFICIAL_PROTOBUF_TIEBA_API` 时，`CookieInterceptor` 检测到 `baiduId.isNullOrEmpty()`，立即在 `:oksign` 内执行 `ClientUtils.saveBaiduId(App.INSTANCE, ...)` → `context.dataStore.edit { ... }`，违反 AndroidX DataStore 单进程互斥约束（易抛 `IllegalStateException` 或损坏 `.preferences_pb`）。
  2. `:oksign` 仅在进程创建时调用一次 `AccountUtil.init(this)` 且读取 `MODE_PRIVATE` `accountData` SharedPreferences，未启用 Room `enableMultiInstanceInvalidation()`；主进程切换/退出账号后，保活的 `:oksign` 会继续用内存中的旧账号签到并回写数据库。
- **修复建议**：优先评估直接移除 `OKSignService` 的 `android:process=":oksign"`，彻底消除跨进程 Room/DataStore/SP 同步复杂度；若确需隔离进程，则必须在 `CookieInterceptor` 中阻断隔离进程写 DataStore，通过 Intent Extra 传递当前 `uid` 与必要 `ClientUtils` 参数，并在每次 `onStartCommand` 从 Room 重新加载账号。

#### [High-02] Retrofit `FlowCallAdapter` 缺少 `call.clone()`，二次订阅或重试必崩
- **位置**：`app/src/main/java/com/huanchengfly/tieba/post/api/retrofit/adapter/FlowCallAdapter.kt:21-35, 43-65`
- **问题机制**：`ResponseCallAdapter` 与 `BodyCallAdapter` 在 `flow { ... }` 内直接调用 `call.enqueue(...)` 而未先 `val requestCall = call.clone()`。任何调用方对返回 `Flow` 使用 `.retry()`、`.retryWhen()` 或二次 `collect` 均会抛出 `IllegalStateException("Already executed.")`。
- **修复建议**：在 `flow { ... }` 内部每次收集时创建 `val requestCall = call.clone()` 并对 `requestCall` 执行 `enqueue`/`cancel`。

#### [High-03] `OKSignService` 单吧失败提前卸除前台服务且终态通知恒报“签到完成”
- **位置**：`app/src/main/java/com/huanchengfly/tieba/post/utils/OKSigner.kt:200-217, 233-242`；`services/OKSignService.kt:291-326`
- **问题机制**：单个贴吧签到失败在 `flatMapConcat { signFlow(item).catch { ... } }` 中触发 `onFailure` 但未设置 `lastFailure`；`OKSignService.onFailure()`（第 307 行）立即调用 `ServiceCompat.stopForeground(..., STOP_FOREGROUND_DETACH)`，导致后续贴吧仍在签到时前台服务优先级已被剥离（后台易被系统杀掉）。全部遍历完成后，`.onCompletion` 见 `cause == null && lastFailure == null` 再次调用 `onFinish(success = false, ...)`，而 `OKSignService.onFinish()` 忽略 `success` 参数，直接覆盖为 `title_oksign_finish` 并发送 `ACTION_SIGN_SUCCESS_ALL` 广播。
- **修复建议**：拆分“单吧失败进度更新”与“整轮任务中止失败”回调；单吧失败不卸除 FGS、累加 `failedCount`；`onFinish` 根据 `success` / `failedCount` 展示准确文案（如“部分完成/全部失败”）并仅在成功时广播 `ACTION_SIGN_SUCCESS_ALL`。

#### [High-04] `BaseViewModel._internalUiEventFlow` 使用 `BufferOverflow.SUSPEND`，后台事件积压可卡死 `uiState`
- **位置**：`app/src/main/java/com/huanchengfly/tieba/post/arch/BaseViewModel.kt:133-134, 150-154`
- **问题机制**：`_internalUiEventFlow = MutableSharedFlow(extraBufferCapacity = 64)` 默认溢出策略为 `BufferOverflow.SUSPEND`，而 `sendEvent` 在 `uiState` 管道的 `.onEach` 内同步 `emit`。当界面退至后台（`repeatOnLifecycle(STARTED)` 暂停收集）期间触发超过 64 个事件时，`emit` 将挂起并永久卡死整个 `uiState` 归约管线。
- **修复建议**：显式配置 `onBufferOverflow = BufferOverflow.DROP_OLDEST`（与 `GlobalEvent.kt:59` 保持一致）或改用 `tryEmit`。

---

### 4.2 安全、隐私与供应链（Security & Supply Chain — STRIDE + OWASP Mobile）

> **STRIDE 威胁面概览**：核心资产为百度会话凭据（`BDUSS`/`STOKEN`/`tbs`/`zid`/`cookie`/`BAIDUID`）、Room 数据库 `tblite.db`、用户剪贴板/相册与 CI 签名密钥。IPC 暴露面已良好收敛（内部广播均带 `.setPackage`、`PendingIntent` 均用 `FLAG_IMMUTABLE`、`FileProvider` 仅限 `.shareTemp` 且去除 EXIF、无 `addJavascriptInterface`、`allowFileAccess = false`），当前主要风险集中于 **WebView 跨站 Cookie 隔离、构建/CI 供应链、错误日志脱敏与隐私最小权限**。

#### [High-05] `WebResourceInterceptor` 绕过 `SameSite` Cookie 隔离且可能将认证 `Cookie` 明文落盘缓存
- **位置**：`app/src/main/java/com/huanchengfly/tieba/post/ui/page/webview/WebResourceInterceptor.kt:61-63, 93-105, 118-163`；`utils/AppPreferencesUtils.kt:248`
- **攻击/滥用场景**：默认配置 `useWebView = true`，任意外部链接均在共享 `CookieManager`（含 `.baidu.com` `BDUSS`）的 `WebViewPage` 中加载。`WebResourceInterceptor.intercept()` 拦截所有静态后缀（`.js`/`.css`/`.png`/`.svg` 等）GET 请求，仅依据**目标 URL 的 host**（`shouldAttachCookies(host)`）附加 `Cookie`，未校验 `request.isForMainFrame`、跨站 `Origin`/`Referer` 及 `scheme == "https"`。恶意第三方网页可借此发起携带百度凭据的跨站 GET 请求绕过 Chromium `SameSite` 隔离；更严重的是，`webOkHttpClient` 挂载了 25 MB 明文磁盘 `Cache`（`cacheDir/webview_http_cache`），若服务端响应含 `Vary: Cookie`，OkHttp 会将完整 `Cookie` 请求头（含 `BDUSS`/`STOKEN`）明文写入磁盘缓存。
- **修复建议**：禁止 `WebResourceInterceptor` 读取或附加 `Cookie` 头（需要鉴权的请求直接返回 `null` 交回 Chromium 原生栈处理，磁盘缓存仅限公开静态 CDN 域名）；同时将 `useWebView` 默认值改为 `false`（外部链接默认走 Chrome Custom Tabs / 外部浏览器）。

#### [High-06] 供应链与 CI 安全：无作用域 JitPack/Aliyun 仓库、可变 Action 标签及 `pull_request` 提前解码签名密钥
- **位置**：`settings.gradle.kts:1-24`；`gradle/wrapper/gradle-wrapper.properties:1-7`；`.github/workflows/build.yml:3, 18, 21, 26-39, 42, 79, 85`
- **风险机制**：
  1. `settings.gradle.kts` 在 `pluginManagement` 与 `dependencyResolutionManagement` 两处全局引入 `jitpack.io` 与 4 个 `maven.aliyun.com` 镜像（含宽泛的 `repository/public`），未配置 `content { includeGroup(...) }` 范围限定，也缺少 `gradle/verification-metadata.xml` 与 `distributionSha256Sum`，存在依赖混淆（Dependency Confusion）与中间人篡改风险（实际仅有 3 个库来自 JitPack，0 个插件来自 JitPack）。
  2. `.github/workflows/build.yml` 全部 4 个 Action 仅锁定可变主版本标签（`@v6`/`@v7`），未锁定 40 位 Commit SHA。
  3. `Setup Keystore` 步骤（`build.yml:26-39`）在 `on: [ push, pull_request ]` 触发下于 `./gradlew` 之前直接解码 `secrets.KEYSTORE` 并落盘 `keystore.properties`；同仓 PR 若修改构建脚本或单测代码即可读取磁盘上的正式签名私钥与口令。
- **修复建议**：从 `pluginManagement` 移除 `jitpack.io`；在 `dependencyResolutionManagement` 为 `jitpack.io` 增加精确 `content { includeGroup("com.github.gzu-liyujiang"); includeGroup("com.github.getActivity"); includeGroup("com.github.yalantis") }`；将 Aliyun 镜像迁出提交库（改用开发者本机 `~/.gradle/init.gradle.kts`）并补齐 `distributionSha256Sum`；CI Actions 锁定 Commit SHA；将 `Setup Keystore` 严格限定为 `github.event_name != 'pull_request'`（或拆分为受保护的独立 `release` Job），并在 `if: always()` 步骤清理密钥文件。

---

### 4.3 R8 混淆安全、构建与性能（R8 Safety, Build & Performance）

#### [High-07] R8 优化资源裁剪缺少 `res/raw/keep.xml` 且 `ThemeUtils`/`PopupUtil` 内部反射未被保留
- **位置**：`gradle.properties:17`；`app/src/main/java/com/huanchengfly/tieba/post/AppThemeDelegate.kt:37`；`utils/EmoticonManager.kt:273`；`ui/common/theme/utils/ThemeUtils.java:126-129`；`utils/PopupUtil.java:26, 58, 61, 65`；`utils/Util.java:210-211`；`app/proguard-rules.pro:122-126`
- **问题机制**：
  1. `4842446e` 启用了 `android.r8.optimizedResourceShrinking=true` 并移除了 `-keep class **.R$*`，但全仓**不存在 `app/src/main/res/raw/keep.xml`**。而 `AppThemeDelegate` 通过 `getIdentifier("theme_color_*_$theme")` 动态查 184 个颜色、`EmoticonManager` 动态查 51 张 `image_emoticon*.webp`。现存 `resources.txt` 仅靠宽泛字符串常量巧合保留了它们，且存在 `layout/layout_audio` 引用 `raw/lottie_audio_wave` 却被标记 `reachable=false` 的异常记录。
  2. `ThemeUtils.java:126-129` 反射访问 `RecyclerView.mRecycler` 与 `RecyclerView$Recycler.clear()`，但 `proguard-rules.pro:122-126` 仅保留了 `LayoutManager`/`ViewHolder`/`ChildHelper` 等无关成员；`PopupUtil.java`（由 `VoicePlayerView.kt:162` 调用）反射 `ListPopupWindow.mContext`/`PopupMenu.mPopup` 同样无保留规则；`Util.java:210-211` 反射隐藏 API `DecorView.mSemiTransparentStatusBarColor`（API 28+ 受限）。在 R8 Full Mode 下上述反射将静默抛异常，导致弹窗着色与列表主题刷新失效。
- **修复建议**：新增 `app/src/main/res/raw/keep.xml` 显式声明 `tools:keep="@color/theme_color_*,@color/color_text_*,@drawable/image_emoticon*,@raw/lottie_audio_wave"`（长期建议将 `AppThemeDelegate`/`EmoticonManager` 改为静态 `when` 映射消除 `getIdentifier`）；将 `ThemeUtils`/`PopupUtil`/`Util` 反射替换为公开 API（`recycledViewPool.clear()` + `notifyDataSetChanged()`、主题 Overlay 样式），并顺手清理 `proguard-rules.pro` 错配的 `RecyclerView$*` 规则。

#### [High-08] 主线程阻塞 I/O 与 Chromium WebView 双重初始化（`WebViewHelper.warmupAsync` 实跑主线程）
- **位置**：`app/src/main/java/com/huanchengfly/tieba/post/App.kt:126-132, 150-164`；`utils/WebViewHelper.kt:24-38`；`database/TiebaDatabase.kt:80`；`utils/AccountUtil.kt:286-288, 299`；`activities/BaseActivity.kt:69`；`receivers/AutoSignAlarm.kt:13-22`；`utils/PreferenceSnapshotCoordinator.kt:111-123`；`DataStore.kt:152, 171, 193`；`utils/ReplyOutboxCoordinator.kt:110-118`
- **问题机制**：
  1. `App.kt:150-164` 先在 `ioScope` 调用 `WebSettings.getDefaultUserAgent(this@App)`，随即调用 `WebViewHelper.warmupAsync(this@App)`；然而 `WebViewHelper.warmupAsync()` 内部使用 **`AppCoroutines.mainScope.launch`**，在**主线程**再次触发 `CookieManager.getInstance()` 与 `WebSettings.getDefaultUserAgent()`，与自身 KDoc（“消除 300–800ms 主线程卡顿”）完全相反。
  2. `TiebaDatabase` 全局开启 `.allowMainThreadQueries()` 掩盖了多处活跃主线程 DB/Keystore/磁盘 I/O：冷启动同步打开 WAL 库与解密账号、`AccountUtil.updateLoginInfo` 在 `mainScope` 查库解密、`AccountUtil.exit` 主线程删库、`BaseActivity.getResources()` 走 `appPreferences.fontScale`（触发 `PreferenceSnapshotCoordinator` `runBlocking` 而非 `App.kt:184` 使用的 `getCachedFontScaleSync`）、`AutoSignAlarm.onReceive` 无 `goAsync()` 同步读配置、`TranslucentWallpaperHelper` 在主线程回调内 `CacheUtil.putCache`。
- **修复建议**：移除冷启动双重 WebView 初始化，将 `WebViewHelper.warmup` 改为懒加载或主线程 `IdleHandler` 单次轻量预热；将 `AccountUtil` / `AutoSignAlarm` / `TranslucentWallpaperHelper` 的 DB/加密/文件写全部迁至 `Dispatchers.IO`；`BaseActivity.getResources()` 改用 `getCachedFontScaleSync`；清零主线程查询后移除 `.allowMainThreadQueries()`。

#### [High-09] 内存与媒体播放隐患：`largeHeap`、无字节上限缓存、未释放音频单例与 `DefaultVideoPlayerController` 生命周期缺陷
- **位置**：`app/src/main/AndroidManifest.xml:51`；`AppSketchFactory.kt:23-52`；`utils/SwrCacheManager.kt:34, 62-68, 119-123`；`ui/widgets/VoicePlayerView.kt:481-520`；`ui/widgets/compose/video/DefaultVideoPlayerController.kt:220-238, 327-335, 422, 465-504`
- **问题机制**：
  1. `DefaultVideoPlayerController` 在 `release()` 后永久置 `released = true`，导致后续 `initialize()` 直接返回而永久“变砖”（受 `onDispose` 复用或 `MediaPlaybackCoordinator.releaseAll()` 影响）；`setSource()` 在 `isPrepared == true` 后不重置准备状态导致换源不生效；`reset()` 未重置 `isPrepared`/`isPreviewPrepared`；`initialState.isPlaying = true` 绕过 `MediaPlaybackCoordinator.requestPlayback(this)`；且每个视频控制器都额外实例化了**第二个完整 `ExoPlayer`**（`_previewExoPlayer`）仅用于拖动预览缩略图，解码器与缓冲内存翻倍。
  2. `AppSketchFactory` 未设显式内存/磁盘缓存上限，叠加 `android:largeHeap="true"` 会放大 Sketch 百分比内存缓存并拉长 GC 停顿；`SwrCacheManager` L1 仅按条数（64 条）而非字节限流，且每 30 秒在 `put()` 内同步遍历全部 `.swr` 文件头；`VoicePlayerView.sExoPlayer` 未在 `AppMemoryManager` 后台回收路径中释放。
- **修复建议**：区分 `DefaultVideoPlayerController` 的“暂停释放”与“销毁”状态，在 `reset()`/`setSource()` 重置 `isPrepared` 标志，移除或按需懒建 `_previewExoPlayer`；为 Sketch 与 SWR 缓存配置显式字节上限并将 SWR 磁盘清理迁至后台协程；在 `AppMemoryManager` 后台裁剪时释放 `VoicePlayerView`；待内存画像稳定后评估移除 `android:largeHeap="true"`。

---

### 4.4 Compose UI、Material 3 与导航（UI / M3 / A11y）

#### [High-10] `object PickMediasContract` 单例内存状态导致进程重建丢失选图结果与多选截断
- **位置**：`app/src/main/java/com/huanchengfly/tieba/post/utils/ImagePicker.kt:98-140`
- **问题机制**：`PickMediasContract` 是全局 `object` 单例，将 `curRequestId` 和 `curMaxItems` 存在普通内存字段中。系统 Photo Picker / SAF `ACTION_OPEN_DOCUMENT` 在前台运行时若本进程被系统回收重建，回调 `parseResult()` 时 `curRequestId` 已复位为 `null`、`curMaxItems` 复位为 `1`，返回 `PickMediasResult("", uris.take(1))`；同时多 Activity 并发拉起会互相覆盖。
- **修复建议**：改为每调用方独立契约实例，并将待处理的 `requestId`/`maxItems` 存入 Activity `onSaveInstanceState` / `rememberSaveable` / `SavedStateHandle`。

#### [High-11] `ThreadInfo` 全量 Protobuf 塞入导航路由 + `PhotoViewActivity` Pager 键冲突/回弹 + `ThreadGalleryView` 重试双发
- **位置**：`components/NavSerializer.kt:14-23`（调用：`ForumThreadListPage.kt:426,437`、`ConcernPage.kt:95,107`、`HotPage.kt:136,148`、`PersonalizedPage.kt:201,211`）；`ui/page/photoview/PhotoViewActivity.kt:154, 275-277, 307-315`；`ui/widgets/compose/ThreadGalleryView.kt:168-193, 332-358`
- **问题机制**：
  1. `ThreadInfoSerializer` 将整棵 `ThreadInfo` Protobuf 编码为 Base64 + URL 字符串写入 Navigation Compose 路由参数并执行 `Log.d` 全量打印，导致返回栈 `SavedStateHandle` 急剧膨胀（大帖/多图帖存在 `TransactionTooLargeException` 风险）。
  2. `PhotoViewActivity` 的 `HorizontalPager` 使用 `key = { "${items[it].picId}_${items[it].postId}" }`，一旦两张图 `picId`+`postId` 相同或为空即抛 `IllegalArgumentException`；`LoadPrev` 引起 `initialIndex` 变化后 `LaunchedEffect(initialIndex)` 晚一帧强行 `scrollToPage` 造成闪跳/抢夺用户滑动；第 154 行仍用已废弃 `CircularProgressIndicator(progress = progress)` 导致进度每跳一次整页重组。
  3. `ThreadGalleryView` 底部重试按钮同时调用 `currentOnLoadMore()` 和 `autoLoadPaused = false`，当位于底部且 `isLoadingMore` 尚未同步翻 `true` 时会触发 `LaunchedEffect` 发起第二次重复加载；列表缩小时未重置空页计数。
- **修复建议**：导航仅传 `threadId`/`forumId` 等轻量原语并从内存缓存/仓库取预览 `ThreadInfo`，删除 `NavSerializer` 的 `Log.d`；`PhotoViewActivity` Pager key 补入索引兜底、用一次性事件修正前插偏移、改用 `progress = { progress }` lambda 重载；`ThreadGalleryView` 重试按钮仅复位状态由单一 `LaunchedEffect` 触发请求。

#### [High-12] Material 3 动态/OLED 主题 Token 塌陷与热榜徽章 WCAG 2.1 AA 对比度不达标
- **位置**：`app/src/main/java/com/huanchengfly/tieba/post/ui/common/theme/compose/Theme.kt:68-140, 270-340, 509-528`；`ui/page/main/explore/hot/HotPage.kt:220-255, 389-391`；`ui/page/hottopic/list/HotTopicListPage.kt:102-141`
- **问题机制**：
  1. `getDarkDynamicColor()` 与 `getBlackDarkDynamicColor()` 将 `card`、`floorCard`、`divider` 全部映射到同一色调（`neutralVariant20` / `neutralVariant10`），导致暗色与纯黑 OLED 模式下卡片边界与楼中楼分割线完全融为一体；`getLightDynamicColor()` 将 `background`/`card`/`windowBackground` 均映射到 `neutralVariant99`。
  2. `buildColorScheme()` 颠倒了 `primary = extendedColors.accent` 与 `secondary = extendedColors.primary`，暗色模式硬编码 `secondaryContainer = Color(0xFF3F310A)`，且未映射 `error`/`onError`/`errorContainer`/`inverse*`/`scrim`（回退至 M3 默认紫/红）；`getColorScheme()` 的 `cacheKey`（第 82 行）遗漏 10 个颜色字段与 `isNightMode`，且两个全局缓存 `ConcurrentHashMap` 无容量上限。
  3. 热榜/热议排名徽章在浅色主题下使用 `White` 字配 `OrangeA700`（`#FFFF6D00`，对比度约 `2.76:1`）和 `Yellow`（`#FFFFD600`）排名数字配浅底（对比度约 `1.40:1`），远低于 WCAG AA `4.5:1` 标准。
- **修复建议**：为动态浅色/暗色/OLED 主题分配层级分明的 `surfaceContainer*`/`card`/`floorCard`/`divider` 色阶，补全全部 M3 语义角色并消除硬编码色值，修正 `cacheKey` 并改用有界 `LruCache`；为热榜排名色提供浅/深双套符合 WCAG AA 的高对比度 Token。

---

### 4.5 序列化与测试覆盖盲区（Serialization & Test Coverage）

#### [High-13] `kotlinx.serialization` 自定义 Serializer 字段丢失与极低测试覆盖
- **位置**：`app/src/main/java/com/huanchengfly/tieba/post/api/adapters/TiebaJsonSerializers.kt:120-128, 173-183`；`app/src/test/java/com/huanchengfly/tieba/post/JsonSerializationMigrationTest.kt:1-159`
- **问题机制**：
  1. `MediaListSerializer`（第 120–128 行）手工构造 `ForumPageBean.MediaInfoBean` 时静默丢失了 `is_gif` 与 `dynamic_pic`；`ForumFuzzyMatchSerializer`（第 173–183 行）手工构造 `SearchForumBean.ForumInfoBean` 时丢失了 `intro`、`slogan`、`isJiuCuo`（而同文件 `ForumExactMatchSerializer` 直接委托 `ForumInfoBean.serializer()`）。
  2. 全仓 34 个 `@Serializable` API 模型中仅 6 个有反序列化单测；13 个自定义 `KSerializer` 中，`PortraitSerializer`（5 个模型引用）**0 测试**，多项 Serializer 仅测了空数组 `[]` 未测非空对象/异常输入；部分单测自建 `Json {}` 而未测生产 `AppJson`。
- **修复建议**：将 `ForumFuzzyMatchSerializer`（及若保留的 `MediaListSerializer`）改为委托 `decodeFromJsonElement(Model.serializer(), obj)` 消除手写字段漂移；补齐全部 13 个 `KSerializer` 基于 `AppJson` 的编解码往返与边界单测，并为核心 API Bean 增加黄金样本（Golden JSON）回归测试。

#### [High-14] 关键链路自动化测试盲区（网络层、Repository、ViewModel、安全边界与 UI 测试）
- **位置**：`api/retrofit/interceptors/ProtoFailureResponseInterceptor.kt`、`ForceLoginInterceptor.kt`、`NullOnEmptyConverterFactory.kt`；`repository/{FrsPage,Personalized,AddPost}Repository.kt`；`app/src/test/`、`app/src/androidTest/`
- **问题机制**：
  1. **网络与仓库**：`ProtoFailureResponseInterceptor`（512KB peek、Wire 错码解析）、`ForceLoginInterceptor`、`NullOnEmptyConverterFactory`、`WireConverterFactory` 以及 3/4 个 Repository（`FrsPage`/`Personalized`/`AddPost`）均无单元测试。
  2. **ViewModel 与 UI**：29 个 ViewModel 中仅 1 个被实例化测试（其余仅单测 `PartialChange.reduce()`，未覆盖 `toPartialChangeFlow` 编排与异常分支）；虽引入了 `compose-ui-testJunit4` 与 `espresso-core`，但全仓 **0 个 Compose/Espresso UI 测试**，CI 也仅编译 `compileDebugAndroidTestKotlin` 而不运行，导致 175 文件 M3 迁移与 `ConstraintLayout` 移除缺乏自动化 UI 护栏。
  3. **核心工具与安全**：`BlockRuleMatcher` 白名单优先/用户/等级/4000 字符截断规则与 `BlockExtensions`、`BlockManager` 持久化 CRUD、`AccountSecurityUtil.decrypt` 错密钥/AES-GCM 密文篡改/截断密文、`AccountUtil` 与 `HistoryUtil` Room 往返均缺少测试。
- **修复建议**：按优先级补齐：(1) Room 迁移与 DAO 细粒度测试；(2) `ProtoFailureResponseInterceptor`/`FlowCallAdapter`/Serializer 契约测试；(3) `BlockRuleMatcher` 与 `AccountSecurityUtil` 篡改边界测试；(4) 核心 ViewModel（`Thread`/`Forum`/`Reply`/`Home`/`BlockList`）`runTest` 流测试与关键页面 Compose 冒烟测试。

---

## 5. Medium 级问题清单

| 编号 | 维度 | 位置 | 问题描述与修复建议 |
| :--- | :--- | :--- | :--- |
| **M-01** | 架构/正确性 | `utils/QuickPreviewUtil.kt:45-48, 139-143, 194-198, 219` | `.apply { flowWithLifecycle(lifeCycle) }` 丢弃返回值成为空操作；`isForumUrl` 运算符优先级错误（`&&` 高于 `||`）导致任意含 `?word=` 路径被误判为贴吧页。改为 `.let { ... }` 并加括号 `(kw != null || word != null)`。 |
| **M-02** | 序列化 | `api/models/ForumPageBean.kt:85,175`；`TopicDetailBean.kt:21,23,66,116` | `dc6687e2` 删除了 `VideoInfoAdapter`/`ZyqDefineAdapter` 未替换（若旧接口被调用将报错，见 **L-01** 死代码评估）；`TopicDetailBean` 对 `hasMore`/`isLogin` 用严格 `Boolean`，未配 `StringToBooleanSerializer`，易因 PHP 返回 `0`/`1` 或 `[]` 解析失败。 |
| **M-03** | 并发 | `components/ImageUploader.kt:140,148,171,182,188-190`；`api/BaiduQrLoginHelper.kt:132,160,200` | `.catch` 与 `runCatching` 吞掉 `CancellationException`；`ImageUploader` 在调用线程执行 `BitmapFactory.decodeFile`/`MD5Util.toMd5` 且压缩后仍上报原始未缩放宽高。需显式重抛 `CancellationException`、I/O 切 `Dispatchers.IO` 并上报压缩后尺寸。 |
| **M-04** | 安全/日志 | `utils/AppCrashManager.kt:98-109,171-235`；`activities/CrashRecoveryActivity.kt:118-123`；`utils/utils.kt:294-312`；`proguard-rules.pro:59-64` | `CommonParamInterceptor` 与 `BaiduQrLoginHelper` 将 `BDUSS`/`STOKEN`/`tbs` 放在 GET Query 中，异常堆栈或 URL 会未经脱敏写入 `crash_logs`、剪贴板（未标 `EXTRA_IS_SENSITIVE`）、`showErrorSnackBar` 与 Release `Log.w/e` / 50+ `printStackTrace()`（`proguard-rules.pro` 仅剥离 `Log.v/d/i`）。另 `readCrashReportFromPath` 缺少目录规范路径校验。需增加统一凭据脱敏正则与路径约束。 |
| **M-05** | 安全/隐私 | `components/ClipBoardLinkDetector.kt:51-89`；`App.kt:105,142-143`；`OAIDGetter.kt:16-26`；`UIDUtil.kt:20-25`；`AndroidManifest.xml:8-27` | 未经用户开启即在每次 `onStart()` 读取剪贴板；启动及恢复无条件采集 OAID/`ANDROID_ID`；`AndroidManifest.xml` 保留多项多余/死权限：`READ_MEDIA_IMAGES`（降级走 SAF `ACTION_OPEN_DOCUMENT` 本身零权限且违反商店政策）、`READ_PHONE_STATE`（`getIMEI` 已硬编码返回 15 个 `0`）、`ACCESS_WIFI_STATE`、`INSTALL/UNINSTALL_SHORTCUT`、`READ_SETTINGS`、`WAKE_LOCK`。清理死权限，为剪贴板监听与 OAID 增加隐私开关。 |
| **M-06** | 安全/WebView | `ui/page/webview/MyWebViewClient.kt:141-177`；`MyWebChromeClient.kt:61-76` | `launchThirdPartyApp` 过滤 `ownPackageName` 后仍对原始隐式 `intent` 调用 `startActivity(intent)`，多应用共管协议（如 `com.baidu.tieba://`）可能回弹自身。单目标设 `intent.setPackage(...)`，多目标用 `createChooser` + `EXTRA_EXCLUDE_COMPONENTS`。 |
| **M-07** | 安全/存储 | `res/xml/backup_descriptor.xml`；`data_extraction_rules.xml`；`utils/CacheUtil.kt:12,28`；`FileUtil.kt:231-265`；`ImageDownloader.kt:169-192` | 备份规则仅用黑名单 `<exclude>`（遗漏 `font_scale_cache.xml`、`ignore_version.xml`、`plugins.xml` 及未来新文件）；`CacheUtil` 写公共 `externalCacheDir` 且 `TranslucentThemeActivity.kt:173` 未校验 URL 即传入 `uCrop`；`FileUtil.downloadBySystem` 与 `ImageDownloader.downloadBelowQ` 缺少 URL 协议校验与文件名防路径穿越（`VoicePlayerView.kt:171` 直接拼接远端 `voice_md5`）。需改为白名单备份、内部 `cacheDir`、严格文件名白名单与 `canonicalPath` 校验。 |
| **M-08** | 架构/Compose | `models/database/ThreadSnapshot.kt:8-27`；`models/database/Account.kt:8-40`；`arch/Extensions.kt:117-129,142` | `ThreadSnapshot`（8 个 `var`）标 `@Immutable`、`Account`（23 个 `var` 且 `decryptSensitiveFields` 原地修改）标 `@Stable`，违反 Compose 稳定性契约；`pageViewModel` 创建了无用 `rememberCoroutineScope()` 且 `DisposableEffect`/`LaunchedEffect` 漏键；`ClipBoardLinkDetector` 未取消前一次预览 Job。 |
| **M-09** | 并发/国际化 | `api/retrofit/RetrofitTiebaApi.kt:94,214,322`；`repository/AddPostRepository.kt:15` 等 5 处 | `warmupConnections()` 每次调用新建 `CoroutineScope`；5 个单例自建无 `exceptionHandler` 的 `SupervisorJob` 作用域；`Param.EVENT_DAY` 使用 `Locale.getDefault()`（非拉丁语系会生成非 ASCII 数字）。统一使用 `AppCoroutines` 与 `Locale.US`。 |
| **M-10** | UI/Compose | `MainActivityV2.kt:214,252`；`PullToRefresh.kt:49-56,106-117`；`LoadMore.kt:195-225`；`Switch.kt:46-75`；`Swipeable.kt:758,770` | `Uri.parse("tblite://forum/${link.forumName}")` 未编码特殊字符；`handler.postDelayed` 未在 `onStop/onDestroy` 取消；`TiebaPullToRefreshBox` 切换 `enabled` 时在 `Box`/`PullToRefreshBox` 间切树导致整棵子树卸载重建；内置 `Swipeable.kt` 残留 `NestedScrollSource.Drag` 废弃 API。 |
| **M-11** | UI/状态与泄漏 | `ui/page/thread/ThreadReadingHistoryTracker.kt:47,66-72,127-146`；`ui/widgets/compose/Images.kt:122-125,249-360`；`WebView.kt:234,736`；`FullScreen.kt:115-121` | 阅读续读胶囊缺 `showResumePill`/`postId` 键且 `NonCancellable` 写入与退出刷盘存在乱序竞争；`PreviewImage` 用静态屏宽破坏折叠屏/分屏；`NetworkImage` `pointerInput` 位于 `modifier` 之前扩大热区；`WebView.kt` `onRelease` 未置空 `state.webView` 泄漏 Activity，且 `WebStateSaver` 将整包 WebView `Bundle` 塞入 `rememberSaveable`；`FullScreen.kt` 未捕获 `BadTokenException` 且在 `KEY_DOWN` 触发返回。 |
| **M-12** | UI/性能与无障碍 | `ThreadPage.kt:190-210,243-281`；15 处 `Lazy*` 列表；`OKSignSettingsPage.kt:95`；`BlockListTopBar.kt:59-63`；`VideoPlayer.kt:251-254` | `ThreadPage` 多处 `remember(keys) { derivedStateOf }` 抵消缓存，非画廊模式也急切计算 `galleryImages`，滚动监听每次 O(N) 线性扫描；15 处 `Lazy*` 缺 `key`/`contentType`；`OKSignSettingsPage` 在 `onDispose` 主线程同步调 `initAutoSign`；多处交互图标 `contentDescription = null`，`FullScreenButton`/关闭按钮/跳转胶囊点击热区小于 48dp。 |
| **M-13** | 构建/混淆/依赖 | `app/proguard-rules.pro`；`app/build.gradle.kts`；`gradle/libs.versions.toml`；`app/lint-baseline.xml`；`README.md`；`ROADMAP.md` | 30 处遗留 `@Keep` 阻碍 DTO 混淆裁剪；`proguard-rules.pro` 含十余条无用/重复规则（`Preference`、`android:onClick`、`native`、宽泛 `-dontwarn kotlin.**`、与 Retrofit 3/Wire 重复的规则）；`jetbrains-annotations`/`kotlin-stdlib` 直接依赖冗余、`api(libs.wire.runtime)` 应为 `implementation`、`compose-materialIconsExtended` 377 处拉高 DEX 体积；`lint-baseline.xml` 积压 333 条（144 `UnusedResources`、39 条已修复）；`README.md`（仍写 Gradle 8.14.5 / AGP 8.13.2 / `minSdk = 21` / `targetSdk = 35`）与 `ROADMAP.md` 严重过时；CI 4 次串行 `./gradlew` 且无单测/Lint/APK 体积回归门禁。 |
| **M-14** | 测试质量 | `JobServiceUtilTest.kt`、`BlockFilterTest.kt`、`AppDatabaseManagerTest.kt`、`TiebaDnsTest.kt`、`AccountUtilTest.kt`、`SystemClock.java` | 存在零生产代码/同义反复测试（如测 `Math.random()`、测 Kotlin `Regex`）、无断言测试、4 处真实 `Thread.sleep` + 实时时钟脆弱测试（`TiebaDnsTest` / `DateTimeUtilsTest`）、0 处使用 `runTest`、`AccountUtilTest` 缺少 `@After` 重置污染全局状态、`SystemClock.sleep` 吞中断标志、以及多处脆弱反射单测。 |

---

## 6. Low 与 Optional 改进项

### 6.1 Low 级（死代码清理、细节缺陷与卫生）
1. **死代码与僵尸逻辑清理**（需人工确认后删除）：
   - `utils/AppDatabaseManager.kt:32, 75-101, 167-285`（~180 行）：LitePal 时代 `CURRENT_DB_VERSION = 41`、`configurePragmas(SQLiteDatabase)`、`ensureIndexes` 等 0 生产调用（仅旧测试引用）。
   - `utils/QuickPreviewUtil.kt:84-116, 145-171, 223-240` + `api/models/ForumPageBean.kt`（385 行）+ `api/models/ThreadContentBean.kt`（199 行）+ `TiebaJsonSerializers.kt:105-136, 250-290`：`getPreviewInfo` 0 生产调用，关联旧模型与 3 个 Serializer 为死代码。
   - `api/caster/ICaster.java`（0 引用）、`BlockManager.localMutationGeneration`（只写不读）、`OAIDGetter.kt:17-26`（`!App.Config.inited` 不可达）、`App.kt:61-68`（`setWebViewPath` 仅主进程调用恒为 `false`）、`SystemBarsHelper.kt:32-39`（`minSdk = 26` 后 `compositeBlackScrim` 为死代码）、`ui/common/theme/compose/Color.kt:5-8`（遗留 `Purple200` 等模板色）、`Images.kt:13`（未用导入）。
2. **局部健壮性与小缺陷**：
   - `TranslucentThemeActivity.kt:108`：`cropError!!.printStackTrace()` 存在 NPE 风险。
   - `TranslucentThemeImageHelper.kt:67-73`：删除旧壁纸路径前应校验 `canonicalFile` 位于 `filesDir` 且前缀为 `background_`。
   - `network_security_config.xml:14-19`：`*.bdimg.com` 等明文 HTTP 白名单建议逐步统一升级 HTTPS 并收紧。
   - `BlockListViewModel.kt:75-82`：与 `BlockManager.addBlockValidated` 重复执行校验和去重。
   - `EditProfileCard.kt:136-139, 186, 200, 218`：`ProfileFieldGrid` 奇数子项被截断、无界 `maxWidth` 风险、`indication = null`；`BaseComposeActivity.kt:31` 废弃 `getParcelable` 改用 `IntentCompat`；`VideoPlayer.kt:48` & `NotificationPermissionBanner.kt:38` 迁移至 `androidx.lifecycle.compose.LocalLifecycleOwner`。
   - `App.kt:190-200` & `BaseActivity.kt:74`：废弃 `resources.updateConfiguration()` 建议迁至 `createConfigurationContext`；`DataStore.kt:93-102` 共享 `PreferenceSnapshotCoordinator` `StateFlow` 替代每处新建 Collector。
   - 国际化和资源：`values-v27/styles.xml` 存在乱码注释且与 `minSdk = 26` 冗余；`Theme.NewAppTheme` 设置 `windowIsTranslucent=true` 增加过度绘制；`ui/` 下 50+ 硬编码中文字符（如 `ThreadGalleryView`、`PhotoViewActivity` 中文逗号）未抽入 `strings.xml`。
   - 杂项卫生：`app/build.gradle.kts:32` 拼写 `isPerVersion` → `isPreVersion`；`gradle.properties:9-12` 移除 KAPT 遗留 `--add-exports`；`compose_stability_configuration.txt` 移除冗余 `FloorBookmark`；`.gitignore` 补充 `*.keystore`/`*.p12`/`*.aab`；`SwrCacheManager.kt:265` 替换废弃 `Thread.currentThread().id`。

### 6.2 Optional（架构演进与工程卓越）
- **文件/模块进一步瘦身**：合并 `DataStoreDelegates.kt`（207→~45 行）；将 `AccountUtil` 的存储会话管理与 Compose `CompositionLocal`/Toast 副作用解耦；将 `BlockFilterUtil.kt`（751 行）拆为 `RegexSafetyAnalyzer` 与 `BlockRuleValidator`。
- **遗留 View 体系退场**：将最后 2 个 XML Activity（`AppFontSizeActivity`、`TranslucentThemeActivity`）与 3 个 XML 弹窗迁至 Compose，完成后即可卸载 `sketch-view`、`google-material`（及逐步评估 `appcompat`）进一步瘦身 APK。
- **CI 与可观测性**：`build.yml` 改为单次组合任务或并行 Job，失败时 `always()` 上传 JUnit/Lint 报告，引入 APK 体积与 `compose_metrics` 预算门禁；Telegram 通知改用 `curl -K -` 避免 `BOT_TOKEN` 进入进程 argv；新增 `docs/decisions/` ADR 记录 Room/Serialization/M3/R8 架构决策；补充 `androidx.baselineprofile` 冷启动/列表预热配置。

---

## 7. 分阶段修复优先级路线图

| 阶段 | 目标与包含项 | 验收门禁 |
| :--- | :--- | :--- |
| **P0（发版阻断，1–2 天）** | **Critical-01**（Room `v41 -> v42` 显式迁移 + `exportSchema = true` + 去破坏性回退）、**Critical-02**（`Account.toEncryptedCopy()` 改为 `copy()` 保留 `id`）、**Critical-03**（剪贴板 `/p/` 安全解析 + `BaseActivity` 异常处理器）、**High-06**（CI `Setup Keystore` 阻断 `pull_request` + JitPack 作用域限定） | `MigrationTestHelper` 覆盖 LitePal v41 夹具全绿；`AccountUtil` 更新与迁移单测全绿；`testDebugUnitTest` + `assembleRelease` 通过 |
| **P1（高危稳定与安全，3–5 天）** | **High-01**（`:oksign` 跨进程整治/合并）、**High-02**（`FlowCallAdapter` `call.clone()`）、**High-03**（`OKSignService` 单吧失败与 FGS 状态机）、**High-04**（`BaseViewModel` `DROP_OLDEST`）、**High-05**（`WebResourceInterceptor` 去 Cookie + 默认关内置 WebView）、**High-07**（`res/raw/keep.xml` + 消除反射）、**High-08**（移除 `WebViewHelper` 主线程预热 + 清理主线程 Room/I/O 与 `allowMainThreadQueries`） | Clean `assembleRelease` 验证 `resources.txt`/核心页面实机正常；`StrictMode` 主线程磁盘读零告警；新增网络与安全单测全绿 |
| **P2（UI/性能/测试补齐，1 周）** | **High-09**（视频控制器与缓存限流）、**High-10**（`PickMediasContract` 去单例状态）、**High-11**（`NavSerializer` 去全量 Proto、`PhotoViewActivity`、画廊重试）、**High-12**（M3 暗色/OLED Token 与热榜对比度）、**High-13**（Serializer 委托修复与全量单测）、**High-14**（ViewModel/Interceptor/Repository/BlockRuleMatcher 测试补齐） | 13/13 自定义 Serializer 与 4/4 Repository 有单测；OLED 暗色与浅色热榜视觉对比度达标；Compose 稳定性零退化 |
| **P3（技术债与文档清理，持续）** | **M-01 ~ M-14**、**Low** 死代码清理（确认后删）、`lint-baseline.xml` 清零（优先清理 39 条已修复项与 144 条 `UnusedResources`）、更新 `README.md` & `ROADMAP.md`、拆分遗留 View 页面 | `lintDebug` Warning 持续下降，文档与 `libs.versions.toml`/`build.gradle.kts` 100% 同步 |
