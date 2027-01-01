package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.Language
import com.eazyverse.testtrack.domain.LanguageSetting
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import mkit.ui.Kit
import mkit.ui.kitText
import mkit.ui.tap
import java.util.Locale

/**
 * The app's language: the phone's own first, with what that means now, then each by its own name with
 * the English one under it. The search finds either name, or the start of the code.
 *
 * The kit has this sheet too, but only inside its own, which draws no snacks and has another ground
 * in dark. The search is the kit's, and the rows look like its.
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
                LanguageRow(
                    AnnotatedString(phone),
                    setting.phone.ownName,
                    chosen = setting.chosen == null,
                ) { close { onPick(null) } }
            }
        }
        items(found, key = { it.tag }) { language ->
            LanguageRow(
                language.ownName,
                language.english.takeIf { it != language.name }?.let(::AnnotatedString),
                chosen = language == setting.chosen,
            ) { close { onPick(language) } }
        }
        if (!phoneShown && found.isEmpty()) item(key = "none") { NothingFound(tr(R.string.you_language_none, words)) }
    }
}

/**
 * A row with the look of the kit's PickerRow, which takes plain words only: a name here carries its own
 * language, so its letters have the right shapes and a screen reader says it in the right voice.
 */
@Composable
private fun LanguageRow(
    name: AnnotatedString,
    under: AnnotatedString?,
    chosen: Boolean,
    onClick: () -> Unit,
) {
    val type = Kit.type
    val weight = if (chosen) FontWeight.ExtraBold else FontWeight.Medium
    Row(
        Modifier
            .fillMaxWidth()
            .tap(RoundedCornerShape(13.dp), role = Role.RadioButton, onClick = onClick)
            .then(if (chosen) Modifier.background(Kit.colors.wash) else Modifier)
            .semantics { selected = chosen }
            .heightIn(min = 58.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = type.fit(type.title.copy(fontWeight = weight, lineHeight = 20.sp).kitText()), color = Kit.colors.ink)
            if (under != null) Text(under, style = type.fit(type.subtitle.copy(lineHeight = 17.sp).kitText()), color = Kit.colors.sub)
        }
        if (chosen) {
            Spacer(Modifier.width(12.dp))
            PickedMark(null)
        }
    }
}

/** Its name, said and drawn in its own language. */
private val Language.ownName: AnnotatedString
    get() = AnnotatedString(name, SpanStyle(localeList = LocaleList(tag)))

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
