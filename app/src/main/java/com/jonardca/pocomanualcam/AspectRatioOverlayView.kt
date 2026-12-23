package com.jonardca.pocomanualcam

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

class AspectRatioOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var isFourFiveEnabled: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    /** Pixels to skip at top (height of top tools bar) so guide is only on visible preview */
    var topInsetPx: Float = 0f
        set(value) {
            field = value.coerceAtLeast(0f)
            invalidate()
        }

    /** Optional bottom inset (controls / bottom bar) */
    var bottomInsetPx: Float = 0f
        set(value) {
            field = value.coerceAtLeast(0f)
            invalidate()
        }

    private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#99000000")
        style = Paint.Style.FILL
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CCFFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * resources.displayMetrics.density
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#66FFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = 1f * resources.displayMetrics.density
    }
    private val facePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00E676")
        style = Paint.Style.STROKE
        strokeWidth = 2f * resources.displayMetrics.density
    }
    private val faceFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2200E676")
        style = Paint.Style.FILL
    }

    private val faceBoxes = mutableListOf<RectF>()

    fun updateFaceBoxes(boxes: List<RectF>) {
        faceBoxes.clear()
        faceBoxes.addAll(boxes)
        postInvalidateOnAnimation()
    }

    fun clearFaceBoxes() {
        faceBoxes.clear()
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // Visible preview rect (below top tools, above bottom chrome if set)
        val visTop = topInsetPx.coerceIn(0f, h)
        val visBottom = (h - bottomInsetPx).coerceIn(visTop, h)
        val visH = visBottom - visTop
        if (visH <= 1f) return

        if (isFourFiveEnabled) {
            // 4:5 portrait frame inside VISIBLE area only
            val targetRatio = 4f / 5f // width / height
            val viewRatio = w / visH
            val left: Float
            val top: Float
            val right: Float
            val bottom: Float

            if (viewRatio > targetRatio) {
                // too wide → side bars
                val guideW = visH * targetRatio
                left = (w - guideW) / 2f
                right = left + guideW
                top = visTop
                bottom = visBottom
                canvas.drawRect(0f, visTop, left, visBottom, dimPaint)
                canvas.drawRect(right, visTop, w, visBottom, dimPaint)
            } else {
                // too tall → top/bottom bars (within visible band)
                val guideH = w / targetRatio
                top = visTop + (visH - guideH) / 2f
                bottom = top + guideH
                left = 0f
                right = w
                canvas.drawRect(0f, visTop, w, top, dimPaint)
                canvas.drawRect(0f, bottom, w, visBottom, dimPaint)
            }

            // Frame
            canvas.drawRect(left, top, right, bottom, linePaint)

            // Rule-of-thirds grid inside 4:5 frame
            val gw = right - left
            val gh = bottom - top
            canvas.drawLine(left + gw / 3f, top, left + gw / 3f, bottom, gridPaint)
            canvas.drawLine(left + 2f * gw / 3f, top, left + 2f * gw / 3f, bottom, gridPaint)
            canvas.drawLine(left, top + gh / 3f, right, top + gh / 3f, gridPaint)
            canvas.drawLine(left, top + 2f * gh / 3f, right, top + 2f * gh / 3f, gridPaint)
        }

        for (box in faceBoxes) {
            canvas.drawRect(box, faceFill)
            canvas.drawRect(box, facePaint)
        }
    }
}
