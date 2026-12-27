package xyz.repdoc.udckeyboard

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.speech.RecognizerIntent
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

/**
 * Settings home + onboarding. English UI always (owner rule), no AndroidX.
 *
 * v0.5.0 redesign (owner mockup, iOS + HyperOS V4 mixed style): light
 * blue gradient with soft waves, white rounded cards, iOS-style toggles,
 * blue accent, own-drawn icons and a subtle Jatiyo Sriti Soudho
 * silhouette at the bottom. Everything is drawn in code — no copied
 * image assets. Differences from the mockup, on purpose: the subtitle
 * and the Layouts card keep Probhat (the mockup omits it), and the
 * sections the mockup does not show (number row, Advanced, Credits)
 * stay reachable as expandable cards below.
 */
class MainActivity : Activity() {

    companion object {
        const val EXTRA_REQUEST_MIC = "request_microphone_permission"
        private const val MIC_REQUEST_CODE = 41
    }

    private fun maybeRequestMic(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_REQUEST_MIC, false) == true &&
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO), MIC_REQUEST_CODE
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        maybeRequestMic(intent)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == MIC_REQUEST_CODE) {
            val granted = grantResults.firstOrNull() ==
                PackageManager.PERMISSION_GRANTED
            Toast.makeText(
                this,
                if (granted) {
                    "Microphone allowed — tap the mic on the keyboard to dictate."
                } else {
                    "Microphone not allowed — voice typing stays off."
                },
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private val navy = Color.parseColor("#0B1424")
    private val accent = Color.parseColor("#0B63E5")
    private val secondary = Color.parseColor("#44536B")
    private val cardBorder = Color.parseColor("#D9E6F7")
    private val iconTileBg = Color.parseColor("#E3EEFD")

    private lateinit var statusCard: LinearLayout
    private lateinit var statusIcon: StatusIconView
    private lateinit var statusTitle: TextView
    private lateinit var statusSub: TextView
    private lateinit var setupBox: LinearLayout
    private lateinit var step1Text: TextView
    private lateinit var step1Button: Button
    private lateinit var learnedSub: TextView
    private lateinit var learnedDb: LearnedWordsDb
    private lateinit var scrollView: ScrollView
    private lateinit var layoutsCard: LinearLayout

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun dpF(v: Float): Float = v * resources.displayMetrics.density

    private fun roundedBg(color: Int, radiusDp: Float, strokeColor: Int? = null) =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(radiusDp)
            setColor(color)
            if (strokeColor != null) setStroke(dp(1), strokeColor)
        }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = roundedBg(Color.argb(242, 255, 255, 255), 24f, cardBorder)
        elevation = dpF(3f)
        setPadding(dp(16), dp(14), dp(16), dp(14))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(14) }
    }

    private fun titleText(text: String, size: Float = 17f): TextView = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(navy)
        typeface = Typeface.DEFAULT_BOLD
    }

    private fun subText(text: String, size: Float = 13f): TextView = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(secondary)
    }

    private fun iconTile(icon: IconView.Kind): FrameLayout = FrameLayout(this).apply {
        background = roundedBg(iconTileBg, 14f)
        layoutParams = LinearLayout.LayoutParams(dp(46), dp(46))
        addView(IconView(this@MainActivity, icon, accent).apply {
            layoutParams = FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER)
        })
    }

    /** Header row: icon tile + title/subtitle + optional chevron. */
    private fun headerRow(
        icon: IconView.Kind,
        title: String,
        subtitle: String,
        chevron: String? = null
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56) // UX audit: comfortable tap target
        }
        row.addView(iconTile(icon))
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
        }
        texts.addView(titleText(title))
        texts.addView(subText(subtitle))
        row.addView(texts)
        if (chevron != null) {
            row.addView(TextView(this).apply {
                text = chevron
                textSize = 20f
                setTextColor(secondary)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(48))
            })
        }
        return row
    }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(Color.parseColor("#E4EDF9"))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
        ).apply { topMargin = dp(10); bottomMargin = dp(10) }
    }

    private fun actionButton(text: String, onClick: () -> Unit): Button = Button(this).apply {
        this.text = text
        textSize = 14f
        setTextColor(Color.WHITE)
        typeface = Typeface.DEFAULT_BOLD
        background = roundedBg(accent, 16f)
        stateListAnimator = null
        setPadding(dp(14), dp(10), dp(14), dp(10))
        minimumHeight = dp(52)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) }
        setOnClickListener { onClick() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        learnedDb = LearnedWordsDb(this)
        maybeRequestMic(intent)
        Prefs.migrateLayoutDefaults(this)
        val prefs = getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(120))
        }

        // ---- header -----------------------------------------------------
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(18) }
        }
        header.addView(AppIconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(76), dp(76))
            elevation = dpF(4f)
        })
        val headerTexts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
        }
        headerTexts.addView(titleText("UDC Keyboard", 26f))
        headerTexts.addView(subText(
            "Bangla keyboard — Avro phonetic, Jatiyo, Probhat and English", 13.5f
        ).apply { setPadding(0, dp(3), 0, 0) })
        header.addView(headerTexts)
        body.addView(header)

        // ---- status / setup card ---------------------------------------
        statusCard = card()
        val statusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        statusIcon = StatusIconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(46))
        }
        statusRow.addView(statusIcon)
        val statusTexts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
        }
        statusTitle = titleText("Set up UDC Keyboard")
        statusSub = subText("")
        statusTexts.addView(statusTitle)
        statusTexts.addView(statusSub)
        statusRow.addView(statusTexts)
        statusCard.addView(statusRow)
        setupBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        step1Text = subText(
            "Step 1 — Open Settings and enable UDC Keyboard."
        ).apply { setPadding(0, dp(12), 0, 0) }
        setupBox.addView(step1Text)
        step1Button = actionButton("Open Settings to enable") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        setupBox.addView(step1Button)
        setupBox.addView(subText(
            "Step 2 — Pick UDC Keyboard as the default keyboard."
        ).apply { setPadding(0, dp(12), 0, 0) })
        setupBox.addView(actionButton("Choose default keyboard") {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        })
        statusCard.addView(setupBox)
        body.addView(statusCard)

        // ---- keyboard settings shortcut --------------------------------
        val settingsCard = card()
        settingsCard.addView(headerRow(
            IconView.Kind.KEYBOARD, "Keyboard Settings",
            "Layouts, theme and keyboard height below.", "›"
        ))
        settingsCard.setOnClickListener {
            scrollView.post {
                scrollView.smoothScrollTo(0, layoutsCard.top - dp(8))
            }
        }
        body.addView(settingsCard)

        // ---- try typing --------------------------------------------------
        val tryCard = card()
        val tryRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        tryRow.addView(IconView(this, IconView.Kind.PENCIL, secondary).apply {
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26))
        })
        val testField = EditText(this).apply {
            hint = "Try typing here..."
            // No-suggestions keeps Android's spellchecker from underlining
            // Bangla words in red in this test field.
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE
            textSize = 16f
            setTextColor(navy)
            setHintTextColor(Color.parseColor("#5A6B84")) // 5.42:1 on white (was 3.50:1)
            background = null
            setPadding(dp(10), dp(6), dp(6), dp(6))
            minLines = 1
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
        }
        tryRow.addView(testField)
        // Send-style button: clears the test field (functional, not decor).
        val clearButton = TextView(this).apply {
            text = "➤"
            textSize = 16f
            setTextColor(accent)
            gravity = Gravity.CENTER
            background = roundedBg(iconTileBg, 16f)
            contentDescription = "Clear the test field"
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            setOnClickListener {
                if (testField.text.isNotEmpty()) {
                    testField.text.clear()
                    Toast.makeText(
                        this@MainActivity, "Test field cleared", Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
        tryRow.addView(clearButton)
        tryCard.addView(tryRow)
        tryCard.addView(subText(
            "Type in Roman letters, for example: ami banglay likhi — " +
                "pressing space commits the Bangla word. Swipe the spacebar " +
                "to switch layouts.", 12f
        ).apply { setPadding(0, dp(8), 0, 0) })
        body.addView(tryCard)

        // ---- layouts + theme ---------------------------------------------
        layoutsCard = card()
        val layoutRows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val layoutsHeader = headerRow(
            IconView.Kind.LAYERS, "Layouts",
            "Choose layouts for spacebar swipe.", "⌃"
        )
        layoutsHeader.setOnClickListener {
            val expand = layoutRows.visibility != View.VISIBLE
            layoutRows.visibility = if (expand) View.VISIBLE else View.GONE
            (layoutsHeader.getChildAt(2) as? TextView)?.text = if (expand) "⌃" else "⌄"
        }
        layoutsCard.addView(layoutsHeader)

        val layoutToggles = mutableListOf<ToggleView>()
        fun toggleRow(
            parent: LinearLayout,
            glyph: String?,
            icon: IconView.Kind?,
            label: String,
            subtitle: String?,
            initial: Boolean,
            onChange: (Boolean) -> Boolean
        ): ToggleView {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(6), 0, dp(6))
                minimumHeight = dp(56)
                isClickable = true
            }
            if (glyph != null) {
                row.addView(TextView(this).apply {
                    text = glyph
                    textSize = 21f
                    setTextColor(accent)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(dp(36), dp(40))
                })
            } else if (icon != null) {
                row.addView(IconView(this, icon, accent).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(36), dp(30))
                })
            }
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(8), 0, dp(8), 0)
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                )
            }
            texts.addView(TextView(this).apply {
                text = label
                textSize = 15.5f
                setTextColor(navy)
            })
            if (subtitle != null) texts.addView(subText(subtitle, 12.5f))
            row.addView(texts)
            val toggle = ToggleView(this, accent).apply {
                isChecked = initial
                contentDescription = label
                // 48dp tall touch area; the track itself is drawn 32dp.
                layoutParams = LinearLayout.LayoutParams(dp(56), dp(48))
                onToggle = { checked -> onChange(checked) }
            }
            row.addView(toggle)
            // UX audit: the whole row toggles, not just the switch.
            row.setOnClickListener { toggle.performClick() }
            parent.addView(row)
            return toggle
        }

        fun layoutToggle(glyph: String?, icon: IconView.Kind?, label: String,
                         key: String, defaultOn: Boolean = true) {
            layoutRows.addView(divider())
            val toggle = toggleRow(
                layoutRows, glyph, icon, label, null,
                prefs.getBoolean(key, defaultOn)
            ) { checked ->
                if (!checked && layoutToggles.count { it.isChecked } <= 1) {
                    // Guard: never leave the keyboard with no layout.
                    Toast.makeText(
                        this, "At least one layout must stay on.", Toast.LENGTH_SHORT
                    ).show()
                    false
                } else {
                    prefs.edit().putBoolean(key, checked).apply()
                    true
                }
            }
            layoutToggles.add(toggle)
        }
        layoutToggle("অ", null, "Avro phonetic (অভ্র)", Prefs.KEY_LAYOUT_AVRO)
        layoutToggle("ন", null, "Jatiyo — National (জাতীয়)", Prefs.KEY_LAYOUT_JATIYO, defaultOn = false)
        layoutToggle("প", null, "Probhat (প্রভাত)", Prefs.KEY_LAYOUT_PROBHAT, defaultOn = false)
        layoutToggle(null, IconView.Kind.GLOBE, "English", Prefs.KEY_LAYOUT_ENGLISH)

        layoutsCard.addView(layoutRows)
        body.addView(layoutsCard)

        // ---- keyboard (number row) ---------------------------------------
        val keyboardCard = card()
        toggleRow(
            keyboardCard, null, IconView.Kind.KEYBOARD, "Number row",
            "Extra row of digits above the letters. Bangla layouts show " +
                "Bangla digits, English shows Latin digits; long-press a " +
                "digit for the other script. The keyboard gets taller " +
                "while this is on.",
            prefs.getBoolean(Prefs.KEY_NUMBER_ROW, false)
        ) { checked ->
            prefs.edit().putBoolean(Prefs.KEY_NUMBER_ROW, checked).apply()
            true
        }
        // Theme picker (v0.6.5): 12 themes, two per row, each cell a
        // mini preview (theme background, key/function/enter chips,
        // English name, check when selected). Tap applies + persists.
        keyboardCard.addView(divider())
        keyboardCard.addView(headerRow(
            IconView.Kind.PALETTE, "Theme",
            "Keyboard colours. Light Lavender is the default."
        ))
        val savedTheme = prefs.getString(Prefs.KEY_THEME, null)
            ?: if (prefs.getBoolean(Prefs.KEY_DARK_THEME, false)) {
                KeyboardTheme.THEME_DARK
            } else {
                KeyboardTheme.THEME_LIGHT
            }
        var selectedTheme = savedTheme
        val themeCells = mutableListOf<Pair<String, LinearLayout>>()
        fun themeCellBg(value: String, theme: KeyboardTheme) =
            if (value == selectedTheme) {
                roundedBg(theme.keyboardBg, 16f, theme.enterBg)
            } else {
                roundedBg(theme.keyboardBg, 16f, cardBorder)
            }
        KeyboardTheme.ALL.chunked(2).forEach { pair ->
            val gridRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
            }
            pair.forEachIndexed { index, (value, label, theme) ->
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                    minimumHeight = dp(76)
                    isClickable = true
                    contentDescription = "Theme: $label"
                    background = themeCellBg(value, theme)
                    layoutParams = LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                    ).apply { if (index == 1) leftMargin = dp(8) }
                }
                // Mini key row: letter key, function key, enter key.
                val chips = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                }
                listOf(theme.keyBg, theme.keyFunctionBg, theme.enterBg)
                    .forEachIndexed { chipIndex, chipColor ->
                        chips.addView(View(this).apply {
                            background = roundedBg(chipColor, 7f, cardBorder)
                            layoutParams = LinearLayout.LayoutParams(
                                0, dp(22), if (chipIndex == 2) 1.4f else 1f
                            ).apply { if (chipIndex > 0) leftMargin = dp(4) }
                        })
                    }
                cell.addView(chips)
                val nameRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(8) }
                }
                nameRow.addView(TextView(this).apply {
                    text = label
                    textSize = 13.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(theme.text)
                    layoutParams = LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                    )
                })
                val check = TextView(this).apply {
                    text = if (value == selectedTheme) "✓" else ""
                    textSize = 17f
                    setTextColor(theme.enterBg)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
                }
                nameRow.addView(check)
                cell.addView(nameRow)
                themeCells.add(value to cell)
                cell.setOnClickListener {
                    selectedTheme = value
                    prefs.edit().putString(Prefs.KEY_THEME, value).apply()
                    themeCells.forEach { (cellValue, cellView) ->
                        val cellTheme = KeyboardTheme.byName(cellValue)
                        cellView.background = themeCellBg(cellValue, cellTheme)
                        val cellCheck = (cellView.getChildAt(1)
                            as LinearLayout).getChildAt(1) as TextView
                        cellCheck.text =
                            if (cellValue == selectedTheme) "✓" else ""
                    }
                    Toast.makeText(
                        this, "Theme saved — reopen the keyboard to see it.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                gridRow.addView(cell)
            }
            keyboardCard.addView(gridRow)
        }

        // Keyboard height (v0.6.0): 85-120 percent of the default.
        keyboardCard.addView(divider())
        val heightLabel = subText("", 13.5f).apply { setTextColor(navy) }
        fun showHeight(percent: Int) {
            heightLabel.text = "Keyboard height: $percent%"
        }
        showHeight(Prefs.heightPercent(this))
        keyboardCard.addView(heightLabel)
        // Live preview: a key-row bar that grows/shrinks with the slider,
        // so the percent means something before reopening the keyboard.
        val heightPreview = View(this).apply {
            background = roundedBg(Color.parseColor("#C9D2EA"), 14f)
            contentDescription = "Keyboard height preview"
        }
        fun showPreview(percent: Int) {
            val h = (52f * percent / 100f).toInt()
            heightPreview.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(h)
            ).apply { topMargin = dp(8) }
        }
        showPreview(Prefs.heightPercent(this))
        keyboardCard.addView(heightPreview)
        keyboardCard.addView(SeekBar(this).apply {
            max = 35
            progress = Prefs.heightPercent(this@MainActivity) - 85
            minimumHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(
                    seekBar: SeekBar?, progress: Int, fromUser: Boolean
                ) {
                    val percent = 85 + progress
                    showHeight(percent)
                    showPreview(percent)
                    if (fromUser) {
                        prefs.edit()
                            .putInt(Prefs.KEY_HEIGHT_PERCENT, percent).apply()
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        })
        keyboardCard.addView(subText(
            "Applies to the key rows and panels. Reopen the keyboard " +
                "after changing it.", 12.5f
        ))
        body.addView(keyboardCard)

        // ---- learned words -------------------------------------------------
        val learnedCard = card()
        val learnedBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val learnedHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        learnedHeader.addView(iconTile(IconView.Kind.BULB))
        val learnedTexts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
        }
        learnedTexts.addView(titleText("Learned words"))
        learnedSub = subText("")
        learnedTexts.addView(learnedSub)
        learnedHeader.addView(learnedTexts)
        val learnedChevron = TextView(this).apply {
            text = "›"
            textSize = 20f
            setTextColor(secondary)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(48))
        }
        learnedHeader.addView(learnedChevron)
        learnedCard.addView(learnedHeader)
        learnedBox.addView(subText(
            "Words learned from your phonetic typing stay on this phone " +
                "and appear in the suggestion strip while you type."
        ).apply { setPadding(0, dp(10), 0, 0) })
        learnedBox.addView(actionButton("Clear learned words") {
            // Destructive and irreversible: confirm first.
            AlertDialog.Builder(this)
                .setTitle("Clear learned words?")
                .setMessage(
                    "All words learned from your typing will be deleted " +
                        "from this phone. This cannot be undone."
                )
                .setPositiveButton("Clear") { _, _ ->
                    learnedDb.clear()
                    refreshLearned()
                }
                .setNegativeButton("Cancel", null)
                .show()
        })
        learnedCard.addView(learnedBox)
        learnedHeader.setOnClickListener {
            val expand = learnedBox.visibility != View.VISIBLE
            learnedBox.visibility = if (expand) View.VISIBLE else View.GONE
            learnedChevron.text = if (expand) "⌄" else "›"
        }
        body.addView(learnedCard)
        refreshLearned()

        // ---- advanced -------------------------------------------------------
        val advancedCard = card()
        val advancedBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val advancedHeader = headerRow(
            IconView.Kind.SLIDERS, "Advanced",
            "Popup, vibration, sound, delays and voice engine.", "›"
        )
        advancedHeader.setOnClickListener {
            val expand = advancedBox.visibility != View.VISIBLE
            advancedBox.visibility = if (expand) View.VISIBLE else View.GONE
            (advancedHeader.getChildAt(2) as? TextView)?.text = if (expand) "⌄" else "›"
        }
        advancedCard.addView(advancedHeader)

        fun choiceRow(
            label: String,
            options: List<String>,
            currentIndex: Int,
            onPick: (Int) -> Unit
        ) {
            advancedBox.addView(divider())
            advancedBox.addView(subText(label, 13.5f).apply {
                setTextColor(navy)
                setPadding(0, 0, 0, dp(6))
            })
            val spinner = Spinner(this).apply {
                adapter = ArrayAdapter(
                    this@MainActivity, android.R.layout.simple_spinner_dropdown_item, options
                )
                setSelection(currentIndex, false)
                background = roundedBg(Color.parseColor("#EEF4FD"), 12f, cardBorder)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                minimumHeight = dp(48)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(
                        parent: AdapterView<*>?, view: View?, position: Int, id: Long
                    ) = onPick(position)
                    override fun onNothingSelected(parent: AdapterView<*>?) {}
                }
            }
            advancedBox.addView(spinner)
        }

        fun advancedToggle(label: String, key: String, defaultOn: Boolean) {
            advancedBox.addView(divider())
            toggleRow(
                advancedBox, null, null, label, null,
                prefs.getBoolean(key, defaultOn)
            ) { checked ->
                prefs.edit().putBoolean(key, checked).apply()
                true
            }
        }

        val popupOptions = listOf(0, 100, 200, 300)
        choiceRow(
            "Key popup dismiss delay",
            popupOptions.map { if (it == 0) "Default (no delay)" else "${it}ms" },
            popupOptions.indexOf(prefs.getInt(Prefs.KEY_POPUP_DELAY, 0)).coerceAtLeast(0)
        ) { prefs.edit().putInt(Prefs.KEY_POPUP_DELAY, popupOptions[it]).apply() }

        advancedToggle("Keypress vibration", Prefs.KEY_VIBRATION_ON, true)
        val vibrationOptions = listOf(5, 10, 15, 25, 40)
        choiceRow(
            "Keypress vibration duration",
            vibrationOptions.map { "${it}ms" },
            vibrationOptions.indexOf(prefs.getInt(Prefs.KEY_VIBRATION_MS, 15)).coerceAtLeast(0)
        ) { prefs.edit().putInt(Prefs.KEY_VIBRATION_MS, vibrationOptions[it]).apply() }

        advancedToggle("Keypress sound", Prefs.KEY_SOUND_ON, false)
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

        advancedToggle(
            "Emoji for physical keyboard (Alt key shows the emoji panel)",
            Prefs.KEY_EMOJI_PHYSICAL, true
        )
        advancedToggle(
            "Show typed word as the first suggestion in phonetic mode",
            Prefs.KEY_SHOW_TYPED, false
        )
        // Extra keys rows below the suggestion bar (owner v0.7.1,
        // Termux-style ESC/CTRL/ALT/arrows...), default on.
        advancedToggle(
            "Extra keys row (ESC, CTRL, ALT, arrows below the suggestion bar)",
            Prefs.KEY_EXTRA_KEYS, true
        )

        // Voice typing (v0.6.0): mic in the keyboard's top pill uses
        // this engine. Store the component (package/class), display the
        // label. "System default" stores an empty value.
        val voiceLabels = mutableListOf("System default")
        val voiceValues = mutableListOf("")
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            packageManager.queryIntentActivities(intent, 0).forEach { info ->
                val label = info.loadLabel(packageManager).toString()
                val component =
                    "${info.activityInfo.packageName}/${info.activityInfo.name}"
                if (label.isNotBlank() && component !in voiceValues) {
                    voiceLabels.add(label)
                    voiceValues.add(component)
                }
            }
        } catch (e: Exception) {
            // Keep "System default" only.
        }
        val savedEngine = prefs.getString(Prefs.KEY_VOICE_ENGINE, "") ?: ""
        choiceRow(
            "Voice typing engine",
            voiceLabels,
            voiceValues.indexOf(savedEngine).coerceAtLeast(0)
        ) { prefs.edit().putString(Prefs.KEY_VOICE_ENGINE, voiceValues[it]).apply() }
        advancedBox.addView(subText(
            "Tap the mic in the keyboard's top bar to dictate — Bangla " +
                "in Bangla layouts, English in the English layout. The " +
                "phone's speech engine does the recognition and may work " +
                "online depending on the engine. Microphone permission is asked " +
                "the first time you tap the mic.", 12.5f
        ).apply { setPadding(0, dp(8), 0, 0) })

        // Real-time translate pack (v0.7.0): status + download/delete.
        advancedBox.addView(divider())
        advancedBox.addView(subText("Real-time translate", 13.5f).apply {
            setTextColor(navy)
            setPadding(0, 0, 0, dp(6))
        })
        val translateStatus = subText("Checking language pack…")
        advancedBox.addView(translateStatus)
        // v0.7.3: honest download progress. ML Kit on Android
        // reports no percentage, so indeterminate bar + elapsed.
        val translateProgress = ProgressBar(
            this, null, android.R.attr.progressBarStyleHorizontal
        ).apply {
            isIndeterminate = true
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(6)
            ).apply { topMargin = dp(8) }
        }
        advancedBox.addView(translateProgress)
        val translateEngine = TranslateEngine()
        val progressHandler = Handler(Looper.getMainLooper())
        lateinit var refreshTranslate: () -> Unit
        val translateButton = actionButton("Download language pack") {
            translateStatus.text = "Working…"
            translateEngine.checkPackDownloaded { downloaded ->
                if (downloaded) {
                    translateEngine.deletePack { refreshTranslate() }
                } else {
                    val startedAt = SystemClock.elapsedRealtime()
                    translateProgress.visibility = View.VISIBLE
                    val ticker = object : Runnable {
                        override fun run() {
                            val sec = (SystemClock.elapsedRealtime() -
                                startedAt) / 1000L
                            translateStatus.text =
                                "Downloading language pack (~30 MB)… " +
                                    sec + "s"
                            progressHandler.postDelayed(this, 500L)
                        }
                    }
                    ticker.run()
                    translateEngine.downloadPack { ok ->
                        progressHandler.removeCallbacks(ticker)
                        translateProgress.visibility = View.GONE
                        if (!ok) {
                            translateStatus.text =
                                "Download failed — check internet and try again."
                        }
                        refreshTranslate()
                    }
                }
            }
        }
        refreshTranslate = {
            translateEngine.checkPackDownloaded { downloaded ->
                if (downloaded) {
                    translateStatus.text =
                        "Bengali language pack is downloaded. " +
                            "Translation runs on this phone, offline."
                    translateButton.text = "Delete language pack"
                } else {
                    translateStatus.text =
                        "Bengali language pack is not downloaded yet " +
                            "(about 30 MB, Wi-Fi recommended). Open the " +
                            "gear panel in the keyboard and tap Translate, " +
                            "or download it here."
                    translateButton.text = "Download language pack"
                }
            }
        }
        advancedBox.addView(translateButton)
        advancedBox.addView(subText(
            "Internet is used only to download the language pack. " +
                "After that, Bangla ⇄ English translation runs on the " +
                "phone and your typed text is not sent anywhere. " +
                "Google ML Kit may contact Google for model updates " +
                "and sends performance metrics, per its terms.", 12.5f
        ).apply { setPadding(0, dp(8), 0, 0) })
        refreshTranslate()

        // Auto update check (v0.7.5, owner order): GitHub Releases
        // latest vs installed version, max once per 24h automatically.
        advancedToggle(
            "Check for updates automatically (once a day)",
            Prefs.KEY_UPDATE_CHECK, true
        )
        val updateStatus = subText("")
        advancedBox.addView(updateStatus)
        lateinit var refreshUpdate: () -> Unit
        val updateDownloadButton = actionButton("Download update") {
            UpdateChecker.openDownload(this)
        }
        refreshUpdate = {
            val current = UpdateChecker.currentVersion(this)
            val latest = UpdateChecker.latestKnown(this)
            when {
                UpdateChecker.updateAvailable(this) -> {
                    updateStatus.text =
                        "Update available: v$latest (you have v$current)."
                    updateDownloadButton.visibility = View.VISIBLE
                }
                latest.isNotEmpty() -> {
                    updateStatus.text =
                        "You are up to date (v$current, latest v$latest)."
                    updateDownloadButton.visibility = View.GONE
                }
                else -> {
                    updateStatus.text = "Current version: v$current."
                    updateDownloadButton.visibility = View.GONE
                }
            }
        }
        advancedBox.addView(actionButton("Check for updates now") {
            updateStatus.text = "Checking for updates…"
            UpdateChecker.check(this, force = true) { result ->
                if (result == UpdateChecker.Result.FAILED) {
                    updateStatus.text =
                        "Could not check — check internet and try again. " +
                            "Current version: v" +
                            UpdateChecker.currentVersion(this) + "."
                    updateDownloadButton.visibility =
                        if (UpdateChecker.updateAvailable(this))
                            View.VISIBLE else View.GONE
                } else {
                    refreshUpdate()
                }
            }
        })
        advancedBox.addView(updateDownloadButton)
        advancedBox.addView(subText(
            "The check asks GitHub for the latest UDC Keyboard release " +
                "version only — no typed text or personal data is sent. " +
                "Updates are never installed silently; tapping Download " +
                "opens the APK in your browser and Android asks you to " +
                "confirm the install.", 12.5f
        ).apply { setPadding(0, dp(8), 0, 0) })
        refreshUpdate()
        // App-open automatic check (throttled to once per 24h inside
        // UpdateChecker). A newly found update prompts once per
        // version; failure stays silent.
        UpdateChecker.check(this, force = false) { result ->
            refreshUpdate()
            if (result == UpdateChecker.Result.UPDATE_AVAILABLE) {
                val latest = UpdateChecker.latestKnown(this)
                val prefs2 = getSharedPreferences(
                    Prefs.NAME, Context.MODE_PRIVATE
                )
                if (prefs2.getString(Prefs.KEY_UPDATE_PROMPTED, "") != latest) {
                    prefs2.edit()
                        .putString(Prefs.KEY_UPDATE_PROMPTED, latest).apply()
                    AlertDialog.Builder(this)
                        .setTitle("Update available")
                        .setMessage(
                            "UDC Keyboard v$latest is available " +
                                "(you have v" +
                                UpdateChecker.currentVersion(this) + ")."
                        )
                        .setPositiveButton("Download") { _, _ ->
                            UpdateChecker.openDownload(this)
                        }
                        .setNegativeButton("Later", null)
                        .show()
                }
            }
        }

        advancedCard.addView(advancedBox)
        body.addView(advancedCard)

        // ---- about & credits -------------------------------------------------
        val aboutCard = card()
        val aboutBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val aboutHeader = headerRow(
            IconView.Kind.INFO, "About & Credits",
            "Version, privacy and third-party licences.", "›"
        )
        aboutHeader.setOnClickListener {
            val expand = aboutBox.visibility != View.VISIBLE
            aboutBox.visibility = if (expand) View.VISIBLE else View.GONE
            (aboutHeader.getChildAt(2) as? TextView)?.text = if (expand) "⌄" else "›"
        }
        aboutCard.addView(aboutHeader)
        aboutBox.addView(subText(
            "UDC Keyboard v" + UpdateChecker.currentVersion(this) + " — typing is offline. Permissions: " +
                "vibration for keypress feedback, microphone only " +
                "while you dictate with the mic button (recognition is " +
                "done by the phone's speech engine, which may work " +
                "online), and internet only to download the translate " +
                "language pack (translation then runs on the phone) " +
                "and to check GitHub once a day for a newer app " +
                "version (version number only, nothing personal; " +
                "can be turned off in Advanced). " +
                "Your typing, clipboard history and recent emoji never " +
                "leave the phone through this app."
        ).apply { setPadding(0, dp(10), 0, dp(6)) })
        aboutBox.addView(titleText("Credits", 15f).apply {
            setPadding(0, dp(6), 0, dp(4))
        })
        // Dedicated Credits section (owner instruction): every third-party
        // component with its licence. Add new entries to this list.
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
            "Real-time translation — Google ML Kit on-device Translation " +
                "(Bengali ⇄ English). Translations are powered by Google; " +
                "Google disclaims all warranties related to the " +
                "translations, express or implied, including accuracy. " +
                "ML Kit runs on-device and does not send your text to " +
                "Google; it may contact Google for model updates and " +
                "sends performance/utilisation metrics per the ML Kit " +
                "Terms of Service (developers.google.com/ml-kit/terms).",
            "Emoji — standard Unicode emoji characters, grouped into " +
                "categories by UDC Keyboard and rendered by the phone's " +
                "system emoji font. No emoji images are bundled.",
            "Everything else — keyboard code, design, settings and the small " +
                "built-in common-word list — is original to UDC Keyboard. " +
                "No proprietary code, assets, logos or dictionary data from any " +
                "other keyboard app are used."
        )
        credits.forEach { credit ->
            aboutBox.addView(subText("•  $credit").apply {
                setPadding(0, 0, 0, dp(8))
            })
        }
        aboutCard.addView(aboutBox)
        body.addView(aboutCard)

        // ---- root: gradient/wave background behind the scroll ---------------
        scrollView = ScrollView(this).apply {
            isFillViewport = true
            addView(body)
        }
        val root = FrameLayout(this)
        // Top inset (v0.6.4, owner screenshot): header title was
        // clipped under the status bar on edge-to-edge devices.
        root.setOnApplyWindowInsetsListener { _, insets ->
            body.setPadding(
                dp(16), dp(20) + insets.systemWindowInsetTop,
                dp(16), dp(120) + insets.systemWindowInsetBottom
            )
            insets
        }
        root.addView(BackgroundView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        })
        root.addView(scrollView.apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        })
        setContentView(root)
    }

    private fun refreshLearned() {
        learnedSub.text =
            "${learnedDb.totalWords()} words learned. Tap to view your learned words."
    }

    override fun onResume() {
        super.onResume()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val enabled = imm.enabledInputMethodList.any { it.packageName == packageName }
        val current = Settings.Secure.getString(
            contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD
        )
        val isDefault = current != null && current.startsWith(packageName)
        statusIcon.isDefault = isDefault
        when {
            isDefault -> {
                statusCard.background =
                    roundedBg(Color.parseColor("#DFF3E4"), 24f, Color.parseColor("#B9E4C6"))
                statusTitle.text = "Default Keyboard"
                statusSub.text = "UDC Keyboard is now your default keyboard."
                setupBox.visibility = View.GONE
            }
            enabled -> {
                statusCard.background =
                    roundedBg(Color.argb(242, 255, 255, 255), 24f, cardBorder)
                statusTitle.text = "Almost there"
                statusSub.text = "Keyboard is enabled — now choose it as default in step 2."
                setupBox.visibility = View.VISIBLE
                // Step 1 is done: say so and hide its button instead of
                // offering the same action again.
                step1Text.text = "Step 1 — Done, UDC Keyboard is enabled."
                step1Button.visibility = View.GONE
            }
            else -> {
                statusCard.background =
                    roundedBg(Color.argb(242, 255, 255, 255), 24f, cardBorder)
                statusTitle.text = "Set up UDC Keyboard"
                statusSub.text = "Keyboard is not enabled yet — start with step 1."
                setupBox.visibility = View.VISIBLE
                step1Text.text = "Step 1 — Open Settings and enable UDC Keyboard."
                step1Button.visibility = View.VISIBLE
            }
        }
        if (::learnedSub.isInitialized) refreshLearned()
    }
}

