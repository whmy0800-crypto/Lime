package ai.lime.mobile.core

/**
 * Central permission gate for future agent tools.
 * Tools must call requiresApproval before performing an action.
 */
enum class ActionRisk {
    LOCAL_READ,
    LOCAL_WRITE,
    EXTERNAL_OR_DESTRUCTIVE
}

data class AgentAction(
    val id: String,
    val title: String,
    val risk: ActionRisk
)

object AgentPolicy {
    fun requiresApproval(action: AgentAction): Boolean =
        action.risk == ActionRisk.EXTERNAL_OR_DESTRUCTIVE

    fun canRunAutomatically(action: AgentAction): Boolean =
        !requiresApproval(action)
}
