package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ConnectionMode
import com.example.network.TransportStatus
import com.example.ui.theme.ArmorEmerald
import com.example.ui.theme.CombatCrimson
import com.example.ui.theme.JhelumBright
import com.example.ui.theme.JhelumTeal
import com.example.ui.theme.SaffronGold
import com.example.ui.theme.TacticalSlate800
import com.example.ui.theme.TacticalSlate950
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.SumbalViewModel

@Composable
fun LobbyMultiplayerScreen(
    viewModel: SumbalViewModel,
    onStartMatch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val activeRoom by viewModel.activeRoom.collectAsState()
    val participants by viewModel.roomParticipants.collectAsState()
    val actionMsg by viewModel.actionMessage.collectAsState()
    val localNet = viewModel.localNetworkSession
    val transportStatus by localNet.status.collectAsState()
    val lanHosts by localNet.discoveredLanHosts.collectAsState()
    val btDevices by localNet.pairedBluetoothDevices.collectAsState()
    val selectedMode by viewModel.selectedMode.collectAsState()

    var roomCodeInput by remember { mutableStateOf("") }
    var manualIpInput by remember { mutableStateOf("") }

    val btPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.all { it }) {
            localNet.refreshPairedBluetoothDevices()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 980.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("MULTIPLAYER LOBBIES (ONLINE, WI-FI LAN, BLUETOOTH)", style = MaterialTheme.typography.titleLarge, color = SaffronGold)

            if (!actionMsg.isNullOrBlank()) {
                Surface(color = JhelumTeal.copy(alpha = 0.22f), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(actionMsg!!, style = MaterialTheme.typography.bodyMedium, color = JhelumBright, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { viewModel.clearMessage() }) { Text("OK") }
                    }
                }
            }

            // 1. Online Cloud Rooms (Firestore)
            SectionCard("1. ONLINE INTERNET ROOMS (CLOUD FIRESTORE)") {
                if (!viewModel.isCloudSignedIn) {
                    Text(
                        text = "Sign in with Google in the Armory/Auth tab to create or join Online Cloud Rooms. Wi-Fi LAN and Bluetooth work offline without Google Sign-In.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                } else if (activeRoom == null) {
                    Button(
                        onClick = {
                            viewModel.selectConnection(ConnectionMode.ONLINE_CLOUD)
                            viewModel.createCloudRoom()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SaffronGold),
                        modifier = Modifier.fillMaxWidth().testTag("create_cloud_room_button")
                    ) {
                        Icon(Icons.Default.Cloud, contentDescription = null, tint = TacticalSlate950)
                        Spacer(Modifier.width(8.dp))
                        Text("CREATE ONLINE ROOM (${selectedMode.title})", color = TacticalSlate950)
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = roomCodeInput,
                            onValueChange = { roomCodeInput = it.uppercase().take(8) },
                            label = { Text("6-Char Room Code") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("join_room_code_input")
                        )
                        Button(
                            onClick = {
                                viewModel.selectConnection(ConnectionMode.ONLINE_CLOUD)
                                viewModel.joinCloudRoom(roomCodeInput)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = JhelumTeal),
                            modifier = Modifier.height(52.dp).testTag("join_cloud_room_button")
                        ) {
                            Text("JOIN", color = TacticalSlate950)
                        }
                    }
                } else {
                    val room = activeRoom!!
                    Surface(color = TacticalSlate800, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("ROOM CODE: ${room.roomCode} (${room.status})", style = MaterialTheme.typography.titleMedium, color = SaffronGold)
                            Text("Human Players Joined: ${room.memberUids.size} / ${room.maxPlayers} (AI Bot Fill: ${room.fillWithBots})", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            participants.forEach { p ->
                                Text("• ${p.callsign} (Team ${p.teamId})", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (room.hostUid == viewModel.currentUserId) {
                                    Button(
                                        onClick = {
                                            viewModel.launchOnlineRoomMatch()
                                            onStartMatch()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = ArmorEmerald),
                                        modifier = Modifier.testTag("start_cloud_room_button")
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White)
                                        Text("LAUNCH MATCH", color = Color.White)
                                    }
                                } else if (room.status == "IN_GAME") {
                                    Button(
                                        onClick = onStartMatch,
                                        colors = ButtonDefaults.buttonColors(containerColor = ArmorEmerald),
                                        modifier = Modifier.testTag("enter_started_cloud_room_button")
                                    ) {
                                        Text("JOIN LIVE MATCH", color = Color.White)
                                    }
                                }
                                OutlinedButton(onClick = { viewModel.leaveRoom() }, modifier = Modifier.testTag("leave_cloud_room_button")) {
                                    Text("Leave")
                                }
                            }
                        }
                    }
                }
            }

            // 2. Wi-Fi / Mobile Hotspot LAN
            SectionCard("2. WI-FI & MOBILE HOTSPOT LAN (UDP DISCOVERY + TCP)") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            viewModel.selectConnection(ConnectionMode.WIFI_HOTSPOT_LAN)
                            localNet.startLanHost(scope, "SumbalHost", selectedMode.title)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = JhelumTeal),
                        modifier = Modifier.weight(1f).testTag("lan_host_button")
                    ) {
                        Icon(Icons.Default.Wifi, contentDescription = null, tint = TacticalSlate950)
                        Spacer(Modifier.width(6.dp))
                        Text("HOST LAN", color = TacticalSlate950)
                    }
                    OutlinedButton(
                        onClick = { localNet.scanLanHosts(scope) },
                        modifier = Modifier.weight(1f).testTag("lan_scan_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("SCAN WI-FI")
                    }
                }

                if (lanHosts.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    lanHosts.forEach { host ->
                        Surface(
                            color = TacticalSlate800,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    viewModel.selectConnection(ConnectionMode.WIFI_HOTSPOT_LAN)
                                    localNet.joinLanHost(scope, host.address, host.port)
                                }
                        ) {
                            Text("${host.name} (${host.address}) • ${host.modeName}", modifier = Modifier.padding(12.dp), color = SaffronGold)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = manualIpInput,
                        onValueChange = { manualIpInput = it },
                        label = { Text("Direct Hotspot IP (e.g. 192.168.43.1)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("lan_ip_input")
                    )
                    Button(
                        onClick = {
                            if (manualIpInput.isNotBlank()) {
                                viewModel.selectConnection(ConnectionMode.WIFI_HOTSPOT_LAN)
                                localNet.joinLanHost(scope, manualIpInput.trim())
                            }
                        },
                        modifier = Modifier.height(52.dp).testTag("lan_connect_ip_button")
                    ) { Text("CONNECT") }
                }
            }

            // 3. Bluetooth Classic RFCOMM Nearby
            SectionCard("3. BLUETOOTH NEARBY (RFCOMM DIRECT LINK)") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            viewModel.selectConnection(ConnectionMode.BLUETOOTH_NEARBY)
                            if (localNet.hasBluetoothPermissions()) {
                                localNet.startBluetoothHost(scope)
                            } else {
                                val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
                                } else arrayOf(Manifest.permission.BLUETOOTH, Manifest.permission.BLUETOOTH_ADMIN)
                                btPermLauncher.launch(perms)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = JhelumBright),
                        modifier = Modifier.weight(1f).testTag("bt_host_button")
                    ) {
                        Icon(Icons.Default.Bluetooth, contentDescription = null, tint = TacticalSlate950)
                        Spacer(Modifier.width(6.dp))
                        Text("HOST BT", color = TacticalSlate950)
                    }
                    OutlinedButton(
                        onClick = {
                            if (localNet.hasBluetoothPermissions()) {
                                localNet.refreshPairedBluetoothDevices()
                            } else {
                                val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
                                } else arrayOf(Manifest.permission.BLUETOOTH, Manifest.permission.BLUETOOTH_ADMIN)
                                btPermLauncher.launch(perms)
                            }
                        },
                        modifier = Modifier.weight(1f).testTag("bt_scan_button")
                    ) {
                        Text("PAIRED DEVICES")
                    }
                }

                btDevices.forEach { (name, mac) ->
                    Surface(
                        color = TacticalSlate800,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .minimumInteractiveComponentSize()
                            .clickable {
                                viewModel.selectConnection(ConnectionMode.BLUETOOTH_NEARBY)
                                localNet.connectBluetoothDevice(scope, mac)
                            }
                    ) {
                        Text("Connect to $name ($mac)", modifier = Modifier.padding(12.dp), color = JhelumBright)
                    }
                }
            }

            // Transport Diagnostics Card
            SectionCard("NETWORK DIAGNOSTICS") {
                val statusText = when (val st = transportStatus) {
                    is TransportStatus.Idle -> "Local Socket Idle • Online Cloud ${if (viewModel.isCloudSignedIn) "Authenticated" else "Guest Mode"}"
                    is TransportStatus.Hosting -> "Hosting on ${st.endpoint}"
                    is TransportStatus.Connecting -> "Connecting to ${st.target}..."
                    is TransportStatus.Connected -> "Connected (${st.peerCount} peers) via ${st.transportLabel}"
                    is TransportStatus.Error -> "Status: ${st.message}"
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (transportStatus is TransportStatus.Error) CombatCrimson else ArmorEmerald
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onStartMatch,
                        colors = ButtonDefaults.buttonColors(containerColor = SaffronGold),
                        modifier = Modifier.weight(1f).testTag("lobby_deploy_button")
                    ) {
                        Text("LAUNCH SESSION", color = TacticalSlate950)
                    }
                    if (transportStatus !is TransportStatus.Idle) {
                        OutlinedButton(onClick = { localNet.stop() }) { Text("Disconnect") }
                    }
                }
            }
        }
    }
}
