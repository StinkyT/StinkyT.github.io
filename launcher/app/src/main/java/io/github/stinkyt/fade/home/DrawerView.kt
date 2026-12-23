package io.github.stinkyt.fade.home

import android.content.Context
import android.graphics.Color
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import io.github.stinkyt.fade.data.AppInfo
import io.github.stinkyt.fade.data.AppSearch

/** The full app list: a search box and every app, A to Z, as text. */
class DrawerView(context: Context) : LinearLayout(context) {
    var onApp: (AppInfo) -> Unit = {}
    var onAppLong: (AppInfo) -> Unit = {}

    private val search = EditText(context)
    private val list = ListView(context)
    private val empty = TextView(context)
    private var all: List<AppInfo> = emptyList()
    private var shown: List<AppInfo> = emptyList()

    private val adapter = object : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(position: Int) = shown[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val tv = (convertView as? TextView) ?: TextView(context).apply {
                textSize = 21f
                setTextColor(Color.WHITE)
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(28), dp(13), dp(20), dp(13))
            }
            val app = shown[position]
            tv.text = if (app.isWork) "${app.label}  · work" else app.label
            return tv
        }
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(0xE6000000.toInt())
        isClickable = true // don't let taps fall through to the home page underneath

        addView(search.apply {
            hint = "Search apps"
            textSize = 20f
            setTextColor(Color.WHITE)
            setHintTextColor(0x99FFFFFF.toInt())
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setPadding(dp(28), dp(20), dp(20), dp(16))
            background = null
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) = refresh()
            })
            setOnEditorActionListener { _, _, _ ->
                shown.firstOrNull()?.let { onApp(it) }
                true
            }
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        addView(View(context).apply { setBackgroundColor(0x33FFFFFF) },
            LayoutParams(LayoutParams.MATCH_PARENT, dp(1)))

        addView(empty.apply {
            text = "No apps match."
            textSize = 16f
            setTextColor(0xB3FFFFFF.toInt())
            setPadding(dp(28), dp(20), dp(20), 0)
            visibility = GONE
        })

        list.adapter = adapter
        list.divider = null
        list.isVerticalScrollBarEnabled = false
        list.setOnItemClickListener { _, _, position, _ -> onApp(shown[position]) }
        list.setOnItemLongClickListener { _, _, position, _ -> onAppLong(shown[position]); true }
        list.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: AbsListView?, scrollState: Int) {
                if (scrollState == AbsListView.OnScrollListener.SCROLL_STATE_TOUCH_SCROLL) hideKeyboard()
            }
            override fun onScroll(view: AbsListView?, first: Int, visible: Int, total: Int) {}
        })
        addView(list, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    fun setApps(apps: List<AppInfo>) {
        all = apps
        refresh()
    }

    /** For previews and tests. */
    fun setQuery(q: String) = search.setText(q)

    /** Back to an empty search at the top of the list. */
    fun reset() {
        if (search.text.isNotEmpty()) search.setText("")
        list.setSelection(0)
    }

    fun atTop() = !list.canScrollVertically(-1)

    fun showKeyboard() {
        search.requestFocus()
        search.post {
            context.getSystemService(InputMethodManager::class.java)
                ?.showSoftInput(search, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    fun hideKeyboard() {
        context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(windowToken, 0)
        search.clearFocus()
    }

    private fun refresh() {
        shown = AppSearch.filter(all, search.text.toString())
        empty.visibility = if (shown.isEmpty() && all.isNotEmpty()) VISIBLE else GONE
        adapter.notifyDataSetChanged()
    }
}
