package com.jarvis.belgee

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import kotlin.math.min

/**
 * Full-height holographic portrait of Matilda for the 8:3 Belgee X50 dashboard.
 * Drawn natively so it stays crisp at the head unit's wide resolution.
 */
class MatildaAvatarView(context: Context) : View(context) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    init {
        contentDescription = "Полнофигурный голографический образ ассистента Матильда"
        isFocusable = false
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val scale = min(width / 320f, height / 500f)
        if (scale <= 0f) return

        val save = canvas.save()
        canvas.translate((width - 320f * scale) / 2f, (height - 500f * scale) / 2f)
        canvas.scale(scale, scale)

        // Quiet holographic field behind the full figure.
        fill.shader = RadialGradient(
            160f, 242f, 205f,
            intArrayOf(0x4438D8E8, 0x1825AFC8, Color.TRANSPARENT),
            floatArrayOf(0f, 0.58f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(160f, 242f, 205f, fill)
        fill.shader = null

        line.color = 0x443CC9D8
        line.strokeWidth = 1.2f
        canvas.drawOval(44f, 22f, 276f, 475f, line)
        line.color = 0x303CC9D8
        canvas.drawOval(65f, 42f, 255f, 455f, line)
        fill.color = 0x553CC9D8
        canvas.drawOval(88f, 462f, 232f, 478f, fill)

        // Long hair silhouette.
        val hair = Path().apply {
            moveTo(127f, 73f)
            cubicTo(104f, 79f, 101f, 116f, 108f, 158f)
            cubicTo(112f, 190f, 102f, 217f, 94f, 246f)
            cubicTo(112f, 235f, 126f, 214f, 130f, 183f)
            lineTo(190f, 183f)
            cubicTo(195f, 217f, 208f, 238f, 226f, 247f)
            cubicTo(215f, 207f, 210f, 171f, 213f, 128f)
            cubicTo(214f, 91f, 193f, 70f, 167f, 68f)
            close()
        }
        fill.shader = LinearGradient(100f, 70f, 225f, 250f,
            intArrayOf(0xFF163A50.toInt(), 0xFF0B1B2A.toInt(), 0xFF23677A.toInt()),
            null, Shader.TileMode.CLAMP)
        canvas.drawPath(hair, fill)
        fill.shader = null

        // Neck and face.
        fill.shader = LinearGradient(125f, 92f, 194f, 177f,
            intArrayOf(0xFFE7F5F3.toInt(), 0xFF8CB8C1.toInt(), 0xFF4C7E91.toInt()),
            null, Shader.TileMode.CLAMP)
        canvas.drawOval(125f, 75f, 195f, 166f, fill)
        fill.shader = null
        fill.color = 0xFF8FBCC5.toInt()
        canvas.drawRoundRect(145f, 148f, 175f, 194f, 10f, 10f, fill)

        // Face-framing hair and crown.
        fill.color = 0xFF10283A.toInt()
        val fringe = Path().apply {
            moveTo(119f, 115f)
            cubicTo(113f, 77f, 135f, 57f, 163f, 58f)
            cubicTo(194f, 59f, 209f, 84f, 199f, 121f)
            cubicTo(187f, 102f, 177f, 94f, 159f, 96f)
            cubicTo(143f, 98f, 134f, 108f, 119f, 115f)
            close()
        }
        canvas.drawPath(fringe, fill)
        line.color = 0xFF69E7EE.toInt()
        line.strokeWidth = 1.8f
        canvas.drawArc(119f, 76f, 202f, 168f, 198f, 143f, false, line)

        // Eyes and minimal facial highlights.
        line.color = 0xFF2E8296.toInt()
        line.strokeWidth = 1.5f
        canvas.drawLine(139f, 124f, 151f, 124f, line)
        canvas.drawLine(169f, 124f, 181f, 124f, line)
        line.color = 0xFFB6F8F3.toInt()
        line.strokeWidth = 1.2f
        canvas.drawLine(151f, 146f, 169f, 146f, line)

        // Elegant fitted holographic jacket / torso.
        val torso = Path().apply {
            moveTo(143f, 178f)
            lineTo(160f, 188f)
            lineTo(177f, 178f)
            cubicTo(203f, 183f, 216f, 199f, 222f, 230f)
            lineTo(210f, 305f)
            cubicTo(205f, 329f, 201f, 350f, 199f, 367f)
            lineTo(121f, 367f)
            cubicTo(119f, 341f, 114f, 316f, 110f, 289f)
            lineTo(98f, 230f)
            cubicTo(104f, 199f, 119f, 184f, 143f, 178f)
            close()
        }
        fill.shader = LinearGradient(98f, 185f, 224f, 370f,
            intArrayOf(0xFF2B8294.toInt(), 0xFF153D55.toInt(), 0xFF10283D.toInt()),
            null, Shader.TileMode.CLAMP)
        canvas.drawPath(torso, fill)
        fill.shader = null
        line.color = 0xFF72EAF0.toInt()
        line.strokeWidth = 2f
        canvas.drawPath(torso, line)

        // Collar and central luminous seam.
        val collar = Path().apply {
            moveTo(143f, 179f); lineTo(160f, 207f); lineTo(177f, 179f)
            lineTo(169f, 174f); lineTo(160f, 185f); lineTo(151f, 174f); close()
        }
        fill.color = 0xFFB6F5ED.toInt()
        canvas.drawPath(collar, fill)
        line.color = 0xFF63DDE8.toInt()
        line.strokeWidth = 1.5f
        canvas.drawLine(160f, 208f, 160f, 350f, line)
        canvas.drawCircle(160f, 239f, 4f, fill)

        // Arms: relaxed, human proportions, hands visible.
        val arms = Path().apply {
            moveTo(111f, 207f)
            cubicTo(96f, 220f, 91f, 253f, 87f, 286f)
            lineTo(76f, 345f)
            cubicTo(73f, 358f, 80f, 365f, 88f, 359f)
            lineTo(101f, 309f)
            lineTo(124f, 241f)
            moveTo(209f, 207f)
            cubicTo(224f, 220f, 229f, 253f, 233f, 286f)
            lineTo(244f, 345f)
            cubicTo(247f, 358f, 240f, 365f, 232f, 359f)
            lineTo(219f, 309f)
            lineTo(196f, 241f)
        }
        line.color = 0xFF4FAFC0.toInt()
        line.strokeWidth = 18f
        canvas.drawPath(arms, line)
        line.color = 0xFF9BEFF0.toInt()
        line.strokeWidth = 2f
        canvas.drawPath(arms, line)

        // Hips and long tailored trousers.
        val legs = Path().apply {
            moveTo(122f, 354f)
            cubicTo(135f, 365f, 149f, 369f, 160f, 369f)
            cubicTo(171f, 369f, 185f, 365f, 198f, 354f)
            lineTo(193f, 430f)
            lineTo(188f, 464f)
            cubicTo(186f, 472f, 165f, 472f, 160f, 465f)
            lineTo(160f, 395f)
            lineTo(155f, 465f)
            cubicTo(150f, 472f, 129f, 472f, 127f, 464f)
            lineTo(122f, 430f)
            close()
        }
        fill.shader = LinearGradient(120f, 355f, 198f, 470f,
            intArrayOf(0xFF1D5268.toInt(), 0xFF102B40.toInt(), 0xFF091A2B.toInt()),
            null, Shader.TileMode.CLAMP)
        canvas.drawPath(legs, fill)
        fill.shader = null
        line.color = 0xFF56C9D5.toInt()
        line.strokeWidth = 1.8f
        canvas.drawPath(legs, line)
        canvas.drawLine(160f, 383f, 160f, 461f, line)

        // Boots and soft floor reflection.
        fill.color = 0xFF0A1A28.toInt()
        canvas.drawRoundRect(119f, 458f, 157f, 478f, 8f, 8f, fill)
        canvas.drawRoundRect(163f, 458f, 201f, 478f, 8f, 8f, fill)
        line.color = 0xFF63E5EA.toInt()
        line.strokeWidth = 2f
        canvas.drawLine(125f, 472f, 151f, 472f, line)
        canvas.drawLine(169f, 472f, 195f, 472f, line)

        // Hologram scan accents, kept subtle so the figure remains the focus.
        line.color = 0x6674EAF0
        line.strokeWidth = 1f
        canvas.drawLine(42f, 260f, 65f, 260f, line)
        canvas.drawLine(255f, 260f, 278f, 260f, line)
        canvas.drawLine(54f, 120f, 72f, 120f, line)
        canvas.drawLine(248f, 120f, 266f, 120f, line)

        canvas.restoreToCount(save)
    }
}
