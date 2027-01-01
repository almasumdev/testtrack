package com.eazyverse.testtrack.ui

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.Language
import com.eazyverse.testtrack.domain.LanguageSetting
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import mkit.ui.PickerRow
import java.util.Locale

/**
 * The app's language: the phone's own first, with what that means now, then each by its own name with
 * the English one under it. The search finds either name, or the start of the code.
 *
 * The kit has this sheet too, but only inside its own, which draws no snacks and has another ground
 * in dark. The rows and the search are the kit's.
 */
@Composable
internal fun LanguageSheet(
    setting: LanguageSetting,
    onPick: (Language?) -> Unit,
    onDismiss: () -> Unit,
) {
    var typed by rememberSaveable { mutableStateOf("") }
    val words = typed.trim()
    val phone = tr(R.string.you_language_phone)
    val phoneShown = words.isEmpty() || phone.contains(words, ignoreCase = true)
    val found = setting.all.filter { it.found(words) }
    PickerListSheet(
        title = tr(R.string.you_language_title),
        onDismiss = onDismiss,
        search = sheetSearch(typed, { typed = it }, tr(R.string.you_language_search)),
        gap = 2.dp,
    ) { close ->
        if (phoneShown) {
            item(key = "phone") {
                PickerRow(
                    phone,
                    chosen = setting.chosen == null,
                    onClick = { close { onPick(null) } },
                    subtitle = setting.phone.name,
                )
            }
        }
        items(found, key = { it.tag }) { language ->
            PickerRow(
                language.name,
                chosen = language == setting.chosen,
                onClick = { close { onPick(language) } },
                subtitle = language.english.takeIf { it != language.name },
            )
        }
        if (!phoneShown && found.isEmpty()) item(key = "none") { NothingFound(tr(R.string.you_language_none, words)) }
    }
}

/** Its name in English, whatever language the app is in. */
private val Language.english: String get() = Locale.forLanguageTag(tag).getDisplayLanguage(Locale.ENGLISH)

/** [words] are in one of its names, or start its code. Everything is found by no words. */
internal fun Language.found(words: String): Boolean =
    words.isEmpty() ||
        name.contains(words, ignoreCase = true) ||
        english.contains(words, ignoreCase = true) ||
        tag.startsWith(words, ignoreCase = true)

private val English = Language("en", "English")

private val PreviewSetting =
    LanguageSetting(
        all = listOf(English, Language("ko", "한국어"), Language("vi", "Tiếng Việt"), Language("ar", "العربية")),
        chosen = null,
        phone = English,
    )

@Preview(name = "Languages, 360dp", widthDp = 360, showBackground = true)
@Composable
private fun LanguagePreview() {
    TestTrackTheme(darkTheme = false) { LanguageSheet(PreviewSetting, {}, {}) }
}

@Preview(name = "Languages, font 1.5", widthDp = 360, fontScale = 1.5f, showBackground = true)
@Composable
private fun LanguageLargePreview() {
    TestTrackTheme(darkTheme = false) { LanguageSheet(PreviewSetting, {}, {}) }
}

@Preview(name = "Languages, dark", widthDp = 360)
@Composable
private fun LanguageDarkPreview() {
    TestTrackTheme(darkTheme = true) { LanguageSheet(PreviewSetting.copy(chosen = English), {}, {}) }
}
