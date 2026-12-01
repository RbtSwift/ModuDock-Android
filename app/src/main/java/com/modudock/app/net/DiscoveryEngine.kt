package com.modudock.app.net

import android.content.Context
import android.net.wifi.WifiManager
import com.modudock.app.data.BatterySnapshot
import com.modudock.app.data.Peer
import com.modudock.app.data.Protocol
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.InterfaceAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.util.Collections
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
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
 *  - socket datagrama na porta 53319, no grupo multicast `224.0.0.167` ligado
 *    à interface Wi‑Fi (é por ela que o celular fala);
 *  - anúncio a cada 5 s no multicast, no broadcast global e no broadcast de
 *    cada sub-rede — o roteador pode filtrar um deles, não todos;
 *  - varredura da sub-rede local: um `modudock.discover` direto para cada IP
 *    do /24, que encontra o PC mesmo quando o multicast e o broadcast são
 *    bloqueados (o PC responde em unicast);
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

    private data class LocalInterface(
        val name: String,
        val address: InetAddress,
        val prefix: Int,
        val broadcast: InetAddress?,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val peers = linkedMapOf<String, Peer>()
    private var socket: MulticastSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var receiveJob: Job? = null
    private val lastSweep = AtomicLong(0L)

    @Volatile
    private var interfaces: List<LocalInterface> = emptyList()

    @Volatile
    private var interfacesAt = 0L

    fun start() {
        if (socket != null) return

        val opened = try {
            MulticastSocket(Protocol.UDP_PORT).apply {
                broadcast = true
                timeToLive = 4
            }
        } catch (_: Exception) {
            listener.onError("A porta UDP ${Protocol.UDP_PORT} está ocupada.")
            return
        }

        val local = localInterfaces()
        val preferred = local.firstOrNull { wireless(it.name) } ?: local.firstOrNull()
        val preferredNic = preferred?.let { runCatching { NetworkInterface.getByName(it.name) }.getOrNull() }

        runCatching { opened.networkInterface = preferredNic }

        try {
            opened.joinGroup(
                InetSocketAddress(Protocol.MULTICAST_GROUP, Protocol.UDP_PORT),
                preferredNic,
            )
        } catch (_: Exception) {
            // Sem multicast ainda valem o broadcast e a varredura da sub-rede.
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
        broadcast(packet)
        sweepSubnet()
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
        broadcast(packet)
    }

    /** Multicast + broadcast global + broadcast de cada interface. */
    private fun broadcast(packet: JSONObject) {
        val targets = linkedSetOf(Protocol.MULTICAST_GROUP, Protocol.BROADCAST_ADDRESS)
        localInterfaces().forEach { iface ->
            iface.broadcast?.hostAddress?.let { targets += it }
        }

        for (target in targets) {
            runCatching { send(packet, InetAddress.getByName(target)) }
        }
    }

    /**
     * Fallback quando multicast/broadcast são filtrados: pergunta, em unicast,
     * para cada IP do /24 de cada interface. O PC responde com o anúncio.
     */
    private fun sweepSubnet() {
        val now = System.currentTimeMillis()
        val last = lastSweep.get()
        if (now - last < SWEEP_INTERVAL_MS) return
        if (!lastSweep.compareAndSet(last, now)) return

        val packet = Protocol.discover(selfId)
        for (iface in localInterfaces()) {
            val self = iface.address.hostAddress ?: continue
            val parts = self.split('.')
            if (parts.size != 4) continue

            val prefix = "${parts[0]}.${parts[1]}.${parts[2]}"
            for (host in 1..254) {
                val candidate = "$prefix.$host"
                if (candidate == self) continue
                runCatching { send(packet, InetAddress.getByName(candidate)) }
            }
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

    /** Interfaces IPv4 ativas (Wi‑Fi primeiro), recalculadas a cada 5 s. */
    private fun localInterfaces(): List<LocalInterface> {
        val now = System.currentTimeMillis()
        val cached = interfaces
        if (cached.isNotEmpty() && now - interfacesAt < 5_000) return cached

        val found = mutableListOf<LocalInterface>()
        runCatching {
            for (nic in Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nic.isUp || nic.isLoopback) continue

                val name = nic.name.lowercase(Locale.US)
                if (name.startsWith("rmnet") || name.startsWith("ccmni")) continue
                if (name.startsWith("p2p") || name.startsWith("dummy")) continue
                if (name.startsWith("tun") || name.startsWith("tap") || name.startsWith("v4-")) continue

                for (address in nic.interfaceAddresses) {
                    val ip = address.address
                    if (ip !is Inet4Address || ip.isLoopbackAddress || ip.isLinkLocalAddress) continue

                    found += LocalInterface(
                        name = name,
                        address = ip,
                        prefix = address.networkPrefixLength.toInt(),
                        broadcast = broadcastOf(address),
                    )
                }
            }
        }

        val sorted = found.sortedBy { if (wireless(it.name)) 0 else 1 }
        interfaces = sorted
        interfacesAt = now
        return sorted
    }

    private fun broadcastOf(address: InterfaceAddress): InetAddress? =
        address.broadcast ?: address.address.takeIf { it is Inet4Address }?.let {
            val octets = it.address
            val mask = -1 shl (32 - address.networkPrefixLength.toInt())
            val value = ((octets[0].toInt() and 0xFF) shl 24) or
                ((octets[1].toInt() and 0xFF) shl 16) or
                ((octets[2].toInt() and 0xFF) shl 8) or
                (octets[3].toInt() and 0xFF)
            val broadcast = value or mask.inv()
            runCatching {
                InetAddress.getByAddress(
                    byteArrayOf(
                        ((broadcast ushr 24) and 0xFF).toByte(),
                        ((broadcast ushr 16) and 0xFF).toByte(),
                        ((broadcast ushr 8) and 0xFF).toByte(),
                        (broadcast and 0xFF).toByte(),
                    ),
                )
            }.getOrNull()
        }

    private fun wireless(name: String): Boolean =
        name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("wifi")

    private companion object {
        const val SWEEP_INTERVAL_MS = 20_000L
    }
}
