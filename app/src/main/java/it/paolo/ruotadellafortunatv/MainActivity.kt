package it.paolo.ruotadellafortunatv

import android.app.Activity
import android.app.AlertDialog
import android.os.SystemClock
import android.os.Bundle
import android.os.CountDownTimer
import android.view.WindowManager
import android.widget.TextView
import android.view.Gravity
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.widget.Button
import android.widget.LinearLayout
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.view.KeyEvent
import android.view.View
import android.content.Context
import android.graphics.*
import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import kotlin.math.*

class MainActivity : Activity() {
    private lateinit var game: GameView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility =
            (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        game = GameView(this)
        setContentView(game)
    }

    override fun onResume() {
        super.onResume()
        game.reload()
    }

    private fun openSettings() = startActivity(Intent(this, SettingsActivity::class.java))

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> { game.moveAction(-1); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { game.moveAction(1); return true }
            // tenendo premuto si carica la forza, al rilascio la ruota parte
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (event == null || event.repeatCount == 0) game.press()
                return true
            }
            KeyEvent.KEYCODE_N, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { game.changePhrase(); return true }
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                AlertDialog.Builder(this).setTitle("Cosa vuoi fare?")
                    .setItems(arrayOf("Continua", "Cambia frase", "Scopri tutta la frase", "Impostazioni", "Menu principale", "Azzera punteggi")) { _, i ->
                        when (i) {
                            1 -> game.changePhrase()
                            2 -> game.revealAll()
                            3 -> openSettings()
                            4 -> finish()
                            5 -> game.resetScores()
                        }
                    }.show()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
            game.release()
            return true
        }
        return super.onKeyUp(keyCode, event)
    }
}

private const val VOWEL = 250
private const val CHARGE_MS = 2500f // tempo per la forza massima
private const val MANCHES = 7
private const val EXPRESS_VALUE = 300
private const val MIN_PRIZE = 1000
private const val JOLLY = -1

private class GameView(context: Context) : View(context) {
    private val store = Store(context)
    private var players = listOf("GIOCATORE 1")
    private var phraseList = listOf<Phrase>()
    private var topic = ""
    private val money = IntArray(4) // manche
    private val total = IntArray(4)
    private val jolly = BooleanArray(4)
    private var pending = 0
    private val typed = mutableSetOf<Int>() // caselle completate nella soluzione
    private var cursor = -1
    private var action = 0
    private val actions = listOf("GIRA", "VOCALE  € $VOWEL", "DO LA SOLUZIONE")
    private val used = mutableSetOf<Char>()
    private var lit = setOf<Char>()
    private var litUntil = 0L
    private var phraseIndex = 0
    private var manche = 1
    private var order = listOf<Int>() // nomi sorteggiati nei riquadri
    private var phrase = ""
    private val revealed = mutableSetOf<Char>()
    private var lastTick = 0
    private var noLetter = ' ' // lettera assente, mostrata col divieto
    private var noUntil = 0L
    private var tone: ToneGenerator? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val red = Color.rgb(232,30,80)
    private val pink = Color.rgb(240,90,170)
    private val blue = Color.rgb(0,150,230)
    private val yellow = Color.rgb(250,205,30)
    private val green = Color.rgb(140,190,50)
    private val white = Color.rgb(232,232,245)
    private val navy = Color.rgb(20,25,65)
    private val black = Color.rgb(12,12,18)
    private val gameWheel = shuffledWheel()
    // in una sola manche, a caso, la ruota ha 4 spicchi EXPRESS (mai uno accanto all'altro)
    private val expressManche = (1..MANCHES).random()
    private val expressSlots = setOf(3, 9, 15, 21) // a metà tra BANCAROTTA e PASSA

    private var wedges = gameWheel
    private var wedgeColors = colorsFor(gameWheel)
    private var express = false

