# NiSA 桌面 · 别克昂科拉个人版

我自己的车是 **别克昂科拉（Buick Encore）**，车机运行 **Android 4.4.4（API 19）**。这版桌面是我为这台车机改的。项目基于 [ybshayu/NiSA-Launcher](https://github.com/ybshayu/NiSA-Launcher) 二次开发，保留原项目的车机服务接口，重新设计了三个横屏桌面。

我希望平时上车能直接看到车速和正在播放的歌，打开导航只需点一下常用应用。停车时可以切到极简封面，换成自己喜欢的壁纸。

**当前版本 v1.1.18** · [更新记录](CHANGELOG.md) · [上游项目原版说明](https://github.com/ybshayu/NiSA-Launcher/blob/be62bac6099f571ca30eeb346156203a7e7ab831/README.md)

## 适合哪些车机

| 项目 | 适配情况 |
| --- | --- |
| 自用车型 | 别克昂科拉，Android 4.4.4 横屏车机。不同年份和改装主机的硬件接口可能不同。 |
| 系统版本 | 最低安装版本为 Android 4.1（API 16），目标版本为 Android 4.4（API 19）。Android 4.0 不在支持范围内。 |
| 屏幕 | 按横屏可用空间排版。布局测试覆盖 800×480、1024×600、1280×720、1920×1080 等十种尺寸。 |
| 其他安卓车机 | 可先试用桌面、应用列表、壁纸和音乐组件。原车数据能否显示取决于主机提供的服务和权限，单凭车型或安卓版本无法判断。 |
| 验证范围 | 已在雷电 3.127（Android 5.1.1，1920×1080）检查界面和 Poweramp 联动。Android 4.4.4 实车上的车速、油量、里程、原车音源和状态栏行为仍需验证。 |

上游项目面向 HSAE NTDA3 平台。本分支沿用了相关接口，尚未验证昂科拉各款主机是否提供兼容服务。

## 三个桌面

左右滑动切换桌面。日常桌面和全景座舱可以下拉控制中心，点 **屏幕模式**。极简封面不响应下拉控制中心或长按打开外观。可以在设置中切换屏幕模式。

| 模式 | 主要内容 |
| --- | --- |
| 日常桌面 | 左侧显示车速和白色车模，中间控制音乐，右侧默认显示月历，可切换到天气。底部是常用应用。 |
| 全景座舱 | 放大车速和车模，应用栏移到左侧。右侧显示本周日历或天气，下方是音乐，收到有效数据时可显示油量和里程。轻点车模可切换这两项的显示。 |
| 极简封面 | 时间和日期位置固定，壁纸缓慢移动。天气有实时数据或未满 12 小时的有效缓存时才显示。轻点封面显示或收起底栏。更换图片请进「设置 → 桌面 → 封面壁纸」。 |

## 常用操作

- **状态栏**　日常桌面和全景座舱左上角的时间可以点开桌面外观。顶栏透明无边框，内页和主页等高。时间、日期和星期统一用 23 号字，右侧状态图标和分隔线居中对齐。轻点内页的太阳或月亮切换昼夜壁纸。点右上角图标打开控制中心，三种桌面、控制中心和封面底栏共用深浅配色与四档磨砂强度。屏幕模式在控制中心切换。Wi-Fi、蓝牙的连接开关与状态图标的显示开关相互独立。
- **日历和天气**　日常桌面与全景座舱共用一个选择，默认日历。长按卡片可选日历、天气或设置城市，轻点天气可刷新。离线或没有有效天气时显示日历。之前选过天气时，恢复联网后日历下方会出现「显示天气」提示，点一下才切换。点 × 保留日历，之后可长按重新选择。
- **切到其他应用**　NiSA 只在自己的窗口内隐藏系统状态栏。进入导航、音乐等外部应用后，NiSA 顶栏随桌面一起隐藏，系统栏是否可见由当前应用和车机系统决定。
- **应用栏**　在桌面外观中选择五格或六格。第一格固定为「应用」，其余位置使用车机安装的真实应用图标。长按图标拖到目标位置，松手保存顺序。长按后原地松手可替换或移除，点空位添加。三个桌面分别记住排列。
- **拖到桌面**　在应用列表长按图标，拖到顶部提示框停留约 0.35 秒。保持按住，回到桌面后拖到常用栏的目标位置松手。图标插入落点，后面的快捷方式向右或向下顺移。满栏时末尾的快捷方式自动移出，应用仍保留在列表里。拖入已有快捷方式只会移动它。
- **应用列表**　按行从左上角排列。左右滑动可依次切换应用、壁纸和设置。可以搜索名称，筛选常用、下载或系统应用。长按拖动可跨行调整顺序，移出列表松手取消。筛选或搜索时只调整当前结果的顺序。长按后原地松手可设为常用或隐藏，点「整理」可找回隐藏应用。
- **音乐卡片**　轻点封面或曲名，默认打开上次识别到的播放器。长按可指定蓝牙音乐、Poweramp 等应用，选中后立即打开并记住选择。若原车播放器名称特殊，可从「其他应用」中选。点「跟随上次播放」恢复自动模式。在音乐组件内左滑下一首、右滑上一首，拖动进度条调整播放位置。组件外左右滑动切换桌面。播放键和手势始终控制当前音源。Poweramp 暂停后保留曲名、封面和进度，点播放继续。暂停时切到另一首歌，进度条立即归零。快速切回上一首也从零显示。封面跟随 Poweramp 的图片通知，同一专辑或文件夹内可以共用一张图。播放器明确返回无图时显示默认插画。在 Android 4.x 上，连续两次确认播放器进程已退出后才清空。系统限制进程可见性时可能保留上次信息。
- **真实频谱**　日常桌面和全景座舱从 Android 输出混音读取频谱，32 根音柱从左侧高频排到右侧低频。只在前台播放时采集。暂停后音柱收成白色虚线，保留 5 秒再淡出。未获得过有效信号时隐藏。原车蓝牙、USB、收音机可能绕过安卓混音。
- **封面律动**　在日常桌面或全景座舱的「桌面外观 → 封面律动」中选「波形」（默认）、「音柱」或「关闭」。律动跟随时钟位置，底栏收起后仍可显示。彩色波形沿用 v1.1.11 的流动曲线，起伏幅度随实测频谱变化。音柱仍跟随各频段强度。暂停或切歌时波形收成彩线，音柱变成白色虚线，持续无信号 5 秒后淡出。关闭封面律动不影响另外两个桌面。
- **外观**　日常桌面和全景座舱提供同一套外观面板，深浅配色和四档磨砂强度保持同步。从控制中心进入桌面外观时，背景保持同样的暗度。点按选档，也可以滑动后松手生效。玻璃使用缩小的壁纸采样并缓存绘制结果。
- **导航**　把已安装的导航应用放进应用栏，点图标直接进入导航。首页不内嵌地图。

## 车速和音乐从哪里来

[车速逻辑](launcher/app/src/main/java/io/github/ybshayu/ns/data/SpeedTrend.java) 优先使用车辆服务和诊断数据，缺少有效数据时再尝试 GPS 或导航广播。连续 2.6 秒没有有效样本时显示占位符。两侧线条根据车速变化表现加减速，红色表示速度下降，无法据此判断刹车踏板状态或实际动能回收。

[Poweramp 适配](launcher/app/src/main/java/io/github/ybshayu/ns/data/PowerampClient.java) 通过 [Poweramp 公开接口](https://github.com/maxmpz/powerampapi/tree/master/poweramp_api_lib) 接收曲目、歌手、专辑封面和播放进度。在 Poweramp build 709 上验证过播放中启动桌面和切歌后更新。封面由播放器提供。原车蓝牙、USB 和收音机仍依赖兼容的车机服务。

[Android Visualizer](https://developer.android.com/reference/android/media/audiofx/Visualizer) 读取系统混音需要 `RECORD_AUDIO` 和 `MODIFY_AUDIO_SETTINGS` 两项权限。桌面只读取频域数据，不打开麦克风，不保存或上传音频。

## 从源码构建

使用 Windows、JDK 17、Android SDK Platform 19 和 Build Tools 30.0.3。把 `JAVA_HOME` 和 `ANDROID_SDK` 分别指向 JDK 和 SDK 根目录。在仓库根目录运行下列命令。

```cmd
build.cmd
```

构建脚本直接调用 Android SDK 工具，无需 Android Studio 或 Gradle。首次构建会在 `launcher\keystore\` 生成本地调试签名，版本化安装包输出到 `launcher\build\out\`。覆盖安装需使用同一签名，请保留自己的密钥。构建脚本默认保留历史版本。

[布局测试](launcher/app/src/test/java/io/github/ybshayu/ns/ui/home/CockpitLayoutTest.java)、[应用排序测试](launcher/app/src/test/java/io/github/ybshayu/ns/ui/AppOrderTest.java)、[日历与天气测试](launcher/app/src/test/java/io/github/ybshayu/ns/ui/home/CardCalendarTest.java)、[暂停收尾测试](launcher/app/src/test/java/io/github/ybshayu/ns/ui/home/RhythmHoldTest.java)、[封面律动测试](launcher/app/src/test/java/io/github/ybshayu/ns/ui/home/CoverRhythmTest.java)、[频谱测试](launcher/app/src/test/java/io/github/ybshayu/ns/ui/home/SpectrumBandsTest.java)、[切歌进度测试](launcher/app/src/test/java/io/github/ybshayu/ns/data/TrackProgressTest.java)、[播放器测试](launcher/app/src/test/java/io/github/ybshayu/ns/data/MusicTargetTest.java) 和 [车速测试](launcher/app/src/test/java/io/github/ybshayu/ns/data/SpeedTrendTest.java) 可直接在主机 JDK 上运行，不需要连接车辆。

## 致谢与许可

感谢 [NiSA Launcher](https://github.com/ybshayu/NiSA-Launcher) 的原作者。玻璃边缘和封面动效参考 [Aerial Lite](https://github.com/pengchujin/aerial-tv/tree/main/lite)，应用搜索与管理参考 [Lawnchair](https://github.com/LawnchairLauncher/docs/blob/main/help/core-features/search.md) 和 [Fossify Launcher](https://github.com/FossifyOrg/Launcher)。

本项目为个人改版，与别克、通用汽车及相关厂商无隶属或合作关系。请在停车时安装和调试。代码沿用 [GPL-3.0](LICENSE)，保留[原项目声明](NOTICE)。字体及图标许可见 [Inter OFL](launcher/app/src/main/assets/cockpit/Inter-OFL.txt) 和 [Material 许可](launcher/app/src/main/assets/cockpit/Material-LICENSE.txt)。第三方壁纸、商标和其他媒体的权利归各自权利人所有。
