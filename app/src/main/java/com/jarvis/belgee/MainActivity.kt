
package com.jarvis.belgee

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var status: TextView

    companion object {
        private const val MICROPHONE_REQUEST_CODE = 1001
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
            textSize = 18f
            setTextColor(Color.rgb(0, 210, 190))
            gravity = Gravity.CENTER
            setPadding(0, 32, 0, 32)
        }

        val microphoneButton = Button(this).apply {
            text = "АКТИВИРОВАТЬ МИКРОФОН"
            textSize = 15f
            setOnClickListener {
                requestMicrophonePermission()
            }
        }

        layout.addView(title)
        layout.addView(status)
        layout.addView(microphoneButton)

        setContentView(layout)

        updateMicrophoneStatus()
    }

    private fun requestMicrophonePermission() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            status.text = "Микрофон разрешён\n\nМатильда готова к подключению распознавания речи"
        } else {
            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO),
                MICROPHONE_REQUEST_CODE
            )
        }
    }

    private fun updateMicrophoneStatus() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            status.text = "Микрофон доступен\n\nОжидание запуска голосового модуля"
        } else {
            status.text = "Гибридный автомобильный помощник\n\nМикрофон пока не активирован"
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == MICROPHONE_REQUEST_CODE) {
            if (grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            ) {
                status.text = "Микрофон разрешён\n\nМатильда готова к подключению распознавания речи"
            } else {
                status.text = "Доступ к микрофону запрещён\n\nРазреши использование микрофона в настройках приложения"
            }
        }
    }
}
