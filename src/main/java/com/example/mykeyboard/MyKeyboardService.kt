package com.example.mykeyboard
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.InputType
import android.text.TextUtils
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
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.util.Locale
import kotlin.math.abs

class KbTheme(
    val name: String,
    val bg: String,
    val letter: String,
    val special: String,
    val divider: String,
    val text: String,
    val accent: String,
    val accentPressed: String
)

private val THEMES = listOf(
    KbTheme("Dark",     "2A2A2C", "636366", "424245", "55555A", "FFFFFF", "0A84FF", "0063CC"),
    KbTheme("Light",    "D1D3D9", "FFFFFF", "AEB3BE", "B0B3B8", "000000", "0A84FF", "0063CC"),
    KbTheme("AMOLED",   "000000", "2C2C2E", "1C1C1E", "333333", "FFFFFF", "30D158", "248A3D"),
    KbTheme("Ocean",    "0D1B2A", "1B3A5C", "14283F", "2A4A6B", "E0F1FF", "00B4D8", "0090AD"),
    KbTheme("Purple",   "1E1033", "4A2C7A", "33205A", "5B3C8C", "FFFFFF", "C77DFF", "9D4EDD"),
    KbTheme("Forest",   "14231A", "2F5D3F", "1F3A2A", "3C6B4B", "EAFBEA", "52B788", "40916C"),
    KbTheme("Rose",     "3A1C2B", "7A3B5A", "5A2A43", "8C4A6B", "FFFFFF", "FF4D8D", "D63A75"),
    KbTheme("Sunset",   "2B1810", "6B3A22", "4A2616", "7D4A30", "FFF1E6", "FF9F1C", "D98200")
)

// Long-press par ye character type hota hai
private val ALT_CHARS: Map<Char, String> = mapOf(
    'q' to "1", 'w' to "2", 'e' to "3", 'r' to "4", 't' to "5",
    'y' to "6", 'u' to "7", 'i' to "8", 'o' to "9", 'p' to "0",
    'a' to "@", 's' to "#", 'd' to "$", 'f' to "%", 'g' to "&",
    'h' to "-", 'j' to "+", 'k' to "(", 'l' to ")",
    'z' to "*", 'x' to "\"", 'c' to "'", 'v' to ":", 'b' to ";",
    'n' to "!", 'm' to "?"
)

// Roman Hindi ke aam words (aap assets/hindi_words.txt me aur bhi daal sakte hain)
private val HINDI_WORDS = """
main mein hum tum aap tumhara tumhare tumhari mera meri mere hamara hamare hamari aapka aapki aapke
uska uski uske unka unki unke yeh ye woh wo kya kyun kyon kaise kaisa kaisi kahan kab kaun kitna kitni kitne
kaha kaunsa kisi kuch koi sab sabhi sabko bahut bohot zyada kam thoda thodi abhi aaj kal parso phir fir
lekin par magar aur ya toh to bhi hi nahi nahin mat haan han ji accha achha acha theek thik sahi galat
bilkul zaroor jaldi dheere seedha chalo chalna chalega chalta chalti aana aao aaya aayi aaye jana jao
gaya gayi gaye jaa raha rahi rahe rahega rahenge karna karo kiya kiye ki ka ke ko se me par pe tak liye
lie saath sath bina baad pehle pahle andar bahar upar neeche yahan yaha wahan waha idhar udhar kidhar
bhai behen bhaiya didi dost yaar yaaar dada dadi nana nani mummy papa maa beta beti ghar kaam paisa paise
rupaye khana pani chai doodh roti sabzi chawal dal naam din raat subah shaam dopahar samay waqt baje
minute ghanta ghante hafta mahina saal bolna bolo bola boli bolte bata batao bataya batana suno suna sunna
dekho dekha dekhna dekh dekhte samajh samjha samjhe samajhna samajhta likho likha likhna padho padha padhna
sochna socho socha lagta lagti lagega lagi laga mil milo mila mili milna milte milenge chahiye chahta chahti
chahte pasand pyaar pyar mohabbat dil dimaag dukh khushi gussa gusse maaf maafi shukriya dhanyavaad
namaste namaskar salaam alvida khuda bhagwan mast badhiya zabardast kamaal sundar khubsurat bura buri bade
bada badi chota chhota chhoti naya nayi naye purana purani purane kaafi kafi sirf bas zara zaroorat mushkil
aasan asaan masla baat baatein batein kahani sach jhooth jhoot sachchi pata malum maloom yaad bhool bhoola
bhoolna intezaar intzaar ruko ruk rukna rukiye aaiye aaiyega jaiye jaiyega kijiye kijiyega dijiye dijiyega
lijiye boliye boliyega bataiye bataiyega dekhiye suniye suniyega hoga hogi honge hota hoti hote hua hui hue
hai hain hoon ho tha thi the hun sakta sakti sakte kyunki isliye kyuki jab tab jahan jaise waise aise vaise
isse usse inse unse mujhe mujhko tujhe tumhe tumhein humein hamein unhe unhein usko isko inko unko apna apni
apne aapas khud ek do teen char paanch chhe saat aath nau das sau hazaar lakh crore pehla doosra teesra
pehli doosri
"""

class MyKeyboardService : InputMethodService(), SpellCheckerSessionListener {
    private var KEY_H = 52      // key height (dp)
    private val V_MARGIN = 3    // vertical gap (dp)
    private val H_MARGIN = 1    // horizontal gap (dp)
    private val STRIP_H = 46    // suggestions strip height (dp)
    private val SHOW_PREVIEW = false

    // ---- Theme colors ----
    private var curTheme = 0
    private var C_BG = Color.parseColor("#2A2A2C")
    private var C_LETTER = Color.parseColor("#636366")
    private var C_SPECIAL = Color.parseColor("#424245")
    private var C_DIVIDER = Color.parseColor("#55555A")
    private var C_TEXT = Color.WHITE
    private lateinit var dLetter: Drawable
    private lateinit var dSpecial: Drawable
    private lateinit var dBlue: Drawable
    private lateinit var dShiftOn: Drawable

    // ---- Global settings ----
    private var cornerDp = 5
    private var hapticMs = 0          // 0 = band
    private var soundVol = 0          // 0 = band, 1..10
    private var oneHand = 0           // 0 = off, 1 = left, 2 = right
    private var hindiOn = true
    private var predictOn = true
    private var qSend = true          // quick message tap par send
    private var customHue = 200

