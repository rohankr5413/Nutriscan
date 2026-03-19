package com.example.nutriscan

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class ResultActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_result)

        // ✅ Read the correct keys sent from CameraActivity
        val food = intent.getStringExtra("food") ?: "Unknown"
        val type = intent.getStringExtra("type") ?: "Unknown"
        val nutrition = intent.getStringExtra("nutrition") ?: "Nutrition data unavailable."
        val difference = intent.getStringExtra("difference") ?: "No difference info."

        // Show result in UI
        findViewById<TextView>(R.id.predictionText).text = "Prediction: $food ($type)"
        findViewById<TextView>(R.id.nutritionText).text = nutrition
        findViewById<TextView>(R.id.differenceText).text = difference

        // ⭐ Scan Again Button
        val scanAgainBtn = findViewById<Button>(R.id.scanAgainBtn)
        scanAgainBtn.setOnClickListener {
            val intent = Intent(this, CameraActivity::class.java)
            startActivity(intent)
            finish()
        }
    }
}
