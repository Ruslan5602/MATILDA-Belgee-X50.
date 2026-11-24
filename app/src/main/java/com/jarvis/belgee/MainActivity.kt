
package com.jarvis.belgee

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.SpeechService
import org.vosk.android.RecognitionListener
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.Executors
import java.util.zip.ZipInputStream

class MainActivity : Activity(), RecognitionListener {

    private lateinit var status: TextView
    private lateinit var resultText: TextView

    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private var speechService: SpeechService? = null
    private var tts: TextToSpeech? = null

    private var modelLoading = false
    private var ttsReady = false
    private var isSpeaking = false
    private var resumeAfterSpeech = false

    private val executor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())

    companion object {
        private const val MICROPHONE_REQUEST_CODE = 1001
        private const val MODEL_FILE_REQUEST_CODE = 1002
        private const val SAMPLE_RATE = 16000.0f
        private const val MAX_UNPACKED_SIZE = 500L * 1024L * 1024L
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.rgb(12, 15, 22)
        window.navigationBarColor = Color.rgb(12, 15, 22)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            setBackgroundColor(Color.rgb(12, 15, 22))
        }

        val title = TextView(this).apply {
            text = "МАТИЛЬДА"
            textSize = 32f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        status = TextView(this).apply {
            textSize = 17f
            setTextColor(Color.rgb(0, 210, 190))
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
            text = "Запуск голосовой системы..."
        }

        resultText = TextView(this).apply {
            text = "Распознанная речь появится здесь"
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 24)
        }

        val chooseModelButton = Button(this).apply {
            text = "ВЫБРАТЬ ZIP-МОДЕЛЬ VOSK"
            setOnClickListener { chooseModelFile() }
        }

        val startButton = Button(this).apply {
            text = "НАЧАТЬ РАСПОЗНАВАНИЕ"
            setOnClickListener { startRecognition() }
        }

        val stopButton = Button(this).apply {
            text = "ОСТАНОВИТЬ"
            setOnClickListener { stopRecognition() }
        }

        val testVoiceButton = Button(this).apply {
            text = "ПРОВЕРИТЬ ГОЛОС"
            setOnClickListener {
                speak("Привет! Я Матильда. Голосовая система работает.")
            }
        }

        layout.addView(title)
        layout.addView(status)
        layout.addView(resultText)
        layout.addView(chooseModelButton)
        layout.addView(startButton)
        layout.addView(stopButton)
        layout.addView(testVoiceButton)

        setContentView(layout)

        initializeTts()
        updateMicrophoneStatus()
    }

    private fun initializeTts() {
        tts = TextToSpeech(this) { result ->
            if (result == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech

                val languageResult = engine.setLanguage(
                    Locale("ru", "RU")
                )

                if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
                    languageResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    ttsReady = false
                    status.text = "Не установлен русский голос TTS"
                    return@TextToSpeech
                }

                ttsReady = true
                engine.setSpeechRate(1.0f)
                engine.setPitch(1.0f)

                engine.setOnUtteranceProgressListener(
                    object : UtteranceProgressListener() {

                        override fun onStart(utteranceId: String?) {
                            isSpeaking = true
                        }

                        override fun onDone(utteranceId: String?) {
                            handler.post {
                                isSpeaking = false

                                if (resumeAfterSpeech &&
                                    !isFinishing &&
                                    !isDestroyed
                                ) {
                                    resumeAfterSpeech = false

                                    handler.postDelayed({
                                        if (!isFinishing &&
                                            !isDestroyed &&
                                            speechService == null
                                        ) {
                                            startRecognition()
                                        }
                                    }, 400)
                                }
                            }
                        }

                        @Deprecated("Совместимость")
                        override fun onError(utteranceId: String?) {
                            finishSpeechWithError()
                        }

                        override fun onError(
                            utteranceId: String?,
                            errorCode: Int
                        ) {
                            finishSpeechWithError()
                        }
                    }
                )

                status.text = "Голос Матильды готов"

            } else {
                ttsReady = false
                status.text = "Не удалось запустить TTS"
            }
        }
    }

    private fun finishSpeechWithError() {
        handler.post {
            isSpeaking = false

            if (resumeAfterSpeech && !isFinishing && !isDestroyed) {
                resumeAfterSpeech = false

                handler.postDelayed({
                    if (speechService == null &&
                        !isFinishing &&
                        !isDestroyed
                    ) {
                        startRecognition()
                    }
                }, 400)
            }
        }
    }

    private fun speak(text: String) {
        if (!ttsReady || tts == null) {
            status.text = "Русский голос TTS пока недоступен"
            return
        }

        // Запоминаем, было ли активно прослушивание.
        resumeAfterSpeech = speechService != null

        // Отключаем микрофон на время ответа.
        releaseRecognizer()

        isSpeaking = true

        status.text = "Матильда отвечает..."

        val result = tts?.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "matilda_reply"
        )

        if (result == TextToSpeech.ERROR) {
            finishSpeechWithError()
            status.text = "Ошибка воспроизведения голоса"
        }
    }

    private fun respondToSpeech(recognizedText: String) {
        val phrase = recognizedText.lowercase(Locale.ROOT)

        val answer = when {
            phrase.contains("привет") ->
                "Привет! Я Матильда. Рада тебя слышать."

            phrase.contains("как дела") ->
                "Всё отлично. Я готова к работе."

            phrase.contains("кто ты") ->
                "Я Матильда, твой автомобильный голосовой помощник."

            phrase.contains("спасибо") ->
                "Всегда пожалуйста."

            phrase.contains("пока") ->
                "До встречи. Буду ждать твоих команд."

            else ->
                "Я услышала: $recognizedText"
        }

        speak(answer)
    }

    private fun updateMicrophoneStatus() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            status.text = if (model == null) {
                "Микрофон доступен\n\nОжидаю русскую модель Vosk"
            } else {
                "Русская модель загружена\n\nМатильда готова"
            }
        } else {
            status.text = "Необходимо разрешение микрофона"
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

        if (requestCode == MODEL_FILE_REQUEST_CODE &&
            resultCode == RESULT_OK
        ) {
            data?.data?.let { installModel(it) }
        }
    }

    private fun installModel(uri: Uri) {
        if (modelLoading) return

        modelLoading = true
        status.text = "Установка голосовой модели..."

        executor.execute {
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

                ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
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

                val modelDirectory = findModelDirectory(extractDir)
                    ?: throw IllegalStateException(
                        "Папка модели Vosk не найдена"
                    )

                val loadedModel = Model(
                    modelDirectory.absolutePath
                )

                zipFile.delete()

                handler.post {
                    model = loadedModel
                    modelLoading = false
                    status.text = "Русская модель Vosk загружена"
                    resultText.text = "Матильда готова слушать"
                }

            } catch (e: Exception) {
                handler.post {
                    modelLoading = false
                    status.text =
                        "Ошибка установки модели:\n${e.message}"
                }
            }
        }
    }

    private fun findModelDirectory(root: File): File? {
        if (File(root, "am").isDirectory &&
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

    private fun releaseRecognizer() {
        speechService?.shutdown()
        speechService = null

        recognizer?.close()
        recognizer = null
    }

    private fun startRecognition() {
        if (model == null) {
            status.text = "Сначала установи модель Vosk"
            return
        }

        if (!ttsReady) {
            status.text = "Ожидаю готовности русского голоса TTS"
            return
        }

        if (isSpeaking) return

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO),
                MICROPHONE_REQUEST_CODE
            )
            return
        }

        try {
            if (speechService != null) return

            val newRecognizer = Recognizer(
                model,
                SAMPLE_RATE
            )

            val newSpeechService = SpeechService(
                newRecognizer,
                SAMPLE_RATE
            )

            recognizer = newRecognizer
            speechService = newSpeechService

            newSpeechService.startListening(this)

            status.text = "Матильда слушает...\n\nГовори по-русски"

        } catch (e: Exception) {
            releaseRecognizer()
            status.text = "Ошибка запуска:\n${e.message}"
        }
    }

    private fun stopRecognition() {
        resumeAfterSpeech = false

        tts?.stop()
        isSpeaking = false

        releaseRecognizer()

        status.text = "Распознавание остановлено"
    }

    private fun extractText(json: String, key: String): String {
        return try {
            JSONObject(json).optString(key, "")
        } catch (e: Exception) {
            ""
        }
    }

    override fun onPartialResult(hypothesis: String) {
        val text = extractText(hypothesis, "partial")

        if (text.isNotBlank()) {
            runOnUiThread {
                resultText.text = text
            }
        }
    }

    override fun onResult(hypothesis: String) {
        val text = extractText(hypothesis, "text")

        if (text.isNotBlank()) {
            runOnUiThread {
                resultText.text = text

                if (!isSpeaking) {
                    respondToSpeech(text)
                }
            }
        }
    }

    override fun onFinalResult(hypothesis: String) {
        val text = extractText(hypothesis, "text")

        if (text.isNotBlank()) {
            runOnUiThread {
                resultText.text = text
            }
        }
    }

    override fun onError(exception: Exception) {
        handler.post {
            resumeAfterSpeech = false
            releaseRecognizer()
            status.text =
                "Ошибка распознавания:\n${exception.message}"
        }
    }

    override fun onTimeout() {
        handler.post {
            status.text = "Ожидание речи завершено"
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
            if (grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            ) {
                updateMicrophoneStatus()
            } else {
                status.text = "Доступ к микрофону запрещён"
            }
        }
    }

    override fun onDestroy() {
        resumeAfterSpeech = false

        releaseRecognizer()

        tts?.stop()
        tts?.shutdown()
        tts = null

        model?.close()
        model = null

        executor.shutdownNow()

        super.onDestroy()
    }
}
