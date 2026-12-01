package com.modudock.app.net

import android.content.Context
import android.net.wifi.WifiManager
import com.modudock.app.data.BatterySnapshot
import com.modudock.app.data.Peer
import com.modudock.app.data.Protocol
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Descoberta UDP do protocolo:
 *
 *  - socket datagrama em `0.0.0.0:53319`, dentro do grupo multicast
 *    `224.0.0.167` e com broadcast em `255.255.255.255`;
 *  - anúncio a cada 5 s, no mesmo formato do desktop;
 *  - quem não fala há 20 s sai da lista;
 *  - o IP confiável é o do próprio socket, nunca o campo do JSON.
 */
class DiscoveryEngine(
    private val context: Context,
    private val selfId: String,
    private val selfName: String,
    private val battery: () -> BatterySnapshot,
    private val listener: Listener,
) {
    interface Listener {
        fun onPeers(peers: List<Peer>)
        fun onError(message: String)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val peers = linkedMapOf<String, Peer>()
    private var socket: MulticastSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var receiveJob: Job? = null

    fun start() {
        if (socket != null) return

        val opened = try {
            MulticastSocket(Protocol.UDP_PORT).apply {
                broadcast = true
                timeToLive = 1
            }
        } catch (error: Exception) {
            listener.onError("A porta UDP ${Protocol.UDP_PORT} está ocupada.")
            return
        }

        try {
            opened.joinGroup(
                InetSocketAddress(Protocol.MULTICAST_GROUP, Protocol.UDP_PORT),
                null,
            )
        } catch (_: Exception) {
            // Sem multicast ainda vale o broadcast; o desktop faz o mesmo.
        }

        socket = opened

        // O Android filtra multicast sem o lock, mesmo com o socket no grupo.
        runCatching {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifi?.createMulticastLock("modudock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }

        receiveJob = scope.launch { receiveLoop(opened) }
        scope.launch { announceLoop() }
        scope.launch { pruneLoop() }
    }

    fun refresh() {
        val packet = Protocol.discover(selfId)
        send(packet, InetAddress.getByName(Protocol.MULTICAST_GROUP))
        send(packet, InetAddress.getByName(Protocol.BROADCAST_ADDRESS))
    }

    fun stop() {
        receiveJob?.cancel()
        receiveJob = null
        scope.cancel()

        runCatching { socket?.close() }
        socket = null
        runCatching { multicastLock?.release() }
        multicastLock = null
        peers.clear()
    }

    private suspend fun receiveLoop(opened: MulticastSocket) {
        val buffer = ByteArray(Protocol.MAX_JSON_BYTES)

        while (scope.isActive) {
            val datagram = DatagramPacket(buffer, buffer.size)
            val received = try {
                opened.receive(datagram)
                true
            } catch (_: Exception) {
                if (!scope.isActive) return
                delay(400)
                false
            }
            if (!received) continue

            val raw = String(datagram.data, 0, datagram.length, Charsets.UTF_8)
            val sender = datagram.address?.hostAddress.orEmpty()
            handle(raw, sender)
        }
    }

    private suspend fun announceLoop() {
        announce()

        while (scope.isActive) {
            delay(Protocol.ANNOUNCE_INTERVAL_MS)
            announce()
        }
    }

    private suspend fun pruneLoop() {
        while (scope.isActive) {
            delay(5_000)
            prune()
        }
    }

    private fun announce() {
        val packet = Protocol.announce(
            id = selfId,
            name = selfName,
            port = Protocol.SERVER_PORT,
            battery = battery(),
        )
        runCatching {
            send(packet, InetAddress.getByName(Protocol.MULTICAST_GROUP))
            send(packet, InetAddress.getByName(Protocol.BROADCAST_ADDRESS))
        }
    }

    private fun send(packet: JSONObject, address: InetAddress, port: Int = Protocol.UDP_PORT) {
        val active = socket ?: return
        val bytes = packet.toString().toByteArray(Charsets.UTF_8)
        runCatching {
            active.send(DatagramPacket(bytes, bytes.size, address, port))
        }
    }

    private fun handle(raw: String, sender: String) {
        val packet = Protocol.parse(raw) ?: return
        val id = packet.optString("id")
        if (id.contentEquals(selfId)) return

        when (packet.optString("t")) {
            Protocol.Msg.DISCOVER -> {
                if (sender.isBlank()) return
                val reply = Protocol.announce(selfId, selfName, Protocol.SERVER_PORT, battery())
                runCatching { send(reply, InetAddress.getByName(sender)) }
            }

            Protocol.Msg.ANNOUNCE -> {
                if (id.isBlank()) return
                val known = peers[id]
                val host = sender.ifBlank { known?.host.orEmpty() }
                if (host.isBlank()) return

                val peer = Peer(
                    id = id,
                    name = packet.optString("name").ifBlank { "Computador" }.take(64),
                    host = host,
                    port = packet.optInt("port", Protocol.SERVER_PORT).takeIf { it in 1..65535 }
                        ?: Protocol.SERVER_PORT,
                    type = packet.optString("type").ifBlank { "desktop" },
                    batteryLevel = packet.optJSONObject("battery")?.let { json ->
                        if (json.has("level")) json.optInt("level") else null
                    },
                    charging = packet.optJSONObject("battery")?.optBoolean("charging") ?: false,
                    lastSeen = System.currentTimeMillis(),
                )

                peers[id] = peer
                if (known == null || known.host != peer.host || known.port != peer.port || known.name != peer.name) {
                    publish()
                }
            }
        }
    }

    private fun prune() {
        val limit = System.currentTimeMillis() - Protocol.PEER_TTL_MS
        var changed = false

        val iterator = peers.entries.iterator()
        while (iterator.hasNext()) {
            val peer = iterator.next().value
            if (peer.lastSeen >= limit) continue
            iterator.remove()
            changed = true
        }

        if (changed) publish()
    }

    private fun publish() {
        val list = peers.values.sortedBy { it.name.lowercase() }
        listener.onPeers(list)
    }
}