/** iOS-style toggle: blue track when on, grey when off, white knob. */
private class ToggleView(context: Context, private val accent: Int) : View(context) {
    var isChecked: Boolean = false
        set(value) { field = value; invalidate() }
    /** Return false to reject the change (e.g. last-layout guard). */
    var onToggle: ((Boolean) -> Boolean)? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        isClickable = true
        setOnClickListener {
            val next = !isChecked
            if (onToggle?.invoke(next) != false) isChecked = next
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // Track is 52x32dp centred in the (taller) touch area.
        val density = resources.displayMetrics.density
        val h = minOf(height.toFloat(), 32f * density)
        val w = minOf(width.toFloat(), 52f * density)
        val left = (width - w) / 2f
        val top = (height - h) / 2f
        paint.color = if (isChecked) accent else Color.parseColor("#C7D2E4")
        canvas.drawRoundRect(RectF(left, top, left + w, top + h), h / 2f, h / 2f, paint)
        val knobR = h / 2f - h * 0.09f
        val knobX = if (isChecked) left + w - h / 2f else left + h / 2f
        paint.color = Color.argb(50, 11, 20, 36)
        canvas.drawCircle(knobX, top + h / 2f + h * 0.04f, knobR, paint)
        paint.color = Color.WHITE
        canvas.drawCircle(knobX, top + h / 2f, knobR, paint)
    }
}

