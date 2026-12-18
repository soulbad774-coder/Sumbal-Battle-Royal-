package com.example.model

import kotlin.math.abs

enum class GameMode(
    val id: String,
    val title: String,
    val subtitle: String,
    val isTeamMode: Boolean,
    val teamSize: Int,
    val defaultMaxPlayers: Int,
    val targetScore: Int = 0
) {
    BR_SOLO("BR_SOLO", "Battle Royale Solo", "Up to 50 players • Last standing", false, 1, 50),
    BR_DUO("BR_DUO", "Battle Royale Duo", "2-player squads • 50 max", true, 2, 50),
    BR_SQUAD("BR_SQUAD", "Battle Royale Squad", "4-player squads • 50 max", true, 4, 50),
    TDM_1V1("TDM_1V1", "1v1 Duel", "Watchtower Cross • First to 7", true, 1, 2, 7),
    TDM_2V2("TDM_2V2", "2v2 Clash", "Inderkote Ground • First to 12", true, 2, 4, 12),
    TDM_3V3("TDM_3V3", "3v3 Skirmish", "Hallmark School • First to 18", true, 3, 6, 18),
    TDM_4V4("TDM_4V4", "4v4 Squad War", "Main Sumbal Town • First to 25", true, 4, 8, 25),
    FREE_ROAM("FREE_ROAM", "Sumbal Free-Roam", "Explore 750 buildings & landmarks", false, 1, 1, 0),
    TRAINING_RANGE("TRAINING_RANGE", "Training Range", "Weapons, recoil & moving targets", false, 1, 1, 0);

    val isBattleRoyale: Boolean get() = this == BR_SOLO || this == BR_DUO || this == BR_SQUAD
    val isArenaTdm: Boolean get() = this == TDM_1V1 || this == TDM_2V2 || this == TDM_3V3 || this == TDM_4V4
}

enum class BotDifficulty(val label: String, val accuracyScale: Float, val reactionDelay: Float) {
    EASY("Easy", 0.35f, 1.3f),
    NORMAL("Normal", 0.58f, 0.85f),
    HARD("Hard", 0.78f, 0.50f),
    EXPERT("Expert", 0.92f, 0.25f)
}

enum class AppLanguage(val code: String, val label: String) {
    EN("en", "English"),
    HI("hi", "हिन्दी (Hindi)")
}

enum class ConnectionMode(val label: String, val subtitle: String) {
    OFFLINE_BOTS("Offline (AI Bots)", "Play anywhere without internet"),
    ONLINE_CLOUD("Online Multiplayer", "Play over internet via Cloud Rooms"),
    WIFI_HOTSPOT_LAN("Wi-Fi / Hotspot LAN", "Local devices on same Wi-Fi or Hotspot"),
    BLUETOOTH_NEARBY("Bluetooth Nearby", "Direct Android Bluetooth RFCOMM link")
}

enum class GraphicsQuality(
    val label: String,
    val drawDistanceMeters: Float,
    val terrainResolution: Int,
    val treeDensityFactor: Float,
    val buildingRenderRadius: Float,
    val enableWaterShimmer: Boolean,
    val enableShadows: Boolean
) {
    LOW("Low (30+ FPS)", 260f, 36, 0.30f, 240f, false, false),
    MEDIUM("Medium", 440f, 52, 0.55f, 380f, true, true),
    HIGH("High (60 FPS)", 680f, 68, 0.80f, 560f, true, true),
    ULTRA("Ultra HD", 980f, 84, 1.0f, 820f, true, true)
}

enum class TimeOfDay(
    val label: String,
    val sunElevationDeg: Float,
    val ambientScale: Float,
    val skyTop: Triple<Float, Float, Float>,
    val skyHorizon: Triple<Float, Float, Float>
) {
    SUNRISE("Sunrise", 14f, 0.82f, Triple(0.24f, 0.26f, 0.50f), Triple(0.95f, 0.58f, 0.38f)),
    MORNING("Morning", 38f, 0.96f, Triple(0.20f, 0.48f, 0.85f), Triple(0.72f, 0.85f, 0.96f)),
    AFTERNOON("Afternoon", 58f, 1.0f, Triple(0.16f, 0.44f, 0.82f), Triple(0.68f, 0.82f, 0.94f)),
    SUNSET("Sunset", 12f, 0.78f, Triple(0.22f, 0.18f, 0.38f), Triple(0.92f, 0.46f, 0.28f)),
    NIGHT("Night Ops", -8f, 0.36f, Triple(0.03f, 0.05f, 0.11f), Triple(0.09f, 0.13f, 0.22f))
}

