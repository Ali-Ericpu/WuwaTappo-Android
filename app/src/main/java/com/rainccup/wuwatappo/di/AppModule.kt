package com.rainccup.wuwatappo.di

import android.app.Application

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.rainccup.wuwatappo.AppViewModel
import com.rainccup.wuwatappo.core.data.AppForegroundState
import com.rainccup.wuwatappo.core.data.BackgroundRewardStore
import com.rainccup.wuwatappo.core.data.AppearanceRandomizer
import com.rainccup.wuwatappo.core.data.AppearanceRepository
import com.rainccup.wuwatappo.core.data.AssetCatalogRepository
import com.rainccup.wuwatappo.core.data.AssetResolver
import com.rainccup.wuwatappo.core.data.CacheRepository
import com.rainccup.wuwatappo.core.data.ClickCounter
import com.rainccup.wuwatappo.core.data.DeviceIdentity
import com.rainccup.wuwatappo.core.data.ImageExportRepository
import com.rainccup.wuwatappo.core.data.LootHistoryRepository
import com.rainccup.wuwatappo.core.data.NameRepository
import com.rainccup.wuwatappo.core.data.SessionHolder
import com.rainccup.wuwatappo.core.data.RootInputListener
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.data.wuwaDataStore
import com.rainccup.wuwatappo.core.diagnostics.DiagnosticsCollector
import com.rainccup.wuwatappo.core.network.ClickSocket
import com.rainccup.wuwatappo.core.network.NetworkModule
import com.rainccup.wuwatappo.core.update.UpdateChecker
import com.rainccup.wuwatappo.core.update.UpdateDownloadManager
import com.rainccup.wuwatappo.feature.collection.CollectionViewModel
import com.rainccup.wuwatappo.feature.home.HomeViewModel
import com.rainccup.wuwatappo.feature.login.LoginViewModel
import com.rainccup.wuwatappo.feature.room.RoomViewModel
import com.rainccup.wuwatappo.feature.settings.SettingsViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * Koin 依赖图。
 *
 * 单例按「网络 → 持久化 → 仓库 → 服务」排列；ViewModel 只依赖仓库/服务，不直接
 * 持有 OkHttp 或 DataStore，方便测试和替换。DiagnosticsCollector 也作为单例，
 * 这样设置页和未来的反馈入口共享同一份读取逻辑。
 */
val appModule = module {
    single<DataStore<Preferences>> { androidContext().wuwaDataStore }
    single { DeviceIdentity(androidContext()) }
    single { SessionHolder() }
    single { AppForegroundState() }
    single { BackgroundRewardStore() }

    single { NetworkModule(get(), get()) }
    single { get<NetworkModule>().json }
    single { get<NetworkModule>().client }
    single { get<NetworkModule>().socketClient }
    single { get<NetworkModule>().tappo }
    single { get<NetworkModule>().account }
    single { get<NetworkModule>().sdk }

    single { CacheRepository(get()) }
    single { SettingsRepository(get()) }
    single { AppearanceRepository(get()) }
    single { AppearanceRandomizer(get(), get(), get(), get()) }
    single {
        SessionRepository(
            dataStore = get(),
            holder = get(),
            device = get(),
            sdkApi = get(),
            accountApi = get(),
            tappoApi = get(),
            json = get(),
        )
    }
    single {
        TappoRepository(
            api = get(),
            json = get(),
            onSessionExpired = { get<SessionRepository>().logout(expired = true) },
            onDeviceInactive = { get<SessionRepository>().markDeviceInactive() },
            onUserLoaded = { get<SessionRepository>().updateMeId(it) },
        )
    }
    single { AssetCatalogRepository(androidContext(), get(), get(), get()) }
    single { NameRepository(androidContext(), get(), get(), get()) }
    single { AssetResolver(get(), get()) }
    single { ImageExportRepository(androidContext(), get()) }
    single { LootHistoryRepository(androidContext(), get(), get()) }
    single {
        ClickSocket(
            client = get(),
            holder = get(),
            json = get(),
            onDeviceSleeping = { get<SessionRepository>().markDeviceInactive() },
        )
    }
    single { UpdateChecker(androidContext(), get()) }
    single { UpdateDownloadManager(androidContext(), get()) }
    single { ClickCounter(get()) }
    single { RootInputListener(get(), get()) }
    single {
        DiagnosticsCollector(
            context = androidContext(),
            sessionRepository = get(),
            settings = get(),
            tappo = get(),
            socket = get(),
            clickCounter = get(),
            rootInput = get(),
            appForeground = get(),
        )
    }
    single {
        ImageLoader.Builder(androidContext())
            .components {
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = { get<NetworkModule>().client },
                    )
                )
            }
            .crossfade(true)
            .build()
    }

    viewModel { LoginViewModel(get(), get(), androidContext().applicationContext as Application) }
    viewModel {
        HomeViewModel(
            repository = get(),
            sessionRepository = get(),
            settings = get(),
            appearanceRepository = get(),
            clickCounter = get(),
            lootHistory = get(),
            socket = get(),
            backgroundRewards = get(),
            appForeground = get(),
        )
    }
    viewModel { CollectionViewModel(get(), get(), get()) }
    viewModel {
        RoomViewModel(get(), get(), get(), get(), androidContext().applicationContext as Application)
    }
    viewModel {
        SettingsViewModel(
            repository = get(),
            sessionRepository = get(),
            settings = get(),
            socket = get(),
            imageLoader = get(),
            context = androidContext().applicationContext as Application,
            randomizer = get(),
            rootInput = get(),
            diagnostics = get(),
            updateChecker = get(),
            downloadManager = get(),
            clickCounter = get(),
        )
    }
    viewModel {
        AppViewModel(
            sessionRepository = get(),
            settings = get(),
            tappo = get(),
            catalog = get(),
            names = get(),
            clickCounter = get(),
            socket = get(),
            backgroundRewards = get(),
        )
    }
}
