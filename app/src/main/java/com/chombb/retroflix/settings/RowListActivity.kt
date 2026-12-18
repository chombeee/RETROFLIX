package com.chombb.retroflix.settings

import android.app.Activity
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ListView
import android.widget.TextView
import com.chombb.retroflix.R
import com.chombb.retroflix.ui.Fonts

/**
 * One line in a list screen; [action] runs when OK is pressed on it.
 * [value] shows on the right (current setting), [desc] is a short explanation under the title,
 * [icon] an emoji on the left. A [header] row is a section title the D-pad skips.
 */
class Row(
    val text: String,
    val value: String? = null,
    val desc: String? = null,
    val icon: String? = null,
    val header: Boolean = false,
    /** Information only (drawn dimmer); OK does nothing unless an [action] was given. */
    val dim: Boolean = false,
    val action: () -> Unit = {},
) {
    companion object {
        fun header(text: String) = Row(text, header = true)
    }
}

/** Base for simple D-pad list screens (Settings, folder picker, game menu). Subclasses supply rows via [setRows]. */
abstract class RowListActivity : Activity() {
    protected lateinit var listView: ListView
    protected lateinit var hint: TextView
    private var rows: List<Row> = emptyList()

    private val adapter = object : BaseAdapter() {
        override fun getCount() = rows.size
        override fun getItem(position: Int): Any = rows[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getViewTypeCount() = 2
        override fun getItemViewType(position: Int) = if (rows[position].header) 1 else 0
        override fun areAllItemsEnabled() = false
        override fun isEnabled(position: Int) = !rows[position].header

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = rows[position]
            val v = convertView ?: LayoutInflater.from(this@RowListActivity)
                .inflate(if (row.header) R.layout.item_header else R.layout.item_setting, parent, false)
                .also { Fonts.apply(it) }
            v.findViewById<TextView>(R.id.rowTitle).text = row.text
            if (row.header) return v
            v.findViewById<TextView>(R.id.rowDesc).show(row.desc)
            v.findViewById<TextView>(R.id.rowValue).show(row.value)
            v.findViewById<TextView>(R.id.icon).show(row.icon)
            v.alpha = if (row.dim) 0.55f else 1f
            return v
        }

        private fun TextView.show(s: String?) {
            text = s ?: ""
            visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_list)
        Fonts.apply(findViewById(android.R.id.content))
        listView = findViewById(R.id.list)
        hint = findViewById(R.id.hint)
        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, pos, _ -> rows.getOrNull(pos)?.takeIf { !it.header }?.action?.invoke() }
    }

    protected fun setTitleText(text: String, subtitle: String = "") {
        findViewById<TextView>(R.id.title).text = text
        findViewById<TextView>(R.id.subtitle).text = subtitle
    }

    /** Replaces all rows, keeping the highlighted position when possible (never on a section title). */
    protected fun setRows(newRows: List<Row>, keepSelection: Boolean = true) {
        val old = if (keepSelection) listView.selectedItemPosition.coerceAtLeast(0) else 0
        rows = newRows
        adapter.notifyDataSetChanged()
        var pos = old.coerceAtMost(newRows.size - 1).coerceAtLeast(0)
        while (pos < newRows.size - 1 && newRows[pos].header) pos++
        listView.setSelection(pos)
        listView.requestFocus()
    }
}
