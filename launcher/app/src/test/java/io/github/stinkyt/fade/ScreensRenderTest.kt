package io.github.stinkyt.fade

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.widget.FrameLayout
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.github.stinkyt.fade.data.AppInfo
import io.github.stinkyt.fade.data.HomeModel
import io.github.stinkyt.fade.home.DrawerView
import io.github.stinkyt.fade.home.HomeView
import org.junit.Rule
import org.junit.Test

/**
 * Draws the home page and the app list over a stand-in wallpaper at phone size.
 * Run `./gradlew recordPaparazziDebug` to write PNGs to app/src/test/snapshots/.
 */
class ScreensRenderTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_6.copy(softButtons = false),
        theme = "android:Theme.DeviceDefault.NoActionBar",
        showSystemUi = false,
    )

    private val labels = listOf("Calculator", "Calendar", "Camera", "Chrome", "Clock", "Contacts", "Files", "Gameday",
        "Gmail", "Maps", "Messages", "Phone", "Photos", "Play Store", "Pocket Casts", "Settings", "Spotify", "Wallet",
        "Weather", "YouTube", "YouTube TV")
    private val apps = labels.map { AppInfo(it, null, null, "com.${it.lowercase().replace(" ", "")}/.Main") }
    private val byKey = apps.associateBy { it.key }
    private fun key(label: String) = apps.first { it.label == label }.key

    private fun model() = HomeModel().apply {
        listOf("Phone", "Messages", "Maps", "Camera").forEach { pin(key(it)) }
        val media = addFolder("Media")
        listOf("Spotify", "Pocket Casts", "YouTube TV").forEach { addToFolder(media.id, key(it)) }
        val money = addFolder("Money")
        addToFolder(money.id, key("Wallet"))
    }

    /** A busy, bright stand-in for a photo wallpaper, to check the text stays readable. */
    private fun wallpaper(bright: Boolean): Bitmap {
        val w = 540; val h = 1200
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
            if (bright) intArrayOf(0xFFFFD27A.toInt(), 0xFFFF7A59.toInt(), 0xFF7A4BD1.toInt())
            else intArrayOf(0xFF1B2A49.toInt(), 0xFF3B1E54.toInt(), 0xFF0B0F1A.toInt()),
            null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = RadialGradient(w * 0.7f, h * 0.3f, 260f, 0xCCFFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawCircle(w * 0.7f, h * 0.3f, 260f, p)
        return bmp
    }

    private fun frame(bright: Boolean, dimPercent: Int, child: View) = FrameLayout(paparazzi.context).apply {
        background = BitmapDrawable(resources, wallpaper(bright))
        addView(View(context).apply { setBackgroundColor(Color.argb(dimPercent * 255 / 100, 0, 0, 0)) })
        addView(child)
    }

    private fun home(open: Boolean, status: String) = HomeView(paparazzi.context).apply {
        val m = model()
        render(m, byKey)
        setStatus(status)
        if (open) {
            // Expand "Media" the same way a tap does.
            val rows = (getChildAt(3) as android.widget.ScrollView).getChildAt(0) as android.widget.LinearLayout
            rows.getChildAt(4).performClick()
        }
    }

    @Test fun home() = paparazzi.snapshot(frame(true, 35, home(false, "Color · 14 min left · 1 hr 10 min today")))
    @Test fun homeFolderOpen() = paparazzi.snapshot(frame(false, 35, home(true, "Gray · screen off for 10 min brings color back")))
    @Test fun homeBrightWallpaperNoDim() = paparazzi.snapshot(frame(true, 0, home(false, "Color · 20 min left")))

    @Test
    fun homeEmpty() = paparazzi.snapshot(frame(false, 35, HomeView(paparazzi.context).apply {
        render(HomeModel(), byKey)
        setStatus("Color time is up · tap to switch to gray")
    }))

    @Test
    fun drawer() = paparazzi.snapshot(frame(true, 35, DrawerView(paparazzi.context).apply { setApps(apps) }))

    @Test
    fun drawerSearch() = paparazzi.snapshot(frame(true, 35, DrawerView(paparazzi.context).apply {
        setApps(apps)
        setQuery("yo")
    }))

    @Test
    fun appPicker() {
        val m = model()
        m.hidden.add(key("Play Store"))
        val entries = apps.map { io.github.stinkyt.fade.settings.AppPickerView.Entry(it.key, it.label, m.placeOf(it.key)) }
        val media = m.folders.first()
        paparazzi.snapshot(FrameLayout(paparazzi.context).apply {
            setBackgroundColor(0xFF202020.toInt())
            addView(io.github.stinkyt.fade.settings.AppPickerView(context, entries, media.apps.toSet()))
        })
    }

    @Test
    fun gatePause() = paparazzi.snapshot(io.github.stinkyt.fade.limits.GateView(paparazzi.context).apply {
        showPause("Instagram", 25, 2, {}, {})
    })

    @Test
    fun gateBlocked() = paparazzi.snapshot(io.github.stinkyt.fade.limits.GateView(paparazzi.context).apply {
        showBlocked("YouTube", "Today's 30 minutes are used up.") {}
    })
}
