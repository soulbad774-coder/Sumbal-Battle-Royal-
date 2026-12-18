package com.example.engine

import com.example.model.ActiveGrenade
import com.example.model.AirdropCrate
import com.example.model.AmmoType
import com.example.model.BotDifficulty
import com.example.model.BulletTracer
import com.example.model.CameraPerspective
import com.example.model.CharacterModelId
import com.example.model.CombatantState
import com.example.model.DamageDirectionIndicator
import com.example.model.FireMode
import com.example.model.GameMode
import com.example.model.GripType
import com.example.model.HealingItemType
import com.example.model.HitMarkerEvent
import com.example.model.KillFeedEntry
import com.example.model.LootKind
import com.example.model.MapPin
import com.example.model.MatchConfig
import com.example.model.MatchResultSummary
import com.example.model.MuzzleType
import com.example.model.PlayerSettings
import com.example.model.PostureState
import com.example.model.SafeZoneState
import com.example.model.ScopeType
import com.example.model.SmokeCloud
import com.example.model.WeaponCategory
import com.example.model.WeaponId
import com.example.model.WeaponInstance
import com.example.model.WeaponSkinId
import com.example.model.WorldLootItem
import com.example.model.WorldVehicle
import com.example.world.PhysicsEngine
import com.example.world.SumbalWorldData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class MiniMapMarker(
    val id: String,
    val x: Float,
    val z: Float,
    val yawDeg: Float,
    val isLocal: Boolean,
    val isTeammate: Boolean,
    val isAlive: Boolean
)

data class HudSnapshot(
    val matchElapsedSeconds: Float = 0f,
    val countdownSeconds: Float = 0f,
    val inAircraft: Boolean = false,
    val canJumpFromAircraft: Boolean = false,
    val hp: Int = 100,
    val maxHp: Int = 100,
    val armorLevel: Int = 0,
    val armorDurability: Int = 0,
    val helmetLevel: Int = 0,
    val backpackLevel: Int = 1,
    val posture: PostureState = PostureState.STANDING,
    val cameraPerspective: CameraPerspective = CameraPerspective.TPS,
    val isAds: Boolean = false,
    val activeScope: ScopeType = ScopeType.IRON,
    val activeSlot: Int = 0,
    val weaponSlots: List<WeaponInstance?> = emptyList(),
    val reserveAmmo: Int = 0,
    val ammoCounts: Map<AmmoType, Int> = emptyMap(),
    val healBag: Map<HealingItemType, Int> = emptyMap(),
    val fragCount: Int = 0,
    val smokeCount: Int = 0,
    val isReloading: Boolean = false,
    val reloadProgress: Float = 0f,
    val isHealing: Boolean = false,
    val healingProgress: Float = 0f,
    val aliveCount: Int = 0,
    val totalCount: Int = 0,
    val kills: Int = 0,
    val damageDealt: Int = 0,
    val teamAScore: Int = 0,
    val teamBScore: Int = 0,
    val targetScore: Int = 0,
    val inBlueZone: Boolean = false,
    val isIndoor: Boolean = false,
    val fpsEstimate: Int = 60,
    val currentLocationName: String = "Sumbal",
    val nearbyLoot: List<WorldLootItem> = emptyList(),
    val nearbyVehicle: WorldVehicle? = null,
    val drivingVehicle: WorldVehicle? = null,
    val localX: Float = 0f,
    val localY: Float = 0f,
    val localZ: Float = 0f,
    val localYawDeg: Float = 0f,
    val safeZone: SafeZoneState = SafeZoneState(),
    val mapMarkers: List<MiniMapMarker> = emptyList(),
    val airdrops: List<AirdropCrate> = emptyList(),
    val customPin: MapPin? = null,
    val killFeed: List<KillFeedEntry> = emptyList(),
    val hitMarker: HitMarkerEvent? = null,
    val damageIndicator: DamageDirectionIndicator? = null,
    val isSpectating: Boolean = false,
    val spectatingName: String? = null,
    val matchResult: MatchResultSummary? = null,
    val aimAssistLocked: Boolean = false,
    val scoreboard: List<ScoreboardRow> = emptyList()
)

data class ScoreboardRow(
    val id: String,
    val callsign: String,
    val teamId: Int,
    val kills: Int,
    val alive: Boolean,
    val isBot: Boolean
)

data class RemotePlayerPose(
    val id: String,
    val callsign: String,
    val teamId: Int,
    val x: Float,
    val y: Float,
    val z: Float,
    val yawDeg: Float,
    val hp: Int,
    val alive: Boolean,
    val kills: Int
)

