package ai.lime.mobile.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URI

/** OpenAI-compatible HTTPS chat-completions provider with SSE token streaming. */
class OpenAiCompatibleProvider(
    private val endpoint: String,
    private val model: String,
    private val apiKey: String,
    override val id: String = "openai-compatible"
) : AiProvider {
    init {
        val parsedEndpoint = runCatching { URI(endpoint.trim()) }.getOrNull()
        require(
            parsedEndpoint != null &&
                parsedEndpoint.scheme?.equals("https", ignoreCase = true) == true &&
                !parsedEndpoint.host.isNullOrBlank() &&
                parsedEndpoint.userInfo == null &&
                parsedEndpoint.query == null &&
                parsedEndpoint.fragment == null
        ) {
            "يجب أن يكون عنوان المزوّد HTTPS صالحاً ومن دون بيانات دخول مضمّنة أو معاملات."
        }
        require(model.isNotBlank()) { "اسم النموذج مطلوب." }
        require(apiKey.isNotBlank()) { "مفتاح API مطلوب." }
    }

    override suspend fun generate(prompt: String, onToken: (String) -> Unit): AiProviderResult =
        withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                require(prompt.isNotBlank()) { "الرسالة فارغة." }
                val target = endpoint.trim().trimEnd('/')
                val requestUrl = if (target.endsWith("/chat/completions")) target
                    else if (target.endsWith("/v1")) "$target/chat/completions"
                    else "$target/v1/chat/completions"
                connection = (URL(requestUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20_000
                    readTimeout = 90_000
                    doOutput = true
                    instanceFollowRedirects = false
                    setRequestProperty("Authorization", "Bearer $apiKey")
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "text/event-stream")
                }
                val body = JSONObject()
                    .put("model", model)
                    .put("stream", true)
                    .put("messages", JSONArray()
                        .put(JSONObject().put("role", "system").put(
                            "content",
                            "أنت LIME AI. أجب بدقة ووضوح باللغة التي يستخدمها المستخدم. لا تختلق مصادر أو حقائق، وصرّح بعدم اليقين عند الحاجة."
                        ))
                        .put(JSONObject().put("role", "user").put("content", prompt))
                    )
                    .toString()
                connection!!.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val status = connection!!.responseCode
                if (status !in 200..299) {
                    val detail = connection!!.errorStream?.bufferedReader()?.use { it.readText() }
                        ?.take(800).orEmpty()
                    return@withContext AiProviderResult(false, "المزوّد رفض الطلب ($status): $detail")
                }
                connection!!.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    for (line in lines) {
                        if (!line.startsWith("data:")) continue
                        val payload = line.removePrefix("data:").trim()
                        if (payload.isEmpty()) continue
                        if (payload == "[DONE]") break
                        val root = JSONObject(payload)
                        val delta = root.optJSONArray("choices")
                            ?.optJSONObject(0)?.optJSONObject("delta")
                        val token = delta?.optString("content").orEmpty()
                        if (token.isNotEmpty() && token != "null") onToken(token)
                    }
                }
                AiProviderResult(true)
            } catch (error: Exception) {
                AiProviderResult(false, error.message ?: "تعذر الاتصال بالمزوّد السحابي.")
            } finally {
                connection?.disconnect()
            }
        }
}
