package com.rainccup.wuwatappo

import android.app.Application
import com.rainccup.wuwatappo.di.AppContainer

class WuwaApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.catalog.loadFromDisk()
        container.names.loadFromDisk()
    }
}
