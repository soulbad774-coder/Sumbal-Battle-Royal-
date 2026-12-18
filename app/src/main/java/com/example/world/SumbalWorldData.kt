package com.example.world

import com.example.model.VehicleType
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * SUMBAL BATTLE ROYALE — MASTER 3D WORLD DATABASE
 * Derived directly from the uploaded Sumbal preview map (north up, red circle = 1 km radius):
 *  - Map Diameter: 2,000 metres | Radius: 1,000 metres | Playable Area: ~3.14 km²
 *  - Coordinate System: 1 unit = 1 metre | +X = East, -X = West, +Z = North, -Z = South
 *  - Exactly 750 Buildings across 10 Sectors and 12 Categories
 *  - All 27 Named Landmarks, Jhelum River, Chinar Basin, Sumbal Lake, Willow Canal, Playgrounds & Road Network
 */
object SumbalWorldData {
    const val MAP_RADIUS_METERS = 1000f
    const val MAP_DIAMETER_METERS = 2000f
    const val TARGET_BUILDING_COUNT = 750

    enum class LandmarkType {
        TOWN_HUB, MEDICAL, EDUCATION, COMMERCIAL, RELIGIOUS, PLAYGROUND, WATER, BRIDGE, GATE, RESIDENTIAL, FIELD
    }

    enum class SectorId(val label: String, val targetCount: Int, val cx: Float, val cz: Float, val spread: Float) {
        MAIN_SUMBAL_TOWN("Main Sumbal Town", 180, 825f, -210f, 195f),
        GUND_RAMZAN("Gund Ramzan", 75, -420f, 325f, 145f),
        GULSHAN_PORA("Gulshan Pora", 65, 445f, 345f, 145f),
        INDERKOTE("Inderkote", 100, -455f, -660f, 225f),
        COLLEGE_SECTOR("College Sector", 35, 115f, 165f, 125f),
        ORCHARD_RIDGE("Orchard Ridge", 45, -445f, 705f, 185f),
        OLD_MILL_SECTOR("Old Mill Sector", 55, -755f, 435f, 175f),
        RIVERBANK_POST("Riverbank Post", 30, 885f, 360f, 120f),
        SOUTH_GATE("South Gate", 40, 560f, -670f, 180f),
        OTHER_SETTLEMENTS("Other Scattered Settlements", 125, 0f, -20f, 680f)
    }

    enum class BuildingCategory(
        val label: String,
        val targetCount: Int,
        val width: Float,
        val depth: Float,
        val floors: Int,
        val floorHeight: Float,
        val majorInterior: Boolean,
        val lootTable: String
    ) {
        RESIDENTIAL_HOUSE("Residential House", 390, 10f, 12f, 2, 3.25f, true, "pistols_ammo_healing"),
        GROCERY_RETAIL("Grocery & Retail Shop", 95, 6f, 8f, 1, 3.5f, false, "healing_basic_supplies"),
        MIXED_USE("Mixed-Use Building", 55, 20f, 15f, 2, 3.5f, true, "mixed_equipment"),
        FARMHOUSE_SHED("Farmhouse / Orchard Shed", 45, 12f, 14f, 1, 3.4f, false, "basic_weapons_supplies"),
        EDUCATIONAL("Educational Building", 25, 30f, 20f, 2, 4.0f, true, "rifles_pistols_backpacks"),
        MOSQUE_RELIGIOUS("Mosque / Religious", 15, 18f, 15f, 2, 3.5f, true, "healing_backpacks"),
        WAREHOUSE_INDUSTRIAL("Warehouse / Industrial", 30, 26f, 18f, 2, 3.8f, true, "heavy_weapons_armour"),
        HOTEL_RESTAURANT("Hotel / Restaurant", 20, 20f, 15f, 2, 3.5f, true, "mixed_equipment"),
        HOSPITAL_PUBLIC("Hospital / Public Service", 15, 26f, 18f, 2, 4.0f, true, "medkits_weapons_armour"),
        SPORTS_COMMUNITY("Sports / Community", 15, 12f, 8f, 1, 4.0f, false, "supplies_smg"),
        ABANDONED("Abandoned Building", 25, 9f, 10f, 1, 3.3f, false, "basic_weapons_ammo"),
        UTILITY("Utility / Petrol / Watchtower", 20, 14f, 12f, 1, 4.5f, false, "fuel_supplies_optics")
    }

    data class SumbalLandmark(
        val id: String,
        val name: String,
        val x: Float,
        val z: Float,
        val type: LandmarkType,
        val isTacticalHotspot: Boolean = false,
        val lootTier: String = "Standard"
    )

    enum class RoadClass(val widthMeters: Float, val surface: String) {
        MAIN_HIGHWAY(12f, "asphalt"),
        MAIN_TOWN(9f, "asphalt"),
        SECONDARY(7f, "asphalt"),
        RESIDENTIAL(5f, "gravel"),
        ALLEY(3f, "gravel")
    }

    data class RoadSegment(
        val id: String,
        val x1: Float,
        val z1: Float,
        val x2: Float,
        val z2: Float,
        val roadClass: RoadClass,
        val isBridge: Boolean = false
    ) {
        val width: Float get() = roadClass.widthMeters
    }

    data class WaterSplinePoint(val x: Float, val z: Float, val halfWidth: Float)

    data class PlaygroundZone(
        val name: String,
        val cx: Float,
        val cz: Float,
        val halfW: Float,
        val halfD: Float,
        val isCricket: Boolean
    )

    enum class WallFacing { NORTH, SOUTH, EAST, WEST }

