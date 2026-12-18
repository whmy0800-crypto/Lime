package ai.lime.mobile.core

import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

data class ModelDownloadResult(
    val success: Boolean,
    val file: File? = null,
    val sha256: String? = null,
    val error: String? = null
)

/**
 * Downloads a user-selected GGUF model into app-private storage.
 * HTTPS and an expected SHA-256 are mandatory. Redirects remain HTTPS-only.
 */
class ModelDownloadManager(
    private val modelsDirectory: File,
    private val maxBytes: Long = 3L * 1024L * 1024L * 1024L
) {
    fun download(
        sourceUrl: String,
        expectedSha256: String,
        onProgress: ((Long, Long) -> Unit)? = null
    ): ModelDownloadResult {
        val normalizedHash = expectedSha256.trim().lowercase(Locale.ROOT)
        if (!isValidSha256(normalizedHash)) {
            return ModelDownloadResult(false, error = "أدخل بصمة SHA-256 صحيحة (64 خانة سداسية عشرية).")
        }

        var currentUrl = try {
            URL(sourceUrl.trim())
        } catch (_: Exception) {
            return ModelDownloadResult(false, error = "رابط النموذج غير صالح.")
        }
        if (!isHttps(currentUrl)) {
            return ModelDownloadResult(false, error = "يجب أن يبدأ رابط النموذج بـ HTTPS.")
        }

        if (!modelsDirectory.exists() && !modelsDirectory.mkdirs()) {
            return ModelDownloadResult(false, error = "تعذر إنشاء مجلد النماذج.")
        }

        val tempFile = File(modelsDirectory, "download-${System.currentTimeMillis()}.part")
        var connection: HttpURLConnection? = null
        try {
            var redirects = 0
            while (true) {
                connection = (currentUrl.openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 20_000
                    readTimeout = 60_000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "LIME-AI-Android")
                }
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: return ModelDownloadResult(false, error = "رابط التحويل غير موجود.")
                    if (++redirects > 4) {
                        return ModelDownloadResult(false, error = "عدد التحويلات أكبر من المسموح.")
                    }
                    val next = URL(currentUrl, location)
                    connection.disconnect()
                    connection = null
                    if (!isHttps(next)) {
                        return ModelDownloadResult(false, error = "تم رفض تحويل غير مشفر.")
                    }
                    currentUrl = next
                    continue
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    return ModelDownloadResult(false, error = "فشل التنزيل. رمز الخادم: $code")
                }
                break
            }

            val total = connection!!.contentLengthLong
            if (total > maxBytes) {
                return ModelDownloadResult(false, error = "حجم النموذج يتجاوز الحد الآمن البالغ 3 GB.")
            }
            val availableBytes = modelsDirectory.usableSpace
            val reservedBytes = 64L * 1024L * 1024L
            if (availableBytes <= reservedBytes ||
                (total > 0L && total > availableBytes - reservedBytes)
            ) {
                return ModelDownloadResult(false, error = "المساحة الحرة غير كافية لتنزيل النموذج مع ترك مساحة احتياطية.")
            }

            val digest = MessageDigest.getInstance("SHA-256")
            var copied = 0L
            BufferedInputStream(connection!!.inputStream).use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(1024 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        copied += count
                        if (copied > maxBytes || copied > availableBytes - reservedBytes) {
                            throw IllegalStateException("تجاوز التنزيل الحد الآمن للحجم أو المساحة الحرة.")
                        }
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        onProgress?.invoke(copied, total)
                    }
                    output.fd.sync()
                }
            }

            if (copied < 4L) {
                return ModelDownloadResult(false, error = "الملف الذي تم تنزيله فارغ أو غير مكتمل.")
            }
            tempFile.inputStream().use { input ->
                val magic = ByteArray(4)
                if (input.read(magic) != 4 || String(magic, Charsets.US_ASCII) != "GGUF") {
                    return ModelDownloadResult(false, error = "الملف ليس نموذج GGUF صالحاً.")
                }
            }

            val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualHash.equals(normalizedHash, ignoreCase = true)) {
                return ModelDownloadResult(false, error = "فشل التحقق من SHA-256؛ حُذف الملف ولم يتم اعتماده.")
            }

            val rawName = currentUrl.path.substringAfterLast('/').ifBlank { "lime-model.gguf" }
            val safeName = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                .take(100).let { if (it.endsWith(".gguf", true)) it else "lime-model.gguf" }
            val destination = File(modelsDirectory, safeName)
            val backup = File(modelsDirectory, "$safeName.previous")
            if (backup.exists() && !backup.delete()) {
                return ModelDownloadResult(false, error = "تعذر تنظيف النسخة الاحتياطية القديمة.")
            }
            val hadPrevious = destination.exists()
            if (hadPrevious && !destination.renameTo(backup)) {
                return ModelDownloadResult(false, error = "تعذر تجهيز استبدال النموذج السابق.")
            }
            if (!tempFile.renameTo(destination)) {
                if (hadPrevious) backup.renameTo(destination)
                return ModelDownloadResult(false, error = "تعذر حفظ النموذج في مساحة التطبيق.")
            }
            if (backup.exists()) backup.delete()
            return ModelDownloadResult(true, destination, actualHash)
        } catch (exception: Exception) {
            return ModelDownloadResult(
                false,
                error = exception.message ?: "حدث خطأ أثناء تنزيل النموذج."
            )
        } finally {
            connection?.disconnect()
            if (tempFile.exists()) tempFile.delete()
        }
    }

    companion object {
        fun isValidSha256(value: String): Boolean =
            value.matches(Regex("^[a-fA-F0-9]{64}$"))

        private fun isHttps(url: URL): Boolean =
            url.protocol.equals("https", ignoreCase = true) &&
                !url.host.isNullOrBlank() && url.userInfo == null
    }
}