/** Small own-drawn line icons (stroke style, accent colour). */
private class IconView(
    context: Context,
    private val kind: Kind,
    private val color: Int
) : View(context) {
    enum class Kind { KEYBOARD, LAYERS, PALETTE, BULB, GLOBE, PENCIL, SLIDERS, INFO }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val u = minOf(w, h) / 24f // design unit on a 24 grid
        val ox = (w - 24f * u) / 2f
        val oy = (h - 24f * u) / 2f
        fun x(v: Float) = ox + v * u
        fun y(v: Float) = oy + v * u
        paint.color = color
        paint.strokeWidth = 1.9f * u
        fill.color = color
        when (kind) {
            Kind.KEYBOARD -> {
                canvas.drawRoundRect(RectF(x(2f), y(6f), x(22f), y(18f)), 3f * u, 3f * u, paint)
                for (row in 0..1) for (col in 0..4) {
                    canvas.drawCircle(x(5.5f + col * 3.25f), y(9.5f + row * 4f), 1.05f * u, fill)
                }
                canvas.drawLine(x(8f), y(16f), x(16f), y(16f), paint)
            }
            Kind.LAYERS -> {
                for (i in 0..2) {
                    val top = 4f + i * 5f
                    val path = Path().apply {
                        moveTo(x(12f), y(top))
                        lineTo(x(21f), y(top + 4.5f))
                        lineTo(x(12f), y(top + 9f))
                        lineTo(x(3f), y(top + 4.5f))
                        close()
                    }
                    if (i == 0) canvas.drawPath(path, fill) else canvas.drawPath(path, paint)
                }
            }
            Kind.PALETTE -> {
                canvas.drawCircle(x(12f), y(12f), 9f * u, paint)
                listOf(8f to 9f, 13f to 7.5f, 16.5f to 11f, 9f to 14.5f).forEach { (cx, cy) ->
                    canvas.drawCircle(x(cx), y(cy), 1.5f * u, fill)
                }
                canvas.drawCircle(x(15.5f), y(15.5f), 2.2f * u, paint)
            }
            Kind.BULB -> {
                canvas.drawCircle(x(12f), y(10f), 6f * u, paint)
                canvas.drawLine(x(9.5f), y(18f), x(14.5f), y(18f), paint)
                canvas.drawLine(x(10.5f), y(21f), x(13.5f), y(21f), paint)
                canvas.drawLine(x(12f), y(1.5f), x(12f), y(3f), paint)
                canvas.drawLine(x(4f), y(5f), x(5.2f), y(6.2f), paint)
                canvas.drawLine(x(20f), y(5f), x(18.8f), y(6.2f), paint)
            }
            Kind.GLOBE -> {
                canvas.drawCircle(x(12f), y(12f), 9f * u, paint)
                canvas.drawOval(RectF(x(7.5f), y(3f), x(16.5f), y(21f)), paint)
                canvas.drawLine(x(3.4f), y(9f), x(20.6f), y(9f), paint)
                canvas.drawLine(x(3.4f), y(15f), x(20.6f), y(15f), paint)
            }
            Kind.PENCIL -> {
                val path = Path().apply {
                    moveTo(x(4f), y(20f))
                    lineTo(x(5.5f), y(15f))
                    lineTo(x(16.5f), y(4f))
                    lineTo(x(20f), y(7.5f))
                    lineTo(x(9f), y(18.5f))
                    close()
                }
                canvas.drawPath(path, paint)
                canvas.drawLine(x(14.5f), y(6f), x(18f), y(9.5f), paint)
            }
            Kind.SLIDERS -> {
                listOf(7f, 12f, 17f).forEachIndexed { i, ly ->
                    canvas.drawLine(x(4f), y(ly), x(20f), y(ly), paint)
                    val kx = listOf(9f, 15f, 7f)[i]
                    fill.color = Color.WHITE
                    canvas.drawCircle(x(kx), y(ly), 2.4f * u, fill)
                    fill.color = color
                    canvas.drawCircle(x(kx), y(ly), 2.4f * u, paint)
                }
            }
            Kind.INFO -> {
                canvas.drawCircle(x(12f), y(12f), 9f * u, paint)
                canvas.drawCircle(x(12f), y(8f), 1.3f * u, fill)
                canvas.drawLine(x(12f), y(11.5f), x(12f), y(16.5f), paint)
            }
        }
    }
}

