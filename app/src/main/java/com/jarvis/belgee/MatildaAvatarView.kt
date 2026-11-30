package com.jarvis.belgee

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import kotlin.math.min

/** Premium full-body holographic portrait for the Belgee X50 wide dashboard. */
class MatildaAvatarView(context: Context) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val l = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    init {
        contentDescription = "Полнофигурный цифровой аватар Матильды"
        isFocusable = false
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
    }
    private fun shape(c: Canvas, color: Int, draw: Path.() -> Unit) {
        p.shader = null; p.color = color
        c.drawPath(Path().apply(draw), p)
    }
    private fun line(c: Canvas, color: Int, width: Float, draw: Path.() -> Unit) {
        l.shader = null; l.color = color; l.strokeWidth = width
        c.drawPath(Path().apply(draw), l)
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val k = min(width / 390f, height / 560f)
        if (k <= 0f) return
        val save = canvas.save()
        canvas.translate((width - 390f*k)/2f, (height - 560f*k)/2f)
        canvas.scale(k, k)

        p.shader = RadialGradient(195f, 260f, 250f,
            intArrayOf(0x5539DDEB, 0x222C8CA8, 0x00101B2B),
            floatArrayOf(0f, .58f, 1f), Shader.TileMode.CLAMP)
        canvas.drawCircle(195f, 265f, 250f, p); p.shader = null
        l.color = 0x443BD6E4; l.strokeWidth = 1f
        canvas.drawOval(62f, 15f, 328f, 545f, l)
        canvas.drawArc(80f, 32f, 310f, 520f, 205f, 125f, false, l)
        p.color = 0x4439DDEB; canvas.drawOval(124f, 528f, 266f, 540f, p)

        // Flowing dark hair behind the shoulders.
        p.shader = LinearGradient(95f, 55f, 305f, 460f,
            intArrayOf(0xFF263B56.toInt(), 0xFF071421.toInt(), 0xFF16485A.toInt()),
            null, Shader.TileMode.CLAMP)
        shape(canvas, Color.WHITE) {
            moveTo(142f,76f); cubicTo(94f,78f,88f,130f,103f,205f)
            cubicTo(109f,255f,82f,319f,91f,392f)
            cubicTo(96f,435f,119f,463f,137f,472f)
            cubicTo(127f,410f,142f,354f,137f,292f)
            lineTo(254f,292f); cubicTo(249f,365f,269f,430f,256f,475f)
            cubicTo(291f,448f,308f,395f,296f,330f)
            cubicTo(285f,270f,296f,207f,291f,143f)
            cubicTo(286f,87f,245f,57f,198f,62f); close()
        }; p.shader = null

        // Neck and softly shaded face.
        p.shader = LinearGradient(155f,150f,235f,225f,
            intArrayOf(0xFFF4D9D0.toInt(),0xFFB7A1A7.toInt(),0xFF718B9B.toInt()),
            null,Shader.TileMode.CLAMP)
        canvas.drawRoundRect(169f,164f,221f,232f,18f,18f,p); p.shader = null
        p.shader = LinearGradient(130f,90f,260f,220f,
            intArrayOf(0xFFFFE9DF.toInt(),0xFFE7C7C4.toInt(),0xFFB38F9A.toInt()),
            null,Shader.TileMode.CLAMP)
        shape(canvas,Color.WHITE) {
            moveTo(132f,111f); cubicTo(133f,75f,158f,57f,193f,58f)
            cubicTo(235f,59f,257f,87f,254f,130f)
            cubicTo(252f,177f,228f,211f,194f,218f)
            cubicTo(161f,213f,137f,180f,132f,143f); close()
        }; p.shader = null

        // Fringe, crown and long face-framing locks.
        p.shader = LinearGradient(125f,55f,270f,165f,
            intArrayOf(0xFF263B56.toInt(),0xFF101D31.toInt(),0xFF071522.toInt()),
            null,Shader.TileMode.CLAMP)
        shape(canvas,Color.WHITE) {
            moveTo(127f,142f); cubicTo(112f,95f,143f,43f,195f,48f)
            cubicTo(250f,48f,275f,93f,258f,151f)
            cubicTo(247f,124f,232f,105f,212f,100f)
            cubicTo(188f,94f,168f,111f,146f,139f)
            cubicTo(140f,146f,133f,148f,127f,142f); close()
        }; p.shader = null
        line(canvas,0xFF254D64.toInt(),17f) {
            moveTo(132f,123f); cubicTo(113f,206f,125f,275f,105f,354f)
            cubicTo(99f,390f,109f,426f,128f,451f)
            moveTo(254f,128f); cubicTo(273f,220f,258f,300f,283f,370f)
            cubicTo(291f,403f,277f,436f,258f,455f)
        }
        line(canvas,0xFF5ADCE8.toInt(),1.8f) {
            moveTo(133f,112f); cubicTo(155f,60f,225f,48f,255f,106f)
        }

        // Expressive eyes, brows, nose and smile.
        line(canvas,0xFF594957.toInt(),2.8f) {
            moveTo(151f,130f); cubicTo(162f,123f,174f,124f,181f,130f)
            moveTo(207f,130f); cubicTo(216f,124f,229f,125f,237f,132f)
        }
        line(canvas,0xFF39465A.toInt(),2.2f) {
            moveTo(151f,143f); cubicTo(160f,136f,173f,137f,182f,144f)
            moveTo(205f,144f); cubicTo(215f,137f,228f,138f,237f,145f)
        }
        p.color=0xFF55C8D5.toInt()
        canvas.drawOval(163f,139f,174f,148f,p); canvas.drawOval(217f,140f,228f,149f,p)
        p.color=Color.WHITE; canvas.drawCircle(169f,142f,2f,p); canvas.drawCircle(223f,143f,2f,p)
        line(canvas,0xFFB18A91.toInt(),1.6f) {
            moveTo(194f,145f); cubicTo(189f,161f,187f,169f,196f,171f)
        }
        line(canvas,0xFF9C5E70.toInt(),2.4f) {
            moveTo(181f,187f); cubicTo(192f,193f,204f,193f,215f,185f)
        }
        p.color=0x33F18F9A; canvas.drawOval(139f,161f,161f,177f,p); canvas.drawOval(226f,161f,247f,177f,p)

        // Tailored midnight-blue jacket with luminous lapels.
        p.shader = LinearGradient(100f,215f,286f,470f,
            intArrayOf(0xFF3B7187.toInt(),0xFF183B55.toInt(),0xFF0A1D30.toInt()),
            null,Shader.TileMode.CLAMP)
        shape(canvas,Color.WHITE) {
            moveTo(165f,211f); lineTo(194f,229f); lineTo(224f,211f)
            cubicTo(257f,219f,278f,242f,287f,285f); lineTo(270f,386f)
            cubicTo(251f,416f,234f,427f,194f,430f)
            cubicTo(153f,427f,135f,416f,117f,386f); lineTo(101f,285f)
            cubicTo(110f,242f,132f,219f,165f,211f); close()
        }; p.shader=null
        line(canvas,0xFF65E2E9.toInt(),2.2f) {
            moveTo(165f,211f); lineTo(194f,229f); lineTo(224f,211f)
            cubicTo(257f,219f,278f,242f,287f,285f); lineTo(270f,386f)
            cubicTo(251f,416f,234f,427f,194f,430f)
            cubicTo(153f,427f,135f,416f,117f,386f); lineTo(101f,285f)
            cubicTo(110f,242f,132f,219f,165f,211f)
        }
        shape(canvas,0xFFB6E9E8.toInt()) {
            moveTo(165f,213f); lineTo(194f,250f); lineTo(181f,280f); lineTo(151f,226f); close()
        }
        shape(canvas,0xFF7BCBD5.toInt()) {
            moveTo(224f,213f); lineTo(194f,250f); lineTo(207f,280f); lineTo(238f,226f); close()
        }
        line(canvas,0xFF5CE5ED.toInt(),2f) { moveTo(194f,251f); lineTo(194f,407f) }
        p.color=0xFFB9FAF3.toInt(); canvas.drawCircle(194f,292f,5f,p)
        p.color=0x553BE5ED; canvas.drawCircle(194f,292f,13f,p)

        // Sleeves, hands, fitted trousers and boots.
        p.shader=LinearGradient(90f,235f,300f,405f,
            intArrayOf(0xFF316C82.toInt(),0xFF102B43.toInt()),null,Shader.TileMode.CLAMP)
        shape(canvas,Color.WHITE) {
            moveTo(117f,247f); cubicTo(98f,260f,95f,303f,88f,341f); lineTo(75f,394f)
            cubicTo(71f,408f,81f,415f,91f,406f); lineTo(112f,355f); lineTo(143f,281f)
            moveTo(271f,247f); cubicTo(290f,260f,293f,303f,300f,341f); lineTo(313f,394f)
            cubicTo(317f,408f,307f,415f,297f,406f); lineTo(276f,355f); lineTo(245f,281f)
        }; p.shader=null
        line(canvas,0xFF69DDE7.toInt(),2f) {
            moveTo(117f,247f); cubicTo(98f,260f,95f,303f,88f,341f); lineTo(75f,394f)
            moveTo(271f,247f); cubicTo(290f,260f,293f,303f,300f,341f); lineTo(313f,394f)
        }
        p.color=0xFFE8C5BC.toInt(); canvas.drawOval(70f,394f,94f,426f,p); canvas.drawOval(296f,394f,320f,426f,p)
        p.shader=LinearGradient(125f,405f,265f,540f,
            intArrayOf(0xFF254C65.toInt(),0xFF0C1C30.toInt()),null,Shader.TileMode.CLAMP)
        shape(canvas,Color.WHITE) {
            moveTo(132f,402f); cubicTo(153f,421f,174f,427f,194f,427f)
            cubicTo(214f,427f,236f,421f,256f,402f); lineTo(247f,503f)
            lineTo(229f,523f); lineTo(201f,523f); lineTo(194f,452f)
            lineTo(187f,523f); lineTo(159f,523f); lineTo(141f,503f); close()
        }; p.shader=null
        line(canvas,0xFF4BC4D2.toInt(),1.8f) { moveTo(194f,433f); lineTo(194f,515f) }
        p.color=0xFF071522.toInt()
        canvas.drawRoundRect(151f,508f,190f,538f,8f,8f,p); canvas.drawRoundRect(198f,508f,237f,538f,8f,8f,p)
        line(canvas,0xFF5DE1E8.toInt(),2f) {
            moveTo(158f,530f); lineTo(183f,530f); moveTo(205f,530f); lineTo(230f,530f)
        }
        l.color=0x7763E4EA; l.strokeWidth=1.2f
        canvas.drawLine(37f,280f,65f,280f,l); canvas.drawLine(325f,280f,353f,280f,l)
        canvas.drawLine(52f,132f,72f,132f,l); canvas.drawLine(318f,132f,338f,132f,l)
        p.color=0x553EE0E9; canvas.drawOval(120f,544f,268f,550f,p)
        canvas.restoreToCount(save)
    }
}