enum class WeatherCondition(
    val label: String,
    val fogDensity: Float,
    val rainIntensity: Float, // 0..1
    val hasThunder: Boolean,
    val visibilityFactor: Float
) {
    CLEAR_SUNNY("Clear Sunny", 0.0009f, 0f, false, 1.0f),
    CLOUDY("Cloudy Skies", 0.0014f, 0f, false, 0.88f),
    MORNING_MIST("Morning Mist", 0.0026f, 0f, false, 0.82f),
    DENSE_FOG("Dense Fog", 0.0046f, 0f, false, 0.72f),
    LIGHT_RAIN("Light Rain", 0.0020f, 0.40f, false, 0.80f),
    HEAVY_RAIN("Heavy Rain", 0.0032f, 0.85f, false, 0.72f),
    THUNDERSTORM("Thunderstorm", 0.0038f, 1.0f, true, 0.65f)
}

enum class CameraPerspective { TPS, FPS }

enum class PostureState {
    STANDING, CROUCHING, PRONE, SLIDING, JUMPING, SWIMMING, SKYDIVING, PARACHUTING, DRIVING, DOWNED, DEAD
}

enum class WeaponCategory { ASSAULT_RIFLE, SMG, SHOTGUN, SNIPER, PISTOL, MELEE, THROWABLE }

enum class FireMode { AUTO, BURST, SEMI, MELEE, THROW }

enum class AmmoType(val label: String) {
    AMMO_556("5.56mm"),
    AMMO_762("7.62mm"),
    AMMO_9MM("9mm"),
    AMMO_12G("12 Gauge"),
    AMMO_300("300 Mag"),
    AMMO_NONE("None")
}

enum class ScopeType(val label: String, val fovDegrees: Float, val zoomLabel: String) {
    IRON("Iron Sight", 58f, "1x"),
    RED_DOT("Red Dot", 50f, "1.2x"),
    SCOPE_2X("2x Optic", 34f, "2x"),
    SCOPE_4X("4x Tactical", 20f, "4x"),
    SCOPE_8X("8x Sniper", 11f, "8x")
}

enum class GripType(val label: String, val recoilMultiplier: Float) {
    NONE("No Grip", 1.0f),
    VERTICAL("Vertical Foregrip", 0.78f),
    ANGLED("Angled Grip", 0.86f)
}

enum class MuzzleType(val label: String, val spreadMultiplier: Float, val rangeBonus: Float) {
    NONE("Standard", 1.0f, 0f),
    COMPENSATOR("Compensator", 0.80f, 15f),
    SUPPRESSOR("Suppressor", 0.90f, 10f)
}

