package com.example.ui.screens

import android.opengl.GLSurfaceView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.engine.ShowcaseRenderer
import com.example.model.AppLanguage
import com.example.model.BotDifficulty
import com.example.model.CharacterModelId
import com.example.model.ConnectionMode
import com.example.model.GameMode
import com.example.model.PlayerProfile
import com.example.model.TimeOfDay
import com.example.model.UiState
import com.example.model.WeaponSkinId
import com.example.model.WeatherCondition
import com.example.ui.theme.ArmorEmerald
import com.example.ui.theme.JhelumBright
import com.example.ui.theme.JhelumTeal
import com.example.ui.theme.SaffronGold
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalSlate800
import com.example.ui.theme.TacticalSlate900
import com.example.ui.theme.TacticalSlate950
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.SumbalViewModel

enum class HomeTab(val label: String) {
    PLAY("Play"),
    MULTIPLAYER("Squad"),
    ARMORY("Armory"),
    SETTINGS("Settings")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainMenuScreen(
    viewModel: SumbalViewModel,
    currentTab: HomeTab,
    onSelectTab: (HomeTab) -> Unit,
    onLaunchMatch: () -> Unit,
    onOpenHudEditor: () -> Unit,
    onSignOutOrSwitchAccount: () -> Unit
) {
    val profileUi by viewModel.profileState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val selectedMode by viewModel.selectedMode.collectAsState()
    val selectedConn by viewModel.selectedConnection.collectAsState()
    val botCount by viewModel.botFillCount.collectAsState()
    val validationChecks = viewModel.worldValidationReport
    val allValid = validationChecks.all { it.passed }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(TacticalSlate950)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Left Free Fire-style Tactical Navigation Rail
        NavigationRail(
            containerColor = TacticalSlate900,
            modifier = Modifier.fillMaxHeight()
        ) {
            Spacer(Modifier.height(6.dp))
            Image(
                painter = painterResource(id = R.drawable.ic_sumbal_crest),
                contentDescription = "Sumbal Battle Royale Crest",
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(Modifier.height(10.dp))
            HomeTab.entries.forEach { tab ->
                val icon = when (tab) {
                    HomeTab.PLAY -> Icons.Default.PlayArrow
                    HomeTab.MULTIPLAYER -> Icons.Default.Groups
                    HomeTab.ARMORY -> Icons.Default.Person
                    HomeTab.SETTINGS -> Icons.Default.Settings
                }
                NavigationRailItem(
                    selected = currentTab == tab,
                    onClick = { onSelectTab(tab) },
                    icon = { Icon(icon, contentDescription = tab.label) },
                    label = { Text(tab.label, maxLines = 1) },
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = TacticalSlate950,
                        selectedTextColor = SaffronGold,
                        indicatorColor = SaffronGold,
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    ),
                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                )
            }
        }

        // Main Right Content Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            when (currentTab) {
                HomeTab.PLAY -> {
                    val isHindi = settings.language == AppLanguage.HI
                    val profile: PlayerProfile? = (profileUi as? UiState.Success)?.data
                    val activeCharacter = remember(profile?.characterSkin) {
                        enumValues<CharacterModelId>().firstOrNull { it.name == profile?.characterSkin }
                            ?: CharacterModelId.ZAIN_STRIKER
                    }
                    val activeWeaponSkin = remember(profile?.weaponSkin) {
                        enumValues<WeaponSkinId>().firstOrNull { it.name == profile?.weaponSkin }
                            ?: WeaponSkinId.CHINAR_GOLD
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Top Compact Tactical Status Header
                        Surface(
                            color = TacticalSlate900.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, TacticalBorder, RoundedCornerShape(12.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text(
                                            text = profile?.callsign ?: "SumbalRanger",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = SaffronGold,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${profile?.rankTier ?: "Bronze I"} • Lv.${profile?.level ?: 1} • ${if (viewModel.isCloudSignedIn) "Cloud Synced" else "Offline Guest"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Surface(
                                        color = if (allValid) ArmorEmerald.copy(alpha = 0.85f) else SaffronGold,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = if (allValid) "SUMBAL 3D VERIFIED • 750 BLDG • 27 LANDMARKS" else "WORLD DB CHECK",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onSelectTab(HomeTab.SETTINGS) },
                                    modifier = Modifier.testTag("menu_quick_settings")
                                ) {
                                    Icon(Icons.Default.Settings, contentDescription = "Open Settings", tint = TextPrimary)
                                }
                            }
                        }

                        // Split 2-Column Lobby Stage: Left 3D Character Showcase + Right Mode/Matchmaking Panel
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // LEFT STAGE: Live Interactive 3D Operator Showcase
                            LobbyCharacterShowcaseCard(
                                character = activeCharacter,
                                weaponSkin = activeWeaponSkin,
                                onCycleCharacter = {
                                    val entries = CharacterModelId.entries
                                    val next = entries[(entries.indexOf(activeCharacter) + 1) % entries.size]
                                    viewModel.updateLoadout(profile?.callsign ?: "SumbalRanger", next, activeWeaponSkin)
                                },
                                onCycleWeaponSkin = {
                                    val skins = WeaponSkinId.entries
                                    val next = skins[(skins.indexOf(activeWeaponSkin) + 1) % skins.size]
                                    viewModel.updateLoadout(profile?.callsign ?: "SumbalRanger", activeCharacter, next)
                                },
                                modifier = Modifier
                                    .weight(0.44f)
                                    .fillMaxHeight()
                            )

                            // RIGHT STAGE: Mode, Match Setup & DEPLOY CTA
                            Column(
                                modifier = Modifier
                                    .weight(0.56f)
                                    .fillMaxHeight()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // Mode Selection
                                    SectionCard(if (isHindi) "गेम मोड चुनें (Game Mode)" else "1. SELECT GAME MODE") {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            GameMode.entries.forEach { mode ->
                                                val selected = selectedMode == mode
                                                FilterChip(
                                                    selected = selected,
                                                    onClick = { viewModel.selectMode(mode) },
                                                    label = { Text(mode.title) },
                                                    colors = FilterChipDefaults.filterChipColors(
                                                        selectedContainerColor = SaffronGold,
                                                        selectedLabelColor = TacticalSlate950
                                                    ),
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("mode_chip_${mode.name.lowercase()}")
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = selectedMode.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = JhelumBright
                                        )
                                    }

                                    // Connection, Bots, Weather & Time
                                    SectionCard(if (isHindi) "कनेक्शन और मौसम (Match Setup)" else "2. CONNECTION, WEATHER & AI BOTS") {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            ConnectionMode.entries.forEach { conn ->
                                                val icon = when (conn) {
                                                    ConnectionMode.OFFLINE_BOTS -> Icons.Default.SmartToy
                                                    ConnectionMode.ONLINE_CLOUD -> Icons.Default.Cloud
                                                    ConnectionMode.WIFI_HOTSPOT_LAN -> Icons.Default.Wifi
                                                    ConnectionMode.BLUETOOTH_NEARBY -> Icons.Default.Bluetooth
                                                }
                                                FilterChip(
                                                    selected = selectedConn == conn,
                                                    onClick = {
                                                        viewModel.selectConnection(conn)
                                                        if (conn != ConnectionMode.OFFLINE_BOTS) onSelectTab(HomeTab.MULTIPLAYER)
                                                    },
                                                    leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                                    label = { Text(conn.label) },
                                                    colors = FilterChipDefaults.filterChipColors(
                                                        selectedContainerColor = JhelumTeal,
                                                        selectedLabelColor = TacticalSlate950
                                                    ),
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("conn_chip_${conn.name.lowercase()}")
                                                )
                                            }
                                        }

                                        if (selectedMode.isBattleRoyale) {
                                            Spacer(Modifier.height(6.dp))
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("Match Players (Max 50)", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                                                Text("$botCount Combatants", style = MaterialTheme.typography.labelMedium, color = SaffronGold)
                                            }
                                            Slider(
                                                value = botCount.toFloat(),
                                                onValueChange = { viewModel.setBotCount(it.toInt()) },
                                                valueRange = 2f..50f,
                                                colors = SliderDefaults.colors(thumbColor = SaffronGold, activeTrackColor = SaffronGold)
                                            )
                                        }

                                        Spacer(Modifier.height(4.dp))
                                        Text("AI Bot Difficulty", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            BotDifficulty.entries.forEach { diff ->
                                                FilterChip(
                                                    selected = settings.botDifficulty == diff,
                                                    onClick = { viewModel.saveSettings(settings.copy(botDifficulty = diff)) },
                                                    label = { Text(diff.label) },
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("bot_diff_${diff.name.lowercase()}")
                                                )
                                            }
                                        }

                                        Spacer(Modifier.height(4.dp))
                                        Text("Weather & Time of Day", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            WeatherCondition.entries.forEach { w ->
                                                FilterChip(
                                                    selected = settings.weatherCondition == w,
                                                    onClick = { viewModel.saveSettings(settings.copy(weatherCondition = w)) },
                                                    label = { Text(w.label) },
                                                    modifier = Modifier.minimumInteractiveComponentSize()
                                                )
                                            }
                                            TimeOfDay.entries.forEach { tod ->
                                                FilterChip(
                                                    selected = settings.timeOfDay == tod,
                                                    onClick = { viewModel.saveSettings(settings.copy(timeOfDay = tod)) },
                                                    label = { Text(tod.label) },
                                                    modifier = Modifier.minimumInteractiveComponentSize()
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(Modifier.height(8.dp))

                                // Pinned Free Fire-style Gold Start Match CTA
                                Button(
                                    onClick = onLaunchMatch,
                                    colors = ButtonDefaults.buttonColors(containerColor = SaffronGold),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("launch_match_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.DirectionsRun, contentDescription = null, tint = TacticalSlate950)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (isHindi) "मैच शुरू करें — ${selectedMode.title}" else "DEPLOY TO SUMBAL • ${selectedMode.title.uppercase()}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TacticalSlate950,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                }

                HomeTab.MULTIPLAYER -> LobbyMultiplayerScreen(
                    viewModel = viewModel,
                    onStartMatch = onLaunchMatch,
                    modifier = Modifier.fillMaxSize()
                )

                HomeTab.ARMORY -> LoadoutAndProfileScreen(
                    viewModel = viewModel,
                    onSignOutOrSwitch = onSignOutOrSwitchAccount,
                    modifier = Modifier.fillMaxSize()
                )

                HomeTab.SETTINGS -> SettingsAndDiagnosticsScreen(
                    viewModel = viewModel,
                    onOpenHudEditor = onOpenHudEditor,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun LobbyCharacterShowcaseCard(
    character: CharacterModelId,
    weaponSkin: WeaponSkinId,
    onCycleCharacter: () -> Unit,
    onCycleWeaponSkin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val charState by rememberUpdatedState(character)
    val skinState by rememberUpdatedState(weaponSkin)
    var dragYawDeg by remember { mutableFloatStateOf(0f) }

    val showcaseView = remember {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(3)
            preserveEGLContextOnPause = true
            setRenderer(
                ShowcaseRenderer(
                    context = context,
                    getCharacter = { charState },
                    getWeaponSkin = { skinState },
                    getExtraYawDeg = { dragYawDeg }
                )
            )
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
    }

    DisposableEffect(lifecycleOwner, showcaseView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> showcaseView.onResume()
                Lifecycle.Event.ON_PAUSE -> showcaseView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            showcaseView.onPause()
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .border(1.5.dp, SaffronGold.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .background(TacticalSlate900)
    ) {
        AndroidView(
            factory = { showcaseView },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        dragYawDeg = (dragYawDeg + dragAmount * 0.45f) % 360f
                    }
                }
        )

        // Subtle vignette so text badges stay razor-sharp over the 3D viewport
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            TacticalSlate950.copy(alpha = 0.55f),
                            Color.Transparent,
                            TacticalSlate950.copy(alpha = 0.78f)
                        )
                    )
                )
        )

        // Top-left Character Badge
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text(
                text = character.displayName.uppercase(),
                style = MaterialTheme.typography.titleSmall,
                color = SaffronGold,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "${character.gender} Operator • Drag 360°",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }

        // Bottom Quick-Switch Bar (Character & Weapon Finish)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                onClick = onCycleCharacter,
                color = TacticalSlate900.copy(alpha = 0.85f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .border(1.dp, JhelumTeal.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                    .testTag("showcase_cycle_char")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = "Switch Operator", tint = JhelumBright, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Operator", style = MaterialTheme.typography.labelMedium, color = TextPrimary, maxLines = 1)
                }
            }
            Surface(
                onClick = onCycleWeaponSkin,
                color = TacticalSlate900.copy(alpha = 0.85f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .border(1.dp, SaffronGold.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                    .testTag("showcase_cycle_skin")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = "Switch Weapon Skin", tint = SaffronGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(weaponSkin.label, style = MaterialTheme.typography.labelMedium, color = SaffronGold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun SectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        color = TacticalSlate900,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, TacticalSlate800, RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = SaffronGold)
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}
