# TiebaLimp 4.1.0 代码审查与优化建议

> 审查基准：`master` 分支 `55fd2d7f`（`versionName = 4.1.0`，`versionCode = 410000`）  
> 审查方式：基于 `agent-skills`（五维审查 / 安全加固 / 性能优化 / 测试与 CI 规范）与 `swarm` 多智能体协同审查（`arch-reviewer`、`sec-auditor`、`perf-auditor`、`test-verifier`），并结合 Windows 本地 Gradle 单测、Lint 与 `androidTest` 编译实测。  
> 报告日期：2026-12-11  

---

## 1. 总体结论与构建实况

相比 4.0-dev 快照，TiebaLimp 4.1.0 已在多个基础痛点上取得实质性进展：修复了 `DataStore` 隐式默认值覆写、统一了 `HistoryUtil` 的 `(data, type)` 查询键与 `incrementCount` 隔离、清除了 `BaseViewModel.send` 与 `ReplyPage` 的敏感日志、引入了 `DraftHelper` 互斥锁与 `ReplyOutboxCoordinator` 离线发件箱、将 `OKSignService` 迁离已废弃的 `IntentService`，并落地了 `SwrCacheManager`、`PreferenceSnapshotCoordinator`、`AppDatabaseManager` WAL 调优与 `ThreadScrollAnchorRegistry`。

但当前代码库仍存在 **6 项 Critical（崩溃/功能错乱/资源泄漏）、2 项 High（凭据明文回退/WebView 组件重定向与域名绕过）** 以及若干结构性工程债务；同时 `lintDebug` 与 `androidTest` 因 Compose BOM 配置缺失处于不可解析状态。

### 1.1 本地构建与验证实测结果

| 检查命令 | 结果 | 耗时 | 关键观察 |
| :--- | :--- | :--- | :--- |
| `.\gradlew.bat testDebugUnitTest --stacktrace --console=plain` | **PASS**（第 3 次运行） | `2m 1s` | 共 **37 个测试套件、170 个测试、0 失败、0 错误、0 跳过**。但冷启动前两次并行构建分别因 KAPT/KSP 竞态（缺失 `TiebaApi_GetInstanceFactory.java`）与 `:app:transformDebugClassesWithAsm` 目录清理竞争失败（已核查 Kaspersky `avp.com` 日志无拦截）。 |
| `.\gradlew.bat lintDebug --console=plain` | **FAIL**（Exit `1`） | `1m 24s` | `:app:generateDebugAndroidTestLintModel` 失败：`Could not find androidx.compose.ui:ui-test-junit4:`。 |
| `.\gradlew.bat compileDebugAndroidTestKotlin --console=plain` | **FAIL**（Exit `1`） | `49s` | `:app:processDebugAndroidTestManifest` 失败，同上未解析 `androidx.compose.ui:ui-test-junit4:`。 |

> **根因定位**：`app/build.gradle.kts:176-177, 193` 中 `implementation(compose.bom)` 与 `androidTestImplementation(compose.bom)` 未包裹 `platform(...)`，导致 `debugAndroidTestRuntimeClasspath` 无法解析无版本号的 `compose.ui.test.junit4`。

---

## 2. 4.0-dev 历史 P0/P1 问题复核

