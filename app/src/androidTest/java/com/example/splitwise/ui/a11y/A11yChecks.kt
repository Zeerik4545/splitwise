package com.example.splitwise.ui.a11y

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.LayoutDirection
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.main.AppShell
import org.junit.Rule
import org.junit.rules.ErrorCollector
import org.junit.runners.Parameterized

/** Device configurations every screen is checked under (PLAN §5: TalkBack, 200% font, RTL). */
enum class A11yMode { Default, LargeFont, Rtl }

@Composable
fun A11yConfigured(mode: A11yMode, content: @Composable () -> Unit) = when (mode) {
    A11yMode.Default -> content()
    A11yMode.LargeFont -> DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(2f), content)
    A11yMode.Rtl -> DeviceConfigurationOverride(DeviceConfigurationOverride.LayoutDirection(LayoutDirection.Rtl), content)
}

/** Bare verbs that don't say which object they act on; repeated row actions must name it (PLAN §6). */
private val GENERIC_LABELS = setOf(
    "delete", "remove", "more options", "settle", "settle up", "edit", "open", "accept", "decline",
    "cancel invite", "retry", "discard", "view", "details",
)

private const val MIN_TARGET_DP = 48f

/**
 * Runs every semantics-tree check on what is currently on screen and fails once with all findings:
 * - every clickable has a label (text or content description), none is a bare generic verb, and no
 *   two clickables share a label (repeated row actions must name their object);
 * - every fully visible clickable has a touch target of at least 48×48dp (Material's minimum
 *   interactive size padding counts, because it's part of [SemanticsNode.touchBoundsInRoot]);
 * - an icon inside a clickable doesn't repeat the clickable's text (decorative icons have no description);
 * - at least one heading, unless [requireHeading] is false;
 * - no signed amount ("+$15.00") is laid out right-to-left;
 * - no displayed text is ellipsized/clipped by its own layout, broken mid-word, or cut off by a
 *   non-scrolling container, unless the same text is also shown in full on screen.
 */