/** Green check circle when default; blue keyboard tile while setting up. */
private class StatusIconView(context: Context) : View(context) {
    var isDefault: Boolean = false
        set(value) { field = value; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f
        if (isDefault) {
            paint.color = Color.parseColor("#16A34A")
            canvas.drawCircle(cx, cy, r, paint)
            stroke.color = Color.WHITE
            stroke.strokeWidth = r * 0.16f
            val path = Path().apply {
                moveTo(cx - r * 0.45f, cy + r * 0.02f)
                lineTo(cx - r * 0.14f, cy + r * 0.36f)
                lineTo(cx + r * 0.5f, cy - r * 0.38f)
            }
            canvas.drawPath(path, stroke)
        } else {
            paint.color = Color.parseColor("#E3EEFD")
            canvas.drawRoundRect(
                RectF(0f, 0f, width.toFloat(), height.toFloat()), r * 0.55f, r * 0.55f, paint
            )
            val icon = IconView(context, IconView.Kind.KEYBOARD, Color.parseColor("#0B63E5"))
            icon.layout(0, 0, width, height)
            canvas.save()
            canvas.scale(0.72f, 0.72f, cx, cy)
            icon.draw(canvas)
            canvas.restore()
        }
    }
}

/**
 * App icon tile: blue rounded square, white simplified Bangladesh map
 * silhouette (own polygon, approximate) above a white keyboard glyph.
 */