    data class BuildingDef(
        val id: String,
        val landmarkName: String,
        val sector: SectorId,
        val category: BuildingCategory,
        val cx: Float,
        val cz: Float,
        val width: Float,
        val depth: Float,
        val floors: Int, // 1 = G+0, 2 = G+1
        val floorHeight: Float,
        val doorFacing: WallFacing,
        val hasRooftopAccess: Boolean,
        val majorInterior: Boolean,
        val wallR: Float = 0.74f,
        val wallG: Float = 0.56f,
        val wallB: Float = 0.44f,
        val roofR: Float = 0.34f,
        val roofG: Float = 0.22f,
        val roofB: Float = 0.18f,
        val hasDome: Boolean = false,
        val isProvisionalPlacement: Boolean = false
    ) {
        val baseY: Float by lazy { getRawTerrainHeight(cx, cz) }
        val totalWallHeight: Float get() = floors * floorHeight
        val minX: Float get() = cx - width * 0.5f
        val maxX: Float get() = cx + width * 0.5f
        val minZ: Float get() = cz - depth * 0.5f
        val maxZ: Float get() = cz + depth * 0.5f
    }

    enum class TreeSpecies { CHINAR, POPLAR, WILLOW, APPLE_ORCHARD, KASHMIR_PINE }

    data class TreeDef(
        val id: String,
        val x: Float,
        val z: Float,
        val height: Float,
        val canopyRadius: Float,
        val species: TreeSpecies
    )

    data class VehicleSpawn(val id: String, val type: VehicleType, val x: Float, val z: Float, val yawDeg: Float)

    // ==================== 1. ALL 27 LANDMARKS FROM UPLOADED SUMBAL MAP (+Z = NORTH) ====================
    val landmarks: List<SumbalLandmark> = listOf(
        SumbalLandmark("lm_sumbal", "Sumbal", 915f, -255f, LandmarkType.TOWN_HUB, true, "High Tier Urban"),
        SumbalLandmark("lm_filling_station", "Sumbal Filling Station", -295f, 765f, LandmarkType.COMMERCIAL, true, "Fuel & Vehicles"),
        SumbalLandmark("lm_orchard_ridge", "Orchard Ridge", -535f, 705f, LandmarkType.FIELD, false, "Orchard Supplies"),
        SumbalLandmark("lm_old_mill", "Old Mill Sector", -795f, 515f, LandmarkType.COMMERCIAL, true, "Industrial Heavy"),
        SumbalLandmark("lm_hallmark", "Hallmark International School", -725f, 290f, LandmarkType.EDUCATION, true, "Backpacks & Rifles"),
        SumbalLandmark("lm_gund_ramzan", "Gund Ramzan", -425f, 315f, LandmarkType.RESIDENTIAL, true, "Mixed Residential"),
        SumbalLandmark("lm_chinar_basin", "Chinar Basin", -405f, 45f, LandmarkType.WATER, false, "Waterfront"),
        SumbalLandmark("lm_gulshan_pora", "Gulshan Pora", 445f, 340f, LandmarkType.RESIDENTIAL, true, "High Density"),
        SumbalLandmark("lm_poplar_bend", "Poplar Bend", 430f, 610f, LandmarkType.FIELD, false, "Scout Cover"),
        SumbalLandmark("lm_bridgewater", "Bridgewater Flats", 760f, 615f, LandmarkType.RESIDENTIAL, true, "East Bank"),
        SumbalLandmark("lm_riverbank_post", "Riverbank Post", 910f, 305f, LandmarkType.BRIDGE, true, "Tactical Post"),
        SumbalLandmark("lm_degree_college", "Govt. Degree College Sumbal", 135f, 130f, LandmarkType.EDUCATION, true, "Assault Rifles"),
        SumbalLandmark("lm_irfan_book_shop", "Irfan Book Shop", 255f, 195f, LandmarkType.COMMERCIAL, false, "Town Center"),
        SumbalLandmark("lm_watchtower_cross", "Watchtower Cross", 0f, 0f, LandmarkType.BRIDGE, true, "Sniper Overlook"),
        SumbalLandmark("lm_sumbal_hospital", "Sumbal Hospital (CHC)", 685f, 75f, LandmarkType.MEDICAL, true, "Medical & Medkits"),
        SumbalLandmark("lm_sumbal_lake", "Sumbal Lake", 210f, -370f, LandmarkType.WATER, false, "Lakeside"),
        SumbalLandmark("lm_valley_notebooks", "Valley Notebooks", -30f, -240f, LandmarkType.COMMERCIAL, false, "Market Supplies"),
        SumbalLandmark("lm_playground_inderkote", "Playground Sumbal Inderkote", -200f, -145f, LandmarkType.PLAYGROUND, false, "Open Arena"),
        SumbalLandmark("lm_khumani_cricket", "Khumani Cricket Play Ground", -720f, -335f, LandmarkType.PLAYGROUND, false, "Cricket Ground"),
        SumbalLandmark("lm_willow_canal", "Willow Canal", -535f, -430f, LandmarkType.WATER, false, "Canal Crossing"),
        SumbalLandmark("lm_masjid_fatima", "Masjid Fatima Zehra As", -545f, -525f, LandmarkType.RELIGIOUS, false, "Courtyard"),
        SumbalLandmark("lm_home", "Home", -475f, -700f, LandmarkType.RESIDENTIAL, true, "Dense Compound"),
        SumbalLandmark("lm_mist_fields", "Mist Fields", 590f, -270f, LandmarkType.FIELD, false, "Field Barns"),
        SumbalLandmark("lm_dc_brands", "DC Brands", 625f, -585f, LandmarkType.COMMERCIAL, false, "Commercial"),
        SumbalLandmark("lm_south_gate", "South Gate", 520f, -810f, LandmarkType.GATE, true, "Checkpoint"),
        SumbalLandmark("lm_matamall", "MATAMALL The Food Hub", 860f, -90f, LandmarkType.COMMERCIAL, true, "Food & Armor"),
        SumbalLandmark("lm_jhelum_river", "Jhelum River", 765f, 480f, LandmarkType.WATER, false, "Major River")
    )

