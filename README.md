<p align="center">
  <img src="https://raw.githubusercontent.com/17hwliao/zadix/main/docs/assets/readme-mark.svg" width="88" height="88" alt="Zadix" />
</p>

# Zadix · Android 专注开屏广告跳过工具

<p align="center">
  <a href="https://github.com/17hwliao/zadix/releases/tag/v1.1.0"><img alt="版本 v1.1.0 Build 34" src="https://img.shields.io/badge/version-v1.1.0%20Build%2034-1D4ED8" /></a>
  <a href="https://github.com/17hwliao/zadix/releases/tag/v1.1.0"><img alt="Android 14+ 支持" src="https://img.shields.io/badge/Android-14%2B%20(API%2034%2B)-0F766E" /></a>
  <a href="LICENSE"><img alt="许可证 Apache-2.0 与 GPL-3.0" src="https://img.shields.io/badge/license-Apache--2.0%20%2F%20GPL--3.0-1B2230" /></a>
  <a href="https://github.com/17hwliao/zadix/stargazers"><img alt="GitHub Stars" src="https://img.shields.io/github/stars/17hwliao/zadix?color=1D4ED8" /></a>
  <a href="https://github.com/17hwliao/zadix/releases"><img alt="GitHub Downloads" src="https://img.shields.io/github/downloads/17hwliao/zadix/total?color=0F766E" /></a>
</p>

**Zadix** 是一款面向 **Android 14+** 的轻量级开源开屏广告跳过工具（约 **3.0 MB**）。应用采用**仅开屏执行引擎**，只在应用启动窗口内识别并点击受支持的跳过控件，彻底避免误触信息流或视频占格卡片；内置 **Zadix 专属控制中心快捷磁贴**、可选快速启动重连能力以及本地 `.zadixsource` 资料包导入/分享，所有规则与开关均在设备本地处理，**零内置第三方规则总包与外链订阅源**。

<p align="center">
  <strong><a href="https://github.com/17hwliao/zadix/releases/tag/v1.1.0">下载 v1.1.0 APK</a></strong>
  · <a href="#highlights">核心亮点</a>
  · <a href="#start">快速上手</a>
  · <a href="#faq">常见问题</a>
  · <a href="#english">English Overview</a>
</p>

> **边界与合规声明**：Zadix 仅作为本地无障碍开屏工具发布，不内置也不联网拉取任何第三方规则订阅源；所有社区规则均由用户自行通过本地 `.zadixsource` 资料包导入与管理。完整 APK 链接了移植自 GKD 的 GPL-3.0 引擎，对外分发遵循 GPL-3.0。

### 界面与视觉预览

<p align="center">
  <img src="https://raw.githubusercontent.com/17hwliao/zadix/main/docs/assets/social-preview.png" width="820" alt="Zadix v1.1.0 产品横幅：Android 14+ 专注开屏广告跳过、按应用控制、专属控制中心磁贴与本地资料包" />
</p>

<table>
  <tr>
    <td valign="top" width="50%"><img src="https://raw.githubusercontent.com/17hwliao/zadix/main/docs/screenshots/overview.png" width="400" alt="Zadix v1.1.0 Android 应用概览页截图：蓝白分镜设计、实时开屏防护状态与 Zadix 专属快捷磁贴入口" /><br /><sub>Zadix v1.1.0 概览页：实时防护主卡、Zadix 专属控制中心磁贴与最近动作反馈</sub></td>
    <td valign="top" width="50%"><img src="https://raw.githubusercontent.com/17hwliao/zadix/main/docs/screenshots/opening-rules.png" width="400" alt="Zadix v1.1.0 开屏广告管理页面截图：展示本机匹配应用列表与单个应用开关控制" /><br /><sub>Zadix v1.1.0 开屏广告管理页：按本机已安装应用单独启停，清爽直观</sub></td>
  </tr>
</table>

<a id="highlights"></a>

## 核心亮点

