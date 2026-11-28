package com.radio.simple

import com.radio.simple.ui.autoScrollDelta
import com.radio.simple.ui.swapTargetIndex
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拖拽排序的两块纯计算：
 * 一是「卡片该落在第几格」，二是「卡片停在哪半屏时页面翻多少」。
 * 界面画得好不好另说，落点算错就是拖不动、乱跳。
 */
class ReorderTest {

    private fun assertOffset(expected: Float, actual: Float) =
        assertEquals(expected.toDouble(), actual.toDouble(), 0.01)

    /** 行高 64、间距 10，一格 74；空档在第 3 格时它的顶边是 3 * 74 */
    private val rowHeight = 64f
    private val step = 74f
    private val holeTop = 3 * step

    /** 卡片中心正好压在空档中心时的位置 */
    private val restingCenter = holeTop + rowHeight / 2f

    private fun target(center: Float, from: Int = 3, last: Int = 9) =
        swapTargetIndex(from, holeTop, center, rowHeight, step, last)

    // ---- 落点 ----

    @Test
    fun staysPutWhileTheCardIsOverItsOwnSlot() {
        assertEquals(3, target(restingCenter))
        assertEquals(3, target(restingCenter - step / 2f + 2f))
        assertEquals(3, target(restingCenter + step / 2f - 2f))
    }

    @Test
    fun crossingTheMidpointMovesOneSlotUp() {
        assertEquals(2, target(restingCenter - step / 2f - step * 0.15f - 1f))
    }

    @Test
    fun crossingTheMidpointMovesOneSlotDown() {
        assertEquals(4, target(restingCenter + step / 2f + step * 0.15f + 1f))
    }

    @Test
    fun onlyOneSlotPerStep() {
        // 一次只换一格：手指猛滑也不能连跳，否则其他行的让位动画会被跳过，
        // 看着就是「哗」地一下甩到底
        assertEquals(2, target(restingCenter - 3 * step, from = 3))
        assertEquals(4, target(restingCenter + 5 * step, from = 3, last = 9))
        // 一路追上去：每帧一格，四帧走到位
        var index = 6
        var top = 6 * step
        repeat(4) {
            index = swapTargetIndex(index, top, 0f, rowHeight, step, lastIndex = 9)
            top -= step
        }
        assertEquals(2, index)
    }

    @Test
    fun cannotLeaveTheListBounds() {
        // 已经在第一格，卡片再往上也还是第一格；最后一格同理
        assertEquals(0, target(-10_000f, from = 0))
        assertEquals(9, target(10_000f, from = 9, last = 9))
    }

    @Test
    fun holeOutsideTheViewportStillWorks() {
        // 空档被滚到视口上方（顶边是负数）时，按格距算出来的中心仍然有效，
        // 不能因为「看不见」就不换位
        // 空档在第 2 格，但整个已经被滚到视口上方（顶边 -74）；
        // 卡片中心再往上一点，仍然应该换到第 1 格
        assertEquals(1, swapTargetIndex(2, -step, -step + rowHeight / 2f - 100f, rowHeight, step, 9))
    }

    @Test
    fun degenerateParametersKeepTheCurrentSlot() {
        // 只有一格、或者格距算成 0（还没测量完）时不要乱动
        assertEquals(0, swapTargetIndex(0, 0f, 500f, rowHeight, step, lastIndex = 0))
        assertEquals(3, swapTargetIndex(3, holeTop, 500f, rowHeight, step = 0f, lastIndex = 9))
    }

    // ---- 自动翻页 ----

    /** 视口 0..1000（中线 500），满速每帧 12，中线两侧 8% 死区 */
    private fun scroll(pointerY: Float) =
        autoScrollDelta(pointerY, viewportStart = 0f, viewportEnd = 1000f, maxPerFrame = 12f)

    @Test
    fun staysStillAroundTheMiddle() {
        assertOffset(0f, scroll(500f))
        // 死区边界上也别动，否则手指停在中线附近会来回滚
        assertOffset(0f, scroll(460f))
        assertOffset(0f, scroll(540f))
    }

    @Test
    fun lowerHalfPagesForward() {
        // 下半屏：页面往上翻（内容上移），越靠底越快
        assertOffset(12f, scroll(1000f))
        assertOffset(12f, scroll(5000f))
        val a = scroll(700f)
        val b = scroll(900f)
        assertTrue("越靠底部应该越快：$a vs $b", b > a && a > 0f)
    }

    @Test
    fun upperHalfPagesBackward() {
        // 上半屏：页面往下翻（内容下移），越靠顶越快
        assertOffset(-12f, scroll(0f))
        assertOffset(-12f, scroll(-5000f))
        val a = scroll(300f)
        val b = scroll(100f)
        assertTrue("越靠顶部应该越快：$a vs $b", b < a && a < 0f)
    }

    @Test
    fun speedIsContinuousAcrossTheMiddle() {
        // 跨过中线时速度要连续地由负转正，不能一边满速一边 0
        assertTrue(scroll(455f) <= 0f)
        assertTrue(scroll(545f) >= 0f)
        assertTrue(abs(scroll(455f)) < 2f)
        assertTrue(abs(scroll(545f)) < 2f)
    }

    @Test
    fun degenerateParametersDoNothing() {
        // 视口高度或速度是 0 时直接不滚，别产生 NaN
        assertEquals(0f, autoScrollDelta(0f, 0f, 0f, maxPerFrame = 12f), 0f)
        assertEquals(0f, autoScrollDelta(0f, 0f, 1000f, maxPerFrame = 0f), 0f)
    }
}
