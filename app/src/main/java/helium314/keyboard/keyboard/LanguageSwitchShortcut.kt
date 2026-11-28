// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.view.KeyEvent
import android.view.inputmethod.InputMethodInfo
import android.view.inputmethod.InputMethodSubtype
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.RichInputMethodManager
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.SubtypeLocaleUtils.displayName
import helium314.keyboard.latin.utils.SubtypeSettings

/**
 * Ctrl+Space from a hardware keyboard walks forward through the enabled languages, Shift+Ctrl+Space backward.
 *
 * Stepping off either end of the list hands over to another keyboard, so that the user is never trapped in this
 * one: the first other enabled input method that is a real keyboard. Without one, the walk wraps around.
 * With a single enabled language, or with the setting [Settings.PREF_HARDWARE_LANGUAGE_SWITCH] off, the key is left
 * unhandled, so Android keeps its own behaviour.
 *
 * Coming back to this keyboard, in toolbar-only mode, shows the language the walk resumes with ([onWindowShown]).
 */
class LanguageSwitchShortcut(private val latinIME: LatinIME) {
    /** Set when the key down was consumed, so that its key up is consumed too, even when Ctrl was released first. */
    private var consumedKeyDown = false

    /**
     * The language at the other end of the list, where the walk resumes when this keyboard is selected again.
     * Set when a hand-over is requested and applied only once it happened, in [onDestroy]: the system may drop the
     * request without telling, and then the language must stay as it is. Any further input shows that it was dropped.
     */
    private var resumeSubtype: InputMethodSubtype? = null

    /**
     * An instance lives as long as the keyboard service, which the system creates when the user switches to this
     * keyboard. It is also created on other occasions, e.g. after the app was updated.
     */
    private var languageShownSinceCreated = false

    fun onKeyDown(event: KeyEvent): Boolean {
        onOtherInput()
        if (event.keyCode != KeyEvent.KEYCODE_SPACE) return false
        // a held key stays consumed even when Ctrl was released meanwhile
        if (event.repeatCount > 0) return consumedKeyDown
        // a release of an earlier Ctrl+Space that went elsewhere must not swallow the release of this key
        consumedKeyDown = isShortcut(event)
        if (!consumedKeyDown) return false
        val subtypes = SubtypeSettings.getEnabledSubtypes(true)
        val current = subtypes.indexOf(currentSubtype())
        val backward = event.isShiftPressed
        val next = when {
            current == -1 -> if (backward) subtypes.lastIndex else 0 // the current language is not enabled, start the walk
            backward -> current - 1
            else -> current + 1
        }
        val nextSubtype = subtypes[next.mod(subtypes.size)]
        if (next !in subtypes.indices) {
            val otherKeyboard = findOtherKeyboard()
            if (otherKeyboard != null) {
                resumeSubtype = nextSubtype
                latinIME.switchInputMethod(otherKeyboard.id)
                return true
            }
        }
        latinIME.switchToSubtype(nextSubtype)
        // toolbar-only mode has no space bar, the only other place that shows the language
        KeyboardSwitcher.getInstance().showLanguageToast(nextSubtype.displayName())
        return true
    }

    private fun isShortcut(event: KeyEvent) = Settings.getValues().mHardwareLanguageSwitch
        && event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed && hasSeveralLanguages()

    /** Called for input other than hardware keys, which also shows that a requested hand-over did not happen. */
    fun onOtherInput() {
        resumeSubtype = null
    }

    fun onKeyUp(event: KeyEvent): Boolean {
        if (!consumedKeyDown || event.keyCode != KeyEvent.KEYCODE_SPACE) return false
        consumedKeyDown = false
        return true
    }

    /** Shows the language once after the keyboard was selected, in toolbar-only mode nothing else shows it. */
    fun onWindowShown() {
        if (languageShownSinceCreated) return
        languageShownSinceCreated = true
        if (!Settings.getInstance().readShowToolbarOnly() || !hasSeveralLanguages()) return
        KeyboardSwitcher.getInstance().showLanguageToast(currentSubtype().displayName())
    }

    /**
     * The system destroys this keyboard when it switches to another one. Only the selected language is stored, the
     * keyboard is loaded with it when it is selected again.
     */
    fun onDestroy() {
        resumeSubtype?.let { RichInputMethodManager.getInstance().onSubtypeChanged(it) }
        resumeSubtype = null
    }

    private fun hasSeveralLanguages() = SubtypeSettings.getEnabledSubtypes(true).size > 1

    private fun currentSubtype() = RichInputMethodManager.getInstance().currentSubtype.rawSubtype

    /**
     * A real keyboard has at least one subtype that is not auxiliary, which skips e.g. voice input. One without
     * subtypes has an implicit one, as Android counts it, so it is a keyboard too.
     */
    private fun findOtherKeyboard(): InputMethodInfo? =
        RichInputMethodManager.getInstance().inputMethodManager.enabledInputMethodList.firstOrNull { imi ->
            imi.packageName != latinIME.packageName
                && (imi.subtypeCount == 0 || (0 until imi.subtypeCount).any { !imi.getSubtypeAt(it).isAuxiliary })
        }
}
