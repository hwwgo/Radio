package com.radio.simple.ui

import kotlin.math.abs

/**
 * 卡片这一步该落在第几格。
 *
 * 一次只换一格。不是一次算到最终位置 —— 那样手指猛滑一下、或者读到的
 * 空档位置还是上一帧的，就会「哗」地连跳好几格，看着像被直接甩到底，
 * 中间的让位动画全被跳过了。一格一格换，其他行才有时间慢慢让开。
 *
 * 阈值是「两格中线再往外一点」：卡片中心越过空档和邻居的中线就换。
 * 比「越过邻居中心」早半格，靠近上方 / 下方时就开始翻，不用顶到边。
 * 那 15% 的余量是为了换完之后不会立刻满足反向条件，否则两格之间会每帧
 * 来回翻。
 *
 * @param from 空档当前所在下标
 * @param holeTop 空档在视口里的顶边
 * @param cardCenter 卡片中心在视口里的纵坐标
 * @param rowHeight 卡片高度
 * @param step 相邻两格的间距（行高 + 行间空白）
 * @param lastIndex 列表最后一个下标
 */
internal fun swapTargetIndex(
    from: Int,
    holeTop: Float,
    cardCenter: Float,
    rowHeight: Float,
    step: Float,
    lastIndex: Int,
): Int {
    if (step <= 0f || lastIndex <= 0) return from
    val holeCenter = holeTop + rowHeight / 2f
    val threshold = step / 2f + step * 0.15f
    return when {
        cardCenter < holeCenter - threshold && from > 0 -> from - 1
        cardCenter > holeCenter + threshold && from < lastIndex -> from + 1
        else -> from
    }
}

/**
 * 这一帧列表该滚多少像素（向下为正，向上为负）。
 *
 * 分界线是**列表视口的中线**，不是靠近边缘的一条窄带：
 *
 * - 卡片停在**下半屏**：页面往上翻（内容上移，露出后面的行），越靠底部越快
 * - 卡片停在**上半屏**：页面往下翻（内容下移，露出前面的行），越靠顶部越快
 * - 正好在中线附近：不滚，留一小段死区，免得手指在中线上轻微抖动就来回滚
 *
 * 速度是线性的：中线为 0，贴到上 / 下边缘才是满速。这样「靠近了就慢慢翻、
 * 越靠边越快」，不会一离开中线就窜出去。
 *
 * @param pointerY 手指在视口里的纵坐标（不是相对某一行的位移）
 * @param viewportStart 可视区域上边界
 * @param viewportEnd 可视区域下边界
 * @param maxPerFrame 满速时每帧的滚动量
 * @param deadZone 中线两侧不滚动的比例（0..1，相对于半屏高度）
 */
internal fun autoScrollDelta(
    pointerY: Float,
    viewportStart: Float,
    viewportEnd: Float,
    maxPerFrame: Float,
    deadZone: Float = 0.08f,
): Float {
    val half = (viewportEnd - viewportStart) / 2f
    if (half <= 0f || maxPerFrame <= 0f) return 0f
    val offset = (pointerY - (viewportStart + half)) / half
    val zone = deadZone.coerceIn(0f, 0.9f)
    val strength = (abs(offset) - zone) / (1f - zone)
    if (strength <= 0f) return 0f
    val speed = maxPerFrame * strength.coerceIn(0f, 1f)
    return if (offset > 0f) speed else -speed
}
