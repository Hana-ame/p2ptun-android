# p2ptun-android

[![Build APK](https://github.com/Hana-ame/p2ptun-android/actions/workflows/build-apk.yml/badge.svg)](https://github.com/Hana-ame/p2ptun-android/actions/workflows/build-apk.yml)
[![Release](https://img.shields.io/github/v/release/Hana-ame/p2ptun-android?label=release)](https://github.com/Hana-ame/p2ptun-android/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Hana-ame/p2ptun-android/total?label=downloads)](https://github.com/Hana-ame/p2ptun-android/releases)

专为 [`Hana-ame/p2ptun`](https://github.com/Hana-ame/p2ptun) 打造的原生 **Android (Kotlin + Jetpack Compose)** 图形化隧道管理器，采用「不修改上游内核 + 前台服务托管子进程」方案（方案 A）。

## 下载安装

最新版本见 [**Releases**](https://github.com/Hana-ame/p2ptun-android/releases/latest)，直接下载 `p2ptun-android-<版本>-debug.apk` 安装即可。

- 最低系统：**Android 8.0**（API 26）
- 架构：`arm64-v8a`、`armeabi-v7a`、`x86_64`
- Debug 签名，需在系统设置里允许「未知来源」安装


## 特性

- **不占系统 VPN 槽位**：纯用户态本地端口转发，可与手机上的代理软件共存；SSH（Termius）、RDP 或浏览器直接连接 `127.0.0.1:<端口>`。
- **零修改复用上游 `p2ptun`**：将静态交叉编译的 `p2ptun` 二进制以 `libp2ptun.so` 形式打包进 `jniLibs`，配合 `extractNativeLibs="true"` 与 `useLegacyPackaging = true` 兼容 Android 10+ W^X 限制。
- **极简卡片 UI + 移动端适配**：延续 `p2ptun-manager` 的“一条隧道一张卡片”设计（ID / 端口 / Secret / 客户端・服务端・停止 / 实时上下行速率 / 日志抽屉），并折叠收纳 `proto`（`hy2`/`quic`/`classic`/`dc-quic`）、Brutal 带宽、`TURN` 中继兜底与 `-on-demand`。
- **后台保活与网络切换热重连**：内置 `TunnelForegroundService`（常驻通知 + `PARTIAL_WAKE_LOCK` + 电池优化白名单入口），并通过 `ConnectivityManager.NetworkCallback` 在 Wi-Fi ↔ 4G/5G 切换时自动向所有运行中隧道发送 `POST /reconnect`。

## 方式一：GitHub Actions 一键自动打包 APK（推荐，免本地装 SDK/Go）

1. 在 GitHub 新建仓库并将本目录全部文件推送上去。
2. 打开仓库的 **Actions** → 选择 **Build p2ptun Android APK** → 点击 **Run workflow**。
3. 构建完成后，在 Artifact 中下载 `p2ptun-android-debug-apk` 并安装到手机即可。
4. 发布正式版本：把 `versionCode` / `versionName` 递增后推送，再打 `v*` tag；tag 会触发同一套构建，把该 tag 的 APK 挂到 GitHub Release 上。

## 方式二：本地构建

前置依赖：Go 1.26+、JDK 17、Android SDK (API 35) / Android Studio。

```bash
# 1. 交叉编译 p2ptun 核心并放到 app/src/main/jniLibs/<abi>/libp2ptun.so
chmod +x scripts/build-p2ptun-core.sh
./scripts/build-p2ptun-core.sh

# 2. 编译 Debug APK（或直接用 Android Studio 打开本目录点击 Run）
gradle assembleDebug
```

产物位于 `app/build/outputs/apk/debug/app-debug.apk`。

## 使用注意

- **后台防杀**：首次启动后点击右上角电池图标将应用加入电池优化白名单，避免国产 ROM 息屏后断网。
- **4G/5G 对称 NAT**：如果手机在运营商 CGNAT 对称 NAT 下打洞超时，可展开卡片右下角的高级选项填入自备 `-turn` 服务器或尝试切换 `-proto classic`。
