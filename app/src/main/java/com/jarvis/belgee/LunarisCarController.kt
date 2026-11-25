
package com.jarvis.belgee

import android.content.Context
import android.content.Intent

class LunarisCarController(context: Context) {

    data class DispatchResult(
        val sent: Int,
        val description: String
    )

    private val appContext = context.applicationContext

    fun execute(match: VoiskCommandEngine.Match): DispatchResult? {
        return null
    }
}
