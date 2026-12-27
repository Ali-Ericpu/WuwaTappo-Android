package com.rainccup.wuwatappo.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

sealed interface Route : NavKey {
    @Serializable
    data object Login : Route

    @Serializable
    data object Home : Route

    @Serializable
    data object Bag : Route

    @Serializable
    data object Atlas : Route

    @Serializable
    data object Room : Route

    @Serializable
    data object Settings : Route

    @Serializable
    data object Synthesis : Route
}

/** NavEntry 的稳定 contentKey，同时可用于 SceneStrategy 判断页面类型。 */
internal fun routeContentKey(route: Route): String =
    route::class.simpleName ?: route.toString()

internal val tabRouteOrder: List<Route> = listOf(
    Route.Home,
    Route.Bag,
    Route.Atlas,
    Route.Room,
    Route.Settings,
)

internal val allRoutes: List<Route> = listOf(
    Route.Login,
    Route.Home,
    Route.Bag,
    Route.Atlas,
    Route.Room,
    Route.Settings,
    Route.Synthesis,
)

internal fun routeFromContentKey(contentKey: Any?): Route? =
    allRoutes.firstOrNull { routeContentKey(it) == contentKey }
