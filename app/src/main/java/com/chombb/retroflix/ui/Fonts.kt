package com.chombb.retroflix.ui

import android.content.Context
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.chombb.retroflix.R

/**
 * Applies bundled fonts to TextViews tagged `font:<name>` in layouts.
 * (XML `fontFamily="@font/..."` only works on Android 8+; this works on 5.0+.)
 */
object Fonts {
    private val ids = mapOf(
        "circular_black" to R.font.circular_black,
        "circular_book" to R.font.circular_book,
        "opensans_semibold" to R.font.opensans_semibold,
        "steelfish" to R.font.steelfish,
    )
    private val cache = HashMap<String, Typeface?>()

    fun get(ctx: Context, name: String): Typeface? = cache.getOrPut(name) {
        ids[name]?.let { id -> runCatching { ResourcesCompat.getFont(ctx, id) }.getOrNull() }
    }

    fun apply(view: View) {
        if (view is TextView) {
            val tag = view.tag as? String
            if (tag != null && tag.startsWith("font:")) get(view.context, tag.removePrefix("font:"))?.let { view.typeface = it }
        }
        if (view is ViewGroup) for (i in 0 until view.childCount) apply(view.getChildAt(i))
    }
}
