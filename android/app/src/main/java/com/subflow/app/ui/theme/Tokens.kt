package com.subflow.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Keep Material metrics, tracking and font weights for existing screens.
internal val SubFlowTypography = Typography().run {
    copy(
        titleMedium = titleMedium.copy(fontSize = 16.sp, lineHeight = 24.sp), // Section
        bodyLarge = bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp), // Body
        bodyMedium = bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp), // Summary
        labelMedium = labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp), // Label
    )
}

internal val SubFlowShapes = Shapes(
    medium = RoundedCornerShape(12.dp), // Controls
    large = RoundedCornerShape(16.dp), // Group cards
)

object SubFlowSpacing {
    val betweenGroups = 24.dp
    val withinGroup = 8.dp
    val cardPadding = 16.dp
}