    // 24 spicchi in 4 quarti uguali: BANCAROTTA in alto e in basso, PASSA a destra e sinistra,
    // EXPRESS sulle diagonali, soldi divisi in parti uguali
    private fun shuffledWheel(): List<String> {
        val big = listOf("2000", "2500", "JOLLY", "2500")
        val groups = listOf(
            listOf("100", "500", "250", "350"),
            listOf("150", "400", "200", "300")
        )
        val turn = (0..3).random() * 6
        val quarters = (0..3).flatMap { q ->
            listOf(if (q % 2 == 0) "BANCAROTTA" else "PASSA", big[q]) + groups[q % 2].shuffled()
        }
        return List(quarters.size) { quarters[(it + turn) % quarters.size] }
    }

    private fun colorsFor(wheel: List<String>): IntArray {
        val palette = intArrayOf(red, pink, blue, green, yellow, Color.rgb(140,75,200))
        var n = 0
        return IntArray(wheel.size) { i ->
            when (wheel[i]) {
                "PASSA" -> white
                "BANCAROTTA" -> black
                "JOLLY" -> Color.rgb(0,185,160)
                "EXPRESS" -> Color.rgb(0,95,55)
                "2500" -> navy
                "2000" -> Color.rgb(225,125,35)
                else -> palette[n++ % palette.size]
            }
        }
    }
private val step = 360f / wedges.size
    private var selected = 0
    private var rotation = 0f
    private var spinning = false
    private var message = "SCEGLI E PREMI OK"
    private var lastResult = ""
    private var animator: ValueAnimator? = null

    fun reload() {
        if (order.size != store.players) order = (0 until store.players).shuffled()
        players = order.map { store.name(it) }
        if (selected >= players.size) selected = 0
        val fresh = store.phrases
        if (fresh != phraseList) {
            phraseList = fresh
            // se la frase in gioco c'è ancora, la partita continua com'è
            val same = fresh.indexOfFirst { it.text == phrase }
            if (same >= 0) phraseIndex = same
            else {
                phraseIndex = store.draw(fresh, phrase)
                startPhrase()
            }
        }
        invalidate()
    }

    fun resetScores() {
        money.fill(0); total.fill(0); jolly.fill(false); invalidate()
    }

    private fun solved() = phrase.all { !it.isLetter() || base(it) in revealed }

    fun revealAll() {
        pending = 0
        cursor = -1
        phrase.forEach { revealed.add(base(it)) }
        invalidate()
    }

    private fun startPhrase() {
        val current = phraseList[phraseIndex % phraseList.size]
        topic = current.topic
        phrase = current.text
        express = false
        wedges = gameWheel.mapIndexed { i, v -> if (manche == expressManche && i in expressSlots) "EXPRESS" else v }
        wedgeColors = colorsFor(wedges)
        money.fill(0); typed.clear(); cursor = -1; revealed.clear(); used.clear(); lit = emptySet(); pending = 0; noUntil = 0L
                lastResult = ""
        store.markShown(current)
        selected = (manche - 1) % players.size
        action = 0
        message = "MANCHE $manche: INIZIA ${players[selected]}"
    }

    fun changePhrase() {
        phraseIndex = store.draw(phraseList, phrase)
        startPhrase()
        invalidate()
    }

    private fun nextManche() {
        if (manche < MANCHES) {
            manche++
            changePhrase()
        } else endGame()
    }

    private fun endGame() {
        val best = total.take(players.size).maxOrNull() ?: 0
        val winners = players.filterIndexed { i, _ -> total[i] == best }
        val text = if (winners.size == 1) "${winners[0]} vince con € $best e va alle manche finali!"
            else "Parità a € $best: ${winners.joinToString(" e ")}"
        AlertDialog.Builder(context).setTitle("FINE DELLE MANCHE").setMessage(text)
            .setPositiveButton("MENU PRINCIPALE") { _, _ -> (context as Activity).finish() }
            .setNegativeButton("CHIUDI", null).show()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val s = min(width / 1920f, height / 1080f)
        canvas.save()
        canvas.translate((width - 1920f*s)/2f, (height - 1080f*s)/2f)
        canvas.scale(s, s)
        drawBackground(canvas)
        drawHeader(canvas)
        drawBoard(canvas)
        drawWheel(canvas)
        drawPlayers(canvas)
        drawFooter(canvas)
        drawNoLetter(canvas)
        canvas.restore()
    }

