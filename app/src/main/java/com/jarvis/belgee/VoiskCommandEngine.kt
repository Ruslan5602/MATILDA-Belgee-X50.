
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
        val description: String,
        val windowId: Int? = null
    )

    fun execute(match: VoiskCommandEngine.Match): DispatchResult? {

        val commands = mutableListOf<CarCommand>()

        for (code in match.actionCodes) {
            val command = decodeCode(code) ?: return null
            commands.add(command)
        }

        if (commands.isEmpty()) return null

        for (command in commands) {

            val intent = Intent(command.action).apply {
                setPackage("ru.mark99.carapp")
                putExtra(command.extraName, command.value)

                command.windowId?.let {
                    putExtra("windowId", it)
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

    private fun decodeCode(code: Int): CarCommand? {

        val codeText = code.toString()

        // Окна: 5 — водитель, 6 — передний пассажир,
        // 7 — заднее левое, 8 — заднее правое.
        if (codeText.length == 3 && code in 500..899) {

            val windowId = code / 100 - 5
            val percentCode = code % 100
            val value = if (percentCode == 99) 100 else percentCode

            if (windowId !in 0..3 || value !in 0..100) {
                return null
            }

            return CarCommand(
                action = ACTION_WINDOW,
                extraName = "value",
                value = value,
                description = "Окно $windowId: $value%",
                windowId = windowId
            )
        }

        // Закрыть люк.
        if (code == 12) {
            return CarCommand(
                action = ACTION_SUNROOF_STATE,
                extraName = "state",
                value = 0,
                description = "Закрытие люка"
            )
        }

        // Микропроветривание люка.
        if (code == 21) {
            return CarCommand(
                action = ACTION_SUNROOF_STATE,
                extraName = "state",
                value = 2,
                description = "Микропроветривание люка"
            )
        }

        // Положение люка в процентах: например, 9010 = 10%.
        if (codeText.length == 4 && codeText.startsWith("9")) {

            val value = code % 100
            if (value !in 0..100) return null

            return CarCommand(
                action = ACTION_SUNROOF,
                extraName = "value",
                value = value,
                description = "Люк: $value%"
            )
        }

        // Положение шторки панорамы: например, 1050 = 50%.
        if (codeText.length == 4 && codeText.startsWith("10")) {

            val value = code % 100
            if (value !in 0..100) return null

            return CarCommand(
                action = ACTION_ROLLSHADE,
                extraName = "value",
                value = value,
                description = "Шторка панорамы: $value%"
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
