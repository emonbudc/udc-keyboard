package xyz.repdoc.udckeyboard

import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import net.hasnath.ridmikparser.RidmikParser

/**
 * UDC Keyboard IME: phonetic (অভ্র) via Ridmik Parser (BSD-3-Clause),
 * Jatiyo, Probhat and English layouts, spacebar swipe switches layout,
 * suggestion strip, symbol layer, simple emoji panel.
 *
 * Suggestions (phase 3): parser conversion first (or the typed Roman
 * first when "Show typed word" is on), then learned words matching the
 * typed Roman prefix, then the bundled Bangla dictionary (CC BY 4.0, see Credits)
 * and own common-word list matching the converted
 * Bangla prefix. Next-word/bigram prediction is not in this phase.
 */
class KeyboardService : InputMethodService(), KeyboardListener {

    private val parser = RidmikParser()
    private val learnedDb by lazy { LearnedWordsDb(this) }
    private var keyboardView: KeyboardView? = null
    private val composing = StringBuilder()

    override fun onCreateInputView(): View {
        DictionaryWords.load(this)
        val view = KeyboardView(this)
        view.listener = this
        keyboardView = view
        applyTheme(view)
        return view
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        composing.clear()
        keyboardView?.let {
            applyTheme(it)
            it.candidates = emptyList()
            val enabled = Prefs.enabledLayouts(this)
            if (it.baseMode() !in enabled) it.setMode(enabled.first())
        }
    }

    override fun onFinishInput() {
        commitComposing()
        super.onFinishInput()
    }

    private fun applyTheme(view: KeyboardView) {
        val dark = Prefs.prefs(this).getBoolean(Prefs.KEY_DARK_THEME, false)
        view.theme = if (dark) KeyboardTheme.DARK_NAVY else KeyboardTheme.LIGHT
    }

    private fun isPhonetic(): Boolean = keyboardView?.mode == LayoutMode.PHONETIC

    private fun candidate(): String =
        if (composing.isEmpty()) "" else parser.toBangla(composing.toString())

    private fun refreshCandidates() {
        val view = keyboardView ?: return
        if (composing.isEmpty() || !isPhonetic()) {
            view.candidates = emptyList()
            return
        }
        val roman = composing.toString()
        val converted = candidate()
        val showTyped = Prefs.prefs(this).getBoolean(Prefs.KEY_SHOW_TYPED, false)
        val list = mutableListOf<String>()
        if (showTyped) list.add(roman)
        list.add(converted)
        list.addAll(learnedDb.matchesForPrefix(roman))
        list.addAll(DictionaryWords.matchesForPrefix(converted))
        list.addAll(CommonWords.matchesForPrefix(converted))
        view.candidates = list.distinct().take(5)
    }

    private fun updateComposing() {
        val ic = currentInputConnection ?: return
        val cand = candidate()
        if (cand.isEmpty()) {
            ic.finishComposingText()
        } else {
            ic.setComposingText(cand, 1)
        }
        refreshCandidates()
    }

    private fun commitComposing() {
        if (composing.isEmpty()) return
        val cand = candidate()
        learnedDb.record(composing.toString(), cand)
        composing.clear()
        keyboardView?.candidates = emptyList()
        val ic = currentInputConnection ?: return
        ic.commitText(cand, 1)
    }

    // Automatic vowel forming (as in m17n bn-national-jatiya): a vowel
    // sign typed where no consonant precedes becomes the independent
    // vowel. Applies to Jatiyo and Probhat kar keys.
    private val karToIndependent = mapOf(
        "া" to "আ", "ি" to "ই", "ী" to "ঈ", "ু" to "উ", "ূ" to "ঊ",
        "ৃ" to "ঋ", "ে" to "এ", "ৈ" to "ঐ", "ো" to "ও", "ৌ" to "ঔ"
    )

    private fun fixedLayoutOutput(text: String): String {
        val independent = karToIndependent[text] ?: return text
        val ic = currentInputConnection ?: return independent
        val before = ic.getTextBeforeCursor(1, 0)
        val prev = before?.lastOrNull() ?: return independent
        val code = prev.code
        val afterConsonant = code in 0x0995..0x09B9 || code == 0x09DC ||
            code == 0x09DD || code == 0x09DF || code == 0x09CE ||
            code in 0x09BE..0x09CC || code == 0x09CD
        return if (afterConsonant) text else independent
    }

    override fun onChar(text: String) {
        val ic = currentInputConnection ?: return
        val singleLetter = text.length == 1 && text[0].isLetter() && text[0].code < 128
        if (isPhonetic() && singleLetter) {
            composing.append(text)
            updateComposing()
        } else {
            commitComposing()
            val base = keyboardView?.baseMode()
            val out = if (base == LayoutMode.JATIYO || base == LayoutMode.PROBHAT) {
                fixedLayoutOutput(text)
            } else text
            ic.commitText(out, 1)
        }
    }

    override fun onBackspace() {
        val ic = currentInputConnection ?: return
        if (composing.isNotEmpty()) {
            composing.deleteCharAt(composing.length - 1)
            updateComposing()
        } else {
            val before = ic.getTextBeforeCursor(1, 0)
            if (!before.isNullOrEmpty()) {
                ic.deleteSurroundingText(1, 0)
            } else {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            }
        }
    }

    override fun onSpace() {
        val ic = currentInputConnection ?: return
        if (composing.isNotEmpty()) {
            // Space always commits the parser conversion, even when
            // "Show typed word" puts the Roman first in the strip.
            val cand = candidate()
            learnedDb.record(composing.toString(), cand)
            composing.clear()
            keyboardView?.candidates = emptyList()
            ic.commitText("$cand ", 1)
        } else {
            ic.commitText(" ", 1)
        }
    }

    override fun onCandidateTap(text: String) {
        val ic = currentInputConnection ?: return
        if (composing.isEmpty()) return
        val roman = composing.toString()
        // Only Bangla choices are learned; tapping the typed Roman word
        // commits it as-is and teaches nothing.
        if (text != roman) learnedDb.record(roman, text)
        composing.clear()
        keyboardView?.candidates = emptyList()
        ic.commitText("$text ", 1)
    }

    override fun onCursorMove(steps: Int) {
        val ic = currentInputConnection ?: return
        if (composing.isNotEmpty()) commitComposing()
        val code = if (steps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        repeat(kotlin.math.abs(steps)) {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }
    }

    override fun onOpenSettings() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
    }

    override fun onSpaceSwipe() {
        commitComposing()
        val view = keyboardView ?: return
        val enabled = Prefs.enabledLayouts(this)
        if (enabled.size < 2) return
        val idx = enabled.indexOf(view.baseMode())
        view.setMode(enabled[(idx + 1) % enabled.size])
        view.candidates = emptyList()
    }

    override fun onEnter() {
        commitComposing()
        val ic = currentInputConnection ?: return
        val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: 0
        val noEnterAction = (currentInputEditorInfo?.imeOptions ?: 0) and
            EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED &&
            !noEnterAction
        ) {
            ic.performEditorAction(action)
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
    }

    /**
     * "Emoji for physical keyboard": pressing the physical Alt key toggles
     * the emoji panel. Only reachable with a hardware keyboard attached.
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val emojiPhysical = Prefs.prefs(this)
            .getBoolean(Prefs.KEY_EMOJI_PHYSICAL, true)
        if (emojiPhysical &&
            (keyCode == KeyEvent.KEYCODE_ALT_LEFT || keyCode == KeyEvent.KEYCODE_ALT_RIGHT)
        ) {
            keyboardView?.toggleEmojiPanel()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
