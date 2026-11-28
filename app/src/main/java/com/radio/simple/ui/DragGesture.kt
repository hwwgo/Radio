package com.radio.simple.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 长按拖动，挂在滚动容器上。
 *
 * 为什么不直接用 `detectDragGesturesAfterLongPress`：它按 Main 通道收事件，
 * 而列表自己的 `scrollable` 在同一个节点上、位置更靠内，会先把移动事件
 * 吃掉去滚列表 —— 实测 onDragStart 能触发，onDrag 一个都收不到。
 * 这里改成 **Initial 通道**：事件从外往里派发，我们先拿到并 consume，
 * 列表就不会跟着手指滚，滚动完全交给调用方的边缘自动滚动。
 *
 * 另一个原因是手势挂在列表而不是某一行上：拖到边缘时行会被 `LazyColumn`
 * 回收，行上的手势节点跟着消失，拖动会被当成取消 —— 表现就是「往上拖两下
 * 就松手了，得重新长按」。
 *
 * @param onStart 长按成立时回调，参数是按下点在容器坐标里的位置；
 *   返回 false 表示这里不该拖（比如按在列表底下的空白处），
 *   后面的移动事件就不再拦截，列表照常滚动
 * @param onDrag 拖动中回调，参数是当前手指位置（容器坐标）。只给位置不给位移：
 *   卡片落在哪、要不要换格，都能由「手在哪」和「空档在哪」直接算出来，
 *   再维护一份累计位移只会多一个会漂的状态
 * @param onEnd 手指抬起，正常结束
 * @param onCancel 被系统打断（来电、切后台、手势被抢）
 */
internal suspend fun PointerInputScope.detectLongPressDrag(
    onStart: (Offset) -> Boolean,
    onDrag: (position: Offset) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)

        // 长按判定：按住超过系统长按时长且没挪出触摸阈值。
        // 中途挪动或抬手都算「不是拖动」，事件一个不碰，留给列表自己滚。
        val heldStill = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            var still = true
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed) {
                    still = false
                    break
                }
                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                    still = false
                    break
                }
            }
            still
        }
        // null = 超时：一直按住没动，这才是长按；false = 中途动了或抬手了
        if (heldStill == false) return@awaitEachGesture

        if (!onStart(down.position)) return@awaitEachGesture
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                // 吃掉移动事件：列表不许跟着手指滚，滚多少由自动滚动决定
                change.consume()
                onDrag(change.position)
            }
            onEnd()
        } catch (e: CancellationException) {
            onCancel()
            throw e
        }
    }
}
