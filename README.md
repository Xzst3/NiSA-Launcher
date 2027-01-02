<p align="center">
  <img src="launcher/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="76" height="76" alt="NiSA 桌面图标">
</p>

<h1 align="center">NiSA 车机桌面</h1>

<p align="center"><strong>主适配 Android 4.4</strong> · 最低支持 Android 4.1</p>

<p align="center">
  <a href="https://github.com/Xzst3/NiSA-Launcher/releases/download/v2.0.2/NisaLauncher_v2.0.2.apk"><strong>下载车机桌面 v2.0.2</strong></a>
  &nbsp; · &nbsp; <a href="https://github.com/Xzst3/NiSA-Launcher/releases/download/v1.1.37/Hoax-TV-v1.0.9.apk"><strong>下载电视播放页 v1.0.9</strong></a>
  &nbsp; · &nbsp; <a href="docs/guide.md">使用指南</a>
  &nbsp; · &nbsp; <a href="https://github.com/Xzst3/NiSA-Launcher/tree/dev">新版源码在 dev</a>
</p>

![日常桌面，车速、专辑封面和月历并排显示，底栏可直接打开应用、壁纸和设置](docs/showcase/daily.webp)

为了让老车机焕发第二春，我基于 [NiSA-Launcher](https://github.com/ybshayu/NiSA-Launcher) 重构了桌面界面。三种横屏布局用大字突出车速和歌名，用毛玻璃卡片把常用功能分开，让老屏幕也有现代座舱的观感。

为了让老硬件用起来更流畅，我精简了代码和资源。应用列表、壁纸和设置页等到第一次打开时才加载，图标和壁纸在后台读取，短时间内重复的刷新也会合并。

上图是**日常桌面**。在音乐卡片里左右滑动切歌，在卡片外左右滑动切换桌面。把常用的导航应用拖到底栏，点一下就能出发。

| 全景座舱 | 极简封面 |
| :---: | :---: |
| [![全景座舱，中央显示车速、车模、油量和里程](docs/showcase/panorama.webp)](docs/showcase/panorama.webp) | [![极简封面，时钟和音乐波形叠在自选壁纸上](docs/showcase/cover.webp)](docs/showcase/cover.webp) |
| 车速和车模居中放大，加速时拖尾亮蓝，减速时变红。图中的油量和里程为演示数据，新版已隐藏。 | 壁纸缓缓移动，时钟留在原位。底栏默认 6 秒后收起，从屏幕底部上滑即可唤回。 |

## 停车后，长按封面听歌

在**极简封面**长按底栏以外的位置，进入全屏播放页。顶部默认只留时间，轻点空白处显示返回和样式按钮，再点收起。右上角可选「简洁」「全屏频谱」「星尘光影」。长按画面、按返回键或主页键都能回到封面。

| 车机内置播放页 · 星尘光影 | Hoax TV 独立播放页 · 全屏频谱 |
| :---: | :---: |
| [![车机横屏播放页，落日封面旁是随音乐变化的八层彩色波形](docs/showcase/player.webp)](docs/showcase/player.webp) | [![电视播放页，顶部只留时间，白色频谱位于进度条上方和屏幕下沿](docs/showcase/tv.webp)](docs/showcase/tv.webp) |
| 左右滑动切歌，点专辑图打开播放器。接收到 Poweramp 的模式信息后，左侧切换循环，右侧切换随机。 | 按确定播放或暂停，左右切歌，长按快退或快进。按上切换样式，按下打开 Poweramp，长按上、下分别切换随机和循环。 |

**想在电视上用播放页？** 在同一台 Android 4.3 或更高版本的电视或盒子上安装 [Hoax TV](https://github.com/Xzst3/NiSA-Launcher/tree/v1.1.37/hoax-tv) 和兼容的 Poweramp。Poweramp 负责播放音乐，Hoax TV 负责显示和控制。车机桌面已内置播放页，无需另装电视版。

<sub>截图来自旧版桌面的雷电模拟器演示。v2.0.2 放大了应用名和常用栏文字，内置壁纸已换成「金克丝」。图中车速、油量、里程、曲目和频谱为演示数据。实际频谱依赖系统混音，无有效信号时会隐藏。</sub>

## 这台车机能用吗？

- **横屏车机**　主要适配 Android 4.4（含 4.4.4，目标 API 19），最低支持 Android 4.1（API 16）。布局测试覆盖 800×480、1024×600、1280×720 和 1920×1080 等分辨率。
- **车速与光效**　优先使用系统 GPS，其次读取高德车机版的实时车速。过滤短暂的低速漂移，连续 2.6 秒没有有效数据时显示 `--`。道路光效默认跟随车速变化，仅供展示。请以原车仪表为准。
- **原车接口**　指定 GM 固件的 RKPX3 车机支持车外温度、原车音源、方向盘媒体键和信号自检。桌面自动根据刹车信号点亮道路红光和车模刹车灯，信号不可用时按车速变化显示。其他设备沿用通用桌面。[查看适配范围和操作](docs/vehicle-adapter.md)
- **Android 14**　系统会拦截这两个 APK 的常规新安装，详见 [Android 安装限制](https://developer.android.com/about/versions/14/behavior-changes-all?hl=zh-cn#minimum-target-api-level)。

停车后[下载安装包](https://github.com/Xzst3/NiSA-Launcher/releases/latest)，安装并打开「NiSA桌面」。按车机主页键，如果系统弹出桌面选择框，建议先选「仅此一次」，确认能正常返回原桌面后再设为默认。

## 先把桌面调成你习惯的样子

| 控制中心 | 桌面外观 |
| :---: | :---: |
| [![控制中心，提供关闭屏幕、连接设置和屏幕模式](docs/showcase/controls.webp)](docs/showcase/controls.webp) | [![桌面外观，提供深浅色、四档磨砂、导航栏图标数量和封面律动选项](docs/showcase/appearance.webp)](docs/showcase/appearance.webp) |

1. **暂时关闭屏幕**　在控制中心点「关闭屏幕」，桌面变黑并暂停动效，音乐继续播放。轻触屏幕或按返回键恢复。液晶背光能否完全熄灭取决于车机。
2. **换布局和配色**　在日常桌面或全景座舱，从右上方日历或天气卡片向下滑，打开控制中心。选「屏幕模式」或「桌面外观」。深浅配色和四档磨砂会同步到控制中心和封面底栏。
3. **把导航放到顺手的位置**　在应用列表长按图标，拖到顶部提示框稍停，别松手。回到桌面后拖到想放的位置，后面的图标会依次让位。
4. **选播放器和律动**　长按音乐卡片的封面或歌名，指定轻点时打开的播放器。日常桌面和全景座舱可显示实时频谱。极简封面可选彩色波形、白色音柱或关闭。
5. **换成自己的壁纸**　进入「设置 → 桌面 → 封面壁纸」，为极简封面选一张图。
6. **选择日历或天气**　日常桌面与全景座舱默认显示日历。长按卡片可选天气，轻点天气卡可刷新。城市可手选或按 IP 估算，天气数据来自 [Open-Meteo](https://open-meteo.com/)。

更多操作见[使用指南](docs/guide.md)，包括指定音乐应用、Poweramp 续播、应用排序和车速来源。

## 源码与构建

**新版源码在 [dev 分支](https://github.com/Xzst3/NiSA-Launcher/tree/dev)。** `main` 同步新版文档，应用代码保留在 v1.1.8。复现本次车机桌面请使用 [v2.0.2 标签](https://github.com/Xzst3/NiSA-Launcher/tree/v2.0.2)。电视版 v1.0.9 仍在 [v1.1.37 发布页](https://github.com/Xzst3/NiSA-Launcher/releases/tag/v1.1.37)。[查看所有发布版本](https://github.com/Xzst3/NiSA-Launcher/releases)

车机源码在 [launcher](https://github.com/Xzst3/NiSA-Launcher/tree/dev/launcher)，电视版源码与构建说明在 [hoax-tv](https://github.com/Xzst3/NiSA-Launcher/tree/dev/hoax-tv)。两者独立构建，分别安装。

构建车机桌面时，在 Windows 下准备 JDK 17、Android SDK Platform 19 和 Build Tools 30.0.3，设置好 `JAVA_HOME` 与 `ANDROID_SDK` 后运行以下命令。

```cmd
git clone --branch dev https://github.com/Xzst3/NiSA-Launcher.git
cd NiSA-Launcher
build.cmd
```

安装包输出到 `launcher\build\out\`。无需 Android Studio 或 Gradle。[构建与测试说明](docs/guide.md#构建与测试) · [更新日志](https://github.com/Xzst3/NiSA-Launcher/blob/dev/CHANGELOG.md)

如果这版桌面让你的老车机更好用了，欢迎点个 **Star**，或把它分享给还在用 Android 4.x 车机的朋友。

## 致谢与许可

感谢 [ybshayu/NiSA-Launcher](https://github.com/ybshayu/NiSA-Launcher) 开放源码。毛玻璃效果、封面动效和天气实现参考 [Aerial Lite](https://github.com/pengchujin/aerial-tv/tree/main/lite)，应用管理参考 [Lawnchair](https://github.com/LawnchairLauncher/Launcher) 和 [Fossify Launcher](https://github.com/FossifyOrg/Launcher)。

代码沿用 [GPL-3.0](LICENSE)，保留[原项目声明](NOTICE)。[Inter 字体许可](launcher/app/src/main/assets/cockpit/Inter-OFL.txt) · [Material 图标许可](launcher/app/src/main/assets/cockpit/Material-LICENSE.txt) · [天气数据与相关许可](https://github.com/Xzst3/NiSA-Launcher/blob/v2.0.2/launcher/app/src/main/assets/weather/NOTICE.txt)。第三方壁纸、专辑封面和商标归各自权利人所有。

本项目为个人开源改版，与别克、通用汽车及相关厂商无隶属、合作或授权关系。
