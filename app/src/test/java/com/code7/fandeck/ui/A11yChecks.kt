package com.code7.fandeck.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import java.io.File

/**
 * Accessibility checks shared by the T18 screen tests: every control has a name and a 48dp touch
 * target, and the order TalkBack walks a screen in.
 */
object A11yChecks {
    /** One stop of a TalkBack walk: what is read, and where on screen (dp) the node is. */
    data class Stop(
        val text: String,
        val actionable: Boolean,
        val widthDp: Float,
        val heightDp: Float,
        val named: Boolean,
    )

    /**
     * The stops TalkBack makes, in order: a depth-first walk of the merged semantics tree, siblings
     * by traversal index and then top to bottom, left to right (Compose's own order for a screen
     * without traversal groups). Nodes hidden from accessibility, and their children, are skipped.
     */
    fun SemanticsNodeInteractionsProvider.talkBackWalk(): List<Stop> {
        val root = onRoot().fetchSemanticsNode()
        val density = root.layoutInfo.density.density
        val stops = mutableListOf<Stop>()

        fun visit(node: SemanticsNode) {
            val config = node.config
            if (config.contains(SemanticsProperties.HideFromAccessibility) ||
                config.contains(SemanticsProperties.InvisibleToUser)
            ) {
                return
            }
            describe(node)?.let { (text, named) ->
                // Scrolled out of view: no size. touchBoundsInRoot alone can keep a strip of a row
                // that is fully above a scroll viewport (the rail opened on an early year, task 417).
                val touch = if (node.boundsInRoot.isEmpty) Rect.Zero else node.touchBoundsInRoot
                stops += Stop(text, isActionable(node), touch.width / density, touch.height / density, named)
            }
            node.children
                .groupBy { it.config.getOrNull(SemanticsProperties.TraversalIndex) ?: 0f }
                .toSortedMap()
                .values
                .flatMap(::inRows)
                .forEach(::visit)
        }
        visit(root)
        return stops
    }

    /**
     * Every stop that can be acted on (tap, hold, toggle) has a name and a touch target of at
     * least [min] each way, and nothing is read with no text at all.
     */
    fun SemanticsNodeInteractionsProvider.assertNamedTargets(min: Dp = 48.dp): List<Stop> {
        val walk = talkBackWalk()
        // A stop scrolled out of view has no size; TalkBack scrolls it in before it is used.
        val small =
            walk.filter {
                it.actionable && it.widthDp * it.heightDp > 0f &&
                    (it.widthDp < min.value - EPSILON || it.heightDp < min.value - EPSILON)
            }
        assertTrue("Touch targets under ${min.value}dp: $small", small.isEmpty())
        val unnamed = walk.filter { it.actionable && !it.named }
        assertTrue("Controls with no name: $unnamed", unnamed.isEmpty())
        return walk
    }

    /** [expected] are read in this order (other stops may come between them). */
    fun List<Stop>.assertReadsInOrder(vararg expected: String) {
        var at = 0
        for (stop in this) {
            if (at < expected.size && stop.text.contains(expected[at])) at++
        }
        assertTrue(
            "Expected ${expected.toList()} in order; got ${map { it.text }}",
            at == expected.size,
        )
    }

    /** Writes the walk to `build/a11y/[name].txt`, for the PR's TalkBack checklist. */
    fun List<Stop>.record(name: String): List<Stop> {
        val dir = File("build/a11y").apply { mkdirs() }
        File(dir, "$name.txt").writeText(
            joinToString("\n") { stop ->
                val size = if (stop.actionable) "  (${stop.widthDp.toInt()}x${stop.heightDp.toInt()}dp)" else ""
                "${stop.text}$size"
            },
        )
        return this
    }

    private const val EPSILON = 0.5f

    /**
     * Top to bottom in rows, left to right in a row, as Compose orders siblings for TalkBack: a
     * node joins the row above while it overlaps that row vertically.
     */
    private fun inRows(nodes: List<SemanticsNode>): List<SemanticsNode> {
        // Nodes scrolled out of view have no bounds: they keep their place in the list, after the rest.
        val (shown, hidden) = nodes.partition { it.boundsInRoot.width * it.boundsInRoot.height > 0f }
        val rows = mutableListOf<MutableList<SemanticsNode>>()
        var rowBottom = Float.NEGATIVE_INFINITY
        for (node in shown.sortedBy { it.boundsInRoot.top }) {
            val bounds = node.boundsInRoot
            if (rows.isNotEmpty() && bounds.top < rowBottom) {
                rows.last() += node
                rowBottom = maxOf(rowBottom, bounds.bottom)
            } else {
                rows += mutableListOf(node)
                rowBottom = bounds.bottom
            }
        }
        return rows.flatMap { row -> row.sortedBy { it.boundsInRoot.left } } + hidden
    }

    private fun isActionable(node: SemanticsNode): Boolean =
        node.config.contains(SemanticsActions.OnClick) || node.config.contains(SemanticsActions.OnLongClick)

    /** What TalkBack says for [node] and whether that names it, or null when it does not stop there. */
    private fun describe(node: SemanticsNode): Pair<String, Boolean>? {
        val config = node.config
        val words = words(node)
        if (words.isEmpty() && !isActionable(node)) return null
        val actions = actions(node)
        val role = config.getOrNull(SemanticsProperties.Role)?.let { "[$it] " }.orEmpty()
        val acts = if (actions.isEmpty()) "" else " {${actions.joinToString("; ")}}"
        val named = words.isNotEmpty() || config.getOrNull(SemanticsActions.OnClick)?.label != null
        return "$role${words.joinToString(", ")}$acts" to named
    }

    /** The node's pane title, description, text and state, in the order TalkBack gives them. */
    private fun words(node: SemanticsNode): List<String> {
        val config = node.config
        return buildList {
            config.getOrNull(SemanticsProperties.PaneTitle)?.let { add("pane: $it") }
            config.getOrNull(SemanticsProperties.ContentDescription)?.let { addAll(it) }
            config.getOrNull(SemanticsProperties.EditableText)?.let { add(it.text) }
            config.getOrNull(SemanticsProperties.Text)?.let { texts -> addAll(texts.map { it.text }) }
            config.getOrNull(SemanticsProperties.StateDescription)?.let { add(it) }
            config.getOrNull(SemanticsProperties.ToggleableState)?.let { add(it.name.lowercase()) }
            if (config.contains(SemanticsProperties.Heading)) add("heading")
        }.filter { it.isNotBlank() }
    }

    /** The labels of what can be done on the node: tap, hold and custom actions. */
    private fun actions(node: SemanticsNode): List<String> {
        val config = node.config
        return buildList {
            config.getOrNull(SemanticsActions.OnClick)?.label?.let { add("tap: $it") }
            config.getOrNull(SemanticsActions.OnLongClick)?.label?.let { add("hold: $it") }
            config.getOrNull(SemanticsActions.CustomActions)?.forEach { add("action: ${it.label}") }
        }
    }
}
