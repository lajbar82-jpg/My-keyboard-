package com.example.mykeyboard
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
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
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

private class KbTheme(
    val name: String,
    val bg: String,
    val letter: String,
    val special: String,
    val divider: String,
    val text: String,
    val accent: String,
    val accentPressed: String,
    val bgName: String = ""      // res/drawable me image ka naam (khali = sirf rang)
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

// Picture ko bina kheenche poori keyboard par fit karta hai (center crop)
private class CropDrawable(private val bmp: android.graphics.Bitmap, private val dim: Int = 0) : Drawable() {
    private val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
    override fun draw(c: android.graphics.Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        val s = maxOf(b.width().toFloat() / bmp.width, b.height().toFloat() / bmp.height)
        val sw = b.width() / s
        val sh = b.height() / s
        val l = (bmp.width - sw) / 2f
        val t = (bmp.height - sh) / 2f
        c.drawBitmap(
            bmp,
            android.graphics.Rect(l.toInt(), t.toInt(), (l + sw).toInt(), (t + sh).toInt()),
            b, paint
        )
        if (dim > 0) c.drawColor(Color.argb(dim, 0, 0, 0))   // text saaf dikhne ke liye halka andhera
    }
    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(cf: android.graphics.ColorFilter?) { paint.colorFilter = cf }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = android.graphics.PixelFormat.OPAQUE
}

// Key ke beech me icon banata hai (gear, shift, delete, globe, smile)
private class IconDrawable(private val kind: Int, private val color: Int, private val sizePx: Int) : Drawable() {
    private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val path = android.graphics.Path()
    override fun getIntrinsicWidth(): Int = sizePx
    override fun getIntrinsicHeight(): Int = sizePx
    override fun draw(c: android.graphics.Canvas) {
        val b = bounds
        if (b.width() <= 0) return
        c.save()
        c.translate(b.left.toFloat(), b.top.toFloat())
        val u = b.width() / 24f
        c.scale(u, u)
        p.color = color
        p.strokeWidth = 1.8f
        p.strokeCap = android.graphics.Paint.Cap.ROUND
        p.strokeJoin = android.graphics.Paint.Join.ROUND
        path.reset()
        when (kind) {
            0 -> {   // gear
                p.style = android.graphics.Paint.Style.STROKE
                c.drawCircle(12f, 12f, 3f, p)
                c.drawLines(floatArrayOf(
                    12f, 2f, 12f, 5f, 12f, 19f, 12f, 22f,
                    2f, 12f, 5f, 12f, 19f, 12f, 22f, 12f,
                    4.9f, 4.9f, 7f, 7f, 17f, 17f, 19.1f, 19.1f,
                    4.9f, 19.1f, 7f, 17f, 17f, 7f, 19.1f, 4.9f
                ), p)
            }
            1, 2 -> {   // shift (2 = caps lock)
                p.style = android.graphics.Paint.Style.FILL
                path.moveTo(12f, 4f); path.lineTo(20f, 13f); path.lineTo(15f, 13f)
                path.lineTo(15f, 18f); path.lineTo(9f, 18f); path.lineTo(9f, 13f)
                path.lineTo(4f, 13f); path.close()
                c.drawPath(path, p)
                if (kind == 2) c.drawRect(9f, 20f, 15f, 21.6f, p)
            }
            3 -> {   // delete
                p.style = android.graphics.Paint.Style.STROKE
                path.moveTo(9f, 6f); path.lineTo(19f, 6f); path.quadTo(21f, 6f, 21f, 8f)
                path.lineTo(21f, 16f); path.quadTo(21f, 18f, 19f, 18f)
                path.lineTo(9f, 18f); path.lineTo(3f, 12f); path.close()
                c.drawPath(path, p)
                c.drawLines(floatArrayOf(12f, 10f, 16f, 14f, 16f, 10f, 12f, 14f), p)
            }
            4 -> {   // globe
                p.style = android.graphics.Paint.Style.STROKE
                c.drawCircle(12f, 12f, 9f, p)
                c.drawOval(android.graphics.RectF(8f, 3f, 16f, 21f), p)
                c.drawLine(3f, 12f, 21f, 12f, p)
            }
            else -> {   // smile
                p.style = android.graphics.Paint.Style.STROKE
                c.drawCircle(12f, 12f, 9f, p)
                path.moveTo(8f, 14f)
                path.cubicTo(9f, 15.6f, 10.4f, 16.5f, 12f, 16.5f)
                path.cubicTo(13.6f, 16.5f, 15f, 15.6f, 16f, 14f)
                c.drawPath(path, p)
                p.style = android.graphics.Paint.Style.FILL
                c.drawCircle(9f, 10f, 1.1f, p)
                c.drawCircle(15f, 10f, 1.1f, p)
            }
        }
        c.restore()
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: android.graphics.ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
}

// Key jis par icon bilkul beech me banta hai
private class IconTextView(ctx: Context) : TextView(ctx) {
    var icon: Drawable? = null
    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val d = icon ?: return
        val w = d.intrinsicWidth
        val h = d.intrinsicHeight
        val l = (width - w) / 2
        val t = (height - h) / 2
        d.setBounds(l, t, l + w, t + h)
        d.draw(canvas)
    }
}

// ---- Emoji ka data (category wise). Jo emoji phone na dikha sake, wo khud hat jate hain ----
private val EMO_SMILEYS = "😀 😃 😄 😁 😆 😅 🤣 😂 🙂 🙃 😉 😊 😇 🥰 😍 🤩 😘 😗 ☺️ 😚 😙 🥲 😋 😛 😜 🤪 😝 🤑 🤗 🤭 🤫 🤔 🤐 🤨 😐 😑 😶 😏 😒 🙄 😬 🤥 😌 😔 😪 🤤 😴 😷 🤒 🤕 🤢 🤮 🤧 🥵 🥶 🥴 😵 🤯 🤠 🥳 🥸 😎 🤓 🧐 😕 😟 🙁 ☹️ 😮 😯 😲 😳 🥺 😦 😧 😨 😰 😥 😢 😭 😱 😖 😣 😞 😓 😩 😫 🥱 😤 😡 😠 🤬 😈 👿 💀 ☠️ 💩 🤡 👹 👺 👻 👽 👾 🤖 😺 😸 😹 😻 😼 😽 🙀 😿 😾 🙈 🙉 🙊 💋 💌 💘 💝 💖 💗 💓 💞 💕 💟 ❣️ 💔 ❤️ 🧡 💛 💚 💙 💜 🤎 🖤 🤍 💯 💢 💥 💫 💦 💨 🕳️ 💣 💬 👁️‍🗨️ 🗨️ 🗯️ 💭 💤"
private val EMO_PEOPLE = "👋 🤚 🖐️ ✋ 🖖 👌 🤌 🤏 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 🖕 👇 ☝️ 👍 👎 ✊ 👊 🤛 🤜 👏 🙌 👐 🤲 🤝 🙏 ✍️ 💅 🤳 💪 🦾 🦿 🦵 🦶 👂 🦻 👃 🧠 🫀 🫁 🦷 🦴 👀 👁️ 👅 👄 👶 🧒 👦 👧 🧑 👱 👨 🧔 👩 🧓 👴 👵 🙍 🙎 🙅 🙆 💁 🙋 🧏 🙇 🤦 🤷 👮 🕵️ 💂 🥷 👷 🤴 👸 👳 👲 🧕 🤵 👰 🤰 🤱 👼 🎅 🤶 🦸 🦹 🧙 🧚 🧛 🧜 🧝 🧞 🧟 💆 💇 🚶 🧍 🧎 🏃 💃 🕺 🕴️ 👯 🧖 🧗 🤺 🏇 ⛷️ 🏂 🏌️ 🏄 🚣 🏊 ⛹️ 🏋️ 🚴 🚵 🤸 🤼 🤽 🤾 🤹 🧘 🛀 🛌 👭 👫 👬 💏 💑 👪 🗣️ 👤 👥 🫂 👣"
private val EMO_ANIMALS = "🐵 🐒 🦍 🦧 🐶 🐕 🦮 🐩 🐺 🦊 🦝 🐱 🐈 🦁 🐯 🐅 🐆 🐴 🐎 🦄 🦓 🦌 🐮 🐂 🐃 🐄 🐷 🐖 🐗 🐽 🐏 🐑 🐐 🐪 🐫 🦙 🦒 🐘 🦏 🦛 🐭 🐁 🐀 🐹 🐰 🐇 🐿️ 🦔 🦇 🐻 🐨 🐼 🦥 🦦 🦨 🦘 🦡 🐾 🦃 🐔 🐓 🐣 🐤 🐥 🐦 🐧 🕊️ 🦅 🦆 🦢 🦉 🦩 🦚 🦜 🐸 🐊 🐢 🦎 🐍 🐲 🐉 🦕 🦖 🐳 🐋 🐬 🐟 🐠 🐡 🦈 🐙 🐚 🐌 🦋 🐛 🐜 🐝 🐞 🦗 🕷️ 🕸️ 🦂 🦟 🦠 💐 🌸 💮 🏵️ 🌹 🥀 🌺 🌻 🌼 🌷 🌱 🌲 🌳 🌴 🌵 🌾 🌿 ☘️ 🍀 🍁 🍂 🍃 🌍 🌎 🌏 🌑 🌒 🌓 🌔 🌕 🌖 🌗 🌘 🌙 🌚 🌛 🌜 ☀️ 🌝 🌞 ⭐ 🌟 🌠 ☁️ ⛅ ⛈️ 🌤️ 🌥️ 🌦️ 🌧️ 🌨️ 🌩️ 🌪️ 🌫️ 🌬️ 🌈 ☂️ ☔ ⚡ ❄️ ☃️ ⛄ ☄️ 🔥 💧 🌊"
private val EMO_FOOD = "🍇 🍈 🍉 🍊 🍋 🍌 🍍 🥭 🍎 🍏 🍐 🍑 🍒 🍓 🥝 🍅 🥥 🥑 🍆 🥔 🥕 🌽 🌶️ 🥒 🥬 🥦 🧄 🧅 🍄 🥜 🌰 🍞 🥐 🥖 🥨 🥯 🥞 🧇 🧀 🍖 🍗 🥩 🥓 🍔 🍟 🍕 🌭 🥪 🌮 🌯 🥙 🧆 🥚 🍳 🥘 🍲 🥣 🥗 🍿 🧈 🧂 🥫 🍱 🍘 🍙 🍚 🍛 🍜 🍝 🍠 🍢 🍣 🍤 🍥 🥮 🍡 🥟 🥠 🥡 🦀 🦞 🦐 🦑 🦪 🍦 🍧 🍨 🍩 🍪 🎂 🍰 🧁 🥧 🍫 🍬 🍭 🍮 🍯 🍼 🥛 ☕ 🍵 🍶 🍾 🍷 🍸 🍹 🍺 🍻 🥂 🥃 🥤 🧃 🧉 🧊 🥢 🍽️ 🍴 🥄"
private val EMO_ACTIVITY = "🎃 🎄 🎆 🎇 🧨 ✨ 🎈 🎉 🎊 🎋 🎍 🎎 🎏 🎐 🎑 🧧 🎀 🎁 🎗️ 🎟️ 🎫 🎖️ 🏆 🏅 🥇 🥈 🥉 ⚽ ⚾ 🥎 🏀 🏐 🏈 🏉 🎾 🥏 🎳 🏏 🏑 🏒 🥍 🏓 🏸 🥊 🥋 🥅 ⛳ ⛸️ 🎣 🤿 🎽 🎿 🛷 🥌 🎯 🪀 🪁 🎱 🔮 🧿 🎮 🕹️ 🎰 🎲 🧩 🧸 ♠️ ♥️ ♦️ ♣️ ♟️ 🃏 🀄 🎴 🎭 🖼️ 🎨 🧵 🧶"
private val EMO_TRAVEL = "🌐 🗺️ 🗾 🧭 🏔️ ⛰️ 🌋 🗻 🏕️ 🏖️ 🏜️ 🏝️ 🏞️ 🏟️ 🏛️ 🏗️ 🧱 🏘️ 🏚️ 🏠 🏡 🏢 🏣 🏤 🏥 🏦 🏨 🏩 🏪 🏫 🏬 🏭 🏯 🏰 💒 🗼 🗽 ⛪ 🕌 🛕 🕍 ⛩️ 🕋 ⛲ ⛺ 🌁 🌃 🏙️ 🌄 🌅 🌆 🌇 🌉 ♨️ 🎠 🎡 🎢 💈 🎪 🚂 🚃 🚄 🚅 🚆 🚇 🚈 🚉 🚊 🚝 🚞 🚋 🚌 🚍 🚎 🚐 🚑 🚒 🚓 🚔 🚕 🚖 🚗 🚘 🚙 🛻 🚚 🚛 🚜 🏎️ 🏍️ 🛵 🦽 🦼 🛺 🚲 🛴 🛹 🚏 🛣️ 🛤️ 🛢️ ⛽ 🚨 🚥 🚦 🛑 🚧 ⚓ ⛵ 🛶 🚤 🛳️ ⛴️ 🛥️ 🚢 ✈️ 🛩️ 🛫 🛬 🪂 💺 🚁 🚟 🚠 🚡 🛰️ 🚀 🛸 🛎️ 🧳 ⌛ ⏳ ⌚ ⏰ ⏱️ ⏲️ 🕰️ 🕛 🕧 🕐 🕜 🕑 🕝 🕒 🕞 🕓 🕟 🕔 🕠 🕕 🕡 🕖 🕢 🕗 🕣 🕘 🕤 🕙 🕥 🕚 🕦"
private val EMO_OBJECTS = "👓 🕶️ 🥽 🥼 🦺 👔 👕 👖 🧣 🧤 🧥 🧦 👗 👘 🥻 🩱 🩲 🩳 👙 👚 👛 👜 👝 🛍️ 🎒 👞 👟 🥾 🥿 👠 👡 🩰 👢 👑 👒 🎩 🎓 🧢 ⛑️ 📿 💄 💍 💎 🔇 🔈 🔉 🔊 📢 📣 📯 🔔 🔕 🎼 🎵 🎶 🎙️ 🎚️ 🎛️ 🎤 🎧 📻 🎷 🎸 🎹 🎺 🎻 🪕 🥁 📱 📲 ☎️ 📞 📟 📠 🔋 🔌 💻 🖥️ 🖨️ ⌨️ 🖱️ 🖲️ 💽 💾 💿 📀 🧮 🎥 🎞️ 📽️ 🎬 📺 📷 📸 📹 📼 🔍 🔎 🕯️ 💡 🔦 🏮 🪔 📔 📕 📖 📗 📘 📙 📚 📓 📒 📃 📜 📄 📰 🗞️ 📑 🔖 🏷️ 💰 💴 💵 💶 💷 💸 💳 🧾 💹 ✉️ 📧 📨 📩 📤 📥 📦 📫 📪 📬 📭 📮 🗳️ ✏️ ✒️ 🖋️ 🖊️ 🖌️ 🖍️ 📝 💼 📁 📂 🗂️ 📅 📆 🗒️ 🗓️ 📇 📈 📉 📊 📋 📌 📍 📎 🖇️ 📏 📐 ✂️ 🗃️ 🗄️ 🗑️ 🔒 🔓 🔏 🔐 🔑 🗝️ 🔨 🪓 ⛏️ ⚒️ 🛠️ 🗡️ ⚔️ 🔫 🏹 🛡️ 🔧 🔩 ⚙️ 🗜️ ⚖️ 🦯 🔗 ⛓️ 🧰 🧲 ⚗️ 🧪 🧫 🧬 🔬 🔭 📡 💉 🩸 💊 🩹 🩺 🚪 🛏️ 🛋️ 🪑 🚽 🚿 🛁 🪒 🧴 🧷 🧹 🧺 🧻 🧼 🧽 🧯 🛒 🚬 ⚰️ ⚱️ 🗿"
private val EMO_SYMBOLS = "🏧 🚮 🚰 ♿ 🚹 🚺 🚻 🚼 🚾 🛂 🛃 🛄 🛅 ⚠️ 🚸 ⛔ 🚫 🚳 🚭 🚯 🚱 🚷 📵 🔞 ☢️ ☣️ ⬆️ ↗️ ➡️ ↘️ ⬇️ ↙️ ⬅️ ↖️ ↕️ ↔️ ↩️ ↪️ ⤴️ ⤵️ 🔃 🔄 🔙 🔚 🔛 🔜 🔝 🛐 ⚛️ 🕉️ ✡️ ☸️ ☯️ ✝️ ☦️ ☪️ ☮️ 🕎 🔯 ♈ ♉ ♊ ♋ ♌ ♍ ♎ ♏ ♐ ♑ ♒ ♓ ⛎ 🔀 🔁 🔂 ▶️ ⏩ ⏭️ ⏯️ ◀️ ⏪ ⏮️ 🔼 ⏫ 🔽 ⏬ ⏸️ ⏹️ ⏺️ ⏏️ 🎦 🔅 🔆 📶 📳 📴 ♀️ ♂️ ⚧️ ✖️ ➕ ➖ ➗ ♾️ ‼️ ⁉️ ❓ ❔ ❕ ❗ 〰️ 💱 💲 ⚕️ ♻️ ⚜️ 🔱 📛 🔰 ⭕ ✅ ☑️ ✔️ ❌ ❎ ➰ ➿ 〽️ ✳️ ✴️ ❇️ ©️ ®️ ™️ #️⃣ *️⃣ 0️⃣ 1️⃣ 2️⃣ 3️⃣ 4️⃣ 5️⃣ 6️⃣ 7️⃣ 8️⃣ 9️⃣ 🔟 🔠 🔡 🔢 🔣 🔤 🅰️ 🆎 🅱️ 🆑 🆒 🆓 ℹ️ 🆔 Ⓜ️ 🆕 🆖 🅾️ 🆗 🅿️ 🆘 🆙 🆚 🈁 🈂️ 🔴 🟠 🟡 🟢 🔵 🟣 🟤 ⚫ ⚪ 🟥 🟧 🟨 🟩 🟦 🟪 🟫 ⬛ ⬜ ◼️ ◻️ ◾ ◽ ▪️ ▫️ 🔶 🔷 🔸 🔹 🔺 🔻 💠 🔘 🔳 🔲"
private val EMO_FLAGS_EXTRA = "🏁 🚩 🎌 🏴 🏳️ 🏳️‍🌈 🏴‍☠️"
private val FLAG_CODES = "PK IN AF AX AL DZ AS AD AO AI AQ AG AR AM AW AU AT AZ BS BH BD BB BY BE BZ BJ BM BT BO BA BW BR IO VG BN BG BF BI KH CM CA CV BQ KY CF TD CL CN CX CC CO KM CG CD CK CR CI HR CU CW CY CZ DK DJ DM DO EC EG SV GQ ER EE SZ ET FK FO FJ FI FR GF PF TF GA GM GE DE GH GI GR GL GD GP GU GT GG GN GW GY HT HN HK HU IS ID IR IQ IE IM IL IT JM JP JE JO KZ KE KI XK KW KG LA LV LB LS LR LY LI LT LU MO MG MW MY MV ML MT MH MQ MR MU YT MX FM MD MC MN ME MS MA MZ MM NA NR NP NL NC NZ NI NE NG NU NF KP MK MP NO OM PW PS PA PG PY PE PH PN PL PT PR QA RE RO RU RW WS SM ST SA SN RS SC SL SG SX SK SI SB SO ZA GS KR SS ES LK BL SH KN LC MF PM VC SD SR SJ SE CH SY TW TJ TZ TH TL TG TK TO TT TN TR TM TC TV UM VI UG UA AE GB US UY UZ VU VA VE VN WF EH YE ZM ZW"

private fun flagOf(cc: String): String {
    val a = 0x1F1E6 + (cc[0] - 'A')
    val b = 0x1F1E6 + (cc[1] - 'A')
    return String(Character.toChars(a)) + String(Character.toChars(b))
}

private fun emojiRawLists(): List<List<String>> {
    fun words(s: String): List<String> = s.split(" ").filter { it.isNotEmpty() }
    val flags = words(EMO_FLAGS_EXTRA) + words(FLAG_CODES).map { flagOf(it) }
    return listOf(
        words(EMO_SMILEYS), words(EMO_PEOPLE), words(EMO_ANIMALS), words(EMO_FOOD),
        words(EMO_ACTIVITY), words(EMO_TRAVEL), words(EMO_OBJECTS), words(EMO_SYMBOLS), flags
    )
}

class MyKeyboardService : InputMethodService(), SpellCheckerSessionListener {
    private var KEY_H = 52      // key height (dp)
    private val V_MARGIN = 3    // vertical gap (dp)
    private val H_MARGIN = 1    // horizontal gap (dp)
    private val STRIP_H = 46    // suggestions strip height (dp)
    private var SHOW_PREVIEW = false   // app ke icon wali settings se "Key popup" ON/OFF

    // ---- Naye settings (app ke icon wale screen se, SharedPreferences "kb") ----
    private var pVibrate = false        // key dabane par vibration
    private var pVibrateMs = 15         // vibration ki taqat (5 se 50 ms)
    private var pSound = false          // key dabane ki awaaz
    private var pAutoCap = true         // sentence ka pehla akshar apne aap bada
    private var pDoubleSpace = true     // double space par full stop
    private var pNumberRow = false      // letters ke upar number row
    private var builtNumberRow = false
    private var vibrator: Vibrator? = null

    // true = send se pehle ke faltu kaam (flush, suggestions) band. Sliders ki delay alag se chalti hai.
    private val FORCE_FAST = true

    // true = alphabet dabate hi usi pal send (accessibility se button dhoondne ka wait nahi).
    // Text commit aur send ek hi InputConnection se jate hain, isliye send hamesha text ke baad hi chalta hai.
    // Agar kisi app me Enter se nayi line ban jaye to us app ke liye false karein.
    private val DIRECT_SEND = true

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

    private var shiftState = 0
    private var page = 0
    private lateinit var root: LinearLayout
    private var lettersView: LinearLayout? = null
    private var numbersView: LinearLayout? = null
    private var emojiView: LinearLayout? = null
    private var settingsView: LinearLayout? = null
    private var emojiCat = 1
    private val emojiTabs = ArrayList<TextView>()
    private var emojiGrid: LinearLayout? = null
    private var emojiScroll: ScrollView? = null
    private var emojiCellH = 0
    @Volatile private var emojiData: List<List<String>>? = null
    private val emojiRaw: List<List<String>> by lazy { emojiRawLists() }
    private val sugViews = ArrayList<TextView>()
    private val letterKeys = ArrayList<Pair<Char, TextView>>()
    private var shiftKey: TextView? = null
    private var shiftKeyOn = false
    private var shiftSig = -1
    private var spellChecker: SpellCheckerSession? = null
    private var currentWord: String = ""
    private var lastSuggestions: List<String> = emptyList()
    private var lastShiftTap = 0L
    private var lastSpaceTime = 0L
    private var preview: PopupWindow? = null
    private var previewTv: TextView? = null
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private fun sp() = getSharedPreferences("kb", Context.MODE_PRIVATE)

    // Send position (har app ke liye alag save hota hai)
    private val posRefresh = ArrayList<() -> Unit>()
    private fun pkgKey(base: String): String =
        base + "_" + (currentInputEditorInfo?.packageName ?: "")

    // ---- Is app ki settings memory me (taake send par disk na padhna pade) ----
    private var cAuto = false
    private var cLetterN = 0       // itne alphabets type hote hi auto send (0 = band)
    private var cDigitN = 0        // itne digits type hote hi auto send (0 = band)
    @Volatile private var cSendHow = 0   // sirf andar ka auto-learning (0 = auto, 1 = button, 2 = enter)
    private var letterCount = 0
    private var digitCount = 0

    // ---- Auto Click Spot (gol icon): sab apps ke liye ek hi jagah ----
    private var spotOn = false
    private var spotMs = 0         // 0 se 300 ms: send trigger ke kitni der baad spot par tap hoga

    @Volatile private var typeSeq = 0          // har type/delete par badhta hai
    @Volatile private var fingersDown = 0
    @Volatile private var lastTouchAt = 0L
    private var spotJobActive = false
    private var spotJobStamp = 0L
    private var spotWant = false
    private var spotExplicit = false     // Send key dabayi: ungli uthte hi bina extra wait ke tap
    private val spotPoll = Runnable { spotStep() }
    private var spotWaitSince = 0L

    private fun trackTouch(ev: MotionEvent) {
        fingersDown = when (ev.actionMasked) {
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> 0
            MotionEvent.ACTION_POINTER_UP -> ev.pointerCount - 1
            else -> ev.pointerCount
        }
        lastTouchAt = SystemClock.uptimeMillis()
    }

    private fun loadAppPrefs() {
        val p = sp()
        cLetterN = p.getInt(pkgKey("cnt_letters"), 0).coerceIn(0, 8)
        cDigitN = p.getInt(pkgKey("cnt_digits"), 0).coerceIn(0, 8)
        cAuto = p.getBoolean(pkgKey("auto_send"), false)
        cSendHow = p.getInt(pkgKey("send_how"), 0).coerceIn(0, 2)
        spotOn = p.getBoolean("spot_on", false)
        spotMs = p.getInt("spot_ms2", 0).coerceIn(0, 300)
        // ---- app ke icon wale screen ki settings ----
        pVibrate = p.getBoolean("vibrate", false)
        pVibrateMs = p.getInt("vibrate_ms", 15).coerceIn(5, 50)
        pSound = p.getBoolean("sound", false)
        SHOW_PREVIEW = p.getBoolean("popup", false)
        pAutoCap = p.getBoolean("auto_cap", true)
        pDoubleSpace = p.getBoolean("double_space", true)
        pNumberRow = p.getBoolean("number_row", false)
    }

    // Key dabane par vibration / awaaz (sirf tab jab app me ON ho)
    @Suppress("DEPRECATION")
    private fun keyFeedback() {
        if (pVibrate) {
            try {
                val v = vibrator ?: (getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator).also { vibrator = it }
                if (v != null) {
                    if (android.os.Build.VERSION.SDK_INT >= 26) {
                        v.vibrate(VibrationEffect.createOneShot(pVibrateMs.toLong(), VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        v.vibrate(pVibrateMs.toLong())
                    }
                }
            } catch (e: Throwable) {
            }
        }
        if (pSound) {
            try {
                (getSystemService(Context.AUDIO_SERVICE) as AudioManager).playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD)
            } catch (e: Throwable) {
            }
        }
    }

    // ---- Auto send (type hote hi / X ms me khud send) ----
    private var autoSendMs = 0            // 0 se 300 ms (0 = turant)
    private var pendingText = false
    private fun autoSendOn(): Boolean = cAuto
    private val autoSendRunnable = Runnable {
        if (pendingText && autoSendOn()) sendMessage()
    }
    private fun cancelAutoSend() {
        mainHandler.removeCallbacks(autoSendRunnable)
    }
    // Delay 0 ho to handler ka ek chakkar bhi nahi, seedha usi waqt send
    private fun scheduleAutoSend() {
        mainHandler.removeCallbacks(autoSendRunnable)
        if (pendingText && autoSendOn()) {
            if (autoSendMs <= 0) autoSendRunnable.run()
            else mainHandler.postDelayed(autoSendRunnable, autoSendMs.toLong())
        }
    }

    private val suggestRunnable = Runnable {
        if (currentWord.isNotEmpty()) {
            try { spellChecker?.getSuggestions(TextInfo(currentWord), 5) } catch (e: Exception) {}
        }
    }

    // ---- Dictionary (assets/words.txt + assets/hinglish.txt): sorted array + binary search ----
    @Volatile private var wordArr: Array<String> = emptyArray()
    @Volatile private var loadingWords = false
    @Volatile private var lastLocalWord = ""
    @Volatile private var lastLocal: List<String> = emptyList()
    private val bg = java.util.concurrent.Executors.newSingleThreadExecutor()
    // Send ka alag thread (suggestions ke kaam se na takraye)
    private val sendExec = java.util.concurrent.Executors.newCachedThreadPool()

    private fun loadWords() {
        if (wordArr.isNotEmpty() || loadingWords) return
        loadingWords = true
        Thread {
            try {
                // Dictionary background me, send/touch ko kabhi na rokay
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                Thread.sleep(250)
                val list = ArrayList<String>(450000)
                for (file in listOf("words.txt", "hinglish.txt")) {
                    try {
                        assets.open(file).bufferedReader().useLines { seq ->
                            for (line in seq) {
                                val w = line.trim().lowercase()
                                if ((w.length >= 2 || w == "a" || w == "i") && w.all { it in 'a'..'z' || it == '\'' }) list.add(w)
                            }
                        }
                    } catch (e: Exception) {
                    }
                }
                list.sort()
                val out = ArrayList<String>(list.size)
                var prev = ""
                for (w in list) { if (w != prev) { out.add(w); prev = w } }
                wordArr = out.toTypedArray()
            } catch (e: Exception) {
            }
            loadingWords = false
        }.start()
    }

    private fun localSuggest(w: String): List<String> {
        if (w.isEmpty()) return emptyList()
        val arr = wordArr
        if (arr.isEmpty()) return emptyList()
        val p = w.lowercase()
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
        return if (w[0].isUpperCase()) best.map { it.replaceFirstChar { c -> c.uppercase() } } else best
    }

    private fun dr(base: Drawable): Drawable =
        base.constantState?.newDrawable() ?: base
    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()
    private fun hexColor(hex: String): Int = Color.parseColor("#$hex")

    // Settings page khule to uska background picture (res/drawable/settings_bg.jpg), warna theme ka rang
    private var bgKey = "#"
    private val bmpCache = HashMap<String, android.graphics.Bitmap>()
    private fun loadBmp(name: String): android.graphics.Bitmap? {
        return try {
            val id = resources.getIdentifier(name, "drawable", packageName)
            if (id == 0) return null
            val o = android.graphics.BitmapFactory.Options()
            o.inJustDecodeBounds = true
            android.graphics.BitmapFactory.decodeResource(resources, id, o)
            var sample = 1
            while (o.outWidth / (sample * 2) >= 1200) sample *= 2
            val o2 = android.graphics.BitmapFactory.Options()
            o2.inSampleSize = sample
            android.graphics.BitmapFactory.decodeResource(resources, id, o2)
        } catch (e: Throwable) {
            null
        }
    }
    private fun applyRootBg(force: Boolean = false) {
        val name = if (page == 3) "settings_bg" else THEMES[curTheme].bgName
        val key = "$name|$curTheme"
        if (!force && key == bgKey) return
        bgKey = key
        if (name.isNotEmpty()) {
            val bmp = bmpCache[name] ?: loadBmp(name)?.also { bmpCache[name] = it }
            if (bmp != null) {
                root.background = CropDrawable(bmp, if (page == 3) 110 else 0)
                return
            }
        }
        root.setBackgroundColor(C_BG)
    }

    private fun applyTheme(idx: Int) {
        curTheme = idx.coerceIn(0, THEMES.size - 1)
        val t = THEMES[curTheme]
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

    override fun onCreateInputView(): View {
        val prefs = sp()
        KEY_H = prefs.getInt("key_h", 52)
        autoSendMs = prefs.getInt("auto_send_ms2", 0).coerceIn(0, 300)
        applyTheme(prefs.getInt("theme", 0))
        loadAppPrefs()
        root = object : LinearLayout(this@MyKeyboardService) {
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                trackTouch(ev)
                val handled = super.dispatchTouchEvent(ev)
                val a = ev.actionMasked
                // Key dabane par vibration / awaaz (key ka kaam pehle, feedback uske baad)
                if ((a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_POINTER_DOWN) && page != 3) keyFeedback()
                return handled
            }
        }
        root.orientation = LinearLayout.VERTICAL
        applyRootBg(true)
        root.isMotionEventSplittingEnabled = true
        root.setPadding(dp(3), dp(2), dp(3), dp(8))
        try { spellChecker?.close() } catch (e: Exception) {}
        try {
            val tsm = getSystemService(TEXT_SERVICES_MANAGER_SERVICE) as TextServicesManager
            spellChecker = tsm.newSpellCheckerSession(null, Locale.ENGLISH, this, true)
        } catch (e: Exception) {
            spellChecker = null
        }
        loadWords()
        loadEmojis()
        build()
        return root
    }

    // ---- Lock: unlock hone tak keyboard type nahi karta (apni app me code daalne ke liye keyboard chalta hai) ----
    private var builtLocked = false

    private fun isLocked(): Boolean =
        !LicenseLock.isUnlocked(this) && currentInputEditorInfo?.packageName != packageName

    private fun buildLockedView(): LinearLayout {
        val rowH = dp(KEY_H + 2 * V_MARGIN)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER
        box.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 4 * rowH + dp(STRIP_H)
        )
        val msg = TextView(this)
        msg.text = "Keyboard locked 🔒\n6r Keyboard app kholkar code daalein"
        msg.textSize = 17f
        msg.setTextColor(C_TEXT)
        msg.gravity = Gravity.CENTER
        msg.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        box.addView(msg)
        fun btn(label: String, blue: Boolean, action: () -> Unit) {
            val b = styledKey(label, 1f, true, 16f)
            if (blue) {
                b.background = dr(dBlue)
                b.setTextColor(Color.WHITE)
            }
            b.layoutParams = LinearLayout.LayoutParams(dp(220), rowH)
            b.setOnClickListener { action() }
            box.addView(b)
        }
        btn("App kholein", true) {
            try {
                val i = android.content.Intent(this, MainActivity::class.java)
                i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(i)
            } catch (e: Exception) {
            }
        }
        btn("Dusra keyboard", false) { switchNextKeyboard() }
        return box
    }

    private fun build() {
        hidePreview()
        applyRootBg(true)
        root.removeAllViews()
        if (isLocked()) {
            builtLocked = true
            lettersView = null
            numbersView = null
            emojiView = null
            settingsView = null
            root.addView(buildLockedView())
            return
        }
        builtLocked = false
        sugViews.clear()
        posRefresh.clear()
        letterKeys.clear()
        shiftKey = null
        shiftKeyOn = false
        shiftSig = -1
        root.addView(buildStrip())
        val l = buildLetters()
        val n = buildNumbers()
        lettersView = l
        numbersView = n
        // Emoji aur Settings page tab banenge jab pehli baar khulenge (keyboard jaldi khulta hai)
        emojiView = null
        settingsView = null
        root.addView(l)
        root.addView(n)
        updateSuggestions(lastSuggestions)
        showPage()
        refreshShift()
    }
    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        loadAppPrefs()
        // Lock ki halat badli (unlock hua ya block hua) to keyboard naye sire se banta hai
        if (::root.isInitialized && isLocked() != builtLocked) build()
        // App ke icon wale screen me theme / height / number row badla ho to keyboard naye sire se banta hai
        if (::root.isInitialized && lettersView != null) {
            val pp = sp()
            val newH = pp.getInt("key_h", 52)
            val newT = pp.getInt("theme", 0).coerceIn(0, THEMES.size - 1)
            if (newH != KEY_H || newT != curTheme || pNumberRow != builtNumberRow) {
                KEY_H = newH
                applyTheme(newT)
                build()
            }
        }
        // Naya text box ho tabhi sab reset. Restart (jaise send ke baad) par ginti, timer, page nahi chhedte.
        if (!restarting) {
            currentWord = ""
            pendingText = false
            letterCount = 0
            digitCount = 0
            cancelAutoSend()
            // App se text padhne (blocking) ki jagah EditorInfo se cursor position lete hain
            shiftState = if (pAutoCap && (info?.initialSelStart ?: 0) <= 0) 1 else 0
            val cls = (info?.inputType ?: 0) and InputType.TYPE_MASK_CLASS
            page = if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE) 1 else 0
        }
        if (::root.isInitialized && lettersView != null) {
            showPage()
            refreshShift()
            if (!restarting) clearSuggestions()
            posRefresh.forEach { it() }
        }
    }
    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onFinishInputView(finishingInput: Boolean) {
        hidePreview()
        // Sirf asli band hone par timer/pending saaf. Send ke baad app sirf input "restart" kare
        // to pending auto send ko mat mitao
        if (finishingInput) {
            pendingText = false
            spotWant = false
            spotJobActive = false
            mainHandler.removeCallbacksAndMessages(null)
        }
        // Keyboard band hote hi spot lock (drag band), taake tap seedha neeche pahunche
        SendAccessibilityService.instance?.let {
            it.setSpotEditable(false)
            if (spotOn) hideSpotIcon(it)
        }
        super.onFinishInputView(finishingInput)
    }
    override fun onDestroy() {
        hidePreview()
        mainHandler.removeCallbacksAndMessages(null)
        try { bg.shutdownNow() } catch (e: Exception) {}
        try { sendExec.shutdownNow() } catch (e: Exception) {}
        spellChecker?.close()
        super.onDestroy()
    }
    private fun showPage() {
        if (page == 2 && emojiView == null) {
            val ev = buildEmoji()
            emojiView = ev
            root.addView(ev)
        }
        if (page == 3 && settingsView == null) {
            val sv = buildSettings()
            settingsView = sv
            root.addView(sv)
        }
        lettersView?.visibility = if (page == 0) View.VISIBLE else View.GONE
        numbersView?.visibility = if (page == 1) View.VISIBLE else View.GONE
        emojiView?.visibility = if (page == 2) View.VISIBLE else View.GONE
        settingsView?.visibility = if (page == 3) View.VISIBLE else View.GONE
        if (page == 2 && emojiCat == 0) showEmojiCat(0)
        applyRootBg()
        syncSpot()
    }

    // Spot dikhana/chhupana. Settings page khuli ho tabhi drag ho sakta hai
    private fun syncSpot() {
        val svc = SendAccessibilityService.instance ?: return
        svc.setSpotVisible(spotOn)
        svc.setSpotEditable(spotOn && page == 3)
        // Settings band (page 3 nahi) to icon nazar nahi aata, par apni jagah par rehta hai aur tap wahin lagta hai
        if (spotOn && page != 3) hideSpotIcon(svc)
    }

    // Icon ko poori tarah transparent karta hai (view hataya nahi jata, isliye tap ki jagah wahi rehti hai)
    private fun hideSpotIcon(svc: SendAccessibilityService) {
        try {
            val f = svc.javaClass.getDeclaredField("spotView")
            f.isAccessible = true
            (f.get(svc) as? View)?.alpha = 0f
        } catch (e: Throwable) {
        }
    }

    private fun refreshShift() {
        val up = shiftState != 0
        for ((c, tv) in letterKeys) {
            val want = if (up) c.uppercaseChar().toString() else c.toString()
            if (tv.text.toString() != want) tv.text = want
        }
        val sk = shiftKey ?: return
        val sig = (if (shiftState == 2) 2 else 0) + (if (up) 1 else 0)
        if (sig != shiftSig) {
            shiftSig = sig
            iconKey(sk, if (shiftState == 2) 2 else 1, if (up) Color.WHITE else C_TEXT)
        }
        if (up != shiftKeyOn) {
            shiftKeyOn = up
            sk.background = dr(if (up) dShiftOn else dSpecial)
        }
    }
    private fun buildStrip(): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(STRIP_H)
        )
        val gear = IconTextView(this)
        gear.icon = IconDrawable(0, C_TEXT, dp(22))
        gear.gravity = Gravity.CENTER
        gear.isHapticFeedbackEnabled = false
        gear.layoutParams = LinearLayout.LayoutParams(dp(48), dp(STRIP_H))
        gear.setOnClickListener {
            cancelAutoSend()
            loadAppPrefs()
            page = 3
            showPage()
            posRefresh.forEach { it() }
        }
        row.addView(gear)
        for (i in 0 until 3) {
            val t = TextView(this)
            t.textSize = 17f
            t.setTextColor(C_TEXT)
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

    // Suggestions ki list: pehle dictionary ke words (prefix), phir spell checker ke. Kam hon to typed word aakhir me
    private fun buildSugList(word: String, local: List<String>, spell: List<String>): List<String> {
        val m = (local.take(2) + spell + local).distinct().filter { it != word }.take(3)
        return when {
            m.isEmpty() -> listOf(word)
            m.size < 3 -> m + word
            else -> m
        }
    }

    // Dictionary ki binary search bahut tez hai, isliye seedha usi waqt suggestions aate hain
    private fun requestSuggestions() {
        val word = currentWord
        val res = localSuggest(word)
        lastLocalWord = word
        lastLocal = res
        updateSuggestions(buildSugList(word, res, emptyList()))
        // Auto send ON ho to spell checker ka extra kaam nahi (send ko jaldi chalne do)
        if (autoSendOn()) return
        mainHandler.removeCallbacks(suggestRunnable)
        mainHandler.postDelayed(suggestRunnable, 80)
    }
    // Alphabets / digits ki set ki hui ginti poori hote hi seedha send
    private fun checkCountSend() {
        val byLetters = cLetterN > 0 && letterCount >= cLetterN
        val byDigits = cDigitN > 0 && digitCount >= cDigitN
        if (byLetters || byDigits) sendMessage()
    }
    private fun pick(w: String) {
        typeSeq++
        val ic = currentInputConnection ?: return
        ic.deleteSurroundingText(currentWord.length, 0)
        ic.commitText("$w ", 1)
        letterCount = (letterCount - currentWord.count { it.isLetter() }).coerceAtLeast(0) + w.count { it.isLetter() }
        currentWord = ""
        pendingText = true
        clearSuggestions()
        checkCountSend()
        scheduleAutoSend()
    }
    override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {
        val info = results?.firstOrNull() ?: return
        val list = mutableListOf<String>()
        for (i in 0 until info.suggestionsCount) list.add(info.getSuggestionAt(i))
        val word = currentWord
        val local = if (lastLocalWord == word) lastLocal else emptyList()
        val out = buildSugList(word, local, list)
        mainHandler.post {
            if (currentWord.isNotEmpty() && currentWord == word) updateSuggestions(out)
        }
    }
    override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) {}

    private fun buildLetters(): LinearLayout {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
        // Number row (app ke icon wali settings se ON ho to letters ke upar 1 2 3 ... 0)
        builtNumberRow = pNumberRow
        if (pNumberRow) {
            box.addView(makeRow { r ->
                for (c in "1234567890") r.addView(charKey(c.toString()))
            })
        }
        box.addView(makeRow { r ->
            for (c in rows[0]) r.addView(letterKey(c))
        })
        box.addView(makeRow { r ->
            r.addView(spacer(0.5f))
            for (c in rows[1]) r.addView(letterKey(c))
            r.addView(spacer(0.5f))
        })
        box.addView(makeRow { r ->
            val s = styledKey("", 1.3f, true, 20f)
            iconKey(s, 1)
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
        box.addView(makeRow { r ->
            r.addView(actionKey("123", 1.3f) { page = 1; showPage() })
            val globe = actionKey("", 1.3f, textSp = 20f) { switchNextKeyboard() }
            globe.setOnLongClickListener {
                showKeyboardPicker()
                true
            }
            iconKey(globe, 4)
            r.addView(globe)
            val emo = actionKey("", 1.1f, textSp = 20f) { page = 2; showPage() }
            iconKey(emo, 5)
            r.addView(emo)
            val space = styledKey("space", 3.2f, false, 16f)
            onPress(space) { spaceAction() }
            r.addView(space)
            r.addView(charKey(".", 0.9f))      // space ke side me dot (.)
            r.addView(sendKey(2.4f))
        })
        return box
    }

    // Send key: touch DOWN par hi chal jata hai (sab se fast)
    private fun sendKey(weight: Float): TextView {
        val t = styledKey("send", weight, true, 16f)
        t.background = dr(dBlue)
        t.setTextColor(Color.WHITE)
        var lastDown = 0L
        t.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    v.isPressed = true
                    val now = SystemClock.uptimeMillis()
                    if (now - lastDown > 40) {   // ek touch par ek hi baar
                        lastDown = now
                        sendMessage(0L)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_UP -> {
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
            val numSpace = styledKey("space", 1f, false, 16f)
            onPress(numSpace) { spaceAction() }
            r.addView(numSpace)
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
    private fun changeHeight(newH: Int) {
        KEY_H = newH.coerceIn(30, 80)
        sp().edit().putInt("key_h", KEY_H).apply()
        build()
        page = 3
        showPage()
        posRefresh.forEach { it() }
    }
    private fun changeTheme(idx: Int) {
        sp().edit().putInt("theme", idx).apply()
        applyTheme(idx)
        build()
        page = 3
        showPage()
        posRefresh.forEach { it() }
    }
    private fun themeSwatch(i: Int): TextView {
        val t = THEMES[i]
        val label = (if (i == curTheme) "✓ " else "") + t.name
        val tv = styledKey(label, 1f, false, 13f)
        tv.background = keyDrawable(hexColor(t.letter), hexColor(t.accent))
        tv.setTextColor(hexColor(t.text))
        tv.setOnClickListener { changeTheme(i) }
        return tv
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

        // ---- Keyboard height ----
        box.addView(label("Keyboard height"))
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

        // ---- Auto Click Spot (gol icon) ----
        box.addView(label("Auto Click Spot (gol icon)"))
        box.addView(makeRow { r ->
            val toggle = styledKey("OFF", 1f, true, 18f)
            val upd: () -> Unit = {
                toggle.text = if (spotOn) "ON" else "OFF"
                toggle.background = dr(if (spotOn) dBlue else dSpecial)
                toggle.setTextColor(if (spotOn) Color.WHITE else C_TEXT)
            }
            upd()
            posRefresh.add(upd)
            toggle.setOnClickListener {
                val newVal = !spotOn
                if (newVal && SendAccessibilityService.instance == null) {
                    Toast.makeText(
                        this,
                        "Pehle Accessibility service chalu karein",
                        Toast.LENGTH_LONG
                    ).show()
                }
                prefs.edit().putBoolean("spot_on", newVal).apply()
                spotOn = newVal
                syncSpot()
                upd()
            }
            r.addView(toggle)
        })
        val spotHint = TextView(this)
        spotHint.text = "ON karke gol icon ko drag karein, jahan Send button hai wahan rakhein"
        spotHint.textSize = 12f
        spotHint.setTextColor(C_TEXT)
        spotHint.gravity = Gravity.CENTER
        spotHint.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(36))
        box.addView(spotHint)
        box.addView(makeRow { r ->
            r.addView(actionKey("Icon ko beech me laayein", 1f, textSp = 14f) {
                SendAccessibilityService.instance?.resetSpot()
            })
        })

        // ---- Spot delay: slider (0 se 300 ms) ----
        val spotText = TextView(this)
        spotText.text = "Spot delay: $spotMs ms"
        spotText.textSize = 20f
        spotText.setTextColor(C_TEXT)
        spotText.gravity = Gravity.CENTER
        spotText.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, rowH)
        box.addView(spotText)

        val spotSeek = SeekBar(this)
        spotSeek.max = 39                                   // 0..10 ms (1-1 step), phir 20..300 ms (10-10 step)
        spotSeek.progress = msToProg(spotMs)
        val accent = hexColor(THEMES[curTheme].accent)
        spotSeek.progressTintList = ColorStateList.valueOf(accent)
        spotSeek.thumbTintList = ColorStateList.valueOf(accent)
        spotSeek.setPadding(dp(18), 0, dp(18), 0)
        spotSeek.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, rowH)
        spotSeek.setOnTouchListener { v, _ ->
            v.parent.requestDisallowInterceptTouchEvent(true)
            false
        }
        spotSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                spotMs = progToMs(progress)
                spotText.text = "Spot delay: $spotMs ms"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {
                sp().edit().putInt("spot_ms2", progress10(sb)).apply()
            }
        })
        box.addView(spotSeek)

        val spotHint2 = TextView(this)
        spotHint2.text = "0 ms = turant tap          300 ms = der se tap"
        spotHint2.textSize = 12f
        spotHint2.setTextColor(C_TEXT)
        spotHint2.gravity = Gravity.CENTER
        spotHint2.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(28))
        box.addView(spotHint2)

        // ---- Auto send ON/OFF ----
        box.addView(label("Auto send (is app ke liye)"))
        box.addView(makeRow { r ->
            val toggle = styledKey("OFF", 1f, true, 18f)
            val upd: () -> Unit = {
                val on = autoSendOn()
                toggle.text = if (on) "ON" else "OFF"
                toggle.background = dr(if (on) dBlue else dSpecial)
                toggle.setTextColor(if (on) Color.WHITE else C_TEXT)
            }
            upd()
            posRefresh.add(upd)
            toggle.setOnClickListener {
                val newVal = !autoSendOn()
                prefs.edit().putBoolean(pkgKey("auto_send"), newVal).apply()
                loadAppPrefs()
                if (!newVal) cancelAutoSend()
                upd()
            }
            r.addView(toggle)
        })

        // ---- Auto send speed: slider (0 se 300 ms) ----
        val msText = TextView(this)
        msText.text = "Speed: $autoSendMs ms"
        msText.textSize = 20f
        msText.setTextColor(C_TEXT)
        msText.gravity = Gravity.CENTER
        msText.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, rowH)
        box.addView(msText)

        val seek = SeekBar(this)
        seek.max = 39                                   // 0..10 ms (1-1 step), phir 20..300 ms (10-10 step)
        seek.progress = msToProg(autoSendMs)
        seek.progressTintList = ColorStateList.valueOf(accent)
        seek.thumbTintList = ColorStateList.valueOf(accent)
        seek.setPadding(dp(18), 0, dp(18), 0)
        seek.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, rowH)
        seek.setOnTouchListener { v, _ ->
            v.parent.requestDisallowInterceptTouchEvent(true)
            false
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                autoSendMs = progToMs(progress)
                msText.text = "Speed: $autoSendMs ms"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {
                sp().edit().putInt("auto_send_ms2", progress10(sb)).apply()
            }
        })
        box.addView(seek)

        val hint = TextView(this)
        hint.text = "0 se 10 ms: 1-1 ka step          phir 10-10 ms          300 ms = dheema"
        hint.textSize = 12f
        hint.setTextColor(C_TEXT)
        hint.gravity = Gravity.CENTER
        hint.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(28))
        box.addView(hint)

        // ---- Itne alphabets / digits par auto send (is app ke liye) ----
        fun countRow(title: String, key: String, unit: String) {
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
        }
        countRow("Alphabets par auto send (1 se 8)", "cnt_letters", "alphabet")
        countRow("Numbers par auto send (1 se 8)", "cnt_digits", "digit")

        // ---- Themes ----
        box.addView(label("Themes"))
        for (start in THEMES.indices step 4) {
            box.addView(makeRow { r ->
                for (i in start until minOf(start + 4, THEMES.size)) r.addView(themeSwatch(i))
            })
        }

        // ---- Accessibility service status ----
        box.addView(label("Accessibility service"))
        val accText = TextView(this)
        accText.textSize = 18f
        accText.setTextColor(C_TEXT)
        accText.gravity = Gravity.CENTER
        accText.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, rowH)
        val accUpd: () -> Unit = {
            accText.text = if (SendAccessibilityService.instance != null) "Chalu hai ✓" else "BAND hai ✗"
        }
        accUpd()
        posRefresh.add(accUpd)
        box.addView(accText)
        box.addView(makeRow { r ->
            r.addView(actionKey("Accessibility settings kholein", 1f, textSp = 14f) {
                try {
                    val it2 = android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    it2.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(it2)
                } catch (e: Exception) {
                }
            })
        })

        scroll.addView(box)

        // ---- Upar ke dono konon par "Made by 6rDOLLAR" ----
        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(24)
        )
        fun credit(text: String, g: Int, w: Float): TextView {
            val tv = TextView(this)
            tv.text = text
            tv.textSize = 10f
            tv.setSingleLine(true)
            tv.setTextColor(C_TEXT)
            tv.alpha = 0.8f
            tv.gravity = g or Gravity.CENTER_VERTICAL
            tv.setPadding(dp(4), 0, dp(4), 0)
            tv.layoutParams = LinearLayout.LayoutParams(0, dp(24), w)
            return tv
        }
        header.addView(credit("Made by 6rDOLLAR", Gravity.START, 1f))
        header.addView(credit("BROTHER 6rCLAIMAX", Gravity.CENTER_HORIZONTAL, 1.2f))
        header.addView(credit("Made by 6rDOLLAR", Gravity.END, 1f))
        outer.addView(header)

        outer.addView(scroll)
        outer.addView(makeRow { r ->
            r.addView(actionKey("Reset", 1f) { changeHeight(52) })
            val done = actionKey("Done", 1f) { page = 0; showPage() }
            done.background = dr(dBlue)
            done.setTextColor(Color.WHITE)
            r.addView(done)
        })
        return outer
    }

    // Slider ki asli (user ne chuni hui) value, FORCE_FAST me bhi save hoti hai taake baad me band karne par wapas mile
    private fun progress10(sb: SeekBar?): Int = progToMs(sb?.progress ?: 0)

    // Slider: 0..10 ms me 1-1 ms ka step, uske baad 20..300 ms me 10-10 ms ka step
    private fun progToMs(p: Int): Int = if (p <= 10) p.coerceAtLeast(0) else ((p - 9) * 10).coerceAtMost(300)
    private fun msToProg(ms: Int): Int = if (ms <= 10) ms.coerceAtLeast(0) else (ms / 10 + 9).coerceAtMost(39)

    // ---- Emoji page: Recent + categories ----
    private fun loadRecents(): List<String> =
        (sp().getString("emoji_recent", "") ?: "").split(" ").filter { it.isNotEmpty() }

    private fun addRecent(e: String) {
        val l = ArrayList<String>(loadRecents())
        l.remove(e)
        l.add(0, e)
        while (l.size > 32) l.removeAt(l.size - 1)
        sp().edit().putString("emoji_recent", l.joinToString(" ")).apply()
    }

    private fun loadEmojis() {
        if (emojiData != null) return
        try {
            bg.execute {
                try {
                    val raw = emojiRaw
                    if (android.os.Build.VERSION.SDK_INT >= 23) {
                        val p = android.graphics.Paint()
                        emojiData = raw.map { cat ->
                            val ok = cat.filter { e -> try { p.hasGlyph(e) } catch (t: Throwable) { true } }
                            if (ok.size >= cat.size / 2) ok else cat
                        }
                    } else {
                        emojiData = raw
                    }
                } catch (t: Throwable) {
                }
            }
        } catch (e: Exception) {
        }
    }

    private fun showEmojiCat(i: Int) {
        emojiCat = i
        val grid = emojiGrid ?: return
        val data = emojiData ?: emojiRaw
        val list = if (i == 0) loadRecents() else data.getOrElse(i - 1) { emptyList() }
        grid.removeAllViews()
        if (list.isEmpty()) {
            val tv = TextView(this)
            tv.text = "Abhi koi recent emoji nahi.\nKoi emoji use karein, yahan aa jayega"
            tv.textSize = 14f
            tv.setTextColor(C_TEXT)
            tv.alpha = 0.7f
            tv.gravity = Gravity.CENTER
            tv.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, emojiCellH * 2
            )
            grid.addView(tv)
        } else {
            for (chunk in list.chunked(8)) {
                grid.addView(makeRow { r ->
                    for (e in chunk) r.addView(emojiKey(e))
                    repeat(8 - chunk.size) {
                        val sp = View(this)
                        sp.layoutParams = LinearLayout.LayoutParams(0, emojiCellH, 1f)
                        r.addView(sp)
                    }
                })
            }
        }
        emojiScroll?.scrollTo(0, 0)
        for ((idx, t) in emojiTabs.withIndex()) {
            val on = idx == i
            t.alpha = if (on) 1f else 0.55f
            t.background = if (on) roundRect(C_SPECIAL, 8) else null
        }
    }

    private fun buildEmoji(): LinearLayout {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val rowH = dp(KEY_H + 2 * V_MARGIN)
        val tabH = dp(40)
        emojiCellH = (3 * rowH - tabH) / 3
        emojiTabs.clear()
        emojiCat = if (loadRecents().isNotEmpty()) 0 else 1

        // Upar: category bar (Recent, Smileys, People, Animals, Food, Activity, Travel, Objects, Symbols, Flags)
        val icons = listOf("🕒", "😀", "👋", "🐻", "🍔", "⚽", "🚗", "💡", "🔣", "🏁")
        box.addView(makeRow { r ->
            for ((i, ic) in icons.withIndex()) {
                val t = TextView(this)
                t.text = ic
                t.textSize = 20f
                t.gravity = Gravity.CENTER
                t.isHapticFeedbackEnabled = false
                t.layoutParams = LinearLayout.LayoutParams(0, tabH, 1f)
                t.setOnClickListener { showEmojiCat(i) }
                emojiTabs.add(t)
                r.addView(t)
            }
        })

        val scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        scroll.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 3 * rowH - tabH
        )
        val grid = LinearLayout(this)
        grid.orientation = LinearLayout.VERTICAL
        scroll.addView(grid)
        box.addView(scroll)
        emojiGrid = grid
        emojiScroll = scroll

        box.addView(makeRow { r ->
            r.addView(actionKey("abc", 1.5f) { page = 0; showPage() })
            val space = styledKey("space", 5f, false, 16f)
            onPress(space) { spaceAction() }
            r.addView(space)
            r.addView(deleteKey(1.5f))
        })
        showEmojiCat(emojiCat)
        return box
    }

    // Emoji: ungli uthne par type hota hai (scroll karte waqt galti se type nahi hota) aur Recent me jud jata hai
    private fun emojiKey(e: String): TextView {
        val t = TextView(this)
        t.text = e
        t.textSize = 26f
        t.gravity = Gravity.CENTER
        t.isHapticFeedbackEnabled = false
        t.layoutParams = LinearLayout.LayoutParams(0, emojiCellH, 1f)
        val sl = StateListDrawable()
        sl.addState(intArrayOf(android.R.attr.state_pressed), roundRect(C_SPECIAL, 8))
        sl.addState(intArrayOf(), android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        t.background = sl
        t.setOnClickListener {
            type(e)
            addRecent(e)
            scheduleAutoSend()
        }
        return t
    }
    private fun showKeyboardPicker() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showInputMethodPicker()
    }
    // Seedha agle keyboard par (picker ke bina) - tez aur smooth
    private fun switchNextKeyboard() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 28 && switchToNextInputMethod(false)) return
        } catch (e: Exception) {
        }
        showKeyboardPicker()
    }
    private fun makeRow(fill: (LinearLayout) -> Unit): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.isBaselineAligned = false      // alag font size ki keys upar-neeche na hon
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
    private fun iconKey(t: TextView, kind: Int, color: Int = C_TEXT) {
        (t as? IconTextView)?.let {
            it.icon = IconDrawable(kind, color, dp(22))
            it.invalidate()
        }
    }
    private fun styledKey(label: String, weight: Float, special: Boolean, textSp: Float): TextView {
        val t = IconTextView(this)
        t.text = label
        t.textSize = textSp
        t.setTextColor(C_TEXT)
        t.gravity = Gravity.CENTER
        t.isHapticFeedbackEnabled = false
        t.background = dr(if (special) dSpecial else dLetter)
        t.layoutParams = LinearLayout.LayoutParams(0, dp(KEY_H + 2 * V_MARGIN), weight)
        return t
    }
    // Key dabate hi (DOWN par) kaam karti hai, ungli hatane ka intezaar nahi
    private fun onPress(t: TextView, action: () -> Unit) {
        t.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    action()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.isPressed = false
            }
            true
        }
    }
    private fun actionKey(
        label: String, weight: Float, special: Boolean = true,
        textSp: Float = 16f, action: () -> Unit
    ): TextView {
        val t = styledKey(label, weight, special, textSp)
        t.setOnClickListener { action() }
        return t
    }
    // Key dabate hi type hota hai. Ginti poori ho to turant send. Auto send press par hi shuru.
    private fun charKey(label: String, weight: Float = 1f, onTyped: () -> Unit = {}): TextView {
        val t = styledKey(label, weight, false, 30f)
        t.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    cancelAutoSend()
                    val txt = (v as TextView).text.toString()
                    if (SHOW_PREVIEW) {
                        showPreview(v, txt)
                    } else {
                        type(txt)
                        onTyped()
                        checkCountSend()
                        scheduleAutoSend()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    if (SHOW_PREVIEW) {
                        hidePreview()
                        type((v as TextView).text.toString())
                        onTyped()
                        checkCountSend()
                        scheduleAutoSend()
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
        typeSeq++
        currentInputConnection?.commitText(s, 1)
        pendingText = true
        if (s.length == 1) {
            if (s[0].isLetter()) letterCount++
            else if (s[0].isDigit()) digitCount++
        }
        if (autoSendOn() && FORCE_FAST) {
            currentWord = ""
        } else if (s.length == 1 && (s[0].isLetter() || s[0] == '\'')) {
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
        if (pDoubleSpace && now - lastSpaceTime < 400 && before.length == 2 && before[1] == ' ' && before[0].isLetterOrDigit()) {
            typeSeq++
            ic.deleteSurroundingText(1, 0)
            ic.commitText(". ", 1)
            pendingText = true
            currentWord = ""
            clearSuggestions()
        } else {
            type(" ")
        }
        lastSpaceTime = now
        if (shiftState == 0 && pAutoCap) {
            val b2 = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
            if (b2.length == 2 && b2[1] == ' ' && b2[0] in ".!?") {
                shiftState = 1
                refreshShift()
            }
        }
        scheduleAutoSend()
    }
    private fun deleteKey(weight: Float): TextView {
        val t = styledKey("", weight, true, 20f)
        iconKey(t, 3)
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
                    delay = 100L
                    count = 0
                    deleteChars(1)
                    mainHandler.postDelayed(repeat, delay)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    mainHandler.removeCallbacks(repeat)
                    scheduleAutoSend()
                }
            }
            true
        }
        return t
    }
    private fun deleteChars(n: Int) {
        typeSeq++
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
        if (before.isEmpty()) {
            pendingText = false          // text khali ho gaya, auto send ke liye kuch nahi bacha
            if (shiftState == 0 && pAutoCap) {
                shiftState = 1
                refreshShift()
            }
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

    // Send ka tareeka. Send key, auto send aur alphabet/digit count send, teeno yahin se guzarte hain.
    // 0) Auto Click Spot ON ho to: gol icon ki jagah par seedha tap
    // 1) Warna: text box ka apna SEND action ya accessibility band -> turant
    // 2) Warna accessibility se Send button; na mile to jaldi Enter
    // 3) Kaunsa tareeka chala wo is app ke liye yaad rakhta hai

    // Ek chhota sawal app se: jawab aate hi pakka ho jata hai ke akshar app me pahunch chuka (background thread par chalta hai)
    private fun flushToApp() {
        try { currentInputConnection?.getTextBeforeCursor(1, 0) } catch (e: Exception) {}
    }

    // ---- Spot send: touch hote hi turant tap (ungli ka intezaar nahi) ----
    private fun startSpotSend(delayMs: Long, explicit: Boolean) {
        val now = SystemClock.uptimeMillis()
        spotWant = true
        if (explicit) spotExplicit = true
        spotWaitSince = now
        if (spotJobActive && now - spotJobStamp < 3000L) return   // chal rahe kaam ko hi nayi request mil jati hai
        spotJobActive = true
        spotJobStamp = now
        val go = Runnable {
            mainHandler.removeCallbacks(spotPoll)
            if (delayMs <= 0L) spotStep() else mainHandler.postDelayed(spotPoll, delayMs)
        }
        val ic = currentInputConnection
        if (explicit || ic == null || FORCE_FAST) { go.run(); return }
        // Akshar app tak pahunch gaya ye pakka karne ka sawal alag thread par, jawab aate hi sab se aage tap
        try {
            sendExec.execute {
                try { ic.getTextBeforeCursor(1, 0) } catch (e: Exception) {}
                mainHandler.postAtFrontOfQueue(go)
            }
        } catch (e: Exception) {
            go.run()
        }
    }

    private fun spotStep() {
        val s = SendAccessibilityService.instance
        if (!spotWant || s == null || !s.hasSpot()) {
            spotWant = false
            spotExplicit = false
            spotJobActive = false
            return
        }
        spotJobStamp = SystemClock.uptimeMillis()
        // Ungli rakhi ho ya hati ho, koi intezaar nahi: turant tap
        spotWant = false
        spotExplicit = false
        val seq = typeSeq
        s.tapSpot(0L)
        checkSpotLater(seq)
        finishSpot()
    }

    // Safety: tap cancel ho gaya (text abhi bhi pada hai) to sirf ek baar chupchap dobara tap.
    // Agar send ho gaya ya user ne kuch naya type kiya to kuch nahi karta.
    private fun checkSpotLater(seq: Int) {
        val ic = currentInputConnection ?: return
        mainHandler.postDelayed({
            if (typeSeq == seq) {
                try {
                    sendExec.execute {
                        val left = try { ic.getTextBeforeCursor(1, 0) } catch (e: Exception) { null }
                        val right = try { ic.getTextAfterCursor(1, 0) } catch (e: Exception) { null }
                        val notEmpty = (left?.isNotEmpty() == true) || (right?.isNotEmpty() == true)
                        if (notEmpty) {
                            mainHandler.postAtFrontOfQueue {
                                val s2 = SendAccessibilityService.instance
                                if (typeSeq == seq && s2 != null && s2.hasSpot()) s2.tapSpot(0L)
                            }
                        }
                    }
                } catch (e: Exception) {
                }
            }
        }, 120L)
    }

    private fun finishSpot() {
        if (spotWant) {
            spotWaitSince = SystemClock.uptimeMillis()
            mainHandler.postAtFrontOfQueue { spotStep() }
        } else {
            spotJobActive = false
        }
    }

    private fun sendMessage(delayMs: Long = 25L) {
        val explicit = delayMs == 0L
        // Sirf 1 akshar/digit type hua ho to app ka Send button abhi dikha hi nahi hota,
        // isliye aise me thoda zyada koshish karte hain
        val tiny = !explicit && (letterCount + digitCount) <= 1
        // ---- Auto Click Spot ----
        if (spotOn) {
            val s = SendAccessibilityService.instance
            if (s != null && s.hasSpot()) {
                cancelAutoSend()
                startSpotSend(spotMs.toLong(), explicit)
                pendingText = false
                afterSend()
                return
            }
        }

        val hadText = pendingText
        cancelAutoSend()
        pendingText = false
        val svc = SendAccessibilityService.instance
        val how = cSendHow
        if (DIRECT_SEND || how == 2 || svc == null || editorAction() == EditorInfo.IME_ACTION_SEND) {
            sendByEditorAction()
            afterSend()
            return
        }
        afterSend()
        val pkg = currentInputEditorInfo?.packageName ?: ""
        val fallbackDone = java.util.concurrent.atomic.AtomicBoolean(false)
        // Khali text par Enter nahi bhejte (warna nayi line ban jati), par Send key dabane par hamesha
        val mayEnter = explicit || hadText
        val fallback = Runnable {
            if (mayEnter && fallbackDone.compareAndSet(false, true)) sendByEditorAction()
        }
        // App atak jaye to itne ms baad Enter (jis app me button chal chuka, wahan zyada intezaar)
        val budget = if (how == 1) 1200L else if (explicit) 200L else if (tiny) 500L else 200L
        mainHandler.postDelayed(fallback, budget)
        val maxTries = if (tiny) 25 else if (delayMs > 0) 14 else 8
        try {
            sendExec.execute {
                // Flush ab main thread ko block nahi karta
                if (!explicit && !FORCE_FAST) flushToApp()
                var ok = false
                var tries = 0
                while (!ok && tries < maxTries) {
                    tries++
                    ok = svc.clickSend(tries == maxTries)
                    if (!ok && tries < maxTries) {
                        try { Thread.sleep(3) } catch (e: Exception) {}
                    }
                }
                mainHandler.removeCallbacks(fallback)
                learnSend(pkg, ok, tiny)
                if (!ok) mainHandler.postAtFrontOfQueue(fallback)
            }
        } catch (e: Exception) {
            mainHandler.removeCallbacks(fallback)
            mainHandler.postAtFrontOfQueue(fallback)
        }
    }

    // Is app me kaunsa tareeka chala, yaad rakhta hai (agli baar seedha tez tareeke se)
    private fun learnSend(pkg: String, accOk: Boolean, tiny: Boolean = false) {
        try {
            if (!accOk && tiny) return      // 1 akshar par button der se aata hai, ise "button nahi mila" na samjhein
            val p = sp()
            val howKey = "send_how_$pkg"
            val failKey = "send_fail_$pkg"
            if (p.getInt(howKey, 0) != 0) return
            val e = p.edit()
            if (accOk) {
                e.putInt(howKey, 1).putInt(failKey, 0)
            } else {
                val f = p.getInt(failKey, 0) + 1
                e.putInt(failKey, f)
                if (f >= 2) e.putInt(howKey, 2)
            }
            e.apply()
            if ((currentInputEditorInfo?.packageName ?: "") == pkg) {
                cSendHow = p.getInt(howKey, 0)
            }
        } catch (ex: Exception) {
        }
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
        shiftState = if (pAutoCap) 1 else 0
        // Keys ka text badalna (26 views) tap ke baad karte hain, taake send pehle chale
        mainHandler.post {
            clearSuggestions()
            refreshShift()
        }
    }
}
