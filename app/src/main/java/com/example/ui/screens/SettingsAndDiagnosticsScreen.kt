package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Pending
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.CameraPerspective
import com.example.model.GraphicsQuality
import com.example.ui.theme.ArmorEmerald
import com.example.ui.theme.CombatCrimson
import com.example.ui.theme.JhelumBright
import com.example.ui.theme.JhelumTeal
import com.example.ui.theme.SaffronGold
import com.example.ui.theme.TacticalSlate800
import com.example.ui.theme.TacticalSlate950
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.SumbalViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsAndDiagnosticsScreen(
    viewModel: SumbalViewModel,
    onOpenHudEditor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s by viewModel.settings.collectAsState()
    val checks = viewModel.worldValidationReport

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 980.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("GRAPHICS, CONTROLS, AUDIO & WORLD QA", style = MaterialTheme.typography.titleLarge, color = SaffronGold)

            // 1. Graphics & Language
            SectionCard("1. GRAPHICS QUALITY & LANGUAGE") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GraphicsQuality.entries.forEach { q ->
                        FilterChip(
                            selected = s.graphicsQuality == q,
                            onClick = { viewModel.saveSettings(s.copy(graphicsQuality = q)) },
                            label = { Text(q.label) },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("gfx_${q.name.lowercase()}")
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Interface Language:", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = s.language == lang,
                            onClick = { viewModel.saveSettings(s.copy(language = lang)) },
                            label = { Text(lang.label) },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("lang_${lang.name.lowercase()}")
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Default Camera:", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    CameraPerspective.entries.forEach { cam ->
                        FilterChip(
                            selected = s.defaultCameraPerspective == cam,
                            onClick = { viewModel.saveSettings(s.copy(defaultCameraPerspective = cam)) },
                            label = { Text(cam.name) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                }
            }

            // 2. Combat Controls & HUD Editor
            SectionCard("2. COMBAT AIM ASSIST, SENSITIVITIES & HUD") {
                SettingSlider("Aim Assist Strength", s.aimAssistStrength, 0f..1f, "${(s.aimAssistStrength * 100).toInt()}%") {
                    viewModel.saveSettings(s.copy(aimAssistStrength = it))
                }
                SettingSlider("General Camera Sensitivity", s.generalSensitivity, 0.3f..2.2f, "${"%.2f".format(s.generalSensitivity)}x") {
                    viewModel.saveSettings(s.copy(generalSensitivity = it))
                }
                SettingSlider("ADS Sensitivity", s.adsSensitivity, 0.25f..1.8f, "${"%.2f".format(s.adsSensitivity)}x") {
                    viewModel.saveSettings(s.copy(adsSensitivity = it))
                }
                SettingSlider("4x / 8x Scope Sensitivity", s.scopeSensitivity, 0.15f..1.4f, "${"%.2f".format(s.scopeSensitivity)}x") {
                    viewModel.saveSettings(s.copy(scopeSensitivity = it))
                }
                ToggleRow("Gyroscope Aiming", s.gyroEnabled) {
                    viewModel.saveSettings(s.copy(gyroEnabled = it))
                }
                if (s.gyroEnabled) {
                    SettingSlider("Gyro Sensitivity", s.gyroSensitivity, 0.2f..2.0f, "${"%.2f".format(s.gyroSensitivity)}x") {
                        viewModel.saveSettings(s.copy(gyroSensitivity = it))
                    }
                }
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = onOpenHudEditor,
                    colors = ButtonDefaults.buttonColors(containerColor = JhelumTeal),
                    modifier = Modifier.fillMaxWidth().testTag("open_hud_editor_button")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, tint = TacticalSlate950)
                    Spacer(Modifier.width(8.dp))
                    Text("CUSTOMIZE MOBILE HUD BUTTONS", color = TacticalSlate950)
                }
            }

            // 3. 8-Channel Audio Mixer
            SectionCard("3. PROCEDURAL AUDIO MIXER") {
                ToggleRow("Mute All Audio", s.audio.muted) {
                    viewModel.saveSettings(s.copy(audio = s.audio.copy(muted = it), masterAudioEnabled = !it))
                }
                ToggleRow("3D Gunshot Direction Indicators", s.audio.soundDirectionIndicators) {
                    viewModel.saveSettings(s.copy(audio = s.audio.copy(soundDirectionIndicators = it)))
                }
                val a = s.audio
                SettingSlider("Master Volume", a.masterVolume, 0f..1f, "${(a.masterVolume * 100).toInt()}%") {
                    viewModel.saveSettings(s.copy(audio = a.copy(masterVolume = it)))
                }
                SettingSlider("Music Volume", a.musicVolume, 0f..1f, "${(a.musicVolume * 100).toInt()}%") {
                    viewModel.saveSettings(s.copy(audio = a.copy(musicVolume = it)))
                }
                SettingSlider("Gunfire SFX", a.gunfireVolume, 0f..1f, "${(a.gunfireVolume * 100).toInt()}%") {
                    viewModel.saveSettings(s.copy(audio = a.copy(gunfireVolume = it)))
                }
                SettingSlider("Footsteps SFX", a.footstepsVolume, 0f..1f, "${(a.footstepsVolume * 100).toInt()}%") {
                    viewModel.saveSettings(s.copy(audio = a.copy(footstepsVolume = it)))
                }
                SettingSlider("Vehicle Engine", a.vehicleVolume, 0f..1f, "${(a.vehicleVolume * 100).toInt()}%") {
                    viewModel.saveSettings(s.copy(audio = a.copy(vehicleVolume = it)))
                }
                SettingSlider("Weather & Explosions", a.environmentVolume, 0f..1f, "${(a.environmentVolume * 100).toInt()}%") {
                    viewModel.saveSettings(s.copy(audio = a.copy(environmentVolume = it)))
                }
                SettingSlider("UI Feedback", a.uiVolume, 0f..1f, "${(a.uiVolume * 100).toInt()}%") {
                    viewModel.saveSettings(s.copy(audio = a.copy(uiVolume = it)))
                }
                SettingSlider("Voice Chat", a.voiceVolume, 0f..1f, "${(a.voiceVolume * 100).toInt()}%") {
                    viewModel.saveSettings(s.copy(audio = a.copy(voiceVolume = it)))
                }
            }

            // 4. Accessibility & Telemetry
            SectionCard("4. ACCESSIBILITY & TELEMETRY") {
                ToggleRow("Haptic Trigger Vibration", s.hapticsEnabled) { viewModel.saveSettings(s.copy(hapticsEnabled = it)) }
                ToggleRow("Floating Damage Numbers", s.showDamageNumbers) { viewModel.saveSettings(s.copy(showDamageNumbers = it)) }
                ToggleRow("Live FPS Counter", s.showFpsCounter) { viewModel.saveSettings(s.copy(showFpsCounter = it)) }
                ToggleRow("Reduced Recoil Screen Shake", s.reducedShake) { viewModel.saveSettings(s.copy(reducedShake = it)) }
                ToggleRow("Colorblind Zone & Reticle Mode", s.colorblindMode) { viewModel.saveSettings(s.copy(colorblindMode = it)) }
                ToggleRow("Low Bandwidth Data-Saver Mode", s.dataSaverMode) { viewModel.saveSettings(s.copy(dataSaverMode = it)) }
            }

            // 5. Automated 750-Building World Database Validation (Section 16)
            SectionCard("5. AUTOMATED WORLD VALIDATION (750 BUILDINGS)") {
                checks.forEach { chk ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (chk.passed) Icons.Default.CheckCircle else Icons.Default.Error,
                            contentDescription = null,
                            tint = if (chk.passed) ArmorEmerald else CombatCrimson,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(chk.name, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                            Text(chk.detail, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
            }

            // 6. Honest Project Status & Architecture Checklist (Section 25)
            SectionCard("6. HONEST IMPLEMENTATION STATUS CHECKLIST") {
                ChecklistRow("Native Android OpenGL ES 3.0 3D Engine & Physics", true, "Runs directly in APK (replaces Godot/Blender .tscn in Android runtime)")
                ChecklistRow("Exact Sumbal Map (R=1,000m, +Z North, 27 Landmarks)", true, "Chinar Basin, Sumbal Lake, Jhelum River, Willow Canal, Roads")
                ChecklistRow("750 Buildings Across 10 Sectors & 12 Categories", true, "Explorable doorways, windows, G+1 stairs & rooftops")
                ChecklistRow("4 Vehicles, 14 Weapons, Parachute Drop & Safe Zone", true, "Jeep 4x4, Sedan, Moto, Cargo Truck + Ballistics & Aim Assist")
                ChecklistRow("Google Sign-In, Cloud Rooms & Offline Guest Mode", true, "Firebase Auth/Firestore + DataStore persistence")
                ChecklistRow("Wi-Fi LAN & Bluetooth RFCOMM Multi-Device Play", false, "Requires 2 physical Android devices to verify live peer packets")
            }
        }
    }
}

@Composable
private fun SettingSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, display: String, onChange: (Float) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(display, style = MaterialTheme.typography.labelLarge, color = SaffronGold)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = SaffronGold, activeTrackColor = SaffronGold)
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ChecklistRow(title: String, completed: Boolean, note: String) {
    Surface(color = TacticalSlate800, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (completed) Icons.Default.CheckCircle else Icons.Default.Pending,
                contentDescription = null,
                tint = if (completed) ArmorEmerald else JhelumBright,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column {
                Text(title, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                Text(note, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
    }
}
