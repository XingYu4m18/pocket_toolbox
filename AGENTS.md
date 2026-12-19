# 随身百宝箱（Pocket Toolbox）维护与接手指南（AGENTS.md）

> 本文档为 **随身百宝箱** Android 项目接手开发、编译构建、功能扩展与版本发布的唯一入口文档。

---

## 一、项目概况与当前版本

* **应用名称**：随身百宝箱（`PocketToolbox` / `com.toolbox.pocket`）
* **当前版本**：`v1.1.0`（`versionCode = 2`，`minSdk = 24`，`compileSdk = 36`，`targetSdk = 36`）
* **技术栈**：Kotlin `2.4.20` + Jetpack Compose（BOM `2025.12.01`）+ Material 3 + CameraX `1.5.3` + AGP `9.3.1` + Gradle `9.5.0`（JDK `25`）
* **仓库地址**：https://github.com/XingYu4m18/pocket_toolbox
* **核心功能模块（当前共 5 个 Tab）**：
  1. **百宝箱总览**（`OVERVIEW`）：聚合各工具实时状态入口 + 设备硬件/传感器自检。
  2. **摄像头光强仪**（`LIGHT`）：CameraX + `Camera2Interop` 获取快门/ISO/光圈与 Y 通道线性亮度，按 APEX / ISO 2720 模型测算照度（`lx`）与 `EV₁₀₀`。
  3. **麦克风分贝仪**（`SOUND`）：`AudioRecord` 44.1 kHz / 16-bit PCM 采集，IEC 61672-1 三阶双二阶数字 A 计权滤波器，支持 `dB(A)` / `dB(Z)`、F/S 时间计权、`Leq` 与峰值保持。
  4. **体感温度换算**（`THERMAL`）：由环境温度、相对湿度与可选风速换算 Steadman 综合体感温度、NOAA 炎热指数、Humidex 湿热指数、风寒温度、露点温度与水汽压。
  5. **机械节拍器**（`METRONOME`）：`AudioTrack` 流式低延迟合成机械“哒/叮”声（含木鱼/电子音色），支持 30–260 BPM 调速、点按测速、2–12 拍小节重音以及 **无限拍（无“叮”声纯哒哒）模式**，搭配随 BPM 滑动配重块的机械摆锤动画。

---

## 二、目录结构与分层约定

```text
安卓百宝箱/
├─ app/
│  ├─ build.gradle.kts                     # 应用模块配置（R8 压缩、Compose、CameraX 依赖）
│  ├─ proguard-rules.pro
│  └─ src/
│     ├─ main/
│     │  ├─ AndroidManifest.xml            # CAMERA / RECORD_AUDIO 权限与竖屏配置
│     │  ├─ java/com/toolbox/pocket/
│     │  │  ├─ MainActivity.kt             # Edge-to-edge 入口与底部 NavigationBar 路由
│     │  │  ├─ ToolboxViewModel.kt         # 全局 StateFlow 状态与硬件生命周期协调
│     │  │  ├─ core/                       # 【纯 Kotlin 算法层】无 Android 依赖，可直接跑 JVM 单测
│     │  │  │  ├─ light/LightEstimator.kt
│     │  │  │  ├─ sound/AWeightingFilter.kt, SoundLevelCalculator.kt
│     │  │  │  ├─ thermal/ThermalCalculator.kt
│     │  │  │  └─ metronome/MetronomeEngineLogic.kt, MetronomeSoundSynthesizer.kt
│     │  │  ├─ hardware/                   # 【Android 硬件/音频层】
│     │  │  │  ├─ DeviceSensorProbe.kt     # 硬件特性探测与 SensorManager 监听
│     │  │  │  ├─ CameraLightAnalyzer.kt   # CameraX ImageAnalysis + Camera2Interop 曝光捕获
│     │  │  │  ├─ AudioLevelEngine.kt      # AudioRecord PCM 采集流
│     │  │  │  └─ MetronomeAudioEngine.kt  # AudioTrack 流式混音与 playbackHead 同步
│     │  │  └─ ui/
│     │  │     ├─ theme/Theme.kt           # 深浅色 Material 3 配色、ToolboxColors 与等宽数字样式
│     │  │     ├─ components/InstrumentWidgets.kt  # ArcGauge / RealtimeLineChart / ThermalSpectrumBar 等
│     │  │     └─ screens/                 # 每个功能独立页面文件
│     │  │        ├─ OverviewScreen.kt
│     │  │        ├─ LightMeterScreen.kt
│     │  │        ├─ SoundMeterScreen.kt
│     │  │        ├─ ThermalScreen.kt
│     │  │        └─ MetronomeScreen.kt
│     │  └─ res/                           # 应用名称（随身百宝箱）、矢量自适应图标
│     └─ test/java/com/toolbox/pocket/core/# 与 core/ 一一对应的 JVM 单元测试
├─ gradle/
│  ├─ libs.versions.toml                   # 依赖版本集中管理
│  └─ wrapper/gradle-wrapper.properties    # distributionBase=GRADLE_USER_HOME
├─ outputs/                                # 本地构建产物输出目录（已在 .gitignore 忽略）
├─ build.ps1                               # 一键构建 Debug/Release APK + 跑单测脚本
├─ build.gradle.kts / settings.gradle.kts / gradle.properties / local.properties
├─ README.md
└─ AGENTS.md
```

