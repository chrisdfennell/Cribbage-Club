package com.example.data

import android.content.Context
import com.example.R
import com.example.game.CribbageEngine
import com.example.model.CribbageRoom
import com.example.model.MatchMode
import com.example.model.MatchRecord
import com.example.model.RoomStatus
import com.example.model.UserProfile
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

/**
 * Firestore repository for Cribbage Club profiles, match history, and real-time multiplayer rooms.
 * Always connects to the provisioned named database via R.string.firestore_database_id.
 */
class CribbageRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    // --- USER PROFILE & MATCH HISTORY ---

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user profile observation." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun ensureProfile(userId: String, displayName: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user profile creation." }
            val ref = db.collection("users").document(uid)
            val snap = ref.get().await()
            if (!snap.exists()) {
                val safeName = displayName.trim().take(40).ifBlank { "Club Member" }
                val initial = UserProfile(userId = uid, displayName = safeName)
                ref.set(initial.toCreateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeMatchHistory(userId: String): Flow<List<MatchRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user history observation." }
        val path = "users/$uid/matchHistory"
        emitAll(
            db.collection("users").document(uid).collection("matchHistory")
                .snapshots()
                .map { querySnapshot ->
                    querySnapshot.toObjects(
                        MatchRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun recordCompletedMatch(
        userId: String,
        displayName: String,
        opponentName: String,
        matchMode: MatchMode,
        myScore: Int,
        opponentScore: Int,
        won: Boolean,
        skunk: Boolean,
        highestHand: Int,
        roomCode: String
    ): Result<Unit> {
        val historyPath = "users/$userId/matchHistory"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user match recording." }

            val clampedMyScore = myScore.coerceIn(0, 121)
            val clampedOppScore = opponentScore.coerceIn(0, 121)
            val clampedHighest = highestHand.coerceIn(0, 29)
            val cleanOppName = opponentName.trim().take(40).ifBlank { "Opponent" }
            val cleanRoomCode = roomCode.trim().uppercase().take(12)

            val historyRef = db.collection("users").document(uid)
                .collection("matchHistory").document()
            val record = MatchRecord(
                opponentName = cleanOppName,
                matchMode = matchMode.name,
                myScore = clampedMyScore,
                opponentScore = clampedOppScore,
                won = won,
                skunk = skunk,
                highestHand = clampedHighest,
                roomCode = cleanRoomCode
            )
            historyRef.set(record.toCreateMap()).await()

            // Update cumulative user profile stats atomically via transaction
            val profileRef = db.collection("users").document(uid)
            db.runTransaction { tx ->
                val snap = tx.get(profileRef)
                if (!snap.exists()) {
                    val safeName = displayName.trim().take(40).ifBlank { "Club Member" }
                    val created = UserProfile(
                        userId = uid,
                        displayName = safeName,
                        gamesPlayed = 1,
                        gamesWon = if (won) 1 else 0,
                        skunksGiven = if (won && skunk) 1 else 0,
                        highestHandScore = clampedHighest,
                        totalPointsPegged = clampedMyScore
                    )
                    tx.set(profileRef, created.toCreateMap())
                } else {
                    val prevPlayed = (snap.getLong("gamesPlayed") ?: 0L).toInt()
                    val prevWon = (snap.getLong("gamesWon") ?: 0L).toInt()
                    val prevSkunks = (snap.getLong("skunksGiven") ?: 0L).toInt()
                    val prevBest = (snap.getLong("highestHandScore") ?: 0L).toInt()
                    val prevPts = (snap.getLong("totalPointsPegged") ?: 0L).toInt()

                    tx.update(
                        profileRef,
                        mapOf(
                            "gamesPlayed" to (prevPlayed + 1).coerceAtMost(1_000_000),
                            "gamesWon" to (prevWon + if (won) 1 else 0).coerceAtMost(prevPlayed + 1),
                            "skunksGiven" to (prevSkunks + if (won && skunk) 1 else 0)
                                .coerceAtMost(prevWon + if (won) 1 else 0),
                            "highestHandScore" to maxOf(prevBest, clampedHighest).coerceIn(0, 29),
                            "totalPointsPegged" to (prevPts + clampedMyScore).coerceAtMost(100_000_000),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, historyPath)
            Result.failure(e)
        }
    }

    // --- MULTIPLAYER ROOMS (FIRESTORE REALTIME SYNC) ---

    /**
     * Scoped query aligned with firestore.rules: `existing().status == 'WAITING'`.
     */
    fun observeOpenWaitingRooms(): Flow<List<CribbageRoom>> = flow {
        val uid = requireUserId()
        val path = "rooms"
        emitAll(
            db.collection("rooms")
                .whereEqualTo("status", RoomStatus.WAITING.name)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CribbageRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    /**
     * Scoped query aligned with firestore.rules: `request.auth.uid in existing().memberUids`.
     */
    fun observeMyRooms(userId: String): Flow<List<CribbageRoom>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user rooms observation." }
        val path = "rooms"
        emitAll(
            db.collection("rooms")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CribbageRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .filter { it.parsedStatus != RoomStatus.ABANDONED }
                        .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeRoom(roomCode: String): Flow<CribbageRoom?> = flow {
        val uid = requireUserId()
        val cleanCode = roomCode.trim().uppercase()
        require(ROOM_CODE_REGEX.matches(cleanCode)) { "Room code must be 4-12 letters or digits." }
        val path = "rooms/$cleanCode"
        emitAll(
            db.collection("rooms").document(cleanCode)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            CribbageRoom::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun createRoom(
        hostUid: String,
        hostName: String,
        targetScore: Int
    ): Result<CribbageRoom> {
        val roomCode = CribbageEngine.generateRoomCode()
        val path = "rooms/$roomCode"
        return try {
            val uid = requireUserId()
            check(uid == hostUid) { "Signed-in user mismatch." }
            val safeName = hostName.trim().take(40).ifBlank { "Host" }
            val validTarget = if (targetScore == 61) 61 else 121

            val newRoom = CribbageRoom(
                id = roomCode,
                roomCode = roomCode,
                hostUid = uid,
                hostName = safeName,
                guestUid = "",
                guestName = "",
                memberUids = listOf(uid),
                status = RoomStatus.WAITING.name,
                targetScore = validTarget,
                lastActionSummary = "$safeName opened table $roomCode. Waiting for opponent..."
            )
            db.collection("rooms").document(roomCode).set(newRoom.toCreateMap()).await()
            Result.success(newRoom)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically joins a WAITING room via Firestore Transaction and deals Hand #1!
     */
    suspend fun joinRoom(
        roomCode: String,
        guestUid: String,
        guestName: String
    ): Result<CribbageRoom> {
        val cleanCode = roomCode.trim().uppercase()
        if (!ROOM_CODE_REGEX.matches(cleanCode)) {
            return Result.failure(IllegalArgumentException("Enter a valid 4-12 character room code."))
        }
        val path = "rooms/$cleanCode"
        return try {
            val uid = requireUserId()
            check(uid == guestUid) { "Signed-in user mismatch." }
            val safeGuestName = guestName.trim().take(40).ifBlank { "Challenger" }
            val docRef = db.collection("rooms").document(cleanCode)

            val joinedRoom = db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) {
                    throw IllegalStateException("Table $cleanCode was not found.")
                }
                val current = snap.toObject(
                    CribbageRoom::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: throw IllegalStateException("Unable to read table $cleanCode.")

                // If user is already in this room, allow re-entering seamlessly!
                if (uid in current.memberUids) {
                    return@runTransaction current
                }

                if (current.parsedStatus != RoomStatus.WAITING || current.guestUid.isNotEmpty()) {
                    throw IllegalStateException("Table $cleanCode is already full.")
                }

                val seated = current.copy(
                    guestUid = uid,
                    guestName = safeGuestName,
                    memberUids = listOf(current.hostUid, uid)
                )
                val dealt = CribbageEngine.dealRound(
                    room = seated,
                    roundNumber = 1,
                    dealerSeat = 0,
                    summary = "$safeGuestName joined! Discard 2 cards to ${seated.hostName}'s Crib.",
                    incrementVersion = true
                )

                tx.update(
                    docRef,
                    mapOf(
                        "guestUid" to dealt.guestUid,
                        "guestName" to dealt.guestName,
                        "memberUids" to dealt.memberUids,
                        "status" to dealt.status,
                        "round" to dealt.round.toMap(),
                        "lastActionSummary" to dealt.lastActionSummary,
                        "stateVersion" to dealt.stateVersion,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                dealt
            }.await()

            Result.success(joinedRoom)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically applies a Cribbage move inside a Firestore Transaction to prevent concurrent turn races.
     */
    suspend fun submitMoveTransaction(
        roomCode: String,
        transform: (CribbageRoom) -> Result<CribbageRoom>
    ): Result<CribbageRoom> {
        val cleanCode = roomCode.trim().uppercase()
        val path = "rooms/$cleanCode"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("rooms").document(cleanCode)
            val nextRoom = db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val current = snap.toObject(
                    CribbageRoom::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: throw IllegalStateException("Table no longer exists.")

                if (uid !in current.memberUids) {
                    throw IllegalStateException("You are not a seated player at this table.")
                }
                val result = transform(current)
                val updated = result.getOrElse { throw it }
                tx.update(docRef, updated.toMoveUpdateMap())
                updated
            }.await()
            Result.success(nextRoom)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun abandonOrCancelRoom(roomCode: String, actorName: String): Result<Unit> {
        val cleanCode = roomCode.trim().uppercase()
        val path = "rooms/$cleanCode"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("rooms").document(cleanCode)
            val snap = docRef.get().await()
            if (!snap.exists()) return Result.success(Unit)
            val room = snap.toObject(
                CribbageRoom::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.success(Unit)

            if (room.parsedStatus == RoomStatus.WAITING && room.hostUid == uid) {
                docRef.delete().await()
            } else if (room.parsedStatus !in listOf(RoomStatus.FINISHED, RoomStatus.ABANDONED) &&
                uid in room.memberUids
            ) {
                docRef.update(
                    mapOf(
                        "status" to RoomStatus.ABANDONED.name,
                        "lastActionSummary" to "${actorName.take(40)} left the table.",
                        "stateVersion" to (room.stateVersion + 1),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        op: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    private companion object {
        val ROOM_CODE_REGEX = Regex("^[A-Z0-9]{4,12}$")
    }
}
