package com.example.splitwise.data

import com.example.splitwise.data.sync.OfflineException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Join link URLs ([JoinLinks]) and the fake repository's join-link semantics (mirrors the rules). */
class JoinLinksTest {

    private val token = "AbCdEfGhIjKlMnOpQrSt" // 20 chars, like a Firestore auto-ID
    private val repo = DefaultSplitwiseRepository()

    @Test
    fun url_roundTrips_onBothHosts_ignoringSlashQueryAndFragment() {
        assertEquals("https://splitwise-9d8c08.web.app/join/$token", JoinLinks.url(token))
        listOf(
            JoinLinks.url(token),
            "https://splitwise-9d8c08.firebaseapp.com/join/$token",
            "https://splitwise-9d8c08.web.app/join/$token/",
            "https://splitwise-9d8c08.web.app/join/$token?utm_source=whatsapp",
            "https://splitwise-9d8c08.web.app/join/$token#x",
            "HTTPS://SPLITWISE-9D8C08.WEB.APP/join/$token",
            "  ${JoinLinks.url(token)}  ",
        ).forEach { assertEquals(it, token, JoinLinks.tokenFrom(it)) }
    }

    @Test
    fun tokenFrom_rejectsAnythingElse() {
        listOf(
            null,
            "",
            "not a url",
            "http://splitwise-9d8c08.web.app/join/$token",
            "https://evil.example.com/join/$token",
            "https://splitwise-9d8c08.web.app.evil.com/join/$token",
            "https://splitwise-9d8c08.web.app/joinx/$token",
            "https://splitwise-9d8c08.web.app/join/",
            "https://splitwise-9d8c08.web.app/join/short",
            "https://splitwise-9d8c08.web.app/join/$token/extra",
            "https://splitwise-9d8c08.web.app/join/${token}-x",
            "https://splitwise-9d8c08.web.app/join/../groups/$token",
            "https://splitwise-9d8c08.web.app/join/" + "a".repeat(65),
        ).forEach { assertNull("$it", JoinLinks.tokenFrom(it)) }
    }

    @Test
    fun joinLink_isCreatedOnce_andReused() = runTest {
        val url = repo.joinLink("group_tokyo").getOrThrow()
        val created = JoinLinks.tokenFrom(url)!!
        assertEquals(created, repo.getGroup("group_tokyo")!!.joinToken)
        assertEquals(url, repo.joinLink("group_tokyo").getOrThrow())

        // An existing link can be shared offline; making one needs the server.
        repo.setOnlineForTest(false)
        assertEquals(url, repo.joinLink("group_tokyo").getOrThrow())
        assertTrue(repo.joinLink("group_bbq").exceptionOrNull() is OfflineException)
    }

    @Test
    fun reset_ownerOnly_newTokenAndTheOldOneStopsWorking() = runTest {
        // group_apt is owned by David; Alex is a member: may create the first link, not reset it.
        repo.joinLink("group_apt").getOrThrow()
        assertTrue(repo.resetJoinLink("group_apt").isFailure)

        val old = JoinLinks.tokenFrom(repo.joinLink("group_tokyo").getOrThrow())!!
        val new = JoinLinks.tokenFrom(repo.resetJoinLink("group_tokyo").getOrThrow())!!
        assertNotEquals(old, new)
        assertEquals(new, repo.getGroup("group_tokyo")!!.joinToken)
        assertTrue(repo.previewJoinLink(old).exceptionOrNull() is InvalidJoinLinkException)
        assertTrue(repo.joinByLink(old).exceptionOrNull() is InvalidJoinLinkException)
        assertEquals("group_tokyo", repo.previewJoinLink(new).getOrThrow().groupId)
    }

    @Test
    fun joinByLink_addsTheSignedInUser() = runTest {
        val token = JoinLinks.tokenFrom(repo.joinLink("group_tokyo").getOrThrow())!!
        assertTrue(repo.signIn("emma.w@example.com", "password1") is AuthResult.Success)

        val preview = repo.previewJoinLink(token).getOrThrow()
        assertEquals(JoinPreview("group_tokyo", "Trip to Tokyo 🇯🇵", alreadyMember = false), preview)
        assertEquals("group_tokyo", repo.joinByLink(token).getOrThrow())
        assertTrue("user_emma" in repo.getGroup("group_tokyo")!!.memberIds)
        assertTrue(repo.previewJoinLink(token).getOrThrow().alreadyMember)
    }

    @Test
    fun alreadyMember_joinIsANoOp() = runTest {
        val token = JoinLinks.tokenFrom(repo.joinLink("group_tokyo").getOrThrow())!!
        val before = repo.getGroup("group_tokyo")!!.memberIds

        assertTrue(repo.previewJoinLink(token).getOrThrow().alreadyMember)
        assertEquals("group_tokyo", repo.joinByLink(token).getOrThrow())
        assertEquals(before, repo.getGroup("group_tokyo")!!.memberIds)
    }

    @Test
    fun unknownOrMalformedToken_isInvalid() = runTest {
        listOf(token, "", "nope").forEach {
            assertTrue(repo.previewJoinLink(it).exceptionOrNull() is InvalidJoinLinkException)
            assertTrue(repo.joinByLink(it).exceptionOrNull() is InvalidJoinLinkException)
        }
    }
}
