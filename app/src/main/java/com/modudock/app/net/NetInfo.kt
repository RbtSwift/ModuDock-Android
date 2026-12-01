package com.modudock.app.net

import java.net.Inet4Address
import java.net.NetworkInterface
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
    fun localIpv4(): String {
        runCatching {
            val found = mutableListOf<String>()

            for (nic in Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nic.isUp || nic.isLoopback) continue

                val name = nic.name.lowercase(Locale.US)
                if (!name.startsWith("wlan") && !name.startsWith("ap") && !name.startsWith("wifi")) {
                    continue
                }

                for (address in nic.interfaceAddresses) {
                    val ip = address.address
                    if (ip !is Inet4Address || ip.isLoopbackAddress || ip.isLinkLocalAddress) continue
                    ip.hostAddress?.let { found += it }
                }
            }

            return found.firstOrNull().orEmpty()
        }

        return ""
    }

    /** "192.168.1.23" ou "192.168.1.23 / 24" quando a máscara existe. */
    fun localSubnetLabel(): String {
        val ip = localIpv4()
        if (ip.isBlank()) return ""
        return "este celular está em $ip"
    }
}
