package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.game.Card
import com.example.game.CribbageEngine
import com.example.game.HandScoreBreakdown
import com.example.model.CribbageRoom
import com.example.model.MatchMode
import com.example.model.RoomStatus
import com.example.model.ShowBreakdownState
import com.example.multiplayer.TransportConnectionState
import com.example.ui.components.CardBackView
import com.example.ui.components.CribbageBoardCanvas
import com.example.ui.components.PlayingCardView
import com.example.ui.theme.BaizeDeep
import com.example.ui.theme.BaizeFelt
import com.example.ui.theme.BaizeForest
import com.example.ui.theme.BrassAntique
import com.example.ui.theme.BrassBright
import com.example.ui.theme.BrassInk
import com.example.ui.theme.CrimsonPeg
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SuccessMint
import com.example.ui.theme.SurfaceGlass
import com.example.ui.theme.SurfaceGlassElevated
import com.example.ui.theme.TextOnDark
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.theme.WalnutDark
import com.example.ui.theme.WarningAmber
import com.example.viewmodel.ActiveMatchUiState
import com.example.viewmodel.CribbageViewModel
import kotlinx.coroutines.launch

@Composable
fun GameTableScreen(
    matchState: ActiveMatchUiState,
    viewModel: CribbageViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val wsConnectionState by viewModel.wsConnectionState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showLeaveDialog by remember { mutableStateOf(false) }

    val room = matchState.room

    BackHandler {
        if (room == null || room.parsedStatus in listOf(RoomStatus.FINISHED, RoomStatus.ABANDONED)) {
            viewModel.exitActiveTableLocally()
        } else {
            showLeaveDialog = true
        }
    }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    if (showLeaveDialog) {
        val isWaiting = room?.parsedStatus == RoomStatus.WAITING
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            containerColor = SurfaceGlassElevated,
            titleContentColor = TextOnDark,
            textContentColor = TextSecondaryDark,
            title = {
                Text(if (isWaiting) "Cancel Open Table?" else "Leave Cribbage Table?")
            },
            text = {
                Text(
                    if (matchState.mode == MatchMode.PRACTICE_BOT) {
                        "Your current solo match progress will be discarded."
                    } else if (isWaiting) {
                        "You can close this waiting table or step back to the lobby while keeping it open."
                    } else {
                        "You can step back to the lobby and resume later, or forfeit and close the match."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveDialog = false
                        viewModel.leaveOrAbandonTable(abandonMatch = true)
                    }
                ) {
                    Text(
                        text = if (isWaiting) "Close Table" else "Forfeit & Leave",
                        color = ErrorCoral
                    )
                }
            },
            dismissButton = {
                Row {
                    if (matchState.mode == MatchMode.MULTIPLAYER_CLOUD) {
                        TextButton(
                            onClick = {
                                showLeaveDialog = false
                                viewModel.exitActiveTableLocally()
                            }
                        ) {
                            Text("Lobby (Keep Open)", color = BrassBright)
                        }
                    }
                    TextButton(onClick = { showLeaveDialog = false }) {
                        Text("Stay", color = TextOnDark)
                    }
                }
            }
        )
    }

    Scaffold(
        containerColor = BaizeDeep,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(BaizeFelt, BaizeForest, BaizeDeep),
                        radius = 1200f
                    )
                )
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (room == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = BrassBright)
                }
                return@Box
            }

            val mySeat = matchState.mySeat
            val oppSeat = 1 - mySeat
            val myName = room.playerName(mySeat)
            val oppName = if (room.guestUid.isBlank() && mySeat == 0) "Waiting..." else room.playerName(oppSeat)

            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // 1. Top Table Header Bar
                TableTopBar(
                    room = room,
                    mode = matchState.mode,
                    wsConnectionState = wsConnectionState,
                    onBackClick = {
                        if (room.parsedStatus in listOf(RoomStatus.FINISHED, RoomStatus.ABANDONED)) {
                            viewModel.exitActiveTableLocally()
                        } else {
                            showLeaveDialog = true
                        }
                    },
                    onCopyCode = {
                        copyTextToClipboard(context, room.roomCode)
                        scope.launch { snackbarHostState.showSnackbar("Copied room code ${room.roomCode}") }
                    }
                )

                // 2. Interactive Wooden Cribbage Pegboard
                CribbageBoardCanvas(
                    myName = myName,
                    opponentName = oppName,
                    myScore = room.scoreForSeat(mySeat),
                    myBackPeg = room.backPegForSeat(mySeat),
                    opponentScore = room.scoreForSeat(oppSeat),
                    opponentBackPeg = room.backPegForSeat(oppSeat),
                    myIsDealer = room.round.dealerSeat == mySeat,
                    targetScore = room.targetScore
                )

                Spacer(modifier = Modifier.height(6.dp))

                // 3. Center Felt Arena (scrollable when Show breakdown or Victory is displayed)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when (room.parsedStatus) {
                        RoomStatus.WAITING -> WaitingRoomPanel(
                            room = room,
                            mode = matchState.mode,
                            wsConnectionState = wsConnectionState,
                            onCopyCode = {
                                copyTextToClipboard(context, room.roomCode)
                                scope.launch { snackbarHostState.showSnackbar("Copied room code ${room.roomCode}") }
                            },
                            onCancelTable = { viewModel.leaveOrAbandonTable(abandonMatch = true) }
                        )

                        RoomStatus.FINISHED, RoomStatus.ABANDONED -> MatchFinishedPanel(
                            room = room,
                            mySeat = mySeat,
                            highestHand = matchState.highestHandThisMatch,
                            onReturnToLobby = { viewModel.exitActiveTableLocally() }
                        )

                        RoomStatus.SHOW -> ShowBreakdownPanel(
                            room = room,
                            mySeat = mySeat,
                            isSubmitting = matchState.isSubmittingMove,
                            onAcknowledgeShow = { viewModel.acknowledgeShowAndDealNext() }
                        )

                        RoomStatus.DISCARD, RoomStatus.PEGGING -> ActiveFeltArena(
                            room = room,
                            mySeat = mySeat,
                            oppSeat = oppSeat
                        )
                    }
                }

                // 4. Bottom Player Hand & Action Dock (visible during DISCARD and PEGGING)
                if (room.parsedStatus == RoomStatus.DISCARD || room.parsedStatus == RoomStatus.PEGGING) {
                    PlayerHandDock(
                        room = room,
                        matchState = matchState,
                        onToggleDiscard = viewModel::toggleDiscardSelection,
                        onConfirmDiscard = viewModel::confirmDiscardToCrib,
                        onPlayCard = viewModel::playPeggingCard,
                        onDeclareGo = viewModel::declareGo
                    )
                }
            }
        }
    }
}

