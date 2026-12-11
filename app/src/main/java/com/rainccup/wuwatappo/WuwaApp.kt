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
import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.mp.KoinPlatform.getKoin

/**
 * 应用入口。
 *
 * 创建顺序按依赖关系排列：日志 → Koin 容器 → 图片加载器 → 本地素材/名称缓存 →
 * 可选后台能力（随机换装、Root 监听）。日志必须最先初始化，否则启动早期的异常
 * 无法进入用户可导出的诊断文件。
 */
class WuwaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.initialize(this)
        Telemetry.event(
            "app.start",
            "version" to BuildConfig.VERSION_NAME,
            "code" to BuildConfig.VERSION_CODE,
            "debug" to BuildConfig.DEBUG,
        )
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
            override fun onActivityResumed(activity: Activity) {
                foreground.onResumed()
                AppLog.d(TAG, "activity resumed: ${activity.javaClass.simpleName}")
            }

            override fun onActivityPaused(activity: Activity) {
                foreground.onPaused()
                AppLog.d(TAG, "activity paused: ${activity.javaClass.simpleName}")
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        AppLog.i(TAG, "application initialized")
    }

    private companion object {
        const val TAG = "WuwaApp"
    }
}