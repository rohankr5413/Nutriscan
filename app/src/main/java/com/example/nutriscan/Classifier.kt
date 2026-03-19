package com.example.nutriscan

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

class Classifier(private val context: Context) {

    private val modelName = "organic_classifier_combined.tflite"
    private var interpreter: Interpreter
    private var labels: List<String> = emptyList()

    init {
        interpreter = Interpreter(loadModelFile())
        labels = loadLabelsIfExists()
    }

    private fun loadLabelsIfExists(): List<String> {
        return try {
            val stream = context.assets.open("labels.txt")
            stream.bufferedReader().useLines { it.toList() }
        } catch (e: Exception) {
            Log.w("Classifier", "labels.txt not found in assets; falling back to numeric labels")
            emptyList()
        }
    }

    private fun loadModelFile(): MappedByteBuffer {
        val fileDescriptor = context.assets.openFd(modelName)
        val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        val startOffset = fileDescriptor.startOffset
        val declaredLength = fileDescriptor.declaredLength
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
    }

    private fun preprocess(bitmap: Bitmap, inputSize: Int = 224): ByteBuffer {
        val scaled = Bitmap.createScaledBitmap(bitmap, inputSize, inputSize, true)
        val buffer = ByteBuffer.allocateDirect(4 * inputSize * inputSize * 3)
        buffer.order(ByteOrder.nativeOrder())

        val pixels = IntArray(inputSize * inputSize)
        scaled.getPixels(pixels, 0, inputSize, 0, 0, inputSize, inputSize)

        for (pixel in pixels) {
            val r = (pixel shr 16 and 0xFF)
            val g = (pixel shr 8 and 0xFF)
            val b = (pixel and 0xFF)
            buffer.putFloat(r / 255f)
            buffer.putFloat(g / 255f)
            buffer.putFloat(b / 255f)
        }
        buffer.rewind()
        return buffer
    }

    /**
     * Returns a result string:
     * - If labels.txt exists -> returns label (e.g. "Apple_Organic") with confidence
     * - If labels.txt missing -> returns "class:INDEX (confidence:0.XX)"
     */
    fun classify(bitmap: Bitmap): String {
        // Try to infer input size from model's first input tensor if available (best-effort).
        val inputTensor = interpreter.getInputTensor(0)
        val inputShape = inputTensor.shape() // e.g. [1,224,224,3]
        val inputSize = if (inputShape.size >= 3) inputShape[1] else 224

        val inputBuffer = preprocess(bitmap, inputSize)

        // Determine output size dynamically from model
        val outputTensor = interpreter.getOutputTensor(0)
        val outShape = outputTensor.shape() // e.g. [1,6]
        val numClasses = if (outShape.size >= 2) outShape[1] else 1

        // Prepare output container of the right shape
        val output = Array(1) { FloatArray(numClasses) }

        // Run inference
        interpreter.run(inputBuffer, output)

        val probs = output[0]
        // find max index
        var maxIdx = 0
        var maxVal = probs[0]
        for (i in probs.indices) {
            if (probs[i] > maxVal) {
                maxVal = probs[i]
                maxIdx = i
            }
        }

        val confidencePercent = String.format("%.2f", maxVal * 100)

        return if (labels.isNotEmpty() && maxIdx < labels.size) {
            "${labels[maxIdx]} (Confidence: $confidencePercent%)"
        } else {
            // Fallback: return numeric index if labels missing
            "Class_$maxIdx (Confidence: $confidencePercent%)"
        }
    }
}