| 使用场景 | 提供的能力与设计 |
| :--- | :--- |
| 专注开屏、不打扰日常浏览 | 开屏引擎仅编译并执行「开屏广告」规则组，且严格限定在应用启动 15 秒窗口内扫描；不介入 X、哔哩哔哩等信息流或视频占格卡片，杜绝误点与后台持续轮询耗电。 |
| 规则库主次清晰、按应用可控 | 规则库突出「开屏广告」一级主管理入口，支持按本机已安装应用逐个开关；全屏、局部、分段、综合与其他规则在目录中明确标注「仅展示」，入口前即清晰传达边界。 |
| Zadix 专属控制中心快捷磁贴 | 内置专属 `Z` 盾牌图标磁贴「Zadix 跳过」，下拉控制中心即可一键暂停、恢复或重连，长按直达应用；支持 ColorOS 动态状态标签显示，并可选配合 `WRITE_SECURE_SETTINGS` 实现一键秒启自愈。 |
| 本地 `.zadixsource` 资料包迁移 | 所有规则正文、应用开关与排除项均保存在设备本地，支持导入、保存或分享单个 `.zadixsource` ZIP 资料包（经体积、条目与语法校验），详见 [资料包格式](source-engine/README.md)。 |
| 极致轻量化与蓝白分镜界面 | v1.1.0 彻底移除冗余系统清理与无线 ADB 依赖，正式签名 APK 体积压缩至约 **3.0 MB**；前端采用浅灰白与钴蓝漫画分镜设计，配斜切方向转场、轻触音效与完整键盘/无障碍适配。 |

<a id="download"></a>

## 下载与校验

**v1.1.0（Build 34）** · Android 14 或更新版本 · 正式签名包约 **3.0 MB**

