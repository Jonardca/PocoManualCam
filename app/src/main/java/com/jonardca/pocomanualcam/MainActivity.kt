package com.jonardca.pocomanualcam

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.*
import android.hardware.camera2.params.MeteringRectangle
import android.media.ExifInterface
import android.media.Image
import android.media.ImageReader
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.provider.MediaStore
import android.util.Range
import android.util.Size
import android.view.MotionEvent
import android.view.OrientationEventListener
import android.view.ScaleGestureDetector
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var textureView: TextureView
    private lateinit var aspectOverlay: AspectRatioOverlayView
    private lateinit var isoSeekBar: SeekBar
    private lateinit var shutterSeekBar: SeekBar
    private lateinit var focusSeekBar: SeekBar
    private lateinit var wbSeekBar: SeekBar
    private lateinit var evSeekBar: SeekBar
    private lateinit var zoomSeekBar: SeekBar

    private lateinit var isoLabel: TextView
    private lateinit var shutterLabel: TextView
    private lateinit var focusLabel: TextView
    private lateinit var wbLabel: TextView
    private lateinit var evLabel: TextView
    private lateinit var zoomLabel: TextView

    private lateinit var captureButton: Button
    private lateinit var galleryButton: Button
    private lateinit var ratioButton: Button
    private lateinit var btnRatioGuide: Button
    private lateinit var btnFaceDetect: Button
    private lateinit var btnMotionTrack: Button
    private lateinit var btnAutoShutter: Button
    private lateinit var btnIsp: Button
    private lateinit var btnRaw: Button
    private lateinit var recordButton: Button
    private lateinit var btnOis: Button
    private lateinit var btnEis: Button
    private lateinit var btnSwitchCam: Button
    private lateinit var btnTimer: Button
    private lateinit var btnBurst: Button
    private lateinit var seekBarsContainer: LinearLayout
    private lateinit var toggleControls: TextView
    private lateinit var crossVertical: View
    private lateinit var crossHorizontal: View
    private var countdownText: TextView? = null

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var backgroundHandler: Handler? = null
    private var backgroundThread: HandlerThread? = null
    private var imageReader: ImageReader? = null
    private var motionImageReader: ImageReader? = null
    private var rawImageReader: ImageReader? = null

    private var isoRange: Range<Int>? = null
    private var exposureRange: Range<Long>? = null
    private var focusRange: Range<Float>? = null
    private var aeCompRange: Range<Int>? = null
    private var sensorRect: Rect? = null
    private var sensorOrientation = 90
    private var currentCropRegion: Rect? = null
    private var jpegSize: Size = Size(4000, 3000)
    private var rawSize: Size? = null
    private var cameraCharacteristics: CameraCharacteristics? = null

    private var currentIso = 100
    private var currentExposure = 30_000_000L
    private var currentFocus = 0f
    private var currentWbMode = CaptureRequest.CONTROL_AWB_MODE_AUTO
    private var currentEv = 0
    private var currentZoom = 1.0f
    private var maxZoomRatio = 1f
    private val pocoStockZoomMark = 10f
    private var controlsVisible = true
    private var isFourFive = false
    private var isFourFiveGuide = false
    private var isFaceDetectEnabled = false
    private var isMotionTrackEnabled = false
    private var isAutoShutterEnabled = false
    private var isIspOn = true
    private var isRawOn = false
    private var supportsRaw = false

    private var mediaRecorder: MediaRecorder? = null
    private var isRecording = false
    private var supportsOis = false
    private var supportsEis = false
    private var isOisOn = false
    private var isEisOn = false
    private var videoSize: Size = Size(1920, 1080)
    private var videoOutputFile: File? = null

    private var currentCameraId: String = "0"
    private var isFrontCamera = false

    private var isIsoAuto = true
    private var isShutterAuto = true
    private var isFocusAuto = true

    private var currentJpegOrientation = 90
    private var orientationEventListener: OrientationEventListener? = null
    private var motionDetector: MotionFocusDetector? = null

    private var lastMotionAfRegion: MeteringRectangle? = null
    private var pendingAfTrigger = false
    private var lastTrapShotTime = 0L
    private val trapCooldownMs = 1500L

    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null

    private var lastStillCaptureResult: TotalCaptureResult? = null
    private var waitingForStillResult = false

    private val mirrorHandler = Handler(Looper.getMainLooper())
    private var pendingMirrorRunnable: Runnable? = null

    private var timerSeconds = 0
    private var burstEnabled = false
    private val burstTotalShots = 30
    private var burstRemaining = 0
    private var isTimerRunning = false

    private lateinit var scaleDetector: ScaleGestureDetector
    private var isPinching = false

    private val shutterSpeeds = arrayOf(
        -1L,
        250_000L, 312_500L, 400_000L, 500_000L, 625_000L, 800_000L, 1_000_000L,
        1_250_000L, 1_562_500L, 2_000_000L, 2_500_000L, 3_125_000L, 4_000_000L,
        5_000_000L, 6_250_000L, 8_000_000L, 10_000_000L, 12_500_000L, 16_666_667L,
        20_000_000L, 25_000_000L, 33_333_333L, 40_000_000L, 50_000_000L, 66_666_667L,
        76_923_077L, 100_000_000L, 125_000_000L, 166_666_667L, 200_000_000L, 250_000_000L,
        300_000_000L, 400_000_000L, 500_000_000L, 600_000_000L, 800_000_000L, 900_000_000L,
        1_000_000_000L, 1_300_000_000L, 1_600_000_000L, 1_800_000_000L, 2_000_000_000L,
        2_300_000_000L, 2_500_000_000L, 2_800_000_000L, 3_000_000_000L, 3_200_000_000L,
        3_600_000_000L, 3_800_000_000L, 4_000_000_000L, 5_000_000_000L, 6_000_000_000L,
        8_000_000_000L, 10_000_000_000L, 13_000_000_000L, 15_000_000_000L, 20_000_000_000L,
        25_000_000_000L, 30_000_000_000L
    )

    private val shutterLabels = arrayOf(
        "Auto",
        "1/4000", "1/3200", "1/2500", "1/2000", "1/1600", "1/1250", "1/1000",
        "1/800", "1/640", "1/500", "1/400", "1/320", "1/250", "1/200", "1/160",
        "1/125", "1/100", "1/80", "1/60", "1/50", "1/40", "1/30", "1/25", "1/20",
        "1/15", "1/13", "1/10", "1/8", "1/6", "1/5", "1/4",
        "0.3s", "0.4s", "0.5s", "0.6s", "0.8s", "0.9s", "1s",
        "1.3s", "1.6s", "1.8s", "2s", "2.3s", "2.5s", "2.8s", "3s",
        "3.2s", "3.6s", "3.8s", "4s", "5s", "6s", "8s", "10s",
        "13s", "15s", "20s", "25s", "30s"
    )

    private val kelvinValues = intArrayOf(
        0, 2000, 2200, 2400, 2600, 2800, 3000, 3200, 3400, 3600, 3800,
        4000, 4200, 4400, 4600, 4800, 5000, 5200, 5400, 5600, 5800,
        6000, 6200, 6400, 6600, 6800, 7000, 7200, 7400, 7600, 7800, 8000
    )

    private val cameraManager by lazy { getSystemService(CAMERA_SERVICE) as CameraManager }

    private val captureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            if (waitingForStillResult) {
                lastStillCaptureResult = result
                waitingForStillResult = false
            }

            if (isFaceDetectEnabled && !isRecording) {
                val faces = result.get(CaptureResult.STATISTICS_FACES)
                val activeArray = sensorRect
                val viewW = textureView.width
                val viewH = textureView.height
                if (faces != null && activeArray != null && viewW > 0 && viewH > 0) {
                    val boxes = mutableListOf<RectF>()
                    for (face in faces) {
                        mapSensorRectToView(
                            face.bounds, activeArray, viewW, viewH, sensorOrientation
                        )?.let { boxes.add(it) }
                    }
                    runOnUiThread { aspectOverlay.updateFaceBoxes(boxes) }
                }
            }

            if (!isRecording && isAutoShutterEnabled && isMotionTrackEnabled && lastMotionAfRegion != null) {
                val afState = result.get(CaptureResult.CONTROL_AF_STATE)
                val focused = afState == CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED ||
                        afState == CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED
                if (focused) {
                    val now = System.currentTimeMillis()
                    if (now - lastTrapShotTime > trapCooldownMs) {
                        lastTrapShotTime = now
                        backgroundHandler?.post { takePhoto() }
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        textureView = findViewById(R.id.textureView)
        aspectOverlay = findViewById(R.id.aspectOverlay)
        isoSeekBar = findViewById(R.id.isoSeekBar)
        shutterSeekBar = findViewById(R.id.shutterSeekBar)
        focusSeekBar = findViewById(R.id.focusSeekBar)
        wbSeekBar = findViewById(R.id.wbSeekBar)
        evSeekBar = findViewById(R.id.evSeekBar)
        zoomSeekBar = findViewById(R.id.zoomSeekBar)

        isoLabel = findViewById(R.id.isoLabel)
        shutterLabel = findViewById(R.id.shutterLabel)
        focusLabel = findViewById(R.id.focusLabel)
        wbLabel = findViewById(R.id.wbLabel)
        evLabel = findViewById(R.id.evLabel)
        zoomLabel = findViewById(R.id.zoomLabel)

        captureButton = findViewById(R.id.captureButton)
        galleryButton = findViewById(R.id.galleryButton)
        ratioButton = findViewById(R.id.ratioButton)
        btnRatioGuide = findViewById(R.id.btnRatioGuide)
        btnFaceDetect = findViewById(R.id.btnFaceDetect)
        btnMotionTrack = findViewById(R.id.btnMotionTrack)
        btnAutoShutter = findViewById(R.id.btnAutoShutter)
        btnIsp = findViewById(R.id.btnIsp)
        btnRaw = findViewById(R.id.btnRaw)
        recordButton = findViewById(R.id.recordButton)
        btnOis = findViewById(R.id.btnOis)
        btnEis = findViewById(R.id.btnEis)
        btnSwitchCam = findViewById(R.id.btnSwitchCam)
        btnTimer = findViewById(R.id.btnTimer)
        btnBurst = findViewById(R.id.btnBurst)
        countdownText = findViewById(R.id.countdownText)
        seekBarsContainer = findViewById(R.id.seekBarsContainer)
        toggleControls = findViewById(R.id.toggleControls)
        crossVertical = findViewById(R.id.crossVertical)
        crossHorizontal = findViewById(R.id.crossHorizontal)

        shutterSeekBar.max = shutterSpeeds.size - 1
        wbSeekBar.max = kelvinValues.size - 1
        isoSeekBar.max = 100
        focusSeekBar.max = 100
        zoomSeekBar.max = 100

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        setupOrientationListener()
        setupSeekBars()
        setupTouchControls()

        isoSeekBar.progress = 0
        focusSeekBar.progress = 0
        shutterSeekBar.progress = 0
        wbSeekBar.progress = 0
        zoomSeekBar.progress = 0

        requestNeededPermissions()

        captureButton.setOnClickListener {
            if (isRecording || isTimerRunning) return@setOnClickListener
            startCaptureWithOptions()
        }
        galleryButton.setOnClickListener { openGallery() }

        ratioButton.setOnClickListener {
            isFourFive = !isFourFive
            ratioButton.text = if (isFourFive) "4:5" else "3:4"
            ratioButton.setBackgroundColor(
                if (isFourFive) Color.parseColor("#4CAF50") else Color.parseColor("#666666")
            )
        }

        btnRatioGuide.setOnClickListener {
            isFourFiveGuide = !isFourFiveGuide
            aspectOverlay.isFourFiveEnabled = isFourFiveGuide
            btnRatioGuide.text = if (isFourFiveGuide) "4:5 Guide" else "3:4"
            btnRatioGuide.setBackgroundColor(
                if (isFourFiveGuide) Color.parseColor("#4CAF50") else Color.parseColor("#555555")
            )
        }

        btnFaceDetect.setOnClickListener {
            isFaceDetectEnabled = !isFaceDetectEnabled
            btnFaceDetect.text = if (isFaceDetectEnabled) "Face ON" else "Face"
            btnFaceDetect.setBackgroundColor(
                if (isFaceDetectEnabled) Color.parseColor("#4CAF50") else Color.parseColor("#555555")
            )
            if (!isFaceDetectEnabled) aspectOverlay.clearFaceBoxes()
            if (!isRecording) updatePreview()
        }

        btnMotionTrack.setOnClickListener {
            isMotionTrackEnabled = !isMotionTrackEnabled
            btnMotionTrack.text = if (isMotionTrackEnabled) "Track ON" else "Track"
            btnMotionTrack.setBackgroundColor(
                if (isMotionTrackEnabled) Color.parseColor("#4CAF50") else Color.parseColor("#555555")
            )
            if (!isMotionTrackEnabled) {
                motionDetector?.reset()
                lastMotionAfRegion = null
                pendingAfTrigger = false
                aspectOverlay.clearFaceBoxes()
            }
            if (!isRecording) updatePreview()
        }

        btnAutoShutter.setOnClickListener {
            isAutoShutterEnabled = !isAutoShutterEnabled
            btnAutoShutter.text = if (isAutoShutterEnabled) "Trap ON" else "Trap"
            btnAutoShutter.setBackgroundColor(
                if (isAutoShutterEnabled) Color.parseColor("#FF9800") else Color.parseColor("#555555")
            )
            if (isAutoShutterEnabled) {
                Toast.makeText(this, "Trap Focus ON", Toast.LENGTH_SHORT).show()
            }
        }

        btnIsp.setOnClickListener {
            isIspOn = !isIspOn
            btnIsp.text = if (isIspOn) "ISP" else "ISP OFF"
            btnIsp.setBackgroundColor(
                if (isIspOn) Color.parseColor("#555555") else Color.parseColor("#E53935")
            )
            Toast.makeText(
                this,
                if (isIspOn) "ISP ON (sharpen + NR)" else "ISP OFF (sensor-true)",
                Toast.LENGTH_SHORT
            ).show()
            refreshCameraRequest()
        }

        btnRaw.setOnClickListener {
            if (isRecording) {
                Toast.makeText(this, "Stop recording first", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (!supportsRaw) {
                Toast.makeText(this, "RAW not supported on this lens", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            isRawOn = !isRawOn
            btnRaw.text = if (isRawOn) "RAW ON" else "RAW"
            btnRaw.setBackgroundColor(
                if (isRawOn) Color.parseColor("#4CAF50") else Color.parseColor("#555555")
            )
            Toast.makeText(
                this,
                if (isRawOn) "RAW ON – DNG + JPEG" else "RAW OFF",
                Toast.LENGTH_SHORT
            ).show()
            captureSession?.close()
            startPreview()
        }

        btnOis.setOnClickListener {
            if (!supportsOis) return@setOnClickListener
            isOisOn = !isOisOn
            btnOis.text = if (isOisOn) "OIS ON" else "OIS"
            btnOis.setBackgroundColor(
                if (isOisOn) Color.parseColor("#4CAF50") else Color.parseColor("#555555")
            )
            refreshCameraRequest()
        }

        btnEis.setOnClickListener {
            if (!supportsEis) return@setOnClickListener
            isEisOn = !isEisOn
            btnEis.text = if (isEisOn) "EIS ON" else "EIS"
            btnEis.setBackgroundColor(
                if (isEisOn) Color.parseColor("#4CAF50") else Color.parseColor("#555555")
            )
            refreshCameraRequest()
        }

        recordButton.setOnClickListener {
            if (isRecording) stopRecording() else startRecording()
        }

        btnSwitchCam.setOnClickListener { switchCamera() }

        btnTimer.setOnClickListener {
            timerSeconds = when (timerSeconds) {
                0 -> 3
                3 -> 5
                else -> 0
            }
            btnTimer.text = if (timerSeconds == 0) "Timer OFF" else "Timer ${timerSeconds}s"
            btnTimer.setBackgroundColor(
                if (timerSeconds == 0) Color.parseColor("#444444")
                else Color.parseColor("#00897B")
            )
        }

        btnBurst.setOnClickListener {
            burstEnabled = !burstEnabled
            btnBurst.text = if (burstEnabled) "Burst 30" else "Burst OFF"
            btnBurst.setBackgroundColor(
                if (burstEnabled) Color.parseColor("#FF9800")
                else Color.parseColor("#444444")
            )
        }

        toggleControls.setOnClickListener {
            controlsVisible = !controlsVisible
            seekBarsContainer.visibility = if (controlsVisible) View.VISIBLE else View.GONE
            toggleControls.text = if (controlsVisible) "▲ Hide Controls" else "▼ Show Controls"
        }
    }

    private fun setupTouchControls() {
        scaleDetector = ScaleGestureDetector(this,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                    isPinching = true
                    return true
                }

                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    if (maxZoomRatio <= 1.01f) return false
                    val newZoom = (currentZoom * detector.scaleFactor).coerceIn(1f, maxZoomRatio)
                    currentZoom = newZoom
                    val progress = ((currentZoom - 1f) / (maxZoomRatio - 1f) * 100f)
                        .toInt().coerceIn(0, 100)
                    zoomSeekBar.progress = progress
                    refreshCameraRequest()
                    return true
                }

                override fun onScaleEnd(detector: ScaleGestureDetector) {
                    isPinching = false
                }
            }
        )

        textureView.setOnTouchListener { _, event ->
            scaleDetector.onTouchEvent(event)
            if (!isPinching &&
                event.action == MotionEvent.ACTION_UP &&
                event.pointerCount == 1
            ) {
                focusAtTouch(event.x, event.y)
            }
            true
        }
    }

    private fun focusAtTouch(x: Float, y: Float) {
        if (isRecording) return
        val rect = sensorRect ?: return
        val viewW = textureView.width.toFloat().coerceAtLeast(1f)
        val viewH = textureView.height.toFloat().coerceAtLeast(1f)
        val crop = currentCropRegion ?: rect

        val nx = (x / viewW).coerceIn(0f, 1f)
        val ny = (y / viewH).coerceIn(0f, 1f)
        val focusW = (crop.width() * 0.15f).toInt().coerceAtLeast(80)
        val focusH = (crop.height() * 0.15f).toInt().coerceAtLeast(80)
        val cx = crop.left + (nx * crop.width()).toInt()
        val cy = crop.top + (ny * crop.height()).toInt()
        val left = (cx - focusW / 2).coerceIn(crop.left, crop.right - focusW)
        val top = (cy - focusH / 2).coerceIn(crop.top, crop.bottom - focusH)

        lastMotionAfRegion = MeteringRectangle(
            Rect(left, top, left + focusW, top + focusH), 1000
        )
        pendingAfTrigger = true
        isFocusAuto = true
        runOnUiThread {
            focusSeekBar.progress = 0
            focusLabel.text = "Focus: Tap"
        }
        refreshCameraRequest()
    }

    private fun startCaptureWithOptions() {
        if (timerSeconds > 0) {
            runCountdown(timerSeconds) {
                if (burstEnabled) startBurst() else takePhoto()
            }
        } else {
            if (burstEnabled) startBurst() else takePhoto()
        }
    }

    private fun runCountdown(seconds: Int, onDone: () -> Unit) {
        isTimerRunning = true
        var left = seconds
        countdownText?.visibility = View.VISIBLE
        countdownText?.text = left.toString()

        val tick = object : Runnable {
            override fun run() {
                left--
                if (left > 0) {
                    countdownText?.text = left.toString()
                    mirrorHandler.postDelayed(this, 1000)
                } else {
                    countdownText?.visibility = View.GONE
                    isTimerRunning = false
                    onDone()
                }
            }
        }
        mirrorHandler.postDelayed(tick, 1000)
    }

    private fun startBurst() {
        if (isRecording) return
        burstRemaining = burstTotalShots
        Toast.makeText(this, "Burst $burstTotalShots…", Toast.LENGTH_SHORT).show()
        fireNextBurstShot()
    }

    private fun fireNextBurstShot() {
        if (burstRemaining <= 0 || isRecording) return
        takePhoto()
        burstRemaining--
        if (burstRemaining > 0) {
            mirrorHandler.postDelayed({ fireNextBurstShot() }, 350)
        } else {
            runOnUiThread {
                Toast.makeText(this, "Burst done", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun requestNeededPermissions() {
        val need = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) need += Manifest.permission.CAMERA
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) need += Manifest.permission.RECORD_AUDIO
        if (need.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, need.toTypedArray(), 100)
        }
    }

    private fun refreshCameraRequest() {
        if (isRecording) updateRecordingRequest() else updatePreview()
    }

    private fun findCameraId(wantFront: Boolean): String? {
        return try {
            for (id in cameraManager.cameraIdList) {
                val facing = cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.LENS_FACING)
                if (wantFront && facing == CameraCharacteristics.LENS_FACING_FRONT) return id
                if (!wantFront && facing == CameraCharacteristics.LENS_FACING_BACK) return id
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun switchCamera() {
        if (isRecording) {
            Toast.makeText(this, "Stop recording first", Toast.LENGTH_SHORT).show()
            return
        }
        val targetFront = !isFrontCamera
        val newId = findCameraId(targetFront)
        if (newId == null) {
            Toast.makeText(
                this,
                if (targetFront) "No front camera" else "No back camera",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        isFrontCamera = targetFront
        currentCameraId = newId
        btnSwitchCam.text = if (isFrontCamera) "BACK" else "FRONT"
        btnSwitchCam.setBackgroundColor(
            if (isFrontCamera) Color.parseColor("#00897B") else Color.parseColor("#455A64")
        )

        isRawOn = false
        isOisOn = false
        isEisOn = false
        btnRaw.text = "RAW"
        btnRaw.setBackgroundColor(Color.parseColor("#555555"))
        btnOis.text = "OIS"
        btnOis.setBackgroundColor(Color.parseColor("#555555"))
        btnEis.text = "EIS"
        btnEis.setBackgroundColor(Color.parseColor("#555555"))
        lastMotionAfRegion = null
        motionDetector?.reset()
        aspectOverlay.clearFaceBoxes()
        currentZoom = 1f
        zoomSeekBar.progress = 0

        try {
            captureSession?.close()
            cameraDevice?.close()
            imageReader?.close()
            motionImageReader?.close()
            rawImageReader?.close()
        } catch (_: Exception) {
        }
        captureSession = null
        cameraDevice = null
        imageReader = null
        motionImageReader = null
        rawImageReader = null

        openCamera()
        Toast.makeText(
            this,
            if (isFrontCamera) "Front camera" else "Back camera",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun physicalDeviceDegrees(): Int {
        return when (currentJpegOrientation) {
            90 -> 0
            180 -> 90
            270 -> 180
            0 -> 270
            else -> 0
        }
    }

    private fun stillJpegOrientation(): Int {
        if (!isFrontCamera) return currentJpegOrientation
        val degrees = physicalDeviceDegrees()
        return (sensorOrientation - degrees + 360) % 360
    }

    private fun chooseBestJpegSize(characteristics: CameraCharacteristics): Size {
        val map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?: return Size(4000, 3000)
        val outputSizes = map.getOutputSizes(ImageFormat.JPEG) ?: return Size(4000, 3000)
        val fourThree = outputSizes
            .filter {
                val r = it.width.toFloat() / it.height.toFloat()
                r in 1.30f..1.36f
            }
            .maxByOrNull { it.width.toLong() * it.height }
        if (fourThree != null) return fourThree
        return outputSizes.maxByOrNull { it.width.toLong() * it.height } ?: Size(4000, 3000)
    }

    private fun chooseRawSize(characteristics: CameraCharacteristics): Size? {
        val map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?: return null
        val sizes = map.getOutputSizes(ImageFormat.RAW_SENSOR) ?: return null
        return sizes.maxByOrNull { it.width.toLong() * it.height }
    }

    private fun mapSensorRectToView(
        sensorFace: Rect,
        activeArray: Rect,
        viewW: Int,
        viewH: Int,
        orientation: Int
    ): RectF? {
        val sensorW = activeArray.width().toFloat()
        val sensorH = activeArray.height().toFloat()
        if (sensorW <= 0 || sensorH <= 0) return null
        val left: Float
        val top: Float
        val right: Float
        val bottom: Float
        when (orientation) {
            90 -> {
                val scaleX = viewW / sensorH
                val scaleY = viewH / sensorW
                left = (sensorH - sensorFace.bottom) * scaleX
                top = sensorFace.left * scaleY
                right = (sensorH - sensorFace.top) * scaleX
                bottom = sensorFace.right * scaleY
            }
            270 -> {
                val scaleX = viewW / sensorH
                val scaleY = viewH / sensorW
                left = sensorFace.top * scaleX
                top = (sensorW - sensorFace.right) * scaleY
                right = sensorFace.bottom * scaleX
                bottom = (sensorW - sensorFace.left) * scaleY
            }
            else -> {
                val scaleX = viewW / sensorW
                val scaleY = viewH / sensorH
                left = sensorFace.left * scaleX
                top = sensorFace.top * scaleY
                right = sensorFace.right * scaleX
                bottom = sensorFace.bottom * scaleY
            }
        }
        return RectF(left, top, right, bottom)
    }

    private fun mapPreviewBoxToView(previewBox: Rect, previewW: Int, previewH: Int): RectF {
        val viewW = textureView.width.toFloat()
        val viewH = textureView.height.toFloat()
        return RectF(
            previewBox.left * viewW / previewW,
            previewBox.top * viewH / previewH,
            previewBox.right * viewW / previewW,
            previewBox.bottom * viewH / previewH
        )
    }

    private fun setupOrientationListener() {
        orientationEventListener = object : OrientationEventListener(this) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                val newOrient = when {
                    orientation in 45..134 -> 180
                    orientation in 135..224 -> 270
                    orientation in 225..314 -> 0
                    else -> 90
                }
                if (newOrient != currentJpegOrientation) {
                    currentJpegOrientation = newOrient
                    runOnUiThread { schedulePreviewMirror() }
                }
            }
        }
    }

    private fun schedulePreviewMirror() {
        if (isRecording) return
        pendingMirrorRunnable?.let { mirrorHandler.removeCallbacks(it) }
        val r = Runnable {
            if (!isRecording) applyPreviewMirror()
        }
        pendingMirrorRunnable = r
        mirrorHandler.postDelayed(r, 220)
    }

    private fun updateZoomLabel() {
        val nearStock = maxZoomRatio >= 9.5f &&
            abs(currentZoom - pocoStockZoomMark) < 0.35f
        when {
            nearStock -> {
                zoomLabel.text = "Zoom: 10.0x ●"
                zoomLabel.setTextColor(Color.parseColor("#81C784"))
            }
            currentZoom >= maxZoomRatio - 0.05f && maxZoomRatio > 1.1f -> {
                zoomLabel.text = "Zoom: ${"%.1f".format(currentZoom)}x MAX"
                zoomLabel.setTextColor(Color.parseColor("#FF7043"))
            }
            else -> {
                zoomLabel.text =
                    "Zoom: ${"%.1f".format(currentZoom)}x / ${"%.1f".format(maxZoomRatio)}x"
                zoomLabel.setTextColor(Color.WHITE)
            }
        }
    }

    private fun setupSeekBars() {
        isoSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (progress == 0) {
                    isIsoAuto = true
                    isoLabel.text = "ISO: Auto"
                } else {
                    isIsoAuto = false
                    isoRange?.let {
                        currentIso = it.lower + ((progress - 1) * (it.upper - it.lower) / 99)
                        isoLabel.text = "ISO: $currentIso"
                    }
                }
                refreshCameraRequest()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        shutterSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val index = progress.coerceIn(0, shutterSpeeds.size - 1)
                if (index == 0) {
                    isShutterAuto = true
                    shutterLabel.text = "Shutter: Auto"
                } else {
                    isShutterAuto = false
                    currentExposure = shutterSpeeds[index]
                    shutterLabel.text = "Shutter: ${shutterLabels[index]}"
                }
                refreshCameraRequest()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        focusSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (progress == 0) {
                    isFocusAuto = true
                    focusLabel.text = "Focus: Auto"
                } else {
                    isFocusAuto = false
                    focusRange?.let {
                        currentFocus = it.lower + ((progress - 1) * (it.upper - it.lower) / 99f)
                        focusLabel.text = "Focus: ${"%.2f".format(currentFocus)}"
                    }
                }
                refreshCameraRequest()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        wbSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val index = progress.coerceIn(0, kelvinValues.size - 1)
                if (index == 0) {
                    currentWbMode = CaptureRequest.CONTROL_AWB_MODE_AUTO
                    wbLabel.text = "WB: Auto"
                } else {
                    val kelvin = kelvinValues[index]
                    currentWbMode = kelvinToAwbMode(kelvin)
                    wbLabel.text = "WB: ${kelvin}K"
                }
                refreshCameraRequest()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        evSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val range = aeCompRange
                if (range != null) {
                    val span = range.upper - range.lower
                    currentEv = if (span > 0) range.lower + (progress * span / evSeekBar.max) else 0
                } else {
                    currentEv = progress - (evSeekBar.max / 2)
                }
                evLabel.text = "EV: ${if (currentEv > 0) "+$currentEv" else "$currentEv"}"
                refreshCameraRequest()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        zoomSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                currentZoom = if (maxZoomRatio <= 1.01f) {
                    1f
                } else {
                    1f + (progress / 100f) * (maxZoomRatio - 1f)
                }
                updateZoomLabel()
                refreshCameraRequest()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
    }

    private fun kelvinToAwbMode(kelvin: Int): Int = when {
        kelvin <= 2800 -> CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT
        kelvin <= 3600 -> CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT
        kelvin <= 4500 -> CaptureRequest.CONTROL_AWB_MODE_WARM_FLUORESCENT
        kelvin <= 5500 -> CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
        kelvin <= 6500 -> CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
        kelvin <= 7500 -> CaptureRequest.CONTROL_AWB_MODE_TWILIGHT
        else -> CaptureRequest.CONTROL_AWB_MODE_SHADE
    }

    private fun applyIsp(builder: CaptureRequest.Builder) {
        if (!isIspOn) {
            builder.set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_OFF)
            builder.set(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_OFF)
            builder.set(CaptureRequest.HOT_PIXEL_MODE, CaptureRequest.HOT_PIXEL_MODE_OFF)
        } else {
            builder.set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_FAST)
            builder.set(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_FAST)
        }
    }

    private fun applyStabilization(builder: CaptureRequest.Builder) {
        if (supportsOis) {
            builder.set(
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                if (isOisOn) CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
                else CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF
            )
        }
        if (supportsEis) {
            builder.set(
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                if (isEisOn) CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
                else CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
            )
        }
    }

    private fun applyManualControls(builder: CaptureRequest.Builder, forVideo: Boolean) {
        if (isShutterAuto && isIsoAuto) {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, currentEv)
        } else {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            builder.set(
                CaptureRequest.SENSOR_EXPOSURE_TIME,
                if (isShutterAuto) 30_000_000L else currentExposure
            )
            builder.set(
                CaptureRequest.SENSOR_SENSITIVITY,
                if (isIsoAuto) 100 else currentIso
            )
        }

        if (!forVideo && lastMotionAfRegion != null &&
            (isMotionTrackEnabled || pendingAfTrigger || focusLabel.text.contains("Tap"))
        ) {
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO)
            builder.set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(lastMotionAfRegion))
            builder.set(
                CaptureRequest.CONTROL_AF_TRIGGER,
                if (pendingAfTrigger) {
                    pendingAfTrigger = false
                    CaptureRequest.CONTROL_AF_TRIGGER_START
                } else CaptureRequest.CONTROL_AF_TRIGGER_IDLE
            )
        } else if (isFocusAuto) {
            builder.set(
                CaptureRequest.CONTROL_AF_MODE,
                if (forVideo) CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
                else CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            )
        } else {
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, currentFocus)
        }

        builder.set(CaptureRequest.CONTROL_AWB_MODE, currentWbMode)
        applyIsp(builder)
        applyStabilization(builder)
        applyZoom(builder)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
        val x = event.values[0]
        val y = event.values[1]
        val angle = Math.toDegrees(atan2(x.toDouble(), y.toDouble())).toFloat()
        crossHorizontal.rotation = -angle
        val color = if (abs(angle) < 2.5f) Color.GREEN else Color.WHITE
        crossHorizontal.setBackgroundColor(color)
        crossVertical.setBackgroundColor(color)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun openCamera() {
        try {
            if (currentCameraId.isEmpty() ||
                !cameraManager.cameraIdList.contains(currentCameraId)
            ) {
                currentCameraId = findCameraId(isFrontCamera)
                    ?: cameraManager.cameraIdList.firstOrNull()
                    ?: return
            }
            val cameraId = currentCameraId
            val characteristics = cameraManager.getCameraCharacteristics(cameraId)
            cameraCharacteristics = characteristics

            val facing = characteristics.get(CameraCharacteristics.LENS_FACING)
            isFrontCamera = facing == CameraCharacteristics.LENS_FACING_FRONT
            runOnUiThread {
                btnSwitchCam.text = if (isFrontCamera) "BACK" else "FRONT"
                btnSwitchCam.setBackgroundColor(
                    if (isFrontCamera) Color.parseColor("#00897B") else Color.parseColor("#455A64")
                )
            }

            // True hardware max digital zoom (same source as CameraX ZoomState)
            maxZoomRatio = characteristics
                .get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM)
                ?.coerceAtLeast(1f)
                ?: 1f
            if (maxZoomRatio < 1.01f) maxZoomRatio = 1f
            currentZoom = currentZoom.coerceIn(1f, maxZoomRatio)

            isoRange = characteristics.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            exposureRange = characteristics.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            val minFocus =
                characteristics.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
            focusRange = Range(0f, minFocus)
            sensorRect = characteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            sensorOrientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            aeCompRange = characteristics.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)

            val caps = characteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            supportsRaw =
                caps?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true
            rawSize = if (supportsRaw) chooseRawSize(characteristics) else null

            val oisModes = characteristics.get(
                CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION
            )
            supportsOis = oisModes?.contains(
                CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON
            ) == true

            val eisModes = characteristics.get(
                CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES
            )
            supportsEis = eisModes?.contains(
                CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON
            ) == true

            val mapRec = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val recSizes = mapRec?.getOutputSizes(MediaRecorder::class.java)
            videoSize = recSizes
                ?.filter { it.width <= 1920 && it.height <= 1080 }
                ?.maxByOrNull { it.width.toLong() * it.height }
                ?: Size(1920, 1080)

            runOnUiThread {
                btnRaw.alpha = if (supportsRaw) 1f else 0.4f
                btnOis.visibility = if (supportsOis) View.VISIBLE else View.GONE
                btnEis.visibility = if (supportsEis) View.VISIBLE else View.GONE
                val p = if (maxZoomRatio <= 1.01f) 0
                else ((currentZoom - 1f) / (maxZoomRatio - 1f) * 100f).toInt().coerceIn(0, 100)
                zoomSeekBar.progress = p
                updateZoomLabel()
            }

            aeCompRange?.let { range ->
                val span = range.upper - range.lower
                runOnUiThread {
                    evSeekBar.max = if (span > 0) span else 24
                    evSeekBar.progress = if (span > 0) -range.lower else 12
                    currentEv = 0
                    evLabel.text = "EV: 0"
                }
            } ?: runOnUiThread {
                evSeekBar.max = 24
                evSeekBar.progress = 12
            }

            jpegSize = chooseBestJpegSize(characteristics)
            sensorRect?.let { motionDetector = MotionFocusDetector(it) }

            imageReader = ImageReader.newInstance(
                jpegSize.width, jpegSize.height, ImageFormat.JPEG, 2
            )
            imageReader?.setOnImageAvailableListener({ reader ->
                reader.acquireLatestImage()?.let { saveImage(it) }
            }, backgroundHandler)

            motionImageReader = ImageReader.newInstance(320, 240, ImageFormat.YUV_420_888, 2)
            motionImageReader?.setOnImageAvailableListener({ reader ->
                if (!isMotionTrackEnabled || isRecording) {
                    reader.acquireLatestImage()?.close()
                    return@setOnImageAvailableListener
                }
                val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    val result = motionDetector?.processFrame(image, currentCropRegion)
                    if (result != null) {
                        val (previewBox, sensorBox) = result
                        lastMotionAfRegion = MeteringRectangle(sensorBox, 1000)
                        pendingAfTrigger = true
                        runOnUiThread {
                            aspectOverlay.updateFaceBoxes(
                                listOf(mapPreviewBoxToView(previewBox, 320, 240))
                            )
                        }
                        backgroundHandler?.post { updatePreview() }
                    }
                } finally {
                    image.close()
                }
            }, backgroundHandler)

            rawSize?.let { rs ->
                rawImageReader = ImageReader.newInstance(
                    rs.width, rs.height, ImageFormat.RAW_SENSOR, 2
                )
                rawImageReader?.setOnImageAvailableListener({ reader ->
                    val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                    try {
                        saveRawDng(image)
                    } finally {
                        image.close()
                    }
                }, backgroundHandler)
            }

            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED
            ) return

            cameraManager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    cameraDevice = camera
                    startPreview()
                }
                override fun onDisconnected(camera: CameraDevice) {
                    camera.close()
                    cameraDevice = null
                }
                override fun onError(camera: CameraDevice, error: Int) {
                    camera.close()
                    cameraDevice = null
                }
            }, backgroundHandler)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun applyPreviewMirror() {
        if (!::textureView.isInitialized) return
        val w = textureView.width
        val h = textureView.height
        if (w == 0 || h == 0) return

        val matrix = Matrix()
        val cx = w / 2f
        val cy = h / 2f

        if (isFrontCamera) {
            matrix.setScale(-1f, 1f, cx, cy)
            val physical = physicalDeviceDegrees()
            if (physical == 90 || physical == 270) {
                matrix.postRotate(180f, cx, cy)
            }
        }

        textureView.setTransform(matrix)
    }

    private fun startPreview() {
        if (isRecording) return
        val texture = textureView.surfaceTexture ?: return
        texture.setDefaultBufferSize(1920, 1080)
        val previewSurface = Surface(texture)
        val readerSurface = imageReader?.surface ?: return
        val motionSurface = motionImageReader?.surface ?: return

        val surfaces = mutableListOf(previewSurface, readerSurface, motionSurface)
        if (isRawOn && supportsRaw) {
            rawImageReader?.surface?.let { surfaces.add(it) }
        }

        try {
            cameraDevice?.createCaptureSession(
                surfaces,
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        captureSession = session
                        runOnUiThread { applyPreviewMirror() }
                        updatePreview()
                    }
                    override fun onConfigureFailed(session: CameraCaptureSession) {}
                },
                backgroundHandler
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun applyZoom(builder: CaptureRequest.Builder) {
        sensorRect?.let { rect ->
            val z = currentZoom.coerceAtLeast(1f)
            val centerX = rect.width() / 2
            val centerY = rect.height() / 2
            val halfWidth = (rect.width() / (2 * z)).toInt().coerceAtLeast(1)
            val halfHeight = (rect.height() / (2 * z)).toInt().coerceAtLeast(1)
            val crop = Rect(
                (centerX - halfWidth).coerceAtLeast(0),
                (centerY - halfHeight).coerceAtLeast(0),
                (centerX + halfWidth).coerceAtMost(rect.width()),
                (centerY + halfHeight).coerceAtMost(rect.height())
            )
            currentCropRegion = crop
            builder.set(CaptureRequest.SCALER_CROP_REGION, crop)
        }
    }

    private fun updatePreview() {
        if (isRecording) return
        val session = captureSession ?: return
        val device = cameraDevice ?: return
        val texture = textureView.surfaceTexture ?: return
        try {
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
            builder.addTarget(Surface(texture))
            motionImageReader?.surface?.let { builder.addTarget(it) }
            builder.set(
                CaptureRequest.STATISTICS_FACE_DETECT_MODE,
                if (isFaceDetectEnabled) CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE
                else CaptureRequest.STATISTICS_FACE_DETECT_MODE_OFF
            )
            applyManualControls(builder, forVideo = false)
            session.setRepeatingRequest(builder.build(), captureCallback, backgroundHandler)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun createVideoFile(): File {
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
            "Camera"
        )
        if (!dir.exists()) dir.mkdirs()
        val name = "VID_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.mp4"
        return File(dir, name)
    }

    private fun getVideoOrientationHint(): Int = stillJpegOrientation()

    private fun setupMediaRecorder(): Boolean {
        return try {
            val file = createVideoFile()
            videoOutputFile = file

            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setOutputFile(file.absolutePath)
            mr.setVideoEncodingBitRate(8_000_000)
            mr.setVideoFrameRate(30)
            mr.setVideoSize(videoSize.width, videoSize.height)
            mr.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(128_000)
            mr.setAudioSamplingRate(44_100)
            mr.setOrientationHint(getVideoOrientationHint())

            mr.prepare()
            mediaRecorder = mr
            true
        } catch (e: Exception) {
            e.printStackTrace()
            mediaRecorder?.release()
            mediaRecorder = null
            false
        }
    }

    private fun startRecording() {
        if (isRecording) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.RECORD_AUDIO), 101
            )
            Toast.makeText(this, "Allow microphone permission", Toast.LENGTH_SHORT).show()
            return
        }

        if (!setupMediaRecorder()) {
            Toast.makeText(this, "Recorder setup failed", Toast.LENGTH_SHORT).show()
            return
        }

        val device = cameraDevice ?: return
        val texture = textureView.surfaceTexture ?: return
        val recorderSurface = mediaRecorder?.surface ?: return

        try {
            captureSession?.close()
            captureSession = null

            texture.setDefaultBufferSize(videoSize.width, videoSize.height)
            val previewSurface = Surface(texture)

            device.createCaptureSession(
                listOf(previewSurface, recorderSurface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        captureSession = session
                        try {
                            val builder =
                                device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD)
                            builder.addTarget(previewSurface)
                            builder.addTarget(recorderSurface)
                            applyManualControls(builder, forVideo = true)
                            session.setRepeatingRequest(
                                builder.build(), captureCallback, backgroundHandler
                            )
                            mediaRecorder?.start()
                            isRecording = true
                            runOnUiThread {
                                recordButton.text = "STOP"
                                recordButton.setBackgroundColor(Color.parseColor("#B71C1C"))
                                Toast.makeText(
                                    this@MainActivity, "Recording…", Toast.LENGTH_SHORT
                                ).show()
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                            releaseRecorderQuiet()
                            runOnUiThread {
                                Toast.makeText(
                                    this@MainActivity, "Record start failed", Toast.LENGTH_SHORT
                                ).show()
                                startPreview()
                            }
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        releaseRecorderQuiet()
                        runOnUiThread {
                            Toast.makeText(
                                this@MainActivity, "Video session failed", Toast.LENGTH_SHORT
                            ).show()
                            startPreview()
                        }
                    }
                },
                backgroundHandler
            )
        } catch (e: Exception) {
            e.printStackTrace()
            releaseRecorderQuiet()
            Toast.makeText(this, "Cannot start recording", Toast.LENGTH_SHORT).show()
            startPreview()
        }
    }

    private fun updateRecordingRequest() {
        if (!isRecording) return
        val session = captureSession ?: return
        val device = cameraDevice ?: return
        val texture = textureView.surfaceTexture ?: return
        val recorderSurface = mediaRecorder?.surface ?: return
        try {
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD)
            builder.addTarget(Surface(texture))
            builder.addTarget(recorderSurface)
            applyManualControls(builder, forVideo = true)
            session.setRepeatingRequest(builder.build(), captureCallback, backgroundHandler)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun stopRecording() {
        if (!isRecording) return
        isRecording = false
        try {
            mediaRecorder?.apply {
                stop()
                reset()
                release()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        mediaRecorder = null

        val file = videoOutputFile
        videoOutputFile = null

        runOnUiThread {
            recordButton.text = "REC"
            recordButton.setBackgroundColor(Color.parseColor("#C62828"))
            if (file != null && file.exists() && file.length() > 0) {
                publishVideo(file)
                Toast.makeText(this, "Video saved: DCIM/Camera", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "Recording stopped (empty?)", Toast.LENGTH_SHORT).show()
            }
        }

        captureSession?.close()
        captureSession = null
        startPreview()
    }

    private fun releaseRecorderQuiet() {
        try {
            mediaRecorder?.reset()
            mediaRecorder?.release()
        } catch (_: Exception) {
        }
        mediaRecorder = null
        isRecording = false
        videoOutputFile = null
        runOnUiThread {
            recordButton.text = "REC"
            recordButton.setBackgroundColor(Color.parseColor("#C62828"))
        }
    }

    private fun publishVideo(file: File) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(
                        MediaStore.Video.Media.RELATIVE_PATH,
                        Environment.DIRECTORY_DCIM + "/Camera"
                    )
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values
                )
                uri?.let {
                    contentResolver.openOutputStream(it)?.use { out ->
                        file.inputStream().use { input -> input.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    contentResolver.update(it, values, null, null)
                }
                if (file.exists() && file.absolutePath.contains(packageName)) {
                    file.delete()
                }
            } else {
                sendBroadcast(
                    Intent(
                        Intent.ACTION_MEDIA_SCANNER_SCAN_FILE,
                        android.net.Uri.fromFile(file)
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun takePhoto() {
        if (isRecording) return
        val session = captureSession ?: return
        val device = cameraDevice ?: return
        val readerSurface = imageReader?.surface ?: return
        try {
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE)
            builder.addTarget(readerSurface)
            if (isRawOn && supportsRaw) {
                rawImageReader?.surface?.let { builder.addTarget(it) }
            }
            applyManualControls(builder, forVideo = false)
            builder.set(CaptureRequest.JPEG_ORIENTATION, stillJpegOrientation())

            waitingForStillResult = true
            session.capture(builder.build(), captureCallback, backgroundHandler)

            if (burstRemaining <= 0) {
                runOnUiThread {
                    Toast.makeText(
                        this,
                        if (isRawOn && supportsRaw) "JPEG + DNG → DCIM/Camera"
                        else "Saved → DCIM/Camera",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            waitingForStillResult = false
        }
    }

    private fun saveRawDng(image: Image) {
        val chars = cameraCharacteristics ?: return
        val result = lastStillCaptureResult ?: return
        try {
            val dng = DngCreator(chars, result)
            val orient = stillJpegOrientation()
            dng.setOrientation(
                when (orient) {
                    90 -> ExifInterface.ORIENTATION_ROTATE_90
                    180 -> ExifInterface.ORIENTATION_ROTATE_180
                    270 -> ExifInterface.ORIENTATION_ROTATE_270
                    else -> ExifInterface.ORIENTATION_NORMAL
                }
            )
            val filename =
                "MANUAL_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.dng"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/x-adobe-dng")
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        Environment.DIRECTORY_DCIM + "/Camera"
                    )
                }
                contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?.let { uri ->
                        contentResolver.openOutputStream(uri)?.use { out ->
                            dng.writeImage(out, image)
                        }
                    }
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
                    "Camera"
                )
                if (!dir.exists()) dir.mkdirs()
                FileOutputStream(File(dir, filename)).use { out ->
                    dng.writeImage(out, image)
                }
            }
            dng.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun processJpegBytes(bytes: ByteArray): ByteArray {
        if (!isFourFive) return bytes

        var bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return bytes
        val orient = stillJpegOrientation()
        val wantPortrait = orient == 90 || orient == 270
        val isPortraitBmp = bitmap.height >= bitmap.width

        if (wantPortrait != isPortraitBmp) {
            val matrix = Matrix().apply { postRotate(90f) }
            val rotated =
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated != bitmap) {
                bitmap.recycle()
                bitmap = rotated
            }
        }

        val w = bitmap.width
        val h = bitmap.height
        if (wantPortrait) {
            val targetH = (w * 5) / 4
            if (targetH <= h) {
                val y = ((h - targetH) / 2).coerceAtLeast(0)
                val cropped = Bitmap.createBitmap(bitmap, 0, y, w, targetH)
                bitmap.recycle()
                bitmap = cropped
            } else {
                val tw = (h * 4) / 5
                val x = ((w - tw) / 2).coerceAtLeast(0)
                val cropped = Bitmap.createBitmap(bitmap, x, 0, tw.coerceAtMost(w - x), h)
                bitmap.recycle()
                bitmap = cropped
            }
        } else {
            val targetW = (h * 5) / 4
            if (targetW <= w) {
                val x = ((w - targetW) / 2).coerceAtLeast(0)
                val cropped = Bitmap.createBitmap(bitmap, x, 0, targetW, h)
                bitmap.recycle()
                bitmap = cropped
            } else {
                val th = (w * 4) / 5
                val y = ((h - th) / 2).coerceAtLeast(0)
                val cropped = Bitmap.createBitmap(bitmap, 0, y, w, th.coerceAtMost(h - y))
                bitmap.recycle()
                bitmap = cropped
            }
        }

        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)
        bitmap.recycle()
        return stream.toByteArray()
    }

    private fun saveImage(image: Image) {
        val buffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        image.close()

        val finalBytes = try {
            processJpegBytes(bytes)
        } catch (e: Exception) {
            e.printStackTrace()
            bytes
        }

        val filename =
            "MANUAL_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.jpg"
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        Environment.DIRECTORY_DCIM + "/Camera"
                    )
                }
                contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?.let { uri ->
                        contentResolver.openOutputStream(uri)?.use { it.write(finalBytes) }
                    }
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
                    "Camera"
                )
                if (!dir.exists()) dir.mkdirs()
                FileOutputStream(File(dir, filename)).use { it.write(finalBytes) }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun openGallery() {
        val brand = (Build.BRAND + " " + Build.MANUFACTURER).lowercase(Locale.US)
        val prioritized = mutableListOf<Pair<String, String?>>()

        when {
            brand.contains("infinix") || brand.contains("tecno") ||
                brand.contains("itel") || brand.contains("transsion") -> {
                prioritized += "com.gallery20" to null
                prioritized += "com.transsion.gallery" to null
            }
            brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") -> {
                prioritized += "com.miui.gallery" to "com.miui.gallery.activity.HomePageActivity"
            }
            brand.contains("samsung") -> prioritized += "com.sec.android.gallery3d" to null
            brand.contains("oppo") || brand.contains("realme") || brand.contains("oneplus") -> {
                prioritized += "com.coloros.gallery3d" to null
            }
            brand.contains("vivo") || brand.contains("iqoo") -> {
                prioritized += "com.vivo.gallery" to null
            }
            brand.contains("huawei") || brand.contains("honor") -> {
                prioritized += "com.huawei.photos" to null
            }
        }

        val common = listOf(
            "com.miui.gallery" to "com.miui.gallery.activity.HomePageActivity",
            "com.gallery20" to null,
            "com.transsion.gallery" to null,
            "com.sec.android.gallery3d" to null,
            "com.coloros.gallery3d" to null,
            "com.vivo.gallery" to null,
            "com.huawei.photos" to null,
            "com.google.android.apps.photos" to null
        )

        val tried = linkedSetOf<String>()
        for ((pkg, cls) in prioritized + common) {
            if (!tried.add(pkg)) continue
            try {
                val intent = if (cls != null) {
                    Intent().setClassName(pkg, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                } else {
                    packageManager.getLaunchIntentForPackage(pkg)
                        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (intent != null) {
                    startActivity(intent)
                    return
                }
            } catch (_: Exception) {
            }
        }

        try {
            startActivity(
                Intent(Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
            Toast.makeText(this, "No gallery app found", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startBackgroundThread() {
        backgroundThread = HandlerThread("CameraBackground").also { it.start() }
        backgroundHandler = Handler(backgroundThread!!.looper)
    }

    private fun stopBackgroundThread() {
        backgroundThread?.quitSafely()
        try {
            backgroundThread?.join()
            backgroundThread = null
            backgroundHandler = null
        } catch (e: InterruptedException) {
            e.printStackTrace()
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        schedulePreviewMirror()
    }

    override fun onResume() {
        super.onResume()
        orientationEventListener?.enable()
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        startBackgroundThread()
        if (textureView.isAvailable) {
            openCamera()
        } else {
            textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(
                    surface: SurfaceTexture, width: Int, height: Int
                ) = openCamera()
                override fun onSurfaceTextureSizeChanged(
                    surface: SurfaceTexture, width: Int, height: Int
                ) {
                    schedulePreviewMirror()
                }
                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture) = true
                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
            }
        }
    }

    override fun onPause() {
        pendingMirrorRunnable?.let { mirrorHandler.removeCallbacks(it) }
        pendingMirrorRunnable = null
        isTimerRunning = false
        countdownText?.visibility = View.GONE
        if (isRecording) stopRecording()
        orientationEventListener?.disable()
        sensorManager.unregisterListener(this)
        captureSession?.close()
        cameraDevice?.close()
        imageReader?.close()
        motionImageReader?.close()
        rawImageReader?.close()
        stopBackgroundThread()
        super.onPause()
    }
}
