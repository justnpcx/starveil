package com.justnpcx.starveil.feature.ssh.forward

enum class ForwardRunState { STOPPED, ACTIVE, ERROR }

data class ForwardRuleStatus(
    val ruleUuid: String,
    val hostUuid: String,
    val state: ForwardRunState,
    val boundHost: String? = null,
    val boundPort: Int? = null,
    val errorCode: String? = null,
    val errorDetail: String? = null,
)

object ForwardErrors {
    const val PORT_IN_USE = "port_in_use"
    const val REMOTE_DENIED = "remote_denied"
    const val FAILED = "failed"
}
