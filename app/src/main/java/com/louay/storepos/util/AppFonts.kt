package com.louay.storepos.util

import android.content.Context
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.louay.storepos.R

/**
 * Thmanyah Serif Display for the NON-Compose renderers (1.4-dev.4):
 * the thermal receipt rasterizers and the PDF invoice/purchase
 * renderers draw text into Bitmaps/Pages with [android.graphics.Paint],
 * where Compose's FontFamily cannot reach. This is their single source
 * of the app's ONE typeface — body text in the Regular file, emphasis
 * (titles, totals, band headers — everything the renderers used to set
 * in DEFAULT_BOLD) in the real Black file, never synthetic bold.
 *
 * Both typefaces load lazily through ResourcesCompat from the bundled
 * font resources (materialized from app/fonts-b64 at build time — see
 * app/build.gradle.kts) and are cached for the process; a load failure
 * falls back to the platform default rather than breaking a document.
 */
object AppFonts {

    @Volatile
    private var regularCache: Typeface? = null

    @Volatile
    private var blackCache: Typeface? = null

    /** Body text face (Thmanyah Serif Regular). */
    fun regular(context: Context): Typeface {
        regularCache?.let { return it }
        return synchronized(this) {
            regularCache ?: run {
                val loaded = runCatching {
                    ResourcesCompat.getFont(
                        context.applicationContext, R.font.thmanyah_serif_regular
                    )
                }.getOrNull() ?: Typeface.DEFAULT
                regularCache = loaded
                loaded
            }
        }
    }

    /** Emphasis face (Thmanyah Serif Black — the real heavy file). */
    fun black(context: Context): Typeface {
        blackCache?.let { return it }
        return synchronized(this) {
            blackCache ?: run {
                val loaded = runCatching {
                    ResourcesCompat.getFont(
                        context.applicationContext, R.font.thmanyah_serif_black
                    )
                }.getOrNull() ?: Typeface.DEFAULT_BOLD
                blackCache = loaded
                loaded
            }
        }
    }
}
