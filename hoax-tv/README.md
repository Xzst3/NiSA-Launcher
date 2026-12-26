# Hoax 播放页 · TV 版

[下载 Hoax TV v1.0.2](https://github.com/Xzst3/NiSA-Launcher/releases/download/v1.1.30/Hoax-TV-v1.0.2.apk) · [返回 NiSA 桌面](../README.md)

从 [NiSA 车机桌面个人版](https://github.com/Xzst3/NiSA-Launcher/tree/dev) 提取的独立横屏播放页。适合装有 Poweramp 的 Android 4.3 电视或电视盒子。应用和 Poweramp 运行在同一台设备上。包名 `cn.hoax.tv`，最低 API 18，目标 API 19。

![Hoax TV 横屏播放页，左侧是落日封面，右侧是曲目、频谱和播放控制](../docs/showcase/tv.webp)

<sub>雷电 3.127 截图，使用示例曲目和模拟频谱。实际频谱取决于设备的音频输出。</sub>

## 使用

1. 在电视上安装并打开 Poweramp，确认它能找到音乐并已有播放队列。
2. 安装 `Hoax-TV-v1.0.2.apk`，从电视应用列表打开「Hoax 播放页」。打开应用不会自动播放。
3. 按确定播放，或按下键去 Poweramp 选歌，再用返回键回到播放页。退出播放页不会停止 Poweramp。

| 遥控器 | 操作 |
| --- | --- |
| 确定、播放暂停 | 播放或暂停 |
| 左、右 | 上一首、下一首 |
| 长按左、右 | 预览快退、快进，松开后跳转。遥控器需支持按键重复，歌曲需有时长 |
| 上 | 轮换简洁、全屏频谱、星尘光影，保存上次选择 |
| 下 | 打开 Poweramp |
| 返回 | 退出播放页 |

顶部只显示时间，切换样式时不弹文字。触屏或鼠标可点封面打开 Poweramp，长按空白处切换样式，拖进度条定位，左右划动切歌。播放时保持亮屏。

## 兼容性和权限

通过 [Poweramp 的公开接口](https://github.com/maxmpz/powerampapi) 读取歌名、歌手、时长、播放状态和封面，并向指定播放器发送控制命令。兼容旧版广播字段。支持情况取决于所装的 Poweramp 版本和电视固件。没有曲目信息时，先进入 Poweramp 选择一首本地音乐，再返回。

- 音频与修改音频设置权限供 Android Visualizer 读取系统输出混音。没有录音文件或网络上传。电视不支持音频效果、播放器绕过系统混音或没有有效频谱信号时，频谱会隐藏。
- Android 4.3 和 4.4 的存储读取权限用于旧版播放器仅提供路径时加载主共享存储里的封面。Poweramp 直接给出的位图优先。只收到外接 U 盘上的图片路径或未提供封面时会显示默认唱片。
- 不含车机桌面、车模、壁纸、音频文件或解码器，也不接管系统 Home 键。

## 离线构建

Windows、JDK 17、Android SDK Build Tools 34.0.0 或 30.0.3，以及 Android 4.3 平台的 android.jar。在 `hoax-tv` 目录下运行 `build.cmd`。将 `JAVA_HOME` 和 `ANDROID_SDK` 分别指向 JDK 和 SDK 根目录。脚本默认查找 `platforms\android-18\android.jar`，也可用环境变量 `ANDROID_18_JAR` 指定平台库，或给 `build.ps1` 传入 `-SDK`、`-JDK`、`-Android18`。构建会运行本地测试、生成图标、签名并校验 APK。首次构建会生成独立签名。保留本地 signing 目录用于后续升级，私钥和密码不要分发。

沿用 NiSA-Launcher 的 GPLv3 许可证，见 [LICENSE](LICENSE) 和[原项目声明](../NOTICE)。此版本提取并修改播放页、波形、频谱与 Poweramp 联动代码，增加电视遥控器控制和独立入口。
