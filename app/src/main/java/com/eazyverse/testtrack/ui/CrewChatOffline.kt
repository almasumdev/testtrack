package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.WifiOff
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt

/*
 * Two small things over the thread. The offline strip sits under the page bar while reads fail:
 * what shows is the saved chat, and anything written waits in the queue. The jump pill sits just
 * over the composer while the reader is scrolled up and others wrote since, and takes them to the
 * newest message.
 */

/** The line under the bar while the chat is offline: it stays until reads work again. */
@Composable
internal fun OfflineStrip(modifier: Modifier = Modifier) {
    val t = Tt.colors
    Row(
        modifier.fillMaxWidth().height(28.dp).background(t.glass2),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.WifiOff, null, Modifier.size(14.dp), tint = t.warn)
        Text(
            tr(R.string.chat_offline),
            Modifier.padding(start = 7.dp),
            style = chatStyle(12.5f, 17f),
            fontWeight = FontWeight.Medium,
            color = t.text2,
        )
    }
}

/** "N new" with a down arrow: a tap goes to the newest message. */
@Composable
internal fun JumpPill(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = Tt.colors
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier
            .shadow(4.dp, shape)
            .clip(shape)
            .background(t.primary)
            .clickable(onClickLabel = tr(R.string.chat_go_newest), onClick = onClick)
            .height(36.dp)
            .padding(start = 12.dp, end = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.ArrowDown, null, Modifier.size(17.dp), tint = t.onPrimary)
        Text(
            trn(R.plurals.chat_new_count, count),
            Modifier.padding(start = 6.dp),
            style = chatStyle(14f, 19f),
            fontWeight = FontWeight.Bold,
            color = t.onPrimary,
        )
    }
}
