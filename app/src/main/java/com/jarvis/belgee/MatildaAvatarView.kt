package com.jarvis.belgee

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import kotlin.math.min

/** Static brushed-metal MATILDA mark for the factory-style Belgee dashboard. */
class MatildaAvatarView(context: Context) : View(context) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    init {
        contentDescription = "Эмблема голосового ассистента Матильда"
        isFocusable = false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val side = min(width, height).toFloat()
        if (side <= 0f) return
        val cx = width / 2f
        val cy = height / 2f
        val radius = side * 0.34f

        fill.shader = RadialGradient(
            cx, cy, radius * 1.65f,
            intArrayOf(Color.rgb(76, 83, 87), Color.rgb(35, 40, 43), Color.rgb(20, 23, 25)),
            floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius * 1.65f, fill)
        fill.shader = null

        // Quiet concentric machined-metal rings.
        stroke.color = Color.rgb(112, 119, 122)
        stroke.strokeWidth = (side * 0.004f).coerceAtLeast(1f)
        canvas.drawCircle(cx, cy, radius * 1.42f, stroke)
        stroke.color = Color.rgb(58, 64, 67)
        stroke.strokeWidth = (side * 0.012f).coerceAtLeast(2f)
        canvas.drawCircle(cx, cy, radius * 1.28f, stroke)
        stroke.color = Color.rgb(151, 157, 159)
        stroke.strokeWidth = (side * 0.003f).coerceAtLeast(1f)
        canvas.drawCircle(cx, cy, radius * 1.20f, stroke)

        // Satin silver monogram M, intentionally restrained and static.
        val s = radius * 0.78f
        val mark = Path().apply {
            moveTo(cx - s, cy + s * 0.72f)
            lineTo(cx - s, cy - s * 0.72f)
            lineTo(cx - s * 0.08f, cy + s * 0.20f)
            lineTo(cx + s * 0.08f, cy + s * 0.20f)
            lineTo(cx + s, cy - s * 0.72f)
            lineTo(cx + s, cy + s * 0.72f)
        }
        stroke.shader = android.graphics.LinearGradient(
            cx, cy - s, cx, cy + s,
            Color.rgb(235, 237, 236), Color.rgb(126, 133, 136), Shader.TileMode.CLAMP
        )
        stroke.strokeWidth = (side * 0.027f).coerceAtLeast(3f)
        canvas.drawPath(mark, stroke)
        stroke.shader = null

        fill.color = Color.rgb(174, 180, 181)
        canvas.drawCircle(cx, cy + radius * 1.78f, (side * 0.009f).coerceAtLeast(2f), fill)
    }
}