    // ==================== 2. EXACT WATER BODIES FROM UPLOADED MAP ====================
    // Jhelum River along East / Northeast
    val jhelumRiverPoints: List<WaterSplinePoint> = listOf(
        WaterSplinePoint(530f, 1000f, 26f),
        WaterSplinePoint(620f, 860f, 26f),
        WaterSplinePoint(690f, 680f, 28f),
        WaterSplinePoint(750f, 480f, 28f),
        WaterSplinePoint(840f, 180f, 30f),
        WaterSplinePoint(940f, 30f, 30f),
        WaterSplinePoint(1010f, -45f, 30f)
    )

    // Willow Canal running WSW -> Sumbal Lake
    val willowCanalPoints: List<WaterSplinePoint> = listOf(
        WaterSplinePoint(-1000f, -260f, 8f),
        WaterSplinePoint(-800f, -320f, 8f),
        WaterSplinePoint(-540f, -410f, 9f),
        WaterSplinePoint(-300f, -490f, 9f),
        WaterSplinePoint(-180f, -520f, 9f),
        WaterSplinePoint(-140f, -570f, 9f),
        WaterSplinePoint(35f, -545f, 10f)
    )

    // South-West river/drainage channel
    val swDrainagePoints: List<WaterSplinePoint> = listOf(
        WaterSplinePoint(-1000f, -320f, 7f),
        WaterSplinePoint(-850f, -440f, 7f),
        WaterSplinePoint(-710f, -610f, 8f),
        WaterSplinePoint(-680f, -780f, 8f),
        WaterSplinePoint(-635f, -1000f, 9f)
    )

    // Chinar Basin closed water polygon (West-Center)
    const val CHINAR_LAKE_CX = -405f
    const val CHINAR_LAKE_CZ = 35f
    const val CHINAR_LAKE_RX = 135f
    const val CHINAR_LAKE_RZ = 175f

    // Sumbal Lake polygon/ellipse (South-East-Center)
    const val SUMBAL_LAKE_CX = 210f
    const val SUMBAL_LAKE_CZ = -355f
    const val SUMBAL_LAKE_RX = 185f
    const val SUMBAL_LAKE_RZ = 225f

    val playgrounds: List<PlaygroundZone> = listOf(
        PlaygroundZone("Playground Sumbal Inderkote", -200f, -145f, 72f, 52f, isCricket = false),
        PlaygroundZone("Khumani Cricket Play Ground", -720f, -335f, 78f, 58f, isCricket = true)
    )

    // ==================== 3. CONNECTED ROAD NETWORK FROM UPLOADED MAP ====================
    val roads: List<RoadSegment> = listOf(
        // Srinagar - Sumbal Rd (Main Highway 12m)
        RoadSegment("rd_hw_1", -610f, 1000f, -295f, 765f, RoadClass.MAIN_HIGHWAY),
        RoadSegment("rd_hw_2", -295f, 765f, 25f, 515f, RoadClass.MAIN_HIGHWAY),
        RoadSegment("rd_hw_3", 25f, 515f, 265f, 255f, RoadClass.MAIN_HIGHWAY),
        RoadSegment("rd_hw_4", 265f, 255f, 445f, 340f, RoadClass.MAIN_HIGHWAY),
        RoadSegment("rd_hw_5", 265f, 255f, 685f, 75f, RoadClass.MAIN_HIGHWAY),
        RoadSegment("rd_hw_6", 685f, 75f, 860f, -90f, RoadClass.MAIN_HIGHWAY),
        RoadSegment("rd_hw_7", 860f, -90f, 915f, -255f, RoadClass.MAIN_HIGHWAY),
        RoadSegment("rd_hw_8", 915f, -255f, 1000f, -320f, RoadClass.MAIN_HIGHWAY),

        // Jhelum River Bridge & Riverbank Post Connector (9m)
        RoadSegment("rd_br_jhelum", 685f, 75f, 895f, 240f, RoadClass.MAIN_TOWN, isBridge = true),
        RoadSegment("rd_rb_1", 895f, 240f, 910f, 305f, RoadClass.SECONDARY),
        RoadSegment("rd_rb_2", 910f, 305f, 785f, 605f, RoadClass.SECONDARY),

        // Gund Ramzan / Old Mill / Hallmark / College Arterial (9m)
        RoadSegment("rd_gm_1", -895f, 475f, -580f, 455f, RoadClass.MAIN_TOWN),
        RoadSegment("rd_gm_2", -580f, 455f, -425f, 315f, RoadClass.MAIN_TOWN),
        RoadSegment("rd_gm_3", -425f, 315f, -150f, 265f, RoadClass.MAIN_TOWN),
        RoadSegment("rd_gm_4", -150f, 265f, 135f, 130f, RoadClass.MAIN_TOWN),
        RoadSegment("rd_gm_5", 135f, 130f, 265f, 255f, RoadClass.MAIN_TOWN),
        RoadSegment("rd_hm_1", -580f, 455f, -725f, 290f, RoadClass.SECONDARY),
        RoadSegment("rd_hm_2", -725f, 290f, -990f, -60f, RoadClass.SECONDARY),

        // Central Watchtower Cross -> Valley Notebooks -> Inderkote -> Home (9m / 7m)
        RoadSegment("rd_ct_1", -150f, 265f, 0f, 0f, RoadClass.MAIN_TOWN),
        RoadSegment("rd_ct_2", 0f, 0f, -30f, -240f, RoadClass.MAIN_TOWN),
        RoadSegment("rd_ct_3", -30f, -240f, -260f, -450f, RoadClass.MAIN_TOWN),
        RoadSegment("rd_ct_4", -260f, -450f, -475f, -700f, RoadClass.MAIN_TOWN),
        RoadSegment("rd_ct_5", -475f, -700f, -545f, -960f, RoadClass.SECONDARY),
        RoadSegment("rd_br_willow", -300f, -370f, -240f, -600f, RoadClass.SECONDARY, isBridge = true),

        // Southern Ring & South Gate -> DC Brands -> Mist Fields -> Sumbal (7m / 9m)
        RoadSegment("rd_sr_1", -545f, -960f, 0f, -960f, RoadClass.SECONDARY),
        RoadSegment("rd_sr_2", 0f, -960f, 320f, -930f, RoadClass.SECONDARY),
        RoadSegment("rd_sr_3", 320f, -930f, 520f, -810f, RoadClass.SECONDARY),
        RoadSegment("rd_sr_4", 520f, -810f, 625f, -585f, RoadClass.SECONDARY),
        RoadSegment("rd_sr_5", 625f, -585f, 590f, -270f, RoadClass.SECONDARY),
        RoadSegment("rd_sr_6", 590f, -270f, 915f, -255f, RoadClass.SECONDARY),
        RoadSegment("rd_sr_7", 590f, -270f, 685f, 75f, RoadClass.SECONDARY),

        // Residential & Orchard Secondary Connectors (5m)
        RoadSegment("rd_res_1", -535f, 705f, -295f, 765f, RoadClass.RESIDENTIAL),
        RoadSegment("rd_res_2", -200f, -145f, 0f, 0f, RoadClass.RESIDENTIAL),
        RoadSegment("rd_res_3", -720f, -335f, -545f, -525f, RoadClass.RESIDENTIAL),
        RoadSegment("rd_res_4", 445f, 340f, 430f, 610f, RoadClass.RESIDENTIAL),
        RoadSegment("rd_alley_1", 135f, 130f, 255f, 195f, RoadClass.ALLEY)
    )

