package com.example.splitwise

import android.app.Application
import android.os.StrictMode
import android.telephony.TelephonyManager
import com.example.splitwise.data.PhoneNumbers
import com.example.splitwise.di.AppContainer
import com.example.splitwise.di.BenchmarkAppContainer
import com.example.splitwise.di.DefaultAppContainer
import com.example.splitwise.domain.money.Currencies
import java.util.Locale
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
        // Location-based default currency: the mobile network's country, then the SIM's, then the language region
        // (many phones in Pakistan run en-US, so the region alone would say USD). No permission needed.
        val phone = getSystemService(TelephonyManager::class.java)
        val countries = listOf(phone?.networkCountryIso, phone?.simCountryIso, Locale.getDefault().country)
        countries.firstNotNullOfOrNull(Currencies::forCountry)?.let { Currencies.default = it }
        // Same order for reading a national phone number ("0300 ...") as E.164.
        countries.firstOrNull { !it.isNullOrBlank() }?.let { PhoneNumbers.country = it }
        // Debug builds talk to the local Firebase emulators; release builds to the live project.
        container = if (BuildConfig.BENCHMARK) BenchmarkAppContainer() else DefaultAppContainer(this, connectEmulators = BuildConfig.DEBUG)
    }

    override fun onTerminate() {
        container.close()
        super.onTerminate()
    }

    private companion object {
        val PREFS_FILES = listOf("settings", "sync") // MainActivity, DefaultAppContainer
    }
}