---

## 三、本地环境与编译坑点（接手必看）

1. **环境路径全部在 D 盘（勿污染 C 盘）**：
   * `GRADLE_USER_HOME` = `D:\Environment\Android\.gradle`
   * `ANDROID_HOME` = `D:\Environment\Android\Sdk`
   * `ANDROID_USER_HOME` = `D:\Environment\Android\.android`
   * `local.properties`（已 `.gitignore`）：`sdk.dir=D\:\\Environment\\Android\\Sdk`
   * `JAVA_HOME`：`C:\Program Files\Eclipse Adoptium\jdk-25.0.4.101-hotspot`
2. **中文目录名编译约束（勿删配置）**：
   * `gradle.properties` 中必须保留 `android.overridePathCheck=true`，否则 AGP 会因项目路径包含 `安卓百宝箱` 报错拒绝构建。
   * `gradle.properties` 当前保留了 `android.newDsl=false` 与 `android.builtInKotlin=false` 以适配 `org.jetbrains.kotlin.android`（`2.4.20`）。
3. **单元测试必须通过 `subst` 原地映射运行**：
   * 在中文 Windows 路径下，Gradle `9.5.0` 分叉的 `TestWorker` 读取 `@argfile` 使用系统 ANSI（GBK）编码，直接执行 `.\gradlew.bat testDebugUnitTest` 会导致测试类路径乱码并报错 `ClassNotFoundException`。
   * 请务必使用根目录一键脚本运行构建与测试（脚本内部临时 `subst Z:` 原地挂载同一目录执行测试后立即卸载，不拷贝任何文件到外部）：
     ```powershell
     powershell -ExecutionPolicy Bypass -File .\build.ps1
     ```
4. **SDK 版本兼容红线**：
   * 当前本地最高 Android SDK 为 `android-36`。**不要**盲目升级 `composeBom`、`core-ktx`、`activity-compose` 或 `lifecycle` 到要求 `compileSdk >= 37` 的新版本（例如 `compose-bom:2026.11.01`、`core-ktx:1.19.0` 会在 `:app:checkDebugAarMetadata` 阶段失败）。

---

## 四、关键实现与生命周期约束

1. **硬件资源独占与自动释放**：
   * **摄像头**（`LightMeterScreen.kt`）：通过 `DisposableEffect` 绑定相机并在离开页面时调用 `cameraProvider.unbindAll()`。
   * **麦克风**（`SoundMeterScreen.kt`）：通过 `LaunchedEffect` + `repeatOnLifecycle(Lifecycle.State.STARTED)` 启动采样，切走 Tab 或退到后台时在 `finally` 中安全 `stop()` 并 `release()` `AudioRecord`。
   * **节拍器与分贝仪防干扰**（`ToolboxViewModel.selectTab`）：切入 `分贝仪` 时自动停止正在播放的节拍器，防止扬声器打拍自激干扰声级测量；`MetronomeScreen` 播放时通过 `view.keepScreenOn = true` 保持常亮；`ToolboxViewModel.onCleared()` 确保应用销毁时停止音频线程。
