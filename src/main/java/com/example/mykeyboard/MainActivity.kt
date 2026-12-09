package com.example.mykeyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences

    private val cBg = Color.parseColor("#0E1116")
    private val cCard = Color.parseColor("#1D2129")
    private val cGreen = Color.parseColor("#2EE89A")
    private val cMuted = Color.parseColor("#8A93A3")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun round(color: Int, r: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(r).toFloat()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("kb", Context.MODE_PRIVATE)

        // ---- Lock: the rest of the app stays closed until the code is entered ----
        if (!LicenseLock.isUnlocked(this)) {
            setContentView(ScrollView(this).apply {
                setBackgroundColor(cBg)
                addView(lockScreen())
            })
            return
        }
        LicenseLock.recheck(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(28), dp(16), dp(32))
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(cBg)
            addView(root)
        }

        root.addView(TextView(this).apply {
            text = "6r TYPING"
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        root.addView(TextView(this).apply {
            text = "6r DOLLAR"
            textSize = 13f
            letterSpacing = 0.2f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(cGreen)
            setPadding(0, dp(4), 0, 0)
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
            setPadding(dp(20), dp(48), dp(20), dp(32))
        }
        box.addView(TextView(this).apply {
            text = "6r TYPING 🔒"
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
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

    private fun section(title: String) = TextView(this).apply {
        text = title
        textSize = 14f
        letterSpacing = 0.15f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(cGreen)
        setPadding(dp(4), dp(28), 0, dp(8))
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        textSize = 16f
        setTextColor(Color.WHITE)
        setPadding(0, dp(12), 0, dp(4))
    }

    private fun note(text: String) = TextView(this).apply {
        this.text = text
        textSize = 13f
        setTextColor(cMuted)
        setPadding(dp(4), dp(8), 0, 0)
    }

    // Green rounded button
    private fun button(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 16f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(Color.parseColor("#0B1F16"))
        background = round(cGreen, 14)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
        ).also { it.setMargins(0, dp(6), 0, dp(6)) }
        setOnClickListener { onClick() }
    }

    // Dark card with a title, a description and an arrow
    private fun card(title: String, desc: String, onClick: () -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = round(cCard, 16)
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
            setTextColor(Color.WHITE)
            background = round(Color.parseColor("#2A2F3A"), 10)
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(34)).also { it.setMargins(dp(8), 0, 0, 0) }
        })
        return row
    }

    private fun switchRow(label: String, key: String, def: Boolean) = Switch(this).apply {
        text = label
        textSize = 16f
        setTextColor(Color.WHITE)
        background = round(cCard, 14)
        setPadding(dp(16), dp(12), dp(16), dp(12))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).also { it.setMargins(0, dp(4), 0, dp(4)) }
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
            setPadding(dp(4), dp(12), dp(4), dp(12))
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

    // Theme names match the ones inside the keyboard (index 0 to 7)
    private fun themeRow(): RadioGroup {
        val names = listOf("Dark", "Light", "AMOLED", "Ocean", "Purple", "Forest", "Rose", "Sunset")
        val ids = names.map { View.generateViewId() }
        val rg = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        names.forEachIndexed { i, n ->
            rg.addView(RadioButton(this).apply {
                text = n
                setTextColor(Color.WHITE)
                id = ids[i]
            })
        }
        rg.check(ids[prefs.getInt("theme", 0).coerceIn(0, names.size - 1)])
        rg.setOnCheckedChangeListener { _, checkedId ->
            val idx = ids.indexOf(checkedId)
            if (idx >= 0) prefs.edit().putInt("theme", idx).apply()
        }
        return rg
    }
}
