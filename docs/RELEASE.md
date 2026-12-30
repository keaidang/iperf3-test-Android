# Pure iPerf3 发布与维护指南

本文档记录 **Pure iPerf3** 的标准发版流程、签名密钥与 GitHub Secrets 管理、F-Droid 可复现构建（Reproducible Builds）维护规范以及本地校验命令。

---

## 1. 发布概览

| 项目 | 值 |
| --- | --- |
| 应用名称 | Pure iPerf3 |
| Application ID / Namespace | `com.keaidang.iperf3` |
| 当前基线版本 | `v1.11`（`versionCode = 12`） |
| 最低 / 目标系统 | `minSdk = 24`（Android 7.0）/ `targetSdk = 36` |
| 支持 ABI | `arm64-v8a`、`armeabi-v7a`、`x86`、`x86_64` |
| 分发渠道 | GitHub Releases、F-Droid（Reproducible Builds） |
| 自动发布工作流 | `.github/workflows/release.yml` |
| F-Droid 收录 MR | [fdroid/fdroiddata!64925](https://gitlab.com/fdroid/fdroiddata/-/merge_requests/64925) |
| 开源协议 | Apache-2.0（应用层）/ 3-Clause BSD（`esnet/iperf` v3.21 子模块） |

> **自动发布链路**：推送 `v*` 标签到 GitHub → GitHub Actions 在 Ubuntu + OpenJDK 21 环境下编译、签名、校验并创建 Release（上传 `app-release.apk`）→ F-Droid 自动抓取新 Tag、从源码编译并与 GitHub Release APK 逐字节比对校验，通过后保留你的签名直接上架。

---

## 2. 标准发版流程（发布新版本）

### 第 1 步：递增版本号

编辑 `app/build.gradle.kts`，递增 `versionCode` 和 `versionName`：

```kotlin
versionCode = 11      // 每次发版必须严格递增
versionName = "1.10"  // 对应 Git Tag 为 v1.10
```

### 第 2 步：补充 Fastlane 更新日志

新增对应 `versionCode` 的中英文更新日志（**每份 ≤ 500 字符**，且 **必须包含 `en-US`**）：

- `fastlane/metadata/android/zh-CN/changelogs/<versionCode>.txt`
- `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`

> GitHub Actions 发布工作流会自动读取 `fastlane/metadata/android/zh-CN/changelogs/<versionCode>.txt` 作为 Release 说明；若该文件不存在，则回退为自动生成 Release Notes。

### 第 3 步：本地运行测试（可选加本地 Release 编译）

```powershell
.\gradlew.bat testDebugUnitTest
# 可选：本地确认 Release 编译无报错
.\gradlew.bat assembleRelease
```

### 第 4 步：提交、打 Tag 并推送

Tag 名称必须匹配 F-Droid 的 `UpdateCheckMode` 正则 `^v[0-9]+\.[0-9]+(\.[0-9]+)?$`（例如 `v1.10` 或 `v1.10.1`）：

```powershell
git add -A
git status -sb
git commit -m "feat: <变更摘要> (v1.10)"
git tag -a v1.10 -m "Release v1.10: <变更摘要>"
git push origin main
git push origin v1.10
```

### 第 5 步：核验发布结果

1. 打开 [GitHub Actions](https://github.com/keaidang/iperf3-test-Android/actions) 或运行 `gh run list --workflow=release.yml --limit 3`，确认 `Release APK` 工作流成功完成。
2. 检查 [GitHub Releases](https://github.com/keaidang/iperf3-test-Android/releases/latest) 中已生成对应版本，且附件 `app-release.apk`（标签 `app-release-v<version>.apk`）完整上传。
3. F-Droid 合并上线后，`checkupdates` 机器人会在下一轮周期自动检测新 Tag、构建并校验可复现性，通常无需手动提 MR。

---

## 3. 签名密钥与 GitHub Secrets 管理

### 本地密钥信息（严禁入库或公开明文）

| 项目 | 值 |
| --- | --- |
| 密钥文件名 | `release-com-keaidang-iperf3.jks`（已被 `.gitignore` 中 `*.jks` 忽略） |
| 本地配置文件 | `keystore.properties`（已被 `.gitignore` 忽略） |
| Key Alias | `pureiperf3` |
| 证书 DN | `CN=Pure iPerf3, O=keaidang, C=CN` |
| 证书 SHA-256 指纹（公开） | `13adaeebc98a96bb4d8af6a995d31771ca4e02352e8093082e84b9425ef45115` |

- **必须离线备份** `release-com-keaidang-iperf3.jks` 与 `keystore.properties`。一旦丢失，将无法继续更新现有包名，也无法通过 F-Droid `AllowedAPKSigningKeys` 校验。
- 仓库已启用无密钥安全回退：当环境变量和 `keystore.properties` 均未提供时，`./gradlew assembleRelease` 会干净地输出 `app-release-unsigned.apk`（供 F-Droid 官方构建服务器使用）。

### GitHub Actions Secrets 清单

在仓库 `Settings → Secrets and variables → Actions` 中已配置以下 4 个 Secret：

- `KEYSTORE_BASE64`：`release-com-keaidang-iperf3.jks` 的 Base64 编码内容
- `STORE_PASSWORD`：Keystore 密码
- `KEY_ALIAS`：`pureiperf3`
- `KEY_PASSWORD`：私钥密码

如后续更换环境需重新导入（PowerShell 5.1，全程不输出明文）：

```powershell
$ksBytes = [System.IO.File]::ReadAllBytes("release-com-keaidang-iperf3.jks")
[Convert]::ToBase64String($ksBytes) | gh secret set KEYSTORE_BASE64
$props = @{}
Get-Content "keystore.properties" | ForEach-Object {
    if ($_ -match '^([^#=]+)=(.*)$') { $props[$matches[1].Trim()] = $matches[2].Trim() }
}
$props["storePassword"] | gh secret set STORE_PASSWORD
$props["keyAlias"] | gh secret set KEY_ALIAS
$props["keyPassword"] | gh secret set KEY_PASSWORD
$props = $null; $ksBytes = $null
gh secret list
```

---

## 4. F-Droid 收录与可复现构建维护

### 关键地址

- **收录 Merge Request**：https://gitlab.com/fdroid/fdroiddata/-/merge_requests/64925
- **Fork 仓库**：https://gitlab.com/keaidang/fdroiddata（合并前请勿删除仓库及 `add-com.keaidang.iperf3` 分支）
- **元数据文件**：`metadata/com.keaidang.iperf3.yml`

### 元数据核心配置（`metadata/com.keaidang.iperf3.yml`）

```yaml
Binaries: 
  https://github.com/keaidang/iperf3-test-Android/releases/download/v%v/app-release.apk

Builds:
  - versionName: '1.11'
    versionCode: 12
    commit: <40位完整CommitSHA>
    subdir: app
    submodules: true
    gradle:
      - yes
    prebuild: sdkmanager "platforms;android-36.1" "build-tools;36.1.0" "cmake;3.22.1"
    ndk: 27.3.13750724

AllowedAPKSigningKeys: 13adaeebc98a96bb4d8af6a995d31771ca4e02352e8093082e84b9425ef45115

AutoUpdateMode: Version
UpdateCheckMode: Tags ^v[0-9]+\.[0-9]+(\.[0-9]+)?$
```

> **YAML 格式提醒**：`fdroid rewritemeta` 要求 `Binaries:` 后的长 URL 换行缩进（保留 `Binaries: ` 后的换行），否则 CI 中的 `fdroid rewritemeta` 检查会失败。

### 工具链升级同步清单

后续如果升级了以下任一版本，**必须同步修改** `.github/workflows/release.yml`、`app/build.gradle.kts` 以及 `fdroiddata` 中的 `metadata/com.keaidang.iperf3.yml`（此时需向 `fdroid/fdroiddata` 提一次更新 MR），否则会破坏可复现构建：

| 组件 | 当前固定版本 | 需要同步的文件 |
| --- | --- | --- |
| JDK | OpenJDK `21` | `.github/workflows/release.yml`（F-Droid 默认 Debian Trixie OpenJDK 21） |
| Android Platform | `platforms;android-36.1` | `app/build.gradle.kts`、`.github/workflows/release.yml`、`fdroiddata` `prebuild` |
| Build Tools | `build-tools;36.1.0` | `.github/workflows/release.yml`、`fdroiddata` `prebuild` |
| CMake | `cmake;3.22.1` | `app/build.gradle.kts`、`.github/workflows/release.yml`、`fdroiddata` `prebuild` |
| Android NDK | `27.3.13750724` | `app/build.gradle.kts`、`.github/workflows/release.yml`、`fdroiddata` `ndk` |

### 不可破坏的合规与确定性构建约束

- `app/src/main/cpp/CMakeLists.txt`：保留 `-g0`、`-ffile-prefix-map`（源目录 / 构建目录 / NDK 路径归一化）和 `-Wl,--build-id=none`。
- `app/build.gradle.kts`：保留 `isMinifyEnabled = true`、`isShrinkResources = true`（R8 压缩优化）、`vcsInfo { include = false }`、`dependenciesInfo { includeInApk = false; includeInBundle = false }`。
- `settings.gradle.kts`：不要重新引入 `org.gradle.toolchains.foojay-resolver-convention`（F-Droid 构建机禁止自动下载 JDK）。
- 依赖与子模块：保持零广告、零追踪、零闭源/Google Play 专有依赖；`app/src/main/cpp/iperf` 子模块保持干净，不提交预编译 `.so`。
- Fastlane 元数据：`short_description.txt` 必须少于 80 字符且**不带结尾句号**；`changelogs/<versionCode>.txt` 不超过 500 字符。
- 运行环境：`.github/workflows/release.yml` 保持 `TZ=UTC`、`LANG=C.UTF-8`、`LC_ALL=C.UTF-8` 与 `--no-daemon`。

---

## 5. 本地构建与校验命令速查（PowerShell 5.1）

```powershell
# 1. Debug 构建
.\gradlew.bat assembleDebug

# 2. Release 签名构建
.\gradlew.bat assembleRelease

# 3. 校验 APK 签名、包名、版本、extractNativeLibs、4 个 ABI 原生库及 vcsInfo 排除情况
$apk = "app\build\outputs\apk\release\app-release.apk"
$bt = "C:\Android\Sdk\build-tools\36.1.0"

Get-FileHash $apk -Algorithm SHA256
& "$bt\apksigner.bat" verify --print-certs $apk
& "$bt\aapt2.exe" dump badging $apk | Select-String -Pattern "package:|sdkVersion:|targetSdkVersion:|native-code:"
& "$bt\aapt2.exe" dump xmltree $apk --file AndroidManifest.xml | Select-String -Pattern "extractNativeLibs"

Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::OpenRead((Resolve-Path $apk))
try {
    $zip.Entries | Where-Object { $_.FullName -like "lib/*" } | Select-Object FullName, Length
    $hasVcs = $null -ne $zip.GetEntry("META-INF/version-control-info.textproto")
    Write-Output ("HAS_VCS_INFO=" + $hasVcs)  # 应为 False
} finally {
    $zip.Dispose()
}
```

---

## 6. 常见问题与注意事项

1. **已发布的 Tag 切勿覆盖或删除**：一旦推送 `v1.x` 触发了 Release 或被 F-Droid 引用，发现问题时请递增 `versionCode` 发布新版本（如 `v1.10`），不要强推覆盖旧 Tag。
2. **从 `v1.7` 及更早版本升级**：`v1.8` 起应用包名从 `com.aistudio.pureiperf.vtzpqa` 迁移为 `com.keaidang.iperf3` 并更换了正式私密签名密钥，旧版本用户需先卸载再安装新版；`v1.8` 及之后的版本（包括 GitHub Releases 与 F-Droid 渠道之间）均可直接覆盖升级。
3. **F-Droid 可复现构建校验失败排查**：查看 GitLab CI 中 `fdroid build` 任务的 `diffoscope` 输出，常见原因包括：
   - 工具链版本（JDK / NDK / CMake / build-tools）与 `.github/workflows/release.yml` 不一致；
   - 新增的 C/C++ 文件引入了 `__DATE__`、`__TIME__` 或绝对路径；
   - 构建过程中写入了未归一化的时间戳或 VCS 元信息；
   - 依赖或 Gradle 插件升级后产生了非确定性产物。
4. **MR `!64925` 合并前注意事项**：不要删除 `keaidang/fdroiddata` Fork、不要保护或删除 `add-com.keaidang.iperf3` 分支、不要改写 `v1.9` Tag；如维护者在 MR 下留言询问，按评论内容响应即可。
