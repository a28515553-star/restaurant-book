package com.ibrahim.restaurantscreens

import java.net.Inet4Address
import java.net.NetworkInterface

/** What the phone and the screens agree on. */
object Protocol {
    /** Every screen listens here, so a screen can also be added by its IP address alone. */
    const val HTTP_PORT = 8090
    /** The phone shouts on this port and every screen on the Wi-Fi answers with its name. */
    const val DISCOVERY_PORT = 47800
    const val DISCOVERY_ASK = "RESTAURANT_SCREENS?"
    const val KEY_HEADER = "x-key"
}

/** This device's addresses on the local network, for the screen to show. */
fun localIpAddresses(): List<String> = try {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback }
        .flatMap { it.inetAddresses.toList() }
        .filterIsInstance<Inet4Address>()
        .filter { it.isSiteLocalAddress }
        .mapNotNull { it.hostAddress }
} catch (e: Exception) {
    emptyList()
}