2. **节拍器无限拍与动画同步规则**：
   * `beatsPerMeasure = 0`（`MetronomeEngineLogic.INFINITE_BEATS`）代表 **无限拍**：`isAccentBeat()` 恒返回 `false`，永不触发“叮”声重音铃，仅循环播放干脆的木质“哒”声。
   * 摆锤动画在 `MetronomeScreen` 内通过 `withFrameNanos` 轮询 `AudioTrack.playbackHeadPosition` 锚点驱动，避免把 60/120 Hz 高频动画状态塞进 `StateFlow` 引发整页重组。
3. **签名与包体积**：
   * `release` 构建启用 `isMinifyEnabled = true` 与 `isShrinkResources = true`（当前使用 debug keystore 签名，便于直接安装测试），产物约 `2.0 MB`。

---

## 五、扩展新功能的开发规范

每新增一个百宝箱工具，建议严格沿用现有分层：
1. **纯算法层**：在 `app/src/main/java/com/toolbox/pocket/core/<feature>/` 下编写纯 Kotlin 计算与状态逻辑（不要引入 `android.*`），并在 `app/src/test/java/com/toolbox/pocket/core/<feature>/` 补齐 JUnit 单元测试。
2. **硬件层**（如需要）：在 `hardware/` 新增独立引擎类，明确启动/释放边界、线程模型与权限/异常兜底。
3. **界面层**：在 `ui/screens/<Feature>Screen.kt` 新建独立页面，复用 `InstrumentWidgets.kt` 与 `ToolboxColors`。
4. **状态与导航接线**：
   * 更新 `ToolboxTab`、`ToolboxViewModel.kt`、`OverviewScreen.kt`（增加入口卡片）及 `MainActivity.kt`（底部 `NavigationBar`；注意 Tab 已达 5 个，若后续继续扩展到 6 个以上，建议在总览页做宫格入口或将工具二级路由化，避免底部栏拥挤）。
   * 若 `ToolboxViewModel.kt` 继续膨胀，建议将各功能的 `UiState` 与方法拆分为独立 `ViewModel`（按 Tab 或 NavHost 作用域挂载）。

---

## 六、构建、真机安装与 GitHub 发布

1. **构建与测试**：
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\build.ps1
   ```
   成功后产出：
   * `outputs\随身百宝箱-v<版本>-release.apk`
   * `outputs\随身百宝箱-v<版本>-debug.apk`
2. **真机安装说明**：
   * 若使用小米 / HyperOS 手机通过 `adb install` 报错 `INSTALL_FAILED_USER_RESTRICTED`，需在手机「开发者选项」开启 **USB 安装**，或直接将 APK 发送到手机端安装。
3. **GitHub 推送与 Release（如需走代理）**：
   * 本机 GitHub CLI（`gh`）与 `git` 访问 GitHub 需设置本地代理：
     ```powershell
     $env:HTTP_PROXY="http://127.0.0.1:7890"
     $env:HTTPS_PROXY="http://127.0.0.1:7890"
     ```
   * 发布 GitHub Release 时，建议将 `outputs/` 下的中文 APK 复制为纯 ASCII 文件名（如 `PocketToolbox-v1.1.0-Android-release.apk`）并生成 `SHA256SUMS.txt` 一并上传。

---

## 七、演进记录

* **2026-11-28 · `v1.0.0` 初始版本**：搭建 Android 原生 Kotlin + Compose 架构，实现百宝箱总览、摄像头光强仪（APEX + Y 亮度模型）、麦克风分贝仪（IEC 61672-1 A 计权）与体感温度换算（Steadman / NOAA / Humidex），共 11 项单元测试全部通过。
* **2026-12-14 · `v1.1.0`（commit `7285325` / Tag `v1.1.0`）**：新增机械节拍器模块（`AudioTrack` 机械声学合成、30–260 BPM 调速与 Tap Tempo、2–12 拍重音及无限拍无“叮”声纯哒哒模式、机械摆锤与滑块配重动画），单元测试增至 16/16 通过；创建公开仓库 https://github.com/XingYu4m18/pocket_toolbox 并发布 Release `v1.1.0`。
* **2026-12-19 · 接手文档**：新增本 `AGENTS.md`。

---

## 八、后续修改记录模板

> 每次新增功能、修复问题或发版后，请在此追加记录：
> - **YYYY-MM-DD · 需求/问题摘要**：改动背景与目标 → 涉及文件 → 测试与构建结果。
