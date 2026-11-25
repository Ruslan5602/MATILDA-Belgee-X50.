
package com.jarvis.belgee

import android.content.Context
import android.content.Intent

class LunarisCarController(context: Context) {

    data class DispatchResult(
        val sent: Int,
        val description: String
    )

    private val appContext = context.applicationContext

    private data class CarCommand(
        val action: String,
        val extraName: String,
        val value: Int,
        val description: String
    )

    fun execute(match: VoiskCommandEngine.Match): DispatchResult? {

        val commands = mutableListOf<CarCommand>()

        for (code in match.codes) {
            val command = decodeCode(code) ?: return null
            commands.add(command)
        }

        if (commands.isEmpty()) return null

        for (command in commands) {

            val intent = Intent(command.action).apply {
                setPackage("ru.mark99.carapp")
                putExtra(command.extraName, command.value)

                if (command.action == ACTION_WINDOW) {
                    val windowId = command.description
                        .substringAfter("window:")
                        .substringBefore(":")
                        .toIntOrNull()

                    if (windowId != null) {
                        putExtra("windowId", windowId)
                    }
                }
            }

            appContext.sendBroadcast(intent)
        }

        return DispatchResult(
            sent = commands.size,
            description = commands.joinToString(", ") {
                it.description
            }
        )
    }

    private fun decodeCode(code: String): CarCommand? {

        val number = code.trim().toIntOrNull() ?: return null

        // Окна
        if (code.length == 3 && number in 500..899) {

            val windowId = number / 100 - 5
            val percentCode = number % 100
            val value = if (percentCode == 99) 100 else percentCode

            return CarCommand(
                action = ACTION_WINDOW,
                extraName = "value",
                value = value,
                description = "window:$windowId:${value}%"
            )
        }

        // Закрыть люк
        if (number == 12) {
            return CarCommand(
                action = ACTION_SUNROOF_STATE,
                extraName = "state",
                value = 0,
                description = "Закрытие люка"
            )
        }

        // Микропроветривание
        if (number == 21) {
            return CarCommand(
                action = ACTION_SUNROOF_STATE,
                extraName = "state",
                value = 2,
                description = "Микропроветривание люка"
            )
        }

        // Положение люка
        if (code.length == 4 && code.startsWith("9")) {

            val value = number % 100
            if (value !in 0..100) return null

            return CarCommand(
                action = ACTION_SUNROOF,
                extraName = "value",
                value = value,
                description = "Люк: ${value}%"
            )
        }

        // Положение панорамной шторки
        if (code.length == 4 && code.startsWith("10")) {

            val value = number % 100
            if (value !in 0..100) return null

            return CarCommand(
                action = ACTION_ROLLSHADE,
                extraName = "value",
                value = value,
                description = "Шторка панорамы: ${value}%"
            )
        }

        return null
    }

    companion object {

        private const val ACTION_WINDOW =
            "ru.mark99.carapp.func.window"

        private const val ACTION_SUNROOF =
            "ru.mark99.carapp.func.sunroof"

        private const val ACTION_SUNROOF_STATE =
            "ru.mark99.carapp.func.sunroof.state"

        private const val ACTION_ROLLSHADE =
            "ru.mark99.carapp.func.rollshade"
    }
}
