package com.example.data

import android.content.Context
import com.example.R
import com.example.engine.RemotePlayerPose
import com.example.model.CharacterModelId
import com.example.model.FriendEntry
import com.example.model.GameMode
import com.example.model.MatchHistoryRecord
import com.example.model.MatchResultSummary
import com.example.model.MultiplayerRoom
import com.example.model.PlayerProfile
import com.example.model.RoomParticipantState
import com.example.model.WeaponSkinId
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.max
import kotlin.random.Random

class CloudRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observePlayerProfile(userId: String): Flow<PlayerProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Profile mismatch" }
        val path = "players/$userId"
        emitAll(
            db.collection("players").document(userId)
                .snapshots()
                .map { snap -> snap.toObject(PlayerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun ensurePlayerProfile(userId: String, initialCallsign: String): Result<PlayerProfile> {
        val path = "players/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val ref = db.collection("players").document(uid)
            val snap = ref.get().await()
            val existing = snap.toObject(PlayerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (existing != null) {
                Result.success(existing)
            } else {
                val safeName = initialCallsign.trim().ifBlank { "SumbalRanger" }.take(24).padEnd(2, 'X')
                val tag = "SBR-${1000 + Random.nextInt(8999)}"
                val payload = mapOf(
                    "userId" to uid,
                    "callsign" to safeName,
                    "playerTag" to tag,
                    "level" to 1L,
                    "xp" to 0L,
                    "rankPoints" to 1000L,
                    "rankTier" to "Bronze I",
                    "kills" to 0L,
                    "wins" to 0L,
                    "matchesPlayed" to 0L,
                    "characterSkin" to CharacterModelId.ZAIN_STRIKER.name,
                    "weaponSkin" to WeaponSkinId.CHINAR_GOLD.name,
                    "achievements" to listOf("FIRST_DROP"),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
                val created = ref.get().await().toObject(PlayerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                Result.success(created ?: PlayerProfile(id = uid, userId = uid, callsign = safeName, playerTag = tag))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateLoadoutSkins(
        userId: String,
        callsign: String,
        characterSkin: CharacterModelId,
        weaponSkin: WeaponSkinId
    ): Result<Unit> {
        val path = "players/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val safeName = callsign.trim().ifBlank { "SumbalRanger" }.take(24).padEnd(2, 'X')
            db.collection("players").document(uid).update(
                mapOf(
                    "callsign" to safeName,
                    "characterSkin" to characterSkin.name,
                    "weaponSkin" to weaponSkin.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordMatchAndProgress(userId: String, result: MatchResultSummary): Result<Unit> {
        val profilePath = "players/$userId"
        val historyCol = db.collection("users").document(userId).collection("matchHistory")
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val profileRef = db.collection("players").document(uid)
            val current = profileRef.get().await()
                .toObject(PlayerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (current != null) {
                val newXp = current.xp + result.xpEarned
                val newLevel = max(1L, 1L + (newXp / 500L))
                val rpDelta = if (result.won) 35L else max(-15L, result.kills * 4L - 5L)
                val newRp = max(0L, current.rankPoints + rpDelta)
                val newTier = tierForRankPoints(newRp)
                val achievements = current.achievements.toMutableSet()
                if (result.won) achievements.add("SUMBAL_CHAMPION")
                if (result.kills >= 5) achievements.add("SHARPSHOOTER_5")
                if (current.matchesPlayed + 1 >= 5) achievements.add("VETERAN_5")

                profileRef.update(
                    mapOf(
                        "level" to newLevel,
                        "xp" to newXp,
                        "rankPoints" to newRp,
                        "rankTier" to newTier,
                        "kills" to (current.kills + result.kills),
                        "wins" to (current.wins + if (result.won) 1L else 0L),
                        "matchesPlayed" to (current.matchesPlayed + 1L),
                        "achievements" to achievements.take(30),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val historyDoc = historyCol.document()
            historyDoc.set(
                mapOf(
                    "userId" to uid,
                    "mode" to result.mode.name,
                    "placement" to result.placement.coerceIn(1, 50).toLong(),
                    "kills" to result.kills.coerceIn(0, 100).toLong(),
                    "damage" to max(0, result.damage).toLong(),
                    "survivalSeconds" to max(0, result.survivalSeconds).toLong(),
                    "xpEarned" to max(0, result.xpEarned).toLong(),
                    "won" to result.won,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, profilePath)
            Result.failure(e)
        }
    }

    fun observeMatchHistory(userId: String): Flow<List<MatchHistoryRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$userId/matchHistory"
        emitAll(
            db.collection("users").document(userId).collection("matchHistory")
                .snapshots()
                .map { qs ->
                    qs.toObjects(MatchHistoryRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeFriends(userId: String): Flow<List<FriendEntry>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$userId/friends"
        emitAll(
            db.collection("users").document(userId).collection("friends")
                .snapshots()
                .map { qs -> qs.toObjects(FriendEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun addFriendByUid(userId: String, targetUid: String): Result<Unit> {
        val cleanTarget = targetUid.trim()
        val path = "users/$userId/friends/$cleanTarget"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(cleanTarget.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) { "Invalid Player UID format" }
            require(cleanTarget != uid) { "Cannot add yourself as a friend" }
            val targetSnap = db.collection("players").document(cleanTarget).get().await()
            val targetProfile = targetSnap.toObject(PlayerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalArgumentException("No player found with UID $cleanTarget"))

            db.collection("users").document(uid).collection("friends").document(cleanTarget)
                .set(
                    mapOf(
                        "userId" to uid,
                        "friendUid" to cleanTarget,
                        "friendCallsign" to targetProfile.callsign,
                        "friendTag" to targetProfile.playerTag,
                        "friendRank" to targetProfile.rankTier,
                        "status" to "FRIEND",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeFriend(userId: String, friendUid: String): Result<Unit> {
        val path = "users/$userId/friends/$friendUid"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).collection("friends").document(friendUid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ==================== ONLINE MULTIPLAYER ROOMS ====================

    suspend fun createOnlineRoom(
        userId: String,
        callsign: String,
        mode: GameMode,
        maxPlayers: Int,
        fillWithBots: Boolean
    ): Result<MultiplayerRoom> {
        val roomCode = (1..6).map { "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".random() }.joinToString("")
        val roomId = "room_$roomCode"
        val path = "rooms/$roomId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val safePlayers = maxPlayers.coerceIn(2, 50).toLong()
            val payload = mapOf(
                "hostUid" to uid,
                "roomCode" to roomCode,
                "mode" to mode.name,
                "status" to "LOBBY",
                "maxPlayers" to safePlayers,
                "fillWithBots" to fillWithBots,
                "memberUids" to listOf(uid),
                "zoneRadius" to 980.0,
                "zoneCenterX" to 0.0,
                "zoneCenterZ" to 0.0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("rooms").document(roomId).set(payload).await()
            writeParticipantState(roomId, uid, callsign, teamId = 1, pose = null, ready = true)
            Result.success(
                MultiplayerRoom(
                    id = roomId, hostUid = uid, roomCode = roomCode, mode = mode.name,
                    status = "LOBBY", maxPlayers = safePlayers, fillWithBots = fillWithBots,
                    memberUids = listOf(uid)
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinOnlineRoomByCode(userId: String, codeInput: String, callsign: String): Result<MultiplayerRoom> {
        val cleanCode = codeInput.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        val roomId = "room_$cleanCode"
        val path = "rooms/$roomId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(cleanCode.length in 4..10) { "Enter a valid 6-character room code" }
            val ref = db.collection("rooms").document(roomId)
            val snap = ref.get().await()
            val room = snap.toObject(MultiplayerRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalArgumentException("Room $cleanCode not found"))
            require(room.status == "LOBBY") { "Match already started" }

            val updatedMembers = (room.memberUids + uid).distinct().take(50)
            ref.update(
                mapOf(
                    "memberUids" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeParticipantState(roomId, uid, callsign, teamId = (updatedMembers.size % 2) + 1, pose = null, ready = true)
            Result.success(room.copy(memberUids = updatedMembers))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeRoom(roomId: String): Flow<MultiplayerRoom?> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomId"
        emitAll(
            db.collection("rooms").document(roomId)
                .snapshots()
                .map { it.toObject(MultiplayerRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeMyRooms(userId: String): Flow<List<MultiplayerRoom>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "rooms"
        emitAll(
            db.collection("rooms")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { qs -> qs.toObjects(MultiplayerRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeParticipantDoc(roomId: String, memberUid: String): Flow<RoomParticipantState?> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomId/participants/$memberUid"
        emitAll(
            db.collection("rooms").document(roomId).collection("participants").document(memberUid)
                .snapshots()
                .map { it.toObject(RoomParticipantState::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun startOnlineRoomMatch(userId: String, roomId: String): Result<Unit> {
        val path = "rooms/$roomId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("rooms").document(roomId).update(
                mapOf(
                    "status" to "IN_GAME",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun writeParticipantState(
        roomId: String,
        userId: String,
        callsign: String,
        teamId: Int,
        pose: RemotePlayerPose?,
        ready: Boolean
    ): Result<Unit> {
        val path = "rooms/$roomId/participants/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val safeName = callsign.trim().ifBlank { "Player" }.take(24).padEnd(2, 'X')
            val ref = db.collection("rooms").document(roomId).collection("participants").document(uid)
            val payload = mapOf(
                "userId" to uid,
                "callsign" to safeName,
                "teamId" to teamId.coerceIn(0, 50).toLong(),
                "posX" to (pose?.x?.toDouble() ?: 0.0).coerceIn(-1400.0, 1400.0),
                "posY" to (pose?.y?.toDouble() ?: 2.0).coerceIn(-50.0, 900.0),
                "posZ" to (pose?.z?.toDouble() ?: 0.0).coerceIn(-1400.0, 1400.0),
                "yaw" to (pose?.yawDeg?.toDouble() ?: 0.0),
                "hp" to (pose?.hp ?: 100).coerceIn(0, 200).toLong(),
                "alive" to (pose?.alive ?: true),
                "kills" to (pose?.kills ?: 0).coerceIn(0, 100).toLong(),
                "ready" to ready,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun unwrapAndLog(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        val logEx = fsErr ?: (error as? Exception)
        if (logEx != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(logEx, op, path)
        }
    }

    companion object {
        fun tierForRankPoints(rp: Long): String = when {
            rp >= 2600 -> "Kashmir Heroic"
            rp >= 2200 -> "Diamond I"
            rp >= 1800 -> "Platinum I"
            rp >= 1450 -> "Gold I"
            rp >= 1200 -> "Silver I"
            else -> "Bronze I"
        }
    }
}