fun ComposeTestRule.assertA11y(
    screen: String,
    requireHeading: Boolean = true,
    allowDuplicateLabels: Set<String> = emptySet(),
) {
    waitForIdle()
    val failures = mutableListOf<String>()
    val dp = density.density
    // Under a dialog only its window is reachable, by TalkBack and touch alike: check that one.
    val modal = onAllNodes(isDialog()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
    val clickables = onAllNodes(if (modal) hasClickAction() and hasAnyAncestor(isDialog()) else hasClickAction())
        .fetchSemanticsNodes(atLeastOneRootRequired = false)

    clickables.forEach { node ->
        val label = node.label()
        when {
            label.isBlank() -> failures += "Unlabelled clickable at ${node.boundsInRoot}"
            label.trim().lowercase() in GENERIC_LABELS -> failures += "Generic label \"$label\" (name the object)"
        }
        val texts = node.texts()
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            .filter { desc -> texts.any { it.equals(desc, ignoreCase = true) } }
            .forEach { failures += "\"$it\" is read twice (icon description repeats the text)" }
        if (node.isFullyVisible()) {
            val touch = node.touchBoundsInRoot
            val w = touch.width / dp
            val h = touch.height / dp
            if (w < MIN_TARGET_DP - 0.5f || h < MIN_TARGET_DP - 0.5f) {
                failures += "Touch target \"$label\" is ${"%.0f".format(w)}x${"%.0f".format(h)}dp (< 48dp)"
            }
        }
    }
    clickables.groupBy { it.label() }
        .filter { (label, nodes) -> label.isNotBlank() && nodes.size > 1 && label !in allowDuplicateLabels }
        .forEach { (label, nodes) -> failures += "${nodes.size} clickables share the label \"$label\"" }

    if (requireHeading && onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .fetchSemanticsNodes(atLeastOneRootRequired = false).isEmpty()
    ) {
        failures += "No heading"
    }

    val textNodes = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
        .fetchSemanticsNodes(atLeastOneRootRequired = false)
    val problems = textNodes.associateWith { textProblem(it, dp) }
    // A shortened copy loses nothing when the same text is shown in full elsewhere (e.g. a top bar title).
    val shownInFull = problems.filterValues { it == null }.keys.map { it.plainText() }.toSet()
    problems.forEach { (node, problem) -> if (problem != null && node.plainText() !in shownInFull) failures += problem }

    if (failures.isNotEmpty()) {
        throw AssertionError("$screen: ${failures.size} accessibility problem(s)\n - " + failures.distinct().joinToString("\n - "))
    }
}

/** What TalkBack reads first: the content description, else the text. */
fun SemanticsNode.label(): String =
    config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")?.takeIf { it.isNotBlank() }
        ?: texts().joinToString(" ")

private fun SemanticsNode.texts(): List<String> =
    config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
        listOfNotNull(config.getOrNull(SemanticsProperties.EditableText)?.text)

private fun SemanticsNode.isFullyVisible(): Boolean =
    size.width > 0 && size.height > 0 &&
        boundsInRoot.width >= size.width - 1f && boundsInRoot.height >= size.height - 1f

private fun SemanticsNode.inScrollable(): Boolean {
    var p = parent
    while (p != null) {
        if (SemanticsActions.ScrollBy in p.config) return true
        p = p.parent
    }
    return false
}

private fun SemanticsNode.layout(): TextLayoutResult? {
    val results = mutableListOf<TextLayoutResult>()
    config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
    return results.firstOrNull()
}

private fun SemanticsNode.plainText(): String = config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString("") { it.text }

private fun textProblem(node: SemanticsNode, dp: Float): String? {
    val text = node.plainText()
    if (text.isBlank() || node.size.width == 0) return null
    val layout = node.layout() ?: return null
    // Not hasVisualOverflow: the semantics layout result doesn't carry the node's final size.
    val paragraph = layout.multiParagraph
    val ellipsized = (0 until layout.lineCount).any { layout.isLineEllipsized(it) }
    if (ellipsized || paragraph.didExceedMaxLines) return "Text \"$text\" is truncated"
    if (paragraph.height > node.size.height + dp) {
        return "Text \"$text\" is clipped (${"%.0f".format(paragraph.height / dp)}dp tall in ${"%.0f".format(node.size.height / dp)}dp)"
    }
    for (line in 0 until layout.lineCount - 1) {
        val end = layout.getLineEnd(line)
        // A break with no space or hyphen at it splits a word or an amount ("PKR4,500." / "00").
        // An email can't fit on one line at large sizes; wrapping it beats cutting it off.
        val token = if (end in 1 until text.length) {
            text.substring(text.lastIndexOf(' ', end - 1) + 1, text.indexOf(' ', end).let { if (it < 0) text.length else it })
        } else ""
        if (end in 1 until text.length && !text[end - 1].isWhitespace() && text[end - 1] !in "-/" && !text[end].isWhitespace() &&
            '@' !in token
        ) {
            return "Text \"$text\" breaks mid-word (${"%.0f".format(node.size.width / dp)}dp wide)"
        }
    }
    // In RTL a leading sign on an RTL-resolved paragraph is drawn after the number ("15.00$+").
    if (text.first() in "+-\u2212" && layout.getParagraphDirection(0) == ResolvedTextDirection.Rtl) {
        return "Signed amount \"$text\" is laid out right-to-left (sign shows after the number)"
    }
    if (!node.inScrollable() && !node.isFullyVisible()) return "Text \"$text\" is cut off by its container"
    return null
}

/**
 * Base for screen tours on the signed-in shell (in-memory sample repository), run once per [A11yMode].
 * Each [check] records its findings and the tour goes on; the test fails at the end with all of them.
 */
abstract class ShellA11yTest(protected val mode: A11yMode) {

    @get:Rule(order = 0) val errors = ErrorCollector()

    @get:Rule(order = 1) val rule: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity> =
        createAndroidComposeRule<ComponentActivity>()

    protected val repository = DefaultSplitwiseRepository()
    protected val viewModel = SplitwiseViewModel(repository)

    protected fun launch(content: @Composable () -> Unit = { AppShell(viewModel = viewModel) }) {
        rule.setContent { A11yConfigured(mode, content) }
        rule.waitForIdle()
    }

    /** The clickable labelled [text] (text or description), scrolled into view, even from an unrendered list row. */
    private fun clickable(text: String, substring: Boolean): SemanticsNodeInteraction {
        val matcher = (hasText(text, substring) or hasContentDescription(text, substring)) and hasClickAction()
        if (rule.onAllNodes(matcher).fetchSemanticsNodes().isEmpty()) {
            val lists = rule.onAllNodes(hasScrollToNodeAction())
            for (i in lists.fetchSemanticsNodes().indices) {
                if (runCatching { lists[i].performScrollToNode(matcher) }.isSuccess) break
            }
        }
        return rule.onAllNodes(matcher)[0].apply { runCatching { performScrollTo() } }
    }

    protected fun click(text: String, substring: Boolean = false) {
        // As TalkBack activates it: a row scrolled just into view can sit under the floating tab bar, where a touch
        // would land on the bar.
        clickable(text, substring).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    protected fun tab(label: String) = click(label)

    protected fun back() = click("Back")

    /** A primary action stays reachable: it scrolls into view and is displayed. */
    protected fun assertReachable(text: String, substring: Boolean = false) = collect {
        clickable(text, substring).assertIsDisplayed()
    }

    protected fun check(screen: String, requireHeading: Boolean = true, allowDuplicateLabels: Set<String> = emptySet()) = collect {
        rule.assertA11y("$screen [$mode]", requireHeading, allowDuplicateLabels)
    }

    private fun collect(block: () -> Unit) {
        runCatching(block).exceptionOrNull()?.let(errors::addError)
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun modes(): List<A11yMode> = A11yMode.entries
    }
}
