package com.example.splitwise

import android.app.Application
import android.os.StrictMode
import com.example.splitwise.di.AppContainer
import com.example.splitwise.di.BenchmarkAppContainer
import com.example.splitwise.di.DefaultAppContainer
import kotlin.concurrent.thread

class SplitwiseApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // M10: log (never crash) main-thread I/O and leaked closeables in debug builds. Known
        // framework/Firebase-internal violations are listed in docs/PERFORMANCE.md.
        if (BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().detectNetwork().penaltyLog().build()
            )
            StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().detectLeakedClosableObjects().penaltyLog().build())
        }
        // Load the prefs files the first screen reads (theme, sync records) off the main thread; the later
        // main-thread getSharedPreferences calls on this Application context then hit the in-memory cache.
        thread(name = "prefs-warmup") { PREFS_FILES.forEach { getSharedPreferences(it, MODE_PRIVATE) } }
        container = if (BuildConfig.BENCHMARK) BenchmarkAppContainer() else DefaultAppContainer(this)
    }

    override fun onTerminate() {
        container.close()
        super.onTerminate()
    }

    private companion object {
        val PREFS_FILES = listOf("settings", "sync") // MainActivity, DefaultAppContainer
    }
}
