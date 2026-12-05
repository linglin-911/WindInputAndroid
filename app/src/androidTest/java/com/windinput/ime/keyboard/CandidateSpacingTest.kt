package com.windinput.ime.keyboard

import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class CandidateSpacingTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val metrics get() = inst.targetContext.resources.displayMetrics

    @Test
    fun shortCandidatesShareTouchAndAccessibilityBounds() {
        inst.runOnMainSync {
            val view = CandidateBarView(inst.targetContext)
            val picked = recordSelections(view)
            layout(view, maxOf(metrics.widthPixels, (400 * metrics.density).roundToInt()))
            val candidates = listOf("甲", "乙", "丙", "丁")

            for (count in 1..candidates.size) {
                view.setCandidates(candidates.take(count))
                val first = bounds(view, 0)
                assertEquals(metrics.widthPixels * 0.33f, first.left.toFloat(), 1f)
                tap(view, first.left / 2f)
                assertTrue(picked.isEmpty())

                for (index in 0 until count) {
                    val current = bounds(view, index)
                    tap(view, current.exactCenterX())
                    if (index + 1 < count) {
                        val next = bounds(view, index + 1)
                        assertEquals(8f * metrics.density, (next.left - current.right).toFloat(), 1f)
                        tap(view, (current.right + next.left) / 2f)
                    }
                }
                assertEquals((0 until count).toList(), picked)
                picked.clear()
            }

            view.setCandidateSpacing(startPercent = 0, gapDp = 0)
            assertEquals(0, bounds(view, 0).left)
            assertEquals(bounds(view, 0).right, bounds(view, 1).left)
            tap(view, bounds(view, 1).exactCenterX())
            assertEquals(listOf(1), picked)
        }
    }

    @Test
    fun narrowViewportKeepsFullPrefixAndScrolledTapsUseOriginalIndices() {
        inst.runOnMainSync {
            val view = CandidateBarView(inst.targetContext)
            val picked = recordSelections(view)
            val items = listOf("长词", "甲", "乙", "丙", "丁", "戊", "己", "庚")
            layout(view, metrics.widthPixels)
            view.setCandidateSpacing(startPercent = 0, gapDp = 8)
            view.setCandidates(items)
            val narrowWidth = bounds(view, 1).right + (5 * metrics.density).roundToInt()
            layout(view, narrowWidth)
            view.setCandidateSpacing(startPercent = 33, gapDp = 8)

            assertEquals(5f * metrics.density, bounds(view, 0).left.toFloat(), 2f)
            assertEquals(narrowWidth, bounds(view, 1).right)

            // 慢拖一屏，避免惯性干扰落点。
            send(view, MotionEvent.ACTION_DOWN, narrowWidth - 1f, 0)
            send(view, MotionEvent.ACTION_MOVE, 0f, 1_000)
            send(view, MotionEvent.ACTION_UP, 0f, 2_000)
            assertTrue(picked.isEmpty())
            val visible = (2 until items.size).first { index ->
                val rect = bounds(view, index)
                rect.left > 0 && rect.right < narrowWidth && !rect.isEmpty
            }
            tap(view, bounds(view, visible).exactCenterX())
            assertEquals(listOf(visible), picked)

            view.setCandidates(listOf("很长的候选词很长的候选词"))
            assertEquals(0, bounds(view, 0).left)
            assertEquals(narrowWidth, bounds(view, 0).right)
        }
    }

    private fun recordSelections(view: CandidateBarView): MutableList<Int> {
        val picked = mutableListOf<Int>()
        view.listener = object : CandidateBarView.Listener {
            override fun onCandidateSelected(index: Int) {
                picked += index
            }
        }
        return picked
    }

    private fun layout(view: CandidateBarView, width: Int) {
        val height = (44 * metrics.density).roundToInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, width, height)
    }

    private fun bounds(view: CandidateBarView, index: Int): Rect {
        val node = view.accessibilityNodeProvider!!.createAccessibilityNodeInfo(index)!!
        return Rect().also(node::getBoundsInParent)
    }

    private fun tap(view: CandidateBarView, x: Float) {
        send(view, MotionEvent.ACTION_DOWN, x, 0)
        send(view, MotionEvent.ACTION_UP, x, 50)
    }

    private fun send(view: CandidateBarView, action: Int, x: Float, at: Long) {
        val event = MotionEvent.obtain(0, at, action, x, view.height / 2f, 0)
        try {
            view.onTouchEvent(event)
        } finally {
            event.recycle()
        }
    }
}
