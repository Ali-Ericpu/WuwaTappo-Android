# Wuwa Tappo · Android 移植版

《鸣潮》桌宠 **Wuwa Tappo** 的 Android 原生重写版本：登录、点击/宝箱、背包、图鉴、合成、房间联机、换装全部可用。

- 版本：**1.0.6**（versionCode 1）
- 目标版本：compileSdk 37.1 / minSdk 26 / targetSdk 37

## 功能

| 模块 | 内容 |
| --- | --- |
| 登录 | 账号短信登录、多角色选择、token 持久化、过期自动回登录页 |
| 首页 | 点击 +1、宝箱倒计时/自动领取、点击同步 Socket、在线状态、点击统计 |
| 换装 | 角色/配饰从背包选择，同步到服务器；支持游戏内造型预设 |
| 背包 | 藏品分类/稀有度排序、中文名、图片加载重试、**保存图片到相册** |
| 图鉴 | 全量图鉴、已收集统计、未获得遮罩 |
| 合成 | 10 个同品类同稀有度合成高一级，每个物品至少保留 1 个，支持一键添加/撤销 |
| 房间 | 创建/随机加入/房间号加入、成员列表、点击广播、残留房间自动退出重试 |
| 设置 | 深色模式、自动开箱、刷新数据、造型预设、清缓存、退出房间/登录 |

亮色为默认主题，深色模式在「设置 → 深色模式」切换。

## 技术栈

- **UI**：Jetpack Compose + Material 3（`compose-bom 2026.12.00`），单 Activity
- **导航**：`androidx.navigation3`（1.3.0-alpha02）`NavDisplay` + `@Serializable` 类型安全路由
- **网络**：Retrofit 3 + `converter-kotlinx-serialization`；Socket.IO 帧通过 OkHttp WebSocket 手写解析
- **序列化**：kotlinx.serialization（请求/响应 DTO）
- **图片**：OkHttp + LruCache + 磁盘缓存，失败重试与 atlas 目录回退
- **架构**：model / network / data / designsystem / feature / navigation，仓库暴露 `StateFlow`，ViewModel 产出 UiState，Compose 单向消费

## 目录结构

```
app/src/main/java/com/rainccup/wuwatappo/
├── MainActivity.kt          # edge-to-edge、主题、入口
├── AppViewModel.kt          # 会话引导、Socket 启动、主题开关
├── WuwaApp.kt               # Application + 容器初始化
├── di/AppContainer.kt       # 手动依赖注入
├── navigation/              # Route（NavKey）、NavDisplay、底部导航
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

环境：JDK 21+、Android SDK Platform 37.1。

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

安装：

```bash
adb install -r -d WuwaTappo-Android-1.0.6-debug.apk
```

## 开发调试

Debug 包支持通过 intent extra 直接打开指定页，便于截图验证：

```bash
adb shell am start -n com.rainccup.wuwatappo/.MainActivity --es dsh_tab BAG
# 可选：HOME / BAG / ATLAS / ROOM / SETTINGS / SYNTHESIS
```

## 页面

| 首页（亮色，默认） | 背包 |
| --- | --- |
| ![首页亮色](docs/screenshots/home.png) | ![背包](docs/screenshots/bag.png) |

| 图鉴 | 合成 |
| --- | --- |
| ![图鉴](docs/screenshots/atlas.png) | ![合成](docs/screenshots/synthesis.png) |

| 换装 | 房间 |
| --- | --- |
| ![换装](docs/screenshots/wardrobe.png) | ![房间](docs/screenshots/room.png) |

| 房间 | 设置 |
| --- | --- |
| ![房间](docs/screenshots/room.png) | ![设置](docs/screenshots/settings.png) |

| 首页（深色模式） |
| --- |
| ![首页深色](docs/screenshots/home-dark.png) |

## 断网恢复

- 登录：手机验证码通过后，如果「查询角色 / 换取 token」这一步断网失败，会保留已通过验证的账号，并显示「重试获取角色 / 重试登录」，不需要重新收验证码
- 换装：同步失败时保留本地形象并标记待同步，刷新或下次启动会自动补同步；启动时发现服务端形象与本地不一致，会以本地形象为准自动推送
- 所有网络错误统一以提示展示，不会停留在 loading 状态

## 说明

- 桌面端的悬浮窗、窗口穿透暂未实现
- 部分新皮肤（如 `1006` 系列）官方素材库没有立绘，会用同角色其他皮肤作参考图并标「参考」，完全无图的条目显示带名字的占位卡
- 本应用为个人移植，登录信息仅保存在本机
