package com.example.mykeyboard

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.SpellCheckerSession
import android.view.textservice.SpellCheckerSession.SpellCheckerSessionListener
import android.view.textservice.SuggestionsInfo
import android.view.textservice.TextInfo
import android.view.textservice.TextServicesManager
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import java.util.Locale

class MyKeyboardService : InputMethodService(), SpellCheckerSessionListener {

    // ---- Size settings ----
    private val KEY_H = 43      // key height (dp)
    private val V_MARGIN = 5    // vertical gap (dp)
    private val H_MARGIN = 3    // horizontal gap (dp)
    private val STRIP_H = 46    // suggestions strip height (dp)

    // ---- iPhone dark-mode colors ----
    private val C_BG = Color.parseColor("#2A2A2C")
    private val C_LETTER = Color.parseColor("#636366")
    private val C_SPECIAL = Color.parseColor("#424245")
    private val C_DIVIDER = Color.parseColor("#55555A")

    // 0 = off, 1 = one-time shift, 2 = caps lock
    private var shiftState = 0
    // 0 = letters, 1 = numbers, 2 = symbols
    private var page = 0

    private lateinit var root: LinearLayout
    private var suggestionRow: LinearLayout? = null
    private var spellChecker: SpellCheckerSession? = null
    private var currentWord: String = ""
    private var lastSuggestions: List<String> = emptyList()
    private var lastShiftTap = 0L
    private var lastSpaceTime = 0L
    private var preview: PopupWindow? = null
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()

    override fun onCreateInputView(): View {
        root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(C_BG)
        root.setPadding(dp(3), dp(2), dp(3), dp(8))

        try {
            val tsm = getSystemService(TEXT_SERVICES_MANAGER_SERVICE) as TextServicesManager
            spellChecker = tsm.newSpellCheckerSession(null, Locale.ENGLISH, this, true)
        } catch (e: Exception) {
            spellChecker = null
        }

        build()
        return root
    }

