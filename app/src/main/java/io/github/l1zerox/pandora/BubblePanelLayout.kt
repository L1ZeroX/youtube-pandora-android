package io.github.l1zerox.pandora

internal data class BubbleWindowRect(val x: Int, val y: Int, val width: Int, val height: Int)

internal fun placeBubblePanel(
    width: Int, height: Int, bubble: BubbleWindowRect,
    preferredWidth: Int, preferredHeight: Int, gap: Int
): BubbleWindowRect {
    val edge = minOf(gap, (width - 1) / 2, (height - 1) / 2)
    val right = width - edge
    val bottom = height - edge
    val w = minOf(preferredWidth, right - edge)
    val h = minOf(preferredHeight, bottom - edge)
    val x = (bubble.x + (bubble.width - w) / 2).coerceIn(edge, right - w)
    val y = (bubble.y + (bubble.height - h) / 2).coerceIn(edge, bottom - h)
    val below = bubble.y + bubble.height + gap
    val aboveH = minOf(h, bubble.y - gap - edge)
    val after = bubble.x + bubble.width + gap
    val beforeW = minOf(w, bubble.x - gap - edge)
    val candidates = listOf(
        BubbleWindowRect(x, below, w, minOf(h, bottom - below)),
        BubbleWindowRect(x, bubble.y - gap - aboveH, w, aboveH),
        BubbleWindowRect(after, y, minOf(w, right - after), h),
        BubbleWindowRect(bubble.x - gap - beforeW, y, beforeW, h)
    )
    // Favor both readable lines and enough vertical space to operate the scroll view.
    return candidates.filter { it.width > 0 && it.height > 0 }.maxWithOrNull(
        compareBy<BubbleWindowRect> { minOf(it.width.toFloat() / w, it.height.toFloat() / h) }
            .thenBy { it.width.toLong() * it.height }
    ) ?: BubbleWindowRect(x, y, w, h)
}
