package xyz.repdoc.udckeyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

enum class LayoutMode { PHONETIC, JATIYO, PROBHAT, ENGLISH, SYMBOLS, EMOJI }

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
    fun onCandidateTap(text: String)
    fun onCursorMove(steps: Int)
    fun onOpenSettings()
}

/**
 * Custom-drawn keyboard surface. Structure follows replica/design/components.md:
 * suggestion/toolbar strip on top, rows with corner hints, wide shift/backspace,
 * bottom row ?123 / emoji / comma / spacebar (◀ layout ▶) / period-dari / enter.
 *
 * Gestures (phase 3):
 * - Quick spacebar swipe (>48dp, released before the space-cursor delay)
 *   switches layout.
 * - Spacebar held past the space-cursor delay enters cursor mode; dragging
 *   left/right then moves the text cursor. Releasing in cursor mode does
 *   not insert a space.
 * - Key press shows an enlarged popup above the key; it stays for the
 *   popup dismiss delay after release.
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

    /** Suggestion candidates; empty = toolbar strip (layout name + gear). */
    var candidates: List<String> = emptyList()
        set(value) { field = value; invalidate() }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val handler = Handler(Looper.getMainLooper())

    private data class PlacedKey(val key: Key, val rect: RectF)
    private var placed: List<PlacedKey> = emptyList()
    private var stripRect = RectF()
    private var candidateRects: List<Pair<String, RectF>> = emptyList()
    private var gearRect = RectF()
    private var pressed: PlacedKey? = null
    private var popup: PlacedKey? = null
    private var downX = 0f
    private var downTime = 0L
    private var longPressFired = false
    private var cursorMode = false
    private var cursorAnchorX = 0f
    private var repeatRunnable: Runnable? = null
    private var cursorRunnable: Runnable? = null
    private var popupRunnable: Runnable? = null

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
    private fun sp(v: Float): Float = v * resources.displayMetrics.scaledDensity
    private fun prefs() = Prefs.prefs(context)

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

    fun toggleEmojiPanel() =
        setMode(if (mode == LayoutMode.EMOJI) previousMode else LayoutMode.EMOJI)

    fun toggleShift() {
        shiftOn = !shiftOn
        invalidate()
    }

    fun baseMode(): LayoutMode =
        if (mode == LayoutMode.SYMBOLS || mode == LayoutMode.EMOJI) previousMode else mode

    fun layoutName(): String = when (baseMode()) {
        LayoutMode.PHONETIC -> "অভ্র"
        LayoutMode.JATIYO -> "জাতীয়"
        LayoutMode.PROBHAT -> "প্রভাত"
        else -> "English"
    }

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

    private fun fixedRows(rows: List<List<Pair<String, String>>>): List<List<Key>> =
        rows.map { row ->
            row.map { (base, shift) -> Key(base, hint = shift, output = base, shiftOutput = shift) }
        }

    /**
     * Jatiyo (National) layout — Bangladesh standard BDS 1738 keymap as in
     * xkeyboard-config symbols/bd (BCC specification), cross-checked with
     * the EveryKeyboard National chart. F=ব/ভ, H=া/অ per BCC/xkb (one
     * third-party macOS port swaps F/H; the standard was followed).
     */
    private fun jatiyoRows(): List<List<Key>> {
        val rows = fixedRows(listOf(
            listOf(
                "ঙ" to "ং", "য" to "য়", "ড" to "ঢ", "প" to "ফ", "ট" to "ঠ",
                "চ" to "ছ", "জ" to "ঝ", "হ" to "ঞ", "গ" to "ঘ", "ড়" to "ঢ়"
            ),
            listOf(
                "ৃ" to "ৗ", "ু" to "ূ", "ি" to "ী", "ব" to "ভ", "্" to "।",
                "া" to "অ", "ক" to "খ", "ত" to "থ", "দ" to "ধ"
            )
        ))
        val bottom = listOf(Key("⇧", type = KeyType.SHIFT, weight = 1.5f)) +
            fixedRows(listOf(listOf(
                "ঁ" to "ঃ", "ো" to "ৌ", "ে" to "ৈ", "র" to "ল",
                "ন" to "ণ", "স" to "ষ", "ম" to "শ"
            )))[0] +
            listOf(Key("⌫", type = KeyType.BACKSPACE, weight = 1.5f))
        return rows + listOf(bottom, bottomRow())
    }

    /**
     * Probhat layout — xkeyboard-config bd(probhat), which includes
     * in(ben_probhat), cross-checked with the KeysLingo Probhat chart
     * (both agree on every letter key; see replica/build-log.md).
     * Mobile form keeps the physical rows: 12 keys (q–]), 9 keys (a–l),
     * 9 keys (z–/) between shift and backspace. Adaptations, documented:
     * the comma key (AB08) gives ৃ directly (comma lives on the bottom
     * row), the period key (AB09) gives । with ঁ on shift, the slash key
     * (AB10) gives ্ with ? on shift. The AltGr layer (ঞ on 7, ৎ on 8,
     * currency signs) is not on these rows; ঞ/ৎ are on the ?123 layer.
     */
    private fun probhatRows(): List<List<Key>> {
        val rows = fixedRows(listOf(
            listOf(
                "দ" to "ধ", "ূ" to "ঊ", "ী" to "ঈ", "র" to "ড়", "ট" to "ঠ",
                "এ" to "ঐ", "ু" to "উ", "ি" to "ই", "ও" to "ঔ", "প" to "ফ",
                "ে" to "ৈ", "ো" to "ৌ"
            ),
            listOf(
                "া" to "অ", "স" to "ষ", "ড" to "ঢ", "ত" to "থ", "গ" to "ঘ",
                "হ" to "ঃ", "জ" to "ঝ", "ক" to "খ", "ল" to "ং"
            )
        ))
        val top = rows[0]
        val bottom = listOf(Key("⇧", type = KeyType.SHIFT, weight = 1.2f)) +
            fixedRows(listOf(listOf(
                "য়" to "য", "শ" to "ঢ়", "চ" to "ছ", "আ" to "ঋ", "ব" to "ভ",
                "ন" to "ণ", "ম" to "ঙ", "ৃ" to ",", "।" to "ঁ", "্" to "?"
            )))[0] +
            listOf(Key("⌫", type = KeyType.BACKSPACE, weight = 1.2f))
        return listOf(top, rows[1], bottom, bottomRow())
    }

    private fun symbolRows(): List<List<Key>> {
        fun row(items: List<String>): List<Key> = items.map { Key(it) }
        return listOf(
            row(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")),
            row(listOf("@", "#", "৳", "%", "&", "-", "+", "(", ")", "ঞ")),
            listOf(Key("=/<", type = KeyType.CHAR, weight = 1.5f, output = "=")) +
                row(listOf("*", "\"", "'", ":", ";", "!", "ৎ")) +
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
        LayoutMode.PROBHAT -> probhatRows()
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
        stripRect = RectF(0f, 0f, width.toFloat(), stripH)
        gearRect = RectF(width - dp(52f), 0f, width.toFloat(), stripH)
        // Candidate cells share the strip equally (max 5 shown).
        val shown = candidates.take(5)
        candidateRects = if (shown.isEmpty()) emptyList() else {
            val cellW = width.toFloat() / shown.size
            shown.mapIndexed { i, text ->
                text to RectF(i * cellW, 0f, (i + 1) * cellW, stripH)
            }
        }
        val result = mutableListOf<PlacedKey>()
        var y = stripH + gap
        // Key unit from the 10-key row: 10 units + 9 inner gaps + 2 side
        // pads (= gap each) exactly fill the width. The inset 9-key row
        // (all weight 1) reuses that unit and is centred; every other row
        // stretches its unit so content + one gap of padding on each side
        // exactly fills the width. (v0.1.0 bug: 9-key rows got a wider
        // unit AND a half-unit offset, pushing keys off the right edge.)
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

    /**
     * Combining signs (kar, hasanta, chandrabindu…) drawn alone get a
     * dotted-circle placeholder from text shaping. Prefixing a no-break
     * space gives the sign an invisible base, so the key shows the clean
     * sign with no dotted circle.
     */
    private fun displayLabel(label: String): String {
        if (label.isEmpty()) return label
        val c = label[0].code
        val combining = c in 0x0981..0x0983 || c in 0x09BC..0x09C4 ||
            c in 0x09C7..0x09CD || c == 0x09D7 || c in 0x09E2..0x09E3
        return if (combining) "\u00A0$label" else label
    }

    private fun keyLabel(key: Key): String {
        var label = key.label
        if (shiftOn && key.shiftOutput.isNotEmpty()) {
            label = key.shiftOutput
        } else if (key.type == KeyType.CHAR && label.length == 1 &&
            label[0].isLetter() && label[0].code < 128 && shiftOn
        ) {
            label = label.uppercase()
        }
        return label
    }

    /** Dari drawn as a custom tapered stroke — the font glyph reads as '|'. */
    private fun drawDari(canvas: Canvas, cx: Float, cy: Float, height: Float, color: Int) {
        val topW = dp(3.2f)
        val bottomW = dp(1.6f)
        val path = Path().apply {
            moveTo(cx - topW, cy - height / 2f)
            lineTo(cx + topW, cy - height / 2f)
            lineTo(cx + bottomW, cy + height / 2f)
            lineTo(cx - bottomW, cy + height / 2f)
            close()
        }
        paint.color = color
        canvas.drawPath(path, paint)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        layoutKeys()
        canvas.drawColor(theme.keyboardBg)

        // Suggestion strip / toolbar
        paint.color = theme.suggestionBg
        canvas.drawRect(stripRect, paint)
        if (candidateRects.isNotEmpty()) {
            candidateRects.forEachIndexed { i, (text, rect) ->
                textPaint.color = if (i == 0) theme.accent else theme.text
                textPaint.textSize = sp(17f)
                textPaint.isFakeBoldText = i == 0
                val ty = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(displayLabel(text), rect.centerX(), ty, textPaint)
                if (i > 0) {
                    paint.color = theme.keyFunctionBg
                    canvas.drawRect(rect.left, dp(10f), rect.left + dp(1f),
                        stripRect.bottom - dp(10f), paint)
                }
            }
            textPaint.isFakeBoldText = false
        } else {
            // Toolbar: layout name on the left, settings gear on the right.
            textPaint.color = theme.textSecondary
            textPaint.textSize = sp(15f)
            textPaint.textAlign = Paint.Align.LEFT
            val ty = stripRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(layoutName(), dp(16f), ty, textPaint)
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.textSize = sp(20f)
            canvas.drawText("⚙", gearRect.centerX(), ty, textPaint)
        }

        for (pk in placed) {
            val key = pk.key
            val isFunction = key.type != KeyType.CHAR && key.type != KeyType.SPACE
            paint.color = when {
                pressed === pk -> theme.keyPressedBg
                isFunction -> theme.keyFunctionBg
                else -> theme.keyBg
            }
            canvas.drawRoundRect(pk.rect, dp(8f), dp(8f), paint)

            val label = keyLabel(key)
            if (label == "।" && (key.type == KeyType.PERIOD || key.type == KeyType.CHAR)) {
                drawDari(canvas, pk.rect.centerX(), pk.rect.centerY(),
                    pk.rect.height() * 0.42f, theme.text)
            } else {
                textPaint.color = if (key.type == KeyType.SPACE) theme.textSecondary else theme.text
                textPaint.textSize = when (key.type) {
                    KeyType.SPACE -> sp(15f)
                    KeyType.SYMBOL_TOGGLE -> sp(15f)
                    KeyType.EMOJI_TOGGLE -> sp(21f)
                    else -> sp(19f)
                }
                if (key.type == KeyType.SHIFT && shiftOn) textPaint.color = theme.accent
                if (key.type == KeyType.SPACE && cursorMode) textPaint.color = theme.accent
                val labelY = pk.rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                val shown = if (key.type == KeyType.SPACE && cursorMode) "◀ cursor ▶"
                    else displayLabel(label)
                canvas.drawText(shown, pk.rect.centerX(), labelY, textPaint)
            }

            if (key.hint.isNotEmpty() && !shiftOn) {
                textPaint.color = theme.textSecondary
                textPaint.textSize = sp(10f)
                textPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText(displayLabel(key.hint), pk.rect.right - dp(5f),
                    pk.rect.top + dp(14f), textPaint)
                textPaint.textAlign = Paint.Align.CENTER
            }
        }

        // Key popup: enlarged key above the pressed key.
        popup?.let { pk ->
            val w = maxOf(pk.rect.width() * 1.5f, dp(56f))
            val h = dp(64f)
            val left = (pk.rect.centerX() - w / 2f).coerceIn(dp(2f), width - w - dp(2f))
            val top = (pk.rect.top - h - dp(6f)).coerceAtLeast(dp(2f))
            val rect = RectF(left, top, left + w, top + h)
            paint.color = theme.keyBg
            canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(1.5f)
            paint.color = theme.accent
            canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
            paint.style = Paint.Style.FILL
            val label = keyLabel(pk.key)
            if (label == "।") {
                drawDari(canvas, rect.centerX(), rect.centerY(), h * 0.45f, theme.text)
            } else {
                textPaint.color = theme.text
                textPaint.textSize = sp(28f)
                val ty = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(displayLabel(label), rect.centerX(), ty, textPaint)
            }
        }
    }

    private fun keyAt(x: Float, y: Float): PlacedKey? =
        placed.firstOrNull { it.rect.contains(x, y) }

    private fun keyFeedback() {
        val p = prefs()
        if (p.getBoolean(Prefs.KEY_VIBRATION_ON, true)) {
            val ms = p.getInt(Prefs.KEY_VIBRATION_MS, 15).toLong()
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (vibrator != null && ms > 0) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION") vibrator.vibrate(ms)
                }
            }
        }
        if (p.getBoolean(Prefs.KEY_SOUND_ON, false)) {
            val volume = p.getFloat(Prefs.KEY_SOUND_VOLUME, 0.6f)
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            audio?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, volume)
        }
    }

    private fun showPopup(pk: PlacedKey) {
        popupRunnable?.let { handler.removeCallbacks(it) }
        popup = pk
        invalidate()
    }

    private fun hidePopupDelayed() {
        val delay = prefs().getInt(Prefs.KEY_POPUP_DELAY, 0).toLong()
        popupRunnable?.let { handler.removeCallbacks(it) }
        if (delay <= 0) {
            popup = null
            invalidate()
        } else {
            val runnable = Runnable { popup = null; invalidate() }
            popupRunnable = runnable
            handler.postDelayed(runnable, delay)
        }
    }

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
                if ((mode == LayoutMode.JATIYO || mode == LayoutMode.PROBHAT) && shiftOn) {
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
            KeyType.EMOJI_TOGGLE -> toggleEmojiPanel()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downTime = event.downTime
                longPressFired = false
                cursorMode = false
                if (stripRect.contains(event.x, event.y)) {
                    pressed = null
                    return true
                }
                pressed = keyAt(event.x, event.y)
                val pk = pressed
                if (pk != null) {
                    keyFeedback()
                    if (pk.key.type == KeyType.CHAR || pk.key.type == KeyType.PERIOD ||
                        pk.key.type == KeyType.COMMA
                    ) showPopup(pk)
                    val longPressMs = prefs().getInt(Prefs.KEY_LONG_PRESS_MS, 300).toLong()
                    if (pk.key.type == KeyType.SPACE) {
                        val cursorMs = prefs()
                            .getInt(Prefs.KEY_SPACE_CURSOR_MS, 1000).toLong()
                        val runnable = Runnable {
                            cursorMode = true
                            cursorAnchorX = event.x
                            keyFeedback()
                            invalidate()
                        }
                        cursorRunnable = runnable
                        handler.postDelayed(runnable, cursorMs)
                    } else {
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
                        handler.postDelayed(runnable, longPressMs)
                    }
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (cursorMode) {
                    // Speed setting (default 150): higher = less drag per
                    // cursor step. Step threshold = 2400/speed dp
                    // (150 -> 16dp per character).
                    val speed = prefs().getInt(Prefs.KEY_SPACE_CURSOR_SPEED, 150)
                        .coerceAtLeast(10)
                    val stepPx = dp(2400f / speed)
                    val dx = event.x - cursorAnchorX
                    val steps = (dx / stepPx).toInt()
                    if (steps != 0) {
                        listener?.onCursorMove(steps)
                        cursorAnchorX += steps * stepPx
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                repeatRunnable?.let { handler.removeCallbacks(it) }
                repeatRunnable = null
                cursorRunnable?.let { handler.removeCallbacks(it) }
                cursorRunnable = null
                hidePopupDelayed()
                val pk = pressed
                pressed = null
                val wasCursorMode = cursorMode
                cursorMode = false
                invalidate()
                if (stripRect.contains(event.x, event.y)) {
                    val tapped = candidateRects.firstOrNull { it.second.contains(event.x, event.y) }
                    when {
                        tapped != null -> listener?.onCandidateTap(tapped.first)
                        gearRect.contains(event.x, event.y) -> listener?.onOpenSettings()
                    }
                    return true
                }
                if (pk != null && !longPressFired && !wasCursorMode) {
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
                cursorRunnable?.let { handler.removeCallbacks(it) }
                cursorRunnable = null
                popup = null
                pressed = null
                cursorMode = false
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDetachedFromWindow() {
        repeatRunnable?.let { handler.removeCallbacks(it) }
        cursorRunnable?.let { handler.removeCallbacks(it) }
        popupRunnable?.let { handler.removeCallbacks(it) }
        super.onDetachedFromWindow()
    }
}
