package com.quackback.example
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import com.quackback.sdk.OpenView
import com.quackback.sdk.Quackback

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 48, 48, 48) }
        layout.addView(Button(this).apply { text = "Open Feedback"; setOnClickListener { Quackback.open() } })
        layout.addView(Button(this).apply { text = "Suggest a feature"; setOnClickListener { Quackback.open(view = OpenView.NEW_POST, board = "feature-requests") } })
        layout.addView(Button(this).apply { text = "Show Launcher"; setOnClickListener { Quackback.showLauncher() } })
        setContentView(layout)
    }
}