| 原编号 | 模块与问题 | 4.1.0 状态 | 复核详情与残余缺口 |
| :--- | :--- | :--- | :--- |
| **P0-01** | `DataStore.kt` 初始值覆写持久化设置 | **基本修复** | `rememberPreferenceAsState`（`DataStore.kt:96-107`）已只读，写入仅通过 `rememberPreferenceAsMutableState` setter 触发。缺口：`setter` 使用组合作用域 `rememberCoroutineScope()`（`DataStore.kt:84`，弹窗立即关闭会取消写入）；`readPreference`/`getString`/`getStringSet` 与 `PreferenceSnapshotCoordinator.getOrLoadSnapshot`（第 69 行）仍保留 `runBlocking`。 |
| **P0-02** | `HistoryUtil.kt` 查询键不一致 | **基本修复** | 统一使用 `"data = ? and type = ?"` 并拆分 `incrementCount` 避免阅读进度抬高访问计数。缺口：`saveOrUpdateAsync` 在进入 `synchronized(HistoryUtil)` 前启动无序 `Dispatchers.IO` 协程，缺少旧楼层/时间戳防回退；`AppDatabaseManager.kt:75` 仅创建了非唯一索引 `idx_history_data_type`。 |
| **P0-03** | 回复正文与认证字段进入日志 | **基本修复** | `BaseViewModel.send`（`BaseViewModel.kt:62-66`）与 `ReplyPage.kt` 已移除敏感日志。残留：`ReplyViewModel.kt:135-136, 174` 仍有 `Log.i` 与 `it.printStackTrace()`，`GlobalEvent.kt:86` 仍输出完整事件对象。 |
| **P0-04** | 账号凭据被系统备份/迁移纳入 | **部分修复** | `backup_descriptor.xml` 与 `data_extraction_rules.xml` 已排除 `tblite.db*`，但遗漏 `accountData.xml`、`crash_recovery.xml`、`crash_logs/` 与 DataStore pb 文件；同时 `AccountSecurityUtil` 存在硬编码回退密钥与未加密字段问题（见 High-01）。 |
| **P1-01** | `ThreadGalleryView` 空页停止翻页 | **有残留 Bug** | 已实现 3 次空页自动暂停与 keyed `derivedStateOf`。Bug：第 3 次空页完成时 `LaunchedEffect(isLoadingMore)` 将 `autoLoadPaused` 置为 `true`，但同一提交帧内 `LaunchedEffect(shouldLoadMore, hasMore, isLoadingMore)`（`ThreadGalleryView.kt:177-181`）仍会观测到旧 `shouldLoadMore == true` 并触发第 4 次 `onLoadMore()`。 |
| **P1-02** | 阅读进度高频与乱序写入 | **部分修复** | 改为 `ThreadReadingHistoryTracker`（600ms 防抖）。缺口：`LaunchedEffect` 未包含 `currentFloor` / `isSeeLz` key，未包 `NonCancellable`，也无页面销毁时的 `DisposableEffect` 最终刷盘。 |
| **P1-03** | 草稿恢复与自动保存竞态 | **已修复** | `DraftHelper.draftMutex`、`isDraftLoaded` 与 `isReplyCompleted` 门控有效阻断竞态。微小隐患：`DraftModel.kt:57` 仅凭 `startsWith("{") && contains("\"text\"")` 识别 JSON 草稿，纯文本贴含类似片段会误判。 |
| **P1-04/05** | 正则 ReDoS 与规则导入校验/事务 | **部分修复** | 已加入 4000 字符截断、基础危险正则拦截与 JSON 去重。缺口：`BlockManager.importRulesFromJson`（`BlockManager.kt:177-186`）忽略 `LitePal.saveAll` 返回值、缺少 SQLite 事务与增删锁；`BlockListViewModel.Add` 跳过正则安全校验与去重；正则检测可被 `((a)+)+`、`(a|aa)+` 等绕过。 |

---

## 3. Critical 与 High 级问题清单（需优先修复）

### 3.1 Critical（崩溃 / 核心流程错乱 / 资源泄漏）

#### [Critical-01] `OKSigner` / `OKSignService` 双重结束回调、失败通知覆写、`mSignMax` 失效与未捕获崩溃
- **位置**：`utils/OKSigner.kt:129-229`、`services/OKSignService.kt:79-92, 281`
- **问题机制**：
  1. `SingleAccountSigner.start()` 在 `.onEmpty`（`OKSigner.kt:187-196`）和 `.onCompletion`（`210-218`）中各调用一次 `mProgressListener?.onFinish(...)`，且 `.onCompletion` 未检查 `cause == null && lastFailure == null`——导致 `.catch` 触发 `onFailure` 显示“一键签到失败”后，紧接着被 `.onCompletion -> onFinish` 覆写为“签到完成”并发送成功广播。
  2. 第 140 行在 `signData.addAll(...)` 执行前于 `map` 内部判断 `signData.size < mSignMax`，此时 `signData.size` 恒为 `0`，官方批量签到上限 `mSignMax` 从未生效。
  3. `OKSignService.kt:79-92` 在主线程协程启动 `start()` 时无 `catch` 与 `CoroutineExceptionHandler`，且多次触发 `ACTION_START_SIGN` 会并发启动多个签到实例。
