
package com.jarvis.belgee

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.os.Handler
import android.os.Looper
import kotlin.math.sin

class MatildaDashboard(
    context: Context,
    private val actions: Actions
) : LinearLayout(context) {

    data class Actions(
        val onStart: () -> Unit,
        val onStop: () -> Unit,
        val onChooseModel: () -> Unit,
        val onTestVoice: () -> Unit,
        val onSettings: () -> Unit,
        val onDiagnostics: () -> Unit
    )

    private val bg = Color.rgb(8, 11, 17)
    private val panelColor = Color.rgb(19, 24, 33)
    private val panelLight = Color.rgb(27, 34, 45)
    private val silver = Color.rgb(207, 218, 231)
    private val muted = Color.rgb(126, 143, 162)
    private val accent = Color.rgb(105, 166, 204)
    private val green = Color.rgb(91, 210, 145)

    private lateinit var statusView: TextView
    private lateinit var resultView: TextView
    private lateinit var microphoneButton: Button
    private lateinit var voskView: TextView
    private lateinit var controllerView: TextView
    private lateinit var commandView: TextView

    private lateinit var avatar: AnimatedMatildaView

    val statusTextView: TextView
        get() = statusView

    val resultTextView: TextView
        get() = resultView

    init {
        orientation = VERTICAL
        setPadding(dp(20), dp(10), dp(20), dp(10))
        setBackgroundColor(bg)

        buildHeader()
        buildMainContent()
        buildBottomBar()
    }

    private fun buildHeader() {
        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val logo = TextView(context).apply {
            text = "M"
            textSize = 34f
            gravity = Gravity.CENTER
            setTextColor(silver)
            typeface = Typeface.create(
                "sans-serif-light",
                Typeface.NORMAL
            )
            background = rounded(panelLight, accent, 16)
        }

        val titleBlock = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, 0, 0)
        }

        titleBlock.addView(TextView(context).apply {
            text = "МАТИЛЬДА"
            textSize = 24f
            setTextColor(silver)
            typeface = Typeface.DEFAULT_BOLD
        })

        titleBlock.addView(TextView(context).apply {
            text = "ИНТЕЛЛЕКТУАЛЬНЫЙ АВТОМОБИЛЬНЫЙ АССИСТЕНТ"
            textSize = 9f
            setTextColor(muted)
        })

        val system = TextView(context).apply {
            text = "●  MATILDA SYSTEM"
            textSize = 12f
            setTextColor(green)
            gravity = Gravity.CENTER
        }

        header.addView(logo, LayoutParams(dp(48), dp(48)))
        header.addView(
            titleBlock,
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        )
        header.addView(system)

        addView(header, LayoutParams(
            LayoutParams.MATCH_PARENT,
            dp(55)
        ))

        addView(divider(), LayoutParams(
            LayoutParams.MATCH_PARENT,
            dp(1)
        ))
    }

    private fun buildMainContent() {
        val content = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
        }

        content.addView(
            buildAvatarPanel(),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1.05f)
        )

        content.addView(
            buildVoicePanel(),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1.1f)
        )

        content.addView(
            buildInformationPanel(),
            LayoutParams(0, LayoutParams.MATCH_PARENT, 0.9f)
        )

        addView(content, LayoutParams(
            LayoutParams.MATCH_PARENT,
            0,
            1f
        ))
    }

    private fun buildAvatarPanel(): View {
        val panel = panel().apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }

        val avatarTitle = TextView(context).apply {
            text = "ЦИФРОВАЯ ЛИЧНОСТЬ"
            textSize = 10f
            setTextColor(muted)
            gravity = Gravity.CENTER
        }

        val stage = FrameLayout(context).apply {
            background = rounded(
                Color.rgb(12, 17, 25),
                Color.rgb(57, 78, 99),
                18
            )
        }

        avatar = AnimatedMatildaView(context)

        stage.addView(
            avatar,
            FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT
            )
        )

        val name = TextView(context).apply {
            text = "МАТИЛЬДА"
            textSize = 19f
            setTextColor(silver)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(7), 0, dp(2))
        }

        val description = TextView(context).apply {
            text = "ВИРТУАЛЬНЫЙ АССИСТЕНТ"
            textSize = 9f
            setTextColor(accent)
            gravity = Gravity.CENTER
        }

        panel.addView(avatarTitle)
        panel.addView(stage, LayoutParams(
            LayoutParams.MATCH_PARENT,
            0,
            1f
        ))
        panel.addView(name)
        panel.addView(description)

        return panel
    }

    private fun buildVoicePanel(): View {
        val center = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }

        center.addView(TextView(context).apply {
            text = "ГОЛОСОВОЕ УПРАВЛЕНИЕ"
            textSize = 15f
            setTextColor(silver)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
        })

        microphoneButton = Button(context).apply {
            text = "🎙"
            textSize = 43f
            setTextColor(Color.WHITE)
            background = rounded(
                Color.rgb(27, 42, 57),
                accent,
                100
            )
            setOnClickListener {
                actions.onStart()
            }
        }

        center.addView(
            microphoneButton,
            LayoutParams(dp(116), dp(116)).apply {
                topMargin = dp(15)
                bottomMargin = dp(10)
            }
        )

        statusView = TextView(context).apply {
            text = "МАТИЛЬДА ГОТОВА"
            textSize = 16f
            setTextColor(green)
            gravity = Gravity.CENTER
            setPadding(0, dp(5), 0, dp(10))
        }

        resultView = TextView(context).apply {
            text = "Ожидаю голосовую команду"
            textSize = 14f
            setTextColor(silver)
            gravity = Gravity.CENTER
            maxLines = 4
        }

        center.addView(statusView)
        center.addView(resultView)

        center.addView(makeButton("ОСТАНОВИТЬ") {
            actions.onStop()
        }, LayoutParams(dp(175), dp(42)).apply {
            topMargin = dp(14)
        })

        center.addView(makeButton("ВЫБРАТЬ МОДЕЛЬ VOSK") {
            actions.onChooseModel()
        }, LayoutParams(
            LayoutParams.MATCH_PARENT,
            dp(40)
        ).apply {
            topMargin = dp(8)
        })

        center.addView(makeButton("ПРОВЕРИТЬ ГОЛОС") {
            actions.onTestVoice()
        }, LayoutParams(
            LayoutParams.MATCH_PARENT,
            dp(40)
        ).apply {
            topMargin = dp(6)
        })

        return center
    }

    private fun buildInformationPanel(): View {
        val info = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(5), dp(8), 0, dp(8))
        }

        voskView = infoCard(
            "ГОЛОСОВАЯ СИСТЕМА",
            "Vosk: ожидаю модель"
        )

        controllerView = infoCard(
            "АВТОМОБИЛЬ",
            "Lunaris: инициализация"
        )

        commandView = infoCard(
            "ПОСЛЕДНЯЯ КОМАНДА",
            "Команды пока не поступали"
        )

        info.addView(voskView, LayoutParams(
            LayoutParams.MATCH_PARENT,
            0,
            1f
        ))

        info.addView(controllerView, LayoutParams(
            LayoutParams.MATCH_PARENT,
            0,
            1f
        ).apply {
            topMargin = dp(7)
        })

        info.addView(commandView, LayoutParams(
            LayoutParams.MATCH_PARENT,
            0,
            1f
        ).apply {
            topMargin = dp(7)
        })

        return info
    }

    private fun buildBottomBar() {
        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            background = rounded(
                panelColor,
                Color.rgb(58, 75, 94),
                16
            )
            setPadding(dp(5), dp(3), dp(5), dp(3))
        }

        bar.addView(bottomButton("⌂", "ГЛАВНАЯ") {}, weightedParams())

        bar.addView(
            bottomButton("▣", "АВТОМОБИЛЬ") {
                actions.onDiagnostics()
            },
            weightedParams()
        )

        bar.addView(
            bottomButton("◉", "ГОЛОС") {
                actions.onTestVoice()
            },
            weightedParams()
        )

        bar.addView(
            bottomButton("⚙", "НАСТРОЙКИ") {
                actions.onSettings()
            },
            weightedParams()
        )

        addView(bar, LayoutParams(
            LayoutParams.MATCH_PARENT,
            dp(57)
        ))
    }

    private fun infoCard(
        heading: String,
        initialValue: String
    ): TextView {
        return TextView(context).apply {
            text = "$heading\n\n$initialValue"
            textSize = 12f
            setTextColor(silver)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(11), dp(8), dp(8), dp(8))
            background = rounded(panelColor, Color.rgb(57, 75, 96), 13)
        }
    }

    private fun panel(): LinearLayout {
        return LinearLayout(context).apply {
            background = rounded(panelColor, Color.rgb(57, 75, 96), 18)
        }
    }

    private fun makeButton(
        label: String,
        action: () -> Unit
    ): Button {
        return Button(context).apply {
            text = label
            textSize = 10f
            setTextColor(silver)
            background = rounded(panelLight, Color.rgb(76, 110, 140), 12)
            setOnClickListener { action() }
        }
    }

    private fun bottomButton(
        symbol: String,
        label: String,
        action: () -> Unit
    ): LinearLayout {
        return LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true

            addView(TextView(context).apply {
                text = symbol
                textSize = 22f
                setTextColor(accent)
                gravity = Gravity.CENTER
            })

            addView(TextView(context).apply {
                text = label
                textSize = 9f
                setTextColor(silver)
                gravity = Gravity.CENTER
            })

            setOnClickListener { action() }
        }
    }

    private fun weightedParams() = LayoutParams(
        0,
        LayoutParams.MATCH_PARENT,
        1f
    )

    private fun divider(): View {
        return View(context).apply {
            setBackgroundColor(Color.rgb(48, 65, 83))
        }
    }

    private fun rounded(
        color: Int,
        strokeColor: Int,
        radius: Int
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            setStroke(dp(1), strokeColor)
        }
    }

    fun updateStatus(value: String) {
        statusView.text = value

        val lower = value.lowercase()

        when {
            lower.contains("слуш") -> avatar.setState(AvatarState.LISTENING)
            lower.contains("дума") -> avatar.setState(AvatarState.THINKING)
            lower.contains("отвеч") || lower.contains("говор") ->
                avatar.setState(AvatarState.SPEAKING)
            else -> avatar.setState(AvatarState.IDLE)
        }
    }

    fun updateResult(value: String) {
        resultView.text = value
        commandView.text = "ПОСЛЕДНЯЯ КОМАНДА\n\n$value"
    }

    fun updateVosk(value: String) {
        voskView.text = "ГОЛОСОВАЯ СИСТЕМА\n\n$value"
    }

    fun updateController(value: String) {
        controllerView.text = "АВТОМОБИЛЬ\n\n$value"
    }

    fun setListening(listening: Boolean) {
        microphoneButton.text = if (listening) "◉" else "🎙"

        microphoneButton.background = rounded(
            if (listening) Color.rgb(47, 76, 99)
            else Color.rgb(27, 42, 57),
            accent,
            100
        )

        avatar.setState(
            if (listening) AvatarState.LISTENING
            else AvatarState.IDLE
        )
    }

    override fun onDetachedFromWindow() {
        avatar.stopAnimation()
        super.onDetachedFromWindow()
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }
}