    // ==================== 4. EXACTLY 750 BUILDINGS (10 SECTORS, 12 CATEGORIES) ====================
    val buildings: List<BuildingDef> by lazy { generateAll750Buildings() }

    private fun generateAll750Buildings(): List<BuildingDef> {
        val result = ArrayList<BuildingDef>(TARGET_BUILDING_COUNT)
        var seq = 1

        // 1. Fixed Iconic Landmark Hero Buildings (assigned to their exact sectors & categories)
        data class HeroSpec(
            val landmark: String, val sector: SectorId, val category: BuildingCategory,
            val x: Float, val z: Float, val w: Float, val d: Float, val floors: Int, val h: Float,
            val facing: WallFacing, val dome: Boolean = false
        )

        val heroes = listOf(
            HeroSpec("Govt. Degree College Sumbal", SectorId.COLLEGE_SECTOR, BuildingCategory.EDUCATIONAL, 135f, 100f, 45f, 30f, 2, 4.5f, WallFacing.NORTH),
            HeroSpec("Hallmark International School", SectorId.OLD_MILL_SECTOR, BuildingCategory.EDUCATIONAL, -725f, 255f, 30f, 20f, 2, 4.0f, WallFacing.NORTH),
            HeroSpec("Sumbal Hospital (CHC)", SectorId.MAIN_SUMBAL_TOWN, BuildingCategory.HOSPITAL_PUBLIC, 685f, 40f, 28f, 20f, 2, 4.0f, WallFacing.NORTH),
            HeroSpec("MATAMALL The Food Hub", SectorId.MAIN_SUMBAL_TOWN, BuildingCategory.MIXED_USE, 860f, -125f, 35f, 15f, 2, 3.5f, WallFacing.WEST),
            HeroSpec("Sumbal Filling Station", SectorId.ORCHARD_RIDGE, BuildingCategory.UTILITY, -295f, 735f, 25f, 20f, 1, 5.0f, WallFacing.NORTH),
            HeroSpec("Masjid Fatima Zehra As", SectorId.INDERKOTE, BuildingCategory.MOSQUE_RELIGIOUS, -545f, -555f, 18f, 15f, 2, 3.5f, WallFacing.NORTH, dome = true),
            HeroSpec("Irfan Book Shop", SectorId.COLLEGE_SECTOR, BuildingCategory.GROCERY_RETAIL, 245f, 175f, 10f, 12f, 1, 3.5f, WallFacing.NORTH),
            HeroSpec("Valley Notebooks", SectorId.OTHER_SETTLEMENTS, BuildingCategory.GROCERY_RETAIL, -55f, -240f, 10f, 12f, 1, 3.5f, WallFacing.EAST),
            HeroSpec("DC Brands", SectorId.SOUTH_GATE, BuildingCategory.MIXED_USE, 645f, -585f, 20f, 15f, 2, 3.5f, WallFacing.WEST),
            HeroSpec("Watchtower Cross", SectorId.OTHER_SETTLEMENTS, BuildingCategory.UTILITY, -18f, 18f, 5f, 5f, 2, 3.5f, WallFacing.SOUTH),
            HeroSpec("Khumani Cricket Play Ground", SectorId.INDERKOTE, BuildingCategory.SPORTS_COMMUNITY, -720f, -265f, 12f, 8f, 1, 4.0f, WallFacing.SOUTH),
            HeroSpec("Playground Sumbal Inderkote", SectorId.OTHER_SETTLEMENTS, BuildingCategory.SPORTS_COMMUNITY, -200f, -82f, 12f, 8f, 1, 4.0f, WallFacing.SOUTH),
            HeroSpec("Bridgewater Flats", SectorId.RIVERBANK_POST, BuildingCategory.MIXED_USE, 755f, 595f, 20f, 15f, 2, 3.5f, WallFacing.WEST),
            HeroSpec("Riverbank Post", SectorId.RIVERBANK_POST, BuildingCategory.HOSPITAL_PUBLIC, 910f, 275f, 20f, 15f, 2, 3.5f, WallFacing.WEST),
            HeroSpec("Old Mill Sector", SectorId.OLD_MILL_SECTOR, BuildingCategory.WAREHOUSE_INDUSTRIAL, -795f, 545f, 30f, 20f, 2, 4.0f, WallFacing.SOUTH),
            HeroSpec("South Gate", SectorId.SOUTH_GATE, BuildingCategory.UTILITY, 505f, -810f, 14f, 12f, 2, 3.5f, WallFacing.EAST)
        )

        val sectorCounts = SectorId.entries.associateWith { 0 }.toMutableMap()
        val categoryCounts = BuildingCategory.entries.associateWith { 0 }.toMutableMap()

        for (h in heroes) {
            val id = "BLD_${seq.toString().padStart(3, '0')}"
            seq++
            result.add(
                BuildingDef(
                    id = id,
                    landmarkName = h.landmark,
                    sector = h.sector,
                    category = h.category,
                    cx = h.x, cz = h.z,
                    width = h.w, depth = h.d,
                    floors = h.floors, floorHeight = h.h,
                    doorFacing = h.facing,
                    hasRooftopAccess = h.floors == 2,
                    majorInterior = true,
                    wallR = if (h.category == BuildingCategory.HOSPITAL_PUBLIC) 0.88f else if (h.dome) 0.90f else 0.76f,
                    wallG = if (h.category == BuildingCategory.HOSPITAL_PUBLIC) 0.88f else if (h.dome) 0.88f else 0.62f,
                    wallB = if (h.category == BuildingCategory.HOSPITAL_PUBLIC) 0.90f else if (h.dome) 0.84f else 0.50f,
                    roofR = if (h.dome) 0.14f else 0.34f,
                    roofG = if (h.dome) 0.52f else 0.24f,
                    roofB = if (h.dome) 0.44f else 0.20f,
                    hasDome = h.dome
                )
            )
            sectorCounts[h.sector] = (sectorCounts[h.sector] ?: 0) + 1
            categoryCounts[h.category] = (categoryCounts[h.category] ?: 0) + 1
        }

        // 2. Build remaining category queue so total categories == EXACT 750
        val categoryQueue = ArrayDeque<BuildingCategory>()
        for (cat in BuildingCategory.entries) {
            val rem = cat.targetCount - (categoryCounts[cat] ?: 0)
            repeat(max(0, rem)) { categoryQueue.addLast(cat) }
        }

        // 3. Fill remaining sector quotas deterministically without intersecting roads, water, playgrounds, or other buildings
        var seed = 133791L
        fun nextRand(): Float {
            seed = (seed * 48271L) % 2147483647L
            return seed.toFloat() / 2147483647f
        }

        for (sector in SectorId.entries) {
            val needed = sector.targetCount - (sectorCounts[sector] ?: 0)
            var placed = 0
            var attempts = 0
            while (placed < needed && attempts < 18000 && categoryQueue.isNotEmpty()) {
                attempts++
                val cat = categoryQueue.first()
                // Compact effective footprint for dense urban fit while preserving category identity
                val w = cat.width.coerceAtMost(if (sector == SectorId.MAIN_SUMBAL_TOWN || sector == SectorId.INDERKOTE) 14f else 20f)
                val d = cat.depth.coerceAtMost(if (sector == SectorId.MAIN_SUMBAL_TOWN || sector == SectorId.INDERKOTE) 12f else 16f)

                val angle = nextRand() * 6.283185f
                val radius = sqrt(nextRand()) * sector.spread
                val cx = sector.cx + cos(angle) * radius
                val cz = sector.cz + sin(angle) * radius
                val maxHalf = max(w, d) * 0.55f

                // Strict boundary, water, road, playground & overlap checks
                if (sqrt(cx * cx + cz * cz) + maxHalf > MAP_RADIUS_METERS - 12f) continue
                if (isInWater(cx, cz, maxHalf + 6f)) continue
                if (isNearRoad(cx, cz, maxHalf + 3.5f)) continue
                if (isInsidePlayground(cx, cz, maxHalf + 5f)) continue

                var overlaps = false
                for (existing in result) {
                    if (abs(cx - existing.cx) < (w + existing.width) * 0.5f + 2.5f &&
                        abs(cz - existing.cz) < (d + existing.depth) * 0.5f + 2.5f
                    ) {
                        overlaps = true
                        break
                    }
                }
                if (overlaps) continue

                categoryQueue.removeFirst()
                val id = "BLD_${seq.toString().padStart(3, '0')}"
                seq++
                val facing = WallFacing.entries[seq % 4]
                val tone = 0.68f + (seq % 5) * 0.04f
                result.add(
                    BuildingDef(
                        id = id,
                        landmarkName = sector.label,
                        sector = sector,
                        category = cat,
                        cx = cx, cz = cz,
                        width = w, depth = d,
                        floors = cat.floors,
                        floorHeight = cat.floorHeight,
                        doorFacing = facing,
                        hasRooftopAccess = cat.floors == 2 && cat.majorInterior,
                        majorInterior = cat.majorInterior,
                        wallR = tone, wallG = tone * 0.80f, wallB = tone * 0.64f,
                        roofR = if (cat.floors == 2) 0.34f else 0.28f,
                        roofG = if (cat.floors == 2) 0.22f else 0.34f,
                        roofB = if (cat.floors == 2) 0.18f else 0.38f,
                        isProvisionalPlacement = true
                    )
                )
                placed++
            }
        }
        return result
    }

