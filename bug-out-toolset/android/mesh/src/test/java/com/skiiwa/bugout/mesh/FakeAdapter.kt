package com.skiiwa.bugout.mesh

/**
 * 0.6.88 no-fakes: moved here from mesh main (a move, not a delete). Node has no fake default any more, so tests
 * that build a Node without adapters use [Node] below, which wires the three fakes explicitly.
 */
/** In-memory adapter for tests and drills (Helios FakeBLE / FakeWiFi / FakeCell). */
open class FakeAdapter(val node: Node, override val name: String, override val maxPayload: Int, override var cost: Double) : RadioAdapter, DrillDown {
    override var up = true; val links = LinkedHashSet<Node>(); var sent = 0
    /** 0.6.35: like a real radio driver, a fake can report last-seen on rx. Off by default so the core is shown never to invent it (rd2b). */
    var reportsLastSeen = false
    override fun isAvailable() = up
    override fun peersVisible(): List<String> = links.filter { up && it.adapters.getValue(name).let { a -> a is FakeAdapter && a.up } }.map { it.name }
    override fun send(frame: ByteArray, peer: String): Boolean {
        if (!(up && peer in peersVisible())) return false
        check(frame.size <= maxPayload) { "frame above maxPayload" }
        sent++; node.net!!.deliver(peer, name, frame); return true
    }
    override fun onReceive(frame: ByteArray, now: Long) { if (reportsLastSeen && up) node.statsFor(name).lastPeerSeenMs = now * 1000; node.onFrame(name, frame, now) }
}
val FAKES: (Node) -> List<RadioAdapter> = { listOf(FakeAdapter(it, "BLE", 512, 1.0), FakeAdapter(it, "WIFI", 4096, 3.0), FakeAdapter(it, "CELL", 16384, 5.0)) }
/** Test-only factory: the pre-0.6.88 default (BLE/WIFI/CELL fakes), now explicit. */
fun Node(name: String, net: Net?, cfg: MeshConfig = CONFIG, mode: String = "normal", known: Collection<ByteArray> = emptyList()): Node =
    Node(name, net, cfg, mode, known, adapterFactory = FAKES)
fun Net.link(a: Node, b: Node, radios: List<String> = CHAIN) { for (r in radios) { (a.adapters.getValue(r) as FakeAdapter).links += b; (b.adapters.getValue(r) as FakeAdapter).links += a } }
