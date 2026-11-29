package com.puremail.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object PureMailShapes {
    val CardRadius = 20.dp
    val SheetRadius = 28.dp
    val PillCorner = RoundedCornerShape(50)
    val Card = RoundedCornerShape(CardRadius)
    val SheetTop = RoundedCornerShape(topStart = SheetRadius, topEnd = SheetRadius)
    val Badge = RoundedCornerShape(6.dp)
}

val PureMailMaterialShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = PureMailShapes.Card,
    large = RoundedCornerShape(24.dp),
    extraLarge = PureMailShapes.SheetTop,
)
