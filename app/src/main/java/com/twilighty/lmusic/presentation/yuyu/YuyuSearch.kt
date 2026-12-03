package com.twilighty.lmusic.presentation.yuyu

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The app's one search field (Search screen and the streaming dashboards).
 *
 * - [onBack] non-null swaps the search icon for a back arrow (e.g. while the field is active).
 * - Submitting (IME Search) calls [onSearch] and hides the keyboard.
 * - The clear button appears only with text; [trailing] adds extra actions after it.
 */
@Composable
fun YuyuSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onClear: () -> Unit = { onQueryChange("") },
    onBack: (() -> Unit)? = null,
    onFocusChange: (Boolean) -> Unit = {},
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val borderWidth by animateDpAsState(if (focused) 1.5.dp else 0.dp, label = "searchBorder")
    val textColor = Yuyu.text

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(YuyuShapes.pill)
            .background(if (focused) Yuyu.emphasis else Yuyu.muted)
            .border(borderWidth, if (focused) Yuyu.ink.copy(alpha = 0.55f) else Yuyu.border, YuyuShapes.pill)
            .padding(start = if (onBack != null) 4.dp else 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (onBack != null) {
            YuyuIconButton(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = {
                    keyboard?.hide()
                    focusManager.clearFocus()
                    onBack()
                },
                size = 40.dp,
                iconSize = 20.dp
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = if (focused) Yuyu.text else Yuyu.textMuted,
                modifier = Modifier.size(20.dp)
            )
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    placeholder,
                    style = YuyuType.body.copy(fontSize = 16.sp),
                    color = Yuyu.textMuted,
                    maxLines = 1
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = YuyuType.body.copy(fontSize = 16.sp, color = textColor),
                cursorBrush = SolidColor(Yuyu.ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    onSearch(query)
                }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp)
                    .focusRequester(focusRequester)
                    .onFocusChanged {
                        if (focused != it.isFocused) {
                            focused = it.isFocused
                            onFocusChange(it.isFocused)
                        }
                    }
            )
        }
        AnimatedVisibility(
            visible = query.isNotEmpty(),
            enter = fadeIn() + scaleIn(initialScale = 0.7f),
            exit = fadeOut() + scaleOut(targetScale = 0.7f)
        ) {
            YuyuIconButton(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Clear search",
                onClick = onClear,
                size = 36.dp,
                iconSize = 18.dp
            )
        }
        trailing?.invoke(this)
    }
}