    /** Lettera che non c'è: grande, dentro un segnale di divieto */
    private fun drawNoLetter(c: Canvas) {
        val left = noUntil - System.currentTimeMillis()
        if (left <= 0) return
        p.color = Color.argb(170,0,0,0); c.drawRect(-width.toFloat(), -height.toFloat(), 1920f + width, 1080f + height, p)
        p.color = Color.WHITE; c.drawCircle(960f, 540f, 330f, p)
        txt(c, noLetter.toString(), 960f, 690f, 420f, Color.rgb(8,29,69))
        p.style = Paint.Style.STROKE; p.strokeWidth = 55f; p.color = Color.rgb(225,25,45)
        c.drawCircle(960f, 540f, 330f, p)
        c.drawLine(727f, 307f, 1193f, 773f, p)
        p.style = Paint.Style.FILL
        postInvalidateDelayed(left)
    }

    private fun txt(c: Canvas, value: String, x: Float, y: Float, size: Float, color: Int = Color.WHITE, bold: Boolean = true) {
        p.color = color; p.textSize = size; p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        c.drawText(value, x, y, p)
    }

    private fun drawBackground(c: Canvas) {
        c.drawColor(Ui.BG)
        p.shader = LinearGradient(0f, 0f, 1920f, 1080f, Ui.BG, Ui.BG, Shader.TileMode.CLAMP)
        c.drawRect(0f,0f,1920f,1080f,p); p.shader = null
        p.color = Color.argb(18,100,190,255)
        for (i in 0..22) c.drawCircle((i*173 % 1920).toFloat(), (i*97 % 1080).toFloat(), 3f, p)
    }

    private fun drawHeader(c: Canvas) {
        txt(c, "LA RUOTA DELLA FORTUNA", 650f, 82f, 54f, Color.WHITE)
        txt(c, "⚙", 1815f, 78f, 54f, Color.rgb(255,211,76))
        p.color = Color.rgb(255,205,58); c.drawRoundRect(400f,105f,900f,114f,5f,5f,p)
    }

