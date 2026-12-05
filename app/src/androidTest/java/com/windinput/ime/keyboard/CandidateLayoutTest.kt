package com.windinput.ime.keyboard

import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class CandidateLayoutTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val metrics get() = inst.targetContext.resources.displayMetrics

    @Test
    fun normalLayoutAnchorsSecondCandidateToScreenWidth() {
        inst.runOnMainSync {
            val view = CandidateBarView(inst.targetContext)
            val picked = recordSelections(view)
            val width = maxOf(metrics.widthPixels, (320 * metrics.density).roundToInt())
            layout(view, width)
            val candidates = listOf("甲", "乙", "丙")

            for (count in 1..candidates.size) {
                view.setCandidates(candidates.take(count))
                val first = bounds(view, 0)
                assertEquals(0, first.left)
                if (count < 3) tap(view, width - 1f)
                assertTrue(picked.isEmpty())

                if (count > 1) assertEquals(metrics.widthPixels * 0.30f, bounds(view, 1).left.toFloat(), 1f)
                if (count == 3) assertEquals(width, bounds(view, 2).right)
                for (index in 0 until count) {
                    val current = bounds(view, index)
                    tap(view, current.exactCenterX())
                    if (index + 1 < count) {
                        val next = bounds(view, index + 1)
                        assertTrue(next.left > current.right)
                        tap(view, (current.right + next.left) / 2f)
                    }
                }
                assertEquals((0 until count).toList(), picked)
                picked.clear()
            }

            view.setCandidates(candidates.take(2))
            view.setCandidateSpacing(secondStartPercent = 42, oneHandGapPercent = 0)
            assertEquals(metrics.widthPixels * 0.42f, bounds(view, 1).left.toFloat(), 1f)
            view.setCandidateSpacing(secondStartPercent = 0, oneHandGapPercent = 100)
            assertEquals(bounds(view, 0).right, bounds(view, 1).left)
        }
    }

    @Test
    fun oneHandGapUsesKeyboardWidthAndShrinksToKeepCandidatesVisible() {
        inst.runOnMainSync {
            val view = CandidateBarView(inst.targetContext)
            val picked = recordSelections(view)
            val width = (260 * metrics.density).roundToInt()
            layout(view, width)
            view.setCandidates(listOf("甲", "乙"))
            view.oneHanded = true

            val first = bounds(view, 0)
            val second = bounds(view, 1)
            assertEquals(0, first.left)
            assertEquals(width * 0.20f, (second.left - first.right).toFloat(), 1f)
            tap(view, (first.right + second.left) / 2f)
            tap(view, second.exactCenterX())
            tap(view, first.exactCenterX())
            assertEquals(listOf(1, 0), picked)

            view.setCandidateSpacing(secondStartPercent = 0, oneHandGapPercent = 35)
            assertEquals(width * 0.35f, (bounds(view, 1).left - first.right).toFloat(), 1f)
            view.setCandidateSpacing(secondStartPercent = 100, oneHandGapPercent = 0)
            assertEquals(first.right, bounds(view, 1).left)

            val narrowWidth = first.width() + second.width() + (6 * metrics.density).roundToInt()
            layout(view, narrowWidth)
            view.setCandidateSpacing(secondStartPercent = 30, oneHandGapPercent = 100)
            assertFalse(view.needsExpansion(narrowWidth))
            assertEquals(narrowWidth, bounds(view, 1).right)
            assertEquals(first.right, bounds(view, 0).right)
            assertTrue(bounds(view, 1).left >= bounds(view, 0).right)

            layout(view, width)
            view.setCandidates(listOf("甲"))
            assertEquals(0, bounds(view, 0).left)
            assertTrue(bounds(view, 0).right < width / 2)
        }
    }

    @Test
    fun narrowViewportScrollsInOriginalOrderAndKeepsLongWordsReachable() {
        inst.runOnMainSync {
            val view = CandidateBarView(inst.targetContext)
            val picked = recordSelections(view)
            val items = listOf("长词", "甲", "乙", "丙", "丁", "戊", "己", "庚")
            val narrowWidth = (120 * metrics.density).roundToInt()
            layout(view, narrowWidth)
            view.oneHanded = true
            view.setCandidates(items)

            assertTrue(view.needsExpansion(narrowWidth))
            assertEquals(0, bounds(view, 0).left)
            assertEquals(bounds(view, 0).right, bounds(view, 1).left)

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
            assertTrue(view.needsExpansion(narrowWidth))
            assertEquals(0, bounds(view, 0).left)
            assertEquals(narrowWidth, bounds(view, 0).right)
        }
    }

    @Test
    fun idleMenuAndCandidateExpansionHaveSeparateVisibleStates() {
        inst.runOnMainSync {
            val actions = mutableListOf<String>()
            val view = BarView(inst.targetContext, object : CandidateBarView.Listener {
                override fun onCandidateSelected(index: Int) = Unit
            }, object : BarView.Listener {
                override fun onOpenQuickPanel() { actions += "menu" }
                override fun onToggleExpanded() { actions += "expand" }
                override fun onNeedMoreCandidates() = Unit
                override fun onPasteSuggestion(text: String) = Unit
            })
            val width = (320 * metrics.density).roundToInt()
            layout(view, width)
            val menu = visibleButtons(view).single()
            assertEquals("快捷功能", menu.contentDescription)
            assertTrue(menu.left > width / 2)
            menu.performClick()

            view.setCandidateFrame(listOf("甲", "乙"), "b", "", 1, 1)
            layout(view, width)
            assertTrue(visibleButtons(view).isEmpty())
            assertEquals(width, view.candidateBar.width)

            view.setCandidateFrame(listOf("长".repeat(30), "乙"), "b", "", 1, 1)
            layout(view, width)
            val expand = visibleButtons(view).single()
            assertEquals("展开候选", expand.contentDescription)
            assertFalse(expand === menu)
            expand.performClick()
            assertEquals(listOf("menu", "expand"), actions)

            view.setCandidateFrame(listOf("甲", "乙"), "b", "", 1, 1)
            layout(view, width)
            assertTrue(visibleButtons(view).isEmpty())
            assertEquals(width, view.candidateBar.width)
        }
    }

    private fun visibleButtons(view: View): List<View> = when {
        view.visibility != View.VISIBLE -> emptyList()
        view is ViewGroup -> (0 until view.childCount).flatMap { visibleButtons(view.getChildAt(it)) }
        view.isClickable -> listOf(view)
        else -> emptyList()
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

    private fun layout(view: View, width: Int) {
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
