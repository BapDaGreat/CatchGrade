package com.example.tunafinal2
import android.Manifest
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

// A simple data structure to hold our history items
data class HistoryItem(val bitmap: Bitmap, val prediction: String)

class MainActivity : AppCompatActivity() {

    private lateinit var tunaClassifier: TunaClassifier
    private lateinit var ivMainImage: ImageView
    private lateinit var tvPrediction: TextView
    private lateinit var viewFinder: PreviewView
    private lateinit var btnResetCamera: Button
    private lateinit var btnCapture: Button

    private var imageCapture: ImageCapture? = null
    private lateinit var cameraExecutor: ExecutorService

    private val historyList = mutableListOf<HistoryItem>()
    private lateinit var historyAdapter: HistoryAdapter

    // Permission launcher: Asks the user to use the camera
    private val requestPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        if (isGranted) {
            startCamera()
        } else {
            Toast.makeText(this, "Camera permission is required to scan.", Toast.LENGTH_SHORT).show()
        }
    }

    // Gallery launcher: Safe image decoding to prevent Hardware Bitmap crashes
    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            try {
                val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = ImageDecoder.createSource(this.contentResolver, it)
                    ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        decoder.isMutableRequired = true
                    }
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(this.contentResolver, it)
                }
                val safeBitmap = bitmap.copy(Bitmap.Config.ARGB_8888, true)
                processAndDisplayImage(safeBitmap)
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(this, "Error loading image", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tunaClassifier = TunaClassifier(this)
        cameraExecutor = Executors.newSingleThreadExecutor()

        // Bind UI elements
        ivMainImage = findViewById(R.id.ivMainImage)
        tvPrediction = findViewById(R.id.tvPrediction)
        viewFinder = findViewById(R.id.viewFinder)
        btnCapture = findViewById(R.id.btnCapture)
        btnResetCamera = findViewById(R.id.btnResetCamera)
        val btnUpload = findViewById<Button>(R.id.btnUpload)
        val rvRecent = findViewById<RecyclerView>(R.id.rvRecent)

        // Setup Buttons
        btnCapture.setOnClickListener { takePhoto() }
        btnUpload.setOnClickListener { pickImageLauncher.launch("image/*") }
        btnResetCamera.setOnClickListener { resetToCamera() }

        // Setup History Gallery
        historyAdapter = HistoryAdapter(historyList) { selectedItem ->
            showImageMode(selectedItem.bitmap, selectedItem.prediction)
        }
        rvRecent.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        rvRecent.adapter = historyAdapter

        // Request permission and start camera on launch
        requestPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    private fun startCamera() {
        // Ensure the live feed is visible
        viewFinder.visibility = View.VISIBLE
        ivMainImage.visibility = View.GONE

        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()

            // Setup the live preview
            val preview = Preview.Builder()
                .build()
                .also {
                    it.setSurfaceProvider(viewFinder.surfaceProvider)
                }

            // Setup the image capture module
            imageCapture = ImageCapture.Builder().build()

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageCapture)
            } catch (exc: Exception) {
                Toast.makeText(this, "Failed to start camera.", Toast.LENGTH_SHORT).show()
            }

        }, ContextCompat.getMainExecutor(this))
    }

    private fun takePhoto() {
        val imageCapture = imageCapture ?: return

        // Take the picture in memory (don't save to phone storage yet)
        imageCapture.takePicture(
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    // Convert the raw camera data to a Bitmap
                    val bitmap = image.toBitmap()

                    // The camera often captures sideways; this rotates it correctly
                    val matrix = Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }
                    val rotatedBitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)

                    processAndDisplayImage(rotatedBitmap)
                    image.close()
                }

                override fun onError(exception: ImageCaptureException) {
                    Toast.makeText(baseContext, "Photo capture failed", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    private fun processAndDisplayImage(bitmap: Bitmap) {
        val predictionText = tunaClassifier.predict(bitmap)
        showImageMode(bitmap, predictionText)

        // Add to history
        historyList.add(0, HistoryItem(bitmap, predictionText))
        historyAdapter.notifyItemInserted(0)
        findViewById<RecyclerView>(R.id.rvRecent).scrollToPosition(0)
    }

    // A helper function to swap from Live Scanner to Frozen Image view
    private fun showImageMode(bitmap: Bitmap, predictionText: String) {
        ivMainImage.setImageBitmap(bitmap)
        ivMainImage.visibility = View.VISIBLE
        viewFinder.visibility = View.GONE

        tvPrediction.text = predictionText

        // Swap the main buttons for the "Back to Camera" button
        btnResetCamera.visibility = View.VISIBLE
        btnCapture.visibility = View.GONE
        findViewById<Button>(R.id.btnUpload).visibility = View.GONE
    }

    // A helper function to swap back to the Live Scanner
    private fun resetToCamera() {
        ivMainImage.visibility = View.GONE
        viewFinder.visibility = View.VISIBLE

        tvPrediction.text = "Awaiting Image..."

        btnResetCamera.visibility = View.GONE
        btnCapture.visibility = View.VISIBLE
        findViewById<Button>(R.id.btnUpload).visibility = View.VISIBLE
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}