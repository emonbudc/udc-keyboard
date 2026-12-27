package xyz.repdoc.udckeyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.OverScroller
import kotlin.math.abs

enum class LayoutMode { PHONETIC, JATIYO, PROBHAT, ENGLISH, SYMBOLS, SYMBOLS2, EMOJI, NUMBER_PAD }

enum class KeyType { CHAR, SHIFT, BACKSPACE, SPACE, ENTER, SYMBOL_TOGGLE, SYMBOL_PAGE, EMOJI_TOGGLE, COMMA, PERIOD }

/** Panels that replace the key area (phase 4). */
enum class Panel { NONE, CLIPBOARD, QUICK_EDIT, TOOLS }

/** Editing actions from the quick-edit panel and x/c/v long-press. */
enum class EditAction {
    LEFT, RIGHT, UP, DOWN, HOME, END,
    SELECT_WORD, SELECT_ALL, CUT, COPY, PASTE, DELETE_WORD,
    // Long-press x/c: act on the current selection if there is one,
    // otherwise select all text first (owner instruction, v0.4.2).
    // Long-press v is plain PASTE at the cursor (owner fix, v0.7.4) —
    // it must never select all and replace the whole field.
    CUT_ALL, COPY_ALL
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
    /** Gear-panel layout row: switch to this layout (if enabled). */
    fun onLayoutPick(mode: LayoutMode)
    fun onVoice()
    /** Open the dedicated number pad (service commits composing first). */
    fun onOpenNumberPad()
    /** Gear-panel Translate item / preview-row close: toggle the mode. */
    fun onTranslateToggle()
    /** Direction chip tap: swap Bangla->English / English->Bangla. */
    fun onTranslateSwap()
    /** Insert button (or preview tap): replace source with translation. */
    fun onTranslateInsert()
    fun onTranslateCopy()
    /** Download / retry the language pack. */
    fun onTranslateDownload()
    /**
     * Strip Translate button (v0.7.1, owner decision): one tap
     * translates in place, direction auto-detected — the selected
     * text when there is a selection, otherwise the whole field
     * text; an empty field opens the real-time translate preview.
     * After a one-click replace an Undo chip shows in the strip.
     */
    fun onTranslateButton()
    /** Undo chip tap: restore the text replaced by one-click translate. */
    fun onUndoTranslate()
    /** Extra-keys row key event; [shift] extends selection. */
    fun onExtraKey(key: ExtraKey, shift: Boolean)
    /** Letter/symbol key pressed while CTRL and/or ALT is armed. */
    fun onModifiedKey(text: String, ctrl: Boolean, alt: Boolean, shift: Boolean)
}

/**
 * Termux-style extra keys (v0.7.1, owner layout): two compact rows
 * below the suggestion bar. CTRL/ALT are sticky one-shot modifiers
 * handled in the view; EXPAND collapses/expands the rows; the rest
 * are sent to the service as key events.
 */
enum class ExtraKey {
    ESC, MENU, EXPAND, HOME, UP, END, PGUP,
    TAB, CTRL, ALT, LEFT, DOWN, RIGHT, PGDN
}

/** Real-time translate preview-row state (v0.7.0), set by the service. */
enum class TranslateStatus { READY, CHECKING, MISSING, DOWNLOADING, FAILED, PASSWORD }

