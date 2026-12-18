package com.example.network

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.engine.RemotePlayerPose
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

sealed interface TransportStatus {
    data object Idle : TransportStatus
    data class Hosting(val endpoint: String) : TransportStatus
    data class Connecting(val target: String) : TransportStatus
    data class Connected(val peerCount: Int, val transportLabel: String) : TransportStatus
    data class Error(val message: String) : TransportStatus
}

data class DiscoveredHost(
    val name: String,
    val address: String,
    val port: Int,
    val modeName: String
)

/**
 * Modular Multiplayer Transport Abstraction supporting:
 *  - Wi-Fi / Mobile Hotspot LAN (UDP Discovery + TCP Room State Sync)
 *  - Native Android Bluetooth Classic RFCOMM (Discovery, Host ServerSocket, Client Socket)
 *  - Online Cloud Firestore Sync (handled by OnlineRoomSession)
 */
class LocalMultiplayerSession(private val context: Context) {
    companion object {
        private const val TAG = "SumbalNet"
        const val LAN_TCP_PORT = 44771
        const val LAN_UDP_DISCOVERY_PORT = 44772
        val BT_SERVICE_UUID: UUID = UUID.fromString("8d216310-6c44-4c6e-91c2-5b6a9a23f011")
        const val BT_SERVICE_NAME = "SumbalBattleRoyale"
    }

    private val _status = MutableStateFlow<TransportStatus>(TransportStatus.Idle)
    val status: StateFlow<TransportStatus> = _status.asStateFlow()

    private val _discoveredLanHosts = MutableStateFlow<List<DiscoveredHost>>(emptyList())
    val discoveredLanHosts: StateFlow<List<DiscoveredHost>> = _discoveredLanHosts.asStateFlow()

    private val _pairedBluetoothDevices = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val pairedBluetoothDevices: StateFlow<List<Pair<String, String>>> = _pairedBluetoothDevices.asStateFlow()

    private val peerPoses = ConcurrentHashMap<String, RemotePlayerPose>()
    private val tcpWriters = CopyOnWriteArrayList<PrintWriter>()
    private val btWriters = CopyOnWriteArrayList<PrintWriter>()

    private var serverSocket: ServerSocket? = null
    private var clientSocket: Socket? = null
    private var btServerSocket: BluetoothServerSocket? = null
    private var btClientSocket: BluetoothSocket? = null
    private var udpSocket: DatagramSocket? = null
    private var networkJob: Job? = null

    fun getRemotePoses(): List<RemotePlayerPose> = peerPoses.values.toList()