- **修复建议**：移除 `.onEmpty` 内的 `onFinish`；在 `.onCompletion` 仅于 `cause == null && lastFailure == null` 时回调 `onFinish`；用 `mapIndexed` 校验 `index < mSignMax`；在 `OKSignService` 中维护单实例 `Job` 并加上 `CoroutineExceptionHandler` + `try/catch`。

#### [Critical-02] `PbPageRepository` 使用未判空的 `.first {}` 解析作者导致崩溃
- **位置**：`repository/PbPageRepository.kt:64-99`
- **问题机制**：第 65、69、76、95 行对主楼与楼中楼作者直接调用 `userList.first { user -> user.id == ... }`。当接口返回缺失对应用户（匿名、注销或残缺载荷）时直接抛出 `NoSuchElementException`，且每个楼层都会重复进行 $O(N \times M)$ 线性查找。
- **修复建议**：预先构建 `val userMap = userList.associateBy { it.id }` 并用 `userMap[authorId]` 安全读取，保留 `it.author` 兜底。

#### [Critical-03] `BaseViewModel` 状态流缺少上游异常兜底
- **位置**：`arch/BaseViewModel.kt:46-58`
- **问题机制**：`partialChangeProducer.toPartialChangeFlow(_intentFlow)` 直接链接 `.stateIn(viewModelScope, SharingStarted.Eagerly, initialState)`。一旦任意 Intent 分支遗漏 `.catch {}` 抛出异常，整条 `uiState` 流将永久终止，页面彻底失去响应。
- **修复建议**：在 `stateIn` 前增加兜底 `.catch`（记录脱敏错误并发送统一失败事件或配合 `retryWhen` 恢复），同时保持各 Producer 分支内部显式错误处理。

#### [Critical-04] `MediaPlaybackCoordinator.releaseAll()` 并发修改异常
- **位置**：`ui/widgets/compose/video/MediaPlaybackCoordinator.kt:76-85`、`DefaultVideoPlayerController.kt:399-408`
- **问题机制**：`releaseAll()` 在 `synchronized(activeControllers)` 遍历集合时调用 `controller.release()`，而 `DefaultVideoPlayerController.release()` 会立即回调 `MediaPlaybackCoordinator.unregister(this)` 移除元素。存在 2 个及以上活跃播放器时必定抛出 `ConcurrentModificationException` 并中断后续 `ExoPlayer` 释放。
- **修复建议**：在锁内执行 `val snapshot = synchronized(activeControllers) { activeControllers.toList().also { activeControllers.clear() } }`，然后在锁外逐一调用 `release()`。

#### [Critical-05] `VideoPlayer` 播放期间每 250ms 重建 `ExoPlayer`
- **位置**：`ui/widgets/compose/VideoPlayer.kt:48-56`、`ui/widgets/compose/video/VideoPlayer.kt:135-140`、`DefaultVideoPlayerController.kt:73-79, 103-108`
- **问题机制**：`VideoPlayer.kt:49` 的 `movableContentOf { ... }` 未用 `remember` 包裹；同时 `DefaultVideoPlayerController.collect` 缺少 `.distinctUntilChanged()`。播放时 `updateDurationAndPosition()` 每 250ms 更新 `_state`，导致 `collect { isFullScreen }` 持续触发 `VideoPlayer` 重组并重建 `movableContentOf` 插槽，进而触发内层 `DisposableEffect` 反复销毁重建 `ExoPlayer`。
- **修复建议**：为 `movableContentOf` 补充 `remember(videoPlayerController)`，并在 `DefaultVideoPlayerController.collect` 的 `map` 后加上 `.distinctUntilChanged()`。