class GameSimulation(
    private val config: MatchConfig,
    private val audio: TacticalAudioEngine,
    private var settings: PlayerSettings
) {
    private val combatants = CopyOnWriteArrayList<CombatantState>()
    private val vehicles = CopyOnWriteArrayList<WorldVehicle>()
    private val lootItems = CopyOnWriteArrayList<WorldLootItem>()
    private val airdrops = CopyOnWriteArrayList<AirdropCrate>()
    private val tracers = CopyOnWriteArrayList<BulletTracer>()
    private val grenades = CopyOnWriteArrayList<ActiveGrenade>()
    private val smokes = CopyOnWriteArrayList<SmokeCloud>()
    private val killFeed = CopyOnWriteArrayList<KillFeedEntry>()

    private var safeZone = SafeZoneState()
    private var inAircraft = config.mode.isBattleRoyale
    private var aircraftX = -760f
    private var aircraftY = 250f
    private var aircraftZ = 780f
    private var aircraftYawDeg = 138f // Southeast flight path across Srinagar-Sumbal Rd toward Sumbal Town
    private var countdownSeconds = when {
        config.mode.isBattleRoyale -> 4f
        config.mode.isArenaTdm -> 3f
        else -> 0f
    }
    private var matchElapsedSeconds = 0f
    private var nextAirdropTime = 55f
    private var nextEntityId = 1L
    private var zoneDamageAccum = 0f

    private var teamAScore = 0
    private var teamBScore = 0

    // Player live input state
    @Volatile var inputMoveX = 0f
    @Volatile var inputMoveY = 0f
    @Volatile var inputSprint = false
    @Volatile var inputFiring = false
    @Volatile var cameraPerspective = settings.defaultCameraPerspective
    @Volatile var customPin: MapPin? = null
    @Volatile var isPaused = false

    private var lastHitMarker: HitMarkerEvent? = null
    private var lastDamageIndicator: DamageDirectionIndicator? = null
    private var spectateTargetId: String? = null
    private var matchResult: MatchResultSummary? = null
    private var footstepAccum = 0f
    private var rainSoundAccum = 0f
    private var aimAssistLocked = false
    private var fpsSmoothed = 60f
    private var hudAccum = 0f
    @Volatile private var forceHudPublish = true

    private val _hudState = MutableStateFlow(HudSnapshot())
    val hudState: StateFlow<HudSnapshot> = _hudState.asStateFlow()

    @Volatile
    private var cachedRenderSnapshot = RenderSnapshot()

    init {
        audio.audioSettings = settings.audio
        setupMatch()
    }

    fun updateSettings(newSettings: PlayerSettings) {
        settings = newSettings
        audio.audioSettings = newSettings.audio
    }

    fun getRenderSnapshot(): RenderSnapshot = cachedRenderSnapshot

    private fun setupMatch() {
        combatants.clear()
        vehicles.clear()
        lootItems.clear()
        airdrops.clear()
        tracers.clear()
        grenades.clear()
        smokes.clear()
        killFeed.clear()

        SumbalWorldData.vehicleSpawns.forEachIndexed { idx, sp ->
            val y = SumbalWorldData.getRawTerrainHeight(sp.x, sp.z)
            vehicles.add(WorldVehicle("veh_$idx", sp.type, sp.x, y, sp.z, sp.yawDeg))
        }

        spawnCategoryBuildingLoot()

        when {
            config.mode.isBattleRoyale -> setupBattleRoyale()
            config.mode.isArenaTdm -> setupTeamArena()
            config.mode == GameMode.FREE_ROAM -> setupFreeRoam()
            config.mode == GameMode.TRAINING_RANGE -> setupTrainingRange()
        }
        publishSnapshots()
    }

    private fun spawnCategoryBuildingLoot() {
        val rng = Random(4242)
        val scopes = listOf(ScopeType.RED_DOT, ScopeType.SCOPE_2X, ScopeType.SCOPE_4X, ScopeType.SCOPE_8X)

        SumbalWorldData.buildings.forEachIndexed { bIdx, b ->
            // Spawn 1..2 items per building across all 750 buildings following Section 12 category loot tables
            val itemCount = if (b.majorInterior && b.floors == 2) 2 else 1
            for (i in 0 until itemCount) {
                val lx = b.cx + (rng.nextFloat() - 0.5f) * (b.width * 0.55f)
                val lz = b.cz + (rng.nextFloat() - 0.5f) * (b.depth * 0.55f)
                val onSecond = b.floors == 2 && i == 1
                val ly = b.baseY + (if (onSecond) b.floorHeight + 0.16f else 0.16f)
                val roll = rng.nextFloat()

                val item = when (b.category) {
                    SumbalWorldData.BuildingCategory.HOSPITAL_PUBLIC -> when {
                        roll < 0.60f -> WorldLootItem("loot_${bIdx}_$i", LootKind.HEAL, lx, ly, lz, HealingItemType.MEDKIT.label, healType = HealingItemType.MEDKIT)
                        roll < 0.85f -> WorldLootItem("loot_${bIdx}_$i", LootKind.ARMOR_VEST, lx, ly, lz, "Armor Vest Lv2", level = 2)
                        else -> WorldLootItem("loot_${bIdx}_$i", LootKind.WEAPON, lx, ly, lz, WeaponId.SCAR_KASHMIR.displayName, weaponId = WeaponId.SCAR_KASHMIR, ammoType = AmmoType.AMMO_556, ammoCount = 60)
                    }
                    SumbalWorldData.BuildingCategory.WAREHOUSE_INDUSTRIAL -> when {
                        roll < 0.45f -> {
                            val w = listOf(WeaponId.AK47_CHINAR, WeaponId.M1887_BREAKER, WeaponId.KAR98_RIDGE).random(rng)
                            WorldLootItem("loot_${bIdx}_$i", LootKind.WEAPON, lx, ly, lz, w.displayName, weaponId = w, ammoType = w.ammoType, ammoCount = w.magSize * 2)
                        }
                        roll < 0.75f -> WorldLootItem("loot_${bIdx}_$i", LootKind.ARMOR_VEST, lx, ly, lz, "Armor Vest Lv3", level = 3)
                        else -> WorldLootItem("loot_${bIdx}_$i", LootKind.HELMET, lx, ly, lz, "Helmet Lv2", level = 2)
                    }
                    SumbalWorldData.BuildingCategory.EDUCATIONAL -> when {
                        roll < 0.45f -> {
                            val w = listOf(WeaponId.M4A1_JHELUM, WeaponId.SCAR_KASHMIR, WeaponId.UMP45_SUMBAL).random(rng)
                            WorldLootItem("loot_${bIdx}_$i", LootKind.WEAPON, lx, ly, lz, w.displayName, weaponId = w, ammoType = w.ammoType, ammoCount = w.magSize * 2)
                        }
                        roll < 0.75f -> WorldLootItem("loot_${bIdx}_$i", LootKind.BACKPACK, lx, ly, lz, "Backpack Lv2", level = 2)
                        else -> WorldLootItem("loot_${bIdx}_$i", LootKind.ATTACHMENT, lx, ly, lz, ScopeType.SCOPE_2X.label, scopeType = ScopeType.SCOPE_2X)
                    }
                    SumbalWorldData.BuildingCategory.GROCERY_RETAIL -> when {
                        roll < 0.55f -> {
                            val h = listOf(HealingItemType.BANDAGE, HealingItemType.ENERGY_DRINK).random(rng)
                            WorldLootItem("loot_${bIdx}_$i", LootKind.HEAL, lx, ly, lz, h.label, healType = h)
                        }
                        else -> WorldLootItem("loot_${bIdx}_$i", LootKind.AMMO, lx, ly, lz, "9mm x30", ammoType = AmmoType.AMMO_9MM, ammoCount = 30)
                    }
                    SumbalWorldData.BuildingCategory.UTILITY -> when {
                        roll < 0.50f -> {
                            val sc = scopes.random(rng)
                            WorldLootItem("loot_${bIdx}_$i", LootKind.ATTACHMENT, lx, ly, lz, sc.label, scopeType = sc)
                        }
                        else -> WorldLootItem("loot_${bIdx}_$i", LootKind.WEAPON, lx, ly, lz, WeaponId.KAR98_RIDGE.displayName, weaponId = WeaponId.KAR98_RIDGE, ammoType = AmmoType.AMMO_762, ammoCount = 15)
                    }
                    else -> when {
                        roll < 0.42f -> {
                            val w = listOf(WeaponId.M4A1_JHELUM, WeaponId.AK47_CHINAR, WeaponId.MP40_SONAWARI, WeaponId.SPAS12_GUARD, WeaponId.DESERT_EAGLE).random(rng)
                            WorldLootItem("loot_${bIdx}_$i", LootKind.WEAPON, lx, ly, lz, w.displayName, weaponId = w, ammoType = w.ammoType, ammoCount = w.magSize * 2)
                        }
                        roll < 0.65f -> {
                            val a = AmmoType.entries.filter { it != AmmoType.AMMO_NONE }.random(rng)
                            WorldLootItem("loot_${bIdx}_$i", LootKind.AMMO, lx, ly, lz, "${a.label} x30", ammoType = a, ammoCount = 30)
                        }
                        roll < 0.82f -> {
                            val h = listOf(HealingItemType.BANDAGE, HealingItemType.MEDKIT).random(rng)
                            WorldLootItem("loot_${bIdx}_$i", LootKind.HEAL, lx, ly, lz, h.label, healType = h)
                        }
                        else -> {
                            val g = if (rng.nextBoolean()) GripType.VERTICAL else GripType.ANGLED
                            WorldLootItem("loot_${bIdx}_$i", LootKind.ATTACHMENT, lx, ly, lz, g.label, gripType = g)
                        }
                    }
                }
                lootItems.add(item)
            }
        }
    }

    private fun setupBattleRoyale() {
        inAircraft = true
        aircraftX = -620f
        aircraftZ = 820f
        aircraftY = 250f
        aircraftYawDeg = 138f // NW -> SE across Sumbal
        safeZone = SafeZoneState(
            phase = 1,
            currentCenterX = 0f,
            currentCenterZ = 0f,
            currentRadius = 980f,
            targetCenterX = (Random.nextFloat() - 0.5f) * 260f,
            targetCenterZ = (Random.nextFloat() - 0.5f) * 260f,
            targetRadius = 600f,
            phaseTimerSeconds = 40f
        )

        combatants.add(
            CombatantState(
                id = "local_player",
                callsign = config.playerCallsign,
                isBot = false,
                isLocalPlayer = true,
                teamId = config.localTeamId,
                x = aircraftX, y = aircraftY, z = aircraftZ,
                yawDeg = aircraftYawDeg,
                posture = PostureState.SKYDIVING,
                characterModel = config.selectedCharacter,
                weaponSkin = config.selectedWeaponSkin
            )
        )

        val totalSlots = config.totalParticipants.coerceIn(2, 50)
        if (config.fillWithBots) {
            val botNames = listOf(
                "ChinarWolf", "JhelumHawk", "SumbalFox", "InderkoteAce", "OrchardGhost",
                "WillowViper", "PoplarScout", "RidgeSniper", "MistHunter", "ValleyBlade"
            )
            for (i in 1 until totalSlots) {
                val teamId = if (config.mode.isTeamMode) (i / config.mode.teamSize) + 1 else i + 1
                combatants.add(
                    CombatantState(
                        id = "bot_$i",
                        callsign = "[BOT] ${botNames[i % botNames.size]}#$i",
                        isBot = true,
                        isLocalPlayer = false,
                        teamId = teamId,
                        x = aircraftX, y = aircraftY, z = aircraftZ,
                        yawDeg = Random.nextFloat() * 360f,
                        posture = PostureState.SKYDIVING,
                        characterModel = CharacterModelId.entries[i % CharacterModelId.entries.size],
                        botDecisionTimer = 0.8f + (i % 12) * 0.65f
                    )
                )
            }
        }
    }

    private fun setupTeamArena() {
        inAircraft = false
        val arenaCenter = when (config.mode) {
            GameMode.TDM_1V1 -> 0f to 0f              // Watchtower Cross
            GameMode.TDM_2V2 -> -200f to -145f      // Playground Sumbal Inderkote
            GameMode.TDM_3V3 -> -725f to 290f       // Hallmark International School
            else -> 860f to -160f                   // Main Sumbal Town
        }
        safeZone = SafeZoneState(
            phase = 1,
            currentCenterX = arenaCenter.first,
            currentCenterZ = arenaCenter.second,
            currentRadius = 190f,
            targetCenterX = arenaCenter.first,
            targetCenterZ = arenaCenter.second,
            targetRadius = 190f,
            phaseTimerSeconds = 300f
        )

        val perTeam = config.mode.teamSize
        for (team in 1..2) {
            for (slot in 0 until perTeam) {
                val isLocal = team == 1 && slot == 0
                val offsetZ = if (team == 1) -72f else 72f
                val offsetX = (slot - (perTeam - 1) * 0.5f) * 14f
                val sx = arenaCenter.first + offsetX
                val sz = arenaCenter.second + offsetZ
                val sy = SumbalWorldData.getWalkableSurfaceHeight(sx, sz, 20f)
                val primaryW = if (slot % 2 == 0) WeaponId.M4A1_JHELUM else WeaponId.AK47_CHINAR
                val secondaryW = if (slot % 3 == 0) WeaponId.KAR98_RIDGE else WeaponId.MP40_SONAWARI
                combatants.add(
                    CombatantState(
                        id = if (isLocal) "local_player" else "bot_t${team}_$slot",
                        callsign = if (isLocal) config.playerCallsign else "[BOT] Squad${team}_$slot",
                        isBot = !isLocal,
                        isLocalPlayer = isLocal,
                        teamId = team,
                        x = sx, y = sy, z = sz,
                        yawDeg = if (team == 1) 0f else 180f,
                        armorLevel = 2, armorDurability = 150,
                        helmetLevel = 2, helmetDurability = 100,
                        characterModel = if (isLocal) config.selectedCharacter else CharacterModelId.entries[(team + slot) % CharacterModelId.entries.size],
                        weaponSkin = if (isLocal) config.selectedWeaponSkin else WeaponSkinId.FACTORY_MATTE,
                        weaponSlots = arrayOf(
                            WeaponInstance(primaryW, scope = ScopeType.RED_DOT, grip = GripType.VERTICAL),
                            WeaponInstance(secondaryW),
                            WeaponInstance(WeaponId.TACTICAL_KNIFE)
                        )
                    )
                )
            }
        }
    }

    private fun setupFreeRoam() {
        inAircraft = false
        val sx = 0f
        val sz = -25f // Watchtower Cross facing North (+Z)
        val sy = SumbalWorldData.getWalkableSurfaceHeight(sx, sz, 10f)
        safeZone = SafeZoneState(phase = 1, currentCenterX = 0f, currentCenterZ = 0f, currentRadius = 1000f, targetRadius = 1000f, phaseTimerSeconds = 999f)
        combatants.add(
            CombatantState(
                id = "local_player",
                callsign = config.playerCallsign,
                isBot = false,
                isLocalPlayer = true,
                teamId = 1,
                x = sx, y = sy, z = sz,
                yawDeg = 0f,
                armorLevel = 2, armorDurability = 150,
                helmetLevel = 2, helmetDurability = 100,
                characterModel = config.selectedCharacter,
                weaponSkin = config.selectedWeaponSkin,
                weaponSlots = arrayOf(
                    WeaponInstance(WeaponId.M4A1_JHELUM, scope = ScopeType.SCOPE_2X, grip = GripType.VERTICAL),
                    WeaponInstance(WeaponId.AWM_PEAK, scope = ScopeType.SCOPE_8X),
                    WeaponInstance(WeaponId.TACTICAL_KNIFE)
                )
            )
        )
    }

    private fun setupTrainingRange() {
        inAircraft = false
        val cx = -720f
        val cz = -335f // Khumani Cricket Play Ground
        val sy = SumbalWorldData.getWalkableSurfaceHeight(cx, cz - 35f, 10f)
        safeZone = SafeZoneState(phase = 1, currentCenterX = cx, currentCenterZ = cz, currentRadius = 160f, targetRadius = 160f, phaseTimerSeconds = 999f)
        combatants.add(
            CombatantState(
                id = "local_player",
                callsign = config.playerCallsign,
                isBot = false,
                isLocalPlayer = true,
                teamId = 1,
                x = cx, y = sy, z = cz - 35f,
                yawDeg = 0f, // Facing North across the pitch
                armorLevel = 3, armorDurability = 200,
                helmetLevel = 3, helmetDurability = 150,
                characterModel = config.selectedCharacter,
                weaponSkin = config.selectedWeaponSkin,
                weaponSlots = arrayOf(
                    WeaponInstance(WeaponId.M4A1_JHELUM, scope = ScopeType.SCOPE_2X, grip = GripType.VERTICAL),
                    WeaponInstance(WeaponId.AWM_PEAK, scope = ScopeType.SCOPE_8X),
                    WeaponInstance(WeaponId.TACTICAL_KNIFE)
                ),
                ammoCounts = mutableMapOf(
                    AmmoType.AMMO_556 to 300,
                    AmmoType.AMMO_762 to 300,
                    AmmoType.AMMO_9MM to 300,
                    AmmoType.AMMO_12G to 120,
                    AmmoType.AMMO_300 to 100
                )
            )
        )

        // 5 Moving Range Dummy Bots across Khumani Cricket Ground
        for (i in 0 until 5) {
            val tx = cx - 24f + i * 12f
            val tz = cz + 5f + i * 10f
            val ty = SumbalWorldData.getWalkableSurfaceHeight(tx, tz, 10f)
            combatants.add(
                CombatantState(
                    id = "range_target_$i",
                    callsign = "[TARGET] #${i + 1} (${15 + i * 10}m)",
                    isBot = true,
                    isLocalPlayer = false,
                    teamId = 2,
                    x = tx, y = ty, z = tz,
                    yawDeg = 180f,
                    hp = 120, maxHp = 120,
                    characterModel = CharacterModelId.AARAV_WARDEN,
                    botTargetX = tx, botTargetZ = tz
                )
            )
        }
    }

    fun getLocalPlayer(): CombatantState? = combatants.firstOrNull { it.isLocalPlayer }

    fun rotateLocalCamera(deltaYawDeg: Float, deltaPitchDeg: Float) {
        val local = getLocalPlayer() ?: return
        if (local.isAlive) {
            val sens = when {
                local.isAds && (local.activeScope == ScopeType.SCOPE_4X || local.activeScope == ScopeType.SCOPE_8X) -> settings.scopeSensitivity
                local.isAds -> settings.adsSensitivity
                else -> settings.generalSensitivity
            }
            local.yawDeg = (local.yawDeg + deltaYawDeg * sens) % 360f
            local.pitchDeg = (local.pitchDeg + deltaPitchDeg * sens).coerceIn(-75f, 75f)
        }
    }

    fun jumpFromAircraft() {
        val local = getLocalPlayer() ?: return
        if (!inAircraft) return
        inAircraft = false
        local.x = aircraftX
        local.y = aircraftY - 4f
        local.z = aircraftZ
        local.posture = PostureState.SKYDIVING
        forceHudPublish = true
    }

    fun toggleDeployParachute() {
        val local = getLocalPlayer() ?: return
        if (local.posture == PostureState.SKYDIVING) {
            local.posture = PostureState.PARACHUTING
            forceHudPublish = true
        }
    }

    fun togglePerspective() {
        cameraPerspective = if (cameraPerspective == CameraPerspective.TPS) CameraPerspective.FPS else CameraPerspective.TPS
        audio.playUiClick()
        forceHudPublish = true
    }

    fun toggleAds() {
        val local = getLocalPlayer() ?: return
        if (!local.isAlive || inAircraft || local.posture == PostureState.DRIVING) return
        local.isAds = !local.isAds
        local.activeScope = local.activeWeapon?.scope ?: ScopeType.IRON
        forceHudPublish = true
    }

    fun triggerJumpOrVault() {
        val local = getLocalPlayer() ?: return
        if (inAircraft) jumpFromAircraft() else PhysicsEngine.triggerJumpOrVault(local)
        forceHudPublish = true
    }

    fun toggleCrouchOrSlide() {
        val local = getLocalPlayer() ?: return
        if (!local.isAlive || inAircraft || local.posture == PostureState.DRIVING) return
        val speed = sqrt(local.vx * local.vx + local.vz * local.vz)
        local.posture = when {
            local.posture == PostureState.STANDING && speed > 5.8f -> {
                local.slideTimer = 0.72f
                PostureState.SLIDING
            }
            local.posture == PostureState.CROUCHING -> PostureState.STANDING
            else -> PostureState.CROUCHING
        }
        forceHudPublish = true
    }

    fun toggleProne() {
        val local = getLocalPlayer() ?: return
        if (!local.isAlive || inAircraft || local.posture == PostureState.DRIVING) return
        local.posture = if (local.posture == PostureState.PRONE) PostureState.STANDING else PostureState.PRONE
        forceHudPublish = true
    }

    fun selectWeaponSlot(slot: Int) {
        val local = getLocalPlayer() ?: return
        if (slot in 0..2 && local.weaponSlots[slot] != null) {
            local.activeSlot = slot
            local.reloadTimer = 0f
            local.isAds = false
            local.activeScope = local.activeWeapon?.scope ?: ScopeType.IRON
            audio.playUiClick()
            forceHudPublish = true
        }
    }

    fun triggerReload() {
        val local = getLocalPlayer() ?: return
        val w = local.activeWeapon ?: return
        if (local.reloadTimer > 0f || w.ammoInMag >= w.maxMag) return
        val reserve = local.ammoCounts[w.weaponId.ammoType] ?: 0
        if (reserve <= 0 && w.weaponId.ammoType != AmmoType.AMMO_NONE) return
        local.reloadTimer = w.weaponId.reloadSeconds
        local.isAds = false
        audio.playReload()
        forceHudPublish = true
    }

    fun useHealingItem(type: HealingItemType) {
        val local = getLocalPlayer() ?: return
        if (!local.isAlive || local.hp >= local.maxHp) return
        val count = local.healBag[type] ?: 0
        if (count <= 0) return
        local.activeHealItem = type
        local.healTimer = type.useSeconds
        forceHudPublish = true
    }

    fun throwGrenade(isSmoke: Boolean) {
        val local = getLocalPlayer() ?: return
        if (!local.isAlive || inAircraft) return
        if (isSmoke && local.smokeCount <= 0) return
        if (!isSmoke && local.fragCount <= 0) return
        if (isSmoke) local.smokeCount-- else local.fragCount--

        val pr = Math.toRadians((local.pitchDeg + 18f).coerceIn(-40f, 65f).toDouble()).toFloat()
        val cosP = cos(pr)
        val speed = 21f
        grenades.add(
            ActiveGrenade(
                id = nextEntityId++,
                x = local.x,
                y = local.y + 1.5f,
                z = local.z,
                vx = PhysicsEngine.forwardX(local.yawDeg) * cosP * speed,
                vy = sin(pr) * speed,
                vz = PhysicsEngine.forwardZ(local.yawDeg) * cosP * speed,
                isSmoke = isSmoke,
                ownerId = local.id
            )
        )
        audio.playGunshot(WeaponCategory.THROWABLE)
        forceHudPublish = true
    }

    fun interactWithNearby() {
        val local = getLocalPlayer() ?: return
        if (!local.isAlive || inAircraft) return

        if (local.posture == PostureState.DRIVING && local.vehicleId != null) {
            val v = vehicles.firstOrNull { it.id == local.vehicleId }
            if (v != null) {
                v.driverId = null
                v.passengerIds.remove(local.id)
                local.x = v.x + 2.2f
                local.z = v.z
                local.y = SumbalWorldData.getWalkableSurfaceHeight(local.x, local.z, v.y + 1f)
            }
            local.vehicleId = null
            local.seatIndex = -1
            local.posture = PostureState.STANDING
            forceHudPublish = true
            return
        }

        val nearV = findNearbyVehicle(local)
        if (nearV != null && nearV.hp > 0) {
            if (nearV.driverId == null) {
                nearV.driverId = local.id
                local.vehicleId = nearV.id
                local.seatIndex = 0
                local.posture = PostureState.DRIVING
                local.isAds = false
                forceHudPublish = true
                return
            } else if (nearV.passengerIds.size < nearV.type.seats - 1) {
                nearV.passengerIds.add(local.id)
                local.vehicleId = nearV.id
                local.seatIndex = nearV.passengerIds.size
                local.posture = PostureState.DRIVING
                forceHudPublish = true
                return
            }
        }

        val nearLoot = findNearbyLoot(local).firstOrNull()
        if (nearLoot != null) {
            collectLootItem(local, nearLoot)
            forceHudPublish = true
        }
    }

    fun pickupSpecificLoot(lootId: String) {
        val local = getLocalPlayer() ?: return
        val item = lootItems.firstOrNull { it.id == lootId && !it.collected } ?: return
        collectLootItem(local, item)
        forceHudPublish = true
    }

    private fun collectLootItem(c: CombatantState, item: WorldLootItem) {
        val idx = lootItems.indexOfFirst { it.id == item.id }
        if (idx >= 0) lootItems[idx] = item.copy(collected = true)

        when (item.kind) {
            LootKind.WEAPON -> {
                val wid = item.weaponId ?: return
                val slot = if (wid.category == WeaponCategory.PISTOL || wid.category == WeaponCategory.MELEE) 2
                else if (c.weaponSlots[0] == null || c.weaponSlots[0]?.weaponId == WeaponId.USP_TACTICAL) 0
                else if (c.weaponSlots[1] == null) 1
                else c.activeSlot.coerceIn(0, 1)
                c.weaponSlots[slot] = WeaponInstance(wid)
                c.activeSlot = slot
                c.ammoCounts[wid.ammoType] = (c.ammoCounts[wid.ammoType] ?: 0) + item.ammoCount
            }
            LootKind.AMMO -> {
                val at = item.ammoType ?: return
                c.ammoCounts[at] = (c.ammoCounts[at] ?: 0) + item.ammoCount
            }
            LootKind.HEAL -> {
                val ht = item.healType ?: return
                c.healBag[ht] = (c.healBag[ht] ?: 0) + 1
            }
            LootKind.ARMOR_VEST -> if (item.level >= c.armorLevel) {
                c.armorLevel = item.level; c.armorDurability = item.level * 85
            }
            LootKind.HELMET -> if (item.level >= c.helmetLevel) {
                c.helmetLevel = item.level; c.helmetDurability = item.level * 65
            }
            LootKind.BACKPACK -> if (item.level > c.backpackLevel) c.backpackLevel = item.level
            LootKind.ATTACHMENT -> {
                val w = c.activeWeapon ?: return
                val updated = w.copy(
                    scope = item.scopeType ?: w.scope,
                    grip = item.gripType ?: w.grip,
                    muzzle = item.muzzleType ?: w.muzzle
                )
                c.weaponSlots[c.activeSlot] = updated
                c.activeScope = updated.scope
            }
        }
        audio.playReload()
    }

    fun cycleSpectateTarget() {
        val aliveOthers = combatants.filter { it.isAlive && !it.isLocalPlayer }
        if (aliveOthers.isEmpty()) return
        val idx = aliveOthers.indexOfFirst { it.id == spectateTargetId }
        spectateTargetId = aliveOthers[(idx + 1) % aliveOthers.size].id
    }

    fun applyRemotePlayers(poses: List<RemotePlayerPose>) {
        for (p in poses) {
            if (p.id == "local_player") continue
            val existing = combatants.firstOrNull { it.id == p.id }
            if (existing != null) {
                existing.x = p.x; existing.y = p.y; existing.z = p.z
                existing.yawDeg = p.yawDeg
                existing.hp = p.hp
                existing.kills = p.kills
                if (!p.alive) existing.posture = PostureState.DEAD
            } else {
                combatants.add(
                    CombatantState(
                        id = p.id, callsign = p.callsign, isBot = false, isLocalPlayer = false,
                        teamId = p.teamId, x = p.x, y = p.y, z = p.z, yawDeg = p.yawDeg, hp = p.hp,
                        posture = if (p.alive) PostureState.STANDING else PostureState.DEAD
                    )
                )
            }
        }
    }

    fun step(dtRaw: Float) {
        if (isPaused || matchResult != null) return
        val dt = dtRaw.coerceIn(0.001f, 0.05f)
        val instantFps = 1f / dt
        fpsSmoothed = fpsSmoothed * 0.92f + instantFps * 0.08f
        matchElapsedSeconds += dt

        if (countdownSeconds > 0f) countdownSeconds = max(0f, countdownSeconds - dt)

        // Weather rain ambient sound
        if (settings.weatherCondition.rainIntensity > 0.1f) {
            rainSoundAccum += dt
            if (rainSoundAccum > 0.45f) {
                rainSoundAccum = 0f
                audio.playRainSplash()
            }
        }

        // Update adaptive music mood based on match intensity
        val inFinalZone = config.mode.isBattleRoyale && safeZone.phase >= 3
        val localForMood = getLocalPlayer()
        val anyCloseCombat = localForMood != null && combatants.any {
            if (it.isLocalPlayer || !it.isAlive) false else {
                val dx = it.x - localForMood.x
                val dz = it.z - localForMood.z
                dx * dx + dz * dz < 4225f
            }
        }
        audio.currentMusicMood = when {
            inFinalZone -> MusicMood.FINAL_ZONE
            anyCloseCombat -> MusicMood.COMBAT_TENSION
            else -> MusicMood.CALM_EXPLORE
        }

        if (config.mode.isBattleRoyale) {
            val fx = PhysicsEngine.forwardX(aircraftYawDeg)
            val fz = PhysicsEngine.forwardZ(aircraftYawDeg)
            aircraftX += fx * 68f * dt
            aircraftZ += fz * 68f * dt
            val distOut = sqrt(aircraftX * aircraftX + aircraftZ * aircraftZ)
            val local = getLocalPlayer()
            if (inAircraft && local != null) {
                local.x = aircraftX; local.y = aircraftY; local.z = aircraftZ
                if (distOut > 920f && matchElapsedSeconds > 8f) jumpFromAircraft()
            }
            if (matchElapsedSeconds >= nextAirdropTime) {
                nextAirdropTime += 65f
                val ax = safeZone.targetCenterX + (Random.nextFloat() - 0.5f) * safeZone.targetRadius * 0.7f
                val az = safeZone.targetCenterZ + (Random.nextFloat() - 0.5f) * safeZone.targetRadius * 0.7f
                airdrops.add(AirdropCrate("drop_${nextEntityId++}", ax, 160f, az))
            }
            updateSafeZone(dt)
        }

        for (drop in airdrops) {
            if (!drop.landed) {
                drop.y -= 18f * dt
                val groundY = SumbalWorldData.getRawTerrainHeight(drop.x, drop.z)
                if (drop.y <= groundY) {
                    drop.y = groundY; drop.landed = true
                    lootItems.add(WorldLootItem("airdrop_awm_${drop.id}", LootKind.WEAPON, drop.x + 1.2f, groundY + 0.1f, drop.z, "AWM Peak (Airdrop)", weaponId = WeaponId.AWM_PEAK, ammoType = AmmoType.AMMO_300, ammoCount = 20, isAirdrop = true))
                    lootItems.add(WorldLootItem("airdrop_armor_${drop.id}", LootKind.ARMOR_VEST, drop.x - 1.2f, groundY + 0.1f, drop.z, "Armor Vest Lv3", level = 3, isAirdrop = true))
                }
            }
        }

        val local = getLocalPlayer()
        if (local != null && local.isAlive) {
            stepReloadAndHeal(local, dt)
            if (local.posture == PostureState.DRIVING && local.vehicleId != null) {
                val veh = vehicles.firstOrNull { it.id == local.vehicleId }
                if (veh != null && veh.driverId == local.id) {
                    PhysicsEngine.stepVehiclePhysics(veh, inputMoveY, -inputMoveX, brake = inputSprint, dt)
                    local.x = veh.x; local.y = veh.y + 0.6f; local.z = veh.z; local.yawDeg = veh.yawDeg
                }
            } else if (!inAircraft) {
                PhysicsEngine.stepCombatantPhysics(local, inputMoveY, inputMoveX, inputSprint, dt)
                val spd = sqrt(local.vx * local.vx + local.vz * local.vz)
                if (spd > 1.8f && local.posture != PostureState.JUMPING) {
                    footstepAccum += spd * dt
                    if (footstepAccum > 2.4f) {
                        footstepAccum = 0f
                        val surface = when {
                            local.posture == PostureState.SWIMMING -> SurfaceMaterial.WATER
                            SumbalWorldData.isInsideAnyBuilding(local.x, local.z) -> SurfaceMaterial.INDOOR_FLOOR
                            SumbalWorldData.isOnRoad(local.x, local.z) -> SurfaceMaterial.ASPHALT
                            else -> SurfaceMaterial.GRASS
                        }
                        audio.playFootstep(surface)
                    }
                }
                for (item in findNearbyLoot(local)) {
                    if ((item.kind == LootKind.AMMO || item.kind == LootKind.HEAL) && SumbalWorldData.dist(local.x, local.z, item.x, item.z) < 1.3f) {
                        collectLootItem(local, item)
                    }
                }
            }

            if (!inAircraft && local.posture != PostureState.DRIVING && local.posture != PostureState.SKYDIVING && local.posture != PostureState.PARACHUTING) {
                val weapon = local.activeWeapon?.weaponId
                if (weapon != null) {
                    val aa = PhysicsEngine.computeAimAssist(local, combatants, settings.aimAssistStrength, weapon.effectiveRangeMeters)
                    aimAssistLocked = aa.lockedTargetId != null
                    if (aa.lockedTargetId != null && (inputFiring || local.isAds)) {
                        local.yawDeg = aa.targetYawDeg
                        local.pitchDeg = aa.targetPitchDeg
                    }
                    if (inputFiring && countdownSeconds <= 0f) {
                        fireWeapon(local)
                        if (weapon.fireMode != FireMode.AUTO) inputFiring = false
                    }
                }
            }
        }

        for (v in vehicles) {
            if (v.driverId == null) PhysicsEngine.stepVehiclePhysics(v, 0f, 0f, false, dt)
        }

        if (config.mode.isBattleRoyale) zoneDamageAccum += safeZone.damagePerSecond * dt

        for (c in combatants) {
            if (c.posture == PostureState.DEAD) {
                c.deathAnimTimer += dt
            }
            if (c.isBot && c.isAlive) {
                if (config.mode == GameMode.TRAINING_RANGE) stepRangeTarget(c, dt) else stepBotAi(c, dt)
            }
            if (config.mode.isBattleRoyale && c.isAlive && !inAircraft && c.posture != PostureState.SKYDIVING) {
                val dZone = SumbalWorldData.dist(c.x, c.z, safeZone.currentCenterX, safeZone.currentCenterZ)
                if (dZone > safeZone.currentRadius && zoneDamageAccum >= 1f) {
                    applyDamage(c, zoneDamageAccum.toInt(), null, "Blue Zone", false)
                }
            }
        }
        if (zoneDamageAccum >= 1f) zoneDamageAccum -= zoneDamageAccum.toInt()

        stepTracers(dt)
        stepGrenadesAndSmoke(dt)
        evaluateMatchOutcome()

        hudAccum += dt
        val shouldPublishHud = forceHudPublish || hudAccum >= 0.05f || matchResult != null
        if (shouldPublishHud) {
            hudAccum = 0f
            forceHudPublish = false
        }
        publishSnapshots(updateHud = shouldPublishHud)
    }

    private fun stepRangeTarget(target: CombatantState, dt: Float) {
        val phase = sin(matchElapsedSeconds * 1.4f + (target.id.last().code))
        val targetX = target.botTargetX + phase * 6f
        val moveX = (targetX - target.x).coerceIn(-1f, 1f)
        PhysicsEngine.stepCombatantPhysics(target, 0f, moveX * 0.4f, false, dt)
    }

    private fun stepReloadAndHeal(c: CombatantState, dt: Float) {
        if (c.reloadTimer > 0f) {
            c.reloadTimer -= dt
            if (c.reloadTimer <= 0f) {
                c.reloadTimer = 0f
                val w = c.activeWeapon ?: return
                val need = w.maxMag - w.ammoInMag
                val avail = c.ammoCounts[w.weaponId.ammoType] ?: 0
                val take = if (w.weaponId.ammoType == AmmoType.AMMO_NONE) need else min(need, avail)
                if (w.weaponId.ammoType != AmmoType.AMMO_NONE) {
                    c.ammoCounts[w.weaponId.ammoType] = avail - take
                }
                c.weaponSlots[c.activeSlot] = w.copy(ammoInMag = w.ammoInMag + take)
            }
        }
        if (c.healTimer > 0f) {
            c.healTimer -= dt
            if (c.healTimer <= 0f) {
                val ht = c.activeHealItem ?: return
                c.healTimer = 0f
                c.activeHealItem = null
                val count = c.healBag[ht] ?: 0
                if (count > 0) {
                    c.healBag[ht] = count - 1
                    c.hp = min(c.maxHp, c.hp + ht.healAmount)
                }
            }
        }
    }

    private fun fireWeapon(c: CombatantState) {
        val inst = c.activeWeapon ?: return
        val w = inst.weaponId
        if (c.fireCooldown > 0f || c.reloadTimer > 0f) return

        val indoor = SumbalWorldData.isInsideAnyBuilding(c.x, c.z)
        val suppressed = inst.muzzle == MuzzleType.SUPPRESSOR

        if (w.fireMode == FireMode.MELEE) {
            c.fireCooldown = 60f / w.fireRateRpm
            if (c.isLocalPlayer) audio.playGunshot(w.category, indoor, false)
            for (target in combatants) {
                if (!target.isAlive || target.id == c.id || (c.teamId > 0 && target.teamId == c.teamId)) continue
                if (SumbalWorldData.dist(c.x, c.z, target.x, target.z) <= w.effectiveRangeMeters) {
                    applyDamage(target, w.damage, c, w.displayName, false)
                }
            }
            return
        }

        if (inst.ammoInMag <= 0) {
            if (c.isLocalPlayer) triggerReload() else c.weaponSlots[c.activeSlot] = inst.copy(ammoInMag = inst.maxMag)
            return
        }

        c.weaponSlots[c.activeSlot] = inst.copy(ammoInMag = inst.ammoInMag - 1)
        c.fireCooldown = 60f / w.fireRateRpm
        c.muzzleFlashTimer = 0.08f

        val local = getLocalPlayer()
        if (c.isLocalPlayer) {
            audio.playGunshot(w.category, indoor, suppressed)
        } else if (local != null && !suppressed && settings.audio.soundDirectionIndicators) {
            val d = SumbalWorldData.dist(c.x, c.z, local.x, local.z)
            if (d < 95f) {
                val angle = atan2((c.x - local.x).toDouble(), (c.z - local.z).toDouble()).toFloat()
                lastDamageIndicator = DamageDirectionIndicator(angle, isGunshotAudioCue = true)
            }
        }

        val spreadDeg = PhysicsEngine.computeRecoilSpreadDeg(c, w) * (if (c.isBot) (1.6f - config.botDifficulty.accuracyScale) else 1f)
        val pellets = if (w.category == WeaponCategory.SHOTGUN) 6 else 1
        val eyeY = c.y + PhysicsEngine.eyeHeightForPosture(c.posture)

        for (p in 0 until pellets) {
            val yawJit = c.yawDeg + (Random.nextFloat() - 0.5f) * 2f * spreadDeg
            val pitchJit = (c.pitchDeg + (Random.nextFloat() - 0.5f) * 2f * spreadDeg).coerceIn(-75f, 75f)
            val pr = Math.toRadians(pitchJit.toDouble()).toFloat()
            val cosP = cos(pr)
            val fx = PhysicsEngine.forwardX(yawJit)
            val fz = PhysicsEngine.forwardZ(yawJit)
            val speed = if (w.category == WeaponCategory.SNIPER) 340f else 220f
            tracers.add(
                BulletTracer(
                    id = nextEntityId++,
                    x = c.x + fx * 0.55f,
                    y = eyeY - 0.08f,
                    z = c.z + fz * 0.55f,
                    vx = fx * cosP * speed,
                    vy = sin(pr) * speed,
                    vz = fz * cosP * speed,
                    ownerId = c.id,
                    teamId = c.teamId,
                    weaponId = w,
                    dropFactor = w.bulletDropFactor
                )
            )
        }

        val gripFactor = inst.grip.recoilMultiplier
        val shakeScale = if (settings.reducedShake) 0.45f else 1f
        c.pitchDeg = (c.pitchDeg + w.recoilKickDeg * gripFactor * 0.55f * shakeScale).coerceIn(-75f, 75f)
        c.yawDeg = (c.yawDeg + (Random.nextFloat() - 0.5f) * w.recoilKickDeg * 0.45f * shakeScale) % 360f
    }

    private fun stepTracers(dt: Float) {
        val toRemove = mutableListOf<BulletTracer>()
        for (t in tracers) {
            val prevX = t.x; val prevY = t.y; val prevZ = t.z
            t.vy -= 9.8f * t.dropFactor * 12f * dt
            t.x += t.vx * dt; t.y += t.vy * dt; t.z += t.vz * dt
            t.lifeSeconds -= dt

            if (t.lifeSeconds <= 0f || t.y < SumbalWorldData.getRawTerrainHeight(t.x, t.z) || PhysicsEngine.isPointBlockedByBuildingWall(t.x, t.y, t.z)) {
                toRemove.add(t); continue
            }

            var hitTarget: CombatantState? = null
            var isHead = false
            for (c in combatants) {
                if (!c.isAlive || c.id == t.ownerId) continue
                if (t.teamId > 0 && c.teamId == t.teamId) continue
                val (hit, head) = PhysicsEngine.checkSegmentHitCombatant(prevX, prevY, prevZ, t.x, t.y, t.z, c)
                if (hit) { hitTarget = c; isHead = head; break }
            }
            if (hitTarget != null) {
                val owner = combatants.firstOrNull { it.id == t.ownerId }
                val baseDmg = if (t.weaponId.category == WeaponCategory.SHOTGUN) t.weaponId.damage / 4 else t.weaponId.damage
                val rawDmg = if (isHead) (baseDmg * t.weaponId.headshotMultiplier).toInt() else baseDmg
                applyDamage(hitTarget, rawDmg, owner, t.weaponId.displayName, isHead)
                toRemove.add(t)
            }
        }
        if (toRemove.isNotEmpty()) tracers.removeAll(toRemove.toSet())
    }

    private fun applyDamage(victim: CombatantState, rawDamage: Int, attacker: CombatantState?, weaponName: String, isHeadshot: Boolean) {
        if (!victim.isAlive) return
        var finalDamage = rawDamage
        if (isHeadshot && victim.helmetLevel > 0 && victim.helmetDurability > 0) {
            val absorb = (rawDamage * (0.20f + 0.12f * victim.helmetLevel)).toInt()
            finalDamage = max(4, rawDamage - absorb)
            victim.helmetDurability = max(0, victim.helmetDurability - absorb)
            if (victim.helmetDurability == 0) victim.helmetLevel = 0
        } else if (!isHeadshot && victim.armorLevel > 0 && victim.armorDurability > 0) {
            val absorb = (rawDamage * (0.18f + 0.10f * victim.armorLevel)).toInt()
            finalDamage = max(3, rawDamage - absorb)
            victim.armorDurability = max(0, victim.armorDurability - absorb)
            if (victim.armorDurability == 0) victim.armorLevel = 0
        }

        victim.hp = max(0, victim.hp - finalDamage)
        attacker?.let { it.damageDealt += finalDamage }

        if (attacker?.isLocalPlayer == true) {
            audio.playHitMarker(isHeadshot)
            lastHitMarker = HitMarkerEvent(isHeadshot, finalDamage, victim.hp == 0)
            forceHudPublish = true
        }
        if (victim.isLocalPlayer && attacker != null) {
            val angle = atan2((attacker.x - victim.x).toDouble(), (attacker.z - victim.z).toDouble()).toFloat()
            lastDamageIndicator = DamageDirectionIndicator(angle, isGunshotAudioCue = false)
            forceHudPublish = true
        }

        if (victim.hp <= 0) {
            victim.posture = PostureState.DEAD
            attacker?.let { it.kills++ }
            if (config.mode.isArenaTdm && attacker != null) {
                if (attacker.teamId == 1) teamAScore++ else teamBScore++
            }
            killFeed.add(0, KillFeedEntry(nextEntityId++, attacker?.callsign ?: weaponName, victim.callsign, weaponName, isHeadshot))
            if (killFeed.size > 5) killFeed.removeAt(killFeed.lastIndex)
            forceHudPublish = true

            val w = victim.activeWeapon?.weaponId
            if (w != null && w.category != WeaponCategory.MELEE) {
                lootItems.add(WorldLootItem("box_${nextEntityId++}", LootKind.WEAPON, victim.x, victim.y + 0.1f, victim.z, "${w.displayName} (Loot)", weaponId = w, ammoType = w.ammoType, ammoCount = w.magSize * 2))
            }

            if (config.mode == GameMode.TRAINING_RANGE) {
                victim.hp = victim.maxHp
                victim.posture = PostureState.STANDING
                victim.deathAnimTimer = 0f
            } else if (config.mode.isArenaTdm && teamAScore < config.mode.targetScore && teamBScore < config.mode.targetScore) {
                respawnInArena(victim)
            } else if (victim.isLocalPlayer) {
                cycleSpectateTarget()
            }
        }
    }

    private fun respawnInArena(c: CombatantState) {
        val offsetZ = if (c.teamId == 1) -72f else 72f
        val offsetX = (Random.nextFloat() - 0.5f) * 32f
        c.x = safeZone.currentCenterX + offsetX
        c.z = safeZone.currentCenterZ + offsetZ
        c.y = SumbalWorldData.getWalkableSurfaceHeight(c.x, c.z, 20f)
        c.hp = c.maxHp
        c.armorLevel = 2; c.armorDurability = 150
        c.posture = PostureState.STANDING
        c.deathAnimTimer = 0f
    }

    private fun stepGrenadesAndSmoke(dt: Float) {
        val removeG = mutableListOf<ActiveGrenade>()
        for (g in grenades) {
            g.vy += PhysicsEngine.GRAVITY * dt
            g.x += g.vx * dt; g.y += g.vy * dt; g.z += g.vz * dt
            val gy = SumbalWorldData.getRawTerrainHeight(g.x, g.z)
            if (g.y < gy) {
                g.y = gy; g.vy = -g.vy * 0.35f; g.vx *= 0.6f; g.vz *= 0.6f
            }
            g.fuseSeconds -= dt
            if (g.fuseSeconds <= 0f) {
                if (g.isSmoke) smokes.add(SmokeCloud(g.x, g.y, g.z, 14f)) else {
                    audio.playExplosion()
                    val owner = combatants.firstOrNull { it.id == g.ownerId }
                    for (c in combatants) {
                        if (!c.isAlive) continue
                        val d = SumbalWorldData.dist(c.x, c.z, g.x, g.z)
                        if (d < 9.5f) applyDamage(c, ((1f - d / 9.5f) * 115f).toInt().coerceAtLeast(10), owner, "Frag Grenade", false)
                    }
                }
                removeG.add(g)
            }
        }
        if (removeG.isNotEmpty()) grenades.removeAll(removeG.toSet())
        val removeS = mutableListOf<SmokeCloud>()
        for (s in smokes) { s.remainingSeconds -= dt; if (s.remainingSeconds <= 0f) removeS.add(s) }
        if (removeS.isNotEmpty()) smokes.removeAll(removeS.toSet())
    }

    private fun stepBotAi(bot: CombatantState, dt: Float) {
        bot.botDecisionTimer -= dt
        if (bot.posture == PostureState.SKYDIVING || bot.posture == PostureState.PARACHUTING) {
            if (bot.botDecisionTimer <= 0f) {
                val lm = SumbalWorldData.landmarks[Random.nextInt(SumbalWorldData.landmarks.size)]
                bot.botTargetX = lm.x + (Random.nextFloat() - 0.5f) * 40f
                bot.botTargetZ = lm.z + (Random.nextFloat() - 0.5f) * 40f
                bot.yawDeg = Math.toDegrees(atan2((bot.botTargetX - bot.x).toDouble(), (bot.botTargetZ - bot.z).toDouble())).toFloat()
                PhysicsEngine.stepCombatantPhysics(bot, 1f, 0f, false, dt)
            }
            return
        }

        if (bot.weaponSlots[0]?.weaponId == WeaponId.USP_TACTICAL && Random.nextFloat() < 0.02f) {
            val w = listOf(WeaponId.M4A1_JHELUM, WeaponId.AK47_CHINAR, WeaponId.MP40_SONAWARI).random()
            bot.weaponSlots[0] = WeaponInstance(w)
            bot.activeSlot = 0
        }

        var nearestEnemy: CombatantState? = null
        var bestDist = 140f * settings.weatherCondition.visibilityFactor
        for (other in combatants) {
            if (!other.isAlive || other.id == bot.id) continue
            if (bot.teamId > 0 && other.teamId == bot.teamId) continue
            val d = SumbalWorldData.dist(bot.x, bot.z, other.x, other.z)
            if (d < bestDist && PhysicsEngine.hasLineOfSight(bot.x, bot.y + 1.5f, bot.z, other.x, other.y + 1.4f, other.z)) {
                bestDist = d
                nearestEnemy = other
            }
        }

        var moveF = 0f
        var moveS = 0f
        if (nearestEnemy != null) {
            bot.yawDeg = Math.toDegrees(atan2((nearestEnemy.x - bot.x).toDouble(), (nearestEnemy.z - bot.z).toDouble())).toFloat()
            val dy = nearestEnemy.y - bot.y
            bot.pitchDeg = Math.toDegrees(atan2(dy.toDouble(), bestDist.toDouble())).toFloat().coerceIn(-45f, 45f)
            moveS = if ((matchElapsedSeconds.toInt() % 4) < 2) 0.7f else -0.7f
            if (bestDist > 38f) moveF = 0.8f
            val fireProb = 0.08f + config.botDifficulty.accuracyScale * 0.24f
            if (countdownSeconds <= 0f && Random.nextFloat() < fireProb) fireWeapon(bot)
        } else {
            val dZone = SumbalWorldData.dist(bot.x, bot.z, safeZone.targetCenterX, safeZone.targetCenterZ)
            if (dZone > safeZone.currentRadius * 0.75f || bot.botDecisionTimer <= 0f) {
                bot.botDecisionTimer = 3.5f + Random.nextFloat() * 3f
                bot.botTargetX = safeZone.targetCenterX + (Random.nextFloat() - 0.5f) * safeZone.targetRadius * 0.8f
                bot.botTargetZ = safeZone.targetCenterZ + (Random.nextFloat() - 0.5f) * safeZone.targetRadius * 0.8f
            }
            bot.yawDeg = Math.toDegrees(atan2((bot.botTargetX - bot.x).toDouble(), (bot.botTargetZ - bot.z).toDouble())).toFloat()
            moveF = 0.9f
        }
        PhysicsEngine.stepCombatantPhysics(bot, moveF, moveS, moveF > 0.8f && nearestEnemy == null, dt)
    }

    private fun updateSafeZone(dt: Float) {
        if (safeZone.phaseTimerSeconds > 0f) {
            safeZone.phaseTimerSeconds -= dt
            if (safeZone.phaseTimerSeconds <= 0f) {
                safeZone.isShrinking = !safeZone.isShrinking
                if (safeZone.isShrinking) safeZone.phaseTimerSeconds = 30f else {
                    safeZone.phase = min(5, safeZone.phase + 1)
                    safeZone.phaseTimerSeconds = 35f
                    safeZone.damagePerSecond = 2f + safeZone.phase * 2.5f
                    val nextRad = max(45f, safeZone.currentRadius * 0.58f)
                    safeZone.targetRadius = nextRad
                    safeZone.targetCenterX = (safeZone.currentCenterX + (Random.nextFloat() - 0.5f) * nextRad * 0.4f).coerceIn(-500f, 500f)
                    safeZone.targetCenterZ = (safeZone.currentCenterZ + (Random.nextFloat() - 0.5f) * nextRad * 0.4f).coerceIn(-500f, 500f)
                }
            }
        }
        if (safeZone.isShrinking) {
            val rate = dt * 0.035f
            safeZone.currentCenterX += (safeZone.targetCenterX - safeZone.currentCenterX) * rate
            safeZone.currentCenterZ += (safeZone.targetCenterZ - safeZone.currentCenterZ) * rate
            safeZone.currentRadius += (safeZone.targetRadius - safeZone.currentRadius) * rate
        }
    }

    private fun evaluateMatchOutcome() {
        val local = getLocalPlayer() ?: return
        if (config.mode.isBattleRoyale) {
            val aliveTeams = combatants.filter { it.isAlive }.map { it.teamId }.distinct()
            val alivePlayers = combatants.count { it.isAlive }
            if (aliveTeams.size <= 1 && combatants.size > 1) {
                val localWon = local.isAlive
                if (localWon) audio.currentMusicMood = MusicMood.VICTORY
                matchResult = MatchResultSummary(
                    mode = config.mode,
                    placement = if (localWon) 1 else max(2, alivePlayers + 1),
                    totalPlayers = combatants.size,
                    kills = local.kills,
                    damage = local.damageDealt,
                    survivalSeconds = matchElapsedSeconds.toInt(),
                    xpEarned = 120 + local.kills * 45 + (if (localWon) 250 else 40),
                    won = localWon
                )
            } else if (!local.isAlive && !config.mode.isTeamMode && matchResult == null) {
                if (spectateTargetId == null) cycleSpectateTarget()
            }
        } else if (config.mode.isArenaTdm) {
            if (teamAScore >= config.mode.targetScore || teamBScore >= config.mode.targetScore || matchElapsedSeconds > 300f) {
                val won = teamAScore >= teamBScore
                if (won) audio.currentMusicMood = MusicMood.VICTORY
                matchResult = MatchResultSummary(
                    mode = config.mode,
                    placement = if (won) 1 else 2,
                    totalPlayers = combatants.size,
                    kills = local.kills,
                    damage = local.damageDealt,
                    survivalSeconds = matchElapsedSeconds.toInt(),
                    xpEarned = 90 + local.kills * 35 + (if (won) 180 else 30),
                    won = won,
                    teamAScore = teamAScore,
                    teamBScore = teamBScore
                )
            }
        }
    }

    fun finishAndLeaveResult(): MatchResultSummary {
        val local = getLocalPlayer()
        val aliveCount = combatants.count { it.isAlive }
        return matchResult ?: MatchResultSummary(
            mode = config.mode,
            placement = if (local?.isAlive == true) max(1, aliveCount) else aliveCount + 1,
            totalPlayers = combatants.size,
            kills = local?.kills ?: 0,
            damage = local?.damageDealt ?: 0,
            survivalSeconds = matchElapsedSeconds.toInt(),
            xpEarned = 50 + (local?.kills ?: 0) * 30,
            won = config.mode == GameMode.FREE_ROAM || config.mode == GameMode.TRAINING_RANGE,
            teamAScore = teamAScore,
            teamBScore = teamBScore
        )
    }

    private fun findNearbyLoot(c: CombatantState): List<WorldLootItem> =
        lootItems.filter { !it.collected && SumbalWorldData.dist(c.x, c.z, it.x, it.z) < 3.4f && abs(c.y - it.y) < 2.2f }

    private fun findNearbyVehicle(c: CombatantState): WorldVehicle? =
        vehicles.firstOrNull { it.hp > 0 && SumbalWorldData.dist(c.x, c.z, it.x, it.z) < 4.5f && abs(c.y - it.y) < 2.5f }

    private fun publishSnapshots(updateHud: Boolean = true) {
        val local = getLocalPlayer() ?: return

        if (updateHud) {
            val activeW = local.activeWeapon
            val reserve = activeW?.let { local.ammoCounts[it.weaponId.ammoType] ?: 0 } ?: 0
            val nearLoot = if (!inAircraft && local.isAlive) findNearbyLoot(local).take(4) else emptyList()
            val nearVeh = if (!inAircraft && local.isAlive && local.posture != PostureState.DRIVING) findNearbyVehicle(local) else null
            val drivingVeh = local.vehicleId?.let { id -> vehicles.firstOrNull { it.id == id } }
            val reloadTotal = activeW?.weaponId?.reloadSeconds ?: 1f
            val healTotal = local.activeHealItem?.useSeconds ?: 1f
            val inBlue = config.mode.isBattleRoyale && !inAircraft &&
                SumbalWorldData.dist(local.x, local.z, safeZone.currentCenterX, safeZone.currentCenterZ) > safeZone.currentRadius

            val markers = combatants.filter { it.isAlive }.mapNotNull { c ->
                val visible = c.isLocalPlayer || (c.teamId == local.teamId) || !config.mode.isBattleRoyale ||
                    (c.muzzleFlashTimer > 0f && SumbalWorldData.dist(local.x, local.z, c.x, c.z) < 120f)
                if (!visible) null else MiniMapMarker(c.id, c.x, c.z, c.yawDeg, c.isLocalPlayer, c.teamId == local.teamId && !c.isLocalPlayer, c.isAlive)
            }

            _hudState.value = HudSnapshot(
                matchElapsedSeconds = matchElapsedSeconds,
                countdownSeconds = countdownSeconds,
                inAircraft = inAircraft,
                canJumpFromAircraft = inAircraft && matchElapsedSeconds > 1.5f,
                hp = local.hp,
                maxHp = local.maxHp,
                armorLevel = local.armorLevel,
                armorDurability = local.armorDurability,
                helmetLevel = local.helmetLevel,
                backpackLevel = local.backpackLevel,
                posture = local.posture,
                cameraPerspective = cameraPerspective,
                isAds = local.isAds,
                activeScope = local.activeScope,
                activeSlot = local.activeSlot,
                weaponSlots = local.weaponSlots.toList(),
                reserveAmmo = reserve,
                ammoCounts = local.ammoCounts.toMap(),
                healBag = local.healBag.toMap(),
                fragCount = local.fragCount,
                smokeCount = local.smokeCount,
                isReloading = local.reloadTimer > 0f,
                reloadProgress = if (local.reloadTimer > 0f) 1f - (local.reloadTimer / reloadTotal) else 0f,
                isHealing = local.healTimer > 0f,
                healingProgress = if (local.healTimer > 0f) 1f - (local.healTimer / healTotal) else 0f,
                aliveCount = combatants.count { it.isAlive },
                totalCount = combatants.size,
                kills = local.kills,
                damageDealt = local.damageDealt,
                teamAScore = teamAScore,
                teamBScore = teamBScore,
                targetScore = config.mode.targetScore,
                inBlueZone = inBlue,
                isIndoor = SumbalWorldData.isInsideAnyBuilding(local.x, local.z),
                fpsEstimate = fpsSmoothed.toInt(),
                currentLocationName = SumbalWorldData.nearestLandmarkName(local.x, local.z),
                nearbyLoot = nearLoot,
                nearbyVehicle = nearVeh,
                drivingVehicle = drivingVeh,
                localX = local.x,
                localY = local.y,
                localZ = local.z,
                localYawDeg = local.yawDeg,
                safeZone = safeZone.copy(),
                mapMarkers = markers,
                airdrops = airdrops.toList(),
                customPin = customPin,
                killFeed = killFeed.toList(),
                hitMarker = lastHitMarker?.takeIf { System.currentTimeMillis() - it.timestampMs < 350L },
                damageIndicator = lastDamageIndicator?.takeIf { System.currentTimeMillis() - it.timestampMs < 1100L },
                isSpectating = !local.isAlive && matchResult == null,
                spectatingName = spectateTargetId?.let { sid -> combatants.firstOrNull { it.id == sid }?.callsign },
                matchResult = matchResult,
                aimAssistLocked = aimAssistLocked,
                scoreboard = combatants.sortedByDescending { it.kills }.map {
                    ScoreboardRow(it.id, it.callsign, it.teamId, it.kills, it.isAlive, it.isBot)
                }
            )
        }

        val lx = local.x
        val lz = local.z
        val nearbyRenderLoot = ArrayList<WorldLootItem>(32)
        for (item in lootItems) {
            if (!item.collected) {
                val dx = item.x - lx
                val dz = item.z - lz
                if (dx * dx + dz * dz < 4225f) nearbyRenderLoot.add(item)
            }
        }

        cachedRenderSnapshot = RenderSnapshot(
            cameraPerspective = cameraPerspective,
            inAircraft = inAircraft,
            aircraftX = aircraftX,
            aircraftY = aircraftY,
            aircraftZ = aircraftZ,
            aircraftYawDeg = aircraftYawDeg,
            localX = local.x,
            localY = local.y,
            localZ = local.z,
            localYawDeg = local.yawDeg,
            localPitchDeg = local.pitchDeg,
            localPosture = local.posture,
            isAds = local.isAds,
            scopeFovDeg = if (local.isAds) local.activeScope.fovDegrees else 62f,
            spectateTargetId = if (!local.isAlive) spectateTargetId else null,
            combatants = combatants.filter { it.isAlive || it.deathAnimTimer < 2.6f }.map { c ->
                val activeW = c.activeWeapon?.weaponId
                val reloadTot = activeW?.reloadSeconds ?: 2f
                val reloadProg = if (c.reloadTimer > 0f && reloadTot > 0.05f) {
                    (1f - (c.reloadTimer / reloadTot)).coerceIn(0f, 1f)
                } else 0f
                val speed = sqrt(c.vx * c.vx + c.vz * c.vz)
                val deathProg = if (c.posture == PostureState.DEAD) (c.deathAnimTimer / 1.0f).coerceIn(0f, 1f) else 0f
                RenderCombatant(
                    id = c.id, x = c.x, y = c.y, z = c.z, yawDeg = c.yawDeg, pitchDeg = c.pitchDeg,
                    posture = c.posture, walkPhase = c.walkCyclePhase, isLocal = c.isLocalPlayer,
                    armorLevel = c.armorLevel, helmetLevel = c.helmetLevel, muzzleFlash = c.muzzleFlashTimer > 0f,
                    weaponCategory = activeW?.category,
                    bodyColor = c.characterModel.primaryColor,
                    accentColor = c.characterModel.accentColor,
                    weaponColor = c.weaponSkin.tint,
                    characterModel = c.characterModel,
                    weaponId = activeW,
                    isReloading = c.reloadTimer > 0f,
                    reloadProgress = reloadProg,
                    moveSpeed = speed,
                    deathProgress = deathProg
                )
            },
            vehicles = vehicles.map { v ->
                RenderVehicle(v.id, v.type, v.x, v.y, v.z, v.yawDeg, v.pitchDeg, v.rollDeg, v.speedMps, v.hp.toFloat() / v.type.maxHp)
            },
            lootItems = nearbyRenderLoot,
            airdrops = airdrops.toList(),
            tracers = tracers.toList(),
            grenades = grenades.toList(),
            smokes = smokes.toList(),
            safeZone = safeZone.copy()
        )
    }
}
