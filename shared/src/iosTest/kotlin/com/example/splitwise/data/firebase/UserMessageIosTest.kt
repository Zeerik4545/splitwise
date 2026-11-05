package com.example.splitwise.data.firebase

import dev.gitlive.firebase.FirebaseException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UserMessageIosTest {
    @Test
    fun firebaseExceptionMessageIsHidden() {
        assertNull(FirebaseException("Error Domain=FIRAuthErrorDomain Code=17999").userMessage)
    }

    @Test
    fun appAuthoredMessageIsShown() {
        val msg = "a@b.co already accepted an earlier invitation"
        assertEquals(msg, IllegalArgumentException(msg).userMessage)
    }
}
