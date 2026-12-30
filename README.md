# Pure iPerf3

**简体中文** | [English](README_EN.md)

[![Release](https://img.shields.io/github/v/release/keaidang/iperf3-test-Android?label=Release)](https://github.com/keaidang/iperf3-test-Android/releases/latest)
[![APK Size](https://img.shields.io/badge/APK-~1.37%20MB-brightgreen.svg)](https://github.com/keaidang/iperf3-test-Android/releases/latest)
[![License](https://img.shields.io/badge/License-Apache--2.0-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-3DDC84.svg?logo=android&logoColor=white)](https://github.com/keaidang/iperf3-test-Android/releases/latest)
[![iPerf3](https://img.shields.io/badge/iPerf3-3.21-orange.svg)](https://github.com/esnet/iperf)

**Pure iPerf3** 是一款**超轻量、超好用、纯净开源**的 Android 网络带宽测速工具，内置由官方 [`esnet/iperf`](https://github.com/esnet/iperf)（v3.21）源码直接编译的核心引擎。

- **极致小巧（全架构通用包仅 ~1.37 MB）**：同时内置 `arm64-v8a`、`armeabi-v7a`、`x86_64`、`x86` 四大架构原生引擎与 Jetpack Compose 现代界面；启用 R8 代码与资源深度压缩后体积骤降约 **87%**（由 ~11.15 MB 降至仅 **~1.37 MB**），下载秒装、几乎不占存储空间、无任何冗余依赖。
- **上手超方便，一屏直达**：告别晦涩命令行参数，输入 IP/端口、切换客户端或服务端、点一下即可开测；同时兼顾手机触控与 Android TV 遥控器（高对比度焦点边框），中英文一键切换。
- **全能专业且纯粹开源**：支持 **客户端 / 服务端双模式**、**上传 / 下载测速**、**TCP / UDP 协议与自定义 UDP 带宽限制**、**1–64 并发线程**、**1–120 秒时长调节**、**实时速率曲线** 与 **本地历史记录 / 区间详情**；零广告、零跟踪、无后台常驻，支持 F-Droid 可复现构建校验。

---

## 界面预览

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/client-tcp.jpg" width="200" alt="客户端 TCP 测速" /><br /><sub><b>客户端 · TCP 测速</b></sub></td>
    <td align="center"><img src="docs/screenshots/client-udp.jpg" width="200" alt="客户端 UDP 限速" /><br /><sub><b>客户端 · UDP 限速</b></sub></td>
    <td align="center"><img src="docs/screenshots/server-config.jpg" width="200" alt="服务端端口监听" /><br /><sub><b>服务端 · 端口监听</b></sub></td>
    <td align="center"><img src="docs/screenshots/live-monitor.jpg" width="200" alt="实时带宽监控" /><br /><sub><b>实时带宽监控</b></sub></td>
  </tr>
</table>

---

## 核心功能

- **极简轻量 & Android TV 适配**：全 4 架构通用 APK 仅约 **1.37 MB**（启用 R8 深度压缩）；所有按钮、选项卡、输入框、滑块与历史卡片均配备高对比度焦点边框，遥控器方向键操作一目了然。
- **客户端模式**：连接任意远程 `iperf3` 服务端，自定义服务器 IP / 域名、端口（默认 `5201`）以及测试方向（上传 / 下载）。
- **服务端模式**：将手机或电视作为 `iperf3` 监听端，自定义端口接收来自其他设备的 TCP / UDP 测速请求。
- **TCP / UDP 协议与带宽限制**：自由切换 TCP 与 UDP；UDP 模式支持自定义带宽上限（`0` 表示不限速，或填 `10M`、`100M`、`1G` 等，突破默认 1 Mbps 限制）。
- **并发线程调节**：支持 `1–64` 线程并发测试，满足千兆及多千兆局域网压测需求。
- **测试时长调节**：以 `1` 秒为步长调节 `1–120` 秒测试时长（默认 `10` 秒）。
- **实时曲线与数据看板**：动态展示瞬时、平均、最小、峰值带宽（Mbps）、实时波动曲线与每秒区间速率表。
- **本地历史记录与详情弹窗**：基于 Room 自动保存测速记录（类型、方向、地址端口、线程数、均值/峰值/最小值、时间）；点击卡片可查看完整每秒区间详情。
- **智能错误诊断**：针对端口未开、代理/转发立即断开、连接被拒、超时、域名解析失败、服务端正忙、非 iPerf3 端口及空地址输入等场景给出清晰的中文排查提示。
- **中英文切换**：自动跟随系统语言，支持右上角一键切换简体中文 / English。
- **纯净合规**：无广告、无跟踪、无冗余 Google/Firebase 依赖，核心引擎从源码编译，符合 F-Droid 合规要求。

---

## 下载安装

前往 [GitHub Releases](https://github.com/keaidang/iperf3-test-Android/releases/latest) 下载最新 `app-release.apk`。

- **安装包体积**：约 **1.37 MB**（含全 4 种架构，已启用 R8 深度压缩）
- **最低系统**：Android 7.0（API 24）
- **支持架构**：`arm64-v8a`、`armeabi-v7a`、`x86_64`、`x86`
- **构建校验**：支持 F-Droid 可复现构建（Reproducible Builds）校验

---

## 快速使用

### 客户端测速（手机/TV → 电脑、NAS 或路由器）

1. 在对端设备启动 `iperf3` 服务端：
   ```bash
   iperf3 -s -p 5201
   ```
2. 打开 Pure iPerf3，选择「客户端」标签，输入对端 IP / 域名与端口。
3. 按需选择上传/下载、TCP/UDP（UDP 可自定义带宽限制）、并发线程与测试时长，点击「开始测速」。

### 服务端监听（电脑/其他设备 → 手机/TV）

1. 打开 Pure iPerf3，切换到「服务端」标签，输入监听端口（默认 `5201`），点击「开启服务」。
2. 在其他设备发起测速：
   ```bash
   iperf3 -c <手机或TV的IP> -p 5201
   ```

---

## 技术架构

| 模块 | 实现 |
| --- | --- |
| UI 框架 | Jetpack Compose + Material 3（深色/浅色自适应 + TV 高对比度焦点） |
| 架构模式 | MVVM + Kotlin Coroutines / StateFlow |
| 本地存储 | Room（SQLite）v4 |
| 测速引擎 | Git Submodule 引入上游 [`esnet/iperf`](https://github.com/esnet/iperf) v3.21，经 Android NDK 27 + CMake 编译为 `libiperf3.so`（支持 16KB 页对齐） |
| 体积与构建 | R8 代码与资源深度压缩（通用包仅 ~1.37 MB）+ 确定性 CMake/Gradle 可复现构建 |
| 兼容与运行 | `android:extractNativeLibs="true"` + 显式注入私有 `TMPDIR` / `TEMP` / `TMP`，完整兼容 Android 7–16（含 Android 12 及以下设备） |

---

## 从源码构建

### 环境要求

- **JDK 17 / 21**
- **Android SDK**（API 36）
- **Android NDK** `27.3.13750724` 与 **CMake** `3.22.1`
- 在项目根目录 `local.properties` 配置 `sdk.dir`

### 克隆仓库（含 iperf3 子模块）

```bash
git clone --recursive https://github.com/keaidang/iperf3-test-Android.git
cd iperf3-test-Android
```

### 编译 Debug 包

```powershell
# Windows (PowerShell / CMD)
.\gradlew.bat assembleDebug
```

```bash
# Linux / macOS
./gradlew assembleDebug
```

输出路径：`app/build/outputs/apk/debug/app-debug.apk`

### 编译 Release 签名包

在根目录创建 `keystore.properties`（或通过环境变量 `KEYSTORE_PATH`、`STORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD` 传入）：

```properties
storeFile=path/to/your-release.jks
storePassword=your-store-password
keyAlias=your-key-alias
keyPassword=your-key-password
```

然后执行：

```powershell
# Windows (PowerShell / CMD)
.\gradlew.bat assembleRelease
```

```bash
# Linux / macOS
./gradlew assembleRelease
```

输出路径：`app/build/outputs/apk/release/app-release.apk`

---

## 开源协议

- **Pure iPerf3（Android 应用与封装层）**：基于 [Apache License 2.0](LICENSE) 开源。
- **iPerf3 核心引擎**：基于 **3-Clause BSD License** 开源，版权归 [ESnet / esnet/iperf](https://github.com/esnet/iperf) 开发团队所有。
