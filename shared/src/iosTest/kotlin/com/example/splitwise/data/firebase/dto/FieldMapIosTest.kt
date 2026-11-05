@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.splitwise.data.firebase.dto

import dev.gitlive.firebase.firestore.NativeTimestamp
import dev.gitlive.firebase.firestore.Timestamp
import platform.Foundation.NSArray
import platform.Foundation.NSDictionary
import platform.Foundation.NSNull
import platform.Foundation.NSNumber
import platform.Foundation.arrayWithArray
import platform.Foundation.dictionaryWithObjects
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** FIRDocumentSnapshot.data's Foundation values → what the Android SDK's getData() gives the DTO mappers. */
class FieldMapIosTest {

    /** A real NSDictionary, which Kotlin sees as a Map, as it sees FIRDocumentSnapshot.data. */
    private fun nsDict(vararg pairs: Pair<String, Any>): Map<Any?, *> =
        NSDictionary.dictionaryWithObjects(pairs.map { it.second }, forKeys = pairs.map { it.first })

    private val fields = fieldMapOf(
        nsDict(
            "int64" to NSNumber(longLong = 1_234_567_890_123L),
            "int32" to NSNumber(int = 7),
            "double" to NSNumber(double = 10.0),
            "float" to NSNumber(float = 1.5f),
            "yes" to NSNumber(bool = true),
            "no" to NSNumber(bool = false),
            "one" to NSNumber(longLong = 1),
            "text" to "café",
            "nothing" to NSNull.`null`(),
            "at" to NativeTimestamp(seconds = 1_700_000_000, nanoseconds = 123_000_000),
            "map" to nsDict("amount" to NSNumber(longLong = 4250), "deleted" to NSNumber(bool = false)),
            "list" to NSArray.arrayWithArray(
                listOf(nsDict("share" to NSNumber(longLong = 1)), NSNumber(bool = true), NSNull.`null`(), "x"),
            ),
        ),
    )

    @Test
    fun integersBecomeLong() {
        assertEquals(1_234_567_890_123L, fields["int64"])
        assertEquals(7L, fields["int32"])
    }

    @Test
    fun floatingPointStaysDouble_soRequireIntStillRejectsIt() {
        assertEquals(10.0, fields["double"])
        assertEquals(1.5, fields["float"])
    }

    // An NSNumber made from BOOL is also an integer; only its objCType ("c") tells them apart.
    @Test
    fun boolsBecomeBoolean_andAnIntegerOneStaysLong() {
        assertEquals(true, fields["yes"])
        assertEquals(false, fields["no"])
        assertEquals(1L, fields["one"])
    }

    @Test
    fun stringsAndNull() {
        assertEquals("café", fields["text"])
        assertTrue("nothing" in fields)
        assertNull(fields["nothing"])
    }

    @Test
    fun timestampBecomesGitLiveTimestamp() {
        val at = assertIs<Timestamp>(fields["at"])
        assertEquals(1_700_000_000L, at.seconds)
        assertEquals(123_000_000, at.nanoseconds)
    }

    @Test
    fun nestedMapsAndListsAreConverted() {
        assertEquals(mapOf("amount" to 4250L, "deleted" to false), fields["map"])
        assertEquals(listOf(mapOf("share" to 1L), true, null, "x"), fields["list"])
    }

    @Test
    fun noDocumentIsEmpty() {
        assertEquals(emptyMap(), fieldMapOf(null))
    }
}
