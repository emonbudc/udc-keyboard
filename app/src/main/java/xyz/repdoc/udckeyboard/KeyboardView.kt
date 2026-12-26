package xyz.repdoc.udckeyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

enum class LayoutMode { PHONETIC, JATIYO, ENGLISH, SYMBOLS, EMOJI }

enum class KeyType { CHAR, SHIFT, BACKSPACE, SPACE, ENTER, SYMBOL_TOGGLE, EMOJI_TOGGLE, COMMA, PERIOD }

data class Key(
    val label: String,
    val hint: String = "",
    val type: KeyType = KeyType.CHAR,
    val weight: Float = 1f,
    val output: String = label,
    val shiftOutput: String = ""
)

interface KeyboardListener {
    fun onChar(text: String)
    fun onBackspace()
    fun onSpace()
    fun onEnter()
    fun onSpaceSwipe()
    fun onSuggestionTap()
}

/**
 * Custom-drawn keyboard surface. Structure follows replica/design/components.md:
 * suggestion strip on top, QWERTY rows with corner hints, wide shift/backspace,
 * bottom row ?123 / emoji / comma / spacebar (◀ layout ▶) / period-dari / enter.
 */
class KeyboardView(context: Context) : View(context) {

    var listener: KeyboardListener? = null
    var theme: KeyboardTheme = KeyboardTheme.LIGHT
        set(value) { field = value; invalidate() }

    var mode: LayoutMode = LayoutMode.PHONETIC
        private set
    private var previousMode: LayoutMode = LayoutMode.PHONETIC
    var shiftOn: Boolean = false
        private set
    var suggestion: String = ""
        set(value) { field = value; invalidate() }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val handler = Handler(Looper.getMainLooper())

    private data class PlacedKey(val key: Key, val rect: RectF)
    private var placed: List<PlacedKey> = emptyList()
    private var suggestionRect = RectF()
    private var pressed: PlacedKey? = null
    private var downX = 0f
    private var longPressFired = false
    private var repeatRunnable: Runnable? = null

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
    private fun sp(v: Float): Float = v * resources.displayMetrics.scaledDensity

    fun setMode(newMode: LayoutMode) {
        if (newMode == LayoutMode.SYMBOLS || newMode == LayoutMode.EMOJI) {
            if (mode != LayoutMode.SYMBOLS && mode != LayoutMode.EMOJI) previousMode = mode
        } else {
            previousMode = newMode
        }
        shiftOn = false
        mode = newMode
        requestLayout()
        invalidate()
    }

    fun toggleShift() {
        shiftOn = !shiftOn
        invalidate()
    }

    fun layoutName(): String = when (if (mode == LayoutMode.SYMBOLS || mode == LayoutMode.EMOJI) previousMode else mode) {
        LayoutMode.PHONETIC -> "অভ্র"
        LayoutMode.JATIYO -> "জাতীয়"
        else -> "English"
    }

    fun baseMode(): LayoutMode =
        if (mode == LayoutMode.SYMBOLS || mode == LayoutMode.EMOJI) previousMode else mode