@Composable
private fun TableTopBar(
    room: CribbageRoom,
    mode: MatchMode,
    wsConnectionState: TransportConnectionState,
    onBackClick: () -> Unit,
    onCopyCode: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(
            onClick = onBackClick,
            modifier = Modifier
                .size(48.dp)
                .testTag("table_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(id = R.string.leave_table),
                tint = TextOnDark
            )
        }

        // Room code + live sync indicator
        Surface(
            onClick = { if (mode != MatchMode.PRACTICE_BOT) onCopyCode() },
            color = SurfaceGlass,
            border = BorderStroke(1.dp, OutlineSubtle),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.testTag("table_room_code_chip")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val dotColor = when (mode) {
                    MatchMode.PRACTICE_BOT -> BrassBright
                    MatchMode.MULTIPLAYER_CLOUD -> SuccessMint
                    MatchMode.MULTIPLAYER_WS -> when (wsConnectionState) {
                        is TransportConnectionState.Connected -> SuccessMint
                        is TransportConnectionState.Error -> ErrorCoral
                        else -> WarningAmber
                    }
                }
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (mode == MatchMode.PRACTICE_BOT) "SOLO TABLE" else "ROOM ${room.roomCode}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = BrassBright
                )
                if (mode != MatchMode.PRACTICE_BOT) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = stringResource(id = R.string.copy_room_code),
                        tint = TextSecondaryDark,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }

        // Phase pill
        Surface(
            color = WalnutDark,
            border = BorderStroke(1.dp, BrassAntique.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = "H${room.round.roundNumber} • ${room.status}",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = BrassBright,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun ActiveFeltArena(
    room: CribbageRoom,
    mySeat: Int,
    oppSeat: Int
) {
    val oppHandCount = room.round.handForSeat(oppSeat).size
    val starter = Card.parse(room.round.starterCard)
    val peggingCards = Card.parseList(room.round.peggingPile)
    val dealerName = room.playerName(room.round.dealerSeat)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Opponent hand strip
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 2.dp)
        ) {
            val oppTurn = room.parsedStatus == RoomStatus.PEGGING && room.round.activeTurnSeat == oppSeat
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = room.playerName(oppSeat),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (oppTurn) BrassBright else TextSecondaryDark
                )
                if (oppTurn) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "• THINKING",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrassBright
                    )
                } else if (room.round.hasSaidGo(oppSeat)) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "• SAID GO",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = WarningAmber
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy((-14).dp)) {
                repeat(oppHandCount.coerceAtLeast(0)) {
                    CardBackView(width = 42.dp, height = 62.dp)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Center Felt Row: Deck / Starter Cut + Pegging Count + Crib Stack
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            // Starter Cut Card on Deck
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (starter != null) {
                    PlayingCardView(
                        card = starter,
                        width = 56.dp,
                        height = 82.dp,
                        highlighted = true
                    )
                } else {
                    CardBackView(width = 56.dp, height = 82.dp, label = "CUT")
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (starter != null) "Starter" else "Deck",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondaryDark
                )
            }

            // Pegging Count Medallion
            Surface(
                color = SurfaceGlass.copy(alpha = 0.92f),
                border = BorderStroke(
                    width = 1.5.dp,
                    color = if (room.round.peggingCount == 15 || room.round.peggingCount == 31) {
                        BrassBright
                    } else {
                        OutlineSubtle
                    }
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (room.parsedStatus == RoomStatus.DISCARD) "DISCARD" else "COUNT",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = TextSecondaryDark
                    )
                    Text(
                        text = if (room.parsedStatus == RoomStatus.DISCARD) {
                            "${room.round.cribCards.size}/4"
                        } else {
                            "${room.round.peggingCount}"
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 30.sp,
                        color = BrassBright
                    )
                    Text(
                        text = if (room.parsedStatus == RoomStatus.DISCARD) "in crib" else "of 31",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondaryDark
                    )
                }
            }

            // Crib Stack
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val cribCount = room.round.cribCards.size
                if (cribCount > 0) {
                    CardBackView(width = 56.dp, height = 82.dp, label = "$cribCount CRIB")
                } else {
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(82.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .border(1.dp, OutlineSubtle, RoundedCornerShape(9.dp))
                            .background(BaizeDeep.copy(alpha = 0.4f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "CRIB",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = TextSecondaryDark
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (room.round.dealerSeat == mySeat) "Your Crib" else "${dealerName.take(8)}'s",
                    style = MaterialTheme.typography.labelSmall,
                    color = BrassBright
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Pegging Played Cards Fanned Pile
        if (room.parsedStatus == RoomStatus.PEGGING) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp),
                contentAlignment = Alignment.Center
            ) {
                if (peggingCards.isEmpty()) {
                    Text(
                        text = "Lead a card to begin the count to 31",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondaryDark
                    )
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy((-14).dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        peggingCards.forEachIndexed { idx, card ->
                            PlayingCardView(
                                card = card,
                                width = 54.dp,
                                height = 80.dp,
                                highlighted = idx == peggingCards.lastIndex
                            )
                        }
                    }
                }
            }
        }

        // Latest Action / Callout Strip
        if (room.lastActionSummary.isNotBlank()) {
            Surface(
                color = WalnutDark.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, BrassAntique.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            ) {
                Text(
                    text = room.lastActionSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextOnDark,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerHandDock(
    room: CribbageRoom,
    matchState: ActiveMatchUiState,
    onToggleDiscard: (String) -> Unit,
    onConfirmDiscard: () -> Unit,
    onPlayCard: (String) -> Unit,
    onDeclareGo: () -> Unit
) {
    val seat = matchState.mySeat
    val myCards = Card.parseList(room.round.handForSeat(seat))
    val isDiscard = room.parsedStatus == RoomStatus.DISCARD
    val alreadyDiscarded = room.round.hasDiscarded(seat)
    val isMyPegTurn = room.parsedStatus == RoomStatus.PEGGING && room.round.activeTurnSeat == seat
    val legalCodes = if (isMyPegTurn) {
        CribbageEngine.legalPeggingCards(room.round.handForSeat(seat), room.round.peggingCount)
            .map { it.code }.toSet()
    } else {
        emptySet()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Turn Prompt + Action Button Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val prompt = when {
                isDiscard && !alreadyDiscarded ->
                    "Select 2 cards for ${if (room.round.dealerSeat == seat) "your" else "opponent's"} Crib"
                isDiscard && alreadyDiscarded ->
                    "Waiting for opponent to discard..."
                isMyPegTurn && legalCodes.isEmpty() ->
                    "No card fits under 31 — declare Go!"
                isMyPegTurn ->
                    "Your turn — tap a card to peg"
                else ->
                    "Waiting for ${room.playerName(1 - seat)}..."
            }
            Text(
                text = prompt,
                style = MaterialTheme.typography.titleSmall,
                color = if ((isDiscard && !alreadyDiscarded) || isMyPegTurn) BrassBright else TextSecondaryDark,
                modifier = Modifier.weight(1f)
            )

            if (isDiscard && !alreadyDiscarded) {
                Button(
                    onClick = onConfirmDiscard,
                    enabled = matchState.selectedDiscardCodes.size == 2 && !matchState.isSubmittingMove,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrassBright,
                        contentColor = BrassInk
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("confirm_discard_button")
                ) {
                    Text(
                        text = "${stringResource(id = R.string.send_to_crib)} (${matchState.selectedDiscardCodes.size}/2)",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            } else if (isMyPegTurn && legalCodes.isEmpty()) {
                Button(
                    onClick = onDeclareGo,
                    enabled = !matchState.isSubmittingMove,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonPeg,
                        contentColor = TextOnDark
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("declare_go_button")
                ) {
                    Text(stringResource(id = R.string.say_go))
                }
            }
        }

        // Interactive Card Fan
        val cardWidth = if (myCards.size >= 6) 56.dp else 66.dp
        val cardHeight = if (myCards.size >= 6) 84.dp else 96.dp
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(if (myCards.size >= 6) (-4).dp else 6.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 4.dp)
        ) {
            myCards.forEach { card ->
                val isSelected = isDiscard && card.code in matchState.selectedDiscardCodes
                val canTap = when {
                    matchState.isSubmittingMove -> false
                    isDiscard -> !alreadyDiscarded
                    isMyPegTurn -> card.code in legalCodes
                    else -> false
                }
                PlayingCardView(
                    card = card,
                    width = cardWidth,
                    height = cardHeight,
                    selected = isSelected,
                    highlighted = isMyPegTurn && card.code in legalCodes,
                    enabled = canTap || (!isMyPegTurn && !isDiscard),
                    onClick = if (canTap) {
                        {
                            if (isDiscard) onToggleDiscard(card.code) else onPlayCard(card.code)
                        }
                    } else null
                )
            }
        }
    }
}

@Composable
private fun WaitingRoomPanel(
    room: CribbageRoom,
    mode: MatchMode,
    wsConnectionState: TransportConnectionState,
    onCopyCode: () -> Unit,
    onCancelTable: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Surface(
            color = SurfaceGlass,
            border = BorderStroke(1.5.dp, BrassAntique.copy(alpha = 0.7f)),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "SHARE TABLE CODE",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = BrassBright
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = room.roomCode,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 36.sp,
                    letterSpacing = 4.sp,
                    color = TextOnDark
                )
                Spacer(modifier = Modifier.height(10.dp))

                val statusText = when {
                    mode == MatchMode.MULTIPLAYER_WS && wsConnectionState is TransportConnectionState.Error ->
                        wsConnectionState.message
                    mode == MatchMode.MULTIPLAYER_WS && wsConnectionState is TransportConnectionState.Reconnecting ->
                        "Reconnecting to WebSocket server (attempt ${wsConnectionState.attempt})..."
                    else ->
                        "Waiting for your opponent to join table ${room.roomCode}..."
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = BrassBright,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondaryDark,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onCopyCode,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrassBright,
                            contentColor = BrassInk
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("waiting_copy_code_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(id = R.string.copy_room_code))
                    }
                    OutlinedButton(
                        onClick = onCancelTable,
                        border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorCoral),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("waiting_cancel_button")
                    ) {
                        Text("Cancel Table")
                    }
                }
            }
        }
    }
}

@Composable
private fun ShowBreakdownPanel(
    room: CribbageRoom,
    mySeat: Int,
    isSubmitting: Boolean,
    onAcknowledgeShow: () -> Unit
) {
    val breakdown = remember(room.stateVersion, room.round) { ShowBreakdownState.compute(room) }
    val iAcked = room.round.hasAckShow(mySeat)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (breakdown != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Hand #${room.round.roundNumber} Show",
                    style = MaterialTheme.typography.headlineSmall,
                    color = BrassBright
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Cut: ",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondaryDark
                    )
                    Text(
                        text = breakdown.starter.display,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (breakdown.starter.suit.isRed) CrimsonPeg else TextOnDark
                    )
                }
            }

            ShowHandCard(
                title = "1st • ${room.playerName(breakdown.nonDealerSeat)} (Non-Dealer)",
                cards = breakdown.nonDealerCards,
                starter = breakdown.starter,
                score = breakdown.nonDealerScore
            )
            ShowHandCard(
                title = "2nd • ${room.playerName(breakdown.dealerSeat)} (Dealer Hand)",
                cards = breakdown.dealerCards,
                starter = breakdown.starter,
                score = breakdown.dealerScore
            )
            ShowHandCard(
                title = "3rd • ${room.playerName(breakdown.dealerSeat)}'s Crib",
                cards = breakdown.cribCards,
                starter = breakdown.starter,
                score = breakdown.cribScore
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Button(
            onClick = onAcknowledgeShow,
            enabled = !iAcked && !isSubmitting,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = BrassBright,
                contentColor = BrassInk
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .navigationBarsPadding()
                .testTag("ack_show_next_hand_button")
        ) {
            Text(
                text = if (iAcked) {
                    "Waiting for opponent to confirm..."
                } else {
                    stringResource(id = R.string.next_hand)
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ShowHandCard(
    title: String,
    cards: List<Card>,
    starter: Card,
    score: HandScoreBreakdown
) {
    Surface(
        color = SurfaceGlass,
        border = BorderStroke(1.dp, OutlineSubtle),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextOnDark
                )
                Text(
                    text = "+${score.totalPoints} pts",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = BrassBright
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                cards.forEach { card ->
                    PlayingCardView(card = card, width = 46.dp, height = 66.dp)
                }
                Text("+", color = BrassBright, fontWeight = FontWeight.Bold)
                PlayingCardView(card = starter, width = 46.dp, height = 66.dp, highlighted = true)
            }
            if (score.details.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.4f))
                Spacer(modifier = Modifier.height(6.dp))
                score.details.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${item.category} (${item.description})",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondaryDark,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "+${item.points}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = SuccessMint
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Nineteen (0 points)",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondaryDark
                )
            }
        }
    }
}

