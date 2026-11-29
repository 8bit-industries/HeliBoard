// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.suggestions

import android.app.Application
import android.graphics.Rect
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [boundsOfDescendant], which places the inline emoji search result whose variants the pop-over shows. A word view of
 * the suggestion strip scrolls its own text by about 524000 px; the variants were laid out that far off and the
 * pop-over showed empty.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class BoundsOfDescendantTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val strip = FrameLayout(context)
    private val row = FrameLayout(context)
    private val word = TextView(context)

    init {
        // strip 1080 x 120, the row inside it starts at x 100, the word view inside the row at x 300, y 10
        strip.addView(row)
        row.addView(word)
        strip.layout(0, 0, 1080, 120)
        row.layout(100, 0, 1080, 120)
        word.layout(300, 10, 600, 110)
    }

    @Test fun boundsInTheStrip() {
        assertEquals(Rect(400, 10, 700, 110), strip.boundsOfDescendant(word))
    }

    @Test fun theWordViewsOwnScrollIsIgnored() {
        word.scrollTo(524153, 0)
        assertEquals(Rect(400, 10, 700, 110), strip.boundsOfDescendant(word))
    }

    @Test fun aScrollOfAParentStillMovesTheBounds() {
        word.scrollTo(524153, 0)
        row.scrollTo(50, 0)
        assertEquals(Rect(350, 10, 650, 110), strip.boundsOfDescendant(word))
    }
}
