package ai.lime.mobile.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiProviderRouterTest {
    @Test fun localOnlyNeverRoutesToCloud() {
        val result = AiProviderRouter.decide(AiMode.LOCAL_ONLY, true, true, true)
        assertEquals(AiProviderKind.LOCAL, result.provider)
        assertFalse(result.approvalRequired)
    }

    @Test fun offlineHybridFallsBackToLocal() {
        val result = AiProviderRouter.decide(AiMode.HYBRID, false, true, true)
        assertEquals(AiProviderKind.LOCAL, result.provider)
    }

    @Test fun missingRemoteConfigurationUsesLocal() {
        val result = AiProviderRouter.decide(AiMode.HYBRID, true, false, true)
        assertEquals(AiProviderKind.LOCAL, result.provider)
    }

    @Test fun cloudRequiresPerRequestApproval() {
        val result = AiProviderRouter.decide(AiMode.HYBRID, true, true, false)
        assertEquals(AiProviderKind.LOCAL, result.provider)
        assertTrue(result.approvalRequired)
    }

    @Test fun approvedOnlineRequestCanUseRemote() {
        val result = AiProviderRouter.decide(AiMode.HYBRID, true, true, true)
        assertEquals(AiProviderKind.REMOTE, result.provider)
        assertFalse(result.approvalRequired)
    }
}
