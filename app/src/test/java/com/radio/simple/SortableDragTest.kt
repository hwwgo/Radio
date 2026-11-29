package com.radio.simple

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import com.radio.simple.data.Station
import com.radio.simple.ui.SortableStationList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 拖拽排序的交互测试：从列表中间长按一行，一路往上拖到屏幕外，
 * 松手后它应该已经在最前面。
 *
 * 这条用例是给「往下拖好好的、往上拖两下就断」那个 bug 收口的：
 * 手势原本挂在每一行上，向上拖时行被列表回收，手势跟着取消；
 * 挪到列表上之后，滚多远都不会断。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class SortableDragTest {

    @get:Rule
    val rule = createComposeRule()

    private val stations = (0 until 14).map {
        Station(id = "s$it", name = "电台$it", url = "http://example.com/$it.mp3")
    }

    /** 一行的步长 = 64dp 行高 + 10dp 间距，xhdpi 下 1dp = 2px */
    private val stepPx = 74 * 2

    @Test
    fun draggingUpKeepsGoingInsteadOfDropping() {
        var order: List<String>? = null
        rule.setContent {
            MaterialTheme {
                SortableStationList(
                    stations = stations,
                    onReorder = { order = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        val list = rule.onNodeWithTag("sort-list")
        // 按住第 6 行（下标 5）
        list.performTouchInput { down(Offset(center.x, 5 * stepPx + 40f)) }
        // 等长按判定
        rule.mainClock.advanceTimeBy(800)

        // 往上拖将近四行；不追求精确落点，只验证「向上拖不会被判成松手」
        repeat(8) {
            list.performTouchInput { moveBy(Offset(0f, -60f)) }
            rule.mainClock.advanceTimeByFrame()
        }
        list.performTouchInput { up() }
        rule.waitForIdle()

        val result = order
        assertNotNull("松手后必须提交一次新顺序", result)
        assertEquals("被拖的台不能凭空消失", stations.size, result!!.size)
        val to = result.indexOf("s5")
        assertTrue("向上拖了 3 行多，落点却在 $to", to <= 3)
    }

    @Test
    fun holdingInTheLowerHalfPagesForward() {
        var order: List<String>? = null
        rule.setContent {
            MaterialTheme {
                SortableStationList(
                    stations = stations,
                    onReorder = { order = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        val list = rule.onNodeWithTag("sort-list")
        list.performTouchInput { down(Offset(center.x, 2 * stepPx + 40f)) }
        rule.mainClock.advanceTimeBy(800)

        // 拖到下半屏，手指就不动了：页面应该自己往上翻，卡片一格一格往后走
        list.performTouchInput { moveBy(Offset(0f, 800f)) }
        rule.mainClock.advanceTimeByFrame()
        repeat(40) { rule.mainClock.advanceTimeByFrame() }
        list.performTouchInput { up() }
        rule.waitForIdle()

        val at = order!!.indexOf("s2")
        assertTrue("停在下半屏应该自动往后翻，落点却在 $at", at > 4)
    }

    @Test
    fun holdingInTheUpperHalfPagesBackward() {
        var order: List<String>? = null
        rule.setContent {
            MaterialTheme {
                SortableStationList(
                    stations = stations,
                    onReorder = { order = it },
                    modifier = Modifier.fillMaxSize(),
                    listState = rememberLazyListState(initialFirstVisibleItemIndex = 5),
                )
            }
        }

        val list = rule.onNodeWithTag("sort-list")
        // 第 8 行：列表先滚过 4 台，它正好落在视口第 4 格
        list.performTouchInput { down(Offset(center.x, 4 * stepPx + 40f)) }
        rule.mainClock.advanceTimeBy(800)

        // 拖到上半屏后松手不动：页面应该自己往下翻，卡片一格一格往前走
        list.performTouchInput { moveBy(Offset(0f, -400f)) }
        rule.mainClock.advanceTimeByFrame()
        repeat(40) { rule.mainClock.advanceTimeByFrame() }
        list.performTouchInput { up() }
        rule.waitForIdle()

        val at = order!!.indexOf("s8")
        assertTrue("停在上半屏应该自动往前翻，落点却在 $at", at < 8)
    }

    @Test
    fun theDraggedCardFollowsTheFingerInsteadOfFadingOut() {
        rule.setContent {
            MaterialTheme {
                SortableStationList(
                    stations = stations,
                    onReorder = { },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        val list = rule.onNodeWithTag("sort-list")
        var finger = 7 * stepPx + 40f
        list.performTouchInput { down(Offset(center.x, finger)) }
        rule.mainClock.advanceTimeBy(800)

        val firstTop = rule.onNodeWithTag("sort-drag-card").fetchSemanticsNode().boundsInRoot.top
        // 按下点到卡片顶的距离，之后卡片必须一直贴着这个偏移走
        val grab = finger - firstTop

        repeat(10) {
            finger -= 60f
            list.performTouchInput { moveBy(Offset(0f, -60f)) }
            rule.mainClock.advanceTimeByFrame()

            val cards = rule.onAllNodesWithTag("sort-drag-card").fetchSemanticsNodes()
            assertEquals("往上拖的时候手里必须还有那张卡片，不能只剩空气", 1, cards.size)
            assertEquals("落点空档也只能有一个", 1, rule.onAllNodesWithTag("sort-slot").fetchSemanticsNodes().size)
            assertEquals(
                "卡片要一直贴着手指走，不能跳、不能掉队",
                finger - grab,
                cards[0].boundsInRoot.top,
                2f,
            )
        }
    }

    @Test
    fun draggingDownStillWorks() {
        var order: List<String>? = null
        rule.setContent {
            MaterialTheme {
                SortableStationList(
                    stations = stations,
                    onReorder = { order = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        val list = rule.onNodeWithTag("sort-list")
        // 按住第 3 行（下标 2），往下拖三行多
        list.performTouchInput { down(Offset(center.x, 2 * stepPx + 40f)) }
        rule.mainClock.advanceTimeBy(800)
        repeat(8) {
            list.performTouchInput { moveBy(Offset(0f, 60f)) }
            rule.mainClock.advanceTimeByFrame()
        }
        list.performTouchInput { up() }
        rule.waitForIdle()

        val result = order
        assertNotNull("松手后必须提交一次新顺序", result)
        val to = result!!.indexOf("s2")
        assertTrue("向下拖了 3 行多，落点却在 $to", to >= 5)
    }

    /**
     * 长按第一行时，第二行不能顶上来。
     *
     * 被拖的那一行留在列表里占着第一格（画成空档），所以第二行应该还在原来的
     * 位置（一格 + 顶部内边距）。
     */
    @Test
    fun grabbingTheFirstRowKeepsTheRestInPlace() {
        rule.setContent {
            MaterialTheme {
                SortableStationList(
                    stations = stations,
                    onReorder = { },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        val list = rule.onNodeWithTag("sort-list")
        list.performTouchInput { down(Offset(center.x, 40f)) }
        rule.mainClock.advanceTimeBy(520)

        val secondTop = rule.onNodeWithTag("sort-row-s1").fetchSemanticsNode().boundsInRoot.top
        assertEquals("长按第一行，第二行应该留在原位", stepPx + 8f, secondTop, 2f)

        val slot = rule.onNodeWithTag("sort-slot").fetchSemanticsNode().boundsInRoot
        assertEquals("空档应该落在第一格", 8f, slot.top, 2f)

        list.performTouchInput { up() }
        rule.waitForIdle()
    }

    /**
     * 拖到第二名时，第三名必须完整露在卡片下面。
     *
     * 被拖的那一行留在列表里当空档，其他行按顺序让位，卡片浮在空档上。若把
     * 那一行从列表里摘掉，下面所有行会顶上来一格，第三名正好落到卡片背后 ——
     * 用户看到的就是「一张卡盖在列表上」，而不是「插进第二名」。
     */
    @Test
    fun draggingIntoTheSecondSlotLeavesTheThirdRowVisible() {
        rule.setContent {
            MaterialTheme {
                SortableStationList(
                    stations = stations,
                    onReorder = { },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        val list = rule.onNodeWithTag("sort-list")
        list.performTouchInput { down(Offset(center.x, 40f)) }
        rule.mainClock.advanceTimeBy(800)
        // 拖到第二格中心：空档跟着换到第二格，其他行让位
        list.performTouchInput { moveBy(Offset(0f, stepPx.toFloat())) }
        rule.mainClock.advanceTimeBy(400)

        val slot = rule.onNodeWithTag("sort-slot").fetchSemanticsNode().boundsInRoot
        val card = rule.onNodeWithTag("sort-drag-card").fetchSemanticsNode().boundsInRoot
        val second = rule.onNodeWithTag("sort-row-s1").fetchSemanticsNode().boundsInRoot
        val third = rule.onNodeWithTag("sort-row-s2").fetchSemanticsNode().boundsInRoot

        assertEquals("空档应该落在第二格", 8f + stepPx, slot.top, 2f)
        assertEquals("第二台应该让到第一格", 8f, second.top, 2f)
        assertEquals("第三台应该待在第三格，不能被顶上来", 8f + 2f * stepPx, third.top, 2f)
        assertTrue(
            "卡片不能压住第三名：卡片底 ${card.bottom}，第三名顶 ${third.top}",
            card.bottom <= third.top,
        )

        list.performTouchInput { up() }
        rule.waitForIdle()
    }

    @Test
    fun draggingUpAtTheEdgeScrollsToTheVeryTop() {
        var order: List<String>? = null
        rule.setContent {
            MaterialTheme {
                SortableStationList(
                    stations = stations,
                    onReorder = { order = it },
                    modifier = Modifier.fillMaxSize(),
                    // 先往下滚 4 台，上面才有空间可以自动滚。
                    // 列表第 0 项是一个 0 高的锚点，所以下标要比 working 多 1
                    listState = rememberLazyListState(initialFirstVisibleItemIndex = 5),
                )
            }
        }

        val list = rule.onNodeWithTag("sort-list")
        // 按住屏幕下半部分的第 11 行（下标 10）
        list.performTouchInput { down(Offset(center.x, 928f)) }
        rule.mainClock.advanceTimeBy(800)

        // 拖到上半屏、贴近顶部：页面该往下翻
        repeat(13) {
            list.performTouchInput { moveBy(Offset(0f, -60f)) }
            rule.mainClock.advanceTimeByFrame()
        }

        // 手指按住不动，让列表自己往上翻，一直翻到顶
        repeat(60) { rule.mainClock.advanceTimeByFrame() }

        // 翻到头之后手指再往上挪一点，越过第一行的中线，落点才是 0
        list.performTouchInput { moveBy(Offset(0f, -80f)) }
        rule.mainClock.advanceTimeByFrame()

        list.performTouchInput { up() }
        rule.waitForIdle()

        val result = order
        assertNotNull("松手后必须提交一次新顺序", result)
        assertEquals("被拖的台不能凭空消失", stations.size, result!!.size)
        assertEquals("按住不动应该能一路翻到最上面", 0, result.indexOf("s10"))
    }

    /**
     * 把卡片一路拖到列表最上面，列表不能自己往回窜。
     *
     * 以前被拖的那一行留在列表里，换到第 0 位时 LazyColumn 的滚动锚定要保住
     * 原来第一项的位置，把它顶到视口外；下一帧又发现第一项完全看不见，把整页
     * 拉回来。手指明明没动，画面先往上跳一格又往下掉一格 —— 就是「拖到
     * 调整顺序下面一点点，整页往上翻」那个现象。
     *
     * 这里逐帧看滚动位置：卡片在上半屏，页面只能往下翻，位置单调不增。
     * 一旦回头就说明那个跳又回来了。
     */
    @Test
    fun draggingToTheTopNeverYanksTheListBackwards() {
        val state = LazyListState()
        rule.setContent {
            MaterialTheme {
                SortableStationList(
                    stations = stations,
                    onReorder = { },
                    modifier = Modifier.fillMaxSize(),
                    listState = state,
                )
            }
        }

        val list = rule.onNodeWithTag("sort-list")
        list.performTouchInput { down(Offset(center.x, 3 * stepPx + 40f)) }
        rule.mainClock.advanceTimeBy(520)

        // 滚动位置换算成一个绝对值（格数 × 格距 + 偏移），只允许减小
        fun scrollPos() = state.firstVisibleItemIndex * stepPx + state.firstVisibleItemScrollOffset

        var prev = scrollPos()
        repeat(20) {
            list.performTouchInput { moveBy(Offset(0f, -40f)) }
            rule.mainClock.advanceTimeByFrame()
            val now = scrollPos()
            assertTrue("手指往上拖，列表却回头往上窜了：$prev -> $now", now <= prev + 1)
            prev = now
        }

        list.performTouchInput { up() }
        rule.waitForIdle()
    }
}
