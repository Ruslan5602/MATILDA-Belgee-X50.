package com.jarvis.belgee

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Build
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import org.json.JSONArray
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import java.io.BufferedOutputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.zip.ZipInputStream

class MainActivity : Activity(), RecognitionListener {
    private lateinit var voisk: VoiskCommandEngine
    private lateinit var controller: LunarisVehicleController
    private val appCells by lazy { AppCellManager(this) }
    private val presetStore by lazy { CommandPresetStore(this) }
    private lateinit var synonymIndex: VoiskSynonymIndex
    private val synonymPrefs by lazy { getSharedPreferences("matilda_user_synonyms", MODE_PRIVATE) }
    private val settingsTransfer by lazy { SettingsTransfer(this) }
    private val contacts by lazy { VoiskContacts(this) }
    private val splitScreen by lazy { SplitScreenController(this, appCells) }
    private val voiceSettings by lazy { VoiceRecognitionSettings(this) }
    private var lastRecognizedText: String = ""
    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private var audioRecord: AudioRecord? = null
    @Volatile private var captureRunning = false
    @Volatile private var resultQueued = false
    private var captureThread: Thread? = null
    private var lastAudioPlayer: MediaPlayer? = null
    private val lastCommandAudioFile by lazy { File(filesDir, "voice/last_command.wav") }
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private lateinit var statusView: TextView
    private lateinit var transcriptView: TextView
    private lateinit var resultView: TextView
    private lateinit var listenButton: Button
    private val startupButtons = mutableListOf<Button>()
    private var listening = false
    @Volatile private var handlingResult = false
    private var activePresetHandler: Handler? = null
    private var activePresetRunId: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        lastRecognizedText = getSharedPreferences("matilda_voice_settings", MODE_PRIVATE).getString("last_recognized_text", "").orEmpty()
        initTts()

        // Показываем интерфейс сразу. Большой JSON-словарь VOISK (около 4,5 МБ)
        // нельзя разбирать в главном потоке: на планшетах это выглядит как чёрный экран.
        buildDashboard()
        startupButtons.forEach { it.isEnabled = false }
        listenButton.isEnabled = false
        setStatus("ЗАГРУЖАЮ СЛОВАРЬ VOISK…")

