package com.chombb.retroflix.ui

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.chombb.retroflix.R

/**
 * A row of cards on the main screen: consoles, or games. The selected card is drawn larger with a
 * white frame while its row has the focus. Cards that can't be played on this TV are grey.
 * Selection changes are instant (no animator): cheap on a small TV box.
 */
class CardAdapter(private val kind: Kind) : RecyclerView.Adapter<CardAdapter.VH>() {
    /** Card size in dp (frame included) and how much the selected card grows. */
    enum class Kind(val widthDp: Int, val heightDp: Int, val scale: Float, val dimOthers: Boolean) {
        CONSOLE(252, 290, 1.08f, dimOthers = true),
        GAME(340, 196, 1.08f, dimOthers = false),
        RECENT(112, 64, 1.08f, dimOthers = false),
    }

    /** [image] fills the card, [logo] (consoles) is drawn on top of it; [label] shows if there is no logo. */
    data class Item(val image: String?, val logo: String?, val label: String, val grey: Boolean)

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val card: View = v.findViewById(R.id.card)
        val image: ImageView = v.findViewById(R.id.image)
        val logo: ImageView = v.findViewById(R.id.logo)
        val label: TextView = v.findViewById(R.id.label)
        val badge: TextView = v.findViewById(R.id.badge)
        val border: View = v.findViewById(R.id.border)
        val shade: View = v.findViewById(R.id.shade)
    }

    private var items: List<Item> = emptyList()
    var selected = 0
        private set

    /** The row has the remote's focus: only then is the selected card enlarged and framed. */
    var active = true
        set(v) {
            if (field == v) return
            field = v
            if (selected in items.indices) notifyItemChanged(selected, SELECTION)
        }

    fun submit(list: List<Item>, sel: Int) {
        items = list
        selected = sel
        notifyDataSetChanged()
    }

    fun select(i: Int) {
        if (i == selected) return
        val old = selected
        selected = i
        notifyItemChanged(old, SELECTION)
        notifyItemChanged(i, SELECTION)
    }

    /** Width of one card in pixels (for scrolling the row). */
    fun itemWidthPx(density: Float) = (kind.widthDp * density).toInt()

    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_card, parent, false)
        val d = parent.context.resources.displayMetrics.density
        v.layoutParams = RecyclerView.LayoutParams((kind.widthDp * d).toInt(), (kind.heightDp * d).toInt())
        Fonts.apply(v)
        val h = VH(v)
        h.card.clipToOutline = true // round corners clip the picture too
        h.label.textSize = if (kind == Kind.CONSOLE) 24f else if (kind == Kind.RECENT) 12f else 18f
        return h
    }

    override fun onBindViewHolder(h: VH, position: Int, payloads: MutableList<Any>) {
        if (payloads.isEmpty()) onBindViewHolder(h, position) else applySelection(h, position)
    }

    override fun onBindViewHolder(h: VH, position: Int) {
        val item = items[position]
        val d = h.itemView.resources.displayMetrics.density
        val w = (kind.widthDp * d).toInt()
        val ht = (kind.heightDp * d).toInt()
        h.label.text = item.label
        if (item.image != null) Images.thumb(h.image, item.image, w, ht) else Images.clear(h.image)
        val logo = item.logo
        if (logo == null) {
            showLabel(h)
        } else {
            h.label.visibility = View.GONE
            h.logo.visibility = View.VISIBLE
            Images.logo(h.logo, logo, w * 2, ht) { if (h.bindingAdapterPosition == position) showLabel(h) }
        }
        h.shade.alpha = if (kind == Kind.CONSOLE) 0.9f else 1f
        val filter = if (item.grey) GREY else null
        h.image.colorFilter = filter
        h.logo.colorFilter = filter
        h.label.setTextColor(if (item.grey) GREY_TEXT else WHITE)
        h.badge.visibility = if (item.grey && kind != Kind.RECENT) View.VISIBLE else View.GONE
        applySelection(h, position)
    }

    override fun onViewRecycled(h: VH) {
        Images.clear(h.image)
        Images.clear(h.logo)
    }

    private fun showLabel(h: VH) {
        Images.clear(h.logo)
        h.logo.visibility = View.GONE
        h.label.visibility = View.VISIBLE
    }

    private fun applySelection(h: VH, position: Int) {
        val item = items.getOrNull(position) ?: return
        val on = position == selected
        val big = on && active
        val s = if (big) kind.scale else 1f
        h.itemView.scaleX = s
        h.itemView.scaleY = s
        h.itemView.translationZ = if (big) 2f else 0f
        h.border.visibility = if (big) View.VISIBLE else View.INVISIBLE
        val base = if (kind.dimOthers && !on) 0.55f else if (!active) 0.8f else 1f
        h.itemView.alpha = if (item.grey) base * 0.6f else base
    }

    companion object {
        private val SELECTION = Any()
        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val GREY_TEXT = 0xFFAAAAAA.toInt()
        /** Black and white: "can't be played on this TV". */
        private val GREY = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
    }
}
