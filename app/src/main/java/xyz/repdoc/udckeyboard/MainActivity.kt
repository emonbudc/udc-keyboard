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

/** Onboarding (S01) + theme toggle + licence credit. English UI always (owner rule), no AndroidX. */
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
            setPadding(dp(16), dp(16), dp(16), dp(14))
        }
        header.addView(TextView(this).apply {
            text = "UDC Keyboard"
            textSize = 20f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        })
        header.addView(TextView(this).apply {
            text = "Bangla keyboard — Avro phonetic, Jatiyo and English"
            textSize = 13f
            setTextColor(Color.parseColor("#A9B7CC"))
            setPadding(0, dp(3), 0, 0)
        })
        root.addView(header)

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(20))
        }

        fun sectionTitle(text: String): TextView = TextView(this).apply {
            this.text = text
            textSize = 15f
            setTextColor(navy)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(14), 0, dp(4))
        }

        fun bodyText(text: String): TextView = TextView(this).apply {
            this.text = text
            textSize = 13.5f
            setTextColor(secondary)
            setPadding(0, 0, 0, dp(8))
        }

        fun actionButton(text: String, onClick: () -> Unit): Button = Button(this).apply {
            this.text = text
            textSize = 14f
            setTextColor(Color.WHITE)
            setBackgroundColor(accent)
            setPadding(dp(14), dp(9), dp(14), dp(9))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
            setOnClickListener { onClick() }
        }

        statusText = bodyText("")
        body.addView(statusText)

        body.addView(sectionTitle("Step 1 — Enable the keyboard"))
        body.addView(bodyText("Open Settings and enable UDC Keyboard."))
        body.addView(actionButton("Open Settings to enable") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })

        body.addView(sectionTitle("Step 2 — Choose the default keyboard"))
        body.addView(bodyText("Pick UDC Keyboard from the list."))
        body.addView(actionButton("Choose default keyboard") {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        })

        body.addView(sectionTitle("Step 3 — Try it here"))
        body.addView(bodyText("Tap the field below and type in Roman letters, for example: ami banglay likhi — pressing space commits the Bangla word. Swipe the spacebar left or right to switch layouts (Avro, Jatiyo, English)."))
        body.addView(EditText(this).apply {
            hint = "Type here…"
            textSize = 15f
            setTextColor(navy)
            setHintTextColor(secondary)
            setBackgroundColor(Color.WHITE)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            minLines = 2
            gravity = Gravity.TOP
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        })

        val prefs = getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)

        body.addView(sectionTitle("Layouts"))
        body.addView(bodyText("Choose which layouts the spacebar swipe cycles through. At least one layout must stay on."))
        val layoutSwitches = mutableListOf<Switch>()
        fun layoutSwitch(label: String, key: String) {
            val sw = Switch(this).apply {
                text = label
                textSize = 14f
                setTextColor(navy)
                isChecked = prefs.getBoolean(key, true)
                setOnCheckedChangeListener { _, checked ->
                    if (!checked && layoutSwitches.count { it.isChecked } == 0) {
                        // Guard: never leave the keyboard with no layout.
                        isChecked = true
                        statusText.text = "At least one layout must stay on."
                    } else {
                        prefs.edit().putBoolean(key, checked).apply()
                    }
                }
            }
            layoutSwitches.add(sw)
            body.addView(sw)
        }
        layoutSwitch("Avro phonetic (অভ্র)", Prefs.KEY_LAYOUT_AVRO)
        layoutSwitch("Jatiyo — National (জাতীয়)", Prefs.KEY_LAYOUT_JATIYO)
        layoutSwitch("English", Prefs.KEY_LAYOUT_ENGLISH)

        body.addView(sectionTitle("Theme"))
        body.addView(Switch(this).apply {
            text = "Dark-navy theme (off = light)"
            textSize = 14f
            setTextColor(navy)
            isChecked = prefs.getBoolean(Prefs.KEY_DARK_THEME, false)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(Prefs.KEY_DARK_THEME, checked).apply()
            }
        })

        body.addView(sectionTitle("Learned words"))
        val learnedDb = LearnedWordsDb(this)
        val learnedText = bodyText("")
        fun refreshLearned() {
            learnedText.text = "Words learned from your phonetic typing: ${learnedDb.totalWords()}. " +
                "They stay on this phone and will power suggestions in a later version."
        }
        refreshLearned()
        body.addView(learnedText)
        body.addView(actionButton("Clear learned words") {
            learnedDb.clear()
            refreshLearned()
        })

        body.addView(sectionTitle("About & licences"))
        body.addView(bodyText(
            "UDC Keyboard v0.2.0 — offline, no permissions needed, your typing never leaves the phone.\n\n" +
                "Phonetic engine: Ridmik Parser, Copyright (c) 2012 Shamim Hasnath, " +
                "used under the BSD-3-Clause licence.\n\n" +
                "Jatiyo layout follows the Bangladesh national standard (BDS 1738) key positions."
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
            isDefault -> "✓ UDC Keyboard is now your default keyboard."
            enabled -> "Keyboard is enabled — now choose it as default in step 2."
            else -> "Keyboard is not enabled yet — start with step 1."
        }
    }
}
