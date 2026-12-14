# 随身百宝箱（Pocket Toolbox）

基于 Kotlin + Jetpack Compose + Material 3 + CameraX 构建的 Android 多功能环境感知工具箱。

## 核心功能

1. **百宝箱总览**
   - 聚合三项工具实时状态与快捷入口
   - 自动探测设备硬件与传感器可用性（摄像头、麦克风、环境光传感器、温湿度/气压传感器等）
2. **摄像头光强仪（Lux Meter）**
   - 通过 CameraX + `Camera2Interop` 获取实时快门时间、ISO 感光度、光圈 f 值，结合 YUV 帧 Y 通道线性亮度，按 APEX / ISO 2720 模型测算照度（Lux）与 `EV₁₀₀`
   - 支持前后镜头切换、全局测光 / 中心点测光、暂停定格、最值/均值统计、实时趋势折线图与校准系数微调（若设备内置硬件光感可一键对齐参考）
3. **麦克风分贝仪（Sound Level Meter）**
   - 基于 `AudioRecord` 44.1 kHz 16-bit PCM 采集声波样本
   - 内置 IEC 61672-1 数字 A 计权滤波器 `dB(A)` 与平直 `dB(Z)` 切换，支持快响应（125 ms）/ 慢响应（1.0 s）、常规/原始低增益输入、等效连续声级 `Leq`、峰值保持与校准补偿
4. **体感温度换算（Apparent Temperature）**
   - 根据环境温度、相对湿度与可选风速实时换算体感温度
   - 同时提供 Steadman 综合体感温度、美国 NOAA 炎热指数（Heat Index）、加拿大湿热指数（Humidex）、风寒温度、露点温度、水汽压与绝对湿度，以及穿衣与防护建议
5. **机械节拍器（Mechanical Metronome）**
   - 基于 `AudioTrack` 样本级低延迟流式合成，具备真实机械摆锤动画与随 BPM 上下滑动的铜配重块
   - 支持速度调节（30–260 BPM、点按测速、直输 BPM）与每小节节拍数调节（2–12 拍，第 1 拍发出机械铃“叮”声）
   - 支持**无限拍（无重音）模式**：关闭“叮”铃重音，像机械节拍器拉开重音杆一样持续均匀“哒、哒、哒”打拍

## 编译构建

所有源码、测试与构建产物均位于本目录（`D:\Antigravity_ws\安卓百宝箱`）：

```powershell
.\build.ps1
```

输出安装包位于 `outputs/` 目录：
- `outputs/随身百宝箱-v1.1.0-release.apk`（R8 优化压缩版，推荐安装）
- `outputs/随身百宝箱-v1.1.0-debug.apk`（调试版）

> 若使用小米 / HyperOS 手机通过 `adb install` 安装失败（`INSTALL_FAILED_USER_RESTRICTED`），可在开发者选项中开启“USB 安装”，或直接将 APK 发送到手机端点击安装。
