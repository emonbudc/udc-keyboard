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

/** Panels that replace the key area (phase 4). */
enum class Panel { NONE, CLIPBOARD, QUICK_EDIT }

/** Editing actions from the quick-edit panel and x/c/v long-press. */
enum class EditAction {
    LEFT, RIGHT, UP, DOWN, HOME, END,
    SELECT_WORD, SELECT_ALL, CUT, COPY, PASTE, DELETE_WORD,
    // Long-press x/c/v: act on the current selection if there is one,
    // otherwise select all text first (owner instruction, v0.4.2).
    CUT_ALL, COPY_ALL, PASTE_ALL
}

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
    fun onRequestClipboard()
    fun onClipboardPaste(item: ClipboardItem)
    fun onClipboardDelete(item: ClipboardItem)
    fun onClipboardPin(item: ClipboardItem)
    fun onClipboardClear()
    fun onEditAction(action: EditAction)
}

/**
 * Custom-drawn keyboard surface. Structure follows replica/design/components.md:
 * suggestion/toolbar strip on top, rows with corner hints, wide shift/backspace,
 * bottom row ?123 / emoji / comma / spacebar (◀ layout ▶) / period-dari / enter.
 *
 * Gestures:
 * - Quick spacebar swipe (>48dp, released before the space-cursor delay)
 *   switches layout.
 * - Spacebar held past the space-cursor delay enters cursor mode; dragging
 *   left/right then moves the text cursor. Releasing in cursor mode does
 *   not insert a space.
 * - Key press shows an enlarged popup above the key; it stays for the
 *   popup dismiss delay after release.
 * - Long-press x / c / v (letter layouts) = Cut / Copy / Paste (owner
 *   request, Ctrl+X/C/V pattern). Those keys have no corner-hint
 *   characters, so nothing is lost; the popup switches to the action
 *   name when the long-press fires.
 *
 * Phase 4: toolbar icons (clipboard, quick-edit, settings gear) in the
 * strip — while composing, suggestions take the strip and only the
 * clipboard icon stays at the right edge. Clipboard and quick-edit
 * panels replace the key area. Optional number row (settings, default
 * off): Bangla digits in Bangla layouts, Latin digits in English;
 * long-press a digit for the other script.
 */
class KeyboardView(context: Context) : View(context) {

    var listener: KeyboardListener? = null
    var theme: KeyboardTheme = KeyboardTheme.LIGHT
        set(value) { field = value; invalidate() }

    var mode: LayoutMode = LayoutMode.PHONETIC
        private set
    private var previousMode: LayoutMode = LayoutMode.PHONETIC
    /** Shift state: single tap = one-shot, double tap = caps lock. */
    enum class ShiftState { OFF, ONE_SHOT, CAPS_LOCK }
    var shiftState: ShiftState = ShiftState.OFF
        private set
    val shiftOn: Boolean get() = shiftState != ShiftState.OFF
    private var lastShiftTapMs = 0L

    /** Suggestion candidates; empty = toolbar strip. */
    var candidates: List<String> = emptyList()
        set(value) { field = value; invalidate() }

    var panel: Panel = Panel.NONE
        private set

    /** Clipboard entries shown in the clipboard panel (set by the service). */
    var clipboardItems: List<ClipboardItem> = emptyList()
        set(value) { field = value; invalidate() }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val handler = Handler(Looper.getMainLooper())

    private data class PlacedKey(val key: Key, val rect: RectF)
    private var placed: List<PlacedKey> = emptyList()
    private var stripRect = RectF()
    private var candidateRects: List<Pair<String, RectF>> = emptyList()
    private var clipboardIconRect = RectF()
    private var editIconRect = RectF()
    private var gearRect = RectF()
    private var pressed: PlacedKey? = null
    private var popup: PlacedKey? = null
    private var popupLabel: String? = null
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var longPressFired = false
    private var cursorMode = false
    private var cursorAnchorX = 0f
    private var repeatRunnable: Runnable? = null
    private var cursorRunnable: Runnable? = null
    private var popupRunnable: Runnable? = null

    // Panel touch state
    private var clipScroll = 0f
    private var panelDownY = 0f
    private var panelScrollAtDown = 0f
    private var panelMoved = false
    private var panelLongPressRunnable: Runnable? = null
    private data class ClipRow(val item: ClipboardItem, val rect: RectF,
                               val pinRect: RectF, val deleteRect: RectF)
    private var clipRows: List<ClipRow> = emptyList()
    private var panelCloseRect = RectF()
    private var panelClearRect = RectF()
    private var quickButtons: List<Triple<EditAction, String, RectF>> = emptyList()

    // Emoji panel state (v0.5.0). Category 0 = Recent, 1..9 = EmojiData.
    private var emojiCategory = 1
    private var emojiScroll = 0f
    private var emojiScrollAtDown = 0f
    private var emojiMoved = false
    private var emojiVariants: List<String>? = null
    private var emojiLongPressRunnable: Runnable? = null

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
    private fun sp(v: Float): Float = v * resources.displayMetrics.scaledDensity
    private fun prefs() = Prefs.prefs(context)

