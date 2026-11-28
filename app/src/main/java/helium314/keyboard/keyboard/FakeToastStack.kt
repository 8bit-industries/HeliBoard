// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import android.widget.TextView
import helium314.keyboard.latin.R

/**
 * The keyboard's own short messages, used on Android 13 and later instead of system toasts, which a keyboard cannot
 * show there without the notification permission.
 *
 * Every message is its own view in [stack], the newest message lowest. Each message disappears after its own time,
 * and at most [MAX_MESSAGES] are shown: a further one removes the oldest.
 */
class FakeToastStack(private val stack: ViewGroup) {
    private val handler = Handler(Looper.getMainLooper())
    private val pendingHides = HashMap<View, Runnable>()

    fun show(text: CharSequence, durationMillis: Long) {
        val toast = createToast(text)
        while (stack.childCount >= MAX_MESSAGES) remove(stack.getChildAt(0))
        stack.addView(toast)
        toast.startAnimation(AnimationUtils.loadAnimation(stack.context, R.anim.fade_in))
        scheduleHide(toast, durationMillis)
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
            // a view group keeps drawing a removed child until the child's animation has ended
            toast.startAnimation(AnimationUtils.loadAnimation(stack.context, R.anim.fade_out))
            stack.removeView(toast)
        }
        pendingHides[toast] = hide
        handler.postDelayed(hide, durationMillis)
    }

    private fun remove(toast: View) {
        pendingHides.remove(toast)?.let { handler.removeCallbacks(it) }
        stack.removeView(toast)
    }

    companion object {
        const val MAX_MESSAGES = 3
    }
}
