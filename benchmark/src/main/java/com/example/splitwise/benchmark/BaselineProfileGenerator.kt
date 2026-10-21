package com.example.splitwise.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Regenerate with `./gradlew :app:generateBaselineProfile` (see docs/PERFORMANCE.md). */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(packageName = PACKAGE, includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
        openAndCloseComposer() // the FAB only shows on Overview / Groups & People
        openActivityTab()
        flingActivityList()
    }
}
