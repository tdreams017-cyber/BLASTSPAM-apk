package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import com.example.core.crypto.BlastCrypto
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

enum class ConnectionState {
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    OFFLINE,
}

data class IncomingRelayMessage(
    val topic: String,
    val payload: ByteArray,
)

class MqttRelayClient(
    private val context: Context,
) {
    companion object {
        private const val TAG = "MqttRelayClient"
        val DEFAULT_BROKERS = listOf(
            "wss://broker.emqx.io:8084/mqtt",
            "wss://broker.hivemq.com:8884/mqtt",
        )
        fun topicForRoom(roomId: String): String =
            if (roomId == "public") "blastspam/v1/rooms/public/events"
            else "blastspam/v1/rooms/priv_$roomId/events"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val okHttpClient = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .connectTimeout(12, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val decoder = MqttStreamDecoder()
    private val packetIdGen = AtomicInteger(1)
    private val pendingPubAcks = ConcurrentHashMap<Int, CompletableDeferred<Boolean>>()
    private val subscribedTopics = ConcurrentHashMap.newKeySet<String>()

    private val _connectionState = MutableStateFlow(ConnectionState.CONNECTING)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _incomingMessages = MutableSharedFlow<IncomingRelayMessage>(extraBufferCapacity = 128)
    val incomingMessages: SharedFlow<IncomingRelayMessage> = _incomingMessages.asSharedFlow()

    private val _connectedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val connectedEvents: SharedFlow<Unit> = _connectedEvents.asSharedFlow()

    @Volatile
    private var activeWebSocket: WebSocket? = null

    @Volatile
    private var customBrokerUrl: String = ""

    @Volatile
    private var brokerIndex = 0

    @Volatile
    private var reconnectAttempt = 0

    @Volatile
    private var started = false

    private var keepAliveJob: Job? = null
    private var reconnectJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    fun start(initialTopics: Set<String>) {
        subscribedTopics.addAll(initialTopics)
        if (started) return
        started = true
        registerNetworkObserver()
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
        runCatching { activeWebSocket?.close(1000, "Reconnect") }
        activeWebSocket = null
        connectInternal()
    }

    fun subscribeTopic(topic: String) {
        val added = subscribedTopics.add(topic)
        if (added && _connectionState.value == ConnectionState.CONNECTED) {
            val pid = nextPacketId()
            sendBinary(MqttWebSocketCodec.encodeSubscribe(pid, listOf(topic), qos = 1))
        }
    }

    fun unsubscribeTopic(topic: String) {
        subscribedTopics.remove(topic)
        if (_connectionState.value == ConnectionState.CONNECTED) {
            val pid = nextPacketId()
            sendBinary(MqttWebSocketCodec.encodeUnsubscribe(pid, listOf(topic)))
        }
    }

    suspend fun publish(topic: String, payload: ByteArray, qos: Int = 1): Boolean {
        if (_connectionState.value != ConnectionState.CONNECTED) return false
        return if (qos == 0) {
            sendBinary(MqttWebSocketCodec.encodePublish(topic, payload, packetId = null, qos = 0))
        } else {
            val pid = nextPacketId()
            val deferred = CompletableDeferred<Boolean>()
            pendingPubAcks[pid] = deferred
            val sent = sendBinary(MqttWebSocketCodec.encodePublish(topic, payload, packetId = pid, qos = 1))
            if (!sent) {
                pendingPubAcks.remove(pid)
                return false
            }
            val acked = withTimeoutOrNull(6_000L) { deferred.await() } ?: false
            pendingPubAcks.remove(pid)
            acked
        }
    }

    private fun currentBrokerUrl(): String {
        val custom = customBrokerUrl
        if (custom.startsWith("wss://")) return custom
        return DEFAULT_BROKERS[brokerIndex % DEFAULT_BROKERS.size]
    }

    private fun connectInternal() {
        if (!isNetworkAvailable()) {
            _connectionState.value = ConnectionState.OFFLINE
            return
        }
        _connectionState.value = if (reconnectAttempt == 0) {
            ConnectionState.CONNECTING
        } else {
            ConnectionState.RECONNECTING
        }

        decoder.reset()
        val url = currentBrokerUrl()
        val request = Request.Builder()
            .url(url)
            .header("Sec-WebSocket-Protocol", "mqtt")
            .build()

        val clientId = "bs_${BlastCrypto.generateEphemeralNonce().take(16)}"
        activeWebSocket = okHttpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (webSocket !== activeWebSocket) return
                    val connectBytes = MqttWebSocketCodec.encodeConnect(clientId, keepAliveSec = 30)
                    webSocket.send(connectBytes.toByteString())
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    if (webSocket !== activeWebSocket) return
                    val packets = decoder.feed(bytes.toByteArray())
                    packets.forEach { packet -> handlePacket(webSocket, packet) }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (webSocket !== activeWebSocket) return
                    handleDisconnect()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (webSocket !== activeWebSocket) return
                    Log.w(TAG, "Relay failure on $url: ${t.message}")
                    handleDisconnect()
                }
            },
        )
    }

    private fun handlePacket(webSocket: WebSocket, packet: MqttPacket) {
        when (packet) {
            is MqttPacket.ConnAck -> {
                if (packet.returnCode == 0) {
                    reconnectAttempt = 0
                    _connectionState.value = ConnectionState.CONNECTED
                    val topics = subscribedTopics.toList()
                    if (topics.isNotEmpty()) {
                        val pid = nextPacketId()
                        webSocket.send(MqttWebSocketCodec.encodeSubscribe(pid, topics, qos = 1).toByteString())
                    }
                    startKeepAlive(webSocket)
                    scope.launch { _connectedEvents.emit(Unit) }
                } else {
                    Log.w(TAG, "MQTT CONNACK rejected: ${packet.returnCode}")
                    webSocket.close(1000, "ConnAck error")
                }
            }
            is MqttPacket.Publish -> {
                if (packet.qos == 1 && packet.packetId != null) {
                    webSocket.send(MqttWebSocketCodec.encodePubAck(packet.packetId).toByteString())
                }
                scope.launch {
                    _incomingMessages.emit(IncomingRelayMessage(packet.topic, packet.payload))
                }
            }
            is MqttPacket.PubAck -> {
                pendingPubAcks.remove(packet.packetId)?.complete(true)
            }
            is MqttPacket.SubAck, MqttPacket.PingResp -> Unit
        }
    }

    private fun startKeepAlive(webSocket: WebSocket) {
        keepAliveJob?.cancel()
        keepAliveJob = scope.launch {
            while (isActive && activeWebSocket === webSocket) {
                delay(24_000L)
                if (activeWebSocket === webSocket) {
                    webSocket.send(MqttWebSocketCodec.encodePingReq().toByteString())
                }
            }
        }
    }

    private fun handleDisconnect() {
        keepAliveJob?.cancel()
        pendingPubAcks.values.forEach { it.complete(false) }
        pendingPubAcks.clear()
        if (!isNetworkAvailable()) {
            _connectionState.value = ConnectionState.OFFLINE
            return
        }
        _connectionState.value = ConnectionState.RECONNECTING
        scheduleReconnect()
    }

    private fun scheduleReconnect() {
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            reconnectAttempt++
            if (reconnectAttempt % 2 == 0 && customBrokerUrl.isBlank()) {
                brokerIndex++
            }
            val backoffMs = (1_500L * (1 shl reconnectAttempt.coerceAtMost(4))).coerceAtMost(20_000L)
            delay(backoffMs)
            connectInternal()
        }
    }

    private fun sendBinary(bytes: ByteArray): Boolean {
        val ws = activeWebSocket ?: return false
        return runCatching { ws.send(bytes.toByteString()) }.getOrDefault(false)
    }

    private fun nextPacketId(): Int {
        val raw = packetIdGen.getAndIncrement() and 0xFFFF
        return if (raw == 0) 1 else raw
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun registerNetworkObserver() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (_connectionState.value == ConnectionState.OFFLINE ||
                    _connectionState.value == ConnectionState.RECONNECTING
                ) {
                    reconnectAttempt = 0
                    forceReconnect()
                }
            }

            override fun onLost(network: Network) {
                if (!isNetworkAvailable()) {
                    _connectionState.value = ConnectionState.OFFLINE
                }
            }
        }
        networkCallback = callback
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, callback)
        }
    }

    fun shutdown() {
        keepAliveJob?.cancel()
        reconnectJob?.cancel()
        runCatching {
            activeWebSocket?.send(MqttWebSocketCodec.encodeDisconnect().toByteString())
            activeWebSocket?.close(1000, "Shutdown")
        }
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        networkCallback?.let { runCatching { cm?.unregisterNetworkCallback(it) } }
    }
}
