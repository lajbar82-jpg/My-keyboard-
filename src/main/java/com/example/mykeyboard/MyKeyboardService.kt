package com.example.mykeyboard

import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView

class MyKeyboardService : InputMethodService() {

    private var shift = false
    private var numbers = false
    private lateinit var root: LinearLayout

    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()

    override fun onCreateInputView(): View {
        root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.parseColor("#1E1E1E"))
        root.setPadding(dp(3), dp(3), dp(3), dp(6))
        build()
        return root
    }

    private fun build() {
        root.removeAllViews()

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.END
        val send = key("Send ➤", 0f) { sendMessage() }
        send.setTextColor(Color.parseColor("#1ED38C"))
        send.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, dp(44)
        ).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
        send.setPadding(dp(18), 0, dp(18), 0)
        top.addView(send)
        root.addView(top)

        if (numbers) buildNumbers() else buildLetters()
    }

    private fun buildLetters() {
        val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

        root.addView(row {
            for (c in rows[0]) it.addView(letter(c))
        })

        root.addView(row {
            it.addView(spacer(0.5f))
            for (c in ro
