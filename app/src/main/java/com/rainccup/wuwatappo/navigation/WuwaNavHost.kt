package com.rainccup.wuwatappo.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.rainccup.wuwatappo.AppViewModel
import com.rainccup.wuwatappo.core.designsystem.component.LocalTappoBottomInset
import com.rainccup.wuwatappo.core.designsystem.component.LocalTappoDialogClosed
import com.rainccup.wuwatappo.core.designsystem.component.LocalTappoDialogOpened
import com.rainccup.wuwatappo.core.designsystem.component.LocalTappoSnackbarHostState
import com.rainccup.wuwatappo.core.designsystem.component.LocalTappoWindowBackdrop
import com.rainccup.wuwatappo.core.designsystem.component.TappoBackground
import com.rainccup.wuwatappo.core.designsystem.component.TappoMessageHost
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.feature.atlas.AtlasScreen
import com.rainccup.wuwatappo.feature.bag.BagScreen
import com.rainccup.wuwatappo.feature.collection.CollectionViewModel
import com.rainccup.wuwatappo.feature.home.HomeScreen
import com.rainccup.wuwatappo.feature.home.HomeViewModel
import com.rainccup.wuwatappo.feature.login.DeviceSleepingHost
import com.rainccup.wuwatappo.feature.login.LoginScreen
import com.rainccup.wuwatappo.feature.login.LoginViewModel
import com.rainccup.wuwatappo.feature.login.UpdateCompatibilityHost
import com.rainccup.wuwatappo.feature.room.RoomScreen
import com.rainccup.wuwatappo.feature.room.RoomViewModel
import com.rainccup.wuwatappo.feature.settings.SettingsScreen
import com.rainccup.wuwatappo.feature.settings.SettingsViewModel
import com.rainccup.wuwatappo.feature.settings.UpdateDialogHost
import com.rainccup.wuwatappo.feature.synthesis.SynthesisScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlin.time.Duration.Companion.milliseconds
import org.koin.compose.viewmodel.koinViewModel
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

internal val tabRoutes = setOf(Route.Home, Route.Bag, Route.Atlas, Route.Room, Route.Settings)
private val DUAL_PANE_MIN_WIDTH = 720.dp
private val DUAL_PANE_MIN_HEIGHT = 480.dp
private val BOTTOM_BAR_INSET = 92.dp

/**
 * 应用导航图。
 *
 * 登录态是唯一的分流条件：未登录只保留 Login，登录后重置到 Home。底栏 tab 使用
 * 清空回退栈的方式切换，保证返回键行为稳定；Home/Room 的 ViewModel 提升到这一层，
 * 避免切换 tab 时自动开箱 ticker 或房间状态被销毁。
 *
 * 大屏默认双页：左侧固定首页，右侧由底部导航切换，默认背包。
 * 双页由 Nav3 SceneStrategy 负责渲染，backStack 为 [Home, 右侧页面]。
 */
