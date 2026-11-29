package com.altomedia.altomax.ui

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PedalSwipeTest {

    private fun swipe(pedal: PedalView, fromX: Float, toX: Float): Int {
        var dir = 0
        pedal.onSwipe = { dir = it }
        val t = SystemClock.uptimeMillis()
        pedal.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, fromX, 80f, 0))
        pedal.dispatchTouchEvent(MotionEvent.obtain(t, t + 20, MotionEvent.ACTION_MOVE, (fromX + toX) / 2f, 80f, 0))
        pedal.dispatchTouchEvent(MotionEvent.obtain(t, t + 40, MotionEvent.ACTION_MOVE, toX, 80f, 0))
        pedal.dispatchTouchEvent(MotionEvent.obtain(t, t + 60, MotionEvent.ACTION_UP, toX, 80f, 0))
        return dir
    }

    @Test
    fun swipeLeftSelectsNextAndSwipeRightSelectsPrevious() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val pedal = PedalView(ctx)
        pedal.measure(
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY)
        )
        pedal.layout(0, 0, 400, 600)

        assertEquals(1, swipe(pedal, 320f, 80f))
        assertEquals(-1, swipe(pedal, 80f, 320f))
    }
}
