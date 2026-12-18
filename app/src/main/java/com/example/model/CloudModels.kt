package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class PlayerProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val callsign: String = "SumbalRanger",
    val playerTag: String = "SBR-1001",
    val level: Long = 1L,
    val xp: Long = 0L,
    val rankPoints: Long = 1000L,
    val rankTier: String = "Bronze I",
    val kills: Long = 0L,
    val wins: Long = 0L,
    val matchesPlayed: Long = 0L,
    val characterSkin: String = CharacterModelId.ZAIN_STRIKER.name,
    val weaponSkin: String = WeaponSkinId.CHINAR_GOLD.name,
    val achievements: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MatchHistoryRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mode: String = GameMode.BR_SOLO.name,
    val placement: Long = 1L,
    val kills: Long = 0L,
    val damage: Long = 0L,
    val survivalSeconds: Long = 0L,
    val xpEarned: Long = 0L,
    val won: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val friendUid: String = "",
    val friendCallsign: String = "",
    val friendTag: String = "",
    val friendRank: String = "Bronze I",
    val status: String = "FRIEND",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MultiplayerRoom(
    @DocumentId val id: String = "",
    val hostUid: String = "",
    val roomCode: String = "",
    val mode: String = GameMode.BR_SOLO.name,
    val status: String = "LOBBY",
    val maxPlayers: Long = 50L,
    val fillWithBots: Boolean = true,
    val memberUids: List<String> = emptyList(),
    val zoneRadius: Double = 980.0,
    val zoneCenterX: Double = 0.0,
    val zoneCenterZ: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomParticipantState(
    @DocumentId val id: String = "",
    val userId: String = "",
    val callsign: String = "",
    val teamId: Long = 1L,
    val posX: Double = 0.0,
    val posY: Double = 0.0,
    val posZ: Double = 0.0,
    val yaw: Double = 0.0,
    val hp: Long = 100L,
    val alive: Boolean = true,
    val kills: Long = 0L,
    val ready: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
