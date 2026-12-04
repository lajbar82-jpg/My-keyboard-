package com.example.mykeyboard

import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.LinearLayout

class MyKeyboardService : InputMethodService() {

    override fun onCreateInputView(): View {
        val view = LayoutInflater.from(this)
            .inflate(R.layout.keyboard_view, null)

        val container = view.findViewById<LinearLayout>(R.id.keysContainer)
        val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

        for (row in rows) {
            val rowLayout = LinearLayout(this)
            rowLayout.orientation = LinearLayout.HORIZONTAL
            for (ch in row) {
                val b = Button(this)
                b.text = ch.toString()
                b.isAllCaps = false
                b.layoutParams = LinearLayout.LayoutParams(
                    0, 130, 1f
                )
                b.setOnClickListener {
                    currentInputConnection?.commitText(ch.toString(), 1)
                }
                rowLayout.addView(b)
            }
            container.addView(rowLayout)
        }

        view.findViewById<Button>(R.id.btnSpace).setOnClickListener {
            currentInputConnection?.commitText(" ", 1)
        }
        view.findViewById<Button>(R.id.btnDelete).setOnClickListener {
            currentInputConnection?.deleteSurroundingText(1, 0)
        }
        view.findViewById<Button>(R.id.btnSendTop).setOnClickListener {
            sendMessage()
        }
        view.findViewById<Button>(R.id.btnEnter).setOnClickListener {
            sendMessage()
        }

        return view
    }

    private fun sendMessage() {
        val ic = currentInputConnection ?: return
        val ok = ic.performEditorAction(EditorInfo.IME_ACTION_SEND)
        if (!ok) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
    }
}