@Composable
private fun MatchFinishedPanel(
    room: CribbageRoom,
    mySeat: Int,
    highestHand: Int,
    onReturnToLobby: () -> Unit
) {
    val abandoned = room.parsedStatus == RoomStatus.ABANDONED
    val iWon = !abandoned && room.winnerSeat == mySeat
    val myScore = room.scoreForSeat(mySeat)
    val oppScore = room.scoreForSeat(1 - mySeat)
    val isDoubleSkunk = iWon && room.targetScore == 121 && oppScore < 61
    val isSkunk = iWon && !isDoubleSkunk && ((room.targetScore == 121 && oppScore < 91) || (room.targetScore == 61 && oppScore < 46))

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Surface(
            color = SurfaceGlass,
            border = BorderStroke(2.dp, if (iWon) BrassBright else OutlineSubtle),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = if (abandoned) Icons.Filled.Flag else Icons.Filled.EmojiEvents,
                    contentDescription = null,
                    tint = if (iWon) BrassBright else TextSecondaryDark,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = when {
                        abandoned -> "Table Closed"
                        iWon -> "Victory at the Board!"
                        else -> "${room.playerName(room.winnerSeat)} Wins"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextOnDark,
                    textAlign = TextAlign.Center
                )

                if (isDoubleSkunk || isSkunk) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = CrimsonPeg,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = if (isDoubleSkunk) "DOUBLE SKUNK!" else "SKUNK!",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = TextOnDark,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "$myScore – $oppScore",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 32.sp,
                    color = BrassBright
                )
                Text(
                    text = room.lastActionSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondaryDark,
                    textAlign = TextAlign.Center
                )
                if (highestHand > 0) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Your Highest Hand: $highestHand pts",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = SuccessMint
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onReturnToLobby,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrassBright,
                        contentColor = BrassInk
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("return_to_lobby_button")
                ) {
                    Text(
                        text = "Return to Club Lobby",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private fun copyTextToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText("Cribbage Room Code", text))
}
