# 诊断日志与用户反馈

本文说明 Wuwa Tappo Android 内置的运行日志、埋点和反馈收集链路，方便维护者在
用户反馈时快速定位问题，也方便后续新增事件时保持一致。

## 设计目标

- 用户不需要连接电脑，就能在「设置 → 反馈与诊断」里复制、分享或导出排障信息；
- 日志不包含手机号、token、验证码等敏感数据，账号/房间号只保留脱敏值；
- 日志系统本身不能影响主流程：写文件异步进行，任何异常都被吞掉；
- 崩溃后仍能留下证据：未捕获异常同步写入独立的崩溃文件，下次启动可随报告导出。

## 组成

| 文件 | 职责 |
| --- | --- |
| `core/diagnostics/LogFormat.kt` | 纯函数：脱敏、URL 处理、时间格式化、堆栈截断 |
| `core/diagnostics/AppLog.kt` | 环形缓冲 + 异步文件写入 + Logcat + 崩溃处理器 |
| `core/diagnostics/Telemetry.kt` | 业务埋点入口（`event` / `screen` / `failure`） |
| `core/diagnostics/DiagnosticsCollector.kt` | 汇总设备、账号、功能状态、崩溃和日志 |
| `core/diagnostics/FeedbackHandoff.kt` | 复制、分享、打开 Issues 的公共交接逻辑 |
| `feature/settings/FeedbackDialogs.kt` | 反馈输入、日志查看、清除确认 |
| `feature/settings/SettingsViewModel.kt` | 复制/分享/导出/打开 GitHub Issues |
| `feature/login/LoginViewModel.kt` | 登录页兜底反馈入口（未登录也能复制诊断） |

初始化顺序：`WuwaApp.onCreate` 最先调用 `AppLog.initialize(this)`，再启动 Koin。
这样启动早期的异常也能进入诊断文件。

## 日志存储

- 内存：最多 2000 条，超出后丢弃最旧条目；
- 文件：`files/logs/diagnostics.log`，单文件上限 512 KB，超出轮转为
  `diagnostics.log.1`（总量约 1 MB）；
- 崩溃：`files/logs/last_crash.txt`，同步写入，最多保留 16 KB；
- 清除：「设置 → 反馈与诊断 → 清除诊断日志」会删除上述文件并递增日志代次，
  清除前排队中的旧日志不会在删除后重新出现。

日志行格式：

```text
2026-12-11 21:41:14.123 | I | Event | login.code_sent
2026-12-11 21:41:15.456 | W | Event | error scope=home type=ApiException message=...
```

## 隐私与脱敏

- 网络层只记录方法、路径、状态码和耗时，**不记录请求体、响应体和完整 URL**；
- Socket.IO 的 token 在查询串中，任何 URL 落盘前都会经过 `LogFormat.sanitizeUrl`；
- `AppLog` 在写入前统一执行 `scrubSensitive`：
  - `Bearer ...` → `Bearer ***`
  - `token` / `access_token` / `auth_code` / `sms_code` 等键值对 → 值替换为 `***`
  - 11 位手机号 → `13*******00`
- 诊断报告只展示脱敏后的 UID/昵称/服务器/房间号；
- 报告只在用户点击「复制 / 分享 / 导出 / 反馈」时离开应用，不上传任何服务器。

## 事件字典

事件名使用 `模块.动作`，参数为 `key=value`。新增事件请复用下面的模块前缀。

