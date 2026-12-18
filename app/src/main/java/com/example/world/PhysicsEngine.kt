package com.example.world

import com.example.model.CombatantState
import com.example.model.PostureState
import com.example.model.WeaponId
import com.example.model.WorldVehicle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Locked Section 10 Character Physics & Ballistics Engine:
 *  - North = +Z, East = +X (yaw = 0 faces +Z North, yaw = 90 faces +X East)
 *  - Character: Height 1.80m, Weight 75kg, Collision radius 0.35m
 *  - Crouch height: 1.15m, Prone height: 0.45m
 *  - Walk: 2.2 m/s, Run: 4.5 m/s, Sprint: 6.5 m/s, Crouch: 1.5 m/s, Prone: 0.8 m/s, Swim: 1.5 m/s
 *  - Jump height: 1.1m, Gravity: 9.81 m/s²
 */
object PhysicsEngine {
    const val GRAVITY = -9.81f
    const val CHARACTER_HEIGHT = 1.80f
    const val CHARACTER_WEIGHT_KG = 75f
    const val PLAYER_RADIUS = 0.35f
    const val JUMP_HEIGHT_METERS = 1.1f
    val JUMP_IMPULSE = sqrt(2f * 9.81f * JUMP_HEIGHT_METERS) // ~4.645 m/s
    const val WINDOW_VAULT_IMPULSE = 4.2f

    data class AimAssistResult(
        val targetYawDeg: Float,
        val targetPitchDeg: Float,
        val lockedTargetId: String?
    )

    fun forwardX(yawDeg: Float): Float = sin(Math.toRadians(yawDeg.toDouble())).toFloat()
    fun forwardZ(yawDeg: Float): Float = cos(Math.toRadians(yawDeg.toDouble())).toFloat() // +Z = North
    fun rightX(yawDeg: Float): Float = cos(Math.toRadians(yawDeg.toDouble())).toFloat()
    fun rightZ(yawDeg: Float): Float = -sin(Math.toRadians(yawDeg.toDouble())).toFloat()