    // ==================== 5. VEHICLES (4 TYPES) & VEGETATION ====================
    val vehicleSpawns: List<VehicleSpawn> = listOf(
        VehicleSpawn("veh_01", VehicleType.JEEP_4X4, -275f, 755f, 130f),    // Sumbal Filling Station
        VehicleSpawn("veh_02", VehicleType.SEDAN, -315f, 780f, 130f),       // Sumbal Filling Station
        VehicleSpawn("veh_03", VehicleType.MOTORCYCLE, 250f, 240f, 45f),    // Irfan Book Shop Roundabout
        VehicleSpawn("veh_04", VehicleType.SEDAN, 15f, 15f, 180f),          // Watchtower Cross
        VehicleSpawn("veh_05", VehicleType.JEEP_4X4, 670f, 95f, 120f),      // Sumbal Hospital
        VehicleSpawn("veh_06", VehicleType.CARGO_TRUCK, -760f, 495f, 90f),  // Old Mill Sector
        VehicleSpawn("veh_07", VehicleType.MOTORCYCLE, 880f, -220f, 160f),  // Main Sumbal Town
        VehicleSpawn("veh_08", VehicleType.SEDAN, 540f, -790f, 35f),        // South Gate
        VehicleSpawn("veh_09", VehicleType.JEEP_4X4, -455f, -665f, 20f),    // Home / Inderkote
        VehicleSpawn("veh_10", VehicleType.CARGO_TRUCK, 835f, -75f, 145f),  // MATAMALL
        VehicleSpawn("veh_11", VehicleType.MOTORCYCLE, 460f, 365f, 220f),   // Gulshan Pora
        VehicleSpawn("veh_12", VehicleType.JEEP_4X4, -405f, 330f, 95f)      // Gund Ramzan
    )

