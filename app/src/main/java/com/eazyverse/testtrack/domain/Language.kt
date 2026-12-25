package com.eazyverse.testtrack.domain

/** A language the app speaks: its [tag], such as "ko", and its [name] in itself, "한국어". */
data class Language(
    val tag: String,
    val name: String,
)

/** The Language setting: every language there is, the one [chosen] and the one the phone's settings give. */
data class LanguageSetting(
    val all: List<Language>,
    /** Null while the app follows the phone. */
    val chosen: Language?,
    /** What following the phone means now. */
    val phone: Language,
)
