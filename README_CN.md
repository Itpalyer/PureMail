<div align="center">

# PureMail

**纯净、现代、注重隐私的原生 Android 通用邮箱客户端 · 兼容 Thunderbird 桌面端扫码同步与多模型 AI 助手**

[English](README.md) | **简体中文**

[![Release](https://img.shields.io/github/v/release/Itpalyer/PureMail?style=flat-square&color=1677FF)](https://github.com/Itpalyer/PureMail/releases)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg?style=flat-square)](LICENSE)
[![Platform](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)

</div>

---

## 核心特性

- **100% 兼容 Thunderbird 桌面端扫码同步（Version 1 协议）**：内置 CameraX + ZXing 实时扫码器，支持单码与多码分片自动合并，秒级导入桌面端全部邮箱账号与服务器配置。
- **高可靠通用邮件协议引擎**：基于 **Eclipse Angus Mail**（IMAP / POP3 / SMTP），开箱适配海外主流邮箱（Gmail / Outlook / iCloud / Yahoo / 自建邮局）与国内主流邮箱（QQ 邮箱、网易 163/126 自动发送 RFC 2971 `IMAP ID`、139 邮箱、GBK/GB18030 乱码自动兜底、RFC 2231/2047 中文附件名解码）。
- **Room SSOT 单一数据源 + 离线操作队列**：所有已读/未读、星标、移动、归档、删除、撤销删除、彻底删除与发信操作均先乐观更新本地数据库并入队，再由同步引擎单连接批量回写服务器，支持无漏信 UID 差集分页加载历史邮件。
- **现代 Material 3 视觉与流畅交互**：
  - 内置 4 套全局外观主题：**跟随系统**、**白天**、**黑夜**、**护眼模式**；
  - 支持 **简体中文 / English** 双语界面，安装启动时自动跟随本机系统语言，并可在设置中随时免重启切换；
  - 双栏账号/文件夹抽屉、毛玻璃悬浮顶栏、收件箱顶部下拉与底部上拉悬空加载、`HorizontalPager` 邮件详情顺滑左右切信、多维度可自由组合的邮件聚合模式、独立**附件中心**与**联系人管理**。
- **隐私优先的安全 HTML 渲染**：
  - Jsoup XSS 清洗、1×1 追踪像素剥离、远程图片默认拦截 + 同源域名白名单、`cid:` 内嵌图流式加载、宽邮件自适应等比缩放与双指捏合缩放、护眼深色阅读模式、Punycode 外链安全确认。
- **多模型在线 AI 邮件助手**：
  - 支持自主接入 **DeepSeek**、**OpenAI**、**Claude（`/v1/messages` 原生协议）** 及自定义 OpenAI 兼容接口，各服务商 API Key 独立经 Android Keystore AES-256-GCM 加密存储；
  - **保留排版 DOM 原位翻译**：仅替换 HTML 可见文本节点，完整保留邮件内的图片、表格、按钮与原版排版；
  - 支持一键 **AI 邮件总结** 与写信 **AI 智能命名**。
- **GitHub Releases 一键检查更新**：在「设置 → 检查更新」中直连 GitHub Releases 检查最新版本并下载新安装包。

---

## 下载安装

前往 [GitHub Releases](https://github.com/Itpalyer/PureMail/releases) 页面下载最新版本的 `PureMail<版本号>.apk` 安装体验。

---

## 模块架构

PureMail 采用纯 Kotlin + Jetpack Compose + MVVM + 单向数据流（UDF）+ Hilt 依赖注入的 6 模块清晰架构：

```text
puremail/
├── app/                   # Compose UI 页面、导航、ViewModel、多模型 AI 服务与 GitHub 更新检查
├── core/
│   ├── model/             # 纯 Kotlin 领域模型与多维筛选引擎
│   ├── designsystem/      # Material 3 四套主题（随系统/白天/黑夜/护眼）、双语支持与通用组件
│   ├── database/          # Room SSOT 数据库与 DAO、DataStore 设置仓库、AES-256-GCM 凭据加密
│   └── mail-engine/       # Angus Mail 协议引擎、MIME 提取器、HtmlSanitizer、DOM 原位翻译助手
└── feature/
    └── tb-qrcode/         # Thunderbird QR Version 1 解析器、多分片合并与 CameraX/ZXing 扫码器
```

---

## 本地构建

### 环境要求
- **JDK 21**（或 JDK 17+）
- **Android SDK**（`compileSdk = 36`，`minSdk = 26`，`targetSdk = 35`）

### 编译与测试命令
```bash
# 编译 Debug 安装包（产物路径：app/build/outputs/apk/debug/PureMail<版本号>.apk）
./gradlew :app:assembleDebug

# 运行全部单元测试
./gradlew :core:model:test testDebugUnitTest
```

---

## 致谢

PureMail 在协议兼容性、离线队列与渲染体验上参考并致谢以下优秀开源项目：
- [Thunderbird for Android](https://github.com/thunderbird/thunderbird-android)（Apache-2.0）—— 扫码同步协议与 HTML 清洗规范
- [FairEmail](https://github.com/M66B/FairEmail)（GPL-3.0）—— Room SSOT 离线操作队列与邮箱服务器兼容经验
- [Proton Mail Android](https://github.com/ProtonMail/android-mail)（GPL-3.0）—— 纯 Kotlin + Compose 架构与 WebView 渲染实践

---

## 开源协议

本项目基于 [Apache License, Version 2.0](LICENSE) 开源。
