// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import android.view.inputmethod.CursorAnchorInfo
import android.widget.TextView
import helium314.keyboard.latin.R

/**
 * The keyboard's own short messages, used on Android 13 and later instead of system toasts, which a keyboard cannot
 * show there without the notification permission.
 *
 * Every message is its own view in [stack], the newest message lowest. Each message disappears after its own time,
 * and at most [MAX_MESSAGES] are shown: a further one removes the oldest. The language pill ([showLanguage]) is
 * the exception: it exists once, stays the lowest, and changes its text in place.
 *
 * The stack starts just above [keyboardFrame], which is only the toolbar in toolbar-only mode. [stack] is laid out at
 * the bottom of [inputView], its parent, and is moved up with a translation only. While the input view fills the
 * window, the stack therefore never changes its size. A floating keyboard, and the fullscreen mode, give the input
 * view only the height of its content: there the stack is kept inside the input view, over the keys, and a stack
 * taller than the keyboard makes the input view taller.
 */
class FakeToastStack(private val inputView: View, private val stack: ViewGroup, private val keyboardFrame: View) {
    /** Top of the app's text field on the screen, null if not known. */
    private var editorTopOnScreen: Int? = null
    private val handler = Handler(Looper.getMainLooper())
    private val pendingHides = HashMap<View, Runnable>()
    private var languagePill: TextView? = null
    private val gap = stack.resources.getDimensionPixelSize(R.dimen.fake_toast_gap)
    private val cursorLinePadding = stack.resources.getDimensionPixelSize(R.dimen.fake_toast_cursor_line_padding)

    init {
        // follows the keyboard frame, e.g. when switching to the emoji view or to toolbar-only mode
        inputView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> position() }
    }

    fun show(text: CharSequence, durationMillis: Long) {
        val toast = createToast(text)
        add(toast)
        scheduleHide(toast, durationMillis)
    }

    /**
     * Shows the name of a language in the language pill. A pill that is showing takes the new text and its time
     * starts again, so switching quickly shows one pill changing its text.
     */
    fun showLanguage(text: CharSequence, durationMillis: Long) {
        val pill = languagePill?.also {
            it.text = text
            position() // the stack may now be higher
        }
            ?: createToast(text).also {
                add(it)
                languagePill = it
            }
        scheduleHide(pill, durationMillis)
    }

    /** Adds [toast] as the newest message: the lowest, but above the language pill. */
    private fun add(toast: View) {
        while (stack.childCount >= MAX_MESSAGES) remove(stack.getChildAt(0))
        stack.addView(toast, languagePill?.let { stack.indexOfChild(it) } ?: -1)
        toast.startAnimation(AnimationUtils.loadAnimation(stack.context, R.anim.fade_in))
        position()
    }

    /**
     * Takes the position of the app's text field from what the app reports, null when a new field starts.
     * Messages that are showing move at once.
     */
    fun onCursorAnchorInfo(info: CursorAnchorInfo?) {
        editorTopOnScreen = editorTopOnScreen(info)
        position()
    }

    private fun editorTopOnScreen(info: CursorAnchorInfo?): Int? {
        if (info == null) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            info.editorBoundsInfo?.editorBounds?.let {
                val bounds = RectF(it)
                info.matrix.mapRect(bounds)
                return bounds.top.toInt()
            }
        }
        // only the cursor line is known, assume the field starts a bit above it
        if (info.insertionMarkerTop.isNaN()) return null
        val point = floatArrayOf(info.insertionMarkerHorizontal.takeUnless { it.isNaN() } ?: 0f, info.insertionMarkerTop)
        info.matrix.mapPoints(point)
        return point[1].toInt() - cursorLinePadding
    }

    /** Moves the bottom of the stack to where messages start. */
    private fun position() {
        if (stack.childCount == 0) return
        val height = inputView.height
        val aboveKeyboard = (if (keyboardFrame.visibility == View.VISIBLE) height - keyboardFrame.top else 0) + gap
        val editorFromBottom = editorTopOnScreen?.let { editorTop ->
            val inputViewTop = IntArray(2).also { inputView.getLocationOnScreen(it) }[1]
            height - (editorTop - inputViewTop)
        }
        // a field that reaches far up, e.g. a full screen editor or a search field at the top, can't be avoided
        val fromBottom = if (editorFromBottom != null && editorFromBottom + gap > aboveKeyboard
                && editorFromBottom <= height * MAX_EDITOR_TOP_FRACTION)
            editorFromBottom + gap
        else aboveKeyboard
        // a floating keyboard has an input view of its own size, keep the stack inside it
        stack.translationY = -fromBottom.coerceAtMost(height - stack.height).coerceAtLeast(0).toFloat()
    }

    /** Removes all messages at once, for when the input view is replaced. */
    fun clear() {
        while (stack.childCount > 0) remove(stack.getChildAt(0))
    }

    private fun createToast(text: CharSequence): TextView {
        val toast = LayoutInflater.from(stack.context).inflate(R.layout.fake_toast, stack, false) as TextView
        val appIcon = toast.compoundDrawablesRelative[0]
        if (appIcon != null) {
            val bound = toast.lineHeight
            appIcon.setBounds(0, 0, bound, bound)
            toast.setCompoundDrawablesRelative(appIcon, null, null, null)
        }
        toast.text = text
        return toast
    }

    private fun scheduleHide(toast: View, durationMillis: Long) {
        pendingHides.remove(toast)?.let { handler.removeCallbacks(it) }
        val hide = Runnable {
            pendingHides.remove(toast)
            if (toast === languagePill) languagePill = null
            // a view group keeps drawing a removed child until the child's animation has ended
            toast.startAnimation(AnimationUtils.loadAnimation(stack.context, R.anim.fade_out))
            stack.removeView(toast)
        }
        pendingHides[toast] = hide
        handler.postDelayed(hide, durationMillis)
    }

    private fun remove(toast: View) {
        pendingHides.remove(toast)?.let { handler.removeCallbacks(it) }
        if (toast === languagePill) languagePill = null
        stack.removeView(toast)
    }

    companion object {
        private const val MAX_MESSAGES = 3
        /** Messages are not placed above a text field whose top is higher than this part of the input view, from its bottom. */
        private const val MAX_EDITOR_TOP_FRACTION = 0.6f
    }
}
