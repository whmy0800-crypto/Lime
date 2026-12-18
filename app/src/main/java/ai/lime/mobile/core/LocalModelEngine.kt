package ai.lime.mobile.core

/**
 * Stable boundary between LIME's chat/agent logic and a replaceable on-device
 * inference runtime (planned first adapter: llama.cpp Android + GGUF).
 *
 * No engine is bundled or claimed to be operational by this interface alone.
 */
enum class EngineState {
    NOT_INSTALLED,
    MODEL_NOT_SELECTED,
    READY,
    LOADING,
    GENERATING,
    ERROR
}

data class EngineStatus(
    val state: EngineState,
    val modelName: String? = null,
    val detail: String = ""
)

data class EngineResponse(
    val success: Boolean,
    val text: String,
    val error: String? = null
)

interface LocalModelEngine {
    fun status(): EngineStatus

    /** Loads a model already stored inside app-managed storage. */
    fun load(modelPath: String): EngineResponse

    /** Generates text and optionally streams newly generated fragments. */
    fun generate(prompt: String, onToken: ((String) -> Unit)? = null): EngineResponse

    fun unload()
}

/** Safe default until a real native inference adapter is integrated. */
class UnavailableLocalModelEngine : LocalModelEngine {
    override fun status() = EngineStatus(
        state = EngineState.NOT_INSTALLED,
        detail = "لم يتم تثبيت محرك الذكاء الاصطناعي المحلي بعد."
    )

    override fun load(modelPath: String) = EngineResponse(
        success = false,
        text = "",
        error = "محرك النموذج المحلي غير مربوط في هذه النسخة."
    )

    override fun generate(prompt: String, onToken: ((String) -> Unit)?) =
        EngineResponse(
            success = false,
            text = "",
            error = "محرك النموذج المحلي غير متاح حالياً."
        )

    override fun unload() = Unit
}
