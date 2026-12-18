package ai.lime.mobile.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentPolicyTest {
    @Test
    fun localReadCanRunWithoutApproval() {
        val action = AgentAction("read", "Read local knowledge", ActionRisk.LOCAL_READ)
        assertFalse(AgentPolicy.requiresApproval(action))
        assertTrue(AgentPolicy.canRunAutomatically(action))
    }

    @Test
    fun localWriteCanRunWithoutExternalApproval() {
        val action = AgentAction("save", "Save local note", ActionRisk.LOCAL_WRITE)
        assertFalse(AgentPolicy.requiresApproval(action))
    }

    @Test
    fun externalOrDestructiveActionRequiresApproval() {
        val action = AgentAction("send", "Send a message", ActionRisk.EXTERNAL_OR_DESTRUCTIVE)
        assertTrue(AgentPolicy.requiresApproval(action))
        assertFalse(AgentPolicy.canRunAutomatically(action))
    }
}
