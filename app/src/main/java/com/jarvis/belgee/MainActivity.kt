
package com.jarvis.belgee

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.InputType
import android.util.Log
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.SpeechService
import org.vosk.android.RecognitionListener
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import java.util.zip.ZipInputStream

class MainActivity : Activity(), RecognitionListener {

    private lateinit var dashboard: MatildaDashboard
    private lateinit var resultText: TextView

    @Volatile
    private var model: Model? = null

    private var recognizer: Recognizer? = null
    private var speechService: SpeechService? = null
    private var tts: TextToSpeech? = null

    private var voiskCommandEngine: VoiskCommandEngine? = null
    private var lunarisCarController: LunarisCarController? = null

    private val vehicleCapabilities = VehicleCapabilities()

    @Volatile
    private var modelLoading = false

    @Volatile
    private var ttsReady = false

    @Volatile
    private var isSpeaking = false

    @Volatile
    private var resumeAfterSpeech = false

    @Volatile
    private var handlingResult = false

    @Volatile
    private var aiRequestInProgress = false

    private val executor = Executors.newSingleThreadExecutor()
    private val aiExecutor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())

    private val preferences by lazy {
        getSharedPreferences("matilda_settings", MODE_PRIVATE)
    }

    private data class ChatMessage(
        val role: String,
        val content: String
    )

    private val conversationHistory = mutableListOf<ChatMessage>()

    companion object {
        private const val TAG = "MATILDA"
        private const val MICROPHONE_REQUEST_CODE = 1001
        private const val MODEL_FILE_REQUEST_CODE = 1002
        private const val SAMPLE_RATE = 16000.0f

        private const val MAX_UNPACKED_SIZE =
            500L * 1024L * 1024L

        private const val GROQ_URL =
            "https://api.groq.com/openai/v1/chat/completions"

        private const val GROQ_MODEL =
            "openai/gpt-oss-20b"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.rgb(8, 7, 18)
        window.navigationBarColor = Color.rgb(8, 7, 18)

        dashboard = MatildaDashboard(
            this,
            MatildaDashboard.Actions(
                onStart = { startRecognition() },
                onStop = { stopRecognition() },
                onChooseModel = { chooseModelFile() },
                onTestVoice = {
                    speak("Привет! Я Матильда. Голосовая система работает.")
                },
                onSettings = { showAISettings() },
                onDiagnostics = { showDiagnostics() }
            )
        )

        resultText = dashboard.resultTextView

        setContentView(dashboard)

        initializeCarCommands()
        initializeTts()
        updateMicrophoneStatus()
        restoreSavedModel()

        dashboard.updateVosk("Проверка голосовой системы...")
        dashboard.updateController("Инициализация Lunaris...")
    }

    // ГЛАВНЫЙ ЭКРАН И ДИАГНОСТИКА

    private fun showDiagnostics() {
        val engineInfo = voiskCommandEngine?.diagnosticInfo()
            ?: "VOISK не загружен"

        val controllerInfo = if (lunarisCarController != null) {
            "Lunaris: контроллер инициализирован"
        } else {
            "Lunaris: контроллер недоступен"
        }

        val modelInfo = when {
            modelLoading -> "Vosk: загрузка модели"
            model != null -> "Vosk: модель загружена"
            else -> "Vosk: модель не загружена"
        }

        val voiceInfo = if (ttsReady) {
            "TTS: готов"
        } else {
            "TTS: не готов"
        }

        AlertDialog.Builder(this)
            .setTitle("Диагностика Матильды")
            .setMessage(
                "$modelInfo\n$voiceInfo\n\n" +
                    "$controllerInfo\n\n$engineInfo"
            )
            .setPositiveButton("ЗАКРЫТЬ", null)
            .show()
    }

    // АВТОМОБИЛЬНЫЕ КОМАНДЫ

    private fun initializeCarCommands() {
        try {
            voiskCommandEngine =
                VoiskCommandEngine(applicationContext)

            lunarisCarController =
                LunarisCarController(applicationContext)

            val count = voiskCommandEngine?.phraseCount() ?: 0

            Log.d(TAG, "Автомобильные команды загружены: $count")

            resultText.text =
                voiskCommandEngine?.diagnosticInfo()
                    ?: "Загружено команд: $count"

            dashboard.updateController(
                "Lunaris: контроллер инициализирован\n" +
                    "VOISK: $count фраз"
            )

        } catch (e: Exception) {
            voiskCommandEngine = null
            lunarisCarController = null

            Log.e(TAG, "Ошибка загрузки автомобильных команд", e)

            resultText.text =
                "Автомобильные команды не загружены\n${e.message}"

            dashboard.updateController(
                "Ошибка инициализации\n${e.message}"
            )
        }
    }

    private fun processCarCommand(recognizedText: String): Boolean {
        val engine = voiskCommandEngine ?: return false

        val resolution = try {
            engine.resolve(recognizedText)
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка поиска команды VOISK", e)
            resultText.text = "Ошибка поиска VOISK:\n${e.message}"
            return false
        }

        return when (resolution) {
            is VoiskCommandEngine.Resolution.Found -> {
                executeCarMatch(resolution.match)
                true
            }

            is VoiskCommandEngine.Resolution.Ambiguous -> {
                val candidates = resolution.candidates.distinctBy { it.code }

                if (candidates.isEmpty()) return false

                val labels = candidates.map {
                    "${it.phrase} (${it.code})"
                }.toTypedArray()

                handler.post {
                    if (isFinishing || isDestroyed) return@post

                    AlertDialog.Builder(this)
                        .setTitle("Уточни автомобильную команду")
                        .setItems(labels) { _, which ->
                            if (which in candidates.indices) {
                                executeCarMatch(candidates[which])
                            }
                        }
                        .setNegativeButton("Отмена", null)
                        .show()
                }

                true
            }

            VoiskCommandEngine.Resolution.NotFound -> {
                resultText.text = engine.diagnosticInfo()
                false
            }
        }
    }

    /**
     * Выполнение команды VOISK через контроллер Lunaris.
     *
     * Контроллер принимает VoiskCommandEngine.Match,
     * а результат DispatchResult? может быть null,
     * если команда не поддерживается.
     */
    private fun executeCarMatch(match: VoiskCommandEngine.Match) {
        val controller = lunarisCarController

        if (controller == null) {
            resultText.text =
                "Автомобильный контроллер не инициализирован"

            speak("Автомобильный контроллер сейчас недоступен.")
            return
        }

        dashboard.updateResult(
            "Найдена команда: ${match.phrase}\nКод: ${match.code}"
        )

        try {
            val result = controller.execute(match)

            if (result == null) {
                resultText.text =
                    "Команда найдена, но не поддерживается контроллером\n\n" +
                        "Фраза: ${match.phrase}\n" +
                        "Код: ${match.code}\n" +
                        "Действие: ${match.action}"

                speak("Эта автомобильная команда пока не поддерживается.")
                return
            }

            Log.d(
                TAG,
                "Команда отправлена: ${result.sent}, " +
                    "описание: ${result.description}"
            )

            resultText.text =
                "Команда найдена: ${match.phrase}\n" +
                    "Код: ${match.code}\n" +
                    "Отправлено сигналов: ${result.sent}\n" +
                    "Контроллер: Lunaris\n\n" +
                    "Отправка сигнала не подтверждает физическое выполнение."

            speak(
                (result.description.ifBlank { "Сигнал отправлен" }) +
                    ". Проверь выполнение на автомобиле."
            )

        } catch (e: Exception) {
            Log.e(TAG, "Ошибка выполнения автомобильной команды", e)

            resultText.text =
                "Ошибка автомобильной команды:\n${e.message}"

            speak("Не удалось отправить автомобильную команду.")
        }
    }

    // НАСТРОЙКИ

    private fun showAISettings() {
        val input = EditText(this).apply {
            hint = "Вставь API-ключ Groq"
            inputType =
                InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
            setText(getGroqApiKey())
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 10, 40, 10)
            addView(input)
        }

        AlertDialog.Builder(this)
            .setTitle("Настройки Матильды")
            .setMessage("Введи API-ключ Groq. Ключ будет сохранён на устройстве.")
            .setView(container)
            .setPositiveButton("СОХРАНИТЬ") { _, _ ->
                val key = input.text.toString().trim()

                if (key.isNotEmpty()) {
                    preferences.edit()
                        .putString("groq_api_key", key)
                        .apply()

                    synchronized(conversationHistory) {
                        conversationHistory.clear()
                    }

                    dashboard.updateStatus("Ключ Groq сохранён")
                    resultText.text = "Онлайн-ИИ Матильды настроен"
                    speak("Ключ сохранён.")
                } else {
                    dashboard.updateStatus("Ключ не введён")
                }
            }
            .setNeutralButton("УДАЛИТЬ КЛЮЧ") { _, _ ->
                preferences.edit()
                    .remove("groq_api_key")
                    .apply()

                synchronized(conversationHistory) {
                    conversationHistory.clear()
                }

                dashboard.updateStatus("Ключ удалён")
                resultText.text = "Онлайн-ИИ отключён"
            }
            .setNegativeButton("ОТМЕНА", null)
            .show()
    }

    private fun getGroqApiKey(): String {
        return preferences.getString("groq_api_key", "") ?: ""
    }

    // ВОССТАНОВЛЕНИЕ VOSK

    private fun restoreSavedModel() {
        val extractDir = File(filesDir, "vosk_extract")

        if (!extractDir.exists()) {
            dashboard.updateStatus(
                "Микрофон доступен. Выбери ZIP-модель Vosk"
            )
            dashboard.updateVosk("Vosk: ожидаю модель")
            return
        }

        if (modelLoading) return

        modelLoading = true
        dashboard.updateStatus("Восстанавливаю голосовую модель...")

        executor.execute {
            var restoredModel: Model? = null

            try {
                val directory = findModelDirectory(extractDir)
                    ?: throw IllegalStateException("Сохранённая модель не найдена")

                restoredModel = Model(directory.absolutePath)

                handler.post {
                    if (isFinishing || isDestroyed) {
                        restoredModel?.close()
                        restoredModel = null
                        modelLoading = false
                        return@post
                    }

                    model = restoredModel
                    restoredModel = null
                    modelLoading = false

                    dashboard.updateStatus("Модель Vosk восстановлена")
                    resultText.text =
                        "Матильда готова. ZIP повторно выбирать не нужно."

                    dashboard.updateVosk("Vosk: модель загружена")
                }

            } catch (e: Exception) {
                restoredModel?.close()
                Log.e(TAG, "Ошибка восстановления модели", e)

                handler.post {
                    modelLoading = false

                    if (!isFinishing && !isDestroyed) {
                        dashboard.updateStatus(
                            "Модель не восстановлена. Выбери ZIP повторно."
                        )

                        dashboard.updateVosk("Ошибка загрузки модели")
                    }
                }
            }
        }
    }

    // TTS

    private fun initializeTts() {
        tts = TextToSpeech(this) { result ->
            if (result == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech

                val languageResult =
                    engine.setLanguage(Locale("ru", "RU"))

                if (
                    languageResult == TextToSpeech.LANG_MISSING_DATA ||
                    languageResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    ttsReady = false
                    dashboard.updateStatus(
                        "Не установлен русский голос TTS"
                    )
                    return@TextToSpeech
                }

                ttsReady = true
                engine.setSpeechRate(1.0f)
                engine.setPitch(1.0f)

                engine.setOnUtteranceProgressListener(
                    object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            isSpeaking = true

                            handler.post {
                                if (!isFinishing && !isDestroyed) {
                                    dashboard.updateStatus(
                                        "Матильда отвечает..."
                                    )
                                }
                            }
                        }

                        override fun onDone(utteranceId: String?) {
                            handler.post {
                                if (!isFinishing && !isDestroyed) {
                                    finishSpeech()
                                }
                            }
                        }

                        override fun onStop(
                            utteranceId: String?,
                            interrupted: Boolean
                        ) {
                            isSpeaking = false
                        }

                        @Deprecated("Совместимость")
                        override fun onError(utteranceId: String?) {
                            finishSpeechWithError()
                        }

                        override fun onError(
                            utteranceId: String?,
                            errorCode: Int
                        ) {
                            Log.e(TAG, "Ошибка TTS: $errorCode")
                            finishSpeechWithError()
                        }
                    }
                )

                dashboard.updateVosk(
                    if (model != null) {
                        "Vosk: модель загружена\nTTS: готов"
                    } else {
                        "Vosk: ожидаю модель\nTTS: готов"
                    }
                )

                if (model != null) {
                    dashboard.updateStatus("Матильда готова")
                } else if (!modelLoading) {
                    dashboard.updateStatus(
                        "Голос готов. Ожидаю модель Vosk"
                    )
                }

            } else {
                ttsReady = false
                dashboard.updateStatus("Не удалось запустить TTS")
                dashboard.updateVosk("Ошибка запуска TTS")
            }
        }
    }

    private fun finishSpeech() {
        isSpeaking = false
        dashboard.updateStatus("Матильда готова")

        if (resumeAfterSpeech && !isFinishing && !isDestroyed) {
            resumeAfterSpeech = false

            handler.postDelayed({
                if (!isFinishing && !isDestroyed && speechService == null) {
                    startRecognition()
                }
            }, 500)
        }
    }

    private fun finishSpeechWithError() {
        handler.post {
            if (!isFinishing && !isDestroyed) {
                finishSpeech()
            }
        }
    }

    private fun speak(text: String) {
        if (!ttsReady || tts == null) {
            dashboard.updateStatus(
                "Русский голос TTS пока недоступен"
            )
            return
        }

        resumeAfterSpeech = resumeAfterSpeech || speechService != null
        releaseRecognizer()

        isSpeaking = true
        dashboard.updateStatus("Матильда отвечает...")

        val result = tts?.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "matilda_reply"
        )

        if (result == TextToSpeech.ERROR) {
            isSpeaking = false
            dashboard.updateStatus("Ошибка воспроизведения голоса")
            finishSpeechWithError()
        }
    }

    // ОБРАБОТКА РЕЧИ

    private fun respondToSpeech(recognizedText: String) {
        if (processCarCommand(recognizedText)) return

        val phrase = recognizedText
            .lowercase(Locale.ROOT)
            .replace("ё", "е")
            .trim()

        val answer = when {
            phrase.contains("привет") ->
                "Привет! Я Матильда. Рада тебя слышать."

            phrase.contains("как дела") ->
                "Всё отлично. Я готова к работе."

            phrase.contains("кто ты") ->
                "Я Матильда, твой автомобильный голосовой помощник."

            phrase.contains("как тебя зовут") ->
                "Меня зовут Матильда."

            phrase.contains("что ты умеешь") ->
                "Я умею распознавать голосовые команды и управлять функциями автомобиля."

            phrase.contains("спасибо") ->
                "Всегда пожалуйста."

            phrase.contains("пока") ->
                "До встречи. Буду ждать твоих команд."

            phrase.contains("ты меня слышишь") ->
                "Да, я тебя отлично слышу."

            phrase.contains("ты работаешь") ->
                "Да, я работаю. Голосовая система активна."

            else ->
                "Я услышала тебя. Пока я умею выполнять автомобильные команды и поддерживать простые разговорные фразы."
        }

        speak(answer)
    }

    // ОНЛАЙН-ИИ GROQ — СОХРАНЁН, АВТОМАТИЧЕСКИ НЕ ЗАПУСКАЕТСЯ

    private fun askOnlineAI(userText: String) {
        val apiKey = getGroqApiKey()

        if (apiKey.isBlank()) {
            speak("Сначала добавь ключ Groq в настройках.")
            return
        }

        if (aiRequestInProgress) {
            dashboard.updateStatus("Подожди, я ещё отвечаю")
            return
        }

        aiRequestInProgress = true
        resumeAfterSpeech = true
        releaseRecognizer()

        dashboard.updateStatus("Матильда думает...")
        resultText.text = userText

        val historySnapshot = synchronized(conversationHistory) {
            conversationHistory.toList()
        }

        aiExecutor.execute {
            var answer: String? = null
            var errorMessage: String? = null
            var connection: HttpURLConnection? = null

            try {
                val messages = JSONArray()

                messages.put(
                    JSONObject()
                        .put("role", "system")
                        .put(
                            "content",
                            "Ты Матильда — дружелюбный русскоязычный голосовой помощник Belgee X50. " +
                                "Отвечай естественно и по существу. Не утверждай, что выполнила автомобильную команду, " +
                                "если фактически не управляла автомобилем."
                        )
                )

                historySnapshot.forEach {
                    messages.put(
                        JSONObject()
                            .put("role", it.role)
                            .put("content", it.content)
                    )
                }

                messages.put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", userText)
                )

                val body = JSONObject()
                    .put("model", GROQ_MODEL)
                    .put("messages", messages)
                    .put("temperature", 0.7)
                    .put("max_completion_tokens", 512)

                connection =
                    URL(GROQ_URL).openConnection() as HttpURLConnection

                connection.requestMethod = "POST"
                connection.connectTimeout = 20000
                connection.readTimeout = 45000
                connection.doOutput = true

                connection.setRequestProperty(
                    "Authorization",
                    "Bearer $apiKey"
                )

                connection.setRequestProperty(
                    "Content-Type",
                    "application/json; charset=UTF-8"
                )

                connection.setRequestProperty(
                    "Accept",
                    "application/json"
                )

                connection.outputStream.use {
                    it.write(body.toString().toByteArray(Charsets.UTF_8))
                }

                val responseCode = connection.responseCode

                val stream = if (responseCode in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }

                val response =
                    stream?.bufferedReader()?.use { it.readText() } ?: ""

                if (responseCode !in 200..299) {
                    throw IllegalStateException(
                        "HTTP $responseCode\n${response.take(1500)}"
                    )
                }

                val json = JSONObject(response)

                answer = json.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .optString("content", "")
                    .trim()

                if (answer.isNullOrBlank()) {
                    throw IllegalStateException("ИИ вернул пустой ответ")
                }

            } catch (e: Exception) {
                Log.e(TAG, "Ошибка онлайн-ИИ", e)
                errorMessage =
                    e.message ?: "Неизвестная ошибка подключения"

            } finally {
                connection?.disconnect()
            }

            handler.post {
                aiRequestInProgress = false

                if (isFinishing || isDestroyed) return@post

                if (answer != null) {
                    synchronized(conversationHistory) {
                        conversationHistory.add(
                            ChatMessage("user", userText)
                        )

                        conversationHistory.add(
                            ChatMessage("assistant", answer!!)
                        )

                        while (conversationHistory.size > 12) {
                            conversationHistory.removeAt(0)
                        }
                    }

                    resultText.text = answer
                    speak(answer!!)

                } else {
                    dashboard.updateStatus("Ошибка онлайн-ИИ")
                    resultText.text =
                        errorMessage ?: "Неизвестная ошибка"

                    speak("Не удалось получить ответ от онлайн-сервиса.")
                }
            }
        }
    }

    // МИКРОФОН

    private fun updateMicrophoneStatus() {
        if (
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            dashboard.updateStatus(
                if (model == null) {
                    "Микрофон доступен. Ожидаю модель Vosk"
                } else {
                    "Русская модель загружена. Матильда готова"
                }
            )

        } else {
            dashboard.updateStatus(
                "Необходимо разрешение микрофона"
            )
        }
    }

    private fun chooseModelFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/zip"
        }

        startActivityForResult(intent, MODEL_FILE_REQUEST_CODE)
    }

    @Deprecated("Совместимость с Android 9")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (
            requestCode == MODEL_FILE_REQUEST_CODE &&
            resultCode == RESULT_OK
        ) {
            data?.data?.let { installModel(it) }
        }
    }

    // УСТАНОВКА VOSK

    private fun installModel(uri: Uri) {
        if (modelLoading) return

        resumeAfterSpeech = false
        releaseRecognizer()

        try {
            model?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка закрытия старой модели", e)
        }

        model = null
        modelLoading = true

        dashboard.updateStatus("Установка голосовой модели...")
        dashboard.updateVosk("Vosk: установка модели")

        executor.execute {
            var loadedModel: Model? = null

            try {
                val zipFile = File(cacheDir, "vosk-model.zip")

                contentResolver.openInputStream(uri).use { input ->
                    requireNotNull(input) {
                        "Не удалось открыть ZIP"
                    }

                    FileOutputStream(zipFile).use { output ->
                        input.copyTo(output)
                    }
                }

                val extractDir = File(filesDir, "vosk_extract")

                deleteDirectory(extractDir)
                extractDir.mkdirs()

                var totalSize = 0L

                ZipInputStream(
                    zipFile.inputStream().buffered()
                ).use { zip ->

                    var entry = zip.nextEntry

                    while (entry != null) {
                        val outputFile = File(extractDir, entry.name)

                        val rootPath =
                            extractDir.canonicalPath + File.separator

                        require(
                            outputFile.canonicalPath.startsWith(rootPath)
                        ) {
                            "Недопустимый путь внутри ZIP"
                        }

                        if (entry.isDirectory) {
                            outputFile.mkdirs()

                        } else {
                            outputFile.parentFile?.mkdirs()

                            FileOutputStream(outputFile).use { output ->
                                val buffer = ByteArray(8192)

                                while (true) {
                                    val count = zip.read(buffer)

                                    if (count == -1) break

                                    totalSize += count

                                    require(
                                        totalSize <= MAX_UNPACKED_SIZE
                                    ) {
                                        "Размер модели слишком большой"
                                    }

                                    output.write(buffer, 0, count)
                                }
                            }
                        }

                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }

                val directory = findModelDirectory(extractDir)
                    ?: throw IllegalStateException(
                        "Папка модели Vosk не найдена"
                    )

                loadedModel = Model(directory.absolutePath)
                zipFile.delete()

                handler.post {
                    if (isFinishing || isDestroyed) {
                        loadedModel?.close()
                        loadedModel = null
                        modelLoading = false
                        return@post
                    }

                    model = loadedModel
                    loadedModel = null
                    modelLoading = false

                    dashboard.updateStatus(
                        "Русская модель Vosk загружена"
                    )
                    resultText.text = "Матильда готова слушать"

                    dashboard.updateVosk("Vosk: модель загружена")
                }

            } catch (e: Exception) {
                loadedModel?.close()

                Log.e(TAG, "Ошибка установки модели", e)

                handler.post {
                    modelLoading = false

                    dashboard.updateStatus(
                        "Ошибка установки модели:\n${e.message}"
                    )

                    dashboard.updateVosk("Ошибка установки модели")
                }
            }
        }
    }

    private fun findModelDirectory(root: File): File? {
        if (
            File(root, "am").isDirectory &&
            File(root, "conf").isDirectory
        ) {
            return root
        }

        val children = root.listFiles() ?: return null

        for (child in children) {
            if (child.isDirectory) {
                val found = findModelDirectory(child)

                if (found != null) return found
            }
        }

        return null
    }

    private fun deleteDirectory(directory: File) {
        if (directory.exists()) {
            directory.listFiles()?.forEach {
                if (it.isDirectory) {
                    deleteDirectory(it)
                } else {
                    it.delete()
                }
            }

            directory.delete()
        }
    }

    // УПРАВЛЕНИЕ РАСПОЗНАВАНИЕМ

    private fun releaseRecognizer() {
        val oldService = speechService
        val oldRecognizer = recognizer

        speechService = null
        recognizer = null

        try {
            oldService?.cancel()
            oldService?.shutdown()
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка остановки Vosk", e)
        }

        try {
            oldRecognizer?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка закрытия Recognizer", e)
        }
    }

    private fun startRecognition() {
        if (modelLoading) {
            dashboard.updateStatus(
                "Подожди, модель ещё загружается"
            )
            return
        }

        val currentModel = model

        if (currentModel == null) {
            dashboard.updateStatus("Сначала установи модель Vosk")
            return
        }

        if (!ttsReady) {
            dashboard.updateStatus(
                "Ожидаю готовности русского голоса TTS"
            )
            return
        }

        if (isSpeaking || aiRequestInProgress) return
        if (speechService != null) return

        if (
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO),
                MICROPHONE_REQUEST_CODE
            )
            return
        }

        var newRecognizer: Recognizer? = null

        try {
            handlingResult = false

            newRecognizer = Recognizer(
                currentModel,
                SAMPLE_RATE
            )

            val newService = SpeechService(
                newRecognizer,
                SAMPLE_RATE
            )

            recognizer = newRecognizer
            speechService = newService

            val started = newService.startListening(this)

            if (!started) {
                throw IllegalStateException(
                    "Vosk не смог запустить распознавание"
                )
            }

            dashboard.updateStatus(
                "Матильда слушает... Говори по-русски"
            )
            dashboard.setListening(true)

            Log.d(TAG, "Распознавание запущено")

        } catch (e: Exception) {
            Log.e(TAG, "Ошибка запуска распознавания", e)

            releaseRecognizer()

            try {
                newRecognizer?.close()
            } catch (_: Exception) {
            }

            dashboard.updateStatus(
                "Ошибка запуска:\n${e.message}"
            )
            dashboard.setListening(false)
        }
    }

    private fun stopRecognition() {
        resumeAfterSpeech = false
        handlingResult = false

        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка остановки TTS", e)
        }

        isSpeaking = false
        releaseRecognizer()

        dashboard.updateStatus("Распознавание остановлено")
        dashboard.setListening(false)
    }

    // РЕЗУЛЬТАТЫ VOSK

    private fun extractText(json: String, key: String): String {
        return try {
            JSONObject(json).optString(key, "")
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка JSON Vosk", e)
            ""
        }
    }

    override fun onPartialResult(hypothesis: String) {
        val text = extractText(hypothesis, "partial")

        if (text.isNotBlank()) {
            handler.post {
                if (!isFinishing && !isDestroyed) {
                    resultText.text = text
                }
            }
        }
    }

    override fun onResult(hypothesis: String) {
        val text = extractText(hypothesis, "text")

        if (text.isBlank()) return

        handler.post {
            if (
                isFinishing ||
                isDestroyed ||
                isSpeaking ||
                handlingResult ||
                aiRequestInProgress
            ) {
                return@post
            }

            handlingResult = true
            resultText.text = text

            Log.d(TAG, "Распознано: $text")

            respondToSpeech(text)
        }
    }

    override fun onFinalResult(hypothesis: String) {
        val text = extractText(hypothesis, "text")

        if (text.isNotBlank()) {
            handler.post {
                if (
                    !isFinishing &&
                    !isDestroyed &&
                    !handlingResult
                ) {
                    resultText.text = text
                }
            }
        }
    }

    override fun onError(exception: Exception) {
        handler.post {
            Log.e(TAG, "Ошибка распознавания Vosk", exception)

            resumeAfterSpeech = false
            handlingResult = false

            releaseRecognizer()

            dashboard.updateStatus(
                "Ошибка распознавания:\n${exception.message}"
            )

            dashboard.setListening(false)
        }
    }

    override fun onTimeout() {
        handler.post {
            if (!isFinishing && !isDestroyed) {
                dashboard.updateStatus("Ожидание речи завершено")
                dashboard.setListening(false)
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (requestCode == MICROPHONE_REQUEST_CODE) {
            if (
                grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            ) {
                updateMicrophoneStatus()

                // Разрешение получено — продолжаем запуск,
                // который пользователь уже запросил нажатием кнопки.
                startRecognition()
            } else {
                dashboard.updateStatus(
                    "Доступ к микрофону запрещён"
                )
            }
        }
    }

    override fun onDestroy() {
        resumeAfterSpeech = false
        handlingResult = false

        releaseRecognizer()

        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка завершения TTS", e)
        }

        tts = null
        ttsReady = false

        try {
            model?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка закрытия модели", e)
        }

        model = null

        executor.shutdownNow()
        aiExecutor.shutdownNow()

        super.onDestroy()
    }
}
