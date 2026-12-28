<p align="center">
  <img src="https://raw.githubusercontent.com/17hwliao/zadix/main/docs/assets/readme-mark.svg" width="88" height="88" alt="Zadix" />
</p>

# Zadix · Android 开屏跳过与按应用白名单广告治理

<p align="center">
  <a href="https://github.com/17hwliao/zadix/releases/tag/v1.2.0"><img alt="版本 v1.2.0 Build 35" src="https://img.shields.io/badge/version-v1.2.0%20Build%2035-1D4ED8" /></a>
  <a href="https://github.com/17hwliao/zadix/releases/tag/v1.2.0"><img alt="Android 14+ 支持" src="https://img.shields.io/badge/Android-14%2B%20(API%2034%2B)-0F766E" /></a>
  <a href="LICENSE"><img alt="许可证 Apache-2.0 与 GPL-3.0" src="https://img.shields.io/badge/license-Apache--2.0%20%2F%20GPL--3.0-1B2230" /></a>
  <a href="https://github.com/17hwliao/zadix/stargazers"><img alt="GitHub Stars" src="https://img.shields.io/github/stars/17hwliao/zadix?color=1D4ED8" /></a>
  <a href="https://github.com/17hwliao/zadix/releases"><img alt="GitHub Downloads" src="https://img.shields.io/github/downloads/17hwliao/zadix/total?color=0F766E" /></a>
</p>

**Zadix** 是一款面向 **Android 14+** 的轻量级开源无障碍广告跳过工具（正式签名包约 **3.04 MiB**）。应用采用**双轨低功耗引擎**：**开屏广告**默认开启并在启动 15 秒窗口内极速跳过；**全屏 / 局部 / 分段 / 综合 / 其他规则**五类默认全部关闭，采用**按应用白名单**按需勾选（仅编译应用专属规则、屏蔽全局通配规则、强制安全节点点击与 3 秒单次分段链），绝不默认误触 X、哔哩哔哩等信息流卡片。内置 **Zadix 专属控制中心磁贴**与本地 `.zadixsource` 资料包导入/分享，**零内置第三方规则总包与在线订阅源**。

<p align="center">
  <strong><a href="https://github.com/17hwliao/zadix/releases/tag/v1.2.0">下载 v1.2.0 APK</a></strong>
  · <a href="#highlights">核心亮点</a>
  · <a href="#start">快速上手</a>
  · <a href="#faq">常见问题</a>
  · <a href="#english">English Overview</a>
</p>

> **边界与合规声明**：Zadix 仅作为本地无障碍工具发布，仓库与 APK 不内置也不联网拉取任何第三方规则总包或在线订阅源；所有扩展规则均由用户自行准备并通过本地 `.zadixsource` 导入管理。完整 APK 链接了移植自 GKD 的 GPL-3.0 引擎，对外分发遵循 GPL-3.0。

### 界面与视觉预览

<p align="center">
  <img src="https://raw.githubusercontent.com/17hwliao/zadix/main/docs/assets/social-preview.png" width="820" alt="Zadix v1.2.0 产品横幅：Android 14+ 默认开屏跳过、五类按应用白名单、专属控制中心磁贴与本地资料包" />
</p>

<table>
  <tr>
    <td valign="top" width="33%"><img src="https://raw.githubusercontent.com/17hwliao/zadix/main/docs/screenshots/overview.png" width="270" alt="Zadix v1.2.0 Android 应用概览页截图：蓝白漫画分镜界面、实时开屏防护状态与 Zadix 专属控制中心快捷磁贴入口" /><br /><sub>概览页：实时防护主卡与专属控制中心磁贴</sub></td>
    <td valign="top" width="33%"><img src="https://raw.githubusercontent.com/17hwliao/zadix/main/docs/screenshots/opening-rules.png" width="270" alt="Zadix v1.2.0 规则库页面截图：突出开屏广告主卡与其余五类广告分类默认关闭及按应用白名单状态" /><br /><sub>规则库：开屏默认开启，五类按需白名单</sub></td>
    <td valign="top" width="33%"><img src="https://raw.githubusercontent.com/17hwliao/zadix/main/docs/screenshots/fullscreen-rules.png" width="270" alt="Zadix v1.2.0 全屏广告管理页面截图：展示分类总开关、按应用白名单开关与不支持规则动作的拦截徽章" /><br /><sub>分类详情：总开关、按应用勾选与安全拦截</sub></td>
  </tr>
</table>

<a id="highlights"></a>

