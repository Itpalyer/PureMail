package com.puremail.core.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.puremail.core.designsystem.theme.PureMailColors
import com.puremail.core.designsystem.theme.PureMailShapes
import kotlin.math.abs

/**
 * 柔光彩色单字圆形头像，参考图 3 邮件列表与图 4 账号列表。
 */
@Composable
fun LetterAvatar(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    seedKey: String = name,
) {
    val palette = PureMailColors.AvatarPalette
    val index = abs(seedKey.hashCode()) % palette.size
    val (bgColor, fgColor) = palette[index]
    val letter = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"

    Surface(
        modifier = modifier.size(size),
        shape = CircleShape,
        color = bgColor,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = letter,
                color = fgColor,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/**
 * 会话聚合数灰色小角标，如参考图 3 右侧的 [2]。
 */
@Composable
fun ThreadCountBadge(
    count: Int,
    modifier: Modifier = Modifier,
) {
    if (count <= 1) return
    Surface(
        modifier = modifier,
        shape = PureMailShapes.Badge,
        color = PureMailColors.BadgeGrayBg,
    ) {
        Text(
            text = count.toString(),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            color = PureMailColors.OnPrimary,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * 邮件列表日期分组标题（如“今天”、“昨天”）。
 */
@Composable
fun DateSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        modifier = modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Medium,
    )
}
