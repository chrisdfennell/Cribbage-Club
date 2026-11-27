package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.TableBar
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.TableBar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.CribbageRoom
import com.example.model.MatchRecord
import com.example.model.UserProfile
import com.example.multiplayer.TransportMode
import com.example.ui.theme.BaizeDeep
import com.example.ui.theme.BaizeFelt
import com.example.ui.theme.BaizeForest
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
import com.example.viewmodel.CribbageViewModel
import com.example.viewmodel.UiState

@Composable
fun LobbyScreen(
    viewModel: CribbageViewModel,
    onSignOut: () -> Unit
) {
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val historyState by viewModel.matchHistoryState.collectAsStateWithLifecycle()
    val openRoomsState by viewModel.openRoomsState.collectAsStateWithLifecycle()
    val myRoomsState by viewModel.myRoomsState.collectAsStateWithLifecycle()
    val transportMode by viewModel.transportMode.collectAsStateWithLifecycle()
    val wsServerUrl by viewModel.webSocketServerUrl.collectAsStateWithLifecycle()
    val wsConnectionState by viewModel.wsConnectionState.collectAsStateWithLifecycle()
    val wsProtocolLog by viewModel.wsProtocolLog.collectAsStateWithLifecycle()
    val targetScore by viewModel.targetScore.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    Scaffold(
        containerColor = BaizeDeep,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = SurfaceGlass,
                contentColor = TextOnDark
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == 0) Icons.Filled.TableBar else Icons.Outlined.TableBar,
                            contentDescription = stringResource(id = R.string.nav_tables)
                        )
                    },
                    label = { Text(stringResource(id = R.string.nav_tables)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = BrassInk,
                        selectedTextColor = BrassBright,
                        indicatorColor = BrassBright,
                        unselectedIconColor = TextSecondaryDark,
                        unselectedTextColor = TextSecondaryDark
                    ),
                    modifier = Modifier.testTag("nav_tables_tab")
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == 1) Icons.Filled.History else Icons.Outlined.History,
                            contentDescription = stringResource(id = R.string.nav_history)
                        )
                    },
                    label = { Text(stringResource(id = R.string.nav_history)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = BrassInk,
                        selectedTextColor = BrassBright,
                        indicatorColor = BrassBright,
                        unselectedIconColor = TextSecondaryDark,
                        unselectedTextColor = TextSecondaryDark
                    ),
                    modifier = Modifier.testTag("nav_history_tab")
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == 2) Icons.Filled.MenuBook else Icons.Outlined.MenuBook,
                            contentDescription = stringResource(id = R.string.nav_rules_sync)
                        )
                    },
                    label = { Text(stringResource(id = R.string.nav_rules_sync)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = BrassInk,
                        selectedTextColor = BrassBright,
                        indicatorColor = BrassBright,
                        unselectedIconColor = TextSecondaryDark,
                        unselectedTextColor = TextSecondaryDark
                    ),
                    modifier = Modifier.testTag("nav_rules_tab")
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(listOf(BaizeForest, BaizeDeep))
                )
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
            ) {
                when (selectedTab) {
                    0 -> TablesLobbyTab(
                        userName = viewModel.currentUserName,
                        profile = (profileState as? UiState.Success)?.data,
                        myRoomsState = myRoomsState,
                        openRoomsState = openRoomsState,
                        targetScore = targetScore,
                        transportMode = transportMode,
                        isBusy = isBusy,
                        onSelectTargetScore = viewModel::setTargetScore,
                        onToggleTransport = {
                            val next = if (transportMode == TransportMode.CLOUD_FIRESTORE) {
                                TransportMode.WEBSOCKET_RELAY
                            } else {
                                TransportMode.CLOUD_FIRESTORE
                            }
                            viewModel.setTransportMode(next)
                        },
                        onHostTable = viewModel::hostMultiplayerTable,
                        onJoinByCode = viewModel::joinMultiplayerTable,
                        onResumeRoom = viewModel::resumeCloudRoom,
                        onStartPractice = viewModel::startPracticeMatch
                    )
                    1 -> HistoryTab(
                        profileState = profileState,
                        historyState = historyState
                    )
                    2 -> RulesAndSyncTab(
                        userName = viewModel.currentUserName,
                        transportMode = transportMode,
                        wsServerUrl = wsServerUrl,
                        wsConnectionState = wsConnectionState,
                        wsProtocolLog = wsProtocolLog,
                        onTransportModeChange = viewModel::setTransportMode,
                        onWsServerUrlChange = viewModel::setWebSocketServerUrl,
                        onSignOut = onSignOut
                    )
                }
            }
        }
    }
}

