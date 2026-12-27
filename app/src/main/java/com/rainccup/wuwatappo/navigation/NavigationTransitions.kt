package com.rainccup.wuwatappo.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

/** 页面切换共用动画：按 tab 顺序决定方向，合成页保持从右侧进入/退出。 */
internal fun pageTransition(
    initialRoute: Route?,
    targetRoute: Route?,
): ContentTransform {
    if (initialRoute == null || targetRoute == null || initialRoute == targetRoute) {
        return fadeIn(tween(180)) togetherWith fadeOut(tween(140))
    }
    val initialIndex = tabRouteOrder.indexOf(initialRoute)
    val targetIndex = tabRouteOrder.indexOf(targetRoute)
    val forward = when {
        targetRoute == Route.Synthesis -> true
        initialRoute == Route.Synthesis -> false
        initialIndex >= 0 && targetIndex >= 0 -> targetIndex > initialIndex
        else -> true
    }
    return if (forward) {
        (slideInHorizontally(tween(260)) { it / 2 } + fadeIn(tween(180))) togetherWith
            (slideOutHorizontally(tween(220)) { -it / 3 } + fadeOut(tween(150)))
    } else {
        (slideInHorizontally(tween(260)) { -it / 2 } + fadeIn(tween(180))) togetherWith
            (slideOutHorizontally(tween(220)) { it / 3 } + fadeOut(tween(150)))
    }
}
