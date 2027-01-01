package com.eazyverse.testtrack.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import kotlinx.coroutines.awaitCancellation

/**
 * An outlined field whose label sits inside while it is empty and moves up into a notch in the top
 * border once it has focus or a value. 48dp tall rather than OutlinedTextField's 56, which is why it
 * is built on [BasicTextField] and the outlined decoration instead of OutlinedTextField and its floor.
 *
 * Under the box, only when there is something to say: the error at the start, and "used/max" at the
 * end for a field with a [maxLength]. The cap is the caller's to enforce. [isError] draws the red
 * line without a message, where the page says what is wrong elsewhere.
 *
 * A [trailing] action, such as an X that removes the field, sits in the box's top end corner and
 * the text keeps clear of it. A field that is not [enabled] takes no typing and is drawn faded.
 *
 * With [onTap] it is a picker's box rather than a field: nothing to type, the label always up in
 * its notch, the value on one line cut short with an ellipsis (or the [placeholder] in the hint's
 * ink), and a tap anywhere on it runs [onTap]. [active] draws it focused, for while its list is open.
 * See [DropdownField].
 */
@Composable
internal fun OutlinedField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    error: String? = null,
    singleLine: Boolean = true,
    /** Only for a multi-line box: it starts this tall, grows to [maxLines], then scrolls inside. */
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    /** Hidden behind dots, with an eye to show it. */
    password: Boolean = false,
    /** One line ends on Done. A box for more has Enter there, and Enter makes a new line. */
    imeAction: ImeAction = if (singleLine) ImeAction.Done else ImeAction.Default,
    keyboardType: KeyboardType = KeyboardType.Text,
    maxLength: Int? = null,
    enabled: Boolean = true,
    /** A 36dp action in the top end corner of the box. */
    trailing: (@Composable () -> Unit)? = null,
    /** An 18dp mark at the start of the box, such as a mail for an address. */
    leadingIcon: ImageVector? = null,
    /** A plain line under the box where an error would go, such as how many characters there are. */
    hint: String? = null,
    /** The hint's ink; text3 when not given. */
    hintTone: Color? = null,
    isError: Boolean = error != null,
    /**
     * What the keyboard's own key does. Search, Go and Send mean nothing without it; Done puts the
     * keyboard away and then runs it if given; Next moves to the field below unless it is given.
     */
    onImeAction: (() -> Unit)? = null,
    /**
     * For a box that grows inside a page that scrolls: run after a change that leaves the caret at
     * the very end of the text, so the page can scroll that end into view. Not run for an edit in
     * the middle.
     */
    onEndEdit: (() -> Unit)? = null,
    onTap: (() -> Unit)? = null,
    active: Boolean = false,
) {
    val t = Tt.colors
    val focus = LocalFocusManager.current
    val dismissKeyboard = rememberDismissKeyboard()
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val picker = onTap != null
    // A picker's box is never focused itself; it is drawn so while its list is open.
    if (picker) {
        LaunchedEffect(active) {
            if (active) {
                val focus = FocusInteraction.Focus()
                interaction.emit(focus)
                try {
                    awaitCancellation()
                } finally {
                    interaction.tryEmit(FocusInteraction.Unfocus(focus))
                }
            }
        }
    }
    var shown by rememberSaveable { mutableStateOf(false) }
    val finish = {
        dismissKeyboard()
        onImeAction?.invoke()
        Unit
    }
    val transformation =
        if (password && !shown) PasswordVisualTransformation() else VisualTransformation.None
    val colors =
        OutlinedTextFieldDefaults.colors(
            focusedTextColor = t.text,
            unfocusedTextColor = t.text,
            errorTextColor = t.text,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            errorContainerColor = Color.Transparent,
            cursorColor = t.primary,
            errorCursorColor = t.primary,
            focusedBorderColor = t.primary,
            unfocusedBorderColor = t.glassBorderStrong,
            errorBorderColor = t.bad,
            focusedLabelColor = t.accentInk,
            unfocusedLabelColor = t.text3,
            errorLabelColor = t.bad,
            focusedPlaceholderColor = t.text4,
            unfocusedPlaceholderColor = t.text4,
            errorPlaceholderColor = t.text4,
            focusedTrailingIconColor = t.text4,
            unfocusedTrailingIconColor = t.text4,
            errorTrailingIconColor = t.text4,
        )
    // The decoration grows the label from bodySmall (in the notch) to bodyLarge (inside the box), so
    // those two are what set its sizes here: 12/16 SemiBold up, 15/20 down. No tracking, as the
    // design's text has none; the theme's body styles carry Material's.
    val typography = MaterialTheme.typography
    val fieldTypography =
        typography.copy(
            bodyLarge =
                typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 0.sp,
                ),
            bodySmall =
                typography.bodySmall.copy(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.sp,
                ),
        )
    val labelDown = !picker && !focused && value.isEmpty()
    // The text with its caret, so an edit at the very end can be told from one in the middle.
    var editingValue by remember { mutableStateOf(TextFieldValue(value)) }
    val displayedValue =
        if (editingValue.text == value) {
            editingValue
        } else {
            editingValue.copy(text = value, selection = TextRange(value.length), composition = null)
        }
    Column(modifier.fillMaxWidth().then(if (enabled) Modifier else Faded)) {
        BasicTextField(
            // A picker draws its value itself, cut short, so the field under it holds nothing.
            value = if (picker) TextFieldValue("") else displayedValue,
            onValueChange = { next ->
                val changed = next.text != displayedValue.text
                editingValue = next
                if (changed) {
                    onValueChange(next.text)
                    if (focused && next.selection.collapsed && next.selection.end == next.text.length) {
                        onEndEdit?.invoke()
                    }
                }
            },
            enabled = enabled,
            readOnly = picker,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .then(if (picker) Modifier.focusProperties { canFocus = false } else Modifier),
            textStyle =
                typography.bodyLarge
                    .copy(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.sp,
                        color = t.text,
                    ).let { if (password || keyboardType in LatinKeys) it.asWritten() else it.typed() },
            cursorBrush = SolidColor(t.primary),
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            visualTransformation = transformation,
            interactionSource = interaction,
            keyboardOptions =
                KeyboardOptions(
                    capitalization = capitalization,
                    keyboardType = if (password) KeyboardType.Password else keyboardType,
                    imeAction = imeAction,
                ),
            keyboardActions =
                KeyboardActions(
                    onDone = { finish() },
                    onSearch = { finish() },
                    onGo = { finish() },
                    onSend = { finish() },
                    onNext = { onImeAction?.invoke() ?: focus.moveFocus(FocusDirection.Down) },
                ),
            decorationBox = { inner ->
                // The field's own width and least height reach the outline, which otherwise shrinks
                // to its label and leaves a box a third of the page wide.
                Box(propagateMinConstraints = true) {
                    MaterialTheme(typography = fieldTypography) {
                        OutlinedTextFieldDefaults.DecorationBox(
                            // A picker's label stays up in its notch even with nothing picked, which
                            // the decoration does for any value that is not empty.
                            value = if (picker) value.ifEmpty { " " } else value,
                            innerTextField =
                                if (picker) {
                                    { PickerValue(value, placeholder, inner) }
                                } else {
                                    inner
                                },
                            enabled = true,
                            singleLine = singleLine,
                            visualTransformation = transformation,
                            interactionSource = interaction,
                            isError = isError,
                            // Down in the box it is the faintest ink, the hint; up in the notch the label's.
                            label = {
                                Text(
                                    label,
                                    color =
                                        when {
                                            isError -> t.bad
                                            labelDown -> t.text4
                                            focused -> t.accentInk
                                            else -> t.text3
                                        },
                                )
                            },
                            placeholder = placeholder?.takeIf { !picker }?.let { { Text(it, color = t.text4) } },
                            leadingIcon =
                                leadingIcon?.let {
                                    {
                                        Icon(
                                            it,
                                            null,
                                            Modifier.size(18.dp),
                                            tint = if (isError) t.bad else t.text3,
                                        )
                                    }
                                },
                            trailingIcon =
                                if (password) {
                                    {
                                        IconButton(
                                            onClick = { shown = !shown },
                                            modifier = Modifier.minimumInteractiveComponentSize().size(40.dp),
                                        ) {
                                            Icon(
                                                if (shown) Lucide.EyeOff else Lucide.Eye,
                                                contentDescription =
                                                    tr(if (shown) R.string.you_password_hide else R.string.you_password_show),
                                                modifier = Modifier.size(20.dp),
                                                tint = t.text4,
                                            )
                                        }
                                    }
                                } else {
                                    null
                                },
                            colors = colors,
                            contentPadding =
                                OutlinedTextFieldDefaults.contentPadding(
                                    // The design's 14 inside a 1dp line, and 13 above and below,
                                    // where the text sits as drawn; three lines make the 86dp box.
                                    start = 15.dp,
                                    end =
                                        when {
                                            trailing != null -> TrailingRoom
                                            password -> 4.dp
                                            else -> 15.dp
                                        },
                                    top = 13.dp,
                                    bottom = 13.dp,
                                ),
                            container = {
                                OutlinedTextFieldDefaults.Container(
                                    enabled = true,
                                    isError = isError,
                                    interactionSource = interaction,
                                    colors = colors,
                                    shape = RoundedCornerShape(10.dp),
                                    focusedBorderThickness = 2.dp,
                                    unfocusedBorderThickness = 1.dp,
                                )
                            },
                        )
                    }
                    if (trailing != null) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                // The box hands its width down; this keeps the action its own 36dp.
                                .wrapContentSize(Alignment.TopEnd)
                                .padding(top = 7.dp, end = 5.dp)
                                .size(36.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            trailing()
                        }
                    }
                    if (onTap != null) {
                        // Over everything, the trailing mark too: the whole box is the one target.
                        Box(
                            Modifier
                                .matchParentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = enabled, role = Role.DropdownList, onClickLabel = label, onClick = onTap),
                        )
                    }
                }
            },
        )
        if (error != null || maxLength != null || hint != null) {
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                if (error != null) {
                    IconLine(
                        Lucide.CircleAlert,
                        t.bad,
                        AnnotatedString(error),
                        typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.sp,
                        ),
                        t.bad,
                        Modifier.weight(1f),
                        iconSize = 13.dp,
                    )
                } else if (hint != null) {
                    Text(
                        hint,
                        Modifier.weight(1f),
                        style = typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 14.sp, letterSpacing = 0.sp),
                        fontWeight = if (hintTone != null) FontWeight.SemiBold else FontWeight.Normal,
                        color = hintTone ?: t.text3,
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (maxLength != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${value.length}/$maxLength",
                        style = typography.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 14.sp, letterSpacing = 0.sp),
                        color = t.text4,
                    )
                }
            }
        }
    }
}

/** A picker's value on one line, cut short, or its placeholder in the hint's ink. */
@Composable
private fun PickerValue(
    value: String,
    placeholder: String?,
    inner: @Composable () -> Unit,
) {
    val t = Tt.colors
    Box(contentAlignment = Alignment.CenterStart) {
        inner()
        Text(
            value.ifEmpty { placeholder.orEmpty() },
            color = if (value.isEmpty()) t.text4 else t.text,
            fontWeight = if (value.isEmpty()) FontWeight.Normal else FontWeight.Medium,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** What a [trailing] action keeps clear at the box's end: its 36dp, 5dp to the edge and 0 to the text. */
private val TrailingRoom = 41.dp

/** What these keyboards type reads left to right in every language. */
private val LatinKeys = setOf(KeyboardType.Email, KeyboardType.Uri, KeyboardType.Password)

/** How faded a field is while it takes no typing, as the page's other controls are. */
internal const val DISABLED_ALPHA = 0.45f

/** Fades a field without `alpha`'s clip, which cuts the top off the label sitting on its line. */
private val Faded =
    Modifier.graphicsLayer {
        alpha = DISABLED_ALPHA
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
