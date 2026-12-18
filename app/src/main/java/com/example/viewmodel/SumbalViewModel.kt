package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CloudRepository
import com.example.data.LocalPreferencesRepository
import com.example.engine.RemotePlayerPose
import com.example.model.BotDifficulty
import com.example.model.CharacterModelId
import com.example.model.ConnectionMode
import com.example.model.FriendEntry
import com.example.model.GameMode
import com.example.model.MatchConfig
import com.example.model.MatchHistoryRecord
import com.example.model.MatchResultSummary
import com.example.model.MultiplayerRoom
import com.example.model.PlayerProfile
import com.example.model.PlayerSettings
import com.example.model.RoomParticipantState
import com.example.model.UiState
import com.example.model.WeaponSkinId
import com.example.network.LocalMultiplayerSession
import com.example.world.SumbalWorldData
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SumbalViewModel(
    private val appContext: Context,
    private val cloudRepository: CloudRepository?,
    private val prefsRepository: LocalPreferencesRepository,
    val currentUserId: String?,
    initialDisplayName: String
) : ViewModel() {

    val isCloudSignedIn: Boolean = currentUserId != null && cloudRepository != null
    val localNetworkSession = LocalMultiplayerSession(appContext)
    val worldValidationReport: List<SumbalWorldData.ValidationCheck> by lazy { SumbalWorldData.runWorldValidationReport() }

    val settings: StateFlow<PlayerSettings> = prefsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), PlayerSettings())

    val profileState: StateFlow<UiState<PlayerProfile>> = if (isCloudSignedIn) {
        cloudRepository!!.observePlayerProfile(currentUserId!!)
            .map<PlayerProfile?, UiState<PlayerProfile>> { p ->
                if (p != null) UiState.Success(p) else UiState.Loading
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(UiState.Error((fsErr ?: error).message ?: "Failed to load cloud profile"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    } else {
        prefsRepository.guestProfileFlow
            .map<PlayerProfile, UiState<PlayerProfile>> { UiState.Success(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    }

    val matchHistoryState: StateFlow<UiState<List<MatchHistoryRecord>>> = if (isCloudSignedIn) {
        cloudRepository!!.observeMatchHistory(currentUserId!!)
            .map<List<MatchHistoryRecord>, UiState<List<MatchHistoryRecord>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(UiState.Error((fsErr ?: error).message ?: "Failed to load match history"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    } else {
        MutableStateFlow<UiState<List<MatchHistoryRecord>>>(UiState.Success(emptyList())).asStateFlow()
    }

    val friendsState: StateFlow<UiState<List<FriendEntry>>> = if (isCloudSignedIn) {
        cloudRepository!!.observeFriends(currentUserId!!)
            .map<List<FriendEntry>, UiState<List<FriendEntry>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(UiState.Error((fsErr ?: error).message ?: "Failed to load friends"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    } else {
        MutableStateFlow<UiState<List<FriendEntry>>>(UiState.Success(emptyList())).asStateFlow()
    }

    private val _selectedMode = MutableStateFlow(GameMode.BR_SOLO)
    val selectedMode: StateFlow<GameMode> = _selectedMode.asStateFlow()

    private val _selectedConnection = MutableStateFlow(ConnectionMode.OFFLINE_BOTS)
    val selectedConnection: StateFlow<ConnectionMode> = _selectedConnection.asStateFlow()

    private val _botFillCount = MutableStateFlow(30)
    val botFillCount: StateFlow<Int> = _botFillCount.asStateFlow()

    private val _fillWithBots = MutableStateFlow(true)
    val fillWithBots: StateFlow<Boolean> = _fillWithBots.asStateFlow()

    private val _activeRoom = MutableStateFlow<MultiplayerRoom?>(null)
    val activeRoom: StateFlow<MultiplayerRoom?> = _activeRoom.asStateFlow()

    private val _roomParticipants = MutableStateFlow<List<RoomParticipantState>>(emptyList())
    val roomParticipants: StateFlow<List<RoomParticipantState>> = _roomParticipants.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private var roomJob: Job? = null
    private val participantJobs = mutableMapOf<String, Job>()

    init {
        if (isCloudSignedIn) {
            viewModelScope.launch {
                cloudRepository!!.ensurePlayerProfile(currentUserId!!, initialDisplayName)
            }
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun selectMode(mode: GameMode) {
        _selectedMode.value = mode
        _botFillCount.value = when {
            mode.isBattleRoyale -> mode.defaultMaxPlayers.coerceAtMost(35)
            else -> mode.defaultMaxPlayers
        }
    }

    fun selectConnection(conn: ConnectionMode) {
        _selectedConnection.value = conn
    }

    fun setBotCount(count: Int) {
        _botFillCount.value = count.coerceIn(2, 50)
    }

    fun setFillWithBots(fill: Boolean) {
        _fillWithBots.value = fill
    }

    fun saveSettings(updated: PlayerSettings) {
        viewModelScope.launch {
            prefsRepository.saveSettings(updated)
        }
    }

    fun updateLoadout(callsign: String, charSkin: CharacterModelId, weaponSkin: WeaponSkinId) {
        viewModelScope.launch {
            if (isCloudSignedIn) {
                val res = cloudRepository!!.updateLoadoutSkins(currentUserId!!, callsign, charSkin, weaponSkin)
                _actionMessage.value = res.fold(
                    onSuccess = { "Cloud loadout saved" },
                    onFailure = { it.localizedMessage ?: "Failed to save loadout" }
                )
            } else {
                prefsRepository.updateGuestLoadout(callsign, charSkin, weaponSkin)
                _actionMessage.value = "Offline profile updated"
            }
        }
    }

    fun addFriend(targetUid: String) {
        if (!isCloudSignedIn) {
            _actionMessage.value = "Sign in with Google to add cloud friends"
            return
        }
        viewModelScope.launch {
            val res = cloudRepository!!.addFriendByUid(currentUserId!!, targetUid)
            _actionMessage.value = res.fold(
                onSuccess = { "Friend added!" },
                onFailure = { it.localizedMessage ?: "Could not add friend" }
            )
        }
    }

    fun removeFriend(friendUid: String) {
        if (!isCloudSignedIn) return
        viewModelScope.launch {
            cloudRepository!!.removeFriend(currentUserId!!, friendUid)
        }
    }

    fun createCloudRoom() {
        if (!isCloudSignedIn) {
            _actionMessage.value = "Google Sign-In required for Online Rooms"
            return
        }
        val profile = (profileState.value as? UiState.Success)?.data
        val callsign = profile?.callsign ?: "SumbalHost"
        viewModelScope.launch {
            val res = cloudRepository!!.createOnlineRoom(
                userId = currentUserId!!,
                callsign = callsign,
                mode = _selectedMode.value,
                maxPlayers = _botFillCount.value,
                fillWithBots = _fillWithBots.value
            )
            res.fold(
                onSuccess = { room ->
                    observeActiveRoom(room.id)
                    _actionMessage.value = "Room ${room.roomCode} created!"
                },
                onFailure = { err ->
                    _actionMessage.value = err.localizedMessage ?: "Failed to create room"
                }
            )
        }
    }

    fun joinCloudRoom(code: String) {
        if (!isCloudSignedIn) {
            _actionMessage.value = "Google Sign-In required for Online Rooms"
            return
        }
        val profile = (profileState.value as? UiState.Success)?.data
        val callsign = profile?.callsign ?: "SumbalPlayer"
        viewModelScope.launch {
            val res = cloudRepository!!.joinOnlineRoomByCode(currentUserId!!, code, callsign)
            res.fold(
                onSuccess = { room ->
                    observeActiveRoom(room.id)
                    _actionMessage.value = "Joined Room ${room.roomCode}!"
                },
                onFailure = { err ->
                    _actionMessage.value = err.localizedMessage ?: "Failed to join room"
                }
            )
        }
    }

    private fun observeActiveRoom(roomId: String) {
        roomJob?.cancel()
        participantJobs.values.forEach { it.cancel() }
        participantJobs.clear()
        val repo = cloudRepository ?: return

        roomJob = viewModelScope.launch {
            repo.observeRoom(roomId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    _actionMessage.value = (fsErr ?: error).message ?: "Room sync lost"
                }
                .collect { room ->
                    _activeRoom.value = room
                    if (room != null) {
                        syncParticipantListeners(roomId, room.memberUids)
                    }
                }
        }
    }

    private fun syncParticipantListeners(roomId: String, memberUids: List<String>) {
        val repo = cloudRepository ?: return
        for (uid in memberUids) {
            if (!participantJobs.containsKey(uid)) {
                participantJobs[uid] = viewModelScope.launch {
                    repo.observeParticipantDoc(roomId, uid)
                        .catch { }
                        .collect { state ->
                            if (state != null) {
                                val updated = _roomParticipants.value.filter { it.userId != uid } + state
                                _roomParticipants.value = updated
                            }
                        }
                }
            }
        }
    }

    fun launchOnlineRoomMatch() {
        val room = _activeRoom.value ?: return
        if (!isCloudSignedIn) return
        viewModelScope.launch {
            cloudRepository!!.startOnlineRoomMatch(currentUserId!!, room.id)
        }
    }

    fun syncOnlinePose(pose: RemotePlayerPose) {
        val room = _activeRoom.value ?: return
        if (!isCloudSignedIn) return
        viewModelScope.launch {
            cloudRepository!!.writeParticipantState(
                roomId = room.id,
                userId = currentUserId!!,
                callsign = pose.callsign,
                teamId = pose.teamId,
                pose = pose,
                ready = true
            )
        }
    }

    fun leaveRoom() {
        roomJob?.cancel()
        participantJobs.values.forEach { it.cancel() }
        participantJobs.clear()
        _activeRoom.value = null
        _roomParticipants.value = emptyList()
    }

    fun buildMatchConfig(): MatchConfig {
        val profile = (profileState.value as? UiState.Success)?.data
        val charSkin = enumValues<CharacterModelId>().firstOrNull { it.name == profile?.characterSkin } ?: CharacterModelId.ZAIN_STRIKER
        val weapSkin = enumValues<WeaponSkinId>().firstOrNull { it.name == profile?.weaponSkin } ?: WeaponSkinId.CHINAR_GOLD
        val room = _activeRoom.value
        val mode = if (room != null) {
            enumValues<GameMode>().firstOrNull { it.name == room.mode } ?: _selectedMode.value
        } else _selectedMode.value

        return MatchConfig(
            mode = mode,
            connectionMode = _selectedConnection.value,
            totalParticipants = room?.maxPlayers?.toInt() ?: _botFillCount.value,
            fillWithBots = room?.fillWithBots ?: _fillWithBots.value,
            botDifficulty = settings.value.botDifficulty,
            roomCode = room?.roomCode ?: "",
            isHost = room == null || room.hostUid == currentUserId,
            selectedCharacter = charSkin,
            selectedWeaponSkin = weapSkin,
            localTeamId = 1,
            playerCallsign = profile?.callsign ?: "SumbalRanger"
        )
    }

    fun recordMatchResult(result: MatchResultSummary) {
        viewModelScope.launch {
            if (isCloudSignedIn) {
                cloudRepository!!.recordMatchAndProgress(currentUserId!!, result)
            } else {
                prefsRepository.recordGuestMatch(result)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        localNetworkSession.stop()
        roomJob?.cancel()
        participantJobs.values.forEach { it.cancel() }
    }
}
