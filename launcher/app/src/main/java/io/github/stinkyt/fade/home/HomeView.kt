package io.github.stinkyt.fade.home

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import io.github.stinkyt.fade.data.AppInfo
import io.github.stinkyt.fade.data.HomeItem
import io.github.stinkyt.fade.data.HomeModel

/** The home page: clock, color-timer status, then pinned apps and folders as plain text. */
class HomeView(context: Context) : LinearLayout(context) {
    var onApp: (AppInfo) -> Unit = {}
    /** [folderId] is set when the app was long-pressed inside a folder. */
    var onAppLong: (AppInfo, folderId: String?) -> Unit = { _, _ -> }
    var onFolderLong: (HomeItem.Folder) -> Unit = {}
    var onOpenDrawer: () -> Unit = {}
    var onStatusTap: () -> Unit = {}
    var onClockTap: () -> Unit = {}
    var onEmptyLong: () -> Unit = {}

    /** The folder currently expanded, if any. */
    var openFolderId: String? = null
        private set

    private val status = TextView(context)
    private val rows = LinearLayout(context)
    private val scroll = ScrollView(context)
    private var model: HomeModel? = null
    private var byKey: Map<String, AppInfo> = emptyMap()

    init {
        orientation = VERTICAL
        setPadding(dp(28), dp(36), dp(20), 0)

        addView(TextClock(context).apply {
            format12Hour = "h:mm"
            format24Hour = "H:mm"
            textSize = 68f
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            includeFontPadding = false
            overWallpaper()
            setOnClickListener { onClockTap() }
        }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        addView(TextClock(context).apply {
            format12Hour = "EEEE, MMMM d"
            format24Hour = "EEEE, MMMM d"
            textSize = 17f
            overWallpaper()
            setPadding(dp(2), dp(4), 0, 0)
        })

        addView(status.apply {
            textSize = 13f
            overWallpaper()
            alpha = 0.85f
            setPadding(dp(2), dp(6), dp(8), dp(10))
            setOnClickListener { onStatusTap() }
        })

        rows.orientation = VERTICAL
        rows.setPadding(0, dp(14), 0, dp(8))
        rows.setOnLongClickListener { onEmptyLong(); true }
        scroll.isFillViewport = true
        scroll.isVerticalScrollBarEnabled = false
        scroll.overScrollMode = OVER_SCROLL_NEVER
        scroll.addView(rows, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        addView(TextView(context).apply {
            text = "︿"
            textSize = 18f
            gravity = Gravity.CENTER
            overWallpaper()
            alpha = 0.7f
            contentDescription = "All apps"
            setPadding(0, dp(10), dp(8), dp(14))
            setOnClickListener { onOpenDrawer() }
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        setOnLongClickListener { onEmptyLong(); true }
    }

    fun setStatus(text: String) {
        status.text = text
    }

    /** True when the pinned list can't scroll any further down, so a swipe up means "all apps". */
    fun atBottom() = !scroll.canScrollVertically(1)
    fun atTop() = !scroll.canScrollVertically(-1)

    fun closeFolder() {
        if (openFolderId != null) {
            openFolderId = null
            rebuild()
        }
    }

    fun scrollToTop() = scroll.scrollTo(0, 0)

    fun render(model: HomeModel, byKey: Map<String, AppInfo>) {
        this.model = model
        this.byKey = byKey
        rebuild()
    }

    private fun rebuild() {
        val model = model ?: return
        rows.removeAllViews()
        if (model.items.isEmpty()) {
            rows.addView(TextView(context).apply {
                text = "Swipe up for all your apps.\n\nLong-press an app there to pin it here or put it in a folder."
                textSize = 17f
                overWallpaper()
                alpha = 0.9f
                setLineSpacing(0f, 1.15f)
                setPadding(dp(2), dp(8), dp(24), 0)
            })
            return
        }
        for (item in model.items) {
            when (item) {
                is HomeItem.App -> {
                    val app = byKey[item.key] ?: continue
                    rows.addView(row(app.label, 27f, 2).apply {
                        setOnClickListener { onApp(app) }
                        setOnLongClickListener { onAppLong(app, null); true }
                    })
                }
                is HomeItem.Folder -> {
                    val open = item.id == openFolderId
                    rows.addView(row(item.name + if (open) "  ⌄" else "  ›", 27f, 2).apply {
                        contentDescription = "Folder ${item.name}"
                        setOnClickListener {
                            openFolderId = if (open) null else item.id
                            rebuild()
                        }
                        setOnLongClickListener { onFolderLong(item); true }
                    })
                    if (open) {
                        val apps = item.apps.mapNotNull { byKey[it] }
                        if (apps.isEmpty()) {
                            rows.addView(row("Empty. Long-press an app in the list to add it.", 15f, 26).apply {
                                alpha = 0.8f
                            })
                        }
                        for (app in apps) {
                            rows.addView(row(app.label, 22f, 26).apply {
                                setOnClickListener { onApp(app) }
                                setOnLongClickListener { onAppLong(app, item.id); true }
                            })
                        }
                    }
                }
            }
        }
    }

    private fun row(text: String, size: Float, indentDp: Int) = TextView(context).apply {
        this.text = text
        textSize = size
        overWallpaper()
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
        setPadding(dp(indentDp), dp(if (size > 24f) 11 else 9), dp(12), dp(if (size > 24f) 11 else 9))
        setBackgroundResource(context.rippleBackground())
    }
}
