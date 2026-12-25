<p align="center">
  <img src="launcher/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="76" height="76" alt="NiSA 桌面图标">
</p>

<h1 align="center">NiSA 车机桌面</h1>

<p align="center">别克昂科拉个人版 · Android 4.4.4</p>

<p align="center">
  <a href="https://github.com/Xzst3/NiSA-Launcher/releases/download/v1.1.18/NisaLauncher_v1.1.18.apk"><strong>下载 APK · v1.1.18</strong></a>
  &nbsp; · &nbsp; <a href="docs/guide.md">使用指南</a>
  &nbsp; · &nbsp; <a href="https://github.com/Xzst3/NiSA-Launcher/tree/v1.1.18">本版源码</a>
</p>

![日常桌面，左侧显示车速和白色昂科拉，中间是专辑封面和播放控制，右侧是月历，底部为常用应用](docs/showcase/daily.webp)

我的昂科拉还在用 Android 4.4.4。我想让这块老屏幕一亮起来，就能看清车速、认出正在放的歌，点一下就进导航。于是我给它做了三种横屏布局。

上图是**日常桌面**。在音乐卡片上左右滑动能切歌，在卡片外滑动就能切换到下面两种布局。

| 全景座舱 | 极简封面 |
| :---: | :---: |
| [![全景座舱，放大的车速与白色车模，两条红色线表示正在减速](docs/showcase/panorama.webp)](docs/showcase/panorama.webp) | [![极简封面，收起底栏后只留下时间、日期和自选壁纸](docs/showcase/cover.webp)](docs/showcase/cover.webp) |
| 放大车速和车模。加速时拖尾亮蓝，减速时变红。 | 壁纸缓缓移动，时钟留在原位。轻点画面唤回底栏。 |

<sub>界面截自雷电 3.127，分辨率为 1920 × 1080。车速为演示数据，拖尾根据速度变化绘制，不代表实际刹车或动能回收。</sub>

## 这台车机能用吗？

- **老款安卓横屏车机**　最低 Android 4.1（API 16），目标 Android 4.4（API 19）。布局测试覆盖 800×480、1024×600、1280×720、1920×1080 等 10 种尺寸。
- **原车数据**　沿用上游 HSAE NTDA3 接口。车速、油量、里程和原车音源取决于主机服务。雷电上已检查界面和 Poweramp 联动，昂科拉 Android 4.4.4 实车数据仍待验证。
- **Android 14**　系统会拦截这版 APK 的常规新安装，详见 [Android 安装限制](https://developer.android.com/about/versions/14/behavior-changes-all?hl=zh-cn#minimum-target-api-level)。

停车后[下载安装包](https://github.com/Xzst3/NiSA-Launcher/releases/latest)，安装并打开「NiSA桌面」。按车机主页键，如果系统弹出桌面选择框，建议先选「仅此一次」，确认能正常返回原桌面后再设为默认。

## 先把桌面调成你习惯的样子

| 控制中心 | 桌面外观 |
| :---: | :---: |
| [![控制中心，可调整 Wi-Fi、蓝牙和顶栏图标，底部为桌面外观与屏幕模式](docs/showcase/controls.webp)](docs/showcase/controls.webp) | [![桌面外观，提供深浅色、四档磨砂、导航栏图标数量和封面律动选项](docs/showcase/appearance.webp)](docs/showcase/appearance.webp) |

1. **换布局和配色**　在日常桌面或全景座舱点右上角，选「屏幕模式」或「桌面外观」。深浅配色和四档磨砂会同步到控制中心和封面底栏。
2. **把导航放到顺手的位置**　在应用列表长按图标，拖到顶部提示框稍停，别松手。回到桌面后拖到想放的位置，后面的图标会依次让位。
3. **选播放器和律动**　长按专辑封面指定播放器。播放时，日常桌面和全景座舱显示真实频谱。极简封面可选彩色波形、白色音柱或关闭。音源无法读取时自动隐藏。
4. **换成自己的壁纸**　进入「设置 → 桌面 → 封面壁纸」。日常桌面与全景座舱默认显示日历，长按卡片可以选天气。

更多操作见[使用指南](docs/guide.md)，包括蓝牙音乐、Poweramp 续播、应用排序和车速来源。

## 源码与构建

这里展示的是 [v1.1.18](https://github.com/Xzst3/NiSA-Launcher/tree/v1.1.18)。**继续二次开发，请从 [dev 分支](https://github.com/Xzst3/NiSA-Launcher/tree/dev) 开始。** `main` 的应用代码仍停在 v1.1.8。[查看所有发布版本](https://github.com/Xzst3/NiSA-Launcher/releases)

Windows 下准备 JDK 17、Android SDK Platform 19 和 Build Tools 30.0.3，设置好 `JAVA_HOME` 与 `ANDROID_SDK` 后运行以下命令。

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
