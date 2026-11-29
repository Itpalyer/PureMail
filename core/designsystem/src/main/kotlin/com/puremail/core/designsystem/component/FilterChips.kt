package com.puremail.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.puremail.core.designsystem.theme.PureMailColors
import com.puremail.core.designsystem.theme.PureMailShapes

/**
 * 全圆角胶囊筛选标签，覆盖参考图 2 多维筛选与图 3 快捷筛选栏。
 */
@Composable
fun FilterPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    unselectedColor: Color = MaterialTheme.colorScheme.surface,
) {
    val backgroundColor = if (selected) PureMailColors.PrimaryBlueSoft else unselectedColor
    val contentColor = if (selected) PureMailColors.PrimaryBlue else MaterialTheme.colorScheme.onSurface
    val border = if (selected) BorderStroke(1.dp, PureMailColors.PrimaryBlue.copy(alpha = 0.45f)) else null

    Surface(
        modifier = modifier
            .clip(PureMailShapes.PillCorner)
            .clickable(onClick = onClick),
        shape = PureMailShapes.PillCorner,
        color = backgroundColor,
        border = border,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
            )
        }
    }
}

/**
 * 筛选漏斗图标按钮（位于图 3 快捷筛选行最右侧）。
 */
@Composable
fun FilterFunnelButton(
    hasActiveFilters: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (hasActiveFilters) PureMailColors.PrimaryBlueSoft else Color.Transparent,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Outlined.FilterAlt,
                contentDescription = "更多筛选",
                tint = if (hasActiveFilters) PureMailColors.PrimaryBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