## 核心亮点

| 使用场景 | 提供的能力与设计 |
| :--- | :--- |
| 双轨低功耗引擎、零闲时轮询 | 开屏轨限定启动后 15 秒窗口以 180–200ms 极速响应；非开屏轨仅当前台应用存在已授权规则时激活，采用 450ms 尾沿事件合并与有界唤醒，同刻共用一次根节点读取且开屏优先，杜绝常驻轮询耗电。 |
| 全 6 类广告精细治理、默认零误触 | 「开屏广告」默认开启并可单关排除；「全屏 / 局部 / 分段 / 综合 / 其他规则」五类默认全部关闭，采用**按应用白名单**勾选生效（关闭总开关保留预选名单，导入新资料包自动清空旧授权），绝不默认误点 X、哔哩哔哩信息流卡片。 |
| 非开屏安全护栏与 3 秒分段链 | 五类非开屏规则严格屏蔽全局通配 `GlobalRule`（仅编译应用专属 `AppRule`），强制仅执行可点击节点 `ACTION_CLICK`（禁用坐标盲点、`back`、长按与滑动），分段广告 `preKeys` 限制为 3 秒单次有界链并自动剪枝不安全残缺链。 |
| Zadix 专属控制中心磁贴与蓝白图标 | 桌面图标、应用内图标与仓库标识统一升级为蓝白斜切 `Z` 矢量自适应图标；内置专属 `Z` 盾牌磁贴「Zadix 跳过」（支持 ColorOS 动态状态标签），可选配合 `WRITE_SECURE_SETTINGS` 一键秒启与防竞态重连。 |
| 本地 `.zadixsource` 资料包与约 3 MB 精简包体 | 所有规则正文与应用白名单仅存设备本地，支持校验后导入、保存或分享单个 `.zadixsource` ZIP 资料包（详见 [资料包格式](source-engine/README.md)），零内置第三方总包与在线拉取。 |

<a id="download"></a>

## 下载与校验

**v1.2.0（Build 35）** · Android 14 或更新版本 · 正式签名包约 **3.04 MiB**

