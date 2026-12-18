package ai.lime.mobile

import android.app.Activity
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.graphics.Typeface
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import ai.lime.mobile.data.LocalDatabase
import ai.lime.mobile.data.SqliteKnowledgeStore
import ai.lime.mobile.core.HttpsDocumentFetcher
import ai.lime.mobile.core.IngestionPipeline
import ai.lime.mobile.core.IngestionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("lime_local", MODE_PRIVATE) }
    private val database by lazy { LocalDatabase(this) }
    private lateinit var conversation: TextView
    private lateinit var instructions: EditText
    private lateinit var knowledgeQuery: EditText
    private lateinit var modelUrl: EditText
    private lateinit var sourceUrl: EditText
    private lateinit var sourceStatus: TextView
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var modelSha256: EditText
    private lateinit var modelStatus: TextView
    private lateinit var downloadModelButton: Button
    private lateinit var approvalList: LinearLayout

    companion object {
        private const val REQUEST_IMPORT_TEXT = 101
        private const val MAX_IMPORT_CHARS = 1_000_000
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildHome()
    }

    private fun buildHome() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 18)
            layoutDirection = ViewGroup.LAYOUT_DIRECTION_RTL
            setBackgroundColor(0xFFF5F7F5.toInt())
        }

        val title = TextView(this).apply {
            text = "LIME AI"
            textSize = 28f
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF245C43.toInt())
            gravity = Gravity.CENTER
        }
        root.addView(title, matchWrap())

        val subtitle = TextView(this).apply {
            text = "مساعدك الذكي المحلي"
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, 4, 0, 16)
        }
        root.addView(subtitle, matchWrap())

        val status = TextView(this).apply {
            text = "الحالة: الواجهة الأساسية تعمل. محرك الذكاء الاصطناعي المحلي لم يُربط بعد."
            textSize = 13f
            setTextColor(0xFF77551A.toInt())
            setPadding(12, 12, 12, 12)
            setBackgroundColor(0xFFFFF0D2.toInt())
        }
        root.addView(status, matchWrap())

        root.addView(TextView(this).apply {
            text = "مدير النماذج المحلية"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 14, 0, 6)
        }, matchWrap())

        modelStatus = TextView(this).apply {
            textSize = 13f
            setPadding(10, 8, 10, 8)
            text = prefs.getString("model_status", "لم يتم تنزيل نموذج محلي بعد.") ?: ""
        }
        root.addView(modelStatus, matchWrap())

        modelUrl = EditText(this).apply {
            hint = "رابط تنزيل نموذج GGUF يبدأ بـ https://"
            textSize = 13f
            isSingleLine = true
        }
        root.addView(modelUrl, matchWrap())

        modelSha256 = EditText(this).apply {
            hint = "بصمة SHA-256 للنموذج (64 خانة)"
            textSize = 13f
            isSingleLine = true
        }
        root.addView(modelSha256, matchWrap())

        downloadModelButton = Button(this).apply {
            text = "تنزيل النموذج والتحقق منه"
            setOnClickListener { downloadLocalModel() }
        }
        root.addView(downloadModelButton, matchWrap())

        conversation = TextView(this).apply {
            textSize = 16f
            setTextColor(0xFF202820.toInt())
            setPadding(14, 14, 14, 14)
            text = prefs.getString("conversation", "ابدأ محادثة جديدة مع LIME AI.\n") ?: ""
        }
        val chatScroll = ScrollView(this).apply { addView(conversation) }
        root.addView(chatScroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            (220 * resources.displayMetrics.density).toInt()
        ))

        val message = EditText(this).apply {
            hint = "اكتب رسالتك هنا..."
            textSize = 16f
            minLines = 2
            maxLines = 4
            gravity = Gravity.TOP or Gravity.RIGHT
        }
        root.addView(message, matchWrap())

        root.addView(Button(this).apply {
            text = "إضافة الرسالة"
            setOnClickListener {
                val value = message.text.toString().trim()
                if (value.isNotEmpty()) {
                    appendConversation("أنت: $value\n\n")
                    appendConversation("LIME AI: هذه نسخة تأسيسية؛ لم يُربط محرك الذكاء الاصطناعي المحلي بعد.\n\n")
                    message.text.clear()
                }
            }
        }, matchWrap())

        root.addView(Button(this).apply {
            text = "استيراد ملف نصي إلى الذاكرة"
            setOnClickListener { openTextPicker() }
        }, matchWrap())


        root.addView(TextView(this).apply {
            text = "إضافة مصدر من الإنترنت"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 14, 0, 6)
        }, matchWrap())

        sourceUrl = EditText(this).apply {
            hint = "رابط صفحة عامة يبدأ بـ https://"
            textSize = 14f
            isSingleLine = true
        }
        root.addView(sourceUrl, matchWrap())

        sourceStatus = TextView(this).apply {
            text = "سيُفحص robots.txt وتُحفظ الصفحة محلياً بعد التحقق من نوعها وحجمها."
            textSize = 12f
            setPadding(8, 6, 8, 6)
        }
        root.addView(sourceStatus, matchWrap())

        root.addView(Button(this).apply {
            text = "جلب الصفحة أو تحديثها في المكتبة"
            setOnClickListener { ingestWebSource() }
        }, matchWrap())

        knowledgeQuery = EditText(this).apply {
            hint = "ابحث في الملفات التي استوردتها..."
            textSize = 14f
        }
        root.addView(knowledgeQuery, matchWrap())

        root.addView(Button(this).apply {
            text = "بحث في الذاكرة المحلية"
            setOnClickListener { searchKnowledge() }
        }, matchWrap())

        root.addView(TextView(this).apply {
            text = "مركز الموافقات"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 14, 0, 4)
        }, matchWrap())

        root.addView(TextView(this).apply {
            text = "الموافقة تسجل إذنك فقط؛ لن يُنفّذ أي إجراء حتى يُربط منفّذ آمن للأدوات."
            textSize = 12f
            setTextColor(0xFF77551A.toInt())
        }, matchWrap())

        root.addView(Button(this).apply {
            text = "تحديث طلبات الموافقة"
            setOnClickListener { refreshApprovalCenter() }
        }, matchWrap())

        approvalList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(approvalList, matchWrap())
        refreshApprovalCenter()

        root.addView(TextView(this).apply {
            text = "تعليماتك وقيودك"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 14, 0, 6)
        }, matchWrap())

        instructions = EditText(this).apply {
            hint = "اكتب القيود والتعليمات التي تريدها هنا..."
            textSize = 14f
            minLines = 2
            maxLines = 4
            gravity = Gravity.TOP or Gravity.RIGHT
            setText(prefs.getString("instructions", "") ?: "")
        }
        root.addView(instructions, matchWrap())

        root.addView(Button(this).apply {
            text = "حفظ التعليمات على الجهاز"
            setOnClickListener {
                prefs.edit().putString("instructions", instructions.text.toString()).apply()
                database.recordAction("حفظ تعليمات المستخدم", "SUCCESS")
                appendConversation("النظام: تم حفظ التعليمات محلياً على هذا الجهاز.\n\n")
            }
        }, matchWrap())

        val pageScroll = ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }
        setContentView(pageScroll)
    }

    private fun refreshApprovalCenter() {
        if (!::approvalList.isInitialized) return
        approvalList.removeAllViews()
        val requests = database.pendingApprovals()
        if (requests.isEmpty()) {
            approvalList.addView(TextView(this).apply {
                text = "لا توجد طلبات موافقة معلّقة."
                textSize = 13f
                setPadding(8, 8, 8, 8)
            }, matchWrap())
            return
        }

        requests.forEach { request ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(12, 10, 12, 10)
                setBackgroundColor(0xFFEAF1EC.toInt())
            }
            card.addView(TextView(this).apply {
                text = "طلب #${request.id}: ${request.title}"
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
            }, matchWrap())
            card.addView(TextView(this).apply {
                text = request.details
                textSize = 12f
                setPadding(0, 6, 0, 8)
            }, matchWrap())
            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            actions.addView(Button(this).apply {
                text = "موافقة"
                setOnClickListener {
                    if (database.decideApproval(request.id, true)) {
                        database.recordAction("تسجيل موافقة #${request.id}", "APPROVED_NOT_EXECUTED")
                        appendConversation("النظام: سُجلت موافقتك على الطلب #${request.id}، لكن لم يُنفّذ الإجراء لأن منفّذ الأدوات غير مربوط بعد.\n\n")
                        refreshApprovalCenter()
                    }
                }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            actions.addView(Button(this).apply {
                text = "رفض"
                setOnClickListener {
                    if (database.decideApproval(request.id, false)) {
                        appendConversation("النظام: تم رفض الطلب #${request.id}.\n\n")
                        refreshApprovalCenter()
                    }
                }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(actions, matchWrap())
            val params = matchWrap().apply {
                bottomMargin = (8 * resources.displayMetrics.density).toInt()
            }
            approvalList.addView(card, params)
        }
    }

    private fun downloadLocalModel() {
        val url = modelUrl.text.toString().trim()
        val checksum = modelSha256.text.toString().trim()
        if (!url.startsWith("https://", ignoreCase = true)) {
            modelStatus.text = "استخدم رابط HTTPS فقط."
            return
        }
        if (!ai.lime.mobile.core.ModelDownloadManager.isValidSha256(checksum)) {
            modelStatus.text = "أدخل بصمة SHA-256 صحيحة من مصدر النموذج."
            return
        }

        downloadModelButton.isEnabled = false
        modelStatus.text = "جارٍ تنزيل النموذج والتحقق من سلامته..."
        Thread {
            val manager = ai.lime.mobile.core.ModelDownloadManager(
                java.io.File(filesDir, "models")
            )
            val result = manager.download(url, checksum) { received, total ->
                runOnUiThread {
                    val progress = if (total > 0L) {
                        " ${(received * 100L / total).coerceIn(0L, 100L)}%"
                    } else {
                        " ${received / (1024L * 1024L)} MB"
                    }
                    modelStatus.text = "جارٍ التنزيل:$progress"
                }
            }
            runOnUiThread {
                downloadModelButton.isEnabled = true
                if (result.success && result.file != null) {
                    val statusText = "تم تنزيل ${result.file.name} والتحقق من SHA-256. النموذج محفوظ محلياً، لكن محرك التوليد لم يُربط بعد."
                    prefs.edit()
                        .putString("model_path", result.file.absolutePath)
                        .putString("model_sha256", result.sha256)
                        .putString("model_status", statusText)
                        .apply()
                    modelStatus.text = statusText
                    database.recordAction("تنزيل نموذج GGUF", "VERIFIED:${result.file.name}")
                    appendConversation("النظام: تم حفظ النموذج والتحقق من بصمته. لم يتم تشغيله بعد لأن محرك الاستدلال لم يُدمج.\n\n")
                } else {
                    val error = result.error ?: "فشل تنزيل النموذج."
                    modelStatus.text = error
                    database.recordAction("تنزيل نموذج GGUF", "FAILED")
                }
            }
        }.start()
    }


    private fun ingestWebSource() {
        val url = sourceUrl.text.toString().trim()
        if (!url.startsWith("https://", ignoreCase = true)) {
            sourceStatus.text = "أدخل رابط HTTPS صالحاً."
            return
        }
        sourceStatus.text = "جارٍ فحص الموقع وجلب النص..."
        uiScope.launch {
            val result = runCatching {
                val pipeline = IngestionPipeline(HttpsDocumentFetcher(), SqliteKnowledgeStore(database))
                withContext(Dispatchers.IO) { pipeline.ingest(url, System.currentTimeMillis(), refreshExisting = true) }
            }.getOrElse {
                sourceStatus.text = "تعذر جلب الصفحة: " + (it.message ?: "خطأ غير معروف")
                database.recordAction("جلب مصدر ويب", "FAILED")
                return@launch
            }
            sourceStatus.text = when (result.status) {
                IngestionStatus.STORED -> "تم حفظ المصدر في المكتبة: " + result.canonicalUrl
                IngestionStatus.UPDATED -> "تم تحديث محتوى المصدر وتاريخ التحقق."
                IngestionStatus.DUPLICATE_URL -> "هذا الرابط محفوظ مسبقاً."
                IngestionStatus.DUPLICATE_CONTENT -> "محتوى الصفحة موجود مسبقاً من مصدر آخر."
                IngestionStatus.REJECTED -> "لم يُحفظ المصدر: " + result.reason
            }
            database.recordAction("إدخال مصدر ويب", result.status.name)
            if (result.status == IngestionStatus.STORED) {
                appendConversation("المكتبة: تمت إضافة مصدر إنترنت مع حفظ رابطه وبصمة محتواه وتاريخ جلبه.\n\n")
            }
        }
    }

    override fun onDestroy() {
        uiScope.cancel()
        super.onDestroy()
    }

    private fun openTextPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/*"
        }
        startActivityForResult(intent, REQUEST_IMPORT_TEXT)
    }

    @Deprecated("Uses the platform document picker result callback for broad Android compatibility.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_IMPORT_TEXT || resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        try {
            val text = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val result = StringBuilder()
                val buffer = CharArray(8192)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    require(result.length + count <= MAX_IMPORT_CHARS) {
                        "الملف يتجاوز الحد المسموح وهو مليون حرف."
                    }
                    result.append(buffer, 0, count)
                }
                result.toString()
            } ?: ""
            if (text.isBlank()) {
                appendConversation("النظام: الملف فارغ أو تعذرت قراءة محتواه.\n\n")
                return
            }
            val name = getDisplayName(uri) ?: "مستند مستورد"
            val id = database.saveKnowledge(name, text, uri.toString())
            database.recordAction("استيراد ملف نصي: $name", "SAVED:$id")
            appendConversation("النظام: استوردت الملف «$name» وحفظت محتواه في الذاكرة المحلية.\n\n")
        } catch (exception: Exception) {
            database.recordAction("استيراد ملف", "FAILED:${exception.javaClass.simpleName}")
            appendConversation("النظام: تعذر استيراد الملف. تحقق من أنه ملف نصي قابل للقراءة.\n\n")
        }
    }

    private fun getDisplayName(uri: Uri): String? {
        var name: String? = null
        val cursor: Cursor? = contentResolver.query(uri, null, null, null, null)
        cursor?.use {
            val index = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && it.moveToFirst()) name = it.getString(index)
        }
        return name
    }

    private fun searchKnowledge() {
        val query = knowledgeQuery.text.toString().trim()
        if (query.isEmpty()) {
            appendConversation("النظام: اكتب كلمة للبحث أولاً.\n\n")
            return
        }
        val results = database.searchKnowledge(query)
        if (results.isEmpty()) {
            appendConversation("نتيجة البحث: لم أعثر على نص مطابق في الذاكرة المحلية.\n\n")
        } else {
            appendConversation("نتائج الذاكرة المحلية (${results.size}):\n")
            results.forEach { entry ->
                val savedAt = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(entry.createdAt))
                val source = entry.source.ifBlank { "غير محدد" }
                appendConversation(
                    "• ${entry.title}\n" +
                        "المصدر: ${source}\n" +
                        "تاريخ الحفظ/الجلب: ${savedAt}\n" +
                        "المقتطف: ${entry.body.take(500)}\n\n"
                )
            }
        }
        database.recordAction("بحث في الذاكرة", "RESULTS:${results.size}")
    }

    private fun appendConversation(line: String) {
        conversation.append(line)
        prefs.edit().putString("conversation", conversation.text.toString()).apply()
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )
}