    fun hasBluetoothPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED
        }
    }

    // ==================== WI-FI / HOTSPOT LAN ====================

    fun startLanHost(scope: CoroutineScope, hostName: String, modeName: String) {
        stop()
        _status.value = TransportStatus.Hosting("LAN/Hotspot :$LAN_TCP_PORT")
        networkJob = scope.launch(Dispatchers.IO) {
            try {
                val srv = ServerSocket(LAN_TCP_PORT)
                serverSocket = srv

                // UDP Broadcast announcer so devices on same Wi-Fi or Hotspot find the match
                launch {
                    try {
                        val bcast = DatagramSocket()
                        bcast.broadcast = true
                        val payload = JSONObject().apply {
                            put("name", hostName)
                            put("mode", modeName)
                            put("port", LAN_TCP_PORT)
                        }.toString().toByteArray()
                        while (isActive) {
                            val pkt = DatagramPacket(
                                payload, payload.size,
                                InetAddress.getByName("255.255.255.255"), LAN_UDP_DISCOVERY_PORT
                            )
                            runCatching { bcast.send(pkt) }
                            delay(1500)
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "LAN broadcast error: ${e.message}")
                    }
                }

                while (isActive) {
                    val sock = srv.accept()
                    val writer = PrintWriter(sock.getOutputStream(), true)
                    tcpWriters.add(writer)
                    _status.value = TransportStatus.Connected(tcpWriters.size, "Wi-Fi/Hotspot Host")
                    launch { readPoseStream(BufferedReader(InputStreamReader(sock.getInputStream()))) }
                }
            } catch (e: Exception) {
                _status.value = TransportStatus.Error("LAN Host error: ${e.message}")
            }
        }
    }

    fun scanLanHosts(scope: CoroutineScope) {
        _discoveredLanHosts.value = emptyList()
        scope.launch(Dispatchers.IO) {
            try {
                val sock = DatagramSocket(LAN_UDP_DISCOVERY_PORT)
                sock.soTimeout = 4000
                udpSocket = sock
                val buf = ByteArray(1024)
                val map = LinkedHashMap<String, DiscoveredHost>()
                val deadline = System.currentTimeMillis() + 6000L
                while (System.currentTimeMillis() < deadline && isActive) {
                    val pkt = DatagramPacket(buf, buf.size)
                    try {
                        sock.receive(pkt)
                        val json = JSONObject(String(pkt.data, 0, pkt.length))
                        val hostIp = pkt.address.hostAddress ?: continue
                        map[hostIp] = DiscoveredHost(
                            name = json.optString("name", "Sumbal Host"),
                            address = hostIp,
                            port = json.optInt("port", LAN_TCP_PORT),
                            modeName = json.optString("mode", "Battle Royale")
                        )
                        _discoveredLanHosts.value = map.values.toList()
                    } catch (_: Exception) {
                        // timeout slice
                    }
                }
                sock.close()
            } catch (e: Exception) {
                Log.w(TAG, "LAN scan error: ${e.message}")
            }
        }
    }

    fun joinLanHost(scope: CoroutineScope, hostIp: String, port: Int = LAN_TCP_PORT) {
        stop()
        _status.value = TransportStatus.Connecting(hostIp)
        networkJob = scope.launch(Dispatchers.IO) {
            try {
                val sock = Socket()
                sock.connect(InetSocketAddress(hostIp, port), 5000)
                clientSocket = sock
                val writer = PrintWriter(sock.getOutputStream(), true)
                tcpWriters.add(writer)
                _status.value = TransportStatus.Connected(1, "Wi-Fi/Hotspot Client")
                readPoseStream(BufferedReader(InputStreamReader(sock.getInputStream())))
            } catch (e: Exception) {
                _status.value = TransportStatus.Error("Connect failed: ${e.message}")
            }
        }
    }

    // ==================== NATIVE ANDROID BLUETOOTH ====================

    @SuppressLint("MissingPermission")
    fun refreshPairedBluetoothDevices() {
        if (!hasBluetoothPermissions()) {
            _status.value = TransportStatus.Error("Bluetooth permission required")
            return
        }
        val btMgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter: BluetoothAdapter? = btMgr?.adapter
        if (adapter == null || !adapter.isEnabled) {
            _status.value = TransportStatus.Error("Enable Bluetooth on device first")
            return
        }
        _pairedBluetoothDevices.value = adapter.bondedDevices.map { (it.name ?: "Android Device") to it.address }
    }

    @SuppressLint("MissingPermission")
    fun startBluetoothHost(scope: CoroutineScope) {
        if (!hasBluetoothPermissions()) {
            _status.value = TransportStatus.Error("Bluetooth permission required")
            return
        }
        val btMgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btMgr?.adapter
        if (adapter == null || !adapter.isEnabled) {
            _status.value = TransportStatus.Error("Bluetooth disabled on device")
            return
        }
        stop()
        _status.value = TransportStatus.Hosting("Bluetooth RFCOMM")
        networkJob = scope.launch(Dispatchers.IO) {
            try {
                val srv = adapter.listenUsingRfcommWithServiceRecord(BT_SERVICE_NAME, BT_SERVICE_UUID)
                btServerSocket = srv
                while (isActive) {
                    val sock = srv.accept()
                    val writer = PrintWriter(sock.outputStream, true)
                    btWriters.add(writer)
                    _status.value = TransportStatus.Connected(btWriters.size, "Bluetooth Host")
                    launch { readPoseStream(BufferedReader(InputStreamReader(sock.inputStream))) }
                }
            } catch (e: Exception) {
                _status.value = TransportStatus.Error("Bluetooth Host error: ${e.message}")
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connectBluetoothDevice(scope: CoroutineScope, macAddress: String) {
        if (!hasBluetoothPermissions()) {
            _status.value = TransportStatus.Error("Bluetooth permission required")
            return
        }
        val btMgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btMgr?.adapter ?: return
        stop()
        _status.value = TransportStatus.Connecting(macAddress)
        networkJob = scope.launch(Dispatchers.IO) {
            try {
                val device: BluetoothDevice = adapter.getRemoteDevice(macAddress)
                val sock = device.createRfcommSocketToServiceRecord(BT_SERVICE_UUID)
                adapter.cancelDiscovery()
                sock.connect()
                btClientSocket = sock
                val writer = PrintWriter(sock.outputStream, true)
                btWriters.add(writer)
                _status.value = TransportStatus.Connected(1, "Bluetooth Client")
                readPoseStream(BufferedReader(InputStreamReader(sock.inputStream)))
            } catch (e: Exception) {
                _status.value = TransportStatus.Error("Bluetooth connect failed: ${e.message}")
            }
        }
    }

    fun broadcastLocalPose(pose: RemotePlayerPose) {
        if (tcpWriters.isEmpty() && btWriters.isEmpty()) return
        val line = JSONObject().apply {
            put("id", pose.id)
            put("callsign", pose.callsign)
            put("teamId", pose.teamId)
            put("x", pose.x.toDouble())
            put("y", pose.y.toDouble())
            put("z", pose.z.toDouble())
            put("yaw", pose.yawDeg.toDouble())
            put("hp", pose.hp)
            put("alive", pose.alive)
            put("kills", pose.kills)
        }.toString()
        for (w in tcpWriters) runCatching { w.println(line) }
        for (w in btWriters) runCatching { w.println(line) }
    }

    private fun readPoseStream(reader: BufferedReader) {
        try {
            while (true) {
                val line = reader.readLine() ?: break
                val j = JSONObject(line)
                val id = j.optString("id")
                if (id.isNotBlank()) {
                    peerPoses[id] = RemotePlayerPose(
                        id = id,
                        callsign = j.optString("callsign", "Player"),
                        teamId = j.optInt("teamId", 1),
                        x = j.optDouble("x", 0.0).toFloat(),
                        y = j.optDouble("y", 0.0).toFloat(),
                        z = j.optDouble("z", 0.0).toFloat(),
                        yawDeg = j.optDouble("yaw", 0.0).toFloat(),
                        hp = j.optInt("hp", 100),
                        alive = j.optBoolean("alive", true),
                        kills = j.optInt("kills", 0)
                    )
                }
            }
        } catch (_: Exception) {
        }
    }

    fun stop() {
        networkJob?.cancel()
        networkJob = null
        tcpWriters.clear()
        btWriters.clear()
        peerPoses.clear()
        runCatching { serverSocket?.close() }
        runCatching { clientSocket?.close() }
        runCatching { btServerSocket?.close() }
        runCatching { btClientSocket?.close() }
        runCatching { udpSocket?.close() }
        serverSocket = null
        clientSocket = null
        btServerSocket = null
        btClientSocket = null
        udpSocket = null
        _status.value = TransportStatus.Idle
    }
}
