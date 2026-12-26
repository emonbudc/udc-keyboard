package xyz.repdoc.udckeyboard

import android.content.Context
import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import net.hasnath.ridmikparser.RidmikParser

/**
 * UDC Keyboard IME — vertical slice:
 * phonetic (অভ্র) via Ridmik Parser (BSD-3-Clause) + English,
 * spacebar swipe switches layout, symbol layer, simple emoji panel.
 */
class KeyboardService : InputMethodService(), KeyboardListener {

    private val parser = RidmikParser()
    private var keyboardView: KeyboardView? = null
    private val composing = StringBuilder()

    override fun onCreateInputView(): View {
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
            it.suggestion = ""
        }
    }

    override fun onFinishInput() {
        commitComposing()
        super.onFinishInput()
    }

    private fun applyTheme(view: KeyboardView) {
        val dark = getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
            .getBoolean(Prefs.KEY_DARK_THEME, false)
        view.theme = if (dark) KeyboardTheme.DARK_NAVY else KeyboardTheme.LIGHT
    }

    private fun isPhonetic(): Boolean = keyboardView?.mode == LayoutMode.PHONETIC

    private fun candidate(): String =
        if (composing.isEmpty()) "" else parser.toBangla(composing.toString())

    private fun updateComposing() {
        val ic = currentInputConnection ?: return
        val cand = candidate()
        if (cand.isEmpty()) {
            ic.finishComposingText()
        } else {
            ic.setComposingText(cand, 1)
        }
        keyboardView?.suggestion = cand
    }

    private fun commitComposing() {
        if (composing.isEmpty()) return
        val cand = candidate()
        composing.clear()
        keyboardView?.suggestion = ""
        val ic = currentInputConnection ?: return
        ic.commitText(cand, 1)
    }

    override fun onChar(text: String) {
        val ic = currentInputConnection ?: return
        val singleLetter = text.length == 1 && text[0].isLetter() && text[0].code < 128
        if (isPhonetic() && singleLetter) {
            composing.append(text)
            updateComposing()
        } else {
            commitComposing()
            ic.commitText(text, 1)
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
            val cand = candidate()
            composing.clear()
            keyboardView?.suggestion = ""
            ic.commitText("$cand ", 1)
        } else {
            ic.commitText(" ", 1)
        }
    }

    override fun onSuggestionTap() {
        val ic = currentInputConnection ?: return
        if (composing.isEmpty()) return
        val cand = candidate()
        composing.clear()
        keyboardView?.suggestion = ""
        ic.commitText("$cand ", 1)
    }

    override fun onSpaceSwipe() {
        commitComposing()
        val view = keyboardView ?: return
        view.setMode(
            if (view.mode == LayoutMode.PHONETIC) LayoutMode.ENGLISH else LayoutMode.PHONETIC
        )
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
}
