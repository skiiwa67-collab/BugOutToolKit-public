package com.skiiwa.bugout

/**
 * vc128 Mesh 3D transport line styles (Da Vinci v1-a B, Saxon H-3): BT dotted [1,2], Wi-Fi solid, Cell dashed [4,2].
 * Style by dash only; colour stays as before. Only live PEER/OTHER lines change; PAIRED_SILENT keeps the offline [8,6]
 * dash (MP-2) and SOS stays solid. Links default to Bluetooth (all MeshLink radios today are BT/BLE); Wi-Fi transfer and the
 * relay mark a peer's active transport in [active].
 */
object Lines128 {
    val active = java.util.concurrent.ConcurrentHashMap<String, MeshUi127.Transport>()
    fun transportOf(peerHex: String): MeshUi127.Transport = active[peerHex] ?: MeshUi127.Transport.BT
    fun styled(lines: List<MeshGraph.LineSpec>): List<MeshGraph.LineSpec> = lines.map { ln ->
        if (ln.style == MeshGraph.LineStyle.PEER || ln.style == MeshGraph.LineStyle.OTHER) ln.copy(dash = transportOf(ln.to.hex).dash) else ln }
}
