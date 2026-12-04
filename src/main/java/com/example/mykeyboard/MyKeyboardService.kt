package com.example.mykeyboard
import android.view.textservice.SpellCheckerSession
import android.view.textservice.SpellCheckerSessionListener
import android.view.textservice.SuggestionsInfo
import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.TextInfo
import android.view.textservice.TextServicesManager
import java.util.Locale
import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView
class MyKeyboardService : InputMethodService(), SpellCheckerSessionListener {

    private var shift = false
    private var numbers = false
    private lateinit var root: LinearLayout
private var suggestionRow: LinearLayout? = null
private var spellChecker: SpellCheckerSession? = null
private var currentWord: String = ""
    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()

    override fun onCreateInputView(): View {
        root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
val tsm = getSystemService(TEXT_SERVICES_MANAGER_SERVICE) as TextServicesManager
spellChecker = tsm.newSpellCheckerSession(null, Locale.ENGLISH, this, true)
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

        root.addView(makeRow { r ->
            for (c in rows[0]) r.addView(letter(c))
        })

        root.addView(makeRow { r ->
            r.addView(spacer(0.5f))
            for (c in rows[1]) r.addView(letter(c))
            r.addView(spacer(0.5f))
        })

        root.addView(makeRow { r ->
            val s = key("⇧", 1.5f) {
                shift = !shift
                build()
            }
            if (shift) s.setTextColor(Color.parseColor("#1ED38C"))
            r.addView(s)
            for (c in rows[2]) r.addView(letter(c))
            r.addView(deleteKey(1.5f))
        })

        root.addView(makeRow { r ->
            r.addView(key("123", 1.4f) { numbers = true; build() })
            r.addView(key(",", 1f) { type(",") })
            r.addView(key("space", 4.5f) { type(" ") })
            r.addView(key(".", 1f) { type(".") })
            r.addView(key("↵", 1.5f) { sendMessage() })
        })
    }    private fun buildNumbersOld() {
        root.addView(makeRow { r ->
            for (n in "123") r.addView(key(n.toString(), 1f) { type(n.toString()) })
            r.addView(deleteKey(1f))
        })
        root.addView(makeRow { r ->
            for (n in "456") r.addView(key(n.toString(), 1f) { type(n.toString()) })
            r.addView(key("↵", 1f) { sendMessage() })
        })
        root.addView(makeRow { r ->
            for (n in "789") r.addView(key(n.toString(), 1f) { type(n.toString()) })
            r.addView(key(",", 1f) { type(",") })
        })
        root.addView(makeRow { r ->
            r.addView(key("abc", 1f) { numbers = false; build() })
            r.addView(key("0", 1f) { type("0") })
            r.addView(key(".", 1f) { type(".") })
            r.addView(key("space", 1f) { type(" ") })
        })
    }
    private fun buildNumbers() {
        val main = LinearLayout(this)
        main.orientation = LinearLayout.HORIZONTAL

        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL
        left.layoutParams = LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 3f
        )

        left.addView(makeRow { r ->
            for (n in "123") r.addView(key(n.toString(), 1f) { type(n.toString()) })
        })
        left.addView(makeRow { r ->
            for (n in "456") r.addView(key(n.toString(), 1f) { type(n.toString()) })
        })
        left.addView(makeRow { r ->
            for (n in "789") r.addView(key(n.toString(), 1f) { type(n.toString()) })
        })
        left.addView(makeRow { r ->
            r.addView(key("abc", 1f) { numbers = false; build() })
            r.addView(key("0", 1f) { type("0") })
            r.addView(key(".", 1f) { type(".") })
        })

        val right = LinearLayout(this)
        right.orientation = LinearLayout.VERTICAL
        right.layoutParams = LinearLayout.LayoutParams(0, dp(240), 1f)

        val del = deleteKey(1f)
        del.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ).apply { setMargins(dp(2), dp(3), dp(2), dp(3)) }

        val sendBig = key("Send ➤", 1f) { sendMessage() }
        sendBig.setTextColor(Color.parseColor("#1ED38C"))
        sendBig.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ).apply { setMargins(dp(2), dp(3), dp(2), dp(3)) }

        right.addView(del)
        right.addView(sendBig)
        main.addView(left)
        main.addView(right)
        root.addView(main)
    }
    private fun makeRow(fill: (LinearLayout) -> Unit): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        fill(r)
        return r
    }

    private fun spacer(w: Float): View {
        val v = View(this)
        v.layoutParams = LinearLayout.LayoutParams(0, dp(54), w)
        return v
    }

    private fun letter(c: Char): TextView {
        val label = if (shift) c.uppercaseChar().toString() else c.toString()
        return key(label, 1f) {
            type(label)
            if (shift) {
                shift = false
                build()
            }
        }
    }

    private fun key(label: String, weight: Float, action: () -> Unit): TextView {
        val t = TextView(this)
        t.text = label
        t.textSize = 20f
        t.setTextColor(Color.WHITE)
        t.gravity = Gravity.CENTER
        t.setBackgroundResource(R.drawable.key_bg)
        t.layoutParams = LinearLayout.LayoutParams(0, dp(54), weight)
            .apply { setMargins(dp(2), dp(3), dp(2), dp(3)) }
        t.setOnClickListener { action() }
        return t
    }

    private fun type(s: String) {
        currentInputConnection?.commitText(s, 1)
    }
    private fun deleteKey(weight: Float): TextView {
        val t = key("⌫", weight) { }
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var delay = 400L
        val repeat = object : Runnable {
            override fun run() {
                delete()
                delay = if (delay > 60L) delay - 40L else 60L
                handler.postDelayed(this, delay)
            }
        }
        t.setOnTouchListener { v, e ->
            when (e.action) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    delay = 400L
                    delete()
                    handler.postDelayed(repeat, delay)
                }
                android.view.MotionEvent.ACTION_UP,
                android.view.MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    handler.removeCallbacks(repeat)
                }
            }
            true
        }
        return t
    }
    private fun delete() {
        currentInputConnection?.deleteSurroundingText(1, 0)
    }

    private fun sendMessage() {
        val ic = currentInputConnection ?: return
        val ok = ic.performEditorAction(EditorInfo.IME_ACTION_SEND)
        if (!ok) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
    }
}
