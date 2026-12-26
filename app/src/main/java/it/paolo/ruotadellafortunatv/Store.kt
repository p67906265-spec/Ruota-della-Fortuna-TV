package it.paolo.ruotadellafortunatv

import android.content.Context
import java.text.Normalizer

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("ruota", Context.MODE_PRIVATE)

    fun name(i: Int): String = prefs.getString("name$i", null) ?: "GIOCATORE ${i + 1}"
    fun setName(i: Int, v: String) = prefs.edit()
        .putString("name$i", v.trim().uppercase().take(14).ifEmpty { "GIOCATORE ${i + 1}" }).apply()

    var players: Int
        get() = prefs.getInt("players", 3)
        set(v) = prefs.edit().putInt("players", v).apply()
    var spinSeconds: Int
        get() = prefs.getInt("spin", 5)
        set(v) = prefs.edit().putInt("spin", v).apply()
    var sound: Boolean
        get() = prefs.getBoolean("sound", true)
        set(v) = prefs.edit().putBoolean("sound", v).apply()
    var phrases: List<String>
        get() = prefs.getString("phrases", null)?.split("\n")?.filter { it.isNotBlank() }
            ?.takeIf { it.isNotEmpty() } ?: listOf("LA RUOTA DELLA FORTUNA")
        set(v) = prefs.edit().putString("phrases", v.joinToString("\n")).apply()
}

/** Lettera senza accento: È -> E */
fun base(c: Char): Char = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0]

/** Divide la frase nelle righe del tabellone */
fun wrap(value: String, max: Int = 19): List<String> {
    val out = mutableListOf<String>()
    var line = ""
    for (word in value.split(Regex("\\s+")).filter { it.isNotEmpty() }) {
        if (line.isNotEmpty() && line.length + 1 + word.length > max) {
            out.add(line)
            line = word
        } else line = if (line.isEmpty()) word else "$line $word"
    }
    if (line.isNotEmpty()) out.add(line)
    return out
}

fun fits(value: String) = wrap(value).let { rows -> rows.size <= 4 && rows.all { it.length <= 19 } }
