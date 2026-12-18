package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import com.example.model.AudioSettings
import com.example.model.BotDifficulty
import com.example.model.CameraPerspective
import com.example.model.CharacterModelId
import com.example.model.GraphicsQuality
import com.example.model.HudControlOffsets
import com.example.model.MatchResultSummary
import com.example.model.PlayerProfile
import com.example.model.PlayerSettings
import com.example.model.TimeOfDay
import com.example.model.WeaponSkinId
import com.example.model.WeatherCondition
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.math.max

private val Context.sumbalDataStore: DataStore<Preferences> by preferencesDataStore(name = "sumbal_prefs")

class LocalPreferencesRepository(private val context: Context) {

    private object Keys {
        val GRAPHICS = stringPreferencesKey("graphics_quality")
        val WEATHER = stringPreferencesKey("weather_condition")
        val TIME_OF_DAY = stringPreferencesKey("time_of_day")
        val AIM_ASSIST = floatPreferencesKey("aim_assist_strength")
        val GEN_SENS = floatPreferencesKey("general_sens")
        val ADS_SENS = floatPreferencesKey("ads_sens")
        val SCOPE_SENS = floatPreferencesKey("scope_sens")
        val GYRO_ENABLED = booleanPreferencesKey("gyro_enabled")
        val GYRO_SENS = floatPreferencesKey("gyro_sens")
        val DEFAULT_CAM = stringPreferencesKey("default_cam")

        // 8-Channel Audio
        val AUD_MASTER = floatPreferencesKey("aud_master")
        val AUD_MUSIC = floatPreferencesKey("aud_music")
        val AUD_GUN = floatPreferencesKey("aud_gun")
        val AUD_FOOT = floatPreferencesKey("aud_foot")
        val AUD_VEH = floatPreferencesKey("aud_veh")
        val AUD_ENV = floatPreferencesKey("aud_env")
        val AUD_UI = floatPreferencesKey("aud_ui")
        val AUD_VOICE = floatPreferencesKey("aud_voice")
        val AUD_MUTED = booleanPreferencesKey("aud_muted")
        val AUD_DIR_IND = booleanPreferencesKey("aud_dir_ind")

        val VOICE_ENABLED = booleanPreferencesKey("voice_enabled")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val SHOW_DMG = booleanPreferencesKey("show_dmg")
        val SHOW_FPS = booleanPreferencesKey("show_fps")
        val REDUCED_SHAKE = booleanPreferencesKey("reduced_shake")
        val COLORBLIND = booleanPreferencesKey("colorblind_mode")
        val DATA_SAVER = booleanPreferencesKey("data_saver")
        val LANGUAGE = stringPreferencesKey("app_language")
        val BOT_DIFF = stringPreferencesKey("bot_difficulty")

        val HUD_LEFT_HAND = booleanPreferencesKey("hud_left_hand")
        val HUD_FIRE_SCALE = floatPreferencesKey("hud_fire_scale")
        val HUD_JOY_SCALE = floatPreferencesKey("hud_joy_scale")
        val HUD_ACT_SCALE = floatPreferencesKey("hud_act_scale")
        val HUD_FIRE_OX = floatPreferencesKey("hud_fire_ox")
        val HUD_FIRE_OY = floatPreferencesKey("hud_fire_oy")

        // Offline Guest Profile keys
        val GUEST_CALLSIGN = stringPreferencesKey("guest_callsign")
        val GUEST_XP = intPreferencesKey("guest_xp")
        val GUEST_KILLS = intPreferencesKey("guest_kills")
        val GUEST_WINS = intPreferencesKey("guest_wins")
        val GUEST_MATCHES = intPreferencesKey("guest_matches")
        val GUEST_CHAR_SKIN = stringPreferencesKey("guest_char_skin")
        val GUEST_WEAP_SKIN = stringPreferencesKey("guest_weap_skin")
    }

