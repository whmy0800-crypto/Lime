package ai.lime.mobile.core

/**
 * Routing policy for LIME's hybrid architecture.
 *
 * Remote generation is never selected merely because the device is online:
 * the current request must carry an explicit cloud-data approval.
 */
enum class AiMode { LOCAL_ONLY, HYBRID }
enum class AiProviderKind { LOCAL, REMOTE }

data class AiRoutingDecision(
    val provider: AiProviderKind,
    val reason: String,
    val approvalRequired: Boolean = false
)

object AiProviderRouter {
    fun decide(
        mode: AiMode,
        isOnline: Boolean,
        remoteConfigured: Boolean,
        cloudDataApprovedForThisRequest: Boolean
    ): AiRoutingDecision {
        if (mode == AiMode.LOCAL_ONLY) {
            return AiRoutingDecision(AiProviderKind.LOCAL, "وضع محلي فقط: لا تُرسل البيانات إلى أي خادم.")
        }
        if (!isOnline) {
            return AiRoutingDecision(AiProviderKind.LOCAL, "لا يوجد اتصال: استخدام النموذج المحلي.")
        }
        if (!remoteConfigured) {
            return AiRoutingDecision(AiProviderKind.LOCAL, "المزوّد السحابي غير مُعدّ: استخدام النموذج المحلي.")
        }
        if (!cloudDataApprovedForThisRequest) {
            return AiRoutingDecision(
                AiProviderKind.LOCAL,
                "يلزم إذن صريح قبل إرسال هذه المحادثة إلى المزوّد السحابي.",
                approvalRequired = true
            )
        }
        return AiRoutingDecision(AiProviderKind.REMOTE, "تمت الموافقة على إرسال هذا الطلب إلى المزوّد السحابي.")
    }
}

/** Provider boundary. Implementations must stream fragments and never log secrets or prompts. */
interface AiProvider {
    val id: String
    suspend fun generate(prompt: String, onToken: (String) -> Unit): AiProviderResult
}

data class AiProviderResult(
    val success: Boolean,
    val error: String? = null
)
