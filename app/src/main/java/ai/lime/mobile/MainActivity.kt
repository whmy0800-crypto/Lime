package ai.lime.mobile

import android.app.Activity
import android.os.Bundle
import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("lime_local", MODE_PRIVATE) }
    private lateinit var conversation: TextView
    private lateinit var instructions: EditText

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
            text = "الحالة: الواجهة الأساسية قيد التطوير — لم يتم ربط نموذج ذكاء اصطناعي بعد."
            textSize = 13f
            setTextColor(0xFF77551A.toInt())
            setPadding(12, 12, 12, 12)
            setBackgroundColor(0xFFFFF0D2.toInt())
        }
        root.addView(status, matchWrap())

        conversation = TextView(this).apply {
            textSize = 16f
            setTextColor(0xFF202820.toInt())
            setPadding(14, 14, 14, 14)
            text = prefs.getString("conversation", "ابدأ محادثة جديدة مع LIME AI.\n") ?: ""
        }
        val chatScroll = ScrollView(this).apply {
            addView(conversation)
        }
        root.addView(chatScroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val message = EditText(this).apply {
            hint = "اكتب رسالتك هنا..."
            textSize = 16f
            minLines = 2
            maxLines = 4
            gravity = Gravity.TOP or Gravity.RIGHT
        }
        root.addView(message, matchWrap())

        val send = Button(this).apply {
            text = "إضافة الرسالة"
            setOnClickListener {
                val value = message.text.toString().trim()
                if (value.isNotEmpty()) {
                    appendConversation("أنت: $value\n\n")
                    appendConversation("LIME AI: هذه نسخة تأسيسية؛ لم يُربط محرك الذكاء الاصطناعي المحلي بعد.\n\n")
                    message.text.clear()
                }
            }
        }
        root.addView(send, matchWrap())

        val settingsTitle = TextView(this).apply {
            text = "تعليماتك وقيودك"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 16, 0, 6)
        }
        root.addView(settingsTitle, matchWrap())

        instructions = EditText(this).apply {
            hint = "اكتب القيود والتعليمات التي تريدها هنا..."
            textSize = 14f
            minLines = 2
            maxLines = 4
            gravity = Gravity.TOP or Gravity.RIGHT
            setText(prefs.getString("instructions", "") ?: "")
        }
        root.addView(instructions, matchWrap())

        val save = Button(this).apply {
            text = "حفظ التعليمات على الجهاز"
            setOnClickListener {
                prefs.edit().putString("instructions", instructions.text.toString()).apply()
                appendConversation("النظام: تم حفظ التعليمات محلياً على هذا الجهاز.\n\n")
            }
        }
        root.addView(save, matchWrap())

        setContentView(root)
    }

    private fun appendConversation(line: String) {
        conversation.append(line)
        prefs.edit().putString("conversation", conversation.text.toString()).apply()
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )
}
