package com.altomedia.altomax.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import com.altomedia.altomax.MainActivity
import com.altomedia.altomax.model.EffectType
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {

    private fun save(view: View, name: String, w: Int, h: Int) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        val f = File("build/screens/$name.png")
        f.parentFile?.mkdirs()
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SCREENSHOT ${f.absolutePath} ${f.length()}")
    }

    @Test
    fun pedalOnly() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        for (type in listOf(EffectType.DRIVE, EffectType.DIST, EffectType.CHORUS, EffectType.DELAY)) {
            val pedal = PedalView(ctx)
            pedal.bind(type, true, type.defaultParams)
            save(pedal, "pedal-${type.id}", 900, 1500)
        }
    }

    @Test
    fun wholeApp() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val root = activity.window.decorView
        save(root, "app-effects", 1080, 2400)

        val nav = findNav(root)
        if (nav != null) {
            nav.getChildAt(1).performClick()
            save(root, "app-presets", 1080, 2400)
            nav.getChildAt(2).performClick()
            save(root, "app-settings", 1080, 2400)
            nav.getChildAt(0).performClick()
        }
    }

    private fun findNav(v: View): NavBar? {
        if (v is NavBar) return v
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                val r = findNav(v.getChildAt(i))
                if (r != null) return r
            }
        }
        return null
    }
}
