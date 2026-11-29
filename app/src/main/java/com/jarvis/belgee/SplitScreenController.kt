package com.jarvis.belgee

import android.content.Context
import android.content.Intent

/** Uses the split-screen broadcast protocol recovered from VOISK 2.1.9. */
class SplitScreenController(context: Context, private val cells: AppCellManager) {
    sealed class Result {
        data class Sent(val left: String, val right: String) : Result()
        data class NotConfigured(val cell: Int) : Result()
        data class Unavailable(val packageName: String) : Result()
        data class Failed(val message: String) : Result()
    }

    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("matilda_split_screen", Context.MODE_PRIVATE)

    fun setDefaultCells(left: Int, right: Int) {
        require(left in 1..5 && right in 1..5 && left != right)
        check(prefs.edit().putInt(KEY_LEFT, left).putInt(KEY_RIGHT, right).commit()) {
            "Не удалось сохранить конфигурацию Split"
        }
    }

    fun clearDefaultCells() {
        check(prefs.edit().remove(KEY_LEFT).remove(KEY_RIGHT).commit()) {
            "Не удалось очистить конфигурацию Split"
        }
    }

    fun defaultCells(): Pair<Int, Int>? {
        val left = prefs.getInt(KEY_LEFT, 0); val right = prefs.getInt(KEY_RIGHT, 0)
        return if (left in 1..5 && right in 1..5 && left != right) left to right else null
    }

    fun launchDefault(): Result {
        val pair = defaultCells() ?: return Result.NotConfigured(0)
        return launch(pair.first, pair.second)
    }

    fun launch(leftCell: Int, rightCell: Int): Result {
        if (leftCell !in 1..5 || rightCell !in 1..5 || leftCell == rightCell) return Result.Failed("Нужно выбрать две разные ячейки")
        val configured = cells.snapshot().associateBy { it.number }
        val left = configured[leftCell] ?: return Result.NotConfigured(leftCell)
        val right = configured[rightCell] ?: return Result.NotConfigured(rightCell)
        if (app.packageManager.getLaunchIntentForPackage(left.packageName) == null) return Result.Unavailable(left.packageName)
        if (app.packageManager.getLaunchIntentForPackage(right.packageName) == null) return Result.Unavailable(right.packageName)
        return try {
            // Exact VOISK 2.1.9 contract: action ru.mark99.carapp.split.open,
            // target package ru.mark99.carapp, String extras app1 and app2.
            val intent = Intent(LunarisActionCatalog.SPLIT_OPEN).setPackage(LunarisActionCatalog.PACKAGE)
                .putExtra(EXTRA_APP1, left.packageName)
                .putExtra(EXTRA_APP2, right.packageName)
            app.sendBroadcast(intent)
            Result.Sent(left.label, right.label)
        } catch (e: Exception) { Result.Failed(e.message ?: "Не удалось отправить запрос Split") }
    }

    companion object {
        private const val EXTRA_APP1 = "app1"
        private const val EXTRA_APP2 = "app2"
        private const val KEY_LEFT = "default_left_cell"
        private const val KEY_RIGHT = "default_right_cell"
    }
}
