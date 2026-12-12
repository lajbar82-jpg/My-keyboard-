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
import android.os.Bundle
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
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
    val bgName: String = ""      // image name in res/drawable (empty = color only)
)

private val THEMES = listOf(
    KbTheme("Dark",     "2A2A2C", "636366", "424245", "55555A", "FFFFFF", "0A84FF", "0063CC"),
    KbTheme("Light",    "D1D3D9", "FFFFFF", "AEB3BE", "B0B3B8", "000000", "0A84FF", "0063CC"),
    KbTheme("AMOLED",   "000000", "2C2C2E", "1C1C1E", "333333", "FFFFFF", "30D158", "248A3D"),
    KbTheme("Ocean",    "0D1B2A", "1B3A5C", "14283F", "2A4A6B", "E0F1FF", "00B4D8", "0090AD"),
    KbTheme("Purple",   "1E1033", "4A2C7A", "33205A", "5B3C8C", "FFFFFF", "C77DFF", "9D4EDD"),
    KbTheme("Forest",   "14231A", "2F5D3F", "1F3A2A", "3C6B4B", "EAFBEA", "52B788", "40916C"),
    KbTheme("Rose",     "3A1C2B", "7A3B5A", "5A2A43", "8C4A6B", "FFFFFF", "FF4D8D", "D63A75"),
    KbTheme("Sunset",   "2B1810", "6B3A22", "4A2616", "7D4A30", "FFF1E6", "FF9F1C", "D98200"),
    KbTheme("Neon",     "140D2E", "3A2A6B", "261A4A", "5B3C8C", "FFFFFF", "C77DFF", "9D4EDD")
)

// Neon Glass = default theme (last one in the list)
private const val DEFAULT_THEME = 8

// Delay choices used by every speed selector: 1..20 ms (step 1), then 30..300 ms (step 10)
private val SPEEDS: List<Int> = (1..20).toList() + (30..300 step 10).toList()

private fun nearestSpeedIndex(ms: Int): Int =
    SPEEDS.indices.minByOrNull { Math.abs(SPEEDS[it] - ms) } ?: 0

// Draws a picture over the whole keyboard without stretching it (center crop)
private class CropDrawable(private val bmp: android.graphics.Bitmap, private val dim: Int = 0) : Drawable() {
    private val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
    private val src = android.graphics.Rect()      // reused every draw (no new objects while drawing = smooth on low devices)
    override fun draw(c: android.graphics.Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        val s = maxOf(b.width().toFloat() / bmp.width, b.height().toFloat() / bmp.height)
        val sw = b.width() / s
        val sh = b.height() / s
        val l = (bmp.width - sw) / 2f
        val t = (bmp.height - sh) / 2f
        src.set(l.toInt(), t.toInt(), (l + sw).toInt(), (t + sh).toInt())
        c.drawBitmap(bmp, src, b, paint)
        if (dim > 0) c.drawColor(Color.argb(dim, 0, 0, 0))   // slight dark layer so text stays readable
    }
    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(cf: android.graphics.ColorFilter?) { paint.colorFilter = cf }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = android.graphics.PixelFormat.OPAQUE
}

// Draws an icon in the middle of a key (gear, shift, delete, globe, smile, mic)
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
            6 -> {   // mic (voice typing)
                p.style = android.graphics.Paint.Style.STROKE
                c.drawRoundRect(android.graphics.RectF(8.5f, 2.5f, 15.5f, 14f), 3.5f, 3.5f, p)
                c.drawArc(android.graphics.RectF(5f, 6f, 19f, 19f), 0f, 180f, false, p)
                c.drawLine(12f, 19f, 12f, 22f, p)
                c.drawLine(9f, 22f, 15f, 22f, p)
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

// A key that draws its icon exactly in the center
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

// Round ON/OFF switch used in the settings menu
private class PillSwitch(ctx: Context) : View(ctx) {
    var on: Boolean = false
        set(v) { field = v; invalidate() }
    private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c: android.graphics.Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        p.color = if (on) Color.parseColor("#C77DFF") else Color.parseColor("#3A2F5C")
        c.drawRoundRect(0f, 0f, w, h, h / 2f, h / 2f, p)
        p.color = Color.WHITE
        val r = h / 2f - 3f * resources.displayMetrics.density
        c.drawCircle(if (on) w - h / 2f else h / 2f, h / 2f, r, p)
    }
}