        Thread {
            try {
                val loadedVoisk = VoiskCommandEngine(this)
                val loadedSynonyms = VoiskSynonymIndex(this)
                val loadedController = LunarisVehicleController(this)
                runOnUiThread {
                    voisk = loadedVoisk
                    synonymIndex = loadedSynonyms
                    controller = loadedController
                    startupButtons.forEach { it.isEnabled = true }
                    listenButton.isEnabled = true
                    setStatus("VOISK ГОТОВ • ${voisk.uniquePhrases} ФРАЗ")
                    restoreModel()
                    if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), REQ_AUDIO)
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    // Ошибка загрузки словаря не должна блокировать весь интерфейс.
                    // Оставляем доступными настройки, диагностику, Алису и экраны автомобиля.
                    // Команды автомобиля сами проверяют готовность VOISK/Lunaris перед отправкой.
                    startupButtons.forEach { it.isEnabled = true }
                    listenButton.isEnabled = false
                    setStatus("VOISK НЕ ЗАГРУЖЕН • ДОСТУПЕН РЕЖИМ ДИАГНОСТИКИ")
                    setResult("Ошибка загрузки VOISK: ${e.message ?: e.javaClass.simpleName}. Голосовое и автомобильное управление отключено до устранения ошибки.")
                    android.util.Log.e("MatildaStartup", "VOISK initialization failed", e)
                    Toast.makeText(this, "VOISK не загрузился. Настройки и диагностика доступны; автомобильные команды заблокированы.", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun initTts() {
        tts = TextToSpeech(this) { result ->
            ttsReady = result == TextToSpeech.SUCCESS
            if (ttsReady) {
                val localeResult = tts?.setLanguage(Locale("ru", "RU"))
                tts?.setSpeechRate(1.0f)
                tts?.setPitch(1.0f)
                if (localeResult == TextToSpeech.LANG_MISSING_DATA || localeResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    setStatus("Русский голос TTS недоступен на устройстве")
                }
            }
        }
    }

    private fun buildDashboard() {
        startupButtons.clear()
        val bg = Color.rgb(5, 10, 17)
        val panel = Color.rgb(12, 22, 32)
        val panel2 = Color.rgb(17, 31, 43)
        val cyan = Color.rgb(73, 226, 225)
        val white = Color.rgb(238, 247, 250)
        val muted = Color.rgb(127, 157, 172)
        val stroke = Color.rgb(34, 69, 82)
        val violet = Color.rgb(125, 111, 255)

        fun surface(color: Int = panel, radius: Float = 22f) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 14, 16, 14)
            background = GradientDrawable().apply {
                setColor(color)
                cornerRadius = radius
                setStroke(1, stroke)
            }
        }
        fun label(value: String, size: Float, color: Int = white, bold: Boolean = false) =
            text(value, size, color, Gravity.START).apply {
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(1, 2, 1, 2)
            }
        fun action(value: String, primary: Boolean = false, action: () -> Unit) =
            button(value, action).apply {
                startupButtons.add(this)
                textSize = 11f
                minHeight = 46
                setTextColor(if (primary) Color.rgb(4, 25, 31) else white)
                background = GradientDrawable().apply {
                    setColor(if (primary) cyan else Color.rgb(21, 43, 56))
                    cornerRadius = 13f
                    setStroke(1, if (primary) cyan else stroke)
                }
                setPadding(8, 4, 8, 4)
            }
        fun divider() = View(this).apply { setBackgroundColor(stroke) }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 12, 20, 10)
            setBackgroundColor(bg)
        }

        // Верхняя строка: бренд, автомобиль и реальное состояние подсистем.
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(label("MATILDA", 23f, white, true))
        brand.addView(label("АВТОМОБИЛЬНЫЙ ИИ-АССИСТЕНТ  /  BELGEE X50", 9f, muted, true))
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        val carTag = label("BELGEE  X50", 12f, cyan, true).apply {
            gravity = Gravity.CENTER
            setPadding(16, 10, 16, 10)
            background = GradientDrawable().apply {
                setColor(panel2); cornerRadius = 14f; setStroke(1, stroke)
            }
        }
        header.addView(carTag, LinearLayout.LayoutParams(-2, 42).apply { rightMargin = 18 })
        statusView = label("●  ИНИЦИАЛИЗАЦИЯ", 10f, cyan, true).apply { gravity = Gravity.END }
        header.addView(statusView)
        root.addView(header, LinearLayout.LayoutParams(-1, 54))
        root.addView(divider(), LinearLayout.LayoutParams(-1, 1))

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 10)
        }

        // Левая панель: управление автомобилем без перегруженного списка.
        val left = surface()
        left.addView(label("01  /  АВТОМОБИЛЬ", 10f, cyan, true))
        left.addView(label("Автомобиль", 20f, white, true))
        left.addView(label("Быстрый доступ к системам", 10f, muted))
        left.addView(divider(), LinearLayout.LayoutParams(-1, 1).apply { topMargin = 12; bottomMargin = 12 })
        left.addView(label("МИКРОКЛИМАТ", 9f, muted, true))
        left.addView(action("КЛИМАТ") { showClimateMenu() }, LinearLayout.LayoutParams(-1, 48).apply { topMargin = 7 })
        left.addView(action("ОБОГРЕВЫ") { showHeatersMenu() }, LinearLayout.LayoutParams(-1, 48).apply { topMargin = 7 })
        left.addView(divider(), LinearLayout.LayoutParams(-1, 1).apply { topMargin = 13; bottomMargin = 12 })
        left.addView(label("ОТКРЫТИЕ И ДОСТУП", 9f, muted, true))
        left.addView(action("ОКНА") { showVehicleMenu() }, LinearLayout.LayoutParams(-1, 48).apply { topMargin = 7 })
        left.addView(action("ЛЮК  /  ШТОРКА") { showVehicleMenu() }, LinearLayout.LayoutParams(-1, 48).apply { topMargin = 7 })
        left.addView(divider(), LinearLayout.LayoutParams(-1, 1).apply { topMargin = 13; bottomMargin = 12 })
        left.addView(label("СЦЕНАРИИ И СИСТЕМА", 9f, muted, true))
        left.addView(action("СЦЕНАРИИ VOISK") { showPresetManager() }, LinearLayout.LayoutParams(-1, 44).apply { topMargin = 7 })
        left.addView(action("ДИАГНОСТИКА") { showDiagnostics() }, LinearLayout.LayoutParams(-1, 44).apply { topMargin = 7 })
        body.addView(left, LinearLayout.LayoutParams(0, -1, 0.88f).apply { rightMargin = 10 })

        // Центральная сцена: Матильда занимает главное место экрана.
        val hero = surface(Color.rgb(8, 19, 29), 26f).apply {
            gravity = Gravity.CENTER
            setPadding(10, 8, 10, 8)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(10, 34, 46), Color.rgb(8, 16, 27), Color.rgb(22, 20, 48))
            ).apply { cornerRadius = 26f; setStroke(1, Color.rgb(49, 111, 128)) }
        }
        hero.addView(label("ВАШ ГОЛОСОВОЙ ПОМОЩНИК", 9f, cyan, true).apply { gravity = Gravity.CENTER })
        hero.addView(MatildaAvatarView(this), LinearLayout.LayoutParams(-1, 0, 1f))
        hero.addView(label("МАТИЛЬДА", 25f, white, true).apply { gravity = Gravity.CENTER })
        hero.addView(label("Всегда на связи. Управление голосом.", 10f, muted).apply { gravity = Gravity.CENTER })
        val pulse = label("●  ЛОКАЛЬНЫЙ ГОЛОСОВОЙ МОДУЛЬ", 9f, cyan, true).apply {
            gravity = Gravity.CENTER
            setPadding(10, 7, 10, 7)
            background = GradientDrawable().apply {
                setColor(Color.rgb(12, 43, 52)); cornerRadius = 20f
            }
        }
        hero.addView(pulse, LinearLayout.LayoutParams(-2, -2).apply { topMargin = 8 })
        body.addView(hero, LinearLayout.LayoutParams(0, -1, 1.38f).apply { leftMargin = 2; rightMargin = 10 })

        // Правая панель: голосовой диалог и быстрые действия.
        val right = surface(panel2)
        right.addView(label("02  /  ГОЛОСОВОЙ ЦЕНТР", 10f, violet, true))
        right.addView(label("Голосовой центр", 20f, white, true))
        right.addView(label("Командуй. Матильда выполнит.", 10f, muted))
        right.addView(divider(), LinearLayout.LayoutParams(-1, 1).apply { topMargin = 12; bottomMargin = 12 })
        right.addView(label("РАСПОЗНАННАЯ РЕЧЬ", 9f, muted, true))
        transcriptView = label("Ожидаю голосовую команду…", 13f, white).apply {
            minHeight = 66
            setPadding(10, 9, 10, 9)
            background = GradientDrawable().apply { setColor(panel); cornerRadius = 12f }
        }
        right.addView(transcriptView, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = 6 })
        right.addView(label("ОТВЕТ МАТИЛЬДЫ", 9f, muted, true).apply { setPadding(1, 10, 1, 3) })
        resultView = label("Голосовая система загружается", 12f, white).apply {
            minHeight = 52
            setPadding(10, 8, 10, 8)
            background = GradientDrawable().apply { setColor(panel); cornerRadius = 12f }
        }
        right.addView(resultView, LinearLayout.LayoutParams(-1, 0, 0.85f))
        listenButton = action("НАЧАТЬ СЛУШАТЬ", true) { startRecognition() }
        right.addView(listenButton, LinearLayout.LayoutParams(-1, 50).apply { topMargin = 10 })
        val secondary = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        secondary.addView(action("СТОП") { stopRecognition() }, LinearLayout.LayoutParams(0, 44, 1f).apply { rightMargin = 4 })
        secondary.addView(action("АЛИСА") { launchAlice() }, LinearLayout.LayoutParams(0, 44, 1f).apply { leftMargin = 4 })
        right.addView(secondary, LinearLayout.LayoutParams(-1, 44).apply { topMargin = 7 })
        right.addView(action("НАСТРОЙКИ ГОЛОСА") { showVoiceSettings() }, LinearLayout.LayoutParams(-1, 42).apply { topMargin = 7 })
        body.addView(right, LinearLayout.LayoutParams(0, -1, 0.96f).apply { leftMargin = 2 })
        root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))

        // Нижняя навигация в виде компактной панели.
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 6, 0, 0)
        }
        val navParams = { LinearLayout.LayoutParams(0, 44, 1f).apply { setMargins(4, 0, 4, 0) } }
        nav.addView(action("ГЛАВНАЯ", true) { setResult("Главный экран Матильды") }, navParams())
        nav.addView(action("АВТОМОБИЛЬ") { showVehicleMenu() }, navParams())
        nav.addView(action("АЛИСА") { launchAlice() }, navParams())
        nav.addView(action("НАСТРОЙКИ") { showSettingsMenu() }, navParams())
        root.addView(nav, LinearLayout.LayoutParams(-1, 50))
        setContentView(root)
    }

    private fun showVehicleMenu() {
        val entries = listOf(
            "Все окна открыть полностью" to 491,
            "Все окна закрыть" to 492,
            "Люк закрыть" to 12,
            "Люк: режим проветривания" to 21,
            "Люк открыть" to 11,
            "Шторку закрыть" to 102,
            "Шторку открыть" to 101,
            "Левое переднее окно: закрыть" to 500,
            "Левое переднее окно: 25%" to 525,
            "Левое переднее окно: 50%" to 550,
            "Левое переднее окно: открыть" to 599,
            "Правое переднее окно: закрыть" to 600,
            "Правое переднее окно: 25%" to 625,
            "Правое переднее окно: 50%" to 650,
            "Правое переднее окно: открыть" to 699,
            "Левое заднее окно: закрыть" to 700,
            "Левое заднее окно: 25%" to 725,
            "Левое заднее окно: 50%" to 750,
            "Левое заднее окно: открыть" to 799,
            "Правое заднее окно: закрыть" to 800,
            "Правое заднее окно: 25%" to 825,
            "Правое заднее окно: 50%" to 850,
            "Правое заднее окно: открыть" to 899
        )
        AlertDialog.Builder(this)
            .setTitle("ОКНА • ЛЮК • ШТОРКА")
            .setItems(entries.map { it.first }.toTypedArray()) { _, which ->
                executeVehicleCode(entries[which].second)
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun showClimateMenu() {
        val entries = listOf(
            "Климат включить" to 115,
            "Климат выключить" to 113,
            "AUTO включить" to 125,
            "Рециркуляция включить" to 135,
            "Рециркуляция выключить" to 133,
            "A/C включить" to 295,
            "A/C выключить" to 293,
            "MAX включить" to 305,
            "MAX выключить" to 303,
            "Обдув лобового стекла включить" to 145,
            "Обдув лобового стекла выключить" to 143,
            "Вентилятор: уровень 1" to 215,
            "Вентилятор: уровень 2" to 225,
            "Вентилятор: уровень 3" to 235,
            "Вентилятор: уровень 4" to 245,
            "Вентилятор: уровень 5" to 255,
            "Вентилятор: уровень 6" to 265,
            "Вентилятор: уровень 7" to 275,
            "Вентилятор: уровень 8" to 285,
            "Температура 17 °C" to 917,
            "Температура 20 °C" to 920,
            "Температура 23 °C" to 923,
            "Температура 26 °C" to 926,
            "Температура 29 °C" to 929,
            "Температура 32 °C" to 932
        )
        AlertDialog.Builder(this)
            .setTitle("КЛИМАТ • РЕАЛЬНЫЕ КОМАНДЫ VOISK")
            .setItems(entries.map { it.first }.toTypedArray()) { _, which ->
                executeVehicleCode(entries[which].second)
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun showHeatersMenu() {
        val entries = listOf(
            "Подогрев руля включить" to 35,
            "Подогрев руля выключить" to 33,
            "Подогрев форсунок включить" to 45,
            "Подогрев форсунок выключить" to 43,
            "Обогрев лобового стекла включить" to 55,
            "Обогрев лобового стекла выключить" to 53,
            "Обогрев заднего стекла включить" to 65,
            "Обогрев заднего стекла выключить" to 63,
            "Сиденье водителя: выключить" to 380,
            "Сиденье водителя: уровень 1" to 381,
            "Сиденье водителя: уровень 2" to 382,
            "Сиденье водителя: уровень 3" to 383,
            "Сиденье пассажира: выключить" to 390,
            "Сиденье пассажира: уровень 1" to 391,
            "Сиденье пассажира: уровень 2" to 392,
            "Сиденье пассажира: уровень 3" to 393
        )
        AlertDialog.Builder(this)
            .setTitle("ОБОГРЕВЫ • РЕАЛЬНЫЕ КОМАНДЫ VOISK")
            .setItems(entries.map { it.first }.toTypedArray()) { _, which ->
                executeVehicleCode(entries[which].second)
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun executeVehicleCode(code: Int) {
        if (!::voisk.isInitialized || !::controller.isInitialized) {
            setResult("Автомобильный модуль ещё загружается. Команда не отправлена.")
            return
        }
        val match = voisk.commandForCode(code)
        if (match == null) {
            setResult("Код VOISK $code отсутствует в загруженном словаре. Сигнал не отправлен.")
            return
        }
        val command = VehicleCommand(
            match.phrase, match.normalized, match.category,
            match.code, match.action, match.actionCodes
        )
        val result = controller.execute(command)
        when (result.status) {
            VehicleCommandStatus.SENT -> {
                setResult("${match.action}\n${result.description}")
                speak("Команда передана")
            }
            VehicleCommandStatus.UNSUPPORTED -> {
                setResult("${match.action}\nНе поддерживается адаптером: ${result.description}")
                speak("Эта функция не подключена")
            }
            else -> {
                setResult("Команда не выполнена: ${result.description}")
                speak("Не удалось передать команду")
            }
        }
    }

    private fun launchAlice() {
        if (listening) stopRecognition()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                AlertDialog.Builder(this)
                    .setTitle("АЛИСА • НАЗНАЧЕНИЕ ПОМОЩНИКА")
                    .setMessage("Чтобы кнопка запускала именно Алису, назначь приложение Яндекса системным голосовым помощником. Android откроет список доступных помощников. Если Алисы в списке нет, потребуется проверить установленный пакет Алисы на головном устройстве.")
                    .setPositiveButton("Выбрать помощника") { _, _ ->
                        runCatching {
                            startActivityForResult(
                                roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT),
                                REQ_ALICE_ROLE
                            )
                        }.onFailure { setResult("Не удалось открыть выбор помощника: ${it.message}") }
                    }
                    .setNegativeButton("Отмена", null)
                    .show()
                return
            }
        }

        val resolved = packageManager.resolveActivity(
            Intent(Intent.ACTION_ASSIST),
            PackageManager.MATCH_DEFAULT_ONLY
        )
        val packageName = resolved?.activityInfo?.packageName.orEmpty()
        if (packageName.startsWith("ru.yandex", ignoreCase = true)) {
            openSystemAssistant()
        } else {
            AlertDialog.Builder(this)
                .setTitle("АЛИСА НЕ НАЗНАЧЕНА")
                .setMessage("На устройстве не удалось подтвердить, что системным помощником назначена Алиса. Открой настройки голосового ввода Android и выбери помощника Яндекса. Матильда и офлайн-команды VOISK продолжат работать независимо.")
                .setPositiveButton("Настройки голосового ввода") { _, _ ->
                    runCatching { startActivity(Intent("android.settings.VOICE_INPUT_SETTINGS")) }
                        .onFailure { setResult("Настройки голосового ввода недоступны: ${it.message}") }
                }
                .setNegativeButton("Закрыть", null)
                .show()
        }
    }

    private fun openSystemAssistant() {
        runCatching {
            startActivity(Intent(Intent.ACTION_ASSIST))
            setResult("Передала управление системному помощнику Яндекса. Для возврата нажми «Назад».")
        }.onFailure {
            setResult("Не удалось запустить Алису: ${it.message ?: it.javaClass.simpleName}")
        }
    }

    private fun showSettingsMenu() {
        val items = arrayOf("Настройки распознавания и речи", "Выбрать ZIP-модель Vosk", "Диагностика", "Редактор синонимов VOISK", "Конструктор сценариев VOISK", "Bluetooth-контакты", "Синхронизировать телефонную книгу", "Ячейки приложений 1–5", "Настроить Split-экран", "Экспорт настроек", "Импорт настроек", "Тест голоса", "Последняя распознанная команда — аудио")
        AlertDialog.Builder(this).setTitle("НАСТРОЙКИ МАТИЛЬДЫ").setItems(items) { _, which ->
            when (which) {
                0 -> showVoiceSettings()
                1 -> chooseModel()
                2 -> showDiagnostics()
                3 -> showSynonymEditor()
                4 -> showPresetManager()
                5 -> showContacts()
                6 -> syncContacts()
                7 -> AlertDialog.Builder(this).setTitle("ВЫБЕРИ ЯЧЕЙКУ ПРИЛОЖЕНИЯ")
                    .setItems(arrayOf("Ячейка 1", "Ячейка 2", "Ячейка 3", "Ячейка 4", "Ячейка 5")) { _, cell -> showAppCellPicker(cell + 1) }
                    .setNegativeButton("Отмена", null).show()
                8 -> configureDefaultSplit()
                9 -> exportSettings()
                10 -> importSettings()
                11 -> speak("Привет! Я Матильда. Голосовая система готова.")
                12 -> playLastCommandAudio()
            }
        }.setNegativeButton("Закрыть", null).show()
    }

    private fun text(value: String, size: Float, color: Int, gravityValue: Int) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color); gravity = gravityValue
        setPadding(12, 14, 12, 14)
    }
    private fun weighted() = LinearLayout.LayoutParams(0, 56, 1f).apply { setMargins(4, 5, 4, 5) }
    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 12f; setTextColor(Color.rgb(235, 237, 236))
        setBackgroundColor(Color.rgb(38, 42, 44)); isAllCaps = false
        setOnClickListener {
            try {
                action()
            } catch (error: Throwable) {
                android.util.Log.e("MatildaButton", "Button action failed: $label", error)
                val details = error.message ?: error.javaClass.simpleName
                setResult("Ошибка кнопки «$label»: $details")
                Toast.makeText(
                    this@MainActivity,
                    "Ошибка кнопки «$label»: $details",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
    private fun setStatus(message: String) {
        runOnUiThread {
            // TTS initialization is asynchronous and may complete before the dashboard exists.
            if (::statusView.isInitialized) statusView.text = message
        }
    }

    private fun setResult(message: String) {
        runOnUiThread {
            if (::resultView.isInitialized) resultView.text = message
        }
    }

        private fun showPresetManager() {
        val presets = presetStore.all()
        val labels = presets.map { preset ->
            val details = preset.steps.joinToString(" → ") { it.describe() }
            "${preset.name}  •  $details"
        }.toMutableList()
        labels += "＋ Создать сценарий"
        AlertDialog.Builder(this).setTitle("КОНСТРУКТОР СЦЕНАРИЕВ VOISK")
            .setItems(labels.toTypedArray()) { _, which ->
                if (which == presets.size) showPresetEditor(null) else {
                    val selected = presets[which]
                    AlertDialog.Builder(this).setTitle(selected.name)
                        .setMessage("Фразы: ${selected.phrase.ifBlank { "не заданы" }}\nШаги:\n${selected.steps.mapIndexed { i, step -> "${i + 1}. ${step.describe()}" }.joinToString("\n")}\n\nПауза между шагами: ${selected.delayMs} мс")
                        .setPositiveButton("Выполнить") { _, _ -> executePreset(selected) }
                        .setNeutralButton("Изменить") { _, _ -> showPresetEditor(selected) }
                        .setNegativeButton("Удалить", null)
                        .create().also { dialog ->
                            dialog.setOnShowListener { dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                                presetStore.delete(selected.id); dialog.dismiss(); showPresetManager()
                            } }
                            dialog.show()
                        }
                }
            }.setNegativeButton("Закрыть", null).show()
    }

    private fun showPresetEditor(existing: CommandPresetStore.Preset?) {
        val steps = (existing?.steps ?: emptyList()).toMutableList()
        val name = android.widget.EditText(this).apply { hint = "Название сценария"; setText(existing?.name.orEmpty()) }
        val phrase = android.widget.EditText(this).apply { hint = "Голосовые фразы через запятую"; setText(existing?.phrase.orEmpty()) }
        val code = android.widget.EditText(this).apply { hint = "Код VOISK или несколько через +"; inputType = 2 }
        val delay = android.widget.EditText(this).apply { hint = "Пауза между шагами, мс"; inputType = 2; setText((existing?.delayMs ?: 0L).toString()) }
        val list = text("", 13f, Color.WHITE, Gravity.START)
        fun refresh() { list.text = if (steps.isEmpty()) "Шаги пока не добавлены" else steps.mapIndexed { i, step -> "${i + 1}. ${step.describe()}" }.joinToString("\n") }
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 8, 24, 0) }
        panel.addView(name); panel.addView(phrase); panel.addView(delay); panel.addView(code)
        panel.addView(button("＋ ДОБАВИТЬ КОМАНДУ VOISK") {
            try {
                val parsed = code.text.toString().split('+').map { it.trim().toInt() }
                require(parsed.isNotEmpty() && parsed.size <= 64 && parsed.all { it >= 0 })
                steps.addAll(parsed.map { CommandPresetStore.Step(CommandPresetStore.Step.TYPE_VEHICLE, code = it) })
                code.text.clear(); refresh()
            } catch (e: Exception) { Toast.makeText(this, "Введи корректные числовые коды через +", Toast.LENGTH_LONG).show() }
        })
        panel.addView(button("＋ ЗАПУСТИТЬ ПРИЛОЖЕНИЕ ИЗ ЯЧЕЙКИ") {
            choosePresetCell("Выбери ячейку приложения") { cell ->
                if (appCells.snapshot().none { it.number == cell }) Toast.makeText(this, "Ячейка $cell не настроена", Toast.LENGTH_SHORT).show()
                else { steps += CommandPresetStore.Step(CommandPresetStore.Step.TYPE_APP, cell = cell); refresh() }
            }
        })
        panel.addView(button("＋ SPLIT: ЛЕВОЕ + ПРАВОЕ ПРИЛОЖЕНИЕ") {
            choosePresetCell("Выбери приложение слева") { left ->
                choosePresetCell("Выбери приложение справа") { right ->
                    if (left == right) Toast.makeText(this, "Для Split нужны две разные ячейки", Toast.LENGTH_SHORT).show()
                    else if (appCells.snapshot().none { it.number == left } || appCells.snapshot().none { it.number == right }) Toast.makeText(this, "Сначала настрой обе ячейки приложений", Toast.LENGTH_SHORT).show()
                    else { steps += CommandPresetStore.Step(CommandPresetStore.Step.TYPE_SPLIT, leftCell = left, rightCell = right); refresh() }
                }
            }
        })
        panel.addView(button("УПРАВЛЕНИЕ ШАГАМИ: ИЗМЕНИТЬ / ПЕРЕМЕСТИТЬ / УДАЛИТЬ") {
            if (steps.isEmpty()) { Toast.makeText(this, "Сначала добавь шаги", Toast.LENGTH_SHORT).show(); return@button }
            val labels = steps.mapIndexed { i, step -> "${i + 1}. ${step.describe()}" }.toTypedArray()
            AlertDialog.Builder(this).setTitle("Выбери шаг сценария").setItems(labels) { _, index ->
                val selected = steps[index]
                val actions = if (selected.type == CommandPresetStore.Step.TYPE_VEHICLE)
                    arrayOf("Изменить код VOISK", "Переместить выше", "Переместить ниже", "Удалить шаг")
                else arrayOf("Изменить параметры шага", "Переместить выше", "Переместить ниже", "Удалить шаг")
                AlertDialog.Builder(this).setTitle("Шаг ${index + 1}").setItems(actions) { _, action ->
                    when (action) {
                        0 -> if (selected.type == CommandPresetStore.Step.TYPE_VEHICLE) {
                            val edit = android.widget.EditText(this).apply { inputType = 2; setText(selected.code.toString()) }
                            AlertDialog.Builder(this).setTitle("Код VOISK").setView(edit)
                                .setPositiveButton("Применить") { _, _ ->
                                    val newCode = edit.text.toString().trim().toIntOrNull()
                                    if (newCode == null || newCode < 0 || voisk.commandForCode(newCode) == null) Toast.makeText(this, "Такого кода нет в словаре VOISK", Toast.LENGTH_LONG).show()
                                    else { steps[index] = selected.copy(code = newCode); refresh() }
                                }.setNegativeButton("Отмена", null).show()
                        } else if (selected.type == CommandPresetStore.Step.TYPE_APP) {
                            choosePresetCell("Новая ячейка приложения") { cell ->
                                if (!appCells.isAvailable(cell)) Toast.makeText(this, "Ячейка не настроена или приложение недоступно", Toast.LENGTH_SHORT).show()
                                else { steps[index] = selected.copy(cell = cell); refresh() }
                            }
                        } else {
                            choosePresetCell("Новое приложение слева") { left -> choosePresetCell("Новое приложение справа") { right ->
                                if (left == right || !appCells.isAvailable(left) || !appCells.isAvailable(right)) Toast.makeText(this, "Выбери две разные настроенные ячейки", Toast.LENGTH_SHORT).show()
                                else { steps[index] = selected.copy(leftCell = left, rightCell = right); refresh() }
                            } }
                        }
                        1, 2 -> {
                            val target = if (action == 1) index - 1 else index + 1
                            if (target in steps.indices) { val moved = steps.removeAt(index); steps.add(target, moved); refresh() }
                        }
                        3 -> { steps.removeAt(index); refresh() }
                    }
                }.setNegativeButton("Отмена", null).show()
            }.setNegativeButton("Закрыть", null).show()
        })
        panel.addView(button("ПРОВЕРИТЬ СЦЕНАРИЙ ПЕРЕД СОХРАНЕНИЕМ") {
            try {
                require(name.text.toString().isNotBlank()) { "Укажи название сценария" }
                require(steps.isNotEmpty()) { "Добавь хотя бы один шаг" }
                require(steps.size <= 64) { "Максимум 64 шага" }
                val pause = delay.text.toString().trim().toLongOrNull() ?: 0L
                require(pause in 0L..60_000L) { "Пауза должна быть от 0 до 60000 мс" }
                steps.forEachIndexed { index, step -> when (step.type) {
                    CommandPresetStore.Step.TYPE_VEHICLE -> require(voisk.commandForCode(step.code) != null) { "Шаг ${index + 1}: код ${step.code} отсутствует в словаре" }
                    CommandPresetStore.Step.TYPE_APP -> require(appCells.isAvailable(step.cell)) { "Шаг ${index + 1}: приложение в ячейке ${step.cell} недоступно" }
                    CommandPresetStore.Step.TYPE_SPLIT -> require(step.leftCell != step.rightCell && appCells.isAvailable(step.leftCell) && appCells.isAvailable(step.rightCell)) { "Шаг ${index + 1}: проверь обе ячейки Split" }
                } }
                Toast.makeText(this, "Проверка пройдена: ${steps.size} шагов. Сценарий можно сохранить.", Toast.LENGTH_LONG).show()
            } catch (e: Exception) { Toast.makeText(this, e.message ?: "Проверка не пройдена", Toast.LENGTH_LONG).show() }
        })
        panel.addView(list)
        refresh()
        AlertDialog.Builder(this).setTitle(if (existing == null) "НОВЫЙ СЦЕНАРИЙ" else "РЕДАКТИРОВАТЬ СЦЕНАРИЙ").setView(panel)
            .setPositiveButton("Сохранить", null).setNegativeButton("Отмена", null).create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        try {
                            val pause = delay.text.toString().trim().toLongOrNull() ?: 0L
                            presetStore.saveSteps(name.text.toString(), phrase.text.toString(), steps, pause, existing?.id)
                            dialog.dismiss(); Toast.makeText(this, "Сценарий сохранён", Toast.LENGTH_SHORT).show(); showPresetManager()
                        } catch (e: Exception) { Toast.makeText(this, e.message ?: "Проверь сценарий", Toast.LENGTH_LONG).show() }
                    }
                }
                dialog.show()
            }
    }

    private fun choosePresetCell(title: String, selected: (Int) -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setItems((1..5).map { cell ->
            val label = appCells.label(cell) ?: "не настроена"
            "$cell — $label"
        }.toTypedArray()) { _, which -> selected(which + 1) }.setNegativeButton("Отмена", null).show()
    }

    private fun configureDefaultSplit() {
        choosePresetCell("Приложение слева") { left ->
            choosePresetCell("Приложение справа") { right ->
                if (left == right) {
                    setResult("Для Split выбери две разные ячейки")
                } else if (appCells.snapshot().none { it.number == left } || appCells.snapshot().none { it.number == right }) {
                    setResult("Сначала настрой выбранные ячейки приложений")
                } else {
                    splitScreen.setDefaultCells(left, right)
                    setResult("Split по умолчанию: ${appCells.label(left)} слева + ${appCells.label(right)} справа")
                }
            }
        }
    }

    private fun cancelPresetExecution() {
        val handler = activePresetHandler
        if (handler == null) {
            setResult("Активного сценария нет")
            return
        }
        activePresetRunId++
        handler.removeCallbacksAndMessages(null)
        controller.cancelPending()
        activePresetHandler = null
        setResult("Выполнение сценария отменено. Уже отправленные сигналы отменить нельзя.")
    }

    private fun executePreset(preset: CommandPresetStore.Preset) {
        val steps = preset.steps
        if (steps.isEmpty()) { setResult("Сценарий пуст"); return }

        // Validate every step before the first side effect.
        for ((index, step) in steps.withIndex()) {
            when (step.type) {
                CommandPresetStore.Step.TYPE_VEHICLE -> {
                    val match = voisk.commandForCode(step.code)
                    if (match == null) { setResult("Сценарий не запущен: код ${step.code} не найден (шаг ${index + 1})"); return }
                    val command = VehicleCommand(match.phrase, match.normalized, match.category, match.code, match.action, match.actionCodes)
                    if (!controller.canHandle(command)) { setResult("Сценарий не запущен: Lunaris не поддерживает код ${step.code} (шаг ${index + 1})"); return }
                }
                CommandPresetStore.Step.TYPE_APP -> if (!appCells.isAvailable(step.cell)) {
                    setResult("Сценарий не запущен: приложение в ячейке ${step.cell} не настроено или недоступно (шаг ${index + 1})"); return
                }
                CommandPresetStore.Step.TYPE_SPLIT -> if (step.leftCell == step.rightCell || !appCells.isAvailable(step.leftCell) || !appCells.isAvailable(step.rightCell)) {
                    setResult("Сценарий не запущен: проверь две разные настроенные ячейки Split (шаг ${index + 1})"); return
                }
                else -> { setResult("Сценарий не запущен: неизвестный тип шага ${index + 1}"); return }
            }
        }

        // A new run supersedes callbacks from the previous scenario and any
        // controller-owned delayed macro tail (for example, timed airing).
        activePresetHandler?.removeCallbacksAndMessages(null)
        controller.cancelPending()
        val handler = Handler(Looper.getMainLooper())
        activePresetHandler = handler
        val runId = ++activePresetRunId
        setResult("Сценарий «${preset.name}» проверен. Выполняю ${steps.size} шагов… Для остановки нажми «ОТМЕНИТЬ СЦЕНАРИЙ».")

        fun finish(message: String) {
            if (activePresetRunId != runId) return
            handler.removeCallbacksAndMessages(null)
            activePresetHandler = null
            setResult(message)
        }

        fun runStep(index: Int) {
            if (activePresetRunId != runId) return
            if (index >= steps.size) {
                finish("Сценарий «${preset.name}» завершён. Передача сигналов не подтверждает физическое выполнение автомобиля.")
                return
            }
            val step = steps[index]
            val outcome: String
            val succeeded: Boolean
            when (step.type) {
                CommandPresetStore.Step.TYPE_VEHICLE -> {
                    val match = voisk.commandForCode(step.code)
                    if (match == null) { finish("Сценарий остановлен: код ${step.code} исчез из словаря (шаг ${index + 1})"); return }
                    val command = VehicleCommand(match.phrase, match.normalized, match.category, match.code, match.action, match.actionCodes)
                    val result = controller.execute(command)
                    succeeded = result.status == VehicleCommandStatus.SENT
                    outcome = if (succeeded) "Сигнал VOISK ${step.code} передан в Lunaris" else "${result.status}: ${result.description}"
                                    }
                CommandPresetStore.Step.TYPE_APP -> {
                    when (val result = appCells.launch(step.cell)) {
                        is AppCellManager.LaunchResult.Started -> { succeeded = true; outcome = "Запущено приложение ${result.label}" }
                        is AppCellManager.LaunchResult.NotConfigured -> { succeeded = false; outcome = "Ячейка ${step.cell} не настроена" }
                        is AppCellManager.LaunchResult.Unavailable -> { succeeded = false; outcome = "Приложение ${result.packageName} недоступно" }
                        is AppCellManager.LaunchResult.Failed -> { succeeded = false; outcome = "Ошибка запуска: ${result.reason}" }
                    }
                }
                CommandPresetStore.Step.TYPE_SPLIT -> {
                    when (val result = splitScreen.launch(step.leftCell, step.rightCell)) {
                        is SplitScreenController.Result.Sent -> { succeeded = true; outcome = "Запрос Split передан: ${result.left} слева, ${result.right} справа" }
                        is SplitScreenController.Result.NotConfigured -> { succeeded = false; outcome = "Ячейка ${result.cell} не настроена" }
                        is SplitScreenController.Result.Unavailable -> { succeeded = false; outcome = "Приложение ${result.packageName} недоступно" }
                        is SplitScreenController.Result.Failed -> { succeeded = false; outcome = "Ошибка Split: ${result.message}" }
                    }
                }
                else -> { finish("Сценарий остановлен: неизвестный тип шага ${index + 1}"); return }
            }
            setResult("Сценарий «${preset.name}»: шаг ${index + 1}/${steps.size}. $outcome")
            if (!succeeded) {
                finish("Сценарий «${preset.name}» остановлен на шаге ${index + 1}: $outcome. Следующие шаги не выполнялись.")
                return
            }
            if (index + 1 < steps.size) {
                handler.postDelayed({ runStep(index + 1) }, preset.delayMs)
            } else {
                finish("Сценарий «${preset.name}» завершён. Все шаги переданы; физическое выполнение автомобиля не подтверждено.")
            }
        }
        runStep(0)
    }

    private fun exportSettings() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "matilda_voisk_settings.json")
        }
        startActivityForResult(intent, REQ_SETTINGS_EXPORT)
    }

    private fun importSettings() {
        AlertDialog.Builder(this)
            .setTitle("Импорт настроек VOISK")
            .setMessage("Импорт заменит текущие пользовательские пресеты, ячейки приложений и пользовательские синонимы данными из выбранного JSON-файла. Сначала экспортируй резервную копию текущих настроек.")
            .setPositiveButton("Выбрать файл") { _, _ ->
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "application/json"
                }
                startActivityForResult(intent, REQ_SETTINGS_IMPORT)
            }
            .setNegativeButton("Отмена", null).show()
    }

    private fun restoreModel() {
        val dir = File(filesDir, "vosk_model")
        val candidate = findModelDirectory(dir)
        if (candidate != null) loadModel(candidate) else setStatus("МОДЕЛЬ VOSK НЕ УСТАНОВЛЕНА • ВЫБЕРИ ZIP")
    }

    private fun chooseModel() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "application/zip"
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQ_MODEL)
    }

    @Deprecated("Legacy document picker callback retained for minSdk compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_ALICE_ROLE) {
            if (resultCode == RESULT_OK) {
                openSystemAssistant()
            } else {
                setResult("Выбор помощника отменён. Матильда продолжает работать автономно.")
            }
            return
        }
        if (resultCode != RESULT_OK || data?.data == null) return
        if (requestCode == REQ_SETTINGS_EXPORT) {
            runCatching {
                contentResolver.openOutputStream(data.data!!)?.use { output -> output.write(settingsTransfer.exportJson().toByteArray(Charsets.UTF_8)) }
                    ?: error("Не удалось открыть файл для записи")
            }.onSuccess { setResult("Резервная копия настроек сохранена.") }
                .onFailure { setResult("Ошибка экспорта: ${it.message}") }
            return
        }
        if (requestCode == REQ_SETTINGS_IMPORT) {
                   runCatching {
                val raw = contentResolver.openInputStream(data.data!!)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: error("Не удалось прочитать файл")
                settingsTransfer.importJson(raw)
                synonymIndex = VoiskSynonymIndex(this)
                voisk = VoiskCommandEngine(this)
            }.onSuccess {
                setResult("Настройки импортированы. Голосовой индекс обновлён без перезапуска.")
                Toast.makeText(this, "Импорт завершён", Toast.LENGTH_LONG).show()
            }.onFailure { setResult("Импорт отменён: ${it.message}") }     
        }
        if (requestCode != REQ_MODEL) return
        stopRecognition()
        Thread {
            try {
                val target = File(filesDir, "vosk_model")
                target.deleteRecursively(); target.mkdirs()
                var total = 0L
                contentResolver.openInputStream(data.data!!)?.use { input ->
                    ZipInputStream(input).use { zip ->
                        var entry = zip.nextEntry
                        val root = target.canonicalFile
                        while (entry != null) {
                            val out = File(target, entry.name)
                            if (!out.canonicalFile.path.startsWith(root.path + File.separator) && out.canonicalFile != root) throw SecurityException("Недопустимый путь в ZIP")
                            if (entry.isDirectory) out.mkdirs() else {
                                out.parentFile?.mkdirs()
                                FileOutputStream(out).use { output ->
                                    val buffer = ByteArray(8192); var n: Int
                                    while (zip.read(buffer).also { n = it } > 0) {
                                        total += n
                                        if (total > MAX_MODEL_BYTES) throw IllegalArgumentException("Архив модели превышает 500 МБ")
                                        output.write(buffer, 0, n)
                                    }
                                }
                            }
                            zip.closeEntry(); entry = zip.nextEntry
                        }
                    }
                } ?: throw IllegalStateException("Не удалось открыть ZIP")
                val modelDir = findModelDirectory(target) ?: throw IllegalArgumentException("В ZIP не найдена модель Vosk (am/conf)")
                runOnUiThread { loadModel(modelDir) }
            } catch (e: Exception) {
                runOnUiThread { setStatus("ОШИБКА МОДЕЛИ: ${e.message}"); Toast.makeText(this, e.message, Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun findModelDirectory(root: File): File? {
        if (!root.exists()) return null
        if (File(root, "am").exists() && File(root, "conf").exists()) return root
        return root.walkTopDown().maxDepth(5).firstOrNull { it.isDirectory && File(it, "am").exists() && File(it, "conf").exists() }
    }

    private fun loadModel(dir: File) {
        stopRecognition()
        setStatus("ЗАГРУЖАЮ МОДЕЛЬ VOSK…")
        Thread {
            var loaded: Model? = null
            var failure: Exception? = null
            try {
                loaded = Model(dir.absolutePath)
            } catch (e: Exception) {
                failure = e
            }
            runOnUiThread {
                if (loaded != null) {
                    try { model?.close() } catch (_: Exception) {}
                    model = loaded
                    setStatus("VOSK ГОТОВ • ${voisk.uniquePhrases} УНИКАЛЬНЫХ ФРАЗ")
                    setResult("Модель речи загружена. Можно начинать распознавание.")
                } else {
                    setStatus("ОШИБКА ЗАГРУЗКИ VOSK: ${failure?.message}")
                    setResult("Не удалось открыть модель речи.")
                }
            }
        }.start()
    }

    private fun startRecognition() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), REQ_AUDIO); return
        }
        val loaded = model
        if (loaded == null) { setStatus("СНАЧАЛА ЗАГРУЗИ ZIP-МОДЕЛЬ VOSK"); return }
        try {
            stopSpeechOnly()
            val activeRecognizer = Recognizer(loaded, 16000.0f)
            recognizer = activeRecognizer
            val endpointApplied = voiceSettings.applyTo(activeRecognizer)
            if (!endpointApplied) setStatus("VOSK: API настройки задержек недоступен; используются параметры движка")
            val minBytes = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            require(minBytes > 0) { "Устройство не поддерживает запись PCM 16 кГц" }
            val recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                16000,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBytes * 2, 4096)
            )
            check(recorder.state == AudioRecord.STATE_INITIALIZED) { "Не удалось инициализировать AudioRecord" }
            audioRecord = recorder
            listening = true; handlingResult = false
            recorder.startRecording()
            captureRunning = true
            captureThread = Thread({ captureAudioLoop(recorder, activeRecognizer) }, "Matilda-Vosk-Audio").apply { start() }
            listenButton.text = "СЛУШАЮ…"
            setStatus("МИКРОФОН АКТИВЕН • VOSK + СОХРАНЕНИЕ ПОСЛЕДНЕЙ ФРАЗЫ")
        } catch (e: Exception) {
            stopSpeechOnly()
            listening = false
            setStatus("ОШИБКА МИКРОФОНА: ${e.message}")
            runOnUiThread { listenButton.text = "НАЧАТЬ СЛУШАТЬ" }
        }
    }

    /** One AudioRecord owns the microphone; the same PCM frames feed Vosk and the local last-utterance buffer. */
    private fun captureAudioLoop(recorder: AudioRecord, activeRecognizer: Recognizer) {
        val buffer = ByteArray(4096)
        val utterance = PcmUtteranceBuffer(MAX_UTTERANCE_BYTES)
        try {
            while (captureRunning && !Thread.currentThread().isInterrupted) {
                val count = recorder.read(buffer, 0, buffer.size)
                if (count <= 0) {
                    if (count == AudioRecord.ERROR_INVALID_OPERATION || count == AudioRecord.ERROR_BAD_VALUE) {
                        captureRunning = false
                        runOnUiThread {
                            listening = false
                            stopSpeechOnly()
                            listenButton.text = "НАЧАТЬ СЛУШАТЬ"
                            setStatus("ОШИБКА ЧТЕНИЯ МИКРОФОНА: $count")
                        }
                        break
                    }
                    continue
                }
                utterance.append(buffer, count)
                val endpoint = activeRecognizer.acceptWaveForm(buffer, count)
                if (endpoint) {
                    val result = activeRecognizer.result
                    val text = runCatching { JSONObject(result).optString("text") }.getOrDefault("")
                    if (text.isNotBlank() && !resultQueued && !handlingResult) {
                        writeLastCommandWav(utterance.snapshot())
                        resultQueued = true
                        runOnUiThread {
                            resultQueued = false
                            handleHypothesis(result)
                        }
                    }
                    utterance.clear()
                } else {
                    val partial = activeRecognizer.partialResult
                    val text = runCatching { JSONObject(partial).optString("partial") }.getOrDefault("")
                    if (text.isNotBlank()) runOnUiThread {
                        if (listening && !handlingResult) transcriptView.text = "СЛЫШУ: $text"
                    }
                }
            }
        } catch (e: Exception) {
            if (captureRunning) {
                captureRunning = false
                runOnUiThread {
                    listening = false
                    stopSpeechOnly()
                    setStatus("ОШИБКА VOSK/МИКРОФОНА: ${e.message}")
                    listenButton.text = "НАЧАТЬ СЛУШАТЬ"
                }
            }
        }
            }

    private fun stopSpeechOnly() {
        captureRunning = false
        resultQueued = false
        val recorder = audioRecord
        try { if (recorder?.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop() } catch (_: Exception) {}
        try { captureThread?.join(700) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
        captureThread = null
        try { recorder?.release() } catch (_: Exception) {}
        audioRecord = null
        try { recognizer?.close() } catch (_: Exception) {}
        recognizer = null
    }

    private fun writeLastCommandWav(pcm: ByteArray) {
        if (pcm.isEmpty()) return
        runCatching {
            lastCommandAudioFile.parentFile?.mkdirs()
            val temp = File(lastCommandAudioFile.parentFile, "last_command.wav.tmp")
            BufferedOutputStream(FileOutputStream(temp)).use { out ->
                out.write(wavHeader(pcm.size))
                out.write(pcm)
            }
            try {
                Files.move(temp.toPath(), lastCommandAudioFile.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), lastCommandAudioFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }.onFailure { error -> runOnUiThread { setStatus("КОМАНДА РАСПОЗНАНА, НО АУДИО НЕ СОХРАНЕНО: ${error.message}") } }
    }

    private fun wavHeader(dataLength: Int): ByteArray {
        val sampleRate = 16000
        val channels = 1
        val bits = 16
        val byteRate = sampleRate * channels * bits / 8
        val header = ByteArray(44)
        fun putInt(offset: Int, value: Int) { for (i in 0..3) header[offset + i] = (value ushr (8 * i)).toByte() }
        fun putShort(offset: Int, value: Int) { header[offset] = value.toByte(); header[offset + 1] = (value ushr 8).toByte() }
        "RIFF".toByteArray(Charsets.US_ASCII).copyInto(header, 0)
        putInt(4, 36 + dataLength)
        "WAVEfmt ".toByteArray(Charsets.US_ASCII).copyInto(header, 8)
        putInt(16, 16); putShort(20, 1); putShort(22, channels)
        putInt(24, sampleRate); putInt(28, byteRate); putShort(32, channels * bits / 8); putShort(34, bits)
        "data".toByteArray(Charsets.US_ASCII).copyInto(header, 36)
        putInt(40, dataLength)
        return header
    }

    private fun playLastCommandAudio() {
        if (!lastCommandAudioFile.isFile || lastCommandAudioFile.length() <= 44L) {
            Toast.makeText(this, "Аудиозаписи последней команды пока нет", Toast.LENGTH_SHORT).show()
            return
        }
        val resume = listening
        listening = false
        stopSpeechOnly()
        try { lastAudioPlayer?.release() } catch (_: Exception) {}
        lastAudioPlayer = MediaPlayer().apply {
            setDataSource(lastCommandAudioFile.absolutePath)
            setOnCompletionListener {
                it.release(); lastAudioPlayer = null
                if (resume && model != null) { listening = true; startRecognition() }
            }
            setOnErrorListener { player, _, _ ->
                player.release(); lastAudioPlayer = null
                setStatus("НЕ УДАЛОСЬ ВОСПРОИЗВЕСТИ ПОСЛЕДНЮЮ ЗАПИСЬ")
                if (resume && model != null) { listening = true; startRecognition() }
                true
            }
            prepare(); start()
        }
        setStatus("ВОСПРОИЗВЕДЕНИЕ АУДИО ПОСЛЕДНЕЙ КОМАНДЫ")
    }

    private fun stopRecognition() {
        listening = false; handlingResult = false
        stopSpeechOnly()
        listenButton.text = "НАЧАТЬ СЛУШАТЬ"
        setStatus("РАСПОЗНАВАНИЕ ОСТАНОВЛЕНО")
    }

    override fun onPartialResult(hypothesis: String?) {
        if (hypothesis.isNullOrBlank()) return
        val phrase = try { JSONObject(hypothesis).optString("partial") } catch (_: Exception) { "" }
        if (phrase.isNotBlank()) runOnUiThread { transcriptView.text = "СЛЫШУ: $phrase" }
    }
    override fun onResult(hypothesis: String?) = handleHypothesis(hypothesis)
    override fun onFinalResult(hypothesis: String?) = handleHypothesis(hypothesis)
    private fun handleHypothesis(hypothesis: String?) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            runOnUiThread { handleHypothesis(hypothesis) }
            return
        }
        if (hypothesis.isNullOrBlank() || handlingResult) return
        val phrase = try { JSONObject(hypothesis).optString("text") } catch (_: Exception) { "" }
        if (phrase.isBlank()) return
        handlingResult = true
        lastRecognizedText = phrase
        getSharedPreferences("matilda_voice_settings", MODE_PRIVATE).edit().putString("last_recognized_text", phrase).apply()
        runOnUiThread { transcriptView.text = "РАСПОЗНАНО: $phrase" }
        processCommand(phrase)
    }
    override fun onError(exception: Exception?) {
        setStatus("ОШИБКА РАСПОЗНАВАНИЯ: ${exception?.message ?: "неизвестно"}")
        listening = false; runOnUiThread { listenButton.text = "НАЧАТЬ СЛУШАТЬ" }
    }
    override fun onTimeout() {
        listening = false; runOnUiThread { listenButton.text = "НАЧАТЬ СЛУШАТЬ"; setStatus("ПАУЗА РАСПОЗНАВАНИЯ") }
    }

    private fun processCommand(phrase: String) {
        if (handleContactVoiceCommand(phrase)) return
        val quickLaunch = appCells.findByVoiceAlias(phrase)
        if (quickLaunch != null) {
            when (val launch = appCells.launch(quickLaunch.number)) {
                is AppCellManager.LaunchResult.Started -> { setResult("Быстрый запуск: ${quickLaunch.label} • ячейка ${quickLaunch.number}"); speak("Открываю ${quickLaunch.label}") }
                is AppCellManager.LaunchResult.NotConfigured -> { setResult("Ячейка ${quickLaunch.number} не настроена"); speak("Ячейка не настроена") }
                is AppCellManager.LaunchResult.Unavailable -> { setResult("Приложение недоступно: ${launch.packageName}"); speak("Приложение недоступно") }
                is AppCellManager.LaunchResult.Failed -> { setResult("Ошибка запуска: ${launch.reason}"); speak("Не удалось запустить приложение") }
            }
            return
        }
        when (val resolution = voisk.resolve(phrase)) {
            is VoiskCommandEngine.Resolution.Found -> {
                val m = resolution.match
                val appCell = m.actionCodes.singleOrNull()?.let { code -> if (code in 1001..1005) code - 1000 else null }
                if (appCell != null) {
                    when (val launch = appCells.launch(appCell)) {
                        is AppCellManager.LaunchResult.Started -> { setResult("${m.action}: ${launch.label} запущено"); speak("Открываю ${launch.label}") }
                        is AppCellManager.LaunchResult.NotConfigured -> { setResult("Ячейка $appCell не настроена. Выбери приложение на панели."); speak("Сначала настрой ячейку приложения $appCell") }
                        is AppCellManager.LaunchResult.Unavailable -> { setResult("Приложение ячейки $appCell недоступно: ${launch.packageName}"); speak("Приложение недоступно") }
                        is AppCellManager.LaunchResult.Failed -> { setResult("Ошибка запуска: ${launch.reason}"); speak("Не удалось запустить приложение") }
                    }
                    return
                }
                val command = VehicleCommand(m.phrase, m.normalized, m.category, m.code, m.action, m.actionCodes)
                val result = controller.execute(command)
                when (result.status) {
                    VehicleCommandStatus.SENT -> { setResult("${m.action}\n${result.description}"); speak("Команда передана") }
                    VehicleCommandStatus.UNSUPPORTED -> { setResult("${m.action}\n${result.description}"); speak("Эта команда пока не подключена") }
                    else -> { setResult("Ошибка: ${result.description}"); speak("Не удалось передать команду") }
                }
            }
            is VoiskCommandEngine.Resolution.Ambiguous -> {
                setResult("НУЖНО УТОЧНЕНИЕ:\n" + resolution.candidates.joinToString("\n") { it.action })
                speak("Уточни, пожалуйста, какую функцию выполнить")
            }
            VoiskCommandEngine.Resolution.NotFound -> {
                val normalized = VoiskCommandEngine.normalize(phrase)
                val splitWords = listOf("сплит", "разделенный экран", "раздельный экран", "разделенный", "раздельный")
                if (splitWords.any { normalized.contains(it) }) {
                    val configured = appCells.snapshot()
                    val matches = configured.filter { cell ->
                        val label = VoiskCommandEngine.normalize(cell.label)
                        label.isNotBlank() && normalized.contains(label)
                    }
                    val result = when {
                        matches.size >= 2 -> splitScreen.launch(matches[0].number, matches[1].number)
                        else -> splitScreen.launchDefault()
                    }
                    when (result) {
                        is SplitScreenController.Result.Sent -> { setResult("Split-запрос передан: ${result.left} слева + ${result.right} справа"); speak("Открываю разделённый экран") }
                        is SplitScreenController.Result.NotConfigured -> { setResult("Не настроены приложения Split. Укажи левую и правую ячейки в настройках Split-экрана."); speak("Сначала настрой приложения для разделённого экрана") }
                        is SplitScreenController.Result.Unavailable -> setResult("Приложение недоступно: ${result.packageName}")
                        is SplitScreenController.Result.Failed -> setResult("Ошибка Split: ${result.message}")
                    }
                    return
                }
                val preset = presetStore.all().firstOrNull { item ->
                    item.phrase.split(',').map { it.trim() }.filter { it.isNotBlank() }
                        .any { VoiskCommandEngine.normalize(it) == normalized }
                }
                if (preset != null) {
                    executePreset(preset)
                    // Preset execution reports progress in the dashboard and does not
                    // call TTS. Release the recognition gate so the next phrase is heard.
                    handlingResult = false
                } else {
                    setResult("Команда не найдена: $phrase")
                    speak("Команда не найдена")
                }
            }
        }
    }

    private fun handleContactVoiceCommand(phrase: String): Boolean {
        val normalized = VoiskCommandEngine.normalize(phrase)
        val prefixes = listOf("позвони", "позвонить", "набери", "вызови", "найди контакт", "покажи контакты")
        val prefix = prefixes.firstOrNull { normalized == it || normalized.startsWith("$it ") } ?: return false
        if (!contacts.hasPermission()) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CONTACTS), REQ_CONTACTS)
            setResult("Для работы с телефонной книгой нужно разрешение на чтение контактов.")
            speak("Разреши доступ к контактам")
            return true
        }
        val query = normalized.removePrefix(prefix).trim()
        if (prefix == "покажи контакты" || prefix == "найди контакт" && query.isBlank() || query.isBlank()) {
            showContacts()
            // Opening a list has no spoken response, so unlock the Vosk result gate.
            handlingResult = false
            return true
        }
        when (val found = contacts.find(query)) {
            is VoiskContacts.Lookup.One -> confirmDial(found.contact)
            is VoiskContacts.Lookup.Several -> chooseContact(found.contacts, true)
            VoiskContacts.Lookup.None -> { setResult("Контакт не найден: $query"); speak("Контакт не найден") }
        }
        return true
    }

    private fun syncContacts() {
        if (!contacts.hasPermission()) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CONTACTS), REQ_CONTACTS)
            setResult("Разреши доступ к контактам для синхронизации телефонной книги.")
            return
        }
        val requested = runCatching { contacts.requestBluetoothPhonebookRefresh() }.getOrDefault(false)
        val count = runCatching { contacts.readContacts().size }.getOrDefault(0)
        setResult(if (requested) {
            "Запрос обновления телефонной книги отправлен сервису Bluetooth ECARX. Сейчас доступно контактов: $count. После загрузки книги нажми синхронизацию ещё раз для обновления списка."
        } else {
            "Сервис com.ecarx.btphone не найден. Прочитана системная телефонная книга Android: $count контактов."
        })
    }
        private fun showContacts() {
        if (!contacts.hasPermission()) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CONTACTS), REQ_CONTACTS)
            setResult("Разреши доступ к контактам, чтобы открыть телефонную книгу.")
            return
        }
        val list = runCatching { contacts.readContacts() }.getOrElse {
            setResult("Не удалось прочитать контакты: ${it.message}"); return
        }
        val labels = list.map { c -> "${c.name} • ${c.phone}${if (c.tag.isNotBlank()) "  [${c.tag}]" else ""}" }.toMutableList()
        labels += "＋ Очистить все короткие теги"
        AlertDialog.Builder(this).setTitle("ТЕЛЕФОННАЯ КНИГА • ${list.size}")
            .setItems(labels.toTypedArray()) { _, which ->
                if (which == list.size) {
                    AlertDialog.Builder(this).setMessage("Удалить короткие теги Матильды? Контакты в телефоне не удаляются.")
                        .setPositiveButton("Очистить теги") { _, _ -> contacts.clearTags(); setResult("Короткие теги очищены. Контакты телефона сохранены."); showContacts() }
                        .setNegativeButton("Отмена", null).show()
                } else showContactActions(list[which])
            }.setNegativeButton("Закрыть", null).show()
    }

    private fun showContactActions(contact: VoiskContacts.Contact) {
        AlertDialog.Builder(this).setTitle(contact.name)
            .setMessage("${contact.phone}\nТип: ${contact.phoneType}\nКороткий тег: ${contact.tag.ifBlank { "не задан" }}")
            .setPositiveButton("Позвонить") { _, _ -> confirmDial(contact) }
            .setNeutralButton("Изменить тег") { _, _ -> editContactTag(contact) }
            .setNegativeButton("Назад") { _, _ -> showContacts() }.show()
    }

    private fun editContactTag(contact: VoiskContacts.Contact) {
        val edit = android.widget.EditText(this).apply { hint = "Например: папа, работа, дом"; setText(contact.tag); filters = arrayOf(android.text.InputFilter.LengthFilter(24)) }
        AlertDialog.Builder(this).setTitle("Короткий тег контакта")
            .setMessage("Тег можно использовать в голосовой команде «Позвони …».")
            .setView(edit)
            .setPositiveButton("Сохранить") { _, _ ->
                runCatching { contacts.saveTag(contact.phone, edit.text.toString()) }
                    .onSuccess { setResult("Тег контакта сохранён"); showContacts() }
                    .onFailure { setResult("Не удалось сохранить тег: ${it.message}") }
            }.setNegativeButton("Отмена", null).show()
    }

    private fun chooseContact(items: List<VoiskContacts.Contact>, dial: Boolean) {
        val labels = items.map { "${it.name} • ${it.phone}${if (it.tag.isNotBlank()) " [${it.tag}]" else ""}" }
        AlertDialog.Builder(this).setTitle("Найдено несколько контактов")
            .setItems(labels.toTypedArray()) { _, which -> if (dial) confirmDial(items[which]) else showContactActions(items[which]) }
            .setNegativeButton("Отмена", null).show()
    }

    private fun confirmDial(contact: VoiskContacts.Contact) {
        AlertDialog.Builder(this).setTitle("Позвонить контакту?")
            .setMessage("${contact.name}\n${contact.phone}\n\nМатильда откроет системный экран набора номера.")
            .setPositiveButton("Открыть набор") { _, _ ->
                runCatching { contacts.dial(contact) }
                    .onSuccess { setResult("Открыт набор номера: ${contact.name}") }
                    .onFailure { setResult("Не удалось открыть набор номера: ${it.message}") }
            }.setNegativeButton("Отмена", null).show()
    }

    private fun speak(message: String) {
        if (!ttsReady) { setResult(message); resumeListeningAfterReply(); return }
        stopSpeechOnly()
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { runOnUiThread { resumeListeningAfterReply() } }
            @Deprecated("Deprecated in Android") override fun onError(id: String?) { runOnUiThread { resumeListeningAfterReply() } }
        })
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "matilda_${System.currentTimeMillis()}")
    }
    private fun resumeListeningAfterReply() {
        handlingResult = false
        if (listening) startRecognition()
    }

    private fun testCommand() {
        when (val r = voisk.resolve("открой все окна на двадцать пять процентов")) {
            is VoiskCommandEngine.Resolution.Found -> setResult("ТЕСТ VOISK: НАЙДЕНО ${r.match.code} • ${r.match.action}")
            is VoiskCommandEngine.Resolution.Ambiguous -> setResult("ТЕСТ VOISK: ТРЕБУЕТСЯ УТОЧНЕНИЕ")
            VoiskCommandEngine.Resolution.NotFound -> setResult("ТЕСТ VOISK: ФРАЗА НЕ НАЙДЕНА")
        }
    }
    private fun showAppCellPicker(cell: Int) {
        val apps = try {
            packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
                .mapNotNull { info ->
                    val launch = packageManager.getLaunchIntentForPackage(info.packageName) ?: return@mapNotNull null
                    val label = info.loadLabel(packageManager).toString()
                    if (label.isBlank()) null else Triple(label, info.packageName, launch)
                }
                .sortedBy { it.first.lowercase(Locale.ROOT) }
        } catch (e: Exception) {
            setResult("Не удалось получить список приложений: ${e.message}")
            return
        }
        if (apps.isEmpty()) { setResult("На устройстве не найдено приложений для запуска"); return }
        val labels = apps.map { "${it.first}  •  ${it.second}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Выбери приложение для ячейки $cell")
            .setItems(labels) { _, which ->
                val selected = apps[which]
                appCells.configure(cell, selected.second, selected.first)
                showAppAliasEditor(cell, selected.first)
            }
            .setNeutralButton("Очистить ячейку") { _, _ ->
                appCells.clear(cell)
                setResult("Ячейка $cell очищена")
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showAppAliasEditor(cell: Int, label: String) {
        val current = appCells.aliases(cell).joinToString(", ")
        val input = android.widget.EditText(this).apply {
            setText(current)
            hint = "Например: музыка, музык, музло"
            setSingleLine(false)
            minLines = 2
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 12, 32, 0)
            addView(text("Укажи слова и короткие фрагменты фраз, через запятую. Они будут запускать это приложение.", 13f, Color.LTGRAY, Gravity.START))
            addView(input)
        }
        AlertDialog.Builder(this).setTitle("Голосовые псевдонимы • $label")
            .setView(panel)
            .setPositiveButton("Сохранить") { _, _ ->
                val aliases = input.text.toString().split(',', ';', '\n').map { it.trim() }.filter { it.isNotBlank() }
                runCatching { appCells.setAliases(cell, aliases) }
                    .onSuccess { setResult("Ячейка $cell настроена: $label\nПсевдонимы: ${appCells.aliases(cell).joinToString(", ")}") }
                    .onFailure { setResult("Не удалось сохранить псевдонимы: ${it.message}") }
            }
            .setNegativeButton("Оставить как есть") { _, _ -> setResult("Ячейка $cell настроена: $label • псевдонимы: ${appCells.aliases(cell).joinToString(", ")}") }
            .show()
    }
        private fun showVoiceSettings() {
        val start = android.widget.SeekBar(this).apply { max = 8; progress = ((voiceSettings.startWaitSeconds - 1.0f) / 0.5f).toInt() }
        val silence = android.widget.SeekBar(this).apply { max = 5; progress = ((voiceSettings.silenceStopSeconds - 0.5f) / 0.5f).toInt() }
        val startLabel = text("Ожидание начала речи: ${voiceSettings.startWaitSeconds} с", 15f, Color.WHITE, Gravity.START)
        val silenceLabel = text("Остановка после тишины: ${voiceSettings.silenceStopSeconds} с", 15f, Color.WHITE, Gravity.START)
        start.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) { startLabel.text = "Ожидание начала речи: ${1.0f + progress * 0.5f} с" }
            override fun onStartTrackingTouch(seekBar: android.widget.SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: android.widget.SeekBar?) {}
        })
        silence.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) { silenceLabel.text = "Остановка после тишины: ${0.5f + progress * 0.5f} с" }
            override fun onStartTrackingTouch(seekBar: android.widget.SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: android.widget.SeekBar?) {}
        })
        val last = getSharedPreferences("matilda_voice_settings", MODE_PRIVATE).getString("last_recognized_text", lastRecognizedText).orEmpty()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(24, 8, 24, 0)
            addView(startLabel); addView(start); addView(silenceLabel); addView(silence)
            addView(text("Последняя распознанная команда: ${last.ifBlank { "пока нет" }}", 14f, Color.LTGRAY, Gravity.START))
            addView(text("Аудио: ${if (lastCommandAudioFile.isFile) "сохранено локально (${lastCommandAudioFile.length()} байт)" else "ещё нет записи"}", 13f, Color.LTGRAY, Gravity.START))
            addView(button("ПОВТОРИТЬ АУДИО ПОСЛЕДНЕЙ КОМАНДЫ") { playLastCommandAudio() })
        }
        AlertDialog.Builder(this).setTitle("НАСТРОЙКИ РАСПОЗНАВАНИЯ VOISK").setView(panel)
            .setPositiveButton("Сохранить") { _, _ ->
                voiceSettings.startWaitSeconds = 1.0f + start.progress * 0.5f
                voiceSettings.silenceStopSeconds = 0.5f + silence.progress * 0.5f
                setResult("Настройки речи сохранены. Они применятся при следующем запуске распознавания.")
            }
            .setNeutralButton("Повторить текст") { _, _ -> if (last.isNotBlank()) speak(last) else setResult("Ещё нет распознанной команды для повтора") }
            .setNegativeButton("Закрыть", null).show()
    }

    private fun showSynonymEditor() {
        fun readAliases(): MutableList<JSONObject> {
            val raw = synonymPrefs.getString("aliases", "[]") ?: "[]"
            val array = JSONArray(raw)
            return MutableList(array.length()) { i -> array.getJSONObject(i) }
        }
        fun render() {
            val aliases = readAliases()
            val labels = aliases.mapIndexed { i, item ->
                val key = item.optInt("key")
                val keyName = when (key) { 1 -> "key1"; 2 -> "key2"; 3 -> "key3"; else -> "key?" }
                "${i + 1}. ${item.optString("phrase")}  •  $keyName=${item.optInt("value")}"
            }.toMutableList()
            labels += "＋ Добавить синоним"
            AlertDialog.Builder(this).setTitle("ПОЛЬЗОВАТЕЛЬСКИЕ СИНОНИМЫ VOISK")
                .setItems(labels.toTypedArray()) { _, which ->
                    if (which == aliases.size) editSynonym(null, ::render)
                    else {
                        val selected = aliases[which]
                        AlertDialog.Builder(this).setTitle(selected.optString("phrase"))
                            .setMessage("key${selected.optInt("key")} = ${selected.optInt("value")}")
                            .setPositiveButton("Изменить") { _, _ -> editSynonym(selected, ::render) }
                            .setNegativeButton("Удалить") { _, _ ->
                                aliases.removeAt(which)
                                saveUserSynonyms(aliases)
                                render()
                            }.setNeutralButton("Закрыть", null).show()
                    }
                }.setPositiveButton("Закрыть", null).show()
        }
        render()
    }

 