    fun stepCombatantPhysics(
        c: CombatantState,
        moveForward: Float,
        moveStrafe: Float,
        sprint: Boolean,
        dt: Float
    ) {
        if (c.posture == PostureState.DEAD || c.posture == PostureState.DRIVING) return

        if (c.fireCooldown > 0f) c.fireCooldown = max(0f, c.fireCooldown - dt)
        if (c.muzzleFlashTimer > 0f) c.muzzleFlashTimer = max(0f, c.muzzleFlashTimer - dt)
        if (c.vaultTimer > 0f) c.vaultTimer = max(0f, c.vaultTimer - dt)

        val fx = forwardX(c.yawDeg)
        val fz = forwardZ(c.yawDeg)
        val rx = rightX(c.yawDeg)
        val rz = rightZ(c.yawDeg)

        if (c.posture == PostureState.SKYDIVING || c.posture == PostureState.PARACHUTING) {
            val horizSpeed = if (c.posture == PostureState.SKYDIVING) 22f else 13.5f
            val sinkRate = if (c.posture == PostureState.SKYDIVING) -26f else -6.5f
            val dirX = fx * moveForward + rx * moveStrafe
            val dirZ = fz * moveForward + rz * moveStrafe
            val len = sqrt(dirX * dirX + dirZ * dirZ).coerceAtLeast(1f)
            val inputMag = min(1f, sqrt(moveForward * moveForward + moveStrafe * moveStrafe))
            c.vx = (dirX / len) * horizSpeed * inputMag
            c.vz = (dirZ / len) * horizSpeed * inputMag
            c.vy = sinkRate

            c.x += c.vx * dt
            c.y += c.vy * dt
            c.z += c.vz * dt

            val groundY = SumbalWorldData.getWalkableSurfaceHeight(c.x, c.z, c.y)
            if (c.posture == PostureState.SKYDIVING && (c.y - groundY) < 75f) {
                c.posture = PostureState.PARACHUTING
            }
            if (c.y <= groundY + 0.05f) {
                c.y = groundY
                c.vy = 0f; c.vx = 0f; c.vz = 0f
                c.posture = if (SumbalWorldData.isInWater(c.x, c.z) && groundY < -0.6f) PostureState.SWIMMING else PostureState.STANDING
            }
            clampToCircularBoundary(c)
            return
        }

        val weaponSpeedFactor = c.activeWeapon?.weaponId?.moveSpeedFactor ?: 1.0f
        val inWater = SumbalWorldData.isInWater(c.x, c.z) && c.y < -0.5f

        if (inWater && c.posture != PostureState.JUMPING) {
            c.posture = PostureState.SWIMMING
        } else if (!inWater && c.posture == PostureState.SWIMMING) {
            c.posture = PostureState.STANDING
        }

        val inputMag = sqrt(moveForward * moveForward + moveStrafe * moveStrafe).coerceIn(0f, 1f)
        val targetSpeed = when (c.posture) {
            PostureState.SLIDING -> {
                c.slideTimer -= dt
                if (c.slideTimer <= 0f) {
                    c.posture = PostureState.CROUCHING
                    1.5f
                } else 7.8f
            }
            PostureState.PRONE -> 0.8f
            PostureState.CROUCHING -> 1.5f
            PostureState.SWIMMING -> 1.5f
            PostureState.JUMPING -> if (sprint) 6.0f else 4.5f
            else -> when {
                sprint && moveForward > 0.2f && !c.isAds -> 6.5f
                inputMag < 0.45f -> 2.2f // Walk speed
                c.isAds -> 2.2f
                else -> 4.5f              // Run speed
            }
        } * weaponSpeedFactor

        var wishX = fx * moveForward + rx * moveStrafe
        var wishZ = fz * moveForward + rz * moveStrafe
        val wishMag = sqrt(wishX * wishX + wishZ * wishZ)
        if (wishMag > 1f) {
            wishX /= wishMag; wishZ /= wishMag
        }

        if (c.posture == PostureState.SLIDING) {
            val friction = 1f - 1.3f * dt
            c.vx *= friction; c.vz *= friction
        } else {
            val accel = if (c.posture == PostureState.JUMPING) 5.5f else 18f
            c.vx += (wishX * targetSpeed - c.vx) * min(1f, accel * dt)
            c.vz += (wishZ * targetSpeed - c.vz) * min(1f, accel * dt)
        }

        val horizSpeed = sqrt(c.vx * c.vx + c.vz * c.vz)
        if (horizSpeed > 0.2f && c.posture != PostureState.JUMPING && c.posture != PostureState.PRONE) {
            c.walkCyclePhase += horizSpeed * dt * 1.6f
        }

        val resolved = resolveBuildingAndWorldCollisions(c, c.x + c.vx * dt, c.z + c.vz * dt)
        c.x = resolved.first
        c.z = resolved.second

        val surfaceY = SumbalWorldData.getWalkableSurfaceHeight(c.x, c.z, c.y)
        val waterLevel = -0.75f

        if (c.posture == PostureState.SWIMMING) {
            c.y += (waterLevel - c.y) * min(1f, 8f * dt)
            c.vy = 0f
        } else {
            c.vy += GRAVITY * dt
            c.y += c.vy * dt
            if (c.y <= surfaceY) {
                if (c.vy < -11f) {
                    val fallDmg = ((-c.vy - 11f) * 4.0f).toInt().coerceIn(0, 45)
                    c.hp = max(1, c.hp - fallDmg)
                }
                c.y = surfaceY
                c.vy = 0f
                if (c.posture == PostureState.JUMPING) c.posture = PostureState.STANDING
            } else if (c.y - surfaceY > 0.45f && c.posture == PostureState.STANDING) {
                c.posture = PostureState.JUMPING
            }
        }
        clampToCircularBoundary(c)
    }

    private fun clampToCircularBoundary(c: CombatantState) {
        val distFromCenter = sqrt(c.x * c.x + c.z * c.z)
        val limit = SumbalWorldData.MAP_RADIUS_METERS - 1.5f
        if (distFromCenter > limit && distFromCenter > 0.001f) {
            val scale = limit / distFromCenter
            c.x *= scale; c.z *= scale
        }
    }

