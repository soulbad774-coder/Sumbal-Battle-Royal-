package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.GameSimulation
import com.example.engine.HudSnapshot
import com.example.model.CameraPerspective
import com.example.model.GameMode
import com.example.model.HealingItemType
import com.example.model.PlayerSettings
import com.example.model.PostureState
import com.example.model.ScopeType
import com.example.ui.theme.ArmorEmerald
import com.example.ui.theme.CombatCrimson
import com.example.ui.theme.CombatOrange
import com.example.ui.theme.JhelumBright
import com.example.ui.theme.JhelumTeal
import com.example.ui.theme.SaffronGold
import com.example.ui.theme.TacticalSlate900
import com.example.ui.theme.TacticalSlate950
import com.example.ui.theme.ZoneBlue
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun MobileShooterHud(
    hud: HudSnapshot,
    mode: GameMode,
    settings: PlayerSettings,
    sim: GameSimulation,
    onOpenMap: () -> Unit,
    onOpenBackpack: () -> Unit,
    onToggleVoice: () -> Unit,
    onPause: () -> Unit
) {
    val hudOffsets = settings.hudOffsets
    val haptics = LocalHapticFeedback.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        CenterReticleLayer(hud, settings)

        // Top Status Bar (Left: Pause, Stats/FPS, Voice, Kill Feed; Right: Permanent Mini-Map)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onPause,
                        modifier = Modifier
                            .background(TacticalSlate950.copy(alpha = 0.64f), CircleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                            .testTag("hud_pause_button")
                    ) {
                        Icon(Icons.Default.Pause, contentDescription = "Pause Match", tint = Color.White)
                    }

                    Surface(
                        color = TacticalSlate950.copy(alpha = 0.68f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when {
                                mode.isBattleRoyale -> {
                                    StatBadge("ALIVE", "${hud.aliveCount}", SaffronGold)
                                    StatBadge("KILLS", "${hud.kills}", CombatOrange)
                                    StatBadge("ZONE", "${hud.safeZone.phaseTimerSeconds.toInt()}s", ZoneBlue)
                                }
                                mode.isArenaTdm -> {
                                    StatBadge("TEAM A", "${hud.teamAScore}", JhelumBright)
                                    StatBadge("GOAL", "${hud.targetScore}", SaffronGold)
                                    StatBadge("TEAM B", "${hud.teamBScore}", CombatCrimson)
                                    StatBadge("KILLS", "${hud.kills}", CombatOrange)
                                }
                                else -> {
                                    StatBadge("MODE", if (mode == GameMode.FREE_ROAM) "ROAM" else "RANGE", SaffronGold)
                                    StatBadge("HITS", "${hud.kills}", ArmorEmerald)
                                }
                            }
                            if (settings.showFpsCounter) {
                                StatBadge("FPS", "${hud.fpsEstimate}", Color(0xFF98F5B1))
                            }
                        }
                    }

                    IconButton(
                        onClick = onToggleVoice,
                        modifier = Modifier
                            .background(
                                if (settings.voiceChatEnabled) JhelumTeal.copy(alpha = 0.85f) else TacticalSlate950.copy(alpha = 0.64f),
                                CircleShape
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                            .testTag("hud_voice_button")
                    ) {
                        Icon(
                            if (settings.voiceChatEnabled) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = "Toggle Team Voice",
                            tint = Color.White
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    hud.killFeed.take(2).forEach { kf ->
                        Surface(
                            color = TacticalSlate950.copy(alpha = 0.58f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "${kf.killerName} [${kf.weaponName}${if (kf.isHeadshot) " HS" else ""}] ${kf.victimName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (kf.isHeadshot) SaffronGold else Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            // Permanently visible TOP-RIGHT Mini-Map
            SumbalMiniMapBox(
                hud = hud,
                onExpand = onOpenMap
            )
        }

        if (hud.countdownSeconds > 0f) {
            Surface(
                color = TacticalSlate950.copy(alpha = 0.82f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 56.dp)
            ) {
                Text(
                    text = "COMBAT LIVE IN ${hud.countdownSeconds.toInt() + 1}s",
                    style = MaterialTheme.typography.titleMedium,
                    color = SaffronGold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        } else if (hud.inBlueZone) {
            Surface(
                color = (if (settings.colorblindMode) Color(0xFFD97706) else ZoneBlue).copy(alpha = 0.85f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 50.dp)
            ) {
                Text(
                    text = "OUTSIDE SAFE ZONE — MOVE TO WHITE CIRCLE!",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }

        // Bottom Center Telemetry, Loot/Vehicle Prompts, Compact HP & Weapon Bar (Landscape ergonomic)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (hud.isReloading) {
                ProgressPill("RELOADING...", hud.reloadProgress, SaffronGold)
            } else if (hud.isHealing) {
                ProgressPill("HEALING...", hud.healingProgress, ArmorEmerald)
            }

            if (hud.inAircraft && hud.canJumpFromAircraft) {
                Button(
                    onClick = { sim.jumpFromAircraft() },
                    colors = ButtonDefaults.buttonColors(containerColor = SaffronGold),
                    modifier = Modifier.testTag("hud_jump_aircraft_button")
                ) {
                    Icon(Icons.Default.FlightTakeoff, contentDescription = null, tint = TacticalSlate950)
                    Spacer(Modifier.width(6.dp))
                    Text("JUMP TO SUMBAL", color = TacticalSlate950, fontWeight = FontWeight.Bold)
                }
            } else if (hud.posture == PostureState.SKYDIVING) {
                Button(
                    onClick = { sim.toggleDeployParachute() },
                    colors = ButtonDefaults.buttonColors(containerColor = JhelumTeal),
                    modifier = Modifier.testTag("hud_open_chute_button")
                ) {
                    Icon(painter = painterResource(id = R.drawable.ic_hud_parachute), contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(6.dp))
                    Text("DEPLOY", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            if (hud.drivingVehicle != null) {
                Surface(
                    color = TacticalSlate950.copy(alpha = 0.80f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { sim.interactWithNearby() }
                        .testTag("hud_exit_vehicle_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.DirectionsCar, contentDescription = "Exit Vehicle", tint = SaffronGold)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${hud.drivingVehicle.type.displayName} • ${(kotlin.math.abs(hud.drivingVehicle.speedMps) * 3.6f).toInt()} km/h • EXIT",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }
            } else {
                hud.nearbyVehicle?.let { veh ->
                    Surface(
                        color = JhelumTeal.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { sim.interactWithNearby() }
                            .testTag("hud_enter_vehicle_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.DirectionsCar, contentDescription = "Drive Vehicle", tint = Color.White)
                            Spacer(Modifier.width(6.dp))
                            Text(veh.type.displayName.uppercase(), style = MaterialTheme.typography.labelLarge, color = Color.White)
                        }
                    }
                }

                if (hud.nearbyLoot.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        hud.nearbyLoot.take(2).forEach { item ->
                            Surface(
                                color = TacticalSlate900.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .border(1.dp, SaffronGold.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                                    .minimumInteractiveComponentSize()
                                    .clickable { sim.pickupSpecificLoot(item.id) }
                                    .testTag("hud_loot_${item.id}")
                            ) {
                                Text(
                                    text = "+ ${item.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SaffronGold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Compact Bottom-Center HP + Weapon Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = TacticalSlate950.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = JhelumBright, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("V${hud.armorLevel} H${hud.helmetLevel}", style = MaterialTheme.typography.labelSmall, color = JhelumBright)
                            Spacer(Modifier.width(8.dp))
                            Text("HP ${hud.hp}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                        Spacer(Modifier.height(3.dp))
                        LinearProgressIndicator(
                            progress = { (hud.hp.toFloat() / hud.maxHp).coerceIn(0f, 1f) },
                            color = if (hud.hp > 35) ArmorEmerald else CombatCrimson,
                            trackColor = Color.DarkGray,
                            modifier = Modifier
                                .width(126.dp)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }
                }

                hud.weaponSlots.forEachIndexed { idx, wInst ->
                    if (wInst != null) {
                        val selected = idx == hud.activeSlot
                        Surface(
                            color = if (selected) SaffronGold.copy(alpha = 0.28f) else TacticalSlate950.copy(alpha = 0.68f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .border(1.4.dp, if (selected) SaffronGold else Color.Gray.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                .minimumInteractiveComponentSize()
                                .clickable { sim.selectWeaponSlot(idx) }
                                .testTag("hud_weapon_slot_$idx")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                Text(wInst.weaponId.displayName, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
                                Text(
                                    text = if (wInst.weaponId.magSize > 0) "${wInst.ammoInMag}/${hud.reserveAmmo}" else "MELEE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SaffronGold
                                )
                            }
                        }
                    }
                }
            }
        }

        val joyAlign = if (hudOffsets.leftHanded) Alignment.BottomEnd else Alignment.BottomStart
        val combatAlign = if (hudOffsets.leftHanded) Alignment.BottomStart else Alignment.BottomEnd

        // Left Hand Cluster: Sprint, Backpack, Medkit Icons + Translucent Virtual Joystick
        Column(
            modifier = Modifier
                .align(joyAlign)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ActionIconButton(
                    iconRes = R.drawable.ic_hud_sprint,
                    contentDesc = "Toggle Sprint",
                    active = sim.inputSprint,
                    sizeDp = (48 * hudOffsets.actionScale).toInt().coerceAtLeast(48),
                    tag = "hud_sprint_button"
                ) { sim.inputSprint = !sim.inputSprint }

                ActionIconButton(
                    iconRes = R.drawable.ic_hud_backpack,
                    contentDesc = "Open Tactical Backpack",
                    active = false,
                    sizeDp = (48 * hudOffsets.actionScale).toInt().coerceAtLeast(48),
                    tag = "hud_backpack_button"
                ) { onOpenBackpack() }

                ActionIconButton(
                    iconRes = R.drawable.ic_hud_medkit,
                    contentDesc = "Use Medkit",
                    active = hud.isHealing,
                    sizeDp = (48 * hudOffsets.actionScale).toInt().coerceAtLeast(48),
                    tag = "hud_heal_button"
                ) { sim.useHealingItem(HealingItemType.MEDKIT) }
            }

            VirtualJoystick(
                radiusDp = (48 * hudOffsets.joystickScale).toInt().coerceAtLeast(42),
                onMove = { mx, my ->
                    sim.inputMoveX = mx
                    sim.inputMoveY = my
                    if (my > 0.78f) sim.inputSprint = true
                }
            )
        }

        // Right Hand Combat Cluster: Icon-Only Action Buttons (Camera, Aim, Frag, Prone, Crouch, Jump, Reload, Interact, Shoot)
        Column(
            modifier = Modifier
                .align(combatAlign)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ActionIconButton(
                    iconRes = R.drawable.ic_hud_camera,
                    contentDesc = "Switch Camera TPS/FPS",
                    active = hud.cameraPerspective == CameraPerspective.FPS,
                    sizeDp = (48 * hudOffsets.actionScale).toInt().coerceAtLeast(48),
                    tag = "hud_camera_toggle"
                ) { sim.togglePerspective() }

                ActionIconButton(
                    iconRes = R.drawable.ic_hud_aim,
                    contentDesc = "Aim Down Sights (${hud.activeScope.zoomLabel})",
                    active = hud.isAds,
                    sizeDp = (48 * hudOffsets.actionScale).toInt().coerceAtLeast(48),
                    tag = "hud_ads_scope_button"
                ) { sim.toggleAds() }

                ActionIconButton(
                    iconRes = R.drawable.ic_hud_grenade,
                    contentDesc = "Throw Frag Grenade",
                    active = false,
                    sizeDp = (48 * hudOffsets.actionScale).toInt().coerceAtLeast(48),
                    tag = "hud_grenade_button"
                ) { sim.throwGrenade(isSmoke = false) }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ActionIconButton(
                    iconRes = R.drawable.ic_hud_prone,
                    contentDesc = "Prone",
                    active = hud.posture == PostureState.PRONE,
                    sizeDp = (48 * hudOffsets.actionScale).toInt().coerceAtLeast(48),
                    tag = "hud_prone_button"
                ) { sim.toggleProne() }

                ActionIconButton(
                    iconRes = R.drawable.ic_hud_crouch,
                    contentDesc = "Crouch or Slide",
                    active = hud.posture == PostureState.CROUCHING || hud.posture == PostureState.SLIDING,
                    sizeDp = (48 * hudOffsets.actionScale).toInt().coerceAtLeast(48),
                    tag = "hud_crouch_button"
                ) { sim.toggleCrouchOrSlide() }

                ActionIconButton(
                    iconRes = R.drawable.ic_hud_jump,
                    contentDesc = "Jump or Vault",
                    active = hud.posture == PostureState.JUMPING,
                    sizeDp = (50 * hudOffsets.actionScale).toInt().coerceAtLeast(48),
                    tag = "hud_jump_button"
                ) { sim.triggerJumpOrVault() }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ActionIconButton(
                    iconRes = R.drawable.ic_hud_reload,
                    contentDesc = "Reload Weapon",
                    active = hud.isReloading,
                    sizeDp = (48 * hudOffsets.actionScale).toInt().coerceAtLeast(48),
                    tag = "hud_reload_button"
                ) { sim.triggerReload() }

                val nearVehicle = hud.nearbyVehicle != null || hud.drivingVehicle != null
                Surface(
                    color = if (hud.nearbyLoot.isNotEmpty() || nearVehicle) SaffronGold.copy(alpha = 0.88f) else TacticalSlate950.copy(alpha = 0.56f),
                    shape = CircleShape,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(((48 * hudOffsets.actionScale).toInt().coerceAtLeast(48)).dp)
                        .border(1.2.dp, Color.White.copy(alpha = 0.32f), CircleShape)
                        .clickable { sim.interactWithNearby() }
                        .testTag("hud_interact_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (nearVehicle) {
                            Icon(
                                Icons.Default.DirectionsCar,
                                contentDescription = "Drive or Exit Vehicle",
                                tint = TacticalSlate950,
                                modifier = Modifier.size(23.dp)
                            )
                        } else {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_hud_interact),
                                contentDescription = "Pick Up Loot or Interact",
                                tint = if (hud.nearbyLoot.isNotEmpty()) TacticalSlate950 else Color.White,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                    }
                }

                val fireSize = (66 * hudOffsets.fireScale).toInt().coerceAtLeast(54)
                Box(
                    modifier = Modifier
                        .offset { IntOffset(hudOffsets.fireOffsetX.roundToInt(), hudOffsets.fireOffsetY.roundToInt()) }
                        .size(fireSize.dp)
                        .clip(CircleShape)
                        .background(CombatCrimson.copy(alpha = 0.84f))
                        .border(2.5.dp, SaffronGold, CircleShape)
                        .pointerInput(settings.hapticsEnabled) {
                            awaitPointerEventScope {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val pressed = ev.changes.any { it.pressed }
                                    if (pressed && !sim.inputFiring && settings.hapticsEnabled) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    sim.inputFiring = pressed
                                }
                            }
                        }
                        .testTag("hud_fire_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_hud_fire),
                        contentDescription = "Fire Weapon",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CenterReticleLayer(hud: HudSnapshot, settings: PlayerSettings) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val lockColor = if (settings.colorblindMode) SaffronGold else CombatCrimson
            val reticleColor = if (hud.aimAssistLocked) lockColor else Color.White

            if (hud.isAds && hud.activeScope != ScopeType.IRON) {
                drawCircle(
                    color = Color.Black.copy(alpha = 0.48f),
                    radius = size.minDimension * 0.36f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 160.dp.toPx())
                )
                drawCircle(color = reticleColor, radius = 2.dp.toPx(), center = Offset(cx, cy))
                drawLine(reticleColor, Offset(cx - 28f, cy), Offset(cx - 8f, cy), strokeWidth = 2f)
                drawLine(reticleColor, Offset(cx + 8f, cy), Offset(cx + 28f, cy), strokeWidth = 2f)
                drawLine(reticleColor, Offset(cx, cy - 28f), Offset(cx, cy - 8f), strokeWidth = 2f)
                drawLine(reticleColor, Offset(cx, cy + 8f), Offset(cx, cy + 28f), strokeWidth = 2f)
            } else {
                val gap = if (hud.isAds) 6.dp.toPx() else 12.dp.toPx()
                val arm = 8.dp.toPx()
                drawLine(reticleColor, Offset(cx - gap - arm, cy), Offset(cx - gap, cy), strokeWidth = 2.dp.toPx())
                drawLine(reticleColor, Offset(cx + gap, cy), Offset(cx + gap + arm, cy), strokeWidth = 2.dp.toPx())
                drawLine(reticleColor, Offset(cx, cy - gap - arm), Offset(cx, cy - gap), strokeWidth = 2.dp.toPx())
                drawLine(reticleColor, Offset(cx, cy + gap), Offset(cx, cy + gap + arm), strokeWidth = 2.dp.toPx())
                drawCircle(reticleColor, radius = 1.5.dp.toPx(), center = Offset(cx, cy))
            }

            hud.hitMarker?.let { hm ->
                val col = if (hm.isHeadshot) SaffronGold else Color.White
                val r = 14.dp.toPx()
                drawLine(col, Offset(cx - r, cy - r), Offset(cx - 5.dp.toPx(), cy - 5.dp.toPx()), strokeWidth = 3.dp.toPx())
                drawLine(col, Offset(cx + r, cy - r), Offset(cx + 5.dp.toPx(), cy - 5.dp.toPx()), strokeWidth = 3.dp.toPx())
                drawLine(col, Offset(cx - r, cy + r), Offset(cx - 5.dp.toPx(), cy + 5.dp.toPx()), strokeWidth = 3.dp.toPx())
                drawLine(col, Offset(cx + r, cy + r), Offset(cx + 5.dp.toPx(), cy + 5.dp.toPx()), strokeWidth = 3.dp.toPx())
            }

            hud.damageIndicator?.let { dmg ->
                if (!dmg.isGunshotAudioCue || settings.audio.soundDirectionIndicators) {
                    val relAngle = dmg.sourceAngleRad - Math.toRadians(hud.localYawDeg.toDouble()).toFloat()
                    val rad = 74.dp.toPx()
                    val dx = cx + sin(relAngle) * rad
                    val dy = cy - cos(relAngle) * rad
                    val col = if (dmg.isGunshotAudioCue) SaffronGold.copy(alpha = 0.78f) else CombatCrimson.copy(alpha = 0.90f)
                    drawCircle(color = col, radius = if (dmg.isGunshotAudioCue) 7.dp.toPx() else 10.dp.toPx(), center = Offset(dx, dy))
                }
            }
        }

        if (settings.showDamageNumbers) {
            hud.hitMarker?.let { hm ->
                Text(
                    text = if (hm.isHeadshot) "HEADSHOT -${hm.damage}" else "-${hm.damage}",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (hm.isHeadshot) SaffronGold else Color.White,
                    modifier = Modifier.offset(y = (-34).dp)
                )
            }
        }
    }
}

@Composable
private fun VirtualJoystick(
    radiusDp: Int,
    onMove: (Float, Float) -> Unit
) {
    var knobX by remember { mutableFloatStateOf(0f) }
    var knobY by remember { mutableFloatStateOf(0f) }
    val sizeDp = radiusDp * 2

    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(TacticalSlate950.copy(alpha = 0.42f))
            .border(1.5.dp, Color.White.copy(alpha = 0.30f), CircleShape)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { knobX = 0f; knobY = 0f; onMove(0f, 0f) },
                    onDragCancel = { knobX = 0f; knobY = 0f; onMove(0f, 0f) },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val maxR = size.width * 0.38f
                        var nx = knobX + dragAmount.x
                        var ny = knobY + dragAmount.y
                        val dist = sqrt(nx * nx + ny * ny)
                        if (dist > maxR && dist > 0.001f) {
                            nx = nx / dist * maxR
                            ny = ny / dist * maxR
                        }
                        knobX = nx
                        knobY = ny
                        onMove((nx / maxR).coerceIn(-1f, 1f), (-ny / maxR).coerceIn(-1f, 1f))
                    }
                )
            }
            .testTag("hud_joystick"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(knobX.roundToInt(), knobY.roundToInt()) }
                .size((radiusDp * 0.78f).dp)
                .clip(CircleShape)
                .background(SaffronGold.copy(alpha = 0.78f))
                .border(1.5.dp, Color.White.copy(alpha = 0.65f), CircleShape)
        )
    }
}

@Composable
private fun ActionIconButton(
    @DrawableRes iconRes: Int,
    contentDesc: String,
    active: Boolean,
    sizeDp: Int,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        color = if (active) SaffronGold.copy(alpha = 0.92f) else TacticalSlate950.copy(alpha = 0.56f),
        shape = CircleShape,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(sizeDp.dp)
            .border(1.2.dp, if (active) Color.White else Color.White.copy(alpha = 0.30f), CircleShape)
            .clickable { onClick() }
            .testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = contentDesc,
                tint = if (active) TacticalSlate950 else Color.White,
                modifier = Modifier.size(23.dp)
            )
        }
    }
}

@Composable
private fun StatBadge(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = Color.LightGray)
        Text(value, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

@Composable
private fun ProgressPill(label: String, progress: Float, color: Color) {
    Surface(color = TacticalSlate950.copy(alpha = 0.82f), shape = RoundedCornerShape(8.dp)) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = color)
            Spacer(Modifier.height(3.dp))
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                color = color,
                trackColor = Color.DarkGray,
                modifier = Modifier.width(120.dp).height(5.dp)
            )
        }
    }
}
