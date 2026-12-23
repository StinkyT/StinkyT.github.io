package io.github.stinkyt.fade.settings

import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/** A checklist of apps with a filter box, for choosing many at once. Read [checked] when done. */
class AppPickerView(
    context: Context,
    private val entries: List<Entry>,
    initiallyChecked: Set<String>,
) : LinearLayout(context) {
    /** [note] says where the app lives now, e.g. "Home" or "Media". */
    data class Entry(val key: String, val label: String, val note: String?)

    val checked: MutableSet<String> = initiallyChecked.filter { k -> entries.any { it.key == k } }.toMutableSet()

    private val count = TextView(context)
    private val filter = EditText(context)
    private val list = ListView(context)
    private var shown: List<Entry> = entries

    private val adapter = object : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(position: Int) = shown[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val box = (convertView as? CheckBox) ?: CheckBox(context).apply {
                textSize = 17f
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                // The row handles the tap, so the whole width is the target.
                isClickable = false
                isFocusable = false
                minHeight = px(48)
                setPadding(px(10), 0, px(8), 0)
            }
            val e = shown[position]
            box.text = if (e.note == null) e.label else SpannableString("${e.label}   ${e.note}").apply {
                val from = e.label.length
                setSpan(ForegroundColorSpan(0xFF9A9A9A.toInt()), from, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(RelativeSizeSpan(0.8f), from, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            box.isChecked = e.key in checked
            return box
        }
    }

    init {
        orientation = VERTICAL
        setPadding(px(16), px(8), px(16), 0)

        addView(filter.apply {
            hint = "Filter"
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) = applyFilter()
            })
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        addView(count.apply {
            textSize = 13f
            setPadding(px(4), px(2), 0, px(6))
        })

        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ ->
            val key = shown[position].key
            if (!checked.remove(key)) checked.add(key)
            adapter.notifyDataSetChanged()
            showCount()
        }
        addView(list, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        showCount()
    }

    /** For previews and tests. */
    fun setFilter(text: String) = filter.setText(text)

    private fun applyFilter() {
        val q = filter.text.toString().trim().lowercase()
        shown = if (q.isEmpty()) entries else entries.filter { it.label.lowercase().contains(q) }
        adapter.notifyDataSetChanged()
    }

    private fun showCount() {
        count.text = "${checked.size} selected"
    }

    private fun px(dp: Int) = (dp * resources.displayMetrics.density + 0.5f).toInt()
}