    private fun letterRows(): List<List<Key>> {
        fun row(chars: String, hints: List<String>): List<Key> =
            chars.mapIndexed { i, c -> Key(c.toString(), hints.getOrElse(i) { "" }) }
        return listOf(
            row("qwertyuiop", listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")),
            row("asdfghjkl", listOf("@", "#", "&", "*", "-", "!", "?", "(", ")")),
            listOf(Key("⇧", type = KeyType.SHIFT, weight = 1.5f)) +
                row("zxcvbnm", listOf("\"", "", "", "", "'", ":", "/")) +
                listOf(Key("⌫", type = KeyType.BACKSPACE, weight = 1.5f)),
            bottomRow()
        )
    }


    /**
     * Jatiyo (National) layout — Bangladesh standard BDS 1738 keymap as in
     * xkeyboard-config symbols/bd (BCC specification), cross-checked with
     * the EveryKeyboard National chart. Base label + shift variant (corner
     * hint). F=ব/ভ, H=া/অ per BCC/xkb (one third-party macOS port swaps
     * F/H; the standard was followed — see replica/build-log.md).
     */
    private fun jatiyoRows(): List<List<Key>> {
        fun row(pairs: List<Pair<String, String>>): List<Key> =
            pairs.map { (base, shift) -> Key(base, hint = shift, output = base, shiftOutput = shift) }
        return listOf(
            row(listOf(
                "ঙ" to "ং", "য" to "য়", "ড" to "ঢ", "প" to "ফ", "ট" to "ঠ",
                "চ" to "ছ", "জ" to "ঝ", "হ" to "ঞ", "গ" to "ঘ", "ড়" to "ঢ়"
            )),
            row(listOf(
                "ৃ" to "ৗ", "ু" to "ূ", "ি" to "ী", "ব" to "ভ", "্" to "।",
                "া" to "অ", "ক" to "খ", "ত" to "থ", "দ" to "ধ"
            )),
            listOf(Key("⇧", type = KeyType.SHIFT, weight = 1.5f)) +
                row(listOf(
                    "ঁ" to "ঃ", "ো" to "ৌ", "ে" to "ৈ", "র" to "ল",
                    "ন" to "ণ", "স" to "ষ", "ম" to "শ"
                )) +
                listOf(Key("⌫", type = KeyType.BACKSPACE, weight = 1.5f)),
            bottomRow()
        )
    }

    private fun symbolRows(): List<List<Key>> {
        fun row(items: List<String>): List<Key> = items.map { Key(it) }
        return listOf(
            row(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")),
            row(listOf("@", "#", "৳", "%", "&", "-", "+", "(", ")")),
            listOf(Key("=/<", type = KeyType.CHAR, weight = 1.5f, output = "=")) +
                row(listOf("*", "\"", "'", ":", ";", "!", "?")) +
                listOf(Key("⌫", type = KeyType.BACKSPACE, weight = 1.5f)),
            bottomRow(symbolMode = true)
        )
    }

    private fun emojiRows(): List<List<Key>> {
        val emojis = listOf(
            "😀", "😁", "😂", "🤣", "😊", "😍", "😘", "😎", "🤔", "😴",
            "😢", "😭", "😡", "👍", "👎", "🙏", "👏", "🔥", "❤️", "💔",
            "🎉", "🌹", "☀️", "🌙", "⭐", "✅", "❌", "⏰", "📱", "💰"
        )
        val rows = emojis.chunked(10).map { chunk -> chunk.map { Key(it) } }.toMutableList()
        rows.add(bottomRow())
        return rows
    }

    private fun bottomRow(symbolMode: Boolean = false): List<Key> {
        val bangla = baseMode() != LayoutMode.ENGLISH
        return listOf(
            Key(if (symbolMode) "ABC" else "?123", type = KeyType.SYMBOL_TOGGLE, weight = 1.3f),
            // U+FE0E forces text presentation: monochrome outline face in key
            // text colour, not the coloured emoji glyph Android picks by default.
            Key("☺︎", type = KeyType.EMOJI_TOGGLE, weight = 1f),
            Key(",", hint = "…", type = KeyType.COMMA, weight = 1f),
            Key("◀  ${layoutName()}  ▶", type = KeyType.SPACE, weight = 4.2f),
            Key(if (bangla) "।" else ".", type = KeyType.PERIOD, weight = 1f),
            Key("⏎", type = KeyType.ENTER, weight = 1.3f)
        )
    }

    private fun rows(): List<List<Key>> = when (mode) {
        LayoutMode.PHONETIC, LayoutMode.ENGLISH -> letterRows()
        LayoutMode.JATIYO -> jatiyoRows()
        LayoutMode.SYMBOLS -> symbolRows()
        LayoutMode.EMOJI -> emojiRows()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val landscape = resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val keyH = dp(if (landscape) 40f else 52f)
        val stripH = dp(44f)
        val height = (stripH + rows().size * (keyH + dp(4f)) + dp(8f)).toInt()
        setMeasuredDimension(width, height)
    }

    private fun layoutKeys() {
        val landscape = resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val keyH = dp(if (landscape) 40f else 52f)
        val gap = dp(4f)
        val stripH = dp(44f)
        suggestionRect = RectF(0f, 0f, width.toFloat(), stripH)
        val result = mutableListOf<PlacedKey>()
        var y = stripH + gap
        // Key unit from the 10-key row: 10 units + 9 inner gaps + 2 side
        // pads (= gap each) exactly fill the width. The inset 9-key row
        // (all weight 1) reuses that unit and is centred; every other row
        // (10-key, shift, bottom, symbol, emoji) stretches its unit so
        // content + one gap of padding on each side exactly fills the width.
        // (v0.1.0 bug: 9-key rows got a wider unit AND a half-unit offset,
        // pushing 'l' and backspace off the right edge.)
        val unit10 = (width - gap * 11f) / 10f
        for (row in rows()) {
            val totalWeight = row.sumOf { it.weight.toDouble() }.toFloat()
            val innerGaps = gap * (row.size - 1)
            val inset = row.size == 9 && row.all { it.weight == 1f }
            val unit = if (inset) unit10
                else (width - gap * 2f - innerGaps) / totalWeight
            val contentWidth = totalWeight * unit + innerGaps
            var x = (width - contentWidth) / 2f
            for (key in row) {
                val w = unit * key.weight
                result.add(PlacedKey(key, RectF(x, y, x + w, y + keyH)))
                x += w + gap
            }
            y += keyH + gap
        }
        placed = result
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        layoutKeys()
        canvas.drawColor(theme.keyboardBg)

        // Suggestion strip
        paint.color = theme.suggestionBg
        canvas.drawRect(suggestionRect, paint)
        textPaint.color = theme.text
        textPaint.textSize = sp(17f)
        val stripText = if (suggestion.isNotEmpty()) suggestion else "UDC Keyboard"
        if (suggestion.isEmpty()) textPaint.color = theme.textSecondary
        val ty = suggestionRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(stripText, suggestionRect.centerX(), ty, textPaint)

        for (pk in placed) {
            val key = pk.key
            val isFunction = key.type != KeyType.CHAR && key.type != KeyType.SPACE
            paint.color = when {
                pressed === pk -> theme.keyPressedBg
                isFunction -> theme.keyFunctionBg
                else -> theme.keyBg
            }
            canvas.drawRoundRect(pk.rect, dp(8f), dp(8f), paint)

            var label = key.label
            if (shiftOn && key.shiftOutput.isNotEmpty()) {
                label = key.shiftOutput
            } else if (key.type == KeyType.CHAR && label.length == 1 && label[0].isLetter() && label[0].code < 128 && shiftOn) {
                label = label.uppercase()
            }
            textPaint.color = if (key.type == KeyType.SPACE) theme.textSecondary else theme.text
            textPaint.textSize = when (key.type) {
                KeyType.SPACE -> sp(15f)
                KeyType.SYMBOL_TOGGLE -> sp(15f)
                // Dari (U+0964) is a thin vertical stroke; draw it larger and
                // bold so it reads as ।, not as a faint '|'.
                KeyType.PERIOD -> sp(24f)
                KeyType.EMOJI_TOGGLE -> sp(21f)
                else -> sp(19f)
            }
            textPaint.isFakeBoldText = key.type == KeyType.PERIOD
            if (key.type == KeyType.SHIFT && shiftOn) textPaint.color = theme.accent
            val labelY = pk.rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(label, pk.rect.centerX(), labelY, textPaint)

            if (key.hint.isNotEmpty()) {
                textPaint.isFakeBoldText = false
                textPaint.color = theme.textSecondary
                textPaint.textSize = sp(10f)
                textPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText(key.hint, pk.rect.right - dp(5f), pk.rect.top + dp(14f), textPaint)
                textPaint.textAlign = Paint.Align.CENTER
            }
        }
    }

    private fun keyAt(x: Float, y: Float): PlacedKey? =
        placed.firstOrNull { it.rect.contains(x, y) }

    private fun fireKey(key: Key) {
        val l = listener ?: return
        when (key.type) {
            KeyType.CHAR -> {
                var out = key.output
                if (shiftOn && key.shiftOutput.isNotEmpty()) {
                    out = key.shiftOutput
                } else if (out.length == 1 && out[0].isLetter() && out[0].code < 128 && shiftOn) {
                    out = out.uppercase()
                }
                l.onChar(out)
                if (mode == LayoutMode.JATIYO && shiftOn) {
                    shiftOn = false
                    invalidate()
                }
            }
            KeyType.SHIFT -> toggleShift()
            KeyType.BACKSPACE -> l.onBackspace()
            KeyType.SPACE -> l.onSpace()
            KeyType.ENTER -> l.onEnter()
            KeyType.COMMA -> l.onChar(",")
            KeyType.PERIOD -> l.onChar(key.label)
            KeyType.SYMBOL_TOGGLE ->
                setMode(if (mode == LayoutMode.SYMBOLS) previousMode else LayoutMode.SYMBOLS)
            KeyType.EMOJI_TOGGLE ->
                setMode(if (mode == LayoutMode.EMOJI) previousMode else LayoutMode.EMOJI)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                longPressFired = false
                if (suggestionRect.contains(event.x, event.y)) {
                    pressed = null
                    return true
                }
                pressed = keyAt(event.x, event.y)
                invalidate()
                val pk = pressed
                if (pk != null) {
                    val runnable = object : Runnable {
                        override fun run() {
                            when {
                                pk.key.type == KeyType.BACKSPACE -> {
                                    longPressFired = true
                                    listener?.onBackspace()
                                    handler.postDelayed(this, 60)
                                }
                                pk.key.hint.isNotEmpty() && pk.key.hint != "…" -> {
                                    longPressFired = true
                                    listener?.onChar(pk.key.hint)
                                }
                            }
                        }
                    }
                    repeatRunnable = runnable
                    handler.postDelayed(runnable, 400)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                repeatRunnable?.let { handler.removeCallbacks(it) }
                repeatRunnable = null
                val pk = pressed
                pressed = null
                invalidate()
                if (suggestionRect.contains(event.x, event.y)) {
                    if (suggestion.isNotEmpty()) listener?.onSuggestionTap()
                    return true
                }
                if (pk != null && !longPressFired) {
                    if (pk.key.type == KeyType.SPACE && abs(event.x - downX) > dp(48f)) {
                        listener?.onSpaceSwipe()
                    } else {
                        fireKey(pk.key)
                    }
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                repeatRunnable?.let { handler.removeCallbacks(it) }
                repeatRunnable = null
                pressed = null
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDetachedFromWindow() {
        repeatRunnable?.let { handler.removeCallbacks(it) }
        super.onDetachedFromWindow()
    }
}
