
package com.jarvis.belgee

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import android.os.Handler
import android.os.Looper
import kotlin.math.sin

enum class MatildaAvatarState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

class MatildaAvatarView(context: Context) : View(context) {

    private val handler = Handler(Looper.getMainLooper())
    private var frame = 0
    private var running = false
    private var avatarState = MatildaAvatarState.IDLE

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
        color = Color.rgb(105, 119, 137)
    }

    private val animation = object : Runnable {
        override fun run() {
            if (!running) return
            frame++
            invalidate()
            handler.postDelayed(this, 33L)
        }
    }

    fun setState(state: MatildaAvatarState) {
        if (avatarState != state) {
            avatarState = state
            invalidate()
        }
    }

    fun getState(): MatildaAvatarState = avatarState

    private fun startAnimation() {
        if (running) return
        running = true
        handler.post(animation)
    }

    fun stopAnimation() {
        running = false
        handler.removeCallbacks(animation)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startAnimation()
    }

    override fun onDetachedFromWindow() {
        stopAnimation()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val scale = minOf(w / 300f, h / 560f)
        val cx = w / 2f
        val top = (h - 560f * scale) / 2f

        canvas.save()
        canvas.translate(cx, top)
        canvas.scale(scale, scale)

        val t = frame.toFloat()
        val breathing = sin(t * 0.045f) * 2.2f
        val headMove = sin(t * 0.025f) * 1.5f
        val listeningPulse =
            if (avatarState == MatildaAvatarState.LISTENING)
                0.5f + 0.5f * sin(t * 0.12f)
            else 0f

        drawAura(canvas, listeningPulse)
        drawBody(canvas, breathing)
        drawNeck(canvas)
        drawHead(canvas, headMove)
        drawFace(canvas, headMove)
        drawHair(canvas, headMove)
        drawStateIndicator(canvas)

        canvas.restore()
    }

    private fun drawAura(canvas: Canvas, pulse: Float) {
        paint.shader = RadialGradient(
            0f, 280f, 235f,
            intArrayOf(
                Color.argb(
                    (18 + pulse * 18).toInt(),
                    115, 132, 155
                ),
                Color.argb(5, 65, 78, 96),
                Color.TRANSPARENT
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, 280f, 235f, paint)
        paint.shader = null
    }

    private fun drawBody(canvas: Canvas, breathing: Float) {
        val body = Path().apply {
            moveTo(-31f, 174f)
            cubicTo(-62f, 181f, -91f, 205f, -99f, 250f)
            lineTo(-111f, 355f)
            cubicTo(-113f, 370f, -94f, 376f, -87f, 359f)
            lineTo(-63f, 270f)
            lineTo(-72f, 389f)
            cubicTo(-77f, 430f, -65f, 465f, -58f, 493f)
            lineTo(-48f, 548f)
            cubicTo(-45f, 560f, -22f, 560f, -20f, 547f)
            lineTo(-12f, 438f)
            lineTo(0f, 410f)
            lineTo(12f, 438f)
            lineTo(20f, 547f)
            cubicTo(22f, 560f, 45f, 560f, 48f, 548f)
            lineTo(58f, 493f)
            cubicTo(65f, 465f, 77f, 430f, 72f, 389f)
            lineTo(63f, 270f)
            lineTo(87f, 359f)
            cubicTo(94f, 376f, 113f, 370f, 111f, 355f)
            lineTo(99f, 250f)
            cubicTo(91f, 205f, 62f, 181f, 31f, 174f)
            close()
        }

        canvas.save()
        canvas.translate(0f, breathing)

        paint.color = Color.rgb(23, 27, 34)
        paint.shader = null
        canvas.drawPath(body, paint)

        paint.color = Color.rgb(39, 45, 55)
        canvas.drawPath(body, outline)

        paint.color = Color.rgb(53, 61, 73)
        canvas.drawOval(-27f, 190f, 27f, 390f, paint)

        paint.color = Color.rgb(27, 32, 41)
        canvas.drawRoundRect(
            -42f, 390f, -17f, 552f, 12f, 12f, paint
        )
        canvas.drawRoundRect(
            17f, 390f, 42f, 552f, 12f, 12f, paint
        )

        paint.color = Color.rgb(15, 18, 24)
        canvas.drawRoundRect(
            -53f, 540f, -12f, 557f, 7f, 7f, paint
        )
        canvas.drawRoundRect(
            12f, 540f, 53f, 557f, 7f, 7f, paint
        )

        canvas.restore()
    }

    private fun drawNeck(canvas: Canvas) {
        paint.color = Color.rgb(115, 111, 111)
        canvas.drawRoundRect(
            -15f, 135f, 15f, 190f, 9f, 9f, paint
        )
    }

    private fun drawHead(canvas: Canvas, movement: Float) {
        canvas.save()
        canvas.translate(movement, 0f)

        paint.color = Color.rgb(151, 145, 142)
        canvas.drawOval(-34f, 43f, 34f, 145f, paint)

        paint.color = Color.rgb(185, 176, 169)
        canvas.drawOval(-28f, 49f, 28f, 137f, paint)

        canvas.restore()
    }

    private fun drawFace(canvas: Canvas, movement: Float) {
        canvas.save()
        canvas.translate(movement, 0f)

        val blink = frame % 150 in 0..5
        paint.color = Color.rgb(31, 32, 36)

        if (blink) {
            paint.strokeWidth = 2.5f
            paint.style = Paint.Style.STROKE
            canvas.drawLine(-20f, 91f, -8f, 91f, paint)
            canvas.drawLine(8f, 91f, 20f, 91f, paint)
            paint.style = Paint.Style.FILL
        } else {
            canvas.drawOval(-19f, 86f, -8f, 94f, paint)
            canvas.drawOval(8f, 86f, 19f, 94f, paint)
        }

        paint.color = Color.rgb(111, 92, 88)
        canvas.drawCircle(0f, 105f, 2f, paint)

        paint.color = Color.rgb(82, 61, 62)
        val mouthOpen =
            if (avatarState == MatildaAvatarState.SPEAKING)
                3f + (sin(frame * 0.28f) + 1f) * 3f
            else 2f

        canvas.drawOval(
            -5f, 119f, 5f, 119f + mouthOpen, paint
        )

        canvas.restore()
    }

    private fun drawHair(canvas: Canvas, movement: Float) {
        canvas.save()
        canvas.translate(movement, 0f)

        val hair = Path().apply {
            moveTo(-34f, 103f)
            cubicTo(-48f, 49f, -27f, 25f, 0f, 26f)
            cubicTo(37f, 22f, 47f, 61f, 34f, 110f)
            lineTo(28f, 77f)
            cubicTo(10f, 91f, -11f, 78f, -26f, 69f)
            close()
        }

        paint.color = Color.rgb(18, 21, 27)
        canvas.drawPath(hair, paint)

        paint.color = Color.rgb(64, 72, 84)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        canvas.drawPath(hair, paint)
        paint.style = Paint.Style.FILL

        canvas.restore()
    }

    private fun drawStateIndicator(canvas: Canvas) {
        val color = when (avatarState) {
            MatildaAvatarState.IDLE ->
                Color.rgb(91, 103, 119)
            MatildaAvatarState.LISTENING ->
                Color.rgb(145, 158, 177)
            MatildaAvatarState.THINKING ->
                Color.rgb(112, 124, 145)
            MatildaAvatarState.SPEAKING ->
                Color.rgb(177, 185, 198)
        }

        paint.color = color
        canvas.drawCircle(0f, 12f, 3f, paint)
    }
}
