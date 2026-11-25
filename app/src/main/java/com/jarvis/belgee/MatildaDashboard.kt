package com.jarvis.belgee

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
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

    private val backgroundColor = Color.rgb(8, 7, 18)
    private val panelColor = Color.rgb(19, 14, 35)
    private val violet = Color.rgb(174, 91, 255)
    private val lightViolet = Color.rgb(218, 187, 255)
    private val muted = Color.rgb(165, 151, 190)
    private val green = Color.rgb(80, 235, 135)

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
        gravity = Gravity.CENTER
        setPadding(dp(18), dp(12), dp(18), dp(12))
        setBackgroundColor(backgroundColor)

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
            text = "Ⓜ"
            textSize = 42f
            setTextColor(violet)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }

        val titleBlock = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(14), 0, 0, 0)
        }

        val title = TextView(context).apply {
            text = "Матильда"
            textSize = 29f
            setTextColor(lightViolet)
            typeface = Typeface.create(
                "sans-serif-light",
                Typeface.NORMAL
            )
        }

        val subtitle = TextView(context).apply {
            text = "ВАШ АВТОМОБИЛЬНЫЙ ИИ-АССИСТЕНТ"
            textSize = 11f
            setTextColor(muted)
        }

        titleBlock.addView(title)
        titleBlock.addView(subtitle)

        val ready = TextView(context).apply {
            text = "●  СИСТЕМА MATILDA"
            textSize = 13f
            setTextColor(green)
            gravity = Gravity.CENTER
        }

        header.addView(logo, LayoutParams(dp(58), dp(58)))
        header.addView(
            titleBlock,
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        )
        header.addView(ready)

        addView(
            header,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                dp(72)
            )
        )

        addView(
            divider(),
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                dp(1)
            )
        )
    }

    private fun buildMainContent() {
        val content = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
        }

        val identity = panel().apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }

        val portrait = TextView(context).apply {
            text = "М"
            textSize = 76f
            setTextColor(lightViolet)
            gravity = Gravity.CENTER
            typeface = Typeface.create(
                "sans-serif-light",
                Typeface.NORMAL
            )
            background = roundedBackground(
                Color.rgb(37, 20, 65),
                violet,
                28
            )
        }

        val assistantName = TextView(context).apply {
            text = "МАТИЛЬДА"
            textSize = 20f
            setTextColor(lightViolet)
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(4))
            typeface = Typeface.DEFAULT_BOLD
        }

        val greeting = TextView(context).apply {
            text = "Привет! Я готова помочь."
            textSize = 13f
            setTextColor(muted)
            gravity = Gravity.CENTER
        }

        val modelButton = makeButton("ВЫБРАТЬ МОДЕЛЬ VOSK") {
            actions.onChooseModel()
        }

        val voiceButton = makeButton("ПРОВЕРИТЬ ГОЛОС") {
            actions.onTestVoice()
        }

        identity.addView(
            portrait,
            LayoutParams(dp(125), dp(125))
        )
        identity.addView(assistantName)
        identity.addView(greeting)
        identity.addView(
            modelButton,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                dp(42)
            )
        )
        identity.addView(
            voiceButton,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                dp(42)
            )
        )

        val center = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }

        val listeningTitle = TextView(context).apply {
            text = "ГОЛОСОВОЕ УПРАВЛЕНИЕ"
            textSize = 16f
            setTextColor(lightViolet)
            gravity = Gravity.CENTER
        }

        microphoneButton = Button(context).apply {
            text = "🎙"
            textSize = 46f
            setTextColor(Color.WHITE)
            background = roundedBackground(
                Color.rgb(49, 22, 83),
                violet,
                100
            )
            setOnClickListener {
                actions.onStart()
            }
        }

        statusView = TextView(context).apply {
            text = "Матильда готова"
            textSize = 17f
            setTextColor(green)
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(8))
        }

        resultView = TextView(context).apply {
            text = "Здесь появятся распознанные команды и ответы"
            textSize = 14f
            setTextColor(lightViolet)
            gravity = Gravity.CENTER
            maxLines = 4
        }

        val stopButton = makeButton("ОСТАНОВИТЬ") {
            actions.onStop()
        }

        center.addView(listeningTitle)
        center.addView(
            microphoneButton,
            LayoutParams(dp(150), dp(150)).apply {
                topMargin = dp(18)
                bottomMargin = dp(8)
            }
        )
        center.addView(statusView)
        center.addView(resultView)
        center.addView(
            stopButton,
            LayoutParams(dp(190), dp(42))
        )

        val information = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }

        voskView = infoCard(
            "ГОЛОСОВАЯ СИСТЕМА",
            "Vosk: ожидаю модель"
        )

        controllerView = infoCard(
            "АВТОМОБИЛЬНЫЙ КОНТРОЛЛЕР",
            "Lunaris: инициализация"
        )

        commandView = infoCard(
            "ПОСЛЕДНЯЯ КОМАНДА",
            "Команды пока не поступали"
        )

        information.addView(
            voskView,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )
        information.addView(
            controllerView,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )
        information.addView(
            commandView,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        content.addView(
            identity,
            LayoutParams(0, LayoutParams.MATCH_PARENT, 0.9f)
        )
        content.addView(
            center,
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1.15f)
        )
        content.addView(
            information,
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        )

        addView(
            content,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )
    }

    private fun buildBottomBar() {
        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            background = roundedBackground(
                panelColor,
                Color.rgb(91, 48, 145),
                18
            )
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }

        bar.addView(
            bottomButton("⌂", "ГЛАВНЫЙ") {},
            weightedParams()
        )
        bar.addView(
            bottomButton("▥", "ДИАГНОСТИКА") {
                actions.onDiagnostics()
            },
            weightedParams()
        )
        bar.addView(
            bottomButton("⚙", "НАСТРОЙКИ") {
                actions.onSettings()
            },
            weightedParams()
        )
        bar.addView(
            bottomButton("ⓘ", "О МАТИЛЬДЕ") {},
            weightedParams()
        )

        addView(
            bar,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                dp(62)
            )
        )
    }

    private fun infoCard(
        heading: String,
        initialValue: String
    ): TextView {
        return TextView(context).apply {
            text = "$heading\n\n$initialValue"
            textSize = 14f
            setTextColor(lightViolet)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(8), dp(12), dp(8))
            background = roundedBackground(
                panelColor,
                Color.rgb(116, 65, 180),
                16
            )
        }
    }

    private fun panel(): LinearLayout {
        return LinearLayout(context).apply {
            background = roundedBackground(
                panelColor,
                Color.rgb(116, 65, 180),
                20
            )
        }
    }

    private fun makeButton(
        label: String,
        action: () -> Unit
    ): Button {
        return Button(context).apply {
            text = label
            textSize = 11f
            setTextColor(Color.WHITE)
            background = roundedBackground(
                Color.rgb(54, 27, 85),
                violet,
                14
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

            val icon = TextView(context).apply {
                text = symbol
                textSize = 23f
                setTextColor(violet)
                gravity = Gravity.CENTER
            }

            val caption = TextView(context).apply {
                text = label
                textSize = 10f
                setTextColor(lightViolet)
                gravity = Gravity.CENTER
            }

            addView(icon)
            addView(caption)
            setOnClickListener { action() }
        }
    }

    private fun weightedParams(): LayoutParams {
        return LayoutParams(
            0,
            LayoutParams.MATCH_PARENT,
            1f
        )
    }

    private fun divider(): View {
        return View(context).apply {
            setBackgroundColor(Color.rgb(93, 49, 140))
        }
    }

    private fun roundedBackground(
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
        controllerView.text =
            "АВТОМОБИЛЬНЫЙ КОНТРОЛЛЕР\n\n$value"
    }

    fun setListening(listening: Boolean) {
        microphoneButton.text =
            if (listening) "◉" else "🎙"

        microphoneButton.setBackgroundColor(
            if (listening) violet else Color.rgb(49, 22, 83)
        )
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }
}
