package com.example.mykeyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// Shortcut -> full word (single words only).
// How to use: type the shortcut in lowercase, then press space (or tap the suggestion).
// "m" gives "mango". Other words use the first 3 or more letters of the word,
// for example "bana" gives "banana" and "appl" gives "application".
// Shortcuts that are real English words (like "the", "for", "you") are avoided on purpose,
// otherwise typing that real word and pressing space would change it.
// You can add or edit entries freely: "shortcut" to "full word" (shortcut must be small letters a-z only).
object AutoWords {
    val MAP: Map<String, String> = mapOf(
        "m" to "mango",
        "appl" to "application",
        "ama" to "amazing",
        "acti" to "activity",
        "bana" to "banana",
        "bac" to "back",
        "butte" to "butterfly",
        "ca" to "cat",
        "cof" to "coffee",
        "cak" to "cake",
        "dol" to "doll",
        "dolp" to "dolphin",
        "dange" to "dangerous",
        "dru" to "drug",
        "ele" to "elephant",
        "expen" to "expensive",
        "exper" to "experience",
        "eme" to "emergency",
        "fai" to "fail",
        "fil" to "file",
        "forev" to "forever",
        "gir" to "girl",
        "gove" to "government",
        "goo" to "good",
        "goog" to "google",
        "hos" to "host",
        "hous" to "house",
        "hou" to "hour",
        "hap" to "happy",
        "inf" to "information",
        "inv" to "investigation",
        "ily" to "iloveyou",
        "ico" to "iconic",
        "inj" to "injection",
        "jpn" to "japan",
        "jui" to "juice",
        "jac" to "jacket",
        "jud" to "judge",
        "kee" to "keep",
        "lov" to "love",
        "lem" to "lemon",
        "loy" to "loyal",
        "lipst" to "lipstick",
        "mach" to "machine",
        "mak" to "makeup",
        "nic" to "nice",
        "ora" to "orange",
        "oce" to "ocean",
        "ope" to "open",
        "orn" to "ornament",
        "owne" to "owner",
        "pak" to "pakistan",
        "psy" to "psycho",
        "psyc" to "psychology",
        "phi" to "philadelphia",
        "pea" to "pearl",
        "peo" to "people",
        "perf" to "perfect",
        "ple" to "please",
        "pas" to "pass",
        "pla" to "play",
        "pep" to "pepsi",
        "pum" to "pumpkin",
        "peep" to "peeps",
        "que" to "question",
        "rea" to "really",
        "roc" to "rocket",
        "supc" to "supercalifragilisticexpialidocious",
        "sen" to "send",
        "sente" to "sentence",
        "supp" to "support",
        "supe" to "superman",
        "spe" to "speak",
        "scr" to "screen",
        "secu" to "security",
        "toma" to "tomato",
        "ther" to "there",
        "tra" to "traffic",
        "ukr" to "ukraine",
        "umb" to "umbrella",
        "upg" to "upgrade",
        "upl" to "upload",
        "upd" to "update",
        "vid" to "video",
        "voi" to "voice",
        "ver" to "version",
        "wor" to "world",
        "wrd" to "word",
        "welc" to "welcome",
        "watc" to "watch",
        "witc" to "witch",
        "wate" to "water",
        "wai" to "waiting",
        "whate" to "whatever",
        "xyl" to "xylophone",
        "xen" to "xenoverse",
        "yout" to "youtube",
        "yel" to "yellow",
        "youn" to "young",
        "zeb" to "zebra",
        "zil" to "zillion",
        "beca" to "because",
        "beau" to "beautiful",
        "diffe" to "different",
        "evry" to "everything",
        "tomo" to "tomorrow",
        "tonig" to "tonight",
        "yest" to "yesterday",
        "impor" to "important",
        "somet" to "sometimes",
        "smth" to "something",
        "anyt" to "anything",
        "noth" to "nothing",
        "frien" to "friend",
        "cong" to "congratulations",
        "morni" to "morning",
        "eveni" to "evening",
        "aftern" to "afternoon",
        "hosp" to "hospital",
        "inte" to "international",
        "rela" to "relationship",
        "oppo" to "opportunity",
        "resp" to "responsibility",
        "wond" to "wonderful",
        "defi" to "definitely",
        "abso" to "absolutely",
        "unfo" to "unfortunately",
        "actu" to "actually",
        "proba" to "probably",
        "poss" to "possible",
        "impo" to "impossible",
        "unde" to "understand",
        "reme" to "remember",
        "toge" to "together",
        "alre" to "already",
        "anyw" to "anyway",
        "univ" to "university",
        "deve" to "development",
        "envi" to "environment",
        "educ" to "education",
        "techn" to "technology",
        "busi" to "business",
        "compa" to "company",
        "cust" to "customer",
        "addr" to "address",
        "passw" to "password",
        "usern" to "username",
        "msg" to "message",
        "notif" to "notification",
        "downl" to "download",
        "subs" to "subscribe",
        "insta" to "instagram",
        "faceb" to "facebook",
        "whatsa" to "whatsapp",
        "tele" to "telegram",
        "tikt" to "tiktok",
        "gma" to "gmail",
        "andr" to "android",
        "indi" to "india",
        "kara" to "karachi",
        "laho" to "lahore",
        "isla" to "islamabad",
        "assa" to "assalamualaikum",
        "insh" to "inshallah",
        "masha" to "mashallah",
        "alha" to "alhamdulillah",
        "thanf" to "thankful",
        "sinc" to "sincerely",
        "regar" to "regards",
        "meeti" to "meeting",
        "appo" to "appointment",
        "birt" to "birthday",
        "cele" to "celebration"
    )