/**
 * Custom-drawn keyboard surface. v0.6.0 redesign (owner mockup, own
 * drawing): lavender gradient background, white keys with large corner
 * radius (6dp since v0.7.0, owner: squarer keys) and soft shadow,
 * light blue-grey function keys, blue enter.
 * Top strip (v0.7.1): gear button (every tool + layout row inside),
 * widest always-visible suggestion view, right translate + mic.
 * Below the strip, the Termux-style extra-keys rows (ESC/HOME/arrows/
 * CTRL/ALT..., owner layout, default on, collapsible). Layout
 * switching is spacebar swipe / gear-panel layout row — no অ|En pill
 * and no globe key (owner v0.7.1). Bottom row: 123 / emoji / comma /
 * spacebar (faded layout name) / period-dari / blue enter.
 * No Bangla sub-labels under the Latin keys (owner correction); corner
 * hints for long-press numbers/symbols stay small as before, and
 * Jatiyo/Probhat keep shift variants as corner hints.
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
 * - Long-press any other character key (v0.6.2, owner request) opens a
 *   variant popup above the key instead of inserting the corner symbol
 *   at once: slide the finger to highlight a variant, release inserts
 *   the highlighted one. The corner-hint symbol is highlighted by
 *   default, so long-press + release without sliding inserts exactly
 *   what it did before. Nothing is inserted while holding. Releasing
 *   outside the popup still commits the nearest highlighted variant
 *   (there is no slide-away cancel — the default is the old symbol,
 *   so an accidental long-press behaves as it always did).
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

    /** Suggestion candidates from the service (composing/next-word). */
    var candidates: List<String> = emptyList()
        set(value) { field = value; invalidate() }

    /** False in password fields: suggestion bar shows no words. */
    var suggestionsEnabled: Boolean = true
        set(value) { field = value; invalidate() }

    /**
     * What the always-visible suggestion bar shows (v0.6.5): real
     * candidates while composing / next-word after a word, otherwise
     * tappable starter words so the bar never disappears on letter
     * layouts. Empty only in the number pad (owner: no layout/words
     * there — toolbar icons take the bar) and password fields.
     */
    private fun displayCandidates(): List<String> {
        if (candidates.isNotEmpty()) return candidates
        if (!suggestionsEnabled || mode == LayoutMode.NUMBER_PAD ||
            mode == LayoutMode.EMOJI) return emptyList()
        return if (baseMode() == LayoutMode.ENGLISH) {
            listOf("I", "you", "the", "and", "thanks")
        } else {
            listOf("আমি", "আপনি", "কি", "না", "হবে")
        }
    }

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
    private var numberPadIconRect = RectF()
    private var clipboardIconRect = RectF()
    private var editIconRect = RectF()
    private var gearRect = RectF()
    // v0.6.0 top pills
    private var centrePillRect = RectF()
    private var rightPillRect = RectF()
    private var suggestionRect = RectF()
    // Tools (gear) panel targets.
    private var toolPadRect = RectF()
    private var toolClipRect = RectF()
    private var toolEditRect = RectF()
    private var toolThemeRects: List<Pair<String, RectF>> = emptyList()
    private var toolHeightMinusRect = RectF()
    private var toolHeightPlusRect = RectF()
    private var toolSettingsRect = RectF()
    private var toolLayoutRects: List<Pair<LayoutMode, RectF>> = emptyList()
    private var translatePickRect = RectF()
    private var micRect = RectF()
    // Extra-keys rows (v0.7.1): placed targets + sticky modifiers.
    private data class PlacedExtra(val key: ExtraKey, val rect: RectF)
    private var extraPlaced: List<PlacedExtra> = emptyList()
    private var extraHandleRect = RectF()
    private var ctrlArmed = false
    private var altArmed = false
    private var pressedExtra: PlacedExtra? = null
    private var toolTranslateRect = RectF()
    // Real-time translate (v0.7.0): preview block above the strip.
    var translateMode: Boolean = false
        set(value) { field = value; requestLayout(); invalidate() }
    var translateBnToEn: Boolean = true
        set(value) { field = value; invalidate() }
    var translatePreview: String = ""
        set(value) { field = value; invalidate() }
    var translateStatus: TranslateStatus = TranslateStatus.READY
        set(value) { field = value; invalidate() }
    /** True when the preview holds a real translation (Insert/Copy live). */
    var translateHasResult: Boolean = false
        set(value) { field = value; invalidate() }
    /**
     * Elapsed-realtime start of the pack download (v0.7.3). ML Kit
     * on Android exposes no byte/percentage progress and no cancel,
     * so the UI shows an honest indeterminate bar + elapsed seconds,
     * never a fake percentage.
     */
    var translateDownloadStartedAt: Long = 0L
    /**
     * Undo chip in the suggestion bar (v0.7.1): shown ~6s after a
     * one-click translate replace; tap restores the original text.
     * The service owns the timer and dismisses it on typing.
     */
    var undoVisible: Boolean = false
        set(value) { field = value; invalidate() }
    private var translateRowRect = RectF()
    private var translateChipRect = RectF()
    private var translatePreviewRect = RectF()
    private var translateInsertRect = RectF()
    private var translateCopyRect = RectF()
    private var translateCloseRect = RectF()
    private var downTranslateTarget: String = ""

    /** Extra height of the translate preview block (0 when off/emoji). */
    private fun translateRowHeight(): Float {
        if (!translateMode || mode == LayoutMode.EMOJI) return 0f
        val landscape = resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val base = if (landscape) 80f else 92f
        // Height slider scales it too, within sane bounds so the
        // control row and preview line stay tappable/readable.
        return dp((base * Prefs.heightPercent(context) / 100f)
            .coerceIn(78f, 106f))
    }

    /**
     * Extra-keys rows height (v0.7.1), below the suggestion bar and
     * above the letter keys. Default ON (owner order); Advanced
     * settings can hide it, and the expand key collapses it to a
     * slim handle (remembered). Expanded: two rows of ~38dp portrait
     * / ~34dp landscape at 100% height, scaled by the height slider
     * within bounds, so the keyboard grows by ~82dp portrait.
     * The height counts toward the total in every mode (emoji panel,
     * number pad and panels keep the replaced layout's height, so
     * nothing jumps); the rows themselves draw only on letter/symbol
     * layouts with no panel open (translate mode included).
     */
    private fun extraKeysEnabled(): Boolean =
        prefs().getBoolean(Prefs.KEY_EXTRA_KEYS, true)

    private fun extraKeysCollapsed(): Boolean =
        prefs().getBoolean(Prefs.KEY_EXTRA_KEYS_COLLAPSED, false)

    private fun extraRowHeight(): Float {
        val landscape = resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val base = if (landscape) 34f else 38f
        return dp((base * Prefs.heightPercent(context) / 100f)
            .coerceIn(32f, 44f))
    }

    private fun extraKeysHeight(): Float {
        if (!extraKeysEnabled()) return 0f
        return if (extraKeysCollapsed()) dp(23f)
        else extraRowHeight() * 2f + dp(6f)
    }

    private fun extraKeysVisible(): Boolean =
        extraKeysEnabled() && panel == Panel.NONE &&
            mode != LayoutMode.EMOJI && mode != LayoutMode.NUMBER_PAD

    /** Voice state, set by the service. */
    var voiceListening: Boolean = false
        set(value) { field = value; invalidate() }
    var voiceText: String = ""
        set(value) { field = value; invalidate() }
    /** Editor action label (Search/Send/...) shown on the enter key. */
    var enterActionLabel: String = ""
        set(value) { field = value; invalidate() }
    // Pressed highlight for strip / panel / emoji targets (keys already
    // had one; pills, icons, candidates and panel buttons did not).
    private var pressedRect: RectF? = null
    // Long-press tooltip for strip icons, shown in the centre pill.
    private var tooltipText: String = ""
    private var tooltipRunnable: Runnable? = null
    private var stripLongPressFired = false
    // Clipboard Clear needs a second tap ("Sure?") — destructive, no undo.
    private var clearArmedUntil = 0L
    // Emoji panel returns to wherever it was opened from, symbols included.
    private var emojiReturnMode: LayoutMode = LayoutMode.PHONETIC
    // Number pad (v0.6.3): ABC returns to wherever the pad was opened
    // from; digit script is fixed by entry (v0.6.4, no toggle key).
    private var padReturnMode: LayoutMode = LayoutMode.PHONETIC
    private var padBanglaDigits: Boolean = true
    private var pressed: PlacedKey? = null
    private var popup: PlacedKey? = null
    private var popupLabel: String? = null
    // Long-press variant popup (v0.6.2): variants in a grid above the
    // key, finger slide moves the highlight, release commits it.
    private data class VariantPopup(
        val variants: List<String>,
        val rect: RectF,
        val cols: Int,
        val cellW: Float,
        val cellH: Float,
        var selected: Int = 0
    )
    private var variantPopup: VariantPopup? = null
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
    private var emojiTabScroll = 0f
    private var emojiTabScrollAtDown = 0f
    // Pressed emoji cell / skin-tone cell (soft highlight only while
    // touching; idle cells have no outline/border/background — owner).
    private var pressedEmojiIdx = -1
    private var pressedVariantIdx = -1
    // v0.7.5 emoji scroll fix (owner video: scrolling jumped, rows
    // overlapped/gapped, highlight misplaced). Causes found: (1) the
    // 10dp touch threshold was not compensated, so the grid jumped
    // 10dp the moment scrolling started; (2) no fling/velocity, so
    // fast swipes stopped dead and looked like jumps; (3) the pressed
    // overlay stayed at the touch-down point while content scrolled
    // under it; (4) wide ZWJ emoji glyphs could exceed their cell and
    // overlap neighbours; (5) every frame re-ran full key layout and
    // re-allocated the background gradient, costing frame time.
    // Fix: ViewConfiguration touch slop subtracted from the drag,
    // OverScroller fling with clamp, velocity tracking, pressed
    // overlay cleared when scrolling starts, glyph width clamped to
    // the cell, emoji draw skips key layout, gradient cached.
    private val emojiScroller = OverScroller(context)
    private var emojiVelocity: VelocityTracker? = null
    private var emojiScrolling = false
    private var bgShader: LinearGradient? = null
    private var bgShaderKey = ""

    override fun computeScroll() {
        if (emojiScroller.computeScrollOffset()) {
            emojiScroll = emojiScroller.currY.toFloat()
                .coerceIn(0f, emojiMaxScroll())
            invalidate()
            postInvalidateOnAnimation()
        }
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
    private fun sp(v: Float): Float = v * resources.displayMetrics.scaledDensity
    private fun prefs() = Prefs.prefs(context)

    fun setMode(newMode: LayoutMode) {
        if (newMode == LayoutMode.EMOJI && mode != LayoutMode.EMOJI) {
            emojiReturnMode = mode
        }
        if (newMode == LayoutMode.NUMBER_PAD && mode != LayoutMode.NUMBER_PAD &&
            mode != LayoutMode.EMOJI) {
            padReturnMode = mode
        }
        // previousMode is always the last letter layout; symbol pages,
        // the emoji panel and the number pad never overwrite it, so
        // baseMode()/layoutName() stay meaningful from any of them.
        val letterModes = listOf(LayoutMode.PHONETIC, LayoutMode.JATIYO,
            LayoutMode.PROBHAT, LayoutMode.ENGLISH)
        if (newMode in letterModes) {
            previousMode = newMode
        } else if (mode in letterModes) {
            previousMode = mode
        }
        contentDescription = "UDC Keyboard, " + when (newMode) {
            LayoutMode.EMOJI -> "emoji panel"
            LayoutMode.SYMBOLS, LayoutMode.SYMBOLS2 -> "symbols"
            LayoutMode.NUMBER_PAD -> "number pad"
            else -> layoutName() + " layout"
        }
        shiftState = ShiftState.OFF
        variantPopup = null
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
        setMode(if (mode == LayoutMode.EMOJI) emojiReturnMode else LayoutMode.EMOJI)

    /** Close the number pad back to wherever it was opened from. */
    fun closeNumberPad() {
        if (mode == LayoutMode.NUMBER_PAD) setMode(padReturnMode)
    }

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
        if (mode == LayoutMode.SYMBOLS || mode == LayoutMode.SYMBOLS2 ||
            mode == LayoutMode.EMOJI || mode == LayoutMode.NUMBER_PAD)
            previousMode else mode

    /**
     * Open the dedicated number pad. Digit script follows the current
     * layout (Bangla layouts -> ১-০, English -> 1-0) unless forced —
     * pure number fields force Latin digits, which amount/calculator
     * fields accept; the ১২৩ key can still switch.
     */
    fun openNumberPad(banglaDigits: Boolean? = null) {
        padBanglaDigits = banglaDigits ?: (baseMode() != LayoutMode.ENGLISH)
        candidates = emptyList()
        setMode(LayoutMode.NUMBER_PAD)
    }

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
        // Tools panel is taller than the key area; re-measure.
        requestLayout()
        invalidate()
    }

    fun closePanel() {
        panel = Panel.NONE
        requestLayout()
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
                k("*", "★"), k("-", "–"), k("+"), k("(", "<"), k(")", ">")
            ),
            // =\< opens symbol page 2 (owner addition v0.6.1); = and \
            // themselves live on page 2. Page 1 arrangement otherwise
            // exactly as the owner set it.
            listOf(Key("=\\<", type = KeyType.SYMBOL_PAGE, weight = 1.5f)) +
                listOf(
                    k("!"), k("\""), k("'"), k(":", "ৎ"), k(";", "ঞ"), k("/"), k("?")
                ) +
                listOf(Key("⌫", type = KeyType.BACKSPACE, weight = 1.5f)),
            bottomRow(symbolMode = true)
        )
    }

    /**
     * Symbol page 2 (owner addition): extended symbols in the same
     * 10/10/7+backspace shape and bottom row as page 1, own arrangement.
     * The wide "?123" key returns to page 1; ABC returns to letters.
     * Less-common symbols sit on long-press (corner hint shows them):
     * ~≈ `´ |¦ {• }· [† ]‡ \§ <≤ >≥, £® €© ¥™ $¤ ¢₩ %‰ ^↑ _– =≡ °℃,
     * √∛ πΠ ÷¶ ×→ ±∓ ∞← ≠↓.
     */
    private fun symbolRows2(): List<List<Key>> {
        fun k(label: String, hint: String = "") = Key(label, hint = hint, output = label)
        return listOf(
            listOf(
                k("~", "≈"), k("`", "´"), k("|", "¦"), k("{", "•"), k("}", "·"),
                k("[", "†"), k("]", "‡"), k("\\", "§"), k("<", "≤"), k(">", "≥")
            ),
            listOf(
                k("£", "®"), k("€", "©"), k("¥", "™"), k("$", "¤"), k("¢", "₩"),
                k("%", "‰"), k("^", "↑"), k("_", "–"), k("=", "≡"), k("°", "℃")
            ),
            listOf(Key("?123", type = KeyType.SYMBOL_PAGE, weight = 1.5f)) +
                listOf(
                    k("√", "∛"), k("π", "Π"), k("÷", "¶"), k("×", "→"),
                    k("±", "∓"), k("∞", "←"), k("≠", "↓")
                ) +
                listOf(Key("⌫", type = KeyType.BACKSPACE, weight = 1.5f)),
            bottomRow(symbolMode = true)
        )
    }

    /**
     * Dedicated number pad (v0.6.3, owner request; clean-room behaviour,
     * own arrangement and design). Four large rows filling the same
     * total height as the layout it replaced:
     *   +  1 2 3  ⌫
     *   −  4 5 6  %
     *   ×  7 8 9  =
     *   ÷  ABC 0 enter
     * v0.6.4 UX polish (owner screenshot + corrections): no decimal
     * key, no space key, no layout shown (অ|En pill hidden); wide
     * 0 under 8, wide blue enter. Digit and
     * operator glyphs draw much larger and bold, and corner hints
     * are not drawn on the pad at all (long-press variants still
     * work — the hint stays in the key data as the popup default).
     * Operators display − × ÷ but insert ASCII - * / so calculator and
     * amount fields accept them; the glyphs themselves are on long-press
     * (× -> ·, ÷ -> ∶, − -> –, + -> ±). Digits insert in the active
     * script, other script on long-press; % long-press ‰, = long-press
     * ≠ ≈ ≤ ≥ ( ), 0 long-press comma. ABC returns to wherever the
     * pad was opened from.
     */
    private fun numberPadRows(): List<List<Key>> {
        val banglaDigits = listOf("১", "২", "৩", "৪", "৫", "৬", "৭", "৮", "৯", "০")
        val latinDigits = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        val main = if (padBanglaDigits) banglaDigits else latinDigits
        val other = if (padBanglaDigits) latinDigits else banglaDigits
        fun digit(i: Int, weight: Float = 1.3f) =
            Key(main[i], hint = other[i], weight = weight, output = main[i])
        fun op(label: String, output: String, hint: String, weight: Float = 1.0f) =
            Key(label, hint = hint, weight = weight, output = output)
        return listOf(
            listOf(
                op("+", "+", "±"), digit(0), digit(1), digit(2),
                Key("⌫", type = KeyType.BACKSPACE, weight = 1.15f)
            ),
            listOf(
                op("−", "-", "–"), digit(3), digit(4), digit(5),
                Key("%", hint = "‰", weight = 1.15f, output = "%")
            ),
            listOf(
                op("×", "*", "·"), digit(6), digit(7), digit(8),
                Key("=", hint = "≠", weight = 1.15f, output = "=")
            ),
            // Owner corrections (v0.6.4): no decimal key, no space
            // key, no layout switcher and no digit-script toggle in
            // the pad ("দুটোই বাদ দাও") — digit script is fixed by
            // how the pad was opened (Bangla layout -> Bangla digits,
            // English/number field -> Latin). Wide 0 under the centre
            // digit column (under 8), comma on 0 long-press, wide
            // blue enter.
            listOf(
                op("÷", "/", "∶", weight = 0.85f),
                Key("ABC", type = KeyType.SYMBOL_TOGGLE, weight = 0.95f),
                digit(9, weight = 1.9f),
                Key("", type = KeyType.ENTER, weight = 2.2f)
            )
        )
    }

    // ---- emoji panel (v0.5.0) ------------------------------------------
    // Full panel replacing the whole keyboard surface: category tab bar
    // on top (Recent + nine fixed categories from EmojiData), scrollable
    // grid, bottom bar with ABC and backspace. Own colours from the
    // theme; only the functional structure follows the owner's reference.
    // No GIF/sticker tabs — those need internet content. No emoji
    // search (no keyword map yet).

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

    private val emojiTabH: Float get() = dp(52f)
    private val emojiBottomH: Float get() = dp(52f)
    // Square cells (owner video 2026-12-28: grid looked stretched
    // tall/narrow with overlapping rows). Root cause: cell width came
    // from the panel width (floor(width/48dp) columns) while cell
    // height was a fixed 48dp portrait / 40dp landscape, so cells
    // were never square, and the emoji glyph was a fixed 26sp
    // unrelated to the cell — at some widths/font scales the glyph
    // was wider than its cell and columns looked squeezed/overlapping.
    // Now: ~44dp target columns (320dp:7, 360dp:8, 393/412dp:9,
    // 800dp:18, 1280dp:24 capped), cell height = cell width exactly,
    // and the glyph size is a fraction of the cell (see draw), so
    // emoji stay centred, undistorted and inside their cell.
    // 6dp side padding so edge emoji are not flush with the screen.
    private fun emojiCols(): Int =
        Math.round((width - dp(12f)) / dp(44f)).coerceIn(5, 24)
    private fun emojiCellW(): Float = (width - dp(12f)) / emojiCols()
    private fun emojiCellH(): Float = emojiCellW()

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
        // Category tab bar: Recent (own-drawn clock) + category icons.
        // Selected = accent pill behind the icon + full-strength icon;
        // unselected icons faded. Squarer radius language (v0.7.0).
        drawCard(canvas, RectF(dp(8f), dp(6f), width - dp(8f), tabH - dp(4f)),
            theme.pillBg, dp(10f))
        val tabCount = EmojiData.categories.size + 1
        // UX audit: fixed 48dp tabs, horizontally scrollable (10 tabs
        // squeezed into 320dp were 32dp each).
        val tabW = dp(48f)
        val maxTabScroll = maxOf(0f, tabW * tabCount - width)
        emojiTabScroll = emojiTabScroll.coerceIn(0f, maxTabScroll)
        canvas.save()
        canvas.clipRect(dp(8f), 0f, width - dp(8f), tabH)
        val tabCy = dp(6f) + (tabH - dp(10f)) / 2f
        for (i in 0 until tabCount) {
            val left = tabW * i - emojiTabScroll
            val cx = left + tabW / 2f
            val selected = i == emojiCategory
            if (selected) {
                paint.color = Color.argb(38, Color.red(theme.accent),
                    Color.green(theme.accent), Color.blue(theme.accent))
                canvas.drawRoundRect(
                    RectF(left + dp(5f), dp(10f), left + tabW - dp(5f),
                        tabH - dp(8f)), dp(8f), dp(8f), paint)
                paint.color = theme.accent
                canvas.drawRoundRect(
                    RectF(left + dp(14f), tabH - dp(6f),
                        left + tabW - dp(14f), tabH - dp(3.5f)),
                    dp(1.5f), dp(1.5f), paint)
            }
            textPaint.textSize = sp(if (selected) 20f else 19f)
            textPaint.alpha = if (selected) 255 else 115
            if (i == 0) {
                // Recent clock, own outline drawing (no glyph font).
                val color = if (selected) theme.accent else theme.textSecondary
                iconStroke(color)
                canvas.drawCircle(cx, tabCy, dp(9.5f), paint)
                canvas.drawLine(cx, tabCy, cx, tabCy - dp(5.5f), paint)
                canvas.drawLine(cx, tabCy, cx + dp(4f), tabCy + dp(2f), paint)
                paint.style = Paint.Style.FILL
            } else {
                val ty = tabCy -
                    (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(EmojiData.categories[i - 1].icon, cx, ty, textPaint)
            }
        }
        canvas.restore()
        textPaint.alpha = 255
        // Subtle divider between tab bar and grid.
        paint.color = theme.keyFunctionBg
        canvas.drawRect(dp(12f), tabH - dp(1f), width - dp(12f), tabH, paint)

        // Scrollable grid.
        val list = emojiList()
        emojiScroll = emojiScroll.coerceIn(0f, emojiMaxScroll())
        if (list.isEmpty()) {
            // Polished empty state: clock mark, title, hint.
            val cx = width / 2f
            val cy = gridTop + dp(56f)
            iconStroke(theme.textSecondary)
            canvas.drawCircle(cx, cy, dp(15f), paint)
            canvas.drawLine(cx, cy, cx, cy - dp(8.5f), paint)
            canvas.drawLine(cx, cy, cx + dp(6f), cy + dp(3f), paint)
            paint.style = Paint.Style.FILL
            textPaint.color = theme.text
            textPaint.textSize = sp(15f)
            textPaint.isFakeBoldText = true
            canvas.drawText("No recent emoji yet", cx, cy + dp(38f), textPaint)
            textPaint.isFakeBoldText = false
            textPaint.color = theme.textSecondary
            textPaint.textSize = sp(13f)
            canvas.drawText("Emoji you use will appear here for quick access.",
                cx, cy + dp(60f), textPaint)
        } else {
            val cols = emojiCols()
            val cellW = emojiCellW()
            val cellH = emojiCellH()
            canvas.save()
            canvas.clipRect(0f, gridTop, width.toFloat(), gridBottom)
            // Only visible rows are drawn (scroll stays cheap).
            // Idle cells: NO outline/border/background (owner) —
            // emoji float on the panel; only the touched cell gets
            // a soft highlight and a slight size lift.
            val firstRow = (emojiScroll / cellH).toInt()
            val lastRow = ((emojiScroll + (gridBottom - gridTop)) / cellH).toInt() + 1
            for (row in firstRow..lastRow) {
                val top = gridTop + row * cellH - emojiScroll
                for (col in 0 until cols) {
                    val idx = row * cols + col
                    if (idx >= list.size) break
                    val left = dp(6f) + col * cellW
                    val cx = left + cellW / 2f
                    if (idx == pressedEmojiIdx) {
                        paint.color = Color.argb(40, Color.red(theme.accent),
                            Color.green(theme.accent), Color.blue(theme.accent))
                        canvas.drawRoundRect(
                            RectF(left + dp(3f), top + dp(3f),
                                left + cellW - dp(3f), top + cellH - dp(3f)),
                            dp(8f), dp(8f), paint)
                    }
                    // Glyph sized from the cell, not fixed sp, so it
                    // can never overflow/overlap neighbouring cells.
                    textPaint.textScaleX = 1f
                    textPaint.textSize =
                        cellW * if (idx == pressedEmojiIdx) 0.60f else 0.55f
                    // Wide ZWJ sequences can measure wider than the
                    // cell; squeeze horizontally to fit instead of
                    // overlapping the neighbouring columns.
                    val glyphW = textPaint.measureText(list[idx])
                    if (glyphW > cellW * 0.94f) {
                        textPaint.textScaleX = cellW * 0.94f / glyphW
                    }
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

        // Skin-tone variant bar (long-press a hand/person emoji). Same
        // popup card style as the key variant popup (v0.6.2).
        emojiVariants?.let { variants ->
            val cell = dp(48f)
            val barW = cell * variants.size
            val left = (width - barW) / 2f
            val top = gridBottom - cell - dp(8f)
            val rect = RectF(left, top, left + barW, top + cell)
            drawPopupCard(canvas, rect)
            variants.forEachIndexed { i, emoji ->
                val cx = left + cell * i + cell / 2f
                if (i == pressedVariantIdx) {
                    paint.color = Color.argb(40, Color.red(theme.accent),
                        Color.green(theme.accent), Color.blue(theme.accent))
                    canvas.drawRoundRect(
                        RectF(left + cell * i + dp(3f), top + dp(3f),
                            left + cell * (i + 1) - dp(3f), top + cell - dp(3f)),
                        dp(8f), dp(8f), paint)
                }
                textPaint.textScaleX = 1f
                textPaint.textSize =
                    cell * if (i == pressedVariantIdx) 0.60f else 0.55f
                val ty = top + cell / 2f -
                    (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(emoji, cx, ty, textPaint)
            }
        }

        // Bottom bar: ABC back to the previous layout, category name in
        // the middle, backspace at the right (long-press repeats).
        val bottomTop = height - bottomH
        drawCard(canvas, RectF(dp(8f), bottomTop + dp(2f), width - dp(8f),
            height - dp(6f)), theme.pillBg, dp(10f))
        val ty = bottomTop + bottomH / 2f -
            (textPaint.descent() + textPaint.ascent()) / 2f
        textPaint.color = theme.text
        textPaint.textSize = sp(16f)
        textPaint.isFakeBoldText = true
        canvas.drawText("ABC", dp(48f), ty, textPaint)
        textPaint.isFakeBoldText = false
        textPaint.color = theme.text
        textPaint.textSize = sp(13.5f)
        val catName = emojiCategoryName() + " · " + emojiList().size
        val catAvail = width - dp(96f) * 2f - dp(16f)
        val catCount = textPaint.breakText(catName, true, catAvail, null)
        canvas.drawText(
            if (catCount < catName.length) catName.substring(0, maxOf(0, catCount - 1)) + "…"
            else catName, width / 2f, ty, textPaint)
        drawBackspaceIcon(canvas,
            RectF(width - dp(96f), bottomTop, width.toFloat(),
                bottomTop + bottomH), theme.text)
    }

    /** Emoji index at a point in the grid, or null outside / past the end. */
    private fun emojiAt(x: Float, y: Float): String? {
        val gridTop = emojiTabH
        val gridBottom = height - emojiBottomH
        if (y < gridTop || y >= gridBottom) return null
        val col = ((x - dp(6f)) / emojiCellW()).toInt()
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
                emojiScrolling = false
                emojiScroller.forceFinished(true)
                emojiVelocity?.recycle()
                emojiVelocity = VelocityTracker.obtain()
                emojiVelocity?.addMovement(event)
                longPressFired = false
                emojiScrollAtDown = emojiScroll
                emojiTabScrollAtDown = emojiTabScroll
                pressedRect = RectF(event.x - dp(24f), event.y - dp(24f),
                    event.x + dp(24f), event.y + dp(24f))
                // Soft pressed highlight target (idle cells stay bare).
                pressedEmojiIdx = -1
                pressedVariantIdx = -1
                emojiVariants?.let { variants ->
                    val cell = dp(48f)
                    val barW = cell * variants.size
                    val left = (width - barW) / 2f
                    val top = bottomTop - cell - dp(8f)
                    if (event.x >= left && event.x < left + barW &&
                        event.y >= top && event.y < top + cell) {
                        pressedVariantIdx = ((event.x - left) / cell).toInt()
                    }
                }
                if (pressedVariantIdx < 0 && event.y >= tabH &&
                    event.y < bottomTop) {
                    val col = ((event.x - dp(6f)) / emojiCellW()).toInt()
                    val row = ((event.y - tabH + emojiScroll) / emojiCellH()).toInt()
                    val idx = row * emojiCols() + col
                    if (col in 0 until emojiCols() &&
                        idx in emojiList().indices) pressedEmojiIdx = idx
                }
                invalidate()
                val longPressMs = prefs().getInt(Prefs.KEY_LONG_PRESS_MS, 300).toLong()
                // Backspace (bottom right): long-press repeats.
                if (event.y >= bottomTop && event.x >= width - dp(96f)) {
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
                emojiVelocity?.addMovement(event)
                val dy = event.y - downY
                val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
                if (downY < tabH && abs(event.x - downX) > slop) {
                    emojiMoved = true
                    val tabCount = EmojiData.categories.size + 1
                    val maxTabScroll = maxOf(0f, dp(48f) * tabCount - width)
                    val dx = event.x - downX
                    val adj = dx - slop * if (dx > 0) 1f else -1f
                    emojiTabScroll = (emojiTabScrollAtDown - adj)
                        .coerceIn(0f, maxTabScroll)
                    invalidate()
                } else if (downY >= tabH && downY < bottomTop &&
                    (emojiScrolling || abs(dy) > slop)
                ) {
                    if (!emojiScrolling) {
                        emojiScrolling = true
                        emojiMoved = true
                        pressedEmojiIdx = -1
                        pressedVariantIdx = -1
                        pressedRect = null
                        emojiLongPressRunnable?.let {
                            handler.removeCallbacks(it)
                        }
                    }
                    // Subtract the slop so content starts moving from
                    // exactly where the finger crossed the threshold —
                    // no 10dp jump.
                    val adj = dy - slop * if (dy > 0) 1f else -1f
                    emojiScroll = (emojiScrollAtDown - adj)
                        .coerceIn(0f, emojiMaxScroll())
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                emojiLongPressRunnable?.let { handler.removeCallbacks(it) }
                emojiLongPressRunnable = null
                pressedRect = null
                pressedEmojiIdx = -1
                pressedVariantIdx = -1
                if (emojiScrolling) {
                    // Fling with friction, clamped to the content —
                    // fast swipes glide and settle instead of stopping
                    // dead (which read as jumping in the owner video).
                    emojiVelocity?.addMovement(event)
                    emojiVelocity?.computeCurrentVelocity(1000)
                    val vy = emojiVelocity?.yVelocity ?: 0f
                    val minFling = ViewConfiguration.get(context)
                        .scaledMinimumFlingVelocity
                    if (abs(vy) > minFling) {
                        emojiScroller.fling(
                            0, emojiScroll.toInt(), 0, -vy.toInt(),
                            0, 0, 0, emojiMaxScroll().toInt()
                        )
                        postInvalidateOnAnimation()
                    }
                }
                emojiVelocity?.recycle()
                emojiVelocity = null
                emojiScrolling = false
                invalidate()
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
                        val idx = ((x + emojiTabScroll) / dp(48f)).toInt()
                            .coerceIn(0, tabCount - 1)
                        if (idx != emojiCategory) {
                            emojiCategory = idx
                            emojiScroller.forceFinished(true)
                            emojiScroll = 0f
                            keyFeedback()
                            invalidate()
                        }
                    }
                    y >= bottomTop -> {
                        when {
                            x < dp(96f) -> setMode(emojiReturnMode)
                            x >= width - dp(96f) -> {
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
                pressedRect = null
                pressedEmojiIdx = -1
                pressedVariantIdx = -1
                emojiScroller.forceFinished(true)
                emojiVelocity?.recycle()
                emojiVelocity = null
                emojiScrolling = false
                invalidate()
                return true
            }
        }
        return true
    }

    private fun bottomRow(symbolMode: Boolean = false): List<Key> {
        val bangla = baseMode() != LayoutMode.ENGLISH
        return listOf(
            Key(if (symbolMode) "ABC" else "123", type = KeyType.SYMBOL_TOGGLE, weight = 1.3f),
            Key("", type = KeyType.EMOJI_TOGGLE, weight = 1.1f),
            Key(",", hint = "…", type = KeyType.COMMA, weight = 1f),
            Key(layoutName(), type = KeyType.SPACE, weight = 4.0f),
            Key(if (bangla) "।" else ".", hint = "…", type = KeyType.PERIOD, weight = 1f),
            Key("", type = KeyType.ENTER, weight = 1.5f)
        )
    }

    private fun rowsFor(m: LayoutMode): List<List<Key>> = when (m) {
        LayoutMode.PHONETIC, LayoutMode.ENGLISH -> letterRows()
        LayoutMode.JATIYO -> jatiyoRows()
        LayoutMode.PROBHAT -> probhatRows()
        LayoutMode.SYMBOLS -> symbolRows()
        LayoutMode.SYMBOLS2 -> symbolRows2()
        LayoutMode.NUMBER_PAD -> numberPadRows()
        LayoutMode.EMOJI -> emptyList() // emoji panel draws itself
    }

    private fun rows(): List<List<Key>> {
        val base = rowsFor(mode)
        val numberRowOn = prefs().getBoolean(Prefs.KEY_NUMBER_ROW, false)
        return if (numberRowOn && mode != LayoutMode.SYMBOLS && mode != LayoutMode.SYMBOLS2 && mode != LayoutMode.EMOJI && mode != LayoutMode.NUMBER_PAD) {
            listOf(numberRow()) + base
        } else base
    }

    private fun stripHeight(): Float =
        // v0.6.6 strip: gear (all tools + layouts inside), widest
        // suggestion view, emoji, mic. No অ|En pill (owner order).
        dp(if (resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE) 50f else 58f)

    private fun keyHeight(): Float {
        val landscape = resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        // v0.6.5: keys a step bigger by default (52->56dp portrait,
        // 42->46dp landscape); height slider still scales on top.
        val base = if (landscape) 46f else 56f
        // Floor so the 85% setting stays tappable.
        return maxOf(dp(base * Prefs.heightPercent(context) / 100f),
            dp(if (landscape) 42f else 48f))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val keyH = keyHeight()
        val stripH = stripHeight()
        // Emoji panel and number pad keep exactly the height of the
        // layout they replaced (including the optional number row), so
        // nothing jumps. The pad's four rows stretch to fill it.
        val rowCount = when (mode) {
            LayoutMode.EMOJI -> {
                val numberRowOn = prefs().getBoolean(Prefs.KEY_NUMBER_ROW, false)
                rowsFor(previousMode).size + if (numberRowOn) 1 else 0
            }
            LayoutMode.NUMBER_PAD -> {
                val numberRowOn = prefs().getBoolean(Prefs.KEY_NUMBER_ROW, false)
                val returnIsLetter = padReturnMode != LayoutMode.SYMBOLS &&
                    padReturnMode != LayoutMode.SYMBOLS2
                rowsFor(padReturnMode).size +
                    if (numberRowOn && returnIsLetter) 1 else 0
            }
            else -> rows().size
        }
        val trH = translateRowHeight()
        // Extra-keys rows (v0.7.1) add their height in every mode so
        // emoji/pad/panels keep the letter layout's total height.
        val extraH = extraKeysHeight()
        val height = if (panel == Panel.TOOLS) {
            (trH + stripH + extraH + dp(392f)).toInt()
        } else {
            (trH + stripH + extraH + rowCount * keyH +
                (rowCount - 1) * dp(3f) + dp(7f)).toInt()
        }
        setMeasuredDimension(width, height)
    }

    private fun layoutKeys() {
        val keyH = keyHeight()
        // v0.6.6 owner order: key gaps 5dp -> 3dp, side pad 8 -> 5dp,
        // so keys are wider/taller with less dead space between them.
        val gap = dp(3f)
        val sidePad = dp(5f)
        val stripH = stripHeight()
        val trH = translateRowHeight()
        stripRect = RectF(0f, trH, width.toFloat(), trH + stripH)
        layoutTranslateRow(trH)
        // Strip (owner v0.7.1): [gear] [suggestion — widest]
        // [translate] [mic]. No অ|En pill and no globe key: spacebar
        // swipe switches layouts, gear panel carries a layout row,
        // emoji moved to the bottom row where globe was.
        val pillTop = trH + dp(5f)
        val pillBottom = trH + stripH - dp(5f)
        val gearW = dp(46f)
        gearRect = RectF(sidePad, pillTop, sidePad + gearW, pillBottom)
        // Translate + mic are dead buttons in the number pad and in
        // password/OTP fields (suggestionsEnabled off there): hide the
        // whole right pill and let the centre pill take the space.
        // Gear stays. Empty rects = no draw, no touch target.
        if (mode != LayoutMode.NUMBER_PAD && suggestionsEnabled) {
            val rightW = minOf(dp(88f), width * 0.26f)
            rightPillRect = RectF(width - sidePad - rightW, pillTop,
                width - sidePad, pillBottom)
            centrePillRect = RectF(gearRect.right + dp(6f), pillTop,
                rightPillRect.left - dp(6f), pillBottom)
            translatePickRect = RectF(rightPillRect.left, pillTop,
                rightPillRect.centerX(), pillBottom)
            micRect = RectF(rightPillRect.centerX(), pillTop,
                rightPillRect.right, pillBottom)
        } else {
            rightPillRect = RectF()
            translatePickRect = RectF()
            micRect = RectF()
            centrePillRect = RectF(gearRect.right + dp(6f), pillTop,
                width - sidePad, pillBottom)
        }
        suggestionRect = centrePillRect
        // Strip tool icons are gone (gear panel); keep rects empty so
        // no stale target survives.
        numberPadIconRect = RectF()
        clipboardIconRect = RectF()
        editIconRect = RectF()
        // Candidate cells share the suggestion view; each cell keeps
        // at least ~54dp (393dp: 3 cells, 320dp: 2, wide: 5).
        val shownAll = displayCandidates()
        val maxShown = (suggestionRect.width() / dp(54f)).toInt()
            .coerceIn(1, 5)
        val shown = shownAll.take(maxShown)
        candidateRects = if (shown.isEmpty()) emptyList() else {
            val cellW = suggestionRect.width() / shown.size
            shown.mapIndexed { i, text ->
                text to RectF(suggestionRect.left + i * cellW,
                    suggestionRect.top,
                    suggestionRect.left + (i + 1) * cellW,
                    suggestionRect.bottom)
            }
        }
        layoutExtraKeys(trH + stripH + dp(2f))
        val result = mutableListOf<PlacedKey>()
        // Number pad (owner screenshot 2026-12-28: bottom row below the
        // screen): the pad rows stretch over the extra-keys area too
        // (see totalH below), so they must START right below the strip.
        // Starting after the reserved extra-keys height as well counted
        // that ~82dp twice and pushed the ÷/ABC/0/enter row off-screen.
        var y = trH + stripH + dp(2f) +
            if (mode == LayoutMode.NUMBER_PAD) 0f else extraKeysHeight()
        // Key unit from the 10-key row: 10 units + 9 inner gaps + 2 side
        // pads (= gap each) exactly fill the width. The inset 9-key row
        // (all weight 1) reuses that unit and is centred; every other row
        // stretches its unit so content + one gap of padding on each side
        // exactly fills the width. (v0.1.0 bug: 9-key rows got a wider
        // unit AND a half-unit offset, pushing keys off the right edge.)
        // The optional number row is a plain 10-key row, so it follows
        // the same math; Probhat's 12-key top row stretches like others.
        val unit10 = (width - sidePad * 2f - gap * 9f) / 10f
        // Number pad: four rows stretch over the full key area of the
        // layout it replaced (height slider included), so pad keys are
        // larger and the total height does not jump.
        val padRows = rows()
        val rowKeyH = if (mode == LayoutMode.NUMBER_PAD) {
            val numberRowOn = prefs().getBoolean(Prefs.KEY_NUMBER_ROW, false)
            val returnIsLetter = padReturnMode != LayoutMode.SYMBOLS &&
                padReturnMode != LayoutMode.SYMBOLS2
            val replacedRows = rowsFor(padReturnMode).size +
                if (numberRowOn && returnIsLetter) 1 else 0
            // Replaced layout's 3dp gap (v0.6.6) goes into the pad row
            // height so total height matches.
            val totalH = replacedRows * keyH + (replacedRows - 1) * dp(3f) +
                extraKeysHeight()
            (totalH - (padRows.size - 1) * gap) / padRows.size
        } else keyH
        for (row in padRows) {
            val totalWeight = row.sumOf { it.weight.toDouble() }.toFloat()
            val innerGaps = gap * (row.size - 1)
            val inset = row.size == 9 && row.all { it.weight == 1f }
            val unit = if (inset) unit10
                else (width - sidePad * 2f - innerGaps) / totalWeight
            val contentWidth = totalWeight * unit + innerGaps
            var x = (width - contentWidth) / 2f
            for (key in row) {
                val w = unit * key.weight
                result.add(PlacedKey(key, RectF(x, y, x + w, y + rowKeyH)))
                x += w + gap
            }
            y += rowKeyH + gap
        }
        placed = result
        layoutPanel()
    }


    /**
     * Extra-keys geometry (v0.7.1): owner Termux layout, arrangement
     * only — own theme drawing, no black bar.
     * Row A: ESC | menu | expand | HOME | up | END | PGUP
     * Row B: tab | CTRL | ALT | left | down | right | PGDN
     * Seven equal cells per row: at 320dp each cell is ~43dp wide,
     * at 393dp ~54dp; row height ~38dp portrait (see extraRowHeight).
     * Collapsed: one slim full-width handle with the expand icon.
     */
    private fun layoutExtraKeys(top: Float) {
        extraPlaced = emptyList()
        extraHandleRect = RectF()
        if (!extraKeysVisible()) return
        val sidePad = dp(5f)
        val gap = dp(3f)
        if (extraKeysCollapsed()) {
            extraHandleRect = RectF(sidePad, top, width - sidePad,
                top + dp(20f))
            return
        }
        val rowH = extraRowHeight()
        val rows = listOf(
            listOf(ExtraKey.ESC, ExtraKey.MENU, ExtraKey.EXPAND,
                ExtraKey.HOME, ExtraKey.UP, ExtraKey.END, ExtraKey.PGUP),
            listOf(ExtraKey.TAB, ExtraKey.CTRL, ExtraKey.ALT,
                ExtraKey.LEFT, ExtraKey.DOWN, ExtraKey.RIGHT, ExtraKey.PGDN)
        )
        val cellW = (width - sidePad * 2f - gap * 6f) / 7f
        val result = mutableListOf<PlacedExtra>()
        rows.forEachIndexed { rowIdx, row ->
            val y = top + rowIdx * (rowH + gap)
            row.forEachIndexed { colIdx, key ->
                val x = sidePad + colIdx * (cellW + gap)
                result.add(PlacedExtra(key, RectF(x, y, x + cellW, y + rowH)))
            }
        }
        extraPlaced = result
    }

    private fun extraKeyAt(x: Float, y: Float): PlacedExtra? =
        extraPlaced.firstOrNull { it.rect.contains(x, y) }

    /** Menu icon: three outline lines (own drawing). */
    private fun drawMenuIcon(canvas: Canvas, rect: RectF, color: Int) {
        val cx = rect.centerX(); val cy = rect.centerY()
        iconStroke(color)
        for (dy in listOf(-6f, 0f, 6f)) {
            canvas.drawLine(cx - dp(9f), cy + dp(dy), cx + dp(9f),
                cy + dp(dy), paint)
        }
        paint.style = Paint.Style.FILL
    }

    /** Expand/collapse icon: up chevron over down chevron. */
    private fun drawExpandIcon(canvas: Canvas, rect: RectF, color: Int) {
        val cx = rect.centerX(); val cy = rect.centerY()
        iconStroke(color)
        val up = Path().apply {
            moveTo(cx - dp(7f), cy - dp(2.5f)); lineTo(cx, cy - dp(9f))
            lineTo(cx + dp(7f), cy - dp(2.5f))
        }
        canvas.drawPath(up, paint)
        val down = Path().apply {
            moveTo(cx - dp(7f), cy + dp(2.5f)); lineTo(cx, cy + dp(9f))
            lineTo(cx + dp(7f), cy + dp(2.5f))
        }
        canvas.drawPath(down, paint)
        paint.style = Paint.Style.FILL
    }

    /** Tab icon: right arrow over left arrow between end bars. */
    private fun drawTabIcon(canvas: Canvas, rect: RectF, color: Int) {
        val cx = rect.centerX(); val cy = rect.centerY()
        iconStroke(color)
        canvas.drawLine(cx - dp(10f), cy - dp(4f), cx + dp(7f),
            cy - dp(4f), paint)
        val headR = Path().apply {
            moveTo(cx + dp(2f), cy - dp(8.5f)); lineTo(cx + dp(8f), cy - dp(4f))
            lineTo(cx + dp(2f), cy + dp(0.5f))
        }
        canvas.drawPath(headR, paint)
        canvas.drawLine(cx + dp(10f), cy + dp(5f), cx - dp(7f),
            cy + dp(5f), paint)
        val headL = Path().apply {
            moveTo(cx - dp(2f), cy + dp(0.5f)); lineTo(cx - dp(8f), cy + dp(5f))
            lineTo(cx - dp(2f), cy + dp(9.5f))
        }
        canvas.drawPath(headL, paint)
        paint.style = Paint.Style.FILL
    }

    /** Direction arrow icon for the extra-keys row. */
    private fun drawArrowIcon(canvas: Canvas, rect: RectF, key: ExtraKey,
                              color: Int) {
        val cx = rect.centerX(); val cy = rect.centerY()
        iconStroke(color)
        val path = Path()
        when (key) {
            ExtraKey.UP -> {
                path.moveTo(cx, cy - dp(9f)); path.lineTo(cx, cy + dp(9f))
                path.moveTo(cx - dp(6f), cy - dp(3f)); path.lineTo(cx, cy - dp(9f))
                path.lineTo(cx + dp(6f), cy - dp(3f))
            }
            ExtraKey.DOWN -> {
                path.moveTo(cx, cy - dp(9f)); path.lineTo(cx, cy + dp(9f))
                path.moveTo(cx - dp(6f), cy + dp(3f)); path.lineTo(cx, cy + dp(9f))
                path.lineTo(cx + dp(6f), cy + dp(3f))
            }
            ExtraKey.LEFT -> {
                path.moveTo(cx + dp(9f), cy); path.lineTo(cx - dp(9f), cy)
                path.moveTo(cx - dp(3f), cy - dp(6f)); path.lineTo(cx - dp(9f), cy)
                path.lineTo(cx - dp(3f), cy + dp(6f))
            }
            else -> { // RIGHT
                path.moveTo(cx - dp(9f), cy); path.lineTo(cx + dp(9f), cy)
                path.moveTo(cx + dp(3f), cy - dp(6f)); path.lineTo(cx + dp(9f), cy)
                path.lineTo(cx + dp(3f), cy + dp(6f))
            }
        }
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL
    }

    /**
     * Extra-keys rows drawing (v0.7.1): function-key surface, squarer
     * 6dp radius like the letter keys, all twelve themes. Armed
     * CTRL/ALT get the enter colour, white label and the green LED
     * dot (same language as caps lock).
     */
    private fun drawExtraKeys(canvas: Canvas) {
        if (!extraKeysVisible()) return
        if (extraKeysCollapsed()) {
            if (extraHandleRect.isEmpty) return
            drawCard(canvas, extraHandleRect, theme.keyFunctionBg, dp(6f))
            drawExpandIcon(canvas, extraHandleRect, theme.textSecondary)
            return
        }
        for (pe in extraPlaced) {
            val armed = (pe.key == ExtraKey.CTRL && ctrlArmed) ||
                (pe.key == ExtraKey.ALT && altArmed)
            val bg = when {
                armed -> theme.enterBg
                pressedExtra === pe -> theme.keyPressedBg
                else -> theme.keyFunctionBg
            }
            drawCard(canvas, pe.rect, bg, dp(6f))
            val color = if (armed) Color.WHITE else theme.text
            when (pe.key) {
                ExtraKey.MENU -> drawMenuIcon(canvas, pe.rect, color)
                ExtraKey.EXPAND -> drawExpandIcon(canvas, pe.rect, color)
                ExtraKey.TAB -> drawTabIcon(canvas, pe.rect, color)
                ExtraKey.UP, ExtraKey.DOWN, ExtraKey.LEFT, ExtraKey.RIGHT ->
                    drawArrowIcon(canvas, pe.rect, pe.key, color)
                else -> {
                    val label = pe.key.name
                    textPaint.color = color
                    textPaint.isFakeBoldText = true
                    var labelSp = 14f
                    textPaint.textSize = sp(labelSp)
                    while (labelSp > 10f &&
                        textPaint.measureText(label) > pe.rect.width() - dp(6f)) {
                        labelSp -= 0.5f
                        textPaint.textSize = sp(labelSp)
                    }
                    val ty = pe.rect.centerY() -
                        (textPaint.descent() + textPaint.ascent()) / 2f
                    canvas.drawText(label, pe.rect.centerX(), ty, textPaint)
                    textPaint.isFakeBoldText = false
                }
            }
            if (armed) {
                val dotCx = pe.rect.right - dp(8f)
                val dotCy = pe.rect.top + dp(8f)
                paint.color = Color.WHITE
                canvas.drawCircle(dotCx, dotCy, dp(4.2f), paint)
                paint.color = Color.parseColor("#16A34A")
                canvas.drawCircle(dotCx, dotCy, dp(3f), paint)
            }
        }
    }

    /** Fire one extra key (tap, or arrow repeat while held). */
    private fun fireExtraKey(key: ExtraKey) {
        val l = listener ?: return
        when (key) {
            ExtraKey.EXPAND -> {
                val collapsed = !extraKeysCollapsed()
                prefs().edit()
                    .putBoolean(Prefs.KEY_EXTRA_KEYS_COLLAPSED, collapsed)
                    .apply()
                keyFeedback()
                requestLayout()
                invalidate()
            }
            ExtraKey.CTRL -> { ctrlArmed = !ctrlArmed; invalidate() }
            ExtraKey.ALT -> { altArmed = !altArmed; invalidate() }
            else -> {
                l.onExtraKey(key, shiftOn)
                // One-shot shift is consumed by the arrow/Home/End
                // selection extension, like a typed character.
                if (shiftState == ShiftState.ONE_SHOT) {
                    shiftState = ShiftState.OFF
                    invalidate()
                }
            }
        }
    }

    /**
     * Translate preview block geometry (v0.7.0): control row
     * (direction chip with swap, Insert, Copy, close) over a
     * full-width preview line, so the live translation stays readable
     * even at 320dp. Control targets are ~40dp tall at 100% height
     * (the block scales with the height slider, 78-106dp total);
     * widths stay >=44dp except close (44dp).
     */
    private fun layoutTranslateRow(trH: Float) {
        if (trH <= 0f) {
            translateRowRect = RectF()
            translateChipRect = RectF()
            translatePreviewRect = RectF()
            translateInsertRect = RectF()
            translateCopyRect = RectF()
            translateCloseRect = RectF()
            return
        }
        val pad = dp(5f)
        translateRowRect = RectF(pad, dp(4f), width - pad, trH - dp(2f))
        val innerL = translateRowRect.left + dp(6f)
        val innerR = translateRowRect.right - dp(6f)
        val controlsTop = translateRowRect.top + dp(5f)
        val controlsH = (translateRowRect.height() - dp(14f)) * 0.52f
        val controlsBottom = controlsTop + controlsH
        val closeW = dp(44f)
        val copyW = dp(58f)
        val insertW = dp(68f)
        val gap = dp(6f)
        translateCloseRect = RectF(innerR - closeW, controlsTop,
            innerR, controlsBottom)
        translateCopyRect = RectF(translateCloseRect.left - gap - copyW,
            controlsTop, translateCloseRect.left - gap, controlsBottom)
        translateInsertRect = RectF(translateCopyRect.left - gap - insertW,
            controlsTop, translateCopyRect.left - gap, controlsBottom)
        val chipMaxW = translateInsertRect.left - gap - innerL
        val label = if (translateBnToEn) "বাংলা → English" else "English → বাংলা"
        textPaint.textSize = sp(14.5f)
        textPaint.isFakeBoldText = true
        val chipW = minOf(textPaint.measureText(label) + dp(46f), chipMaxW)
        textPaint.isFakeBoldText = false
        translateChipRect = RectF(innerL, controlsTop,
            innerL + maxOf(chipW, dp(64f)), controlsBottom)
        translatePreviewRect = RectF(innerL, controlsBottom + dp(3f),
            innerR, translateRowRect.bottom - dp(4f))
    }

    /** Rects for the open panel (header buttons, clipboard rows, quick-edit grid). */
    private fun layoutPanel() {
        // Panel sits below strip (+ translate block when it is on).
        // Extra-keys rows hide while a panel is open; their height
        // goes to the panel area so the total height does not jump.
        val stripH = translateRowHeight() + stripHeight()
        val headerH = dp(48f)
        val gap = dp(4f)
        panelCloseRect = RectF(width - dp(52f), stripH, width.toFloat(), stripH + headerH)
        panelClearRect = RectF(width - dp(52f) - dp(76f), stripH,
            width - dp(52f), stripH + headerH)
        val listTop = stripH + headerH + gap
        val itemH = dp(52f)
        val listHeight = height - listTop - gap
        val maxScroll = maxOf(0f, clipboardItems.size * (itemH + gap) - gap - listHeight)
        clipScroll = clipScroll.coerceIn(0f, maxScroll)
        clipRows = clipboardItems.mapIndexed { i, item ->
            val top = listTop + i * (itemH + gap) - clipScroll
            val rect = RectF(gap, top, width - gap, top + itemH)
            val deleteRect = RectF(rect.right - dp(48f), top, rect.right, top + itemH)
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
        // Tools panel geometry (below the same header).
        val pad = dp(8f)
        val toolTop = listTop + dp(2f)
        // Four tools across (v0.7.0 adds Translate): at 320dp each
        // card is ~73dp wide, labels shrink to fit in drawToolsPanel.
        val toolCellW = (width - pad * 2f - gap * 3f) / 4f
        val toolCellH = dp(62f)
        toolPadRect = RectF(pad, toolTop, pad + toolCellW, toolTop + toolCellH)
        toolTranslateRect = RectF(pad + toolCellW + gap, toolTop,
            pad + toolCellW * 2f + gap, toolTop + toolCellH)
        toolClipRect = RectF(pad + (toolCellW + gap) * 2f, toolTop,
            pad + toolCellW * 3f + gap * 2f, toolTop + toolCellH)
        toolEditRect = RectF(pad + (toolCellW + gap) * 3f, toolTop,
            width - pad, toolTop + toolCellH)
        // Layout row (v0.6.6, replaces the অ|En pill): four chips.
        val layoutLabelTop = toolTop + toolCellH + dp(10f)
        val layoutTop = layoutLabelTop + dp(22f)
        val layoutModes = listOf(LayoutMode.PHONETIC, LayoutMode.JATIYO,
            LayoutMode.PROBHAT, LayoutMode.ENGLISH)
        val layoutCellW = (width - pad * 2f - gap * 3f) / 4f
        toolLayoutRects = layoutModes.mapIndexed { i, m ->
            m to RectF(pad + i * (layoutCellW + gap), layoutTop,
                pad + i * (layoutCellW + gap) + layoutCellW,
                layoutTop + dp(44f))
        }
        val themeLabelTop = layoutTop + dp(44f) + dp(10f)
        val themeTop = themeLabelTop + dp(22f)
        val themeCols = 6
        val themeCellW = (width - pad * 2f - gap * (themeCols - 1)) / themeCols
        val themeCellH = dp(46f)
        toolThemeRects = KeyboardTheme.ALL.mapIndexed { i, (id, _, _) ->
            val col = i % themeCols
            val rowIdx = i / themeCols
            val left = pad + col * (themeCellW + gap)
            val top = themeTop + rowIdx * (themeCellH + gap)
            id to RectF(left, top, left + themeCellW, top + themeCellH)
        }
        val bottomTop = themeTop + themeCellH * 2f + gap + dp(10f)
        val halfW = (width - pad * 2f - gap) / 2f
        val btnW = dp(40f)
        toolHeightMinusRect = RectF(pad + halfW - btnW * 2f - dp(44f),
            bottomTop, pad + halfW - btnW - dp(44f), bottomTop + dp(52f))
        toolHeightPlusRect = RectF(pad + halfW - btnW, bottomTop,
            pad + halfW, bottomTop + dp(52f))
        toolSettingsRect = RectF(pad + halfW + gap, bottomTop,
            width - pad, bottomTop + dp(52f))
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

    // Strip icons (v0.6.4): one consistent outline set — same ~22dp
    // optical box, same 1.9dp stroke, same colour; accent only for
    // the active state. All own drawing, no glyph fonts (the old
    // ✎/⚙/☺ glyphs rendered in mixed styles and sizes).

    private fun iconStroke(color: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1.9f)
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = color
    }

    /** Number-pad icon: outlined key tile with 123 inside. */
    private fun drawNumberPadIcon(canvas: Canvas, rect: RectF, color: Int) {
        val w = dp(25f)
        val h = dp(18f)
        iconStroke(color)
        canvas.drawRoundRect(
            RectF(rect.centerX() - w / 2f, rect.centerY() - h / 2f,
                rect.centerX() + w / 2f, rect.centerY() + h / 2f),
            dp(5f), dp(5f), paint
        )
        paint.style = Paint.Style.FILL
        textPaint.color = color
        textPaint.textSize = sp(10.5f)
        textPaint.isFakeBoldText = true
        val ty = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText("123", rect.centerX(), ty, textPaint)
        textPaint.isFakeBoldText = false
    }

    /** Clipboard icon: outline board with a clip on top. */
    private fun drawClipboardIcon(canvas: Canvas, rect: RectF, color: Int) {
        val w = dp(18f)
        val h = dp(22f)
        val left = rect.centerX() - w / 2f
        val top = rect.centerY() - h / 2f + dp(2f)
        iconStroke(color)
        canvas.drawRoundRect(RectF(left, top, left + w, top + h), dp(3f), dp(3f), paint)
        canvas.drawRoundRect(
            RectF(rect.centerX() - dp(5f), top - dp(4f), rect.centerX() + dp(5f), top + dp(3f)),
            dp(2f), dp(2f), paint
        )
        // Two text lines on the board.
        canvas.drawLine(left + dp(4f), top + dp(9f), left + w - dp(4f), top + dp(9f), paint)
        canvas.drawLine(left + dp(4f), top + dp(14f), left + w - dp(6.5f), top + dp(14f), paint)
        paint.style = Paint.Style.FILL
    }

    /** Quick-edit icon: outline pencil, diagonal. */
    private fun drawPencilIcon(canvas: Canvas, rect: RectF, color: Int) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        iconStroke(color)
        // Drawn upright in a rotated frame: cap top-right, tip
        // bottom-left.
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(45f)
        canvas.drawRect(RectF(dp(-3.4f), dp(-11f), dp(3.4f), dp(5f)), paint)
        canvas.drawLine(dp(-3.4f), dp(-7f), dp(3.4f), dp(-7f), paint)
        val tip = Path().apply {
            moveTo(dp(-3.4f), dp(5f))
            lineTo(dp(3.4f), dp(5f))
            lineTo(0f, dp(11f))
            close()
        }
        canvas.drawPath(tip, paint)
        canvas.restore()
        paint.style = Paint.Style.FILL
    }

    /** Settings gear: eight teeth, body ring and centre hole. */
    private fun drawGearIcon(canvas: Canvas, rect: RectF, color: Int) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        iconStroke(color)
        val teeth = 8
        val outer = dp(11f)
        val root = dp(8.2f)
        val path = Path()
        for (i in 0 until teeth) {
            val a = i * 2.0 * Math.PI / teeth - Math.PI / 2.0
            // Each tooth: root -> tip -> tip -> root (trapezoid).
            val angles = doubleArrayOf(-0.30, -0.16, 0.16, 0.30)
            val radii = floatArrayOf(root, outer, outer, root)
            for (j in 0..3) {
                val ang = a + angles[j]
                val x = cx + (kotlin.math.cos(ang) * radii[j]).toFloat()
                val y = cy + (kotlin.math.sin(ang) * radii[j]).toFloat()
                if (i == 0 && j == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
        }
        path.close()
        canvas.drawPath(path, paint)
        canvas.drawCircle(cx, cy, dp(3.2f), paint)
        paint.style = Paint.Style.FILL
    }

    /** Close (x) icon, same stroke set. */
    private fun drawCloseIcon(canvas: Canvas, rect: RectF, color: Int) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val r = dp(7f)
        iconStroke(color)
        canvas.drawLine(cx - r, cy - r, cx + r, cy + r, paint)
        canvas.drawLine(cx + r, cy - r, cx - r, cy + r, paint)
        paint.style = Paint.Style.FILL
    }

    /** Check icon, same stroke set. */
    private fun drawCheckIcon(canvas: Canvas, rect: RectF, color: Int) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        iconStroke(color)
        val path = Path().apply {
            moveTo(cx - dp(7f), cy + dp(0.5f))
            lineTo(cx - dp(2.5f), cy + dp(5f))
            lineTo(cx + dp(7f), cy - dp(5.5f))
        }
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL
    }

    /** Keyboard-height icon: vertical double arrow. */
    private fun drawHeightIcon(canvas: Canvas, rect: RectF, color: Int) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        iconStroke(color)
        canvas.drawLine(cx, cy - dp(10f), cx, cy + dp(10f), paint)
        val up = Path().apply {
            moveTo(cx - dp(5f), cy - dp(5f)); lineTo(cx, cy - dp(10f))
            lineTo(cx + dp(5f), cy - dp(5f))
        }
        val down = Path().apply {
            moveTo(cx - dp(5f), cy + dp(5f)); lineTo(cx, cy + dp(10f))
            lineTo(cx + dp(5f), cy + dp(5f))
        }
        canvas.drawPath(up, paint)
        canvas.drawPath(down, paint)
        paint.style = Paint.Style.FILL
    }

    /** Translate icon: two opposite arrows in a rounded tile. */
    private fun drawTranslateIcon(canvas: Canvas, rect: RectF, color: Int) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        iconStroke(color)
        canvas.drawRoundRect(
            RectF(cx - dp(12f), cy - dp(10f), cx + dp(12f), cy + dp(10f)),
            dp(5f), dp(5f), paint
        )
        // Top arrow right, bottom arrow left.
        canvas.drawLine(cx - dp(7f), cy - dp(3.5f), cx + dp(7f), cy - dp(3.5f), paint)
        val headR = Path().apply {
            moveTo(cx + dp(3.5f), cy - dp(7f)); lineTo(cx + dp(7f), cy - dp(3.5f))
            lineTo(cx + dp(3.5f), cy)
        }
        canvas.drawPath(headR, paint)
        canvas.drawLine(cx + dp(7f), cy + dp(3.5f), cx - dp(7f), cy + dp(3.5f), paint)
        val headL = Path().apply {
            moveTo(cx - dp(3.5f), cy); lineTo(cx - dp(7f), cy + dp(3.5f))
            lineTo(cx - dp(3.5f), cy + dp(7f))
        }
        canvas.drawPath(headL, paint)
        paint.style = Paint.Style.FILL
    }

    /** Undo icon: curved arrow pointing back (own drawing). */
    private fun drawUndoIcon(canvas: Canvas, rect: RectF, color: Int) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        iconStroke(color)
        // Arc opening at top-left, arrowhead at its left end.
        canvas.drawArc(
            RectF(cx - dp(8f), cy - dp(7f), cx + dp(8f), cy + dp(9f)),
            150f, 260f, false, paint
        )
        val head = Path().apply {
            moveTo(cx - dp(11f), cy - dp(1f))
            lineTo(cx - dp(6.5f), cy - dp(4.5f))
            lineTo(cx - dp(5f), cy + dp(1f))
        }
        canvas.drawPath(head, paint)
        paint.style = Paint.Style.FILL
    }

    /** Swap icon for the direction chip: two small opposite arrows. */
    private fun drawSwapIcon(canvas: Canvas, cx: Float, cy: Float, color: Int) {
        iconStroke(color)
        canvas.drawLine(cx - dp(7f), cy - dp(3.5f), cx + dp(7f), cy - dp(3.5f), paint)
        val headR = Path().apply {
            moveTo(cx + dp(3.5f), cy - dp(7f)); lineTo(cx + dp(7f), cy - dp(3.5f))
            lineTo(cx + dp(3.5f), cy)
        }
        canvas.drawPath(headR, paint)
        canvas.drawLine(cx + dp(7f), cy + dp(3.5f), cx - dp(7f), cy + dp(3.5f), paint)
        val headL = Path().apply {
            moveTo(cx - dp(3.5f), cy); lineTo(cx - dp(7f), cy + dp(3.5f))
            lineTo(cx - dp(3.5f), cy + dp(7f))
        }
        canvas.drawPath(headL, paint)
        paint.style = Paint.Style.FILL
    }

    /** Emoji icon: outline face with eyes and smile. */
    private fun drawEmojiIcon(canvas: Canvas, rect: RectF, color: Int) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        iconStroke(color)
        canvas.drawCircle(cx, cy, dp(10.5f), paint)
        canvas.drawArc(
            RectF(cx - dp(5.5f), cy - dp(3f), cx + dp(5.5f), cy + dp(6f)),
            25f, 130f, false, paint
        )
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawCircle(cx - dp(3.8f), cy - dp(3f), dp(1.4f), paint)
        canvas.drawCircle(cx + dp(3.8f), cy - dp(3f), dp(1.4f), paint)
    }

    /** Soft shadow + rounded rect, the v0.6.0 key/pill shape. */
    private fun drawCard(canvas: Canvas, rect: RectF, color: Int, radius: Float) {
        paint.color = Color.argb(36, 30, 45, 90)
        canvas.drawRoundRect(
            RectF(rect.left, rect.top + dp(1.6f), rect.right, rect.bottom + dp(1.6f)),
            radius, radius, paint
        )
        paint.color = color
        canvas.drawRoundRect(rect, radius, radius, paint)
    }

    /** Popup card shared by the key variant popup and emoji tone bar. */
    private fun drawPopupCard(canvas: Canvas, rect: RectF) {
        drawCard(canvas, rect, theme.keyBg, dp(8f))
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1.5f)
        paint.color = theme.accent
        canvas.drawRoundRect(rect, dp(8f), dp(8f), paint)
        paint.style = Paint.Style.FILL
    }

    /**
     * Long-press variant popup: grid of variant cells above the key,
     * highlighted cell filled with the enter colour and white text.
     * Own design language (white/dark key card, accent stroke) in every
     * theme, including dark navy.
     */
    private fun drawVariantPopup(canvas: Canvas) {
        val vp = variantPopup ?: return
        drawPopupCard(canvas, vp.rect)
        vp.variants.forEachIndexed { i, variant ->
            val col = i % vp.cols
            val row = i / vp.cols
            val cellRect = RectF(
                vp.rect.left + col * vp.cellW,
                vp.rect.top + row * vp.cellH,
                vp.rect.left + (col + 1) * vp.cellW,
                vp.rect.top + (row + 1) * vp.cellH
            )
            val selected = i == vp.selected
            if (selected) {
                paint.color = theme.enterBg
                canvas.drawRoundRect(
                    RectF(cellRect.left + dp(3f), cellRect.top + dp(3f),
                        cellRect.right - dp(3f), cellRect.bottom - dp(3f)),
                    dp(11f), dp(11f), paint
                )
            }
            if (variant == "।") {
                drawDari(canvas, cellRect.centerX(), cellRect.centerY(),
                    cellRect.height() * 0.42f,
                    if (selected) Color.WHITE else theme.text)
            } else {
                textPaint.color = if (selected) Color.WHITE else theme.text
                textPaint.textSize = if (variant.length <= 1) sp(22f) else sp(18f)
                val ty = cellRect.centerY() -
                    (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(displayLabel(variant), cellRect.centerX(), ty, textPaint)
            }
        }
    }

    /**
     * Open the variant popup for [pk]. Cells are ~48dp and never below
     * ~44dp: the column count shrinks on narrow screens so the popup
     * always fits the keyboard width (320-1280dp), clamped at the edges.
     * The popup sits above the key; for the top row it may overlay the
     * strip — it is drawn last, above everything.
     */
    private fun openVariantPopup(pk: PlacedKey, variants: List<String>) {
        val availW = width - dp(16f)
        val maxCols = maxOf(1, (availW / dp(44f)).toInt())
        val cols = minOf(variants.size, maxCols)
        val cellW = minOf(dp(48f), availW / cols)
        val cellH = dp(48f)
        val rows = (variants.size + cols - 1) / cols
        val w = cellW * cols
        val h = cellH * rows
        val left = (pk.rect.centerX() - w / 2f)
            .coerceIn(dp(8f), maxOf(dp(8f), width - dp(8f) - w))
        val top = (pk.rect.top - dp(6f) - h).coerceAtLeast(dp(2f))
        variantPopup = VariantPopup(
            variants, RectF(left, top, left + w, top + h), cols, cellW, cellH
        )
        popup = null
        popupLabel = null
        vibrate()
        invalidate()
    }

    /**
     * Move the variant highlight to the cell nearest the finger.
     * Coordinates are clamped to the grid, so sliding outside the popup
     * keeps the nearest edge variant highlighted (release then commits
     * it). A small dead zone around the touch-down point keeps the
     * default highlight until the finger really slides — important
     * when the popup overlaps the pressed key on the top row.
     */
    private fun updateVariantHighlight(x: Float, y: Float) {
        val vp = variantPopup ?: return
        if (abs(x - downX) < dp(10f) && abs(y - downY) < dp(10f)) return
        val col = ((x - vp.rect.left) / vp.cellW).toInt().coerceIn(0, vp.cols - 1)
        val rows = (vp.variants.size + vp.cols - 1) / vp.cols
        val row = ((y - vp.rect.top) / vp.cellH).toInt().coerceIn(0, rows - 1)
        val index = minOf(row * vp.cols + col, vp.variants.size - 1)
        if (index != vp.selected) {
            vp.selected = index
            vibrate()
            invalidate()
        }
    }

    private fun drawBackground(canvas: Canvas) {
        // Cached gradient: allocating one per frame cost scroll jank.
        val key = "$height/${theme.bgTop}/${theme.bgBottom}"
        if (bgShader == null || bgShaderKey != key) {
            bgShader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                theme.bgTop, theme.bgBottom, Shader.TileMode.CLAMP
            )
            bgShaderKey = key
        }
        paint.shader = bgShader
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
    }

    /**
     * Outline shift arrow (own drawing). Owner v0.7.0: the old
     * 22x24dp arrow looked too tall/long; redrawn compact and
     * wider than tall, 20x15dp, like standard shift arrows.
     * One-shot accent / caps-lock fill + underline meanings unchanged.
     */
    private fun drawShiftIcon(canvas: Canvas, rect: RectF, color: Int, filled: Boolean) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val w = dp(10f)
        val h = dp(7.5f)
        val path = Path().apply {
            moveTo(cx, cy - h)
            lineTo(cx + w, cy - dp(1f))
            lineTo(cx + dp(4.5f), cy - dp(1f))
            lineTo(cx + dp(4.5f), cy + h)
            lineTo(cx - dp(4.5f), cy + h)
            lineTo(cx - dp(4.5f), cy - dp(1f))
            lineTo(cx - w, cy - dp(1f))
            close()
        }
        if (filled) {
            paint.color = color
            canvas.drawPath(path, paint)
        } else {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(1.9f)
            paint.strokeJoin = Paint.Join.ROUND
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = color
            canvas.drawPath(path, paint)
            paint.style = Paint.Style.FILL
        }
    }

    /** Outline backspace icon: tag shape with an x (own drawing). */
    private fun drawBackspaceIcon(canvas: Canvas, rect: RectF, color: Int) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val w = dp(13.5f)
        val h = dp(10f)
        val path = Path().apply {
            moveTo(cx - w, cy)
            lineTo(cx - w + dp(6.5f), cy - h)
            lineTo(cx + w, cy - h)
            lineTo(cx + w, cy + h)
            lineTo(cx - w + dp(6.5f), cy + h)
            close()
        }
        iconStroke(color)
        canvas.drawPath(path, paint)
        val x = cx + dp(3.5f)
        val r = dp(4f)
        canvas.drawLine(x - r, cy - r, x + r, cy + r, paint)
        canvas.drawLine(x + r, cy - r, x - r, cy + r, paint)
        paint.style = Paint.Style.FILL
    }

    /** Mic icon; while listening it pulses inside an accent circle. */
    private fun drawMicIcon(canvas: Canvas, rect: RectF) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        if (voiceListening) {
            val phase = (System.currentTimeMillis() % 1000L) / 1000f
            val alpha = (90 + 90 * kotlin.math.sin(phase * 6.283)).toInt()
                .coerceIn(40, 200)
            paint.color = Color.argb(alpha, Color.red(theme.accent),
                Color.green(theme.accent), Color.blue(theme.accent))
            canvas.drawCircle(cx, cy, dp(17f), paint)
            postInvalidateDelayed(80)
        }
        val color = if (voiceListening) theme.accent else theme.textSecondary
        // Outline capsule, same stroke as the rest of the strip set.
        iconStroke(color)
        canvas.drawRoundRect(
            RectF(cx - dp(4.5f), cy - dp(11f), cx + dp(4.5f), cy + dp(3f)),
            dp(4.5f), dp(4.5f), paint
        )
        canvas.drawArc(
            RectF(cx - dp(8f), cy - dp(6f), cx + dp(8f), cy + dp(8f)),
            0f, 180f, false, paint
        )
        canvas.drawLine(cx, cy + dp(8f), cx, cy + dp(12f), paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawPressedOverlay(canvas: Canvas) {
        val rect = pressedRect ?: return
        paint.color = Color.argb(46, Color.red(theme.accent),
            Color.green(theme.accent), Color.blue(theme.accent))
        canvas.drawRoundRect(rect, dp(8f), dp(8f), paint)
    }

    /**
     * Real-time translate preview block (v0.7.0), above the strip.
     * Direction chip (tap = swap) + Insert + Copy + close on the
     * control row; live preview on its own full-width line below
     * (latest words kept visible, small "by Google" attribution as
     * ML Kit translation terms require). Pack states replace the
     * preview line; typing keeps working in every state.
     */
    private fun drawTranslateRow(canvas: Canvas) {
        if (translateRowRect.isEmpty) return
        drawCard(canvas, translateRowRect, theme.suggestionBg, dp(10f))
        // Direction chip.
        drawCard(canvas, translateChipRect, theme.pillBg, dp(10f))
        val chipLabel = if (translateBnToEn) "বাংলা → English" else "English → বাংলা"
        textPaint.color = theme.text
        textPaint.isFakeBoldText = true
        var chipSp = 14.5f
        textPaint.textSize = sp(chipSp)
        val chipAvail = translateChipRect.width() - dp(40f)
        while (chipSp > 11f && textPaint.measureText(chipLabel) > chipAvail) {
            chipSp -= 0.5f
            textPaint.textSize = sp(chipSp)
        }
        textPaint.textAlign = Paint.Align.LEFT
        val chipTy = translateChipRect.centerY() -
            (textPaint.descent() + textPaint.ascent()) / 2f
        val chipCount = textPaint.breakText(chipLabel, true, chipAvail, null)
        val chipShown = if (chipCount < chipLabel.length) {
            chipLabel.substring(0, maxOf(0, chipCount - 1)) + "…"
        } else chipLabel
        canvas.drawText(chipShown, translateChipRect.left + dp(12f), chipTy, textPaint)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.isFakeBoldText = false
        drawSwapIcon(canvas, translateChipRect.right - dp(16f),
            translateChipRect.centerY(), theme.accent)
        // Insert (accent) + Copy + close; dimmed without a result.
        val live = translateHasResult &&
            translateStatus == TranslateStatus.READY
        paint.alpha = if (live) 255 else 110
        drawCard(canvas, translateInsertRect, theme.enterBg, dp(8f))
        paint.alpha = 255
        textPaint.alpha = if (live) 255 else 120
        textPaint.color = Color.WHITE
        textPaint.isFakeBoldText = true
        textPaint.textSize = sp(14.5f)
        var ty = translateInsertRect.centerY() -
            (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText("Insert", translateInsertRect.centerX(), ty, textPaint)
        textPaint.isFakeBoldText = false
        drawCard(canvas, translateCopyRect, theme.keyBg, dp(8f))
        textPaint.color = theme.text
        ty = translateCopyRect.centerY() -
            (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText("Copy", translateCopyRect.centerX(), ty, textPaint)
        textPaint.alpha = 255
        drawCloseIcon(canvas, translateCloseRect, theme.textSecondary)
        // Preview line.
        val previewCy = translatePreviewRect.centerY()
        when (translateStatus) {
            TranslateStatus.PASSWORD, TranslateStatus.CHECKING -> {
                textPaint.color = theme.textSecondary
                textPaint.textSize = sp(14f)
                val msg = if (translateStatus == TranslateStatus.PASSWORD) {
                    "Translate off in password fields"
                } else {
                    "Checking language pack…"
                }
                ty = previewCy - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(msg, translatePreviewRect.centerX(), ty, textPaint)
            }
            TranslateStatus.DOWNLOADING -> {
                // Owner v0.7.3: show download progress. ML Kit gives
                // no real percentage on Android, so: animated
                // indeterminate bar + elapsed seconds, no fake %.
                val now = SystemClock.elapsedRealtime()
                val elapsedSec = if (translateDownloadStartedAt > 0L) {
                    ((now - translateDownloadStartedAt) / 1000L)
                        .coerceAtLeast(0L)
                } else 0L
                textPaint.color = theme.textSecondary
                textPaint.textSize = sp(14f)
                val msg = "Downloading language pack (~30 MB)… " +
                    elapsedSec + "s"
                val labelCy = translatePreviewRect.top +
                    translatePreviewRect.height() * 0.34f
                ty = labelCy - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(msg, translatePreviewRect.centerX(), ty, textPaint)
                // Indeterminate bar: track + sliding segment.
                val barL = translatePreviewRect.left + dp(16f)
                val barR = translatePreviewRect.right - dp(16f)
                val barH = dp(5f)
                val barT = translatePreviewRect.top +
                    translatePreviewRect.height() * 0.62f
                val barRect = RectF(barL, barT, barR, barT + barH)
                paint.color = theme.pillBg
                canvas.drawRoundRect(barRect, barH / 2f, barH / 2f, paint)
                val trackW = barR - barL
                val segW = trackW * 0.32f
                // 1.4s cycle, segment slides left -> right, wraps.
                val phase = (now % 1400L) / 1400f
                val segL = barL - segW + phase * (trackW + segW)
                canvas.save()
                canvas.clipRect(barRect)
                paint.color = theme.enterBg
                canvas.drawRoundRect(
                    RectF(segL, barT, segL + segW, barT + barH),
                    barH / 2f, barH / 2f, paint
                )
                canvas.restore()
                // Keep animating while downloading.
                postInvalidateOnAnimation()
            }
            TranslateStatus.MISSING, TranslateStatus.FAILED -> {
                // The whole preview line is the download button.
                paint.color = theme.enterBg
                canvas.drawRoundRect(translatePreviewRect, dp(8f), dp(8f), paint)
                textPaint.color = Color.WHITE
                textPaint.isFakeBoldText = true
                var dlSp = 14f
                textPaint.textSize = sp(dlSp)
                val msg = if (translateStatus == TranslateStatus.MISSING) {
                    "Download language pack (~30 MB, Wi-Fi recommended)"
                } else {
                    "Download failed — tap to retry"
                }
                val avail = translatePreviewRect.width() - dp(20f)
                while (dlSp > 11f && textPaint.measureText(msg) > avail) {
                    dlSp -= 0.5f
                    textPaint.textSize = sp(dlSp)
                }
                ty = previewCy - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(msg, translatePreviewRect.centerX(), ty, textPaint)
                textPaint.isFakeBoldText = false
            }
            TranslateStatus.READY -> {
                val text = translatePreview.ifEmpty { "Type to translate" }
                textPaint.color =
                    if (translateHasResult) theme.text else theme.textSecondary
                var prevSp = 16f
                textPaint.textSize = sp(prevSp)
                val attributionW = if (translateHasResult) dp(56f) else 0f
                val avail = translatePreviewRect.width() - dp(16f) - attributionW
                while (prevSp > 13f && textPaint.measureText(text) > avail) {
                    prevSp -= 0.5f
                    textPaint.textSize = sp(prevSp)
                }
                // Keep the latest words visible: ellipsize the start.
                var shown = text.replace('\n', ' ')
                if (textPaint.measureText(shown) > avail) {
                    var lo = 0
                    var hi = shown.length
                    while (lo < hi) {
                        val mid = (lo + hi) / 2
                        if (textPaint.measureText("…" + shown.substring(mid)) <= avail) {
                            hi = mid
                        } else lo = mid + 1
                    }
                    shown = "…" + shown.substring(lo)
                }
                textPaint.textAlign = Paint.Align.LEFT
                ty = previewCy - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(shown, translatePreviewRect.left + dp(8f), ty, textPaint)
                textPaint.textAlign = Paint.Align.CENTER
                if (translateHasResult) {
                    textPaint.color = theme.textSecondary
                    textPaint.textSize = sp(10.5f)
                    canvas.drawText("by Google",
                        translatePreviewRect.right - dp(28f), ty, textPaint)
                }
            }
        }
    }

    private fun drawStrip(canvas: Canvas) {
        val radius = dp(10f) // squarer strip pills (owner v0.7.0)
        var ty = 0f
        // Gear pill first (v0.6.6, no অ|En pill): tools + layouts inside.
        drawCard(canvas, gearRect, theme.pillBg, radius)
        drawGearIcon(canvas, gearRect,
            if (panel == Panel.TOOLS) theme.accent else theme.textSecondary)
        // Update-available dot (v0.7.5): small, never blocks typing.
        if (UpdateChecker.updateAvailable(context)) {
            paint.color = Color.WHITE
            canvas.drawCircle(gearRect.right - dp(9f),
                gearRect.top + dp(9f), dp(5f), paint)
            paint.color = theme.accent
            canvas.drawCircle(gearRect.right - dp(9f),
                gearRect.top + dp(9f), dp(3.8f), paint)
        }

        // Suggestion view: widest element, always visible, distinct
        // surface. Voice/tooltip messages take it briefly.
        drawCard(canvas, suggestionRect, theme.suggestionBg, dp(10f))
        when {
            tooltipText.isNotEmpty() -> {
                textPaint.color = theme.text
                textPaint.textSize = sp(15f)
                ty = suggestionRect.centerY() -
                    (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(tooltipText, suggestionRect.centerX(),
                    ty, textPaint)
            }
            voiceListening || voiceText.isNotEmpty() -> {
                textPaint.color = theme.accent
                val label = voiceText.ifEmpty { "Listening..." }
                val avail = suggestionRect.width() - dp(24f)
                var voiceSp = 16f
                textPaint.textSize = sp(voiceSp)
                while (voiceSp > 11f &&
                    textPaint.measureText(label) > avail) {
                    voiceSp -= 1f
                    textPaint.textSize = sp(voiceSp)
                }
                val count = textPaint.breakText(label, true, avail, null)
                val shown = if (count < label.length) {
                    label.substring(0, maxOf(0, count - 1)) + "…"
                } else label
                ty = suggestionRect.centerY() -
                    (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(shown, suggestionRect.centerX(), ty,
                    textPaint)
            }
            undoVisible -> {
                // Undo chip (v0.7.1): accent chip + label take the
                // suggestion bar for ~6s after a one-click translate
                // replace. Whole bar is the tap target.
                val chipW = minOf(dp(96f), suggestionRect.width() * 0.55f)
                val chip = RectF(suggestionRect.left + dp(4f),
                    suggestionRect.top + dp(4f),
                    suggestionRect.left + dp(4f) + chipW,
                    suggestionRect.bottom - dp(4f))
                paint.color = theme.enterBg
                canvas.drawRoundRect(chip, dp(7f), dp(7f), paint)
                val iconRect = RectF(chip.left + dp(8f), chip.top,
                    chip.left + dp(34f), chip.bottom)
                drawUndoIcon(canvas, iconRect, Color.WHITE)
                textPaint.color = Color.WHITE
                textPaint.isFakeBoldText = true
                textPaint.textSize = sp(15f)
                ty = chip.centerY() -
                    (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText("Undo",
                    (iconRect.right + chip.right) / 2f, ty, textPaint)
                textPaint.isFakeBoldText = false
                val restW = suggestionRect.right - chip.right
                if (restW > dp(76f)) {
                    textPaint.color = theme.textSecondary
                    textPaint.textSize = sp(14f)
                    ty = suggestionRect.centerY() -
                        (textPaint.descent() + textPaint.ascent()) / 2f
                    canvas.drawText("Translated",
                        chip.right + restW / 2f, ty, textPaint)
                }
            }
            candidateRects.isNotEmpty() -> {
                candidateRects.forEachIndexed { i, (text, rect) ->
                    if (i == 0) {
                        // Main candidate emphasised: filled accent
                        // chip, white bold text (white on enterBg is
                        // 4.5:1+ in all twelve themes).
                        paint.color = theme.enterBg
                        canvas.drawRoundRect(
                            RectF(rect.left + dp(4f), rect.top + dp(4f),
                                rect.right - dp(4f), rect.bottom - dp(4f)),
                            dp(7f), dp(7f), paint)
                    }
                    textPaint.color =
                        if (i == 0) Color.WHITE else theme.text
                    textPaint.isFakeBoldText = i == 0
                    var candSp = 18f
                    textPaint.textSize = sp(candSp)
                    while (candSp > 13f &&
                        textPaint.measureText(displayLabel(text)) >
                        rect.width() - dp(12f)) {
                        candSp -= 1f
                        textPaint.textSize = sp(candSp)
                    }
                    val cy = rect.centerY() -
                        (textPaint.descent() + textPaint.ascent()) / 2f
                    val shownText = displayLabel(text)
                    val count = textPaint.breakText(
                        shownText, true, rect.width() - dp(10f), null)
                    val fitted = if (count < shownText.length) {
                        shownText.substring(0, maxOf(0, count - 1)) + "…"
                    } else shownText
                    canvas.drawText(fitted, rect.centerX(), cy, textPaint)
                    if (i > 0) {
                        paint.color = theme.keyFunctionBg
                        canvas.drawRect(rect.left, rect.top + dp(10f),
                            rect.left + dp(1f), rect.bottom - dp(10f),
                            paint)
                    }
                }
                textPaint.isFakeBoldText = false
            }
            mode == LayoutMode.NUMBER_PAD -> {
                textPaint.color = theme.textSecondary
                textPaint.textSize = sp(14f)
                ty = suggestionRect.centerY() -
                    (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText("Number pad", suggestionRect.centerX(),
                    ty, textPaint)
            }
            else -> {
                // Password field: bar stays, words do not.
                textPaint.color = theme.textSecondary
                textPaint.textSize = sp(14f)
                ty = suggestionRect.centerY() -
                    (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText("Suggestions off", suggestionRect.centerX(),
                    ty, textPaint)
            }
        }

        // Right pill (v0.7.1): translate + mic. Emoji moved to the
        // bottom row where the globe key was; this button translates
        // the selection (or whole field) in one tap, with Undo.
        // Hidden in the number pad / password fields (empty rect).
        if (!rightPillRect.isEmpty) {
            drawCard(canvas, rightPillRect, theme.pillBg, radius)
            drawTranslateIcon(canvas, translatePickRect,
                if (translateMode) theme.accent else theme.textSecondary)
            drawMicIcon(canvas, micRect)
        }
    }

    /** Gear panel: every toolbar tool in one place (owner v0.6.5). */
    private fun drawToolsPanel(canvas: Canvas, stripH: Float, headerH: Float) {
        fun toolCard(rect: RectF, label: String, active: Boolean,
                     drawIcon: (RectF, Int) -> Unit) {
            drawCard(canvas, rect, theme.keyBg, dp(9f))
            if (active) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = dp(1.8f)
                paint.color = theme.accent
                canvas.drawRoundRect(rect, dp(9f), dp(9f), paint)
                paint.style = Paint.Style.FILL
            }
            val iconRect = RectF(rect.left, rect.top + dp(4f),
                rect.right, rect.top + dp(36f))
            drawIcon(iconRect, if (active) theme.accent else theme.text)
            textPaint.color = theme.text
            var labelSp = 12.5f
            textPaint.textSize = sp(labelSp)
            while (labelSp > 10f &&
                textPaint.measureText(label) > rect.width() - dp(8f)) {
                labelSp -= 0.5f
                textPaint.textSize = sp(labelSp)
            }
            val ty = rect.bottom - dp(10f)
            canvas.drawText(label, rect.centerX(), ty, textPaint)
        }
        toolCard(toolPadRect,
            if (mode == LayoutMode.NUMBER_PAD) "Close pad" else "Number pad",
            mode == LayoutMode.NUMBER_PAD) { r, c ->
            drawNumberPadIcon(canvas, r, c)
        }
        toolCard(toolTranslateRect,
            if (translateMode) "Translate on" else "Translate",
            translateMode) { r, c ->
            drawTranslateIcon(canvas, r, c)
        }
        toolCard(toolClipRect, "Clipboard", false) { r, c ->
            drawClipboardIcon(canvas, r, c)
        }
        toolCard(toolEditRect, "Quick edit", false) { r, c ->
            drawPencilIcon(canvas, r, c)
        }
        // Layouts row (v0.6.6): replaces the removed অ|En pill.
        // Spacebar swipe still switches; this is the visible way.
        val layoutLabelY = toolPadRect.bottom + dp(24f)
        textPaint.color = theme.text
        textPaint.textSize = sp(14f)
        textPaint.isFakeBoldText = true
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("Layouts", dp(10f), layoutLabelY, textPaint)
        textPaint.isFakeBoldText = false
        textPaint.textAlign = Paint.Align.CENTER
        val enabledLayouts = Prefs.enabledLayouts(context)
        toolLayoutRects.forEach { (m, rect) ->
            val active = baseMode() == m
            val enabled = m in enabledLayouts
            drawCard(canvas, rect,
                if (active) theme.enterBg else theme.keyBg, dp(8f))
            textPaint.alpha = if (enabled || active) 255 else 90
            textPaint.color = if (active) Color.WHITE else theme.text
            textPaint.textSize = sp(16f)
            textPaint.isFakeBoldText = true
            val glyph = when (m) {
                LayoutMode.PHONETIC -> "অ"
                LayoutMode.JATIYO -> "ন"
                LayoutMode.PROBHAT -> "প"
                else -> "En"
            }
            canvas.drawText(glyph, rect.centerX(), rect.top + dp(22f),
                textPaint)
            textPaint.isFakeBoldText = false
            textPaint.textSize = sp(10.5f)
            textPaint.color =
                if (active) Color.WHITE else theme.textSecondary
            canvas.drawText(when (m) {
                LayoutMode.PHONETIC -> "Avro"
                LayoutMode.JATIYO -> "Jatiyo"
                LayoutMode.PROBHAT -> "Probhat"
                else -> "English"
            }, rect.centerX(), rect.bottom - dp(7f), textPaint)
            textPaint.alpha = 255
        }
        // Themes: 12 mini previews, tap applies immediately.
        val themeLabelY = (toolLayoutRects.firstOrNull()?.second?.bottom
            ?: toolPadRect.bottom) + dp(24f)
        textPaint.color = theme.text
        textPaint.textSize = sp(14f)
        textPaint.isFakeBoldText = true
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("Themes", dp(10f), themeLabelY, textPaint)
        textPaint.isFakeBoldText = false
        textPaint.textAlign = Paint.Align.CENTER
        val saved = prefs().getString(Prefs.KEY_THEME, null)
            ?: KeyboardTheme.THEME_LIGHT
        toolThemeRects.forEach { (id, rect) ->
            val t = KeyboardTheme.byName(id)
            drawCard(canvas, rect, t.keyboardBg, dp(7f))
            if (id == saved) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = dp(2f)
                paint.color = theme.accent
                canvas.drawRoundRect(rect, dp(7f), dp(7f), paint)
                paint.style = Paint.Style.FILL
            }
            val chipW = (rect.width() - dp(16f)) / 3f
            listOf(t.keyBg, t.keyFunctionBg, t.enterBg)
                .forEachIndexed { i, color ->
                    paint.color = color
                    canvas.drawRoundRect(
                        RectF(rect.left + dp(6f) + i * (chipW + dp(2f)),
                            rect.top + dp(7f),
                            rect.left + dp(6f) + i * (chipW + dp(2f)) + chipW,
                            rect.top + dp(21f)),
                        dp(4f), dp(4f), paint)
                }
            val name = KeyboardTheme.ALL.first { it.first == id }.second
                .substringBefore(" ")
            textPaint.color = t.text
            textPaint.textSize = sp(9.5f)
            canvas.drawText(name, rect.centerX(), rect.bottom - dp(6f),
                textPaint)
            if (id == saved) {
                drawCheckIcon(canvas,
                    RectF(rect.right - dp(20f), rect.top, rect.right,
                        rect.top + dp(20f)), theme.accent)
            }
        }
        // Height stepper + Settings, side by side.
        val bottomRect = RectF(dp(8f), toolSettingsRect.top,
            toolSettingsRect.left - dp(4f), toolSettingsRect.bottom)
        drawCard(canvas, bottomRect, theme.keyBg, dp(9f))
        drawHeightIcon(canvas,
            RectF(bottomRect.left + dp(2f), bottomRect.top,
                bottomRect.left + dp(34f), bottomRect.bottom), theme.text)
        textPaint.color = theme.text
        textPaint.textSize = sp(12.5f)
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("Height", bottomRect.left + dp(34f),
            bottomRect.centerY() + dp(4f), textPaint)
        textPaint.textAlign = Paint.Align.CENTER
        drawCard(canvas, toolHeightMinusRect, theme.keyFunctionBg, dp(8f))
        drawCard(canvas, toolHeightPlusRect, theme.keyFunctionBg, dp(8f))
        textPaint.color = theme.text
        textPaint.textSize = sp(18f)
        val btnTy = toolHeightMinusRect.centerY() -
            (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText("−", toolHeightMinusRect.centerX(), btnTy, textPaint)
        canvas.drawText("+", toolHeightPlusRect.centerX(), btnTy, textPaint)
        textPaint.textSize = sp(13f)
        textPaint.isFakeBoldText = true
        canvas.drawText("${Prefs.heightPercent(context)}%",
            (toolHeightMinusRect.right + toolHeightPlusRect.left) / 2f,
            btnTy, textPaint)
        textPaint.isFakeBoldText = false
        drawCard(canvas, toolSettingsRect, theme.keyBg, dp(9f))
        drawGearIcon(canvas,
            RectF(toolSettingsRect.left + dp(6f), toolSettingsRect.top,
                toolSettingsRect.left + dp(44f), toolSettingsRect.bottom),
            theme.text)
        textPaint.color = theme.text
        textPaint.textSize = sp(14f)
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(
            if (UpdateChecker.updateAvailable(context))
                "Update available" else "Settings",
            toolSettingsRect.left + dp(46f),
            toolSettingsRect.centerY() + dp(5f), textPaint)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = theme.textSecondary
        textPaint.textSize = sp(16f)
        canvas.drawText("›", toolSettingsRect.right - dp(16f),
            toolSettingsRect.centerY() + dp(5f), textPaint)
    }

    private fun drawPanel(canvas: Canvas) {
        val stripH = translateRowHeight() + stripHeight()
        val headerH = dp(48f)
        val gap = dp(4f)
        // Header: panel title left, Clear (clipboard only) + Close right.
        textPaint.color = theme.text
        textPaint.textSize = sp(16f)
        textPaint.isFakeBoldText = true
        textPaint.textAlign = Paint.Align.LEFT
        val headerTy = stripH + headerH / 2f -
            (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(
            when (panel) {
                Panel.CLIPBOARD -> "Clipboard"
                Panel.TOOLS -> "Tools"
                else -> "Quick edit"
            },
            dp(16f), headerTy, textPaint
        )
        textPaint.isFakeBoldText = false
        textPaint.textAlign = Paint.Align.CENTER
        if (panel == Panel.CLIPBOARD) {
            textPaint.color = theme.accent
            textPaint.textSize = sp(14f)
            canvas.drawText(
                if (System.currentTimeMillis() < clearArmedUntil) "Sure?" else "Clear",
                panelClearRect.centerX(), headerTy, textPaint)
        }
        drawCloseIcon(canvas, panelCloseRect, theme.textSecondary)

        if (panel == Panel.TOOLS) {
            drawToolsPanel(canvas, stripH, headerH)
        } else if (panel == Panel.CLIPBOARD) {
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
                drawCard(canvas, row.rect, theme.keyBg, dp(9f))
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
                textPaint.textSize = sp(13f)
                canvas.drawText(
                    if (row.item.pinned) "Pinned" else "Pin",
                    row.pinRect.centerX(), itemTy, textPaint
                )
                drawCloseIcon(canvas, row.deleteRect, theme.textSecondary)
            }
            canvas.restore()
        } else {
            for ((_, label, rect) in quickButtons) {
                drawCard(canvas, rect, theme.keyBg, dp(9f))
                textPaint.color = theme.text
                textPaint.textSize = if (label.length <= 2) sp(19f) else sp(13.5f)
                val cy = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(label, rect.centerX(), cy, textPaint)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // Emoji panel needs no key layout; skipping it keeps scroll
        // frames cheap (v0.7.5 scroll smoothness).
        if (mode != LayoutMode.EMOJI) layoutKeys()
        drawBackground(canvas)
        if (mode == LayoutMode.EMOJI) {
            drawEmojiPanel(canvas)
            drawPressedOverlay(canvas)
            return
        }
        drawTranslateRow(canvas)
        drawStrip(canvas)
        drawExtraKeys(canvas)
        drawPressedOverlay(canvas)

        if (panel != Panel.NONE) {
            drawPanel(canvas)
            drawPressedOverlay(canvas)
            return
        }

        for (pk in placed) {
            val key = pk.key
            // Owner v0.7.0: squarer keys, slight rounding only
            // (14dp -> 6dp; panels/popups reduced proportionally).
            val radius = dp(6f)
            val isFunction = key.type != KeyType.CHAR && key.type != KeyType.SPACE &&
                key.type != KeyType.COMMA && key.type != KeyType.PERIOD
            val bg = when {
                key.type == KeyType.ENTER ->
                    if (pressed === pk) theme.keyPressedBg else theme.enterBg
                key.type == KeyType.SHIFT && shiftState == ShiftState.CAPS_LOCK ->
                    theme.enterBg
                pressed === pk -> theme.keyPressedBg
                key.type == KeyType.SHIFT && shiftState == ShiftState.ONE_SHOT ->
                    theme.keyPressedBg
                isFunction -> theme.keyFunctionBg
                else -> theme.keyBg
            }
            drawCard(canvas, pk.rect, bg, radius)

            when (key.type) {
                KeyType.SHIFT -> {
                    val color = when (shiftState) {
                        ShiftState.CAPS_LOCK -> Color.WHITE
                        ShiftState.ONE_SHOT -> theme.accent
                        ShiftState.OFF -> theme.text
                    }
                    drawShiftIcon(canvas, pk.rect, color,
                        shiftState == ShiftState.CAPS_LOCK)
                    if (shiftState == ShiftState.CAPS_LOCK) {
                        // Owner v0.7.0: green LED dot in the shift
                        // key's top corner, caps lock only (one-shot
                        // keeps its accent look, no dot; off = no
                        // dot). White ring keeps it visible on the
                        // green enter-coloured caps key of green
                        // themes (Mint/Green/Neon).
                        val dotCx = pk.rect.right - dp(9f)
                        val dotCy = pk.rect.top + dp(9f)
                        paint.color = Color.WHITE
                        canvas.drawCircle(dotCx, dotCy, dp(4.6f), paint)
                        paint.color = Color.parseColor("#16A34A")
                        canvas.drawCircle(dotCx, dotCy, dp(3.4f), paint)
                        paint.color = Color.WHITE
                        val barW = dp(14f)
                        canvas.drawRoundRect(
                            RectF(pk.rect.centerX() - barW / 2f, pk.rect.bottom - dp(9f),
                                pk.rect.centerX() + barW / 2f, pk.rect.bottom - dp(6f)),
                            dp(1.5f), dp(1.5f), paint
                        )
                    }
                }
                KeyType.BACKSPACE -> drawBackspaceIcon(canvas, pk.rect, theme.text)
                KeyType.EMOJI_TOGGLE -> drawEmojiIcon(canvas, pk.rect, theme.text)
                KeyType.ENTER -> {
                    if (enterActionLabel.isNotEmpty()) {
                        // Editor action (Search/Send/...) named on the key
                        // instead of a generic arrow.
                        textPaint.color = Color.WHITE
                        textPaint.isFakeBoldText = true
                        var enterSp = 15f
                        textPaint.textSize = sp(enterSp)
                        while (enterSp > 11f &&
                            textPaint.measureText(enterActionLabel) > pk.rect.width() - dp(10f)) {
                            enterSp -= 1f
                            textPaint.textSize = sp(enterSp)
                        }
                        val ety = pk.rect.centerY() -
                            (textPaint.descent() + textPaint.ascent()) / 2f
                        canvas.drawText(enterActionLabel, pk.rect.centerX(), ety, textPaint)
                        textPaint.isFakeBoldText = false
                    } else {
                    // White return arrow on the blue enter key.
                    val cx = pk.rect.centerX()
                    val cy = pk.rect.centerY()
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = dp(2f)
                    paint.strokeCap = Paint.Cap.ROUND
                    paint.strokeJoin = Paint.Join.ROUND
                    paint.color = Color.WHITE
                    val path = Path().apply {
                        moveTo(cx + dp(9f), cy - dp(7.5f))
                        lineTo(cx + dp(9f), cy + dp(4f))
                        lineTo(cx - dp(8f), cy + dp(4f))
                    }
                    canvas.drawPath(path, paint)
                    val head = Path().apply {
                        moveTo(cx - dp(2f), cy - dp(2f))
                        lineTo(cx - dp(9f), cy + dp(4f))
                        lineTo(cx - dp(2f), cy + dp(10f))
                    }
                    canvas.drawPath(head, paint)
                    paint.style = Paint.Style.FILL
                    }
                }
                KeyType.SPACE -> {
                    // Owner v0.7.0: no keyboard glyph on the spacebar —
                    // layout name only, centred, faded (theme text at
                    // 55% alpha) so it reads as a quiet label, not a
                    // key legend. Cursor mode keeps full accent.
                    val label = if (cursorMode) "◀ cursor ▶" else layoutName()
                    textPaint.color =
                        if (cursorMode) theme.accent else theme.text
                    textPaint.alpha = if (cursorMode) 255 else 140
                    textPaint.textSize = sp(15f)
                    val ty = pk.rect.centerY() -
                        (textPaint.descent() + textPaint.ascent()) / 2f
                    canvas.drawText(label, pk.rect.centerX(), ty, textPaint)
                    textPaint.alpha = 255
                }
                else -> {
                    val label = keyLabel(key)
                    if (label == "।" && (key.type == KeyType.PERIOD ||
                            key.type == KeyType.CHAR)
                    ) {
                        drawDari(canvas, pk.rect.centerX(), pk.rect.centerY(),
                            pk.rect.height() * 0.42f, theme.text)
                    } else {
                        textPaint.color = theme.text
                        // Pad glyphs much larger and bold (v0.6.4:
                        // Bangla digits were thin/small, ৪ read as 8).
                        val inPad = mode == LayoutMode.NUMBER_PAD
                        textPaint.textSize = when {
                            inPad && key.type == KeyType.CHAR -> sp(30f)
                            key.type == KeyType.SYMBOL_TOGGLE ||
                                key.type == KeyType.SYMBOL_PAGE -> sp(17f)
                            key.type == KeyType.EMOJI_TOGGLE -> sp(21f)
                            else -> sp(22f)
                        }
                        textPaint.isFakeBoldText = inPad ||
                            key.type == KeyType.SYMBOL_TOGGLE ||
                            key.type == KeyType.SYMBOL_PAGE
                        if (key.type == KeyType.SYMBOL_TOGGLE ||
                            key.type == KeyType.SYMBOL_PAGE) {
                            var labelSp = 17f
                            while (labelSp > 11f &&
                                textPaint.measureText(displayLabel(label)) >
                                pk.rect.width() - dp(6f)) {
                                labelSp -= 1f
                                textPaint.textSize = sp(labelSp)
                            }
                        }
                        val labelY = pk.rect.centerY() -
                            (textPaint.descent() + textPaint.ascent()) / 2f
                        canvas.drawText(displayLabel(label), pk.rect.centerX(),
                            labelY, textPaint)
                        textPaint.isFakeBoldText = false
                    }
                }
            }

            // No corner hints on the pad (v0.6.4) — hint data stays
            // as the long-press popup default, just not drawn.
            if (key.hint.isNotEmpty() && !shiftOn &&
                mode != LayoutMode.NUMBER_PAD) {
                textPaint.color = theme.textSecondary
                textPaint.textSize = sp(11.5f)
                textPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText(displayLabel(key.hint), pk.rect.right - dp(6f),
                    pk.rect.top + dp(15f), textPaint)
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
            drawCard(canvas, rect, theme.keyBg, dp(8f))
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(1.5f)
            paint.color = theme.accent
            canvas.drawRoundRect(rect, dp(8f), dp(8f), paint)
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

        // Variant popup draws above keys and strip alike.
        drawVariantPopup(canvas)
    }

    private fun keyAt(x: Float, y: Float): PlacedKey? =
        placed.firstOrNull { it.rect.contains(x, y) }

    /** Vibration only (variant popup open / highlight change). */
    private fun vibrate() {
        val p = prefs()
        if (!p.getBoolean(Prefs.KEY_VIBRATION_ON, true)) return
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

    private fun keyFeedback() {
        val p = prefs()
        vibrate()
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
        // Sticky CTRL/ALT (v0.7.1): the next character key becomes a
        // modified key event (Ctrl+C, Alt+letter...) instead of
        // typing, then the modifier releases. Shift state rides
        // along as meta; caps lock stays, one-shot is consumed.
        if ((ctrlArmed || altArmed) &&
            (key.type == KeyType.CHAR || key.type == KeyType.COMMA ||
                key.type == KeyType.PERIOD || key.type == KeyType.SPACE ||
                key.type == KeyType.ENTER ||
                key.type == KeyType.BACKSPACE)) {
            var out = when (key.type) {
                KeyType.COMMA -> ","
                KeyType.PERIOD -> key.label
                KeyType.SPACE -> " "
                KeyType.ENTER -> "\n"
                KeyType.BACKSPACE -> "\b"
                else -> key.output
            }
            if (shiftOn && key.shiftOutput.isNotEmpty()) {
                out = key.shiftOutput
            } else if (out.length == 1 && out[0].isLetter() &&
                out[0].code < 128 && shiftOn) {
                out = out.uppercase()
            }
            val ctrl = ctrlArmed; val alt = altArmed
            ctrlArmed = false; altArmed = false
            l.onModifiedKey(out, ctrl, alt, shiftOn)
            if (shiftState == ShiftState.ONE_SHOT) {
                shiftState = ShiftState.OFF
            }
            invalidate()
            return
        }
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
                setMode(when (mode) {
                    LayoutMode.NUMBER_PAD -> padReturnMode
                    LayoutMode.SYMBOLS, LayoutMode.SYMBOLS2 -> previousMode
                    else -> LayoutMode.SYMBOLS
                })
            KeyType.SYMBOL_PAGE ->
                setMode(if (mode == LayoutMode.SYMBOLS2) LayoutMode.SYMBOLS
                    else LayoutMode.SYMBOLS2)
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
     * x/c: with a selection act on that selection only ("Cut"); with no
     * selection select all text first ("Cut all") — owner instruction.
     * v: always plain paste at the cursor ("Paste"), replacing only the
     * current selection if any — never select-all (owner fix, v0.7.4:
     * previous text was being wiped by paste).
     */
    private fun longPressEditAction(key: Key): Pair<EditAction, String>? {
        if (mode != LayoutMode.PHONETIC && mode != LayoutMode.ENGLISH) return null
        if (key.type != KeyType.CHAR) return null
        val all = if (hasSelection) "" else " all"
        return when (key.label) {
            "x" -> EditAction.CUT_ALL to "Cut$all"
            "c" -> EditAction.COPY_ALL to "Copy$all"
            "v" -> EditAction.PASTE to "Paste"
            else -> null
        }
    }

    /** Strip target at a point: its rect and a long-press tooltip label. */
    private fun stripTarget(x: Float, y: Float): Pair<RectF, String>? = when {
        undoVisible && suggestionRect.contains(x, y) ->
            suggestionRect to "Undo translation"
        translatePickRect.contains(x, y) -> translatePickRect to "Translate"
        micRect.contains(x, y) -> micRect to "Voice typing"
        candidateRects.any { it.second.contains(x, y) } ->
            candidateRects.first { it.second.contains(x, y) }.second to ""
        gearRect.contains(x, y) -> gearRect to "Tools"
        else -> null
    }

    private fun stripTap(x: Float, y: Float) {
        val l = listener ?: return
        when {
            undoVisible && suggestionRect.contains(x, y) ->
                l.onUndoTranslate()
            translatePickRect.contains(x, y) -> l.onTranslateButton()
            micRect.contains(x, y) -> l.onVoice()
            candidateRects.any { it.second.contains(x, y) } ->
                l.onCandidateTap(
                    candidateRects.first { it.second.contains(x, y) }.first)
            gearRect.contains(x, y) ->
                if (panel == Panel.TOOLS) closePanel()
                else showPanel(Panel.TOOLS)
        }
    }

    /** Height stepper in the tools panel; panel stays open. */
    private fun adjustHeight(delta: Int) {
        val next = (Prefs.heightPercent(context) + delta).coerceIn(85, 120)
        prefs().edit().putInt(Prefs.KEY_HEIGHT_PERCENT, next).apply()
        keyFeedback()
        requestLayout()
        invalidate()
    }

    private fun panelTap(x: Float, y: Float) {
        val l = listener ?: return
        when {
            panelCloseRect.contains(x, y) -> closePanel()
            panel == Panel.TOOLS && toolPadRect.contains(x, y) -> {
                closePanel()
                l.onOpenNumberPad()
            }
            panel == Panel.TOOLS && toolTranslateRect.contains(x, y) -> {
                closePanel()
                l.onTranslateToggle()
            }
            panel == Panel.TOOLS && toolClipRect.contains(x, y) -> {
                closePanel()
                l.onRequestClipboard()
            }
            panel == Panel.TOOLS && toolEditRect.contains(x, y) ->
                showPanel(Panel.QUICK_EDIT)
            panel == Panel.TOOLS &&
                toolLayoutRects.any { it.second.contains(x, y) } -> {
                val m = toolLayoutRects.first { it.second.contains(x, y) }.first
                closePanel()
                l.onLayoutPick(m)
            }
            panel == Panel.TOOLS &&
                toolThemeRects.any { it.second.contains(x, y) } -> {
                val id = toolThemeRects.first { it.second.contains(x, y) }.first
                prefs().edit().putString(Prefs.KEY_THEME, id).apply()
                theme = KeyboardTheme.byName(id)
                keyFeedback()
                closePanel()
            }
            panel == Panel.TOOLS && toolHeightMinusRect.contains(x, y) ->
                adjustHeight(-5)
            panel == Panel.TOOLS && toolHeightPlusRect.contains(x, y) ->
                adjustHeight(5)
            panel == Panel.TOOLS && toolSettingsRect.contains(x, y) -> {
                closePanel()
                l.onOpenSettings()
            }
            panel == Panel.CLIPBOARD && panelClearRect.contains(x, y) -> {
                if (System.currentTimeMillis() < clearArmedUntil) {
                    clearArmedUntil = 0L
                    l.onClipboardClear()
                } else {
                    // First tap only arms it; label becomes "Sure?".
                    clearArmedUntil = System.currentTimeMillis() + 3000
                    keyFeedback()
                    invalidate()
                }
            }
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
                if (translateRowRect.contains(event.x, event.y)) {
                    pressed = null
                    downTranslateTarget = when {
                        translateChipRect.contains(event.x, event.y) -> "chip"
                        translateInsertRect.contains(event.x, event.y) -> "insert"
                        translateCopyRect.contains(event.x, event.y) -> "copy"
                        translateCloseRect.contains(event.x, event.y) -> "close"
                        translatePreviewRect.contains(event.x, event.y) -> "preview"
                        else -> ""
                    }
                    pressedRect = when (downTranslateTarget) {
                        "chip" -> translateChipRect
                        "insert" -> translateInsertRect
                        "copy" -> translateCopyRect
                        "close" -> translateCloseRect
                        "preview" -> translatePreviewRect
                        else -> null
                    }
                    invalidate()
                    return true
                }
                if (stripRect.contains(event.x, event.y)) {
                    pressed = null
                    stripLongPressFired = false
                    val target = stripTarget(event.x, event.y)
                    pressedRect = target?.first
                    if (target != null && target.second.isNotEmpty()) {
                        val label = target.second
                        val runnable = Runnable {
                            stripLongPressFired = true
                            tooltipText = label
                            keyFeedback()
                            invalidate()
                            handler.postDelayed({
                                tooltipText = ""
                                invalidate()
                            }, 1600)
                        }
                        tooltipRunnable = runnable
                        handler.postDelayed(runnable, 500)
                    }
                    invalidate()
                    return true
                }
                if (panel != Panel.NONE) {
                    pressed = null
                    pressedRect = RectF(event.x - dp(24f), event.y - dp(24f),
                        event.x + dp(24f), event.y + dp(24f))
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
                // Extra-keys rows / collapsed handle (v0.7.1).
                if (extraKeysVisible()) {
                    val extra = extraKeyAt(event.x, event.y)
                    val onHandle = extraKeysCollapsed() &&
                        extraHandleRect.contains(event.x, event.y)
                    if (extra != null || onHandle) {
                        pressed = null
                        pressedExtra = extra
                        pressedRect = extra?.rect ?: extraHandleRect
                        keyFeedback()
                        if (extra != null && extra.key in listOf(
                                ExtraKey.UP, ExtraKey.DOWN,
                                ExtraKey.LEFT, ExtraKey.RIGHT)) {
                            // Arrow long-press repeat, like backspace.
                            val longPressMs = prefs()
                                .getInt(Prefs.KEY_LONG_PRESS_MS, 300).toLong()
                            val runnable = object : Runnable {
                                override fun run() {
                                    longPressFired = true
                                    fireExtraKey(extra.key)
                                    handler.postDelayed(this, 60)
                                }
                            }
                            repeatRunnable = runnable
                            handler.postDelayed(runnable, longPressMs)
                        }
                        invalidate()
                        return true
                    }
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
                                    // Long-press the 123 key opens the
                                    // dedicated number pad (tap still
                                    // opens the symbol layer).
                                    pk.key.type == KeyType.SYMBOL_TOGGLE &&
                                        pk.key.label == "123" -> {
                                        longPressFired = true
                                        popup = null
                                        keyFeedback()
                                        listener?.onOpenNumberPad()
                                        invalidate()
                                    }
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
                                    else -> {
                                        // v0.6.2: open the variant popup
                                        // instead of inserting the corner
                                        // symbol at once. Default highlight
                                        // is that same symbol; nothing is
                                        // inserted until release.
                                        val variants = KeyVariants.forKey(
                                            pk.key, mode, shiftOn)
                                        if (variants.isNotEmpty()) {
                                            longPressFired = true
                                            openVariantPopup(pk, variants)
                                        }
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
                if (variantPopup != null) {
                    updateVariantHighlight(event.x, event.y)
                    return true
                }
                if (((pressed != null && pressed!!.key.type != KeyType.SPACE) ||
                        pressedExtra != null) &&
                    (abs(event.x - downX) > dp(28f) || abs(event.y - downY) > dp(28f))
                ) {
                    // Finger slid off the key: stop repeat/long-press so
                    // backspace or a hint does not keep firing unseen.
                    repeatRunnable?.let { handler.removeCallbacks(it) }
                    repeatRunnable = null
                }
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
                tooltipRunnable?.let { handler.removeCallbacks(it) }
                tooltipRunnable = null
                pressedRect = null
                hidePopupDelayed()
                // Variant popup: release commits the highlighted variant
                // (nearest cell if the finger slid outside). onChar in
                // the service finishes any composing word first, and an
                // accented Latin variant commits as a Latin character,
                // never as phonetic input.
                variantPopup?.let { vp ->
                    variantPopup = null
                    pressed = null
                    cursorMode = false
                    invalidate()
                    listener?.onChar(vp.variants[vp.selected])
                    return true
                }
                // Extra key tap (arrow repeat already fired while held).
                val extra = pressedExtra
                pressedExtra = null
                if (extra != null || (extraKeysCollapsed() &&
                        extraHandleRect.contains(downX, downY))) {
                    if (!longPressFired) {
                        val rect = extra?.rect ?: extraHandleRect
                        val slop = dp(8f)
                        if (event.x >= rect.left - slop &&
                            event.x <= rect.right + slop &&
                            event.y >= rect.top - slop &&
                            event.y <= rect.bottom + slop) {
                            fireExtraKey(extra?.key ?: ExtraKey.EXPAND)
                        }
                    }
                    invalidate()
                    return true
                }
                val pk = pressed
                pressed = null
                val wasCursorMode = cursorMode
                cursorMode = false
                invalidate()
                // UX audit: a tap only counts where the finger went
                // down — sliding from a key into the strip (or the
                // reverse) used to trigger the strip/panel by accident.
                if (translateRowRect.contains(downX, downY)) {
                    val target = downTranslateTarget
                    downTranslateTarget = ""
                    if (translateRowRect.contains(event.x, event.y)) {
                        keyFeedback()
                        when (target) {
                            "chip" -> listener?.onTranslateSwap()
                            "insert" -> listener?.onTranslateInsert()
                            "copy" -> listener?.onTranslateCopy()
                            "close" -> listener?.onTranslateToggle()
                            "preview" -> when (translateStatus) {
                                TranslateStatus.MISSING,
                                TranslateStatus.FAILED ->
                                    listener?.onTranslateDownload()
                                TranslateStatus.READY ->
                                    listener?.onTranslateInsert()
                                else -> {}
                            }
                        }
                    }
                    return true
                }
                if (stripRect.contains(downX, downY)) {
                    if (!stripLongPressFired && stripRect.contains(event.x, event.y)) {
                        stripTap(event.x, event.y)
                    }
                    stripLongPressFired = false
                    return true
                }
                if (panel != Panel.NONE) {
                    if (!panelMoved && !longPressFired &&
                        !stripRect.contains(downX, downY)
                    ) panelTap(event.x, event.y)
                    return true
                }
                if (pk != null && !longPressFired && !wasCursorMode) {
                    if (pk.key.type == KeyType.SPACE && abs(event.x - downX) > dp(48f)) {
                        listener?.onSpaceSwipe()
                    } else {
                        // Release must land on (or just beside) the key
                        // that was pressed; sliding away cancels it.
                        val slop = dp(8f)
                        val r = pk.rect
                        if (event.x >= r.left - slop && event.x <= r.right + slop &&
                            event.y >= r.top - slop && event.y <= r.bottom + slop
                        ) {
                            fireKey(pk.key)
                        }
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
                tooltipRunnable?.let { handler.removeCallbacks(it) }
                tooltipRunnable = null
                pressedRect = null
                popup = null
                popupLabel = null
                variantPopup = null
                pressed = null
                pressedExtra = null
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
        tooltipRunnable?.let { handler.removeCallbacks(it) }
        emojiLongPressRunnable?.let { handler.removeCallbacks(it) }
        variantPopup = null
        super.onDetachedFromWindow()
    }
}
