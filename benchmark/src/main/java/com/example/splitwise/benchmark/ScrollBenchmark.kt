package com.example.splitwise.benchmark

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** Frame timing while flinging the Activity list (seeded sample ledger, ~50 rows in the first page). */
@RunWith(Parameterized::class)
class ScrollBenchmark(private val compilationMode: CompilationMode) {

    @get:Rule val rule = MacrobenchmarkRule()

    @Test
    fun activityScroll() = rule.measureRepeated(
        packageName = PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = compilationMode,
        startupMode = StartupMode.WARM,
        iterations = 5,
        setupBlock = {
            pressHome()
            startActivityAndWait()
            openActivityTab()
        },
    ) {
        flingActivityList()
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun parameters() = listOf(
            CompilationMode.None(),
            CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.Require),
        )
    }
}
