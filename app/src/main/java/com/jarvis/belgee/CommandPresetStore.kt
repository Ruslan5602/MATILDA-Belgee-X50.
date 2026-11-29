package com.jarvis.belgee

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Persistent VOISK scenarios. Steps retain the exact order of car/app/split actions. */
class CommandPresetStore(context: Context) {
    data class Step(
        val type: String,
        val code: Int = 0,
        val cell: Int = 0,
        val leftCell: Int = 0,
        val rightCell: Int = 0
    ) {
        fun describe(): String = when (type) {
            TYPE_VEHICLE -> "Команда VOISK: $code"
            TYPE_APP -> "Запуск ячейки $cell"
            TYPE_SPLIT -> "Split: ячейка $leftCell слева + $rightCell справа"
            else -> "Неизвестный шаг"
        }
        companion object {
            const val TYPE_VEHICLE = "vehicle"
            const val TYPE_APP = "app"
            const val TYPE_SPLIT = "split"
        }
    }

    data class Preset(
        val id: String,
        val name: String,
        val phrase: String,
        val codes: List<Int>,
        val delayMs: Long = 0L,
        val steps: List<Step> = codes.map { Step(Step.TYPE_VEHICLE, code = it) }
    )

    private val prefs = context.applicationContext.getSharedPreferences("matilda_command_presets", Context.MODE_PRIVATE)

    @Synchronized fun all(): List<Preset> {
        val raw = prefs.getString(KEY_PRESETS, "[]") ?: "[]"
        val array = JSONArray(raw)
        return (0 until array.length()).mapNotNull { i ->
            runCatching {
                val item = array.getJSONObject(i)
                val codesJson = item.optJSONArray("codes") ?: JSONArray()
                val codes = (0 until codesJson.length()).map { codesJson.getInt(it) }
                val stepsJson = item.optJSONArray("steps")
                val steps = if (stepsJson == null) codes.map { Step(Step.TYPE_VEHICLE, code = it) } else
                    (0 until stepsJson.length()).map { index ->
                        val s = stepsJson.getJSONObject(index)
                        Step(s.getString("type"), s.optInt("code"), s.optInt("cell"), s.optInt("leftCell"), s.optInt("rightCell"))
                    }
                Preset(item.getString("id"), item.getString("name"), item.optString("phrase"), codes, item.optLong("delayMs", 0L), steps)
            }.getOrNull()
        }
    }

    @Synchronized fun save(name: String, phrase: String, codes: List<Int>, delayMs: Long = 0L): Preset =
        saveSteps(name, phrase, codes.map { Step(Step.TYPE_VEHICLE, code = it) }, delayMs)

    @Synchronized fun saveSteps(name: String, phrase: String, steps: List<Step>, delayMs: Long = 0L, id: String? = null): Preset {
        validate(name, steps, delayMs)
        validatePhrase(phrase)
        val preset = Preset(id ?: UUID.randomUUID().toString(), name.trim(), phrase.trim(),
            steps.filter { it.type == Step.TYPE_VEHICLE }.map { it.code }, delayMs, steps.toList())
        val updated = all().filterNot { it.name.equals(preset.name, ignoreCase = true) || it.id == preset.id } + preset
        validatePhraseUniqueness(updated)
        persist(updated)
        return preset
    }

    @Synchronized fun replaceAll(items: List<Preset>) {
        require(items.size <= 500) { "Слишком много пресетов" }
        items.forEach { validate(it.name, it.steps, it.delayMs); validatePhrase(it.phrase) }
        val uniqueNames = items.distinctBy { it.name.trim().lowercase() }
        validatePhraseUniqueness(uniqueNames)
        persist(uniqueNames)
    }

    private fun validatePhrase(phrase: String) {
        require(phrase.length <= 1000) { "Слишком длинный список голосовых фраз" }
        val aliases = phrase.split(',').map { it.trim().lowercase().replace(Regex("\\s+"), " ") }.filter { it.isNotBlank() }
        require(aliases.size <= 40) { "В одном сценарии можно задать не более 40 голосовых фраз" }
        require(aliases.distinct().size == aliases.size) { "В списке фраз есть повторы" }
    }

    private fun validatePhraseUniqueness(items: List<Preset>) {
        val ownerByPhrase = mutableMapOf<String, String>()
        items.forEach { preset ->
            preset.phrase.split(',').map { it.trim().lowercase().replace(Regex("\\s+"), " ") }
                .filter { it.isNotBlank() }.forEach { alias ->
                    val previous = ownerByPhrase.putIfAbsent(alias, preset.name)
                    require(previous == null || previous == preset.name) {
                        "Голосовая фраза «$alias» назначена двум сценариям: «$previous» и «${preset.name}»"
                    }
                }
        }
    }

    private fun validate(name: String, steps: List<Step>, delayMs: Long) {
        require(name.isNotBlank()) { "Укажи название пресета" }
        require(steps.isNotEmpty() && steps.size <= 64) { "В сценарии должно быть от 1 до 64 шагов" }
        require(delayMs in 0L..60_000L) { "Пауза должна быть от 0 до 60000 мс" }
        require(steps.all { step -> when (step.type) {
            Step.TYPE_VEHICLE -> step.code >= 0
            Step.TYPE_APP -> step.cell in 1..5
            Step.TYPE_SPLIT -> step.leftCell in 1..5 && step.rightCell in 1..5 && step.leftCell != step.rightCell
            else -> false
        } }) { "Некорректный шаг сценария" }
    }

    @Synchronized fun delete(id: String): Boolean {
        val before = all(); val after = before.filterNot { it.id == id }
        if (after.size == before.size) return false
        persist(after); return true
    }

    private fun persist(items: List<Preset>) {
        val array = JSONArray()
        items.forEach { preset ->
            val codes = JSONArray(); preset.codes.forEach(codes::put)
            val steps = JSONArray()
            preset.steps.forEach { step -> steps.put(JSONObject().put("type", step.type).put("code", step.code)
                .put("cell", step.cell).put("leftCell", step.leftCell).put("rightCell", step.rightCell)) }
            array.put(JSONObject().put("id", preset.id).put("name", preset.name).put("phrase", preset.phrase)
                .put("codes", codes).put("delayMs", preset.delayMs).put("steps", steps))
        }
        check(prefs.edit().putString(KEY_PRESETS, array.toString()).commit()) { "Не удалось сохранить пресеты" }
    }

    companion object { private const val KEY_PRESETS = "presets_v1" }
}
