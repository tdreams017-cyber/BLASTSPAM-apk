package com.example.admin.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

enum class AdminConnectionState {
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    OFFLINE,
}

data class AdminIncomingPacket(
    val topic: String,
    val payload: ByteArray,
)

class AdminRelayClient(private val context: Context) {
    companion object {
        val DEFAULT_BROKERS = listOf(
            "wss://broker.emqx.io:8084/mqtt",
            "wss://broker.hivemq.com:8884/mqtt",
        )
        val WATCH_TOPICS = listOf(
            "blastspam/v1/rooms/+/events",
            "blastspam/v1/admin/links",
            "blastspam/v1/admin/audit",
            "blastspam/v1/admin/dm/#",
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val okHttpClient = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .connectTimeout(12, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val decoder = AdminMqttStreamDecoder()
    private val packetIdGen = AtomicInteger(1)
    private val pendingPubAcks = ConcurrentHashMap<Int, CompletableDeferred<Boolean>>()

    private val _connectionState = MutableStateFlow(AdminConnectionState.CONNECTING)
    val connectionState: StateFlow<AdminConnectionState> = _connectionState.asStateFlow()

    private val _incoming = MutableSharedFlow<AdminIncomingPacket>(extraBufferCapacity = 128)
    val incoming: SharedFlow<AdminIncomingPacket> = _incoming.asSharedFlow()

    private val _connectedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val connectedEvents: SharedFlow<Unit> = _connectedEvents.asSharedFlow()

    @Volatile private var activeWs: WebSocket? = null
    @Volatile private var customBrokerUrl: String = ""
    @Volatile private var brokerIndex = 0
    @Volatile private var reconnectAttempt = 0
    @Volatile private var started = false

    private var keepAliveJob: Job? = null
    private var reconnectJob: Job? = null

    fun start() {
        if (started) return
        started = true
        registerNetworkCallback()
        connectInternal()
    }

    fun updateCustomBroker(url: String) {
        val cleaned = url.trim()
        if (cleaned == customBrokerUrl) return
        customBrokerUrl = cleaned
        brokerIndex = 0
        reconnectAttempt = 0
        forceReconnect()
    }

    fun forceReconnect() {
        reconnectJob?.cancel()
        keepAliveJob?.cancel()
        runCatching { activeWs?.close(1000, "Reconnect") }
        activeWs = null
        connectInternal()
    }

    suspend fun publish(topic: String, payload: ByteArray): Boolean {
        if (_connectionState.value != AdminConnectionState.CONNECTED) return false
        val pid = nextPacketId()
        val deferred = CompletableDeferred<Boolean>()
        pendingPubAcks[pid] = deferred
        val ok = runCatching {
            activeWs?.send(AdminMqttCodec.encodePublish(topic, payload, pid, qos = 1).toByteString())
        }.getOrDefault(false) ?: false
        if (!ok) {
            pendingPubAcks.remove(pid)
            return false
        }
        val acked = withTimeoutOrNull(6_000L) { deferred.await() } ?: false
        pendingPubAcks.remove(pid)
        return acked
    }

    private fun currentUrl(): String {
        val custom = customBrokerUrl
        return if (custom.startsWith("wss://")) custom else DEFAULT_BROKERS[brokerIndex % DEFAULT_BROKERS.size]
    }

    private fun connectInternal() {
        if (!isNetworkAvailable()) {
            _connectionState.value = AdminConnectionState.OFFLINE
            return
        }
        _connectionState.value = if (reconnectAttempt == 0) {
            AdminConnectionState.CONNECTING
        } else {
            AdminConnectionState.RECONNECTING
        }
        decoder.reset()
        val request = Request.Builder()
            .url(currentUrl())
            .header("Sec-WebSocket-Protocol", "mqtt")
            .build()
        val rnd = ByteArray(6).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val clientId = "bs_admin_$rnd"

        activeWs = okHttpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (webSocket !== activeWs) return
                    webSocket.send(AdminMqttCodec.encodeConnect(clientId, 30).toByteString())
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    if (webSocket !== activeWs) return
                    decoder.feed(bytes.toByteArray()).forEach { pkt -> handlePacket(webSocket, pkt) }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (webSocket === activeWs) handleDisconnect()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (webSocket === activeWs) handleDisconnect()
                }
            },
        )
    }

    private fun handlePacket(ws: WebSocket, packet: AdminMqttPacket) {
        when (packet) {
            is AdminMqttPacket.ConnAck -> {
                if (packet.returnCode == 0) {
                    reconnectAttempt = 0
                    _connectionState.value = AdminConnectionState.CONNECTED
                    ws.send(AdminMqttCodec.encodeSubscribe(nextPacketId(), WATCH_TOPICS, 1).toByteString())
                    startKeepAlive(ws)
                    scope.launch { _connectedEvents.emit(Unit) }
                } else {
                    ws.close(1000, "ConnAck ${packet.returnCode}")
                }
            }
            is AdminMqttPacket.Publish -> {
                if (packet.qos == 1 && packet.packetId != null) {
                    ws.send(AdminMqttCodec.encodePubAck(packet.packetId).toByteString())
                }
                scope.launch { _incoming.emit(AdminIncomingPacket(packet.topic, packet.payload)) }
            }
            is AdminMqttPacket.PubAck -> pendingPubAcks.remove(packet.packetId)?.complete(true)
            is AdminMqttPacket.SubAck, AdminMqttPacket.PingResp -> Unit
        }
    }

    private fun startKeepAlive(ws: WebSocket) {
        keepAliveJob?.cancel()
        keepAliveJob = scope.launch {
            while (isActive && activeWs === ws) {
                delay(24_000L)
                if (activeWs === ws) ws.send(AdminMqttCodec.encodePingReq().toByteString())
            }
        }
    }

    private fun handleDisconnect() {
        keepAliveJob?.cancel()
        pendingPubAcks.values.forEach { it.complete(false) }
        pendingPubAcks.clear()
        if (!isNetworkAvailable()) {
            _connectionState.value = AdminConnectionState.OFFLINE
            return
        }
        _connectionState.value = AdminConnectionState.RECONNECTING
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            reconnectAttempt++
            if (reconnectAttempt % 2 == 0 && customBrokerUrl.isBlank()) brokerIndex++
            val backoff = (1_500L * (1 shl reconnectAttempt.coerceAtMost(4))).coerceAtMost(20_000L)
            delay(backoff)
            connectInternal()
        }
    }

    private fun nextPacketId(): Int {
        val v = packetIdGen.getAndIncrement() and 0xFFFF
        return if (v == 0) 1 else v
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun registerNetworkCallback() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching {
            cm.registerNetworkCallback(
                NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        if (_connectionState.value != AdminConnectionState.CONNECTED) {
                            reconnectAttempt = 0
                            forceReconnect()
                        }
                    }

                    override fun onLost(network: Network) {
                        if (!isNetworkAvailable()) _connectionState.value = AdminConnectionState.OFFLINE
                    }
                },
            )
        }
    }
}
