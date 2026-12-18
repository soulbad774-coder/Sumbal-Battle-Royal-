package com.example

import com.example.model.VehicleType
import com.example.model.WeatherCondition
import com.example.world.PhysicsEngine
import com.example.world.SumbalWorldData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class SumbalWorldDatabaseTest {

    @Test
    fun worldValidationReportPassesAllChecks() {
        val report = SumbalWorldData.runWorldValidationReport()
        report.forEach { check ->
            assertTrue("Check failed: ${check.name} -> ${check.detail}", check.passed)
        }
    }

    @Test
    fun exactBuildingSectorAndCategoryQuotas() {
        val buildings = SumbalWorldData.buildings
        assertEquals(750, buildings.size)

        for (sector in SumbalWorldData.SectorId.entries) {
            val count = buildings.count { it.sector == sector }
            assertEquals("Sector ${sector.label} count mismatch", sector.targetCount, count)
        }

        for (category in SumbalWorldData.BuildingCategory.entries) {
            val count = buildings.count { it.category == category }
            assertEquals("Category ${category.label} count mismatch", category.targetCount, count)
        }

        // All buildings are G+0 or G+1 only
        assertTrue(buildings.all { it.floors in 1..2 })
    }

    @Test
    fun all27LandmarksArePresent() {
        val names = SumbalWorldData.landmarks.map { it.name }.toSet()
        val expected = listOf(
            "Sumbal", "Sumbal Filling Station", "Orchard Ridge", "Old Mill Sector",
            "Hallmark International School", "Gund Ramzan", "Chinar Basin", "Gulshan Pora",
            "Poplar Bend", "Bridgewater Flats", "Riverbank Post", "Govt. Degree College Sumbal",
            "Irfan Book Shop", "Watchtower Cross", "Sumbal Hospital (CHC)", "Sumbal Lake",
            "Valley Notebooks", "Playground Sumbal Inderkote", "Khumani Cricket Play Ground",
            "Willow Canal", "Masjid Fatima Zehra As", "Home", "Mist Fields",
            "DC Brands", "South Gate", "MATAMALL The Food Hub", "Jhelum River"
        )
        assertEquals(27, SumbalWorldData.landmarks.size)
        for (req in expected) {
            assertTrue("Missing landmark: $req", req in names)
        }
    }

    @Test
    fun physicsNorthPlusZOrientationAndConstants() {
        // Yaw 0 faces North (+Z), Yaw 90 faces East (+X)
        assertTrue(abs(PhysicsEngine.forwardX(0f)) < 0.001f)
        assertTrue(abs(PhysicsEngine.forwardZ(0f) - 1f) < 0.001f)
        assertTrue(abs(PhysicsEngine.forwardX(90f) - 1f) < 0.001f)
        assertTrue(abs(PhysicsEngine.forwardZ(90f)) < 0.001f)

        assertEquals(1.80f, PhysicsEngine.CHARACTER_HEIGHT, 0.001f)
        assertEquals(75f, PhysicsEngine.CHARACTER_WEIGHT_KG, 0.001f)
        assertEquals(0.35f, PhysicsEngine.PLAYER_RADIUS, 0.001f)
        assertEquals(1.1f, PhysicsEngine.JUMP_HEIGHT_METERS, 0.001f)
        assertEquals(7, WeatherCondition.entries.size)
    }

    @Test
    fun exportAndValidateDatabaseJsonAssets() {
        val assetsDir = when {
            File("src/main").exists() -> File("src/main/assets/database")
            File("app/src/main").exists() -> File("app/src/main/assets/database")
            else -> error("Cannot locate app/src/main directory")
        }
        assetsDir.mkdirs()

        // 1. world_config.json
        val worldConfig = """
            {
              "gameName": "SUMBAL BATTLE ROYALE",
              "mapRadiusMeters": ${SumbalWorldData.MAP_RADIUS_METERS},
              "mapDiameterMeters": ${SumbalWorldData.MAP_DIAMETER_METERS},
              "playableAreaSqKm": 3.14159,
              "unitScale": "1 unit = 1 metre",
              "northAxis": "+Z",
              "eastAxis": "+X",
              "maxPlayers": 50,
              "targetBuildingCount": ${SumbalWorldData.TARGET_BUILDING_COUNT},
              "characterPhysics": {
                "heightMeters": ${PhysicsEngine.CHARACTER_HEIGHT},
                "weightKg": ${PhysicsEngine.CHARACTER_WEIGHT_KG},
                "collisionRadiusMeters": ${PhysicsEngine.PLAYER_RADIUS},
                "crouchHeightMeters": 1.15,
                "proneHeightMeters": 0.45,
                "walkSpeedMps": 2.2,
                "runSpeedMps": 4.5,
                "sprintSpeedMps": 6.5,
                "crouchSpeedMps": 1.5,
                "proneSpeedMps": 0.8,
                "swimSpeedMps": 1.5,
                "jumpHeightMeters": ${PhysicsEngine.JUMP_HEIGHT_METERS},
                "gravityMps2": 9.81
              }
            }
        """.trimIndent()
        File(assetsDir, "world_config.json").writeText(worldConfig)

        // 2. landmarks.json
        val landmarksJson = buildString {
            appendLine("[")
            SumbalWorldData.landmarks.forEachIndexed { idx, lm ->
                val comma = if (idx < SumbalWorldData.landmarks.lastIndex) "," else ""
                appendLine("""  {"id":"${lm.id}","name":"${esc(lm.name)}","x":${lm.x},"z":${lm.z},"type":"${lm.type.name}","isTacticalHotspot":${lm.isTacticalHotspot},"lootTier":"${esc(lm.lootTier)}"}$comma""")
            }
            append("]")
        }
        File(assetsDir, "landmarks.json").writeText(landmarksJson)

        // 3. roads.json
        val roadsJson = buildString {
            appendLine("[")
            SumbalWorldData.roads.forEachIndexed { idx, r ->
                val comma = if (idx < SumbalWorldData.roads.lastIndex) "," else ""
                appendLine("""  {"id":"${r.id}","x1":${r.x1},"z1":${r.z1},"x2":${r.x2},"z2":${r.z2},"roadClass":"${r.roadClass.name}","widthMeters":${r.width},"surface":"${r.roadClass.surface}","isBridge":${r.isBridge}}$comma""")
            }
            append("]")
        }
        File(assetsDir, "roads.json").writeText(roadsJson)

        // 4. vehicles.json
        val vehiclesJson = buildString {
            appendLine("{")
            appendLine("""  "vehicleTypes": [""")
            VehicleType.entries.forEachIndexed { idx, vt ->
                val comma = if (idx < VehicleType.entries.lastIndex) "," else ""
                appendLine("""    {"type":"${vt.name}","displayName":"${esc(vt.displayName)}","lengthMeters":${vt.lengthMeters},"widthMeters":${vt.widthMeters},"heightMeters":${vt.heightMeters},"seats":${vt.seats},"maxHp":${vt.maxHp},"maxSpeedMps":${vt.maxSpeedMps}}$comma""")
            }
            appendLine("  ],")
            appendLine("""  "spawns": [""")
            SumbalWorldData.vehicleSpawns.forEachIndexed { idx, vs ->
                val comma = if (idx < SumbalWorldData.vehicleSpawns.lastIndex) "," else ""
                appendLine("""    {"id":"${vs.id}","type":"${vs.type.name}","x":${vs.x},"z":${vs.z},"yawDeg":${vs.yawDeg}}$comma""")
            }
            appendLine("  ]")
            append("}")
        }
        File(assetsDir, "vehicles.json").writeText(vehiclesJson)

        // 5. loot.json
        val lootJson = buildString {
            appendLine("{")
            appendLine("""  "categoryLootTables": [""")
            SumbalWorldData.BuildingCategory.entries.forEachIndexed { idx, cat ->
                val comma = if (idx < SumbalWorldData.BuildingCategory.entries.lastIndex) "," else ""
                appendLine("""    {"category":"${cat.name}","label":"${esc(cat.label)}","lootTable":"${cat.lootTable}","majorInterior":${cat.majorInterior}}$comma""")
            }
            appendLine("  ]")
            append("}")
        }
        File(assetsDir, "loot.json").writeText(lootJson)

        // 6. terrain.json
        val terrainJson = buildString {
            appendLine("{")
            appendLine("""  "chinarBasin": {"cx":${SumbalWorldData.CHINAR_LAKE_CX},"cz":${SumbalWorldData.CHINAR_LAKE_CZ},"rx":${SumbalWorldData.CHINAR_LAKE_RX},"rz":${SumbalWorldData.CHINAR_LAKE_RZ}},""")
            appendLine("""  "sumbalLake": {"cx":${SumbalWorldData.SUMBAL_LAKE_CX},"cz":${SumbalWorldData.SUMBAL_LAKE_CZ},"rx":${SumbalWorldData.SUMBAL_LAKE_RX},"rz":${SumbalWorldData.SUMBAL_LAKE_RZ}},""")
            appendLine("""  "jhelumRiver": [${SumbalWorldData.jhelumRiverPoints.joinToString(",") { """{"x":${it.x},"z":${it.z},"halfWidth":${it.halfWidth}}""" }}],""")
            appendLine("""  "willowCanal": [${SumbalWorldData.willowCanalPoints.joinToString(",") { """{"x":${it.x},"z":${it.z},"halfWidth":${it.halfWidth}}""" }}],""")
            appendLine("""  "swDrainage": [${SumbalWorldData.swDrainagePoints.joinToString(",") { """{"x":${it.x},"z":${it.z},"halfWidth":${it.halfWidth}}""" }}],""")
            appendLine("""  "playgrounds": [${SumbalWorldData.playgrounds.joinToString(",") { """{"name":"${esc(it.name)}","cx":${it.cx},"cz":${it.cz},"halfW":${it.halfW},"halfD":${it.halfD},"isCricket":${it.isCricket}}""" }}]""")
            append("}")
        }
        File(assetsDir, "terrain.json").writeText(terrainJson)

        // 7. vegetation.json
        val vegetationJson = buildString {
            appendLine("[")
            SumbalWorldData.trees.forEachIndexed { idx, t ->
                val comma = if (idx < SumbalWorldData.trees.lastIndex) "," else ""
                appendLine("""  {"id":"${t.id}","x":${t.x},"z":${t.z},"height":${t.height},"canopyRadius":${t.canopyRadius},"species":"${t.species.name}"}$comma""")
            }
            append("]")
        }
        File(assetsDir, "vegetation.json").writeText(vegetationJson)

        // 8. buildings.json (all 750 buildings)
        val buildingsJson = buildString {
            appendLine("[")
            SumbalWorldData.buildings.forEachIndexed { idx, b ->
                val comma = if (idx < SumbalWorldData.buildings.lastIndex) "," else ""
                appendLine(
                    """  {"id":"${b.id}","landmarkName":"${esc(b.landmarkName)}","sector":"${b.sector.name}","category":"${b.category.name}","cx":${b.cx},"cz":${b.cz},"width":${b.width},"depth":${b.depth},"floors":${b.floors},"floorHeight":${b.floorHeight},"doorFacing":"${b.doorFacing.name}","hasRooftopAccess":${b.hasRooftopAccess},"majorInterior":${b.majorInterior},"hasDome":${b.hasDome},"isProvisionalPlacement":${b.isProvisionalPlacement}}$comma"""
                )
            }
            append("]")
        }
        File(assetsDir, "buildings.json").writeText(buildingsJson)

        val expectedFiles = listOf(
            "world_config.json", "landmarks.json", "roads.json", "vehicles.json",
            "loot.json", "terrain.json", "vegetation.json", "buildings.json"
        )
        for (name in expectedFiles) {
            val f = File(assetsDir, name)
            assertTrue("Missing asset JSON: $name", f.exists() && f.length() > 10L)
        }
    }

    private fun esc(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"")
}
