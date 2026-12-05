package com.rainccup.wuwatappo.di

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import com.rainccup.wuwatappo.core.data.AssetCatalogRepository
import com.rainccup.wuwatappo.core.data.AssetResolver
import com.rainccup.wuwatappo.core.data.ImageRepository
import com.rainccup.wuwatappo.core.data.NameRepository
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.data.SessionStore
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.network.ClickSocket
import com.rainccup.wuwatappo.core.network.NetworkModule

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val sessionStore = SessionStore(appContext)
    val settings = SettingsRepository(appContext)
    private val network = NetworkModule(sessionStore)

    val sessionRepository = SessionRepository(
        sdkApi = network.sdk,
        accountApi = network.account,
        store = sessionStore,
        json = network.json,
    )

    val tappoRepository = TappoRepository(
        api = network.tappo,
        json = network.json,
        onSessionExpired = { sessionRepository.logout() },
    )

    val catalog = AssetCatalogRepository(
        context = appContext,
        client = network.client,
        json = network.json,
        store = sessionStore,
    )

    val names = NameRepository(
        context = appContext,
        client = network.client,
        json = network.json,
        store = sessionStore,
    )

    val images = ImageRepository(context = appContext, client = network.client)

    val assets = AssetResolver(catalog, names)

    val clickSocket = ClickSocket(
        client = network.socketClient,
        store = sessionStore,
        json = network.json,
    )
}

val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer is not provided")
}
