package com.akgepard.boombox

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

class CassetteReelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1B1D20")
    }
    private val tapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#3B281E")
    }
    private val hubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D8DCE0")
    }
    private val spokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1B1D20")
        strokeWidth = 6f
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#C8372D")
    }

    var isSpinning: Boolean = false
    var angleDeg: Float = 0f
        set(value) {
            field = value % 360f
            invalidate()
        }

    fun stepRotation(deltaDeg: Float) {
        if (isSpinning) {
            angleDeg += deltaDeg
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawRoundRect(4f, 4f, w - 4f, h - 4f, 16f, 16f, bodyPaint)
        canvas.drawRect(w * 0.1f, h * 0.14f, w * 0.9f, h * 0.42f, labelPaint)

        val leftX = w * 0.30f
        val rightX = w * 0.70f
        val cy = h * 0.66f
        val rOuter = minOf(w, h) * 0.21f
        val rHub = rOuter * 0.42f

        drawReel(canvas, leftX, cy, rOuter, rHub, angleDeg)
        drawReel(canvas, rightX, cy, rOuter, rHub, angleDeg * 1.15f)
    }

    private fun drawReel(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        rOuter: Float,
        rHub: Float,
        angle: Float
    ) {
        canvas.drawCircle(cx, cy, rOuter, tapePaint)
        canvas.drawCircle(cx, cy, rHub, hubPaint)

        val rad = Math.toRadians(angle.toDouble())
        for (i in 0 until 6) {
            val a = rad + i * Math.PI / 3.0
            val x2 = cx + (cos(a) * rHub).toFloat()
            val y2 = cy + (sin(a) * rHub).toFloat()
            canvas.drawLine(cx, cy, x2, y2, spokePaint)
        }
    }
}
