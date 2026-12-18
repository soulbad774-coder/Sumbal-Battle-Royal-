package com.example.engine

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.model.ActiveGrenade
import com.example.model.AirdropCrate
import com.example.model.BulletTracer
import com.example.model.CameraPerspective
import com.example.model.CharacterModelId
import com.example.model.GraphicsQuality
import com.example.model.LootKind
import com.example.model.PostureState
import com.example.model.SafeZoneState
import com.example.model.SmokeCloud
import com.example.model.TimeOfDay
import com.example.model.VehicleType
import com.example.model.WeaponCategory
import com.example.model.WeaponId
import com.example.model.WeatherCondition
import com.example.model.WorldLootItem
import com.example.world.PhysicsEngine
import com.example.world.SumbalWorldData
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class RenderCombatant(
    val id: String,
    val x: Float,
    val y: Float,
    val z: Float,
    val yawDeg: Float,
    val pitchDeg: Float,
    val posture: PostureState,
    val walkPhase: Float,
    val isLocal: Boolean,
    val armorLevel: Int,
    val helmetLevel: Int,
    val muzzleFlash: Boolean,
    val weaponCategory: WeaponCategory?,
    val bodyColor: Triple<Float, Float, Float>,
    val accentColor: Triple<Float, Float, Float>,
    val weaponColor: Triple<Float, Float, Float>,
    val characterModel: CharacterModelId = CharacterModelId.ZAIN_STRIKER,
    val weaponId: WeaponId? = null,
    val isReloading: Boolean = false,
    val reloadProgress: Float = 0f,
    val moveSpeed: Float = 0f,
    val deathProgress: Float = 0f
)

data class RenderVehicle(
    val id: String,
    val type: VehicleType,
    val x: Float,
    val y: Float,
    val z: Float,
    val yawDeg: Float,
    val pitchDeg: Float,
    val rollDeg: Float,
    val speedMps: Float,
    val hpFraction: Float
)

data class RenderSnapshot(
    val cameraPerspective: CameraPerspective = CameraPerspective.TPS,
    val inAircraft: Boolean = false,
    val aircraftX: Float = 0f,
    val aircraftY: Float = 260f,
    val aircraftZ: Float = 0f,
    val aircraftYawDeg: Float = 0f,
    val localX: Float = 0f,
    val localY: Float = 2f,
    val localZ: Float = 0f,
    val localYawDeg: Float = 0f,
    val localPitchDeg: Float = 0f,
    val localPosture: PostureState = PostureState.STANDING,
    val isAds: Boolean = false,
    val scopeFovDeg: Float = 58f,
    val spectateTargetId: String? = null,
    val combatants: List<RenderCombatant> = emptyList(),
    val vehicles: List<RenderVehicle> = emptyList(),
    val lootItems: List<WorldLootItem> = emptyList(),
    val airdrops: List<AirdropCrate> = emptyList(),
    val tracers: List<BulletTracer> = emptyList(),
    val grenades: List<ActiveGrenade> = emptyList(),
    val smokes: List<SmokeCloud> = emptyList(),
    val safeZone: SafeZoneState = SafeZoneState()
)