private class AppIconView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        paint.shader = LinearGradient(
            0f, 0f, w, h,
            Color.parseColor("#1B7BF2"), Color.parseColor("#0B4FD6"),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(RectF(0f, 0f, w, h), w * 0.26f, w * 0.26f, paint)
        paint.shader = null
        // Simplified Bangladesh silhouette (own approximate polygon).
        val mapPts = listOf(
            0.44f to 0.10f, 0.53f to 0.07f, 0.58f to 0.15f, 0.67f to 0.17f,
            0.71f to 0.27f, 0.65f to 0.35f, 0.69f to 0.43f, 0.61f to 0.50f,
            0.56f to 0.44f, 0.51f to 0.53f, 0.45f to 0.46f, 0.39f to 0.50f,
            0.35f to 0.41f, 0.29f to 0.37f, 0.33f to 0.28f, 0.29f to 0.20f,
            0.37f to 0.16f
        )
        val map = Path()
        mapPts.forEachIndexed { i, (px, py) ->
            if (i == 0) map.moveTo(px * w, py * h) else map.lineTo(px * w, py * h)
        }
        map.close()
        paint.color = Color.WHITE
        canvas.drawPath(map, paint)
        // Keyboard glyph.
        val kb = RectF(w * 0.16f, h * 0.58f, w * 0.84f, h * 0.86f)
        canvas.drawRoundRect(kb, w * 0.07f, w * 0.07f, paint)
        paint.color = Color.parseColor("#0B63E5")
        for (row in 0..1) for (col in 0..4) {
            val left = w * (0.225f + col * 0.125f)
            val top = h * (0.635f + row * 0.115f)
            canvas.drawRoundRect(
                RectF(left, top, left + w * 0.085f, top + h * 0.075f),
                w * 0.02f, w * 0.02f, paint
            )
        }
    }
}

