package com.puremail.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.puremail.core.designsystem.theme.PureMailShapes

/**
 * PureMail 标准 20dp 圆角纯白卡片容器（用于邮件分组、设置卡片、抽屉列表）。
 */
@Composable
fun PureMailCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    cornerRadius: Dp = PureMailShapes.CardRadius,
    shadowElevation: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        shadowElevation = shadowElevation,
    ) {
        Column(content = content)
    }
}

/**
 * 带细分割线的圆角分组容器，对齐参考图 1 抽屉列表与图 4 设置页分组。
 */
@Composable
fun PureMailGroupedCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    PureMailCard(
        modifier = modifier,
        containerColor = containerColor,
        content = content,
    )
}

@Composable
fun PureMailCardDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 0.6.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}
