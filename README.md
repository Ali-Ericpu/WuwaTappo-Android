<h1 align="center">
  <img src="docs/icon.png" alt="Wuwa Tappo 图标" width="80" height="80" align="middle">
  Wuwa Tappo · Android 移植版
</h1>

《鸣潮》桌宠 **Wuwa Tappo** 的 Android 原生重写版本：登录、点击/宝箱、背包、图鉴、合成、房间联机、换装全部可用。

![](https://img.shields.io/github/v/release/Ali-Ericpu/WuwaTappo-Android?style=flat)
[![Kotlin 2.5.0](https://img.shields.io/badge/kotlin-2.5.0-7F52FF?style=flat)](https://kotlinlang.org/)
[![Compose 1.13.0](https://img.shields.io/badge/compose-1.13.0-4285F4?style=flat)](https://developer.android.com/compose)
[![License Apache-2.0](https://img.shields.io/badge/license-Apache--2.0-3DA639?style=flat)](LICENSE)

## 功能

| 模块 | 内容 |
| --- | --- |
| 登录 | 账号短信登录 / 游戏 UID 登录、多角色选择、token 持久化 |
| 首页 | 点击 +1、宝箱倒计时/自动领取、点击同步 Socket、在线状态、点击统计 |
| 换装 | 角色/配饰/表情从背包选择；5 个表情槽； 6 个预设槽；同步到服务器 |
| 背包 | 藏品分类/稀有度排序、Common/Uncommon/Rare/Epic 渐变卡片背景、中文名、图片加载重试、**保存图片到相册** |
| 图鉴 | 全量图鉴、已收集统计、四档稀有度筛选与渐变背景、未获得遮罩 |
| 合成 | 升阶合成（仅普通/优秀稀有度）/ 同阶合成（四档稀有度），渐变卡片，每个物品至少保留 1 个，支持一键添加/撤销 |
| 房间 | 创建/随机加入/房间号加入、房主公开房开关、怪盗模式（将其他玩家点击计入自己并上传）、所有点击自动广播、成员桌宠卡片与在线状态、残留房间自动退出重试 |
| 设置 | 深色模式、自动开箱、开箱点击数不足自动补充 1000、悬浮窗宝箱显示（常开/常关/可用时）、刷新数据、造型预设、清缓存、检查更新、兑换码、退出房间/登录 |
| 悬浮窗 | 角色/宝箱/点击计数悬浮在其他应用上，可拖出屏幕、调尺寸/透明度/触摸穿透、重置位置 |
| 掉落记录 | 开箱或合成获得角色/配饰/表情时记录名称、分类、稀有度与来源，可在背包右上角查看 |

亮色为默认主题，深色模式在「设置 → 深色模式」切换。界面组件为 Miuix（HyperOS 风格），
组件设计参考 Miuix 官方示例与 Mishka UI 规范，见 [界面与组件规范](docs/UI_GUIDELINES.md)。

> 玻璃导航在 Android 13（API 33）及以上使用实时模糊与折射；更低版本会自动退化为不透明胶囊表面。

## 技术栈

- **UI**：Jetpack Compose + **Miuix**
- **导航**：`androidx.navigation3`（1.3.0-alpha02）`NavDisplay` + `@Serializable` 类型安全路由
- **网络**：Retrofit 3 + `converter-kotlinx-serialization`；Socket.IO 帧通过 OkHttp WebSocket 手写解析
- **依赖注入**：Koin 4（`koin-android` / `koin-androidx-compose`）
- **持久化**：Preferences DataStore（会话、设置、悬浮窗参数）+ 独立文件（掉落记录）
- **图片**：Coil 3（OkHttp fetcher，内存/磁盘缓存）
- **序列化**：kotlinx.serialization（请求/响应 DTO）
- **架构**：model / network / data / designsystem / feature / navigation，仓库暴露 `StateFlow`，ViewModel 产出 UiState，Compose 单向消费

## 目录结构

```
app/src/main/java/com/rainccup/wuwatappo/
├── MainActivity.kt          # edge-to-edge、主题、入口
├── AppViewModel.kt          # 会话引导、Socket 启动、主题开关
├── WuwaApp.kt               # Application + 容器初始化
├── di/AppModule.kt          # Koin 依赖注入
├── navigation/              # Route（NavKey）、NavDisplay、底部导航
├── accessibility/           # 可选的全局点击监听服务
├── overlay/                 # 悬浮窗 Service/ViewModel/Compose UI
├── core/
│   ├── model/               # 领域模型、ApiException、合成规则
│   ├── network/             # Retrofit 接口、DTO、OkHttp、Socket.IO
│   ├── data/                # 会话/设置/仓库/图片/名称字典
│   ├── designsystem/        # 主题、组件、图标资源
│   └── ui/                  # UiMessage 等 UI 工具
└── feature/
    ├── login/               # 登录 + 角色选择
    ├── home/                # 首页、角色台、换装、宝箱
    ├── bag/                 # 背包 + 导出图片
    ├── atlas/               # 图鉴
    ├── collection/          # 背包/图鉴/合成共享 ViewModel
    ├── synthesis/           # 合成
    ├── room/                # 房间
    └── settings/            # 设置
```

## 构建

环境：JDK 25（Gradle 运行）与 Android SDK Platform 37.2。

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

## 悬浮窗与权限

- 首次开启悬浮窗需要在系统设置中授予「显示在其他应用上层」权限
- Android 13 及以上首次开启悬浮窗会请求通知权限，用于显示前台服务通知；拒绝后悬浮窗仍可用，但通知栏不会显示常驻通知
- 设置页可调整悬浮窗宽高、透明度、触摸穿透，并可一键重置位置
- 悬浮窗允许拖出屏幕；触摸穿透开启后请从通知栏的「重置位置」或「关闭悬浮窗」恢复操作
- 横屏和竖屏分别保存悬浮窗位置；在横屏拖动后会自动记住，下次旋转到横屏回到该位置
- 应用界面在前台时，悬浮窗会自动变为不可触摸，避免遮挡首页刷新、底栏等控件；回到桌面/其他应用后恢复交互
- 在设置页或通知栏点「移动悬浮窗」，会进入 15 秒编辑模式，此时可在应用内拖动悬浮窗；超时后自动恢复穿透
- 「监听屏幕点击」是可选项，需要在系统无障碍设置中启用 Wuwa Tappo。Android 没有公开的全局原始触摸接口，此功能只能统计其他应用里可点击控件产生的 `TYPE_VIEW_CLICKED` 事件，不能统计游戏内的原始触摸
- 悬浮窗与首页共用同一个点击计数，并通过同一条 Socket 上报

## 外部点击增强方案

无障碍服务只能统计 `TYPE_VIEW_CLICKED`，无法覆盖游戏内原始触摸。如果需要更完整的全局点击统计，可以考虑：

- **Root / KernelSU**：用 `getevent` 或常驻守护进程读取 `/dev/input/event*`，统计 `EV_KEY/BTN_TOUCH` 或 `ABS_MT_TRACKING_ID` 的按下事件；这是最接近“真实屏幕点击”的方案
- **LSPosed**：Java hook 无法可靠拦截 native InputDispatcher；hook 每个应用或 system_server 的输入链路版本兼容性差，不建议作为通用方案
- **Shizuku**：可通过特权 shell 执行 `getevent`，本质仍是 root/ADB 输入监听，需要单独权限与进程管理

当前 APK 已内置可选的 **Root 输入监听（实验性）**：设置 → 辅助功能开启后会请求 root，执行 `su -c getevent -lt` 读取原始触摸；运行期间自动暂停无障碍/手动计数，避免重复。没有 root 授权或启动失败时回退到普通计数。

Root 监听计数也会触发首页/悬浮窗的点击动画；手动和无障碍点击在 Root 模式运行时自动暂停。Root 路径会依次尝试 Magisk 31 的 `/debug_ramdisk/su`、`/product/bin/su`、`/system/bin/su` 和 PATH 中的 `su`；如果之前出现 `Cannot run program "su": EACCES`，请更新到包含绝对路径回退的版本。首次请求应在 Magisk 中授予 Wuwa Tappo root 权限。

真正的 KernelSU 模块方案（常驻 daemon + socket/ContentProvider）仍更适合长期后台使用，但需要额外的模块工程。

## 掉落记录

开箱成功后，应用和悬浮窗都会写入一条掉落记录（物品名、分类、稀有度、时间），悬浮窗会短暂展示获得的物品卡片，点击卡片可关闭，可在「设置 → 悬浮窗 → 展示开箱奖励」中关闭。记录独立保存在应用私有目录的 `loot_history.json` 中，不限制条数，可从背包右上角「掉落记录」查看或清空。旧版本保存在 DataStore 中的记录会在首次读取时自动迁移。应用在后台自动开箱获得的奖励会暂存在内存中，回到前台后以左右轮播弹窗展示；退出账号或进程结束后清空。

## 自动打包

仓库包含 `.github/workflows/android.yml`：

- 推送 `v*` tag 或手动触发；tag 发布直接使用 tag 作为版本号（如 `v1.0.7` → `1.0.7`），手动触发需要填写 `version`
- 使用 JDK 25 + Android SDK 37.2 构建 **signed release APK**
- 签名从 GitHub Secrets 读取，不提交 keystore：
  - `KEYSTORE_BASE64`：keystore 的 Base64
  - `KEYSTORE_PASSWORD`
  - `KEY_ALIAS`
  - `KEY_PASSWORD`
- tag 构建完成后会自动创建/更新对应 GitHub Release，按上一个 tag 到当前 tag 的提交记录生成变更说明，并上传 APK

## 开发调试

Debug 包支持通过 intent extra 直接打开指定页，便于截图验证：

```bash
adb shell am start -n com.rainccup.wuwatappo/.MainActivity --es dsh_tab BAG
# 可选：HOME / BAG / ATLAS / ROOM / SETTINGS / SYNTHESIS
```

## 诊断与反馈

「设置 → 反馈与诊断」提供完整的排障与反馈链路，不需要连接电脑：

- **问题反馈**：填写复现步骤后，一键复制「问题描述 + 设备/版本/开关状态 + 最近日志」，并打开 GitHub Issues 页面；登录页底部也有同一入口，未登录也能反馈；
- **复制 / 分享诊断信息**：适合发到群聊或邮件；
- **导出日志文件**：通过系统文件选择器保存为 txt；
- **查看运行日志**：应用内查看最近 500 条运行日志与埋点；
- **清除诊断日志**：随时删除本机日志和上次崩溃记录。
- **QQ群**：1092857603

日志与实现细节见 [docs/DIAGNOSTICS.md](docs/DIAGNOSTICS.md)。手机号、token、验证码不会写入日志，账号/房间号仅保留脱敏值；所有信息只在用户主动复制、分享或导出时离开本机。

## 页面

| 首页（亮色，默认） | 首页（深色模式） |
| --- | --- |
| ![首页亮色](docs/screenshots/home.png) | ![首页深色](docs/screenshots/home-dark.png)|

| 背包 | 合成 |
| --- | --- |
| ![背包](docs/screenshots/bag.png) | ![合成](docs/screenshots/synthesis.png) |

| 换装 | 图鉴 |
| --- | --- |
| ![换装](docs/screenshots/wardrobe.png) | ![图鉴](docs/screenshots/atlas.png) |

| 房间 | 设置 |
| --- | --- |
| ![房间](docs/screenshots/room.png) | ![设置](docs/screenshots/settings.png) |


## 断网恢复

- 登录：手机验证码通过后，如果「查询角色 / 换取 token」这一步断网失败，会保留已通过验证的账号，并显示「重试获取角色 / 重试登录」，不需要重新收验证码
- 换装：同步失败时保留本地形象并标记待同步，刷新或下次启动会自动补同步；启动时发现服务端形象与本地不一致，会以本地形象为准自动推送
- 所有网络错误统一以提示展示，不会停留在 loading 状态

## 许可证

本项目源代码采用 [Apache License 2.0](LICENSE) 授权。

《鸣潮》及游戏内角色、配饰、表情等美术资源版权归库洛游戏（Kuro Games）所有，不包含在上述许可证的授权范围内；本应用不主张相关素材的所有权，也不得用于商业用途。

## 说明

- 本应用为《鸣潮》桌宠 Wuwa Tappo 的非官方 Android 移植版本，仅用于个人学习与交流，与库洛游戏（Kuro Games）无任何隶属或合作关系。
- 应用内角色、配饰、表情等素材版权归库洛游戏所有，本应用不主张任何所有权，也不得用于商业用途。
- 登录手机号与登录凭证仅保存在本机，不会上传至第三方服务器；请妥善保管设备。
- 使用第三方客户端可能存在账号风险，包括但不限于违反游戏用户协议导致的封禁或限制。是否使用由你自行决定并承担相应后果。
- 本应用按“现状”提供，不保证功能持续可用；因接口变更、网络中断、设备问题造成的损失，开发者不承担责任。
- 如果你不同意以上内容，请立即退出并卸载本应用。
- 桌面端悬浮窗的核心能力已移植；Android 端没有键盘/鼠标全局钩子，屏幕点击统计依赖无障碍服务，且游戏内原始触摸通常无法计数。
