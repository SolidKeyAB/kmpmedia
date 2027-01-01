package com.solidkey.painpoints.control

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.solidkey.painpoints.ai.LocalOGColorRoles

/**
 * A **hand-inked text field**: the standard `BasicTextField` editing (keyboard, IME actions, selection,
 * cursor, accessibility) inside an inked [OGBalloonSpec] frame, with the whole look supplied as an
 * [OGTextFieldSpec] that a designer or a model can author as JSON ([OGTextFields]).
 *
 * Every colour may be a theme role such as `"@ink"`, resolved from [LocalOGColorRoles], so one skin
 * follows the app's theme: `OGTextFields.preset("roles")` is fully themed.
 * ```
 * var text by remember { mutableStateOf("") }
 * OGTextField(text, { text = it }, placeholder = "Say something…", spec = OGTextFields.preset("roles")!!)
 * ```
 *
 * ### Cost
 * Colours resolve once per spec / roles change and the frame outline is cached per size; typing only
 * redraws the text.
 *
 * @param value the text shown.
 * @param onValueChange called with the edited text.
 * @param spec the look.
 * @param placeholder a hint shown while [value] is empty; `null` for none.
 * @param textStyle the base text style (font family, weight, …); the spec's colour and size win.
 * @param contentDescription a spoken label for the field; `null` leaves it to the placeholder / text.
 */
@Composable
fun OGTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    spec: OGTextFieldSpec = OGTextFieldSpec(),
    placeholder: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    textStyle: TextStyle = TextStyle.Default,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    contentDescription: String? = null,
) {
    val roles = LocalOGColorRoles.current
    val colors = remember(spec, roles) { OGTextFieldColors(spec, roles) }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val frame = remember(spec, focused) { spec.frame(focused) }
    val style = remember(textStyle, colors, spec.fontSize) { textStyle.merge(TextStyle(color = colors.text, fontSize = spec.fontSize.sp)) }
    val hintStyle = remember(style, colors) { style.copy(color = colors.placeholder) }
    val selection = remember(colors) { TextSelectionColors(handleColor = colors.caret, backgroundColor = colors.selection) }

    CompositionLocalProvider(LocalTextSelectionColors provides selection) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier
                .then(if (enabled) Modifier else Modifier.alpha(spec.disabledAlpha))
                .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier),
            enabled = enabled,
            readOnly = readOnly,
            textStyle = style,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            maxLines = maxLines,
            interactionSource = interaction,
            cursorBrush = SolidColor(colors.caret),
            decorationBox = { inner ->
                Box(
                    Modifier.heightIn(min = spec.minHeight.dp).ogBalloon(frame, roles),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty() && placeholder != null) BasicText(placeholder, style = hintStyle, maxLines = maxLines)
                    inner()
                }
            },
        )
    }
}