@Composable
fun WuwaNavHost(appViewModel: AppViewModel, initialTab: String?) {
    val ready by appViewModel.ready.collectAsStateWithLifecycle()
    if (!ready) {
        Box(Modifier.fillMaxSize())
        return
    }

    val session by appViewModel.session.collectAsStateWithLifecycle()
    // HomeViewModel 需要跨 tab 存活，自动开箱和宝箱冷却不能随首页 nav entry 一起被回收。
    val homeViewModel: HomeViewModel = koinViewModel()
    // 房间同理：跨 tab 保留房主身份和公开房开关状态。
    val roomViewModel: RoomViewModel = koinViewModel()
    // 设置页的更新检查提升到应用层，启动时静默检查，弹窗在任意页面统一展示。
    val settingsViewModel: SettingsViewModel = koinViewModel()
    // 双页模式下两个 pane 共享同一个收藏/背包 ViewModel。
    val collectionViewModel: CollectionViewModel = koinViewModel()
    val initialRoute: Route = if (session == null) Route.Login else initialTab.toRoute()
    val backStack = remember { mutableStateListOf(initialRoute) }
    var rightRoute by remember {
        mutableStateOf(if (initialRoute in tabRoutes) initialRoute else Route.Bag)
    }
    val savedSplitFraction by appViewModel.splitPaneFraction.collectAsStateWithLifecycle(
        initialValue = Float.NaN,
    )
    val splitFraction = remember { mutableFloatStateOf(0.5f) }
    var splitFractionInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(savedSplitFraction) {
        if (!splitFractionInitialized && !savedSplitFraction.isNaN()) {
            splitFraction.floatValue = savedSplitFraction
            splitFractionInitialized = true
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { splitFraction.floatValue }
            .drop(1)
            .collectLatest { value ->
                delay(250.milliseconds)
                appViewModel.setSplitPaneFraction(value)
            }
    }
    var lastSession by remember { mutableStateOf(session) }

    val current = backStack.lastOrNull()
    // Release 构建下 R8 会混淆类名，使用 toString() 获得稳定的路由名
    val currentRouteName = current?.toString() ?: "unknown"
    LaunchedEffect(currentRouteName) {
        Telemetry.screen(currentRouteName)
    }
    // appBackdrop 录制应用背景与当前全部页面（横屏时包含左右双页），
    // 根 Scaffold 的弹层不在录制范围内，因此弹窗采样完整且不会包含自身。
    val appBackdrop = rememberLayerBackdrop()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val isWide = maxWidth >= DUAL_PANE_MIN_WIDTH && maxHeight >= DUAL_PANE_MIN_HEIGHT
        val dualPaneStrategy = remember(isWide) {
            DualPaneSceneStrategy(enabled = isWide, splitFraction = splitFraction)
        }

        LaunchedEffect(session, isWide) {
            val sessionChanged = lastSession != session
            lastSession = session
            if (sessionChanged) {
                backStack.clear()
                backStack.add(if (session == null) Route.Login else Route.Home)
                rightRoute = defaultRightRouteAfterSessionChange(
                    loggedIn = session != null,
                    isWide = isWide,
                )
                Telemetry.event("nav.reset", "loggedIn" to (session != null))
            }
            if (session == null) return@LaunchedEffect

            val hasSynthesis = backStack.lastOrNull() == Route.Synthesis
            val rawRight = if (backStack.firstOrNull() == Route.Home) {
                backStack.getOrNull(1)
            } else {
                backStack.lastOrNull()
            }
            if (rawRight != null && rawRight in tabRoutes) {
                rightRoute = rawRight
            }
            if (isWide) {
                if (rightRoute == Route.Home || rightRoute !in tabRoutes) {
                    rightRoute = Route.Bag
                }
                backStack.clear()
                backStack.add(Route.Home)
                backStack.add(rightRoute)
                if (hasSynthesis) backStack.add(Route.Synthesis)
            } else {
                if (rightRoute !in tabRoutes) rightRoute = Route.Bag
                backStack.clear()
                backStack.add(rightRoute)
                if (hasSynthesis) backStack.add(Route.Synthesis)
            }
        }

        // 交给 NavDisplay 的回退栈按当前宽度归一化：双页为 [Home, 右侧页]，单页只保留当前页。
        // 配合下面的 key(isWide)，窗口跨越双页阈值时新建 NavDisplay，避免双页/单页 Scene 之间
        // 的转场同时渲染共享 entry（Nav3 1.3.0-alpha02 会因此重复注册 SaveableState key）。
        val synthesisOpen = backStack.lastOrNull() == Route.Synthesis
        val rightTab = when {
            rightRoute in tabRoutes && !(isWide && rightRoute == Route.Home) -> rightRoute
            isWide -> Route.Bag
            else -> Route.Home
        }
        val displayBackStack: List<Route> = when {
            session == null -> listOf(Route.Login)
            isWide -> buildList {
                add(Route.Home)
                add(rightTab)
                if (synthesisOpen) add(Route.Synthesis)
            }

            else -> buildList {
                add(rightTab)
                if (synthesisOpen) add(Route.Synthesis)
            }
        }
        val topRoute = displayBackStack.lastOrNull()
        val showBottomBar = session != null && topRoute != Route.Synthesis &&
                rightTab in tabRoutes && !(isWide && rightTab == Route.Home)
        var openDialogs by remember { mutableIntStateOf(0) }
        val onDialogOpened = remember { { openDialogs += 1 } }
        val onDialogClosed = remember { { openDialogs = (openDialogs - 1).coerceAtLeast(0) } }
        val snackbarHostState = remember { SnackbarHostState() }
        CompositionLocalProvider(
            LocalTappoDialogOpened provides onDialogOpened,
            LocalTappoDialogClosed provides onDialogClosed,
            LocalTappoWindowBackdrop provides appBackdrop,
            LocalTappoSnackbarHostState provides snackbarHostState,
        ) {
            Box(Modifier.fillMaxSize()) {
                // 根 Scaffold 负责承接全屏 GlassDialog 等浮层；appBackdrop 只录制背景与页面。
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .layerBackdrop(appBackdrop),
                    ) {
                        TappoBackground {
                            CompositionLocalProvider(
                                LocalTappoBottomInset provides if (showBottomBar) BOTTOM_BAR_INSET else 0.dp,
                            ) {
                                key(isWide) {
                                    NavDisplay(
                                        backStack = displayBackStack,
                                        modifier = Modifier.fillMaxSize(),
                                        onBack = {
                                            if (backStack.size > 1) {
                                                backStack.removeAt(backStack.lastIndex)
                                            }
                                        },
                                        entryDecorators = listOf(
                                            rememberSaveableStateHolderNavEntryDecorator(),
                                            rememberViewModelStoreNavEntryDecorator(),
                                        ),
                                        sceneStrategies = listOf(dualPaneStrategy),
                                        transitionSpec = {
                                            pageTransition(
                                                initialRoute = initialState.entries.lastOrNull()
                                                    ?.let { routeFromContentKey(it.contentKey) },
                                                targetRoute = targetState.entries.lastOrNull()
                                                    ?.let { routeFromContentKey(it.contentKey) },
                                            )
                                        },
                                        popTransitionSpec = {
                                            pageTransition(
                                                initialRoute = initialState.entries.lastOrNull()
                                                    ?.let { routeFromContentKey(it.contentKey) },
                                                targetRoute = targetState.entries.lastOrNull()
                                                    ?.let { routeFromContentKey(it.contentKey) },
                                            )
                                        },
                                        entryProvider = entryProvider {
                                            entry<Route.Login>(clazzContentKey = { routeContentKey(it) }) {
                                                LoginScreen(viewModel = koinViewModel<LoginViewModel>())
                                            }
                                            entry<Route.Home>(clazzContentKey = { routeContentKey(it) }) {
                                                HomeScreen(viewModel = homeViewModel)
                                            }
                                            entry<Route.Bag>(clazzContentKey = { routeContentKey(it) }) {
                                                BagScreen(
                                                    viewModel = collectionViewModel,
                                                    onOpenSynthesis = { backStack.add(Route.Synthesis) },
                                                )
                                            }
                                            entry<Route.Atlas>(clazzContentKey = { routeContentKey(it) }) {
                                                AtlasScreen(collectionViewModel)
                                            }
                                            entry<Route.Synthesis>(clazzContentKey = {
                                                routeContentKey(it)
                                            }) {
                                                SynthesisScreen(
                                                    viewModel = collectionViewModel,
                                                    onBack = { backStack.removeAt(backStack.lastIndex) },
                                                )
                                            }
                                            entry<Route.Room>(clazzContentKey = { routeContentKey(it) }) {
                                                RoomScreen(viewModel = roomViewModel)
                                            }
                                            entry<Route.Settings>(clazzContentKey = { routeContentKey(it) }) {
                                                SettingsScreen(viewModel = settingsViewModel)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                    UpdateDialogHost(settingsViewModel)
                    DeviceSleepingHost(appViewModel)
                    UpdateCompatibilityHost(appViewModel)
                    // 全局唯一的 SnackbarHost：页面只上报消息，底部留白在这里统一处理。
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        TappoMessageHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .padding(
                                    bottom = if (showBottomBar || topRoute == Route.Synthesis) {
                                        BOTTOM_BAR_INSET + 4.dp
                                    } else {
                                        0.dp
                                    },
                                ),
                        )
                    }
                }

                // 底栏在根 Scaffold 与 appBackdrop 之外，只读取已录制的完整页面底图。
                AnimatedVisibility(
                    visible = showBottomBar && openDialogs == 0,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                    enter = fadeIn(tween(220)) + slideInVertically(tween(260)) { it },
                    exit = fadeOut(tween(160)) + slideOutVertically(tween(220)) { it },
                ) {
                    WuwaBottomBar(
                        current = rightTab,
                        backdrop = appBackdrop,
                        hideHomeTab = isWide,
                        onSelect = { route ->
                            if (!(isWide && route == Route.Home)) {
                                rightRoute = route
                                backStack.clear()
                                if (isWide) backStack.add(Route.Home)
                                backStack.add(route)
                                Telemetry.event("nav.tab", "route" to route.toString())
                            }
                        },
                    )
                }
            }
        }
    }
}

private fun String?.toRoute(): Route = when (this?.lowercase()) {
    "login" -> Route.Login
    "bag" -> Route.Bag
    "atlas" -> Route.Atlas
    "room" -> Route.Room
    "settings" -> Route.Settings
    "synthesis" -> Route.Synthesis
    else -> Route.Home
}

/** 登录后在竖屏进入首页；横屏沿用双页布局的右侧默认页面背包。 */
internal fun defaultRightRouteAfterSessionChange(loggedIn: Boolean, isWide: Boolean): Route =
    if (loggedIn && !isWide) Route.Home else Route.Bag
