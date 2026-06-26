package com.example.tunafinal2

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

class TunaClassifier(context: Context) {
    private var interpreter: Interpreter

    // Your 4 categories are perfectly set up here
    private val labels = listOf("Skin Discoloration","Healthy", "Eye Deterioration" )

    // Update this to match your model's expected input shape (e.g., 224 or 300)
    private val IMAGE_SIZE = 224

    init {
        val modelFile = loadModelFile(context, "tuna_model.tflite")
        interpreter = Interpreter(modelFile)
    }

    private fun loadModelFile(context: Context, modelName: String): ByteBuffer {
        val fileDescriptor = context.assets.openFd(modelName)
        val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, fileDescriptor.startOffset, fileDescriptor.declaredLength)
    }

    fun predict(bitmap: Bitmap): String {
        return try {
            val resizedBitmap = Bitmap.createScaledBitmap(bitmap, IMAGE_SIZE, IMAGE_SIZE, true)
            val input = convertBitmapToByteBuffer(resizedBitmap)

            // BUG FIX: We ask the model exactly how many outputs it has (e.g., 3 or 4)
            val outputTensor = interpreter.getOutputTensor(0)
            val modelOutputSize = outputTensor.shape()[1]

            // We dynamically size the array to match the model, preventing the crash!
            val output = Array(1) { FloatArray(modelOutputSize) }

            interpreter.run(input, output)

            val maxIndex = output[0].indices.maxByOrNull { output[0][it] } ?: -1

            // Safety check: Make sure the model's output matches your labels list
            if (maxIndex != -1 && maxIndex < labels.size) {
                labels[maxIndex]
            } else {
                "Wrong Model File! Model has $modelOutputSize categories, but code expects ${labels.size}."
            }

        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }

    private fun convertBitmapToByteBuffer(bitmap: Bitmap): ByteBuffer {
        val byteBuffer = ByteBuffer.allocateDirect(4 * IMAGE_SIZE * IMAGE_SIZE * 3)
        byteBuffer.order(ByteOrder.nativeOrder())
        val intValues = IntArray(IMAGE_SIZE * IMAGE_SIZE)
        bitmap.getPixels(intValues, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)

        var pixel = 0
        for (i in 0 until IMAGE_SIZE) {
            for (j in 0 until IMAGE_SIZE) {
                val valInt = intValues[pixel++]
                // Normalize pixels (0.0 to 1.0)
                byteBuffer.putFloat(((valInt shr 16) and 0xFF) / 255.0f)
                byteBuffer.putFloat(((valInt shr 8) and 0xFF) / 255.0f)
                byteBuffer.putFloat((valInt and 0xFF) / 255.0f)
            }
        }
        return byteBuffer
    }
}