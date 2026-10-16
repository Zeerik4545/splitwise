package com.example.splitwise

import android.app.Application
import android.content.Context

class SplitwiseApp : Application() {

    companion object {
        lateinit var appContext: Context
            private set
    }

    override fun onCreate() {
        super.onCreate()
        appContext = applicationContext
    }
}
