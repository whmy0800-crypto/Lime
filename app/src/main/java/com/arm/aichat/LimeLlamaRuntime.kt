package com.arm.aichat

import android.content.Context
import com.arm.aichat.InferenceEngine.State
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.io.File

/**
 * LIME-owned lifecycle facade over the pinned llama.cpp Android JNI binding.
 * All model files must already be verified and stored in app-private storage.
 */
class LimeLlamaRuntime(context: Context) {
    private val engine = AiChat.getInferenceEngine(context.applicationContext)

    suspend fun loadModel(modelPath: String, systemPrompt: String) {
        require(modelPath.isNotBlank()) { "Model path is empty" }
        val modelFile = File(modelPath)
        require(modelFile.isFile && modelFile.canRead()) { "ملف النموذج غير موجود أو لا يمكن قراءته." }
        var ready = engine.state.first { it is State.Initialized || it is State.Error }
        if (ready is State.Error) {
            // A previous model attempt may have failed. Reset the engine before retrying.
            engine.cleanUp()
            ready = engine.state.first { it is State.Initialized || it is State.Error }
            if (ready is State.Error) throw ready.exception
        }
        engine.loadModel(modelPath)
        engine.setSystemPrompt(systemPrompt)
    }

    fun generate(message: String, maxTokens: Int = 160): Flow<String> {
        require(message.isNotBlank()) { "Message is empty" }
        return engine.sendUserPrompt(message, maxTokens)
    }

    fun isModelReady(): Boolean = engine.state.value is State.ModelReady

    fun state() = engine.state

    fun unload() {
        if (engine.state.value is State.ModelReady || engine.state.value is State.Error) {
            engine.cleanUp()
        }
    }

    fun close() = engine.destroy()
}
