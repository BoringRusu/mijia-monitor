# Mijia Monitor (米家空调底层状态监测)

> 按需直连米家云端 MIoT-Spec 接口，查看空调在米家 App 中不可见的底层硬件传感数据、热力学工况诊断、历史曲线与多参数对比，提供 **Windows 桌面端** 与 **Android 原生端** 两个版本。  
> On-demand Fluent 2 Desktop & Android client for inspecting hidden Mijia air conditioner MIoT-Spec telemetry, HVAC diagnostics, local/cloud trend charts, and CSV exports.

---

## 核心设计原则

- **打开才请求、关闭零后台占用**：不依赖 Home Assistant，不驻留后台服务；仅在打开或主动启用定时采样时请求接口，关闭窗口即彻底停止。
- **Microsoft Fluent 2 视觉规范**：纯正 Fluent 2 分层中性灰、Communication Blue 强调色与等宽数字排版，支持自动跟随系统深浅色切换。
- **全机型动态 Spec 适配 + 实时直采**：自动拉取并缓存对应型号的 `miot-spec-v2` 定义；核心空调状态使用 `datasource = 2`（穿透云端缓存直采空调主板 MCU 实时传感器），并做安全分批与超时拆包兜底。
- **本地加密凭证存储**：Windows 端使用 DPAPI (`CurrentUser`)，Android 端使用 Keystore + `EncryptedSharedPreferences`，凭证绝不上传第三方。

---

## 目录结构

```text
mijia-monitor/
├── desktop/   # Windows 桌面端（Kotlin + Compose Multiplatform Desktop，含多指标时间轴对比）
├── android/   # Android 原生端（Kotlin + Jetpack Compose）
├── LICENSE
└── README.md
```

---

## 功能亮点

### 1. Windows 桌面端 (`desktop/`)
- **多设备状态一眼区分**：启动轻量校验账号下空调状态，顶部胶囊自动区分 **运行中（绿）/ 已关机（灰）/ 故障（红）/ 离线（橙）**，支持家庭筛选与展开/滚轮横滑。
- **核心温度与硬件传感可视化**：
  - 温度色谱渐变标尺（`14°C 偏冷蓝 → 23°C 舒适绿 → 32°C 偏热红`）实时标注设定温度与实测室温；
  - 底层硬件传感（内外盘管温度、室外环温、排气温度、电子膨胀阀开度、压机频率、IPM 模块温度、风机转速、外机电压电流、累计运行时长、四通阀等）配备横向温感对比条与负载进度条。
- **暖通工况诊断（可点击展开原理）**：电子膨胀阀开度、外机结霜温差、排气过热度趋势、IPM 温升、估算有功/电费与露点温度均支持行内展开计算公式、正常区间与异常影响说明。
- **云端历史与 7 天本地趋势记录**：
  - 云端历史（每日用电柱状图、每小时室温折线、底层属性变动记录）自带坐标刻度、日期与鼠标悬停数值浮窗；
  - 左侧可按需开启 **「本地趋势记录」**（`15/30/60s`，仅在运行期间记录并在本机保留近 7 天），点击看板任意指标即可弹窗查看历史趋势。
- **实时工况 CSV 录制 + 「数据对比」页面**：
  - 支持带 UTF-8 BOM 的实时追加 CSV 导出（录制中可在线切换实验阶段标签如 `普通模式` / `节能模式`，便于 Excel 或 AI 分析）；
  - 独立 **「⇄ 数据对比」** 标签页，可自由选择最多 8 项指标，对「本地趋势」或「已录制 CSV 日志」按统一时间轴进行**同图叠加**或**分轨同步联动**对比。
- **Raw MIoT 属性透视 & 全屋监测**：所有可读属性中英对照检索，并支持环境传感、智能插座、热泵干衣机与全屋电量/电池查看。
- **Mock 模式**：左下角支持切换内置模拟数据（无需登录小米账号即可预览所有页面排版与图表交互）。

### 2. Android 原生端 (`android/`)
- 单手机友好的二维码登录（支持一键保存二维码到系统相册并在米家 App 中扫码）。
- Bento 双栏看板、温度优先的底层硬件传感、暖通工况诊断卡片、云端历史与 Raw MIoT 中英对照透视、全屋监测。

