package com.example.mykeyboard

import android.content.Context
import android.provider.Settings
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

object LicenseLock {
    // Apps Script ka Web app URL yahan paste karna (script ke baad milega)
    const val SCRIPT_URL = "https://script.google.com/macros/s/AKfycbxW4xc5jiH2iBdeasXtFSohN3H46dMmQTd1z2ICfik1393UGTjiJ5Bza8bFpELDd8OV/exec"
    // Koi bhi apna random text
    private const val SALT = "6r-apna-random-text-123"

    private fun p(ctx: Context) = ctx.getSharedPreferences("lic", Context.MODE_PRIVATE)

    fun deviceId(ctx: Context): String =
        Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"

    private fun token(ctx: Context): String {
        val d = MessageDigest.getInstance("SHA-256").digest((deviceId(ctx) + SALT).toByteArray())
        return d.joinToString("") { "%02x".format(it) }
    }

    fun isUnlocked(ctx: Context): Boolean = p(ctx).getString("tok", "") == token(ctx)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun call(query: String): String {
        return try {
            val c = URL("$SCRIPT_URL?$query").openConnection() as HttpURLConnection
            c.connectTimeout = 10000
            c.readTimeout = 15000
            val s = c.inputStream.bufferedReader().use { it.readText() }.trim()
            c.disconnect()
            s
        } catch (e: Exception) {
            "ERR"
        }
    }

    // Aapko email bhejne ki request
    fun requestCode(ctx: Context, done: (String) -> Unit) {
        val id = deviceId(ctx)
        Thread { done(call("action=request&device=${enc(id)}")) }.start()
    }

    // Code check
    fun verify(ctx: Context, code: String, done: (Boolean, String) -> Unit) {
        val id = deviceId(ctx)
        Thread {
            val r = call("action=verify&device=${enc(id)}&code=${enc(code)}")
            if (r == "OK") p(ctx).edit().putString("tok", token(ctx)).apply()
            done(r == "OK", r)
        }.start()
    }

    // Internet ho to check, agar aapne block kiya ho to lock wapas
    fun recheck(ctx: Context) {
        if (!isUnlocked(ctx)) return
        val id = deviceId(ctx)
        Thread {
            if (call("action=check&device=${enc(id)}") == "BLOCKED") {
                p(ctx).edit().remove("tok").apply()
            }
        }.start()
    }
}
