// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.view.KeyEvent
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.RichInputMethodManager
import helium314.keyboard.latin.utils.SubtypeSettings

/**
 * Ctrl+Space from a hardware keyboard walks forward through the enabled languages.
 *
 * With a single enabled language the key is left unhandled, so Android keeps its own behaviour.
 */
class LanguageSwitchShortcut(private val latinIME: LatinIME) {
    /** Set when the key down was consumed, so that its key up is consumed too, even when Ctrl was released first. */
    private var consumedKeyDown = false

    fun onKeyDown(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_SPACE || !event.isCtrlPressed || event.isAltPressed || event.isMetaPressed)
            return false
        val subtypes = SubtypeSettings.getEnabledSubtypes(true)
        if (subtypes.size < 2) return false
        consumedKeyDown = true
        if (event.repeatCount > 0) return true
        val current = subtypes.indexOf(RichInputMethodManager.getInstance().currentSubtype.rawSubtype)
        val next = current + if (event.isShiftPressed) -1 else 1
        latinIME.switchToSubtype(subtypes[next.mod(subtypes.size)])
        return true
    }

    fun onKeyUp(event: KeyEvent): Boolean {
        if (!consumedKeyDown || event.keyCode != KeyEvent.KEYCODE_SPACE) return false
        consumedKeyDown = false
        return true
    }
}