    private fun drawBoard(c: Canvas) {
        val board = RectF(40f,145f,1260f,790f)
        p.color = Color.rgb(5,22,80); c.drawRoundRect(board,28f,28f,p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 6f; p.color = Color.rgb(255,199,54)
        c.drawRoundRect(board,28f,28f,p); p.style = Paint.Style.FILL
        txt(c,topic,650f,210f,38f,Color.rgb(255,216,105))
        val lines = layout(phrase)
        val cellW = 76f; val cellH = 112f; val pitch = 84f
        val left = 650f - (14 * pitch - 8f) / 2
        for (row in 0 until 4) {
            val y = 238f + row * 124f
            val shift = (14 - ROWS[row]) / 2
            for (col in 0 until ROWS[row]) {
                val ch = lines?.get(row)?.get(col) ?: ' '
                val pos = row * 14 + col
                val x = left + (col + shift) * pitch
                val rect = RectF(x, y, x + cellW, y + cellH)
                if (ch == ' ') {
                    p.color = Color.rgb(12, 92, 100)
                    c.drawRoundRect(rect, 8f, 8f, p)
                } else if (!ch.isLetter() || base(ch) in revealed || pos in typed) {
                    val glow = base(ch) in lit && System.currentTimeMillis() < litUntil
                    if (glow) {
                        val on = System.currentTimeMillis() / 250 % 2 == 0L
                        p.color = Color.argb(if (on) 190 else 70, 90, 220, 255)
                        c.drawRoundRect(x - 8f, y - 8f, x + cellW + 8f, y + cellH + 8f, 14f, 14f, p)
                        p.color = Color.BLACK
                        postInvalidateDelayed(120)
                    }
                    p.shader = LinearGradient(x, y, x + cellW, y + cellH, Color.WHITE,
                        if (glow) Color.rgb(120, 230, 255) else Color.rgb(255, 225, 140), Shader.TileMode.CLAMP)
                    c.drawRoundRect(rect, 8f, 8f, p); p.shader = null
                    txt(c, ch.toString(), x + cellW / 2, y + 80f, 68f, Color.rgb(8, 29, 69))
                } else {
                    // casella coperta: bianca, gialla se è quella da completare
                    p.color = if (pos == cursor) Color.rgb(255, 215, 0) else Color.rgb(235, 240, 248)
                    c.drawRoundRect(rect, 8f, 8f, p)
                }
            }
        }
        if (lines == null) txt(c, "FRASE TROPPO LUNGA: MODIFICALA", 650f, 480f, 40f, Color.rgb(255, 216, 105))
        txt(c,"MANCHE $manche DI ${MANCHES}",650f,765f,20f,Color.rgb(145,181,228),false)
    }

    private fun drawWheel(c: Canvas) {
        val cx = 1590f; val cy = 430f; val r = 265f
        val box = RectF(cx - r, cy - r, cx + r, cy + r)
        // ombra e bordo dorato
        p.color = Color.argb(110,0,0,0); c.drawCircle(cx + 8, cy + 14, r + 36, p)
        p.shader = LinearGradient(cx - r, cy - r, cx + r, cy + r,
            intArrayOf(Color.rgb(255,236,150), Color.rgb(170,115,20), Color.rgb(255,215,80)), null, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r + 34, p); p.shader = null
        p.color = Color.rgb(40,20,60); c.drawCircle(cx, cy, r + 8, p)

        c.save(); c.rotate(rotation, cx, cy)
        for (i in wedges.indices) {
            val start = -90f + i * step
            val v = wedges[i]
            p.shader = RadialGradient(cx, cy, r, intArrayOf(Color.WHITE, wedgeColors[i]), floatArrayOf(0.22f, 0.6f), Shader.TileMode.CLAMP)
            c.drawArc(box, start, step, true, p); p.shader = null
            p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.color = Color.argb(200,255,245,200)
            c.drawArc(box, start, step, true, p); p.style = Paint.Style.FILL
            // scritta lungo il raggio
            c.save(); c.rotate(start + step / 2, cx, cy)
            val label = when (v) { "2500" -> "2.500€"; "PASSA", "JOLLY", "BANCAROTTA", "EXPRESS" -> v; else -> "$v€" }
            val ink = when (v) { "BANCAROTTA", "JOLLY", "EXPRESS" -> Color.WHITE; "2500" -> Color.rgb(255,205,60); else -> black }
            txt(c, label, cx + r * 0.65f, cy + 9f, if (v == "BANCAROTTA" || v == "EXPRESS") 22f else 28f, ink)
            c.restore()
        }
        // pioli
        for (i in wedges.indices) {
            val a = Math.toRadians((-90f + i * step).toDouble())
            p.color = Color.WHITE
            c.drawCircle(cx + cos(a).toFloat() * (r - 9), cy + sin(a).toFloat() * (r - 9), 5f, p)
        }
        // mozzo
        p.shader = RadialGradient(cx - 20, cy - 20, 90f, Color.rgb(255,245,190), Color.rgb(185,125,20), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, 68f, p); p.shader = null
        p.color = Color.rgb(12,35,77); c.drawCircle(cx, cy, 46f, p)
        txt(c, "★", cx, cy + 17f, 50f, Color.rgb(255,220,104))
        c.restore()

        // lampadine: si alternano mentre gira
        val phase = if (spinning) (rotation / step).toInt() else 0
        for (i in 0 until 32) {
            val a = Math.toRadians(i * 11.25)
            val x = cx + cos(a).toFloat() * (r + 22); val y = cy + sin(a).toFloat() * (r + 22)
            val on = (i + phase) % 2 == 0
            if (on) { p.color = Color.argb(80,255,250,180); c.drawCircle(x, y, 13f, p) }
            p.color = if (on) Color.rgb(255,253,220) else Color.rgb(150,105,40)
            c.drawCircle(x, y, 7f, p)
        }
        // segnalino fermo, sopra la ruota: solo la punta arriva al bordo
        val top = cy - r - 72
        val pointer = Path().apply { moveTo(cx - 28, top); lineTo(cx + 28, top); lineTo(cx, cy - r + 6); close() }
        p.color = Color.rgb(235,40,60); c.drawPath(pointer, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 4f; p.color = Color.WHITE
        c.drawPath(pointer, p); p.style = Paint.Style.FILL
        p.color = Color.WHITE; c.drawCircle(cx, top + 14, 8f, p)
    }

    private fun darken(color: Int): Int = Color.rgb((Color.red(color)*0.58).toInt(),(Color.green(color)*0.58).toInt(),(Color.blue(color)*0.58).toInt())

    private fun drawPlayers(c: Canvas) {
        val colors = intArrayOf(Color.rgb(215,40,60), Color.rgb(20,145,75), Color.rgb(135,60,190), Color.rgb(220,115,0))
        // con 4 giocatori i riquadri si stringono per non toccare i pulsanti
        val four = players.size > 3
        for (i in players.indices) {
            val x=if (four) 40f+i*322f else 65f+i*420f
            val y=835f; val w=if (four) 305f else 390f
            val turn = i == selected
            // ogni giocatore ha il suo colore: pieno quando tocca a lui, scuro negli altri casi
            p.color = if (turn) colors[i % colors.size] else darken(colors[i % colors.size])
            c.drawRoundRect(x,y,x+w,y+130f,18f,18f,p)
            p.style=Paint.Style.STROKE; p.strokeWidth=if (turn) 9f else 3f
            p.color=if (turn) Color.YELLOW else colors[i % colors.size]
            c.drawRoundRect(x,y,x+w,y+130f,18f,18f,p); p.style=Paint.Style.FILL
            txt(c,players[i] + if (jolly[i]) "  ★" else "",x+w/2,y+36f,28f)
            txt(c,"MANCHE  € ${money[i]}",x+w/2,y+79f,34f)
            txt(c,"TOTALE  € ${total[i]}",x+w/2,y+117f,26f)
        }
    }

    private fun drawFooter(c: Canvas) {
        if (chargeStart == 0L) txt(c, message, 1590f, 775f, 24f) else drawPower(c)
        val warning = notice()
        if (warning.isNotEmpty()) {
            val on = System.currentTimeMillis() / 500 % 2 == 0L
            p.color = if (on) Color.rgb(255,215,0) else Color.rgb(225,40,60)
            c.drawRoundRect(390f, 773f, 910f, 825f, 14f, 14f, p)
            txt(c, "⚠  $warning", 650f, 811f, 36f, if (on) black else Color.WHITE)
            postInvalidateDelayed(500)
        }
        actions.forEachIndexed { i, standard ->
            val label = if (i == 0 && express) "CONSONANTE  € $EXPRESS_VALUE" else standard
            val on = i == action
            val y = 800f + i * 80f
            p.color = if (on) Color.rgb(0,150,230) else Color.rgb(20,60,150)
            c.drawRoundRect(1350f, y, 1830f, y + 68f, 16f, 16f, p)
            if (on) {
                p.style = Paint.Style.STROKE; p.strokeWidth = 6f; p.color = Color.YELLOW
                c.drawRoundRect(1350f, y, 1830f, y + 68f, 16f, 16f, p); p.style = Paint.Style.FILL
            }
            txt(c, label, 1590f, y + 47f, 34f, if (on) Color.YELLOW else Color.WHITE)
        }
        txt(c, lastResult, 650f, 1005f, 28f)
        txt(c, "▲ ▼ SCEGLI     OK CONFERMA     ◀ ▶ MENU", 650f, 1045f, 20f, Color.rgb(255,218,101), false)
    }

    private var chargeStart = 0L // 0 = tasto OK non premuto

    private fun power() = ((SystemClock.uptimeMillis() - chargeStart) / CHARGE_MS).coerceIn(0f, 1f)

    fun press() {
        if (spinning || System.currentTimeMillis() < noUntil) return
        val spins = !solved() && pending == 0 && action == 0 && !express && !finished(false)
        if (spins) { chargeStart = SystemClock.uptimeMillis(); invalidate() } else act()
    }

    fun release() {
        if (chargeStart == 0L) return
        val force = power()
        chargeStart = 0L
        spin(force)
        invalidate()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) { chargeStart = 0L; invalidate() }
    }

    /** Barra della forza mentre si tiene premuto OK */
    private fun drawPower(c: Canvas) {
        if (chargeStart == 0L) return
        val force = power()
        p.color = Color.rgb(5,22,80); c.drawRoundRect(1350f, 745f, 1830f, 792f, 14f, 14f, p)
        p.color = Color.rgb((60 + 195 * force).toInt(), (210 - 170 * force).toInt(), 60)
        c.drawRoundRect(1356f, 751f, 1356f + 468f * force.coerceAtLeast(0.04f), 786f, 10f, 10f, p)
        txt(c, "FORZA: RILASCIA OK", 1590f, 779f, 28f)
        postInvalidateDelayed(30)
    }

    fun moveAction(direction: Int) {
        if (spinning || chargeStart != 0L) return
        action = (action + direction + actions.size) % actions.size
        invalidate()
    }

    fun act() {
        if (spinning || System.currentTimeMillis() < noUntil) return
        when {
            solved() -> nextManche()
            pending != 0 -> revealLetterDialog(false)
            action == 0 -> if (finished(false)) message = "CONSONANTI FINITE"
                else if (express) { pending = EXPRESS_VALUE; revealLetterDialog(false) }
                else spin(0.5f)
            action == 1 -> if (finished(true)) message = "VOCALI FINITE"
                else if (money[selected] >= VOWEL) revealLetterDialog(true)
                else message = "SERVONO € $VOWEL PER UNA VOCALE"
            else -> askSolution()
        }
        invalidate()
    }

    /** true se sul tabellone non restano vocali (o consonanti) da scoprire */
    private fun finished(vowels: Boolean) = phrase.none {
        it.isLetter() && (base(it) in "AEIOU") == vowels && base(it) !in revealed
    }

    private fun notice(): String = when {
        phrase.isEmpty() || solved() -> ""
        finished(true) -> "VOCALI FINITE"
        finished(false) -> "CONSONANTI FINITE"
        else -> ""
    }

    /** Prima casella ancora coperta, in ordine di lettura */
    private fun nextHidden(): Pair<Int, Char>? {
        val rows = layout(phrase) ?: return null
        for (row in 0..3) rows[row].forEachIndexed { col, ch ->
            val pos = row * 14 + col
            if (ch.isLetter() && base(ch) !in revealed && pos !in typed) return pos to base(ch)
        }
        return null
    }

    private fun askSolution() {
        val (pos, right) = nextHidden() ?: return
        cursor = pos
        invalidate()
        showPanel("SOLUZIONE: LETTERA NELLA CASELLA GIALLA", ('A'..'Z').toList(), 13, typed.isEmpty(), { letter ->
            if (letter == right) {
                typed.add(pos)
                if (nextHidden() != null) askSolution() else {
                    win()
                    revealAll()
                }
            } else stopSolution("SOLUZIONE SBAGLIATA", true)
            invalidate()
        }, { stopSolution("TEMPO SCADUTO", false) })
    }

    private fun stopSolution(reason: String, jollyValid: Boolean) {
        typed.clear()
        cursor = -1
        action = 0
        loseTurn(reason, jollyValid)
        invalidate()
    }

    private fun spin(force: Float) {
        spinning=true; message="LA RUOTA STA GIRANDO..."
        val start=rotation
        // più si tiene premuto, più giri fa; il punto di arresto resta casuale
        val extra=360f*(1+(3*force).toInt())+(0..359).random()
        animator?.cancel()
        animator=ValueAnimator.ofFloat(start,start+extra).apply {
            duration=(store.spinSeconds * 2000L * (0.5f + 0.7f * force)).toLong(); interpolator=DecelerateInterpolator(1.3f)
            addUpdateListener {
                rotation = it.animatedValue as Float
                val tick = (rotation / step).toInt()
                if (tick != lastTick) {
                    lastTick = tick
                    if (store.sound) tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 20)
                }
                invalidate()
            }
            addListener(object: android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    rotation%=360f
                    val normalized=(360f-rotation)%360f
                    val index=(normalized/step).toInt().coerceIn(0, wedges.size - 1)
                    val value=wedges[index]
                    lastResult="${players[selected]}  •  $value"
                    spinning=false
                    when (value) {
                        "PASSA" -> loseTurn(value, true)
                        "BANCAROTTA" -> {
                            // si perde tutto: soldi della manche e totale
                            money[selected] = 0
                            total[selected] = 0
                            loseTurn(value)
                        }
                        "EXPRESS" -> {
                            express = true
                            action = 0
                            message = "EXPRESS! LETTERE SENZA GIRARE"
                        }
                        "JOLLY" -> {
                            pending = JOLLY
                            message = "JOLLY: INDOVINA UNA LETTERA"
                            postDelayed({ if (pending != 0 && isShown && hasWindowFocus()) revealLetterDialog(false) }, 700)
                        }
                        else -> {
                            pending = value.toInt()
                            message = "€ $pending A LETTERA"
                            postDelayed({ if (pending != 0 && isShown && hasWindowFocus()) revealLetterDialog(false) }, 700)
                        }
                    }
                    spinning=false; invalidate()
                }
            })
            start()
        }
    }

    /** Chi indovina la frase porta la manche nel totale */
    private fun win() {
        // chi indovina vince almeno 1000 euro
        money[selected] = max(money[selected], MIN_PRIZE)
        total[selected] += money[selected]
        message = "${players[selected]} VINCE € ${money[selected]}! OK: AVANTI"
    }

    private fun loseTurn(reason: String, jollyValid: Boolean = false) {
        if (jollyValid && jolly[selected]) {
            jolly[selected] = false
            message = "$reason: IL JOLLY TI SALVA"
        } else {
            // in EXPRESS un errore fa perdere i soldi della manche
            if (express) money[selected] = 0
            express = false
            selected = (selected + 1) % players.size
            message = "$reason: TOCCA A ${players[selected]}"
        }
    }

    private var letterDialog: AlertDialog? = null

    private fun revealLetterDialog(vowel: Boolean) {
        val what = if (vowel) "VOCALE (€ $VOWEL)" else if (pending == JOLLY) "CONSONANTE PER IL JOLLY" else "CONSONANTE (€ $pending)"
        val letters = ('A'..'Z').filter { (it in "AEIOU") == vowel }
        // le vocali si possono annullare con Indietro, le consonanti no
        showPanel(what, letters, if (vowel) 5 else 11, vowel, { choose(it, vowel) }) {
            pending = 0
            loseTurn("TEMPO SCADUTO")
            invalidate()
        }
    }

    private fun showPanel(what: String, letters: List<Char>, columns: Int, cancelable: Boolean,
                          pick: (Char) -> Unit, timeout: () -> Unit) {
        if (spinning || letterDialog?.isShowing == true) return
        fun dp(v: Int) = Ui.dp(context, v)
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(8))
            setBackgroundColor(Ui.BG)
        }
        val header = TextView(context).apply {
            textSize = 18f
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        panel.addView(header)
        val warning = notice().let { if (it.isEmpty()) "" else "     ⚠ $it" }
        val dialog = AlertDialog.Builder(context).setView(panel).create()
        dialog.setCancelable(cancelable)
        var first: Button? = null
        letters.chunked(columns).forEach { group ->
            val row = LinearLayout(context)
            group.forEach { letter ->
                val button = Button(context).apply {
                    text = letter.toString()
                    textSize = 20f
                    typeface = Typeface.DEFAULT_BOLD
                    minHeight = 0; minimumHeight = 0; minWidth = 0; minimumWidth = 0
                    setPadding(0, 0, 0, 0)
                    background = letterBackground()
                    setTextColor(ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()),
                        intArrayOf(Color.YELLOW, Color.WHITE)
                    ))
                    setOnClickListener { dialog.dismiss(); pick(letter) }
                }
                if (first == null) first = button
                row.addView(button, LinearLayout.LayoutParams(0, dp(40), 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
            }
            repeat(columns - group.size) { row.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f).apply { setMargins(dp(3), 0, dp(3), 0) }) }
            panel.addView(row)
        }
        val timer = object : CountDownTimer(15000L, 200L) {
            var last = 0L
            override fun onTick(left: Long) {
                val seconds = (left + 999) / 1000
                if (seconds == last) return
                last = seconds
                header.text = "$what     ⏱ $seconds$warning"
                header.setTextColor(if (seconds <= 5) Color.rgb(255,90,90) else Color.YELLOW)
                if (seconds <= 5 && store.sound) tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
            }
            override fun onFinish() {
                dialog.dismiss()
                timeout()
            }
        }
        dialog.setOnDismissListener { timer.cancel() }
        dialog.setOnCancelListener { cursor = -1; invalidate() }
        letterDialog = dialog
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setGravity(Gravity.BOTTOM)
            setLayout(-1, -2)
            decorView.setPadding(0, 0, 0, 0)
        }
        timer.start()
        first?.requestFocus()
    }

    private fun letterBackground() = StateListDrawable().apply {
        fun box(fill: Int, border: Int, width: Int) = GradientDrawable().apply {
            setColor(fill); cornerRadius = 12f; setStroke(width, border)
        }
        addState(intArrayOf(android.R.attr.state_focused), box(Color.rgb(0, 150, 230), Color.YELLOW, 7))
        addState(intArrayOf(), box(Color.rgb(20, 60, 150), Color.rgb(70, 120, 210), 2))
    }

    private fun choose(letter: Char, vowel: Boolean) {
        action = 0
        if (vowel) money[selected] -= VOWEL
        val repeated = !used.add(letter)
        val forJolly = !vowel && pending == JOLLY
        val count = phrase.count { base(it) == letter }
        lastResult = "LETTERA: $letter"
        if (!repeated && count > 0) {
            revealed.add(letter)
            lit = setOf(letter)
            litUntil = System.currentTimeMillis() + 3000
            if (forJolly) jolly[selected] = true
            val win = if (vowel || forJolly) 0 else count * pending
            money[selected] += win
            message = if (forJolly) "HAI VINTO IL JOLLY!" else if (vowel) "$count × $letter  (vocale € $VOWEL)" else "$count × $letter  =  € $win"
            if (solved()) win()
            postDelayed({ invalidate() }, 3100)
        } else loseTurn(if (repeated) "$letter GIÀ DETTA" else "LA $letter NON C'È", true)
        if (count == 0) {
            noLetter = letter
            noUntil = System.currentTimeMillis() + 2500
            if (store.sound) tone?.startTone(ToneGenerator.TONE_SUP_ERROR, 600)
        }
        pending = 0
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 40) }.getOrNull()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel(); letterDialog?.dismiss(); tone?.release(); tone = null
        super.onDetachedFromWindow()
    }
}
