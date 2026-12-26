package it.paolo.ruotadellafortunatv

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.content.Context
import android.graphics.*
import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.view.Gravity
import android.text.InputType
import kotlin.math.*

class MainActivity : Activity() {
    private lateinit var game: GameView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility =
            (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        game = GameView(this) { openSettings() }
        setContentView(game)
        game.post { if (game.isFirstRun) openSettings() }
    }

    private fun openSettings() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 12, 36, 4)
        }
        fun field(hint: String, value: String, multiline: Boolean = false): EditText {
            val e = EditText(this).apply {
                this.hint = hint
                setText(value)
                textSize = 18f
                setSingleLine(!multiline)
                if (multiline) {
                    minLines = 3
                    gravity = Gravity.TOP
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                }
            }
            box.addView(e, LinearLayout.LayoutParams(-1, if (multiline) 130 else 58))
            return e
        }
        val title = TextView(this).apply { text = "GIOCATORI"; textSize = 16f; setTextColor(Color.rgb(20,90,170)) }
        box.addView(title)
        val p1 = field("Giocatore 1", game.players[0])
        val p2 = field("Giocatore 2", game.players[1])
        val p3 = field("Giocatore 3", game.players[2])
        val phrasesTitle = TextView(this).apply {
            text = "FRASI DA INDOVINARE  •  una frase per riga"
            textSize = 16f
            setTextColor(Color.rgb(20,90,170))
            setPadding(0, 14, 0, 4)
        }
        box.addView(phrasesTitle)
        val phrases = field("Esempio: IL GATTO CON GLI STIVALI", game.phraseList.joinToString("\n"), true)
        AlertDialog.Builder(this)
            .setTitle("⚙ IMPOSTAZIONI PARTITA")
            .setView(box)
            .setNegativeButton("ANNULLA", null)
            .setPositiveButton("SALVA E GIOCA") { _, _ ->
                game.setSetup(
                    listOf(p1.text.toString(), p2.text.toString(), p3.text.toString()),
                    phrases.text.toString()
                )
            }
            .show()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> { game.changePlayer(-1); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { game.changePlayer(1); return true }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { game.spin(); return true }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS -> { openSettings(); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { game.revealLetterDialog(); return true }
            KeyEvent.KEYCODE_N -> { game.nextPhrase(); return true }
            KeyEvent.KEYCODE_BACK -> return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

private class GameView(context: Context, private val settings: () -> Unit) : View(context) {
    val players = arrayOf("GIOCATORE 1", "GIOCATORE 2", "GIOCATORE 3")
    var phraseList = mutableListOf("LA RUOTA DELLA FORTUNA")
    var isFirstRun = true
        private set
    private var phraseIndex = 0
    private var phrase = phraseList[0]
    private val revealed = mutableSetOf<Char>()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val values = arrayOf("100", "200", "300", "500", "JOLLY", "1000", "150", "PERDI")
    private val colors = intArrayOf(
        Color.rgb(27,105,205), Color.rgb(204,45,65), Color.rgb(15,151,111), Color.rgb(238,171,35),
        Color.rgb(112,70,185), Color.rgb(18,145,177), Color.rgb(214,91,37), Color.rgb(48,59,83)
    )
    private var selected = 0
    private var rotation = 0f
    private var spinning = false
    private var message = "OK: GIRA  •  GIÙ: SCEGLI LETTERA  •  SU: IMPOSTAZIONI"
    private var lastResult = ""
    private var animator: ValueAnimator? = null

    fun setSetup(names: List<String>, rawPhrases: String) {
        for (i in 0..2) players[i] = names.getOrNull(i)?.trim()?.takeIf { it.isNotEmpty() } ?: "GIOCATORE ${i+1}"
        phraseList = rawPhrases.lines().map { it.trim().uppercase() }.filter { it.isNotEmpty() }.toMutableList()
        if (phraseList.isEmpty()) phraseList.add("LA RUOTA DELLA FORTUNA")
        phraseIndex = 0
        startPhrase()
        isFirstRun = false
        invalidate()
    }

    private fun startPhrase() {
        phrase = phraseList[phraseIndex % phraseList.size]
        revealed.clear()
        phrase.filter { !it.isLetter() }.forEach { revealed.add(it) }
        lastResult = ""
        message = "NUOVA FRASE  •  ${phraseIndex + 1}/${phraseList.size}"
    }

    fun nextPhrase() {
        phraseIndex = (phraseIndex + 1) % phraseList.size
        startPhrase()
        invalidate()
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
        canvas.restore()
    }

    private fun txt(c: Canvas, value: String, x: Float, y: Float, size: Float, color: Int = Color.WHITE, bold: Boolean = true) {
        p.color = color; p.textSize = size; p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        c.drawText(value, x, y, p)
    }

    private fun drawBackground(c: Canvas) {
        c.drawColor(Color.rgb(2, 8, 24))
        p.shader = LinearGradient(0f, 0f, 1920f, 1080f, Color.rgb(9,34,82), Color.rgb(1,5,18), Shader.TileMode.CLAMP)
        c.drawRect(0f,0f,1920f,1080f,p); p.shader = null
        p.color = Color.argb(18,100,190,255)
        for (i in 0..22) c.drawCircle((i*173 % 1920).toFloat(), (i*97 % 1080).toFloat(), 3f, p)
    }

    private fun drawHeader(c: Canvas) {
        txt(c, "LA RUOTA DELLA FORTUNA", 820f, 82f, 54f, Color.WHITE)
        txt(c, "⚙", 1815f, 78f, 54f, Color.rgb(255,211,76))
        p.color = Color.rgb(255,205,58); c.drawRoundRect(570f,105f,1070f,114f,5f,5f,p)
    }

    private fun drawBoard(c: Canvas) {
        val board = RectF(55f,145f,1305f,790f)
        p.color = Color.rgb(7,28,69); c.drawRoundRect(board,28f,28f,p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 6f; p.color = Color.rgb(255,199,54)
        c.drawRoundRect(board,28f,28f,p); p.style = Paint.Style.FILL
        txt(c,"TABELLONE",680f,205f,31f,Color.rgb(255,216,105))
        val lines = wrapPhrase(phrase, 19).take(4)
        val cellW = 56f; val cellH = 92f; val gap = 7f
        val rowY = floatArrayOf(250f, 365f, 480f, 595f)
        for (row in 0 until 4) {
            val line = lines.getOrNull(row).orEmpty()
            val total = line.length * (cellW + gap) - gap
            var x = 680f - total/2f
            for (ch in line) {
                if (ch == ' ') {
                    x += cellW * 0.48f
                    continue
                }
                val isLetter = ch.isLetter()
                val shown = !isLetter || revealed.contains(ch)
                val rect = RectF(x,rowY[row],x+cellW,rowY[row]+cellH)
                if (!isLetter) {
                    p.color = Color.rgb(9,20,43)
                    c.drawRoundRect(rect,8f,8f,p)
                } else if (shown) {
                    p.shader = LinearGradient(x,rowY[row],x+cellW,rowY[row]+cellH,Color.rgb(255,246,199),Color.rgb(255,205,79),Shader.TileMode.CLAMP)
                    c.drawRoundRect(rect,8f,8f,p); p.shader = null
                    p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = Color.WHITE
                    c.drawRoundRect(rect,8f,8f,p); p.style = Paint.Style.FILL
                    txt(c,ch.toString(),x+cellW/2,rowY[row]+64f,52f,Color.rgb(8,29,69))
                } else {
                    p.color = Color.rgb(14,35,72)
                    c.drawRoundRect(rect,8f,8f,p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = Color.rgb(38,78,130)
                    c.drawRoundRect(rect,8f,8f,p); p.style = Paint.Style.FILL
                }
                x += cellW + gap
            }
        }
        txt(c,"FRASE ${phraseIndex+1} DI ${phraseList.size}",680f,748f,20f,Color.rgb(145,181,228),false)
    }

    private fun wrapPhrase(value: String, maxChars: Int): List<String> {
        val words = value.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val out = mutableListOf<String>(); var line = ""
        for (word in words) {
            if (line.isNotEmpty() && line.length + 1 + word.length > maxChars) {
                out.add(line); line = word
            } else line = if (line.isEmpty()) word else "$line $word"
        }
        if (line.isNotEmpty()) out.add(line)
        return out
    }

    private fun drawWheel(c: Canvas) {
        val cx=1605f; val cy=430f; val radius=215f
        p.color=Color.argb(90,0,0,0); c.drawCircle(cx+8,cy+13,radius+17,p)
        c.save(); c.rotate(rotation,cx,cy)
        for (i in values.indices) {
            val start=-90f+i*45f
            p.shader=RadialGradient(cx,cy, radius, intArrayOf(colors[i], darken(colors[i])), null, Shader.TileMode.CLAMP)
            c.drawArc(cx-radius,cy-radius,cx+radius,cy+radius,start,45f,true,p); p.shader=null
            p.color=Color.rgb(255,235,174); p.style=Paint.Style.STROKE; p.strokeWidth=4f
            c.drawArc(cx-radius,cy-radius,cx+radius,cy+radius,start,45f,true,p); p.style=Paint.Style.FILL
            val a=Math.toRadians(start+22.5)
            val tx=cx+cos(a).toFloat()*139f; val ty=cy+sin(a).toFloat()*139f
            c.save(); c.rotate(start+22.5f+90f,tx,ty)
            txt(c,values[i],tx,ty+10f,if(values[i].length>4)22f else 28f,Color.WHITE)
            c.restore()
        }
        p.color=Color.rgb(255,214,78); c.drawCircle(cx,cy,57f,p)
        p.color=Color.rgb(12,35,77); c.drawCircle(cx,cy,43f,p)
        txt(c,"★",cx,cy+15f,42f,Color.rgb(255,220,104))
        c.restore()
        val pointer=Path().apply { moveTo(cx-25,cy-radius-24); lineTo(cx+25,cy-radius-24); lineTo(cx,cy-radius+34); close() }
        p.color=Color.rgb(255,220,91); c.drawPath(pointer,p)
        p.color=Color.WHITE; p.style=Paint.Style.STROKE; p.strokeWidth=3f; c.drawPath(pointer,p); p.style=Paint.Style.FILL
        txt(c,"LA RUOTA",cx,690f,26f,Color.rgb(255,218,101))
    }

    private fun darken(color: Int): Int = Color.rgb((Color.red(color)*0.58).toInt(),(Color.green(color)*0.58).toInt(),(Color.blue(color)*0.58).toInt())

    private fun drawPlayers(c: Canvas) {
        for (i in 0..2) {
            val x=65f+i*420f; val y=835f; val w=390f
            p.color=if(i==selected) Color.rgb(255,198,54) else Color.rgb(12,39,83)
            c.drawRoundRect(x,y,x+w,y+104f,18f,18f,p)
            if(i==selected) {
                p.color=Color.rgb(255,237,169); p.style=Paint.Style.STROKE; p.strokeWidth=3f
                c.drawRoundRect(x,y,x+w,y+104f,18f,18f,p); p.style=Paint.Style.FILL
            }
            txt(c,players[i],x+w/2,y+65f,30f,if(i==selected) Color.rgb(8,25,55) else Color.WHITE)
        }
    }

    private fun drawFooter(c: Canvas) {
        txt(c,message,1500f,790f,22f,Color.WHITE,false)
        txt(c,"OK  GIRA     GIÙ  LETTERA     SU  IMPOSTAZIONI",1500f,845f,18f,Color.rgb(255,218,101),false)
        txt(c,lastResult,1500f,905f,25f,Color.WHITE)
        txt(c,"N  PROSSIMA FRASE",1500f,965f,18f,Color.rgb(155,190,235),false)
    }

    fun changePlayer(direction: Int) {
        if(spinning) return
        selected=(selected+direction+3)%3
        message="TURNO DI ${players[selected]}"
        invalidate()
    }

    fun spin() {
        if(spinning) return
        spinning=true; message="LA RUOTA STA GIRANDO..."
        val start=rotation
        val extra=360f*(5+(1..4).random())+(0..359).random()
        animator?.cancel()
        animator=ValueAnimator.ofFloat(start,start+extra).apply {
            duration=4800L; interpolator=DecelerateInterpolator(2.2f)
            addUpdateListener { rotation=it.animatedValue as Float; invalidate() }
            addListener(object: android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    rotation%=360f
                    val normalized=(360f-rotation%360f+22.5f)%360f
                    val index=(normalized/45f).toInt().coerceIn(0,7)
                    val value=values[index]
                    lastResult="${players[selected]}  •  $value"
                    message=if(value=="PERDI") "HAI PERSO IL TURNO" else "RISULTATO DELLA RUOTA"
                    spinning=false; invalidate()
                }
            })
            start()
        }
    }

    fun revealLetterDialog() {
        if(spinning) return
        val letters=("ABCDEFGHILMNOPQRSTUVZ").toCharArray()
        val builder=AlertDialog.Builder(context).setTitle("SCEGLI UNA LETTERA")
        builder.setItems(letters.map { it.toString() }.toTypedArray()) { _, which ->
            val letter=letters[which]
            val count=phrase.count { it==letter }
            if(count>0) {
                revealed.add(letter)
                message="BRAVO! $count LETTERE $letter"
            } else message="LA LETTERA $letter NON C'È"
            lastResult="LETTERA: $letter"
            invalidate()
        }
        builder.setNegativeButton("ANNULLA",null).show()
    }

    override fun onDetachedFromWindow() { animator?.cancel(); super.onDetachedFromWindow() }
}
