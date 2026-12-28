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
        button("Frasi e opzioni") { startActivity(Intent(this, SettingsActivity::class.java)) }
        val start = button("▶  AVVIO") { startActivity(Intent(this, MainActivity::class.java)) }
        button("Cerca aggiornamenti") { Updater.check(this, true) }
        button("Esci") { finishAffinity() }
        setContentView(box)
        start.requestFocus()
        if (savedInstanceState == null) Updater.check(this, false)
    }
}
