package com.eazyverse.testtrack.ui

/** The crew channels these crews' events arrive on. */
internal fun List<Crew>.channelIds(): Set<String> = map { "crew:${it.id}" }.toSet()

/**
 * The channels of every crew this account is in, for the shell to keep joined on every tab.
 *
 * Reads Compose state, so a composable that calls it follows the list as it changes.
 */
internal val CrewViewModel.channelSet: Set<String> get() = crews.channelIds()

/** Every app package named on these crews' seats and rows, for warming the installed-app cache. */
internal fun List<Crew>.packageNames(): Set<String> =
    flatMap { crew ->
        crew.seats.map { it.packageName } +
            (crew.apps + crew.optional + crew.left).map { it.packageName }
    }.filter { it.isNotBlank() }.toSet()