    private var shiftState = 0
    private var page = 0              // 0 letters, 1 numbers, 2 emoji, 3 settings, 4 quick
    private lateinit var root: LinearLayout
    private var lettersView: LinearLayout? = null
    private var numbersView: LinearLayout? = null
    private var emojiView: LinearLayout? = null
    private var settingsView: LinearLayout? = null
    private var quickView: LinearLayout? = null
    private var quickList: LinearLayout? = null
    private var settingsScroll: ScrollView? = null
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
    private var lastWord: String = ""
    private var lastSuggestions: List<String> = emptyList()
    private var lastShiftTap = 0L
    private var lastSpaceTime = 0L
    private var preview: PopupWindow? = null
    private var previewTv: TextView? = null
    private var isPasswordField = false
    private var sendEpoch = 0
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    // Shortcuts, quick messages, clipboard, next-word
    private val shortcuts = HashMap<String, String>()
    private val quickMsgs = ArrayList<String>()
    private val clipHistory = ArrayList<String>()
    private val nextWords = HashMap<String, HashMap<String, Int>>()
    private var learnCount = 0
    private var clipManager: ClipboardManager? = null
    private var clipListener: ClipboardManager.OnPrimaryClipChangedListener? = null
    private var vibrator: Vibrator? = null
    private var audio: AudioManager? = null

    private fun sp() = getSharedPreferences("kb", Context.MODE_PRIVATE)

    // Settings refresh callbacks (har app ke liye alag save hota hai)
    private val posRefresh = ArrayList<() -> Unit>()
    private fun pkgKey(base: String): String =
        base + "_" + (currentInputEditorInfo?.packageName ?: "")

    // ---- Is app ki settings memory me ----
    private var cAuto = false
    private var cLetterN = 0       // itne alphabets type hote hi auto send (0 = band)
    private var cDigitN = 0        // itne digits type hote hi auto send (0 = band)
    private var cLetterMs = 0      // alphabets count ke baad kitne ms ruk kar send (0 = turant)
    private var cDigitMs = 0       // digits count ke baad kitne ms ruk kar send (0 = turant)
    private var letterCount = 0
    private var digitCount = 0
    private fun loadAppPrefs() {
        val p = sp()
        cLetterN = p.getInt(pkgKey("cnt_letters"), 0).coerceIn(0, 8)
        cDigitN = p.getInt(pkgKey("cnt_digits"), 0).coerceIn(0, 8)
        cLetterMs = p.getInt(pkgKey("cnt_letters_ms"), 0).coerceIn(0, 500)
        cDigitMs = p.getInt(pkgKey("cnt_digits_ms"), 0).coerceIn(0, 500)
        cAuto = p.getBoolean(pkgKey("auto_send"), false)
    }

    // ---- Auto send (ungli hatane ke baad X ms me khud send) ----
    private var autoSendMs = 200          // 0 se 300 ms
    private var pendingText = false
    private fun autoSendOn(): Boolean = cAuto
    private val autoSendRunnable = Runnable {
        if (pendingText && autoSendOn()) sendMessage()
    }
    private val countSendRunnable = Runnable { sendMessage() }
    private fun cancelAutoSend() {
        mainHandler.removeCallbacks(autoSendRunnable)
        mainHandler.removeCallbacks(countSendRunnable)
    }
    private fun scheduleAutoSend() {
        mainHandler.removeCallbacks(autoSendRunnable)
        if (pendingText && autoSendOn()) {
            mainHandler.postDelayed(autoSendRunnable, autoSendMs.toLong())
        }
    }

    private val suggestRunnable = Runnable {
        if (currentWord.isNotEmpty()) {
            try { spellChecker?.getSuggestions(TextInfo(currentWord), 5) } catch (e: Exception) {}
        }
    }

    // ---- Dictionary: English (assets/words.txt) + Roman Hindi ----
    @Volatile private var wordArr: Array<String> = emptyArray()
    @Volatile private var hindiArr: Array<String> = emptyArray()
    @Volatile private var loadingWords = false
    @Volatile private var lastLocalWord = ""
    @Volatile private var lastLocal: List<String> = emptyList()
    private val bg = java.util.concurrent.Executors.newSingleThreadExecutor()

    private fun readWordFile(name: String): List<String> {
        val list = ArrayList<String>()
        try {
            assets.open(name).bufferedReader().useLines { seq ->
                for (line in seq) {
                    val w = line.trim().lowercase()
                    if (w.length >= 2 && w.all { it in 'a'..'z' || it == '\'' }) list.add(w)
                }
            }
        } catch (e: Exception) {
        }
        return list
    }

    private fun sortedUnique(list: List<String>): Array<String> {
        val s = ArrayList<String>(list)
        s.sort()
        val out = ArrayList<String>(s.size)
        var prev = ""
        for (w in s) { if (w != prev) { out.add(w); prev = w } }
        return out.toTypedArray()
    }

    private fun loadWords() {
        if ((wordArr.isNotEmpty() && hindiArr.isNotEmpty()) || loadingWords) return
        loadingWords = true
        Thread {
            try {
                val h = ArrayList<String>()
                for (raw in HINDI_WORDS.split(Regex("\\s+"))) {
                    val x = raw.trim().lowercase()
                    if (x.length >= 2 && x.all { it in 'a'..'z' || it == '\'' }) h.add(x)
                }
                h.addAll(readWordFile("hindi_words.txt"))
                hindiArr = sortedUnique(h)
                wordArr = sortedUnique(readWordFile("words.txt"))
            } catch (e: Exception) {
            }
            loadingWords = false
        }.start()
    }

