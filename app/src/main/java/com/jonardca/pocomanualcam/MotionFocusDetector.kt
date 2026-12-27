package com.jonardca.pocomanualcam

import android.graphics.Rect
import android.media.Image
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Lightweight motion detector (Y-plane frame diff). No AI.
 * Returns Pair(previewBox in 320x240 space, sensorBox in active-array space).
 */
class MotionFocusDetector(
    private val diffThreshold: Int = 28,
    private val minChangedPixels: Int = 40,
    private val cooldownMs: Long = 450L
) {
    private var previousFrameY: ByteArray? = null
    private var lastDetectTime = 0L

    fun reset() {
        previousFrameY = null
        lastDetectTime = 0L
    }

    /**
     * @param image YUV_420_888 low-res frame (e.g. 320x240)
     * @param activeCropRegion current SCALER_CROP_REGION (sensor space), or null = full sensor
     * @param sensorArraySize SENSOR_INFO_ACTIVE_ARRAY_SIZE (required for mapping to sensor)
     */
    fun processFrame(
        image: Image,
        activeCropRegion: Rect? = null,
        sensorArraySize: Rect? = null
    ): Pair<Rect, Rect>? {
        val now = System.currentTimeMillis()
        if (now - lastDetectTime < cooldownMs) return null

        val width = image.width
        val height = image.height
        if (width <= 0 || height <= 0) return null

        val yPlane = image.planes[0]
        val yBuffer = yPlane.buffer.duplicate()
        val rowStride = yPlane.rowStride

        val currentFrameY = ByteArray(width * height)
        for (row in 0 until height) {
            yBuffer.position(row * rowStride)
            yBuffer.get(currentFrameY, row * width, width)
        }

        val prevY = previousFrameY
        previousFrameY = currentFrameY
        if (prevY == null || prevY.size != currentFrameY.size) return null

        // Global motion estimate (phone shake) via 4x4 grid averages
        val gridCols = 4
        val gridRows = 4
        val cellW = width / gridCols
        val cellH = height / gridRows
        var cellsMoved = 0
        for (gy in 0 until gridRows) {
            for (gx in 0 until gridCols) {
                var sum = 0L
                var count = 0
                val x0 = gx * cellW
                val y0 = gy * cellH
                val x1 = if (gx == gridCols - 1) width else x0 + cellW
                val y1 = if (gy == gridRows - 1) height else y0 + cellH
                for (y in y0 until y1 step 2) {
                    val rowOff = y * width
                    for (x in x0 until x1 step 2) {
                        sum += abs((currentFrameY[rowOff + x].toInt() and 0xFF) - (prevY[rowOff + x].toInt() and 0xFF))
                        count++
                    }
                }
                if (count > 0 && sum / count > diffThreshold) cellsMoved++
            }
        }
        // Whole frame shaking → ignore
        if (cellsMoved >= 12) return null

        var minX = width
        var minY = height
        var maxX = 0
        var maxY = 0
        var changed = 0

        // Sample every 2px for speed
        for (y in 0 until height step 2) {
            val rowOff = y * width
            for (x in 0 until width step 2) {
                val d = abs((currentFrameY[rowOff + x].toInt() and 0xFF) - (prevY[rowOff + x].toInt() and 0xFF))
                if (d > diffThreshold) {
                    changed++
                    if (x < minX) minX = x
                    if (y < minY) minY = y
                    if (x > maxX) maxX = x
                    if (y > maxY) maxY = y
                }
            }
        }

        if (changed < minChangedPixels) return null
        if (maxX <= minX || maxY <= minY) return null

        // Expand box a bit
        val pad = 6
        minX = max(0, minX - pad)
        minY = max(0, minY - pad)
        maxX = min(width - 1, maxX + pad)
        maxY = min(height - 1, maxY + pad)

        val previewBox = Rect(minX, minY, maxX, maxY)

        // Map preview box → sensor active array (respecting digital crop)
        val sensorFull = sensorArraySize ?: Rect(0, 0, width, height)
        val crop = activeCropRegion ?: sensorFull

        val scaleX = crop.width().toFloat() / width
        val scaleY = crop.height().toFloat() / height

        val sLeft = (crop.left + minX * scaleX).toInt().coerceIn(sensorFull.left, sensorFull.right - 1)
        val sTop = (crop.top + minY * scaleY).toInt().coerceIn(sensorFull.top, sensorFull.bottom - 1)
        val sRight = (crop.left + maxX * scaleX).toInt().coerceIn(sLeft + 1, sensorFull.right)
        val sBottom = (crop.top + maxY * scaleY).toInt().coerceIn(sTop + 1, sensorFull.bottom)

        val sensorBox = Rect(sLeft, sTop, sRight, sBottom)
        lastDetectTime = now
        return Pair(previewBox, sensorBox)
    }
}
