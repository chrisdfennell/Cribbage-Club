package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.multiplayer.ProtocolLogEntry
import com.example.multiplayer.TransportConnectionState
import com.example.multiplayer.TransportMode
import com.example.ui.components.CribbageBoardCanvas
import com.example.ui.theme.BaizeDeep
import com.example.ui.theme.BaizeFelt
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
import com.example.ui.theme.WarningAmber

@Composable
fun RulesAndSyncTab(
    userName: String,
    transportMode: TransportMode,
    wsServerUrl: String,
    wsConnectionState: TransportConnectionState,
    wsProtocolLog: List<ProtocolLogEntry>,
    onTransportModeChange: (TransportMode) -> Unit,
    onWsServerUrlChange: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var demoMyFront by remember { mutableIntStateOf(18) }
    var demoMyBack by remember { mutableIntStateOf(12) }
    var demoOppFront by remember { mutableIntStateOf(14) }
    var demoOppBack by remember { mutableIntStateOf(10) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Section 0: Interactive 121-Hole Walnut Pegboard Showcase
        item {
            Surface(
                color = SurfaceGlass,
                border = BorderStroke(1.dp, OutlineSubtle),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Interactive 121-Hole Pegboard",
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextOnDark
                        )
                        OutlinedButton(
                            onClick = {
                                demoMyFront = 0
                                demoMyBack = 0
                                demoOppFront = 0
                                demoOppBack = 0
                            },
                            border = BorderStroke(1.dp, OutlineSubtle),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondaryDark),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("pegboard_demo_reset")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset", fontSize = 12.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap any score button to watch the trailing peg lift and leapfrog over the front peg. Tap the walnut board to toggle the Peg Ledger.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondaryDark
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    CribbageBoardCanvas(
                        myName = userName.take(12),
                        opponentName = "Opponent",
                        myScore = demoMyFront,
                        myBackPeg = demoMyBack,
                        opponentScore = demoOppFront,
                        opponentBackPeg = demoOppBack,
                        myIsDealer = true,
                        targetScore = 121,
                        initiallyExpanded = true
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(2, 6, 15).forEach { pts ->
                            Button(
                                onClick = {
                                    if (demoMyFront < 121) {
                                        demoMyBack = demoMyFront
                                        demoMyFront = (demoMyFront + pts).coerceAtMost(121)
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BrassBright,
                                    contentColor = BrassInk
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("demo_peg_you_$pts")
                            ) {
                                Text("You +$pts", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                        Button(
                            onClick = {
                                if (demoOppFront < 121) {
                                    demoOppBack = demoOppFront
                                    demoOppFront = (demoOppFront + 8).coerceAtMost(121)
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CrimsonPeg,
                                contentColor = TextOnDark
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("demo_peg_opp_8")
                        ) {
                            Text("Opp +8", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Section 1: Real-Time Multiplayer Transport Architecture
        item {
            Surface(
                color = SurfaceGlass,
                border = BorderStroke(1.dp, OutlineSubtle),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Hub,
                            contentDescription = null,
                            tint = BrassBright,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Real-Time Multiplayer Architecture",
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextOnDark
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Choose built-in Firestore Realtime tables (zero setup) or connect over OkHttp WebSockets using the JSON Room Protocol.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondaryDark
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // Transport toggle cards
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TransportMode.entries.forEach { mode ->
                            val selected = transportMode == mode
                            Surface(
                                onClick = { onTransportModeChange(mode) },
                                color = if (selected) BaizeFelt else BaizeDeep.copy(alpha = 0.6f),
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) BrassBright else OutlineSubtle
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("transport_${mode.name.lowercase()}")
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Icon(
                                        imageVector = if (mode == TransportMode.CLOUD_FIRESTORE) {
                                            Icons.Filled.Cloud
                                        } else {
                                            Icons.Filled.Hub
                                        },
                                        contentDescription = null,
                                        tint = if (selected) BrassBright else TextSecondaryDark,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) BrassBright else TextOnDark
                                    )
                                    Text(
                                        text = mode.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondaryDark
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // WebSocket endpoint editor & live status
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "WebSocket Relay Endpoint",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextOnDark
                        )
                        ConnectionPill(wsConnectionState)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = wsServerUrl,
                        onValueChange = onWsServerUrlChange,
                        singleLine = true,
                        label = { Text("Server URL (ws:// or wss://)") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BrassBright,
                            unfocusedBorderColor = OutlineSubtle,
                            focusedTextColor = TextOnDark,
                            unfocusedTextColor = TextOnDark,
                            focusedLabelColor = BrassBright,
                            unfocusedLabelColor = TextSecondaryDark
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ws_server_url_input")
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(12.dp))

                    // Wire Protocol Specification
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Terminal,
                            contentDescription = null,
                            tint = BrassBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "WebSocket Wire Protocol (v1.0)",
                            style = MaterialTheme.typography.titleSmall,
                            color = BrassBright
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    val specLines = listOf(
                        "CONNECT" to "wss://<host>/ws?room=<CODE>&uid=<UID>",
                        "CLIENT →" to "CREATE_ROOM • JOIN_ROOM • DISCARD_TO_CRIB • PLAY_CARD • DECLARE_GO • ACK_SHOW • PING",
                        "SERVER ←" to "STATE_SYNC (authoritative CribbageRoom + stateVersion) • TURN_REJECTED • PLAYER_PRESENCE • PONG",
                        "SYNC" to "Optimistic concurrency via expectedVersion + 15s heartbeat + exponential backoff resync"
                    )
                    specLines.forEach { (tag, desc) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                        ) {
                            Text(
                                text = tag,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = BrassBright,
                                modifier = Modifier.width(74.dp)
                            )
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondaryDark,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (wsProtocolLog.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = BaizeDeep,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Recent WebSocket Frames",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = BrassBright
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                wsProtocolLog.take(6).forEach { entry ->
                                    Text(
                                        text = "[${entry.direction}] ${entry.frameType}: ${entry.detail}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = TextSecondaryDark,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 2: Official Cribbage Scoring Reference
        item {
            Surface(
                color = SurfaceGlass,
                border = BorderStroke(1.dp, OutlineSubtle),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.MenuBook,
                            contentDescription = null,
                            tint = BrassBright,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Cribbage Scoring Reference",
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextOnDark
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    val rules = listOf(
                        "Fifteen (any combo = 15)" to "+2 pts",
                        "Pair / Three / Four of a Kind" to "+2 / +6 / +12",
                        "Run of 3, 4, or 5 Cards" to "+3 / +4 / +5",
                        "Flush (4 in hand / 5 w/ cut)" to "+4 / +5 pts",
                        "Crib Flush (all 5 same suit)" to "+5 pts",
                        "His Heels (Jack cut as starter)" to "+2 (Dealer)",
                        "His Nobs (Jack matching cut suit)" to "+1 pt",
                        "Pegging 15 or Exact 31" to "+2 pts",
                        "Go / Last Card Played" to "+1 pt",
                        "Skunk / Double Skunk (121 game)" to "<91 / <61"
                    )
                    rules.forEachIndexed { idx, (ruleName, pts) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = ruleName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextOnDark,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = pts,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = BrassBright
                            )
                        }
                        if (idx < rules.lastIndex) {
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                        }
                    }
                }
            }
        }

        // Section 3: Club Membership & Sign Out
        item {
            Surface(
                color = SurfaceGlassElevated,
                border = BorderStroke(1.dp, OutlineSubtle),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Signed in as",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondaryDark
                        )
                        Text(
                            text = userName,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextOnDark
                        )
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorCoral),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(id = R.string.sign_out))
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionPill(state: TransportConnectionState) {
    val (label, dotColor) = when (state) {
        is TransportConnectionState.Connected -> {
            val rtt = state.latencyMs?.let { " • ${it}ms" }.orEmpty()
            "Connected$rtt" to SuccessMint
        }
        TransportConnectionState.Connecting -> "Connecting..." to WarningAmber
        is TransportConnectionState.Reconnecting -> "Retry #${state.attempt}" to WarningAmber
        is TransportConnectionState.Error -> "Offline" to ErrorCoral
        TransportConnectionState.Disconnected -> "Standby" to TextSecondaryDark
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(BaizeDeep)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            color = dotColor
        )
    }
}