#### [Critical-06] 内存回调在主线程同步执行 SQLite `TRUNCATE` Checkpoint
- **位置**：`App.kt:147-155`、`utils/AppMemoryManager.kt:63-71, 87-95, 133-145`、`utils/AppDatabaseManager.kt:223-238`
- **问题机制**：`onTrimMemory` 与 `onLowMemory` 由系统在主线程回调，`AppMemoryManager` 在 `TRIM_MEMORY_UI_HIDDEN` / `BACKGROUND` 与 `purgeAllCaches` 中直接同步调用 `@WorkerThread AppDatabaseManager.checkpoint(mode = TRUNCATE)`，存在主线程写锁阻塞与磁盘刷盘卡顿/ANR 风险。
- **修复建议**：改为通过 `AppDatabaseManager.scheduleCheckpoint(0L, CheckpointMode.TRUNCATE)` 或 `Dispatchers.IO` 异步执行。

---

### 3.2 High（安全与隐私边界）

#### [High-01] `AccountSecurityUtil` 生产硬编码 AES 密钥、明文降级及 `tbs`/`zid` 裸奔
- **位置**：`utils/AccountSecurityUtil.kt:21-25, 47-49, 86-88`、`utils/AccountExtensions.kt:8-44`、`utils/ReplyOutboxCoordinator.kt:31-32, 71`、`app/build.gradle.kts:42`
- **风险说明**：
  - `getSecretKey()` 在 `AndroidKeyStore` 异常时回退到硬编码密钥 `"TiebaLimp_Secure_Account_Key2026"`；由于 `minSdk = 21` 而 `KeyGenParameterSpec` 需要 API 23+，API 21–22 设备必定触发异常并使用该静态密钥。
  - `encrypt()` 在加解密异常时直接返回 `plaintext` 原文；`AccountExtensions.toEncryptedCopy()` 仅加密 `bduss`/`sToken`/`cookie`，未加密 `tbs` 与 `zid`；`PendingReplyItem.tbs` 亦以明文 JSON 存在 `draft` 表中。
- **修复建议**：生产构建移除静态 `fallbackKey`（仅在测试源集注入测试密钥）；`encrypt()` 失败改为 fail-closed；将 `tbs`/`zid` 纳入加密或移除出 `PendingReplyItem`（发件时从当前账号实时获取）；评估提升 `minSdk` 至 23 或在 API 21–22 使用 Keystore 之外的随机生成硬件隔离兜底方案。

#### [High-02] WebView `intent://` 任意内部组件拉起与子串域名白名单绕过
- **位置**：`ui/page/webview/MyWebViewClient.kt:40-47, 166-183`、`ui/page/webview/WebViewUtil.kt:3-14`、`utils/utils.kt:197-200`、`ui/page/webview/WebViewPage.kt:89`
- **风险说明**：
  - `MyWebViewClient.launchThirdPartyApp` 调用 `Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)` 后未清除 `component` / `selector` 与 `FLAG_GRANT_*_URI_PERMISSION`，也未捕获 `URISyntaxException`；恶意网页可构造 `intent://` 拉起应用内非导出 Activity（如 `EditProfileActivity`、`CrashRecoveryActivity`、`OKSignActivity`）或触发崩溃。
  - 内部域名判定普遍使用 `host.contains("tieba.baidu.com")` / `host.contains("wappass.baidu.com")` 及 `scheme.startsWith("http")`，可被 `tieba.baidu.com.attacker.tld` 绕过；`WebViewPage.kt:89` 未校验 `initialUrl` scheme。
- **修复建议**：解析 `intent://` 时包入 `runCatching`，清空 `component`/`selector` 与 URI 授权 Flag，禁止目标包名为 `context.packageName`；统一用精确域名及子域边界判断（`host == d || host.endsWith(".$d")`）并严格限定 `scheme == "http" || scheme == "https"`。

---

## 4. Required / Medium 工程债务汇总

