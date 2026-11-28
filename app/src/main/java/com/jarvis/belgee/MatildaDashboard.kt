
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
            background = rounded(
                panelLight,
                accent,
                16
            )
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

        buildAvatarPanel().also {
            content.addView(
                it,
                LayoutParams(0, LayoutParams.MATCH_PARENT, 1.05f)
            )
        }

        buildVoicePanel().also {
            content.addView(
                it,
                LayoutParams(0, LayoutParams.MATCH_PARENT, 1.1f)
            )
        }

        buildInformationPanel().also {
            content.addView(
                it,
                LayoutParams(0, LayoutParams.MATCH_PARENT, 0.9f)
            )
        }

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
            text = "ВИРТУАЛЬНЫЙ АССИСТЕНТ"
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

        val avatar = DigitalAvatarView(context)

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
            text = "ЦИФРОВАЯ ЛИЧНОСТЬ"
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

        bar.addView(
            bottomButton("⌂", "ГЛАВНАЯ") {},
            weightedParams()
        )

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
            background = rounded(
                panelColor,
                Color.rgb(57, 75, 96),
                13
            )
        }
    }

    private fun panel(): LinearLayout {
        return LinearLayout(context).apply {
            background = rounded(
                panelColor,
                Color.rgb(57, 75, 96),
                18
            )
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
            background = rounded(
                panelLight,
                Color.rgb(76, 110, 140),
                12
            )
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
        microphoneButton.text =
            if (listening) "◉" else "🎙"

        microphoneButton.background = rounded(
            if (listening) Color.rgb(47, 76, 99)
            else Color.rgb(27, 42, 57),
            accent,
            100
        )
    }

    private fun dp(value: Int): Int {
        return (
            value * resources.displayMetrics.density
        ).toInt()
    }
}

/**
 * Временный графический макет цифрового персонажа.
 * Позже заменяется полноценной моделью или анимацией.
 */
private class DigitalAvatarView(
    context: Context
) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val w = width.toFloat()
        val h = height.toFloat()

        if (w <= 0f || h <= 0f) return

        val cx = w / 2f
        val scale = h / 420f

        canvas.save()
        canvas.translate(cx, h * 0.04f)
        canvas.scale(scale, scale)

        // Световой ореол
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(19, 34, 49)
        canvas.drawCircle(0f, 170f, 115f, paint)

        // Голова
        paint.color = Color.rgb(101, 121, 139)
        canvas.drawOval(
            -31f, 0f, 31f, 72f, paint
        )

        // Волосы
        paint.color = Color.rgb(30, 39, 50)
        val hair = Path().apply {
            moveTo(-31f, 24f)
            quadTo(-42f, -10f, 0f, -10f)
            quadTo(42f, -10f, 31f, 28f)
            lineTo(27f, 62f)
            lineTo(17f, 43f)
            lineTo(-25f, 66f)
            close()
        }
        canvas.drawPath(hair, paint)

        // Шея
        paint.color = Color.rgb(112, 132, 149)
        canvas.drawRect(-10f, 65f, 10f, 94f, paint)

        // Тело и костюм
        paint.color = Color.rgb(35, 44, 57)

        val body = Path().apply {
            moveTo(-12f, 86f)
            lineTo(-38f, 98f)
            lineTo(-55f, 190f)
            lineTo(-35f, 205f)
            lineTo(-29f, 155f)
            lineTo(-26f, 240f)
            lineTo(26f, 240f)
            lineTo(29f, 155f)
            lineTo(35f, 205f)
            lineTo(55f, 190f)
            lineTo(38f, 98f)
            lineTo(12f, 86f)
            close()
        }
        canvas.drawPath(body, paint)

        // Световые контуры костюма
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = Color.rgb(94, 151, 185)
        canvas.drawLine(-26f, 110f, -29f, 235f, paint)
        canvas.drawLine(26f, 110f, 29f, 235f, paint)

        // Ноги
        paint.color = Color.rgb(32, 40, 53)
        paint.strokeWidth = 23f
        paint.strokeCap = Paint.Cap.ROUND

        canvas.drawLine(-15f, 235f, -18f, 365f, paint)
        canvas.drawLine(15f, 235f, 18f, 365f, paint)

        // Обувь
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(20, 28, 38)
        canvas.drawOval(-36f, 355f, -5f, 376f, paint)
        canvas.drawOval(5f, 355f, 36f, 376f, paint)

        // Световые точки
        paint.color = Color.rgb(113, 174, 207)
        canvas.drawCircle(-48f, 125f, 3f, paint)
        canvas.drawCircle(48f, 125f, 3f, paint)
        canvas.drawCircle(0f, 195f, 3f, paint)

        canvas.restore()
    }
}