    val settingsFlow: Flow<PlayerSettings> = context.sumbalDataStore.data.map { p ->
        val audio = AudioSettings(
            masterVolume = p[Keys.AUD_MASTER] ?: 0.85f,
            musicVolume = p[Keys.AUD_MUSIC] ?: 0.55f,
            gunfireVolume = p[Keys.AUD_GUN] ?: 0.90f,
            footstepsVolume = p[Keys.AUD_FOOT] ?: 0.85f,
            vehicleVolume = p[Keys.AUD_VEH] ?: 0.75f,
            environmentVolume = p[Keys.AUD_ENV] ?: 0.70f,
            uiVolume = p[Keys.AUD_UI] ?: 0.80f,
            voiceVolume = p[Keys.AUD_VOICE] ?: 0.85f,
            muted = p[Keys.AUD_MUTED] ?: false,
            soundDirectionIndicators = p[Keys.AUD_DIR_IND] ?: true
        )
        PlayerSettings(
            graphicsQuality = enumValues<GraphicsQuality>().firstOrNull { it.name == p[Keys.GRAPHICS] } ?: GraphicsQuality.HIGH,
            weatherCondition = enumValues<WeatherCondition>().firstOrNull { it.name == p[Keys.WEATHER] } ?: WeatherCondition.CLEAR_SUNNY,
            timeOfDay = enumValues<TimeOfDay>().firstOrNull { it.name == p[Keys.TIME_OF_DAY] } ?: TimeOfDay.AFTERNOON,
            aimAssistStrength = p[Keys.AIM_ASSIST] ?: 0.78f,
            generalSensitivity = p[Keys.GEN_SENS] ?: 1.0f,
            adsSensitivity = p[Keys.ADS_SENS] ?: 0.72f,
            scopeSensitivity = p[Keys.SCOPE_SENS] ?: 0.50f,
            gyroEnabled = p[Keys.GYRO_ENABLED] ?: false,
            gyroSensitivity = p[Keys.GYRO_SENS] ?: 0.85f,
            defaultCameraPerspective = enumValues<CameraPerspective>().firstOrNull { it.name == p[Keys.DEFAULT_CAM] } ?: CameraPerspective.TPS,
            audio = audio,
            masterAudioEnabled = !audio.muted,
            voiceChatEnabled = p[Keys.VOICE_ENABLED] ?: false,
            hapticsEnabled = p[Keys.HAPTICS] ?: true,
            showDamageNumbers = p[Keys.SHOW_DMG] ?: true,
            showFpsCounter = p[Keys.SHOW_FPS] ?: true,
            reducedShake = p[Keys.REDUCED_SHAKE] ?: false,
            colorblindMode = p[Keys.COLORBLIND] ?: false,
            dataSaverMode = p[Keys.DATA_SAVER] ?: false,
            language = enumValues<AppLanguage>().firstOrNull { it.name == p[Keys.LANGUAGE] } ?: AppLanguage.EN,
            botDifficulty = enumValues<BotDifficulty>().firstOrNull { it.name == p[Keys.BOT_DIFF] } ?: BotDifficulty.NORMAL,
            hudOffsets = HudControlOffsets(
                fireScale = p[Keys.HUD_FIRE_SCALE] ?: 1.0f,
                joystickScale = p[Keys.HUD_JOY_SCALE] ?: 1.0f,
                actionScale = p[Keys.HUD_ACT_SCALE] ?: 1.0f,
                leftHanded = p[Keys.HUD_LEFT_HAND] ?: false,
                fireOffsetX = p[Keys.HUD_FIRE_OX] ?: 0f,
                fireOffsetY = p[Keys.HUD_FIRE_OY] ?: 0f
            )
        )
    }

    val guestProfileFlow: Flow<PlayerProfile> = context.sumbalDataStore.data.map { p ->
        val xp = (p[Keys.GUEST_XP] ?: 0).toLong()
        val level = max(1L, 1L + xp / 500L)
        val wins = (p[Keys.GUEST_WINS] ?: 0).toLong()
        val kills = (p[Keys.GUEST_KILLS] ?: 0).toLong()
        val rp = 1000L + wins * 35L + kills * 4L
        PlayerProfile(
            id = "guest_local",
            userId = "guest_local",
            callsign = p[Keys.GUEST_CALLSIGN] ?: "GuestRanger",
            playerTag = "GUEST-OFFLINE",
            level = level,
            xp = xp,
            rankPoints = rp,
            rankTier = CloudRepository.tierForRankPoints(rp),
            kills = kills,
            wins = wins,
            matchesPlayed = (p[Keys.GUEST_MATCHES] ?: 0).toLong(),
            characterSkin = p[Keys.GUEST_CHAR_SKIN] ?: CharacterModelId.ZAIN_STRIKER.name,
            weaponSkin = p[Keys.GUEST_WEAP_SKIN] ?: WeaponSkinId.CHINAR_GOLD.name,
            achievements = buildList {
                add("FIRST_DROP")
                if (wins > 0) add("SUMBAL_CHAMPION")
                if (kills >= 10) add("SHARPSHOOTER_5")
            }
        )
    }

