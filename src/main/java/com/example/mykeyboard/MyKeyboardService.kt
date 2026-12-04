package com.example.mykeyboard
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.view.Gravity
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
    private val KEY_H = 43      // key height (dp)
    private val V_MARGIN = 5    // vertical gap (dp)
    private val H_MARGIN = 3    // horizontal gap (dp)
    private val STRIP_H = 46    // suggestions strip height (dp)
    private val SHOW_PREVIEW = false
    private val C_BG = Color.parseColor("#2A2A2C")
    private val C_LETTER = Color.parseColor("#636366")
    private val C_SPECIAL = Color.parseColor("#424245")
    private val C_DIVIDER = Color.parseColor("#55555A")
    private var shiftState = 0
    private var page = 0
    private lateinit var root: LinearLayout
    private var lettersView: LinearLayout? = null
    private var numbersView: LinearLayout? = null
    private val sugViews = ArrayList<TextView>()
    private val letterKeys = ArrayList<Pair<Char, TextView>>()
    private val returnKeys = ArrayList<TextView>()
    private var shiftKey: TextView? = null
    private var shiftKeyOn = false
    private var returnBlue = false
    private var spellChecker: SpellCheckerSession? = null
    private var currentWord: String = ""
    private var lastSuggestions: List<String> = emptyList()
    private var lastShiftTap = 0L
    private var lastSpaceTime = 0L
    private var preview: PopupWindow? = null
    private var previewTv: TextView? = null
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val suggestRunnable = Runnable {
        if (currentWord.isNotEmpty()) {
            updateSuggestions((listOf(currentWord) + localSuggest(currentWord)).distinct().take(3))
            try { spellChecker?.getSuggestions(TextInfo(currentWord), 5) } catch (e: Exception) {}
        }
    }
    private val dLetter by lazy { keyDrawable(C_LETTER, C_SPECIAL) }
    private val dSpecial by lazy { keyDrawable(C_SPECIAL, C_LETTER) }
    private val dBlue by lazy { keyDrawable(Color.parseColor("#0A84FF"), Color.parseColor("#0063CC")) }
    private val dWhite by lazy { keyDrawable(Color.WHITE, Color.parseColor("#DDDDDD")) }
    private val words by lazy {
        try { assets.open("words.txt").bufferedReader().readText().split(Regex("\\s+")).filter { it.isNotEmpty() } }
        catch (e: Exception) { emptyList<String>() }
    }

    private fun localSuggest(w: String): List<String> {
        val p = w.lowercase()
        val m = words.asSequence().filter { it.startsWith(p) && it != p }.take(3).toList()
        return if (w[0].isUpperCase()) m.map { it.replaceFirstChar { c -> c.uppercase() } } else m
    }

    private fun dr(base: StateListDrawable): Drawable =
        base.constantState?.newDrawable() ?: base
    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()
    override fun onCreateInputView(): View {
        root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(C_BG)
        root.isMotionEventSplittingEnabled = true
        root.setPadding(dp(3), dp(2), dp(3), dp(8))
        try { spellChecker?.close() } catch (e: Exception) {}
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
        sugViews.clear()
        letterKeys.clear()
        returnKeys.clear()
        shiftKey = null
        shiftKeyOn = false
        returnBlue = false
        root.addView(buildStrip())
        val l = buildLetters()
        val n = buildNumbers()
        lettersView = l
        numbersView = n
        root.addView(l)
        root.addView(n)
        updateSuggestions(lastSuggestions)
        showPage()
        refreshShift()
        refreshReturn()
    }
    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        currentWord = ""
        val before = currentInputConnection?.getTextBeforeCursor(2, 0)?.toString() ?: ""
        shiftState =
            if (before.isBlank() || (before.length == 2 && before[1] == ' ' && before[0] in ".!?")) 1 else 0
        val cls = (info?.inputType ?: 0) and InputType.TYPE_MASK_CLASS
        page = if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE) 1 else 0
        if (::root.isInitialized && lettersView != null) {
            showPage()
            refreshShift()
            refreshReturn()
            clearSuggestions()
        }
    }
    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onFinishInputView(finishingInput: Boolean) {
        hidePreview()
        mainHandler.removeCallbacksAndMessages(null)
        super.onFinishInputView(finishingInput)
    }
    override fun onDestroy() {
        hidePreview()
        mainHandler.removeCallbacksAndMessages(null)
        spellChecker?.close()
        super.onDestroy()
    }
    private fun showPage() {
        lettersView?.visibility = if (page == 0) View.VISIBLE else View.GONE
        numbersView?.visibility = if (page == 0) View.GONE else View.VISIBLE
    }
    private fun refreshShift() {
        val up = shiftState != 0
        for ((c, tv) in letterKeys) {
            val want = if (up) c.uppercaseChar().toString() else c.toString()
            if (tv.text.toString() != want) tv.text = want
        }
        val sk = shiftKey ?: return
        val icon = if (shiftState == 2) "⇪" else "⇧"
        if (sk.text.toString() != icon) sk.text = icon
        if (up != shiftKeyOn) {
            shiftKeyOn = up
            sk.background = dr(if (up) dWhite else dSpecial)
            sk.setTextColor(if (up) Color.BLACK else Color.WHITE)
        }
    }
    private fun refreshReturn() {
        val act = editorAction()
        val blue = act != EditorInfo.IME_ACTION_NONE
        for (tv in returnKeys) {
            val isEnter = tv.tag == true
            val label = if (blue) returnLabel(act) else if (isEnter) "↵" else "return"
            if (tv.text.toString() != label) tv.text = label
            if (blue != returnBlue) tv.background = dr(if (blue) dBlue else dSpecial)
        }
        returnBlue = blue
    }
    private fun buildStrip(): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(STRIP_H)
        )
        for (i in 0 until 3) {
            val t = TextView(this)
            t.textSize = 17f
            t.setTextColor(Color.WHITE)
            t.gravity = Gravity.CENTER
            t.setSingleLine(true)
            t.isHapticFeedbackEnabled = false
            t.layoutParams = LinearLayout.LayoutParams(0, dp(STRIP_H), 1f)
            sugViews.add(t)
            row.addView(t)
            if (i < 2) {
                val d = View(this)
                d.setBackgroundColor(C_DIVIDER)
                d.layoutParams = LinearLayout.LayoutParams(dp(1), dp(24))
                row.addView(d)
            }
        }
        return row
    }
    private fun updateSuggestions(list: List<String>) {
        lastSuggestions = list
        val clip = list.isEmpty()
        val names = listOf("Select all", "Copy", "Paste")
        val ids = listOf(android.R.id.selectAll, android.R.id.copy, android.R.id.paste)
        for (i in 0 until sugViews.size) {
            val t = sugViews[i]
            val w = if (clip) names[i] else (list.getOrNull(i) ?: "")
            if (t.text.toString() != w) t.text = w
            t.setTextColor(if (clip) Color.LTGRAY else Color.WHITE)
            if (clip) {
                t.setOnClickListener { currentInputConnection?.performContextMenuAction(ids[i]) }
            } else if (w.isNotEmpty()) {
                t.setOnClickListener { pick(w) }
            } else {
                t.setOnClickListener(null)
            }
            t.isClickable = w.isNotEmpty()
        }
    }

    private fun clearSuggestions() {
        mainHandler.removeCallbacks(suggestRunnable)
        if (lastSuggestions.isNotEmpty()) updateSuggestions(emptyList())
    }
    private fun requestSuggestions() {
        mainHandler.removeCallbacks(suggestRunnable)
        mainHandler.postDelayed(suggestRunnable, 70)
    }
    private fun pick(w: String) {
        val ic = currentInputConnection ?: return
        ic.deleteSurroundingText(currentWord.length, 0)
        ic.commitText("$w ", 1)
        currentWord = ""
        clearSuggestions()
    }
    override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {
        val info = results?.firstOrNull() ?: return
        val list = mutableListOf<String>()
        for (i in 0 until info.suggestionsCount) list.add(info.getSuggestionAt(i))
        val word = currentWord
        val out = (listOf(word) + localSuggest(word) + list).distinct().take(3)
        mainHandler.post {
            if (currentWord.isNotEmpty() && currentWord == word) updateSuggestions(out)
        }
    }
    override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) {}
    private fun buildLetters(): LinearLayout {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
        col.addView(makeRow { r ->
            for (c in rows[0]) r.addView(letterKey(c))
        })
        col.addView(makeRow { r ->
            r.addView(spacer(0.5f))
            for (c in rows[1]) r.addView(letterKey(c))
            r.addView(spacer(0.5f))
        })
        col.addView(makeRow { r ->
            val s = styledKey("⇧", 1.3f, true, 20f)
            s.setOnClickListener {
                val now = SystemClock.uptimeMillis()
                shiftState = when {
                    shiftState == 2 -> 0
                    shiftState == 1 && now - lastShiftTap < 350 -> 2
                    shiftState == 0 -> 1
                    else -> 0
                }
                lastShiftTap = now
                refreshShift()
            }
            shiftKey = s
            r.addView(s)
            r.addView(spacer(0.25f))
            for (c in rows[2]) r.addView(letterKey(c))
            r.addView(spacer(0.25f))
            r.addView(deleteKey(1.3f))
        })
        col.addView(makeRow { r ->
            r.addView(actionKey("123", 1.3f) { page = 1; showPage() })
            r.addView(actionKey("🌐", 1.3f, textSp = 20f) { showKeyboardPicker() })
            val space = styledKey("space", 5f, false, 16f)
            space.setOnClickListener { spaceAction() }
            space.setOnLongClickListener {
                showKeyboardPicker()
                true
            }
            r.addView(space)
            val ret = actionKey("return", 2.4f) { sendMessage() }
            returnKeys.add(ret)
            r.addView(ret)
        })
        return col
    }
    private fun buildNumbers(): LinearLayout {
        val main = LinearLayout(this)
        main.orientation = LinearLayout.HORIZONTAL
        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL
        left.layoutParams = LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 3f
        )
        for (chars in listOf("123", "456", "789")) {
            left.addView(makeRow { r -> for (c in chars) r.addView(charKey(c.toString())) })
        }
        left.addView(makeRow { r ->
            r.addView(actionKey("abc", 1f) { page = 0; showPage() })
            r.addView(charKey("0"))
            r.addView(charKey("."))
        })
        val right = LinearLayout(this)
        right.orientation = LinearLayout.VERTICAL
        right.layoutParams = LinearLayout.LayoutParams(0, dp(4 * (KEY_H + 2 * V_MARGIN)), 1f)
        val tall = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ).apply { setMargins(dp(H_MARGIN), dp(V_MARGIN), dp(H_MARGIN), dp(V_MARGIN)) }
        val del = deleteKey(1f)
        del.layoutParams = tall
        val enter = actionKey("↵", 1f, textSp = 24f) { sendMessage() }
        enter.tag = true
        enter.layoutParams = LinearLayout.LayoutParams(tall)
        returnKeys.add(enter)
        right.addView(del)
        right.addView(enter)
        main.addView(left)
        main.addView(right)
        return main
    }
    private fun showKeyboardPicker() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showInputMethodPicker()
    }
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
        t.isHapticFeedbackEnabled = false   // vibration off
        t.background = dr(if (special) dSpecial else dLetter)
        t.layoutParams = LinearLayout.LayoutParams(0, dp(KEY_H), weight)
            .apply { setMargins(dp(H_MARGIN), dp(V_MARGIN), dp(H_MARGIN), dp(V_MARGIN)) }
        return t
    }
    private fun actionKey(
        label: String, weight: Float, special: Boolean = true,
        textSp: Float = 16f, action: () -> Unit
    ): TextView {
        val t = styledKey(label, weight, special, textSp)
        t.setOnClickListener { action() }
        return t
    }
    private fun charKey(label: String, weight: Float = 1f, onTyped: () -> Unit = {}): TextView {
        val t = styledKey(label, weight, false, 24f)
        t.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    val txt = (v as TextView).text.toString()
                    if (SHOW_PREVIEW) {
                        showPreview(v, txt)
                    } else {
                        type(txt)
                        onTyped()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    if (SHOW_PREVIEW) {
                        hidePreview()
                        type((v as TextView).text.toString())
                        onTyped()
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    if (SHOW_PREVIEW) hidePreview()
                }
            }
            true
        }
        return t
    }
    private fun letterKey(c: Char): TextView {
        val t = charKey(c.toString()) {
            if (shiftState == 1) {
                shiftState = 0
                refreshShift()
            }
        }
        letterKeys.add(c to t)
        return t
    }
    private fun showPreview(anchor: View, text: String) {
        val tv = previewTv ?: TextView(this).also {
            it.textSize = 32f
            it.setTextColor(Color.WHITE)
            it.gravity = Gravity.CENTER
            it.background = roundRect(C_LETTER, 8)
            previewTv = it
        }
        tv.text = text
        val w = anchor.width + dp(18)
        val h = anchor.height + dp(34)
        val p = preview ?: PopupWindow(tv, w, h).also {
            it.isClippingEnabled = false
            it.isTouchable = false
            preview = it
        }
        try {
            if (p.isShowing) p.dismiss()
            p.width = w
            p.height = h
            p.showAsDropDown(anchor, -dp(9), -(anchor.height + h) + dp(2))
        } catch (e: Exception) {
        }
    }
    private fun hidePreview() {
        try {
            if (preview?.isShowing == true) preview?.dismiss()
        } catch (e: Exception) {
        }
    }
    private fun type(s: String) {
        currentInputConnection?.commitText(s, 1)
        if (s.length == 1 && (s[0].isLetter() || s[0] == '\'')) {
            currentWord += s
            requestSuggestions()
        } else {
            currentWord = ""
            clearSuggestions()
        }
    }
    private fun spaceAction() {
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        val before = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
        if (now - lastSpaceTime < 400 && before.length == 2 && before[1] == ' ' && before[0].isLetterOrDigit()) {
            ic.deleteSurroundingText(1, 0)
            ic.commitText(". ", 1)
            currentWord = ""
            clearSuggestions()
        } else {
            type(" ")
        }
        lastSpaceTime = now
        if (shiftState == 0) {
            val b2 = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
            if (b2.length == 2 && b2[1] == ' ' && b2[0] in ".!?") {
                shiftState = 1
                refreshShift()
            }
        }
    }
    private fun deleteKey(weight: Float): TextView {
        val t = styledKey("⌫", weight, true, 20f)
        var delay = 300L
        var count = 0
        val repeat = object : Runnable {
            override fun run() {
                if (!t.isPressed) return
                count++
                val n = if (count > 14) 3 else if (count > 6) 2 else 1
                deleteChars(n)
                delay = if (delay > 30L) delay - 60L else 30L
                mainHandler.postDelayed(this, delay)
            }
        }
        t.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    delay = 300L
                    count = 0
                    deleteChars(1)
                    mainHandler.postDelayed(repeat, delay)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    mainHandler.removeCallbacks(repeat)
                }
            }
            true
        }
        return t
    }
    private fun deleteChars(n: Int) {
        val ic = currentInputConnection ?: return
        val sel = ic.getSelectedText(0)
        if (!sel.isNullOrEmpty()) ic.commitText("", 1) else ic.deleteSurroundingText(n, 0)
        if (currentWord.isNotEmpty()) {
            currentWord = currentWord.dropLast(n)
            if (currentWord.isEmpty()) clearSuggestions() else requestSuggestions()
        }
        val before = ic.getTextBeforeCursor(1, 0)?.toString() ?: ""
        if (before.isEmpty() && shiftState == 0) {
            shiftState = 1
            refreshShift()
        }
    }
    private fun editorAction(): Int {
        val info = currentInputEditorInfo ?: return EditorInfo.IME_ACTION_NONE
        if (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) {
            return EditorInfo.IME_ACTION_NONE
        }
        val a = info.imeOptions and EditorInfo.IME_MASK_ACTION
        return if (a == EditorInfo.IME_ACTION_UNSPECIFIED) EditorInfo.IME_ACTION_NONE else a
    }
    private fun returnLabel(act: Int): String = when (act) {
        EditorInfo.IME_ACTION_GO -> "go"
        EditorInfo.IME_ACTION_SEARCH -> "search"
        EditorInfo.IME_ACTION_SEND -> "send"
        EditorInfo.IME_ACTION_NEXT -> "next"
        EditorInfo.IME_ACTION_DONE -> "done"
        else -> "return"
    }
    private fun sendMessage() {
        val ic = currentInputConnection ?: return
        val act = editorAction()
        if (act != EditorInfo.IME_ACTION_NONE) {
            ic.performEditorAction(act)
        } else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
        currentWord = ""
        clearSuggestions()
    }
}
