# Wuwa Tappo 界面与组件规范

本项目的界面组件以 [Miuix 官方示例](https://github.com/compose-miuix-ui/miuix/tree/v0.9.5-rc06/example/shared/src/commonMain/kotlin) 与 [Mishka UI 规范](https://github.com/YuKongA/Mishka/blob/main/docs/ui-guidelines.md) 为参考，并结合项目的双页导航和悬浮窗场景做了取舍。依赖版本以 `gradle/libs.versions.toml` 为准；本文的 API 以项目实际使用的 Miuix `0.9.5-rc06` 为准。

## 1. 页面骨架与背景采样

- 普通页面统一使用 `TappoPage`：内部是 Miuix `Scaffold` + `GlassTopAppBar`，页面内容使用 `LazyColumn` / `LazyVerticalGrid`，并通过 `tappoPageContentPadding` 把 Scaffold、底部导航保留区和 12.dp 常规留白组合成 `contentPadding`。
- `tappoPageContentPadding` 必须实时读取 Scaffold 的 `PaddingValues`，不要在 `remember` 中把内边距读成固定值，否则可折叠顶栏展开后正文会压到标题上。
- 页面宽度 ≥ 600dp 时顶栏保持紧凑标题；窄屏允许展开大标题。顶栏纯图标操作使用 `TappoTopBarIconButton`：玻璃圆形按钮 + 28.dp Miuix 符号图标；需要文字说明时使用 `TappoTopBarTextButton`（图标 + 标签胶囊按钮）。
- 每个 `TappoPage` 拥有自己的 backdrop，供玻璃顶栏与分段控件采样。页面根节点通过 `layerBackdrop` 录制底图。
- 全屏玻璃弹窗与 `GlassDropdownPreference` 使用窗口级 `LocalTappoWindowBackdrop`：由根 Scaffold 内容里的 `appBackdrop` 录制应用背景与当前全部页面（横屏双页都在同一层），且位于根 Scaffold 的弹层之外。不要用单个页面的 `LocalTappoBackdrop` 代替，否则横屏双页时只能采到触发页，出现采样不完整；采样层也不能包含根弹层或遮罩自身。
- 页面级 `LazyColumn` / `LazyVerticalGrid` 必须使用 `Modifier.tappoPageScroll()` 接入顶栏 nested scroll 与 Miuix `overScrollVertical`，并显式设置 `overscrollEffect = null`。Compose 默认的列表越界效果会干扰 `layerBackdrop` 录制；也不要把 `overScrollVertical` 重新挂回外层 `Box`。
- 主 Tab 的外层玻璃底栏读取窗口级 `appBackdrop`；底栏必须放在根 `Scaffold` 与 `appBackdrop` 录制层之外（作为兄弟节点），否则底栏的材质与选中指示器会采样到空数据。不要把底栏重新塞进根 `Scaffold` 或 `appBackdrop` 的录制子树内。
- 根 `Scaffold` 只负责提供 `GlassDialog` 的宿主，不承载页面骨架。所有弹窗通过 `TappoDialog` 的打开/关闭回调让宿主在模态期间隐藏底部导航，避免弹窗被底栏压住。

## 2. 卡片、留白与圆角

- 页面左右留白、分组间距、卡片间距统一为 12.dp；卡片默认 16.dp 圆角（`CardDefaults.CornerRadius`）。静态卡片直接用 Miuix `Card`。
- 多行设置卡片使用 `groupedTappoCards`：每行是独立 lazy item，首尾行保留 squircle 圆角，中间行使用纯背景并在接缝处向下补 2px，视觉上仍是一整张卡片。
- 需要裁切的图片使用 `squircleClip`；静态纯色背景使用 `squircleBackground`；可点击表面优先直接用 Miuix `Card` / `Button`，它们已经处理 squircle 与涟漪裁切。不要在外部再套 `clip + clickable`。
- 深色模式下页面底色为 `surface`，卡片与普通容器使用 `surfaceContainer`，浮起控件使用 `surfaceContainerHigh`，Snackbar 使用 `surfaceContainerHighest`；四档颜色必须逐级提亮，不能把 `surfaceContainer` 设为与 `surface` 相同，否则卡片会与页面背景融在一起。
- 设置行的行内排版沿用 `SwitchPreference`、`ArrowPreference`、`SliderPreference`、`GlassDropdownPreference`、`BasicComponent` 的默认内边距，不再用 `LocalDensity` 缩放控件来“凑尺寸”。
- 设置页按状态/动作分组；账号与数据压缩为摘要行。只让「悬浮窗」和「反馈与诊断」两个长分组默认收起：分组标题使用 `ArrowPreference`（摘要「展开设置」），点击后在同一个 `TappoCardSegment` 内用 `AnimatedContent` 从标题切换为正文，容器高度从上往下展开，避免标题直接移除时的高度闪烁；展开后不提供收起入口。其他分组保持展开。悬浮窗的展示选项（显示宝箱、显示点击计数、开箱奖励等）统一放在「悬浮窗」组。

## 3. 控件约定

- 主操作使用 `TappoPrimaryButton`（主题 primary 容器色），次操作使用 `TappoSecondaryButton`（secondaryContainer），行内轻量操作使用透明背景的 `TappoTextButton`。
- 分类/模式切换使用 `GlassSegmentedTabRow`（需要页面 backdrop），例如背包/图鉴类型、登录方式、合成模式与换装分类。
- 多选一筛选使用 `TappoFilterChip`；筛选项较多时放在可横向滚动的行内，标签固定宽度并保持对齐。
- 标签使用 `TappoValueTag` / `TappoNewItemTag`；空状态与加载态使用 `TappoEmptyState` / `TappoLoading`。不要在页面里重复手写临时样式。
- 全应用只在 `WuwaNavHost` 根部挂载一个 `TappoMessageHost`（Miuix `SnackbarHost`），通过 `LocalTappoSnackbarHostState` 共享；页面只调用 `TappoMessageEffect` 上报并消费消息，不再各自渲染宿主或自行计算底部偏移。根部统一按底栏/合成操作栏高度留白，宿主层级位于页面内容之上、根 Scaffold 弹层之下。

## 4. 弹窗与覆盖层

- 弹窗统一使用 `TappoDialog`（玻璃 `GlassDialog`）：标题与摘要由宿主排版，正文由调用方在 `heightIn(max = ...)` 的区域内独立滚动，操作区固定在底部。
- 不要在 `TappoDialog` 的 `modifier` 中使用 `fillMaxWidth()` 覆盖面板宽度上限；需要特定比例时通过 `maxWidth`、`outsideMargin`、`insideMargin` 显式指定。换装弹窗沿用重构前的 544dp 面板上限、24dp 横向外边距与 18dp 面板内边距，横屏紧凑布局也沿用原尺寸预设卡片（86×96dp）。
- 弹窗内的内容卡片使用 `GlassCard`，输入使用 Miuix `TextField` 默认样式；底部操作通过 `TappoDialogActions` 排列，次要操作在左、主操作在右。
- 长内容弹窗必须限制最大高度并让中间区域滚动，不要把按钮放进滚动容器。
- 玻璃下拉选项使用 `GlassDropdownPreference` 并传入窗口级 `LocalTappoWindowBackdrop`；不要在页面里自建带边框的弹层。

## 5. 主题、无障碍与性能

- 颜色只从 `MiuixTheme.colorScheme` 或 `core/designsystem/theme/StatusColors.kt`（稀有度、成功态等业务状态色）取值，深浅色通过 `LocalAppDarkMode` 判断，不要直接调用 `isSystemInDarkTheme()`。
- 正文字体优先使用 `MiuixTheme.textStyles`；只有极小的预设卡片、悬浮窗缩放标签保留固定字号。
- 列表、网格使用懒加载；设置卡片的每一行通过 `groupedTappoCards` 独立组合。页面状态继续通过 `collectAsStateWithLifecycle()` 收集。
- 点击区域沿用 Miuix 按钮与 Preference 的最小高度，不用缩放手势替代可点击区域。

## 6. 导航取舍

- 大于等于 720×480dp 时保留项目原有的双页布局（左侧首页、右侧 Tab），未改为 Mishka 的单页 + 玻璃 NavigationRail；这样不会回退既有的双页与分隔条能力。
- 宽屏顶栏自动切换为紧凑样式；窄屏底栏为 `GlassNavigationBar` 图标+文字，合成页作为二级页使用返回顶栏并隐藏底栏。
