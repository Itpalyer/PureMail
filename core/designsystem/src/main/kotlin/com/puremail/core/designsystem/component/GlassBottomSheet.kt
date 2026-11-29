package com.puremail.core.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.puremail.core.designsystem.theme.PureMailShapes

/**
 * 轻玻璃质感底部弹窗头部（左重置 + 居中标题 + 右关闭），参考图 2。
 */
@Composable
fun PureMailSheetHeader(
    title: String,
    onReset: (() -> Unit)? = null,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onReset != null) {
            FloatingCircleButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = "重置",
                onClick = onReset,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Box(modifier = Modifier.padding(22.dp))
        }

        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )

        FloatingCircleButton(
            icon = Icons.Rounded.Close,
            contentDescription = "关闭",
            onClick = onClose,
        )
    }
}

/**
 * PureMail 标准圆角轻透底部弹窗容器。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PureMailBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = PureMailShapes.SheetTop,
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            content = content,
        )
    }
}