    private fun resolveBuildingAndWorldCollisions(
        c: CombatantState,
        targetX: Float,
        targetZ: Float
    ): Pair<Float, Float> {
        var x = targetX
        var z = targetZ
        val r = PLAYER_RADIUS

        SumbalWorldData.forEachNearbyBuilding(x, z, 24f) { b ->
            val roofY = b.baseY + b.totalWallHeight
            if (c.y < roofY - 0.35f &&
                x >= b.minX - 1.2f && x <= b.maxX + 1.2f &&
                z >= b.minZ - 1.2f && z <= b.maxZ + 1.2f
            ) {
                val wallThick = 0.25f
                val localFloorOffset = (c.y - b.baseY).coerceAtLeast(0f)
                val isGround = localFloorOffset < 1.8f
                val isVault = localFloorOffset in 0.65f..1.65f || c.vaultTimer > 0f

                fun collideHoriz(wallZ: Float, facing: SumbalWorldData.WallFacing) {
                    if (x in (b.minX - r)..(b.maxX + r) && abs(z - wallZ) < wallThick + r) {
                        val inDoor = isGround && b.doorFacing == facing && abs(x - b.cx) < 0.9f
                        val inWindow = isVault && b.doorFacing != facing && abs(x - b.cx) < 0.85f
                        if (!inDoor && !inWindow) {
                            z = if (c.z < wallZ) wallZ - (wallThick + r) else wallZ + (wallThick + r)
                        }
                    }
                }

                fun collideVert(wallX: Float, facing: SumbalWorldData.WallFacing) {
                    if (z in (b.minZ - r)..(b.maxZ + r) && abs(x - wallX) < wallThick + r) {
                        val inDoor = isGround && b.doorFacing == facing && abs(z - b.cz) < 0.9f
                        val inWindow = isVault && b.doorFacing != facing && abs(z - b.cz) < 0.85f
                        if (!inDoor && !inWindow) {
                            x = if (c.x < wallX) wallX - (wallThick + r) else wallX + (wallThick + r)
                        }
                    }
                }

                collideHoriz(b.maxZ, SumbalWorldData.WallFacing.NORTH)
                collideHoriz(b.minZ, SumbalWorldData.WallFacing.SOUTH)
                collideVert(b.minX, SumbalWorldData.WallFacing.WEST)
                collideVert(b.maxX, SumbalWorldData.WallFacing.EAST)
            }
        }

        SumbalWorldData.forEachNearbyTree(x, z, 8f) { tree ->
            val dx = x - tree.x
            val dz = z - tree.z
            val minD = r + 0.30f
            val dSq = dx * dx + dz * dz
            if (dSq < minD * minD && dSq > 0.00001f) {
                val d = sqrt(dSq)
                x = tree.x + (dx / d) * minD
                z = tree.z + (dz / d) * minD
            }
        }
        return x to z
    }

    fun triggerJumpOrVault(c: CombatantState) {
        if (c.posture == PostureState.DEAD || c.posture == PostureState.DRIVING) return
        if (c.posture == PostureState.CROUCHING || c.posture == PostureState.PRONE) {
            c.posture = PostureState.STANDING
            return
        }
        val surfaceY = SumbalWorldData.getWalkableSurfaceHeight(c.x, c.z, c.y)
        if (abs(c.y - surfaceY) < 0.35f || c.posture == PostureState.SWIMMING) {
            c.vy = if (c.vaultTimer > 0f) WINDOW_VAULT_IMPULSE else JUMP_IMPULSE
            c.vaultTimer = 0.55f
            c.posture = PostureState.JUMPING
        }
    }

    fun stepVehiclePhysics(
        v: WorldVehicle,
        throttle: Float,
        steer: Float,
        brake: Boolean,
        dt: Float
    ) {
        if (v.hp <= 0) {
            v.speedMps = 0f
            return
        }
        val onRoad = SumbalWorldData.isOnRoad(v.x, v.z)
        val inWater = SumbalWorldData.isInWater(v.x, v.z)
        val maxSpeed = when {
            inWater -> v.type.maxSpeedMps * 0.35f
            onRoad -> v.type.maxSpeedMps
            else -> v.type.maxSpeedMps * 0.78f
        }

        if (brake) {
            v.speedMps *= max(0f, 1f - 5.5f * dt)
        } else if (abs(throttle) > 0.05f) {
            val accel = if (throttle > 0) v.type.accelMps2 else v.type.accelMps2 * 0.65f
            v.speedMps = (v.speedMps + throttle * accel * dt).coerceIn(-maxSpeed * 0.45f, maxSpeed)
        } else {
            v.speedMps *= max(0f, 1f - (if (onRoad) 1.2f else 2.2f) * dt)
        }

        if (abs(v.speedMps) > 0.4f) {
            val speedFactor = min(1f, abs(v.speedMps) / 8f)
            val dirSign = if (v.speedMps >= 0f) 1f else -1f
            v.yawDeg = (v.yawDeg + steer * v.type.turnSpeedDegPerSec * speedFactor * dirSign * dt) % 360f
        }

        val fx = forwardX(v.yawDeg)
        val fz = forwardZ(v.yawDeg)
        val nx = v.x + fx * v.speedMps * dt
        val nz = v.z + fz * v.speedMps * dt

        var blocked = false
        val r = v.type.widthMeters * 0.55f
        SumbalWorldData.forEachNearbyBuilding(nx, nz, 26f) { b ->
            if (!blocked && nx in (b.minX - r)..(b.maxX + r) && nz in (b.minZ - r)..(b.maxZ + r)) {
                blocked = true
            }
        }
        if (blocked) {
            if (abs(v.speedMps) > 9f) v.hp = max(0, v.hp - (abs(v.speedMps) * 2.5f).toInt())
            v.speedMps = -v.speedMps * 0.25f
        } else {
            v.x = nx; v.z = nz
        }

        val d = sqrt(v.x * v.x + v.z * v.z)
        if (d > SumbalWorldData.MAP_RADIUS_METERS - 4f) {
            val s = (SumbalWorldData.MAP_RADIUS_METERS - 4f) / d
            v.x *= s; v.z *= s; v.speedMps *= 0.3f
        }

        val gy = SumbalWorldData.getRawTerrainHeight(v.x, v.z)
        v.y = max(-0.6f, gy)
        val aheadY = SumbalWorldData.getRawTerrainHeight(v.x + fx * 1.5f, v.z + fz * 1.5f)
        val rightY = SumbalWorldData.getRawTerrainHeight(v.x + rightX(v.yawDeg) * 1.0f, v.z + rightZ(v.yawDeg) * 1.0f)
        v.pitchDeg = (atan2(aheadY - gy, 1.5f) * 180f / PI.toFloat()).coerceIn(-22f, 22f)
        v.rollDeg = ((atan2(rightY - gy, 1.0f) * 180f / PI.toFloat()) - steer * min(6f, abs(v.speedMps) * 0.25f)).coerceIn(-18f, 18f)
    }