    private fun prefixMatches(arr: Array<String>, p: String): List<String> {
        if (arr.isEmpty()) return emptyList()
        var lo = 0
        var hi = arr.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (arr[mid] < p) lo = mid + 1 else hi = mid
        }
        val best = ArrayList<String>(4)
        var i = lo
        while (i < arr.size && arr[i].startsWith(p)) {
            val s = arr[i]
            if (s != p && (best.size < 3 || s.length < best.last().length)) {
                var j = best.size
                while (j > 0 && best[j - 1].length > s.length) j--
                best.add(j, s)
                if (best.size > 3) best.removeAt(3)
            }
            i++
        }
        return best
    }

    private fun localSuggest(w: String): List<String> {
        if (w.isEmpty()) return emptyList()
        val p = w.lowercase()
        val a = prefixMatches(wordArr, p)
        val h = if (hindiOn) prefixMatches(hindiArr, p) else emptyList()
        // English aur Hindi ko baari baari mila kar dikhate hain
        val mixed = ArrayList<String>()
        var i = 0
        while (i < 3) {
            if (i < a.size) mixed.add(a[i])
            if (i < h.size) mixed.add(h[i])
            i++
        }
        val best = mixed.distinct().take(3)
        return if (w[0].isUpperCase()) best.map { it.replaceFirstChar { c -> c.uppercase() } } else best
    }

    private fun dr(base: Drawable): Drawable =
        base.constantState?.newDrawable() ?: base
    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()
    private fun hexColor(hex: String): Int = Color.parseColor("#$hex")
    private fun toast(m: String) {
        Toast.makeText(this, m, Toast.LENGTH_SHORT).show()
    }

    // ---- Themes (8 fixed + 1 custom) ----
    private fun hsvHex(h: Float, s: Float, v: Float): String {
        val c = Color.HSVToColor(floatArrayOf(h, s, v))
        return String.format("%06X", c and 0xFFFFFF)
    }
    private fun customTheme(h: Int): KbTheme {
        val hh = h.coerceIn(0, 359).toFloat()
        return KbTheme(
            "Custom",
            hsvHex(hh, 0.55f, 0.14f), hsvHex(hh, 0.45f, 0.40f), hsvHex(hh, 0.50f, 0.26f),
            hsvHex(hh, 0.40f, 0.50f), "FFFFFF", hsvHex(hh, 0.70f, 1.0f), hsvHex(hh, 0.80f, 0.80f)
        )
    }
    private fun allThemes(): List<KbTheme> = THEMES + customTheme(customHue)
    private fun accentColor(): Int = hexColor(allThemes()[curTheme].accent)

    private fun applyTheme(idx: Int) {
        curTheme = idx.coerceIn(0, THEMES.size)
        val t = allThemes()[curTheme]
        C_BG = hexColor(t.bg)
        C_LETTER = hexColor(t.letter)
        C_SPECIAL = hexColor(t.special)
        C_DIVIDER = hexColor(t.divider)
        C_TEXT = hexColor(t.text)
        dLetter = keyDrawable(C_LETTER, C_SPECIAL)
        dSpecial = keyDrawable(C_SPECIAL, C_LETTER)
        dBlue = keyDrawable(hexColor(t.accent), hexColor(t.accentPressed))
        dShiftOn = keyDrawable(hexColor(t.accent), hexColor(t.accentPressed))
    }

    // ---- Height (portrait / landscape alag) ----
    private fun isLandscape(): Boolean =
        resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    private fun heightKey(): String = if (isLandscape()) "key_h_land" else "key_h"
    private fun loadHeight() {
        KEY_H = sp().getInt(heightKey(), if (isLandscape()) 40 else 52).coerceIn(30, 80)
    }

    private fun loadGlobalPrefs() {
        val p = sp()
        loadHeight()
        autoSendMs = p.getInt("auto_send_ms", 200).coerceIn(0, 300)
        cornerDp = p.getInt("corner", 5).coerceIn(0, 16)
        hapticMs = p.getInt("haptic_ms", 0).coerceIn(0, 50)
        soundVol = p.getInt("sound_vol", 0).coerceIn(0, 10)
        oneHand = p.getInt("one_hand", 0).coerceIn(0, 2)
        hindiOn = p.getBoolean("hindi_on", true)
        predictOn = p.getBoolean("predict_on", true)
        qSend = p.getBoolean("q_send", true)
        customHue = p.getInt("custom_hue", 200).coerceIn(0, 359)
        loadShortcuts()
        loadQuick()
        loadBigrams()
    }

    private fun applyRootPadding() {
        if (!::root.isInitialized) return
        val extra = if (oneHand == 0) 0 else (resources.displayMetrics.widthPixels * 0.22f).toInt()
        val left = dp(3) + (if (oneHand == 2) extra else 0)
        val right = dp(3) + (if (oneHand == 1) extra else 0)
        root.setPadding(left, dp(2), right, dp(8))
    }

    // ---- Vibration + sound ----
    @Suppress("DEPRECATION")
    private fun feedback() {
        if (hapticMs > 0) {
            try {
                var v = vibrator
                if (v == null) {
                    v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    vibrator = v
                }
                if (v != null) {
                    if (Build.VERSION.SDK_INT >= 26) {
                        v.vibrate(VibrationEffect.createOneShot(hapticMs.toLong(), VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        v.vibrate(hapticMs.toLong())
                    }
                }
            } catch (e: Exception) {
            }
        }
        if (soundVol > 0) {
            try {
                var a = audio
                if (a == null) {
                    a = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    audio = a
                }
                a?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, soundVol / 10f)
            } catch (e: Exception) {
            }
        }
    }

    // ---- Shortcuts / quick messages / bigrams (save-load) ----
    private fun loadShortcuts() {
        shortcuts.clear()
        val s = sp().getString("shortcuts", "") ?: ""
        for (line in s.split('\n')) {
            val parts = line.split('\t')
            if (parts.size == 2 && parts[0].isNotEmpty() && parts[1].isNotEmpty()) shortcuts[parts[0]] = parts[1]
        }
    }
    private fun persistShortcuts() {
        val sb = StringBuilder()
        for ((k, v) in shortcuts) sb.append(k).append('\t').append(v).append('\n')
        sp().edit().putString("shortcuts", sb.toString()).apply()
    }
    private fun loadQuick() {
        quickMsgs.clear()
        val s = sp().getString("quick_msgs", "") ?: ""
        for (line in s.split('\n')) if (line.isNotBlank()) quickMsgs.add(line)
    }
    private fun persistQuick() {
        sp().edit().putString("quick_msgs", quickMsgs.joinToString("\n")).apply()
    }
    private fun loadBigrams() {
        if (nextWords.isNotEmpty()) return
        val s = sp().getString("bigrams", "") ?: ""
        for (line in s.split('\n')) {
            val parts = line.split('\t')
            if (parts.size == 3) {
                val c = parts[2].toIntOrNull() ?: continue
                val m = nextWords.getOrPut(parts[0]) { HashMap() }
                m[parts[1]] = c
            }
        }
    }
    private fun saveBigrams() {
        try {
            val sb = StringBuilder()
            for ((k, m) in nextWords) {
                for ((n, c) in m) sb.append(k).append('\t').append(n).append('\t').append(c).append('\n')
            }
            sp().edit().putString("bigrams", sb.toString()).apply()
        } catch (e: Exception) {
        }
    }
    private fun learn(prev: String, next: String) {
        if (prev.isEmpty() || next.isEmpty()) return
        val m = nextWords.getOrPut(prev) { HashMap() }
        m[next] = (m[next] ?: 0) + 1
        learnCount++
        if (nextWords.size > 4000) {
            val iter = nextWords.keys.iterator()
            var n = 0
            while (iter.hasNext() && n < 500) { iter.next(); iter.remove(); n++ }
        }
        if (learnCount % 40 == 0) saveBigrams()
    }
    private fun finishWord(w: String) {
        val lw = w.lowercase().trim { !it.isLetter() && it != '\'' }
        if (lw.isEmpty()) return
        if (predictOn && !isPasswordField) learn(lastWord, lw)
        lastWord = lw
        showPredictions()
    }
    private fun showPredictions() {
        if (!predictOn || lastWord.isEmpty() || isPasswordField) return
        val m = nextWords[lastWord] ?: return
        val top = m.entries.sortedByDescending { it.value }.take(3).map { it.key }
        if (top.isNotEmpty()) updateSuggestions(top)
    }

    private fun addClip(txt: String) {
        val t = txt.trim().take(500)
        if (t.isEmpty()) return
        clipHistory.remove(t)
        clipHistory.add(0, t)
        while (clipHistory.size > 8) clipHistory.removeAt(clipHistory.size - 1)
    }

    override fun onCreate() {
        super.onCreate()
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipManager = cm
            val l = ClipboardManager.OnPrimaryClipChangedListener {
                try {
                    val clip = cm.primaryClip
                    val txt = clip?.getItemAt(0)?.coerceToText(this)?.toString() ?: ""
                    if (txt.isNotBlank()) mainHandler.post { addClip(txt) }
                } catch (e: Exception) {
                }
            }
            clipListener = l
            cm.addPrimaryClipChangedListener(l)
        } catch (e: Exception) {
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::root.isInitialized) {
            loadHeight()
            applyRootPadding()
            build()
        }
    }

    override fun onCreateInputView(): View {
        loadGlobalPrefs()
        applyTheme(sp().getInt("theme", 0))
        loadAppPrefs()
        root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(C_BG)
        root.isMotionEventSplittingEnabled = true
        applyRootPadding()
        try { spellChecker?.close() } catch (e: Exception) {}
        try {
            val tsm = getSystemService(TEXT_SERVICES_MANAGER_SERVICE) as TextServicesManager
            spellChecker = tsm.newSpellCheckerSession(null, Locale.ENGLISH, this, true)
        } catch (e: Exception) {
            spellChecker = null
        }
        loadWords()
        build()
        return root
    }
    private fun build() {
        hidePreview()
        root.setBackgroundColor(C_BG)
        root.removeAllViews()
        sugViews.clear()
        posRefresh.clear()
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
        val q = buildQuick()
        quickView = q
        root.addView(l)
        root.addView(n)
        root.addView(e)
        root.addView(s)
        root.addView(q)
        updateSuggestions(lastSuggestions)
        showPage()
        refreshShift()
    }
    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        currentWord = ""
        lastWord = ""
        pendingText = false
        letterCount = 0
        digitCount = 0
        cancelAutoSend()
        loadAppPrefs()
        val before = currentInputConnection?.getTextBeforeCursor(2, 0)?.toString() ?: ""
        shiftState =
            if (before.isBlank() || (before.length == 2 && before[1] == ' ' && before[0] in ".!?")) 1 else 0
        val iType = info?.inputType ?: 0
        val cls = iType and InputType.TYPE_MASK_CLASS
        val variation = iType and InputType.TYPE_MASK_VARIATION
        isPasswordField =
            (cls == InputType.TYPE_CLASS_TEXT &&
                (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
            (cls == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        page = if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE) 1 else 0
        if (::root.isInitialized && lettersView != null) {
            showPage()
            refreshShift()
            clearSuggestions()
            posRefresh.forEach { it() }
        }
    }
    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onFinishInputView(finishingInput: Boolean) {
        hidePreview()
        pendingText = false
        mainHandler.removeCallbacksAndMessages(null)
        saveBigrams()
        super.onFinishInputView(finishingInput)
    }
    override fun onDestroy() {
        hidePreview()
        mainHandler.removeCallbacksAndMessages(null)
        try {
            val l = clipListener
            if (l != null) clipManager?.removePrimaryClipChangedListener(l)
        } catch (e: Exception) {}
        try { bg.shutdownNow() } catch (e: Exception) {}
        spellChecker?.close()
        super.onDestroy()
    }
    private fun showPage() {
        lettersView?.visibility = if (page == 0) View.VISIBLE else View.GONE
        numbersView?.visibility = if (page == 1) View.VISIBLE else View.GONE
        emojiView?.visibility = if (page == 2) View.VISIBLE else View.GONE
        settingsView?.visibility = if (page == 3) View.VISIBLE else View.GONE
        quickView?.visibility = if (page == 4) View.VISIBLE else View.GONE
        if (page == 4) refreshQuick()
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
            sk.background = dr(if (up) dShiftOn else dSpecial)
            sk.setTextColor(if (up) Color.WHITE else C_TEXT)
        }
    }
    private fun buildStrip(): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(STRIP_H)
        )
        val gear = TextView(this)
        gear.text = "⚙"
        gear.textSize = 20f
        gear.setTextColor(C_TEXT)
        gear.gravity = Gravity.CENTER
        gear.isHapticFeedbackEnabled = false
        gear.layoutParams = LinearLayout.LayoutParams(dp(44), dp(STRIP_H))
        gear.setOnClickListener {
            feedback()
            cancelAutoSend()
            loadAppPrefs()
            page = 3
            showPage()
            posRefresh.forEach { it() }
        }
        row.addView(gear)

        // Quick messages + clipboard page
        val quick = TextView(this)
        quick.text = "💬"
        quick.textSize = 18f
        quick.setTextColor(C_TEXT)
        quick.gravity = Gravity.CENTER
        quick.isHapticFeedbackEnabled = false
        quick.layoutParams = LinearLayout.LayoutParams(dp(40), dp(STRIP_H))
        quick.setOnClickListener {
            feedback()
            cancelAutoSend()
            page = 4
            showPage()
        }
        row.addView(quick)

        // Auto send ka seedha ON/OFF switch
        val asKey = TextView(this)
        asKey.text = "AS"
        asKey.textSize = 15f
        asKey.setTypeface(asKey.typeface, android.graphics.Typeface.BOLD)
        asKey.gravity = Gravity.CENTER
        asKey.isHapticFeedbackEnabled = false
        asKey.layoutParams = LinearLayout.LayoutParams(dp(40), dp(STRIP_H))
        val asUpd: () -> Unit = {
            val on = autoSendOn()
            asKey.setTextColor(if (on) accentColor() else C_TEXT)
            asKey.alpha = if (on) 1f else 0.45f
        }
        asUpd()
        posRefresh.add(asUpd)
        asKey.setOnClickListener {
            feedback()
            val newVal = !autoSendOn()
            sp().edit().putBoolean(pkgKey("auto_send"), newVal).apply()
            loadAppPrefs()
            if (!newVal) cancelAutoSend()
            posRefresh.forEach { it() }
        }
        row.addView(asKey)

        for (i in 0 until 3) {
            val t = TextView(this)
            t.textSize = 17f
            t.setTextColor(C_TEXT)
            t.gravity = Gravity.CENTER
            t.setSingleLine(true)
            t.isHapticFeedbackEnabled = false
            t.setOnClickListener { val w = t.text.toString(); if (w.isNotEmpty()) { feedback(); pick(w) } }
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

    // Dictionary ki search background me hoti hai, taake typing aur send atke nahi
    private fun requestSuggestions() {
        val word = currentWord
        updateSuggestions(listOf(word))
        try {
            bg.execute {
                if (word != currentWord) return@execute
                val res = localSuggest(word)
                lastLocalWord = word
                lastLocal = res
                mainHandler.post {
                    if (word == currentWord) {
                        updateSuggestions((listOf(word) + res).distinct().take(3))
                    }
                }
            }
        } catch (e: Exception) {
        }
        mainHandler.removeCallbacks(suggestRunnable)
        mainHandler.post(suggestRunnable)
    }

    // Alphabets / digits ki set ki hui ginti poori hote hi send (delay ke saath ya turant)
    private fun checkCountSend() {
        val byLetters = cLetterN > 0 && letterCount >= cLetterN
        val byDigits = cDigitN > 0 && digitCount >= cDigitN
        if (!byLetters && !byDigits) return
        val delay = when {
            byLetters && byDigits -> minOf(cLetterMs, cDigitMs)
            byLetters -> cLetterMs
            else -> cDigitMs
        }
        if (delay <= 0) {
            sendMessage()
        } else {
            mainHandler.removeCallbacks(countSendRunnable)
            mainHandler.postDelayed(countSendRunnable, delay.toLong())
        }
    }

    private fun pick(w: String) {
        val ic = currentInputConnection ?: return
        ic.deleteSurroundingText(currentWord.length, 0)
        ic.commitText("$w ", 1)
        currentWord = ""
        pendingText = true
        clearSuggestions()
        finishWord(w)
        scheduleAutoSend()
    }
    override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {
        val info = results?.firstOrNull() ?: return
        val list = mutableListOf<String>()
        for (i in 0 until info.suggestionsCount) list.add(info.getSuggestionAt(i))
        val word = currentWord
        val local = if (lastLocalWord == word) lastLocal else emptyList()
        val out = (listOf(word) + local + list).distinct().take(3)
        mainHandler.post {
            if (currentWord.isNotEmpty() && currentWord == word) updateSuggestions(out)
        }
    }
    override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) {}

    private fun buildLetters(): LinearLayout {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
        box.addView(makeRow { r ->
            for (c in rows[0]) r.addView(letterKey(c))
        })
        box.addView(makeRow { r ->
            r.addView(spacer(0.5f))
            for (c in rows[1]) r.addView(letterKey(c))
            r.addView(spacer(0.5f))
        })
        box.addView(makeRow { r ->
            val s = styledKey("⇧", 1.3f, true, 20f)
            s.setOnClickListener {
                feedback()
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
        box.addView(makeRow { r ->
            r.addView(actionKey("123", 1.3f) { page = 1; showPage() })
            r.addView(actionKey("🌐", 1.3f, textSp = 20f) { showKeyboardPicker() })
            r.addView(actionKey("😊", 1.1f, textSp = 20f) { page = 2; showPage() })
            r.addView(spaceKey(4f))
            r.addView(sendKey(2.4f))
        })
        return box
    }

    // Space key: tap = space, ungli sarkao = cursor move, der tak dabao = keyboard picker
    private fun spaceKey(weight: Float): TextView {
        val t = styledKey("space", weight, false, 16f)
        var downX = 0f
        var lastStepX = 0f
        var dragged = false
        var longDone = false
        val longRun = Runnable {
            if (t.isPressed && !dragged) {
                longDone = true
                showKeyboardPicker()
            }
        }
        t.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    downX = e.rawX
                    lastStepX = e.rawX
                    dragged = false
                    longDone = false
                    cancelAutoSend()
                    mainHandler.postDelayed(longRun, 600L)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!dragged && abs(e.rawX - downX) > dp(16)) {
                        dragged = true
                        lastStepX = e.rawX
                        mainHandler.removeCallbacks(longRun)
                    }
                    if (dragged) {
                        val step = dp(14).toFloat()
                        while (e.rawX - lastStepX >= step) {
                            moveCursor(1)
                            lastStepX += step
                        }
                        while (lastStepX - e.rawX >= step) {
                            moveCursor(-1)
                            lastStepX -= step
                        }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    mainHandler.removeCallbacks(longRun)
                    if (!dragged && !longDone) {
                        feedback()
                        spaceAction()
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    mainHandler.removeCallbacks(longRun)
                }
            }
            true
        }
        return t
    }

    private fun moveCursor(dir: Int) {
        val ic = currentInputConnection ?: return
        val code = if (dir > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        currentWord = ""
        clearSuggestions()
    }

    // Send key: touch DOWN par hi chal jata hai (sab se fast)
    private fun sendKey(weight: Float): TextView {
        val t = styledKey("send", weight, true, 16f)
        t.background = dr(dBlue)
        t.setTextColor(Color.WHITE)
        t.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    feedback()
                    sendMessage()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                }
            }
            true
        }
        return t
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
        val enter = sendKey(1f)
        enter.layoutParams = LinearLayout.LayoutParams(tall)
        right.addView(del)
        right.addView(enter)
        main.addView(left)
        main.addView(right)
        return main
    }

    // Settings page ko dobara banate hain, scroll jagah par rehta hai
    private fun rebuildKeepSettings() {
        val y = settingsScroll?.scrollY ?: 0
        build()
        page = 3
        showPage()
        posRefresh.forEach { it() }
        settingsScroll?.post { settingsScroll?.scrollTo(0, y) }
    }
    private fun changeHeight(newH: Int) {
        KEY_H = newH.coerceIn(30, 80)
        sp().edit().putInt(heightKey(), KEY_H).apply()
        rebuildKeepSettings()
    }
    private fun changeTheme(idx: Int) {
        sp().edit().putInt("theme", idx).apply()
        applyTheme(idx)
        rebuildKeepSettings()
    }
    private fun themeSwatch(i: Int): TextView {
        val t = allThemes()[i]
        val label = (if (i == curTheme) "✓ " else "") + t.name
        val tv = styledKey(label, 1f, false, 13f)
        tv.background = keyDrawable(hexColor(t.letter), hexColor(t.accent))
        tv.setTextColor(hexColor(t.text))
        tv.setOnClickListener { changeTheme(i) }
        return tv
    }
    private fun applyPreset(autoMs: Int, cntMs: Int) {
        autoSendMs = autoMs
        sp().edit()
            .putInt("auto_send_ms", autoMs)
            .putInt(pkgKey("cnt_letters_ms"), cntMs)
            .putInt(pkgKey("cnt_digits_ms"), cntMs)
            .apply()
        loadAppPrefs()
        posRefresh.forEach { it() }
    }

    private fun currentLineBeforeCursor(): String {
        val ic = currentInputConnection ?: return ""
        val t = ic.getTextBeforeCursor(300, 0)?.toString() ?: ""
        return t.substringAfterLast('\n')
    }
    // Text field me  abbr:pura likho (jaise brb:be right back), phir Save dabao
    private fun saveShortcutFromText() {
        val ic = currentInputConnection ?: return
        val line = currentLineBeforeCursor()
        val idx = line.indexOfAny(charArrayOf('=', ':'))
        if (idx <= 0) {
            toast("Pehle text field me  abbr:pura  likho")
            return
        }
        val k = line.substring(0, idx).trim().lowercase()
        val v = line.substring(idx + 1).trim().replace('\t', ' ')
        if (k.isEmpty() || v.isEmpty() || k.contains(' ')) {
            toast("Format galat hai. Jaise: brb:be right back")
            return
        }
        ic.deleteSurroundingText(line.length, 0)
        letterCount = 0
        digitCount = 0
        currentWord = ""
        shortcuts[k] = v
        persistShortcuts()
        toast("Shortcut saved: $k")
        posRefresh.forEach { it() }
    }
    // Text field me message likho, phir Save dabao
    private fun saveQuickFromText() {
        val ic = currentInputConnection ?: return
        val raw = ic.getTextBeforeCursor(200, 0)?.toString() ?: ""
        val msg = raw.replace('\n', ' ').trim()
        if (msg.isEmpty()) {
            toast("Pehle text field me message likho")
            return
        }
        ic.deleteSurroundingText(raw.length, 0)
        letterCount = 0
        digitCount = 0
        currentWord = ""
        quickMsgs.remove(msg)
        quickMsgs.add(0, msg)
        while (quickMsgs.size > 6) quickMsgs.removeAt(quickMsgs.size - 1)
        persistQuick()
        toast("Quick message saved")
        posRefresh.forEach { it() }
    }

    private fun buildSettings(): LinearLayout {
        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL
        val rowH = dp(KEY_H + 2 * V_MARGIN)
        val prefs = sp()

        val scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        scroll.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(4 * (KEY_H + 2 * V_MARGIN))
        )
        settingsScroll = scroll
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL

        fun label(text: String): TextView {
            val tv = TextView(this)
            tv.text = text
            tv.textSize = 18f
            tv.setTextColor(C_TEXT)
            tv.gravity = Gravity.CENTER
            tv.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, rowH)
            return tv
        }
        fun hint(text: String) {
            val h = TextView(this)
            h.text = text
            h.textSize = 12f
            h.setTextColor(C_TEXT)
            h.gravity = Gravity.CENTER
            h.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(28))
            box.addView(h)
        }
        fun slider(max: Int, getter: () -> Int, fmt: (Int) -> String, onStop: (Int) -> Unit) {
            val tv = TextView(this)
            tv.textSize = 18f
            tv.setTextColor(C_TEXT)
            tv.gravity = Gravity.CENTER
            tv.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, rowH)
            val sb = SeekBar(this)
            sb.max = max
            val ac = accentColor()
            sb.progressTintList = ColorStateList.valueOf(ac)
            sb.thumbTintList = ColorStateList.valueOf(ac)
            sb.setPadding(dp(18), 0, dp(18), 0)
            sb.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, rowH)
            sb.setOnTouchListener { v, _ ->
                v.parent.requestDisallowInterceptTouchEvent(true)
                false
            }
            val upd: () -> Unit = {
                val v = getter().coerceIn(0, max)
                sb.progress = v
                tv.text = fmt(v)
            }
            upd()
            posRefresh.add(upd)
            sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) tv.text = fmt(progress)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {
                    onStop(s?.progress ?: 0)
                }
            })
            box.addView(tv)
            box.addView(sb)
        }
        fun toggleRow(title: String, getV: () -> Boolean, setV: (Boolean) -> Unit) {
            box.addView(label(title))
            box.addView(makeRow { r ->
                val k = styledKey("OFF", 1f, true, 18f)
                val upd: () -> Unit = {
                    val on = getV()
                    k.text = if (on) "ON" else "OFF"
                    k.background = dr(if (on) dBlue else dSpecial)
                    k.setTextColor(if (on) Color.WHITE else C_TEXT)
                }
                upd()
                posRefresh.add(upd)
                k.setOnClickListener {
                    feedback()
                    setV(!getV())
                    upd()
                }
                r.addView(k)
            })
        }

        // ---- Keyboard height ----
        box.addView(label(if (isLandscape()) "Keyboard height (landscape)" else "Keyboard height"))
        box.addView(makeRow { r ->
            r.addView(actionKey("▼", 1f, textSp = 22f) { changeHeight(KEY_H - 2) })
            val value = TextView(this)
            value.text = "$KEY_H"
            value.textSize = 22f
            value.setTextColor(C_TEXT)
            value.gravity = Gravity.CENTER
            value.layoutParams = LinearLayout.LayoutParams(0, rowH, 1f)
            r.addView(value)
            r.addView(actionKey("▲", 1f, textSp = 22f) { changeHeight(KEY_H + 2) })
        })

        // ---- Auto send ON/OFF (is app ke liye) ----
        toggleRow("Auto send (is app ke liye)", { autoSendOn() }, { v ->
            prefs.edit().putBoolean(pkgKey("auto_send"), v).apply()
            loadAppPrefs()
            if (!v) cancelAutoSend()
            posRefresh.forEach { it() }
        })

        // ---- Presets ----
        box.addView(label("Speed preset (is app ke liye)"))
        box.addView(makeRow { r ->
            r.addView(actionKey("Fast", 1f) { applyPreset(0, 0) })
            r.addView(actionKey("Normal", 1f) { applyPreset(200, 100) })
            r.addView(actionKey("Slow", 1f) { applyPreset(300, 300) })
        })

        // ---- Auto send speed (10 se 500 ms) ----
        slider(
            30,
            { autoSendMs / 10 },
            { "Auto send speed: ${it * 10} ms" },
            { v ->
                autoSendMs = v * 10
                prefs.edit().putInt("auto_send_ms", autoSendMs).apply()
            }
        )
        hint("0 ms = sab se tez          300 ms = dheema")

        // ---- Itne alphabets / digits par auto send + uski speed (is app ke liye) ----
        fun countRow(title: String, key: String, unit: String, msKey: String) {
            box.addView(label(title))
            box.addView(makeRow { r ->
                val value = TextView(this)
                value.textSize = 22f
                value.setTextColor(C_TEXT)
                value.gravity = Gravity.CENTER
                value.layoutParams = LinearLayout.LayoutParams(0, rowH, 1f)
                val upd: () -> Unit = {
                    val n = prefs.getInt(pkgKey(key), 0)
                    value.text = if (n == 0) "OFF" else "$n $unit"
                }
                upd()
                posRefresh.add(upd)
                fun change(d: Int) {
                    val n = (prefs.getInt(pkgKey(key), 0) + d).coerceIn(0, 8)
                    prefs.edit().putInt(pkgKey(key), n).apply()
                    loadAppPrefs()
                    posRefresh.forEach { it() }
                }
                r.addView(actionKey("▼", 1f, textSp = 22f) { change(-1) })
                r.addView(value)
                r.addView(actionKey("▲", 1f, textSp = 22f) { change(1) })
            })
            slider(
                50,
                { prefs.getInt(pkgKey(msKey), 0) / 10 },
                { if (it == 0) "Send speed: turant (0 ms)" else "Send speed: ${it * 10} ms" },
                { v ->
                    prefs.edit().putInt(pkgKey(msKey), v * 10).apply()
                    loadAppPrefs()
                }
            )
        }
        countRow("Alphabets par auto send (1 se 8)", "cnt_letters", "alphabet", "cnt_letters_ms")
        countRow("Numbers par auto send (1 se 8)", "cnt_digits", "digit", "cnt_digits_ms")
        hint("0 ms = turant send          500 ms = dheema")

        // ---- Vibration / sound ----
        box.addView(label("Vibration aur Sound"))
        slider(
            50,
            { hapticMs },
            { if (it == 0) "Vibration: OFF" else "Vibration: $it ms" },
            { v ->
                hapticMs = v
                prefs.edit().putInt("haptic_ms", v).apply()
                feedback()
            }
        )
        slider(
            10,
            { soundVol },
            { if (it == 0) "Key sound: OFF" else "Key sound: $it / 10" },
            { v ->
                soundVol = v
                prefs.edit().putInt("sound_vol", v).apply()
                feedback()
            }
        )

        // ---- Look ----
        box.addView(label("Look"))
        slider(
            16,
            { cornerDp },
            { "Key roundness: $it" },
            { v ->
                cornerDp = v
                prefs.edit().putInt("corner", v).apply()
                applyTheme(curTheme)
                rebuildKeepSettings()
            }
        )
        box.addView(label("One-hand mode"))
        box.addView(makeRow { r ->
            val names = listOf("Off", "Left", "Right")
            for (i in 0..2) {
                val k = styledKey(names[i], 1f, true, 16f)
                val upd: () -> Unit = {
                    val on = oneHand == i
                    k.background = dr(if (on) dBlue else dSpecial)
                    k.setTextColor(if (on) Color.WHITE else C_TEXT)
                }
                upd()
                posRefresh.add(upd)
                k.setOnClickListener {
                    feedback()
                    oneHand = i
                    prefs.edit().putInt("one_hand", i).apply()
                    applyRootPadding()
                    posRefresh.forEach { it() }
                }
                r.addView(k)
            }
        })

        // ---- Suggestions ----
        toggleRow("Roman Hindi suggestions", { hindiOn }, { v ->
            hindiOn = v
            prefs.edit().putBoolean("hindi_on", v).apply()
        })
        toggleRow("Next word suggestions", { predictOn }, { v ->
            predictOn = v
            prefs.edit().putBoolean("predict_on", v).apply()
        })
        box.addView(makeRow { r ->
            r.addView(actionKey("Seekhe hue words clear", 1f, textSp = 14f) {
                nextWords.clear()
                prefs.edit().remove("bigrams").apply()
                toast("Clear ho gaya")
            })
        })

        // ---- Shortcuts ----
        box.addView(label("Shortcuts"))
        hint("Text field me  abbr:pura  likho (jaise brb:be right back)")
        hint("Phir Save dabao. Aage brb likh kar space dabane par pura ban jayega")
        val scText = TextView(this)
        scText.textSize = 16f
        scText.setTextColor(C_TEXT)
        scText.gravity = Gravity.CENTER
        scText.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(36))
        val scUpd: () -> Unit = { scText.text = "Saved shortcuts: ${shortcuts.size}" }
        scUpd()
        posRefresh.add(scUpd)
        box.addView(scText)
        box.addView(makeRow { r ->
            r.addView(actionKey("Save shortcut", 1f, textSp = 14f) { saveShortcutFromText() })
            r.addView(actionKey("Clear all", 1f, textSp = 14f) {
                shortcuts.clear()
                persistShortcuts()
                posRefresh.forEach { it() }
            })
        })

        // ---- Quick messages + clipboard ----
        box.addView(label("Quick messages (💬)"))
        hint("Text field me message likho, phir Save dabao (6 tak)")
        val qText = TextView(this)
        qText.textSize = 16f
        qText.setTextColor(C_TEXT)
        qText.gravity = Gravity.CENTER
        qText.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(36))
        val qUpd: () -> Unit = { qText.text = "Saved messages: ${quickMsgs.size}" }
        qUpd()
        posRefresh.add(qUpd)
        box.addView(qText)
        box.addView(makeRow { r ->
            r.addView(actionKey("Save message", 1f, textSp = 14f) { saveQuickFromText() })
            r.addView(actionKey("Clear all", 1f, textSp = 14f) {
                quickMsgs.clear()
                persistQuick()
                posRefresh.forEach { it() }
            })
        })
        toggleRow("Quick message tap par send", { qSend }, { v ->
            qSend = v
            prefs.edit().putBoolean("q_send", v).apply()
        })
        box.addView(makeRow { r ->
            r.addView(actionKey("Clipboard history clear", 1f, textSp = 14f) {
                clipHistory.clear()
                toast("Clipboard history clear")
            })
        })

        // ---- Themes ----
        box.addView(label("Themes"))
        val all = allThemes()
        for (start in all.indices step 3) {
            box.addView(makeRow { r ->
                for (i in start until minOf(start + 3, all.size)) r.addView(themeSwatch(i))
            })
        }
        slider(
            359,
            { customHue },
            { "Custom theme colour: $it" },
            { v ->
                customHue = v
                prefs.edit().putInt("custom_hue", v).putInt("theme", THEMES.size).apply()
                applyTheme(THEMES.size)
                rebuildKeepSettings()
            }
        )

        scroll.addView(box)
        outer.addView(scroll)
        outer.addView(makeRow { r ->
            r.addView(actionKey("Reset", 1f) { changeHeight(if (isLandscape()) 40 else 52) })
            val done = actionKey("Done", 1f) { page = 0; showPage() }
            done.background = dr(dBlue)
            done.setTextColor(Color.WHITE)
            r.addView(done)
        })
        return outer
    }

    // ---- Quick messages + clipboard page ----
    private fun buildQuick(): LinearLayout {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        scroll.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(3 * (KEY_H + 2 * V_MARGIN))
        )
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        quickList = list
        scroll.addView(list)
        box.addView(scroll)
        box.addView(makeRow { r ->
            r.addView(actionKey("abc", 1f) { page = 0; showPage() })
            r.addView(deleteKey(1f))
        })
        return box
    }
    private fun refreshQuick() {
        val list = quickList ?: return
        list.removeAllViews()
        fun head(text: String) {
            val tv = TextView(this)
            tv.text = text
            tv.textSize = 14f
            tv.setTextColor(C_TEXT)
            tv.gravity = Gravity.CENTER
            tv.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(34))
            list.addView(tv)
        }
        fun item(label: String, action: () -> Unit) {
            val k = actionKey(label.replace('\n', ' '), 1f, false, 15f, action)
            k.setSingleLine(true)
            k.ellipsize = TextUtils.TruncateAt.END
            list.addView(makeRow { r -> r.addView(k) })
        }
        head(if (qSend) "Quick messages (tap = insert + send)" else "Quick messages (tap = insert)")
        if (quickMsgs.isEmpty()) head("Koi nahi. Settings me save karein.")
        for (m in quickMsgs) item(m) { insertText(m, qSend) }
        head("Clipboard history")
        if (clipHistory.isEmpty()) head("Khali hai. Kuch copy karein.")
        for (c in clipHistory) item(c) { insertText(c, false) }
    }
    private fun insertText(s: String, send: Boolean) {
        val ic = currentInputConnection ?: return
        ic.commitText(s, 1)
        pendingText = true
        currentWord = ""
        lastWord = ""
        clearSuggestions()
        page = 0
        showPage()
        if (send) sendMessage() else scheduleAutoSend()
    }

    private fun buildEmoji(): LinearLayout {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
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
        box.addView(scroll)
        box.addView(makeRow { r ->
            r.addView(actionKey("abc", 1.5f) { page = 0; showPage() })
            r.addView(spaceKey(5f))
            r.addView(deleteKey(1.5f))
        })
        return box
    }
    private fun emojiKey(e: String): TextView {
        val t = TextView(this)
        t.text = e
        t.textSize = 26f
        t.gravity = Gravity.CENTER
        t.isHapticFeedbackEnabled = false
        t.layoutParams = LinearLayout.LayoutParams(0, dp(KEY_H + 2 * V_MARGIN), 1f)
        t.setOnClickListener {
            feedback()
            type(e)
            scheduleAutoSend()
        }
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
            val ld = LayerDrawable(arrayOf(roundRect(Color.parseColor("#1A000000"), cornerDp), roundRect(c, cornerDp)))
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
        t.setTextColor(C_TEXT)
        t.gravity = Gravity.CENTER
        t.isHapticFeedbackEnabled = false
        t.background = dr(if (special) dSpecial else dLetter)
        t.layoutParams = LinearLayout.LayoutParams(0, dp(KEY_H + 2 * V_MARGIN), weight)
        return t
    }
    private fun actionKey(
        label: String, weight: Float, special: Boolean = true,
        textSp: Float = 16f, action: () -> Unit
    ): TextView {
        val t = styledKey(label, weight, special, textSp)
        t.setOnClickListener {
            feedback()
            action()
        }
        return t
    }
    // Key dabate hi type hota hai. Ungli hatate hi auto send ka timer shuru hota hai.
    // alt diya ho to der tak dabane par wo character type hota hai.
    private fun charKey(
        label: String, weight: Float = 1f, alt: String? = null, onTyped: () -> Unit = {}
    ): TextView {
        val t = styledKey(label, weight, false, 30f)
        var epochAtDown = 0
        val longRun = Runnable {
            if (alt != null && t.isPressed && sendEpoch == epochAtDown) {
                cancelAutoSend()
                deleteChars(1)
                type(alt)
                checkCountSend()
                feedback()
            }
        }
        t.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    cancelAutoSend()
                    epochAtDown = sendEpoch
                    feedback()
                    val txt = (v as TextView).text.toString()
                    if (SHOW_PREVIEW) {
                        showPreview(v, txt)
                    } else {
                        type(txt)
                        onTyped()
                        checkCountSend()
                        if (alt != null) mainHandler.postDelayed(longRun, 350L)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    mainHandler.removeCallbacks(longRun)
                    if (SHOW_PREVIEW) {
                        hidePreview()
                        type((v as TextView).text.toString())
                        onTyped()
                        checkCountSend()
                    }
                    scheduleAutoSend()
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    mainHandler.removeCallbacks(longRun)
                    if (SHOW_PREVIEW) hidePreview()
                    scheduleAutoSend()
                }
            }
            true
        }
        return t
    }
    private fun letterKey(c: Char): TextView {
        val t = charKey(c.toString(), 1f, ALT_CHARS[c]) {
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
            it.setTextColor(C_TEXT)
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
        pendingText = true
        if (s.length == 1) {
            if (s[0].isLetter()) letterCount++
            else if (s[0].isDigit()) digitCount++
        }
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
            pendingText = true
            currentWord = ""
            lastWord = ""
            clearSuggestions()
        } else {
            val word = currentWord
            val exp = if (word.isNotEmpty()) shortcuts[word.lowercase()] else null
            if (exp != null) {
                // Shortcut: chhota word hata kar pura text daalo
                ic.deleteSurroundingText(word.length, 0)
                ic.commitText("$exp ", 1)
                pendingText = true
                currentWord = ""
                clearSuggestions()
                finishWord(exp.substringAfterLast(' '))
            } else {
                type(" ")
                finishWord(word)
            }
        }
        lastSpaceTime = now
        if (shiftState == 0) {
            val b2 = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
            if (b2.length == 2 && b2[1] == ' ' && b2[0] in ".!?") {
                shiftState = 1
                refreshShift()
            }
        }
        scheduleAutoSend()
    }
    private fun deleteKey(weight: Float): TextView {
        val t = styledKey("⌫", weight, true, 20f)
        var delay = 100L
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
                    cancelAutoSend()
                    feedback()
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
        if (!sel.isNullOrEmpty()) {
            ic.commitText("", 1)
            letterCount = 0
            digitCount = 0
        } else {
            val removed = ic.getTextBeforeCursor(n, 0)?.toString() ?: ""
            letterCount = (letterCount - removed.count { it.isLetter() }).coerceAtLeast(0)
            digitCount = (digitCount - removed.count { it.isDigit() }).coerceAtLeast(0)
            ic.deleteSurroundingText(n, 0)
        }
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

    // Send: app ka editor action / SEND / Enter
    private fun sendMessage() {
        sendEpoch++
        cancelAutoSend()
        pendingText = false
        sendByEditorAction()
        afterSend()
    }

    private fun sendByEditorAction() {
        val ic = currentInputConnection ?: return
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

    private fun afterSend() {
        letterCount = 0
        digitCount = 0
        currentWord = ""
        lastWord = ""
        clearSuggestions()
        shiftState = 1
        refreshShift()
    }
}