private enum class AvatarState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

/**
 * Процедурная анимация персонажа.
 * Не является реалистичной 3D-моделью.
 */
private class AnimatedMatildaView(
    context: Context
) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val handler = Handler(Looper.getMainLooper())

    private var frame = 0
    private var state = AvatarState.IDLE
    private var running = true
    private var blink = 0f

    private val animation = object : Runnable {
        override fun run() {
            if (!running || !isAttachedToWindow) return

            frame++

            blink = if (frame % 35 in 0..2) {
                1f - (frame % 35) / 2f
            } else {
                0f
            }

            invalidate()
            handler.postDelayed(this, 80)
        }
    }

    init {
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        handler.post(animation)
    }

    fun setState(newState: AvatarState) {
        state = newState
        invalidate()
    }

    fun stopAnimation() {
        running = false
        handler.removeCallbacks(animation)
    }

    private fun color(r: Int, g: Int, b: Int): Int =
        Color.rgb(r, g, b)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val w = width.toFloat()
        val h = height.toFloat()

        if (w <= 0f || h <= 0f) return

        val scale = minOf(w / 260f, h / 420f)

        val breathing = sin(frame * 0.08).toFloat() * 2.0f
        val sway = when (state) {
            AvatarState.LISTENING -> sin(frame * 0.06).toFloat() * 2f
            AvatarState.THINKING -> sin(frame * 0.04).toFloat() * 3f
            else -> sin(frame * 0.025).toFloat()
        }

        canvas.save()
        canvas.translate(w / 2f, h / 2f)
        canvas.scale(scale, scale)
        canvas.translate(sway, breathing)

        // Ореол
        paint.style = Paint.Style.FILL
        paint.color = color(17, 27, 39)
        canvas.drawCircle(0f, -15f, 115f, paint)

        // Тень под ногами
        paint.color = color(8, 12, 18)
        canvas.drawOval(-64f, 184f, 64f, 202f, paint)

        // Волосы сзади
        paint.color = color(24, 29, 37)
        canvas.drawOval(-39f, -184f, 40f, -70f, paint)

        // Ноги
        paint.color = color(31, 39, 50)
        paint.strokeWidth = 20f
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(-15f, 83f, -20f, 183f, paint)
        canvas.drawLine(15f, 83f, 20f, 183f, paint)

        // Обувь
        paint.style = Paint.Style.FILL
        paint.color = color(15, 21, 29)
        canvas.drawOval(-42f, 177f, -8f, 192f, paint)
        canvas.drawOval(8f, 177f, 42f, 192f, paint)

        // Туловище
        paint.color = color(37, 46, 59)

        val body = Path().apply {
            moveTo(-12f, -82f)
            lineTo(-34f, -69f)
            lineTo(-49f, 25f)
            lineTo(-29f, 38f)
            lineTo(-22f, -28f)
            lineTo(-27f, 88f)
            lineTo(27f, 88f)
            lineTo(22f, -28f)
            lineTo(29f, 38f)
            lineTo(49f, 25f)
            lineTo(34f, -69f)
            lineTo(12f, -82f)
            close()
        }
        canvas.drawPath(body, paint)

        // Плечи и руки
        paint.strokeWidth = 15f
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = color(43, 53, 67)

        canvas.drawLine(-36f, -63f, -47f, 28f, paint)
        canvas.drawLine(36f, -63f, 47f, 28f, paint)

        // Шея
        paint.style = Paint.Style.FILL
        paint.color = color(170, 151, 139)
        canvas.drawRect(-9f, -105f, 9f, -78f, paint)

        // Лицо
        paint.color = color(190, 169, 155)
        canvas.drawOval(-27f, -178f, 27f, -104f, paint)

        // Волосы
        paint.color = color(29, 32, 39)

        val hair = Path().apply {
            moveTo(-27f, -146f)
            quadTo(-35f, -190f, 0f, -188f)
            quadTo(37f, -189f, 28f, -140f)
            lineTo(24f, -112f)
            quadTo(12f, -128f, 14f, -157f)
            quadTo(-4f, -139f, -25f, -145f)
            lineTo(-23f, -113f)
            close()
        }
        canvas.drawPath(hair, paint)

        // Глаза
        paint.color = color(38, 42, 49)
        val eyeHeight = if (blink > 0.5f) 1.5f else 3.2f

        canvas.drawOval(-17f, -146f, -8f, -146f + eyeHeight, paint)
        canvas.drawOval(8f, -146f, 17f, -146f + eyeHeight, paint)

        // Губы
        paint.color = color(111, 77, 78)

        val mouthOpen = if (state == AvatarState.SPEAKING) {
            2f + (sin(frame * 0.45).toFloat() + 1f) * 2f
        } else {
            2f
        }

        canvas.drawOval(
            -5f,
            -128f,
            5f,
            -128f + mouthOpen,
            paint
        )

        // Серебристая линия костюма
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.8f
        paint.color = color(103, 143, 169)
        canvas.drawLine(-12f, -70f, -15f, 79f, paint)
        canvas.drawLine(12f, -70f, 15f, 79f, paint)

        // Индикатор состояния
        paint.style = Paint.Style.FILL
        paint.color = when (state) {
            AvatarState.IDLE -> color(105, 166, 204)
            AvatarState.LISTENING -> color(91, 210, 145)
            AvatarState.THINKING -> color(185, 164, 119)
            AvatarState.SPEAKING -> color(133, 178, 210)
        }

        canvas.drawCircle(0f, 112f, 3f, paint)

        canvas.restore()
    }
}