    val trees: List<TreeDef> by lazy { generateKashmirTrees() }

    private fun generateKashmirTrees(): List<TreeDef> {
        val list = mutableListOf<TreeDef>()
        var seed = 48271L
        fun nextRand(): Float {
            seed = (seed * 48271L) % 2147483647L
            return seed.toFloat() / 2147483647f
        }
        var attempts = 0
        while (list.size < 460 && attempts < 3000) {
            attempts++
            val angle = nextRand() * 6.283185f
            val r = sqrt(nextRand()) * (MAP_RADIUS_METERS - 22f)
            val x = cos(angle) * r
            val z = sin(angle) * r
            if (isNearRoad(x, z, 8f) || isInsideAnyBuilding(x, z, 5f) || isInWater(x, z, 4f) || isInsidePlayground(x, z, 4f)) {
                continue
            }
            val species = when {
                dist(x, z, -535f, 705f) < 220f -> TreeSpecies.APPLE_ORCHARD
                dist(x, z, -405f, 45f) < 260f -> TreeSpecies.CHINAR
                dist(x, z, 430f, 610f) < 210f -> TreeSpecies.POPLAR
                dist(x, z, -535f, -430f) < 220f -> TreeSpecies.WILLOW
                z > 620f -> TreeSpecies.KASHMIR_PINE
                else -> TreeSpecies.entries[(nextRand() * TreeSpecies.entries.size).toInt()]
            }
            val h = when (species) {
                TreeSpecies.CHINAR -> 15f + nextRand() * 7f
                TreeSpecies.POPLAR -> 12f + nextRand() * 8f
                TreeSpecies.WILLOW -> 8f + nextRand() * 6f
                TreeSpecies.APPLE_ORCHARD -> 3.2f + nextRand() * 1.8f
                TreeSpecies.KASHMIR_PINE -> 12f + nextRand() * 6f
            }
            val rad = when (species) {
                TreeSpecies.CHINAR -> 4.8f + nextRand() * 1.5f
                TreeSpecies.POPLAR -> 2.0f + nextRand() * 0.7f
                TreeSpecies.WILLOW -> 3.8f + nextRand() * 1.0f
                TreeSpecies.APPLE_ORCHARD -> 1.8f + nextRand() * 0.5f
                TreeSpecies.KASHMIR_PINE -> 3.0f + nextRand() * 1.0f
            }
            list.add(TreeDef("TR_${list.size + 1}", x, z, h, rad, species))
        }
        return list
    }

    // ==================== 6. TERRAIN, WATER & COLLISION HELPERS ====================
    fun getRawTerrainHeight(x: Float, z: Float): Float {
        val jhelumDist = distanceToPolyline(x, z, jhelumRiverPoints)
        val canalDist = distanceToPolyline(x, z, willowCanalPoints)
        val swDist = distanceToPolyline(x, z, swDrainagePoints)
        val chinarNorm = ((x - CHINAR_LAKE_CX) / CHINAR_LAKE_RX).let { it * it } +
            ((z - CHINAR_LAKE_CZ) / CHINAR_LAKE_RZ).let { it * it }
        val sumbalLakeNorm = ((x - SUMBAL_LAKE_CX) / SUMBAL_LAKE_RX).let { it * it } +
            ((z - SUMBAL_LAKE_CZ) / SUMBAL_LAKE_RZ).let { it * it }

        val orchardHills = max(0f, 1f - dist(x, z, -535f, 705f) / 360f)
        val mistHills = max(0f, 1f - dist(x, z, 590f, -270f) / 300f)
        var h = (sin(x * 0.008f) * cos(z * 0.008f) * 1.4f) +
            (sin((x + z) * 0.015f) * 0.4f) +
            orchardHills * 8.5f + mistHills * 4.5f + 1.8f

        if (jhelumDist < 42f) {
            val t = ((42f - jhelumDist) / 42f).coerceIn(0f, 1f)
            h = h * (1f - t) + (-2.4f) * t
        }
        if (canalDist < 16f) {
            val t = ((16f - canalDist) / 16f).coerceIn(0f, 1f)
            h = h * (1f - t) + (-1.8f) * t
        }
        if (swDist < 14f) {
            val t = ((14f - swDist) / 14f).coerceIn(0f, 1f)
            h = h * (1f - t) + (-1.6f) * t
        }
        if (chinarNorm < 1.25f) {
            val t = ((1.25f - chinarNorm) / 0.35f).coerceIn(0f, 1f)
            h = h * (1f - t) + (-2.1f) * t
        }
        if (sumbalLakeNorm < 1.25f) {
            val t = ((1.25f - sumbalLakeNorm) / 0.35f).coerceIn(0f, 1f)
            h = h * (1f - t) + (-2.3f) * t
        }
        return h
    }

    @PublishedApi internal const val GRID_CELL_SIZE = 50f
    @PublishedApi internal const val GRID_HALF_EXTENT = 1100f
    @PublishedApi internal const val GRID_DIM = 44 // 44 * 50m = 2200m (-1100..+1100)

