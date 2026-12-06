package com.rainccup.wuwatappo

import android.app.Application
import coil3.SingletonImageLoader
import com.rainccup.wuwatappo.core.data.AppearanceRandomizer
import com.rainccup.wuwatappo.core.data.AssetCatalogRepository
import com.rainccup.wuwatappo.core.data.NameRepository
import com.rainccup.wuwatappo.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.mp.KoinPlatform.getKoin

class WuwaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@WuwaApp)
            modules(appModule)
        }
        SingletonImageLoader.setSafe { getKoin().get() }
        getKoin().get<AssetCatalogRepository>().loadFromDisk()
        getKoin().get<NameRepository>().loadFromDisk()
        getKoin().get<AppearanceRandomizer>()
    }

}
