# <p align="center">TiebaLimp</p>
<p align="center">
    <a href="https://github.com/vusiif/TiebaLimp/actions/workflows/build.yml">
        <img alt="Build Status" src="https://github.com/vusiif/TiebaLimp/actions/workflows/build.yml/badge.svg?branch=master">
    </a>
    <a href="https://github.com/vusiif/TiebaLimp">
        <img alt="License" src="https://img.shields.io/badge/license-GPLv3-blue.svg">
    </a>
</p>

**TiebaLimp** 是一款基于 **Kotlin + Jetpack Compose (Material 3)** 构建的现代化、高性能、高颜值的非官方百度贴吧 Android 客户端（继承并演进自 Tieba Lite 4.0 分支）。

---

## 🌟 核心特性 (Features)

* **📖 帖内阅读进度记忆与续读胶囊**：离开帖子自动记录阅读进度；二次进入时智能弹出“上次读到第 N 楼”悬浮胶囊，一键平滑跳转。
* **📑 楼层书签与抽屉面板**：可在任意楼层菜单中一键添加自定义备注书签；抽屉面板统一归档，多楼层快速对比与跳转。
* **🛡️ 高级黑名单与多维过滤矩阵**：
  * 支持 **关键词**、**正则表达式**、**吧内等级门限**、**IP 归属地** 与 **用户 UID/用户名** 多重规则；
  * 支持规则一键 JSON 复制导出、粘贴导入与防重复校验；
  * 内置 AST 危险正则预检、有界步数/超时保护与 4000 字 ReDoS 截断防护。
* **🖼️ “只看图”画廊瀑布流**：双列自适应瀑布流快速浏览帖内所有高分辨率图片，支持楼层徽章标记、点击查看大图与一键定位至正文楼层。
* **🌌 Edge-to-Edge 沉浸、Material 3 与纯黑 OLED**：
  * 全量迁移至 **Jetpack Compose Material 3** 与动态调色板，支持 AMOLED `#000000` 纯黑分层与 WCAG 2.1 AA 热榜对比度；
  * Android 14+ 预测性返回手势（Predictive Back Gesture）与系统栏无缝渗透。
* **🔒 隐私与数据安全加固**：
  * `Room 2.8.5`（WAL 模式 + 显式 schema 导出与 `LitePal v41 → Room v42` 无损迁移）+ `AndroidKeyStore` AES-GCM 账号凭据加密（fail-closed）；
  * 排除系统云备份与设备跨机迁移对本地凭据数据库的提取；
  * WebView 域名边界校验、认证域名 Cookie 隔离与崩溃日志敏感凭据自动脱敏。

---

## 🛠️ 构建与开发 (Build & Setup)

* **技术栈与开发环境**：
  * **JDK**：17
  * **Android SDK**：`compileSdk = 37.1` / `minSdk = 26` / `targetSdk = 37`
  * **构建工具**：Gradle `9.8.1` + AGP `9.5.0` + Kotlin `2.3.20` + KSP2 `2.3.16`
  * **核心框架**：Jetpack Compose BOM `2026.12.00` (Material 3)、Hilt `2.61`、Room `2.8.5`、`kotlinx.serialization` `1.12.0`、Wire `7.2.1`、OkHttp `5.5.1`、Retrofit `3.0.0`、Sketch `4.7.0`、ZoomImage `1.7.0`

```bash
# 编译检查（Kotlin + KSP）
./gradlew compileDebugKotlin

# 运行本地单元测试
./gradlew testDebugUnitTest

# 编译仪器测试（含 Room 迁移测试）
./gradlew compileDebugAndroidTestKotlin

# 运行 Android Lint 静态检查
./gradlew lintDebug

# 打包 Debug / Release APK（含 R8 Full Mode 与优化资源裁剪）
./gradlew assembleDebug
./gradlew assembleRelease

# 国内网络环境可按需启用镜像（默认关闭）
./gradlew assembleDebug -PuseAliyunMirrors=true
```

---

## 📜 声明与致谢 (Credits & Disclaimer)

* 本项目为非官方客户端，源码及构建产物仅供个人技术研究与学习交流使用，严禁用于任何商业用途。
* 感谢原项目 [HuanCheng65/TiebaLite](https://github.com/HuanCheng65/TiebaLite) 的卓越设计与开源贡献。
* 友情链接与依赖协议项目：
  * [Starry-OvO/aiotieba](https://github.com/Starry-OvO/aiotieba)
  * [n0099/tbclient.protobuf](https://github.com/n0099/tbclient.protobuf)
