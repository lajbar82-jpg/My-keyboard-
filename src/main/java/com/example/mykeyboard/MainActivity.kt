package com.example.mykeyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

// This screen saves into the same settings file ("kb") that MyKeyboardService reads.
// After changing settings, tap a text box again and the keyboard will pick up the new settings.
// Design: Neon Glass (purple glow)
class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences

    // ---- Neon Glass colors ----
    private val cBg = Color.parseColor("#140D2E")
    private val cCard = Color.parseColor("#1FFFFFFF")       // see-through white = glass
    private val cStroke = Color.parseColor("#59C77DFF")     // soft purple glow border
    private val cAccent = Color.parseColor("#C77DFF")       // purple
    private val cAccent2 = Color.parseColor("#5EE7FF")      // cyan
    private val cMuted = Color.parseColor("#B9A7E0")
    private val cOff = Color.parseColor("#3A2F5C")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun round(color: Int, r: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(r).toFloat()
    }

    // Glass card with glowing border
    private fun glass(r: Int) = GradientDrawable().apply {
        setColor(cCard)
        cornerRadius = dp(r).toFloat()
        setStroke(dp(1), cStroke)
    }

    private fun pageBackground() = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(Color.parseColor("#3A1F7A"), Color.parseColor("#140D2E"), Color.parseColor("#0A0716"))
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("kb", Context.MODE_PRIVATE)
        try {
            window.statusBarColor = Color.parseColor("#3A1F7A")
            window.navigationBarColor = Color.parseColor("#0A0716")
        } catch (e: Throwable) {
        }

        // ---- Lock: the rest of the app stays closed until the code is entered ----
        if (!LicenseLock.isUnlocked(this)) {
            setContentView(ScrollView(this).apply {
                background = pageBackground()
                addView(lockScreen())
            })
            return
        }
        LicenseLock.recheck(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(44), dp(16), dp(36))
        }
        val scroll = ScrollView(this).apply {
            background = pageBackground()
            addView(root)
        }

        root.addView(neonTitle("6r TYPING", 34f))
        root.addView(TextView(this).apply {
            text = "6r DOLLAR"
            textSize = 13f
            letterSpacing = 0.25f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(cAccent)
            setPadding(dp(2), dp(4), 0, 0)
        })

        // ---- Quick setup ----
        root.addView(section("01 • QUICK SETUP"))
        root.addView(card("Enable Keyboard", "Allow 6r Typing in Android input settings.") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        root.addView(card("Choose Keyboard", "Select 6r Typing as your current keyboard.") {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        })
        root.addView(card("Enable Accessibility", "Needed for the Send position and Send actions.") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        // ---- Keyboard features ----
        root.addView(section("02 • KEYBOARD FEATURES"))
        root.addView(switchRow("Auto Words (shortcut to full word)", "words_on", false))
        root.addView(card("Apne Auto Words", "Apne shortcuts add ya delete karo.") {
            startActivity(Intent(this, CustomWordsActivity::class.java))
        })
        root.addView(switchRow("iPhone drop (bottom key sends; OFF = Enter)", "iphone_drop", true))
        root.addView(switchRow("New Keyboard (numeric layout)", "new_kb", false))
        root.addView(note("Auto Nums, Auto Alpha, Speed Based and Set send position are in the ⚙ menu at the top left of the keyboard."))

        // ---- Typing ----
        root.addView(section("03 • TYPING"))
        root.addView(switchRow("Vibration (on key press)", "vibrate", false))
        root.addView(seekRow("Vibration strength", "vibrate_ms", 5, 50, 15, " ms"))
        root.addView(switchRow("Key sound (phone touch sounds must be ON)", "sound", false))
        root.addView(switchRow("Key popup (pressed key shown larger)", "popup", false))
        root.addView(switchRow("Auto-capitalization (first letter of a sentence)", "auto_cap", true))
        root.addView(switchRow("Double space inserts a full stop", "double_space", true))

        // ---- Layout ----
        root.addView(section("04 • MAKE IT YOURS"))
        root.addView(switchRow("Number row (1 2 3 ... 0 above the letters)", "number_row", false))
        root.addView(seekRow("Keyboard height", "key_h", 36, 70, 52, " dp"))
        root.addView(label("Theme"))
        root.addView(themeRow())

        // ---- Test box ----
        root.addView(section("05 • TEST BOX"))
        root.addView(EditText(this).apply {
            hint = "Type here to test the keyboard"
            setHintTextColor(cMuted)
            setTextColor(Color.WHITE)
            minLines = 3
            gravity = Gravity.TOP
            background = glass(16)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        })

        // ---- Reset (only the settings above, the Send settings are left alone) ----
        root.addView(section("06 • RESET"))
        root.addView(card("Reset settings above", "Restores typing and layout defaults.") {
            prefs.edit()
                .remove("vibrate").remove("vibrate_ms").remove("sound").remove("popup")
                .remove("auto_cap").remove("double_space").remove("number_row")
                .remove("key_h").remove("theme")
                .apply()
            recreate()
        })

        setContentView(scroll)
    }

    // ---- Lock screen: request a code, then enter it ----
    private fun lockScreen(): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(64), dp(20), dp(32))
        }
        box.addView(neonTitle("6r TYPING 🔒", 30f))
        box.addView(TextView(this).apply {
            text = "Tap \"Request code\" first, then enter the code you receive below.\n\nDevice ID: ${LicenseLock.deviceId(this@MainActivity)}"
            textSize = 15f
            setTextColor(cMuted)
            setPadding(0, dp(16), 0, dp(16))
        })
        val status = TextView(this).apply {
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(0, dp(12), 0, dp(12))
        }
        box.addView(button("Request code") {
            status.text = "Sending request..."
            LicenseLock.requestCode(this) { r ->
                runOnUiThread {
                    status.text = when (r) {
                        "SENT" -> "Request sent. Now ask for the code and enter it below."
                        "BLOCKED" -> "This device is blocked."
                        else -> "Internet or server problem. Please try again."
                    }
                }
            }
        })
        val codeBox = EditText(this).apply {
            hint = "Enter code here"
            setHintTextColor(cMuted)
            setTextColor(Color.WHITE)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            background = glass(14)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.setMargins(0, dp(10), 0, dp(6)) }
        }
        box.addView(codeBox)
        box.addView(button("Unlock") {
            val c = codeBox.text.toString().trim()
            if (c.isEmpty()) {
                status.text = "Enter the code first"
                return@button
            }
            status.text = "Checking..."
            LicenseLock.verify(this, c) { ok, r ->
                runOnUiThread {
                    if (ok) {
                        recreate()
                    } else {
                        status.text = when (r) {
                            "WAIT" -> "Too many wrong attempts. Try again later."
                            "BLOCKED" -> "This device is blocked."
                            "ERR" -> "Internet or server problem."
                            else -> "Wrong code."
                        }
                    }
                }
            }
        })
        box.addView(status)
        return box
    }

    // Big title with a purple to cyan gradient
    private fun neonTitle(text: String, size: Float) = TextView(this).apply {
        this.text = text
        textSize = size
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE)
        try {
            paint.shader = LinearGradient(
                0f, 0f, dp(230).toFloat(), 0f,
                intArrayOf(cAccent, cAccent2), null, Shader.TileMode.CLAMP
            )
        } catch (e: Throwable) {
        }
    }

    private fun section(title: String) = TextView(this).apply {
        text = title
        textSize = 13f
        letterSpacing = 0.18f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(cAccent)
        setPadding(dp(4), dp(28), 0, dp(8))
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        textSize = 16f
        setTextColor(Color.WHITE)
        setPadding(dp(4), dp(12), 0, dp(4))
    }

    private fun note(text: String) = TextView(this).apply {
        this.text = text
        textSize = 13f
        setTextColor(cMuted)
        setPadding(dp(4), dp(8), 0, 0)
    }

    // Purple to cyan rounded button
    private fun button(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 16f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(Color.parseColor("#1E1033"))
        background = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(cAccent, cAccent2)
        ).apply { cornerRadius = dp(14).toFloat() }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
        ).also { it.setMargins(0, dp(6), 0, dp(6)) }
        setOnClickListener { onClick() }
    }

    // Glass card with a title, a description and an arrow
    private fun card(title: String, desc: String, onClick: () -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = glass(20)
            setPadding(dp(16), dp(14), dp(12), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.setMargins(0, dp(6), 0, dp(6)) }
            setOnClickListener { onClick() }
        }
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        texts.addView(TextView(this).apply {
            text = title
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        texts.addView(TextView(this).apply {
            text = desc
            textSize = 14f
            setTextColor(cMuted)
            setPadding(0, dp(4), 0, 0)
        })
        row.addView(texts)
        row.addView(TextView(this).apply {
            text = "›"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#1E1033"))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR, intArrayOf(cAccent, cAccent2)
            ).apply { cornerRadius = dp(12).toFloat() }
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(36)).also { it.setMargins(dp(8), 0, 0, 0) }
        })
        return row
    }

    private fun switchRow(label: String, key: String, def: Boolean) = Switch(this).apply {
        text = label
        textSize = 16f
        setTextColor(Color.WHITE)
        background = glass(18)
        setPadding(dp(16), dp(14), dp(16), dp(14))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).also { it.setMargins(0, dp(5), 0, dp(5)) }
        if (Build.VERSION.SDK_INT >= 23) {
            val states = arrayOf(
                intArrayOf(android.R.attr.state_checked), intArrayOf()
            )
            thumbTintList = ColorStateList(states, intArrayOf(Color.WHITE, Color.parseColor("#D9D2EE")))
            trackTintList = ColorStateList(states, intArrayOf(cAccent, cOff))
        }
        isChecked = prefs.getBoolean(key, def)
        setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean(key, checked).apply()
        }
    }

    private fun seekRow(
        label: String, key: String, lo: Int, hi: Int, def: Int, unit: String
    ): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = glass(18)
            setPadding(dp(16), dp(14), dp(16), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.setMargins(0, dp(5), 0, dp(5)) }
        }
        val cur = prefs.getInt(key, def).coerceIn(lo, hi)
        val tv = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.WHITE)
            text = "$label: $cur$unit"
        }
        val sb = SeekBar(this).apply {
            max = hi - lo
            progress = cur - lo
            if (Build.VERSION.SDK_INT >= 21) {
                progressTintList = ColorStateList.valueOf(cAccent)
                thumbTintList = ColorStateList.valueOf(cAccent2)
            }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = p + lo
                    tv.text = "$label: $v$unit"
                    if (fromUser) prefs.edit().putInt(key, v).apply()
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        box.addView(tv)
        box.addView(sb)
        return box
    }

    // Theme names match the ones inside the keyboard (index 0 to 8). Neon Glass is the default (8).
    private fun themeRow(): RadioGroup {
        val names = listOf("Dark", "Light", "AMOLED", "Ocean", "Purple", "Forest", "Rose", "Sunset", "Neon")
        val ids = names.map { View.generateViewId() }
        val rg = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
            background = glass(18)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.setMargins(0, dp(5), 0, dp(5)) }
        }
        names.forEachIndexed { i, n ->
            rg.addView(RadioButton(this).apply {
                text = n
                textSize = 16f
                setTextColor(Color.WHITE)
                id = ids[i]
                if (Build.VERSION.SDK_INT >= 21) {
                    buttonTintList = ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                        intArrayOf(cAccent, cMuted)
                    )
                }
            })
        }
        rg.check(ids[prefs.getInt("theme", 8).coerceIn(0, names.size - 1)])
        rg.setOnCheckedChangeListener { _, checkedId ->
            val idx = ids.indexOf(checkedId)
            if (idx >= 0) prefs.edit().putInt("theme", idx).apply()
        }
        return rg
    }
}
