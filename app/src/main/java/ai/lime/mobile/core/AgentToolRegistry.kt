package ai.lime.mobile.core

import ai.lime.mobile.data.LocalDatabase

data class ToolResult(
    val success: Boolean,
    val message: String
)

sealed class ToolExecution {
    data class Completed(val result: ToolResult) : ToolExecution()
    data class AwaitingApproval(val requestId: Long, val title: String) : ToolExecution()
    data class Rejected(val reason: String) : ToolExecution()
}

interface LimeTool {
    val action: AgentAction
    fun execute(input: String): ToolResult
}

/**
 * Explicit allowlist for agent capabilities.
 * Unknown tools are rejected. Risky tools are queued and never run here.
 */
class AgentToolRegistry(
    private val database: LocalDatabase
) {
    private val tools = linkedMapOf<String, LimeTool>()

    fun register(tool: LimeTool) {
        require(tool.action.id.isNotBlank()) { "Tool id cannot be blank" }
        tools[tool.action.id] = tool
    }

    fun availableTools(): List<AgentAction> = tools.values.map { it.action }

    fun execute(toolId: String, input: String): ToolExecution {
        val tool = tools[toolId]
            ?: return ToolExecution.Rejected("Tool is not allowlisted")

        if (AgentPolicy.requiresApproval(tool.action)) {
            val requestId = database.createApproval(
                title = tool.action.title,
                details = "Tool: ${tool.action.id}\nInput: ${input.take(2000)}"
            )
            return ToolExecution.AwaitingApproval(requestId, tool.action.title)
        }

        return try {
            val result = tool.execute(input)
            database.recordAction(
                action = "Tool: ${tool.action.id}",
                outcome = if (result.success) "SUCCESS" else "FAILED"
            )
            ToolExecution.Completed(result)
        } catch (exception: Exception) {
            database.recordAction(
                action = "Tool: ${tool.action.id}",
                outcome = "ERROR:${exception.javaClass.simpleName}"
            )
            ToolExecution.Completed(
                ToolResult(false, "Tool execution failed safely.")
            )
        }
    }
}
