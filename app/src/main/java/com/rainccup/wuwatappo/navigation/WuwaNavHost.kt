package com.rainccup.wuwatappo.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.rainccup.wuwatappo.AppViewModel
import com.rainccup.wuwatappo.di.LocalAppContainer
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
import com.rainccup.wuwatappo.feature.synthesis.SynthesisScreen

private val tabRoutes = setOf(Route.Home, Route.Bag, Route.Atlas, Route.Room, Route.Settings)

@Composable
fun WuwaNavHost(appViewModel: AppViewModel, initialTab: String?) {
    val container = LocalAppContainer.current
    val session by appViewModel.session.collectAsStateWithLifecycle()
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
    }

    val current = backStack.lastOrNull()
    val showBottomBar = session != null && current in tabRoutes

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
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
                        LoginScreen(viewModel(factory = LoginViewModel.factory(container)))
                    }
                    entry<Route.Home> {
                        val homeViewModel: HomeViewModel = viewModel(factory = HomeViewModel.factory(container))
                        HomeScreen(viewModel = homeViewModel)
                    }
                    entry<Route.Bag> {
                        val collectionViewModel: CollectionViewModel =
                            viewModel(factory = CollectionViewModel.factory(container))
                        BagScreen(
                            viewModel = collectionViewModel,
                            onOpenSynthesis = { backStack.add(Route.Synthesis) },
                        )
                    }
                    entry<Route.Atlas> {
                        val collectionViewModel: CollectionViewModel =
                            viewModel(factory = CollectionViewModel.factory(container))
                        AtlasScreen(collectionViewModel)
                    }
                    entry<Route.Synthesis> {
                        val collectionViewModel: CollectionViewModel =
                            viewModel(factory = CollectionViewModel.factory(container))
                        SynthesisScreen(
                            viewModel = collectionViewModel,
                            onBack = { backStack.removeAt(backStack.lastIndex) },
                        )
                    }
                    entry<Route.Room> {
                        RoomScreen(viewModel(factory = RoomViewModel.factory(container)))
                    }
                    entry<Route.Settings> {
                        SettingsScreen(viewModel(factory = SettingsViewModel.factory(container)))
                    }
                },
            )
        }
        val currentRoute = current as? Route
        if (showBottomBar && currentRoute != null) {
            WuwaBottomBar(currentRoute) { route ->
                if (backStack.lastOrNull() != route) {
                    backStack.clear()
                    backStack.add(route)
                }
            }
        }
    }
}

private fun String?.toRoute(): Route = when (this?.lowercase()) {
    "bag" -> Route.Bag
    "atlas" -> Route.Atlas
    "room" -> Route.Room
    "settings" -> Route.Settings
    "synthesis" -> Route.Synthesis
    else -> Route.Home
}
