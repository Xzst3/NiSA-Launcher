<p align="center">
  <img src="launcher/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="76" height="76" alt="NiSA 桌面图标">
</p>

<h1 align="center">NiSA 车机桌面</h1>

<p align="center">为我的 2016 款别克昂科拉而做 · Android 4.4.4</p>

<p align="center">
  <a href="https://github.com/Xzst3/NiSA-Launcher/releases/download/v1.1.30/NisaLauncher_v1.1.30.apk"><strong>下载车机桌面 v1.1.30</strong></a>
  &nbsp; · &nbsp; <a href="https://github.com/Xzst3/NiSA-Launcher/releases/download/v1.1.30/Hoax-TV-v1.0.2.apk"><strong>下载电视播放页 v1.0.2</strong></a>
  &nbsp; · &nbsp; <a href="docs/guide.md">使用指南</a>
  &nbsp; · &nbsp; <a href="https://github.com/Xzst3/NiSA-Launcher/tree/dev">新版源码在 dev</a>
</p>

![日常桌面，车速、专辑封面和月历并排显示，底栏可直接打开应用、壁纸和设置](docs/showcase/daily.webp)

我的昂科拉还在用 Android 4.4.4。我希望屏幕亮起来时能一眼看清车速、认出正在放的歌，点一下就进导航。于是我给它做了三种横屏布局，还把全屏播放页单独做成了一个能用遥控器操作的电视应用。

上图是**日常桌面**。在音乐卡片上左右滑动可以切歌，在卡片外滑动可以切换桌面。

| 全景座舱 | 极简封面 |
| :---: | :---: |
| [![全景座舱，中央显示车速、车模、油量和里程](docs/showcase/panorama.webp)](docs/showcase/panorama.webp) | [![极简封面，时钟和音乐波形叠在自选壁纸上](docs/showcase/cover.webp)](docs/showcase/cover.webp) |
| 放大车速和车模。加速时两侧亮蓝，减速时变红。车机提供油量和里程时，轻点车模可切换显示。 | 壁纸缓缓移动，时钟留在原位。底栏默认 6 秒后收起，从屏幕底部上滑即可唤回。 |

## 停车后，长按封面听歌

在**极简封面**长按底栏以外的位置，进入全屏播放页。右上角可选「简洁」「全屏频谱」「星尘光影」。轻点空白处可以收起顶部两个按钮，时间会保留。长按画面、按返回键或主页键都能回到封面。

| 车机内置播放页 · 星尘光影 | Hoax TV 独立播放页 · 全屏频谱 |
| :---: | :---: |
| [![车机横屏播放页，落日封面旁是随音乐变化的八层彩色波形](docs/showcase/player.webp)](docs/showcase/player.webp) | [![电视播放页，顶部只留时间，白色频谱位于进度条上方和屏幕下沿](docs/showcase/tv.webp)](docs/showcase/tv.webp) |
| 左右滑动切歌，点专辑图打开播放器。使用 Poweramp 或已接入的原车 USB 时可以拖动进度条。 | 遥控器按确定播放或暂停，左右切歌，长按快进或快退，按上切换样式，按下打开 Poweramp。 |

**电视上只装 [Hoax TV](https://github.com/Xzst3/NiSA-Launcher/tree/v1.1.30/hoax-tv) 和 Poweramp 就能用。** 电视版最低支持 Android 4.3，两个应用需要装在同一台电视或盒子上。音乐由 Poweramp 播放，Hoax TV 负责显示和控制。车机桌面已内置播放页，无需再装电视版。

<sub>截图来自雷电 3.127，分辨率 1920 × 1080，全景座舱采用软件绘制截图。车速、油量、里程、曲目及频谱使用演示数据。实车拖尾根据速度变化绘制，无法反映刹车踏板或动能回收状态。实际频谱需要设备支持音频采集，读不到时会隐藏。</sub>

## 这台车机能用吗？

- **老款安卓横屏车机**　最低 Android 4.1（API 16），目标 Android 4.4（API 19）。布局测试覆盖 800×480、1024×600、1280×720、1920×1080 等 10 种尺寸。
- **原车数据**　沿用上游 HSAE NTDA3 接口。车速、油量、里程和原车音源取决于主机服务。雷电上已检查界面和 Poweramp 联动，昂科拉 Android 4.4.4 实车数据仍待验证。
- **Android 14**　系统会拦截这两个 APK 的常规新安装，详见 [Android 安装限制](https://developer.android.com/about/versions/14/behavior-changes-all?hl=zh-cn#minimum-target-api-level)。

停车后[下载安装包](https://github.com/Xzst3/NiSA-Launcher/releases/latest)，安装并打开「NiSA桌面」。按车机主页键，如果系统弹出桌面选择框，建议先选「仅此一次」，确认能正常返回原桌面后再设为默认。

## 先把桌面调成你习惯的样子

| 控制中心 | 桌面外观 |
| :---: | :---: |
| [![控制中心，提供关闭屏幕、连接设置和屏幕模式](docs/showcase/controls.webp)](docs/showcase/controls.webp) | [![桌面外观，提供深浅色、四档磨砂、导航栏图标数量和封面律动选项](docs/showcase/appearance.webp)](docs/showcase/appearance.webp) |

1. **暂时关闭屏幕**　在控制中心点「关闭屏幕」，音乐会继续播放。轻触屏幕或按返回键恢复，液晶背光能否完全熄灭取决于车机。
2. **换布局和配色**　在日常桌面或全景座舱点右上角，选「屏幕模式」或「桌面外观」。深浅配色和四档磨砂会同步到控制中心和封面底栏。
3. **把导航放到顺手的位置**　在应用列表长按图标，拖到顶部提示框稍停，别松手。回到桌面后拖到想放的位置，后面的图标会依次让位。
4. **选播放器和律动**　长按专辑封面指定播放器。播放时，日常桌面和全景座舱显示真实频谱。极简封面可选彩色波形、白色音柱或关闭。音源无法读取时自动隐藏。
5. **换成自己的壁纸**　进入「设置 → 桌面 → 封面壁纸」。日常桌面与全景座舱默认显示日历，长按卡片可以选天气。

更多操作见[使用指南](docs/guide.md)，包括蓝牙音乐、Poweramp 续播、应用排序和车速来源。

## 源码与构建

车机桌面当前版本为 [v1.1.30](https://github.com/Xzst3/NiSA-Launcher/tree/v1.1.30)。**继续二次开发，请从 [dev 分支](https://github.com/Xzst3/NiSA-Launcher/tree/dev) 开始。** `main` 的应用代码仍停在 v1.1.8。[查看所有发布版本](https://github.com/Xzst3/NiSA-Launcher/releases)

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

基于 [ybshayu/NiSA-Launcher](https://github.com/ybshayu/NiSA-Launcher) 二次开发。感谢原作者开放车机服务接口和源码。玻璃边缘与封面动效参考 [Aerial Lite](https://github.com/pengchujin/aerial-tv/tree/main/lite)，应用管理参考 [Lawnchair](https://github.com/LawnchairLauncher/Launcher) 和 [Fossify Launcher](https://github.com/FossifyOrg/Launcher)。

个人改版，与别克、通用汽车及相关厂商无隶属或合作关系。代码沿用 [GPL-3.0](LICENSE)，保留[原项目声明](NOTICE)。[Inter 字体许可](launcher/app/src/main/assets/cockpit/Inter-OFL.txt) · [Material 图标许可](launcher/app/src/main/assets/cockpit/Material-LICENSE.txt)。第三方壁纸、专辑封面和商标归各自权利人所有。