    // ---------- User ke apne (custom) words ----------
    private const val PREFS = "auto_words_custom"
    private const val KEY = "words"
    private val custom = LinkedHashMap<String, String>()

    // App/keyboard start hote waqt ek baar call karo (panel banate waqt bhi hota hai)
    fun init(context: Context) {
        custom.clear()
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "") ?: ""
        raw.split("\n").forEach { line ->
            val p = line.split("=", limit = 2)
            if (p.size == 2 && p[0].isNotEmpty() && p[1].isNotEmpty()) custom[p[0]] = p[1]
        }
    }

    private fun save(context: Context) {
        val raw = custom.entries.joinToString("\n") { "${it.key}=${it.value}" }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, raw).apply()
    }

    // Keyboard mein shortcut dhoondhne ke liye AutoWords.MAP[x] ki jagah ye use karo.
    // Custom word pehle check hota hai, phir built-in.
    fun lookup(shortcut: String): String? = custom[shortcut] ?: MAP[shortcut]

    // Error message return karta hai, sab theek ho to null
    fun addCustom(context: Context, shortcut: String, word: String): String? {
        val s = shortcut.trim()
        val w = word.trim()
        if (s.isEmpty() || w.isEmpty()) return "Shortcut aur word dono likho"
        if (!s.matches(Regex("[a-z]+"))) return "Shortcut sirf small letters a-z mein hona chahiye"
        if (w.contains("\n")) return "Word mein nayi line nahi ho sakti"
        custom[s] = w
        save(context)
        return null
    }

    fun removeCustom(context: Context, shortcut: String) {
        custom.remove(shortcut)
        save(context)
    }

    fun customList(): List<Pair<String, String>> = custom.toList().sortedBy { it.first }

    // Panel mein dikhane ke liye: pehle custom, phir built-in (A-Z)
    val LIST: List<Pair<String, String>>
        get() = customList() + MAP.filterKeys { !custom.containsKey(it) }
            .toList().sortedBy { it.first }

    // Arrow icon par click karne par jo panel khulega, usse yahan se banao.
    // onPick: kisi row par tap karne par woh word type ho jayega.
    fun buildShortcutPanel(context: Context, onPick: (String) -> Unit): View {
        init(context)  // taaki naye add kiye hue words dikhein
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        // Sabse upar: apne words add karne ka button
        list.addView(TextView(context).apply {
            text = "➕  Apne words add karo"
            textSize = 16f
            setTextColor(Color.parseColor("#C77DFF"))
            setPadding(32, 24, 32, 24)
            setOnClickListener {
                context.startActivity(
                    Intent(context, CustomWordsActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        })

        val customKeys = custom.keys
        LIST.forEach { (shortcut, word) ->
            list.addView(TextView(context).apply {
                text = if (shortcut in customKeys) "★ $shortcut  →  $word" else "$shortcut  →  $word"
                textSize = 16f
                setTextColor(Color.WHITE)
                setPadding(32, 20, 32, 20)
                gravity = Gravity.START
                setOnClickListener { onPick(word) }
            })
        }

        return ScrollView(context).apply {
            addView(list)
            setBackgroundColor(Color.parseColor("#140D2E"))
        }
    }
}

// App ke andar ka section (Neon Glass theme): yahan user apne shortcuts add/delete kar sakta hai.
// AndroidManifest.xml mein <activity android:name=".CustomWordsActivity" android:exported="false"/> zaroor add karo.
class CustomWordsActivity : Activity() {

    private val N_BG = Color.parseColor("#140D2E")
    private val N_CARD = Color.parseColor("#2A1F4D")
    private val N_ACCENT = Color.parseColor("#C77DFF")
    private val N_MUTED = Color.parseColor("#B9A7E0")

    private lateinit var listBox: LinearLayout

    private fun d(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun card(color: Int, radius: Int = 14): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = d(radius).toFloat()
            setStroke(d(1), Color.parseColor("#59C77DFF"))
        }

    private fun styleInput(e: EditText) {
        e.setTextColor(Color.WHITE)
        e.setHintTextColor(N_MUTED)
        e.background = card(N_CARD)
        e.setPadding(d(14), d(12), d(14), d(12))
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.setMargins(0, d(6), 0, d(6))
        e.layoutParams = lp
    }

    private fun styleButton(b: Button, accent: Boolean) {
        b.isAllCaps = false
        b.setTextColor(if (accent) Color.parseColor("#1E1033") else Color.WHITE)
        b.background = if (accent) GradientDrawable().apply {
            setColor(N_ACCENT)
            cornerRadius = d(14).toFloat()
        } else card(Color.parseColor("#3A2F5C"))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AutoWords.init(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(d(18), d(40), d(18), d(18))
            setBackgroundColor(N_BG)
        }

        root.addView(TextView(this).apply {
            text = "6r DOLLAR"
            textSize = 12f
            letterSpacing = 0.2f
            setTextColor(N_ACCENT)
        })
        root.addView(TextView(this).apply {
            text = "Apne Auto Words"
            textSize = 28f
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, d(10))
        })

        val shortcutInput = EditText(this).apply {
            hint = "Shortcut (small letters, jaise: hw)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        val wordInput = EditText(this).apply {
            hint = "Poora word (jaise: homework)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        styleInput(shortcutInput)
        styleInput(wordInput)
        val addBtn = Button(this).apply { text = "Add karo" }
        styleButton(addBtn, true)

        root.addView(shortcutInput)
        root.addView(wordInput)
        root.addView(addBtn)

        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(listBox) })

        addBtn.setOnClickListener {
            val err = AutoWords.addCustom(
                this, shortcutInput.text.toString(), wordInput.text.toString()
            )
            if (err != null) {
                Toast.makeText(this, err, Toast.LENGTH_SHORT).show()
            } else {
                shortcutInput.text.clear()
                wordInput.text.clear()
                refresh()
            }
        }

        setContentView(root)
        refresh()
    }

    private fun refresh() {
        listBox.removeAllViews()
        val items = AutoWords.customList()
        if (items.isEmpty()) {
            listBox.addView(TextView(this).apply {
                text = "Abhi koi apna word nahi hai."
                setTextColor(N_MUTED)
                setPadding(0, d(24), 0, d(24))
            })
            return
        }
        items.forEach { (shortcut, word) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = card(N_CARD)
                setPadding(d(14), d(8), d(8), d(8))
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.setMargins(0, d(5), 0, d(5))
                layoutParams = lp
            }
            row.addView(TextView(this).apply {
                text = "$shortcut  →  $word"
                textSize = 16f
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(Button(this).apply {
                text = "Delete"
                styleButton(this, false)
                setOnClickListener {
                    AutoWords.removeCustom(this@CustomWordsActivity, shortcut)
                    refresh()
                }
            })
            listBox.addView(row)
        }
    }
}
