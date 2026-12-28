package it.paolo.ruotadellafortunatv

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.*

class SettingsActivity : Activity() {
    private lateinit var store: Store
    private lateinit var box: LinearLayout
    private var showPhrases = false
    private var page = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(120), dp(32), dp(120), dp(32))
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Ui.BG)
            addView(box)
        })
        build(0)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun title(text: String) = box.addView(TextView(this).apply {
        this.text = text
        textSize = 20f
        setTextColor(Color.rgb(255, 211, 76))
        setPadding(0, dp(18), 0, dp(8))
    })

    private fun row(text: String, action: () -> Unit) {
        val index = box.childCount
        box.addView(Button(this).apply {
            this.text = text
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            Ui.style(this)
            setPadding(dp(20), dp(10), dp(20), dp(10))
            setOnClickListener {
                tag = index
                action()
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
    }

    /** Ridisegna il pannello mantenendo la selezione */
    private fun build(focus: Int) {
        box.removeAllViews()
        title("⚙  PARTITA")
        row("Numero giocatori:  ${store.players}") {
            store.players = store.players % 3 + 1
            refresh()
        }
        for (i in 0 until store.players) row("Nome giocatore ${i + 1}:  ${store.name(i)}") {
            pickName(i)
        }
        row("Durata giro:  ${store.spinSeconds * 2} secondi") {
            store.spinSeconds = if (store.spinSeconds >= 8) 3 else store.spinSeconds + 1
            refresh()
        }
        row("Suoni:  ${if (store.sound) "SÌ" else "NO"}") { store.sound = !store.sound; refresh() }

        if (intent.getBooleanExtra("names", false)) {
            row("✔  FATTO") { finish() }
            box.post { box.getChildAt(focus.coerceIn(1, box.childCount - 1))?.requestFocus() }
            return
        }
        title("✎  FRASI (${store.phrases.size})")
        row("➕  Aggiungi frase") { phraseDialog(null) }
        row(if (showPhrases) "Nascondi le frasi" else "Mostra le frasi (i giocatori non guardino!)") {
            showPhrases = !showPhrases
            refresh()
        }
        val all = store.phrases
        val pages = (all.size + 19) / 20
        page = page.coerceIn(0, pages - 1)
        row("Pagina ${page + 1} di $pages  —  OK: avanti") { page = (page + 1) % pages; refresh() }
        row("Pagina precedente") { page = (page + pages - 1) % pages; refresh() }
        all.drop(page * 20).take(20).forEachIndexed { n, phrase ->
            val i = page * 20 + n
            val label = phrase.topic + "  —  " + if (showPhrases) phrase.text.replace("\n", " / ") else "• • • • •"
            row("${i + 1}.  $label") { editPhrase(i) }
        }
        title("")
        row("▶  TORNA AL GIOCO") { finish() }
        box.post { box.getChildAt(focus.coerceIn(1, box.childCount - 1))?.requestFocus() }
    }

    private fun refresh() {
        var focus = box.indexOfChild(currentFocus)
        if (focus < 0) focus = (0 until box.childCount).firstOrNull { box.getChildAt(it).tag != null } ?: 1
        for (i in 0 until box.childCount) box.getChildAt(i).tag = null
        build(focus)
    }

    private fun editPhrase(i: Int) {
        AlertDialog.Builder(this).setTitle("Frase ${i + 1}")
            .setItems(arrayOf("Modifica", "Elimina")) { _, which ->
                if (which == 0) phraseDialog(i) else {
                    store.phrases = store.phrases.filterIndexed { n, _ -> n != i }
                    refresh()
                }
            }.show()
    }

    /** Due campi: argomento e frase (anche su più righe). index null = nuova */
    private fun phraseDialog(index: Int?, draft: Phrase? = null) {
        val old = draft ?: index?.let { store.phrases[it] } ?: Phrase("", "")
        fun label(text: String) = TextView(this).apply { this.text = text; textSize = 16f }
        val topic = EditText(this).apply {
            setText(old.topic)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        }
        val text = EditText(this).apply {
            setText(old.text)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 3
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(label("Argomento"))
            addView(topic)
            addView(label("Frase (4 righe: 12, 14, 14, 12 caselle)"))
            addView(text)
        }
        AlertDialog.Builder(this).setTitle(if (index == null) "Nuova frase" else "Modifica frase").setView(form)
            .setNegativeButton("ANNULLA", null)
            .setPositiveButton("SALVA") { _, _ ->
                val phrase = Phrase(
                    topic.text.toString().trim().uppercase().replace("\n", " ").ifEmpty { "FRASE MISTERIOSA" },
                    text.text.toString().uppercase().lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
                )
                if (phrase.text.isEmpty() || !fits(phrase.text)) {
                    Toast.makeText(this, "Frase vuota o troppo lunga", Toast.LENGTH_LONG).show()
                    phraseDialog(index, phrase)
                } else {
                    val list = store.phrases.toMutableList()
                    if (index == null) list.add(phrase) else list[index] = phrase
                    store.phrases = list
                    refresh()
                }
            }.showOnTop()
        topic.requestFocus()
    }

    /** Pannello dei nomi memorizzati: si sceglie dall'elenco senza riscrivere */
    private fun pickName(i: Int) {
        val saved = store.savedNames
        val items = mutableListOf("➕  Nuovo nome")
        items.addAll(saved)
        if (saved.isNotEmpty()) items.add("🗑  Cancella un nome")
        AlertDialog.Builder(this).setTitle("Giocatore ${i + 1}")
            .setItems(items.toTypedArray()) { _, which ->
                when {
                    which == 0 -> input("Nome giocatore ${i + 1}") { store.setName(i, it); refresh() }
                    which <= saved.size -> { store.setName(i, saved[which - 1]); refresh() }
                    else -> deleteName()
                }
            }.showOnTop()
    }

    private fun deleteName() {
        val saved = store.savedNames
        AlertDialog.Builder(this).setTitle("Quale nome cancello?")
            .setItems(saved.toTypedArray()) { _, which -> store.savedNames = saved - saved[which] }
            .setNegativeButton("ANNULLA", null)
            .showOnTop()
    }

    /** Finestra in alto, così la tastiera non la copre */
    private fun AlertDialog.Builder.showOnTop(): AlertDialog {
        val dialog = create()
        dialog.window?.apply {
            setGravity(Gravity.TOP)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        }
        dialog.show()
        return dialog
    }

    private fun input(title: String, done: (String) -> Unit) {
        val e = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        }
        val dialog = AlertDialog.Builder(this).setTitle(title).setView(e)
            .setNegativeButton("ANNULLA", null)
            .setPositiveButton("SALVA") { _, _ -> done(e.text.toString()) }
            .showOnTop()
        // il tasto di conferma della tastiera salva subito
        e.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) {
                done(e.text.toString()); dialog.dismiss(); true
            } else false
        }
        e.requestFocus()
    }
}
