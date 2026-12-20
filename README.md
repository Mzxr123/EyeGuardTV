# 护眼TV · EyeGuardTV

> **主打电视 / 投影端的护眼守护软件**：定时休息、晚间宵禁、午休禁用、悬浮时钟与倒计时、开机自启，让家里的大屏「到点就休息」。

[![Android](https://img.shields.io/badge/Android-5.0%2B-3DDC84?logo=android&logoColor=white)](#)
[![Version](https://img.shields.io/badge/version-v6.4-blue)](../../releases/latest)
[![License](https://img.shields.io/badge/license-MIT-green)](LICENSE)

护眼TV 是一款面向 **Android 电视 / 投影仪 / 电视盒子** 的护眼工具。电视和投影比手机更容易让人一刷就是一下午，护眼TV 用遥控器就能操作，帮你把「看多久、几点必须停」管起来。

> 已在 **联想小新 100S 投影仪（Android 9）** 上持续实机验证；其他 Android 电视/投影按固件差异可能需要少量适配（见「兼容性说明」）。

---

## ✨ 功能特性

| 功能 | 说明 |
| --- | --- |
| 🟩 **小憩提醒** | 每看 N 分钟弹出全屏绿屏强制休息（可设持续时间），也可以开「严格模式」不允许跳过 |
| 😌 **长休息** | 低频、较长时间的深度休息，单独设置开关、间隔、时长与严格模式 |
| 🔴 **悬浮倒计时** | 屏幕正上方居中红色大数字显示剩余时间（只保留数字，不显示文字）；出现时机可调（常显 / 最后 N 分钟） |
| 🕘 **悬浮当前时间** | 右上角白色 24 小时制大数字时钟，与剩余时间同字号；**只在看视频等应用里显示**，桌面与系统级应用自动隐藏；主页一键「显示当前时间：开/关」 |
| 🌙 **晚间宵禁** | 工作日 / 周末分别设置关机时间（默认工作日 22:30、休息日 23:30），到点锁定页面，并自动走系统关机流程；早上（默认 07:30 后）才允许开机使用，**超过时间才开机也会直接锁定** |
| 🛏️ **午休禁用** | 每天到点自动锁定，页面显示「快去睡午觉」，到结束时间自动解锁；时间轴 1:00–6:00、**每 30 分钟一档**（默认 13:00–18:00），可自由调整 |
| 🎮 **遥控器适配** | 全界面方向键 + OK 键操作；锁定时拦截返回键，长按 OK 3 秒可进入 10 分钟维护模式（临时解除） |
| 🚀 **开机自启 + 保活** | 前台服务 + 独立哨兵进程 + 无障碍服务复活 + 闹钟/JobScheduler 看门狗；可选择「桌面中继」接管 Home 键，让系统更难把守护停掉 |
| 🛠️ **可调规则** | 规则设置页全部滑杆可调，支持保存 / 恢复默认；内置「预览锁定页」「测试绿屏 15 秒」「工具与日志」方便排查 |
| 🔒 **完全本地** | 不申请联网权限，不收集、不上传任何数据，所有配置只保存在本机 |

## 📸 截图

| 主页（护眼TV） | 关闭右上角当前时间 |
| --- | --- |
| ![主页](docs/screenshots/main.jpg) | ![关闭当前时间](docs/screenshots/clock-off.jpg) |

| 规则设置 | 小电视播放页（右上角白色当前时间） |
| --- | --- |
| ![规则设置](docs/screenshots/settings.jpg) | ![小电视](docs/screenshots/tv-player.jpg) |

| 午休锁定页「快去睡午觉」 | 桌面（Aerial）自动隐藏时钟 |
| --- | --- |
| ![锁定页](docs/screenshots/lock.jpg) | ![桌面](docs/screenshots/desktop.jpg) |

## 📥 安装

1. 到 [Releases](../../releases/latest) 下载最新 `EyeGuardTV_vX.X.apk`；
2. 用 U 盘拷到电视 / 投影仪安装（需在系统设置里允许「未知来源应用」），或电脑用 ADB：
   ```bash
   adb install -r EyeGuardTV_v6.4.apk
   ```
3. 打开「护眼TV」，按提示完成首次授权（见下）。

**运行要求**：Android 5.0（API 21）及以上；为电视遥控器操作设计，触摸屏也能用。`minSdk 21 / targetSdk 25`，不依赖 Google 服务。

## 🔐 首次使用需要开的权限

| 权限 | 用途 | 不给会怎样 |
| --- | --- | --- |
| **显示在其他应用上层**（悬浮窗） | 右上角当前时间、正上方剩余时间倒计时 | 自动退回「免权限通知模式」，倒计时仅能简单提示 |
| **使用情况访问权限** | 判断当前前台是哪个应用（决定悬浮时钟显不显示、是否在桌面） | 悬浮时钟可能一直隐藏 |
| **无障碍服务** | 锁定页拦截 Home / 返回键、保活复活、自动完成关机确认 | 锁定页可能被 Home 键逃逸，系统强停后不易自愈 |
| **电池优化白名单** | 防止系统省电杀后台 | 守护可能被系统定时清理 |

> 所有权限都只在本机使用，应用本身**没有 `INTERNET` 权限**。

## 🧭 使用说明（遥控器）

- **主页**：显示守护状态、下次休息倒计时、当前规则摘要；下方依次是 规则设置、预览锁定页、测试绿屏 15 秒、悬浮倒计时：开/关、显示当前时间：开/关、开机必自启（桌面中继）：开/关、维护模式（暂停 10 分钟）、工具与日志。方向键移动焦点，OK 键执行。
- **规则设置**：选中滑杆后按 ◀ ▶ 每按一次走一格；勾选框按 OK 切换；改完点最下面「保存」。
- **锁定页 / 休息页**：只有长按 OK 键 3 秒才能进入 10 分钟维护模式（临时解除）；维护模式到期自动恢复。

### 默认规则

| 项目 | 默认值 |
| --- | --- |
| 小憩 | 开，每 25 分钟休息 2 分钟，不严格 |
| 长休息 | 关（1 分钟 / 每 150 分钟） |
| 悬浮倒计时 | 开，最后 5 分钟出现（可调为常显） |
| 当前时间悬浮时钟 | 开（右上角白色 24h）；桌面 / 系统级应用自动隐藏 |
| 午休（下午禁用） | 开，13:00–18:00（时间轴 1:00–6:00，每 30 分钟一档） |
| 晚间关机 | 工作日 22:30，休息日（周五、周六晚）23:30 |
| 早上允许开机 | 07:30 之后 |

## 🔨 从源码构建

环境：JDK 11+（推荐 17）、Android SDK Platform 33、Gradle 7.6.x（AGP 7.4.2）。用 Android Studio 直接打开仓库根目录也可以。

```bash
# 命令行构建（Linux / macOS / Windows）
gradle assembleRelease --no-daemon
# 产物：app/build/outputs/apk/release/app-release.apk
```

**关于签名**：仓库不包含任何签名密钥。把 `keystore.properties.example` 复制为 `keystore.properties` 并填入自己的 keystore 信息，release 包会用它签名；没有该文件时自动退回 debug 签名。

GitHub Actions（`.github/workflows/android.yml`）会在每次 push 时自动构建 debug APK，可在 Actions 页面下载产物。

### 项目结构

```
app/src/main/
├── AndroidManifest.xml
├── java/com/family/pguard/
│   ├── MainActivity.java            # 主页
│   ├── SettingsActivity.java        # 规则设置（滑杆 / 勾选 / 保存）
│   ├── GuardService.java            # 核心守护服务：计时、休息、宵禁、午休判定
│   ├── GuardService2.java           # 独立 :bg 哨兵进程
│   ├── GuardAccessibilityService.java  # 无障碍：按键拦截、前台识别、复活
│   ├── OverlayService.java          # 悬浮层：右上角当前时间 + 正上方剩余时间
│   ├── CurfewActivity.java          # 锁定页（宵禁 / 午休）
│   ├── BreakActivity.java           # 绿屏休息页
│   ├── Config.java                  # 配置读写与默认值
│   ├── Revive.java / BootReceiver.java / WatchdogReceiver.java / KeepAliveJob.java  # 自启与保活
│   ├── PowerMenu.java / ShutdownHelper.java  # 自动关机流程
│   ├── HomeActivity.java            # 可选「桌面中继」接管 Home 键
│   └── ToolsActivity.java / LogActivity.java / *FinderActivity.java  # 工具与适配排查
└── res/                             # 布局、颜色、样式（深色电视 UI）
```

## 📺 兼容性说明

- 护眼TV 的锁定与关机依赖 Android 公开能力；但各品牌电视 / 投影的**电源菜单、关机确认页、开机优化清理策略**差异很大：
  - 自动关机：通过无障碍查找并点击系统的电源/关机菜单完成，不同固件可能需要用「工具与日志」里的查找工具做一次适配；
  - 部分品牌（如联想电视管家类应用）会在开机后强停第三方应用、清空无障碍列表，这类系统限制应用层无法完全绕过，可尝试开启「桌面中继」、关闭系统自带清理/优化项，或参考 issue 讨论。
- 桌面隐藏逻辑默认识别 `app.orchard.tv`、`com.lenovo.stv.ailauncher` 以及所有声明为 HOME 的桌面应用与系统级应用（`FLAG_SYSTEM`）。

## 🔒 隐私

- 无 `INTERNET` 权限，零联网、零统计、零广告；
- 所有数据仅为本机 `SharedPreferences` 中的规则配置与本地运行日志。

## 📄 许可

[MIT License](LICENSE)

## ⚠️ 免责声明

本软件用于家庭场景下帮助管理大屏观看时长。自动关机、拦截按键等功能会深度介入设备系统行为，请自行评估风险；因不同机型固件差异或个人使用导致的任何问题，作者不承担责任。