package com.example.nutriscan

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.Toast
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.io.File

class CameraActivity : AppCompatActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var imageCapture: ImageCapture
    private lateinit var loadingBar: ProgressBar

    private val CAMERA_PERMISSION = 101
    private val PICK_IMAGE = 200  // Gallery request code

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_camera)

        previewView = findViewById(R.id.previewView)
        loadingBar = findViewById(R.id.loadingBar)

        val captureBtn = findViewById<View>(R.id.captureButton)
        val galleryBtn = findViewById<ImageView>(R.id.galleryButton)

        if (hasCameraPermission()) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(android.Manifest.permission.CAMERA),
                CAMERA_PERMISSION
            )
        }

        // Capture button
        captureBtn.setOnClickListener {
            captureBtn.animate()
                .scaleX(0.85f)
                .scaleY(0.85f)
                .setDuration(80)
                .withEndAction {
                    captureBtn.animate().scaleX(1f).scaleY(1f).duration = 80
                    loadingBar.visibility = View.VISIBLE
                    captureImage()
                }
        }

        // Gallery button
        galleryBtn.setOnClickListener {
            openGallery()
        }
    }

    private fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this, android.Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build()
            preview.setSurfaceProvider(previewView.surfaceProvider)

            imageCapture = ImageCapture.Builder().build()

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this,
                    cameraSelector,
                    preview,
                    imageCapture
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }

        }, ContextCompat.getMainExecutor(this))
    }

    private fun captureImage() {
        val file = File(externalMediaDirs.first(), "captured.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(file).build()

        imageCapture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onError(exc: ImageCaptureException) {
                    loadingBar.visibility = View.GONE
                    exc.printStackTrace()
                }

                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                    if (bitmap != null) classifyAndOpenResult(bitmap)
                    else error("Failed to load image!")
                }
            }
        )
    }

    private fun openGallery() {
        val intent = Intent(Intent.ACTION_GET_CONTENT)
        intent.type = "image/*"
        startActivityForResult(Intent.createChooser(intent, "Select Image"), PICK_IMAGE)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == PICK_IMAGE && resultCode == Activity.RESULT_OK) {
            val imageUri: Uri? = data?.data

            if (imageUri != null) {
                loadingBar.visibility = View.VISIBLE

                val bitmap = BitmapFactory.decodeStream(contentResolver.openInputStream(imageUri))

                if (bitmap != null) classifyAndOpenResult(bitmap)
                else error("Failed to load gallery image")
            }
        }
    }

    private fun error(msg: String) {
        loadingBar.visibility = View.GONE
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    // ⭐ SAFE CLASSIFICATION WITH PARSING FIX + LOGGING
    private fun classifyAndOpenResult(bitmap: Bitmap) {
        val clf = Classifier(this)
        val fullResult = clf.classify(bitmap)

        // 🔍 DEBUG LOG — prints what the model actually returned
        Log.d("DEBUG_PREDICTION", "Raw model output: $fullResult")

        loadingBar.visibility = View.GONE

        // Remove "(Confidence: xx%)" if present
        val cleanLabel = fullResult.split("(")[0].trim()

        // Try to split "Apple_Organic" or "Cucumber_Organic"
        val parts = cleanLabel.split("_")

        val foodName: String
        val foodType: String

        if (parts.size >= 2) {
            foodName = parts[0]
            foodType = parts[1]
        } else {
            // fallback when labels missing or different format
            foodName = cleanLabel
            foodType = "Unknown"
        }

        val nutrition = getNutritionFor(foodName, foodType)
        val difference = getDifferenceSummary(foodName)

        val intent = Intent(this, ResultActivity::class.java)
        intent.putExtra("food", foodName)
        intent.putExtra("type", foodType)
        intent.putExtra("nutrition", nutrition)
        intent.putExtra("difference", difference)
        startActivity(intent)
    }

    // ⭐ PROPER NUTRITION per food (added cucumber & mushroom)
    private fun getNutritionFor(food: String, type: String): String {
        return when (food.lowercase()) {
            "apple" -> """
                Nutrition — Apple ($type)
                Calories: 52 vs 50
                Vitamin C: 6 mg vs 4.5 mg
                Fiber: 2.8 g vs 2.6 g
                Antioxidants: 150 mg vs 120 mg
                Sugar: 10.4 g vs 10.8 g
            """.trimIndent()

            "cucumber" -> """
                Nutrition — Cucumber ($type)
                Calories: 16 vs 15
                Water Content: 95% vs 93%
                Vitamin K: 16 µg vs 14 µg
                Fiber: 0.5 g vs 0.4 g
            """.trimIndent()

            "mushroom" -> """
                Nutrition — Mushroom ($type)
                Calories: 22 vs 20
                Protein: 3.1 g vs 2.8 g
                Vitamin B2: 0.4 mg vs 0.3 mg
                Antioxidants: High vs Moderate
            """.trimIndent()

            "banana" -> """
                Nutrition — Banana ($type)
                Calories: 89 vs 88
                Fiber: 2.6 g vs 2.4 g
                Vitamin C: 8.7 mg vs 7.5 mg
            """.trimIndent()

            "tomato" -> """
                Nutrition — Tomato ($type)
                Calories: 18 vs 16
                Vitamin C: 14 mg vs 12.5 mg
                Antioxidants: 200 mg vs 160 mg
            """.trimIndent()

            else -> "Nutrition data unavailable."
        }
    }

    private fun getDifferenceSummary(food: String): String {
        return when (food.lowercase()) {
            "apple" -> "Organic apples have higher antioxidants and vitamins."
            "cucumber" -> "Organic cucumbers have fewer pesticides and slightly higher micronutrients."
            "mushroom" -> "Organic mushrooms often have higher antioxidants and cleaner cultivation."
            "banana" -> "Organic bananas have slightly better micronutrients."
            "tomato" -> "Organic tomatoes contain higher lycopene and antioxidants."
            else -> "Organic foods often have fewer pesticides and slightly higher nutrients."
        }
    }
}
