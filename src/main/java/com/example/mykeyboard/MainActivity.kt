package com.example.mykeyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

// Ye screen keyboard ki wahi settings file ("kb") me save karti hai jise MyKeyboardService padhta hai.
// Settings badalne ke baad kisi text box par dobara tap karein, keyboard naye settings utha lega.
class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("kb", Context.MODE_PRIVATE)

        // ---- Lock: code daale bina baaki app nahi khulti ----
        if (!LicenseLock.isUnlocked(this)) {
            setContentView(ScrollView(this).apply { addView(lockScreen()) })
            return
        }
        LicenseLock.recheck(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(32))
        }
        val scroll = ScrollView(this).apply { addView(root) }

        root.addView(TextView(this).apply {
            text = "6r Keyboard"
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
        })

        // ---- Setup ----
        root.addView(section("Setup"))
        root.addView(button("1. Keyboard Enable karo") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        root.addView(button("2. Keyboard Select karo") {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        })
        root.addView(button("3. Accessibility ON karo (Send ke liye)") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        // ---- Typing ----
        root.addView(section("Typing"))
        root.addView(switchRow("Vibration (key dabane par)", "vibrate", false))
        root.addView(seekRow("Vibration strength", "vibrate_ms", 5, 50, 15, " ms"))
        root.addView(switchRow("Key sound (phone ki touch sounds ON honi chahiye)", "sound", false))
        root.addView(switchRow("Key popup (dabi hui key bada dikhe)", "popup", false))
        root.addView(switchRow("Auto-capitalization (sentence ka pehla akshar bada)", "auto_cap", true))
        root.addView(switchRow("Double space par full stop", "double_space", true))

        // ---- Layout ----
        root.addView(section("Layout"))
        root.addView(switchRow("Number row dikhao (letters ke upar 1 2 3 ... 0)", "number_row", false))
        root.addView(seekRow("Keyboard height", "key_h", 36, 70, 52, " dp"))
        root.addView(label("Theme"))
        root.addView(themeRow())

        // ---- Test box ----
        root.addView(section("Test box"))
        root.addView(EditText(this).apply {
            hint = "Yahan type karke keyboard check karo"
            minLines = 3
        })

        // ---- Note ----
        root.addView(TextView(this).apply {
            text = "Send, Auto send aur Auto Click Spot ki settings keyboard ke andar upar bayen taraf wale ⚙ icon se milti hain."
            textSize = 13f
            alpha = 0.7f
            setPadding(0, dp(24), 0, 0)
        })

        // ---- Reset (sirf upar ki settings, Send wali settings nahi chhedta) ----
        root.addView(section("Reset"))
        root.addView(button("Upar ki settings reset karo") {
            prefs.edit()
                .remove("vibrate").remove("vibrate_ms").remove("sound").remove("popup")
                .remove("auto_cap").remove("double_space").remove("number_row")
                .remove("key_h").remove("theme")
                .apply()
            recreate()
        })

        setContentView(scroll)
    }

    // ---- Lock screen: Code mangwao, phir code daalo ----
    private fun lockScreen(): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(48), dp(20), dp(32))
        }
        box.addView(TextView(this).apply {
            text = "6r Keyboard 🔒"
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
        })
        box.addView(TextView(this).apply {
            text = "Pehle \"Code mangwao\" dabao, phir jo code mile wo neeche daalo.\n\nDevice ID: ${LicenseLock.deviceId(this@MainActivity)}"
            textSize = 15f
            setPadding(0, dp(16), 0, dp(16))
        })
        val status = TextView(this).apply {
            textSize = 15f
            setPadding(0, dp(12), 0, dp(12))
        }
        box.addView(button("Code mangwao") {
            status.text = "Request bhej raha hoon..."
            LicenseLock.requestCode(this) { r ->
                runOnUiThread {
                    status.text = when (r) {
                        "SENT" -> "Request bhej di. Ab code maango aur neeche daalo."
                        "BLOCKED" -> "Ye device block hai."
                        else -> "Internet ya server ki dikkat. Dobara try karo."
                    }
                }
            }
        })
        val codeBox = EditText(this).apply {
            hint = "Code yahan daalo"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        box.addView(codeBox)
        box.addView(button("Unlock") {
            val c = codeBox.text.toString().trim()
            if (c.isEmpty()) {
                status.text = "Pehle code daalo"
                return@button
            }
            status.text = "Check ho raha hai..."
            LicenseLock.verify(this, c) { ok, r ->
                runOnUiThread {
                    if (ok) {
                        recreate()
                    } else {
                        status.text = when (r) {
                            "WAIT" -> "Bahut galat try ho gaye. Thodi der baad try karo."
                            "BLOCKED" -> "Ye device block hai."
                            "ERR" -> "Internet ya server ki dikkat."
                            else -> "Galat code."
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
        textSize = 18f
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dp(28), 0, dp(8))
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        textSize = 16f
        setPadding(0, dp(12), 0, dp(4))
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        setOnClickListener { onClick() }
    }

    private fun switchRow(label: String, key: String, def: Boolean) = Switch(this).apply {
        text = label
        textSize = 16f
        isChecked = prefs.getBoolean(key, def)
        setPadding(0, dp(12), 0, dp(12))
        setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean(key, checked).apply()
        }
    }

    private fun seekRow(
        label: String, key: String, lo: Int, hi: Int, def: Int, unit: String
    ): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(12))
        }
        val cur = prefs.getInt(key, def).coerceIn(lo, hi)
        val tv = TextView(this).apply {
            textSize = 16f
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

    // Theme ke naam wahi hain jo keyboard ke andar hain (index 0 se 7)
    private fun themeRow(): RadioGroup {
        val names = listOf("Dark", "Light", "AMOLED", "Ocean", "Purple", "Forest", "Rose", "Sunset")
        val ids = names.map { View.generateViewId() }
        val rg = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        names.forEachIndexed { i, n ->
            rg.addView(RadioButton(this).apply {
                text = n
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
