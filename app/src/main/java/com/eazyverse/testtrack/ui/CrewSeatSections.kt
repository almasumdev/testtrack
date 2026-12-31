package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.GroupAddresses
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * The seat page's own sections: the testers group (its address, the how-to and the check), and the
 * two boxes only the app's owner can confirm, which stand right above the submit button.
 */

/** Which of the two boxes, for the one callout open at a time. */
private enum class SeatBox { COUNTRIES, DEVICES }

/**
 * The two boxes every member's install depends on. Each has an info button whose callout says what
 * goes wrong and where to fix it; one callout is open at a time.
 */
@Composable
internal fun CrewSeatBoxes(
    boxes: SeatBoxes,
    onChange: (SeatBoxes) -> Unit,
    modifier: Modifier = Modifier,
) {
    var info by remember { mutableStateOf<SeatBox?>(null) }
    Column(modifier.fillMaxWidth()) {
        BoxRow(
            SeatBoxCopy.COUNTRIES,
            boxes.countries,
            SeatBoxCopy.COUNTRIES_WHY,
            SeatBoxCopy.COUNTRIES_HOW,
            open = info == SeatBox.COUNTRIES,
            onInfo = { info = if (it) SeatBox.COUNTRIES else null },
        ) { onChange(boxes.copy(countries = it)) }
        BoxRow(
            SeatBoxCopy.DEVICES,
            boxes.devices,
            SeatBoxCopy.DEVICES_WHY,
            SeatBoxCopy.DEVICES_HOW,
            open = info == SeatBox.DEVICES,
            onInfo = { info = if (it) SeatBox.DEVICES else null },
        ) { onChange(boxes.copy(devices = it)) }
    }
}

@Composable
private fun BoxRow(
    label: String,
    on: Boolean,
    why: String,
    how: Int,
    open: Boolean,
    onInfo: (Boolean) -> Unit,
    onChange: (Boolean) -> Unit,
) {
    val t = Tt.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        // Only the box is tapped: a 48dp target centred on it, spilling into the gutter, with a round ripple.
        // The label is its description, so the text itself is left out of what a screen reader reads.
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .requiredSize(48.dp)
                    .semantics { contentDescription = label }
                    .toggleable(
                        value = on,
                        interactionSource = null,
                        indication = ripple(bounded = false, radius = 20.dp),
                        role = Role.Checkbox,
                        onValueChange = onChange,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val shape = RoundedCornerShape(6.dp)
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(shape)
                        .then(if (on) Modifier.background(t.accent) else Modifier.border(1.5.dp, t.glassBorderStrong, shape)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (on) Icon(Lucide.Check, null, Modifier.size(14.dp), tint = t.onAccent)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            Modifier.weight(1f, fill = false).clearAndSetSemantics {},
            style = TextStyles.RowValue,
            color = t.text,
        )
        // The callout is anchored to this slot: its 20dp icon sits 10dp inside the 40dp square.
        InfoDot(
            label,
            t.text4,
            Modifier.offset(x = (-6).dp),
            glyph = 20.dp,
            open = open,
            onOpen = onInfo,
            iconInset = 10.dp,
            look = InfoDotLook.ACCENT,
            round = 30.dp,
            slot = 40.dp,
            spacing = 6.dp,
        ) {
            Text(why, style = BodyLine, color = t.warn)
            Text(strong(how), style = BodyLine, color = t.text2)
        }
    }
}

private val SmallLine
    @Composable get() = TextStyles.QuietLine

private val BodyLine
    @Composable get() = TextStyles.SmallBody

private val AddressStyle = tileStyle(15f, 18f, FontWeight.SemiBold)
private val AddressLabelStyle = TextStyles.DeveloperStyle

/** The largest size that keeps the address on one line, and past the smallest a second line. */
private object AddressSize : TextAutoSize {
    private const val LEAST = 12.5f
    private const val STEP = 0.5f

    override fun TextAutoSizeLayoutScope.getFontSize(
        constraints: Constraints,
        text: AnnotatedString,
    ): TextUnit {
        var size = AddressStyle.fontSize.value
        while (size > LEAST && performLayout(constraints, text, size.sp).lineCount > 1) size -= STEP
        return size.sp
    }

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = LEAST.hashCode()
}

/**
 * The address of [group], shrinking a little to stay on one line and then taking a second, over what
 * it is, with copy at the end. The whole row copies it. With [info] the label carries an (i) that says
 * more. While the server has not named the address the line says so, and a tap asks again.
 */
@Composable
internal fun SeatAddressRow(
    info: String? = null,
    group: String = GroupAddresses.current,
) {
    val t = Tt.colors
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val address = GroupAddresses.emailOf(group)
    val missing = address.isEmpty()
    var copied by remember(address) { mutableStateOf(false) }
    LaunchedEffect(Unit) { GroupAddresses.refresh() }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_500)
            copied = false
        }
    }
    val copy: () -> Unit = {
        if (missing) {
            scope.launch { GroupAddresses.refresh(force = true) }
        } else {
            clipboard.setText(AnnotatedString(address))
            copied = true
        }
    }
    val waiting = tr(if (GroupAddresses.asking) R.string.sys_group_status_checking else R.string.common_try_again)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClickLabel = if (missing) waiting else tr(R.string.seat_group_copy_action)) { copy() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(
                if (missing) waiting else address.isolated(),
                style = AddressStyle.copy(color = t.accentInk),
                autoSize = AddressSize,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tr(R.string.seat_group_address),
                    Modifier.weight(1f, fill = false),
                    style = AddressLabelStyle,
                    color = t.text3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (info != null) {
                    InfoDot(tr(R.string.seat_group_address), t.text3, Modifier.padding(start = 2.dp)) { CalloutLine(AnnotatedString(info)) }
                }
            }
        }
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = { copy() }, modifier = Modifier.size(40.dp)) {
            Icon(
                if (missing) {
                    Lucide.RefreshCw
                } else if (copied) {
                    Lucide.Check
                } else {
                    Lucide.Copy
                },
                if (missing) waiting else tr(if (copied) R.string.seat_copied else R.string.seat_group_copy),
                Modifier.size(18.dp),
                tint = if (copied) t.ok else t.accentInk,
            )
        }
    }
}

/** Before you submit: the two boxes only the app's owner can confirm, and the server's words if it refused for them. */
@Composable
internal fun CrewSeatConfirm(
    boxes: SeatBoxes,
    boxesMessage: String?,
    onBoxes: (SeatBoxes) -> Unit,
) {
    val t = Tt.colors
    SectionHeading(tr(R.string.seat_confirm_heading), bottom = 8.dp, oneLine = true)
    Text(
        tr(R.string.seat_confirm_line),
        style = BodyLine,
        color = t.text2,
    )
    Spacer(Modifier.height(8.dp))
    CrewSeatBoxes(boxes, onBoxes)
    boxesMessage?.let {
        IconLine(Lucide.TriangleAlert, t.warn, AnnotatedString(it), SmallLine, t.warn, Modifier.padding(top = 8.dp))
    }
}

/**
 * The bar under a step: the Feed's Post bar, inline, in the sheet's own colour. Quiet while it is
 * not yet allowed, and busy while Play is being asked.
 */
@Composable
internal fun SeatBar(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    val t = Tt.colors
    val ink = if (enabled || busy) t.tabSelected else t.text4
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .tileFrame(onClick = if (enabled && !busy) onClick else null, fill = Tt.colors.glass)
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = ink)
            } else {
                Icon(icon, null, Modifier.size(20.dp), tint = ink)
            }
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = ink)
        }
    }
}