    suspend fun saveSettings(s: PlayerSettings) {
        context.sumbalDataStore.edit { p ->
            p[Keys.GRAPHICS] = s.graphicsQuality.name
            p[Keys.WEATHER] = s.weatherCondition.name
            p[Keys.TIME_OF_DAY] = s.timeOfDay.name
            p[Keys.AIM_ASSIST] = s.aimAssistStrength
            p[Keys.GEN_SENS] = s.generalSensitivity
            p[Keys.ADS_SENS] = s.adsSensitivity
            p[Keys.SCOPE_SENS] = s.scopeSensitivity
            p[Keys.GYRO_ENABLED] = s.gyroEnabled
            p[Keys.GYRO_SENS] = s.gyroSensitivity
            p[Keys.DEFAULT_CAM] = s.defaultCameraPerspective.name

            p[Keys.AUD_MASTER] = s.audio.masterVolume
            p[Keys.AUD_MUSIC] = s.audio.musicVolume
            p[Keys.AUD_GUN] = s.audio.gunfireVolume
            p[Keys.AUD_FOOT] = s.audio.footstepsVolume
            p[Keys.AUD_VEH] = s.audio.vehicleVolume
            p[Keys.AUD_ENV] = s.audio.environmentVolume
            p[Keys.AUD_UI] = s.audio.uiVolume
            p[Keys.AUD_VOICE] = s.audio.voiceVolume
            p[Keys.AUD_MUTED] = s.audio.muted
            p[Keys.AUD_DIR_IND] = s.audio.soundDirectionIndicators

            p[Keys.VOICE_ENABLED] = s.voiceChatEnabled
            p[Keys.HAPTICS] = s.hapticsEnabled
            p[Keys.SHOW_DMG] = s.showDamageNumbers
            p[Keys.SHOW_FPS] = s.showFpsCounter
            p[Keys.REDUCED_SHAKE] = s.reducedShake
            p[Keys.COLORBLIND] = s.colorblindMode
            p[Keys.DATA_SAVER] = s.dataSaverMode
            p[Keys.LANGUAGE] = s.language.name
            p[Keys.BOT_DIFF] = s.botDifficulty.name

            p[Keys.HUD_LEFT_HAND] = s.hudOffsets.leftHanded
            p[Keys.HUD_FIRE_SCALE] = s.hudOffsets.fireScale
            p[Keys.HUD_JOY_SCALE] = s.hudOffsets.joystickScale
            p[Keys.HUD_ACT_SCALE] = s.hudOffsets.actionScale
            p[Keys.HUD_FIRE_OX] = s.hudOffsets.fireOffsetX
            p[Keys.HUD_FIRE_OY] = s.hudOffsets.fireOffsetY
        }
    }

    suspend fun updateGuestLoadout(callsign: String, charSkin: CharacterModelId, weaponSkin: WeaponSkinId) {
        context.sumbalDataStore.edit { p ->
            p[Keys.GUEST_CALLSIGN] = callsign.trim().ifBlank { "GuestRanger" }.take(24)
            p[Keys.GUEST_CHAR_SKIN] = charSkin.name
            p[Keys.GUEST_WEAP_SKIN] = weaponSkin.name
        }
    }

    suspend fun recordGuestMatch(result: MatchResultSummary) {
        context.sumbalDataStore.edit { p ->
            p[Keys.GUEST_XP] = (p[Keys.GUEST_XP] ?: 0) + result.xpEarned
            p[Keys.GUEST_KILLS] = (p[Keys.GUEST_KILLS] ?: 0) + result.kills
            p[Keys.GUEST_MATCHES] = (p[Keys.GUEST_MATCHES] ?: 0) + 1
            if (result.won) {
                p[Keys.GUEST_WINS] = (p[Keys.GUEST_WINS] ?: 0) + 1
            }
        }
    }
}