enum class WeaponId(
    val displayName: String,
    val category: WeaponCategory,
    val fireMode: FireMode,
    val ammoType: AmmoType,
    val damage: Int,
    val headshotMultiplier: Float,
    val fireRateRpm: Int,
    val magSize: Int,
    val reloadSeconds: Float,
    val baseSpreadDeg: Float,
    val recoilKickDeg: Float,
    val effectiveRangeMeters: Float,
    val bulletDropFactor: Float,
    val moveSpeedFactor: Float,
    val defaultScope: ScopeType = ScopeType.IRON
) {
    M4A1_JHELUM("M4A1 Jhelum", WeaponCategory.ASSAULT_RIFLE, FireMode.AUTO, AmmoType.AMMO_556, 29, 2.0f, 680, 30, 2.1f, 1.3f, 0.95f, 260f, 0.012f, 0.93f),
    AK47_CHINAR("AK-47 Chinar", WeaponCategory.ASSAULT_RIFLE, FireMode.AUTO, AmmoType.AMMO_762, 38, 2.1f, 560, 30, 2.3f, 1.8f, 1.45f, 270f, 0.015f, 0.91f),
    SCAR_KASHMIR("SCAR-L Valley", WeaponCategory.ASSAULT_RIFLE, FireMode.AUTO, AmmoType.AMMO_556, 31, 1.95f, 620, 30, 2.0f, 1.15f, 0.85f, 265f, 0.011f, 0.94f),
    MP40_SONAWARI("MP40 Blitz", WeaponCategory.SMG, FireMode.AUTO, AmmoType.AMMO_9MM, 24, 1.75f, 820, 28, 1.7f, 2.0f, 0.70f, 130f, 0.018f, 0.98f),
    UMP45_SUMBAL("UMP-45 Strike", WeaponCategory.SMG, FireMode.AUTO, AmmoType.AMMO_9MM, 27, 1.8f, 670, 32, 1.85f, 1.6f, 0.75f, 155f, 0.016f, 0.97f),
    M1887_BREAKER("M1887 Twin", WeaponCategory.SHOTGUN, FireMode.SEMI, AmmoType.AMMO_12G, 92, 1.5f, 85, 2, 1.9f, 5.8f, 3.2f, 45f, 0.025f, 0.95f),
    SPAS12_GUARD("SPAS-12 Guard", WeaponCategory.SHOTGUN, FireMode.SEMI, AmmoType.AMMO_12G, 78, 1.5f, 140, 8, 2.4f, 5.2f, 2.6f, 50f, 0.025f, 0.94f),
    AWM_PEAK("AWM Peak", WeaponCategory.SNIPER, FireMode.SEMI, AmmoType.AMMO_300, 118, 2.5f, 42, 5, 2.8f, 0.15f, 3.8f, 650f, 0.008f, 0.88f, ScopeType.SCOPE_8X),
    KAR98_RIDGE("Kar98k Ridge", WeaponCategory.SNIPER, FireMode.SEMI, AmmoType.AMMO_762, 92, 2.4f, 50, 5, 2.5f, 0.25f, 3.2f, 550f, 0.010f, 0.90f, ScopeType.SCOPE_4X),
    DESERT_EAGLE("Desert Eagle", WeaponCategory.PISTOL, FireMode.SEMI, AmmoType.AMMO_9MM, 44, 2.0f, 220, 7, 1.5f, 1.5f, 1.8f, 110f, 0.018f, 1.0f),
    USP_TACTICAL("USP-45", WeaponCategory.PISTOL, FireMode.SEMI, AmmoType.AMMO_9MM, 28, 1.85f, 340, 12, 1.4f, 1.4f, 0.9f, 95f, 0.018f, 1.0f),
    TACTICAL_KNIFE("Chinar Blade", WeaponCategory.MELEE, FireMode.MELEE, AmmoType.AMMO_NONE, 62, 1.4f, 90, 0, 0f, 0f, 0.3f, 3.2f, 0f, 1.04f),
    FRAG_GRENADE("Frag Grenade", WeaponCategory.THROWABLE, FireMode.THROW, AmmoType.AMMO_NONE, 115, 1.0f, 45, 1, 0f, 1.0f, 0.4f, 48f, 0.18f, 1.0f),
    SMOKE_GRENADE("Smoke Canister", WeaponCategory.THROWABLE, FireMode.THROW, AmmoType.AMMO_NONE, 0, 1.0f, 45, 1, 0f, 1.0f, 0.3f, 45f, 0.18f, 1.0f)
}

data class WeaponInstance(
    val weaponId: WeaponId,
    val ammoInMag: Int = weaponId.magSize,
    val scope: ScopeType = weaponId.defaultScope,
    val grip: GripType = GripType.NONE,
    val muzzle: MuzzleType = MuzzleType.NONE,
    val extendedMag: Boolean = false
) {
    val maxMag: Int get() = if (extendedMag && weaponId.magSize > 2) (weaponId.magSize * 1.35f).toInt() else weaponId.magSize
}

enum class HealingItemType(val label: String, val healAmount: Int, val useSeconds: Float) {
    MEDKIT("Medkit", 75, 3.2f),
    BANDAGE("Bandage", 20, 1.5f),
    ENERGY_DRINK("Kahwa Boost", 35, 2.0f)
}

