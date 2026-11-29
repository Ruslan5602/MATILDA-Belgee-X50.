package com.jarvis.belgee

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper

/** Lunaris transport. A sent broadcast is not proof of physical actuation. */
class LunarisVehicleController(context: Context) : VehicleController {
    override val controllerId: String = "lunaris"
    private val app = context.applicationContext
    private val delayedActionHandler = Handler(Looper.getMainLooper())
    private val delayedActionLock = Any()
    private var pendingDelayedAction: Runnable? = null

    override fun cancelPending() {
        synchronized(delayedActionLock) {
            pendingDelayedAction?.let(delayedActionHandler::removeCallbacks)
            pendingDelayedAction = null
        }
    }

    private fun expandMacro(code: Int): List<Int> = when (code) {
        // VOISK's "all heaters" macro excludes seat heaters; the original
        // dictionary's own user scenarios add seat-off codes separately.
        75 -> listOf(35, 45, 55, 65)
        73 -> listOf(33, 43, 53, 63)
        // Recovered from VOISK 2.1.9 help text and preset diagnostics:
        // 405 = windows at 10% + panoramic roof micro-vent position.
        405 -> listOf(510, 610, 710, 810, 21)
        // 95 = open all four windows fully and open the panoramic roof fully.
        // Recovered from VOISK 2.1.9 VoiceRecognitionService.handleCommand.
        95 -> listOf(599, 699, 799, 899, 11)
        // 93 = close all four windows and close the panoramic roof.
        93 -> listOf(500, 600, 700, 800, 12)
        // Original VOISK 2.1.9 has dedicated all-window macros 491/492.
        491 -> listOf(599, 699, 799, 899)
        492 -> listOf(500, 600, 700, 800)
        else -> listOf(code)
    }

    override fun canHandle(command: VehicleCommand): Boolean =
        command.actionCodes.isNotEmpty() && command.actionCodes.flatMap(::expandMacro).all { actionFor(it) != null }

    override fun execute(command: VehicleCommand): VehicleCommandResult {
        val actions = command.actionCodes.flatMap(::expandMacro).map { actionFor(it) }
        if (actions.any { it == null }) {
            return VehicleCommandResult(VehicleCommandStatus.UNSUPPORTED, description = "Функция пока не подключена к адаптеру Lunaris", controllerId = controllerId)
        }
        return try {
            // Only a valid replacement command supersedes an outstanding delayed tail.
            cancelPending()
            val ready = actions.filterNotNull()
            // This named VOISK scenario explicitly encodes a 10-second airing
            // interval: open all four windows, wait, then close all four.
            // Do not collapse the sequence into eight immediate broadcasts.
            val timedAiring = command.action.contains("Проветрить после запаха 10 секунд", ignoreCase = true) &&
                command.actionCodes == listOf(510, 610, 710, 810, 500, 600, 700, 800)
            if (timedAiring) {
                ready.take(4).forEach(::send)
                lateinit var closeWindows: Runnable
                closeWindows = Runnable {
                    try {
                        ready.drop(4).forEach(::send)
                    } finally {
                        synchronized(delayedActionLock) {
                            if (pendingDelayedAction === closeWindows) pendingDelayedAction = null
                        }
                    }
                }
                // Keep the callback owned by this controller so scenario cancellation
                // and a replacement command can reliably remove it.
                synchronized(delayedActionLock) {
                    pendingDelayedAction = closeWindows
                    delayedActionHandler.postDelayed(closeWindows, 10_000L)
                }
                VehicleCommandResult(
                    VehicleCommandStatus.SENT,
                    4,
                    "Проветривание запущено: четыре окна приоткрыты. Закрытие запланировано через 10 секунд; физическое выполнение не подтверждено.",
                    controllerId
                )
            } else {
                ready.forEach(::send)
                VehicleCommandResult(VehicleCommandStatus.SENT, ready.size, "Последовательность из ${ready.size} сигналов передана в Lunaris. Физическое выполнение не подтверждено.", controllerId)
            }
        } catch (e: Exception) {
            VehicleCommandResult(VehicleCommandStatus.FAILED, description = e.message ?: "Ошибка отправки", controllerId = controllerId)
        }
    }


