package com.example.mykeyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }

        val title = TextView(this).apply {
            text = "My Keyboard"
            textSize = 24f
            setPadding(0, 0, 0, 48)
        }

        val enableBtn = Button(this).apply {
            text = "1. Keyboard Enable karo"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            }
        }

        val selectBtn = Button(this).apply {
            text = "2. Keyboard Select karo"
            setOnClickListener {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            }
        }

        val accBtn = Button(this).apply {
            text = "3. Accessibility ON karo (Send ke liye)"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        layout.addView(title)
        layout.addView(enableBtn)
        layout.addView(selectBtn)
        layout.addView(accBtn)
        setContentView(layout)
    }
}