### 4.1 架构、并发与代码卫生
- **Outbox 互斥锁跨越网络 I/O**（`ReplyOutboxCoordinator.kt:149-208`）：`retryItem` 与 `flushPendingReplies` 在 `mutex.withLock` 内直接挂起等待 `sender(item)` 网络响应，弱网时阻塞 `OutboxListPage` 查询与 `ReplyViewModel.enqueue`。应仅对存储状态流转加锁，网络请求移至锁外执行。
- **`ITiebaApi` 拆分未彻底**（`api/interfaces/*.kt`、`TiebaApi.kt`、`MixedTiebaApiImpl.kt`）：5 个领域子接口复制了相同的 35 行冗余 import；Hilt 模块仍只提供 `ITiebaApi`；`MixedTiebaApiImpl` 依然是 1,486 行单体 `object`。
- **残留非结构化协程与裸线程**：`CookieInterceptor.kt:24` 使用 `MainScope()`；`ImageCacheUtil.kt:25` 使用裸 `thread {}`；`TiebaDns.kt:18`、`EmoticonManager.kt:134`、`App.kt:135` 等缺少 `SupervisorJob()` 与统一异常处理器。
- **并发导入与校验漏洞**（`BlockManager.kt:177-186`、`BlockListViewModel.kt:58-73`）：`importRulesFromJson` 需纳入 SQLite 事务、检查 `saveAll` 返回值并与 `addBlock`/`removeBlock` 共享锁；抽取统一的 `validateAndNormalizeBlock()`。

### 4.2 安全与隐私配置
- **明文 HTTP 放行范围过宽**（`res/xml/network_security_config.xml:10-19`、`ForumBeanCaster.java:146,148`、`BaiduQrLoginHelper.kt:62`）：对 `tieba.baidu.com`、`tiebac.baidu.com`、`tieba.com` 全局开启 `cleartextTrafficPermitted="true"`，结合 WebView 开启 JS 存在中间人篡改风险。
- **备份排除遗漏与模型脱敏**（`backup_descriptor.xml`、`data_extraction_rules.xml`、`Account.kt`、`ReplyOutboxCoordinator.kt`）：补齐排除 `accountData.xml`、`crash_recovery.xml`、`crash_logs/` 与 `app_preferences.preferences_pb`；为 `Account` 与 `PendingReplyItem` 重写 `toString()` 脱敏。
- **ReDoS 防护盲区**（`BlockFilterUtil.kt:4-9`）：扁平正则无法识别嵌套括号 `((a)+)+`、重叠分支 `(a|aa)+` 与多段通配符 `.*a.*a.*a.*b`。建议改为括号感知 AST 校验或接入线性时间正则引擎（如 `re2j`）。
- **Release 签名回退与广播收紧**（`app/build.gradle.kts:58-77`、`AccountUtil.kt:157,218`、`NotifyJobService.kt`、`BootCompleteSignReceiver.kt`、`AndroidManifest.xml:21`）：禁止 `release` 在无 keystore 时回退 `debug` 签名；内部广播补充 `.setPackage(packageName)`，常规 PendingIntent 改为 `Immutable`；移除无实际调用的 `REQUEST_INSTALL_PACKAGES` 权限。

### 4.3 Compose / UI 与存储性能
- **`ThreadPage` 重组与流订阅开销**（`ThreadPage.kt:95-182`、`arch/Extensions.kt:50-70`、`arch/ComposeHolder.kt:14-42`）：20 个 `collectPartialAsState` 把未实现 `equals`/`hashCode` 的 `ImmutableHolder` 传入 `key3 = initial`，每次重组都会取消并重启 `produceState`（且对纯状态属性多余地 `.flowOn(Dispatchers.IO)`）。
- **Compose 稳定度与列表 `key` 缺失**：`Search.kt:171`、`SearchForumPage.kt:167`、`SearchUserPage.kt:174`、`HotPage.kt:311,342`、`ReplyPanels.kt:70`、`PrefsScreen.kt:46` 缺少 item `key`；`ThreadReadingLayout`/`ThreadPageMenuSheetContainer` 传入原生 `List`；`EmoticonUtil.kt:144` 无 `#(` 时仍分配 `AnnotatedString.Builder`。
- **滚动暂停解码为死代码**（`AppSketchFactory.kt:46,53`、`PersonalizedPage.kt:169-176`）：`PauseLoadWhenScrollingDrawableDecodeInterceptor.scrolling` 全局从未置位；`LazyListImagePreloadEffect` 以 `items` 为 `LaunchedEffect` key 导致翻页频繁重置；`ImageCacheUtil` 读取路径（`cacheDir`）与清理路径（`externalCacheDir`）不一致。
- **冷启动主线程 I/O 与已废弃 UI 库**：`App.onCreate` 同步调用 `AccountUtil.init`（LitePal 读库/迁移）、`PreferenceSnapshotCoordinator.getOrLoadSnapshot` 首次读取触发 `runBlocking` 迁移、主线程 `IdleHandler` 调用 `WebSettings.getDefaultUserAgent`；`accompanist-systemuicontroller`/`insets-ui` 与 `immersionbar` 仍未迁移至原生 `enableEdgeToEdge()`。
- **磁盘缓存无上限与全表扫描**：`SwrCacheManager` L2（`filesDir/swr_cache/*.swr`）无容量上限和定时清理；`DraftHelper.cleanExpiredDrafts`/`getAllDrafts` 与 `LitePalDraftOutboxStore` 频繁全表反序列化 `Draft`；`DatabaseMaintenanceCoordinator` 缺少对 `ThreadSnapshot` 的过期裁剪。

