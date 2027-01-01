package com.eazyverse.testtrack.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import com.eazyverse.testtrack.viewmodel.PrivateTest

/**
 * A list's order from when its page was entered. What still needs doing comes first, but only then: an
 * app opened while the page is up keeps its place, so no row moves under a finger or while somebody is
 * away testing. It is sorted again when the page is entered anew, or when [of] is given another key: a
 * new night, or an app that joined or left. Saved with the page, so it holds if Android drops the app
 * while another one is in front.
 */
internal class KeptOrder(
    private var key: String = "",
    private var ids: List<String> = emptyList(),
) {
    /** The ids in the order kept for [key], taken from [sorted] the first time that key is seen. */
    fun of(
        key: String,
        sorted: () -> List<String>,
    ): List<String> {
        if (key != this.key) {
            this.key = key
            ids = sorted()
        }
        return ids
    }

    companion object {
        val Saver = listSaver<KeptOrder, String>(save = { listOf(it.key) + it.ids }, restore = { KeptOrder(it.first(), it.drop(1)) })
    }
}

@Composable
internal fun rememberKeptOrder(): KeptOrder = rememberSaveable(saver = KeptOrder.Saver) { KeptOrder() }

/** This list in [order]; one the order does not know comes after the rest. */
internal fun <T> List<T>.inOrder(
    order: List<String>,
    id: (T) -> String,
): List<T> {
    if (order.isEmpty()) return this
    val places = order.withIndex().associate { (place, it) -> it to place }
    return sortedBy { places[id(it)] ?: Int.MAX_VALUE }
}

/** The ids of a crew's apps in the order its Run page shows them, as [kept] has it for tonight. */
internal fun runOrder(
    kept: KeptOrder,
    crew: Crew,
): List<String> {
    // Who is in tonight, in the crew's name: an app put aside as left is one that left.
    val inRun = (crew.apps + crew.optional).map { it.id }.distinct().sorted()
    return kept.of("${crew.id} ${crew.day} $inRun") { crewRunAppEntries(crew) { true }.map { it.app.id } }
}

/** The ids of the reader's private tests, as [kept] has them: until a night turns, one starts or one ends. */
internal fun privateTestOrder(
    kept: KeptOrder,
    tests: List<PrivateTest>,
): List<String> = kept.of(tests.map { "${it.id} ${it.day} ${it.state}" }.sorted().toString()) { tests.sortedBy { it.place }.map { it.id } }