enum class CharacterModelId(
    val displayName: String,
    val gender: String,
    val bio: String,
    val primaryColor: Triple<Float, Float, Float>,
    val accentColor: Triple<Float, Float, Float>,
    val pheranColorKey: String,
    val headStyle: String
) {
    ZAIN_STRIKER("Zain • Black Pheran", "Male", "Traditional Black Wool Pheran with Silver Tilla Embroidery", Triple(0.12f, 0.13f, 0.15f), Triple(0.86f, 0.84f, 0.78f), "black", "male"),
    MEHR_SHADOW("Mehr • Blue Pheran", "Female", "Royal Indigo Kashmiri Pheran with Gold Tilla & Hijab", Triple(0.10f, 0.22f, 0.52f), Triple(0.94f, 0.76f, 0.26f), "blue", "female"),
    AARAV_WARDEN("Aarav • Maroon Pheran", "Male", "Crimson-Maroon Kashmiri Pheran with Gold Embroidery", Triple(0.44f, 0.08f, 0.12f), Triple(0.94f, 0.74f, 0.24f), "maroon", "male"),
    SANA_VALKYRIE("Sana • Green Pheran", "Female", "Kashmir Emerald Pheran with Gold Tilla & Scarf", Triple(0.09f, 0.32f, 0.16f), Triple(0.92f, 0.76f, 0.26f), "green", "female"),
    TARIQ_SCOUT("Tariq • Brown Pheran", "Male", "Walnut Brown Kashmiri Pheran with Bronze Tilla", Triple(0.36f, 0.22f, 0.14f), Triple(0.88f, 0.70f, 0.30f), "brown", "male"),
    KASHIF_PHANTOM("Kashif • Masked Green", "Male", "Masked Tactical Green Pheran with Gold Sozni Trim", Triple(0.09f, 0.32f, 0.16f), Triple(0.92f, 0.76f, 0.26f), "green", "masked")
}

enum class WeaponSkinId(val label: String, val tint: Triple<Float, Float, Float>) {
    FACTORY_MATTE("Factory Matte", Triple(0.22f, 0.24f, 0.27f)),
    CHINAR_GOLD("Chinar Gold", Triple(0.85f, 0.62f, 0.18f)),
    JHELUM_COBALT("Jhelum Cobalt", Triple(0.14f, 0.48f, 0.68f)),
    CRIMSON_RIDGE("Crimson Ridge", Triple(0.72f, 0.16f, 0.18f))
}

// Locked Section 11 Vehicle Dimensions
enum class VehicleType(
    val displayName: String,
    val maxHp: Int,
    val maxSpeedMps: Float,
    val accelMps2: Float,
    val turnSpeedDegPerSec: Float,
    val seats: Int,
    val lengthMeters: Float,
    val widthMeters: Float,
    val heightMeters: Float
) {
    JEEP_4X4("Kashmir 4x4 SUV", 1350, 23f, 9.5f, 75f, 4, 4.5f, 1.9f, 1.8f),
    SEDAN("Valley Sedan", 900, 26f, 11f, 82f, 4, 4.3f, 1.8f, 1.5f),
    MOTORCYCLE("Trail Moto", 550, 31f, 14f, 115f, 2, 2.1f, 0.8f, 1.2f),
    CARGO_TRUCK("Cargo Truck", 1900, 18f, 6.8f, 58f, 4, 6.0f, 2.3f, 2.5f)
}

enum class LootKind { WEAPON, AMMO, HEAL, ARMOR_VEST, HELMET, BACKPACK, ATTACHMENT }

data class WorldLootItem(
    val id: String,
    val kind: LootKind,
    val x: Float,
    val y: Float,
    val z: Float,
    val label: String,
    val weaponId: WeaponId? = null,
    val ammoType: AmmoType? = null,
    val ammoCount: Int = 0,
    val healType: HealingItemType? = null,
    val level: Int = 1,
    val scopeType: ScopeType? = null,
    val gripType: GripType? = null,
    val muzzleType: MuzzleType? = null,
    val isAirdrop: Boolean = false,
    val collected: Boolean = false
)