- [下载 Zadix-1.1.0-build34.apk](https://github.com/17hwliao/zadix/releases/download/v1.1.0/Zadix-1.1.0-build34.apk) · [SHA-256 校验](https://github.com/17hwliao/zadix/releases/download/v1.1.0/SHA256SUMS-build34.txt) · [示例资料包](https://github.com/17hwliao/zadix/releases/download/v1.1.0/Zadix-Example.zadixsource) · [发布说明](https://github.com/17hwliao/zadix/releases/tag/v1.1.0)
- 旧版正式签名包可直接覆盖升级；调试签名包需先在「规则库」保存 .zadixsource 资料包，再卸载重装正式版。

<a id="start"></a>

## 快速上手

直接前往 [v1.1.0 Release](https://github.com/17hwliao/zadix/releases/tag/v1.1.0) 下载 `Zadix-1.1.0-build34.apk` 安装（旧版正式签名包可直接覆盖升级）。如需本地构建或启动浏览器预览（需 JDK 17、Android SDK 36.1 与 Node.js）：

```powershell
# 1. 运行 Android 单元测试、Release Lint 与正式 APK 构建
.\gradlew.bat :testDebugUnitTest :source-engine:jvmTest :lintRelease :assembleRelease

# 2. 启动本地前端交互预览（浏览器访问 http://127.0.0.1:4173/）
node preview.cjs 4173
```

<a id="boundaries"></a>

## 工程边界与可核验保证

| 环节 | 可核对的证据 | 异常与安全兜底 |
| :--- | :--- | :--- |
| 无障碍权限与防误点护栏 | `RuleSession` 在提交点击前实时刷新节点与屏幕边界，并显式拦截含密码、验证码、支付确认、隐私协议等敏感弹窗与动作按钮。 | 命中敏感提示或节点位置抖动时立即放弃点击，不执行任何无障碍手势。 |
| 网络访问与隐私边界 | WebView CSP 仅允许 `self` 与 `https://api.github.com`，原生层仅在用户主动点击「检查更新」时请求本项目 GitHub Releases API。 | 无统计上报、无云端同步、无内置第三方订阅拉取；离线状态完整可用。 |
| 可选快速启动权限（WRITE_SECURE_SETTINGS） | 仅当用户手动通过 ADB 显式授予时启用磁贴/按钮一键重连，且带重连代次与取消保护。 | 未授权或权限被回收时自动平滑回退到系统无障碍设置页引导，不影响核心使用。 |
| 资料包校验与发版防泄漏 | `.zadixsource` 导入前严格校验 ZIP 清单、16 MiB 解压上限与选择器语法；仓库配备 `tools/release_guard.py` 密钥扫描与 SHA-256 校验。 | 资料包损坏或包含非法条目时拒绝替换现有配置，保留原可用规则。 |

<a id="faq"></a>

## 常见问题（FAQ）

**为什么 Zadix 只跳过开屏广告，而不去拦截信息流里的小广告卡片？**

信息流与视频占格卡片常与正常内容节点结构相近，持续全天候扫描不仅增加无障碍开销，也更容易出现误点。Zadix 将引擎聚焦在启动后 15 秒内的「开屏广告」规则组，用更快的开屏响应速度和更低的误触率换取稳定的日常体验。

**Zadix 会内置第三方规则总包或联网下载订阅吗？**

不会。为了保持轻量、隐私安全与开源合规，Zadix 仓库与 APK 仅内置极少量受控测试样本及指定场景规则，不包含任何第三方总包或在线订阅地址。用户可在「规则库」手动导入自己准备的 `.zadixsource` 资料包，或在多台设备间保存与分享。

**如何添加「Zadix 跳过」顶部磁贴，以及如何开启一键秒启（快速启动）？**

在应用「概览」或「使用指南」点击「添加磁贴」并按系统弹窗确认，即可在控制中心添加专属「Zadix 跳过」磁贴。若希望在系统回收无障碍后点一下磁贴直接重连（可选能力），可在电脑连接 ADB 后手动授予权限：`adb shell pm grant com.ahuamiao.adprotection android.permission.WRITE_SECURE_SETTINGS`；不授权也可正常跳转系统设置开启。

**Zadix 与 GKD 是什么关系，开源许可证怎么遵守？**

Zadix 的 [source-engine](source-engine/) 规则引擎模块移植并修改自 [GKD](https://github.com/gkd-kit/gkd)（GPL-3.0），完整来源说明见 [THIRD_PARTY_NOTICES.md](source-engine/THIRD_PARTY_NOTICES.md)。17hwliao 独立编写的外壳与前端源码按 Apache-2.0 授权，而包含并链接该引擎的完整 APK 与整体分发严格遵循 **GPL-3.0** 开源。

<a id="english"></a>

## English Overview

**Zadix** is a lightweight, local-first Android 14+ (API 34+) open-source splash-ad skipper (~3.0 MB signed APK). Unlike broad screen-automation tools that keep polling in-feed content, Zadix restricts execution strictly to opening-screen (`开屏广告`) rule groups within a 15-second launch window, offering per-app toggles, a dedicated Quick Settings tile (`Zadix 跳过`), optional `WRITE_SECURE_SETTINGS` one-tap reconnect, and offline `.zadixsource` rule-pack import/export. Zero third-party rule bundles or remote subscription endpoints are hardcoded. Original host/UI code is licensed under Apache-2.0; the rule engine under `source-engine/` is ported from GKD under GPL-3.0, and the complete distributed APK is governed by GPL-3.0.

## 数据与许可

- 规则资料、设备应用列表与应用开关均在设备本地处理。主动点击「检查更新」时仅访问本项目的 GitHub Releases；资料包仅在手动选择后导入或导出。
- 17hwliao 有权单独授权的原创外壳与界面源码采用 [Apache-2.0](LICENSE)。
- 从 GKD 移植并修改的 [source-engine](source-engine/) 规则引擎模块继续采用 [GPL-3.0](source-engine/LICENSE)，完整来源与版权声明见 [第三方源码声明](source-engine/THIRD_PARTY_NOTICES.md)。
- 当前 APK 编译并链接了该引擎；对外分发包含该引擎的完整应用时，须按 **GPL-3.0** 提供对应源码并保留许可声明。单独复用独立的 Apache-2.0 代码时，须排除该引擎及其衍生代码。
- [独立广告样本](fixture/README.md) 可用于在隔离模拟器上验证无障碍点击与关闭确认链路。
