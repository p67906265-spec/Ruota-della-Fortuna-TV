package it.paolo.ruotadellafortunatv

import android.content.Context
import java.text.Normalizer

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("ruota", Context.MODE_PRIVATE)


    fun name(i: Int): String = prefs.getString("name$i", null) ?: "GIOCATORE ${i + 1}"
    fun setName(i: Int, v: String) {
        val clean = v.trim().uppercase().take(14).ifEmpty { "GIOCATORE ${i + 1}" }
        // anche il nome sostituito resta in elenco
        savedNames = savedNames + name(i) + clean
        prefs.edit().putString("name$i", clean).apply()
    }

    /** Nomi memorizzati, in ordine alfabetico (senza quelli automatici GIOCATORE n) */
    var savedNames: List<String>
        get() = prefs.getString("savedNames", null)?.split("\n")?.filter { it.isNotEmpty() }
            ?: (0..3).map { name(it) }.filter { !it.startsWith("GIOCATORE ") }
        set(v) = prefs.edit().putString("savedNames",
            v.filter { !it.startsWith("GIOCATORE ") }.distinct().sorted().joinToString("\n")).apply()

    var players: Int
        get() = prefs.getInt("players", 4)
        set(v) = prefs.edit().putInt("players", v).apply()
    var spinSeconds: Int
        get() = prefs.getInt("spin", 5)
        set(v) = prefs.edit().putInt("spin", v).apply()
    var manches: Int
        get() = prefs.getInt("manches", 3)
        set(v) = prefs.edit().putInt("manches", v).apply()
    var next: Int
        get() = prefs.getInt("next", 0)
        set(v) = prefs.edit().putInt("next", v).apply()
    /** Frasi già uscite: non tornano finché non sono uscite tutte le altre */
    private var shown: Set<String>
        get() = prefs.getStringSet("shown", null)?.toSet().orEmpty()
        set(v) { prefs.edit().putStringSet("shown", v).apply() }
    private val recentTopics = ArrayDeque<String>()

    private fun key(p: Phrase) = p.text.replace('\n', ' ')

    fun markShown(p: Phrase) {
        shown = shown + key(p)
        recentTopics.remove(p.topic); recentTopics.addLast(p.topic)
        while (recentTopics.size > 5) recentTopics.removeFirst()
    }

    /** Sceglie a caso tra le frasi non ancora uscite, evitando gli ultimi argomenti */
    fun draw(list: List<Phrase>, current: String): Int {
        var free = list.indices.filter { key(list[it]) !in shown }
        if (free.isEmpty()) { // uscite tutte: si ricomincia il giro
            shown = emptySet()
            free = list.indices.filter { list[it].text != current }.ifEmpty { list.indices.toList() }
        }
        val varied = free.filter { list[it].topic !in recentTopics }
        return varied.ifEmpty { free }.random()
    }

    var sound: Boolean
        get() = prefs.getBoolean("sound", true)
        set(v) = prefs.edit().putBoolean("sound", v).apply()
    var phrases: List<Phrase>
        get() {
            val saved = prefs.getString("phrases2", null)
            val list = if (saved != null) saved.split('\u001E').filter { it.isNotEmpty() }.map {
                Phrase(it.substringBefore('\u001F'), it.substringAfter('\u001F'))
            } else prefs.getString("phrases", null)?.split("\n")?.filter { it.isNotBlank() }
                ?.map { Phrase("FRASE MISTERIOSA", it) }.orEmpty()
            return list.ifEmpty { listOf(Phrase("GIOCHI TV", "LA RUOTA\nDELLA FORTUNA")) }
        }
        set(v) = prefs.edit()
            .putString("phrases2", v.joinToString("\u001E") { it.topic + "\u001F" + it.text }).apply()

    init {
        // con questo aggiornamento si passa a 4 giocatori (poi si può cambiare nelle impostazioni)
        if (!prefs.getBoolean("four", false))
            prefs.edit().putInt("players", 4).putBoolean("four", true).apply()
        // una sola volta: aggiunge le frasi incluse nell'app a quelle già salvate, in ordine casuale
        if (!prefs.getBoolean("excel1", false)) {
            val mine = if (prefs.contains("phrases2") || prefs.contains("phrases")) phrases else emptyList()
            val builtIn = context.assets.open("frasi.txt").bufferedReader().readLines()
                .filter { '\t' in it }.map { Phrase(it.substringBefore('\t'), it.substringAfter('\t')) }
            phrases = (mine + builtIn).distinctBy { it.text.replace('\n', ' ') }.shuffled()
            prefs.edit().putBoolean("excel1", true).putInt("next", 0).apply()
        }
        // le frasi nuove si aggiungono anche a chi ha già il gioco installato
        if (!prefs.getBoolean("frasi2", false)) {
            // quelle già uscite con il vecchio sistema (in ordine) restano segnate
            shown = shown + phrases.take(next).map { key(it) }
            val added = context.assets.open("frasi2.txt").bufferedReader().readLines()
                .filter { '\t' in it }.map { Phrase(it.substringBefore('\t'), it.substringAfter('\t')) }
            phrases = (phrases + added).distinctBy { key(it) }
            prefs.edit().putBoolean("frasi2", true).apply()
        }
        // pacchetti di frasi aggiunti con gli aggiornamenti, ognuno caricato una volta sola
        for (pack in listOf("frasi3", "frasi4")) {
            if (prefs.getBoolean(pack, false)) continue
            val added = context.assets.open("$pack.txt").bufferedReader().readLines()
                .filter { '\t' in it }.map { Phrase(it.substringBefore('\t'), it.substringAfter('\t')) }
            phrases = (phrases + added).distinctBy { key(it) }
            prefs.edit().putBoolean(pack, true).apply()
        }
    }
}