data class WorldVehicle(
    val id: String,
    val type: VehicleType,
    var x: Float,
    var y: Float,
    var z: Float,
    var yawDeg: Float,
    var speedMps: Float = 0f,
    var hp: Int = type.maxHp,
    var driverId: String? = null,
    val passengerIds: MutableList<String> = mutableListOf(),
    var pitchDeg: Float = 0f,
    var rollDeg: Float = 0f
)

data class HudControlOffsets(
    val fireScale: Float = 1.0f,
    val joystickScale: Float = 1.0f,
    val actionScale: Float = 1.0f,
    val leftHanded: Boolean = false,
    val fireOffsetX: Float = 0f,
    val fireOffsetY: Float = 0f
)

data class AudioSettings(
    val masterVolume: Float = 0.85f,
    val musicVolume: Float = 0.55f,
    val gunfireVolume: Float = 0.90f,
    val footstepsVolume: Float = 0.85f,
    val vehicleVolume: Float = 0.75f,
    val environmentVolume: Float = 0.70f,
    val uiVolume: Float = 0.80f,
    val voiceVolume: Float = 0.85f,
    val muted: Boolean = false,
    val soundDirectionIndicators: Boolean = true
)

data class PlayerSettings(
    val graphicsQuality: GraphicsQuality = GraphicsQuality.HIGH,
    val weatherCondition: WeatherCondition = WeatherCondition.CLEAR_SUNNY,
    val timeOfDay: TimeOfDay = TimeOfDay.AFTERNOON,
    val aimAssistStrength: Float = 0.78f,
    val generalSensitivity: Float = 1.0f,
    val adsSensitivity: Float = 0.72f,
    val scopeSensitivity: Float = 0.50f,
    val gyroEnabled: Boolean = false,
    val gyroSensitivity: Float = 0.85f,
    val defaultCameraPerspective: CameraPerspective = CameraPerspective.TPS,
    val audio: AudioSettings = AudioSettings(),
    val masterAudioEnabled: Boolean = true,
    val voiceChatEnabled: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val showDamageNumbers: Boolean = true,
    val showFpsCounter: Boolean = true,
    val reducedShake: Boolean = false,
    val colorblindMode: Boolean = false,
    val dataSaverMode: Boolean = false,
    val language: AppLanguage = AppLanguage.EN,
    val botDifficulty: BotDifficulty = BotDifficulty.NORMAL,
    val hudOffsets: HudControlOffsets = HudControlOffsets()
)

data class CombatantState(
    val id: String,
    val callsign: String,
    val isBot: Boolean,
    val isLocalPlayer: Boolean,
    val teamId: Int,
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var vz: Float = 0f,
    var yawDeg: Float = 0f,
    var pitchDeg: Float = 0f,
    var hp: Int = 100,
    var maxHp: Int = 100,
    var armorLevel: Int = 0,
    var armorDurability: Int = 0,
    var helmetLevel: Int = 0,
    var helmetDurability: Int = 0,
    var backpackLevel: Int = 1,
    var posture: PostureState = PostureState.STANDING,
    var slideTimer: Float = 0f,
    var vaultTimer: Float = 0f,
    var reloadTimer: Float = 0f,
    var healTimer: Float = 0f,
    var activeHealItem: HealingItemType? = null,
    var fireCooldown: Float = 0f,
    var kills: Int = 0,
    var damageDealt: Int = 0,
    var characterModel: CharacterModelId = CharacterModelId.ZAIN_STRIKER,
    var weaponSkin: WeaponSkinId = WeaponSkinId.FACTORY_MATTE,
    var activeSlot: Int = 0,
    val weaponSlots: Array<WeaponInstance?> = arrayOf(
        WeaponInstance(WeaponId.USP_TACTICAL),
        null,
        WeaponInstance(WeaponId.TACTICAL_KNIFE)
    ),
    val ammoCounts: MutableMap<AmmoType, Int> = mutableMapOf(
        AmmoType.AMMO_556 to 60,
        AmmoType.AMMO_762 to 30,
        AmmoType.AMMO_9MM to 48,
        AmmoType.AMMO_12G to 12,
        AmmoType.AMMO_300 to 10
    ),
    val healBag: MutableMap<HealingItemType, Int> = mutableMapOf(
        HealingItemType.BANDAGE to 3,
        HealingItemType.MEDKIT to 1,
        HealingItemType.ENERGY_DRINK to 1
    ),
    var fragCount: Int = 1,
    var smokeCount: Int = 1,
    var vehicleId: String? = null,
    var seatIndex: Int = -1,
    var isAds: Boolean = false,
    var activeScope: ScopeType = ScopeType.IRON,
    var walkCyclePhase: Float = 0f,
    var muzzleFlashTimer: Float = 0f,
    var deathAnimTimer: Float = 0f,
    var botTargetX: Float = 0f,
    var botTargetZ: Float = 0f,
    var botDecisionTimer: Float = 0f
) {
    val activeWeapon: WeaponInstance? get() = weaponSlots[activeSlot.coerceIn(0, 2)]
    val isAlive: Boolean get() = posture != PostureState.DEAD && hp > 0
}

