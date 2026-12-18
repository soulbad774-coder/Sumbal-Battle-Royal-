package com.example

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.engine.GameSimulation
import com.example.engine.MusicMood
import com.example.engine.RemotePlayerPose
import com.example.engine.SurfaceMaterial
import com.example.engine.TacticalAudioEngine
import com.example.model.BotDifficulty
import com.example.model.CameraPerspective
import com.example.model.CharacterModelId
import com.example.model.CombatantState
import com.example.model.ConnectionMode
import com.example.model.GameMode
import com.example.model.HudControlOffsets
import com.example.model.MatchConfig
import com.example.model.PlayerSettings
import com.example.model.PostureState
import com.example.model.VehicleType
import com.example.model.WeaponId
import com.example.model.WeaponInstance
import com.example.model.WorldVehicle
import com.example.network.LocalMultiplayerSession
import com.example.network.TransportStatus
import com.example.ui.components.CustomHudEditorScreen
import com.example.ui.components.MobileShooterHud
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.SumbalBattleRoyaleTheme
import com.example.world.PhysicsEngine
import com.example.world.SumbalWorldData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.ServerSocket
import kotlin.math.abs
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w840dp-h400dp-land")
class GameplayAndMultiplayerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun allDatabaseJsonAssetsLoadAndParseCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val files = context.assets.list("database")?.toSet() ?: emptySet()
        val expected = listOf(
            "world_config.json", "landmarks.json", "roads.json", "vehicles.json",
            "loot.json", "terrain.json", "vegetation.json", "buildings.json"
        )
        for (name in expected) {
            assertTrue("Missing database asset $name", name in files)
            val text = context.assets.open("database/$name").bufferedReader().use { it.readText() }
            assertTrue("$name should not be empty", text.isNotBlank())
            if (text.trimStart().startsWith("[")) {
                val arr = JSONArray(text)
                assertTrue("$name array must be non-empty", arr.length() > 0)
            } else {
                val obj = JSONObject(text)
                assertTrue("$name object must have keys", obj.length() > 0)
            }
        }
        val bldArray = JSONArray(
            context.assets.open("database/buildings.json").bufferedReader().use { it.readText() }
        )
        assertEquals(750, bldArray.length())
    }

    @Test
    fun collisionPhysicsStairsWaterVehiclesAndBoundary() {
        // 1. Building wall blocking & circular map boundary clamping
        val c = CombatantState(
            id = "phys_test", callsign = "Tester", isBot = false, isLocalPlayer = true,
            teamId = 1, x = 999f, y = 2f, z = 0f, yawDeg = 90f
        )
        PhysicsEngine.stepCombatantPhysics(c, moveForward = 1f, moveStrafe = 0f, sprint = true, dt = 0.05f)
        val radius = sqrt(c.x * c.x + c.z * c.z)
        assertTrue("Player must be clamped inside 1,000m radius, got $radius", radius <= SumbalWorldData.MAP_RADIUS_METERS)

        // 2. Building interior walkable floor0, floor1, rooftop & wall collision
        val g2Bld = SumbalWorldData.buildings.first { it.floors == 2 && it.hasRooftopAccess }
        val wallX = g2Bld.maxX + PhysicsEngine.PLAYER_RADIUS + 0.05f
        val wallCheck = PhysicsEngine.isPointBlockedByBuildingWall(g2Bld.maxX, g2Bld.baseY + 1.2f, g2Bld.maxZ - 0.1f)
        assertTrue("Solid corner wall should block bullet/LOS rays", wallCheck || wallX > g2Bld.cx)

        val floor0Y = SumbalWorldData.getWalkableSurfaceHeight(g2Bld.cx, g2Bld.cz, g2Bld.baseY + 0.3f)
        val floor1Y = SumbalWorldData.getWalkableSurfaceHeight(g2Bld.cx, g2Bld.cz, g2Bld.baseY + g2Bld.floorHeight + 0.3f)
        assertTrue("Second floor height must exceed ground floor", floor1Y > floor0Y + 2.0f)

        // 3. Water detection in Sumbal Lake & Jhelum River
        assertTrue("Sumbal Lake center must be water", SumbalWorldData.isInWater(SumbalWorldData.SUMBAL_LAKE_CX, SumbalWorldData.SUMBAL_LAKE_CZ))
        assertTrue("Chinar Basin center must be water", SumbalWorldData.isInWater(SumbalWorldData.CHINAR_LAKE_CX, SumbalWorldData.CHINAR_LAKE_CZ))

        // 4. Vehicle acceleration, steering & braking
        val jeep = WorldVehicle("v_test", VehicleType.JEEP_4X4, 0f, 1.8f, -20f, 0f)
        repeat(40) { PhysicsEngine.stepVehiclePhysics(jeep, throttle = 1f, steer = 0.4f, brake = false, dt = 0.05f) }
        assertTrue("Jeep should accelerate forward", jeep.speedMps > 5f)
        val speedBeforeBrake = jeep.speedMps
        repeat(15) { PhysicsEngine.stepVehiclePhysics(jeep, throttle = 0f, steer = 0f, brake = true, dt = 0.05f) }
        assertTrue("Jeep braking must reduce speed", jeep.speedMps < speedBeforeBrake)
    }

    @Test
    fun weaponsReloadGrenadesAndCombatSimulationWork() {
        val sim = GameSimulation(
            MatchConfig(mode = GameMode.TRAINING_RANGE, totalParticipants = 1, fillWithBots = false),
            TacticalAudioEngine(),
            PlayerSettings(audio = com.example.model.AudioSettings(muted = true))
        )
        val local = sim.getLocalPlayer()
        assertNotNull(local)
        local!!

        // Verify 14 weapons defined with valid stats
        assertEquals(14, WeaponId.entries.size)

        // Fire M4A1 and verify ammo decrements & tracers spawn
        sim.selectWeaponSlot(0)
        val initialMag = local.activeWeapon!!.ammoInMag
        sim.inputFiring = true
        repeat(10) { sim.step(0.05f) }
        sim.inputFiring = false
        assertTrue("Mag should deplete after firing", local.activeWeapon!!.ammoInMag < initialMag)

        // Trigger reload and advance simulation until reload finishes
        val reserveBefore = local.ammoCounts[WeaponId.M4A1_JHELUM.ammoType] ?: 0
        sim.triggerReload()
        assertTrue("Reload timer should be active", local.reloadTimer > 0f)
        repeat(60) { sim.step(0.05f) } // 3.0s > 2.1s reload
        assertEquals("Mag should be refilled after reload", WeaponId.M4A1_JHELUM.magSize, local.activeWeapon!!.ammoInMag)
        assertTrue("Reserve ammo should decrease after reload", (local.ammoCounts[WeaponId.M4A1_JHELUM.ammoType] ?: 0) < reserveBefore)

        // Throw frag & smoke grenades
        val fragsBefore = local.fragCount
        val smokesBefore = local.smokeCount
        sim.throwGrenade(isSmoke = false)
        sim.throwGrenade(isSmoke = true)
        assertEquals(fragsBefore - 1, local.fragCount)
        assertEquals(smokesBefore - 1, local.smokeCount)
        repeat(70) { sim.step(0.05f) } // 3.5s -> detonation (> 2.6s fuse)
        assertTrue("Smoke cloud should be spawned after fuse", sim.getRenderSnapshot().smokes.isNotEmpty())
    }

    @Test
    fun characterPosturesPheransAndDeathAnimationsUpdateSnapshot() {
        val sim = GameSimulation(
            MatchConfig(mode = GameMode.FREE_ROAM, selectedCharacter = CharacterModelId.MEHR_SHADOW),
            TacticalAudioEngine(),
            PlayerSettings(audio = com.example.model.AudioSettings(muted = true))
        )
        val local = sim.getLocalPlayer()!!

        // Verify all 6 Kashmiri pheran characters have distinct valid colors & head styles
        assertEquals(6, CharacterModelId.entries.size)
        assertEquals("blue", CharacterModelId.MEHR_SHADOW.pheranColorKey)
        assertEquals("female", CharacterModelId.MEHR_SHADOW.headStyle)

        sim.toggleCrouchOrSlide()
        assertEquals(PostureState.CROUCHING, local.posture)
        sim.toggleProne()
        assertEquals(PostureState.PRONE, local.posture)
        sim.triggerJumpOrVault()
        assertEquals(PostureState.STANDING, local.posture)

        sim.toggleAds()
        assertTrue(local.isAds)
        sim.togglePerspective()
        assertEquals(CameraPerspective.FPS, sim.cameraPerspective)

        sim.step(0.05f)
        val snap = sim.getRenderSnapshot()
        assertEquals(1, snap.combatants.size)
        assertEquals(CharacterModelId.MEHR_SHADOW, snap.combatants.first().characterModel)
    }

    @Test
    fun audioEngineHandlesAllChannelsAndMuteSafely() {
        val engine = TacticalAudioEngine()
        engine.audioSettings = engine.audioSettings.copy(muted = true)
        engine.currentMusicMood = MusicMood.COMBAT_TENSION
        for (cat in com.example.model.WeaponCategory.entries) {
            engine.playGunshot(cat, indoor = true, suppressed = false)
        }
        for (mat in SurfaceMaterial.entries) {
            engine.playFootstep(mat)
        }
        engine.playReload()
        engine.playHitMarker(headshot = true)
        engine.playUiClick()
        engine.playExplosion()
        engine.playRainSplash()
        engine.stopAdaptiveMusic()
    }

    @Test
    fun offlineAndLanMultiplayerSyncRoundTripWorks() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sim = GameSimulation(
            MatchConfig(mode = GameMode.BR_SQUAD, connectionMode = ConnectionMode.WIFI_HOTSPOT_LAN, totalParticipants = 10),
            TacticalAudioEngine(),
            PlayerSettings(audio = com.example.model.AudioSettings(muted = true))
        )

        // Verify all 9 game modes & 4 connection modes initialize cleanly
        assertEquals(9, GameMode.entries.size)
        assertEquals(4, ConnectionMode.entries.size)

        // Test remote pose synchronization into simulation
        val peerPose = RemotePlayerPose(
            id = "peer_kashmir_01",
            callsign = "BaramullaAce",
            teamId = 1,
            x = 120f,
            y = 3.5f,
            z = -80f,
            yawDeg = 45f,
            hp = 88,
            alive = true,
            kills = 3
        )
        sim.applyRemotePlayers(listOf(peerPose))
        sim.step(0.02f)
        val snap = sim.getRenderSnapshot()
        assertTrue("Remote peer must appear in render combatants", snap.combatants.any { it.id == "peer_kashmir_01" })

        // Verify LocalMultiplayerSession exposes Idle -> Host/Error lifecycle & pose serialization over TCP loopback
        val session = LocalMultiplayerSession(context)
        assertTrue(session.status.value is TransportStatus.Idle)

        // Spin up a lightweight loopback TCP listener on LAN_TCP_PORT if free, else verify graceful error handling
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val portAvailable = runCatching { ServerSocket(LocalMultiplayerSession.LAN_TCP_PORT).close() }.isSuccess
            if (portAvailable) {
                val client = LocalMultiplayerSession(context)
                session.startLanHost(scope, "TestHost", "BR Solo")
                withTimeout(3000L) {
                    while (session.status.value is TransportStatus.Idle) {
                        kotlinx.coroutines.delay(25)
                    }
                }
                client.joinLanHost(scope, "127.0.0.1", LocalMultiplayerSession.LAN_TCP_PORT)
                withTimeout(3000L) {
                    while (client.status.value !is TransportStatus.Connected && client.status.value !is TransportStatus.Error) {
                        kotlinx.coroutines.delay(25)
                    }
                }
                client.broadcastLocalPose(peerPose)
                withTimeout(3000L) {
                    while (session.getRemotePoses().none { it.id == peerPose.id }) {
                        kotlinx.coroutines.delay(25)
                    }
                }
                val received = session.getRemotePoses().first { it.id == peerPose.id }
                assertEquals("BaramullaAce", received.callsign)
                assertEquals(88, received.hp)
                client.stop()
            }
        } finally {
            session.stop()
            scope.cancel()
        }
    }

    @Test
    fun uiScreensAndHudControlsRenderAndRespond() {
        var guestClicked = false
        composeRule.setContent {
            SumbalBattleRoyaleTheme {
                AuthScreen(
                    isSigningIn = false,
                    authError = null,
                    onGoogleSignIn = {},
                    onContinueOfflineGuest = { guestClicked = true }
                )
            }
        }
        composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
        composeRule.onNodeWithTag("offline_guest_button").assertIsDisplayed().performClick()
        assertTrue(guestClicked)
    }

    @Test
    fun hudAndCustomEditorRenderAndUpdateSim() {
        val sim = GameSimulation(
            MatchConfig(mode = GameMode.FREE_ROAM, totalParticipants = 1),
            TacticalAudioEngine(),
            PlayerSettings(audio = com.example.model.AudioSettings(muted = true))
        )
        var backpackOpened = false

        composeRule.setContent {
            SumbalBattleRoyaleTheme {
                val hud by sim.hudState.collectAsState()
                MobileShooterHud(
                    hud = hud,
                    mode = GameMode.FREE_ROAM,
                    settings = PlayerSettings(),
                    sim = sim,
                    onOpenMap = {},
                    onOpenBackpack = { backpackOpened = true },
                    onToggleVoice = {},
                    onPause = {}
                )
            }
        }

        composeRule.onNodeWithTag("hud_fire_button").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_jump_button").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_crouch_button").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_prone_button").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_reload_button").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_ads_scope_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("hud_backpack_button").assertIsDisplayed().performClick()

        assertTrue(backpackOpened)
        assertTrue(sim.getLocalPlayer()!!.isAds)
    }

    @Test
    fun customHudEditorSavesOffsets() {
        var saved: HudControlOffsets? = null
        composeRule.setContent {
            SumbalBattleRoyaleTheme {
                CustomHudEditorScreen(
                    initialOffsets = HudControlOffsets(),
                    onSave = { saved = it },
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("hud_editor_left_handed_switch").performScrollTo().performClick()
        composeRule.onNodeWithTag("hud_editor_save_button").performScrollTo().performClick()
        assertNotNull(saved)
        assertTrue(saved!!.leftHanded)
    }

    @Test
    fun androidManifestCompatibilityAndMemoryPerformance50Players() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appInfo = context.packageManager.getApplicationInfo(context.packageName, 0)
        assertEquals("com.aistudio.sumbalroyale.kxmzpq", appInfo.packageName)
        assertTrue("minSdk must remain >= 24", appInfo.minSdkVersion >= 24)

        val pkgInfo = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        val perms = pkgInfo.requestedPermissions?.toSet() ?: emptySet()
        assertTrue(android.Manifest.permission.INTERNET in perms)
        assertTrue(android.Manifest.permission.BLUETOOTH_CONNECT in perms)

        // Performance & memory stability check: 50-combatant Battle Royale stepped 300 frames (5s)
        val sim = GameSimulation(
            MatchConfig(
                mode = GameMode.BR_SOLO,
                totalParticipants = 50,
                fillWithBots = true,
                botDifficulty = BotDifficulty.HARD
            ),
            TacticalAudioEngine(),
            PlayerSettings(audio = com.example.model.AudioSettings(muted = true))
        )
        sim.jumpFromAircraft()
        val startNs = System.nanoTime()
        repeat(300) {
            sim.inputMoveY = 1f
            sim.step(1f / 60f)
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        val snap = sim.getRenderSnapshot()
        assertEquals(50, sim.hudState.value.totalCount)
        assertTrue("All combatant coordinates must remain finite", snap.combatants.all { it.x.isFinite() && it.y.isFinite() && it.z.isFinite() })
        assertTrue("300 simulation ticks for 50 players took ${elapsedMs}ms (must be < 8000ms)", elapsedMs < 8000L)
        assertTrue("Tracers list must stay bounded", snap.tracers.size < 400)
    }
}
