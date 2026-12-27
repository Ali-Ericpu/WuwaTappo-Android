package com.rainccup.wuwatappo.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.rainccup.wuwatappo.AppViewModel
import com.rainccup.wuwatappo.core.designsystem.component.TappoBackground
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.feature.atlas.AtlasScreen
import com.rainccup.wuwatappo.feature.bag.BagScreen
import com.rainccup.wuwatappo.feature.collection.CollectionViewModel
import com.rainccup.wuwatappo.feature.home.HomeScreen
import com.rainccup.wuwatappo.feature.home.HomeViewModel
import com.rainccup.wuwatappo.feature.login.LoginScreen
import com.rainccup.wuwatappo.feature.login.LoginViewModel
import com.rainccup.wuwatappo.feature.room.RoomScreen
import com.rainccup.wuwatappo.feature.room.RoomViewModel
import com.rainccup.wuwatappo.feature.settings.SettingsScreen
import com.rainccup.wuwatappo.feature.settings.SettingsViewModel
import com.rainccup.wuwatappo.feature.settings.UpdateDialogHost
import com.rainccup.wuwatappo.feature.synthesis.SynthesisScreen
import org.koin.compose.viewmodel.koinViewModel
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

private val tabRoutes = setOf(Route.Home, Route.Bag, Route.Atlas, Route.Room, Route.Settings)

/**
 * 应用导航图。
 *
 * 登录态是唯一的分流条件：未登录只保留 Login，登录后重置到 Home。底栏 tab 使用
 * 清空回退栈的方式切换，保证返回键行为稳定；Home/Room 的 ViewModel 提升到这一层，
 * 避免切换 tab 时自动开箱 ticker 或房间状态被销毁。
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
    val initialRoute: NavKey = if (session == null) Route.Login else initialTab.toRoute()
    val backStack = remember { mutableStateListOf(initialRoute) }
    var sessionInitialized by remember { mutableStateOf(false) }

    LaunchedEffect(session) {
        if (!sessionInitialized) {
            sessionInitialized = true
            return@LaunchedEffect
        }
        backStack.clear()
        backStack.add(if (session == null) Route.Login else Route.Home)
        Telemetry.event("nav.reset", "loggedIn" to (session != null))
    }

    val current = backStack.lastOrNull()
    val currentRouteName = (current as? Route)?.let { it::class.simpleName } ?: "unknown"
    LaunchedEffect(currentRouteName) {
        Telemetry.screen(currentRouteName)
    }
    val showBottomBar = session != null && current in tabRoutes
    val backdrop = rememberLayerBackdrop()

    Box(Modifier.fillMaxSize()) {
        TappoBackground(backdrop = backdrop) {
            Box(Modifier.fillMaxSize()) {
                NavDisplay(
                    backStack = backStack,
                    modifier = Modifier.fillMaxSize(),
                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                    entryDecorators = listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator(),
                    ),
                    entryProvider = entryProvider {
                        entry<Route.Login> {
                            LoginScreen(viewModel = koinViewModel<LoginViewModel>())
                        }
                        entry<Route.Home> {
                            HomeScreen(viewModel = homeViewModel)
                        }
                        entry<Route.Bag> {
                            BagScreen(
                                viewModel = koinViewModel<CollectionViewModel>(),
                                onOpenSynthesis = { backStack.add(Route.Synthesis) },
                            )
                        }
                        entry<Route.Atlas> {
                            AtlasScreen(koinViewModel<CollectionViewModel>())
                        }
                        entry<Route.Synthesis> {
                            SynthesisScreen(
                                viewModel = koinViewModel<CollectionViewModel>(),
                                onBack = { backStack.removeAt(backStack.lastIndex) },
                            )
                        }
                        entry<Route.Room> {
                            RoomScreen(viewModel = roomViewModel)
                        }
                        entry<Route.Settings> {
                            SettingsScreen(viewModel = settingsViewModel)
                        }
                    },
                )
            }
        }

        val currentRoute = current as? Route
        if (showBottomBar && currentRoute != null) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            ) {
                WuwaBottomBar(currentRoute, backdrop) { route ->
                    if (backStack.lastOrNull() != route) {
                        Telemetry.event("nav.tab", "route" to route.toString())
                        backStack.clear()
                        backStack.add(route)
                    }
                }
            }
        }
        UpdateDialogHost(settingsViewModel)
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