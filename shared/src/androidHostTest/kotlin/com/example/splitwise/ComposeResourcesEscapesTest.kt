package com.example.splitwise

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Compose resources show Android's `\'`, `\"` and `%%` escapes literally (docs/IOS_PORT.md gap 2), and only fill in
 * positional `%1$s` / `%1$d`, so a plain `%s` / `%d` would show too. Write `'`, `"`, `%` and `%1$d` instead.
 */
class ComposeResourcesEscapesTest {
    @Test
    fun composeResourceStrings_haveNoAndroidOnlyEscapes() {
        val files = File("src/commonMain/composeResources").walkTopDown()
            .filter { it.isFile && it.extension == "xml" && it.parentFile.name.startsWith("values") }
            .toList()
        assertTrue(files.isNotEmpty(), "no composeResources values files under ${File("").absolutePath}")
        val bad = Regex("""\\'|\\"|%%|%[sd]""")
        val offenders = files.flatMap { file ->
            file.readLines().withIndex()
                .filter { (_, line) -> !line.trimStart().startsWith("<!--") && bad.containsMatchIn(line) }
                .map { (i, line) -> "${file.name}:${i + 1}: ${line.trim()}" }
        }
        assertEquals(emptyList(), offenders)
    }
}
