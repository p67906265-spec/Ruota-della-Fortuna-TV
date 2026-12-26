package it.paolo.ruotadellafortunatv

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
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
            KeyEvent.KEYCODE_DPAD_LEFT -> { game.changePlayer(-1); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { game.changePlayer(1); return true }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { game.spin(); return true }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS -> { openSettings(); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { game.revealLetterDialog(); return true }
            KeyEvent.KEYCODE_N, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { game.nextPhrase(); return true }
            KeyEvent.KEYCODE_BACK -> {
                AlertDialog.Builder(this).setTitle("Cosa vuoi fare?")
                    .setItems(arrayOf("Continua", "Prossima frase", "Scopri tutta la frase", "Impostazioni", "Esci")) { _, i ->
                        when (i) {
                            1 -> game.nextPhrase()
                            2 -> game.revealAll()
                            3 -> openSettings()
                            4 -> finish()
                        }
                    }.show()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}

private class GameView(context: Context) : View(context) {
    private val store = Store(context)
    private var players = listOf("GIOCATORE 1")
    private var phraseList = listOf<String>()
    private var phraseIndex = 0
    private var phrase = ""
    private val revealed = mutableSetOf<Char>()
    private var lastTick = 0
    private var flap = 0f
    private var tone: ToneGenerator? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wedges = arrayOf(
        "100", "500", "200", "PERDI", "300", "700", "150", "JOLLY", "400", "1000", "250", "600",
        "100", "800", "200", "PASSA", "300", "2000", "150", "500", "400", "PERDI", "350", "900"
    )
    private val palette = intArrayOf(
        Color.rgb(225,45,75), Color.rgb(245,140,30), Color.rgb(240,190,20),
        Color.rgb(35,165,90), Color.rgb(20,150,200), Color.rgb(125,70,200)
    )
    private val step = 360f / 24
    private var selected = 0
    private var rotation = 0f
    private var spinning = false
    private var message = "PREMI OK PER GIRARE"
    private var lastResult = ""
    private var animator: ValueAnimator? = null

    fun reload() {
        players = (0 until store.players).map { store.name(it) }
        if (selected >= players.size) selected = 0
        val fresh = store.phrases
        if (fresh != phraseList) {
            phraseList = fresh
            phraseIndex = 0
            startPhrase()
        }
        invalidate()
    }

    fun revealAll() {
        phrase.forEach { revealed.add(base(it)) }
        invalidate()
    }

    private fun startPhrase() {
        phrase = phraseList[phraseIndex % phraseList.size]
        revealed.clear()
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
        txt(c, "LA RUOTA DELLA FORTUNA", 650f, 82f, 54f, Color.WHITE)
        txt(c, "⚙", 1815f, 78f, 54f, Color.rgb(255,211,76))
        p.color = Color.rgb(255,205,58); c.drawRoundRect(400f,105f,900f,114f,5f,5f,p)
    }

    private fun drawBoard(c: Canvas) {
        val board = RectF(40f,145f,1260f,790f)
        p.color = Color.rgb(7,28,69); c.drawRoundRect(board,28f,28f,p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 6f; p.color = Color.rgb(255,199,54)
        c.drawRoundRect(board,28f,28f,p); p.style = Paint.Style.FILL
        txt(c,"TABELLONE",650f,205f,31f,Color.rgb(255,216,105))
        val lines = wrap(phrase).take(4)
        val cellW = 56f; val cellH = 92f; val gap = 7f
        val rowY = floatArrayOf(250f, 365f, 480f, 595f)
        for (row in 0 until 4) {
            val line = lines.getOrNull(row).orEmpty()
            val total = line.length * (cellW + gap) - gap
            var x = 650f - total/2f
            for (ch in line) {
                if (ch == ' ') {
                    x += cellW * 0.48f
                    continue
                }
                val isLetter = ch.isLetter()
                val shown = !isLetter || revealed.contains(base(ch))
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
        txt(c,"FRASE ${phraseIndex+1} DI ${phraseList.size}",650f,748f,20f,Color.rgb(145,181,228),false)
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
            val color = when (v) {
                "PERDI" -> Color.rgb(20,20,26)
                "PASSA" -> Color.rgb(225,230,240)
                "JOLLY" -> Color.rgb(230,60,170)
                else -> palette[i % palette.size]
            }
            p.shader = RadialGradient(cx, cy, r, intArrayOf(darken(color), color), floatArrayOf(0.15f, 0.85f), Shader.TileMode.CLAMP)
            c.drawArc(box, start, step, true, p); p.shader = null
            p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.color = Color.argb(200,255,245,200)
            c.drawArc(box, start, step, true, p); p.style = Paint.Style.FILL
            // scritta lungo il raggio
            c.save(); c.rotate(start + step / 2, cx, cy)
            txt(c, v, cx + r * 0.68f, cy + 11f, if (v.length > 4) 27f else 32f,
                if (v == "PASSA") Color.rgb(20,30,60) else Color.WHITE)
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
        // freccia che scatta sui pioli
        val top = cy - r - 44
        c.save(); c.rotate(-flap, cx, top)
        val pointer = Path().apply { moveTo(cx - 28, top); lineTo(cx + 28, top); lineTo(cx, top + 82); close() }
        p.color = Color.rgb(235,40,60); c.drawPath(pointer, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 4f; p.color = Color.WHITE
        c.drawPath(pointer, p); p.style = Paint.Style.FILL
        p.color = Color.WHITE; c.drawCircle(cx, top + 12, 8f, p)
        c.restore()
    }

    private fun darken(color: Int): Int = Color.rgb((Color.red(color)*0.58).toInt(),(Color.green(color)*0.58).toInt(),(Color.blue(color)*0.58).toInt())

    private fun drawPlayers(c: Canvas) {
        for (i in players.indices) {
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
        txt(c,message,1590f,775f,24f,Color.WHITE,false)
        txt(c,"OK GIRA   GIÙ LETTERA   SU IMPOSTAZIONI",1590f,845f,18f,Color.rgb(255,218,101),false)
        txt(c,lastResult,1590f,905f,25f,Color.WHITE)
        txt(c,"INDIETRO  MENU PARTITA",1590f,965f,18f,Color.rgb(155,190,235),false)
    }

    fun changePlayer(direction: Int) {
        if(spinning) return
        selected=(selected+direction+players.size)%players.size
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
            duration=store.spinSeconds * 1000L; interpolator=DecelerateInterpolator(2.2f)
            addUpdateListener {
                rotation = it.animatedValue as Float
                val tick = (rotation / step).toInt()
                if (tick != lastTick) {
                    lastTick = tick
                    flap = 22f
                    if (store.sound) tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 20)
                } else flap *= 0.8f
                invalidate()
            }
            addListener(object: android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    rotation%=360f
                    val normalized=(360f-rotation)%360f
                    val index=(normalized/step).toInt().coerceIn(0,23)
                    flap=0f
                    val value=wedges[index]
                    lastResult="${players[selected]}  •  $value"
                    message=if(value=="PERDI" || value=="PASSA") "TURNO PERSO" else "RISULTATO DELLA RUOTA"
                    spinning=false; invalidate()
                }
            })
            start()
        }
    }

    fun revealLetterDialog() {
        if(spinning) return
        val letters=("ABCDEFGHIJKLMNOPQRSTUVWXYZ").toCharArray()
        val builder=AlertDialog.Builder(context).setTitle("SCEGLI UNA LETTERA")
        builder.setItems(letters.map { it.toString() }.toTypedArray()) { _, which ->
            val letter=letters[which]
            val count=phrase.count { base(it)==letter }
            if(count>0) {
                revealed.add(letter)
                message="BRAVO! $count LETTERE $letter"
            } else message="LA LETTERA $letter NON C'È"
            lastResult="LETTERA: $letter"
            invalidate()
        }
        builder.setNegativeButton("ANNULLA",null).show()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 40) }.getOrNull()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel(); tone?.release(); tone = null
        super.onDetachedFromWindow()
    }
}
