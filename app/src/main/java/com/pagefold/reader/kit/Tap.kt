package com.pagefold.reader.kit

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed

/** 无涟漪点击，全应用统一走这一个。 */
fun Modifier.tap(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    clickable(
        enabled = enabled,
        indication = null,
        interactionSource = remember { MutableInteractionSource() },
        onClick = onClick,
    )
}

/** 点一下和长按各干一件事，两个手势互不吃掉对方。 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.tapHold(onClick: () -> Unit, onHold: () -> Unit): Modifier = composed {
    combinedClickable(
        onLongClick = onHold,
        onClick = onClick,
        indication = null,
        interactionSource = remember { MutableInteractionSource() },
    )
}