/**
 * Light blue gradient background with soft wave shapes and a subtle
 * own-drawn Jatiyo Sriti Soudho (National Martyrs' Memorial) silhouette
 * at the bottom-right, behind the scrolling cards.
 */
private class BackgroundView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        paint.shader = LinearGradient(
            0f, 0f, 0f, h,
            Color.parseColor("#EAF2FE"), Color.parseColor("#D6E6FC"),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // Soft wave, top-right.
        paint.color = Color.argb(90, 120, 175, 250)
        var path = Path().apply {
            moveTo(w * 0.45f, 0f)
            cubicTo(w * 0.75f, h * 0.02f, w * 0.72f, h * 0.16f, w, h * 0.20f)
            lineTo(w, 0f)
            close()
        }
        canvas.drawPath(path, paint)
        paint.color = Color.argb(60, 90, 155, 245)
        path = Path().apply {
            moveTo(w * 0.62f, 0f)
            cubicTo(w * 0.85f, h * 0.03f, w * 0.85f, h * 0.12f, w, h * 0.15f)
            lineTo(w, 0f)
            close()
        }
        canvas.drawPath(path, paint)

        // Soft waves, bottom.
        paint.color = Color.argb(70, 130, 180, 248)
        path = Path().apply {
            moveTo(0f, h * 0.94f)
            cubicTo(w * 0.30f, h * 0.88f, w * 0.55f, h * 0.99f, w, h * 0.93f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        canvas.drawPath(path, paint)
        paint.color = Color.argb(50, 100, 160, 240)
        path = Path().apply {
            moveTo(0f, h * 0.97f)
            cubicTo(w * 0.35f, h * 0.92f, w * 0.65f, h * 1.0f, w, h * 0.96f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        canvas.drawPath(path, paint)

        drawSoudho(canvas, w, h)
    }

    /** Triangular fins converging to one apex — simplified silhouette. */
    private fun drawSoudho(canvas: Canvas, w: Float, h: Float) {
        val baseY = h * 0.985f
        val apexX = w * 0.86f
        val apexY = h - h * 0.16f
        val halfBase = w * 0.16f
        paint.color = Color.argb(110, 90, 150, 235)
        // Ground mound.
        canvas.drawOval(
            RectF(apexX - halfBase * 1.5f, baseY - h * 0.012f,
                apexX + halfBase * 1.5f, baseY + h * 0.02f), paint
        )
        // Fins: thin triangles from spread-out base points to the apex.
        val fins = 7
        for (i in 0 until fins) {
            val t = i.toFloat() / (fins - 1)
            val bx = apexX - halfBase + 2f * halfBase * t
            val finW = halfBase * 0.10f
            val path = Path().apply {
                moveTo(bx - finW, baseY)
                lineTo(apexX, apexY)
                lineTo(bx + finW, baseY)
                close()
            }
            canvas.drawPath(path, paint)
        }
        // Small tree blobs at the sides.
        paint.color = Color.argb(80, 90, 150, 235)
        canvas.drawCircle(apexX - halfBase * 1.35f, baseY - h * 0.018f, w * 0.035f, paint)
        canvas.drawCircle(apexX + halfBase * 1.30f, baseY - h * 0.014f, w * 0.028f, paint)
    }
}
