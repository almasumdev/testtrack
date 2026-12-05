package com.eazyverse.testtrack.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Counts crew loads as they start. Unlike a flag that is on while a load runs, a load begun while
 * another is still running changes it too, so whatever reads it per load never misses one.
 */
class CrewLoadStarts {
    var count by mutableIntStateOf(0)
        private set

    fun next() {
        count++
    }
}
