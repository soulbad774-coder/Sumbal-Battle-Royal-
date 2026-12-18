package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SumbalDarkColorScheme = darkColorScheme(
    primary = SaffronGold,
    onPrimary = TacticalSlate950,
    primaryContainer = SaffronDeep,
    onPrimaryContainer = TextPrimary,
    secondary = JhelumTeal,
    onSecondary = TacticalSlate950,
    secondaryContainer = TacticalSlate700,
    onSecondaryContainer = JhelumBright,
    tertiary = CombatOrange,
    onTertiary = TacticalSlate950,
    background = TacticalSlate950,
    onBackground = TextPrimary,
    surface = TacticalSlate900,
    onSurface = TextPrimary,
    surfaceVariant = TacticalSlate800,
    onSurfaceVariant = TextSecondary,
    outline = TacticalBorder,
    error = CombatCrimson,
    onError = TextPrimary
)

private val TacticalShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp)
)

@Composable
fun SumbalBattleRoyaleTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SumbalDarkColorScheme,
        typography = Typography,
        shapes = TacticalShapes,
        content = content
    )
}