### 4.4 测试体系与 CI 门禁
- **测试覆盖结构失衡**：当前 37 个单测中约 25 个聚焦常量、空上下文安全或数据类 JSON 往返（另有 1 处反射探测）；测试依赖仅含 `junit:4.13.2`，缺少 `kotlinx-coroutines-test`、`mockk`、`robolectric`/`mockwebserver`。
- **高风险未覆盖路径**：`OKSigner`/`OKSignService`、`AccountSecurityUtil` 真实失败降级与 `AccountUtil` 数据库迁移、`BlockRuleMatcher` 匹配与事务导入、`MediaPlaybackCoordinator.releaseAll()` 多播放器并发、`ThreadViewModel`/`ReplyViewModel` 状态流与 Outbox、`MyWebViewClient` 安全边界。

---

## 5. 分阶段优化路线图

1. **阶段一（立即止血 — 构建与 Critical 修复）**
   - [ ] 修复 `app/build.gradle.kts` Compose BOM `platform(...)` 声明，恢复 `lintDebug` 与 `compileDebugAndroidTestKotlin`。
   - [ ] 修复 `OKSigner` 双重 `onFinish` / `mSignMax` 索引判断及 `OKSignService` 异常与重入保护。
   - [ ] 修复 `PbPageRepository` `userList.associateBy` 安全查找与 `BaseViewModel` 流异常边界。
   - [ ] 修复 `MediaPlaybackCoordinator.releaseAll()` 快照释放与 `VideoPlayer` `remember(movableContentOf)` + `distinctUntilChanged()`。
   - [ ] 将 `AppMemoryManager` 的 `TRUNCATE` checkpoint 移出主线程。
2. **阶段二（安全与并发加固）**
   - [ ] 移除 `AccountSecurityUtil` 生产静态密钥与明文回退，加密 `tbs`/`zid` 并剥离 Outbox 中的 `tbs`。
   - [ ] 修复 `MyWebViewClient` `intent://` 组件/权限清洗与精确域名边界，收紧 `network_security_config.xml` 与备份排除规则，取消 `release` 的 debug 签名兜底。
   - [ ] 解耦 `ReplyOutboxManager` 的网络互斥锁，修复 `ThreadGalleryView` 第 4 次空页触发与 `ThreadReadingHistoryTracker` 退出刷盘。
3. **阶段三（性能、架构与工程化长治）**
   - [ ] 修复 `collectPartialAsState` 重启与 `ImmutableHolder` 相等性，补齐列表 `key`、接入 `PauseLoadWhenScrolling` 滚动绑定与 `SwrCacheManager` 磁盘上限。
   - [ ] 清理 `MixedTiebaApiImpl` 委托拆分、统一 `@ApplicationScope`，逐步移除 `accompanist` 与 `immersionbar`。
   - [ ] 升级测试栈并在 `.github/workflows/build.yml` 强制门禁 `testDebugUnitTest`、`lintDebug` 与 `compileDebugAndroidTestKotlin`。
