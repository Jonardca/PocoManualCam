package com.jonardca.pocomanualcam

import android.graphics.Rect
import android.media.Image
import kotlin.math.abs

/**
 * Tuned motion detection – less sensitive, rejects full-frame noise.
 */
class MotionFocusDetector(
    private val sensorArraySize: Rect,
    private val sensitivityThreshold: Int = 50,      // was 35 → higher = less sensitive
    private val minChangedPixels: Int = 30,          // was 12
    private val maxChangedPixels: Int = 900          // was 2500 → reject huge areas
) {
    private var previousFrameY: ByteArray? = null
    private var lastTriggerTime = 0L
    private val cooldownMs = 700L                    // was 400

    fun processFrame(image: Image, activeCropRegion: Rect? = null): Pair<Rect, Rect>? {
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

        var minX = width
        var minY = height
        var maxX = 0
        var maxY = 0
        var changedCount = 0

        for (y in 0 until height step 2) {
            val rowOffset = y * width
            for (x in 0 until width step 2) {
                val idx = rowOffset + x
                val diff = abs((currentFrameY[idx].toInt() and 0xFF) - (prevY[idx].toInt() and 0xFF))
                if (diff > sensitivityThreshold) {
                    changedCount++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        // Reject too little or too much motion (full screen noise)
        if (changedCount !in minChangedPixels..maxChangedPixels) return null

        // Reject boxes that cover almost the entire frame
        val boxArea = (maxX - minX) * (maxY - minY)
        val frameArea = width * height
        if (boxArea > frameArea * 0.45f) return null

        val now = System.currentTimeMillis()
        if (now - lastTriggerTime < cooldownMs) return null
        lastTriggerTime = now

        val padX = (width * 0.06f).toInt()
        val padY = (height * 0.06f).toInt()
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
