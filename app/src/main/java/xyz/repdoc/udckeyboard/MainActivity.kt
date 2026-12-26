package xyz.repdoc.udckeyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** Onboarding (S01) + theme toggle + licence credit. Bangla UI, no AndroidX. */
class MainActivity : Activity() {

    private lateinit var statusText: TextView

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val navy = Color.parseColor("#0B1424")
        val accent = Color.parseColor("#0B57D0")
        val bg = Color.parseColor("#F4F7FC")
        val secondary = Color.parseColor("#44536B")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(navy)
            setPadding(dp(20), dp(28), dp(20), dp(24))
        }
        header.addView(TextView(this).apply {
            text = "UDC Keyboard"
            textSize = 26f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        })
        header.addView(TextView(this).apply {
            text = "বাংলা কীবোর্ড — অভ্র phonetic ও English"
            textSize = 15f
            setTextColor(Color.parseColor("#A9B7CC"))
            setPadding(0, dp(6), 0, 0)
        })
        root.addView(header)

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(28))
        }

        fun sectionTitle(text: String): TextView = TextView(this).apply {
            this.text = text
            textSize = 18f
            setTextColor(navy)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(18), 0, dp(8))
        }

        fun bodyText(text: String): TextView = TextView(this).apply {
            this.text = text
            textSize = 15f
            setTextColor(secondary)
            setPadding(0, 0, 0, dp(10))
        }

        fun actionButton(text: String, onClick: () -> Unit): Button = Button(this).apply {
            this.text = text
            textSize = 16f
            setTextColor(Color.WHITE)
            setBackgroundColor(accent)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            setOnClickListener { onClick() }
        }

        statusText = bodyText("")
        body.addView(statusText)

        body.addView(sectionTitle("ধাপ ১ — কীবোর্ড চালু করুন"))
        body.addView(bodyText("Settings-এ গিয়ে UDC Keyboard চালু (enable) করুন।"))
        body.addView(actionButton("কীবোর্ড চালু করতে Settings খুলুন") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })

        body.addView(sectionTitle("ধাপ ২ — Default কীবোর্ড বেছে নিন"))
        body.addView(bodyText("তালিকা থেকে UDC Keyboard বেছে নিন।"))
        body.addView(actionButton("Default কীবোর্ড বেছে নিন") {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        })

        body.addView(sectionTitle("ধাপ ৩ — এখানে পরীক্ষা করুন"))
        body.addView(bodyText("নিচের ঘরে tap করে Roman হরফে লিখুন, যেমন: ami banglay likhi — space দিলে বাংলা হয়ে বসবে। Spacebar বাঁয়ে/ডানে swipe করলে অভ্র ⇄ English বদলাবে।"))
        body.addView(EditText(this).apply {
            hint = "এখানে লিখুন…"
            textSize = 17f
            setTextColor(navy)
            setHintTextColor(secondary)
            setBackgroundColor(Color.WHITE)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            minLines = 2
            gravity = Gravity.TOP
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        })

        body.addView(sectionTitle("Theme"))
        val prefs = getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
        body.addView(Switch(this).apply {
            text = "Dark-navy theme (বন্ধ থাকলে light)"
            textSize = 16f
            setTextColor(navy)
            isChecked = prefs.getBoolean(Prefs.KEY_DARK_THEME, false)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(Prefs.KEY_DARK_THEME, checked).apply()
            }
        })

        body.addView(sectionTitle("সম্পর্কে"))
        body.addView(bodyText(
            "UDC Keyboard v0.1.0 — offline, কোনো permission লাগে না, লেখা ফোনের বাইরে যায় না।\n\n" +
                "Phonetic engine: Ridmik Parser, Copyright (c) 2012 Shamim Hasnath, " +
                "BSD-3-Clause licence-এর অধীনে ব্যবহৃত।"
        ))

        root.addView(ScrollView(this).apply { addView(body) })
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val enabled = imm.enabledInputMethodList.any { it.packageName == packageName }
        val current = Settings.Secure.getString(
            contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD
        )
        val isDefault = current != null && current.startsWith(packageName)
        statusText.text = when {
            isDefault -> "✓ UDC Keyboard এখন default কীবোর্ড।"
            enabled -> "কীবোর্ড চালু আছে — এখন ধাপ ২-এ default বেছে নিন।"
            else -> "কীবোর্ড এখনো চালু হয়নি — ধাপ ১ থেকে শুরু করুন।"
        }
    }
}
