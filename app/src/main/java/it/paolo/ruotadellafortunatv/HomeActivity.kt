package it.paolo.ruotadellafortunatv

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Menu iniziale */
class HomeActivity : Activity() {
    private lateinit var store: Store
    private lateinit var manches: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Ui.BG)
        }
        box.addView(TextView(this).apply {
            text = "★  LA RUOTA DELLA FORTUNA  ★\nNUOVO GIOCO"
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(255, 211, 76))
            setPadding(0, 0, 0, Ui.dp(context, 20))
        })
        fun button(label: String, action: () -> Unit) = Button(this).apply {
            text = label
            Ui.style(this)
            setOnClickListener { action() }
            box.addView(this, LinearLayout.LayoutParams(Ui.dp(context, 380), -2).apply { bottomMargin = Ui.dp(context, 10) })
        }
        button("Imposta nomi") {
            startActivity(Intent(this, SettingsActivity::class.java).putExtra("names", true))
        }
        manches = button("") {
            store.manches = store.manches % 10 + 1
            update()
        }
        button("Frasi e opzioni") { startActivity(Intent(this, SettingsActivity::class.java)) }
        val start = button("▶  AVVIO") { startActivity(Intent(this, MainActivity::class.java)) }
        button("Esci") { finishAffinity() }
        setContentView(box)
        update()
        start.requestFocus()
    }

    private fun update() {
        manches.text = "Imposta manche:  ${store.manches}"
    }
}