---

## 环境要求与构建方法

### 环境依赖
- **JDK 17+**（Windows 打包 `.exe` 需包含 `jpackage` 的 JDK 17，如 Eclipse Temurin 17）
- **Android SDK**（仅构建 `android/` 时需要，已配置 `compileSdk 36` / `minSdk 26`）

### Windows 桌面端 (`desktop/`)

```powershell
cd desktop

# 运行单元测试
.\gradlew.bat test

# 直接在桌面运行
.\gradlew.bat run

# 生成绿色便携运行时目录（不含安装向导）
.\gradlew.bat createDistributable

# 生成独立 Windows 安装程序 (.exe)
.\gradlew.bat packageExe
```

### Android 原生端 (`android/`)

```powershell
cd android

# 运行协议与映射单元测试
.\gradlew.bat testDebugUnitTest

# 构建 Debug APK
.\gradlew.bat assembleDebug
```

> 说明：由于小米设备接口鉴权要求，`app/src/test/.../MijiaLiveProtocolTest.kt` 等联网验证默认跳过，需要真机扫码联调时再显式开启 `-Dmijia.live=true`。

---

## 自动云端构建与发布 (GitHub Actions)

本仓库已配置两个 GitHub Actions 工作流：

- **持续集成 ([`.github/workflows/ci.yml`](.github/workflows/ci.yml))**：每次向 `main` 推送代码或发起 PR 时，自动分别在 Windows (`windows-latest`) 与 Linux (`ubuntu-latest`) 云端运行桌面端和 Android 端单元测试。
- **自动发布 ([`.github/workflows/release.yml`](.github/workflows/release.yml))**：推送版本标签（例如 `git tag v1.0.0 && git push origin v1.0.0`）或在 GitHub **Actions -> Release -> Run workflow** 手动触发后，会自动完成：
  1. 编译并通过 Desktop + Android 单元测试；
  2. 打包 Windows 安装程序（`-windows-setup.exe`）、绿色便携压缩包（`-windows-portable.zip`）以及 Android 安装包（`.apk`）；
  3. 生成 `SHA256SUMS.txt` 校验文件，并通过 `actions/attest-build-provenance` 为每个产物生成 **GitHub Build Provenance（构建溯源签名证明）**；
  4. 自动创建并上传附件到 **GitHub Releases**。

> **关于安装提示与 Android 签名说明**：
> - **Windows 安装包**：由 GitHub 官方云端环境公开构建并附带 Build Provenance 溯源证明（可用 `gh attestation verify` 校验），但暂未购买昂贵的商业 EV 代码签名证书，首次运行若出现 SmartScreen 提示点击“更多信息 -> 仍要运行”即可。
> - **Android APK**：默认无签名密钥时会自动产出可直接安装的 Debug 签名包；如需使用固定正式签名覆盖安装，可在仓库 `Settings -> Secrets and variables -> Actions` 中配置 `ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD` 四个 Secret，工作流会自动切换为 `assembleRelease`。

---

## 隐私与安全说明

1. 所有米家登录凭证（`userId`、`serviceToken`、`ssecurity`）仅保存在本地加密存储中：
   - Windows：`%LOCALAPPDATA%\MijiaACMonitorDesktop\session.dpapi`
   - Android：应用私有 `EncryptedSharedPreferences`
2. 录制的 CSV 工况日志仅保存在本机 `文档\MijiaACMonitor_Logs\`，本地趋势保存在 `%LOCALAPPDATA%\MijiaACMonitorDesktop\history\`。
3. 本软件仅与官方小米认证/MIoT 云端接口通信，不包含任何遥测上报、广告或第三方服务器转发。

---

## 免责声明

本项目为个人学习与设备运行状态可视化研究工具，**与小米科技 / 米家官方无任何隶属或合作关系**。  
请合理设置轮询采样间隔（软件内已强制限制 `≥ 15s`），避免短时间内高频请求触发云端风控。因使用本工具带来的任何风险由使用者自行承担。

## License

[MIT License](LICENSE)
