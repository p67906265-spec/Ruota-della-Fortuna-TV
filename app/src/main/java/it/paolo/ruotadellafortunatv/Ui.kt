package it.paolo.ruotadellafortunatv

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.widget.Button

/** Colori comuni a tutti i pannelli */
object Ui {
    val BG = Color.rgb(8, 32, 110)

    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

    fun style(b: Button) {
        fun box(fill: Int, border: Int) = GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(b.context, 10).toFloat()
            setStroke(dp(b.context, 3), border)
        }
        b.textSize = 18f
        b.isAllCaps = false
        b.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), box(Color.rgb(0, 150, 230), Color.YELLOW))
            addState(intArrayOf(), box(Color.rgb(20, 60, 150), Color.rgb(70, 120, 210)))
        }
        b.setTextColor(ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()),
            intArrayOf(Color.YELLOW, Color.WHITE)
        ))
    }
}