data class BulletTracer(
    val id: Long,
    var x: Float,
    var y: Float,
    var z: Float,
    val vx: Float,
    var vy: Float,
    val vz: Float,
    val ownerId: String,
    val teamId: Int,
    val weaponId: WeaponId,
    val dropFactor: Float,
    var lifeSeconds: Float = 1.4f
)

data class ActiveGrenade(
    val id: Long,
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    val isSmoke: Boolean,
    val ownerId: String,
    var fuseSeconds: Float = 2.6f,
    var detonated: Boolean = false
)

data class SmokeCloud(
    val x: Float,
    val y: Float,
    val z: Float,
    var remainingSeconds: Float
)

data class KillFeedEntry(
    val id: Long,
    val killerName: String,
    val victimName: String,
    val weaponName: String,
    val isHeadshot: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

data class HitMarkerEvent(
    val isHeadshot: Boolean,
    val damage: Int,
    val isKill: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

data class DamageDirectionIndicator(
    val sourceAngleRad: Float,
    val isGunshotAudioCue: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class MapPin(
    val x: Float,
    val z: Float,
    val label: String = "Squad Pin"
)

data class AirdropCrate(
    val id: String,
    val x: Float,
    var y: Float,
    val z: Float,
    var landed: Boolean = false,
    var looted: Boolean = false
)

data class SafeZoneState(
    var phase: Int = 1,
    var currentCenterX: Float = 0f,
    var currentCenterZ: Float = 0f,
    var currentRadius: Float = 980f,
    var targetCenterX: Float = 40f,
    var targetCenterZ: Float = -30f,
    var targetRadius: Float = 620f,
    var phaseTimerSeconds: Float = 45f,
    var isShrinking: Boolean = false,
    var damagePerSecond: Float = 3f
)

data class MatchConfig(
    val mode: GameMode = GameMode.BR_SOLO,
    val connectionMode: ConnectionMode = ConnectionMode.OFFLINE_BOTS,
    val totalParticipants: Int = 30,
    val fillWithBots: Boolean = true,
    val botDifficulty: BotDifficulty = BotDifficulty.NORMAL,
    val roomCode: String = "",
    val isHost: Boolean = true,
    val selectedCharacter: CharacterModelId = CharacterModelId.ZAIN_STRIKER,
    val selectedWeaponSkin: WeaponSkinId = WeaponSkinId.CHINAR_GOLD,
    val localTeamId: Int = 1,
    val playerCallsign: String = "SumbalRanger"
)

data class MatchResultSummary(
    val mode: GameMode,
    val placement: Int,
    val totalPlayers: Int,
    val kills: Int,
    val damage: Int,
    val survivalSeconds: Int,
    val xpEarned: Int,
    val won: Boolean,
    val teamAScore: Int = 0,
    val teamBScore: Int = 0
)

fun formatDistanceMeters(dx: Float, dz: Float): String {
    val d = sqrt(dx * dx + dz * dz)
    return if (d >= 1000f) "${"%.2f".format(d / 1000f)} km" else "${abs(d.toInt())} m"
}

private fun sqrt(v: Float): Float = kotlin.math.sqrt(v)
