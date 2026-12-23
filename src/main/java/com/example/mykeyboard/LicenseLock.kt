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
    private fun passHash(ctx: Context): String = p(ctx).getString("ph", "") ?: ""
    fun loggedIn(ctx: Context): Boolean = email(ctx).isNotEmpty()
    fun logout(ctx: Context) {
        p(ctx).edit().remove("email").remove("ph").remove("tok").apply()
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

    // Result: OK / EXISTS / ERR
    fun signup(ctx: Context, email: String, pass: String, done: (String) -> Unit) {
        val em = email.trim().lowercase()
        val hash = sha(pass + SALT)
        Thread {
            val r = call("action=signup&email=${enc(em)}&pass=${enc(hash)}")
            if (r == "OK") p(ctx).edit().putString("email", em).putString("ph", hash).apply()
            done(r)
        }.start()
    }

    // Result: OK / BAD / ERR
    // Login ke baad server se poocha jata hai ki account approved hai ya nahi.
    // Approved ho to is mobile par bhi seedha unlock ho jata hai (code ya approval page nahi aata).
    fun login(ctx: Context, email: String, pass: String, done: (String) -> Unit) {
        val em = email.trim().lowercase()
        val hash = sha(pass + SALT)
        Thread {
            val r = call("action=login&email=${enc(em)}&pass=${enc(hash)}")
            if (r == "OK") {
                p(ctx).edit().putString("email", em).putString("ph", hash).apply()
                val q = "action=approved&email=${enc(em)}&device=${enc(deviceId(ctx))}&pass=${enc(hash)}"
                if (call(q) == "OK") {
                    p(ctx).edit().putString("tok", token(ctx)).apply()
                }
            }
            done(r)
        }.start()
    }

    // Approval page ka "Check approval" button: admin ne approve kiya ho to unlock.
    // Result: OK / NO / BLOCKED / EXPIRED / ERR
    fun checkApproved(ctx: Context, done: (String) -> Unit) {
        val q = "action=approved&email=${enc(email(ctx))}&device=${enc(deviceId(ctx))}&pass=${enc(passHash(ctx))}"
        Thread {
            val r = call(q)
            if (r == "OK") p(ctx).edit().putString("tok", token(ctx)).apply()
            done(r)
        }.start()
    }

    // Free "Approval" request (no payment, admin approves). Result: SENT / ERR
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

    // If blocked / expired, the lock comes back
    fun recheck(ctx: Context) {
        if (!isUnlocked(ctx)) return
        val q = "action=check&email=${enc(email(ctx))}&device=${enc(deviceId(ctx))}"
        Thread {
            val r = call(q)
            if (r == "BLOCKED" || r == "EXPIRED") p(ctx).edit().remove("tok").apply()
        }.start()
    }
}