    private fun build() {
        hidePreview()
        root.removeAllViews()

        suggestionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(STRIP_H)
            )
        }
        root.addView(suggestionRow)
        updateSuggestions(lastSuggestions)

        when (page) {
            0 -> buildLetters()
            1 -> buildNumbers()
            else -> buildSymbols()
        }
    }

    // ---------------- Suggestions ----------------

    private fun updateSuggestions(list: List<String>) {
        lastSuggestions = list
        val row = suggestionRow ?: return
        row.removeAllViews()
        for (i in 0 until 3) {
            val w = list.getOrNull(i) ?: ""
            val t = TextView(this)
            t.text = w
            t.textSize = 17f
            t.setTextColor(Color.WHITE)
            t.gravity = Gravity.CENTER
            t.setSingleLine(true)
            t.layoutParams = LinearLayout.LayoutParams(0, dp(STRIP_H), 1f)
            if (w.isNotEmpty()) t.setOnClickListener { pick(w) }
            row.addView(t)
            if (i < 2) {
                val d = View(this)
                d.setBackgroundColor(C_DIVIDER)
                d.layoutParams = LinearLayout.LayoutParams(dp(1), dp(24))
                row.addView(d)
            }
        }
    }

    private fun requestSuggestions() {
        if (currentWord.isNotEmpty()) {
            spellChecker?.getSuggestions(TextInfo(currentWord), 5)
        }
    }

    private fun pick(w: String) {
        val ic = currentInputConnection ?: return
        ic.deleteSurroundingText(currentWord.length, 0)
        ic.commitText("$w ", 1)
        currentWord = ""
        updateSuggestions(emptyList())
    }

    override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {
        val info = results?.firstOrNull() ?: return
        val list = mutableListOf<String>()
        for (i in 0 until info.suggestionsCount) list.add(info.getSuggestionAt(i))
        val out = (listOf(currentWord) + list).distinct().take(3)
        mainHandler.post { updateSuggestions(out) }
    }

    override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) {}

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        currentWord = ""
        lastSuggestions = emptyList()
        val before = currentInputConnection?.getTextBeforeCursor(2, 0)?.toString() ?: ""
        shiftState =
            if (before.isBlank() || (before.length == 2 && before[1] == ' ' && before[0] in ".!?")) 1 else 0
        val cls = (info?.inputType ?: 0) and InputType.TYPE_MASK_CLASS
        page = if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE) 1 else 0
        if (::root.isInitialized) build()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        hidePreview()
        super.onFinishInputView(finishingInput)
    }

    override fun onDestroy() {
        spellChecker?.close()
        super.onDestroy()
    }

    // ---------------- Pages ----------------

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
            val s = styledKey(if (shiftState == 2) "⇪" else "⇧", 1.3f, true, 20f)
            if (shiftState != 0) {
                s.background = keyDrawable(Color.WHITE, Color.parseColor("#DDDDDD"))
                s.setTextColor(Color.BLACK)
            }
            s.setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                val now = SystemClock.uptimeMillis()
                shiftState = when {
                    shiftState == 2 -> 0
                    shiftState == 1 && now - lastShiftTap < 350 -> 2
                    shiftState == 0 -> 1
                    else -> 0
                }
                lastShiftTap = now
                build()
            }
            r.addView(s)
            r.addView(spacer(0.25f))
            for (c in rows[2]) r.addView(letter(c))
            r.addView(spacer(0.25f))
            r.addView(deleteKey(1.3f))
        })

        root.addView(bottomRow("123", 1))
    }

    private fun buildNumbers() {
        root.addView(makeRow { r -> for (c in "1234567890") r.addView(charKey(c.toString())) })
        root.addView(makeRow { r -> for (c in "-/:;()\$&@\"") r.addView(charKey(c.toString())) })
        root.addView(makeRow { r ->
            r.addView(actionKey("#+=", 1.4f) { page = 2; build() })
            for (c in ".,?!'") r.addView(charKey(c.toString(), 1.4f))
            r.addView(deleteKey(1.4f))
        })
        root.addView(bottomRow("ABC", 0))
    }

    private fun buildSymbols() {
        root.addView(makeRow { r -> for (c in "[]{}#%^*+=") r.addView(charKey(c.toString())) })
        root.addView(makeRow { r -> for (c in "_\\|~<>€£¥•") r.addView(charKey(c.toString())) })
        root.addView(makeRow { r ->
            r.addView(actionKey("123", 1.4f) { page = 1; build() })
            for (c in ".,?!'") r.addView(charKey(c.toString(), 1.4f))
            r.addView(deleteKey(1.4f))
        })
        root.addView(bottomRow("ABC", 0))
    }

    private fun bottomRow(switchLabel: String, switchTo: Int): LinearLayout =
        makeRow { r ->
            r.addView(actionKey(switchLabel, 1.3f) { page = switchTo; build() })
            r.addView(actionKey("🌐", 1.3f, textSp = 20f) {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            })
            val space = styledKey("space", 5f, false, 16f)
            space.setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                spaceAction()
            }
            // Space ko long press karo to keyboard change karne ka menu khulega
            space.setOnLongClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
                true
            }
            r.addView(space)
            val act = editorAction()
            val ret = actionKey(returnLabel(act), 2.4f) { sendMessage() }
            if (act != EditorInfo.IME_ACTION_NONE) {
                ret.background = keyDrawable(Color.parseColor("#0A84FF"), Color.parseColor("#0063CC"))
            }
            r.addView(ret)
        }

    // ---------------- Key building ----------------

    private fun makeRow(fill: (LinearLayout) -> Unit): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        fill(r)
        return r
    }

    private fun spacer(w: Float): View {
        val v = View(this)
        v.layoutParams = LinearLayout.LayoutParams(0, dp(KEY_H), w)
        return v
    }

    private fun roundRect(color: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
        }

    // Key with iPhone-style rounded corners and a thin shadow at the bottom
    private fun keyDrawable(normal: Int, pressed: Int): StateListDrawable {
        fun layer(c: Int): LayerDrawable {
            val ld = LayerDrawable(arrayOf(roundRect(Color.parseColor("#1A000000"), 5), roundRect(c, 5)))
            ld.setLayerInset(1, 0, 0, 0, dp(1))
            return ld
        }
        val sl = StateListDrawable()
        sl.addState(intArrayOf(android.R.attr.state_pressed), layer(pressed))
        sl.addState(intArrayOf(), layer(normal))
        return sl
    }

    private fun styledKey(label: String, weight: Float, special: Boolean, textSp: Float): TextView {
        val t = TextView(this)
        t.text = label
        t.textSize = textSp
        t.setTextColor(Color.WHITE)
        t.gravity = Gravity.CENTER
        t.background = if (special) keyDrawable(C_SPECIAL, C_LETTER) else keyDrawable(C_LETTER, C_SPECIAL)
        t.layoutParams = LinearLayout.LayoutParams(0, dp(KEY_H), weight)
            .apply { setMargins(dp(H_MARGIN), dp(V_MARGIN), dp(H_MARGIN), dp(V_MARGIN)) }
        return t
    }

    private fun actionKey(
        label: String, weight: Float, special: Boolean = true,
        textSp: Float = 16f, action: () -> Unit
    ): TextView {
        val t = styledKey(label, weight, special, textSp)
        t.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            action()
        }
        return t
    }

    // Character key: shows the big iPhone-style bubble on press, types on release
    private fun charKey(label: String, weight: Float = 1f, onTyped: () -> Unit = {}): TextView {
        val t = styledKey(label, weight, false, 24f)
        t.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    showPreview(v, label)
                }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    hidePreview()
                    type(label)
                    onTyped()
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    hidePreview()
                }
            }
            true
        }
        return t
    }

    private fun letter(c: Char): TextView {
        val label = if (shiftState != 0) c.uppercaseChar().toString() else c.toString()
        return charKey(label) {
            if (shiftState == 1) {
                shiftState = 0
                build()
            }
        }
    }

    private fun showPreview(anchor: View, text: String) {
        hidePreview()
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 32f
        tv.setTextColor(Color.WHITE)
        tv.gravity = Gravity.CENTER
        tv.background = roundRect(C_LETTER, 8)
        val w = anchor.width + dp(18)
        val h = anchor.height + dp(34)
        val p = PopupWindow(tv, w, h)
        p.isClippingEnabled = false
        p.isTouchable = false
        try {
            p.showAsDropDown(anchor, -dp(9), -(anchor.height + h) + dp(2))
            preview = p
        } catch (e: Exception) {
        }
    }

    private fun hidePreview() {
        try {
            preview?.dismiss()
        } catch (e: Exception) {
        }
        preview = null
    }

    // ---------------- Typing ----------------

    private fun type(s: String) {
        currentInputConnection?.commitText(s, 1)
        if (s.length == 1 && (s[0].isLetter() || s[0] == '\'')) {
            currentWord += s
            requestSuggestions()
        } else {
            currentWord = ""
            updateSuggestions(emptyList())
        }
    }

    private fun spaceAction() {
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        val before = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
        if (now - lastSpaceTime < 400 && before.length == 2 && before[1] == ' ' && before[0].isLetterOrDigit()) {
            // double space = ". " like iPhone
            ic.deleteSurroundingText(1, 0)
            ic.commitText(". ", 1)
            currentWord = ""
            updateSuggestions(emptyList())
        } else {
            type(" ")
        }
        lastSpaceTime = now

        val b2 = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
        if (page == 0 && shiftState == 0 && b2.length == 2 && b2[1] == ' ' && b2[0] in ".!?") {
            shiftState = 1
            build()
        }
    }

    private fun deleteKey(weight: Float): TextView {
        val t = styledKey("⌫", weight, true, 20f)
        var delay = 400L
        val repeat = object : Runnable {
            override fun run() {
                delete()
                delay = if (delay > 60L) delay - 40L else 60L
                mainHandler.postDelayed(this, delay)
            }
        }
        t.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    delay = 400L
                    delete()
                    mainHandler.postDelayed(repeat, delay)
                }
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    mainHandler.removeCallbacks(repeat)
                }
            }
            true
        }
        return t
    }

    private fun delete() {
        currentInputConnection?.deleteSurroundingText(1, 0)
        if (currentWord.isNotEmpty()) currentWord = currentWord.dropLast(1)
        if (currentWord.isNotEmpty()) requestSuggestions() else updateSuggestions(emptyList())
    }

    // Action the current app asked for on the Enter key (send/go/search/done/next)
    private fun editorAction(): Int {
        val info = currentInputEditorInfo ?: return EditorInfo.IME_ACTION_NONE
        if (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return EditorInfo.IME_ACTION_NONE
        val a = info.imeOptions and EditorInfo.IME_MASK_ACTION
        return if (a == EditorInfo.IME_ACTION_UNSPECIFIED) EditorInfo.IME_ACTION_NONE else a
    }

    private fun returnLabel(action: Int): String = when (action) {
        EditorInfo.IME_ACTION_SEND -> "send"
        EditorInfo.IME_ACTION_GO -> "go"
        EditorInfo.IME_ACTION_SEARCH -> "search"
        EditorInfo.IME_ACTION_DONE -> "done"
        EditorInfo.IME_ACTION_NEXT -> "next"
        else -> "return"
    }

    private var warnedNoAccessibility = false

    private fun sendMessage() {
        val ic = currentInputConnection ?: return
        val action = editorAction()
        currentWord = ""
        updateSuggestions(emptyList())

        // 1) App ne send/go/search maanga hai to wahi chalao
        if (action == EditorInfo.IME_ACTION_SEND ||
            action == EditorInfo.IME_ACTION_GO ||
            action == EditorInfo.IME_ACTION_SEARCH
        ) {
            if (ic.performEditorAction(action)) return
        }

        // 2) App ke apne Send button ko screen par dhundh kar click karo
        if (SendAccessibilityService.clickSend()) return

        if (!SendAccessibilityService.isEnabled() && !warnedNoAccessibility) {
            warnedNoAccessibility = true
            android.widget.Toast.makeText(
                this,
                "Send button ke liye Settings > Accessibility me 'My Keyboard Send' on karo",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }

        // 3) Baaki actions (done/next)
        if (action != EditorInfo.IME_ACTION_NONE && ic.performEditorAction(action)) return

        // 4) Akhir me Enter key
        sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
    }
}