    fun setMode(newMode: LayoutMode) {
        if (newMode == LayoutMode.SYMBOLS || newMode == LayoutMode.EMOJI) {
            if (mode != LayoutMode.SYMBOLS && mode != LayoutMode.EMOJI) previousMode = mode
        } else {
            previousMode = newMode
        }
        shiftState = ShiftState.OFF
        mode = newMode
        if (newMode == LayoutMode.EMOJI) {
            // Open on Recent when there is any, else Smileys.
            emojiCategory = if (recentEmoji().isNotEmpty()) 0 else 1
            emojiScroll = 0f
            emojiVariants = null
            candidates = emptyList()
        }
        requestLayout()
        invalidate()
    }

    fun toggleEmojiPanel() =
        setMode(if (mode == LayoutMode.EMOJI) previousMode else LayoutMode.EMOJI)

    /**
     * Shift tap behaviour (owner clarification): single tap = one-shot
     * (next character only, every layout); double tap within 300ms =
     * caps lock (persistent shift layer — English caps and Bangla
     * layout variants alike); single tap while caps lock is on turns
     * it off. A slow second tap while one-shot is on also turns it off.
     */
    fun toggleShift() {
        val now = System.currentTimeMillis()
        shiftState = when {
            shiftState == ShiftState.CAPS_LOCK -> ShiftState.OFF
            shiftState == ShiftState.ONE_SHOT && now - lastShiftTapMs <= 300 ->
                ShiftState.CAPS_LOCK
            shiftState == ShiftState.ONE_SHOT -> ShiftState.OFF
            else -> ShiftState.ONE_SHOT
        }
        lastShiftTapMs = now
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

    fun showPanel(newPanel: Panel) {
        panel = newPanel
        if (newPanel != Panel.NONE) candidates = emptyList()
        if (newPanel == Panel.CLIPBOARD) clipScroll = 0f
        invalidate()
    }

    fun closePanel() {
        panel = Panel.NONE
        invalidate()
    }

    /** Re-read settings that affect size (number row) and redraw. */
    fun refreshFromSettings() {
        requestLayout()
        invalidate()
    }

    private fun numberRow(): List<Key> {
        val banglaDigits = listOf("১", "২", "৩", "৪", "৫", "৬", "৭", "৮", "৯", "০")
        val latinDigits = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        val bangla = baseMode() != LayoutMode.ENGLISH
        val main = if (bangla) banglaDigits else latinDigits
        val other = if (bangla) latinDigits else banglaDigits
        return main.mapIndexed { i, d -> Key(d, hint = other[i], output = d) }
    }

    private fun letterRows(): List<List<Key>> {
        fun row(chars: String, hints: List<String>): List<Key> =
            chars.mapIndexed { i, c -> Key(c.toString(), hints.getOrElse(i) { "" }) }
        return listOf(
            row("qwertyuiop", listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")),
            row("asdfghjkl", listOf("@", "#", "&", "*", "-", "!", "?", "(", ")")),
            listOf(Key("⇧", type = KeyType.SHIFT, weight = 1.5f)) +
                // n long-press: Avro gives ঃ (visarga U+0983), English
                // keeps : (colon) — owner instruction, hint matches.
                row("zxcvbnm", listOf("\"", "", "", "", "'",
                    if (mode == LayoutMode.PHONETIC) "ঃ" else ":", "/")) +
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

    /**
     * ?123 layer (v0.4.1, owner-specified arrangement from his reference
     * screenshots; own colours, only the functional key order follows):
     * row 1 digits in the layout's script with the other script as corner
     * hint / long-press (same logic as numberRow()); row 2 @ # ৳ % & * - +
     * ( ) with $ ★ _ < > on long-press; row 3 wide "=\<" (tap =, long-press
     * \; < is on ( long-press), then ! " ' : ; / ? and wide backspace.
     * ৎ is on : long-press (supersedes v0.4.0's ? long-press; ? is plain),
     * ঞ is on ; long-press so neither is lost.
     */
    private fun symbolRows(): List<List<Key>> {
        fun k(label: String, hint: String = "") = Key(label, hint = hint, output = label)
        return listOf(
            numberRow(),
            listOf(
                k("@"), k("#"), k("৳", "$"), k("%"), k("&"),
                k("*", "★"), k("-", "_"), k("+"), k("(", "<"), k(")", ">")
            ),
            listOf(Key("=\\<", hint = "\\", type = KeyType.CHAR, weight = 1.5f, output = "=")) +
                listOf(
                    k("!"), k("\""), k("'"), k(":", "ৎ"), k(";", "ঞ"), k("/"), k("?")
                ) +
                listOf(Key("⌫", type = KeyType.BACKSPACE, weight = 1.5f)),
            bottomRow(symbolMode = true)
        )
    }

    // ---- emoji panel (v0.5.0) ------------------------------------------
    // Full panel replacing the whole keyboard surface: category tab bar
    // on top (Recent + nine fixed categories from EmojiData), scrollable
    // grid, bottom bar with ABC and backspace. Own colours from the
    // theme; only the functional structure follows the owner's reference.
    // No GIF/sticker tabs — those need internet content, and the app has
    // no internet permission. No emoji search (no keyword map yet).

    private fun recentEmoji(): List<String> =
        prefs().getString(Prefs.KEY_RECENT_EMOJI, "")
            ?.split("\n")?.filter { it.isNotEmpty() } ?: emptyList()

    private fun recordRecentEmoji(emoji: String) {
        val updated = (listOf(emoji) + recentEmoji()).distinct().take(60)
        prefs().edit().putString(Prefs.KEY_RECENT_EMOJI, updated.joinToString("\n")).apply()
    }

    private fun emojiList(): List<String> =
        if (emojiCategory == 0) recentEmoji()
        else EmojiData.categories[emojiCategory - 1].emojis

    private fun emojiCategoryName(): String =
        if (emojiCategory == 0) "Recent"
        else EmojiData.categories[emojiCategory - 1].name

    private val emojiTabH: Float get() = dp(44f)
    private val emojiBottomH: Float get() = dp(52f)
    private fun emojiCols(): Int = (width / dp(40f)).toInt().coerceIn(7, 16)
    private fun emojiCellW(): Float = width.toFloat() / emojiCols()
    private fun emojiCellH(): Float =
        dp(if (resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE) 40f else 48f)

    private fun emojiMaxScroll(): Float {
        val rows = (emojiList().size + emojiCols() - 1) / emojiCols()
        val gridH = height - emojiTabH - emojiBottomH
        return maxOf(0f, rows * emojiCellH() - gridH)
    }

    private fun drawEmojiPanel(canvas: Canvas) {
        val tabH = emojiTabH
        val bottomH = emojiBottomH
        val gridTop = tabH
        val gridBottom = height - bottomH
        // Category tab bar: Recent (clock) + fixed category icons.
        paint.color = theme.suggestionBg
        canvas.drawRect(0f, 0f, width.toFloat(), tabH, paint)
        val tabCount = EmojiData.categories.size + 1
        val tabW = width.toFloat() / tabCount
        for (i in 0 until tabCount) {
            val cx = tabW * i + tabW / 2f
            val selected = i == emojiCategory
            textPaint.textSize = sp(19f)
            textPaint.alpha = if (selected) 255 else 120
            if (i == 0) {
                textPaint.color = if (selected) theme.accent else theme.textSecondary
                val ty = tabH / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText("◷", cx, ty, textPaint)
            } else {
                val ty = tabH / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(EmojiData.categories[i - 1].icon, cx, ty, textPaint)
            }
            if (selected) {
                paint.color = theme.accent
                canvas.drawRect(tabW * i + dp(6f), tabH - dp(3f),
                    tabW * (i + 1) - dp(6f), tabH, paint)
            }
        }
        textPaint.alpha = 255

        // Scrollable grid.
        val list = emojiList()
        emojiScroll = emojiScroll.coerceIn(0f, emojiMaxScroll())
        if (list.isEmpty()) {
            textPaint.color = theme.textSecondary
            textPaint.textSize = sp(14f)
            val cy = gridTop + dp(52f)
            canvas.drawText("No recent emoji yet.", width / 2f, cy, textPaint)
            canvas.drawText("Emoji you use will appear here.",
                width / 2f, cy + dp(22f), textPaint)
        } else {
            val cols = emojiCols()
            val cellW = emojiCellW()
            val cellH = emojiCellH()
            canvas.save()
            canvas.clipRect(0f, gridTop, width.toFloat(), gridBottom)
            textPaint.textSize = sp(25f)
            val firstRow = (emojiScroll / cellH).toInt()
            val lastRow = ((emojiScroll + (gridBottom - gridTop)) / cellH).toInt() + 1
            for (row in firstRow..lastRow) {
                val top = gridTop + row * cellH - emojiScroll
                for (col in 0 until cols) {
                    val idx = row * cols + col
                    if (idx >= list.size) break
                    val cx = col * cellW + cellW / 2f
                    val ty = top + cellH / 2f -
                        (textPaint.descent() + textPaint.ascent()) / 2f
                    canvas.drawText(list[idx], cx, ty, textPaint)
                }
            }
            canvas.restore()
            // Thin scroll indicator on the right edge when content overflows.
            val maxScroll = emojiMaxScroll()
            if (maxScroll > 0f) {
                val gridH = gridBottom - gridTop
                val contentH = gridH + maxScroll
                val thumbH = gridH * gridH / contentH
                val thumbTop = gridTop + (gridH - thumbH) * (emojiScroll / maxScroll)
                paint.color = theme.keyFunctionBg
                canvas.drawRoundRect(
                    RectF(width - dp(5f), thumbTop, width - dp(2f), thumbTop + thumbH),
                    dp(1.5f), dp(1.5f), paint
                )
            }
        }

        // Skin-tone variant bar (long-press a hand/person emoji).
        emojiVariants?.let { variants ->
            val cell = dp(48f)
            val barW = cell * variants.size
            val left = (width - barW) / 2f
            val top = gridBottom - cell - dp(8f)
            val rect = RectF(left, top, left + barW, top + cell)
            paint.color = theme.keyBg
            canvas.drawRoundRect(rect, dp(12f), dp(12f), paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(1.5f)
            paint.color = theme.accent
            canvas.drawRoundRect(rect, dp(12f), dp(12f), paint)
            paint.style = Paint.Style.FILL
            textPaint.textSize = sp(25f)
            variants.forEachIndexed { i, emoji ->
                val cx = left + cell * i + cell / 2f
                val ty = top + cell / 2f -
                    (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(emoji, cx, ty, textPaint)
            }
        }

        // Bottom bar: ABC back to the previous layout, category name in
        // the middle, backspace at the right (long-press repeats).
        val bottomTop = height - bottomH
        paint.color = theme.suggestionBg
        canvas.drawRect(0f, bottomTop, width.toFloat(), height.toFloat(), paint)
        val ty = bottomTop + bottomH / 2f -
            (textPaint.descent() + textPaint.ascent()) / 2f
        textPaint.color = theme.text
        textPaint.textSize = sp(16f)
        textPaint.isFakeBoldText = true
        canvas.drawText("ABC", dp(44f), ty, textPaint)
        textPaint.isFakeBoldText = false
        textPaint.color = theme.textSecondary
        textPaint.textSize = sp(13f)
        canvas.drawText(emojiCategoryName(), width / 2f, ty, textPaint)
        textPaint.color = theme.text
        textPaint.textSize = sp(20f)
        canvas.drawText("⌫", width - dp(44f), ty, textPaint)
    }

    /** Emoji index at a point in the grid, or null outside / past the end. */
    private fun emojiAt(x: Float, y: Float): String? {
        val gridTop = emojiTabH
        val gridBottom = height - emojiBottomH
        if (y < gridTop || y >= gridBottom) return null
        val col = (x / emojiCellW()).toInt()
        if (col < 0 || col >= emojiCols()) return null
        val row = ((y - gridTop + emojiScroll) / emojiCellH()).toInt()
        val idx = row * emojiCols() + col
        return emojiList().getOrNull(idx)
    }

    private fun commitEmoji(emoji: String) {
        keyFeedback()
        recordRecentEmoji(emoji)
        emojiVariants = null
        listener?.onChar(emoji)
        invalidate()
    }

    private fun emojiTouch(event: MotionEvent): Boolean {
        val tabH = emojiTabH
        val bottomTop = height - emojiBottomH
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                emojiMoved = false
                longPressFired = false
                emojiScrollAtDown = emojiScroll
                val longPressMs = prefs().getInt(Prefs.KEY_LONG_PRESS_MS, 300).toLong()
                // Backspace (bottom right): long-press repeats.
                if (event.y >= bottomTop && event.x >= width - dp(88f)) {
                    val runnable = object : Runnable {
                        override fun run() {
                            longPressFired = true
                            listener?.onBackspace()
                            handler.postDelayed(this, 60)
                        }
                    }
                    emojiLongPressRunnable = runnable
                    handler.postDelayed(runnable, longPressMs)
                    return true
                }
                // Long-press a tone-capable emoji: skin-tone variants.
                val emoji = emojiAt(event.x, event.y)
                if (emoji != null && emoji in EmojiData.skinToneBases) {
                    val runnable = Runnable {
                        if (!emojiMoved) {
                            longPressFired = true
                            keyFeedback()
                            emojiVariants = EmojiData.variants(emoji)
                            invalidate()
                        }
                    }
                    emojiLongPressRunnable = runnable
                    handler.postDelayed(runnable, longPressMs)
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dy = event.y - downY
                if (abs(dy) > dp(10f) && downY >= tabH && downY < bottomTop) {
                    emojiMoved = true
                    emojiLongPressRunnable?.let { handler.removeCallbacks(it) }
                    emojiScroll = (emojiScrollAtDown - dy)
                        .coerceIn(0f, emojiMaxScroll())
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                emojiLongPressRunnable?.let { handler.removeCallbacks(it) }
                emojiLongPressRunnable = null
                if (emojiMoved) return true
                val x = event.x
                val y = event.y
                // Variant bar first.
                emojiVariants?.let { variants ->
                    val cell = dp(48f)
                    val barW = cell * variants.size
                    val left = (width - barW) / 2f
                    val top = bottomTop - cell - dp(8f)
                    if (x >= left && x < left + barW && y >= top && y < top + cell) {
                        commitEmoji(variants[((x - left) / cell).toInt()])
                        return true
                    }
                    // Tap anywhere else just dismisses the variant bar.
                    emojiVariants = null
                    invalidate()
                    return true
                }
                when {
                    y < tabH -> {
                        val tabCount = EmojiData.categories.size + 1
                        val idx = (x / (width.toFloat() / tabCount)).toInt()
                            .coerceIn(0, tabCount - 1)
                        if (idx != emojiCategory) {
                            emojiCategory = idx
                            emojiScroll = 0f
                            keyFeedback()
                            invalidate()
                        }
                    }
                    y >= bottomTop -> {
                        when {
                            x < dp(88f) -> setMode(previousMode)
                            x >= width - dp(88f) -> {
                                if (!longPressFired) {
                                    keyFeedback()
                                    listener?.onBackspace()
                                }
                            }
                        }
                    }
                    else -> {
                        if (!longPressFired) {
                            emojiAt(x, y)?.let { commitEmoji(it) }
                        }
                    }
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                emojiLongPressRunnable?.let { handler.removeCallbacks(it) }
                emojiLongPressRunnable = null
                return true
            }
        }
        return true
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

    private fun rowsFor(m: LayoutMode): List<List<Key>> = when (m) {
        LayoutMode.PHONETIC, LayoutMode.ENGLISH -> letterRows()
        LayoutMode.JATIYO -> jatiyoRows()
        LayoutMode.PROBHAT -> probhatRows()
        LayoutMode.SYMBOLS -> symbolRows()
        LayoutMode.EMOJI -> emptyList() // emoji panel draws itself
    }

    private fun rows(): List<List<Key>> {
        val base = rowsFor(mode)
        val numberRowOn = prefs().getBoolean(Prefs.KEY_NUMBER_ROW, false)
        return if (numberRowOn && mode != LayoutMode.SYMBOLS && mode != LayoutMode.EMOJI) {
            listOf(numberRow()) + base
        } else base
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val landscape = resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val keyH = dp(if (landscape) 40f else 52f)
        val stripH = dp(44f)
        // Emoji panel keeps exactly the height of the layout it replaced
        // (including the optional number row), so nothing jumps.
        val rowCount = if (mode == LayoutMode.EMOJI) {
            val numberRowOn = prefs().getBoolean(Prefs.KEY_NUMBER_ROW, false)
            rowsFor(previousMode).size + if (numberRowOn) 1 else 0
        } else rows().size
        val height = (stripH + rowCount * (keyH + dp(4f)) + dp(8f)).toInt()
        setMeasuredDimension(width, height)
    }

    private fun layoutKeys() {
        val landscape = resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val keyH = dp(if (landscape) 40f else 52f)
        val gap = dp(4f)
        val stripH = dp(44f)
        stripRect = RectF(0f, 0f, width.toFloat(), stripH)
        // Toolbar icons on the right: clipboard, quick-edit, gear.
        val iconW = dp(48f)
        gearRect = RectF(width - iconW, 0f, width.toFloat(), stripH)
        editIconRect = RectF(width - iconW * 2f, 0f, width - iconW, stripH)
        clipboardIconRect = RectF(width - iconW * 3f, 0f, width - iconW * 2f, stripH)
        // Candidate cells share the strip, keeping the clipboard icon at
        // the right edge as the one toolbar affordance while composing.
        val shown = candidates.take(5)
        candidateRects = if (shown.isEmpty()) emptyList() else {
            val availW = width.toFloat() - iconW
            val cellW = availW / shown.size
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
        // The optional number row is a plain 10-key row, so it follows
        // the same math; Probhat's 12-key top row stretches like others.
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
        layoutPanel()
    }

    /** Rects for the open panel (header buttons, clipboard rows, quick-edit grid). */
    private fun layoutPanel() {
        val stripH = dp(44f)
        val headerH = dp(42f)
        val gap = dp(4f)
        panelCloseRect = RectF(width - dp(52f), stripH, width.toFloat(), stripH + headerH)
        panelClearRect = RectF(width - dp(52f) - dp(76f), stripH,
            width - dp(52f), stripH + headerH)
        val listTop = stripH + headerH + gap
        val itemH = dp(46f)
        val listHeight = height - listTop - gap
        val maxScroll = maxOf(0f, clipboardItems.size * (itemH + gap) - gap - listHeight)
        clipScroll = clipScroll.coerceIn(0f, maxScroll)
        clipRows = clipboardItems.mapIndexed { i, item ->
            val top = listTop + i * (itemH + gap) - clipScroll
            val rect = RectF(gap, top, width - gap, top + itemH)
            val deleteRect = RectF(rect.right - dp(44f), top, rect.right, top + itemH)
            val pinRect = RectF(deleteRect.left - dp(64f), top, deleteRect.left, top + itemH)
            ClipRow(item, rect, pinRect, deleteRect)
        }
        val actions = listOf(
            EditAction.LEFT to "←", EditAction.UP to "↑",
            EditAction.DOWN to "↓", EditAction.RIGHT to "→",
            EditAction.HOME to "Home", EditAction.END to "End",
            EditAction.SELECT_WORD to "Select word", EditAction.SELECT_ALL to "Select all",
            EditAction.CUT to "Cut", EditAction.COPY to "Copy",
            EditAction.PASTE to "Paste", EditAction.DELETE_WORD to "Delete word"
        )
        val cols = 4
        val cellW = (width - gap * (cols + 1)) / cols
        val cellH = dp(48f)
        quickButtons = actions.mapIndexed { i, (action, label) ->
            val col = i % cols
            val rowIdx = i / cols
            val left = gap + col * (cellW + gap)
            val top = listTop + rowIdx * (cellH + gap)
            Triple(action, label, RectF(left, top, left + cellW, top + cellH))
        }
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

    /** Clipboard toolbar icon: outline board with a clip on top (drawn, no emoji). */
    private fun drawClipboardIcon(canvas: Canvas, rect: RectF, color: Int) {
        val w = dp(17f)
        val h = dp(21f)
        val left = rect.centerX() - w / 2f
        val top = rect.centerY() - h / 2f + dp(2f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1.8f)
        paint.color = color
        canvas.drawRoundRect(RectF(left, top, left + w, top + h), dp(3f), dp(3f), paint)
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(
            RectF(rect.centerX() - dp(5f), top - dp(4f), rect.centerX() + dp(5f), top + dp(3f)),
            dp(2f), dp(2f), paint
        )
        // Two text lines on the board.
        paint.color = color
        canvas.drawRect(left + dp(3.5f), top + dp(8f), left + w - dp(3.5f), top + dp(9.6f), paint)
        canvas.drawRect(left + dp(3.5f), top + dp(13f), left + w - dp(6f), top + dp(14.6f), paint)
    }

    private fun drawStrip(canvas: Canvas) {
        paint.color = theme.suggestionBg
        canvas.drawRect(stripRect, paint)
        val ty = stripRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
        if (candidateRects.isNotEmpty()) {
            candidateRects.forEachIndexed { i, (text, rect) ->
                textPaint.color = if (i == 0) theme.accent else theme.text
                textPaint.textSize = sp(17f)
                textPaint.isFakeBoldText = i == 0
                val cy = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(displayLabel(text), rect.centerX(), cy, textPaint)
                if (i > 0) {
                    paint.color = theme.keyFunctionBg
                    canvas.drawRect(rect.left, dp(10f), rect.left + dp(1f),
                        stripRect.bottom - dp(10f), paint)
                }
            }
            textPaint.isFakeBoldText = false
            // Clipboard icon stays reachable while composing.
            val iconRect = RectF(width - dp(48f), 0f, width.toFloat(), stripRect.bottom)
            drawClipboardIcon(canvas, iconRect, theme.textSecondary)
        } else {
            // Toolbar: layout name left; clipboard, quick-edit, gear right.
            textPaint.color = theme.textSecondary
            textPaint.textSize = sp(15f)
            textPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(layoutName(), dp(16f), ty, textPaint)
            textPaint.textAlign = Paint.Align.CENTER
            drawClipboardIcon(canvas, clipboardIconRect,
                if (panel == Panel.CLIPBOARD) theme.accent else theme.textSecondary)
            textPaint.color = if (panel == Panel.QUICK_EDIT) theme.accent else theme.textSecondary
            textPaint.textSize = sp(20f)
            canvas.drawText("✎", editIconRect.centerX(), ty, textPaint)
            textPaint.color = theme.textSecondary
            canvas.drawText("⚙", gearRect.centerX(), ty, textPaint)
        }
    }

    private fun drawPanel(canvas: Canvas) {
        val stripH = dp(44f)
        val headerH = dp(42f)
        val gap = dp(4f)
        // Header: panel title left, Clear (clipboard only) + Close right.
        textPaint.color = theme.text
        textPaint.textSize = sp(16f)
        textPaint.isFakeBoldText = true
        textPaint.textAlign = Paint.Align.LEFT
        val headerTy = stripH + headerH / 2f -
            (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(
            if (panel == Panel.CLIPBOARD) "Clipboard" else "Quick edit",
            dp(16f), headerTy, textPaint
        )
        textPaint.isFakeBoldText = false
        textPaint.textAlign = Paint.Align.CENTER
        if (panel == Panel.CLIPBOARD) {
            textPaint.color = theme.accent
            textPaint.textSize = sp(14f)
            canvas.drawText("Clear", panelClearRect.centerX(), headerTy, textPaint)
        }
        textPaint.color = theme.textSecondary
        textPaint.textSize = sp(18f)
        canvas.drawText("✕", panelCloseRect.centerX(), headerTy, textPaint)

        if (panel == Panel.CLIPBOARD) {
            if (clipboardItems.isEmpty()) {
                textPaint.color = theme.textSecondary
                textPaint.textSize = sp(14f)
                val cy = stripH + headerH + dp(48f)
                canvas.drawText("No copied text yet.", width / 2f, cy, textPaint)
                canvas.drawText(
                    "Copy something, then open this panel to paste it.",
                    width / 2f, cy + dp(22f), textPaint
                )
                return
            }
            val listTop = stripH + headerH + gap
            canvas.save()
            canvas.clipRect(0f, listTop, width.toFloat(), height.toFloat())
            for (row in clipRows) {
                if (row.rect.bottom < listTop || row.rect.top > height) continue
                paint.color = theme.keyBg
                canvas.drawRoundRect(row.rect, dp(8f), dp(8f), paint)
                if (row.item.pinned) {
                    paint.color = theme.accent
                    canvas.drawRoundRect(
                        RectF(row.rect.left, row.rect.top, row.rect.left + dp(4f), row.rect.bottom),
                        dp(2f), dp(2f), paint
                    )
                }
                // Item text, single line, truncated to fit before the buttons.
                textPaint.color = theme.text
                textPaint.textSize = sp(14f)
                textPaint.textAlign = Paint.Align.LEFT
                val textLeft = row.rect.left + dp(12f)
                val avail = row.pinRect.left - textLeft - dp(6f)
                val singleLine = row.item.text.replace('\n', ' ')
                val count = textPaint.breakText(singleLine, true, avail, null)
                val shown = if (count < singleLine.length) {
                    singleLine.substring(0, maxOf(0, count - 1)) + "…"
                } else singleLine
                val itemTy = row.rect.centerY() -
                    (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(shown, textLeft, itemTy, textPaint)
                textPaint.textAlign = Paint.Align.CENTER
                textPaint.color = if (row.item.pinned) theme.accent else theme.textSecondary
                textPaint.textSize = sp(12f)
                canvas.drawText(
                    if (row.item.pinned) "Pinned" else "Pin",
                    row.pinRect.centerX(), itemTy, textPaint
                )
                textPaint.color = theme.textSecondary
                textPaint.textSize = sp(15f)
                canvas.drawText("✕", row.deleteRect.centerX(), itemTy, textPaint)
            }
            canvas.restore()
        } else {
            for ((_, label, rect) in quickButtons) {
                paint.color = theme.keyBg
                canvas.drawRoundRect(rect, dp(8f), dp(8f), paint)
                textPaint.color = theme.text
                textPaint.textSize = if (label.length <= 2) sp(19f) else sp(13.5f)
                val cy = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(label, rect.centerX(), cy, textPaint)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        layoutKeys()
        canvas.drawColor(theme.keyboardBg)
        if (mode == LayoutMode.EMOJI) {
            drawEmojiPanel(canvas)
            return
        }
        drawStrip(canvas)

        if (panel != Panel.NONE) {
            drawPanel(canvas)
            return
        }

        for (pk in placed) {
            val key = pk.key
            val isFunction = key.type != KeyType.CHAR && key.type != KeyType.SPACE
            paint.color = when {
                key.type == KeyType.SHIFT && shiftState == ShiftState.CAPS_LOCK ->
                    theme.accent
                pressed === pk -> theme.keyPressedBg
                key.type == KeyType.SHIFT && shiftState == ShiftState.ONE_SHOT ->
                    theme.keyPressedBg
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
                if (key.type == KeyType.SHIFT && shiftState == ShiftState.ONE_SHOT) {
                    textPaint.color = theme.accent
                }
                if (key.type == KeyType.SHIFT && shiftState == ShiftState.CAPS_LOCK) {
                    textPaint.color = android.graphics.Color.WHITE
                }
                if (key.type == KeyType.SPACE && cursorMode) textPaint.color = theme.accent
                val labelY = pk.rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                val shown = if (key.type == KeyType.SPACE && cursorMode) "◀ cursor ▶"
                    else displayLabel(label)
                canvas.drawText(shown, pk.rect.centerX(), labelY, textPaint)
                if (key.type == KeyType.SHIFT && shiftState == ShiftState.CAPS_LOCK) {
                    // Underline bar: caps lock must look different from
                    // the one-shot highlight at a glance.
                    paint.color = android.graphics.Color.WHITE
                    val barW = dp(16f)
                    canvas.drawRoundRect(
                        RectF(pk.rect.centerX() - barW / 2f, pk.rect.bottom - dp(9f),
                            pk.rect.centerX() + barW / 2f, pk.rect.bottom - dp(6f)),
                        dp(1.5f), dp(1.5f), paint
                    )
                }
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

        // Key popup: enlarged key above the pressed key. For x/c/v
        // long-press the popup label becomes Cut/Copy/Paste.
        popup?.let { pk ->
            val label = popupLabel ?: keyLabel(pk.key)
            val w = maxOf(pk.rect.width() * 1.5f, dp(56f),
                textPaint.measureText(label) + dp(28f))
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
            if (label == "।") {
                drawDari(canvas, rect.centerX(), rect.centerY(), h * 0.45f, theme.text)
            } else {
                textPaint.color = theme.text
                textPaint.textSize = if (label.length <= 2) sp(28f) else sp(20f)
                textPaint.isFakeBoldText = popupLabel != null
                val ty = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(displayLabel(label), rect.centerX(), ty, textPaint)
                textPaint.isFakeBoldText = false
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
        popupLabel = null
        invalidate()
    }

    private fun hidePopupDelayed() {
        val delay = prefs().getInt(Prefs.KEY_POPUP_DELAY, 0).toLong()
        popupRunnable?.let { handler.removeCallbacks(it) }
        if (delay <= 0) {
            popup = null
            popupLabel = null
            invalidate()
        } else {
            val runnable = Runnable { popup = null; popupLabel = null; invalidate() }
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
                if (shiftState == ShiftState.ONE_SHOT) {
                    shiftState = ShiftState.OFF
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

    /**
     * Whether the editor currently has a non-empty selection. Kept up to
     * date by the service (onUpdateSelection); only drives the x/c/v
     * popup label — the service re-checks authoritatively at action time.
     */
    var hasSelection: Boolean = false

    /**
     * Long-press edit action for x/c/v in letter layouts, else null.
     * With a selection it acts on that selection only ("Cut"); with no
     * selection it selects all text first ("Cut all") — owner instruction.
     */
    private fun longPressEditAction(key: Key): Pair<EditAction, String>? {
        if (mode != LayoutMode.PHONETIC && mode != LayoutMode.ENGLISH) return null
        if (key.type != KeyType.CHAR) return null
        val all = if (hasSelection) "" else " all"
        return when (key.label) {
            "x" -> EditAction.CUT_ALL to "Cut$all"
            "c" -> EditAction.COPY_ALL to "Copy$all"
            "v" -> EditAction.PASTE_ALL to "Paste$all"
            else -> null
        }
    }

    private fun stripTap(x: Float, y: Float) {
        val l = listener ?: return
        if (candidateRects.isNotEmpty()) {
            val tapped = candidateRects.firstOrNull { it.second.contains(x, y) }
            when {
                tapped != null -> l.onCandidateTap(tapped.first)
                x >= width - dp(48f) -> l.onRequestClipboard()
            }
            return
        }
        when {
            clipboardIconRect.contains(x, y) -> {
                if (panel == Panel.CLIPBOARD) closePanel() else l.onRequestClipboard()
            }
            editIconRect.contains(x, y) -> {
                if (panel == Panel.QUICK_EDIT) closePanel() else showPanel(Panel.QUICK_EDIT)
            }
            gearRect.contains(x, y) -> l.onOpenSettings()
        }
    }

    private fun panelTap(x: Float, y: Float) {
        val l = listener ?: return
        when {
            panelCloseRect.contains(x, y) -> closePanel()
            panel == Panel.CLIPBOARD && panelClearRect.contains(x, y) -> l.onClipboardClear()
            panel == Panel.CLIPBOARD -> {
                val row = clipRows.firstOrNull { it.rect.contains(x, y) } ?: return
                when {
                    row.deleteRect.contains(x, y) -> l.onClipboardDelete(row.item)
                    row.pinRect.contains(x, y) -> l.onClipboardPin(row.item)
                    else -> {
                        closePanel()
                        l.onClipboardPaste(row.item)
                    }
                }
            }
            panel == Panel.QUICK_EDIT -> {
                val button = quickButtons.firstOrNull { it.third.contains(x, y) } ?: return
                keyFeedback()
                l.onEditAction(button.first)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (mode == LayoutMode.EMOJI) return emojiTouch(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                downTime = event.downTime
                longPressFired = false
                cursorMode = false
                if (stripRect.contains(event.x, event.y)) {
                    pressed = null
                    return true
                }
                if (panel != Panel.NONE) {
                    pressed = null
                    panelDownY = event.y
                    panelScrollAtDown = clipScroll
                    panelMoved = false
                    if (panel == Panel.CLIPBOARD) {
                        val row = clipRows.firstOrNull {
                            it.rect.contains(event.x, event.y) &&
                                !it.pinRect.contains(event.x, event.y) &&
                                !it.deleteRect.contains(event.x, event.y)
                        }
                        if (row != null) {
                            val runnable = Runnable {
                                if (!panelMoved) {
                                    longPressFired = true
                                    keyFeedback()
                                    listener?.onClipboardDelete(row.item)
                                }
                            }
                            panelLongPressRunnable = runnable
                            handler.postDelayed(runnable, 600)
                        }
                    }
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
                                val edit = longPressEditAction(pk.key)
                                when {
                                    pk.key.type == KeyType.BACKSPACE -> {
                                        longPressFired = true
                                        listener?.onBackspace()
                                        handler.postDelayed(this, 60)
                                    }
                                    edit != null -> {
                                        // Owner request: long-press x/c/v =
                                        // Cut/Copy/Paste. Popup names the
                                        // action as it fires; releasing the
                                        // key does not type the letter.
                                        longPressFired = true
                                        popup = pk
                                        popupLabel = edit.second
                                        keyFeedback()
                                        listener?.onEditAction(edit.first)
                                        invalidate()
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
                if (panel == Panel.CLIPBOARD) {
                    val dy = event.y - panelDownY
                    if (abs(dy) > dp(10f)) {
                        panelMoved = true
                        panelLongPressRunnable?.let { handler.removeCallbacks(it) }
                        clipScroll = panelScrollAtDown - dy
                        layoutPanel()
                        invalidate()
                    }
                    return true
                }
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
                panelLongPressRunnable?.let { handler.removeCallbacks(it) }
                panelLongPressRunnable = null
                hidePopupDelayed()
                val pk = pressed
                pressed = null
                val wasCursorMode = cursorMode
                cursorMode = false
                invalidate()
                if (stripRect.contains(event.x, event.y)) {
                    stripTap(event.x, event.y)
                    return true
                }
                if (panel != Panel.NONE) {
                    if (!panelMoved && !longPressFired) panelTap(event.x, event.y)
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
                panelLongPressRunnable?.let { handler.removeCallbacks(it) }
                panelLongPressRunnable = null
                popup = null
                popupLabel = null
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
        panelLongPressRunnable?.let { handler.removeCallbacks(it) }
        emojiLongPressRunnable?.let { handler.removeCallbacks(it) }
        super.onDetachedFromWindow()
    }
}
