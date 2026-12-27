package xyz.repdoc.udckeyboard

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import net.hasnath.ridmikparser.RidmikParser

/**
 * UDC Keyboard IME: phonetic (অভ্র) via Ridmik Parser (BSD-3-Clause),
 * Jatiyo, Probhat and English layouts, spacebar swipe switches layout,
 * suggestion strip, symbol layer, simple emoji panel.
 *
 * Suggestions: while composing, parser conversion first (or the typed
 * Roman first when "Show typed word" is on), then learned words, then
 * the bundled Bangla dictionary (CC BY 4.0, see Credits) and own
 * common-word list. After a word is committed with space in phonetic
 * mode, the strip shows next-word candidates: user-learned bigrams
 * first, then bundled bigram data (same CC BY 4.0 source). Tapping a
 * next-word candidate commits it plus a space and learns the pair.
 *
 * Clipboard (phase 4): recent copied texts are stored locally only.
 * Android restricts clipboard access for background apps, so capture
 * happens while this IME's window is visible: on the primary-clip
 * changed callback, when the input view starts/shows, and when the
 * clipboard panel is opened. Copies made while another keyboard or no
 * keyboard is active may therefore be missed until the next time this
 * keyboard opens — that is an Android limit, documented honestly.
 * Text from password fields is never stored.
 *
 * Long-press x/c/v = Cut/Copy/Paste and the quick-edit panel act via
 * InputConnection. Any composing phonetic word is committed first, so
 * the action applies to real text. Long-press x/c/v with a selection
 * acts on that selection only; with no selection it selects all text
 * first (Cut all / Copy all / Paste all — owner instruction, v0.4.2,
 * superseding v0.4.0 where cut/copy with no selection did nothing).
 * The quick-edit panel's Cut/Copy/Paste keep acting on the selection
 * as-is.
 */
class KeyboardService : InputMethodService(), KeyboardListener {

    private val parser = RidmikParser()
    private val learnedDb by lazy { LearnedWordsDb(this) }
    private var keyboardView: KeyboardView? = null
    private val composing = StringBuilder()

    /** Last word committed in phonetic mode; drives next-word candidates. */
    private var lastWord: String = ""

    /**
     * UX audit: password fields get no composing/suggestions/voice/
     * clipboard panel (typing goes straight in, English first), and
     * number/phone/date fields open on the symbol layer.
     */
    private var sensitiveField: Boolean = false

    // ---- real-time translate (v0.7.0) -----------------------------------
    // ML Kit on-device, Bangla <-> English. Preview updates debounced
    // ~300ms after the text before the cursor changes; Insert/Copy are
    // explicit taps only, never automatic. Password fields: mode shows
    // "off" and no field text is read at all.
    private val translateEngine = TranslateEngine()
    private var translateEnabled = false
    private var translateBnToEn = true
    private var translatePackReady: Boolean? = null // null = not checked
    private var translateSeq = 0
    private var lastTranslatedSource = ""
    private var lastTranslation = ""
    private var translateRunnable: Runnable? = null

