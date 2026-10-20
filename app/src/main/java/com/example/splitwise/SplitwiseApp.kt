package com.example.splitwise

import android.app.Application
import com.example.splitwise.di.AppContainer
import com.example.splitwise.di.DefaultAppContainer

class SplitwiseApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = DefaultAppContainer(this)
    }

    override fun onTerminate() {
        container.close()
        super.onTerminate()
    }
}
