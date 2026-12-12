package com.justnpcx.starveil.core.model

/**
 * The exact strings on a profile that must not leave the device in a report.
 *
 * The report's redactor already removes addresses, links, UUIDs and
 * credential-shaped text, but a finding can quote a value in a form those
 * patterns miss — a server name that is not a host name, for instance. This
 * list is the second pass, and it is built from the model rather than from
 * the link text so a protocol added later is covered by its settings type.
 */
fun Profile.secretValues(): List<String> = buildList {
    add(server)
    when (val s = settings) {
        is VlessSettings -> add(s.uuid)
        is VmessSettings -> add(s.uuid)
        is TrojanSettings -> add(s.password)
        is ShadowsocksSettings -> add(s.password)
        is Hysteria2Settings -> {
            add(s.password)
            s.obfs?.let { add(it.password) }
        }
        is TuicSettings -> {
            add(s.uuid)
            add(s.password)
        }
        is WireGuardSettings -> {
            add(s.privateKey)
            s.peers.forEach { peer ->
                add(peer.publicKey)
                peer.preSharedKey?.let { add(it) }
            }
        }
        else -> Unit
    }
}
