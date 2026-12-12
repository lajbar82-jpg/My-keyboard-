package com.example.mykeyboard

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.text.method.PasswordTransformationMethod
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.io.ByteArrayOutputStream

// This screen saves into the same settings file ("kb") that MyKeyboardService reads.
// Design: Neon Glass (purple glow)
class MainActivity : Activity() {

    private class Plan(val name: String, val price: Int, val devices: Int)

    companion object {
        // ---- Change these later (payment details) ----
        const val PAY_METHOD = "Easypaisa"
        const val PAY_NAME = "Coming soon"
        const val PAY_NUMBER = "Coming soon"
        const val DAYS = 31
        private val PLANS = listOf(
            Plan("Basic", 1500, 1),
            Plan("Pro", 3000, 3),
            Plan("Ultimate", 5999, 10)
        )
        val FEATURES = listOf("Auto Alpha", "Auto Numbers", "Auto Words", "iPhone Drop", "Speed Based", "Voice Typing")
        private const val PICK_SHOT = 77
    }

    private lateinit var prefs: SharedPreferences
    private var shotUri: Uri? = null
    private var shotLabel: TextView? = null

    // ---- Neon Glass colors ----
    private val cBg = Color.parseColor("#140D2E")
    private val cCard = Color.parseColor("#1FFFFFFF")
    private val cStroke = Color.parseColor("#59C77DFF")
    private val cAccent = Color.parseColor("#C77DFF")
    private val cAccent2 = Color.parseColor("#5EE7FF")
    private val cMuted = Color.parseColor("#B9A7E0")
    private val cOff = Color.parseColor("#3A2F5C")
    private val cGreen = Color.parseColor("#3DDC84")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun round(color: Int, r: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(r).toFloat()
    }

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

        // ---- Lock: login -> plans -> payment -> code. The rest of the app stays closed until unlocked ----
        if (!LicenseLock.isUnlocked(this)) {
            showSplash {
                if (LicenseLock.loggedIn(this)) showPlans() else showLogin(false)
            }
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

        root.addView(neonTitle("6R KEYBOARD", 34f))
        root.addView(TextView(this).apply {
            text = "6R DOLLAR"
            textSize = 13f
            letterSpacing = 0.25f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(cAccent)
            setPadding(dp(2), dp(4), 0, 0)
        })

        root.addView(section("01 • QUICK SETUP"))
        root.addView(card("Enable Keyboard", "Allow 6R Keyboard in Android input settings.") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        root.addView(card("Choose Keyboard", "Select 6R Keyboard as your current keyboard.") {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        })
        root.addView(card("Enable Accessibility", "Needed for the Send position and Send actions.") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        root.addView(section("02 • KEYBOARD FEATURES"))
        root.addView(switchRow("Auto Words (shortcut to full word)", "words_on", false))
        root.addView(card("Apne Auto Words", "Apne shortcuts add ya delete karo.") {
            startActivity(Intent(this, CustomWordsActivity::class.java))
        })
        root.addView(switchRow("iPhone drop (bottom key sends; OFF = Enter)", "iphone_drop", true))
        root.addView(switchRow("New Keyboard (numeric layout)", "new_kb", false))
        root.addView(note("Auto Nums, Auto Alpha, Speed Based and Set send position are in the ⚙ menu at the top left of the keyboard."))

        root.addView(section("03 • TYPING"))
        root.addView(switchRow("Vibration (on key press)", "vibrate", false))
        root.addView(seekRow("Vibration strength", "vibrate_ms", 5, 50, 15, " ms"))
        root.addView(switchRow("Key sound (phone touch sounds must be ON)", "sound", false))
        root.addView(switchRow("Key popup (pressed key shown larger)", "popup", false))
        root.addView(switchRow("Auto-capitalization (first letter of a sentence)", "auto_cap", true))
        root.addView(switchRow("Double space inserts a full stop", "double_space", true))

        root.addView(section("04 • MAKE IT YOURS"))
        root.addView(switchRow("Number row (1 2 3 ... 0 above the letters)", "number_row", false))
        root.addView(seekRow("Keyboard height", "key_h", 36, 70, 52, " dp"))
        root.addView(label("Theme"))
        root.addView(themeRow())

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

        root.addView(section("06 • RESET"))
        root.addView(card("Reset settings above", "Restores typing and layout defaults.") {
            prefs.edit()
                .remove("vibrate").remove("vibrate_ms").remove("sound").remove("popup")
                .remove("auto_cap").remove("double_space").remove("number_row")
                .remove("key_h").remove("theme")
                .apply()
            recreate()
        })

        root.addView(section("07 • ACCOUNT"))
        root.addView(card("Log out", LicenseLock.email(this)) {
            LicenseLock.logout(this)
            recreate()
        })

        setContentView(scroll)
    }

    // =====================  LOCK FLOW SCREENS  =====================

    private fun setScreen(v: View) {
        setContentView(ScrollView(this).apply {
            background = pageBackground()
            isFillViewport = true
            addView(v)
        })
    }

    private fun column(top: Int = 56) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(top), dp(20), dp(32))
    }

