package it.paolo.ruotadellafortunatv

import android.app.Activity
import android.os.Bundle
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
            (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
             View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        game = GameView(this)
        setContentView(game)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> { game.changePlayer(-1); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { game.changePlayer(1); return true }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { game.spin(); return true }
            KeyEvent.KEYCODE_BACK -> return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

private class GameView(context: Context) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val players = arrayOf("GIOCATORE 1", "GIOCATORE 2", "GIOCATORE 3")
    private val values = arrayOf("100", "200", "300", "500", "JOLLY", "1000", "150", "PERDI")
    private val colors = intArrayOf(
        Color.rgb(25, 92, 190), Color.rgb(194, 39, 54),
        Color.rgb(20, 139, 103), Color.rgb(226, 157, 30),
        Color.rgb(105, 61, 164), Color.rgb(19, 130, 170),
        Color.rgb(190, 75, 35), Color.rgb(57, 68, 96)
    )
    private var selected = 0
    private var rotation = 0f
    private var spinning = false
    private var message = "PREMI OK PER GIRARE LA RUOTA"
    private var lastResult = ""
    private var animator: ValueAnimator? = null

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
        drawInfo(canvas)
        canvas.restore()
    }

    private fun text(c: Canvas, value: String, x: Float, y: Float, size: Float,
                     color: Int = Color.WHITE, bold: Boolean = true) {
        p.color = color
        p.textSize = size
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        c.drawText(value, x, y, p)
    }

    private fun drawBackground(c: Canvas) {
        c.drawColor(Color.rgb(3, 10, 31))
        p.shader = LinearGradient(0f, 0f, 1920f, 1080f,
            Color.rgb(13, 43, 101), Color.rgb(2, 7, 23), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 1920f, 1080f, p)
        p.shader = null
        p.color = Color.argb(35, 255, 255, 255)
        for (i in 0..10) c.drawCircle((i*193 % 1920).toFloat(), (i*127 % 1080).toFloat(), 3f, p)
    }

    private fun drawHeader(c: Canvas) {
        text(c, "LA RUOTA DELLA FORTUNA", 960f, 88f, 58f, Color.WHITE)
        p.color = Color.rgb(255, 204, 48)
        c.drawRoundRect(690f, 111f, 1230f, 119f, 4f, 4f, p)
    }

    private fun drawBoard(c: Canvas) {
        val r = RectF(75f, 170f, 1330f, 770f)
        p.color = Color.rgb(8, 39, 100)
        c.drawRoundRect(r, 30f, 30f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 9f
        p.color = Color.rgb(255, 205, 55)
        c.drawRoundRect(r, 30f, 30f, p)
        p.style = Paint.Style.FILL
        text(c, "TABELLONE", 702f, 245f, 38f, Color.rgb(255, 215, 90))
        val rows = 2
        val cols = 12
        val tileW = 83f
        val tileH = 112f
        val gap = 9f
        val totalW = cols * tileW + (cols-1)*gap
        val startX = 702f-totalW/2f
        val startY = 330f
        for (row in 0 until rows) for (col in 0 until cols) {
            val x = startX + col*(tileW+gap)
            val y = startY + row*(tileH+gap)
            p.color = Color.rgb(235, 244, 255)
            c.drawRoundRect(x, y, x+tileW, y+tileH, 8f, 8f, p)
            p.color = Color.rgb(18, 54, 112)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2f
            c.drawRoundRect(x, y, x+tileW, y+tileH, 8f, 8f, p)
            p.style = Paint.Style.FILL
        }
        text(c, "IL TABELLONE DELLA PARTITA", 702f, 635f, 27f, Color.WHITE, false)
        text(c, "LE LETTERE SARANNO INSERITE NELLA PROSSIMA VERSIONE",
            702f, 690f, 20f, Color.rgb(180, 204, 240), false)
    }

    private fun drawWheel(c: Canvas) {
        val cx = 1600f
        val cy = 465f
        val radius = 235f
        c.save()
        c.rotate(rotation, cx, cy)
        for (i in values.indices) {
            val start = -90f + i*45f
            p.color = colors[i]
            c.drawArc(cx-radius, cy-radius, cx+radius, cy+radius, start, 45f, true, p)
            p.color = Color.WHITE
            p.style = Paint.Style.STROKE
            p.strokeWidth = 4f
            c.drawArc(cx-radius, cy-radius, cx+radius, cy+radius, start, 45f, true, p)
            p.style = Paint.Style.FILL
            val a = Math.toRadians(start + 22.5)
            val tx = cx + cos(a).toFloat()*150f
            val ty = cy + sin(a).toFloat()*150f
            text(c, values[i], tx, ty+10f, 27f, Color.WHITE)
        }
        p.color = Color.rgb(255, 205, 55)
        c.drawCircle(cx, cy, 55f, p)
        p.color = Color.rgb(8, 24, 58)
        c.drawCircle(cx, cy, 37f, p)
        text(c, "★", cx, cy+14f, 38f, Color.WHITE)
        c.restore()

        p.color = Color.rgb(255, 220, 85)
        val pointer = Path().apply {
            moveTo(cx-28f, cy-radius-18f)
            lineTo(cx+28f, cy-radius-18f)
            lineTo(cx, cy-radius+38f)
            close()
        }
        c.drawPath(pointer, p)
        text(c, "RUOTA", cx, 755f, 30f, Color.rgb(255, 215, 90))
    }

    private fun drawPlayers(c: Canvas) {
        val y = 825f
        val w = 385f
        for (i in players.indices) {
            val x = 95f + i*410f
            p.color = if (i == selected) Color.rgb(255, 194, 42) else Color.rgb(12, 39, 88)
            c.drawRoundRect(x, y, x+w, y+112f, 20f, 20f, p)
            p.color = if (i == selected) Color.rgb(8, 24, 58) else Color.rgb(255,255,255)
            p.textSize = 34f
            p.textAlign = Paint.Align.CENTER
            p.typeface = Typeface.create("sans-serif", Typeface.BOLD)
            c.drawText(players[i], x+w/2f, y+68f, p)
        }
    }

    private fun drawInfo(c: Canvas) {
        text(c, message, 1500f, 825f, 24f, Color.WHITE, false)
        text(c, "◀  ▶  CAMBIA GIOCATORE     OK  GIRA", 1500f, 890f, 22f,
            Color.rgb(255, 215, 90), false)
        if (lastResult.isNotEmpty()) text(c, lastResult, 1500f, 950f, 25f, Color.WHITE)
    }

    fun changePlayer(direction: Int) {
        if (spinning) return
        selected = (selected + direction + players.size) % players.size
        message = "TURNO DI ${players[selected]}"
        invalidate()
    }

    fun spin() {
        if (spinning) return
        spinning = true
        message = "LA RUOTA STA GIRANDO..."
        val start = rotation
        val extra = 360f * (5 + (1..4).random()) + (0..359).random()
        animator?.cancel()
        animator = ValueAnimator.ofFloat(start, start + extra).apply {
            duration = 4800L
            interpolator = DecelerateInterpolator(2.2f)
            addUpdateListener {
                rotation = it.animatedValue as Float
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    rotation %= 360f
                    val normalized = ((360f - rotation % 360f + 22.5f) % 360f)
                    val index = (normalized / 45f).toInt().coerceIn(0, 7)
                    val value = values[index]
                    lastResult = "${players[selected]}: $value"
                    message = "RISULTATO DELLA RUOTA"
                    spinning = false
                    invalidate()
                }
            })
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
