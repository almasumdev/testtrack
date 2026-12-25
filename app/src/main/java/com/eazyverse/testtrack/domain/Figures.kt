package com.eazyverse.testtrack.domain

import java.text.NumberFormat
import java.util.Locale

/** A digit of any script. */
private val DIGIT = Regex("\\p{Nd}")

/** A whole number with the phone's thousands separators, e.g. 12,450 or 12.450, always in the digits 0-9. */
fun grouped(
    n: Int,
    locale: Locale = Locale.getDefault(),
): String =
    NumberFormat
        .getIntegerInstance(locale)
        .format(n)
        .replace(DIGIT) { Character.digit(it.value.codePointAt(0), 10).toString() }
