package dev.jarvis.assistant.net

import android.net.ConnectivityManager
import android.net.Network

/**
 * The platform-backed [NetworkStateSource] (H1a-3b-3). It is the only file in net/ that imports
 * android types. It reads the default network and that network's link properties from a
 * [ConnectivityManager] on every call, with no callback and no listener.
 *
 * Tokens. [NetworkToken] keeps its handle private, so this class keeps its own record of the
 * platform [Network] behind each token it handed out. The record is a small least-recently-used map
 * of at most [MAX_KNOWN] entries. Equal networks share one entry, so its size follows the number of
 * distinct networks seen and not the number of calls. Nothing is cleared from outside, and entries
 * hold platform handles only, never addresses or names.
 *
 * Outcomes the snapshot logic turns into a stop:
 * - A token with no record (evicted, or never issued here) gives null from [linkState].
 * - A network for which the platform has no link properties gives null from [linkState].
 * - Any exception from the platform propagates unchanged and is treated as an unavailable state.
 * A null therefore fails closed. A lookup miss can stop a request that was in order. It cannot let
 * one through.
 *
 * Limits, stated plainly. Nothing in this stage runs this class: the JVM tests have no Android
 * runtime, so the map, its eviction, the field mapping and the claim that a platform network handle
 * compares equal for the same network across a reconnect (assumption A-N2) have no evidence yet.
 * They stay unverified until a device is used. Nothing calls this class.
 */
internal class AndroidNetworkSnapshot(private val connectivity: ConnectivityManager) : NetworkStateSource {

    private val known = object : LinkedHashMap<NetworkToken, Network>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<NetworkToken, Network>?): Boolean =
            size > MAX_KNOWN
    }

    override fun activeNetwork(): NetworkToken? {
        val network = connectivity.activeNetwork ?: return null
        val token = NetworkToken(network)
        synchronized(known) { known[token] = network }
        return token
    }

    override fun linkState(network: NetworkToken): LinkState? {
        val handle = synchronized(known) { known[network] } ?: return null
        val properties = connectivity.getLinkProperties(handle) ?: return null
        return LinkState(
            interfaceName = properties.interfaceName,
            dnsServers = properties.dnsServers.map {
                it.hostAddress ?: throw IllegalStateException("a DNS server has no host address")
            },
            privateDnsActive = properties.isPrivateDnsActive,
            privateDnsServerName = properties.privateDnsServerName,
        )
    }

    private companion object {
        const val MAX_KNOWN = 8
    }
}
