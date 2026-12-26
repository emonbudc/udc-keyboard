package xyz.repdoc.udckeyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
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
            text = "Bangla keyboard — Avro phonetic, Jatiyo, Probhat and English"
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
        body.addView(bodyText("Tap the field below and type in Roman letters, for example: ami banglay likhi — pressing space commits the Bangla word. Swipe the spacebar left or right to switch layouts (Avro, Jatiyo, English; Probhat if enabled below)."))
        body.addView(EditText(this).apply {
            hint = "Type here…"
            // No-suggestions keeps Android's spellchecker from underlining
            // Bangla words in red in this test field.
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE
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
        fun layoutSwitch(label: String, key: String, defaultOn: Boolean = true) {
            val sw = Switch(this).apply {
                text = label
                textSize = 14f
                setTextColor(navy)
                isChecked = prefs.getBoolean(key, defaultOn)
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
        layoutSwitch("Probhat (প্রভাত)", Prefs.KEY_LAYOUT_PROBHAT, defaultOn = false)
        layoutSwitch("English", Prefs.KEY_LAYOUT_ENGLISH)

        body.addView(sectionTitle("Keyboard"))
        body.addView(Switch(this).apply {
            text = "Number row (extra row of digits above the letters)"
            textSize = 14f
            setTextColor(navy)
            isChecked = prefs.getBoolean(Prefs.KEY_NUMBER_ROW, false)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(Prefs.KEY_NUMBER_ROW, checked).apply()
            }
        })
        body.addView(bodyText(
            "Bangla layouts show Bangla digits, English shows Latin digits. " +
                "Long-press a digit for the other script. The keyboard gets taller while this is on."
        ))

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
                "They stay on this phone and appear in the suggestion strip while you type."
        }
        refreshLearned()
        body.addView(learnedText)
        body.addView(actionButton("Clear learned words") {
            learnedDb.clear()
            refreshLearned()
        })


        body.addView(sectionTitle("Advanced"))

        fun choiceRow(
            label: String,
            options: List<String>,
            currentIndex: Int,
            onPick: (Int) -> Unit
        ) {
            body.addView(bodyText(label))
            val spinner = Spinner(this).apply {
                adapter = ArrayAdapter(
                    this@MainActivity, android.R.layout.simple_spinner_dropdown_item, options
                )
                setSelection(currentIndex, false)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
                onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(
                        parent: AdapterView<*>?, view: View?, position: Int, id: Long
                    ) = onPick(position)
                    override fun onNothingSelected(parent: AdapterView<*>?) {}
                }
            }
            body.addView(spinner)
        }

        fun toggleRow(label: String, key: String, defaultOn: Boolean) {
            body.addView(Switch(this).apply {
                text = label
                textSize = 14f
                setTextColor(navy)
                isChecked = prefs.getBoolean(key, defaultOn)
                setOnCheckedChangeListener { _, checked ->
                    prefs.edit().putBoolean(key, checked).apply()
                }
            })
        }

        val popupOptions = listOf(0, 100, 200, 300)
        choiceRow(
            "Key popup dismiss delay",
            popupOptions.map { if (it == 0) "Default (no delay)" else "${it}ms" },
            popupOptions.indexOf(prefs.getInt(Prefs.KEY_POPUP_DELAY, 0)).coerceAtLeast(0)
        ) { prefs.edit().putInt(Prefs.KEY_POPUP_DELAY, popupOptions[it]).apply() }

        toggleRow("Keypress vibration", Prefs.KEY_VIBRATION_ON, true)
        val vibrationOptions = listOf(5, 10, 15, 25, 40)
        choiceRow(
            "Keypress vibration duration",
            vibrationOptions.map { "${it}ms" },
            vibrationOptions.indexOf(prefs.getInt(Prefs.KEY_VIBRATION_MS, 15)).coerceAtLeast(0)
        ) { prefs.edit().putInt(Prefs.KEY_VIBRATION_MS, vibrationOptions[it]).apply() }

        toggleRow("Keypress sound", Prefs.KEY_SOUND_ON, false)
        val volumeOptions = listOf(0.3f, 0.6f, 1.0f)
        choiceRow(
            "Keypress sound volume",
            listOf("Low", "Medium", "High"),
            volumeOptions.indexOf(prefs.getFloat(Prefs.KEY_SOUND_VOLUME, 0.6f)).coerceAtLeast(0)
        ) { prefs.edit().putFloat(Prefs.KEY_SOUND_VOLUME, volumeOptions[it]).apply() }

        val longPressOptions = listOf(200, 300, 400, 500)
        choiceRow(
            "Key long press delay",
            longPressOptions.map { "${it}ms" },
            longPressOptions.indexOf(prefs.getInt(Prefs.KEY_LONG_PRESS_MS, 300)).coerceAtLeast(0)
        ) { prefs.edit().putInt(Prefs.KEY_LONG_PRESS_MS, longPressOptions[it]).apply() }

        val spaceCursorOptions = listOf(500, 750, 1000, 1500)
        choiceRow(
            "Space cursor long press delay",
            spaceCursorOptions.map { "${it}ms" },
            spaceCursorOptions.indexOf(
                prefs.getInt(Prefs.KEY_SPACE_CURSOR_MS, 1000)
            ).coerceAtLeast(0)
        ) { prefs.edit().putInt(Prefs.KEY_SPACE_CURSOR_MS, spaceCursorOptions[it]).apply() }

        val spaceSpeedOptions = listOf(50, 100, 150, 200, 300)
        choiceRow(
            "Space cursor speed",
            spaceSpeedOptions.map { it.toString() },
            spaceSpeedOptions.indexOf(
                prefs.getInt(Prefs.KEY_SPACE_CURSOR_SPEED, 150)
            ).coerceAtLeast(0)
        ) { prefs.edit().putInt(Prefs.KEY_SPACE_CURSOR_SPEED, spaceSpeedOptions[it]).apply() }

        toggleRow(
            "Emoji for physical keyboard (Alt key shows the emoji panel)",
            Prefs.KEY_EMOJI_PHYSICAL, true
        )
        toggleRow(
            "Show typed word as the first suggestion in phonetic mode",
            Prefs.KEY_SHOW_TYPED, false
        )

        // Voice typing itself arrives in a later phase; the engine choice
        // is stored now. Engines are listed from the system if queryable.
        val voiceEngines = mutableListOf("System default")
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            packageManager.queryIntentActivities(intent, 0).forEach { info ->
                val label = info.loadLabel(packageManager).toString()
                if (label.isNotBlank() && label !in voiceEngines) voiceEngines.add(label)
            }
        } catch (e: Exception) {
            // Keep "System default" only.
        }
        val savedEngine = prefs.getString(Prefs.KEY_VOICE_ENGINE, "System default")
        choiceRow(
            "Voice typing engine (voice typing comes in a later version)",
            voiceEngines,
            voiceEngines.indexOf(savedEngine).coerceAtLeast(0)
        ) { prefs.edit().putString(Prefs.KEY_VOICE_ENGINE, voiceEngines[it]).apply() }

        body.addView(sectionTitle("About"))
        body.addView(bodyText(
            "UDC Keyboard v0.4.0 — offline; the only permission is vibration for keypress feedback. Your typing and clipboard history never leave the phone."
        ))

        // Dedicated Credits section (owner instruction): every third-party
        // component with its licence. Add new entries to this list.
        body.addView(sectionTitle("Credits"))
        val credits = listOf(
            "Ridmik Parser — phonetic (Roman to Bangla) engine. " +
                "Copyright (c) 2012 Shamim Hasnath. " +
                "Licence: BSD-3-Clause. Source: github.com/sha256/Ridmik-Parser",
            "Bangla dictionary wordlist — top 25,000 words used for suggestions " +
                "and next-word (bigram) pairs for 7,543 of those words, " +
                "from the Bangla main wordlist in Helium314/aosp-dictionaries " +
                "(dictionary by Md. Rifat Hasan Jihan), based on word lists from " +
                "the Leipzig Corpora Collection (wortschatz.uni-leipzig.de), " +
                "proofread and corrected by the aosp-dictionaries contributors. " +
                "Licence: Creative Commons Attribution 4.0 International (CC BY 4.0), " +
                "creativecommons.org/licenses/by/4.0 — changes made: extracted the " +
                "25,000 most frequent words as a plain word list and their " +
                "next-word pairs as a plain pair list.",
            "Jatiyo layout — key positions follow the Bangladesh national " +
                "standard (BDS 1738, Bangladesh Computer Council specification), " +
                "as published in xkeyboard-config.",
            "Probhat layout — key positions follow the standard Probhat layout " +
                "as published in xkeyboard-config (bd probhat variant).",
            "Everything else — keyboard code, design, settings and the small " +
                "built-in common-word list — is original to UDC Keyboard. " +
                "No proprietary code, assets, logos or dictionary data from any " +
                "other keyboard app are used."
        )
        credits.forEach { credit ->
            body.addView(bodyText("•  $credit"))
        }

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