    private var clipboardManager: ClipboardManager? = null
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        captureClipboard()
    }

    override fun onCreate() {
        super.onCreate()
        Prefs.migrateLayoutDefaults(this)
        clipboardManager =
            getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboardManager?.addPrimaryClipChangedListener(clipListener)
    }

    override fun onDestroy() {
        clipboardManager?.removePrimaryClipChangedListener(clipListener)
        speechRecognizer?.destroy()
        speechRecognizer = null
        translateEngine.close()
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        DictionaryWords.load(this)
        BigramWords.load(this)
        val view = KeyboardView(this)
        view.listener = this
        keyboardView = view
        applyTheme(view)
        return view
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (composing.isNotEmpty()) {
            // Drop the editor's composing span too; clearing only our
            // buffer would leave a stale region the next
            // setComposingText jumps back to (cursor bug, v0.6.6).
            currentInputConnection?.finishComposingText()
            composing.clear()
        }
        lastWord = ""
        sensitiveField = isPasswordField(info)
        keyboardView?.let {
            applyTheme(it)
            it.closePanel()
            it.candidates = emptyList()
            // Password fields: suggestion bar shows no words.
            it.suggestionsEnabled = !sensitiveField
            it.voiceListening = false
            it.voiceText = ""
            it.refreshFromSettings()
            val enabled = Prefs.enabledLayouts(this)
            it.enterActionLabel = enterActionLabel(info)
            val inputClass = (info?.inputType ?: 0) and InputType.TYPE_MASK_CLASS
            when {
                sensitiveField -> it.setMode(
                    if (LayoutMode.ENGLISH in enabled) LayoutMode.ENGLISH
                    else enabled.first()
                )
                inputClass == InputType.TYPE_CLASS_NUMBER -> {
                    // Pure number fields open the dedicated number pad
                    // directly, Latin digits first (amount/calculator
                    // fields accept those; ১২৩ key switches script).
                    // Phone/date fields keep the symbol layer — they
                    // need + * # and separators the pad does not carry.
                    if (it.baseMode() !in enabled) it.setMode(enabled.first())
                    it.openNumberPad(banglaDigits = false)
                }
                inputClass == InputType.TYPE_CLASS_PHONE ||
                    inputClass == InputType.TYPE_CLASS_DATETIME -> {
                    if (it.baseMode() !in enabled) it.setMode(enabled.first())
                    it.setMode(LayoutMode.SYMBOLS)
                }
                it.baseMode() !in enabled -> it.setMode(enabled.first())
                it.mode == LayoutMode.SYMBOLS || it.mode == LayoutMode.SYMBOLS2 ||
                    it.mode == LayoutMode.EMOJI ||
                    it.mode == LayoutMode.NUMBER_PAD ->
                    it.setMode(it.baseMode())
            }
            it.hasSelection = info != null &&
                info.initialSelStart >= 0 &&
                info.initialSelEnd > info.initialSelStart
            // Translate mode survives field changes; the pack may have
            // been deleted from settings meanwhile, so re-check, and
            // refresh the preview for the new field (password fields
            // show "off" and are never read).
            it.translateMode = translateEnabled
            it.translateBnToEn = translateBnToEn
            if (translateEnabled) {
                if (sensitiveField) {
                    it.translateStatus = TranslateStatus.PASSWORD
                    it.translatePreview = ""
                    it.translateHasResult = false
                } else {
                    translatePackReady = null
                    checkTranslatePack()
                }
            }
        }
        captureClipboard()
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int,
        newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int
    ) {
        super.onUpdateSelection(
            oldSelStart, oldSelEnd, newSelStart, newSelEnd,
            candidatesStart, candidatesEnd
        )
        keyboardView?.hasSelection = newSelEnd > newSelStart
        // Cursor-jump fix (owner v0.6.6): while a phonetic word is
        // composing, the editor holds a composing region at the old
        // cursor spot. If the user taps elsewhere in the text, our
        // buffer still held the word, so the next keypress called
        // setComposingText and the cursor snapped back to the old
        // region. Detect an external cursor move (selection no longer
        // exactly at the composing region's end) and abandon the
        // composing word in place: finish the span, clear the buffer,
        // never setSelection — the cursor stays where the user put it
        // and the next letter starts composing there.
        if (composing.isNotEmpty()) {
            val atComposingEnd = candidatesStart >= 0 &&
                newSelStart == candidatesEnd && newSelEnd == candidatesEnd
            val externalMove = when {
                candidatesStart >= 0 -> !atComposingEnd
                // Editor does not report the composing region: a range
                // selection, a move before the old cursor, or a jump
                // further than our own composing text could move it
                // can only be the user.
                newSelEnd > newSelStart -> true
                newSelEnd < oldSelStart -> true
                newSelStart > oldSelEnd + candidate().length -> true
                else -> false
            }
            if (externalMove) {
                composing.clear()
                lastWord = ""
                keyboardView?.candidates = emptyList()
                currentInputConnection?.finishComposingText()
            }
        }
        // Cursor moved: the text before it (translate source) changed.
        scheduleTranslate()
    }

    override fun onWindowShown() {
        super.onWindowShown()
        captureClipboard()
    }

    override fun onFinishInput() {
        stopVoice()
        commitComposing()
        super.onFinishInput()
    }

    private fun applyTheme(view: KeyboardView) {
        view.theme = Prefs.theme(this)
    }

    private fun isPhonetic(): Boolean =
        !sensitiveField && keyboardView?.mode == LayoutMode.PHONETIC

    /** Short label for the enter key from the editor action, if any. */
    private fun enterActionLabel(info: EditorInfo?): String {
        if (info == null) return ""
        val noEnter = info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        if (noEnter) return ""
        info.actionLabel?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() && it.length <= 12 }
            ?.let { return it }
        return when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEARCH -> "Search"
            EditorInfo.IME_ACTION_SEND -> "Send"
            EditorInfo.IME_ACTION_GO -> "Go"
            EditorInfo.IME_ACTION_NEXT -> "Next"
            EditorInfo.IME_ACTION_DONE -> "Done"
            else -> ""
        }
    }

    /**
     * Own roman->Bangla correction map for words the parser gets wrong
     * (owner-reported). Checked before the parser, so the composing
     * text, the first suggestion and the space-commit all use the
     * corrected form on an exact match. Add entries as reported.
     */
    private val romanOverrides = mapOf(
        "ingreji" to "ইংরেজি",
        "ingrejite" to "ইংরেজিতে"
    )

    private fun candidate(): String {
        if (composing.isEmpty()) return ""
        val roman = composing.toString()
        return romanOverrides[roman.lowercase()] ?: parser.toBangla(roman)
    }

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

    /** Next-word candidates after [word] (phonetic mode only). */
    private fun showNextWords(word: String) {
        val view = keyboardView ?: return
        if (!isPhonetic() || word.isBlank()) {
            view.candidates = emptyList()
            return
        }
        val list = mutableListOf<String>()
        list.addAll(learnedDb.userNextWords(word))
        list.addAll(BigramWords.nextWords(word))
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
        lastWord = ""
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
            lastWord = ""
            keyboardView?.candidates = emptyList()
            val base = keyboardView?.baseMode()
            val out = if (base == LayoutMode.JATIYO || base == LayoutMode.PROBHAT) {
                fixedLayoutOutput(text)
            } else text
            ic.commitText(out, 1)
        }
        scheduleTranslate()
    }

    override fun onBackspace() {
        val ic = currentInputConnection ?: return
        if (composing.isNotEmpty()) {
            composing.deleteCharAt(composing.length - 1)
            updateComposing()
        } else {
            // Deleting past the space ends the next-word context.
            lastWord = ""
            keyboardView?.candidates = emptyList()
            val before = ic.getTextBeforeCursor(32, 0)
            if (!before.isNullOrEmpty()) {
                ic.deleteSurroundingText(graphemeLengthBefore(before), 0)
            } else {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            }
        }
        scheduleTranslate()
    }

    /**
     * Length (UTF-16 units) of the last grapheme-ish cluster in [text]:
     * a whole emoji — surrogate pair, skin-tone modifier, variation
     * selector, ZWJ sequence, flag (regional-indicator pair) or keycap —
     * is deleted in one backspace instead of leaving half a surrogate.
     * Plain text (Bangla letters, kar signs) deletes one codepoint,
     * which for a kar sign is the sign alone, as before.
     */
    private fun graphemeLengthBefore(text: CharSequence): Int {
        var end = text.length
        var total = 0
        while (end > 0) {
            val cp = Character.codePointBefore(text, end)
            val len = Character.charCount(cp)
            total += len
            end -= len
            when {
                // Joiners/modifiers attach to the previous codepoint.
                cp == 0x200D || cp == 0xFE0F || cp == 0x20E3 ||
                    cp in 0x1F3FB..0x1F3FF ||
                    // Tag characters (England/Scotland/Wales flags).
                    cp in 0xE0020..0xE007F -> continue
                // Regional indicator: a flag is a pair.
                cp in 0x1F1E6..0x1F1FF -> {
                    if (end > 0) {
                        val prev = Character.codePointBefore(text, end)
                        if (prev in 0x1F1E6..0x1F1FF) {
                            total += Character.charCount(prev)
                        }
                    }
                    return total
                }
                else -> {
                    // ZWJ before this codepoint means the cluster continues.
                    if (end > 0 && Character.codePointBefore(text, end) == 0x200D) {
                        total += 1
                        end -= 1
                        continue
                    }
                    return total
                }
            }
        }
        return total.coerceAtLeast(1)
    }

    override fun onSpace() {
        val ic = currentInputConnection ?: return
        if (composing.isNotEmpty()) {
            // Space always commits the parser conversion, even when
            // "Show typed word" puts the Roman first in the strip.
            val cand = candidate()
            learnedDb.record(composing.toString(), cand)
            if (lastWord.isNotBlank()) learnedDb.recordBigram(lastWord, cand)
            composing.clear()
            ic.commitText("$cand ", 1)
            lastWord = cand
            showNextWords(cand)
        } else {
            ic.commitText(" ", 1)
            lastWord = ""
            keyboardView?.candidates = emptyList()
        }
        scheduleTranslate()
    }

    override fun onCandidateTap(text: String) {
        val ic = currentInputConnection ?: return
        if (composing.isEmpty()) {
            // Starter / next-word candidate tap: commit it plus a
            // space, learn the pair when there is a previous word,
            // then offer the following word.
            if (lastWord.isNotBlank()) learnedDb.recordBigram(lastWord, text)
            ic.commitText("$text ", 1)
            lastWord = text
            showNextWords(text)
            scheduleTranslate()
            return
        }
        val roman = composing.toString()
        // Only Bangla choices are learned; tapping the typed Roman word
        // commits it as-is and teaches nothing.
        if (text != roman) {
            learnedDb.record(roman, text)
            if (lastWord.isNotBlank()) learnedDb.recordBigram(lastWord, text)
        }
        composing.clear()
        ic.commitText("$text ", 1)
        lastWord = if (text != roman) text else ""
        if (lastWord.isNotBlank()) showNextWords(text)
        else keyboardView?.candidates = emptyList()
        scheduleTranslate()
    }

    override fun onCursorMove(steps: Int) {
        val ic = currentInputConnection ?: return
        if (composing.isNotEmpty()) commitComposing()
        lastWord = ""
        keyboardView?.candidates = emptyList()
        val code = if (steps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        repeat(kotlin.math.abs(steps)) {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }
    }

    /**
     * Dedicated number pad (v0.6.3): strip 123 icon or long-press on
     * the 123 key. Any composing word is committed first; pad input
     * then commits directly with no suggestions. Tapping the strip
     * icon while the pad is open closes it back to the layout it was
     * opened from. Allowed in password fields (digits only, Latin
     * script from the English base layout there).
     */
    override fun onOpenNumberPad() {
        val view = keyboardView ?: return
        if (view.mode == LayoutMode.NUMBER_PAD) {
            view.closeNumberPad()
            return
        }
        commitComposing()
        lastWord = ""
        view.candidates = emptyList()
        view.closePanel()
        view.openNumberPad()
    }

    override fun onOpenSettings() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
    }

    override fun onSpaceSwipe() {
        commitComposing()
        lastWord = ""
        val view = keyboardView ?: return
        val enabled = Prefs.enabledLayouts(this)
        if (enabled.size < 2) return
        val idx = enabled.indexOf(view.baseMode())
        val next = enabled[(idx + 1) % enabled.size]
        view.setMode(next)
        if (next != LayoutMode.ENGLISH) {
            Prefs.prefs(this).edit()
                .putString(Prefs.KEY_LAST_BANGLA_LAYOUT, next.name).apply()
        }
        view.candidates = emptyList()
    }

    override fun onLayoutPick(mode: LayoutMode) {
        // Gear-panel layout row (v0.6.6, replaces the অ|En pill).
        val view = keyboardView ?: return
        val enabled = Prefs.enabledLayouts(this)
        if (mode !in enabled) {
            // Gear panel can enable a layout (owner v0.6.6: Jatiyo /
            // Probhat default off, enable from settings or gear).
            val key = when (mode) {
                LayoutMode.PHONETIC -> Prefs.KEY_LAYOUT_AVRO
                LayoutMode.JATIYO -> Prefs.KEY_LAYOUT_JATIYO
                LayoutMode.PROBHAT -> Prefs.KEY_LAYOUT_PROBHAT
                else -> Prefs.KEY_LAYOUT_ENGLISH
            }
            Prefs.prefs(this).edit().putBoolean(key, true).apply()
        }
        commitComposing()
        lastWord = ""
        view.setMode(mode)
        view.candidates = emptyList()
        if (mode != LayoutMode.ENGLISH) {
            Prefs.prefs(this).edit()
                .putString(Prefs.KEY_LAST_BANGLA_LAYOUT, mode.name).apply()
        }
    }

    // ---- real-time translate (v0.7.0) -----------------------------------
    // Owner order: the small model — ML Kit on-device translation.
    // Gear panel Translate item toggles a preview block above the
    // strip; direction chip swaps Bangla->English / English->Bangla
    // (remembered; first use follows the current layout). Source is
    // the text before the cursor (capped at 1000 chars, so very long
    // fields translate/replace only the last 1000) plus the composing
    // word's current Bangla form. Insert replaces that source range
    // with the translation on explicit tap only.

    override fun onTranslateToggle() {
        val view = keyboardView ?: return
        translateEnabled = !translateEnabled
        view.translateMode = translateEnabled
        if (!translateEnabled) {
            translateSeq++
            translateRunnable?.let { mainHandler.removeCallbacks(it) }
            view.translatePreview = ""
            view.translateHasResult = false
            return
        }
        val prefs = Prefs.prefs(this)
        translateBnToEn = if (prefs.contains(Prefs.KEY_TRANSLATE_BN_TO_EN)) {
            prefs.getBoolean(Prefs.KEY_TRANSLATE_BN_TO_EN, true)
        } else {
            view.baseMode() != LayoutMode.ENGLISH
        }
        view.translateBnToEn = translateBnToEn
        if (sensitiveField) {
            view.translateStatus = TranslateStatus.PASSWORD
            view.translatePreview = ""
            view.translateHasResult = false
            return
        }
        checkTranslatePack()
    }

    override fun onTranslateSwap() {
        translateBnToEn = !translateBnToEn
        Prefs.prefs(this).edit()
            .putBoolean(Prefs.KEY_TRANSLATE_BN_TO_EN, translateBnToEn).apply()
        keyboardView?.translateBnToEn = translateBnToEn
        lastTranslatedSource = ""
        lastTranslation = ""
        scheduleTranslate(0)
    }

    override fun onTranslateDownload() {
        val view = keyboardView ?: return
        if (sensitiveField) return
        view.translateStatus = TranslateStatus.DOWNLOADING
        view.translateHasResult = false
        translateEngine.downloadPack { ok ->
            translatePackReady = ok
            if (!translateEnabled) return@downloadPack
            if (ok) {
                keyboardView?.translateStatus = TranslateStatus.READY
                scheduleTranslate(0)
            } else {
                keyboardView?.translateStatus = TranslateStatus.FAILED
            }
        }
    }

    private fun checkTranslatePack() {
        val view = keyboardView ?: return
        view.translateStatus = TranslateStatus.CHECKING
        view.translateHasResult = false
        translateEngine.checkPackDownloaded { downloaded ->
            translatePackReady = downloaded
            if (!translateEnabled || sensitiveField) return@checkPackDownloaded
            if (downloaded) {
                keyboardView?.translateStatus = TranslateStatus.READY
                scheduleTranslate(0)
            } else {
                keyboardView?.translateStatus = TranslateStatus.MISSING
            }
        }
    }

    /** Debounced preview refresh; no-op when the mode is off. */
    private fun scheduleTranslate(delayMs: Long = 300) {
        if (!translateEnabled) return
        translateRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable { runTranslate() }
        translateRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    /**
     * Raw source text: up to 1000 chars before the cursor. The
     * composing word is usually already in that text; append its
     * Bangla form only when the editor does not include it.
     */
    private fun translateSourceRaw(): String {
        val ic = currentInputConnection ?: return ""
        var before = ic.getTextBeforeCursor(1000, 0)?.toString() ?: ""
        if (composing.isNotEmpty()) {
            val cand = candidate()
            if (cand.isNotEmpty() && !before.endsWith(cand)) {
                before += cand
            }
        }
        return before
    }

    private fun runTranslate() {
        val view = keyboardView ?: return
        if (!translateEnabled) return
        if (sensitiveField) {
            view.translateStatus = TranslateStatus.PASSWORD
            view.translatePreview = ""
            view.translateHasResult = false
            return
        }
        if (translatePackReady != true) return // status row explains
        val source = translateSourceRaw().trim()
        if (source.isEmpty()) {
            translateSeq++
            lastTranslatedSource = ""
            lastTranslation = ""
            view.translatePreview = "Type to translate"
            view.translateHasResult = false
            return
        }
        if (source == lastTranslatedSource && lastTranslation.isNotEmpty()) {
            view.translatePreview = lastTranslation
            view.translateHasResult = true
            return
        }
        val seq = ++translateSeq
        translateEngine.translate(translateBnToEn, source) { result ->
            // Discard stale results: a newer keystroke/swap wins.
            if (seq != translateSeq || !translateEnabled || sensitiveField) {
                return@translate
            }
            if (result.isNullOrBlank()) {
                keyboardView?.translatePreview = "Translation failed — keep typing"
                keyboardView?.translateHasResult = false
                return@translate
            }
            lastTranslatedSource = source
            lastTranslation = result.trim()
            keyboardView?.translatePreview = lastTranslation
            keyboardView?.translateHasResult = true
        }
    }

    override fun onTranslateInsert() {
        if (!translateEnabled || sensitiveField) return
        if (lastTranslation.isEmpty()) return
        // Never insert a stale translation over newer text: refresh
        // the preview instead and let the user tap again.
        if (translateSourceRaw().trim() != lastTranslatedSource) {
            scheduleTranslate(0)
            return
        }
        val ic = currentInputConnection ?: return
        if (composing.isNotEmpty()) commitComposing()
        val raw = ic.getTextBeforeCursor(1000, 0)?.toString() ?: return
        if (raw.trim() != lastTranslatedSource) {
            scheduleTranslate(0)
            return
        }
        val leading = raw.takeWhile { it.isWhitespace() }
        val trailing = raw.takeLastWhile { it.isWhitespace() }
        ic.deleteSurroundingText(raw.length, 0)
        // Keep the user's spacing; add one trailing space when there
        // was none so typing can continue right after the insert.
        ic.commitText(
            leading + lastTranslation + trailing.ifEmpty { " " }, 1
        )
        lastWord = ""
        keyboardView?.candidates = emptyList()
        scheduleTranslate()
    }

    override fun onTranslateCopy() {
        if (!translateEnabled || sensitiveField) return
        if (lastTranslation.isEmpty()) return
        clipboardManager?.setPrimaryClip(
            ClipData.newPlainText("translation", lastTranslation)
        )
        Toast.makeText(this, "Translation copied", Toast.LENGTH_SHORT).show()
    }

    // ---- voice input (v0.6.0) ------------------------------------------
    // Real Android SpeechRecognizer with the engine chosen in Advanced
    // settings. The recognizer engine itself may work online (e.g.
    // Google's) depending on the device. Errors are shown in
    // English, never crash.

    private var speechRecognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onVoice() {
        val view = keyboardView ?: return
        if (sensitiveField) {
            voiceMessage("Voice typing is off in password fields.")
            return
        }
        if (view.voiceListening) {
            stopVoice()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            voiceMessage("Mic permission needed — allow in app.")
            val intent = Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(MainActivity.EXTRA_REQUEST_MIC, true)
            startActivity(intent)
            return
        }
        startVoice()
    }

    private fun voiceMessage(message: String) {
        val view = keyboardView ?: return
        view.voiceText = message
        mainHandler.postDelayed({
            if (!view.voiceListening) view.voiceText = ""
        }, 4500)
    }

    private fun startVoice() {
        val view = keyboardView ?: return
        commitComposing()
        val enginePref = Prefs.prefs(this)
            .getString(Prefs.KEY_VOICE_ENGINE, null)
        val component = enginePref
            ?.takeIf { it.contains('/') }
            ?.let { ComponentName.unflattenFromString(it) }
        try {
            speechRecognizer?.destroy()
            speechRecognizer = if (component != null) {
                SpeechRecognizer.createSpeechRecognizer(this, component)
            } else {
                if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                    voiceMessage("No voice recognition service on this phone.")
                    return
                }
                SpeechRecognizer.createSpeechRecognizer(this)
            }
        } catch (e: Exception) {
            voiceMessage("Voice typing could not start.")
            return
        }
        val recognizer = speechRecognizer ?: return
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                view.voiceListening = true
                view.voiceText = ""
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                view.voiceListening = false
                voiceMessage(
                    when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            "Mic permission needed — allow in app."
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Voice engine needs internet."
                        SpeechRecognizer.ERROR_NO_MATCH ->
                            "Did not catch that — try again."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                            "No speech heard — try again."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                            "Voice engine is busy — try again."
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                            "Language not supported by engine."
                        else -> "Voice typing failed — try again."
                    }
                )
            }
            override fun onResults(results: Bundle?) {
                view.voiceListening = false
                view.voiceText = ""
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.trim().orEmpty()
                if (text.isNotEmpty()) {
                    currentInputConnection?.commitText("$text ", 1)
                    scheduleTranslate()
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                if (text.isNotBlank()) view.voiceText = text
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val bangla = view.baseMode() != LayoutMode.ENGLISH
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (bangla) "bn-BD" else "en-US")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        try {
            view.voiceListening = true
            view.voiceText = ""
            recognizer.startListening(intent)
        } catch (e: Exception) {
            view.voiceListening = false
            voiceMessage("Voice typing could not start.")
        }
    }

    private fun stopVoice() {
        try {
            speechRecognizer?.stopListening()
        } catch (e: Exception) {
            // Already stopped.
        }
        keyboardView?.voiceListening = false
        keyboardView?.voiceText = ""
    }

    override fun onEnter() {
        commitComposing()
        lastWord = ""
        keyboardView?.candidates = emptyList()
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
        scheduleTranslate()
    }

    // ---- clipboard ------------------------------------------------------

    private fun isPasswordField(info: EditorInfo? = currentInputEditorInfo): Boolean {
        val inputType = info?.inputType ?: return false
        val cls = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return when (cls) {
            InputType.TYPE_CLASS_TEXT ->
                variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            InputType.TYPE_CLASS_NUMBER ->
                variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }

    /**
     * Store the current system clipboard text, if any. Only succeeds
     * while this IME is the active input method with a visible window
     * (Android background clipboard restriction); safe to call often —
     * duplicates only refresh their timestamp.
     */
    private fun captureClipboard() {
        if (isPasswordField()) return
        val cm = clipboardManager ?: return
        try {
            if (!cm.hasPrimaryClip()) return
            val clip = cm.primaryClip ?: return
            if (clip.itemCount == 0) return
            val text = clip.getItemAt(0).coerceToText(this)?.toString() ?: return
            if (text.isNotBlank()) learnedDb.addClipboard(text)
        } catch (e: Exception) {
            // Clipboard unavailable (background restriction etc.) — ignore.
        }
    }

    override fun onRequestClipboard() {
        if (sensitiveField) {
            voiceMessage("Clipboard is off in password fields.")
            return
        }
        captureClipboard()
        val view = keyboardView ?: return
        view.clipboardItems = learnedDb.clipboardItems()
        view.showPanel(Panel.CLIPBOARD)
    }

    override fun onClipboardPaste(item: ClipboardItem) {
        val ic = currentInputConnection ?: return
        commitComposing()
        lastWord = ""
        keyboardView?.candidates = emptyList()
        ic.commitText(item.text, 1)
        scheduleTranslate()
    }

    override fun onClipboardDelete(item: ClipboardItem) {
        learnedDb.deleteClipboard(item.id)
        keyboardView?.clipboardItems = learnedDb.clipboardItems()
    }

    override fun onClipboardPin(item: ClipboardItem) {
        learnedDb.toggleClipboardPin(item.id)
        keyboardView?.clipboardItems = learnedDb.clipboardItems()
    }

    override fun onClipboardClear() {
        learnedDb.clearClipboard()
        keyboardView?.clipboardItems = learnedDb.clipboardItems()
    }

    // ---- quick edit + long-press x/c/v ----------------------------------

    override fun onEditAction(action: EditAction) {
        val ic = currentInputConnection ?: return
        // Finish any composing phonetic word first so cut/copy/paste and
        // selection act on committed text, not the composing region.
        if (composing.isNotEmpty()) commitComposing()
        when (action) {
            EditAction.LEFT -> sendKey(ic, KeyEvent.KEYCODE_DPAD_LEFT)
            EditAction.RIGHT -> sendKey(ic, KeyEvent.KEYCODE_DPAD_RIGHT)
            EditAction.UP -> sendKey(ic, KeyEvent.KEYCODE_DPAD_UP)
            EditAction.DOWN -> sendKey(ic, KeyEvent.KEYCODE_DPAD_DOWN)
            EditAction.HOME -> sendKey(ic, KeyEvent.KEYCODE_MOVE_HOME)
            EditAction.END -> sendKey(ic, KeyEvent.KEYCODE_MOVE_END)
            EditAction.SELECT_ALL ->
                ic.performContextMenuAction(android.R.id.selectAll)
            EditAction.CUT -> ic.performContextMenuAction(android.R.id.cut)
            EditAction.COPY -> ic.performContextMenuAction(android.R.id.copy)
            EditAction.PASTE -> {
                ic.performContextMenuAction(android.R.id.paste)
                captureClipboard()
            }
            EditAction.CUT_ALL -> cutCopyPasteAll(ic, android.R.id.cut)
            EditAction.COPY_ALL -> cutCopyPasteAll(ic, android.R.id.copy)
            EditAction.PASTE_ALL -> {
                cutCopyPasteAll(ic, android.R.id.paste)
                captureClipboard()
            }
            EditAction.DELETE_WORD -> deleteWord()
            EditAction.SELECT_WORD -> selectWord()
        }
        if (action != EditAction.COPY && action != EditAction.COPY_ALL) {
            lastWord = ""
            keyboardView?.candidates = emptyList()
        }
        scheduleTranslate()
    }

    /**
     * Long-press x/c/v: if the user already has a selection, act on that
     * selection only; otherwise select all text first, then act (paste
     * therefore replaces everything). No-ops honestly: empty field for
     * cut/copy, empty clipboard for paste (selection left untouched).
     */
    private fun cutCopyPasteAll(
        ic: android.view.inputmethod.InputConnection, menuAction: Int
    ) {
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.performContextMenuAction(menuAction)
            return
        }
        if (menuAction == android.R.id.paste) {
            val clip = clipboardManager?.primaryClip
            val hasText = clip != null && clip.itemCount > 0 &&
                !clip.getItemAt(0).coerceToText(this).isNullOrEmpty()
            if (!hasText) return
        }
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        val text = extracted?.text
        if (extracted != null && !text.isNullOrEmpty()) {
            ic.setSelection(
                extracted.startOffset,
                extracted.startOffset + text.length
            )
        } else if (menuAction != android.R.id.paste) {
            return // nothing to cut/copy
        } else {
            // Empty field: plain paste at the cursor.
            ic.performContextMenuAction(menuAction)
            return
        }
        ic.performContextMenuAction(menuAction)
    }

    private fun sendKey(ic: android.view.inputmethod.InputConnection, code: Int) {
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun deleteWord() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(64, 0)?.toString() ?: return
        if (before.isEmpty()) return
        var i = before.length
        while (i > 0 && before[i - 1].isWhitespace()) i--
        while (i > 0 && !before[i - 1].isWhitespace()) i--
        val count = before.length - i
        if (count > 0) ic.deleteSurroundingText(count, 0)
    }

    private fun selectWord() {
        val ic = currentInputConnection ?: return
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        if (extracted == null || extracted.text == null) {
            ic.performContextMenuAction(android.R.id.selectAll)
            return
        }
        val text = extracted.text.toString()
        val cursor = extracted.selectionEnd.coerceIn(0, text.length)
        var start = cursor
        while (start > 0 && !text[start - 1].isWhitespace()) start--
        var end = cursor
        while (end < text.length && !text[end].isWhitespace()) end++
        if (end > start) {
            ic.setSelection(
                extracted.startOffset + start,
                extracted.startOffset + end
            )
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
