package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.Language
import com.eazyverse.testtrack.domain.LanguageSetting
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt

/** The app's language: the phone's own first, with what that means now, then each in its own script. */
@Composable
internal fun LanguageSheet(
    setting: LanguageSetting,
    onPick: (Language?) -> Unit,
    onDismiss: () -> Unit,
) {
    PickerSheet(title = tr(R.string.you_language_title), onDismiss = onDismiss, skipHalf = true) { close ->
        LanguageList(setting, onPick = { close { onPick(it) } })
    }
}

@Composable
private fun LanguageList(
    setting: LanguageSetting,
    onPick: (Language?) -> Unit,
) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LanguageTile(tr(R.string.you_language_phone), chosen = setting.chosen == null, now = setting.phone) { onPick(null) }
        setting.all.forEach { language ->
            LanguageTile(language.name, chosen = language == setting.chosen, tag = language.tag) { onPick(language) }
        }
    }
}

/** One choice, marked as every picker marks its own: the soft wash, a bolder name and the check. */
@Composable
private fun LanguageTile(
    name: String,
    chosen: Boolean,
    /** The language [name] is written in, for its letters and for TalkBack's voice; null for the app's. */
    tag: String? = null,
    /** The second line: the language the first choice gives now. */
    now: Language? = null,
    onClick: () -> Unit,
) {
    val t = Tt.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .choiceTile(chosen, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                name,
                // Every script here has room on this line, whatever language the app is in.
                style = TextStyles.SettingTitle.copy(lineHeight = 21.sp, localeList = tag?.let { LocaleList(it) }),
                fontWeight = if (chosen) FontWeight.Bold else FontWeight.SemiBold,
                color = if (chosen) t.tabSelected else t.text,
            )
            if (now != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    now.name,
                    style = TextStyles.SettingLine.copy(lineHeight = 18.sp, localeList = LocaleList(now.tag)),
                    color = t.text3,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        // The check's room is kept on every tile, so nothing shifts when one is chosen.
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (chosen) Icon(Lucide.Check, null, Modifier.size(18.dp), tint = t.tabSelected)
        }
    }
}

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
    TestTrackTheme(darkTheme = false) { LanguageList(PreviewSetting) {} }
}

@Preview(name = "Languages, font 1.5", widthDp = 360, fontScale = 1.5f, showBackground = true)
@Composable
private fun LanguageLargePreview() {
    TestTrackTheme(darkTheme = false) { LanguageList(PreviewSetting) {} }
}

@Preview(name = "Languages, dark", widthDp = 360)
@Composable
private fun LanguageDarkPreview() {
    TestTrackTheme(darkTheme = true) { LanguageList(PreviewSetting.copy(chosen = English)) {} }
}
