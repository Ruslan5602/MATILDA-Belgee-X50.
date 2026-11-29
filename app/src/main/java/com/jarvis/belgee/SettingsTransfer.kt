
package com.jarvis.belgee

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Versioned, validated backup for presets, app cells and user VOISK aliases. */
class SettingsTransfer(context: Context) {
    private val app = context.applicationContext
    private val presets = CommandPresetStore(app)
    private val cells = AppCellManager(app)
    private val aliasPrefs = app.getSharedPreferences("matilda_user_synonyms", Context.MODE_PRIVATE)
    private val voicePrefs = app.getSharedPreferences("matilda_voice_settings", Context.MODE_PRIVATE)
    private val split = SplitScreenController(app, cells)

    fun exportJson(): String {
        val root = JSONObject().put("format", "matilda-voisk-settings").put("version", 1)
        val p = JSONArray()
        presets.all().forEach { item ->
            val codes = JSONArray(); item.codes.forEach(codes::put)
            val steps = JSONArray()
            item.steps.forEach { step -> steps.put(JSONObject().put("type", step.type).put("code", step.code)
                .put("cell", step.cell).put("leftCell", step.leftCell).put("rightCell", step.rightCell)) }
            p.put(JSONObject().put("id", item.id).put("name", item.name).put("phrase", item.phrase)
                .put("codes", codes).put("delayMs", item.delayMs).put("steps", steps))
        }
        val c = JSONArray()
        cells.snapshot().forEach { cell ->
            val aliases = JSONArray(); cell.aliases.forEach(aliases::put)
            c.put(JSONObject().put("number", cell.number).put("packageName", cell.packageName).put("label", cell.label).put("aliases", aliases))
        }
        val a = JSONArray(aliasPrefs.getString("aliases", "[]") ?: "[]")
        val voice = JSONObject().put("startWaitSeconds", voicePrefs.getFloat("speech_start_wait_seconds", 3.0f).toDouble())
            .put("silenceStopSeconds", voicePrefs.getFloat("silence_stop_seconds", 1.5f).toDouble())
        val splitDefaults = split.defaultCells()
        val splitJson = if (splitDefaults == null) JSONObject().put("configured", false) else JSONObject()
            .put("configured", true).put("leftCell", splitDefaults.first).put("rightCell", splitDefaults.second)
        root.put("presets", p).put("appCells", c).put("userSynonyms", a).put("voiceRecognition", voice).put("splitScreen", splitJson)
        return root.toString(2)
    }