    private fun logo(): View = ImageView(this).apply {
        setImageResource(R.drawable.ic_6r)
        layoutParams = LinearLayout.LayoutParams(dp(96), dp(96)).also {
            it.gravity = Gravity.CENTER_HORIZONTAL
            it.setMargins(0, 0, 0, dp(12))
        }
    }

    private fun centerText(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t
        textSize = size
        gravity = Gravity.CENTER
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun field(hint: String, password: Boolean) = EditText(this).apply {
        this.hint = hint
        setHintTextColor(cMuted)
        setTextColor(Color.WHITE)
        setSingleLine(true)
        inputType = if (password) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        background = glass(16)
        setPadding(dp(16), dp(14), dp(16), dp(14))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).also { it.setMargins(0, dp(6), 0, dp(6)) }
    }

    private fun greenButton(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 17f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(Color.parseColor("#06210F"))
        background = round(cGreen, 16)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(52)
        ).also { it.setMargins(0, dp(8), 0, dp(8)) }
        setOnClickListener { onClick() }
    }

    private fun outlineButton(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 16f
        gravity = Gravity.CENTER
        setTextColor(cAccent)
        background = glass(16)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(50)
        ).also { it.setMargins(0, dp(6), 0, dp(6)) }
        setOnClickListener { onClick() }
    }

    // ---- Splash: logo + name + loading bar, then the next screen ----
    private fun showSplash(next: () -> Unit) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0F0F14"))
        }
        box.addView(logo())
        box.addView(centerText("6R KEYBOARD", 30f, Color.WHITE).apply {
            letterSpacing = 0.12f
            setPadding(0, dp(16), 0, dp(24))
        })
        val track = android.widget.FrameLayout(this).apply {
            background = round(Color.parseColor("#2A2A36"), 3)
            layoutParams = LinearLayout.LayoutParams(dp(240), dp(4))
        }
        val fill = View(this).apply {
            background = round(cAccent, 3)
            layoutParams = android.widget.FrameLayout.LayoutParams(0, dp(4))
        }
        track.addView(fill)
        box.addView(track)
        setContentView(box)
        val anim = android.animation.ValueAnimator.ofInt(0, dp(240))
        anim.duration = 1200
        anim.addUpdateListener {
            val lp = fill.layoutParams
            lp.width = it.animatedValue as Int
            fill.layoutParams = lp
        }
        anim.start()
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (!isFinishing) next()
        }, 1300)
    }

    // ---- Login / Create account ----
    private fun showLogin(signup: Boolean) {
        val box = column()
        box.addView(logo())
        box.addView(centerText("6R DOLLAR", 30f, cAccent, true).apply { letterSpacing = 0.2f })
        box.addView(centerText("6R KEYBOARD", 14f, cMuted).apply { letterSpacing = 0.2f })
        box.addView(centerText(if (signup) "Create account" else "Welcome back", 24f, Color.WHITE, true).apply {
            setPadding(0, dp(28), 0, dp(2))
        })
        box.addView(centerText(if (signup) "Sign up to get started." else "Log in to continue.", 15f, cMuted))

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = glass(24)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.setMargins(0, dp(20), 0, dp(10)) }
        }
        val email = field("Gmail / Email", false)
        val pass = field("Password", true)
        val eye = TextView(this).apply {
            text = "Show password"
            textSize = 13f
            setTextColor(cAccent)
            gravity = Gravity.END
            setPadding(0, dp(2), dp(4), dp(6))
            setOnClickListener {
                val hidden = pass.transformationMethod is PasswordTransformationMethod
                pass.transformationMethod = if (hidden) null else PasswordTransformationMethod.getInstance()
                text = if (hidden) "Hide password" else "Show password"
                pass.setSelection(pass.text.length)
            }
        }
        val status = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#FF8A8A"))
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(4))
        }
        card.addView(email)
        card.addView(pass)
        card.addView(eye)
        card.addView(status)
        card.addView(greenButton(if (signup) "Create account" else "Log in") {
            val em = email.text.toString().trim()
            val pw = pass.text.toString()
            if (!em.contains("@") || pw.length < 6) {
                status.text = "Enter a valid email and a password of 6+ characters."
                return@greenButton
            }
            status.text = "Please wait..."
            val done: (String) -> Unit = { r ->
                runOnUiThread {
                    when (r) {
                        "OK" -> if (LicenseLock.isUnlocked(this)) recreate() else showPlans()
                        "EXISTS" -> status.text = "This email already has an account. Log in instead."
                        "BAD" -> status.text = "Wrong email or password."
                        else -> status.text = "Internet or server problem. Please try again."
                    }
                }
            }
            if (signup) LicenseLock.signup(this, em, pw, done) else LicenseLock.login(this, em, pw, done)
        })
        box.addView(card)
        box.addView(outlineButton(if (signup) "I already have an account" else "Create account") {
            showLogin(!signup)
        })
        box.addView(centerText(
            "6R KEYBOARD is your active keyboard. It stays locked until you are approved. Use another keyboard to type here.",
            14f, cMuted
        ).apply { setPadding(dp(6), dp(20), dp(6), 0) })
        setScreen(box)
    }

    // ---- Plans ----
    private fun showPlans() {
        val box = column(44)
        box.addView(logo())
        box.addView(centerText("Choose your plan", 26f, Color.WHITE, true))
        box.addView(centerText(
            "Every plan runs for $DAYS days. Pay with $PAY_METHOD; the admin approves you after checking your payment screenshot.",
            14f, cMuted
        ))
        box.addView(greenButton("Approval") { requestFreeApproval() })
        box.addView(outlineButton("I have a code") { showCode("") })

        for (pl in PLANS) {
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = glass(24)
                setPadding(dp(18), dp(16), dp(18), dp(12))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).also { it.setMargins(0, dp(8), 0, dp(8)) }
            }
            val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            head.addView(TextView(this).apply {
                text = pl.name
                textSize = 24f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            head.addView(TextView(this).apply {
                text = "Rs ${"%,d".format(pl.price)}"
                textSize = 24f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(cAccent)
            })
            c.addView(head)
            c.addView(TextView(this).apply {
                text = "${pl.devices} device${if (pl.devices > 1) "s" else ""} • $DAYS days"
                textSize = 15f
                setTextColor(cGreen)
                setPadding(0, dp(2), 0, dp(10))
            })
            for (f in FEATURES) c.addView(TextView(this).apply {
                text = "✓  $f"
                textSize = 16f
                setTextColor(Color.WHITE)
                setPadding(0, dp(3), 0, dp(3))
            })
            c.addView(greenButton("Choose ${pl.name}") { showPay(pl) })
            box.addView(c)
        }
        box.addView(outlineButton("Log out (${LicenseLock.email(this)})") {
            LicenseLock.logout(this)
            showLogin(false)
        })
        setScreen(box)
    }

    private fun requestFreeApproval() {
        Toast.makeText(this, "Sending approval request...", Toast.LENGTH_SHORT).show()
        LicenseLock.requestFree(this) { r ->
            runOnUiThread {
                if (r == "SENT") showCode("Approval request sent. When the admin gives you a code, enter it below.")
                else Toast.makeText(this, "Internet or server problem. Please try again.", Toast.LENGTH_LONG).show()
            }
        }
    }

    // ---- Payment ----
    private fun showPay(pl: Plan) {
        shotUri = null
        val box = column(44)
        box.addView(centerText("Pay Rs ${"%,d".format(pl.price)} for ${pl.name}", 24f, Color.WHITE, true))
        box.addView(centerText(
            "${pl.devices} device${if (pl.devices > 1) "s" else ""} • $DAYS days", 15f, cGreen
        ))

        fun info(title: String, value: String, copy: Boolean = false): LinearLayout {
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(6), 0, dp(6))
            }
            val t = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            t.addView(TextView(this).apply { text = title; textSize = 14f; setTextColor(cMuted) })
            t.addView(TextView(this).apply {
                text = value; textSize = 22f; setTextColor(Color.WHITE)
            })
            r.addView(t)
            if (copy) r.addView(TextView(this).apply {
                text = "Copy"
                textSize = 16f
                setTextColor(cAccent)
                setPadding(dp(10), dp(8), dp(4), dp(8))
                setOnClickListener {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("number", value))
                    Toast.makeText(this@MainActivity, "Copied", Toast.LENGTH_SHORT).show()
                }
            })
            return r
        }

        val pay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = glass(24)
            setPadding(dp(18), dp(14), dp(18), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.setMargins(0, dp(16), 0, dp(10)) }
        }
        pay.addView(TextView(this).apply {
            text = PAY_METHOD; textSize = 22f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
        })
        pay.addView(info("Account name", PAY_NAME))
        pay.addView(info("Account number", PAY_NUMBER, true))
        pay.addView(info("Amount", "Rs ${"%,d".format(pl.price)}"))
        box.addView(pay)

        val after = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = glass(24)
            setPadding(dp(18), dp(14), dp(18), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.setMargins(0, dp(6), 0, dp(10)) }
        }
        after.addView(TextView(this).apply {
            text = "After paying"; textSize = 22f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
        })
        after.addView(TextView(this).apply {
            text = "1. Take a screenshot of the successful payment.\n2. Select it below.\n3. Tap Send for approval. The admin will check it and open your access."
            textSize = 15f
            setTextColor(cMuted)
            setPadding(0, dp(6), 0, dp(8))
        })
        val sl = TextView(this).apply {
            text = "No screenshot selected"
            textSize = 13f
            setTextColor(cMuted)
            gravity = Gravity.CENTER
        }
        shotLabel = sl
        after.addView(outlineButton("Select payment screenshot") {
            val i = Intent(Intent.ACTION_GET_CONTENT).apply { type = "image/*" }
            startActivityForResult(i, PICK_SHOT)
        })
        after.addView(sl)
        val status = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#FF8A8A"))
            gravity = Gravity.CENTER
        }
        after.addView(greenButton("Send for approval") {
            val u = shotUri
            if (u == null) {
                status.text = "Select the payment screenshot first."
                return@greenButton
            }
            status.text = "Sending..."
            Thread {
                val b64 = encodeShot(u)
                if (b64 == null) {
                    runOnUiThread { status.text = "Could not read that image. Select it again." }
                } else {
                    LicenseLock.sendPayment(this, pl.name, b64) { r ->
                        runOnUiThread {
                            if (r == "SENT") showCode("Payment sent. After the admin approves, you get a code. Enter it below.")
                            else status.text = "Internet or server problem. Please try again."
                        }
                    }
                }
            }.start()
        })
        after.addView(status)
        box.addView(after)
        box.addView(outlineButton("Back to plans") { showPlans() })
        setScreen(box)
    }

    private fun encodeShot(uri: Uri): String? = try {
        val bmp = BitmapFactory.decodeStream(contentResolver.openInputStream(uri))
        if (bmp == null) null else {
            val s = minOf(1f, 1000f / maxOf(bmp.width, bmp.height))
            val b2 = if (s < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true) else bmp
            val o = ByteArrayOutputStream()
            b2.compress(Bitmap.CompressFormat.JPEG, 70, o)
            Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP)
        }
    } catch (e: Throwable) {
        null
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PICK_SHOT && resultCode == RESULT_OK) {
            shotUri = data?.data
            shotLabel?.text = if (shotUri != null) "Screenshot selected ✓" else "No screenshot selected"
        }
    }

    // ---- Enter code (given by the admin after approval) ----
    private fun showCode(msg: String) {
        val box = column()
        box.addView(logo())
        box.addView(centerText("Enter your code", 26f, Color.WHITE, true))
        if (msg.isNotEmpty()) box.addView(centerText(msg, 15f, cGreen))
        box.addView(centerText("Account: ${LicenseLock.email(this)}\nDevice ID: ${LicenseLock.deviceId(this)}", 13f, cMuted).apply {
            setPadding(0, dp(10), 0, dp(10))
        })
        val codeBox = EditText(this).apply {
            hint = "Enter code here"
            setHintTextColor(cMuted)
            setTextColor(Color.WHITE)
            textSize = 20f
            gravity = Gravity.CENTER
            inputType = InputType.TYPE_CLASS_NUMBER
            background = glass(16)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.setMargins(0, dp(10), 0, dp(6)) }
        }
        val status = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#FF8A8A"))
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(6))
        }
        box.addView(codeBox)
        box.addView(greenButton("Unlock") {
            val c = codeBox.text.toString().trim()
            if (c.isEmpty()) {
                status.text = "Enter the code first."
                return@greenButton
            }
            status.text = "Checking..."
            LicenseLock.verify(this, c) { ok, r ->
                runOnUiThread {
                    if (ok) recreate() else status.text = when (r) {
                        "WAIT" -> "Too many wrong attempts. Try again later."
                        "BLOCKED" -> "This account is blocked."
                        "LIMIT" -> "Device limit of your plan is full."
                        "EXPIRED" -> "Your plan has expired. Choose a plan again."
                        "ERR" -> "Internet or server problem."
                        else -> "Wrong code."
                    }
                }
            }
        })
        box.addView(status)
        box.addView(outlineButton("Back to plans") { showPlans() })
        setScreen(box)
    }

    // =====================  SETTINGS APP HELPERS  =====================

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
