package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.engine.GlbAssetLoader
import com.example.engine.WorldMeshBuilder
import com.example.model.CharacterModelId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GlbAssetLoaderTest {

    @Test
    fun all52GlbModelsExistAndParseCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val modelFiles = context.assets.list("models")?.filter { it.endsWith(".glb") } ?: emptyList()
        assertEquals("Expected all 52 generated GLB assets", 52, modelFiles.size)

        for (file in modelFiles) {
            val mesh = context.assets.open("models/$file").use { GlbAssetLoader.parseGlb(it) }
            assertTrue("$file must have vertices", mesh.vertexCount > 0)
            assertEquals(
                "$file vertex float stride mismatch",
                mesh.vertexCount * WorldMeshBuilder.FLOATS_PER_VERTEX,
                mesh.vertices.size
            )
            assertTrue("$file contains non-finite vertex data", mesh.vertices.all { it.isFinite() })
        }
    }

    @Test
    fun allCharacterPheranVariationsAndWeaponsHaveGlbFiles() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val modelSet = context.assets.list("models")?.toSet() ?: emptySet()

        val requiredColors = listOf("black", "brown", "maroon", "green", "blue")
        for (color in requiredColors) {
            assertTrue("Missing torso GLB for $color", "char_pheran_torso_$color.glb" in modelSet)
            assertTrue("Missing skirt GLB for $color", "char_pheran_skirt_$color.glb" in modelSet)
            assertTrue("Missing arm GLB for $color", "char_arm_$color.glb" in modelSet)
        }

        for (ch in CharacterModelId.entries) {
            assertTrue("Missing pheran torso for ${ch.name}", "char_pheran_torso_${ch.pheranColorKey}.glb" in modelSet)
            assertTrue("Missing pheran skirt for ${ch.name}", "char_pheran_skirt_${ch.pheranColorKey}.glb" in modelSet)
            assertTrue("Missing head for ${ch.name}", "char_head_${ch.headStyle}.glb" in modelSet)
        }

        val requiredWorldAssets = listOf(
            "aircraft_body.glb", "aircraft_propeller.glb", "aircraft_landing_gear.glb",
            "bld_watchtower.glb", "bld_kashmiri_wood_house.glb", "bld_concrete_house.glb", "bld_shop.glb", "bld_shed.glb",
            "tree_pine.glb", "tree_deodar.glb", "tree_chinar.glb", "tree_apple.glb",
            "env_rock.glb", "env_bush.glb", "env_grass_tuft.glb", "env_fence.glb",
            "weapon_ak47.glb", "weapon_mag_ak.glb", "weapon_m4a1.glb", "weapon_mag_stanag.glb",
            "weapon_sniper.glb", "weapon_shotgun.glb", "weapon_smg.glb", "weapon_pistol.glb", "weapon_knife.glb",
            "veh_jeep.glb", "veh_sedan.glb", "veh_moto.glb", "veh_truck.glb", "veh_wheel.glb"
        )
        for (req in requiredWorldAssets) {
            assertTrue("Missing required 3D asset: $req", req in modelSet)
        }
    }
}
