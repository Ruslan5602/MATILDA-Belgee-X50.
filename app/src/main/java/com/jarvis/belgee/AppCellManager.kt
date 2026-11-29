package com.jarvis.belgee

import android.content.Context
import android.content.Intent

/** Five configurable VOISK application cells (codes 1001..1005). */
class AppCellManager(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("matilda_app_cells", Context.MODE_PRIVATE)

    sealed class LaunchResult {
        data class Started(val label: String) : LaunchResult()
        data object NotConfigured : LaunchResult()
        data class Unavailable(val packageName: String) : LaunchResult()
        data class Failed(val reason: String) : LaunchResult()
    }

    fun configure(cell: Int, packageName: String, label: String) {
        require(cell in 1..5)
        require(packageName.isNotBlank())
        prefs.edit()
            .putString("cell_${cell}_package", packageName)
            .putString("cell_${cell}_label", label)
            .remove("cell_${cell}_aliases")
            .apply()
    }

    fun clear(cell: Int) {
        require(cell in 1..5)
        prefs.edit().remove("cell_${cell}_package").remove("cell_${cell}_label").remove("cell_${cell}_aliases").apply()
    }

    data class Cell(val number: Int, val packageName: String, val label: String, val aliases: List<String> = emptyList())

    private fun defaultAliases(cell: Int): List<String> = when (cell) {
        1 -> listOf("музык", "музл")
        2 -> listOf("навига", "навигац", "карт")
        3 -> listOf("кино", "фильм", "видео", "ролик", "ютуб", "ютьюб", "ютюб")
        4 -> listOf("радио", "эфэм", "фм")
        5 -> listOf("тиви", "телевизор", "тв", "канал")
        else -> emptyList()
    }

    fun snapshot(): List<Cell> = (1..5).mapNotNull { n ->
        val pkg = prefs.getString("cell_${n}_package", null) ?: return@mapNotNull null
        val aliases = prefs.getString("cell_${n}_aliases", null)?.split('|')?.map { it.trim() }?.filter { it.isNotBlank() }
            ?: defaultAliases(n)
        Cell(n, pkg, prefs.getString("cell_${n}_label", pkg) ?: pkg, aliases)
    }

    fun aliases(cell: Int): List<String> = snapshot().firstOrNull { it.number == cell }?.aliases ?: emptyList()

    fun setAliases(cell: Int, aliases: List<String>) {
        require(cell in 1..5)
        val cleaned = aliases.map { VoiskCommandEngine.normalize(it) }.filter { it.isNotBlank() }.distinct()
        require(cleaned.size <= 40 && cleaned.all { it.length <= 40 }) { "Допускается до 40 коротких псевдонимов" }
        check(prefs.edit().putString("cell_${cell}_aliases", cleaned.joinToString("|")).commit()) { "Не удалось сохранить псевдонимы" }
    }

    /** Exact VOISK-style quick-launch aliases; verbs may precede the alias. */
    fun findByVoiceAlias(phrase: String): Cell? {
        val normalized = VoiskCommandEngine.normalize(phrase)
        val words = normalized.split(' ').filter { it.isNotBlank() }.toMutableList()
        val verbs = setOf("открой", "открыть", "запусти", "запустить", "включи", "включить", "покажи", "перейди", "перейти", "мне", "пожалуйста")
        words.removeAll { it in verbs }
        if (words.isEmpty()) return null
        val query = words.joinToString(" ")
        val hits = snapshot().filter { cell -> cell.aliases.any { alias ->
            val a = VoiskCommandEngine.normalize(alias)
            query == a || query.split(' ').size == 1 && query.split(' ').first().startsWith(a) ||
                a.split(' ').size == 1 && query.split(' ').any { it.startsWith(a) }
        } }
        return hits.singleOrNull()
    }

    fun replaceAll(cells: List<Cell>) {
        require(cells.size <= 5 && cells.map { it.number }.distinct().size == cells.size && cells.all { it.number in 1..5 && it.packageName.isNotBlank() }) { "Некорректные ячейки приложений" }
        val editor = prefs.edit()
        (1..5).forEach { editor.remove("cell_${it}_package").remove("cell_${it}_label").remove("cell_${it}_aliases") }
        cells.forEach { cell ->
            editor.putString("cell_${cell.number}_package", cell.packageName)
                .putString("cell_${cell.number}_label", cell.label)
                .putString("cell_${cell.number}_aliases", (cell.aliases.ifEmpty { defaultAliases(cell.number) }).joinToString("|"))
        }
        check(editor.commit()) { "Не удалось сохранить ячейки приложений" }
    }

    fun label(cell: Int): String? = prefs.getString("cell_${cell}_label", null)

    fun isAvailable(cell: Int): Boolean {
        if (cell !in 1..5) return false
        val packageName = prefs.getString("cell_${cell}_package", null) ?: return false
        return app.packageManager.getLaunchIntentForPackage(packageName) != null
    }

    fun launch(cell: Int): LaunchResult {
        require(cell in 1..5)
        val packageName = prefs.getString("cell_${cell}_package", null)
            ?: return LaunchResult.NotConfigured
        val intent = app.packageManager.getLaunchIntentForPackage(packageName)
            ?: return LaunchResult.Unavailable(packageName)
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            app.startActivity(intent)
            LaunchResult.Started(label(cell) ?: packageName)
        } catch (e: Exception) {
            LaunchResult.Failed(e.message ?: "Не удалось запустить приложение")
        }
    }
}
