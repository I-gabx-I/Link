package com.example.link.device

import kotlin.math.roundToInt

internal data class BubbleBounds(val width: Int, val height: Int, val bubble: Int, val pad: Int) {
    private val left = minOf(pad, maxOf(width - bubble, 0))
    private val top = minOf(pad, maxOf(height - bubble, 0))
    private val right = maxOf(left, width - bubble - pad)
    private val bottom = maxOf(top, height - bubble - pad)

    fun clampX(x: Int) = x.coerceIn(left, right)
    fun clampY(y: Int) = y.coerceIn(top, bottom)
    fun edgeX(rightSide: Boolean) = if (rightSide) right else left
    fun isRightSide(x: Int) = x >= left + (right - left) / 2
    fun restoreY(heightRatio: Float) = top + ((bottom - top) * heightRatio.coerceIn(0f, 1f)).roundToInt()
    fun heightRatio(y: Int) = if (bottom == top) .5f else (clampY(y) - top).toFloat() / (bottom - top)
}
