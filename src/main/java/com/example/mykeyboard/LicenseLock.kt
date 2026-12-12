package com.example.mykeyboard

import android.content.Context
import android.provider.Settings
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

object LicenseLock {
    // NAYA Apps Script deploy karne ke baad uska Web app URL yahan paste karna
    const val SCRIPT_URL = "https://script.google.com/macros/s/AKfycbxddJIDxgx8dU730ujiegqJn5dz-wgdL7CTuuqEv0SSlA9H6kRAQrDxhcekBOYUBIe_2g/exec"
    private const val SALT = "6r-apna-random-text-123"

    private fun p(ctx: Context) = ctx.getSharedPreferences("lic", Context.MODE_PRIVATE)

    fun deviceId(ctx: Context): String =
        Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"

    private fun sha(s: String): String {
        val d = MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
        return d.joinToString("") { "%02x".format(it) }
    }

    private fun token(ctx: Context): String = sha(deviceId(ctx) + SALT)

    fun isUnlocked(ctx: Context): Boolean = p(ctx).getString("tok", "") == token(ctx)

    // ---- Account (email) ----
    fun email(ctx: Context): String = p(ctx).getString("email", "") ?: ""
    fun loggedIn(ctx: Context): Boolean = email(ctx).isNotEmpty()
    fun logout(ctx: Context) {
        p(ctx).edit().remove("email").remove("tok").apply()
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun call(query: String): String {
        return try {
            val c = URL("$SCRIPT_URL?$query").openConnection() as HttpURLConnection
            c.connectTimeout = 10000
            c.readTimeout = 20000
            val s = c.inputStream.bufferedReader().use { it.readText() }.trim()
            c.disconnect()
            s
        } catch (e: Exception) {
            "ERR"
        }
    }

    // POST (used for the payment screenshot, it is too big for a URL)
    private fun post(params: Map<String, String>): String {
        return try {
            val body = params.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }
            val c = URL(SCRIPT_URL).openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 15000
            c.readTimeout = 40000
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.outputStream.use { it.write(body.toByteArray()) }
            val s = c.inputStream.bufferedReader().use { it.readText() }.trim()
            c.disconnect()
            s
        } catch (e: Exception) {
            "ERR"
        }
    }

    // Result: OK / EXISTS / ERR
    fun signup(ctx: Context, email: String, pass: String, done: (String) -> Unit) {
        val em = email.trim().lowercase()
        Thread {
            val r = call("action=signup&email=${enc(em)}&pass=${enc(sha(pass + SALT))}")
            if (r == "OK") p(ctx).edit().putString("email", em).apply()
            done(r)
        }.start()
    }

    // Result: OK / BAD / ERR
    fun login(ctx: Context, email: String, pass: String, done: (String) -> Unit) {
        val em = email.trim().lowercase()
        Thread {
            val r = call("action=login&email=${enc(em)}&pass=${enc(sha(pass + SALT))}")
            if (r == "OK") p(ctx).edit().putString("email", em).apply()
            done(r)
        }.start()
    }

    // Paid plan: screenshot (base64 jpg) goes to the admin. Result: SENT / ERR
    fun sendPayment(ctx: Context, plan: String, shotB64: String, done: (String) -> Unit) {
        val m = mapOf(
            "action" to "pay", "email" to email(ctx), "device" to deviceId(ctx),
            "plan" to plan, "shot" to shotB64
        )
        Thread { done(post(m)) }.start()
    }

    // Free "Approval" request (no payment, admin gives the code). Result: SENT / ERR
    fun requestFree(ctx: Context, done: (String) -> Unit) {
        val q = "action=free&email=${enc(email(ctx))}&device=${enc(deviceId(ctx))}"
        Thread { done(call(q)) }.start()
    }

    // Code check. Result: OK / WRONG / WAIT / BLOCKED / LIMIT / EXPIRED / ERR
    fun verify(ctx: Context, code: String, done: (Boolean, String) -> Unit) {
        val q = "action=verify&email=${enc(email(ctx))}&device=${enc(deviceId(ctx))}&code=${enc(code)}"
        Thread {
            val r = call(q)
            if (r == "OK") p(ctx).edit().putString("tok", token(ctx)).apply()
            done(r == "OK", r)
        }.start()
    }

    // If blocked / expired / device removed, the lock comes back
    fun recheck(ctx: Context) {
        if (!isUnlocked(ctx)) return
        val q = "action=check&email=${enc(email(ctx))}&device=${enc(deviceId(ctx))}"
        Thread {
            val r = call(q)
            if (r == "BLOCKED" || r == "EXPIRED") p(ctx).edit().remove("tok").apply()
        }.start()
    }
}
