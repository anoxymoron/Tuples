package com.anoxymoron.tuples.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.anoxymoron.tuples.core.ClaimMode
import com.anoxymoron.tuples.core.InvalidClaimPenalty
import com.anoxymoron.tuples.core.multiplayer.MultiDeviceRules
import com.anoxymoron.tuples.core.multiplayer.RoomParticipant
import com.anoxymoron.tuples.core.multiplayer.RoomSnapshot
import com.anoxymoron.tuples.core.multiplayer.RoomStage
import com.anoxymoron.tuples.network.ClientConnectionStatus
import com.anoxymoron.tuples.network.DiscoveredLanRoom
import com.anoxymoron.tuples.network.LanNetworkUtils
import com.anoxymoron.tuples.ui.theme.TuplesColors
import com.anoxymoron.tuples.ui.theme.TuplesTheme
import kotlin.math.roundToInt

@Composable
fun MultiplayerHubScreen(
    devicePlayerName: String,
    discoveredRooms: List<DiscoveredLanRoom>,
    isScanning: Boolean,
    needsLocalNetworkPermission: Boolean,
    hubNoticeMessage: String?,
    onRequestLocalNetworkPermission: () -> Unit,
    onDismissNotice: () -> Unit,
    onUpdateDisplayName: (String) -> Unit,
    onHostLocalWifi: () -> Unit,
    onJoinDiscoveredRoom: (DiscoveredLanRoom) -> Unit,
    onJoinManualAddress: (String) -> Unit,
    onRefreshDiscovery: () -> Unit,
    onBackToSingleDevice: () -> Unit,
) {
    var manualAddress by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TuplesColors.TableBackground)
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Top navigation header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconButton(onClick = onBackToSingleDevice) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to Single Device",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Column {
                Text(
                    text = "Multi-Device Play",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Play across 2–4 devices",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (hubNoticeMessage != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TuplesColors.FeedbackInfo.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = hubNoticeMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "Dismiss",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .clickable(onClick = onDismissNotice)
                            .padding(start = 12.dp),
                    )
                }
            }
        }

        // Device display name
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = TuplesColors.TableSurface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Your Name",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                OutlinedTextField(
                    value = devicePlayerName,
                    onValueChange = onUpdateDisplayName,
                    singleLine = true,
                    placeholder = { Text("Enter your name") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Local Wi-Fi Multiplayer card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = TuplesColors.TableSurface,
            border = BorderStroke(1.dp, TuplesColors.TableBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Local Wi-Fi Multiplayer",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Connect devices on the same Wi-Fi network with zero setup.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (needsLocalNetworkPermission) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0x28F6C453),
                        border = BorderStroke(1.dp, Color(0x88F6C453)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Local network access is required on Android 17+ to host and automatically discover nearby Wi-Fi rooms.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Button(
                                onClick = onRequestLocalNetworkPermission,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Allow Local Network Access", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    Button(
                        onClick = onHostLocalWifi,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Host Wi-Fi Game",
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    HorizontalDivider(color = TuplesColors.TableBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Nearby Rooms",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                )
                            }
                        }
                        IconButton(
                            onClick = onRefreshDiscovery,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh Rooms",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }

                    if (discoveredRooms.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(TuplesColors.TableSurfaceElevated)
                                .padding(horizontal = 14.dp, vertical = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Searching your Wi-Fi for hosted Tuples games…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            discoveredRooms.forEach { room ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(TuplesColors.TableSurfaceElevated)
                                        .clickable { onJoinDiscoveredRoom(room) }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = room.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${room.hostAddress}:${room.port}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = "Join",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }

                    // Manual IP fallback in case router blocks mDNS
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = manualAddress,
                            onValueChange = { manualAddress = it },
                            singleLine = true,
                            label = { Text("Manual IP (e.g. 192.168.1.5)") },
                            placeholder = { Text("192.168.1.5:${LanNetworkUtils.DEFAULT_PORT}") },
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = { onJoinManualAddress(manualAddress) },
                            enabled = manualAddress.isNotBlank(),
                        ) {
                            Text("Join")
                        }
                    }
                }
            }
        }

        // Online Multiplayer (Firebase) planned slot
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = TuplesColors.TableSurface.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, TuplesColors.TableBorder.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Online Multiplayer",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Coming Next",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFF6C453),
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = "Play anywhere over the internet via Firebase room codes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
fun HostLobbyScreen(
    snapshot: RoomSnapshot,
    boundAddress: String?,
    errorMessage: String?,
    onUpdateRules: (MultiDeviceRules) -> Unit,
    onStartGame: () -> Unit,
    onCloseRoom: () -> Unit,
) {
    val rules = snapshot.rules
    val cooldownOptions = listOf(0, 3, 5, 10)
    val canStart = snapshot.participants.size >= 2

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TuplesColors.TableBackground)
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconButton(onClick = onCloseRoom) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Close Room",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Column {
                Text(
                    text = snapshot.roomName,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = boundAddress?.let { "Wi-Fi Address: $it" } ?: "Starting Wi-Fi room…",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        if (errorMessage != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TuplesColors.FeedbackError.copy(alpha = 0.25f),
                border = BorderStroke(1.dp, TuplesColors.FeedbackError),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFFB4AB),
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        // Connected Players Roster
        LobbyRosterCard(participants = snapshot.participants)

        // Room Rules (Host configurable)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = TuplesColors.TableSurface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Room Rules",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )

                // Claim Mode toggle
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Claiming Mode",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = rules.claimMode == ClaimMode.DIRECT_RACE,
                            onClick = { onUpdateRules(rules.copy(claimMode = ClaimMode.DIRECT_RACE)) },
                            label = { Text("Direct Race") },
                            modifier = Modifier.weight(1f),
                        )
                        FilterChip(
                            selected = rules.claimMode == ClaimMode.BUZZ_IN_LOCK,
                            onClick = { onUpdateRules(rules.copy(claimMode = ClaimMode.BUZZ_IN_LOCK)) },
                            label = { Text("Buzz-In Lock") },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        text = if (rules.claimMode == ClaimMode.DIRECT_RACE) {
                            "Each player selects 3 cards privately; first valid Set wins."
                        } else {
                            "First player to press SET! locks other devices for the timer."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (rules.claimMode == ClaimMode.BUZZ_IN_LOCK) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Claim Time Limit",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "${rules.claimDurationSeconds}s",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Slider(
                            value = rules.claimDurationSeconds.toFloat(),
                            onValueChange = {
                                onUpdateRules(rules.copy(claimDurationSeconds = it.roundToInt()))
                            },
                            valueRange = 3f..15f,
                            steps = 11,
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Invalid Set / Timeout Penalty",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = rules.invalidClaimPenalty == InvalidClaimPenalty.NONE,
                            onClick = {
                                onUpdateRules(rules.copy(invalidClaimPenalty = InvalidClaimPenalty.NONE))
                            },
                            label = { Text("No Penalty") },
                            modifier = Modifier.weight(1f),
                        )
                        FilterChip(
                            selected = rules.invalidClaimPenalty == InvalidClaimPenalty.MINUS_ONE_POINT,
                            onClick = {
                                onUpdateRules(rules.copy(invalidClaimPenalty = InvalidClaimPenalty.MINUS_ONE_POINT))
                            },
                            label = { Text("-1 Point") },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Invalid Set / Timeout Cooldown",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        cooldownOptions.forEach { seconds ->
                            FilterChip(
                                selected = rules.cooldownSeconds == seconds,
                                onClick = { onUpdateRules(rules.copy(cooldownSeconds = seconds)) },
                                label = { Text(if (seconds == 0) "Off" else "${seconds}s") },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Button(
            onClick = onStartGame,
            enabled = canStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (canStart) "Start Game (${snapshot.participants.size} Players)" else "Waiting for another player…",
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun ClientLobbyScreen(
    hostLabel: String,
    connectionStatus: ClientConnectionStatus,
    snapshot: RoomSnapshot?,
    errorMessage: String?,
    onLeave: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TuplesColors.TableBackground)
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconButton(onClick = onLeave) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Leave Room",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Column {
                Text(
                    text = snapshot?.roomName ?: hostLabel,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = when (connectionStatus) {
                        ClientConnectionStatus.CONNECTING -> "Connecting to host…"
                        ClientConnectionStatus.CONNECTED -> "Connected • Waiting for host to start"
                        ClientConnectionStatus.RECONNECTING -> "Reconnecting to host…"
                        ClientConnectionStatus.DISCONNECTED -> "Disconnected"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = when (connectionStatus) {
                        ClientConnectionStatus.CONNECTED -> MaterialTheme.colorScheme.primary
                        ClientConnectionStatus.DISCONNECTED -> Color(0xFFFFB4AB)
                        else -> Color(0xFFF6C453)
                    },
                )
            }
        }

        if (errorMessage != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TuplesColors.FeedbackError.copy(alpha = 0.25f),
                border = BorderStroke(1.dp, TuplesColors.FeedbackError),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFFB4AB),
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        if (snapshot != null) {
            LobbyRosterCard(participants = snapshot.participants)

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = TuplesColors.TableSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Room Rules",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    val modeLabel = if (snapshot.rules.claimMode == ClaimMode.DIRECT_RACE) {
                        "Direct Race (tap 3 cards directly)"
                    } else {
                        "Buzz-In Lock (${snapshot.rules.claimDurationSeconds}s timer)"
                    }
                    val penaltyLabel = if (snapshot.rules.invalidClaimPenalty == InvalidClaimPenalty.MINUS_ONE_POINT) {
                        "-1 Point"
                    } else {
                        "No Penalty"
                    }
                    val cooldownLabel = if (snapshot.rules.cooldownSeconds > 0) {
                        "${snapshot.rules.cooldownSeconds}s lockout"
                    } else {
                        "Off"
                    }
                    Text(
                        text = "Mode: $modeLabel",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Invalid Set Penalty: $penaltyLabel • Cooldown: $cooldownLabel",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else if (connectionStatus == ClientConnectionStatus.CONNECTING ||
            connectionStatus == ClientConnectionStatus.RECONNECTING
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 40.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedButton(
            onClick = onLeave,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Leave Room")
        }
    }
}

@Composable
private fun LobbyRosterCard(
    participants: List<RoomParticipant>,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = TuplesColors.TableSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Players (${participants.size}/4)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            participants.forEach { p ->
                val accent = TuplesColors.accentForPlayer(p.playerId)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(TuplesColors.TableSurfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (p.isConnected) accent else Color.Gray),
                        )
                        Text(
                            text = p.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(
                        text = when {
                            p.isHost -> "Host"
                            p.isConnected -> "Ready"
                            else -> "Reconnecting…"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (p.isHost) Color(0xFFF6C453) else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Preview(name = "Multiplayer Hub", device = Devices.PHONE, showSystemUi = true)
@Composable
fun MultiplayerHubPreview() {
    TuplesTheme {
        MultiplayerHubScreen(
            devicePlayerName = "Jonathan",
            discoveredRooms = listOf(
                DiscoveredLanRoom("emily", "Emily's Room", "192.168.1.42", 27420),
            ),
            isScanning = true,
            needsLocalNetworkPermission = false,
            hubNoticeMessage = null,
            onRequestLocalNetworkPermission = {},
            onDismissNotice = {},
            onUpdateDisplayName = {},
            onHostLocalWifi = {},
            onJoinDiscoveredRoom = {},
            onJoinManualAddress = {},
            onRefreshDiscovery = {},
            onBackToSingleDevice = {},
        )
    }
}

@Preview(name = "Host Lobby", device = Devices.PHONE, showSystemUi = true)
@Composable
fun HostLobbyPreview() {
    TuplesTheme {
        HostLobbyScreen(
            snapshot = RoomSnapshot(
                roomName = "Jonathan's Room",
                stage = RoomStage.LOBBY,
                rules = MultiDeviceRules(claimMode = ClaimMode.DIRECT_RACE),
                participants = listOf(
                    RoomParticipant(0, "c0", "Jonathan", isHost = true, isConnected = true),
                    RoomParticipant(1, "c1", "Emily", isHost = false, isConnected = true),
                ),
            ),
            boundAddress = "192.168.1.18:27420",
            errorMessage = null,
            onUpdateRules = {},
            onStartGame = {},
            onCloseRoom = {},
        )
    }
}
