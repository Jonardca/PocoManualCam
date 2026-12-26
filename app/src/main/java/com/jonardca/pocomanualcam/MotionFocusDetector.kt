package com.jonardca.pocomanualcam

import android.graphics.Rect
import android.media.Image
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Improved motion detector:
 * - Rejects global shake (phone movement)
 * - Detects small objects (distant plane/bird)
 * - Accepts medium objects (motorcycle / wildlife)
 */
class MotionFocusDetector(
    private val sensorArraySize: Rect,
    private val sensitivityThreshold: Int = 42,
    private val minChangedPixels: Int = 8,       // allow very small objects
    private val maxChangedPixels: Int = 1200,
    private val maxBoxAreaRatio: Float = 0.35f,  // reject almost-full-frame
    private val minBoxAreaRatio: Float = 0.0008f // \~1x1 to few mm on screen
) {
    private var previousFrameY: ByteArray? = null
    private var lastTriggerTime = 0L
    private val cooldownMs = 450L

    fun processFrame(image: Image, activeCropRegion: Rect? = null, sensorArraySize: Rect? = null): Pair<Rect, Rect>? {
        val width = image.width
        val height = image.height
        val yPlane = image.planes[0]
        val yBuffer = yPlane.buffer
        val rowStride = yPlane.rowStride

        val currentFrameY = ByteArray(width * height)
        for (row in 0 until height) {
            yBuffer.position(row * rowStride)
            yBuffer.get(currentFrameY, row * width, width)
        }

        val prevY = previousFrameY
        previousFrameY = currentFrameY
        if (prevY == null || prevY.size != currentFrameY.size) return null

        // Grid for shake detection (4x4 regions)
        val gridCols = 4
        val gridRows = 4
        val cellW = width / gridCols
        val cellH = height / gridRows
        val cellChanges = IntArray(gridCols * gridRows)

        var minX = width
        var minY = height
        var maxX = 0
        var maxY = 0
        var changedCount = 0

        for (y in 0 until height step 2) {
            val rowOffset = y * width
            val gridRow = (y / cellH).coerceIn(0, gridRows - 1)
            for (x in 0 until width step 2) {
                val idx = rowOffset + x
                val diff = abs((currentFrameY[idx].toInt() and 0xFF) - (prevY[idx].toInt() and 0xFF))
                if (diff > sensitivityThreshold) {
                    changedCount++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y

                    val gridCol = (x / cellW).coerceIn(0, gridCols - 1)
                    cellChanges[gridRow * gridCols + gridCol]++
                }
            }
        }

        if (changedCount !in minChangedPixels..maxChangedPixels) return null

        // --- Shake / global motion rejection ---
        // If many grid cells have significant change → whole frame moving (phone shake)
        var activeCells = 0
        val cellThreshold = max(3, changedCount / 20)
        for (c in cellChanges) {
            if (c >= cellThreshold) activeCells++
        }
        // If change is spread across ≥ 10 of 16 cells → treat as shake
        if (activeCells >= 10) return null

        val boxW = maxX - minX
        val boxH = maxY - minY
        if (boxW <= 1 || boxH <= 1) return null

        val boxArea = boxW * boxH
        val frameArea = width * height
        val areaRatio = boxArea.toFloat() / frameArea

        // Too big (almost full screen) or impossibly tiny
        if (areaRatio > maxBoxAreaRatio || areaRatio < minBoxAreaRatio) return null

        // Prefer compact objects: reject very thin full-width strips (often shake artifacts)
        if (boxW > width * 0.85f && boxH < height * 0.15f) return null
        if (boxH > height * 0.85f && boxW < width * 0.15f) return null

        val now = System.currentTimeMillis()
        if (now - lastTriggerTime < cooldownMs) return null
        lastTriggerTime = now

        // Padding proportional to box size (smaller pad for small objects)
        val padX = max(2, (boxW * 0.15f).toInt())
        val padY = max(2, (boxH * 0.15f).toInt())
        val boxLeft = (minX - padX).coerceAtLeast(0)
        val boxTop = (minY - padY).coerceAtLeast(0)
        val boxRight = (maxX + padX).coerceAtMost(width)
        val boxBottom = (maxY + padY).coerceAtMost(height)

        val previewBox = Rect(boxLeft, boxTop, boxRight, boxBottom)

        val targetRegion = activeCropRegion ?: sensorArraySize
        val scaleX = targetRegion.width().toFloat() / width.toFloat()
        val scaleY = targetRegion.height().toFloat() / height.toFloat()

        val sensorBox = Rect(
            (targetRegion.left + boxLeft * scaleX).toInt().coerceIn(targetRegion.left, targetRegion.right - 1),
            (targetRegion.top + boxTop * scaleY).toInt().coerceIn(targetRegion.top, targetRegion.bottom - 1),
            (targetRegion.left + boxRight * scaleX).toInt().coerceIn(targetRegion.left + 1, targetRegion.right),
            (targetRegion.top + boxBottom * scaleY).toInt().coerceIn(targetRegion.top + 1, targetRegion.bottom)
        )

        return Pair(previewBox, sensorBox)
    }

    fun reset() {
        previousFrameY = null
        lastTriggerTime = 0L
    }
}