private fun editSynonym(existing: JSONObject?, refresh: () -> Unit) {
    val phrase = android.widget.EditText(this).apply {
        hint = "Фраза или словоформа"
        setText(existing?.optString("phrase").orEmpty())
    }

    val value = android.widget.EditText(this).apply {
        hint = "Числовое значение, например 38"
        inputType = android.text.InputType.TYPE_CLASS_NUMBER
        setText(existing?.optInt("value")?.takeIf { it >= 0 }?.toString().orEmpty())
    }

    val key = android.widget.Spinner(this).apply {
        adapter = android.widget.ArrayAdapter(
            this@MainActivity,
            android.R.layout.simple_spinner_dropdown_item,
            listOf("key1 — действие", "key2 — параметр", "key3 — уровень")
        )
        setSelection((existing?.optInt("key", 1) ?: 1).minus(1).coerceIn(0, 2))
    }

    val panel = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(28, 12, 28, 0)
        addView(text(
            "Синоним связывает распознанную фразу с числовым значением оригинального парсера VOISK. Не добавляй команды, если не знаешь соответствующий ключ и значение.",
            13f, Color.LTGRAY, Gravity.START
        ))
        addView(key)
        addView(phrase)
        addView(value)
    }

    AlertDialog.Builder(this)
        .setTitle(if (existing == null) "НОВЫЙ СИНОНИМ" else "ИЗМЕНИТЬ СИНОНИМ")
        .setView(panel)
        .setPositiveButton("Сохранить") { _, _ ->
            val normalized = VoiskCommandEngine.normalize(phrase.text.toString())
            val number = value.text.toString().toIntOrNull()
            val keyNumber = key.selectedItemPosition + 1

            if (normalized.isBlank() || number == null || number !in 0..9999) {
                Toast.makeText(
                    this,
                    "Укажи фразу и числовое значение от 0 до 9999",
                    Toast.LENGTH_LONG
                ).show()
                return@setPositiveButton
            }

            val aliases = readUserSynonyms()

            val filtered = aliases.filterNot { item ->
                existing != null &&
                    item.optInt("key") == existing.optInt("key") &&
                    VoiskCommandEngine.normalize(item.optString("phrase")) ==
                    VoiskCommandEngine.normalize(existing.optString("phrase"))
            }.toMutableList()

            val duplicate = filtered.firstOrNull { item ->
                item.optInt("key") == keyNumber &&
                    VoiskCommandEngine.normalize(item.optString("phrase")) == normalized
            }

            if (duplicate != null) {
                Toast.makeText(
                    this,
                    "Такая фраза уже назначена этому ключу",
                    Toast.LENGTH_LONG
                ).show()
                return@setPositiveButton
            }

            val builtInValues = synonymIndex.builtInValuesFor(keyNumber, normalized)
            if (builtInValues.isNotEmpty() && builtInValues != setOf(number)) {
                val valuesText = builtInValues.sorted().joinToString(" / ")
                Toast.makeText(
                    this,
                    "Конфликт с системным синонимом VOISK: $valuesText. Системную фразу нельзя переопределить.",
                    Toast.LENGTH_LONG
                ).show()
                return@setPositiveButton
            }

            filtered += JSONObject()
                .put("key", keyNumber)
                .put("value", number)
                .put("phrase", normalized)

            if (filtered.size > 5000) {
                Toast.makeText(this, "Достигнут лимит синонимов", Toast.LENGTH_LONG).show()
                return@setPositiveButton
            }

            saveUserSynonyms(filtered)
            refresh()
        }
        .setNegativeButton("Отмена", null)
        .show()
}

    private fun readUserSynonyms(): MutableList<JSONObject> {
        val array = JSONArray(synonymPrefs.getString("aliases", "[]") ?: "[]")
        return MutableList(array.length()) { i -> array.getJSONObject(i) }
    }

    private fun saveUserSynonyms(items: List<JSONObject>) {
        val array = JSONArray()
        items.forEach(array::put)
        if (!synonymPrefs.edit().putString("aliases", array.toString()).commit()) {
            Toast.makeText(this, "Не удалось сохранить синонимы", Toast.LENGTH_LONG).show()
            return
        }
        synonymIndex = VoiskSynonymIndex(this)
        voisk = VoiskCommandEngine(this)
        setResult("Синонимы сохранены. Голосовой индекс обновлён без перезапуска.")
    }

    private fun showDiagnostics() {
        val endpoint = "Задержка начала речи: ${voiceSettings.startWaitSeconds} с; остановка по тишине: ${voiceSettings.silenceStopSeconds} с"
        val synonymInfo = "Синонимы VOISK: ${synonymIndex.total} (key1: ${synonymIndex.countForKey(1)}, key2: ${synonymIndex.countForKey(2)}, key3: ${synonymIndex.countForKey(3)})"
        val presetInfo = "Сохранённых сценариев: ${presetStore.all().size}"
        val splitPair = splitScreen.defaultCells()?.let { "Split по умолчанию: ${appCells.label(it.first)} слева + ${appCells.label(it.second)} справа" } ?: "Split по умолчанию не настроен"
        val configured = appCells.snapshot().map { cell -> "Ячейка ${cell.number}: ${cell.label} • команды: ${cell.aliases.joinToString(", ").ifBlank { "не заданы" }}" }
            .ifEmpty { listOf("Ячейки приложений не настроены") }.joinToString("\n")
        setResult("${voisk.diagnosticInfo()}\n$endpoint\nПоследняя команда: ${lastRecognizedText.ifBlank { "нет" }}\nVosk: ${if (model != null) "загружен" else "нет модели"}\nTTS: ${if (ttsReady) "готов" else "не готов"}\nLunaris: адаптер активен; проверка физического исполнения недоступна.\n$synonymInfo\n$presetInfo\n$splitPair\n$configured")
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_AUDIO && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) setStatus("ДОСТУП К МИКРОФОНУ РАЗРЕШЁН")
        else if (requestCode == REQ_AUDIO) setStatus("НЕТ ДОСТУПА К МИКРОФОНУ")
        else if (requestCode == REQ_CONTACTS && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) { setStatus("ДОСТУП К КОНТАКТАМ РАЗРЕШЁН"); showContacts() }
        else if (requestCode == REQ_CONTACTS) setStatus("НЕТ ДОСТУПА К КОНТАКТАМ")
    }
    override fun onDestroy() {
        activePresetRunId++
        activePresetHandler?.removeCallbacksAndMessages(null)
        activePresetHandler = null
        if (::controller.isInitialized) controller.cancelPending()
        listening = false; stopSpeechOnly()
        try { model?.close() } catch (_: Exception) {}
        try { tts?.stop(); tts?.shutdown() } catch (_: Exception) {}
        try { lastAudioPlayer?.release() } catch (_: Exception) {}
        lastAudioPlayer = null
        super.onDestroy()
    }

    companion object {
        private const val REQ_AUDIO = 701
        private const val REQ_MODEL = 702
        private const val REQ_SETTINGS_EXPORT = 703
        private const val REQ_SETTINGS_IMPORT = 704
        private const val REQ_CONTACTS = 705
        private const val REQ_ALICE_ROLE = 706
        private const val MAX_MODEL_BYTES = 500L * 1024L * 1024L
        private const val MAX_UTTERANCE_BYTES = 640_000 // 20 seconds of mono 16 kHz PCM16
    }
}
