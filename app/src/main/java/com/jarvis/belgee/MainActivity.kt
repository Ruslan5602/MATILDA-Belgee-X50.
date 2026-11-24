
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
import android.util.Log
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

    @Volatile
    private var model: Model? = null

    private var recognizer: Recognizer? = null
    private var speechService: SpeechService? = null
    private var tts: TextToSpeech? = null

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

    private val executor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())

    companion object {
        private const val TAG = "MATILDA"

        private const val MICROPHONE_REQUEST_CODE = 1001
        private const val MODEL_FILE_REQUEST_CODE = 1002

        private const val SAMPLE_RATE = 16000.0f
        private const val MAX_UNPACKED_SIZE =
            500L * 1024L * 1024L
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
            setOnClickListener {
                chooseModelFile()
            }
        }

        val startButton = Button(this).apply {
            text = "НАЧАТЬ РАСПОЗНАВАНИЕ"
            setOnClickListener {
                startRecognition()
            }
        }

        val stopButton = Button(this).apply {
            text = "ОСТАНОВИТЬ"
            setOnClickListener {
                stopRecognition()
            }
        }

        val testVoiceButton = Button(this).apply {
            text = "ПРОВЕРИТЬ ГОЛОС"
            setOnClickListener {
                speak(
                    "Привет! Я Матильда. Голосовая система работает."
                )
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

        // Автоматически ищем ранее установленную модель.
        restoreSavedModel()
    }

    // Восстановление модели при запуске приложения.
    private fun restoreSavedModel() {

        val extractDir = File(
            filesDir,
            "vosk_extract"
        )

        if (!extractDir.exists()) {
            status.text =
                "Микрофон доступен\n\nВыбери ZIP-модель Vosk"

            return
        }

        if (modelLoading) return

        modelLoading = true
        status.text = "Восстанавливаю голосовую модель..."

        executor.execute {

            var restoredModel: Model? = null

            try {

                val modelDirectory =
                    findModelDirectory(extractDir)
                        ?: throw IllegalStateException(
                            "Сохранённая модель не найдена"
                        )

                restoredModel = Model(
                    modelDirectory.absolutePath
                )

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

                    status.text = "Модель Vosk восстановлена"
                    resultText.text =
                        "Матильда готова. ZIP повторно выбирать не нужно."

                    Log.d(
                        TAG,
                        "Сохранённая модель успешно восстановлена"
                    )
                }

            } catch (e: Exception) {

                restoredModel?.close()

                Log.e(
                    TAG,
                    "Ошибка восстановления модели",
                    e
                )

                handler.post {

                    modelLoading = false

                    if (!isFinishing && !isDestroyed) {
                        status.text =
                            "Модель не восстановлена.\nВыбери ZIP повторно."
                    }
                }
            }
        }
    }

    private fun initializeTts() {

        tts = TextToSpeech(this) { result ->

            if (result == TextToSpeech.SUCCESS) {

                val engine = tts ?: return@TextToSpeech

                val languageResult = engine.setLanguage(
                    Locale("ru", "RU")
                )

                if (
                    languageResult ==
                    TextToSpeech.LANG_MISSING_DATA ||
                    languageResult ==
                    TextToSpeech.LANG_NOT_SUPPORTED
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

                        override fun onStart(
                            utteranceId: String?
                        ) {
                            isSpeaking = true
                        }

                        override fun onDone(
                            utteranceId: String?
                        ) {
                            handler.post {
                                finishSpeech()
                            }
                        }

                        @Deprecated("Совместимость")
                        override fun onError(
                            utteranceId: String?
                        ) {
                            finishSpeechWithError()
                        }

                        override fun onError(
                            utteranceId: String?,
                            errorCode: Int
                        ) {
                            Log.e(
                                TAG,
                                "Ошибка TTS: $errorCode"
                            )

                            finishSpeechWithError()
                        }
                    }
                )

                if (model != null) {
                    status.text = "Матильда готова"
                } else if (!modelLoading) {
                    status.text = "Голос готов. Ожидаю модель Vosk"
                }

            } else {
                ttsReady = false
                status.text = "Не удалось запустить TTS"
            }
        }
    }

    private fun finishSpeech() {

        isSpeaking = false

        if (
            resumeAfterSpeech &&
            !isFinishing &&
            !isDestroyed
        ) {
            resumeAfterSpeech = false

            handler.postDelayed({

                if (
                    !isFinishing &&
                    !isDestroyed &&
                    speechService == null
                ) {
                    startRecognition()
                }

            }, 500)

        } else {
            status.text = "Матильда готова"
        }
    }

    private fun finishSpeechWithError() {
        handler.post {
            finishSpeech()
        }
    }

    private fun speak(text: String) {

        if (!ttsReady || tts == null) {
            status.text = "Русский голос TTS пока недоступен"
            return
        }

        resumeAfterSpeech = speechService != null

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
            isSpeaking = false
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

        if (
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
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

        startActivityForResult(
            intent,
            MODEL_FILE_REQUEST_CODE
        )
    }

    @Deprecated("Совместимость с Android 9")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(
            requestCode,
            resultCode,
            data
        )

        if (
            requestCode == MODEL_FILE_REQUEST_CODE &&
            resultCode == RESULT_OK
        ) {
            data?.data?.let {
                installModel(it)
            }
        }
    }

    private fun installModel(uri: Uri) {

        if (modelLoading) return

        // Закрываем старое распознавание и модель.
        resumeAfterSpeech = false
        releaseRecognizer()

        try {
            model?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка закрытия старой модели", e)
        }

        model = null

        modelLoading = true
        status.text = "Установка голосовой модели..."

        executor.execute {

            var loadedModel: Model? = null

            try {

                val zipFile = File(
                    cacheDir,
                    "vosk-model.zip"
                )

                contentResolver.openInputStream(uri).use { input ->

                    requireNotNull(input) {
                        "Не удалось открыть ZIP"
                    }

                    FileOutputStream(zipFile).use { output ->
                        input.copyTo(output)
                    }
                }

                val extractDir = File(
                    filesDir,
                    "vosk_extract"
                )

                deleteDirectory(extractDir)
                extractDir.mkdirs()

                var totalSize = 0L

                ZipInputStream(
                    zipFile.inputStream().buffered()
                ).use { zip ->

                    var entry = zip.nextEntry

                    while (entry != null) {

                        val outputFile = File(
                            extractDir,
                            entry.name
                        )

                        val rootPath =
                            extractDir.canonicalPath +
                            File.separator

                        require(
                            outputFile.canonicalPath.startsWith(
                                rootPath
                            )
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

                                    output.write(
                                        buffer,
                                        0,
                                        count
                                    )
                                }
                            }
                        }

                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }

                val modelDirectory =
                    findModelDirectory(extractDir)
                        ?: throw IllegalStateException(
                            "Папка модели Vosk не найдена"
                        )

                loadedModel = Model(
                    modelDirectory.absolutePath
                )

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

                    status.text = "Русская модель Vosk загружена"
                    resultText.text = "Матильда готова слушать"

                    Log.d(
                        TAG,
                        "Модель установлена и сохранена"
                    )
                }

            } catch (e: Exception) {

                loadedModel?.close()

                Log.e(
                    TAG,
                    "Ошибка установки модели",
                    e
                )

                handler.post {

                    modelLoading = false

                    status.text =
                        "Ошибка установки модели:\n${e.message}"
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

                if (found != null) {
                    return found
                }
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

        val oldService = speechService
        val oldRecognizer = recognizer

        speechService = null
        recognizer = null

        try {
            oldService?.cancel()
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка cancel Vosk", e)
        }

        try {
            oldService?.shutdown()
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка shutdown Vosk", e)
        }

        try {
            oldRecognizer?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка закрытия Recognizer", e)
        }
    }

    private fun startRecognition() {

        if (modelLoading) {
            status.text = "Подожди, модель ещё загружается"
            return
        }

        val currentModel = model

        if (currentModel == null) {
            status.text = "Сначала установи модель Vosk"
            return
        }

        if (!ttsReady) {
            status.text = "Ожидаю готовности русского голоса TTS"
            return
        }

        if (isSpeaking) return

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

        if (speechService != null) return

        var newRecognizer: Recognizer? = null
        var newSpeechService: SpeechService? = null

        try {

            handlingResult = false

            newRecognizer = Recognizer(
                currentModel,
                SAMPLE_RATE
            )

            newSpeechService = SpeechService(
                newRecognizer,
                SAMPLE_RATE
            )

            recognizer = newRecognizer
            speechService = newSpeechService

            val started = newSpeechService.startListening(this)

            if (!started) {
                throw IllegalStateException(
                    "Vosk не смог запустить распознавание"
                )
            }

            status.text =
                "Матильда слушает...\n\nГовори по-русски"

            Log.d(
                TAG,
                "Распознавание запущено"
            )

        } catch (e: Exception) {

            Log.e(
                TAG,
                "Ошибка запуска распознавания",
                e
            )

            releaseRecognizer()

            try {
                newRecognizer?.close()
            } catch (_: Exception) {
            }

            status.text =
                "Ошибка запуска:\n${e.message}"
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

        status.text = "Распознавание остановлено"
    }

    private fun extractText(
        json: String,
        key: String
    ): String {

        return try {
            JSONObject(json).optString(key, "")
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка JSON Vosk", e)
            ""
        }
    }

    override fun onPartialResult(hypothesis: String) {

        val text = extractText(
            hypothesis,
            "partial"
        )

        if (text.isNotBlank()) {

            handler.post {

                if (!isFinishing && !isDestroyed) {
                    resultText.text = text
                }
            }
        }
    }

    override fun onResult(hypothesis: String) {

        val text = extractText(
            hypothesis,
            "text"
        )

        if (text.isBlank()) return

        handler.post {

            if (
                isFinishing ||
                isDestroyed ||
                isSpeaking ||
                handlingResult
            ) {
                return@post
            }

            handlingResult = true

            resultText.text = text

            Log.d(
                TAG,
                "Распознано: $text"
            )

            respondToSpeech(text)
        }
    }

    override fun onFinalResult(hypothesis: String) {

        val text = extractText(
            hypothesis,
            "text"
        )

        if (text.isNotBlank()) {

            handler.post {

                if (!isFinishing && !isDestroyed) {
                    resultText.text = text
                }
            }
        }
    }

    override fun onError(exception: Exception) {

        handler.post {

            Log.e(
                TAG,
                "Ошибка распознавания Vosk",
                exception
            )

            resumeAfterSpeech = false
            handlingResult = false

            releaseRecognizer()

            status.text =
                "Ошибка распознавания:\n${exception.message}"
        }
    }

    override fun onTimeout() {

        handler.post {

            if (!isFinishing && !isDestroyed) {
                status.text = "Ожидание речи завершено"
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
                grantResults[0] ==
                PackageManager.PERMISSION_GRANTED
            ) {
                updateMicrophoneStatus()
            } else {
                status.text = "Доступ к микрофону запрещён"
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

        super.onDestroy()
    }
}
