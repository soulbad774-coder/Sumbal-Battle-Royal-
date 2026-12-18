package com.example.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.engine.GameSimulation
import com.example.engine.HudSnapshot
import com.example.engine.MusicMood
import com.example.engine.RemotePlayerPose
import com.example.engine.SumbalRenderer
import com.example.engine.TacticalAudioEngine
import com.example.model.ConnectionMode
import com.example.model.HealingItemType
import com.example.model.MatchResultSummary
import com.example.ui.components.ExpandedSumbalMapOverlay
import com.example.ui.components.MobileShooterHud
import com.example.ui.theme.ArmorEmerald
import com.example.ui.theme.CombatCrimson
import com.example.ui.theme.JhelumBright
import com.example.ui.theme.JhelumTeal
import com.example.ui.theme.SaffronGold
import com.example.ui.theme.TacticalSlate800
import com.example.ui.theme.TacticalSlate900
import com.example.ui.theme.TacticalSlate950
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.SumbalViewModel
import kotlinx.coroutines.isActive

@Composable
fun GamePlayScreen(
    viewModel: SumbalViewModel,
    onMatchFinished: (MatchResultSummary) -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val participants by viewModel.roomParticipants.collectAsState()
    val matchConfig = remember { viewModel.buildMatchConfig() }
    val audio = remember { TacticalAudioEngine() }
    val sim = remember { GameSimulation(matchConfig, audio, settings) }

    var showExpandedMap by remember { mutableStateOf(false) }
    var showBackpack by remember { mutableStateOf(false) }
    var showPauseMenu by remember { mutableStateOf(false) }

    BackHandler {
        when {
            showExpandedMap -> showExpandedMap = false
            showBackpack -> showBackpack = false
            else -> {
                showPauseMenu = !showPauseMenu
                sim.isPaused = showPauseMenu
            }
        }
    }

    LaunchedEffect(settings) {
        sim.updateSettings(settings)
    }

    // Start adaptive background audio during active match
    DisposableEffect(Unit) {
        audio.startAdaptiveMusic(MusicMood.CALM_EXPLORE)
        onDispose {
            audio.stopAdaptiveMusic()
        }
    }

    // Gyroscope Sensor Aiming Listener
    DisposableEffect(settings.gyroEnabled, settings.gyroSensitivity) {
        val sensorMgr = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val gyro = sensorMgr?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(ev: SensorEvent) {
                if (settings.gyroEnabled && !sim.isPaused) {
                    val dYaw = -ev.values[1] * settings.gyroSensitivity * 1.8f
                    val dPitch = ev.values[0] * settings.gyroSensitivity * 1.8f
                    sim.rotateLocalCamera(dYaw, dPitch)
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (settings.gyroEnabled && gyro != null) {
            sensorMgr.registerListener(listener, gyro, SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose {
            sensorMgr?.unregisterListener(listener)
        }
    }

    // VSync-Locked Simulation Loop + Multiplayer Synchronization
    LaunchedEffect(Unit) {
        var lastNs = 0L
        var netAccum = 0f
        while (isActive) {
            withFrameNanos { frameTimeNs ->
                if (lastNs == 0L) {
                    lastNs = frameTimeNs
                    return@withFrameNanos
                }
                val dt = ((frameTimeNs - lastNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                lastNs = frameTimeNs

                sim.step(dt)

                netAccum += dt
                val syncInterval = if (settings.dataSaverMode) 0.25f else 0.12f
                if (netAccum >= syncInterval) {
                    netAccum = 0f
                    val local = sim.getLocalPlayer()
                    if (local != null) {
                        val pose = RemotePlayerPose(
                            id = viewModel.currentUserId ?: "guest_${local.callsign}",
                            callsign = local.callsign,
                            teamId = local.teamId,
                            x = local.x, y = local.y, z = local.z,
                            yawDeg = local.yawDeg, hp = local.hp,
                            alive = local.isAlive, kills = local.kills
                        )
                        when (matchConfig.connectionMode) {
                            ConnectionMode.WIFI_HOTSPOT_LAN, ConnectionMode.BLUETOOTH_NEARBY -> {
                                viewModel.localNetworkSession.broadcastLocalPose(pose)
                                sim.applyRemotePlayers(viewModel.localNetworkSession.getRemotePoses())
                            }
                            ConnectionMode.ONLINE_CLOUD -> {
                                viewModel.syncOnlinePose(pose)
                                val remoteList = participants.filter { it.userId != viewModel.currentUserId }.map {
                                    RemotePlayerPose(it.userId, it.callsign, it.teamId.toInt(), it.posX.toFloat(), it.posY.toFloat(), it.posZ.toFloat(), it.yaw.toFloat(), it.hp.toInt(), it.alive, it.kills.toInt())
                                }
                                sim.applyRemotePlayers(remoteList)
                            }
                            ConnectionMode.OFFLINE_BOTS -> Unit
                        }
                    }
                }
            }
        }
    }

    val hud by sim.hudState.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val glSurfaceView = remember {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(3)
            preserveEGLContextOnPause = true
            setRenderer(
                SumbalRenderer(
                    context = context,
                    getSnapshot = { sim.getRenderSnapshot() },
                    getQuality = { viewModel.settings.value.graphicsQuality },
                    getWeather = { viewModel.settings.value.weatherCondition },
                    getTimeOfDay = { viewModel.settings.value.timeOfDay }
                )
            )
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
    }

    DisposableEffect(lifecycleOwner, glSurfaceView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glSurfaceView.onResume()
                Lifecycle.Event.ON_PAUSE -> glSurfaceView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glSurfaceView.onPause()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 1. Real-time 3D OpenGL ES 3.0 Viewport
        AndroidView(
            factory = { glSurfaceView },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        sim.rotateLocalCamera(dragAmount.x * 0.16f, -dragAmount.y * 0.13f)
                    }
                }
        )

        // 2. Mobile Shooter HUD
        MobileShooterHud(
            hud = hud,
            mode = matchConfig.mode,
            settings = settings,
            sim = sim,
            onOpenMap = { showExpandedMap = true },
            onOpenBackpack = { showBackpack = true },
            onToggleVoice = { viewModel.saveSettings(settings.copy(voiceChatEnabled = !settings.voiceChatEnabled)) },
            onPause = {
                showPauseMenu = true
                sim.isPaused = true
            }
        )

        // 3. Spectating Banner
        if (hud.isSpectating) {
            Surface(
                color = TacticalSlate950.copy(alpha = 0.88f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 168.dp)
            ) {
                Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("SPECTATING: ${hud.spectatingName ?: "Survivor"}", color = SaffronGold, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(10.dp))
                    Button(onClick = { sim.cycleSpectateTarget() }, modifier = Modifier.testTag("spectate_next_button")) { Text("NEXT") }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = { onMatchFinished(sim.finishAndLeaveResult()) }, modifier = Modifier.testTag("spectate_exit_button")) { Text("EXIT") }
                }
            }
        }

        // 4. Expanded Interactive Map Modal
        if (showExpandedMap) {
            ExpandedSumbalMapOverlay(
                hud = hud,
                onSetPin = { sim.customPin = it },
                onClose = { showExpandedMap = false }
            )
        }

        // 5. Backpack Modal
        if (showBackpack) {
            BackpackOverlay(hud = hud, sim = sim, onClose = { showBackpack = false })
        }

        // 6. Pause & Scoreboard Modal
        if (showPauseMenu) {
            PauseOverlay(
                hud = hud,
                onResume = { showPauseMenu = false; sim.isPaused = false },
                onLeaveMatch = { onMatchFinished(sim.finishAndLeaveResult()) }
            )
        }

        // 7. Match Victory / Results Summary Overlay
        hud.matchResult?.let { result ->
            MatchResultOverlay(
                result = result,
                onContinue = { onMatchFinished(result) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BackpackOverlay(hud: HudSnapshot, sim: GameSimulation, onClose: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TacticalSlate950.copy(alpha = 0.85f))
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = TacticalSlate900,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(0.9f)
                .border(1.dp, SaffronGold, RoundedCornerShape(16.dp))
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("TACTICAL BACKPACK (LV ${hud.backpackLevel})", style = MaterialTheme.typography.titleMedium, color = SaffronGold)
                Text("Vest Lv${hud.armorLevel} (${hud.armorDurability}) • Helmet Lv${hud.helmetLevel}", color = JhelumBright, style = MaterialTheme.typography.bodySmall)
                Text("Healing Items:", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HealingItemType.entries.forEach { ht ->
                        val cnt = hud.healBag[ht] ?: 0
                        Button(
                            onClick = { sim.useHealingItem(ht); onClose() },
                            enabled = cnt > 0,
                            colors = ButtonDefaults.buttonColors(containerColor = ArmorEmerald)
                        ) {
                            Text("${ht.label} ($cnt)")
                        }
                    }
                }
                Text("Throwables:", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { sim.throwGrenade(false); onClose() }, enabled = hud.fragCount > 0) {
                        Text("Frag (${hud.fragCount})")
                    }
                    Button(onClick = { sim.throwGrenade(true); onClose() }, enabled = hud.smokeCount > 0) {
                        Text("Smoke (${hud.smokeCount})")
                    }
                }
                Text(
                    text = "Ammo: " + hud.ammoCounts.entries.joinToString(" • ") { "${it.key.label}: ${it.value}" },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth().testTag("close_backpack_button")) { Text("CLOSE") }
            }
        }
    }
}

@Composable
private fun PauseOverlay(hud: HudSnapshot, onResume: () -> Unit, onLeaveMatch: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TacticalSlate950.copy(alpha = 0.88f))
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = TacticalSlate900,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(0.9f)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("MATCH PAUSED • ${hud.currentLocationName}", style = MaterialTheme.typography.titleMedium, color = SaffronGold)
                Text("Live Scoreboard (${hud.aliveCount}/${hud.totalCount} Alive)", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                LazyColumn(modifier = Modifier.height(132.dp)) {
                    items(hud.scoreboard.take(16)) { row ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(row.callsign, color = if (row.alive) TextPrimary else TextSecondary, style = MaterialTheme.typography.bodySmall)
                            Text("Team ${row.teamId} • ${row.kills} Kills", color = SaffronGold, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onResume, colors = ButtonDefaults.buttonColors(containerColor = JhelumTeal), modifier = Modifier.weight(1f).testTag("resume_match_button")) {
                        Text("RESUME", color = TacticalSlate950)
                    }
                    Button(onClick = onLeaveMatch, colors = ButtonDefaults.buttonColors(containerColor = CombatCrimson), modifier = Modifier.weight(1f).testTag("leave_match_button")) {
                        Text("LEAVE MATCH", color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchResultOverlay(result: MatchResultSummary, onContinue: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TacticalSlate950.copy(alpha = 0.92f))
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = TacticalSlate900,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.widthIn(max = 500.dp).fillMaxWidth(0.9f).border(2.dp, if (result.won) SaffronGold else CombatCrimson, RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (result.won) "BOOYAH! SUMBAL CHAMPION" else "ELIMINATED (#${result.placement}/${result.totalPlayers})",
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (result.won) SaffronGold else CombatCrimson,
                    fontWeight = FontWeight.Bold
                )
                Surface(color = TacticalSlate800, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Mode: ${result.mode.title}", color = TextPrimary, style = MaterialTheme.typography.bodySmall)
                        Text("Eliminations: ${result.kills}", color = SaffronGold, style = MaterialTheme.typography.bodySmall)
                        Text("Damage Dealt: ${result.damage}", color = JhelumBright, style = MaterialTheme.typography.bodySmall)
                        Text("Survival Time: ${result.survivalSeconds}s", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        Text("XP Earned: +${result.xpEarned} XP", color = ArmorEmerald, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Button(
                    onClick = onContinue,
                    colors = ButtonDefaults.buttonColors(containerColor = SaffronGold),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("result_continue_button")
                ) {
                    Text("RETURN TO LOBBY", color = TacticalSlate950, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
