package com.modudock.app.net

import android.content.Context
import android.net.ConnectivityManager
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.Collections
import java.util.Locale

/**
 * Endereço deste celular na rede local.
 *
 * O pareamento só funciona se o PC alcançar este IP, então mostrá-lo na tela
 * separa "o app errou" de "as duas redes são diferentes" — que é o caso comum
 * de PC no cabo e celular no wi-fi de outra faixa.
 */
object NetInfo {
    /** IP, prefixo e gateway do link wi-fi, como o Android os vê. */
    data class LocalNet(
        val ip: String,
        val prefix: Int,
        val gateway: String,
        val iface: String,
    ) {
        /** "192.168.1.6 (gw 192.168.1.1)" ou só o IP quando não há gateway. */
        fun label(): String = if (gateway.isBlank()) ip else "$ip (gw $gateway)"
    }

    fun localNet(context: Context? = null): LocalNet? {
        val nic = wifiInterface() ?: return null

        val link = nic.interfaceAddresses.firstOrNull { entry ->
            val address = entry.address
            address is Inet4Address && !address.isLoopbackAddress && !address.isLinkLocalAddress
        } ?: return null

        val ip = link.address.hostAddress ?: return null
        val prefix = link.networkPrefixLength.toInt().takeIf { it in 1..32 } ?: 24

        return LocalNet(ip = ip, prefix = prefix, gateway = gatewayOf(context, nic.name), iface = nic.name)
    }

    fun localIpv4(): String = localNet(null)?.ip.orEmpty()

    /** "192.168.1.23" ou "este celular está em 192.168.1.23". */
    fun localSubnetLabel(): String {
        val ip = localIpv4()
        if (ip.isBlank()) return ""
        return "este celular está em $ip"
    }

    /** Mesma sub-rede segundo o prefixo do wi-fi (não só o mesmo "192.168.x"). */
    fun sameSubnet(a: String, b: String, prefix: Int): Boolean {
        val left = ipv4ToLong(a) ?: return false
        val right = ipv4ToLong(b) ?: return false
        val mask = if (prefix >= 32) 0xFFFFFFFFL else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
        return (left and mask) == (right and mask)
    }

    /**
     * Alcance de camada 3 até [host]: conexão aceita **ou** recusada contam —
     * recusa prova que o host respondeu, só não tem serviço naquela porta.
     */
    fun reachable(host: String, port: Int, timeoutMs: Int = 900): Boolean {
        if (host.isBlank()) return false

        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        } catch (error: ConnectException) {
            val message = error.message.orEmpty().lowercase(Locale.US)
            message.contains("refused")
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Texto exibido quando nenhum endereço do PC respondeu.
     *
     * Distingue as duas causas que existem de verdade neste cenário:
     *  - o celular está em outra faixa (outro roteador, repetidor em modo
     *    roteador, rede de visitantes);
     *  - o celular está na mesma faixa, o roteador responde, mas o PC no cabo
     *    não: a ONT isola o wi-fi do resto da rede local ("Isolamento SSID"
     *    nas ONTs ZTE, como a F670L).
     */
    fun unreachableHint(targets: List<String>, port: Int, context: Context?): String {
        val net = localNet(context)
        val list = targets.joinToString(", ")
        val head = "Nenhum ModuDock respondeu em $list:$port."
        if (net == null) return "$head Confira se o wi-fi está ligado."

        val sameNetwork = targets.any { sameSubnet(it, net.ip, net.prefix) }
        val gatewayAnswers = net.gateway.isNotBlank() && reachable(net.gateway, 80)

        return when {
            sameNetwork && gatewayAnswers -> buildString {
                append(head)
                append(" O celular está em ${net.label()} e o roteador responde,")
                append(" mas o PC não: o roteador está isolando o wi-fi do resto da")
                append(" rede local. Na ONT F670L desligue Rede Local → WLAN →")
                append(" WLAN Básica → «Isolamento SSID» (2.4 e 5 GHz).")
            }

            sameNetwork -> buildString {
                append(head)
                append(" O celular está em ${net.label()} e nem o roteador respondeu:")
                append(" confira se o wi-fi tem internet ou se pede login.")
            }

            else -> buildString {
                append(head)
                append(" Este celular está em ${net.label()}, em outra faixa: o PC e o")
                append(" celular precisam estar na mesma rede (sem repetidor em modo")
                append(" roteador e sem rede de visitantes).")
            }
        }
    }

    /* ---------------------------------------------------------- internos */

    private fun wifiInterface(): NetworkInterface? {
        var fallback: NetworkInterface? = null

        for (nic in Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!nic.isUp || nic.isLoopback) continue

            val name = nic.name.lowercase(Locale.US)
            val isWifi = name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("wifi")
            val hasIpv4 = nic.interfaceAddresses.any { it.address is Inet4Address }
            if (!hasIpv4) continue
            if (isWifi) return nic
            if (fallback == null && !name.startsWith("rmnet") && !name.startsWith("ccmni")) {
                fallback = nic
            }
        }

        return fallback
    }

    @Suppress("DEPRECATION")
    private fun gatewayOf(context: Context?, iface: String): String {
        if (context == null) return ""

        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return ""

        val networks = runCatching {
            manager.allNetworks.toList().ifEmpty { listOfNotNull(manager.activeNetwork) }
        }.getOrDefault(emptyList())

        for (network in networks) {
            val properties = manager.getLinkProperties(network) ?: continue
            if (properties.interfaceName != iface) continue

            val gateway = properties.routes
                .firstOrNull { it.isDefaultRoute }
                ?.gateway

            if (gateway is Inet4Address && !gateway.isLinkLocalAddress) {
                return gateway.hostAddress.orEmpty()
            }
        }

        return ""
    }

    private fun ipv4ToLong(value: String): Long? {
        val parts = value.split('.')
        if (parts.size != 4) return null

        var result = 0L
        for (part in parts) {
            val octet = part.toIntOrNull() ?: return null
            if (octet !in 0..255) return null
            result = (result shl 8) or octet.toLong()
        }

        return result
    }
}