class SumbalRenderer(
    private val context: Context,
    private val getSnapshot: () -> RenderSnapshot,
    private val getQuality: () -> GraphicsQuality,
    private val getWeather: () -> WeatherCondition,
    private val getTimeOfDay: () -> TimeOfDay
) : GLSurfaceView.Renderer {

    private class WorldProgramLocations(prog: Int) {
        val uMVP = GLES30.glGetUniformLocation(prog, "uMVP")
        val uVP = GLES30.glGetUniformLocation(prog, "uVP")
        val uModel = GLES30.glGetUniformLocation(prog, "uModel")
        val uCamPos = GLES30.glGetUniformLocation(prog, "uCamPos")
        val uSunDir = GLES30.glGetUniformLocation(prog, "uSunDir")
        val uFogColor = GLES30.glGetUniformLocation(prog, "uFogColor")
        val uFogDensity = GLES30.glGetUniformLocation(prog, "uFogDensity")
        val uAmbient = GLES30.glGetUniformLocation(prog, "uAmbient")
        val uTint = GLES30.glGetUniformLocation(prog, "uTint")
        val uTime = GLES30.glGetUniformLocation(prog, "uTime")
        val uDetailLevel = GLES30.glGetUniformLocation(prog, "uDetailLevel")
        val uWindStrength = GLES30.glGetUniformLocation(prog, "uWindStrength")
    }

    private data class CachedTreeInstance(
        val x: Float, val y: Float, val z: Float,
        val scaleXZ: Float, val scaleY: Float,
        val yawDeg: Float,
        val species: SumbalWorldData.TreeSpecies
    )

    private data class CachedPropInstance(
        val model: String,
        val x: Float, val y: Float, val z: Float,
        val sx: Float, val sy: Float, val sz: Float,
        val yawDeg: Float
    )

    private var worldProgram = 0
    private var waterProgram = 0
    private var zoneProgram = 0
    private var skyProgram = 0

    private lateinit var worldLocs: WorldProgramLocations
    private lateinit var waterLocs: WorldProgramLocations
    private var zoneUMvpLoc = -1
    private var zoneUTimeLoc = -1

    private var skyUMvpLoc = -1
    private var skyUSunDirLoc = -1
    private var skyUTopLoc = -1
    private var skyUHorizLoc = -1
    private var skyUTimeLoc = -1
    private var skyUCloudLoc = -1

    private var terrainVbo = 0; private var terrainVao = 0; private var terrainCount = 0
    private var roadsVbo = 0; private var roadsVao = 0; private var roadsCount = 0
    private var waterVbo = 0; private var waterVao = 0; private var waterCount = 0
    private var buildingsVbo = 0; private var buildingsVao = 0; private var buildingsCount = 0
    private var cubeVbo = 0; private var cubeVao = 0; private var cubeCount = 0
    private var cylVbo = 0; private var cylVao = 0; private var cylCount = 0
    private var sphereVbo = 0; private var sphereVao = 0; private var sphereCount = 0
    private var shadowVbo = 0; private var shadowVao = 0; private var shadowCount = 0
    private var skyVbo = 0; private var skyVao = 0; private var skyCount = 0
    private var zoneVbo = 0; private var zoneVao = 0; private var zoneCount = 0

    private val glbMeshes = HashMap<String, GlbGpuMesh>(64)

    private val treeInstances: List<CachedTreeInstance> by lazy { buildCachedTreeList() }
    private val envProps: List<CachedPropInstance> by lazy { buildCachedEnvProps() }
    private val grassInstances: List<CachedPropInstance> by lazy { buildCachedGrassTufts() }

    private var activePrimitiveVao = 0
    private var currentWindStrength = 0f

    private var lastQuality: GraphicsQuality? = null
    private var width = 1
    private var height = 1
    private var animTime = 0f
    private var thunderFlash = 0f
    private var lastFrameNs = System.nanoTime()

    private var camInitialized = false
    private var wasInAircraft = false
    private var lastSpectateId: String? = null
    private var smoothCamX = 0f
    private var smoothCamY = 0f
    private var smoothCamZ = 0f
    private var smoothLookX = 0f
    private var smoothLookY = 0f
    private var smoothLookZ = 0f

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val childMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private fun glZ(wz: Float): Float = -wz

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        worldProgram = createProgram(WORLD_VS, WORLD_FS)
        waterProgram = createProgram(WORLD_VS, WATER_FS)
        zoneProgram = createProgram(ZONE_VS, ZONE_FS)
        skyProgram = createProgram(SKY_VS, SKY_FS)

        worldLocs = WorldProgramLocations(worldProgram)
        waterLocs = WorldProgramLocations(waterProgram)
        zoneUMvpLoc = GLES30.glGetUniformLocation(zoneProgram, "uMVP")
        zoneUTimeLoc = GLES30.glGetUniformLocation(zoneProgram, "uTime")

        skyUMvpLoc = GLES30.glGetUniformLocation(skyProgram, "uMVP")
        skyUSunDirLoc = GLES30.glGetUniformLocation(skyProgram, "uSunDir")
        skyUTopLoc = GLES30.glGetUniformLocation(skyProgram, "uSkyTop")
        skyUHorizLoc = GLES30.glGetUniformLocation(skyProgram, "uSkyHorizon")
        skyUTimeLoc = GLES30.glGetUniformLocation(skyProgram, "uTime")
        skyUCloudLoc = GLES30.glGetUniformLocation(skyProgram, "uCloudCover")

        val roads = WorldMeshBuilder.buildRoadsAndBridgesMesh()
        roadsVbo = uploadVbo(roads); roadsVao = createWorldVao(roadsVbo); roadsCount = roads.size / WorldMeshBuilder.FLOATS_PER_VERTEX

        val water = WorldMeshBuilder.buildWaterMesh()
        waterVbo = uploadVbo(water); waterVao = createWorldVao(waterVbo); waterCount = water.size / WorldMeshBuilder.FLOATS_PER_VERTEX

        val blds = WorldMeshBuilder.buildBuildingsMesh()
        buildingsVbo = uploadVbo(blds); buildingsVao = createWorldVao(buildingsVbo); buildingsCount = blds.size / WorldMeshBuilder.FLOATS_PER_VERTEX

        val cube = WorldMeshBuilder.buildUnitCubeMesh()
        cubeVbo = uploadVbo(cube); cubeVao = createWorldVao(cubeVbo); cubeCount = cube.size / WorldMeshBuilder.FLOATS_PER_VERTEX

        val cyl = WorldMeshBuilder.buildUnitCylinderMesh()
        cylVbo = uploadVbo(cyl); cylVao = createWorldVao(cylVbo); cylCount = cyl.size / WorldMeshBuilder.FLOATS_PER_VERTEX

        val sphere = WorldMeshBuilder.buildUnitSphereMesh()
        sphereVbo = uploadVbo(sphere); sphereVao = createWorldVao(sphereVbo); sphereCount = sphere.size / WorldMeshBuilder.FLOATS_PER_VERTEX

        val shadow = WorldMeshBuilder.buildShadowDiscMesh()
        shadowVbo = uploadVbo(shadow); shadowVao = createWorldVao(shadowVbo); shadowCount = shadow.size / WorldMeshBuilder.FLOATS_PER_VERTEX

        val sky = WorldMeshBuilder.buildSkyDomeMesh()
        skyVbo = uploadVbo(sky); skyVao = createZoneVao(skyVbo); skyCount = sky.size / WorldMeshBuilder.FLOATS_PER_VERTEX

        val zone = WorldMeshBuilder.buildZoneCylinderMesh()
        zoneVbo = uploadVbo(zone); zoneVao = createZoneVao(zoneVbo); zoneCount = zone.size / WorldMeshBuilder.FLOATS_PER_VERTEX

        loadAllGlbAssets()
        rebuildQualityMeshes(getQuality())
    }

    private fun loadAllGlbAssets() {
        val assetFiles = context.assets.list("models").orEmpty()
        for (file in assetFiles) {
            if (file.endsWith(".glb")) {
                glbMeshes[file] = GlbAssetLoader.loadGlbToGpu(context, file)
            }
        }
    }

    private fun rebuildQualityMeshes(quality: GraphicsQuality) {
        lastQuality = quality
        if (terrainVao != 0) GLES30.glDeleteVertexArrays(1, intArrayOf(terrainVao), 0)
        if (terrainVbo != 0) GLES30.glDeleteBuffers(1, intArrayOf(terrainVbo), 0)

        val terrain = WorldMeshBuilder.buildTerrainMesh(quality)
        terrainVbo = uploadVbo(terrain); terrainVao = createWorldVao(terrainVbo); terrainCount = terrain.size / WorldMeshBuilder.FLOATS_PER_VERTEX
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = max(1, w)
        height = max(1, h)
        GLES30.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowNs = System.nanoTime()
        val dt = ((nowNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.08f)
        lastFrameNs = nowNs
        animTime += dt

        val quality = getQuality()
        if (quality != lastQuality) rebuildQualityMeshes(quality)
        val weather = getWeather()
        val timeOfDay = getTimeOfDay()
        val snap = getSnapshot()

        if (weather.hasThunder && thunderFlash <= 0f && Random.nextFloat() < 0.004f) {
            thunderFlash = 0.75f
        } else if (thunderFlash > 0f) {
            thunderFlash = max(0f, thunderFlash - dt * 2.8f)
        }

        val skyFactor = weather.visibilityFactor * (if (weather.rainIntensity > 0f) 0.76f else 1f)
        val skyR = (timeOfDay.skyHorizon.first * skyFactor + thunderFlash * 0.55f).coerceIn(0f, 1f)
        val skyG = (timeOfDay.skyHorizon.second * skyFactor + thunderFlash * 0.58f).coerceIn(0f, 1f)
        val skyB = (timeOfDay.skyHorizon.third * skyFactor + thunderFlash * 0.72f).coerceIn(0f, 1f)
        val topR = (timeOfDay.skyTop.first * skyFactor + thunderFlash * 0.35f).coerceIn(0f, 1f)
        val topG = (timeOfDay.skyTop.second * skyFactor + thunderFlash * 0.38f).coerceIn(0f, 1f)
        val topB = (timeOfDay.skyTop.third * skyFactor + thunderFlash * 0.45f).coerceIn(0f, 1f)
        val ambient = (timeOfDay.ambientScale * weather.visibilityFactor + thunderFlash * 0.65f).coerceIn(0.24f, 1.32f)

        GLES30.glClearColor(skyR, skyG, skyB, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val fov = if (snap.isAds) snap.scopeFovDeg else 62f
        val aspect = width.toFloat() / height.toFloat()
        Matrix.perspectiveM(projMatrix, 0, fov, aspect, 0.25f, quality.drawDistanceMeters)

        val targetCamX: Float; val targetCamY: Float; val targetCamZ: Float
        val targetLookX: Float; val targetLookY: Float; val targetLookZ: Float

        val focusTarget = if (snap.spectateTargetId != null) {
            snap.combatants.firstOrNull { it.id == snap.spectateTargetId }
        } else null

        if (snap.inAircraft) {
            val fx = PhysicsEngine.forwardX(snap.aircraftYawDeg)
            val fz = PhysicsEngine.forwardZ(snap.aircraftYawDeg)
            targetCamX = snap.aircraftX - fx * 28f
            targetCamY = snap.aircraftY + 10.5f
            targetCamZ = glZ(snap.aircraftZ - fz * 28f)
            targetLookX = snap.aircraftX + fx * 14f
            targetLookY = snap.aircraftY - 3f
            targetLookZ = glZ(snap.aircraftZ + fz * 14f)
        } else {
            val tx = focusTarget?.x ?: snap.localX
            val ty = focusTarget?.y ?: snap.localY
            val tz = focusTarget?.z ?: snap.localZ
            val tyaw = focusTarget?.yawDeg ?: snap.localYawDeg
            val tpitch = focusTarget?.pitchDeg ?: snap.localPitchDeg
            val tposture = focusTarget?.posture ?: snap.localPosture

            val pitchRad = Math.toRadians(tpitch.toDouble()).toFloat()
            val cosP = cos(pitchRad)
            val fwdWorldX = PhysicsEngine.forwardX(tyaw) * cosP
            val fwdWorldY = sin(pitchRad)
            val fwdWorldZ = PhysicsEngine.forwardZ(tyaw) * cosP
            val rightWorldX = PhysicsEngine.rightX(tyaw)
            val rightWorldZ = PhysicsEngine.rightZ(tyaw)

            val eyeH = PhysicsEngine.eyeHeightForPosture(tposture)
            if (snap.cameraPerspective == CameraPerspective.FPS && focusTarget == null && tposture != PostureState.DRIVING && tposture != PostureState.PARACHUTING && tposture != PostureState.SKYDIVING) {
                targetCamX = tx
                targetCamY = ty + eyeH
                targetCamZ = glZ(tz)
                targetLookX = targetCamX + fwdWorldX * 20f
                targetLookY = targetCamY + fwdWorldY * 20f
                targetLookZ = glZ(tz + fwdWorldZ * 20f)
            } else {
                val distBack = when {
                    tposture == PostureState.DRIVING -> 6.6f
                    tposture == PostureState.SKYDIVING || tposture == PostureState.PARACHUTING -> 7.2f
                    snap.isAds -> 1.80f
                    else -> 3.55f
                }
                val shoulderOffset = if (tposture == PostureState.DRIVING) 0f else 0.54f
                val camWorldZ = tz - fwdWorldZ * distBack + rightWorldZ * shoulderOffset
                val lookWorldZ = tz + fwdWorldZ * 24f + rightWorldZ * (shoulderOffset * 0.4f)

                targetCamX = tx - fwdWorldX * distBack + rightWorldX * shoulderOffset
                targetCamY = max(ty + 0.4f, ty + eyeH + 0.42f - fwdWorldY * distBack * 0.7f)
                targetCamZ = glZ(camWorldZ)
                targetLookX = tx + fwdWorldX * 24f + rightWorldX * (shoulderOffset * 0.4f)
                targetLookY = ty + eyeH + fwdWorldY * 24f
                targetLookZ = glZ(lookWorldZ)
            }
        }

        val dxCam = targetCamX - smoothCamX
        val dyCam = targetCamY - smoothCamY
        val dzCam = targetCamZ - smoothCamZ
        val jumpSq = dxCam * dxCam + dyCam * dyCam + dzCam * dzCam
        val snapCamera = !camInitialized || wasInAircraft != snap.inAircraft || lastSpectateId != snap.spectateTargetId || jumpSq > 900f

        if (snapCamera) {
            smoothCamX = targetCamX; smoothCamY = targetCamY; smoothCamZ = targetCamZ
            smoothLookX = targetLookX; smoothLookY = targetLookY; smoothLookZ = targetLookZ
            camInitialized = true; wasInAircraft = snap.inAircraft; lastSpectateId = snap.spectateTargetId
        } else {
            val camAlpha = (1f - exp(-26f * dt)).coerceIn(0.25f, 1f)
            smoothCamX += dxCam * camAlpha; smoothCamY += dyCam * camAlpha; smoothCamZ += dzCam * camAlpha
            smoothLookX += (targetLookX - smoothLookX) * camAlpha
            smoothLookY += (targetLookY - smoothLookY) * camAlpha
            smoothLookZ += (targetLookZ - smoothLookZ) * camAlpha
        }

        val camX = smoothCamX; val camY = smoothCamY; val camZ = smoothCamZ
        val lookX = smoothLookX; val lookY = smoothLookY; val lookZ = smoothLookZ

        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        val vfx = lookX - camX; val vfy = lookY - camY; val vfz = lookZ - camZ
        val vLen = sqrt(vfx * vfx + vfy * vfy + vfz * vfz).coerceAtLeast(0.001f)
        val camFwdX = vfx / vLen; val camFwdY = vfy / vLen; val camFwdZ = vfz / vLen

        val sunElev = Math.toRadians(timeOfDay.sunElevationDeg.toDouble()).toFloat()
        val sunDirX = 0.45f * cos(sunElev)
        val sunDirY = sin(sunElev).coerceAtLeast(0.15f)
        val sunDirZ = 0.35f * cos(sunElev)

        // 0. Atmospheric Sky Dome with Sun Halo & Drifting Clouds
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glUseProgram(skyProgram)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, camX, camY - 20f, camZ)
        val skyScale = quality.drawDistanceMeters * 0.85f
        Matrix.scaleM(modelMatrix, 0, skyScale, skyScale * 0.72f, skyScale)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(skyUMvpLoc, 1, false, mvpMatrix, 0)
        GLES30.glUniform3f(skyUSunDirLoc, sunDirX, sunDirY, sunDirZ)
        GLES30.glUniform3f(skyUTopLoc, topR, topG, topB)
        GLES30.glUniform3f(skyUHorizLoc, skyR, skyG, skyB)
        GLES30.glUniform1f(skyUTimeLoc, animTime)
        GLES30.glUniform1f(skyUCloudLoc, if (weather == WeatherCondition.CLEAR_SUNNY) 0.25f else 0.70f)
        drawVao(skyVao, skyCount)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)

        val detailLevel = when (quality) {
            GraphicsQuality.LOW -> 0f
            GraphicsQuality.MEDIUM -> 1f
            GraphicsQuality.HIGH, GraphicsQuality.ULTRA -> 2f
        }

        // 1. Static World Geometry (Terrain, Roads & Bridges, 750 Explorable Kashmiri Buildings)
        Matrix.setIdentityM(modelMatrix, 0)
        System.arraycopy(vpMatrix, 0, mvpMatrix, 0, 16)

        GLES30.glUseProgram(worldProgram)
        setFrameUniforms(worldLocs, weather.fogDensity, ambient, skyR, skyG, skyB, camX, camY, camZ, sunDirX, sunDirY, sunDirZ, detailLevel)
        setWind(0f)
        GLES30.glUniformMatrix4fv(worldLocs.uMVP, 1, false, mvpMatrix, 0)
        if (worldLocs.uVP >= 0) GLES30.glUniformMatrix4fv(worldLocs.uVP, 1, false, vpMatrix, 0)
        GLES30.glUniformMatrix4fv(worldLocs.uModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(worldLocs.uTint, 1f, 1f, 1f)

        drawVao(terrainVao, terrainCount)
        drawVao(roadsVao, roadsCount)
        drawVao(buildingsVao, buildingsCount)

        // 2. Reflective Animated Water
        GLES30.glUseProgram(waterProgram)
        setFrameUniforms(waterLocs, weather.fogDensity, ambient, skyR, skyG, skyB, camX, camY, camZ, sunDirX, sunDirY, sunDirZ, detailLevel)
        GLES30.glUniformMatrix4fv(waterLocs.uMVP, 1, false, mvpMatrix, 0)
        if (waterLocs.uVP >= 0) GLES30.glUniformMatrix4fv(waterLocs.uVP, 1, false, vpMatrix, 0)
        GLES30.glUniformMatrix4fv(waterLocs.uModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(waterLocs.uTint, 1f, 1f, 1f)
        if (waterLocs.uTime >= 0) {
            GLES30.glUniform1f(waterLocs.uTime, if (quality.enableWaterShimmer) animTime else 0f)
        }
        drawVao(waterVao, waterCount)

        // 3. Separate 3D GLB Models (Trees, Grass, Watchtowers, Buildings, Aircraft, Vehicles, Characters, Weapons)
        GLES30.glUseProgram(worldProgram)
        setFrameUniforms(worldLocs, weather.fogDensity, ambient, skyR, skyG, skyB, camX, camY, camZ, sunDirX, sunDirY, sunDirZ, detailLevel)
        if (worldLocs.uVP >= 0) GLES30.glUniformMatrix4fv(worldLocs.uVP, 1, false, vpMatrix, 0)
        activePrimitiveVao = 0

        val baseWind = when (weather) {
            WeatherCondition.THUNDERSTORM -> 0.28f
            WeatherCondition.HEAVY_RAIN -> 0.22f
            WeatherCondition.LIGHT_RAIN, WeatherCondition.CLOUDY -> 0.14f
            else -> 0.09f
        }

        val entityMaxDistSq = quality.drawDistanceMeters * quality.drawDistanceMeters
        val treeMaxDistSq = (quality.drawDistanceMeters * 0.85f).let { it * it }
        val propMaxDistSq = (quality.buildingRenderRadius * 0.68f).let { it * it }
        val grassMaxDistSq = (if (quality == GraphicsQuality.LOW) 24f else 52f).let { it * it }
        val combatantMaxDistSq = quality.buildingRenderRadius * quality.buildingRenderRadius
        val lootMaxDistSq = 65f * 65f

        // 3A. Kashmiri Watchtowers, Scenic Village Buildings, Fences, Rocks & Bushes (.glb)
        setWind(0f)
        for (prop in envProps) {
            val dSq = distSqGl(prop.x, prop.y, prop.z, camX, camY, camZ)
            val maxD = if (prop.model.startsWith("bld_")) entityMaxDistSq else propMaxDistSq
            if (dSq > maxD) continue
            if (dSq > 144f && !isInFrontOfCamera(prop.x, prop.y + 1.5f, prop.z, camX, camY, camZ, camFwdX, camFwdY, camFwdZ)) continue
            val isBush = prop.model == "env_bush.glb"
            setWind(if (isBush) baseWind * 0.7f else 0f)
            glbMeshes[prop.model]?.let { mesh ->
                drawGlb(mesh, prop.x, prop.y, prop.z, prop.sx, prop.sy, prop.sz, prop.yawDeg, 0f, 0f, 1f, 1f, 1f)
            }
        }

        // 3B. Animated 3D Grass Tufts (.glb with vertex wind sway)
        setWind(baseWind * 1.35f)
        val grassMesh = glbMeshes["env_grass_tuft.glb"]
        if (grassMesh != null) {
            val step = if (quality == GraphicsQuality.LOW) 3 else if (quality == GraphicsQuality.MEDIUM) 2 else 1
            for (i in 0 until grassInstances.size step step) {
                val g = grassInstances[i]
                val dSq = distSqGl(g.x, g.y, g.z, camX, camY, camZ)
                if (dSq > grassMaxDistSq) continue
                if (dSq > 49f && !isInFrontOfCamera(g.x, g.y, g.z, camX, camY, camZ, camFwdX, camFwdY, camFwdZ)) continue
                drawGlb(grassMesh, g.x, g.y, g.z, g.sx, g.sy, g.sz, g.yawDeg, 0f, 0f, 1f, 1f, 1f)
            }
        }

        // 3C. Kashmiri Pine, Deodar, Chinar & Apple Trees (.glb with wind + seasonal variation + LOD)
        setWind(baseWind)
        val treeCount = (treeInstances.size * quality.treeDensityFactor).toInt().coerceAtLeast(80)
        val seasonalChinarTint = when (timeOfDay) {
            TimeOfDay.SUNSET, TimeOfDay.SUNRISE -> Triple(1.06f, 0.86f, 0.74f)
            TimeOfDay.NIGHT -> Triple(0.75f, 0.80f, 0.90f)
            else -> Triple(1.0f, 0.96f, 0.92f)
        }
        for (i in 0 until min(treeCount, treeInstances.size)) {
            val t = treeInstances[i]
            val dSq = distSqGl(t.x, t.y + 3f, t.z, camX, camY, camZ)
            if (dSq > treeMaxDistSq) continue
            if (dSq > 169f && !isInFrontOfCamera(t.x, t.y + 3f, t.z, camX, camY, camZ, camFwdX, camFwdY, camFwdZ)) continue

            val modelName = when (t.species) {
                SumbalWorldData.TreeSpecies.KASHMIR_PINE -> "tree_pine.glb"
                SumbalWorldData.TreeSpecies.POPLAR -> "tree_deodar.glb"
                SumbalWorldData.TreeSpecies.CHINAR, SumbalWorldData.TreeSpecies.WILLOW -> "tree_chinar.glb"
                SumbalWorldData.TreeSpecies.APPLE_ORCHARD -> "tree_apple.glb"
            }
            val (tr, tg, tb) = when (t.species) {
                SumbalWorldData.TreeSpecies.WILLOW -> Triple(0.62f, 1.05f, 0.74f)
                SumbalWorldData.TreeSpecies.CHINAR -> seasonalChinarTint
                else -> Triple(1f, 1f, 1f)
            }
            glbMeshes[modelName]?.let { mesh ->
                drawGlb(mesh, t.x, t.y, t.z, t.scaleXZ, t.scaleY, t.scaleXZ, t.yawDeg, 0f, 0f, tr, tg, tb)
            }
        }
        setWind(0f)

        // 3D. Military Transport Aircraft with 4 Spinning Propellers & Retracting Landing Gear
        if (snap.inAircraft) {
            drawAircraft(snap.aircraftX, snap.aircraftY, snap.aircraftZ, snap.aircraftYawDeg)
        }

        // 3E. Vehicles (.glb chassis + 4 spinning .glb wheels)
        for (v in snap.vehicles) {
            val dSq = distSqGl(v.x, v.y, v.z, camX, camY, camZ)
            if (dSq > entityMaxDistSq) continue
            if (dSq > 144f && !isInFrontOfCamera(v.x, v.y, v.z, camX, camY, camZ, camFwdX, camFwdY, camFwdZ)) continue
            if (quality.enableShadows && dSq < 10000f) {
                drawShadowDisc(v.x, v.y + 0.05f, v.z, v.type.widthMeters * 1.35f, v.type.lengthMeters * 1.25f, v.yawDeg)
            }
            drawVehicle(v)
        }

        // 3F. Kashmiri Pheran Combatants (5 color variations + animations + FPS/TPS weapons)
        for (c in snap.combatants) {
            if (c.isLocal && snap.cameraPerspective == CameraPerspective.FPS && !snap.inAircraft && c.posture != PostureState.DRIVING && c.posture != PostureState.DEAD) {
                drawFirstPersonWeaponView(c, camX, camY, camZ)
            } else {
                val dSq = distSqGl(c.x, c.y + 1f, c.z, camX, camY, camZ)
                if (dSq > combatantMaxDistSq) continue
                if (dSq > 64f && !isInFrontOfCamera(c.x, c.y + 1f, c.z, camX, camY, camZ, camFwdX, camFwdY, camFwdZ)) continue
                if (quality.enableShadows && dSq < 6400f && c.posture != PostureState.SKYDIVING && c.posture != PostureState.PARACHUTING && c.posture != PostureState.DEAD) {
                    drawShadowDisc(c.x, c.y + 0.04f, c.z, 0.95f, 1.05f, c.yawDeg)
                }
                drawCombatant(c, simplifiedLod = dSq > 95f * 95f, windStrength = baseWind)
            }
        }
        setWind(0f)

        // 3G. World Loot, Airdrops, Tracers, Grenades, Smokes & Rain
        for (item in snap.lootItems) {
            if (item.collected) continue
            val dSq = distSqGl(item.x, item.y, item.z, camX, camY, camZ)
            if (dSq > lootMaxDistSq) continue
            if (dSq > 25f && !isInFrontOfCamera(item.x, item.y, item.z, camX, camY, camZ, camFwdX, camFwdY, camFwdZ)) continue
            val bob = sin(animTime * 2.8f + item.x) * 0.07f
            val rot = item.x * 15f + animTime * 42f
            when (item.kind) {
                LootKind.WEAPON -> {
                    val (wModel, magModel) = weaponGlbPair(item.weaponId)
                    glbMeshes[wModel]?.let { m ->
                        drawGlb(m, item.x, item.y + 0.24f + bob, item.z, 1.15f, 1.15f, 1.15f, rot, 0f, 14f, 1f, 1f, 1f)
                    }
                    magModel?.let { mm ->
                        glbMeshes[mm]?.let { m ->
                            drawGlb(m, item.x, item.y + 0.24f + bob, item.z, 1.15f, 1.15f, 1.15f, rot, 0f, 14f, 1f, 1f, 1f)
                        }
                    }
                }
                LootKind.AMMO -> drawPrim(cubeVao, cubeCount, item.x, item.y + 0.16f + bob, item.z, 0.36f, 0.22f, 0.26f, rot, 0f, 0f, 0.26f, 0.62f, 0.28f)
                LootKind.HEAL -> drawPrim(cubeVao, cubeCount, item.x, item.y + 0.18f + bob, item.z, 0.38f, 0.18f, 0.30f, rot, 0f, 0f, 0.92f, 0.24f, 0.28f)
                LootKind.ARMOR_VEST -> glbMeshes["char_vest.glb"]?.let { drawGlb(it, item.x, item.y + 0.26f + bob, item.z, 0.85f, 0.85f, 0.85f, rot, 0f, 0f, 1f, 1f, 1f) }
                LootKind.HELMET -> glbMeshes["char_helmet.glb"]?.let { drawGlb(it, item.x, item.y + 0.22f + bob, item.z, 1.4f, 1.4f, 1.4f, rot, 0f, 0f, 1f, 1f, 1f) }
                LootKind.BACKPACK -> glbMeshes["char_backpack.glb"]?.let { drawGlb(it, item.x, item.y + 0.26f + bob, item.z, 0.85f, 0.85f, 0.85f, rot, 0f, 0f, 1f, 1f, 1f) }
                LootKind.ATTACHMENT -> drawPrim(cylVao, cylCount, item.x, item.y + 0.20f + bob, item.z, 0.16f, 0.38f, 0.16f, rot, 85f, 0f, 0.80f, 0.48f, 0.92f)
            }
        }

        for (drop in snap.airdrops) {
            if (!drop.landed) {
                drawPrim(sphereVao, sphereCount, drop.x, drop.y + 4.8f, drop.z, 4.6f, 2.2f, 4.6f, 0f, 0f, 0f, 0.92f, 0.90f, 0.84f)
            }
            drawPrim(cubeVao, cubeCount, drop.x, drop.y + 0.9f, drop.z, 1.8f, 1.8f, 1.8f, 0f, 0f, 0f, 0.16f, 0.36f, 0.65f)
            drawPrim(cubeVao, cubeCount, drop.x, drop.y + 1.82f, drop.z, 1.9f, 0.15f, 1.9f, 0f, 0f, 0f, 0.85f, 0.22f, 0.18f)
            if (!drop.looted) {
                drawPrim(cylVao, cylCount, drop.x, drop.y + 14f, drop.z, 0.55f, 26f, 0.55f, animTime * 35f, 0f, 0f, 0.96f, 0.42f, 0.12f)
            }
        }

        for (t in snap.tracers) {
            if (distSqGl(t.x, t.y, t.z, camX, camY, camZ) <= entityMaxDistSq) {
                drawPrim(cylVao, cylCount, t.x, t.y, t.z, 0.07f, 1.35f, 0.07f, 0f, 90f, 0f, 1.0f, 0.90f, 0.36f)
            }
        }

        for (g in snap.grenades) {
            val gr = if (g.isSmoke) 0.25f else 0.38f
            val gg = if (g.isSmoke) 0.68f else 0.42f
            drawPrim(sphereVao, sphereCount, g.x, g.y + 0.14f, g.z, 0.22f, 0.28f, 0.22f, animTime * 220f, 0f, 0f, gr, gg, 0.22f)
        }

        for (sm in snap.smokes) {
            if (distSqGl(sm.x, sm.y, sm.z, camX, camY, camZ) <= entityMaxDistSq) {
                val p1 = sin(animTime * 1.4f + sm.x) * 0.4f
                drawPrim(sphereVao, sphereCount, sm.x, sm.y + 2.1f, sm.z, 5.8f, 4.4f, 5.8f, animTime * 6f, 0f, 0f, 0.78f, 0.80f, 0.82f)
                drawPrim(sphereVao, sphereCount, sm.x + 1.8f + p1, sm.y + 2.5f, sm.z - 1.2f, 4.2f, 3.6f, 4.2f, -animTime * 5f, 0f, 0f, 0.82f, 0.84f, 0.86f)
            }
        }

        if (weather.rainIntensity > 0.05f && !snap.inAircraft) {
            val dropCount = (20 * weather.rainIntensity).toInt()
            val camWorldZ = -camZ
            for (i in 0 until dropCount) {
                val seed = i * 37.3f
                val rx = camX + sin(seed) * 14f
                val rz = camWorldZ + cos(seed * 1.4f) * 14f
                val ry = camY - 3f + ((10f - (animTime * 22f + i * 1.9f) % 10f))
                drawPrim(cylVao, cylCount, rx, ry, rz, 0.025f, 0.90f, 0.025f, 0f, 0f, 4f, 0.72f, 0.80f, 0.90f)
            }
        }

        GLES30.glBindVertexArray(0)
        activePrimitiveVao = 0

        // 4. Shrinking Safe Zone Energy Field
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(zoneProgram)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, snap.safeZone.currentCenterX, 0f, glZ(snap.safeZone.currentCenterZ))
        Matrix.scaleM(modelMatrix, 0, snap.safeZone.currentRadius, 1f, snap.safeZone.currentRadius)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(zoneUMvpLoc, 1, false, mvpMatrix, 0)
        GLES30.glUniform1f(zoneUTimeLoc, animTime)
        drawVao(zoneVao, zoneCount)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun buildCachedTreeList(): List<CachedTreeInstance> = SumbalWorldData.trees.mapIndexed { idx, t ->
        val y = SumbalWorldData.getRawTerrainHeight(t.x, t.z)
        val baseH = when (t.species) {
            SumbalWorldData.TreeSpecies.KASHMIR_PINE -> 7.6f
            SumbalWorldData.TreeSpecies.POPLAR -> 7.9f
            SumbalWorldData.TreeSpecies.CHINAR, SumbalWorldData.TreeSpecies.WILLOW -> 6.3f
            SumbalWorldData.TreeSpecies.APPLE_ORCHARD -> 3.9f
        }
        val baseRad = when (t.species) {
            SumbalWorldData.TreeSpecies.KASHMIR_PINE -> 2.1f
            SumbalWorldData.TreeSpecies.POPLAR -> 2.4f
            SumbalWorldData.TreeSpecies.CHINAR, SumbalWorldData.TreeSpecies.WILLOW -> 2.6f
            SumbalWorldData.TreeSpecies.APPLE_ORCHARD -> 1.85f
        }
        val sy = (t.height / baseH).coerceIn(0.65f, 2.5f)
        val sxz = (t.canopyRadius / baseRad).coerceIn(0.65f, 2.3f)
        CachedTreeInstance(t.x, y, t.z, sxz, sy, (idx * 53f) % 360f, t.species)
    }

    private fun buildCachedEnvProps(): List<CachedPropInstance> {
        val list = ArrayList<CachedPropInstance>(320)

        // 1. Open-Timber Watchtowers (Watchtower Cross + tactical perimeter posts)
        val wtBld = SumbalWorldData.buildings.firstOrNull { it.landmarkName == "Watchtower Cross" }
        val wtX = wtBld?.cx ?: -18f
        val wtZ = wtBld?.cz ?: 18f
        list.add(CachedPropInstance("bld_watchtower.glb", wtX, SumbalWorldData.getRawTerrainHeight(wtX, wtZ), wtZ, 1.05f, 1.0f, 1.05f, 0f))
        val extraTowers = listOf(
            Triple(892f, 326f, 35f),   // Riverbank Post overlook
            Triple(536f, -792f, 195f), // South Gate overlook
            Triple(-762f, 520f, 110f)  // Old Mill Sector overlook
        )
        for ((tx, tz, tyaw) in extraTowers) {
            list.add(CachedPropInstance("bld_watchtower.glb", tx, SumbalWorldData.getRawTerrainHeight(tx, tz), tz, 1.0f, 1.0f, 1.0f, tyaw))
        }

        // 2. Scenic Perimeter Kashmiri Houses, Shops & Orchard Sheds (using all 5 building GLBs cleanly outside doors)
        val scenicBuildings = listOf(
            CachedPropInstance("bld_kashmiri_wood_house.glb", -375f, SumbalWorldData.getRawTerrainHeight(-375f, 740f), 740f, 1f, 1f, 1f, 160f),
            CachedPropInstance("bld_concrete_house.glb", 855f, SumbalWorldData.getRawTerrainHeight(855f, 255f), 255f, 1f, 1f, 1f, 250f),
            CachedPropInstance("bld_shop.glb", 268f, SumbalWorldData.getRawTerrainHeight(268f, 188f), 188f, 1f, 1f, 1f, 315f),
            CachedPropInstance("bld_shed.glb", -555f, SumbalWorldData.getRawTerrainHeight(-555f, 680f), 680f, 1f, 1f, 1f, 25f)
        )
        for (sb in scenicBuildings) {
            if (!SumbalWorldData.isInsideAnyBuilding(sb.x, sb.z, 6f) && !SumbalWorldData.isNearRoad(sb.x, sb.z, 5f) && !SumbalWorldData.isInWater(sb.x, sb.z, 4f)) {
                list.add(sb)
            }
        }

        // 3. Kashmiri Riverside & Roadside Wooden Fences (env_fence.glb)
        for (i in 0 until SumbalWorldData.willowCanalPoints.size - 1) {
            val p0 = SumbalWorldData.willowCanalPoints[i]
            val p1 = SumbalWorldData.willowCanalPoints[i + 1]
            val dx = p1.x - p0.x; val dz = p1.z - p0.z
            val segLen = sqrt(dx * dx + dz * dz).coerceAtLeast(1f)
            val nx = -dz / segLen; val nz = dx / segLen
            val yaw = Math.toDegrees(atan2(dz.toDouble(), dx.toDouble())).toFloat()
            val steps = (segLen / 18f).toInt().coerceIn(2, 8)
            for (s in 1 until steps) {
                val t = s.toFloat() / steps
                val fx = p0.x + dx * t + nx * (p0.halfWidth + 4.5f)
                val fz = p0.z + dz * t + nz * (p0.halfWidth + 4.5f)
                if (!SumbalWorldData.isNearRoad(fx, fz, 4f)) {
                    list.add(CachedPropInstance("env_fence.glb", fx, SumbalWorldData.getRawTerrainHeight(fx, fz), fz, 1.3f, 1.0f, 1.0f, yaw))
                }
            }
        }

        // 4. Mountain Rocks (env_rock.glb) & Wild Bushes (env_bush.glb)
        var seed = 918273L
        fun nextRand(): Float {
            seed = (seed * 48271L) % 2147483647L
            return seed.toFloat() / 2147483647f
        }
        var rocks = 0; var bushes = 0; var guard = 0
        while ((rocks < 95 || bushes < 140) && guard < 2500) {
            guard++
            val ang = nextRand() * 6.283185f
            val rad = sqrt(nextRand()) * 940f
            val px = cos(ang) * rad
            val pz = sin(ang) * rad
            if (SumbalWorldData.isNearRoad(px, pz, 5f) || SumbalWorldData.isInsideAnyBuilding(px, pz, 4f) || SumbalWorldData.isInWater(px, pz, 2f) || SumbalWorldData.isInsidePlayground(px, pz, 4f)) {
                continue
            }
            val py = SumbalWorldData.getRawTerrainHeight(px, pz)
            val yaw = nextRand() * 360f
            if (rocks < 95 && guard % 2 == 0) {
                val sc = 0.85f + nextRand() * 1.4f
                list.add(CachedPropInstance("env_rock.glb", px, py - 0.08f, pz, sc, sc * 0.9f, sc, yaw))
                rocks++
            } else if (bushes < 140) {
                val sc = 0.8f + nextRand() * 1.1f
                list.add(CachedPropInstance("env_bush.glb", px, py - 0.04f, pz, sc, sc, sc, yaw))
                bushes++
            }
        }
        return list
    }

    private fun buildCachedGrassTufts(): List<CachedPropInstance> {
        val list = ArrayList<CachedPropInstance>(260)
        var seed = 551237L
        fun nextRand(): Float {
            seed = (seed * 48271L) % 2147483647L
            return seed.toFloat() / 2147483647f
        }
        var guard = 0
        while (list.size < 260 && guard < 2400) {
            guard++
            val ang = nextRand() * 6.283185f
            val rad = sqrt(nextRand()) * 920f
            val px = cos(ang) * rad
            val pz = sin(ang) * rad
            if (SumbalWorldData.isNearRoad(px, pz, 3f) || SumbalWorldData.isInsideAnyBuilding(px, pz, 2f) || SumbalWorldData.isInWater(px, pz, 1.5f)) {
                continue
            }
            val py = SumbalWorldData.getRawTerrainHeight(px, pz)
            val sc = 0.85f + nextRand() * 0.85f
            list.add(CachedPropInstance("env_grass_tuft.glb", px, py, pz, sc, sc, sc, nextRand() * 360f))
        }
        return list
    }

    private fun weaponGlbPair(weaponId: WeaponId?): Pair<String, String?> = when (weaponId) {
        WeaponId.AK47_CHINAR -> "weapon_ak47.glb" to "weapon_mag_ak.glb"
        WeaponId.M4A1_JHELUM, WeaponId.SCAR_KASHMIR -> "weapon_m4a1.glb" to "weapon_mag_stanag.glb"
        WeaponId.AWM_PEAK, WeaponId.KAR98_RIDGE -> "weapon_sniper.glb" to null
        WeaponId.M1887_BREAKER, WeaponId.SPAS12_GUARD -> "weapon_shotgun.glb" to null
        WeaponId.MP40_SONAWARI, WeaponId.UMP45_SUMBAL -> "weapon_smg.glb" to null
        WeaponId.DESERT_EAGLE, WeaponId.USP_TACTICAL -> "weapon_pistol.glb" to null
        WeaponId.TACTICAL_KNIFE -> "weapon_knife.glb" to null
        WeaponId.FRAG_GRENADE, WeaponId.SMOKE_GRENADE, null -> "weapon_pistol.glb" to null
    }

    private fun drawShadowDisc(wx: Float, wy: Float, wz: Float, sx: Float, sz: Float, yawDeg: Float) {
        drawPrim(shadowVao, shadowCount, wx, wy, wz, sx, 1f, sz, yawDeg, 0f, 0f, 0.14f, 0.16f, 0.18f)
    }

    private fun distSqGl(wx: Float, wy: Float, wz: Float, camX: Float, camY: Float, camZGl: Float): Float {
        val dx = wx - camX
        val dy = wy - camY
        val dz = glZ(wz) - camZGl
        return dx * dx + dy * dy + dz * dz
    }

    private fun isInFrontOfCamera(
        wx: Float, wy: Float, wz: Float,
        camX: Float, camY: Float, camZGl: Float,
        fwdX: Float, fwdY: Float, fwdZ: Float
    ): Boolean {
        val dx = wx - camX
        val dy = wy - camY
        val dz = glZ(wz) - camZGl
        return (dx * fwdX + dy * fwdY + dz * fwdZ) > -5f
    }

    private fun drawCombatant(c: RenderCombatant, simplifiedLod: Boolean, windStrength: Float) {
        val (_, _, _) = c.bodyColor
        val (ar, ag, ab) = c.accentColor
        val colorKey = c.characterModel.pheranColorKey

        if (c.posture == PostureState.PARACHUTING && c.deathProgress == 0f) {
            drawPrim(sphereVao, sphereCount, c.x, c.y + 3.65f, c.z, 3.8f, 1.55f, 2.3f, c.yawDeg, 0f, 0f, ar, ag, ab)
            drawPrim(cylVao, cylCount, c.x - 0.6f, c.y + 2.4f, c.z, 0.025f, 2.3f, 0.025f, c.yawDeg, 0f, -15f, 0.85f, 0.85f, 0.85f)
            drawPrim(cylVao, cylCount, c.x + 0.6f, c.y + 2.4f, c.z, 0.025f, 2.3f, 0.025f, c.yawDeg, 0f, 15f, 0.85f, 0.85f, 0.85f)
        }

        val torsoGlb = glbMeshes["char_pheran_torso_$colorKey.glb"]
        val skirtGlb = glbMeshes["char_pheran_skirt_$colorKey.glb"]
        val headGlb = glbMeshes["char_head_${c.characterModel.headStyle}.glb"]
        val armGlb = glbMeshes["char_arm_$colorKey.glb"]
        val legGlb = glbMeshes["char_leg_boot.glb"]
        val vestGlb = glbMeshes["char_vest.glb"]
        val helmetGlb = glbMeshes["char_helmet.glb"]
        val packGlb = glbMeshes["char_backpack.glb"]

        // Body posture root orientation (GLB character front is +Z, so rootYaw = c.yawDeg + 180f)
        val rootYaw = c.yawDeg + 180f
        val rootPitch: Float
        val rootRoll: Float
        val rootY: Float
        val crouchOffset: Float

        when {
            c.posture == PostureState.DEAD -> {
                val dp = c.deathProgress
                rootPitch = -86f * dp
                rootRoll = 14f * dp
                rootY = c.y + 0.14f * dp
                crouchOffset = 0f
            }
            c.posture == PostureState.PRONE -> {
                rootPitch = 84f
                rootRoll = 0f
                rootY = c.y + 0.24f
                crouchOffset = 0f
            }
            c.posture == PostureState.SKYDIVING -> {
                rootPitch = 68f
                rootRoll = sin(animTime * 4f + c.x) * 8f
                rootY = c.y + 0.5f
                crouchOffset = 0f
            }
            c.posture == PostureState.SLIDING -> {
                rootPitch = -26f
                rootRoll = 0f
                rootY = c.y
                crouchOffset = -0.45f
            }
            c.posture == PostureState.CROUCHING -> {
                rootPitch = 0f
                rootRoll = 0f
                rootY = c.y
                crouchOffset = -0.42f
            }
            else -> {
                rootPitch = 0f
                rootRoll = 0f
                rootY = c.y
                crouchOffset = 0f
            }
        }

        if (simplifiedLod && c.posture != PostureState.DEAD) {
            val shoulderScale = if (c.characterModel.gender == "Female") 0.90f else 1.04f
            torsoGlb?.let { drawGlbRelative(it, c.x, rootY, c.z, rootYaw, rootPitch, rootRoll, 0f, 1.05f + crouchOffset * 0.5f, 0f, shoulderScale, 1f, 1f, 0f, 0f, 0f, 1f, 1f, 1f) }
            skirtGlb?.let { drawGlbRelative(it, c.x, rootY, c.z, rootYaw, rootPitch, rootRoll, 0f, 0.80f + crouchOffset * 0.5f, 0f, shoulderScale, 1f, 1f, 0f, 0f, 0f, 1f, 1f, 1f) }
            headGlb?.let { drawGlbRelative(it, c.x, rootY, c.z, rootYaw, rootPitch, rootRoll, 0f, 1.56f + crouchOffset, 0f, 1.05f, 1.05f, 1.05f, 0f, 0f, 0f, 1f, 1f, 1f) }
            if (c.muzzleFlash) {
                val fx = PhysicsEngine.forwardX(c.yawDeg); val fz = PhysicsEngine.forwardZ(c.yawDeg)
                drawPrim(sphereVao, sphereCount, c.x + fx * 0.9f, c.y + 1.25f + crouchOffset, c.z + fz * 0.9f, 0.30f, 0.30f, 0.30f, c.yawDeg, 0f, 0f, 1.0f, 0.84f, 0.28f)
            }
            return
        }

        val speedFactor = (c.moveSpeed / 5.5f).coerceIn(0f, 1.25f)
        val stride = sin(c.walkPhase) * speedFactor
        val legSwing = when (c.posture) {
            PostureState.JUMPING -> 24f
            PostureState.PRONE -> 0f
            PostureState.DEAD -> 8f
            else -> stride * 34f
        }
        val pelvisBob = abs(stride) * 0.045f
        val shoulderScale = if (c.characterModel.gender == "Female") 0.90f else 1.04f

        // 1. Boots & Legs
        val legYScale = if (c.posture == PostureState.CROUCHING) 0.64f else 1.0f
        legGlb?.let { leg ->
            drawGlbRelative(leg, c.x, rootY, c.z, rootYaw, rootPitch, rootRoll, -0.13f, 0.0f, 0f, 1f, legYScale, 1f, 0f, -legSwing, 0f, 1f, 1f, 1f)
            drawGlbRelative(leg, c.x, rootY, c.z, rootYaw, rootPitch, rootRoll, 0.13f, 0.0f, 0f, 1f, legYScale, 1f, 0f, legSwing, 0f, 1f, 1f, 1f)
        }

        // 2. Pheran Skirt with dynamic fabric physics & wind flutter
        val torsoY = 1.08f + crouchOffset + pelvisBob
        val fabricFlarePitch = -min(18f, c.moveSpeed * 2.4f) + stride * 8f
        val fabricRoll = cos(c.walkPhase * 0.5f) * 3.5f * speedFactor
        setWind(windStrength * 0.95f)
        skirtGlb?.let { skirt ->
            drawGlbRelative(skirt, c.x, rootY, c.z, rootYaw, rootPitch, rootRoll, 0f, torsoY - 0.24f, 0f, shoulderScale, 1f, 1f, 0f, fabricFlarePitch, fabricRoll, 1f, 1f, 1f)
        }
        setWind(0f)

        // 3. Pheran Torso + Tactical Vest + Backpack
        torsoGlb?.let { torso ->
            drawGlbRelative(torso, c.x, rootY, c.z, rootYaw, rootPitch, rootRoll, 0f, torsoY, 0f, shoulderScale, 1f, 1f, 0f, 0f, 0f, 1f, 1f, 1f)
        }
        if (c.armorLevel > 0) {
            val vTint = if (c.armorLevel >= 3) 0.72f else 0.95f
            vestGlb?.let { vest ->
                drawGlbRelative(vest, c.x, rootY, c.z, rootYaw, rootPitch, rootRoll, 0f, torsoY + 0.06f, 0f, shoulderScale * 0.96f, 0.85f, 0.92f, 0f, 0f, 0f, vTint, vTint, vTint)
            }
        }
        packGlb?.let { pack ->
            drawGlbRelative(pack, c.x, rootY, c.z, rootYaw, rootPitch, rootRoll, 0f, torsoY + 0.05f, -0.24f, 0.92f, 0.92f, 0.92f, 0f, 0f, 0f, 1f, 1f, 1f)
        }

        // 4. Kashmiri Operator Head + Tactical Helmet
        val headY = 1.56f + crouchOffset + pelvisBob
        val headPitch = if (c.posture == PostureState.PRONE) -56f else -c.pitchDeg * 0.35f
        headGlb?.let { head ->
            drawGlbRelative(head, c.x, rootY, c.z, rootYaw, rootPitch, rootRoll, 0f, headY, 0f, 1.05f, 1.05f, 1.05f, 0f, headPitch, 0f, 1f, 1f, 1f)
        }
        if (c.helmetLevel > 0) {
            helmetGlb?.let { helm ->
                drawGlbRelative(helm, c.x, rootY, c.z, rootYaw, rootPitch, rootRoll, 0f, headY + 0.05f, 0f, 1.06f, 1.06f, 1.06f, 0f, headPitch, 0f, 1f, 1f, 1f)
            }
        }

        // 5. Pheran Arms + Reload / Shoot / Sprint Articulation
        val reloadSway = if (c.isReloading) sin(c.reloadProgress * PI.toFloat()) else 0f
        val armAimPitch = if (c.posture == PostureState.DEAD) -15f else -68f - c.pitchDeg * 0.65f + reloadSway * 22f
        val armSwing = if (c.moveSpeed > 0.4f && !c.isReloading && c.weaponCategory == WeaponCategory.MELEE) stride * 28f else 0f
        armGlb?.let { arm ->
            drawGlbRelative(arm, c.x, rootY, c.z, rootYaw, rootPitch, rootRoll, -0.25f * shoulderScale, torsoY + 0.17f, 0.08f, 1f, 1f, 1f, -18f, armAimPitch + armSwing, -8f, 1f, 1f, 1f)
            drawGlbRelative(arm, c.x, rootY, c.z, rootYaw, rootPitch, rootRoll, 0.24f * shoulderScale, torsoY + 0.15f, 0.13f, 1f, 1f, 1f, 28f, armAimPitch - armSwing - reloadSway * 16f, 10f, 1f, 1f, 1f)
        }

        // 6. Realistic 3D Weapon + Detachable Magazine (with recoil & reload drop animation!)
        val (wModel, magModel) = weaponGlbPair(c.weaponId)
        val (wr, wg, wb) = c.weaponColor
        val wtR = 0.55f + wr * 0.45f; val wtG = 0.55f + wg * 0.45f; val wtB = 0.55f + wb * 0.45f
        val recoilKick = if (c.muzzleFlash) -0.07f else 0f
        val recoilClimb = if (c.muzzleFlash) 4.5f else 0f
        val wLocalX = -0.14f
        val wLocalY = torsoY + 0.13f + reloadSway * 0.08f
        val wLocalZ = 0.36f + recoilKick
        val wPitch = (if (c.posture == PostureState.PRONE) -62f else c.pitchDeg) + recoilClimb + reloadSway * 16f
        val wRoll = reloadSway * 26f

        glbMeshes[wModel]?.let { weap ->
            drawGlbRelative(weap, c.x, rootY, c.z, rootYaw, rootPitch, rootRoll, wLocalX, wLocalY, wLocalZ, 1.0f, 1.0f, 1.0f, 180f, wPitch, wRoll, wtR, wtG, wtB)
        }
        magModel?.let { mm ->
            glbMeshes[mm]?.let { mag ->
                val magDropY = wLocalY - reloadSway * 0.26f
                drawGlbRelative(mag, c.x, rootY, c.z, rootYaw, rootPitch, rootRoll, wLocalX - reloadSway * 0.05f, magDropY, wLocalZ, 1.0f, 1.0f, 1.0f, 180f, wPitch, wRoll, wtR, wtG, wtB)
            }
        }

        if (c.muzzleFlash) {
            val fx = PhysicsEngine.forwardX(c.yawDeg); val fz = PhysicsEngine.forwardZ(c.yawDeg)
            val rx = PhysicsEngine.rightX(c.yawDeg); val rz = PhysicsEngine.rightZ(c.yawDeg)
            val tipDist = if (c.weaponCategory == WeaponCategory.SNIPER) 1.05f else 0.78f
            drawPrim(sphereVao, sphereCount, c.x + rx * 0.14f + fx * tipDist, c.y + torsoY + 0.15f, c.z + rz * 0.14f + fz * tipDist, 0.28f, 0.24f, 0.36f, c.yawDeg, c.pitchDeg, 0f, 1.0f, 0.86f, 0.32f)
        }
    }

    private fun drawFirstPersonWeaponView(c: RenderCombatant, camX: Float, camY: Float, camZGl: Float) {
        val pitchRad = Math.toRadians(c.pitchDeg.toDouble()).toFloat()
        val fx = PhysicsEngine.forwardX(c.yawDeg) * cos(pitchRad)
        val fy = sin(pitchRad)
        val fz = PhysicsEngine.forwardZ(c.yawDeg) * cos(pitchRad)
        val rx = PhysicsEngine.rightX(c.yawDeg)
        val rz = PhysicsEngine.rightZ(c.yawDeg)
        val bobY = sin(c.walkPhase) * 0.012f
        val kick = if (c.muzzleFlash) -0.06f else 0f
        val reloadSway = if (c.isReloading) sin(c.reloadProgress * PI.toFloat()) else 0f
        val side = 0.21f - reloadSway * 0.05f
        val (wr, wg, wb) = c.weaponColor
        val wtR = 0.55f + wr * 0.45f; val wtG = 0.55f + wg * 0.45f; val wtB = 0.55f + wb * 0.45f
        val camWorldZ = -camZGl
        val wx = camX + fx * (0.56f + kick) + rx * side
        val wy = camY + fy * (0.56f + kick) - 0.17f + bobY - reloadSway * 0.08f
        val wz = camWorldZ + fz * (0.56f + kick) + rz * side

        val (wModel, magModel) = weaponGlbPair(c.weaponId)
        val wPitch = c.pitchDeg + (if (c.muzzleFlash) 4.0f else 0f) + reloadSway * 18f
        val wRoll = reloadSway * 28f

        glbMeshes[wModel]?.let { weap ->
            drawGlb(weap, wx, wy, wz, 0.94f, 0.94f, 0.94f, c.yawDeg, wPitch, wRoll, wtR, wtG, wtB)
        }
        magModel?.let { mm ->
            glbMeshes[mm]?.let { mag ->
                drawGlb(mag, wx, wy - reloadSway * 0.24f, wz, 0.94f, 0.94f, 0.94f, c.yawDeg, wPitch, wRoll, wtR, wtG, wtB)
            }
        }
        if (c.muzzleFlash) {
            drawPrim(sphereVao, sphereCount, wx + fx * 0.52f, wy + fy * 0.52f + 0.02f, wz + fz * 0.52f, 0.20f, 0.20f, 0.20f, c.yawDeg, 0f, 0f, 1.0f, 0.85f, 0.28f)
        }
    }

    private fun drawVehicle(v: RenderVehicle) {
        val dmgFade = (0.35f + 0.65f * v.hpFraction).coerceIn(0.2f, 1f)
        val fx = PhysicsEngine.forwardX(v.yawDeg); val fz = PhysicsEngine.forwardZ(v.yawDeg)
        val rx = PhysicsEngine.rightX(v.yawDeg); val rz = PhysicsEngine.rightZ(v.yawDeg)
        val wheelSpin = animTime * v.speedMps * 110f

        val modelName = when (v.type) {
            VehicleType.JEEP_4X4 -> "veh_jeep.glb"
            VehicleType.SEDAN -> "veh_sedan.glb"
            VehicleType.MOTORCYCLE -> "veh_moto.glb"
            VehicleType.CARGO_TRUCK -> "veh_truck.glb"
        }
        // Vehicle GLBs face +Z; world yaw 0 faces GL -Z, so add 180f yaw & negate pitch/roll
        glbMeshes[modelName]?.let { chassis ->
            drawGlb(chassis, v.x, v.y, v.z, 1f, 1f, 1f, v.yawDeg + 180f, -v.pitchDeg, -v.rollDeg, dmgFade, dmgFade, dmgFade)
        }

        val wheelMesh = glbMeshes["veh_wheel.glb"]
        if (wheelMesh != null) {
            val wheelOffsetX = v.type.widthMeters * 0.46f
            val wheelOffsetZ = v.type.lengthMeters * 0.34f
            if (v.type == VehicleType.MOTORCYCLE) {
                drawGlb(wheelMesh, v.x + fx * 0.76f, v.y + 0.34f, v.z + fz * 0.76f, 0.55f, 0.92f, 0.92f, v.yawDeg + 180f, -wheelSpin, 0f, 1f, 1f, 1f)
                drawGlb(wheelMesh, v.x - fx * 0.76f, v.y + 0.34f, v.z - fz * 0.76f, 0.55f, 0.92f, 0.92f, v.yawDeg + 180f, -wheelSpin, 0f, 1f, 1f, 1f)
            } else {
                val wScale = if (v.type == VehicleType.CARGO_TRUCK) 1.25f else 1.0f
                val wList = listOf(-1f to -1f, -1f to 1f, 1f to -1f, 1f to 1f)
                for ((sx, sz) in wList) {
                    val wx = v.x + rx * sx * wheelOffsetX + fx * sz * wheelOffsetZ
                    val wz = v.z + rz * sx * wheelOffsetX + fz * sz * wheelOffsetZ
                    drawGlb(wheelMesh, wx, v.y + 0.36f * wScale, wz, wScale, wScale, wScale, v.yawDeg + 180f, -wheelSpin, 0f, 1f, 1f, 1f)
                }
            }
        }
    }

    private fun drawAircraft(x: Float, y: Float, z: Float, yawDeg: Float) {
        val airYaw = yawDeg + 180f
        val bankRoll = sin(animTime * 0.45f) * 2.5f
        glbMeshes["aircraft_body.glb"]?.let { body ->
            drawGlb(body, x, y, z, 1f, 1f, 1f, airYaw, 0f, bankRoll, 1f, 1f, 1f)
        }
        // Landing gear stowed slightly / partially extended
        glbMeshes["aircraft_landing_gear.glb"]?.let { gear ->
            val gearOffset = 0.85f + 0.15f * cos(animTime * 0.6f)
            drawGlb(gear, x, y + gearOffset, z, 1f, 1f, 1f, airYaw, 0f, bankRoll, 1f, 1f, 1f)
        }
        // 4 Wing-mounted spinning turboprop propellers at nacelle fronts
        val propMesh = glbMeshes["aircraft_propeller.glb"]
        if (propMesh != null) {
            val fx = PhysicsEngine.forwardX(yawDeg); val fz = PhysicsEngine.forwardZ(yawDeg)
            val rx = PhysicsEngine.rightX(yawDeg); val rz = PhysicsEngine.rightZ(yawDeg)
            val nacelles = listOf(-8.8f to 3.05f, -4.5f to 3.65f, 4.5f to 3.65f, 8.8f to 3.05f)
            nacelles.forEachIndexed { idx, (lx, lz) ->
                val wx = x - rx * lx + fx * lz
                val wz = z - rz * lx + fz * lz
                val spin = animTime * 2100f + idx * 45f
                drawGlb(propMesh, wx, y + 1.38f, wz, 1f, 1f, 1f, airYaw, 0f, spin, 1f, 1f, 1f)
            }
        }
    }

    private fun drawGlb(
        mesh: GlbGpuMesh,
        wx: Float, wy: Float, wz: Float,
        sx: Float, sy: Float, sz: Float,
        yawDeg: Float, pitchDeg: Float, rollDeg: Float,
        r: Float, g: Float, b: Float
    ) {
        drawPrim(mesh.vao, mesh.vertexCount, wx, wy, wz, sx, sy, sz, yawDeg, pitchDeg, rollDeg, r, g, b)
    }

    private fun drawGlbRelative(
        mesh: GlbGpuMesh,
        rootX: Float, rootY: Float, rootZ: Float,
        rootYawDeg: Float, rootPitchDeg: Float, rootRollDeg: Float,
        lx: Float, ly: Float, lz: Float,
        lsx: Float, lsy: Float, lsz: Float,
        lyawDeg: Float, lpitchDeg: Float, lrollDeg: Float,
        r: Float, g: Float, b: Float
    ) {
        if (mesh.vao == 0 || mesh.vertexCount <= 0) return
        if (activePrimitiveVao != mesh.vao) {
            GLES30.glBindVertexArray(mesh.vao)
            activePrimitiveVao = mesh.vao
        }
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, rootX, rootY, glZ(rootZ))
        if (rootYawDeg != 0f) Matrix.rotateM(modelMatrix, 0, -rootYawDeg, 0f, 1f, 0f)
        if (rootPitchDeg != 0f) Matrix.rotateM(modelMatrix, 0, rootPitchDeg, 1f, 0f, 0f)
        if (rootRollDeg != 0f) Matrix.rotateM(modelMatrix, 0, rootRollDeg, 0f, 0f, 1f)

        Matrix.setIdentityM(childMatrix, 0)
        Matrix.translateM(childMatrix, 0, lx, ly, lz)
        if (lyawDeg != 0f) Matrix.rotateM(childMatrix, 0, lyawDeg, 0f, 1f, 0f)
        if (lpitchDeg != 0f) Matrix.rotateM(childMatrix, 0, lpitchDeg, 1f, 0f, 0f)
        if (lrollDeg != 0f) Matrix.rotateM(childMatrix, 0, lrollDeg, 0f, 0f, 1f)
        Matrix.scaleM(childMatrix, 0, lsx, lsy, lsz)

        val combined = FloatArray(16)
        Matrix.multiplyMM(combined, 0, modelMatrix, 0, childMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, combined, 0)
        GLES30.glUniformMatrix4fv(worldLocs.uMVP, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(worldLocs.uModel, 1, false, combined, 0)
        GLES30.glUniform3f(worldLocs.uTint, r, g, b)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, mesh.vertexCount)
    }

    private fun drawPrim(
        vao: Int, vertexCount: Int,
        wx: Float, wy: Float, wz: Float,
        sx: Float, sy: Float, sz: Float,
        yawDeg: Float, pitchDeg: Float, rollDeg: Float,
        r: Float, g: Float, b: Float
    ) {
        if (vao == 0 || vertexCount <= 0) return
        if (activePrimitiveVao != vao) {
            GLES30.glBindVertexArray(vao)
            activePrimitiveVao = vao
        }
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, wx, wy, glZ(wz))
        if (yawDeg != 0f) Matrix.rotateM(modelMatrix, 0, -yawDeg, 0f, 1f, 0f)
        if (pitchDeg != 0f) Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
        if (rollDeg != 0f) Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(worldLocs.uMVP, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(worldLocs.uModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(worldLocs.uTint, r, g, b)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vertexCount)
    }

    private fun setWind(strength: Float) {
        if (abs(currentWindStrength - strength) > 0.0005f || strength == 0f) {
            currentWindStrength = strength
            if (worldLocs.uWindStrength >= 0) GLES30.glUniform1f(worldLocs.uWindStrength, strength)
            if (worldLocs.uTime >= 0) GLES30.glUniform1f(worldLocs.uTime, animTime)
        }
    }

    private fun setFrameUniforms(
        locs: WorldProgramLocations,
        fogDensity: Float, ambient: Float, skyR: Float, skyG: Float, skyB: Float,
        camX: Float, camY: Float, camZ: Float,
        sunX: Float, sunY: Float, sunZ: Float,
        detailLevel: Float
    ) {
        GLES30.glUniform3f(locs.uCamPos, camX, camY, camZ)
        GLES30.glUniform3f(locs.uSunDir, sunX, sunY, sunZ)
        GLES30.glUniform3f(locs.uFogColor, skyR, skyG, skyB)
        GLES30.glUniform1f(locs.uFogDensity, fogDensity)
        GLES30.glUniform1f(locs.uAmbient, ambient)
        if (locs.uDetailLevel >= 0) {
            GLES30.glUniform1f(locs.uDetailLevel, detailLevel)
        }
        if (locs.uTime >= 0) {
            GLES30.glUniform1f(locs.uTime, animTime)
        }
    }

    private fun drawVao(vao: Int, vertexCount: Int) {
        if (vao == 0 || vertexCount <= 0) return
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vertexCount)
        GLES30.glBindVertexArray(0)
    }

    private fun createWorldVao(vbo: Int): Int {
        val vaos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        val vao = vaos[0]
        val stride = WorldMeshBuilder.FLOATS_PER_VERTEX * 4
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, stride, 6 * 4)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 1, GLES30.GL_FLOAT, false, stride, 9 * 4)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindVertexArray(0)
        return vao
    }

    private fun createZoneVao(vbo: Int): Int {
        val vaos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        val vao = vaos[0]
        val stride = WorldMeshBuilder.FLOATS_PER_VERTEX * 4
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindVertexArray(0)
        return vao
    }

    private fun uploadVbo(data: FloatArray): Int {
        val bufs = IntArray(1)
        GLES30.glGenBuffers(1, bufs, 0)
        val fb: FloatBuffer = ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(data)
        fb.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, bufs[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * 4, fb, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        return bufs[0]
    }

    private fun createProgram(vsCode: String, fsCode: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsCode)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsCode)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        return prog
    }

    private fun compileShader(type: Int, code: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, code)
        GLES30.glCompileShader(shader)
        return shader
    }

    companion object {
        private const val WORLD_VS = """#version 300 es
            precision highp float;
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNorm;
            layout(location = 2) in vec3 aColor;
            layout(location = 3) in float aRough;
            uniform mat4 uMVP;
            uniform mat4 uVP;
            uniform mat4 uModel;
            uniform float uTime;
            uniform float uWindStrength;
            out vec3 vWorldPos;
            out vec3 vNorm;
            out vec3 vColor;
            out float vRough;
            void main() {
                vec4 worldPos = uModel * vec4(aPos, 1.0);
                if (uWindStrength > 0.0001) {
                    float hFactor = clamp(abs(aPos.y) * 0.20, 0.0, 1.25);
                    float w1 = sin(uTime * 2.1 + worldPos.x * 0.35 + worldPos.z * 0.28);
                    float w2 = cos(uTime * 1.45 + worldPos.z * 0.42);
                    worldPos.x += w1 * uWindStrength * hFactor;
                    worldPos.z += w2 * uWindStrength * 0.65 * hFactor;
                    gl_Position = uVP * worldPos;
                } else {
                    gl_Position = uMVP * vec4(aPos, 1.0);
                }
                vWorldPos = worldPos.xyz;
                vNorm = normalize(mat3(uModel) * aNorm);
                vColor = aColor;
                vRough = aRough;
            }
        """

        private const val WORLD_FS = """#version 300 es
            precision mediump float;
            in highp vec3 vWorldPos;
            in vec3 vNorm;
            in vec3 vColor;
            in float vRough;
            uniform highp vec3 uCamPos;
            uniform vec3 uSunDir;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform float uAmbient;
            uniform vec3 uTint;
            uniform float uDetailLevel;
            out vec4 fragColor;

            vec3 acesToneMap(vec3 x) {
                return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
            }

            void main() {
                vec3 N = normalize(vNorm);
                vec3 L = normalize(uSunDir);
                highp vec3 viewVec = uCamPos - vWorldPos;
                highp float dist = length(viewVec);
                vec3 V = viewVec / max(dist, 0.001);

                float micro = 0.0;
                if (uDetailLevel > 0.5 && dist < 140.0) {
                    float f1 = sin(vWorldPos.x * 2.7 + vWorldPos.y * 1.3) * cos(vWorldPos.z * 2.7);
                    float f2 = sin(vWorldPos.x * 9.5 + vWorldPos.z * 8.3) * 0.5;
                    micro = (f1 * 0.038 + f2 * 0.018);
                    N = normalize(N + vec3(f1 * 0.055, 0.0, f2 * 0.055) * vRough);
                }

                vec3 H = normalize(L + V);
                float ndotl = max(dot(N, L), 0.0);
                float hemi = 0.5 + 0.5 * N.y;
                vec3 ambientLight = mix(vec3(0.20, 0.22, 0.26), vec3(0.54, 0.62, 0.74), hemi) * uAmbient;

                float fresnel = pow(1.0 - max(dot(N, V), 0.0), 4.0);
                float specPower = mix(96.0, 10.0, vRough);
                float spec = pow(max(dot(N, H), 0.0), specPower) * mix(0.95, 0.10, vRough) * (0.35 + 0.65 * fresnel);

                vec3 base = clamp(vColor * uTint + vec3(micro), 0.0, 1.0);
                vec3 sunCol = vec3(1.05, 0.98, 0.88) * ndotl * uAmbient;
                vec3 lit = acesToneMap(base * (ambientLight + sunCol) + vec3(spec));

                float fogFactor = clamp(exp(-pow(dist * uFogDensity, 1.35)), 0.0, 1.0);
                vec3 finalCol = mix(uFogColor, lit, fogFactor);
                fragColor = vec4(finalCol, 1.0);
            }
        """

        private const val WATER_FS = """#version 300 es
            precision mediump float;
            in highp vec3 vWorldPos;
            in vec3 vNorm;
            in vec3 vColor;
            in float vRough;
            uniform highp vec3 uCamPos;
            uniform vec3 uSunDir;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform float uAmbient;
            uniform vec3 uTint;
            uniform float uTime;
            out vec4 fragColor;
            void main() {
                float w1 = sin(vWorldPos.x * 0.45 + uTime * 2.2) * 0.07 + cos(vWorldPos.z * 1.1 + uTime * 1.5) * 0.03;
                float w2 = cos(vWorldPos.z * 0.55 - uTime * 1.8) * 0.07 + sin(vWorldPos.x * 1.2 - uTime * 1.3) * 0.03;
                vec3 N = normalize(vec3(w1, 1.0, w2));
                vec3 L = normalize(uSunDir);
                highp vec3 viewVec = uCamPos - vWorldPos;
                highp float dist = length(viewVec);
                vec3 V = viewVec / max(dist, 0.001);
                vec3 H = normalize(L + V);

                float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.2);
                vec3 skyRefl = mix(vColor * uAmbient, uFogColor * 1.08, clamp(fresnel * 0.85, 0.08, 0.90));
                float spec = pow(max(dot(N, H), 0.0), 92.0) * 1.15;
                vec3 lit = skyRefl + vec3(1.0, 0.95, 0.82) * spec;

                float fogFactor = clamp(exp(-pow(dist * uFogDensity, 1.35)), 0.0, 1.0);
                fragColor = vec4(mix(uFogColor, lit, fogFactor), 0.91);
            }
        """

        private const val SKY_VS = """#version 300 es
            precision highp float;
            layout(location = 0) in vec3 aPos;
            uniform mat4 uMVP;
            out vec3 vDir;
            void main() {
                vDir = normalize(aPos);
                gl_Position = uMVP * vec4(aPos, 1.0);
            }
        """

        private const val SKY_FS = """#version 300 es
            precision mediump float;
            in vec3 vDir;
            uniform vec3 uSunDir;
            uniform vec3 uSkyTop;
            uniform vec3 uSkyHorizon;
            uniform float uTime;
            uniform float uCloudCover;
            out vec4 fragColor;
            void main() {
                vec3 d = normalize(vDir);
                float h = clamp(d.y, 0.0, 1.0);
                vec3 sky = mix(uSkyHorizon, uSkyTop, pow(h, 0.55));
                float sunDot = max(dot(d, normalize(uSunDir)), 0.0);
                sky += vec3(1.0, 0.88, 0.68) * (pow(sunDot, 24.0) * 0.35 + pow(sunDot, 160.0) * 0.85);
                if (h > 0.06) {
                    vec2 uv = d.xz / (h + 0.18) + vec2(uTime * 0.008, uTime * 0.004);
                    float c = sin(uv.x * 2.2) * cos(uv.y * 2.4) + sin(uv.x * 4.8 + uv.y * 3.1) * 0.45;
                    float cloudMask = smoothstep(0.35, 0.95, c * 0.5 + 0.5) * uCloudCover * smoothstep(0.06, 0.25, h);
                    sky = mix(sky, vec3(0.96, 0.97, 0.99), cloudMask * 0.52);
                }
                fragColor = vec4(sky, 1.0);
            }
        """

        private const val ZONE_VS = """#version 300 es
            precision highp float;
            layout(location = 0) in vec3 aPos;
            uniform mat4 uMVP;
            out float vY;
            void main() {
                vY = aPos.y;
                gl_Position = uMVP * vec4(aPos, 1.0);
            }
        """

        private const val ZONE_FS = """#version 300 es
            precision mediump float;
            in float vY;
            uniform float uTime;
            out vec4 fragColor;
            void main() {
                float pulse = 0.24 + 0.12 * sin(vY * 0.35 - uTime * 3.5);
                fragColor = vec4(0.14, 0.56, 1.0, pulse);
            }
        """
    }
}
