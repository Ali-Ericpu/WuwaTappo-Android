package com.rainccup.wuwatappo

import android.app.Activity
import android.app.Application
import android.os.Bundle
import coil3.SingletonImageLoader
import com.rainccup.wuwatappo.core.data.AppForegroundState
import com.rainccup.wuwatappo.core.data.AppearanceRandomizer
import com.rainccup.wuwatappo.core.data.AssetCatalogRepository
import com.rainccup.wuwatappo.core.data.NameRepository
import com.rainccup.wuwatappo.core.data.RootInputListener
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
        getKoin().get<RootInputListener>()
        val foreground = getKoin().get<AppForegroundState>()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) = foreground.onResumed()
            override fun onActivityPaused(activity: Activity) = foreground.onPaused()
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

}
