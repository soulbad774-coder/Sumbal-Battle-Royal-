package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.HudControlOffsets
import com.example.ui.theme.CombatCrimson
import com.example.ui.theme.JhelumTeal
import com.example.ui.theme.SaffronGold
import com.example.ui.theme.TacticalSlate800
import com.example.ui.theme.TacticalSlate900
import com.example.ui.theme.TacticalSlate950
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun CustomHudEditorScreen(
    initialOffsets: HudControlOffsets,
    onSave: (HudControlOffsets) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    var offsets by remember(initialOffsets) { mutableStateOf(initialOffsets) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TacticalSlate950)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("custom_hud_editor_screen")
    ) {
        // Preview HUD Canvas (Landscape)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp)
                .border(1.dp, TacticalSlate800, RoundedCornerShape(16.dp))
        ) {
            val joyAlign = if (offsets.leftHanded) Alignment.BottomEnd else Alignment.BottomStart
            val fireAlign = if (offsets.leftHanded) Alignment.BottomStart else Alignment.BottomEnd

            // Preview Top-Right Permanent Mini-Map Placeholder
            Surface(
                color = TacticalSlate900,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(104.dp)
                    .border(1.5.dp, SaffronGold.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_hud_map),
                        contentDescription = "Mini-Map Position",
                        tint = SaffronGold,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            // Preview Joystick
            val joySize = (96 * offsets.joystickScale).toInt().coerceAtLeast(72)
            Box(
                modifier = Modifier
                    .align(joyAlign)
                    .padding(16.dp)
                    .size(joySize.dp)
                    .clip(CircleShape)
                    .background(TacticalSlate800.copy(alpha = 0.75f))
                    .border(2.dp, Color.White.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_hud_sprint),
                    contentDescription = "Move Joystick",
                    tint = SaffronGold,
                    modifier = Modifier.size(24.dp)
                )
            }

            // Draggable Icon Fire Button
            val fireSize = (66 * offsets.fireScale).toInt().coerceAtLeast(54)
            Box(
                modifier = Modifier
                    .align(fireAlign)
                    .padding(18.dp)
                    .offset { IntOffset(offsets.fireOffsetX.roundToInt(), offsets.fireOffsetY.roundToInt()) }
                    .size(fireSize.dp)
                    .clip(CircleShape)
                    .background(CombatCrimson.copy(alpha = 0.90f))
                    .border(2.5.dp, SaffronGold, CircleShape)
                    .pointerInput(Unit) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            offsets = offsets.copy(
                                fireOffsetX = (offsets.fireOffsetX + drag.x).coerceIn(-220f, 220f),
                                fireOffsetY = (offsets.fireOffsetY + drag.y).coerceIn(-160f, 160f)
                            )
                        }
                    }
                    .testTag("hud_editor_fire_drag"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_hud_fire),
                    contentDescription = "Drag Fire Button",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        // Compact Left-Docked Scrollable Control Panel for Landscape
        Surface(
            color = TacticalSlate900.copy(alpha = 0.92f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
                .fillMaxWidth(0.44f)
        ) {
            Column(
                modifier = Modifier
                    .padding(12.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("CUSTOM HUD EDITOR", style = MaterialTheme.typography.titleMedium, color = SaffronGold)
                Text("Drag the red Shoot icon directly or adjust scales.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Left-Handed Swap",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Switch(
                        checked = offsets.leftHanded,
                        onCheckedChange = { offsets = offsets.copy(leftHanded = it) },
                        modifier = Modifier.testTag("hud_editor_left_handed_switch")
                    )
                }

                ScaleSliderRow("Fire Button Scale", offsets.fireScale, 0.75f..1.45f) {
                    offsets = offsets.copy(fireScale = it)
                }
                ScaleSliderRow("Joystick Scale", offsets.joystickScale, 0.75f..1.40f) {
                    offsets = offsets.copy(joystickScale = it)
                }
                ScaleSliderRow("Action Icons Scale", offsets.actionScale, 0.80f..1.35f) {
                    offsets = offsets.copy(actionScale = it)
                }

                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { offsets = HudControlOffsets() },
                        modifier = Modifier.testTag("hud_editor_reset_button")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Reset")
                    }
                    OutlinedButton(onClick = onBack, modifier = Modifier.testTag("hud_editor_cancel_button")) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = { onSave(offsets); onBack() },
                        colors = ButtonDefaults.buttonColors(containerColor = JhelumTeal),
                        modifier = Modifier.testTag("hud_editor_save_button")
                    ) {
                        Text("Save HUD", color = TacticalSlate950)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScaleSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
            Text("${(value * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = SaffronGold)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = SaffronGold, activeTrackColor = SaffronGold)
        )
    }
}