    fun importJson(raw: String): String {
        require(raw.length <= 2_000_000) { "Файл настроек слишком большой" }
        val root = JSONObject(raw)
        require(root.optString("format") == "matilda-voisk-settings" && root.optInt("version") == 1) { "Неподдерживаемый формат резервной копии" }
        val requiredSections = listOf("presets", "appCells", "userSynonyms", "voiceRecognition", "splitScreen")
        require(requiredSections.all(root::has)) { "Резервная копия неполная: отсутствует обязательный раздел" }
        require(root.get("presets") is JSONArray && root.get("appCells") is JSONArray &&
            root.get("userSynonyms") is JSONArray && root.get("voiceRecognition") is JSONObject &&
            root.get("splitScreen") is JSONObject) { "Некорректная структура разделов резервной копии" }

        val p = mutableListOf<CommandPresetStore.Preset>()
        val pa = root.getJSONArray("presets")
        require(pa.length() <= 500) { "Слишком много пресетов" }

        for (i in 0 until pa.length()) {
            val o = pa.getJSONObject(i)
            val ca = o.getJSONArray("codes")
            val codes = (0 until ca.length()).map { ca.getInt(it) }
            val sa = o.optJSONArray("steps")
            val steps = if (sa == null) {
                codes.map { CommandPresetStore.Step(CommandPresetStore.Step.TYPE_VEHICLE, code = it) }
            } else {
                (0 until sa.length()).map { j ->
                    val step = sa.getJSONObject(j)
                    CommandPresetStore.Step(
                        step.getString("type"),
                        step.optInt("code"),
                        step.optInt("cell"),
                        step.optInt("leftCell"),
                        step.optInt("rightCell")
                    )
                }
            }

            require(o.has("id") && o.getString("id").isNotBlank()) {
                "У сценария №${i + 1} отсутствует идентификатор"
            }

            p += CommandPresetStore.Preset(
                o.getString("id"),
                o.getString("name"),
                o.optString("phrase"),
                steps.filter { it.type == CommandPresetStore.Step.TYPE_VEHICLE }.map { it.code },
                o.optLong("delayMs", 0L),
                steps
            )
        }

        val c = mutableListOf<AppCellManager.Cell>()
        val cellsArray = root.getJSONArray("appCells")

        for (i in 0 until cellsArray.length()) {
            val o = cellsArray.getJSONObject(i)
            val aa = o.optJSONArray("aliases") ?: JSONArray()
            val cellAliases = (0 until aa.length()).map { aa.getString(it) }
            val normalizedCellAliases = cellAliases.map { VoiskCommandEngine.normalize(it) }

            require(cellAliases.size <= 40 &&
                cellAliases.all { it.isNotBlank() && it.length <= 40 } &&
                normalizedCellAliases.distinct().size == normalizedCellAliases.size) {
                "Некорректные или повторяющиеся псевдонимы ячейки ${o.optInt("number")}"
            }

            val packageName = o.getString("packageName")
            val label = o.optString("label", packageName)

            require(
                packageName.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")) &&
                    label.isNotBlank() && label.length <= 120
            ) {
                "Некорректное приложение в ячейке ${o.optInt("number")}"
            }

            c += AppCellManager.Cell(o.getInt("number"), packageName, label, cellAliases)
        }

        val aliases = root.getJSONArray("userSynonyms")
        require(aliases.length() <= 5000) { "Слишком много пользовательских синонимов" }

        val aliasOwners = mutableMapOf<Pair<Int, String>, Int>()

        for (i in 0 until aliases.length()) {
            val o = aliases.getJSONObject(i)
            val key = o.optInt("key")
            val value = o.optInt("value")
            val phrase = VoiskCommandEngine.normalize(o.optString("phrase"))

            require(key in 1..3 && value in 0..9999 && phrase.isNotBlank() && phrase.length <= 120) {
                "Некорректный синоним №${i + 1}"
            }

            val previous = aliasOwners.putIfAbsent(key to phrase, value)
            require(previous == null) {
                if (previous == value) "Синоним «$phrase» для key$key повторяется"
                else "Синоним «$phrase» имеет конфликтующие значения для key$key"
            }
        }

        val splitJson = root.getJSONObject("splitScreen")
        val splitConfigured = splitJson.optBoolean("configured", false)
        val splitLeft = splitJson.optInt("leftCell", 0)
        val splitRight = splitJson.optInt("rightCell", 0)

        require(!splitConfigured || (
            splitLeft in 1..5 && splitRight in 1..5 && splitLeft != splitRight &&
                c.any { it.number == splitLeft } && c.any { it.number == splitRight }
        )) {
            "Некорректная пара приложений Split"
        }

        val voice = root.getJSONObject("voiceRecognition")
        val startWait = voice.optDouble("startWaitSeconds", 3.0)
        val silenceStop = voice.optDouble("silenceStopSeconds", 1.5)

        require(startWait in 1.0..5.0 && silenceStop in 0.5..3.0) {
            "Некорректные настройки распознавания"
        }

        // Validate every section before mutating persistent settings.
        require(
            p.map { it.id }.distinct().size == p.size &&
                p.all { it.id.isNotBlank() && it.id.length <= 128 }
        ) {
            "В резервной копии повторяются или некорректны идентификаторы сценариев"
        }

        require(p.map { it.name.trim().lowercase() }.distinct().size == p.size) {
            "В резервной копии повторяются названия сценариев"
        }

        val presetPhraseOwners = mutableMapOf<String, String>()

        p.forEach { preset ->
            val phrases = preset.phrase.split(',')
                .map { it.trim().lowercase().replace(Regex("\\s+"), " ") }
                .filter { it.isNotBlank() }

            require(
                phrases.size <= 40 &&
                    phrases.distinct().size == phrases.size &&
                    preset.phrase.length <= 1000
            ) {
                "В сценарии «${preset.name}» некорректны или повторяются голосовые фразы"
            }

            phrases.forEach { phrase ->
                val previous = presetPhraseOwners.putIfAbsent(phrase, preset.name)
                require(previous == null) {
                    "Голосовая фраза «$phrase» назначена нескольким сценариям"
                }
            }
        }

        require(
            p.all { preset ->
                preset.name.isNotBlank() &&
                    preset.name.length <= 120 &&
                    preset.steps.isNotEmpty() &&
                    preset.steps.size <= 64 &&
                    preset.delayMs in 0L..60_000L &&
                    preset.steps.all { step ->
                        when (step.type) {
                            CommandPresetStore.Step.TYPE_VEHICLE -> step.code >= 0
                            CommandPresetStore.Step.TYPE_APP ->
                                step.cell in 1..5 && c.any { it.number == step.cell }
                            CommandPresetStore.Step.TYPE_SPLIT ->
                                step.leftCell in 1..5 &&
                                    step.rightCell in 1..5 &&
                                    step.leftCell != step.rightCell &&
                                    c.any { it.number == step.leftCell } &&
                                    c.any { it.number == step.rightCell }
                            else -> false
                        }
                    }
            }
        ) {
            "Некорректный пресет"
        }

        require(
            c.size <= 5 &&
                c.map { it.number }.distinct().size == c.size &&
                c.all {
                    it.number in 1..5 &&
                        it.packageName.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")) &&
                        it.label.isNotBlank() &&
                        it.label.length <= 120 &&
                        it.aliases.map { a -> VoiskCommandEngine.normalize(a) }.distinct().size == it.aliases.size
                }
        ) {
            "Некорректные ячейки приложений"
        }

        // SharedPreferences are separate files. Keep a snapshot and roll every section
        // back if any commit fails, so an import cannot leave a mixed configuration.
        val managedPrefs = listOf(
            app.getSharedPreferences("matilda_command_presets", Context.MODE_PRIVATE),
            app.getSharedPreferences("matilda_app_cells", Context.MODE_PRIVATE),
            app.getSharedPreferences("matilda_split_screen", Context.MODE_PRIVATE),
            aliasPrefs,
            voicePrefs
        )

        val snapshots = managedPrefs.map { it.all.toMap() }

        try {
            presets.replaceAll(p)
            cells.replaceAll(c)

            if (splitConfigured) {
                split.setDefaultCells(splitLeft, splitRight)
            } else {
                split.clearDefaultCells()
            }

            check(aliasPrefs.edit().putString("aliases", aliases.toString()).commit()) {
                "Не удалось сохранить синонимы"
            }

            check(
                voicePrefs.edit()
                    .putFloat("speech_start_wait_seconds", startWait.toFloat())
                    .putFloat("silence_stop_seconds", silenceStop.toFloat())
                    .commit()
            ) {
                "Не удалось сохранить настройки речи"
            }
        } catch (failure: Exception) {
            val rollbackFailures = mutableListOf<String>()

            managedPrefs.zip(snapshots).forEachIndexed { index, (prefs, snapshot) ->
                try {
                    val editor = prefs.edit().clear()

                    snapshot.forEach { (key, value) ->
                        when (value) {
                            is String -> editor.putString(key, value)
                            is Boolean -> editor.putBoolean(key, value)
                            is Int -> editor.putInt(key, value)
                            is Long -> editor.putLong(key, value)
                            is Float -> editor.putFloat(key, value)
                            is Set<*> -> editor.putStringSet(
                                key,
                                value.filterIsInstance<String>().toSet()
                            )
                            else -> error("Неподдерживаемый тип настройки $key")
                        }
                    }

                    check(editor.commit()) { "commit вернул false" }
                } catch (rollback: Exception) {
                    rollbackFailures += "раздел ${index + 1}: ${rollback.message}"
                }
            }

            val suffix = if (rollbackFailures.isEmpty()) {
                " Предыдущие настройки восстановлены."
            } else {
                " Внимание: не удалось полностью восстановить ${rollbackFailures.joinToString()}."
            }

            throw IllegalStateException(
                "Импорт не выполнен: ${failure.message}.$suffix",
                failure
            )
        }

        return "Импортировано: ${p.size} сценариев, ${c.size} ячеек приложений с псевдонимами быстрого запуска, ${aliases.length()} пользовательских синонимов, настройки речи и конфигурация Split."
    }
}
