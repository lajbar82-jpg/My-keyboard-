package com.example.mykeyboard
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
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
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.SpellCheckerSession
import android.view.textservice.SpellCheckerSession.SpellCheckerSessionListener
import android.view.textservice.SuggestionsInfo
import android.view.textservice.TextInfo
import android.view.textservice.TextServicesManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale
class MyKeyboardService : InputMethodService(), SpellCheckerSessionListener {
    private var KEY_H = 52      // key height (dp), settings se badalta hai
    private val V_MARGIN = 3    // vertical gap (dp)
    private val H_MARGIN = 1    // horizontal gap (dp)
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
    private var emojiView: LinearLayout? = null
    private var settingsView: LinearLayout? = null
    private val emojiList = listOf(
        "😀","😃","😄","😁","😆","😅","😂","🤣",
        "🙂","🙃","😉","😊","😇","🥰","😍","🤩",
        "😘","😗","😚","😙","😋","😛","😜","🤪",
        "😝","🤑","🤗","🤭","🤫","🤔","🤐","🤨",
        "😐","😑","😶","😏","😒","🙄","😬","😮‍💨",
        "😌","😔","😪","🤤","😴","😷","🤒","🤕",
        "🤢","🤮","🤧","🥵","🥶","🥴","😵","🤯",
        "🤠","🥳","😎","🤓","🧐","😕","😟","🙁",
        "😮","😯","😲","😳","🥺","😦","😧","😨",
        "😰","😥","😢","😭","😱","😖","😣","😞",
        "😓","😩","😫","🥱","😤","😡","😠","🤬",
        "😈","👿","💀","☠️","💩","🤡","👻","👽",
        "👍","👎","👌","✌️","🤞","🤟","🤘","🤙",
        "👈","👉","👆","👇","☝️","✋","🤚","🖐️",
        "👋","🤝","🙏","💪","👏","🙌","🤲","✍️",
        "❤️","🧡","💛","💚","💙","💜","🖤","🤍",
        "💔","❣️","💕","💞","💓","💗","💖","💘",
        "💝","💯","💢","💥","💫","💦","💨","🔥",
        "⭐","🌟","✨","⚡","🌈","☀️","🌙","☁️",
        "🎉","🎊","🎁","🎂","🏆","⚽","🏏","🎮",
        "🍕","🍔","🍟","🌭","🍿","🍩","🍪","🍫",
        "☕","🍵","🥤","🍎","🍌","🍉","🍇","🍓",
        "🚗","🚕","🏍️","✈️","🚀","🏠","📱","💻",
        "📷","🎧","🎵","💰","🔒","🔑","✅","❌"
    )
    private val sugViews = ArrayList<TextView>()
    private val letterKeys = ArrayList<Pair<Char, TextView>>()
    private var shiftKey: TextView? = null
    private var shiftKeyOn = false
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
        if (w.isEmpty()) return emptyList()
        val p = w.lowercase()
        val m = words.asSequence().filter { it.startsWith(p) && it != p }.take(3).toList()
        return if (w[0].isUpperCase()) m.map { it.replaceFirstChar { c -> c.uppercase() } } else m
    }

    private fun dr(base: Drawable): Drawable =
        base.constantState?.newDrawable() ?: base
    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()
    override fun onCreateInputView(): View {
        KEY_H = getSharedPreferences("kb", Context.MODE_PRIVATE).getInt("key_h", 52)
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
        Thread { words.size }.start()
        build()
        return root
    }
    private fun build() {
        hidePreview()
        root.removeAllViews()
        sugViews.clear()
        letterKeys.clear()
        shiftKey = null
        shiftKeyOn = false
        root.addView(buildStrip())
        val l = buildLetters()
        val n = buildNumbers()
        val e = buildEmoji()
        lettersView = l
        numbersView = n
        emojiView = e
        val s = buildSettings()
        settingsView = s
        root.addView(l)
        root.addView(n)
        root.addView(e)
        root.addView(s)
        updateSuggestions(lastSuggestions)
        showPage()
        refreshShift()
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
        numbersView?.visibility = if (page == 1) View.VISIBLE else View.GONE
        emojiView?.visibility = if (page == 2) View.VISIBLE else View.GONE
        settingsView?.visibility = if (page == 3) View.VISIBLE else View.GONE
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
            t.setOnClickListener { val w = t.text.toString(); if (w.isNotEmpty()) pick(w) }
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
        val gear = TextView(this)
        gear.text = "⚙"
        gear.textSize = 20f
        gear.setTextColor(Color.WHITE)
        gear.gravity = Gravity.CENTER
        gear.isHapticFeedbackEnabled = false
        gear.layoutParams = LinearLayout.LayoutParams(dp(48), dp(STRIP_H))
        gear.setOnClickListener { page = 3; showPage() }
        row.addView(gear)
        return row
    }
    private fun updateSuggestions(list: List<String>) {
        lastSuggestions = list
        for (i in 0 until sugViews.size) {
            val w = list.getOrNull(i) ?: ""
            val t = sugViews[i]
            if (t.text.toString() != w) t.text = w
        }
    }

    private fun clearSuggestions() {
        mainHandler.removeCallbacks(suggestRunnable)
        if (lastSuggestions.isNotEmpty()) updateSuggestions(emptyList())
    }
    private fun requestSuggestions() {
        updateSuggestions((listOf(currentWord) + localSuggest(currentWord)).distinct().take(3))
        mainHandler.removeCallbacks(suggestRunnable)
        mainHandler.post(suggestRunnable)   // delay hata diya (pehle 120ms tha)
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
            r.addView(actionKey("😊", 1.1f, textSp = 20f) { page = 2; showPage() })
            val space = styledKey("space", 4f, false, 16f)
            space.setOnClickListener { spaceAction() }
            space.setOnLongClickListener {
                showKeyboardPicker()
                true
            }
            r.addView(space)
            val ret = actionKey("send", 2.4f) { sendMessage() }
            ret.background = dr(dBlue)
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
        )
        val del = deleteKey(1f)
        del.layoutParams = tall
        val enter = actionKey("send", 1f) { sendMessage() }
        enter.background = dr(dBlue)
        enter.layoutParams = LinearLayout.LayoutParams(tall)
        right.addView(del)
        right.addView(enter)
        main.addView(left)
        main.addView(right)
        return main
    }
    private fun changeHeight(newH: Int) {
        KEY_H = newH.coerceIn(30, 80)
        getSharedPreferences("kb", Context.MODE_PRIVATE).edit().putInt("key_h", KEY_H).apply()
        build()
    }
    private fun buildSettings(): LinearLayout {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        val rowH = dp(KEY_H + 2 * V_MARGIN)
        val prefs = getSharedPreferences("kb", Context.MODE_PRIVATE)
        val title = TextView(this)
        title.text = "Keyboard height"
        title.textSize = 18f
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER
        title.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, rowH)
        col.addView(title)
        col.addView(makeRow { r ->
            r.addView(actionKey("▼", 1f, textSp = 22f) { changeHeight(KEY_H - 2) })
            val value = TextView(this)
            value.text = "$KEY_H"
            value.textSize = 22f
            value.setTextColor(Color.WHITE)
            value.gravity = Gravity.CENTER
            value.layoutParams = LinearLayout.LayoutParams(0, rowH, 1f)
            r.addView(value)
            r.addView(actionKey("▲", 1f, textSp = 22f) { changeHeight(KEY_H + 2) })
        })

        // ---- Send button tap position (Yalla Ludo wagera ke liye) ----
        fun posRow(label: String, key: String): LinearLayout = makeRow { r ->
            val v = TextView(this)
            v.text = "$label: ${prefs.getInt(key, 0)}"
            v.textSize = 18f
            v.setTextColor(Color.WHITE)
            v.gravity = Gravity.CENTER
            v.layoutParams = LinearLayout.LayoutParams(0, rowH, 2f)
            r.addView(actionKey("-", 1f) {
                prefs.edit().putInt(key, (prefs.getInt(key, 0) - 10).coerceAtLeast(0)).apply()
                v.text = "$label: ${prefs.getInt(key, 0)}"
            })
            r.addView(v)
            r.addView(actionKey("+", 1f) {
                prefs.edit().putInt(key, prefs.getInt(key, 0) + 10).apply()
                v.text = "$label: ${prefs.getInt(key, 0)}"
            })
        }
        col.addView(posRow("Send X", "send_x"))
        col.addView(posRow("Send Y", "send_y"))
        col.addView(makeRow { r ->
            r.addView(actionKey("Test tap", 1f) {
                SendAccessibilityService.instance?.tapAt(
                    prefs.getInt("send_x", 0).toFloat(),
                    prefs.getInt("send_y", 0).toFloat()
                )
            })
        })

        col.addView(makeRow { r ->
            r.addView(actionKey("Reset", 1f) { changeHeight(52) })
            val done = actionKey("Done", 1f) { page = 0; showPage() }
            done.background = dr(dBlue)
            r.addView(done)
        })
        return col
    }
    private fun buildEmoji(): LinearLayout {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        val scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        scroll.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(3 * (KEY_H + 2 * V_MARGIN))
        )
        val grid = LinearLayout(this)
        grid.orientation = LinearLayout.VERTICAL
        for (chunk in emojiList.chunked(8)) {
            grid.addView(makeRow { r ->
                for (e in chunk) r.addView(emojiKey(e))
                repeat(8 - chunk.size) { r.addView(spacer(1f)) }
            })
        }
        scroll.addView(grid)
        col.addView(scroll)
        col.addView(makeRow { r ->
            r.addView(actionKey("abc", 1.5f) { page = 0; showPage() })
            val space = styledKey("space", 5f, false, 16f)
            space.setOnClickListener { spaceAction() }
            r.addView(space)
            r.addView(deleteKey(1.5f))
        })
        return col
    }
    private fun emojiKey(e: String): TextView {
        val t = TextView(this)
        t.text = e
        t.textSize = 26f
        t.gravity = Gravity.CENTER
        t.isHapticFeedbackEnabled = false
        t.layoutParams = LinearLayout.LayoutParams(0, dp(KEY_H + 2 * V_MARGIN), 1f)
        t.setOnClickListener { type(e) }
        return t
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
        v.layoutParams = LinearLayout.LayoutParams(0, dp(KEY_H + 2 * V_MARGIN), w)
        return v
    }
    private fun roundRect(color: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
        }
    private fun keyDrawable(normal: Int, pressed: Int): Drawable {
        fun layer(c: Int): LayerDrawable {
            val ld = LayerDrawable(arrayOf(roundRect(Color.parseColor("#1A000000"), 5), roundRect(c, 5)))
            ld.setLayerInset(1, 0, 0, 0, dp(1))
            return ld
        }
        val sl = StateListDrawable()
        sl.addState(intArrayOf(android.R.attr.state_pressed), layer(pressed))
        sl.addState(intArrayOf(), layer(normal))
        return InsetDrawable(sl, dp(H_MARGIN), dp(V_MARGIN), dp(H_MARGIN), dp(V_MARGIN))
    }
    private fun styledKey(label: String, weight: Float, special: Boolean, textSp: Float): TextView {
        val t = TextView(this)
        t.text = label
        t.textSize = textSp
        t.setTextColor(Color.WHITE)
        t.gravity = Gravity.CENTER
        t.isHapticFeedbackEnabled = false   // vibration off
        t.background = dr(if (special) dSpecial else dLetter)
        t.layoutParams = LinearLayout.LayoutParams(0, dp(KEY_H + 2 * V_MARGIN), weight)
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
        val t = styledKey(label, weight, false, 30f)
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
        var delay = 100L   // pehle 300ms tha
        var count = 0
        val repeat = object : Runnable {
            override fun run() {
                if (!t.isPressed) return
                count++
                val n = if (count > 8) 3 else if (count > 3) 2 else 1
                deleteChars(n)
                delay = if (delay > 10L) delay - 30L else 10L
                mainHandler.postDelayed(this, delay)
            }
        }
        t.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    delay = 100L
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
    private fun pressEnter(ic: InputConnection) {
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
    }

    // 1) Accessibility se app ka "Send" button dabata hai (normal chat apps)
    // 2) Na mile to saved X/Y par tap gesture (Yalla Ludo jaise games)
    // 3) Warna app ka apna action / SEND action / Enter
    private fun sendMessage() {
        val ic = currentInputConnection ?: return
        val prefs = getSharedPreferences("kb", Context.MODE_PRIVATE)
        val sx = prefs.getInt("send_x", -1)
        val sy = prefs.getInt("send_y", -1)
        val svc = SendAccessibilityService.instance

        var done = svc?.clickSend() == true
        if (!done && svc != null && sx > 0 && sy > 0) {
            done = svc.tapAt(sx.toFloat(), sy.toFloat())
        }
        if (!done) {
            val act = editorAction()
            val multi = ((currentInputEditorInfo?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
            if (act != EditorInfo.IME_ACTION_NONE) {
                ic.performEditorAction(act)
            } else if (multi) {
                ic.performEditorAction(EditorInfo.IME_ACTION_SEND)
            } else {
                pressEnter(ic)
            }
        }
        currentWord = ""
        clearSuggestions()
        shiftState = 1
        refreshShift()
    }
}
