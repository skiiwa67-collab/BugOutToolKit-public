package com.skiiwa.bugout

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import java.net.InetSocketAddress

/** vc128 NSD (mDNS) discovery for Wi-Fi transfer, LAN only. The service name carries no personal data. */
class XferNsd128(ctx: Context) {
    private val nsd = ctx.getSystemService(Context.NSD_SERVICE) as NsdManager
    private var reg: NsdManager.RegistrationListener? = null; private var disc: NsdManager.DiscoveryListener? = null

    fun advertise(port: Int) { stop(); val info = NsdServiceInfo().apply { serviceName = "BugOutToolKit"; serviceType = WifiXfer127.SERVICE; this.port = port }
        reg = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) {}; override fun onRegistrationFailed(i: NsdServiceInfo, e: Int) {}
            override fun onServiceUnregistered(i: NsdServiceInfo) {}; override fun onUnregistrationFailed(i: NsdServiceInfo, e: Int) {} }
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, reg) }

    /** Calls [found] once per resolved sender. */
    fun discover(found: (InetSocketAddress) -> Unit) { stop()
        disc = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(t: String) {}; override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, e: Int) {}; override fun onStopDiscoveryFailed(t: String, e: Int) {}
            override fun onServiceLost(i: NsdServiceInfo) {}
            @Suppress("DEPRECATION") override fun onServiceFound(i: NsdServiceInfo) { if (!i.serviceType.startsWith("_btkxfer")) return
                nsd.resolveService(i, object : NsdManager.ResolveListener { override fun onResolveFailed(i: NsdServiceInfo, e: Int) {}
                    override fun onServiceResolved(r: NsdServiceInfo) { val h = r.host ?: return; found(InetSocketAddress(h, r.port)) } }) } }
        nsd.discoverServices(WifiXfer127.SERVICE, NsdManager.PROTOCOL_DNS_SD, disc) }

    fun stop() { reg?.let { runCatching { nsd.unregisterService(it) } }; reg = null; disc?.let { runCatching { nsd.stopServiceDiscovery(it) } }; disc = null }
}