    private fun send(spec: Spec) {
        val intent = Intent(spec.action).setPackage(LunarisActionCatalog.PACKAGE)
        spec.extras.forEach { (key, value) ->
            when (value) {
                is Int -> intent.putExtra(key, value)
                is Long -> intent.putExtra(key, value)
                is Float -> intent.putExtra(key, value)
                is Double -> intent.putExtra(key, value)
                else -> intent.putExtra(key, value.toInt())
            }
        }
        app.sendBroadcast(intent)
    }

    private data class Spec(val action: String, val extras: Map<String, Number>)

    /**
     * Numeric VOISK -> Lunaris translation.
     * Direct enable/disable broadcasts are taken from the VOISK 2.1.9 action
     * catalogue. Numeric value payloads are only used where the protocol's
     * value extra is evidenced (temperature) or already used by the supplied
     * working window/sunroof/shade adapter. Unverified payload formats remain
     * explicitly unsupported rather than being guessed.
     */
    private fun actionFor(code: Int): Spec? {
        when (code) {
            // Panoramic roof and shade (existing verified adapter mappings)
            12 -> return Spec(LunarisActionCatalog.SUNROOF_STATE, mapOf("state" to 0))
            21 -> return Spec(LunarisActionCatalog.SUNROOF_STATE, mapOf("state" to 2))
            11 -> return Spec(LunarisActionCatalog.SUNROOF_STATE, mapOf("state" to 1))
            // VOISK 2.1.9 DEX contains only the two rollshade callbacks:
            // 102 -> value=0 (closed), 101 -> value=100 (fully open).
            // Intermediate shade codes are quarantined below: no matching
            // rollshade branch/callback exists in the original handleCommand.
            102 -> return Spec(LunarisActionCatalog.ROLLSHADE, mapOf("value" to 0))
            101 -> return Spec(LunarisActionCatalog.ROLLSHADE, mapOf("value" to 100))
            9010 -> return Spec(LunarisActionCatalog.SUNROOF, mapOf("value" to 10))
            9025 -> return Spec(LunarisActionCatalog.SUNROOF, mapOf("value" to 25))
            9050 -> return Spec(LunarisActionCatalog.SUNROOF, mapOf("value" to 50))

            // VOISK 2.1.9 callbacks use the exact extra key "enabled" (Int), not "value".
            115, 113 -> return Spec(LunarisActionCatalog.CLIMATE_STATE, mapOf("enabled" to if (code == 115) 1 else 0))
            // Code 123 is intentionally NOT routed here: original DEX executes a
            // separate A/C off->on sequence for this phrase, not AUTO enabled=0.
            // Keep it unsupported until that semantic conflict is resolved safely.
            125 -> return Spec(LunarisActionCatalog.CLIMATE_AUTO, mapOf("enabled" to 1))
            135, 133 -> return Spec(LunarisActionCatalog.CLIMATE_CYCLE, mapOf("enabled" to if (code == 135) 1 else 0))
            295, 293 -> return Spec(LunarisActionCatalog.CLIMATE_AC, mapOf("enabled" to if (code == 295) 1 else 0))
            305, 303 -> return Spec(LunarisActionCatalog.CLIMATE_AC_MAX, mapOf("enabled" to if (code == 305) 1 else 0))

            // Heater / defrost / DRL actions have explicit enable/disable action names.
            35 -> return Spec(LunarisActionCatalog.WHEEL_HEAT_ON, emptyMap())
            33 -> return Spec(LunarisActionCatalog.WHEEL_HEAT_OFF, emptyMap())
            45 -> return Spec(LunarisActionCatalog.NOZZLE_HEAT_ON, emptyMap())
            43 -> return Spec(LunarisActionCatalog.NOZZLE_HEAT_OFF, emptyMap())
            55 -> return Spec(LunarisActionCatalog.WINDSHIELD_HEAT_ON, emptyMap())
            53 -> return Spec(LunarisActionCatalog.WINDSHIELD_HEAT_OFF, emptyMap())
            65 -> return Spec(LunarisActionCatalog.DEFROST_REAR_ON, emptyMap())
            63 -> return Spec(LunarisActionCatalog.DEFROST_REAR_OFF, emptyMap())
            145 -> return Spec(LunarisActionCatalog.DEFROST_FRONT_ON, emptyMap())
            143 -> return Spec(LunarisActionCatalog.DEFROST_FRONT_OFF, emptyMap())
            975 -> return Spec(LunarisActionCatalog.DRL_ON, emptyMap())
            973 -> return Spec(LunarisActionCatalog.DRL_OFF, emptyMap())

            // Fan levels and airflow modes use the corresponding Lunaris action.
            in 215..285 -> if (code % 10 == 5 && code / 10 in 21..28)
                return Spec(LunarisActionCatalog.CLIMATE_FAN_SPEED, mapOf("value" to (code / 10 - 20)))
            // Exact Lunaris enum values recovered from VOISK 2.1.9 lambda bodies.
            // Do not renumber these sequentially: the receiver uses a non-linear enum.
            155 -> return Spec(LunarisActionCatalog.CLIMATE_FLOW_MODE, mapOf("value" to 2))
            165 -> return Spec(LunarisActionCatalog.CLIMATE_FLOW_MODE, mapOf("value" to 1))
            175 -> return Spec(LunarisActionCatalog.CLIMATE_FLOW_MODE, mapOf("value" to 0))
            185 -> return Spec(LunarisActionCatalog.CLIMATE_FLOW_MODE, mapOf("value" to 5))
            365 -> return Spec(LunarisActionCatalog.CLIMATE_FLOW_MODE, mapOf("value" to 3))

            // Seat heating: exact payload recovered from VOISK 2.1.9 DEX.
            // posId=1 driver, posId=4 passenger; value 0..3 = off/low/medium/high.
            in 380..383 -> return Spec(
                LunarisActionCatalog.CLIMATE_SEAT_HEAT,
                mapOf("posId" to 1, "value" to (code - 380))
            )
            in 390..393 -> return Spec(
                LunarisActionCatalog.CLIMATE_SEAT_HEAT,
                mapOf("posId" to 4, "value" to (code - 390))
            )

            // Temperature protocol: VOISK broadcastTemperature(F) sends value as Intent.putExtra(String, float).
            917, 920, 923, 926, 929, 932 ->
                return Spec(LunarisActionCatalog.CLIMATE_TEMP, mapOf("value" to (code - 900).toFloat()))

            // Temperature adjustments also use Float payloads, including whole-degree steps.
            956 -> return Spec(LunarisActionCatalog.CLIMATE_TEMP, mapOf("value" to 0.5f))
            957 -> return Spec(LunarisActionCatalog.CLIMATE_TEMP, mapOf("value" to -0.5f))
            316 -> return Spec(LunarisActionCatalog.CLIMATE_TEMP, mapOf("value" to 1.0f))
            317 -> return Spec(LunarisActionCatalog.CLIMATE_TEMP, mapOf("value" to -1.0f))
            326 -> return Spec(LunarisActionCatalog.CLIMATE_TEMP, mapOf("value" to 2.0f))
            327 -> return Spec(LunarisActionCatalog.CLIMATE_TEMP, mapOf("value" to -2.0f))
            336 -> return Spec(LunarisActionCatalog.CLIMATE_TEMP, mapOf("value" to 4.0f))
            337 -> return Spec(LunarisActionCatalog.CLIMATE_TEMP, mapOf("value" to -4.0f))
        }

        // Window position commands: windowId 0..3, value 0..100.
        val window = when (code) {
            500 -> 0 to 0; 510 -> 0 to 10; 525 -> 0 to 25; 550 -> 0 to 50; 599 -> 0 to 100
            600 -> 1 to 0; 610 -> 1 to 10; 625 -> 1 to 25; 650 -> 1 to 50; 699 -> 1 to 100
            700 -> 2 to 0; 710 -> 2 to 10; 725 -> 2 to 25; 750 -> 2 to 50; 799 -> 2 to 100
            800 -> 3 to 0; 810 -> 3 to 10; 825 -> 3 to 25; 850 -> 3 to 50; 899 -> 3 to 100
            else -> null
        }
        if (window != null) return Spec(LunarisActionCatalog.WINDOW, mapOf("windowId" to window.first, "value" to window.second))

        // Unknown VOISK preset/macro IDs must never be broadcast as raw codes.
        return null
    }

}