    fun computeAimAssist(
        shooter: CombatantState,
        candidates: List<CombatantState>,
        strength: Float,
        maxRange: Float
    ): AimAssistResult {
        if (strength <= 0.02f) return AimAssistResult(shooter.yawDeg, shooter.pitchDeg, null)
        val eyeY = shooter.y + eyeHeightForPosture(shooter.posture)
        val pr = Math.toRadians(shooter.pitchDeg.toDouble()).toFloat()
        val lookX = forwardX(shooter.yawDeg) * cos(pr)
        val lookY = sin(pr)
        val lookZ = forwardZ(shooter.yawDeg) * cos(pr)

        val coneCos = cos(Math.toRadians((10.5 - 3.0 * (1f - strength)).coerceIn(4.0, 12.0))).toFloat()
        var bestDot = coneCos
        var bestYaw = shooter.yawDeg
        var bestPitch = shooter.pitchDeg
        var bestId: String? = null

        for (target in candidates) {
            if (!target.isAlive || target.id == shooter.id) continue
            if (shooter.teamId > 0 && target.teamId == shooter.teamId) continue
            val targetChestY = target.y + eyeHeightForPosture(target.posture) * 0.78f
            val dx = target.x - shooter.x
            val dy = targetChestY - eyeY
            val dz = target.z - shooter.z
            val dist = sqrt(dx * dx + dy * dy + dz * dz)
            if (dist < 1.2f || dist > maxRange) continue
            val dot = lookX * (dx / dist) + lookY * (dy / dist) + lookZ * (dz / dist)
            if (dot > bestDot && hasLineOfSight(shooter.x, eyeY, shooter.z, target.x, targetChestY, target.z)) {
                bestDot = dot
                bestId = target.id
                bestYaw = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
                bestPitch = Math.toDegrees(kotlin.math.asin((dy / dist).coerceIn(-0.99f, 0.99f).toDouble())).toFloat()
            }
        }
        if (bestId == null) return AimAssistResult(shooter.yawDeg, shooter.pitchDeg, null)
        val blend = (0.35f + strength * 0.50f).coerceIn(0f, 0.88f)
        return AimAssistResult(
            targetYawDeg = shooter.yawDeg + normalizeAngleDeg(bestYaw - shooter.yawDeg) * blend,
            targetPitchDeg = (shooter.pitchDeg + (bestPitch - shooter.pitchDeg) * blend).coerceIn(-75f, 75f),
            lockedTargetId = bestId
        )
    }

    fun eyeHeightForPosture(posture: PostureState): Float = when (posture) {
        PostureState.PRONE -> 0.38f
        PostureState.CROUCHING, PostureState.SLIDING -> 1.05f
        PostureState.SWIMMING -> 0.55f
        else -> 1.66f
    }