data class Phrase(val topic: String, val text: String)

/** Lettera senza accento: È -> E */
fun base(c: Char): Char = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0]

/** Caselle per riga: 1-12, 13-26, 27-40, 41-52 */
val ROWS = intArrayOf(12, 14, 14, 12)

/** Dispone la frase sul tabellone, centrata. null se non ci sta. */
/** E' diventa È in un'unica casella (PO' e DE' tengono l'apostrofo) */
private fun accented(text: String): String =
    Regex("([A-Z]*)([AEIOU])['’](?![A-Z])").replace(text) { m ->
        val (start, vowel) = m.destructured
        val word = start + vowel
        val letter = when {
            word == "PO" || word == "DE" -> return@replace m.value
            vowel == "E" && (word.endsWith("CHE") || word in listOf("NE", "SE", "PRE", "ANDRE", "GOLORITZE")) -> "É"
            else -> mapOf("A" to "À", "E" to "È", "I" to "Ì", "O" to "Ò", "U" to "Ù").getValue(vowel)
        }
        start + letter
    }

fun layout(value: String): List<String>? {
    val text = accented(value)
    for (start in intArrayOf(1, 0)) {
        val board = MutableList(4) { "" }
        var row = start
        var ok = true
        for (part in text.lines()) {
            var line = ""
            for (word in part.split(' ').filter { it.isNotEmpty() }) {
                val joined = if (line.isEmpty()) word else "$line $word"
                if (row < 4 && joined.length <= ROWS[row]) line = joined
                else {
                    if (line.isNotEmpty()) { board[row] = line; row++ }
                    if (row >= 4 || word.length > ROWS[row]) { ok = false; break }
                    line = word
                }
            }
            if (!ok) break
            if (line.isNotEmpty()) { board[row] = line; row++ }
        }
        if (ok) return board.mapIndexed { i, text ->
            (" ".repeat((ROWS[i] - text.length) / 2) + text).padEnd(ROWS[i])
        }
    }
    return null
}

fun fits(value: String) = layout(value) != null
