package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr

/** The full rules, on the site. */
private const val RULES_URL = "https://eazyverse.com/apps/testtrack/rules"

private val RuleLines =
    listOf(
        R.string.chat_rules_kind,
        R.string.chat_rules_testing,
        R.string.chat_rules_content,
        R.string.chat_rules_private,
        R.string.chat_rules_report,
    )

/**
 * The chat rules, asked once before a member's first message. "I agree" sends what was waiting;
 * "Not now" (or backing out) sends nothing.
 */
@Composable
internal fun ChatRulesDialog(
    onAgree: () -> Unit,
    onNotNow: () -> Unit,
) {
    val context = LocalContext.current
    Ask(
        title = tr(R.string.chat_rules_title),
        note = tr(R.string.chat_rules_note),
        confirm = tr(R.string.chat_rules_agree),
        onConfirm = onAgree,
        dismiss = tr(R.string.chat_rules_not_now),
        onDismiss = onNotNow,
    ) {
        DialogSteps(RuleLines.map { AnnotatedString(tr(it)) })
        Spacer(Modifier.height(4.dp))
        // The link's padding goes out into the dialog's margin, so its words line up with the steps.
        InlineAction(tr(R.string.chat_rules_full), Modifier.offset(x = (-8).dp)) { openUrl(context, RULES_URL) }
    }
}
