// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard.emoji

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings
import kotlin.math.min

/**
 * The background of the emoji selected with a hardware keyboard, in the emoji view and in the suggestion strip:
 * a rounded rectangle in the color of the selected emoji category, inset from the bounds.
 */
class EmojiSelectionDrawable(resources: Resources) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val inset = resources.getDimension(R.dimen.config_emoji_keyboard_selection_inset)
    // fraction of the shorter side
    private val cornerRadius = resources.getFraction(R.fraction.config_emoji_keyboard_selection_corner_radius, 1, 1)

    override fun draw(canvas: Canvas) {
        val bounds = bounds
        val radius = cornerRadius * min(bounds.width(), bounds.height())
        paint.color = Settings.getValues().mColors.get(ColorType.EMOJI_CATEGORY_SELECTED)
        canvas.drawRoundRect(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset,
            radius, radius, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