| 事件 | 触发点 | 主要参数 |
| --- | --- | --- |
| `app.start` | Application 启动 | version / code / debug |
| `screen.view` | 导航切换 | route |
| `session.restored` | DataStore 恢复会话 | loggedIn / player(mask) |
| `session.saved` / `session.logout` / `session.expired` | 登录态变化 | player / expired / code |
| `login.phone_code.request` / `sent` / `verify_start` / `verified` | 短信登录各阶段 | uid(mask) |
| `login.uid_code.request` / `sent` / `login.uid.start` / `success` | UID 登录 | player(mask) |
| `login.players.fetched` / `loaded` | 查角色 | count |
| `login.session.created` / `completed` | 换业务 token | player(mask) / server(mask) |
| `socket.start` / `stop` / `status` / `connected` / `failed` | Socket 生命周期 | status / type / message |
| `room.join.request` / `leave.request` / `force_leave.request` | 房间帧 | room(mask) |
| `room.created` / `joined` / `random_joined` / `entered` | 房间业务 | room(mask) / members |
| `room.public_changed` / `room.stale_cleanup` / `room.phantom_toggle` | 公开房/残留房间/怪盗模式 | room(mask) / isPublic / enabled |
| `chest.request` / `chest.auto_trigger` / `chest.opened` | 开箱 | place / type / rarity / consume |
| `synthesis.request` / `synthesis.completed` | 合成 | mode / count / type / rarity |
| `appearance.applied` / `preset.applied` / `preset.replaced` / `preset.created` | 换装 | character / accessory / slot / preset |
| `appearance.push.success` / `appearance.randomized` | 形象同步/随机 | scope / changed |
| `clicks.replenished` / `clicks.resync` / `clicks.reset` / `clicks.manual_taps` | 点击计数 | amount / total / enabled |
| `overlay.attached` / `destroyed` / `close` / `edit_mode` | 悬浮窗生命周期 | x / y / width / height |
| `overlay.fullscreen_hidden` / `host_fallback` / `notification` | 悬浮窗状态 | hidden / visible |
| `accessibility.connected` / `destroyed` / `click_listen` / `fullscreen` | 无障碍服务 | enabled / fullscreen |
| `root.start` / `running` / `stopped` | Root 输入监听 | - |
| `catalog.updated` / `names.updated` | 素材/名称字典更新 | ts / characters |
| `loot.recorded` / `loot.cleared` | 掉落记录 | type / rarity / source |
| `feedback.submitted` / `feedback.copied` / `feedback.share` / `feedback.export` / `feedback.logs_cleared` | 反馈操作 | copied / opened / success / logs |
| `error` | 统一失败埋点 | scope / type / message + 堆栈 |

> 注意：不要在事件参数里放手机号、token、验证码、完整房间号或完整昵称。
> 需要用户/房间标识时使用 `LogFormat.maskId` / `maskName`。

## 用户操作路径

1. 设置 → 反馈与诊断 → 问题反馈；
2. 填写复现步骤，点「复制并打开反馈页」；
3. 应用把「问题描述 + 诊断报告」写入剪贴板，并打开 GitHub Issues；
4. 在 Issue 里粘贴内容即可。

如果卡在登录页，底部也提供「登录遇到问题？反馈并附上诊断信息」入口，使用同一份
诊断报告和反馈弹窗，不需要先登录。

其他入口：

- **复制诊断信息**：只复制报告，适合发到群聊；
- **分享诊断信息**：走系统分享面板；
- **导出日志文件**：通过系统文件选择器保存为 `.txt`，包含报告和完整日志；
- **查看运行日志**：应用内滚动查看最近 500 条，可长按选择或复制；
- **清除诊断日志**：删除本机日志与崩溃记录。

## 开发调试

```bash
# 实时看业务埋点与错误
adb logcat -s Event:V AppLog:V

# 查看落盘日志（debug 包）
adb shell run-as com.rainccup.wuwatappo cat files/logs/diagnostics.log

# 查看上次崩溃
adb shell run-as com.rainccup.wuwatappo cat files/logs/last_crash.txt
```

新增埋点时优先用 `Telemetry.event("模块.动作", ...)`；捕获到异常时使用
`Telemetry.failure("scope", error)`，不要只 `printStackTrace` 或静默
`runCatching`。如果日志来自后台高频路径（点击、Socket 心跳），请使用
`AppLog.d`/`AppLog.v` 或加节流，避免把用户反馈所需的日志挤出缓冲区。

## 测试

`LogFormatTest` 覆盖手机号/UID/昵称脱敏、URL 查询串清理、Bearer/token/验证码
替换、业务错误码保留、固定时区格式化和堆栈截断。执行：

```bash
./gradlew :app:testDebugUnitTest
```