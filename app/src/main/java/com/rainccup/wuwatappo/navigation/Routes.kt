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