- [下载 Zadix-1.2.0-build35.apk](https://github.com/17hwliao/zadix/releases/download/v1.2.0/Zadix-1.2.0-build35.apk) · [SHA-256 校验](https://github.com/17hwliao/zadix/releases/download/v1.2.0/SHA256SUMS-build35.txt) · [示例资料包](https://github.com/17hwliao/zadix/releases/download/v1.2.0/Zadix-Example.zadixsource) · [发布说明](https://github.com/17hwliao/zadix/releases/tag/v1.2.0)
- 旧版正式签名包（v1.0.0 / v1.1.0）可直接覆盖升级；调试签名包需先在「规则库」保存 .zadixsource 资料包，再卸载重装正式版。

<a id="start"></a>

## 快速上手

直接前往 [v1.2.0 Release](https://github.com/17hwliao/zadix/releases/tag/v1.2.0) 下载 `Zadix-1.2.0-build35.apk` 安装（旧版正式签名包可直接覆盖升级）。如需本地构建或启动浏览器预览（需 JDK 17、Android SDK 36.1 与 Node.js）：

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
| 无障碍权限与防误点护栏 | `RuleSession` 提交前复核 `policyRev`、窗口焦点与节点坐标未抖动，显式拦截密码/验证码/支付/隐私协议弹窗及同意授权按钮；非开屏规则强制仅允许可点击节点 `ACTION_CLICK` 并自动剪枝残缺分段链。 | 命中敏感上下文、非安全动作或节点位置变化时立即放弃点击，不执行任何手势。 |
| 网络访问与隐私边界 | WebView CSP 仅允许 `self` 与 `https://api.github.com`，原生层仅在用户主动点击「检查更新」时请求本项目 GitHub Releases API。 | 无统计上报、无云端同步、无内置第三方订阅总包或外链拉取；离线状态完整可用。 |
| 可选快速启动权限（WRITE_SECURE_SETTINGS） | 仅当用户手动通过 ADB 显式授予时启用磁贴/按钮一键重连，带重连代次、取消保护与短类名组件归一化。 | 未授权或权限被回收时自动平滑回退到系统无障碍设置页引导，不影响核心功能。 |
| 资料包校验与发版防泄漏 | `.zadixsource` 导入前严格校验 ZIP 清单、16 MiB 上限与选择器语法，导入新包落盘后自动清空旧非开屏白名单；仓库配备 `tools/release_guard.py` 密钥扫描与 SHA-256 校验。 | 资料包损坏或含非法条目时拒绝替换，保留原可用规则。 |

<a id="faq"></a>

## 常见问题（FAQ）

**v1.2.0 开放了其余五类广告分类，会不会像以前一样误点 X 或哔哩哔哩的信息流卡片？**

不会。全屏、局部、分段、综合与其他规则默认全部处于关闭状态，且采用**按应用白名单**机制——只有你手动开启对应分类总开关并显式勾选了某个 App，Zadix 才会为该 App 编译其专属安全节点规则，未勾选的应用（包括新装应用）完全零干扰。

**为什么有些应用在非开屏分类里显示「暂不支持此版本或规则动作」？**

为了确保不误触正常内容，Zadix 在非开屏分类中屏蔽了全局通配规则（`GlobalRule`），且只放行可点击节点的安全点击（`ACTION_CLICK`），同时自动剪枝包含坐标盲点、返回键、滑动或残缺两步链的规则组。若某个 App 在当前版本下没有符合安全条件的专属规则，便会明确标出不可选。

**Zadix 会内置第三方规则总包或联网下载订阅吗？**

不会。仓库与正式 APK 仅内置极少量受控测试样本及指定场景规则，没有任何第三方总包或在线订阅地址。用户可在「规则库」自行导入本地 `.zadixsource` 资料包，或在多台设备间保存与分享。

**如何添加「Zadix 跳过」顶部磁贴，以及如何开启一键秒启（快速启动）？**

在「概览」或「使用指南」点击「添加磁贴」并确认系统弹窗即可添加专属磁贴。若希望在系统回收无障碍后点磁贴一键重连（可选能力），可在电脑连接 ADB 后手动授予：`adb shell pm grant com.ahuamiao.adprotection android.permission.WRITE_SECURE_SETTINGS`；不授权也可正常跳转系统设置开启。

**Zadix 与 GKD 是什么关系，开源许可证怎么遵守？**

Zadix 的 [source-engine](source-engine/) 规则引擎模块移植并修改自 [GKD](https://github.com/gkd-kit/gkd)（GPL-3.0），完整来源说明见 [THIRD_PARTY_NOTICES.md](source-engine/THIRD_PARTY_NOTICES.md)。17hwliao 独立编写的外壳与界面源码采用 Apache-2.0，包含并链接该引擎的完整 APK 与整体分发严格遵循 **GPL-3.0** 开源。

<a id="english"></a>

## English Overview

**Zadix** is a lightweight, local-first Android 14+ (API 34+) open-source ad skipper (~3.04 MiB signed APK) with a dual-track, zero-idle-polling engine. Opening-screen (`开屏广告`) skipping is enabled by default inside a fast 15-second launch window; all five additional categories (`fullscreen`, `partial`, `inline`, `mixed`, `other`) stay **off by default** and use strict **per-app opt-in whitelists** restricted to app-specific `AppRule` entries, safe clickable-node `ACTION_CLICK` execution, and 3-second single-use follow-up chains for multi-step rules. Zadix ships with a dedicated Quick Settings tile (`Zadix 跳过`), a matching blue-and-white adaptive launcher icon, optional `WRITE_SECURE_SETTINGS` one-tap reconnect, and offline `.zadixsource` import/export—with **zero bundled third-party rule packs or remote subscription URLs**. Original host/UI code is licensed under Apache-2.0; the rule engine under `source-engine/` is ported from GKD under GPL-3.0, and the complete distributed APK is governed by GPL-3.0.

## 数据与许可

- 规则资料、设备应用列表与应用开关均在设备本地处理。主动点击「检查更新」时仅访问本项目的 GitHub Releases；资料包仅在手动选择后导入或导出。
- 17hwliao 有权单独授权的原创外壳与界面源码采用 [Apache-2.0](LICENSE)。
- 从 GKD 移植并修改的 [source-engine](source-engine/) 规则引擎模块继续采用 [GPL-3.0](source-engine/LICENSE)，完整来源与版权声明见 [第三方源码声明](source-engine/THIRD_PARTY_NOTICES.md)。
- 当前 APK 编译并链接了该引擎；对外分发包含该引擎的完整应用时，须按 **GPL-3.0** 提供对应源码并保留许可声明。单独复用独立的 Apache-2.0 代码时，须排除该引擎及其衍生代码。
- [独立广告样本](fixture/README.md) 可用于在隔离模拟器上验证无障碍点击与关闭确认链路。