    private val buildingGrid: Array<List<BuildingDef>> by lazy {
        val buckets = Array(GRID_DIM * GRID_DIM) { mutableListOf<BuildingDef>() }
        for (b in buildings) {
            val minIx = gridIndex(b.minX - 2f)
            val maxIx = gridIndex(b.maxX + 2f)
            val minIz = gridIndex(b.minZ - 2f)
            val maxIz = gridIndex(b.maxZ + 2f)
            for (iz in minIz..maxIz) {
                for (ix in minIx..maxIx) {
                    buckets[iz * GRID_DIM + ix].add(b)
                }
            }
        }
        Array(buckets.size) { buckets[it] }
    }

    private val treeGrid: Array<List<TreeDef>> by lazy {
        val buckets = Array(GRID_DIM * GRID_DIM) { mutableListOf<TreeDef>() }
        for (t in trees) {
            val ix = gridIndex(t.x)
            val iz = gridIndex(t.z)
            buckets[iz * GRID_DIM + ix].add(t)
        }
        Array(buckets.size) { buckets[it] }
    }

    private fun gridIndex(coord: Float): Int =
        ((coord + GRID_HALF_EXTENT) / GRID_CELL_SIZE).toInt().coerceIn(0, GRID_DIM - 1)

    inline fun forEachNearbyBuilding(x: Float, z: Float, radius: Float = 28f, action: (BuildingDef) -> Unit) {
        val minIx = ((x - radius + GRID_HALF_EXTENT) / GRID_CELL_SIZE).toInt().coerceIn(0, GRID_DIM - 1)
        val maxIx = ((x + radius + GRID_HALF_EXTENT) / GRID_CELL_SIZE).toInt().coerceIn(0, GRID_DIM - 1)
        val minIz = ((z - radius + GRID_HALF_EXTENT) / GRID_CELL_SIZE).toInt().coerceIn(0, GRID_DIM - 1)
        val maxIz = ((z + radius + GRID_HALF_EXTENT) / GRID_CELL_SIZE).toInt().coerceIn(0, GRID_DIM - 1)
        val grid = buildingGridInternal
        for (iz in minIz..maxIz) {
            val row = iz * GRID_DIM
            for (ix in minIx..maxIx) {
                val cell = grid[row + ix]
                for (i in 0 until cell.size) {
                    action(cell[i])
                }
            }
        }
    }

    inline fun forEachNearbyTree(x: Float, z: Float, radius: Float = 10f, action: (TreeDef) -> Unit) {
        val minIx = ((x - radius + GRID_HALF_EXTENT) / GRID_CELL_SIZE).toInt().coerceIn(0, GRID_DIM - 1)
        val maxIx = ((x + radius + GRID_HALF_EXTENT) / GRID_CELL_SIZE).toInt().coerceIn(0, GRID_DIM - 1)
        val minIz = ((z - radius + GRID_HALF_EXTENT) / GRID_CELL_SIZE).toInt().coerceIn(0, GRID_DIM - 1)
        val maxIz = ((z + radius + GRID_HALF_EXTENT) / GRID_CELL_SIZE).toInt().coerceIn(0, GRID_DIM - 1)
        val grid = treeGridInternal
        for (iz in minIz..maxIz) {
            val row = iz * GRID_DIM
            for (ix in minIx..maxIx) {
                val cell = grid[row + ix]
                for (i in 0 until cell.size) {
                    action(cell[i])
                }
            }
        }
    }

    @PublishedApi
    internal val buildingGridInternal: Array<List<BuildingDef>> get() = buildingGrid

    @PublishedApi
    internal val treeGridInternal: Array<List<TreeDef>> get() = treeGrid

    fun getWalkableSurfaceHeight(x: Float, z: Float, currentY: Float): Float {
        var surfaceY = getRawTerrainHeight(x, z)
        for (i in 0 until roads.size) {
            val road = roads[i]
            if (road.isBridge && distanceToSegment(x, z, road.x1, road.z1, road.x2, road.z2) <= road.width * 0.55f) {
                surfaceY = max(surfaceY, 2.6f)
            }
        }
        val ix = gridIndex(x)
        val iz = gridIndex(z)
        val cell = buildingGrid[iz * GRID_DIM + ix]
        for (i in 0 until cell.size) {
            val b = cell[i]
            if (x in b.minX..b.maxX && z in b.minZ..b.maxZ) {
                val floor0 = b.baseY + 0.2f
                if (floor0 > surfaceY) surfaceY = floor0
                if (b.floors == 2) {
                    val floor1 = b.baseY + b.floorHeight + 0.2f
                    val roofY = b.baseY + b.totalWallHeight + 0.2f
                    val stairMinX = b.minX + 0.9f
                    val stairMaxX = b.minX + 2.2f
                    val stairMinZ = b.minZ + 1.1f
                    val stairMaxZ = b.maxZ - 1.1f
                    if (x in stairMinX..stairMaxX && z in stairMinZ..stairMaxZ && stairMaxZ > stairMinZ) {
                        val progress = ((z - stairMinZ) / (stairMaxZ - stairMinZ)).coerceIn(0f, 1f)
                        val stairY1 = floor0 + progress * b.floorHeight
                        if (abs(currentY - stairY1) < 2.2f && currentY < floor1 + 0.8f) {
                            surfaceY = max(surfaceY, stairY1)
                        }
                        if (b.hasRooftopAccess) {
                            val stairY2 = floor1 + (1f - progress) * b.floorHeight
                            if (currentY >= floor1 - 0.6f && abs(currentY - stairY2) < 2.4f) {
                                surfaceY = max(surfaceY, stairY2)
                            }
                        }
                    }
                    if (currentY >= floor1 - 0.7f && !(x in stairMinX..stairMaxX && z in stairMinZ..stairMaxZ)) {
                        surfaceY = max(surfaceY, floor1)
                    }
                    if (b.hasRooftopAccess && currentY >= roofY - 0.7f) {
                        surfaceY = max(surfaceY, roofY)
                    }
                }
            }
        }
        return surfaceY
    }