@Composable
private fun TablesLobbyTab(
    userName: String,
    profile: UserProfile?,
    myRoomsState: UiState<List<CribbageRoom>>,
    openRoomsState: UiState<List<CribbageRoom>>,
    targetScore: Int,
    transportMode: TransportMode,
    isBusy: Boolean,
    onSelectTargetScore: (Int) -> Unit,
    onToggleTransport: () -> Unit,
    onHostTable: () -> Unit,
    onJoinByCode: (String) -> Unit,
    onResumeRoom: (CribbageRoom) -> Unit,
    onStartPractice: () -> Unit
) {
    var roomCodeInput by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Club Hero Header Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
                    .clip(RoundedCornerShape(20.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_club_hero_1795665635536),
                    contentDescription = stringResource(id = R.string.cd_club_hero),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    BaizeDeep.copy(alpha = 0.28f),
                                    BaizeDeep.copy(alpha = 0.90f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Text(
                        text = "WELCOME BACK, ${userName.uppercase()}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrassBright
                    )
                    Text(
                        text = "Cribbage Club",
                        style = MaterialTheme.typography.displaySmall,
                        color = TextOnDark
                    )
                    val wins = profile?.gamesWon ?: 0
                    val played = profile?.gamesPlayed ?: 0
                    val best = profile?.highestHandScore ?: 0
                    Text(
                        text = "$wins Wins • $played Matches • Best Hand $best/29",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondaryDark
                    )
                }
            }
        }

        // Play & Match Setup Panel
        item {
            Surface(
                color = SurfaceGlass,
                border = BorderStroke(1.dp, OutlineSubtle),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Start a Match",
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextOnDark
                        )
                        // Transport badge chip
                        Surface(
                            onClick = onToggleTransport,
                            color = BaizeFelt,
                            border = BorderStroke(1.dp, BrassBright.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("lobby_transport_chip")
                        ) {
                            Text(
                                text = transportMode.label,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = BrassBright,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Target score toggle (121 Classic vs 61 Sprint)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(121 to "121 Classic", 61 to "61 Sprint").forEach { (pts, label) ->
                            val active = targetScore == pts
                            Surface(
                                onClick = { onSelectTargetScore(pts) },
                                color = if (active) BrassBright else BaizeDeep,
                                border = BorderStroke(1.dp, if (active) BrassBright else OutlineSubtle),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .testTag("target_score_$pts")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (active) BrassInk else TextSecondaryDark
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Host Table & Solo Practice buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onHostTable,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrassBright,
                                contentColor = BrassInk
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("host_table_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = BrassInk,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Filled.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(id = R.string.host_new_table))
                            }
                        }

                        OutlinedButton(
                            onClick = onStartPractice,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.2.dp, BrassBright.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = BrassBright),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("solo_practice_button")
                        ) {
                            Icon(Icons.Filled.SmartToy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(id = R.string.practice_vs_bot))
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Join by Room Code row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = roomCodeInput,
                            onValueChange = { raw ->
                                roomCodeInput = raw.uppercase().filter { it.isLetterOrDigit() }.take(12)
                            },
                            singleLine = true,
                            leadingIcon = {
                                Icon(Icons.Filled.Key, contentDescription = null, tint = BrassBright)
                            },
                            placeholder = { Text("ROOM CODE (e.g. CRIB42)") },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BrassBright,
                                unfocusedBorderColor = OutlineSubtle,
                                focusedTextColor = TextOnDark,
                                unfocusedTextColor = TextOnDark
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("room_code_input")
                        )
                        Button(
                            onClick = { onJoinByCode(roomCodeInput) },
                            enabled = !isBusy && roomCodeInput.length >= 4,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BaizeFelt,
                                contentColor = BrassBright
                            ),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("join_room_button")
                        ) {
                            Text(stringResource(id = R.string.join_by_code))
                        }
                    }
                }
            }
        }

        // Your Active Tables
        val myRooms = (myRoomsState as? UiState.Success)?.data.orEmpty()
        if (myRooms.isNotEmpty()) {
            item {
                Text(
                    text = "Your Active Tables",
                    style = MaterialTheme.typography.titleMedium,
                    color = BrassBright
                )
            }
            items(myRooms, key = { "my_${it.roomCode}" }) { room ->
                RoomListCard(
                    room = room,
                    actionLabel = "Resume",
                    onClick = { onResumeRoom(room) }
                )
            }
        }

        // Open Waiting Tables
        item {
            Text(
                text = "Open Multiplayer Tables",
                style = MaterialTheme.typography.titleMedium,
                color = TextOnDark
            )
        }

        when (openRoomsState) {
            UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = BrassBright)
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Surface(
                        color = ErrorCoral.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = openRoomsState.message,
                            color = ErrorCoral,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
            is UiState.Success -> {
                if (openRoomsState.data.isEmpty()) {
                    item {
                        Surface(
                            color = SurfaceGlass.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, OutlineSubtle.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Casino,
                                    contentDescription = null,
                                    tint = BrassBright.copy(alpha = 0.8f),
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "No open tables right now",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextOnDark
                                )
                                Text(
                                    text = "Tap Host Table to share a room code with a friend, or launch Solo Practice to peg immediately.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondaryDark
                                )
                            }
                        }
                    }
                } else {
                    items(openRoomsState.data, key = { "open_${it.roomCode}" }) { room ->
                        RoomListCard(
                            room = room,
                            actionLabel = "Join",
                            onClick = { onJoinByCode(room.roomCode) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RoomListCard(
    room: CribbageRoom,
    actionLabel: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = SurfaceGlassElevated,
        border = BorderStroke(1.dp, OutlineSubtle),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("room_card_${room.roomCode}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = room.roomCode,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = BrassBright
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${room.status} • TO ${room.targetScore}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = TextSecondaryDark
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                val playersText = if (room.guestName.isNotBlank()) {
                    "${room.hostName} (${room.hostScore}) vs ${room.guestName} (${room.guestScore})"
                } else {
                    "Hosted by ${room.hostName}"
                }
                Text(
                    text = playersText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextOnDark
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = BrassBright,
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = BrassInk
                    )
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = BrassInk,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryTab(
    profileState: UiState<UserProfile?>,
    historyState: UiState<List<MatchRecord>>
) {
    val profile = (profileState as? UiState.Success)?.data

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Club Ledger",
                style = MaterialTheme.typography.headlineMedium,
                color = TextOnDark
            )
        }

        // Career Stats Summary Grid
        item {
            val played = profile?.gamesPlayed ?: 0
            val won = profile?.gamesWon ?: 0
            val winPct = if (played > 0) "${(won * 100) / played}%" else "—"
            val bestHand = profile?.highestHandScore ?: 0
            val skunks = profile?.skunksGiven ?: 0

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatTile("Win Rate", winPct, "$won / $played", Modifier.weight(1f))
                StatTile("Best Hand", "$bestHand", "of 29 max", Modifier.weight(1f))
                StatTile("Skunks", "$skunks", "given", Modifier.weight(1f))
            }
        }

        item {
            Text(
                text = "Completed Matches",
                style = MaterialTheme.typography.titleMedium,
                color = BrassBright
            )
        }

        when (historyState) {
            UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = BrassBright)
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Text(
                        text = historyState.message,
                        color = ErrorCoral,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            is UiState.Success -> {
                if (historyState.data.isEmpty()) {
                    item {
                        Surface(
                            color = SurfaceGlass,
                            border = BorderStroke(1.dp, OutlineSubtle),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.EmojiEvents,
                                    contentDescription = null,
                                    tint = BrassBright,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "No completed matches yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextOnDark
                                )
                                Text(
                                    text = "Finish a multiplayer or solo match to record your peg scores and highest hands here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondaryDark
                                )
                            }
                        }
                    }
                } else {
                    items(historyState.data, key = { it.id.ifBlank { "${it.opponentName}_${it.myScore}" } }) { rec ->
                        Surface(
                            color = SurfaceGlassElevated,
                            border = BorderStroke(
                                1.dp,
                                if (rec.won) SuccessMint.copy(alpha = 0.45f) else OutlineSubtle
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "vs. ${rec.opponentName}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextOnDark
                                    )
                                    val tag = when (rec.matchMode) {
                                        "MULTIPLAYER_CLOUD" -> "Cloud Table ${rec.roomCode}"
                                        "MULTIPLAYER_WS" -> "WebSocket ${rec.roomCode}"
                                        else -> "Solo Practice"
                                    }
                                    Text(
                                        text = "$tag • Best hand: ${rec.highestHand}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondaryDark
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${rec.myScore} – ${rec.opponentScore}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = if (rec.won) SuccessMint else CrimsonPeg
                                    )
                                    Text(
                                        text = when {
                                            rec.won && rec.skunk -> "SKUNK WIN"
                                            rec.won -> "VICTORY"
                                            else -> "DEFEAT"
                                        },
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (rec.won) BrassBright else TextSecondaryDark
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = SurfaceGlass,
        border = BorderStroke(1.dp, OutlineSubtle),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondaryDark
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = BrassBright
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondaryDark
            )
        }
    }
}
