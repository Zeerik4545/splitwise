package com.example.splitwise.benchmark

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** Cold/warm startup to the signed-in Overview, without and with the baseline profile. */
@RunWith(Parameterized::class)
class StartupBenchmark(private val startupMode: StartupMode, private val compilationMode: CompilationMode) {

    @get:Rule val rule = MacrobenchmarkRule()

    @Test
    fun startup() = rule.measureRepeated(
        packageName = PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = compilationMode,
        startupMode = startupMode,
        iterations = 10,
        setupBlock = { pressHome() },
    ) {
        startActivityAndWait()
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}-{1}")
        fun parameters() = listOf(StartupMode.COLD, StartupMode.WARM).flatMap { mode ->
            listOf(
                CompilationMode.None(),
                // Require: fails if the APK has no baseline profile, instead of silently measuring nothing.
                CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.Require),
            ).map { arrayOf(mode, it) }
        }
    }
}