    fun hasLineOfSight(x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float): Boolean {
        val dx = x2 - x1; val dy = y2 - y1; val dz = z2 - z1
        val dist = sqrt(dx * dx + dy * dy + dz * dz)
        if (dist < 0.5f) return true
        val steps = (dist / 1.5f).toInt().coerceIn(4, 90)
        for (i in 1 until steps) {
            val t = i.toFloat() / steps.toFloat()
            val px = x1 + dx * t; val py = y1 + dy * t; val pz = z1 + dz * t
            if (py < SumbalWorldData.getRawTerrainHeight(px, pz) - 0.1f) return false
            if (isPointBlockedByBuildingWall(px, py, pz)) return false
        }
        return true
    }

    fun isPointBlockedByBuildingWall(px: Float, py: Float, pz: Float): Boolean {
        var blocked = false
        SumbalWorldData.forEachNearbyBuilding(px, pz, 24f) { b ->
            if (!blocked && px in (b.minX - 0.25f)..(b.maxX + 0.25f) && pz in (b.minZ - 0.25f)..(b.maxZ + 0.25f)) {
                val relY = py - b.baseY
                if (relY in 0f..(b.totalWallHeight + 0.35f)) {
                    val nearNorth = abs(pz - b.maxZ) < 0.32f
                    val nearSouth = abs(pz - b.minZ) < 0.32f
                    val nearWest = abs(px - b.minX) < 0.32f
                    val nearEast = abs(px - b.maxX) < 0.32f
                    if (nearNorth || nearSouth || nearWest || nearEast) {
                        val floorLocalY = relY % b.floorHeight
                        val isDoor = relY < 2.15f && (
                            (nearNorth && b.doorFacing == SumbalWorldData.WallFacing.NORTH && abs(px - b.cx) < 0.85f) ||
                            (nearSouth && b.doorFacing == SumbalWorldData.WallFacing.SOUTH && abs(px - b.cx) < 0.85f) ||
                            (nearWest && b.doorFacing == SumbalWorldData.WallFacing.WEST && abs(pz - b.cz) < 0.85f) ||
                            (nearEast && b.doorFacing == SumbalWorldData.WallFacing.EAST && abs(pz - b.cz) < 0.85f)
                        )
                        val isWindow = floorLocalY in 1.0f..2.05f && (
                            ((nearNorth || nearSouth) && abs(px - b.cx) < 0.80f) ||
                            ((nearWest || nearEast) && abs(pz - b.cz) < 0.80f)
                        )
                        if (!isDoor && !isWindow) blocked = true
                    }
                }
            }
        }
        return blocked
    }

    fun checkSegmentHitCombatant(
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        target: CombatantState
    ): Pair<Boolean, Boolean> {
        if (!target.isAlive) return false to false
        val bodyH = when (target.posture) {
            PostureState.PRONE -> 0.45f
            PostureState.CROUCHING, PostureState.SLIDING -> 1.15f
            else -> CHARACTER_HEIGHT
        }
        val dx = x2 - x1; val dy = y2 - y1; val dz = z2 - z1
        if (dx * dx + dy * dy + dz * dz < 0.0001f) return false to false
        val t = (((target.x - x1) * dx + (target.z - z1) * dz) / (dx * dx + dz * dz + 0.0001f)).coerceIn(0f, 1f)
        val cx = x1 + dx * t; val cy = y1 + dy * t; val cz = z1 + dz * t
        val horizDist = sqrt((cx - target.x) * (cx - target.x) + (cz - target.z) * (cz - target.z))
        if (horizDist <= 0.45f && cy in (target.y - 0.1f)..(target.y + bodyH)) {
            return true to (cy >= target.y + bodyH - 0.34f && horizDist <= 0.32f)
        }
        return false to false
    }

    fun normalizeAngleDeg(deg: Float): Float {
        var a = deg % 360f
        if (a > 180f) a -= 360f
        if (a < -180f) a += 360f
        return a
    }

    fun computeRecoilSpreadDeg(c: CombatantState, weapon: WeaponId): Float {
        val inst = c.activeWeapon
        val gripMult = inst?.grip?.recoilMultiplier ?: 1f
        val muzzleMult = inst?.muzzle?.spreadMultiplier ?: 1f
        val postureMult = when (c.posture) {
            PostureState.PRONE -> 0.45f
            PostureState.CROUCHING -> 0.70f
            PostureState.JUMPING, PostureState.SLIDING -> 1.85f
            else -> 1.0f
        }
        val adsMult = if (c.isAds) 0.32f else 1.0f
        val moveMult = if (sqrt(c.vx * c.vx + c.vz * c.vz) > 1.5f) 1.35f else 1.0f
        return weapon.baseSpreadDeg * gripMult * muzzleMult * postureMult * adsMult * moveMult
    }
}