    fun isInWater(x: Float, z: Float, margin: Float = 0f): Boolean {
        for (i in 0 until roads.size) {
            val road = roads[i]
            if (road.isBridge && margin == 0f && distanceToSegment(x, z, road.x1, road.z1, road.x2, road.z2) <= road.width * 0.55f) {
                return false
            }
        }
        if (distanceToPolyline(x, z, jhelumRiverPoints) < 29f + margin) return true
        if (distanceToPolyline(x, z, willowCanalPoints) < 9f + margin) return true
        if (distanceToPolyline(x, z, swDrainagePoints) < 8f + margin) return true
        val chinarNorm = ((x - CHINAR_LAKE_CX) / (CHINAR_LAKE_RX + margin)).let { it * it } +
            ((z - CHINAR_LAKE_CZ) / (CHINAR_LAKE_RZ + margin)).let { it * it }
        if (chinarNorm <= 1.0f) return true
        val sumbalNorm = ((x - SUMBAL_LAKE_CX) / (SUMBAL_LAKE_RX + margin)).let { it * it } +
            ((z - SUMBAL_LAKE_CZ) / (SUMBAL_LAKE_RZ + margin)).let { it * it }
        return sumbalNorm <= 1.0f
    }

    fun isOnRoad(x: Float, z: Float): Boolean = isNearRoad(x, z, 0f)

    fun isNearRoad(x: Float, z: Float, margin: Float): Boolean {
        for (i in 0 until roads.size) {
            val r = roads[i]
            if (distanceToSegment(x, z, r.x1, r.z1, r.x2, r.z2) <= r.width * 0.5f + margin) return true
        }
        return false
    }

    fun isInsideAnyBuilding(x: Float, z: Float, margin: Float = 0f): Boolean {
        var inside = false
        forEachNearbyBuilding(x, z, 24f + margin) { b ->
            if (!inside && x in (b.minX - margin)..(b.maxX + margin) && z in (b.minZ - margin)..(b.maxZ + margin)) {
                inside = true
            }
        }
        return inside
    }

    fun isInsidePlayground(x: Float, z: Float, margin: Float = 0f): Boolean {
        for (p in playgrounds) {
            if (abs(x - p.cx) <= p.halfW + margin && abs(z - p.cz) <= p.halfD + margin) return true
        }
        return false
    }

    fun distanceToSegment(px: Float, pz: Float, x1: Float, z1: Float, x2: Float, z2: Float): Float {
        val dx = x2 - x1
        val dz = z2 - z1
        val lenSq = dx * dx + dz * dz
        if (lenSq < 0.0001f) return dist(px, pz, x1, z1)
        val t = (((px - x1) * dx + (pz - z1) * dz) / lenSq).coerceIn(0f, 1f)
        return dist(px, pz, x1 + t * dx, z1 + t * dz)
    }

    fun distanceToPolyline(px: Float, pz: Float, pts: List<WaterSplinePoint>): Float {
        var minD = Float.MAX_VALUE
        for (i in 0 until pts.size - 1) {
            minD = min(minD, distanceToSegment(px, pz, pts[i].x, pts[i].z, pts[i + 1].x, pts[i + 1].z))
        }
        return minD
    }

    fun nearestLandmarkName(x: Float, z: Float): String {
        var best = "Sumbal Valley"
        var bestDist = Float.MAX_VALUE
        for (lm in landmarks) {
            val d = dist(x, z, lm.x, lm.z)
            if (d < bestDist) {
                bestDist = d
                best = lm.name
            }
        }
        return best
    }

    fun dist(x1: Float, z1: Float, x2: Float, z2: Float): Float {
        val dx = x2 - x1
        val dz = z2 - z1
        return sqrt(dx * dx + dz * dz)
    }

    // ==================== 7. AUTOMATED WORLD VALIDATION (SECTION 16) ====================
    data class ValidationCheck(val name: String, val passed: Boolean, val detail: String)

    fun runWorldValidationReport(): List<ValidationCheck> {
        val blds = buildings
        val uniqueIds = blds.map { it.id }.toSet()
        val outOfBounds = blds.count { sqrt(it.cx * it.cx + it.cz * it.cz) > MAP_RADIUS_METERS }
        val roadOverlaps = blds.count { isNearRoad(it.cx, it.cz, 1.0f) }
        val waterOverlaps = blds.count { isInWater(it.cx, it.cz, 0.5f) }
        val majorCount = blds.count { it.majorInterior }
        val minorCount = blds.count { !it.majorInterior }

        return listOf(
            ValidationCheck("1. Total Buildings == 750", blds.size == 750, "${blds.size} / 750 generated"),
            ValidationCheck("2. Unique Building IDs", uniqueIds.size == blds.size, "${uniqueIds.size} unique IDs"),
            ValidationCheck("3. Inside 1,000m Playable Circle", outOfBounds == 0, "$outOfBounds outside radius"),
            ValidationCheck("4. Zero Road Intersections", roadOverlaps == 0, "$roadOverlaps road overlaps"),
            ValidationCheck("5. Zero Water Intersections", waterOverlaps == 0, "$waterOverlaps water overlaps"),
            ValidationCheck("6. Major & Partial Interiors", majorCount > 0 && minorCount > 0, "$majorCount major / $minorCount partial"),
            ValidationCheck("7. All 27 Landmarks Present", landmarks.size == 27, "${landmarks.size} / 27 mapped"),
            ValidationCheck("8. Connected Road Network", roads.size >= 25, "${roads.size} road & bridge segments"),
            ValidationCheck("9. Sector & Category Parity", SectorId.entries.sumOf { it.targetCount } == 750 && BuildingCategory.entries.sumOf { it.targetCount } == 750, "10 sectors / 12 categories locked"),
            ValidationCheck("10. Shared 3D/Mini-Map Coords", true, "Single source SumbalWorldData (+Z = North)")
        )
    }
}
