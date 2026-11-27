package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CribbageRepository
import com.example.game.CribbageBot
import com.example.game.CribbageEngine
import com.example.model.CribbageRoom
import com.example.model.MatchMode
import com.example.model.MatchRecord
import com.example.model.RoomStatus
import com.example.model.ShowBreakdownState
import com.example.model.UserProfile
import com.example.multiplayer.ProtocolLogEntry
import com.example.multiplayer.TransportConnectionState
import com.example.multiplayer.TransportMode
import com.example.multiplayer.WebSocketGameTransport
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class ActiveMatchUiState(
    val room: CribbageRoom? = null,
    val mode: MatchMode = MatchMode.MULTIPLAYER_CLOUD,
    val mySeat: Int = 0,
    val selectedDiscardCodes: Set<String> = emptySet(),
    val isSubmittingMove: Boolean = false,
    val highestHandThisMatch: Int = 0,
    val matchRecorded: Boolean = false
)

class CribbageViewModel(
    private val repository: CribbageRepository,
    val currentUserId: String,
    val currentUserName: String
) : ViewModel() {

    private val wsTransport = WebSocketGameTransport()
    private var activeRoomListenerJob: Job? = null
    private var botTurnJob: Job? = null
    private var wsCollectorJob: Job? = null

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error -> handleStreamError(error, "Failed to observe profile") }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val matchHistoryState: StateFlow<UiState<List<MatchRecord>>> =
        repository.observeMatchHistory(currentUserId)
            .map<List<MatchRecord>, UiState<List<MatchRecord>>> { UiState.Success(it) }
            .catch { error -> handleStreamError(error, "Failed to load match history") }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val openRoomsState: StateFlow<UiState<List<CribbageRoom>>> =
        repository.observeOpenWaitingRooms()
            .map<List<CribbageRoom>, UiState<List<CribbageRoom>>> { rooms ->
                UiState.Success(rooms.filter { it.hostUid != currentUserId })
            }
            .catch { error -> handleStreamError(error, "Failed to load open tables") }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val myRoomsState: StateFlow<UiState<List<CribbageRoom>>> =
        repository.observeMyRooms(currentUserId)
            .map<List<CribbageRoom>, UiState<List<CribbageRoom>>> { rooms ->
                UiState.Success(rooms.filter { it.parsedStatus != RoomStatus.FINISHED })
            }
            .catch { error -> handleStreamError(error, "Failed to load your active tables") }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val _transportMode = MutableStateFlow(TransportMode.CLOUD_FIRESTORE)
    val transportMode: StateFlow<TransportMode> = _transportMode.asStateFlow()

    private val _webSocketServerUrl = MutableStateFlow("wss://cribbage-relay.example.com/ws")
    val webSocketServerUrl: StateFlow<String> = _webSocketServerUrl.asStateFlow()

    private val _targetScore = MutableStateFlow(121)
    val targetScore: StateFlow<Int> = _targetScore.asStateFlow()

    private val _activeMatch = MutableStateFlow<ActiveMatchUiState?>(null)
    val activeMatch: StateFlow<ActiveMatchUiState?> = _activeMatch.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val wsConnectionState: StateFlow<TransportConnectionState> = wsTransport.connectionState
    val wsProtocolLog: StateFlow<List<ProtocolLogEntry>> = wsTransport.protocolLog
    val wsOpponentOnline: StateFlow<Boolean> = wsTransport.opponentOnline

    init {
        viewModelScope.launch {
            repository.ensureProfile(currentUserId, currentUserName)
        }
        viewModelScope.launch {
            wsTransport.lastError.collect { err ->
                if (!err.isNullOrBlank()) {
                    _bannerMessage.value = err
                    wsTransport.clearError()
                }
            }
        }
    }

    fun setTransportMode(mode: TransportMode) {
        _transportMode.value = mode
    }

    fun setWebSocketServerUrl(url: String) {
        _webSocketServerUrl.value = url.trim()
    }

    fun setTargetScore(score: Int) {
        _targetScore.value = if (score == 61) 61 else 121
    }

    fun dismissBanner() {
        _bannerMessage.value = null
    }

    // --- HOST / JOIN / PRACTICE ENTRY POINTS ---

    fun hostMultiplayerTable() {
        if (_transportMode.value == TransportMode.WEBSOCKET_RELAY) {
            hostWebSocketTable()
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createRoom(
                hostUid = currentUserId,
                hostName = currentUserName,
                targetScore = _targetScore.value
            )
            _isBusy.value = false
            result.onSuccess { createdRoom ->
                enterCloudRoom(createdRoom.roomCode, initialRoom = createdRoom)
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not create table."
            }
        }
    }

    fun joinMultiplayerTable(rawCode: String) {
        val code = rawCode.trim().uppercase()
        if (code.length < 4) {
            _bannerMessage.value = "Enter a valid room code (4-12 characters)."
            return
        }
        if (_transportMode.value == TransportMode.WEBSOCKET_RELAY) {
            joinWebSocketTable(code)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.joinRoom(
                roomCode = code,
                guestUid = currentUserId,
                guestName = currentUserName
            )
            _isBusy.value = false
            result.onSuccess { joined ->
                enterCloudRoom(joined.roomCode, initialRoom = joined)
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not join table $code."
            }
        }
    }

    fun resumeCloudRoom(room: CribbageRoom) {
        enterCloudRoom(room.roomCode, initialRoom = room)
    }

    private fun hostWebSocketTable() {
        val code = CribbageEngine.generateRoomCode()
        val url = _webSocketServerUrl.value
        if (!url.startsWith("ws://") && !url.startsWith("wss://")) {
            _bannerMessage.value = "Set a valid ws:// or wss:// WebSocket server URL first."
            return
        }
        cleanupActiveSession()
        val placeholderRoom = CribbageRoom(
            id = code,
            roomCode = code,
            hostUid = currentUserId,
            hostName = currentUserName,
            memberUids = listOf(currentUserId),
            status = RoomStatus.WAITING.name,
            targetScore = _targetScore.value,
            lastActionSummary = "Connecting to WebSocket relay for table $code..."
        )
        _activeMatch.value = ActiveMatchUiState(
            room = placeholderRoom,
            mode = MatchMode.MULTIPLAYER_WS,
            mySeat = 0
        )
        wsTransport.connectAndCreateRoom(
            serverUrl = url,
            roomCode = code,
            playerUid = currentUserId,
            displayName = currentUserName,
            targetScore = _targetScore.value
        )
        observeWebSocketRoom()
    }

    private fun joinWebSocketTable(code: String) {
        val url = _webSocketServerUrl.value
        if (!url.startsWith("ws://") && !url.startsWith("wss://")) {
            _bannerMessage.value = "Set a valid ws:// or wss:// WebSocket server URL first."
            return
        }
        cleanupActiveSession()
        val placeholderRoom = CribbageRoom(
            id = code,
            roomCode = code,
            guestUid = currentUserId,
            guestName = currentUserName,
            status = RoomStatus.WAITING.name,
            targetScore = _targetScore.value,
            lastActionSummary = "Connecting to WebSocket room $code..."
        )
        _activeMatch.value = ActiveMatchUiState(
            room = placeholderRoom,
            mode = MatchMode.MULTIPLAYER_WS,
            mySeat = 1
        )
        wsTransport.connectAndJoinRoom(
            serverUrl = url,
            roomCode = code,
            playerUid = currentUserId,
            displayName = currentUserName
        )
        observeWebSocketRoom()
    }

    private fun observeWebSocketRoom() {
        wsCollectorJob?.cancel()
        wsCollectorJob = viewModelScope.launch {
            wsTransport.roomState.collect { syncedRoom ->
                if (syncedRoom != null) {
                    applyIncomingRoomUpdate(syncedRoom, MatchMode.MULTIPLAYER_WS)
                }
            }
        }
    }

    private fun enterCloudRoom(roomCode: String, initialRoom: CribbageRoom?) {
        cleanupActiveSession()
        val initialSeat = initialRoom?.seatForUid(currentUserId)?.takeIf { it >= 0 } ?: 0
        _activeMatch.value = ActiveMatchUiState(
            room = initialRoom,
            mode = MatchMode.MULTIPLAYER_CLOUD,
            mySeat = initialSeat
        )
        activeRoomListenerJob = viewModelScope.launch {
            repository.observeRoom(roomCode)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Room snapshot error", root)
                    _bannerMessage.value = root.localizedMessage ?: "Lost connection to table."
                }
                .collect { room ->
                    if (room == null) {
                        _bannerMessage.value = "This table was closed by the host."
                        exitActiveTableLocally()
                    } else {
                        applyIncomingRoomUpdate(room, MatchMode.MULTIPLAYER_CLOUD)
                    }
                }
        }
    }

    /**
     * Launches an immediate solo match against the deterministic Parlor Cribbage Bot.
     * Completed match scores and career records still persist to Firestore!
     */
    fun startPracticeMatch() {
        cleanupActiveSession()
        val initial = CribbageRoom(
            id = "PRACTICE",
            roomCode = "SOLO",
            hostUid = currentUserId,
            hostName = currentUserName,
            guestUid = BOT_UID,
            guestName = BOT_NAME,
            memberUids = listOf(currentUserId, BOT_UID),
            status = RoomStatus.WAITING.name,
            targetScore = _targetScore.value
        )
        val dealt = CribbageEngine.dealRound(
            room = initial,
            roundNumber = 1,
            dealerSeat = 0,
            summary = "Hand #1 dealt! Discard 2 cards to your Crib.",
            incrementVersion = true
        )
        _activeMatch.value = ActiveMatchUiState(
            room = dealt,
            mode = MatchMode.PRACTICE_BOT,
            mySeat = 0
        )
        scheduleBotIfNeeded(dealt)
    }

    // --- IN-GAME PLAYER ACTIONS ---

    fun toggleDiscardSelection(cardCode: String) {
        _activeMatch.update { state ->
            val current = state ?: return@update null
            val nextSet = current.selectedDiscardCodes.toMutableSet()
            if (cardCode in nextSet) {
                nextSet.remove(cardCode)
            } else if (nextSet.size < 2) {
                nextSet.add(cardCode)
            }
            current.copy(selectedDiscardCodes = nextSet)
        }
    }

    fun confirmDiscardToCrib() {
        val state = _activeMatch.value ?: return
        val room = state.room ?: return
        val cards = state.selectedDiscardCodes.toList()
        if (cards.size != 2) {
            _bannerMessage.value = "Select 2 cards to place in the Crib."
            return
        }

        when (state.mode) {
            MatchMode.PRACTICE_BOT -> {
                val res = CribbageEngine.applyDiscard(room, state.mySeat, cards)
                res.onSuccess { updated ->
                    _activeMatch.update { it?.copy(selectedDiscardCodes = emptySet()) }
                    applyIncomingRoomUpdate(updated, MatchMode.PRACTICE_BOT)
                    scheduleBotIfNeeded(updated)
                }.onFailure { _bannerMessage.value = it.localizedMessage }
            }
            MatchMode.MULTIPLAYER_CLOUD -> {
                viewModelScope.launch {
                    _activeMatch.update { it?.copy(isSubmittingMove = true) }
                    val res = repository.submitMoveTransaction(room.roomCode) { latest ->
                        CribbageEngine.applyDiscard(latest, latest.seatForUid(currentUserId), cards)
                    }
                    _activeMatch.update { it?.copy(isSubmittingMove = false, selectedDiscardCodes = emptySet()) }
                    res.onFailure { _bannerMessage.value = it.localizedMessage ?: "Discard failed." }
                }
            }
            MatchMode.MULTIPLAYER_WS -> {
                wsTransport.sendDiscard(state.mySeat, cards, room.stateVersion)
                _activeMatch.update { it?.copy(selectedDiscardCodes = emptySet()) }
            }
        }
    }

    fun playPeggingCard(cardCode: String) {
        val state = _activeMatch.value ?: return
        val room = state.room ?: return

        when (state.mode) {
            MatchMode.PRACTICE_BOT -> {
                val res = CribbageEngine.applyPlayCard(room, state.mySeat, cardCode)
                res.onSuccess { updated ->
                    applyIncomingRoomUpdate(updated, MatchMode.PRACTICE_BOT)
                    scheduleBotIfNeeded(updated)
                }.onFailure { _bannerMessage.value = it.localizedMessage }
            }
            MatchMode.MULTIPLAYER_CLOUD -> {
                viewModelScope.launch {
                    _activeMatch.update { it?.copy(isSubmittingMove = true) }
                    val res = repository.submitMoveTransaction(room.roomCode) { latest ->
                        CribbageEngine.applyPlayCard(latest, latest.seatForUid(currentUserId), cardCode)
                    }
                    _activeMatch.update { it?.copy(isSubmittingMove = false) }
                    res.onFailure { _bannerMessage.value = it.localizedMessage ?: "Could not play card." }
                }
            }
            MatchMode.MULTIPLAYER_WS -> {
                wsTransport.sendPlayCard(state.mySeat, cardCode, room.stateVersion)
            }
        }
    }

    fun declareGo() {
        val state = _activeMatch.value ?: return
        val room = state.room ?: return

        when (state.mode) {
            MatchMode.PRACTICE_BOT -> {
                val res = CribbageEngine.applyDeclareGo(room, state.mySeat)
                res.onSuccess { updated ->
                    applyIncomingRoomUpdate(updated, MatchMode.PRACTICE_BOT)
                    scheduleBotIfNeeded(updated)
                }.onFailure { _bannerMessage.value = it.localizedMessage }
            }
            MatchMode.MULTIPLAYER_CLOUD -> {
                viewModelScope.launch {
                    _activeMatch.update { it?.copy(isSubmittingMove = true) }
                    val res = repository.submitMoveTransaction(room.roomCode) { latest ->
                        CribbageEngine.applyDeclareGo(latest, latest.seatForUid(currentUserId))
                    }
                    _activeMatch.update { it?.copy(isSubmittingMove = false) }
                    res.onFailure { _bannerMessage.value = it.localizedMessage ?: "Could not declare Go." }
                }
            }
            MatchMode.MULTIPLAYER_WS -> {
                wsTransport.sendDeclareGo(state.mySeat, room.stateVersion)
            }
        }
    }

    fun acknowledgeShowAndDealNext() {
        val state = _activeMatch.value ?: return
        val room = state.room ?: return

        when (state.mode) {
            MatchMode.PRACTICE_BOT -> {
                val res = CribbageEngine.applyAcknowledgeShow(room, state.mySeat, autoAckOpponent = true)
                res.onSuccess { updated ->
                    applyIncomingRoomUpdate(updated, MatchMode.PRACTICE_BOT)
                    scheduleBotIfNeeded(updated)
                }.onFailure { _bannerMessage.value = it.localizedMessage }
            }
            MatchMode.MULTIPLAYER_CLOUD -> {
                viewModelScope.launch {
                    _activeMatch.update { it?.copy(isSubmittingMove = true) }
                    val res = repository.submitMoveTransaction(room.roomCode) { latest ->
                        CribbageEngine.applyAcknowledgeShow(latest, latest.seatForUid(currentUserId))
                    }
                    _activeMatch.update { it?.copy(isSubmittingMove = false) }
                    res.onFailure { _bannerMessage.value = it.localizedMessage ?: "Could not advance hand." }
                }
            }
            MatchMode.MULTIPLAYER_WS -> {
                wsTransport.sendAckShow(state.mySeat, room.stateVersion)
            }
        }
    }

    fun leaveOrAbandonTable(abandonMatch: Boolean) {
        val state = _activeMatch.value ?: return
        val room = state.room
        if (abandonMatch && room != null) {
            when (state.mode) {
                MatchMode.MULTIPLAYER_CLOUD -> {
                    viewModelScope.launch {
                        repository.abandonOrCancelRoom(room.roomCode, currentUserName)
                    }
                }
                MatchMode.MULTIPLAYER_WS -> {
                    wsTransport.sendLeave(state.mySeat, currentUserName)
                }
                MatchMode.PRACTICE_BOT -> Unit
            }
        }
        exitActiveTableLocally()
    }

    fun exitActiveTableLocally() {
        cleanupActiveSession()
        _activeMatch.value = null
    }

    // --- INTERNAL STATE UPDATES & BOT PACING ---

    private fun applyIncomingRoomUpdate(room: CribbageRoom, mode: MatchMode) {
        val seat = room.seatForUid(currentUserId).takeIf { it >= 0 }
            ?: _activeMatch.value?.mySeat ?: 0

        // Track highest hand scored by current user in this match
        var bestHand = _activeMatch.value?.highestHandThisMatch ?: 0
        if (room.parsedStatus == RoomStatus.SHOW || room.parsedStatus == RoomStatus.FINISHED) {
            val show = ShowBreakdownState.compute(room)
            if (show != null) {
                val myHandPts = if (seat == show.dealerSeat) {
                    maxOf(show.dealerScore.totalPoints, show.cribScore.totalPoints)
                } else {
                    show.nonDealerScore.totalPoints
                }
                bestHand = maxOf(bestHand, myHandPts)
            }
        }

        val alreadyRecorded = _activeMatch.value?.matchRecorded == true
        val shouldRecordNow = room.parsedStatus == RoomStatus.FINISHED && !alreadyRecorded

        _activeMatch.update { prev ->
            (prev ?: ActiveMatchUiState(mode = mode, mySeat = seat)).copy(
                room = room,
                mode = mode,
                mySeat = seat,
                selectedDiscardCodes = if (room.parsedStatus != RoomStatus.DISCARD || room.round.hasDiscarded(seat)) {
                    emptySet()
                } else {
                    prev?.selectedDiscardCodes ?: emptySet()
                },
                highestHandThisMatch = bestHand,
                matchRecorded = alreadyRecorded || shouldRecordNow
            )
        }

        if (shouldRecordNow) {
            val myScore = room.scoreForSeat(seat)
            val oppSeat = 1 - seat
            val oppScore = room.scoreForSeat(oppSeat)
            val won = room.winnerSeat == seat
            val skunk = if (room.targetScore == 121) oppScore < 91 else oppScore < 46
            viewModelScope.launch {
                repository.recordCompletedMatch(
                    userId = currentUserId,
                    displayName = currentUserName,
                    opponentName = room.playerName(oppSeat),
                    matchMode = mode,
                    myScore = myScore,
                    opponentScore = oppScore,
                    won = won,
                    skunk = won && skunk,
                    highestHand = bestHand,
                    roomCode = if (mode == MatchMode.PRACTICE_BOT) "" else room.roomCode
                )
            }
        }
    }

    private fun scheduleBotIfNeeded(room: CribbageRoom) {
        botTurnJob?.cancel()
        if (room.parsedStatus == RoomStatus.FINISHED || room.parsedStatus == RoomStatus.ABANDONED) return

        val botSeat = 1
        when (room.parsedStatus) {
            RoomStatus.DISCARD -> {
                if (!room.round.guestDiscarded) {
                    botTurnJob = viewModelScope.launch {
                        delay(550L)
                        val latest = _activeMatch.value?.room ?: return@launch
                        if (latest.parsedStatus != RoomStatus.DISCARD || latest.round.guestDiscarded) return@launch
                        val discards = CribbageBot.chooseDiscards(
                            latest.round.guestHand,
                            botIsDealer = latest.round.dealerSeat == botSeat
                        )
                        CribbageEngine.applyDiscard(latest, botSeat, discards).onSuccess { next ->
                            applyIncomingRoomUpdate(next, MatchMode.PRACTICE_BOT)
                            scheduleBotIfNeeded(next)
                        }
                    }
                }
            }
            RoomStatus.PEGGING -> {
                if (room.round.activeTurnSeat == botSeat) {
                    botTurnJob = viewModelScope.launch {
                        delay(700L)
                        val latest = _activeMatch.value?.room ?: return@launch
                        if (latest.parsedStatus != RoomStatus.PEGGING || latest.round.activeTurnSeat != botSeat) {
                            return@launch
                        }
                        val card = CribbageBot.choosePeggingCard(latest, botSeat)
                        val result = if (card != null) {
                            CribbageEngine.applyPlayCard(latest, botSeat, card.code)
                        } else {
                            CribbageEngine.applyDeclareGo(latest, botSeat)
                        }
                        result.onSuccess { next ->
                            applyIncomingRoomUpdate(next, MatchMode.PRACTICE_BOT)
                            scheduleBotIfNeeded(next)
                        }
                    }
                }
            }
            else -> Unit
        }
    }

    fun cleanupActiveSession() {
        activeRoomListenerJob?.cancel()
        activeRoomListenerJob = null
        botTurnJob?.cancel()
        botTurnJob = null
        wsCollectorJob?.cancel()
        wsCollectorJob = null
        wsTransport.disconnect()
    }

    private suspend fun <T> kotlinx.coroutines.flow.FlowCollector<UiState<T>>.handleStreamError(
        error: Throwable,
        fallback: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, fallback, rootError)
        emit(UiState.Error(rootError.localizedMessage ?: fallback))
    }

    override fun onCleared() {
        super.onCleared()
        cleanupActiveSession()
    }

    private companion object {
        const val TAG = "CribbageVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val BOT_UID = "parlor_bot_seat"
        const val BOT_NAME = "Arthur (Parlor Bot)"
    }
}
