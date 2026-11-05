package com.example.splitwise.screenshots

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.example.splitwise.data.AuthResult
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.model.Member
import com.example.splitwise.theme.SplitwiseTheme
import com.example.splitwise.ui.SplitwiseUiState
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.activity.ActivityScreen
import com.example.splitwise.ui.auth.CreateAccountScreen
import com.example.splitwise.ui.auth.SignInScreen
import com.example.splitwise.ui.auth.VerifyEmailScreen
import com.example.splitwise.ui.main.AppShell
import com.example.splitwise.ui.main.GroupsAndPeopleScreen
import com.example.splitwise.ui.main.InvitationActions
import com.example.splitwise.ui.main.OverviewScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * M10 review material: renders every main screen on the fake repository in each variant (light, dark,
 * RTL, 200% font, 320dp width) and saves `<screen>__<variant>.png` to the app's external files dir.
 * One composition per variant; steps are independent (a failing step is logged to `failures.txt`, not fatal).
 */
class ScreenshotSuiteTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private enum class Mode { SIGN_IN, CREATE, VERIFY, EMPTY_OVERVIEW, EMPTY_GROUPS, EMPTY_ACTIVITY, SHELL }

    private class Variant(
        val name: String,
        val dark: Boolean = false,
        val rtl: Boolean = false,
        val fontScale: Float = 1f,
        val widthDp: Int? = null,
    )

    private val variants = listOf(
        Variant("light"),
        Variant("dark", dark = true),
        Variant("rtl", rtl = true),
        Variant("font200", fontScale = 2f),
        Variant("w320", widthDp = 320),
    )

    private val dir: File =
        File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
    private val repository = DefaultSplitwiseRepository()
    private val viewModel = SplitwiseViewModel(repository)
    private var mode by mutableStateOf(Mode.SIGN_IN)
    private lateinit var variant: Variant

    @Test fun light() = runVariant(variants[0])
    @Test fun dark() = runVariant(variants[1])
    @Test fun rtl() = runVariant(variants[2])
    @Test fun font200() = runVariant(variants[3])
    @Test fun w320() = runVariant(variants[4])

    private fun runVariant(v: Variant) {
        // Opt-in: tools/screenshots.sh passes screenshots=true, so the regular connected suite skips these.
        assumeTrue(InstrumentationRegistry.getArguments().getString("screenshots") == "true")
        variant = v
        rule.setContent { Wrapped(v) { Content() } }
        rule.waitForIdle()
        standaloneScreens()
        // screens=auth: stop after the standalone (auth and empty) screens, for quick checks of those.
        if (InstrumentationRegistry.getArguments().getString("screens") == "auth") return
        mode = Mode.SHELL
        rule.waitForIdle()
        shellScreens()
    }

    @Composable
    private fun Wrapped(v: Variant, content: @Composable () -> Unit) {
        val base = LocalDensity.current
        CompositionLocalProvider(
            LocalLayoutDirection provides if (v.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            LocalDensity provides Density(base.density, v.fontScale),
        ) {
            SplitwiseTheme(darkTheme = v.dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        // ponytail: small width is a fixed 320dp column in a wider window, not a real 320dp window.
                        val size = if (v.widthDp != null) Modifier.requiredWidth(v.widthDp.dp).fillMaxHeight() else Modifier.fillMaxSize()
                        Box(size.testTag(SHOT)) { content() }
                    }
                }
            }
        }
    }

    @Composable
    private fun Content() {
        val me = Member("user_me", "Alex", "alex@example.com", isCurrentUser = true)
        val empty = SplitwiseUiState(currentUser = me, isLoaded = true)
        val synced = SyncState.Synced(fromCache = false, lastSyncedAt = null)
        val ok = AuthResult.Success(me)
        when (mode) {
            // No Apple button: Android shows it only with BuildConfig.APPLE_SIGN_IN.
            Mode.SIGN_IN -> SignInScreen({ _, _ -> ok }, { ok }, null, {}, {})
            Mode.CREATE -> CreateAccountScreen({ _, _, _ -> ok }, { ok }, null, {})
            Mode.VERIFY -> VerifyEmailScreen("alex@example.com", { Result.success(false) }, { Result.success(Unit) }, {})
            Mode.EMPTY_OVERVIEW -> OverviewScreen(empty, me.id, synced, {}, {}, {}, {}, {})
            Mode.EMPTY_GROUPS -> GroupsAndPeopleScreen(
                empty, synced, {}, {}, {}, {}, {},
                InvitationActions({ Result.success(Unit) }, { Result.success(Unit) }, { Result.success("") }, {}, { Result.success(Unit) }),
            )
            Mode.EMPTY_ACTIVITY -> ActivityScreen(empty, synced, {}, {}, {})
            Mode.SHELL -> AppShell(viewModel = viewModel)
        }
    }

    private fun standaloneScreens() {
        for ((m, name) in listOf(Mode.SIGN_IN to "sign_in", Mode.CREATE to "create_account", Mode.VERIFY to "verify_email")) {
            step(name) { mode = m; rule.waitForIdle(); shot(name) }
        }
        step("empty_overview") { mode = Mode.EMPTY_OVERVIEW; rule.waitForIdle(); shot("empty_overview") }
        step("empty_groups") {
            mode = Mode.EMPTY_GROUPS; rule.waitForIdle(); shot("empty_groups")
            click("People"); shot("empty_people")
        }
        step("empty_activity") { mode = Mode.EMPTY_ACTIVITY; rule.waitForIdle(); shot("empty_activity") }
    }

    private fun shellScreens() {
        step("overview") { shot("overview") }
        step("groups_tab") { tab("Groups & People"); shot("groups"); click("People"); shot("people"); click("Groups") }
        step("group_detail") {
            tab("Groups & People"); click("Trip to Tokyo 🇯🇵"); shot("group_detail")
            click("Balances"); shot("group_balances"); back()
            click("4 people"); shot("group_settings_members")
            scrollList(hasText("Kenji")); shot("group_settings_guests")
            scrollList(hasText("mia@example.com")); shot("group_settings_invites")
            back(); back()
        }
        step("person_detail") { tab("Groups & People"); click("People"); click("Sarah Chen"); shot("person_detail"); back() }
        step("group_composer") {
            tab("Groups & People"); click("New group")
            field("Group name").performTextInput("Beach Trip")
            shot("group_composer")
            step("group_composer_filled") {
                type("Name, email or phone", "Sam"); click("Add “Sam” as a guest")
                type("Name, email or phone", "zoe@example.com"); click("Invite “zoe@example.com”")
                shot("group_composer_guest_invite")
                rule.onNodeWithContentDescription("Show contacts").performClick(); shot("group_composer_contacts")
            }
            back()
        }
        step("expense_composer") {
            tab("Overview")
            rule.onNodeWithText("Add expense").performClick(); rule.waitForIdle()
            rule.onNodeWithText("Choose a group or person").performClick(); rule.waitForIdle()
            rule.onNodeWithText("Trip to Tokyo 🇯🇵").performClick(); rule.waitForIdle()
            type("Description", "Museum"); type("Amount (USD)", "100")
            shot("expense_composer_equal")
            click("Exact"); type("Your share", "30"); type("Sarah Chen's share", "50")
            shot("expense_composer_exact_remainder")
            back()
        }
        step("expense_detail") {
            runBlocking {
                val original = repository.expenses.value.first { it.id == "exp_1" }
                repository.updateExpense(original.copy(title = "Sushi dinner"), expectedVersion = 1, reason = "Fixed typo").getOrThrow()
            }
            tab("Activity")
            rule.onAllNodesWithText("Sushi dinner", substring = true)[0].performClick(); rule.waitForIdle()
            shot("expense_detail")
            scrollList(hasText("Show changes")); click("Show changes"); shot("expense_detail_history")
            back()
        }
        step("payment") {
            tab("Overview")
            rule.onAllNodesWithText("Settle")[0].performClick(); rule.waitForIdle()
            shot("record_payment")
            button("Record payment"); shot("settlement_detail")
            val id = repository.settlements.value.first { it.reversalOf == null }.id
            runBlocking { repository.reverseSettlement(id, "Paid twice").getOrThrow() }
            rule.waitForIdle(); shot("settlement_detail_reversed")
            back()
        }
        step("activity") {
            tab("Activity"); shot("activity")
            chip("Payments"); shot("activity_filter_payments"); chip("Clear filters")
            runBlocking { repository.deleteExpense("exp_2").getOrThrow() }
            rule.waitForIdle(); chip("Deleted"); shot("activity_deleted_filter"); chip("Clear filters")
            shot("activity_with_deleted")
        }
        step("search") {
            tab("Overview")
            rule.onNodeWithContentDescription("Search everything").performClick(); rule.waitForIdle()
            rule.onNode(hasSetTextAction()).performTextInput("Tokyo"); rule.waitForIdle()
            shot("search_results"); back()
        }
        step("account") {
            tab("Account"); shot("account")
            val rows = listOf(
                "Profile" to "profile", "Default currency" to "currency", "Appearance" to "appearance",
                "Security" to "security", "Privacy & data" to "privacy",
            )
            for ((row, name) in rows) step("account_$name") { click(row); shot("account_$name"); back() }
        }
        step("offline") {
            repository.setOnlineForTest(false); rule.waitForIdle()
            tab("Overview"); shot("offline_banner")
            tab("Activity"); shot("offline_activity")
            repository.setOnlineForTest(true)
        }
    }

    // ---- helpers ----

    private fun step(name: String, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            File(dir, "failures.txt").appendText("${variant.name}\t$name\t${t.message?.lineSequence()?.firstOrNull()}\n")
            runCatching { home() }
        }
    }

    private fun shot(screen: String) {
        rule.waitForIdle()
        // PixelCopy occasionally fails right after navigation or a window change; retry before giving up.
        var attempt = 0
        val bitmap = generateSequence { runCatching { rule.onNodeWithTag(SHOT).captureToImage().asAndroidBitmap() }.also { if (it.isFailure && ++attempt < 4) Thread.sleep(700) } }
            .first { it.isSuccess || attempt >= 4 }.getOrThrow()
        File(dir, "${screen}__${variant.name}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun bottomBar(label: String) = rule.onAllNodes(hasText(label) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()

    /** Back out of anything (dialogs, composers, details) until the bottom bar is visible again. */
    private fun home() {
        if (mode != Mode.SHELL) return // backing out of a standalone screen would finish the activity
        repeat(6) {
            if (bottomBar("Overview")) return
            back()
        }
    }

    private fun back() {
        if (mode != Mode.SHELL) return
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        val discard = rule.onAllNodes(hasText("Discard") and hasClickAction())
        if (discard.fetchSemanticsNodes().isNotEmpty()) { discard[0].performClick(); rule.waitForIdle() }
    }

    /** Switch to [label] and pop it to its root (reselecting the current tab pops). */
    private fun tab(label: String) {
        home()
        repeat(2) { rule.onNode(hasText(label) and hasClickAction()).performClick(); rule.waitForIdle() }
    }

    private fun click(text: String) {
        rule.onAllNodesWithText(text)[0].let { runCatching { it.performScrollTo() }; it.performClick() }
        rule.waitForIdle()
    }

    private fun button(text: String) {
        rule.onNode(hasText(text) and hasClickAction()).let { runCatching { it.performScrollTo() }; it.performClick() }
        rule.waitForIdle()
    }

    /** Filter chips can exist twice (one off-screen); tap the first with real bounds. */
    private fun chip(text: String) {
        val nodes = rule.onAllNodes(hasText(text) and hasClickAction())
        nodes.fetchSemanticsNodes().indices.forEach { runCatching { nodes[it].performScrollTo() } }
        rule.waitForIdle()
        val i = nodes.fetchSemanticsNodes().indexOfFirst { it.boundsInRoot.width > 0f && it.boundsInRoot.height > 0f }
        check(i >= 0) { "no visible $text" }
        nodes[i].performClick(); rule.waitForIdle()
    }

    private fun field(label: String): SemanticsNodeInteraction =
        rule.onNode(hasText(label) and hasSetTextAction()).also { runCatching { it.performScrollTo() } }

    private fun type(label: String, text: String) { field(label).performTextInput(text); rule.waitForIdle() }

    private fun scrollList(matcher: SemanticsMatcher) {
        val n = rule.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().size
        for (i in 0 until n) runCatching { rule.onAllNodes(hasScrollToNodeAction())[i].performScrollToNode(matcher) }
        rule.waitForIdle()
    }

    private companion object { const val SHOT = "screenshot_root" }
}
