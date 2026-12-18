package com.example.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.model.AudioSettings
import com.example.model.WeaponCategory
import kotlin.concurrent.thread
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class MusicMood {
    OFF, CALM_EXPLORE, COMBAT_TENSION, FINAL_ZONE, VICTORY
}

enum class SurfaceMaterial {
    GRASS, ASPHALT, INDOOR_FLOOR, WATER
}

/**
 * Multi-channel procedural PCM audio engine supporting:
 * - Separate channels (Master, Music, Gunfire, Footsteps, Vehicles, Environment, UI, Voice)
 * - Surface-dependent footsteps & indoor/outdoor gunshot resonance
 * - Adaptive background music loop (Exploration -> Combat -> Final Zone -> Victory)
 */
class TacticalAudioEngine {
    @Volatile
    var audioSettings: AudioSettings = AudioSettings()

    @Volatile
    var currentMusicMood: MusicMood = MusicMood.OFF

    private val sampleRate = 22050
    @Volatile
    private var musicRunning = false
    private var musicThread: Thread? = null

    private fun isMuted(): Boolean = audioSettings.muted || audioSettings.masterVolume <= 0.01f

    fun startAdaptiveMusic(initialMood: MusicMood = MusicMood.CALM_EXPLORE) {
        currentMusicMood = initialMood
        if (musicRunning) return
        musicRunning = true
        musicThread = thread(isDaemon = true, name = "SumbalMusicThread") {
            var track: AudioTrack? = null
            try {
                val bufSamples = sampleRate / 2 // 0.5s chunk
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(bufSamples * 2)
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                track.play()

                val pcm = ShortArray(bufSamples)
                var phaseTime = 0.0
                val dt = 1.0 / sampleRate
                while (musicRunning) {
                    val gain = if (isMuted()) 0f else (audioSettings.masterVolume * audioSettings.musicVolume * 0.22f)
                    val mood = currentMusicMood
                    if (gain <= 0.005f || mood == MusicMood.OFF) {
                        pcm.fill(0)
                    } else {
                        for (i in 0 until bufSamples) {
                            val t = phaseTime
                            val sample = when (mood) {
                                MusicMood.CALM_EXPLORE -> {
                                    // Atmospheric D-minor Kashmir drone + soft plucked notes
                                    val drone = sin(2.0 * Math.PI * 73.42 * t) * 0.35 + sin(2.0 * Math.PI * 110.0 * t) * 0.20
                                    val beat = (t % 2.0)
                                    val arp = sin(2.0 * Math.PI * (if (beat < 1.0) 293.66 else 349.23) * t) * exp(-beat * 2.5) * 0.28
                                    (drone + arp).toFloat()
                                }
                                MusicMood.COMBAT_TENSION -> {
                                    val pulseFreq = if (((t * 2.0).toInt() % 2) == 0) 98.0 else 116.54
                                    val bass = sin(2.0 * Math.PI * pulseFreq * t) * 0.45
                                    val subTick = exp(-((t % 0.25) * 14.0)) * sin(2.0 * Math.PI * 58.0 * t) * 0.45
                                    (bass + subTick).toFloat()
                                }
                                MusicMood.FINAL_ZONE -> {
                                    val siren = sin(2.0 * Math.PI * 440.0 * t) * (0.5 + 0.5 * sin(2.0 * Math.PI * 1.5 * t)) * 0.20
                                    val drum = exp(-((t % 0.20) * 18.0)) * sin(2.0 * Math.PI * 72.0 * t) * 0.55
                                    (siren + drum).toFloat()
                                }
                                MusicMood.VICTORY -> {
                                    val chord = sin(2.0 * Math.PI * 261.63 * t) * 0.30 +
                                        sin(2.0 * Math.PI * 329.63 * t) * 0.25 +
                                        sin(2.0 * Math.PI * 392.00 * t) * 0.25
                                    chord.toFloat()
                                }
                                MusicMood.OFF -> 0f
                            }
                            pcm[i] = (sample * gain).coerceIn(-0.95f, 0.95f).let { (it * Short.MAX_VALUE).toInt().toShort() }
                            phaseTime += dt
                        }
                    }
                    track.write(pcm, 0, pcm.size)
                }
            } catch (_: Exception) {
            } finally {
                try {
                    track?.stop()
                    track?.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun stopAdaptiveMusic() {
        musicRunning = false
        musicThread = null
    }

    fun playGunshot(category: WeaponCategory, indoor: Boolean = false, suppressed: Boolean = false) {
        if (isMuted()) return
        val gain = audioSettings.masterVolume * audioSettings.gunfireVolume * (if (suppressed) 0.48f else 0.72f)
        if (gain <= 0.01f) return

        val durationMs = when (category) {
            WeaponCategory.SNIPER -> 280
            WeaponCategory.SHOTGUN -> 230
            WeaponCategory.ASSAULT_RIFLE -> 135
            WeaponCategory.SMG -> 95
            WeaponCategory.PISTOL -> 115
            WeaponCategory.MELEE -> 75
            WeaponCategory.THROWABLE -> 90
        }
        val baseFreq = when (category) {
            WeaponCategory.SNIPER -> 105f
            WeaponCategory.SHOTGUN -> 90f
            WeaponCategory.ASSAULT_RIFLE -> 150f
            WeaponCategory.SMG -> 195f
            else -> 170f
        } * (if (suppressed) 1.35f else 1f)

        playSynthesizedBurst(durationMs) { t, progress ->
            val env = exp(-progress * (if (indoor) 5.8f else 7.5f))
            val noise = (Random.nextFloat() * 2f - 1f) * (if (suppressed) 0.40f else 0.74f)
            val punch = sin(2f * Math.PI.toFloat() * baseFreq * (1f - progress * 0.5f) * t) * 0.55f
            val echo = if (indoor && progress > 0.35f) sin(2f * Math.PI.toFloat() * 240f * t) * 0.22f else 0f
            (noise + punch + echo) * env * gain
        }
    }

    fun playReload() {
        if (isMuted()) return
        val gain = audioSettings.masterVolume * audioSettings.gunfireVolume * 0.5f
        if (gain <= 0.01f) return
        playSynthesizedBurst(110) { t, p ->
            val click = if (p < 0.28f || p > 0.68f) sin(2f * Math.PI.toFloat() * 940f * t) * 0.55f else 0f
            click * exp(-p * 3f) * gain
        }
    }

    fun playHitMarker(headshot: Boolean) {
        if (isMuted()) return
        val gain = audioSettings.masterVolume * audioSettings.uiVolume * 0.55f
        if (gain <= 0.01f) return
        val freq = if (headshot) 1680f else 1120f
        playSynthesizedBurst(75) { t, p ->
            sin(2f * Math.PI.toFloat() * freq * t) * exp(-p * 9f) * gain
        }
    }

    fun playUiClick() {
        if (isMuted()) return
        val gain = audioSettings.masterVolume * audioSettings.uiVolume * 0.40f
        if (gain <= 0.01f) return
        playSynthesizedBurst(45) { t, p ->
            sin(2f * Math.PI.toFloat() * 780f * t) * exp(-p * 11f) * gain
        }
    }

    fun playFootstep(material: SurfaceMaterial) {
        if (isMuted()) return
        val gain = audioSettings.masterVolume * audioSettings.footstepsVolume * 0.55f
        if (gain <= 0.01f) return
        playSynthesizedBurst(68) { t, p ->
            val (noiseWeight, thudFreq) = when (material) {
                SurfaceMaterial.WATER -> 0.48f to 270f
                SurfaceMaterial.ASPHALT -> 0.22f to 135f
                SurfaceMaterial.INDOOR_FLOOR -> 0.28f to 165f
                SurfaceMaterial.GRASS -> 0.34f to 85f
            }
            val noise = (Random.nextFloat() * 2f - 1f) * noiseWeight
            val thud = sin(2f * Math.PI.toFloat() * thudFreq * t) * 0.30f
            (noise + thud) * exp(-p * 8f) * gain
        }
    }

    fun playExplosion() {
        if (isMuted()) return
        val gain = audioSettings.masterVolume * audioSettings.environmentVolume * 0.85f
        if (gain <= 0.01f) return
        playSynthesizedBurst(440) { t, p ->
            val rumble = sin(2f * Math.PI.toFloat() * 54f * t) * 0.65f
            val blast = (Random.nextFloat() * 2f - 1f) * 0.78f
            (rumble + blast) * exp(-p * 3.6f) * gain
        }
    }

    fun playRainSplash() {
        if (isMuted()) return
        val gain = audioSettings.masterVolume * audioSettings.environmentVolume * 0.16f
        if (gain <= 0.01f) return
        playSynthesizedBurst(180) { _, p ->
            (Random.nextFloat() * 2f - 1f) * exp(-p * 2.2f) * gain
        }
    }

    private fun playSynthesizedBurst(durationMs: Int, generator: (t: Float, progress: Float) -> Float) {
        thread(isDaemon = true) {
            try {
                val numSamples = (sampleRate * durationMs) / 1000
                val pcm = ShortArray(numSamples)
                for (i in 0 until numSamples) {
                    val t = i.toFloat() / sampleRate
                    val p = i.toFloat() / numSamples
                    val sample = generator(t, p).coerceIn(-1f, 1f)
                    pcm[i] = (sample * Short.MAX_VALUE).toInt().toShort()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(durationMs.toLong() + 40L)
                track.release()
            } catch (_: Exception) {
            }
        }
    }
}