// ---- Emoji data (by category). Emoji the phone cannot show are removed automatically ----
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
    private var SHOW_PREVIEW = false   // "Key popup" ON/OFF from the app settings

    // ---- Settings from the app screen (SharedPreferences "kb") ----
    private var pVibrate = false        // vibrate on key press
    private var pVibrateMs = 15         // vibration strength (5 to 50 ms)
    private var pSound = false          // key press sound
    private var pAutoCap = true         // capitalize first letter of a sentence
    private var pDoubleSpace = true     // double space inserts a full stop
    private var pNumberRow = false      // number row above the letters
    private var builtNumberRow = false
    private var vibrator: Vibrator? = null

    // ---- Menu features ----
    private var pNumsOn = false         // Auto Nums
    private var pNumsN = 4              // digits before auto send (1 to 8)
    private var pNumsMs = 1             // delay after the digits (ms)
    private var pAlphaOn = false        // Auto Alpha
    private var pAlphaN = 4             // letters before auto send (1 to 8)
    private var pAlphaMs = 1            // delay after the letters (ms)
    private var pWordsOn = false        // Auto Words
    private var pIphone = true          // iPhone drop: true = bottom key sends, false = it is Enter
    private var pNewKb = false          // New Keyboard (numeric layout)
    private var pVoiceOn = false        // Voice Typing ON/OFF (mic key shows only when ON)
    private var pVoiceSpace = true      // Space ON = normal spaces, Space OFF = voice text without any space
    private var builtIphone = true
    private var builtNewKb = false
    private var builtVoice = false
    private var menuSub = 0             // 0 = main menu, 1 nums, 2 alpha, 3 words, 4 speed, 5 keyboard settings, 6 voice typing
    private var awBuf = ""              // letters typed since the last space (for Auto Words)

    // true = skip extra work (flush, suggestions) before send.
    private val FORCE_FAST = true

    // true = send immediately when the count is reached (no waiting to find the button via accessibility).
    // Text commit and send use the same InputConnection, so send always runs after the text.
    // If Enter creates a new line in some app, set this to false for that app.
    private val DIRECT_SEND = true

    // ---- Theme colors ----
    private var curTheme = DEFAULT_THEME
    private var C_BG = Color.parseColor("#2A2A2C")
    private var C_LETTER = Color.parseColor("#636366")
    private var C_SPECIAL = Color.parseColor("#424245")
    private var C_DIVIDER = Color.parseColor("#55555A")
    private var C_TEXT = Color.WHITE
    private lateinit var dLetter: Drawable
    private lateinit var dSpecial: Drawable
    private lateinit var dBlue: Drawable
    private lateinit var dShiftOn: Drawable

    // ---- Menu colors ----
    private val M_BG = Color.parseColor("#140D2E")
    private val M_CARD = Color.parseColor("#2A1F4D")
    private val M_CARD2 = Color.parseColor("#3A2F5C")
    private val M_GREEN = Color.parseColor("#C77DFF")
    private val M_MUTED = Color.parseColor("#B9A7E0")
    private val MP = LinearLayout.LayoutParams.MATCH_PARENT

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
    private val micKeys = ArrayList<TextView>()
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

    // Refresh callbacks for the settings page
    private val posRefresh = ArrayList<() -> Unit>()
    private fun pkgKey(base: String): String =
        base + "_" + (currentInputEditorInfo?.packageName ?: "")

    // ---- Settings of the current app kept in memory (so send never reads the disk) ----
    private var cAuto = false
    private var cLetterN = 0       // auto send after this many letters (0 = off)
    private var cDigitN = 0        // auto send after this many digits (0 = off)
    @Volatile private var cSendHow = 0   // internal auto-learning only (0 = auto, 1 = button, 2 = enter)
    private var letterCount = 0
    private var digitCount = 0

    // ---- Auto Click Spot (round icon): one position for all apps ----
    private var spotOn = false
    private var spotMs = 0         // delay between the send trigger and the tap on the spot
    private var spotRetryOn = true // Spot retry ON/OFF (second tap if text is still there)
    private var spotRetryMs = 120  // Spot retry delay after the first tap (1 to 120 ms)

    @Volatile private var typeSeq = 0          // increases on every type/delete
    @Volatile private var fingersDown = 0
    @Volatile private var lastTouchAt = 0L
    private var spotJobActive = false
    private var spotJobStamp = 0L
    private var spotWant = false
    private var spotExplicit = false     // Send key pressed: tap right away without extra waiting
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
        // Auto Words: apne (custom) words bhi load karo
        AutoWords.init(this)
        cAuto = p.getBoolean(pkgKey("auto_send"), false)
        cSendHow = p.getInt(pkgKey("send_how"), 0).coerceIn(0, 2)
        spotOn = p.getBoolean("spot_on", false)
        spotMs = p.getInt("spot_ms2", 0).coerceIn(0, 300)
        spotRetryOn = p.getBoolean("spot_retry_on", true)
        spotRetryMs = p.getInt("spot_retry_ms", 120).coerceIn(1, 120)
        // ---- app screen settings ----
        pVibrate = p.getBoolean("vibrate", false)
        pVibrateMs = p.getInt("vibrate_ms", 15).coerceIn(5, 50)
        pSound = p.getBoolean("sound", false)
        SHOW_PREVIEW = p.getBoolean("popup", false)
        pAutoCap = p.getBoolean("auto_cap", true)
        pDoubleSpace = p.getBoolean("double_space", true)
        pNumberRow = p.getBoolean("number_row", false)
        // ---- menu features ----
        pNumsOn = p.getBoolean("nums_on", false)
        pNumsN = p.getInt("nums_n", 4).coerceIn(1, 8)
        pNumsMs = p.getInt("nums_ms", 1).coerceIn(1, 300)
        pAlphaOn = p.getBoolean("alpha_on", false)
        pAlphaN = p.getInt("alpha_n", 4).coerceIn(1, 8)
        pAlphaMs = p.getInt("alpha_ms", 1).coerceIn(1, 300)
        pWordsOn = p.getBoolean("words_on", false)
        pIphone = p.getBoolean("iphone_drop", true)
        pNewKb = p.getBoolean("new_kb", false)
        pVoiceOn = p.getBoolean("voice_on", false)
        pVoiceSpace = p.getBoolean("voice_space", true)
        cLetterN = if (pAlphaOn) pAlphaN else 0
        cDigitN = if (pNumsOn) pNumsN else 0
    }

    // Vibration / sound on key press (only when enabled in the app)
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

    // ================= Voice Typing =================
    // Mic key: tap it, speak, and the text is typed. It stops by itself when your voice stops,
    // or at once when you press Send (or type / delete / space).
    // Space OFF = everything spoken (numbers, words, sentences) is typed with no space at all.
    private var speech: SpeechRecognizer? = null
    private var voiceActive = false
    private var voicePartial = ""       // text typed so far in this voice session (shown live)
    private var voicePrefix = ""        // one leading space when Space is ON and the box already has text
    private var lastVoiceToast = 0L
    // Safety: if the speech service hangs, close the session after 25 seconds
    private val voiceTimeout = Runnable { if (voiceActive) finishVoice("") }

    private val voiceListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
        override fun onPartialResults(partialResults: Bundle?) {
            val t = voiceFirst(partialResults)
            if (voiceActive && t.isNotEmpty()) showVoicePartial(t)
        }
        override fun onResults(results: Bundle?) {
            finishVoice(voiceFirst(results))
        }
        override fun onError(error: Int) {
            if (!voiceActive) return
            // Whatever was already heard is kept, then the session closes
            finishVoice("")
            when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> openMicPermission()
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    voiceToast("Voice typing ke liye internet check karo")
                SpeechRecognizer.ERROR_AUDIO -> voiceToast("Mic chalu nahi ho paya")
                SpeechRecognizer.ERROR_SERVER -> voiceToast("Speech service abhi busy hai, dobara try karo")
                else -> {}   // no speech / no match / busy: just close quietly
            }
        }
    }

    private fun voiceFirst(b: Bundle?): String {
        return try {
            b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
        } catch (e: Throwable) {
            ""
        }
    }

    // Space OFF removes every space (numbers, words, sentences all join together)
    private fun voiceFix(s: String): String =
        if (pVoiceSpace) s.trim() else s.replace(Regex("\\s+"), "")

    private fun voiceToast(msg: String) {
        val now = SystemClock.uptimeMillis()
        if (now - lastVoiceToast < 1500L) return
        lastVoiceToast = now
        try { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() } catch (e: Throwable) {}
    }

    private fun openMicPermission() {
        voiceToast("Mic permission chahiye. Permission screen khul rahi hai")
        try {
            val i = android.content.Intent(this, MicPermissionActivity::class.java)
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(i)
        } catch (e: Throwable) {
        }
    }

    private fun updateMicLook() {
        for (k in micKeys) {
            iconKey(k, 6, if (voiceActive) Color.WHITE else C_TEXT)
            k.background = dr(if (voiceActive) dBlue else dSpecial)
        }
    }

    private fun toggleVoice() {
        if (voiceActive) {
            // Second tap: stop listening, the text heard so far gets typed
            try { speech?.stopListening() } catch (e: Throwable) { finishVoice("") }
            return
        }
        startVoice()
    }

    private fun startVoice() {
        if (!pVoiceOn) return
        if (android.os.Build.VERSION.SDK_INT >= 23 &&
            checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            openMicPermission()
            return
        }
        val available = try { SpeechRecognizer.isRecognitionAvailable(this) } catch (e: Throwable) { false }
        if (!available) {
            voiceToast("Is phone mein voice typing (Google speech service) available nahi hai")
            return
        }
        cancelAutoSend()
        val old = speech
        speech = null
        if (old != null) killSpeech(old)
        try {
            // Add a space before the voice text only if Space is ON and the box already has text
            voicePrefix = ""
            if (pVoiceSpace) {
                val b = currentInputConnection?.getTextBeforeCursor(1, 0)?.toString() ?: ""
                if (b.isNotEmpty() && !b[0].isWhitespace()) voicePrefix = " "
            }
            val sr = SpeechRecognizer.createSpeechRecognizer(this)
            sr.setRecognitionListener(voiceListener)
            val ri = android.content.Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            ri.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            ri.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            ri.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            ri.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            ri.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            speech = sr
            voiceActive = true
            voicePartial = ""
            updateMicLook()
            mainHandler.removeCallbacks(voiceTimeout)
            mainHandler.postDelayed(voiceTimeout, 25000L)
            sr.startListening(ri)
        } catch (e: Throwable) {
            stopVoice()
            voiceToast("Voice typing shuru nahi ho payi")
        }
    }

    // Live text while speaking (shown as composing text, replaced by the final text at the end)
    private fun showVoicePartial(t: String) {
        val ic = currentInputConnection ?: return
        val txt = voicePrefix + voiceFix(t)
        if (txt.isEmpty()) return
        voicePartial = txt
        try { ic.setComposingText(txt, 1) } catch (e: Throwable) {}
    }

    // The voice stopped (or the service sent the final text): type it and close the session
    private fun finishVoice(finalText: String) {
        if (!voiceActive) return
        val ic = currentInputConnection
        val raw = voiceFix(finalText)
        val txt = if (raw.isNotEmpty()) voicePrefix + raw else voicePartial
        voicePartial = ""    // so stopVoice below does not count the text twice
        if (ic != null && txt.isNotEmpty()) {
            typeSeq++
            try { ic.commitText(txt, 1) } catch (e: Throwable) {}
            stopVoice()
            afterVoiceText(txt)
        } else {
            stopVoice()
        }
    }

    // Closes voice typing right now. Text already heard stays in the box.
    // Called by Send, Enter, typing, delete, space, new text box and keyboard close.
    private fun stopVoice() {
        if (!voiceActive && speech == null) return
        val s = speech
        speech = null
        val had = voicePartial
        voiceActive = false
        voicePartial = ""
        voicePrefix = ""
        mainHandler.removeCallbacks(voiceTimeout)
        if (had.isNotEmpty()) {
            try { currentInputConnection?.finishComposingText() } catch (e: Throwable) {}
            countVoice(had)
        }
        updateMicLook()
        if (s != null) killSpeech(s)
    }

    private fun killSpeech(s: SpeechRecognizer) {
        try { s.cancel() } catch (e: Throwable) {}
        try { s.destroy() } catch (e: Throwable) {}
    }

    private fun countVoice(txt: String) {
        letterCount += txt.count { it.isLetter() }
        digitCount += txt.count { it.isDigit() }
        awBuf = ""
        currentWord = ""
        pendingText = true
    }

    // Same follow-up as the suggestion bar: counts, shift, Auto Nums / Auto Alpha / Speed Based
    private fun afterVoiceText(txt: String) {
        countVoice(txt)
        clearSuggestions()
        if (shiftState == 1) {
            shiftState = 0
            refreshShift()
        }
        checkCountSend()
        scheduleAutoSend()
    }

    // ---- Speed Based auto send (sends X ms after typing) ----
    private var autoSendMs = 0            // 0 to 300 ms (0 = immediately)
    private var pendingText = false
    private fun autoSendOn(): Boolean = cAuto
    private val autoSendRunnable = Runnable {
        if (pendingText && autoSendOn()) sendMessage()
    }
    // Used by Auto Nums / Auto Alpha once their count is reached
    private val countRunnable = Runnable { sendMessage() }
    private fun cancelAutoSend() {
        mainHandler.removeCallbacks(autoSendRunnable)
        mainHandler.removeCallbacks(countRunnable)
    }
    // With delay 0 there is no handler hop, it sends right away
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
    // Separate threads for send (so it never waits behind suggestions)
    private val sendExec = java.util.concurrent.Executors.newCachedThreadPool()

    private fun loadWords() {
        if (wordArr.isNotEmpty() || loadingWords) return
        loadingWords = true
        Thread {
            try {
                // Dictionary loads in the background and never blocks send/touch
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
            } catch (e: Throwable) {
                // Low memory phone: keyboard keeps working, only the dictionary suggestions stay off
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

    // Settings page background: picture (res/drawable/settings_bg.jpg) if present, otherwise the theme color
    private var bgKey = "#"
    private val bmpCache = HashMap<String, android.graphics.Bitmap>()
    private fun loadBmp(name: String): android.graphics.Bitmap? {
        return try {
            val id = resources.getIdentifier(name, "drawable", packageName)
            if (id == 0) return null
            // Low RAM phones get a smaller picture (less memory, smoother keyboard)
            val lowRam = try {
                (getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).isLowRamDevice
            } catch (e: Throwable) {
                false
            }
            val maxW = if (lowRam) 720 else 1200
            val o = android.graphics.BitmapFactory.Options()
            o.inJustDecodeBounds = true
            android.graphics.BitmapFactory.decodeResource(resources, id, o)
            var sample = 1
            while (o.outWidth / (sample * 2) >= maxW) sample *= 2
            val o2 = android.graphics.BitmapFactory.Options()
            o2.inSampleSize = sample
            if (lowRam) o2.inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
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
        applyTheme(prefs.getInt("theme", DEFAULT_THEME))
        loadAppPrefs()
        root = object : LinearLayout(this@MyKeyboardService) {
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                trackTouch(ev)
                val handled = super.dispatchTouchEvent(ev)
                val a = ev.actionMasked
                // Vibration / sound on key press (the key does its work first, feedback after)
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
        } catch (e: Throwable) {
            spellChecker = null
        }
        loadWords()
        loadEmojis()
        build()
        return root
    }

    // ---- Lock: the keyboard does not type until unlocked (it still works inside our own app to enter the code) ----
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
        msg.text = "Keyboard locked 🔒\nOpen the 6R KEYBOARD app and log in"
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
        btn("Open app", true) {
            try {
                val i = android.content.Intent(this, MainActivity::class.java)
                i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(i)
            } catch (e: Exception) {
            }
        }
        btn("Other keyboard", false) { switchNextKeyboard() }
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
        micKeys.clear()
        shiftKey = null
        shiftKeyOn = false
        shiftSig = -1
        root.addView(buildStrip())
        val l = buildLetters()
        val n = buildNumbers()
        lettersView = l
        numbersView = n
        // Emoji and Settings pages are built when first opened (keeps the keyboard quick to open)
        emojiView = null
        settingsView = null
        root.addView(l)
        root.addView(n)
        updateSuggestions(lastSuggestions)
        showPage()
        refreshShift()
        updateMicLook()
    }
    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        // A brand new text box never keeps an old voice session
        if (!restarting) stopVoice()
        loadAppPrefs()
        // Lock state changed (unlocked or blocked): rebuild the keyboard
        if (::root.isInitialized && isLocked() != builtLocked) build()
        // Theme / height / number row / iPhone drop / New Keyboard / Voice Typing changed: rebuild the keyboard
        if (::root.isInitialized && lettersView != null) {
            val pp = sp()
            val newH = pp.getInt("key_h", 52)
            val newT = pp.getInt("theme", DEFAULT_THEME).coerceIn(0, THEMES.size - 1)
            if (newH != KEY_H || newT != curTheme || pNumberRow != builtNumberRow ||
                pIphone != builtIphone || pNewKb != builtNewKb || pVoiceOn != builtVoice) {
                KEY_H = newH
                applyTheme(newT)
                build()
            }
        }
        // Only a brand new text box resets everything. A restart (e.g. after send) keeps counts, timers and page.
        if (!restarting) {
            currentWord = ""
            awBuf = ""
            pendingText = false
            letterCount = 0
            digitCount = 0
            cancelAutoSend()
            // Use the cursor position from EditorInfo instead of reading text from the app (blocking)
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
        // Keyboard closes: voice typing closes too (the mic must never stay on in the background)
        stopVoice()
        // Only a real close clears timers/pending text. After send an app may just "restart" the input,
        // and the pending auto send must not be wiped then.
        if (finishingInput) {
            pendingText = false
            spotWant = false
            spotJobActive = false
            mainHandler.removeCallbacksAndMessages(null)
        }
        // When the keyboard closes, lock the spot (no dragging) so taps go straight through
        SendAccessibilityService.instance?.let {
            it.setSpotEditable(false)
            if (spotOn) hideSpotIcon(it)
        }
        super.onFinishInputView(finishingInput)
    }
    override fun onDestroy() {
        hidePreview()
        stopVoice()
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

    // Show/hide the spot. It can only be dragged while the settings page is open
    private fun syncSpot() {
        val svc = SendAccessibilityService.instance ?: return
        svc.setSpotVisible(spotOn)
        svc.setSpotEditable(spotOn && page == 3)
        // Settings closed: the icon is invisible but stays where it is, and the tap lands there
        if (spotOn && page != 3) hideSpotIcon(svc)
    }

    // Makes the icon fully transparent (the view stays, so the tap position stays the same)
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
            openMenu(0)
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

    // Suggestion list: dictionary words (prefix) first, then spell checker. If there are few, the typed word goes last
    private fun buildSugList(word: String, local: List<String>, spell: List<String>): List<String> {
        val m = (local.take(2) + spell + local).distinct().filter { it != word }.take(3)
        return when {
            m.isEmpty() -> listOf(word)
            m.size < 3 -> m + word
            else -> m
        }
    }

    // The dictionary binary search is very fast, so suggestions appear instantly
    private fun requestSuggestions() {
        val word = currentWord
        val res = localSuggest(word)
        lastLocalWord = word
        lastLocal = res
        updateSuggestions(buildSugList(word, res, emptyList()))
        // With auto send ON skip the spell checker (let send run quickly)
        if (autoSendOn()) return
        mainHandler.removeCallbacks(suggestRunnable)
        mainHandler.postDelayed(suggestRunnable, 80)
    }
    // Once the chosen number of letters / digits is typed, send after the configured delay
    private fun checkCountSend() {
        val byLetters = cLetterN > 0 && letterCount >= cLetterN
        val byDigits = cDigitN > 0 && digitCount >= cDigitN
        if (byLetters || byDigits) {
            val ms = if (byLetters) pAlphaMs else pNumsMs
            mainHandler.removeCallbacks(countRunnable)
            mainHandler.postDelayed(countRunnable, ms.toLong())
        }
    }
    private fun pick(w: String) {
        stopVoice()
        typeSeq++
        val ic = currentInputConnection ?: return
        val shortcut = pWordsOn && awBuf.isNotEmpty() && AutoWords.lookup(awBuf) == w
        val del = if (shortcut) awBuf.length else currentWord.length
        ic.deleteSurroundingText(del, 0)
        ic.commitText("$w ", 1)
        letterCount = (letterCount - del).coerceAtLeast(0) + w.count { it.isLetter() }
        currentWord = ""
        awBuf = ""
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

    // Mic key (Voice Typing). Acts on touch DOWN like the other fast keys
    private fun voiceKey(weight: Float): TextView {
        val t = styledKey("", weight, true, 20f)
        iconKey(t, 6)
        onPress(t) { toggleVoice() }
        micKeys.add(t)
        return t
    }

    private fun buildLetters(): LinearLayout {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
        builtIphone = pIphone
        builtNewKb = pNewKb
        builtVoice = pVoiceOn
        // Number row (when ON in the app settings: 1 2 3 ... 0 above the letters)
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
            if (pVoiceOn) r.addView(voiceKey(1.1f))      // mic key (only when Voice Typing is ON)
            val space = styledKey("space", if (pVoiceOn) 2.6f else 3.2f, false, 16f)
            onPress(space) { spaceAction() }
            r.addView(space)
            r.addView(charKey(".", 0.9f))      // dot (.) next to space
            r.addView(sendKey(2.4f))
        })
        return box
    }

    // Bottom action key. iPhone drop ON: "send" (sends on touch DOWN, fastest). OFF: plain "enter".
    private fun sendKey(weight: Float): TextView {
        val t = styledKey(if (pIphone) "send" else "enter", weight, true, 16f)
        t.background = dr(dBlue)
        t.setTextColor(Color.WHITE)
        var lastDown = 0L
        t.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    v.isPressed = true
                    val now = SystemClock.uptimeMillis()
                    if (now - lastDown > 40) {   // one action per touch
                        lastDown = now
                        if (pIphone) sendMessage(0L) else enterAction()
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

    // Plain Enter key (new line / the app's own action), used when iPhone drop is OFF
    private fun enterAction() {
        cancelAutoSend()
        stopVoice()
        typeSeq++
        val ic = currentInputConnection ?: return
        pressEnter(ic)
        pendingText = false
        awBuf = ""
        currentWord = ""
        clearSuggestions()
    }

    private fun buildNumbers(): LinearLayout {
        if (pNewKb) return buildNewNumbers()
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
            if (pVoiceOn) r.addView(voiceKey(1f))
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

    // New Keyboard: numeric layout  [@ # ABC -] | [1-9, . 0 space] | [delete , Send(tall)]
    private fun buildNewNumbers(): LinearLayout {
        val rowH = dp(KEY_H + 2 * V_MARGIN)
        val main = LinearLayout(this)
        main.orientation = LinearLayout.HORIZONTAL
        fun col(w: Float): LinearLayout {
            val c = LinearLayout(this)
            c.orientation = LinearLayout.VERTICAL
            c.layoutParams = LinearLayout.LayoutParams(0, 4 * rowH, w)
            return c
        }
        fun cell(t: TextView, rows: Int = 1): TextView {
            t.layoutParams = LinearLayout.LayoutParams(MP, rowH * rows)
            return t
        }
        val left = col(1f)
        val mid = col(3f)
        val right = col(1f)

        left.addView(cell(charKey("@")))
        left.addView(cell(charKey("#")))
        left.addView(cell(actionKey("ABC", 1f) { page = 0; showPage() }))
        left.addView(cell(charKey("-")))

        for (chars in listOf("123", "456", "789")) {
            mid.addView(makeRow { r -> for (c in chars) r.addView(charKey(c.toString())) })
        }
        mid.addView(makeRow { r ->
            r.addView(charKey("."))
            r.addView(charKey("0"))
            if (pVoiceOn) r.addView(voiceKey(1f))
            val numSpace = styledKey("space", 1f, false, 16f)
            onPress(numSpace) { spaceAction() }
            r.addView(numSpace)
        })

        right.addView(cell(deleteKey(1f)))
        right.addView(cell(charKey(",")))
        right.addView(cell(sendKey(1f), 2))

        main.addView(left)
        main.addView(mid)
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

    // ================= Settings menu (dark card design) =================

    // Opens the menu on the given sub page (0 = main menu)
    private fun openMenu(sub: Int) {
        menuSub = sub
        posRefresh.clear()
        settingsView?.let { root.removeView(it) }
        settingsView = null
        page = 3
        showPage()
    }

    // Rebuilds the whole keyboard (needed when the layout changes) and stays in the menu
    private fun rebuildKeepMenu() {
        build()
        page = 3
        showPage()
    }

    private fun menuTitle(text: String): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 16f
        tv.typeface = android.graphics.Typeface.DEFAULT_BOLD
        tv.letterSpacing = 0.18f
        tv.setTextColor(M_GREEN)
        tv.setPadding(dp(6), dp(6), 0, dp(6))
        tv.layoutParams = LinearLayout.LayoutParams(MP, LinearLayout.LayoutParams.WRAP_CONTENT)
        return tv
    }

    private fun menuLabel(text: String): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 13f
        tv.setTextColor(M_MUTED)
        tv.setPadding(dp(6), dp(8), 0, dp(2))
        tv.layoutParams = LinearLayout.LayoutParams(MP, LinearLayout.LayoutParams.WRAP_CONTENT)
        return tv
    }

    private fun menuNote(text: String): TextView {
        val tv = menuLabel(text)
        tv.textSize = 12f
        return tv
    }

    private fun menuButton(text: String, green: Boolean, action: () -> Unit): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 16f
        tv.typeface = android.graphics.Typeface.DEFAULT_BOLD
        tv.gravity = Gravity.CENTER
        tv.setTextColor(if (green) Color.parseColor("#1E1033") else Color.WHITE)
        tv.background = if (green) roundRect(M_GREEN, 14) else neonCard(M_CARD, 14)
        val lp = LinearLayout.LayoutParams(MP, dp(46))
        lp.setMargins(0, dp(4), 0, dp(4))
        tv.layoutParams = lp
        tv.setOnClickListener { action() }
        return tv
    }

    // One card row: label + optional ON/OFF switch + optional arrow (>) button
    private fun menuRow(
        label: String, on: Boolean?, onToggle: ((Boolean) -> Unit)?, onArrow: (() -> Unit)?
    ): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.background = neonCard(M_CARD, 14)
        row.setPadding(dp(14), 0, dp(8), 0)
        val lp = LinearLayout.LayoutParams(MP, dp(46))
        lp.setMargins(0, dp(4), 0, dp(4))
        row.layoutParams = lp
        val tv = TextView(this)
        tv.text = label
        tv.textSize = 16f
        tv.typeface = android.graphics.Typeface.DEFAULT_BOLD
        tv.setTextColor(Color.WHITE)
        tv.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        row.addView(tv)
        if (on != null) {
            val sw = PillSwitch(this)
            sw.on = on
            sw.layoutParams = LinearLayout.LayoutParams(dp(46), dp(26))
            sw.setOnClickListener {
                sw.on = !sw.on
                onToggle?.invoke(sw.on)
            }
            row.addView(sw)
        }
        if (onArrow != null) {
            val ar = TextView(this)
            ar.text = "›"
            ar.textSize = 22f
            ar.gravity = Gravity.CENTER
            ar.setTextColor(Color.WHITE)
            ar.background = roundRect(M_CARD2, 10)
            val alp = LinearLayout.LayoutParams(dp(40), dp(34))
            alp.setMargins(dp(8), 0, 0, 0)
            ar.layoutParams = alp
            ar.setOnClickListener { onArrow() }
            row.addView(ar)
        }
        return row
    }

    // [-]  value  [+] selector
    private fun stepperRow(
        box: LinearLayout, title: String, valueText: () -> String, onDown: () -> Unit, onUp: () -> Unit
    ) {
        box.addView(menuLabel(title))
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.background = neonCard(M_CARD, 14)
        val lp = LinearLayout.LayoutParams(MP, dp(48))
        lp.setMargins(0, dp(2), 0, dp(4))
        row.layoutParams = lp
        val value = TextView(this)
        value.text = valueText()
        value.textSize = 20f
        value.typeface = android.graphics.Typeface.DEFAULT_BOLD
        value.setTextColor(Color.WHITE)
        value.gravity = Gravity.CENTER
        value.layoutParams = LinearLayout.LayoutParams(0, MP, 1f)
        fun stepBtn(label: String, act: () -> Unit): TextView {
            val b = TextView(this)
            b.text = label
            b.textSize = 22f
            b.gravity = Gravity.CENTER
            b.setTextColor(M_GREEN)
            b.layoutParams = LinearLayout.LayoutParams(dp(64), MP)
            b.setOnClickListener { act(); value.text = valueText() }
            return b
        }
        row.addView(stepBtn("▼") { onDown() })
        row.addView(value)
        row.addView(stepBtn("▲") { onUp() })
        box.addView(row)
    }

    // Delay selector: 1..20 ms (step 1), then 30..300 ms (step 10)
    private fun speedStepper(box: LinearLayout, title: String, cur: Int, save: (Int) -> Unit) {
        var idx = nearestSpeedIndex(cur)
        stepperRow(box, title, { "${SPEEDS[idx]} ms" },
            { if (idx > 0) { idx--; save(SPEEDS[idx]) } },
            { if (idx < SPEEDS.size - 1) { idx++; save(SPEEDS[idx]) } })
    }

    // Retry delay selector: 1..10 ms (step 1), then 20..120 ms (step 10)
    private val RETRY_STEPS: List<Int> = (1..10).toList() + (20..120 step 10).toList()

    private fun retryStepper(box: LinearLayout, title: String, cur: Int, save: (Int) -> Unit) {
        var idx = RETRY_STEPS.indices.minByOrNull { Math.abs(RETRY_STEPS[it] - cur) } ?: 0
        stepperRow(box, title, { "${RETRY_STEPS[idx]} ms" },
            { if (idx > 0) { idx--; save(RETRY_STEPS[idx]) } },
            { if (idx < RETRY_STEPS.size - 1) { idx++; save(RETRY_STEPS[idx]) } })
    }

    // Count selector 1..8
    private fun countStepper(box: LinearLayout, title: String, cur: Int, save: (Int) -> Unit) {
        var n = cur.coerceIn(1, 8)
        stepperRow(box, title, { "$n" },
            { if (n > 1) { n--; save(n) } },
            { if (n < 8) { n++; save(n) } })
    }

    private fun putBool(key: String, v: Boolean) {
        sp().edit().putBoolean(key, v).apply()
        loadAppPrefs()
    }
    private fun putInt(key: String, v: Int) {
        sp().edit().putInt(key, v).apply()
        loadAppPrefs()
    }

    private fun toggleSpot(newVal: Boolean) {
        if (newVal && SendAccessibilityService.instance == null) {
            Toast.makeText(this, "Turn on the Accessibility service first", Toast.LENGTH_LONG).show()
        }
        sp().edit().putBoolean("spot_on", newVal).apply()
        spotOn = newVal
        syncSpot()
    }

    private fun setSendPosition() {
        if (SendAccessibilityService.instance == null) {
            Toast.makeText(this, "Turn on the Accessibility service first", Toast.LENGTH_LONG).show()
            return
        }
        toggleSpot(true)
        Toast.makeText(this, "Drag the circle onto the Send button, then tap Close", Toast.LENGTH_LONG).show()
    }

    private fun buildSettings(): LinearLayout {
        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL
        val rowH = dp(KEY_H + 2 * V_MARGIN)
        val prefs = sp()

        val scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        scroll.background = roundRect(M_BG, 18)
        scroll.layoutParams = LinearLayout.LayoutParams(MP, 4 * rowH)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(10), dp(6), dp(10), dp(8))

        when (menuSub) {
            0 -> {
                box.addView(menuTitle("6r DOLLAR"))
                box.addView(menuRow("Auto Nums", pNumsOn, { putBool("nums_on", it) }, { openMenu(1) }))
                box.addView(menuRow("Auto Alpha", pAlphaOn, { putBool("alpha_on", it) }, { openMenu(2) }))
                box.addView(menuRow("Auto Words", pWordsOn, { putBool("words_on", it) }, { openMenu(3) }))
                box.addView(menuRow("iPhone drop", pIphone, {
                    putBool("iphone_drop", it)
                    rebuildKeepMenu()
                }, null))
                box.addView(menuRow("Speed Based", autoSendOn(), {
                    prefs.edit().putBoolean(pkgKey("auto_send"), it).apply()
                    loadAppPrefs()
                    if (!it) cancelAutoSend()
                }, { openMenu(4) }))
                box.addView(menuRow("New Keyboard", pNewKb, {
                    putBool("new_kb", it)
                    rebuildKeepMenu()
                }, null))
                box.addView(menuRow("Voice Typing", pVoiceOn, {
                    putBool("voice_on", it)
                    if (!it) stopVoice()
                    rebuildKeepMenu()          // mic key appears / disappears
                }, { openMenu(6) }))
                box.addView(menuRow("Keyboard settings", null, null, { openMenu(5) }))
                box.addView(menuButton("Set send position", true) { setSendPosition() })
            }
            1 -> {
                box.addView(menuTitle("AUTO NUMS"))
                box.addView(menuNote("Sends automatically after the chosen number of digits."))
                countStepper(box, "Digits before send (1 to 8)", pNumsN) { putInt("nums_n", it) }
                speedStepper(box, "Speed (delay after the last digit)", pNumsMs) { putInt("nums_ms", it) }
            }
            2 -> {
                box.addView(menuTitle("AUTO ALPHA"))
                box.addView(menuNote("Sends automatically after the chosen number of letters."))
                countStepper(box, "Letters before send (1 to 8)", pAlphaN) { putInt("alpha_n", it) }
                speedStepper(box, "Speed (delay after the last letter)", pAlphaMs) { putInt("alpha_ms", it) }
            }
            3 -> {
                AutoWords.init(this)
                box.addView(menuTitle("AUTO WORDS"))
                box.addView(menuNote("Shortcut type karo, phir space dabao to poora word aa jayega."))
                box.addView(menuButton("➕ Apne words add karo", true) {
                    try {
                        val i = android.content.Intent(this, CustomWordsActivity::class.java)
                        i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(i)
                    } catch (e: Exception) {
                    }
                })
                val customKeys = AutoWords.customList().map { it.first }.toSet()
                for ((k, v) in AutoWords.LIST) {
                    box.addView(menuNote((if (k in customKeys) "★ " else "") + "$k  →  $v"))
                }
            }
            4 -> {
                box.addView(menuTitle("SPEED BASED"))
                speedStepper(box, "Auto send speed", autoSendMs.coerceAtLeast(1)) {
                    autoSendMs = it
                    prefs.edit().putInt("auto_send_ms2", it).apply()
                }
                box.addView(menuLabel("Click spot (round icon)"))
                box.addView(menuRow("Click spot", spotOn, { toggleSpot(it) }, null))
                speedStepper(box, "Spot delay", spotMs.coerceAtLeast(1)) {
                    spotMs = it
                    prefs.edit().putInt("spot_ms2", it).apply()
                }
                box.addView(menuLabel("Retry (second tap if the text is still there)"))
                box.addView(menuRow("Spot retry", spotRetryOn, { putBool("spot_retry_on", it) }, null))
                retryStepper(box, "Retry delay (1 to 120 ms)", spotRetryMs) { putInt("spot_retry_ms", it) }
                box.addView(menuButton("Move icon to center", false) {
                    SendAccessibilityService.instance?.resetSpot()
                })
            }
            6 -> {
                box.addView(menuTitle("VOICE TYPING"))
                box.addView(menuNote("Mic key dabao aur bolo. Awaaz band hote hi ya Send dabate hi voice typing band ho jati hai."))
                // The button name changes: "Space ON" / "Space OFF"
                box.addView(menuRow(if (pVoiceSpace) "Space ON" else "Space OFF", pVoiceSpace, {
                    putBool("voice_space", it)
                    openMenu(6)                // refresh the page so the name changes
                }, null))
                box.addView(menuNote("Space ON: voice text normal spaces ke saath type hota hai."))
                box.addView(menuNote("Space OFF: number, word, sentence sab bina space ke type hota hai."))
                if (!pVoiceOn) box.addView(menuNote("Pehle main menu mein Voice Typing ON karo, tab mic key dikhegi."))
            }
            else -> {
                box.addView(menuTitle("KEYBOARD SETTINGS"))
                stepperRow(box, "Keyboard height", { "$KEY_H" },
                    { changeHeight(KEY_H - 2) }, { changeHeight(KEY_H + 2) })
                box.addView(menuLabel("Themes"))
                for (start in THEMES.indices step 4) {
                    box.addView(makeRow { r ->
                        for (i in start until minOf(start + 4, THEMES.size)) r.addView(themeSwatch(i))
                    })
                }
                box.addView(menuLabel("Accessibility service"))
                val accOn = SendAccessibilityService.instance != null
                box.addView(menuNote(if (accOn) "Status: ON ✓" else "Status: OFF ✗"))
                box.addView(menuButton("Open accessibility settings", false) {
                    try {
                        val it2 = android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        it2.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(it2)
                    } catch (e: Exception) {
                    }
                })
            }
        }
        scroll.addView(box)
        outer.addView(scroll)

        // Bottom buttons: [Back] Close Hide
        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.HORIZONTAL
        bottom.setPadding(0, dp(4), 0, 0)
        fun bb(text: String, green: Boolean, act: () -> Unit) {
            val b = menuButton(text, green, act)
            val lp = LinearLayout.LayoutParams(0, dp(44), 1f)
            lp.setMargins(dp(3), 0, dp(3), 0)
            b.layoutParams = lp
            bottom.addView(b)
        }
        if (menuSub != 0) bb("Back", false) { openMenu(0) }
        bb("Close", false) {
            menuSub = 0
            settingsView?.let { root.removeView(it) }
            settingsView = null
            page = 0
            showPage()
        }
        bb("Hide", false) {
            menuSub = 0
            settingsView?.let { root.removeView(it) }
            settingsView = null
            page = 0
            showPage()
            requestHideSelf(0)
        }
        outer.addView(bottom)
        return outer
    }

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
            tv.text = "No recent emoji yet.\nUse an emoji and it will show up here"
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

        // Top: category bar (Recent, Smileys, People, Animals, Food, Activity, Travel, Objects, Symbols, Flags)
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

    // Emoji types when the finger lifts (no accidental typing while scrolling) and joins Recent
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
    // Switches straight to the next keyboard (no picker), fast and smooth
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
        r.isBaselineAligned = false      // keys with different font sizes must not shift up/down
        fill(r)
        return r
    }
    private fun spacer(w: Float): View {
        val v = View(this)
        v.layoutParams = LinearLayout.LayoutParams(0, dp(KEY_H + 2 * V_MARGIN), w)
        return v
    }
    // Neon glass card: dark purple fill + soft purple border
    private fun neonCard(color: Int, radiusDp: Int): GradientDrawable =
        roundRect(color, radiusDp).apply { setStroke(dp(1), Color.parseColor("#59C77DFF")) }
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
    // Acts the moment the key is pressed (DOWN), without waiting for the finger to lift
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
    // Types on press. When the count is reached it sends. Auto send starts on press.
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
        stopVoice()      // typing by hand closes voice typing first (voice text already heard stays)
        typeSeq++
        currentInputConnection?.commitText(s, 1)
        pendingText = true
        if (s.length == 1) {
            if (s[0].isLetter()) letterCount++
            else if (s[0].isDigit()) digitCount++
        }
        // Auto Words buffer: letters since the last space
        if (s.length == 1 && s[0].isLetter()) awBuf += s.lowercase() else awBuf = ""
        if (autoSendOn() && FORCE_FAST) {
            currentWord = ""
        } else if (s.length == 1 && (s[0].isLetter() || s[0] == '\'')) {
            currentWord += s
            requestSuggestions()
        } else {
            currentWord = ""
            clearSuggestions()
        }
        // Auto Words: show the full word in the suggestion bar
        if (pWordsOn && awBuf.isNotEmpty()) {
            val full = AutoWords.lookup(awBuf)
            if (full != null) updateSuggestions(listOf(full))
        }
    }
    private fun spaceAction() {
        stopVoice()
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        // Auto Words: replace the typed shortcut with the full word
        if (pWordsOn && awBuf.isNotEmpty()) {
            val full = AutoWords.lookup(awBuf)
            if (full != null) {
                typeSeq++
                ic.deleteSurroundingText(awBuf.length, 0)
                ic.commitText("$full ", 1)
                letterCount = (letterCount - awBuf.length).coerceAtLeast(0) + full.count { it.isLetter() }
                awBuf = ""
                currentWord = ""
                pendingText = true
                clearSuggestions()
                lastSpaceTime = now
                checkCountSend()
                scheduleAutoSend()
                return
            }
        }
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
        stopVoice()
        typeSeq++
        val ic = currentInputConnection ?: return
        val sel = ic.getSelectedText(0)
        if (!sel.isNullOrEmpty()) {
            ic.commitText("", 1)
            letterCount = 0
            digitCount = 0
            awBuf = ""
        } else {
            val removed = ic.getTextBeforeCursor(n, 0)?.toString() ?: ""
            letterCount = (letterCount - removed.count { it.isLetter() }).coerceAtLeast(0)
            digitCount = (digitCount - removed.count { it.isDigit() }).coerceAtLeast(0)
            ic.deleteSurroundingText(n, 0)
            awBuf = awBuf.dropLast(n)
        }
        if (currentWord.isNotEmpty()) {
            currentWord = currentWord.dropLast(n)
            if (currentWord.isEmpty()) clearSuggestions() else requestSuggestions()
        }
        val before = ic.getTextBeforeCursor(1, 0)?.toString() ?: ""
        if (before.isEmpty()) {
            pendingText = false          // text is empty, nothing left for auto send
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

    // How sending works. The Send key, auto send and the letter/digit count all go through here.
    // 0) Auto Click Spot ON: tap straight onto the round icon's position
    // 1) Otherwise: the text box's own SEND action, or accessibility is off -> immediately
    // 2) Otherwise accessibility finds the Send button; if not found, a quick Enter
    // 3) Remembers which way worked for each app

    // A tiny question to the app: once it answers, the character has definitely reached the app (runs on a background thread)
    private fun flushToApp() {
        try { currentInputConnection?.getTextBeforeCursor(1, 0) } catch (e: Exception) {}
    }

    // ---- Spot send: tap immediately on touch (no waiting for the finger) ----
    private fun startSpotSend(delayMs: Long, explicit: Boolean) {
        val now = SystemClock.uptimeMillis()
        spotWant = true
        if (explicit) spotExplicit = true
        spotWaitSince = now
        if (spotJobActive && now - spotJobStamp < 3000L) return   // a running job simply takes the new request
        spotJobActive = true
        spotJobStamp = now
        val go = Runnable {
            mainHandler.removeCallbacks(spotPoll)
            if (delayMs <= 0L) spotStep() else mainHandler.postDelayed(spotPoll, delayMs)
        }
        val ic = currentInputConnection
        if (explicit || ic == null || FORCE_FAST) { go.run(); return }
        // Confirm on another thread that the character reached the app, then tap first in the queue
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
        // Finger down or up, no waiting: tap now
        spotWant = false
        spotExplicit = false
        val seq = typeSeq
        s.tapSpot(0L)
        checkSpotLater(seq)
        finishSpot()
    }

    // Safety: if the tap was cancelled (text is still there), quietly tap once more.
    // If send worked, or the user typed something new, it does nothing.
    // Retry can be switched OFF and its delay set (1 to 120 ms) in the Speed Based menu.
    private fun checkSpotLater(seq: Int) {
        if (!spotRetryOn) return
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
        }, spotRetryMs.toLong())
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
        // Voice typing closes first (text already heard stays in the box and goes with the send)
        stopVoice()
        val explicit = delayMs == 0L
        // With only 1 letter/digit typed the app's Send button may not be visible yet,
        // so we try a bit harder in that case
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
        // Never press Enter on empty text (it would make a new line), but always when the Send key was pressed
        val mayEnter = explicit || hadText
        val fallback = Runnable {
            if (mayEnter && fallbackDone.compareAndSet(false, true)) sendByEditorAction()
        }
        // If the app hangs, press Enter after this many ms (longer for apps where the button worked before)
        val budget = if (how == 1) 1200L else if (explicit) 200L else if (tiny) 500L else 200L
        mainHandler.postDelayed(fallback, budget)
        val maxTries = if (tiny) 25 else if (delayMs > 0) 14 else 8
        try {
            sendExec.execute {
                // The flush no longer blocks the main thread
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

    // Remembers which way worked in this app (next time it goes straight to the fast way)
    private fun learnSend(pkg: String, accOk: Boolean, tiny: Boolean = false) {
        try {
            if (!accOk && tiny) return      // with 1 character the button appears late; do not count it as "button not found"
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
        awBuf = ""
        shiftState = if (pAutoCap) 1 else 0
        // Changing the key labels (26 views) happens after the tap, so send goes first
        mainHandler.post {
            clearSuggestions()
            refreshShift()
        }
    }
}
