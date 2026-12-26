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
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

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
    private lateinit var galleryButton: ImageButton
    private lateinit var captureButton: ImageButton
    private lateinit var recordButton: ImageButton
    private lateinit var ratioButton: Button
    private lateinit var btnRatioGuide: Button
    private lateinit var btnFaceDetect: Button
    private lateinit var btnMotionTrack: Button
    private lateinit var btnAutoShutter: Button
    private lateinit var btnIsp: Button
    private lateinit var btnRaw: Button
    private lateinit var btnOis: Button
    private lateinit var btnEis: Button
    private lateinit var btnSwitchCam: Button
    private lateinit var btnTimer: Button
    private lateinit var btnBurst: Button
    private lateinit var seekBarsContainer: LinearLayout
    private lateinit var toggleControls: TextView
    private lateinit var toggleTopBar: TextView
    private lateinit var topBarScroll: View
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
    private var topBarVisible = true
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
        -1L, 250_000L, 312_500L, 400_000L, 500_000L, 625_000L, 800_000L, 1_000_000L,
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
        "Auto", "1/4000", "1/3200", "1/2500", "1/2000", "1/1600", "1/1250", "1/1000",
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

    private fun setTopBtn(btn: Button, on: Boolean, label: String) {
        btn.text = label
        btn.setBackgroundResource(if (on) R.drawable.bg_top_btn_on else R.drawable.bg_top_btn)
    }

    private fun refreshGuideInset() {
        topBarScroll.post {
            aspectOverlay.topInsetPx =
                if (topBarScroll.visibility == View.VISIBLE) topBarScroll.height.toFloat() else 0f
        }
    }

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
                        mapSensorRectToView(face.bounds, activeArray, viewW, viewH, sensorOrientation)
                            ?.let { boxes.add(it) }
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
        recordButton = findViewById(R.id.recordButton)
        ratioButton = findViewById(R.id.ratioButton)
        btnRatioGuide = findViewById(R.id.btnRatioGuide)
        btnFaceDetect = findViewById(R.id.btnFaceDetect)
        btnMotionTrack = findViewById(R.id.btnMotionTrack)
        btnAutoShutter = findViewById(R.id.btnAutoShutter)
        btnIsp = findViewById(R.id.btnIsp)
        btnRaw = findViewById(R.id.btnRaw)
        btnOis = findViewById(R.id.btnOis)
        btnEis = findViewById(R.id.btnEis)
        btnSwitchCam = findViewById(R.id.btnSwitchCam)
        btnTimer = findViewById(R.id.btnTimer)
        btnBurst = findViewById(R.id.btnBurst)
        countdownText = findViewById(R.id.countdownText)
        seekBarsContainer = findViewById(R.id.seekBarsContainer)
        toggleControls = findViewById(R.id.toggleControls)
        toggleTopBar = findViewById(R.id.toggleTopBar)
        topBarScroll = findViewById(R.id.topBarScroll)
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
        refreshGuideInset()

        captureButton.setOnClickListener {
            if (isRecording || isTimerRunning) return@setOnClickListener
            startCaptureWithOptions()
        }
        galleryButton.setOnClickListener { openGallery() }
        recordButton.setOnClickListener {
            if (isRecording) stopRecording() else startRecording()
        }

        ratioButton.setOnClickListener {
            isFourFive = !isFourFive
            setTopBtn(ratioButton, isFourFive, if (isFourFive) "4:5" else "3:4")
        }
        btnRatioGuide.setOnClickListener {
            isFourFiveGuide = !isFourFiveGuide
            aspectOverlay.isFourFiveEnabled = isFourFiveGuide
            setTopBtn(btnRatioGuide, isFourFiveGuide, if (isFourFiveGuide) "GUIDE ON" else "GUIDE")
        }
        btnFaceDetect.setOnClickListener {
            isFaceDetectEnabled = !isFaceDetectEnabled
            setTopBtn(btnFaceDetect, isFaceDetectEnabled, if (isFaceDetectEnabled) "FACE ON" else "FACE")
            if (!isFaceDetectEnabled) aspectOverlay.clearFaceBoxes()
            if (!isRecording) updatePreview()
        }
        btnMotionTrack.setOnClickListener {
            isMotionTrackEnabled = !isMotionTrackEnabled
            setTopBtn(btnMotionTrack, isMotionTrackEnabled, if (isMotionTrackEnabled) "TRACK ON" else "TRACK")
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
            setTopBtn(btnAutoShutter, isAutoShutterEnabled, if (isAutoShutterEnabled) "TRAP ON" else "TRAP")
        }
        btnIsp.setOnClickListener {
            isIspOn = !isIspOn
            setTopBtn(btnIsp, !isIspOn, if (isIspOn) "ISP" else "ISP OFF")
            Toast.makeText(this, if (isIspOn) "ISP ON" else "ISP OFF (sensor-true)", Toast.LENGTH_SHORT).show()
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
            setTopBtn(btnRaw, isRawOn, if (isRawOn) "RAW ON" else "RAW")
            Toast.makeText(this, if (isRawOn) "RAW ON – DNG + JPEG" else "RAW OFF", Toast.LENGTH_SHORT).show()
            captureSession?.close()
            startPreview()
        }
        btnOis.setOnClickListener {
            if (!supportsOis) return@setOnClickListener
            isOisOn = !isOisOn
            setTopBtn(btnOis, isOisOn, if (isOisOn) "OIS ON" else "OIS")
            refreshCameraRequest()
        }
        btnEis.setOnClickListener {
            if (!supportsEis) return@setOnClickListener
            isEisOn = !isEisOn
            setTopBtn(btnEis, isEisOn, if (isEisOn) "EIS ON" else "EIS")
            refreshCameraRequest()
        }
        btnSwitchCam.setOnClickListener { switchCamera() }

        btnTimer.setOnClickListener {
            timerSeconds = when (timerSeconds) {
                0 -> 3
                3 -> 5
                else -> 0
            }
            btnTimer.text = if (timerSeconds == 0) "TIMER OFF" else "TIMER ${timerSeconds}S"
            btnTimer.setBackgroundResource(
                if (timerSeconds == 0) R.drawable.bg_top_btn else R.drawable.bg_top_btn_on
            )
        }
        btnBurst.setOnClickListener {
            burstEnabled = !burstEnabled
            btnBurst.text = if (burstEnabled) "BURST 30" else "BURST OFF"
            btnBurst.setBackgroundResource(
                if (burstEnabled) R.drawable.bg_top_btn_on else R.drawable.bg_top_btn
            )
        }
        toggleControls.setOnClickListener {
            controlsVisible = !controlsVisible
            seekBarsContainer.visibility = if (controlsVisible) View.VISIBLE else View.GONE
            toggleControls.text = if (controlsVisible) "▲ Hide Controls" else "▼ Show Controls"
        }
        toggleTopBar.setOnClickListener {
            topBarVisible = !topBarVisible
            topBarScroll.visibility = if (topBarVisible) View.VISIBLE else View.GONE
            (toggleTopBar as TextView).text = if (topBarVisible) "▲ Tools" else "▼ Tools"
            refreshGuideInset()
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
                    currentZoom = (currentZoom * detector.scaleFactor).coerceIn(1f, maxZoomRatio)
                    zoomSeekBar.progress = ((currentZoom - 1f) / (maxZoomRatio - 1f) * 100f).toInt().coerceIn(0, 100)
                    updateZoomLabel()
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
            if (!isPinching && event.action == MotionEvent.ACTION_UP && event.pointerCount == 1) {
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
        lastMotionAfRegion = MeteringRectangle(Rect(left, top, left + focusW, top + focusH), 1000)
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
        if (burstRemaining > 0) mirrorHandler.postDelayed({ fireNextBurstShot() }, 350)
        else runOnUiThread { Toast.makeText(this, "Burst done", Toast.LENGTH_SHORT).show() }
    }

    private fun requestNeededPermissions() {
        val need = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            need += Manifest.permission.CAMERA
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            need += Manifest.permission.RECORD_AUDIO
        if (need.isNotEmpty()) ActivityCompat.requestPermissions(this, need.toTypedArray(), 100)
    }

    private fun refreshCameraRequest() {
        if (isRecording) updateRecordingRequest() else updatePreview()
    }

    private fun findCameraId(wantFront: Boolean): String? {
        return try {
            for (id in cameraManager.cameraIdList) {
                val facing = cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING)
                if (wantFront && facing == CameraCharacteristics.LENS_FACING_FRONT) return id
                if (!wantFront && facing == CameraCharacteristics.LENS_FACING_BACK) return id
            }
            null
        } catch (_: Exception) { null }
    }

    private fun switchCamera() {
        if (isRecording) {
            Toast.makeText(this, "Stop recording first", Toast.LENGTH_SHORT).show()
            return
        }
        val targetFront = !isFrontCamera
        val newId = findCameraId(targetFront) ?: run {
            Toast.makeText(this, if (targetFront) "No front camera" else "No back camera", Toast.LENGTH_SHORT).show()
            return
        }
        isFrontCamera = targetFront
        currentCameraId = newId
        setTopBtn(btnSwitchCam, isFrontCamera, if (isFrontCamera) "FRONT" else "SWITCH")
        isRawOn = false
        isOisOn = false
        isEisOn = false
        setTopBtn(btnRaw, false, "RAW")
        setTopBtn(btnOis, false, "OIS")
        setTopBtn(btnEis, false, "EIS")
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
        } catch (_: Exception) {}
        captureSession = null
        cameraDevice = null
        imageReader = null
        motionImageReader = null
        rawImageReader = null
        openCamera()
    }

    private fun physicalDeviceDegrees(): Int = when (currentJpegOrientation) {
        90 -> 0; 180 -> 90; 270 -> 180; 0 -> 270; else -> 0
    }

    private fun stillJpegOrientation(): Int {
        if (!isFrontCamera) return currentJpegOrientation
        return (sensorOrientation - physicalDeviceDegrees() + 360) % 360
    }

    private fun updateZoomLabel() {
        val nearStock = maxZoomRatio >= 9.5f && abs(currentZoom - pocoStockZoomMark) < 0.35f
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
                zoomLabel.text = "Zoom: ${"%.1f".format(currentZoom)}x / ${"%.1f".format(maxZoomRatio)}x"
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
                val idx = progress.coerceIn(0, shutterSpeeds.size - 1)
                if (idx == 0) {
                    isShutterAuto = true
                    shutterLabel.text = "Shutter: Auto"
                } else {
                    isShutterAuto = false
                    currentExposure = shutterSpeeds[idx]
                    shutterLabel.text = "Shutter: ${shutterLabels[idx]}"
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
                        currentFocus = it.lower + ((progress - 1) / 99f) * (it.upper - it.lower)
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
                val idx = progress.coerceIn(0, kelvinValues.size - 1)
                if (idx == 0) {
                    currentWbMode = CaptureRequest.CONTROL_AWB_MODE_AUTO
                    wbLabel.text = "WB: Auto"
                } else {
                    currentWbMode = CaptureRequest.CONTROL_AWB_MODE_OFF
                    wbLabel.text = "WB: ${kelvinValues[idx]}K"
                }
                refreshCameraRequest()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        evSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                aeCompRange?.let { range ->
                    val span = range.upper - range.lower
                    currentEv = if (span == 0) 0 else range.lower + (progress * span / 100)
                    evLabel.text = "EV: ${"%.1f".format(currentEv / 6f)}"
                }
                refreshCameraRequest()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        zoomSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                currentZoom = 1f + (progress / 100f) * (maxZoomRatio - 1f)
                updateZoomLabel()
                refreshCameraRequest()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
    }

    private fun setupOrientationListener() {
        orientationEventListener = object : OrientationEventListener(this) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                currentJpegOrientation = when {
                    orientation in 45..134 -> 180
                    orientation in 135..224 -> 270
                    orientation in 225..314 -> 0
                    else -> 90
                }
                schedulePreviewMirror()
            }
        }
    }

    private fun schedulePreviewMirror() {
        pendingMirrorRunnable?.let { mirrorHandler.removeCallbacks(it) }
        val r = Runnable { applyPreviewMirror() }
        pendingMirrorRunnable = r
        mirrorHandler.postDelayed(r, 80)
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

    private fun openCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestNeededPermissions()
            return
        }
        try {
            val cameraId = currentCameraId
            val characteristics = cameraManager.getCameraCharacteristics(cameraId)
            cameraCharacteristics = characteristics
            sensorOrientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            sensorRect = characteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            isoRange = characteristics.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            exposureRange = characteristics.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            focusRange = characteristics.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)?.let {
                Range(0f, it)
            }
            aeCompRange = characteristics.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
            aeCompRange?.let {
                val span = it.upper - it.lower
                evSeekBar.max = 100
                evSeekBar.progress = if (span == 0) 50 else ((0 - it.lower) * 100 / span).coerceIn(0, 100)
            }

            maxZoomRatio = characteristics.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM)?.coerceAtLeast(1f) ?: 1f
            currentZoom = 1f

            val caps = characteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            supportsRaw = caps?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true
            rawSize = if (supportsRaw) chooseRawSize(characteristics) else null
            runOnUiThread {
                btnRaw.alpha = if (supportsRaw) 1f else 0.4f
                updateZoomLabel()
            }

            val oisModes = characteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
            supportsOis = oisModes?.contains(CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON) == true
            val eisModes = characteristics.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
            supportsEis = eisModes?.contains(CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_ON) == true
            runOnUiThread {
                btnOis.alpha = if (supportsOis) 1f else 0.4f
                btnEis.alpha = if (supportsEis) 1f else 0.4f
            }

            jpegSize = chooseJpegSize(characteristics)
            videoSize = chooseVideoSize(characteristics)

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
            Toast.makeText(this, "Camera open failed", Toast.LENGTH_SHORT).show()
        }
    }

    private fun chooseJpegSize(c: CameraCharacteristics): Size {
        val map = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: return Size(4000, 3000)
        val sizes = map.getOutputSizes(ImageFormat.JPEG) ?: return Size(4000, 3000)
        return sizes.maxByOrNull { it.width.toLong() * it.height } ?: Size(4000, 3000)
    }

    private fun chooseRawSize(c: CameraCharacteristics): Size? {
        val map = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: return null
        val sizes = map.getOutputSizes(ImageFormat.RAW_SENSOR) ?: return null
        return sizes.maxByOrNull { it.width.toLong() * it.height }
    }

    private fun chooseVideoSize(c: CameraCharacteristics): Size {
        val map = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: return Size(1920, 1080)
        val sizes = map.getOutputSizes(MediaRecorder::class.java) ?: return Size(1920, 1080)
        return sizes.filter { it.width <= 1920 && it.height <= 1080 }
            .maxByOrNull { it.width.toLong() * it.height } ?: Size(1920, 1080)
    }

    private fun startPreview() {
        val device = cameraDevice ?: return
        val texture = textureView.surfaceTexture ?: return
        texture.setDefaultBufferSize(jpegSize.width, jpegSize.height)
        val previewSurface = Surface(texture)

        imageReader = ImageReader.newInstance(jpegSize.width, jpegSize.height, ImageFormat.JPEG, 2)
        imageReader?.setOnImageAvailableListener({ reader ->
            val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
            try { saveImage(image) } finally { image.close() }
        }, backgroundHandler)

        motionImageReader = ImageReader.newInstance(320, 240, ImageFormat.YUV_420_888, 2)
        motionDetector = MotionFocusDetector()
        motionImageReader?.setOnImageAvailableListener({ reader ->
            if (!isMotionTrackEnabled || isRecording) {
                reader.acquireLatestImage()?.close()
                return@setOnImageAvailableListener
            }
            val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                val result = motionDetector?.processFrame(image, currentCropRegion, sensorRect)
                if (result != null) {
                    val (previewBox, sensorBox) = result
                    lastMotionAfRegion = MeteringRectangle(sensorBox, 1000)
                    pendingAfTrigger = true
                    runOnUiThread {
                        aspectOverlay.updateFaceBoxes(listOf(mapPreviewBoxToView(RectF(previewBox), 320, 240)))
                    }
                    backgroundHandler?.post { updatePreview() }
                }
            } finally { image.close() }
        }, backgroundHandler)

        rawSize?.let { rs ->
            rawImageReader = ImageReader.newInstance(rs.width, rs.height, ImageFormat.RAW_SENSOR, 2)
            rawImageReader?.setOnImageAvailableListener({ reader ->
                val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                try { saveRawDng(image) } finally { image.close() }
            }, backgroundHandler)
        }

        val surfaces = mutableListOf(previewSurface, imageReader!!.surface, motionImageReader!!.surface)
        if (isRawOn && rawImageReader != null) surfaces.add(rawImageReader!!.surface)

        try {
            device.createCaptureSession(surfaces, object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    captureSession = session
                    updatePreview()
                    runOnUiThread { applyPreviewMirror(); refreshGuideInset() }
                }
                override fun onConfigureFailed(session: CameraCaptureSession) {
                    Toast.makeText(this@MainActivity, "Session failed", Toast.LENGTH_SHORT).show()
                }
            }, backgroundHandler)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun buildCropRegion(): Rect {
        val full = sensorRect ?: return Rect(0, 0, 1, 1)
        val zoom = currentZoom.coerceAtLeast(1f)
        val cropW = (full.width() / zoom).toInt().coerceAtLeast(1)
        val cropH = (full.height() / zoom).toInt().coerceAtLeast(1)
        val left = full.centerX() - cropW / 2
        val top = full.centerY() - cropH / 2
        return Rect(left, top, left + cropW, top + cropH)
    }

    private fun applyManualControls(builder: CaptureRequest.Builder) {
        currentCropRegion = buildCropRegion()
        builder.set(CaptureRequest.SCALER_CROP_REGION, currentCropRegion)

        if (isIsoAuto && isShutterAuto) {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, currentEv)
        } else {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            if (!isIsoAuto) builder.set(CaptureRequest.SENSOR_SENSITIVITY, currentIso)
            if (!isShutterAuto) builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, currentExposure)
            else exposureRange?.let { builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, it.upper / 30) }
            if (isIsoAuto) isoRange?.let { builder.set(CaptureRequest.SENSOR_SENSITIVITY, it.lower) }
        }

        if (isFocusAuto) {
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
        } else {
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, currentFocus)
        }

        if (currentWbMode == CaptureRequest.CONTROL_AWB_MODE_AUTO) {
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
        } else {
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
        }

        if (isIspOn) {
            builder.set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_HIGH_QUALITY)
            builder.set(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY)
        } else {
            builder.set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_OFF)
            builder.set(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_OFF)
        }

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

        if (isFaceDetectEnabled) {
            builder.set(CaptureRequest.STATISTICS_FACE_DETECT_MODE, CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE)
        }

        lastMotionAfRegion?.let { region ->
            builder.set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(region))
            builder.set(CaptureRequest.CONTROL_AE_REGIONS, arrayOf(region))
            if (pendingAfTrigger) {
                builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_START)
                pendingAfTrigger = false
            }
        }
    }

    private fun updatePreview() {
        val session = captureSession ?: return
        val device = cameraDevice ?: return
        val texture = textureView.surfaceTexture ?: return
        try {
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
            builder.addTarget(Surface(texture))
            motionImageReader?.surface?.let { builder.addTarget(it) }
            applyManualControls(builder)
            session.setRepeatingRequest(builder.build(), captureCallback, backgroundHandler)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun takePhoto() {
        val session = captureSession ?: return
        val device = cameraDevice ?: return
        try {
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE)
            builder.addTarget(imageReader!!.surface)
            if (isRawOn && rawImageReader != null) builder.addTarget(rawImageReader!!.surface)
            applyManualControls(builder)
            builder.set(CaptureRequest.JPEG_ORIENTATION, stillJpegOrientation())
            waitingForStillResult = true
            session.capture(builder.build(), captureCallback, backgroundHandler)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun saveImage(image: Image) {
        val buffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        try {
            var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return
            if (isFourFive) {
                val targetH = (bmp.width * 5f / 4f).toInt()
                if (targetH < bmp.height) {
                    val y = (bmp.height - targetH) / 2
                    bmp = Bitmap.createBitmap(bmp, 0, y, bmp.width, targetH)
                }
            }
            val name = "IMG_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.jpg"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_DCIM + "/Camera")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                uri?.let {
                    contentResolver.openOutputStream(it)?.use { out ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    contentResolver.update(it, values, null, null)
                }
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Camera")
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, name)
                FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
                sendBroadcast(Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, android.net.Uri.fromFile(file)))
            }
            runOnUiThread { Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show() }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun saveRawDng(image: Image) {
        val chars = cameraCharacteristics ?: return
        val result = lastStillCaptureResult
        try {
            val name = "RAW_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.dng"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/x-adobe-dng")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_DCIM + "/Camera")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                uri?.let {
                    contentResolver.openOutputStream(it)?.use { out ->
                        val dng = android.hardware.camera2.DngCreator(chars, result ?: return)
                        dng.writeImage(out, image)
                        dng.close()
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    contentResolver.update(it, values, null, null)
                }
            }
            runOnUiThread { Toast.makeText(this, "DNG saved", Toast.LENGTH_SHORT).show() }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun createVideoFile(): File {
        val dir = File(cacheDir, "video")
        if (!dir.exists()) dir.mkdirs()
        val name = "VID_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.mp4"
        return File(dir, name)
    }

    private fun publishVideo(file: File) {
        try {
            if (!file.exists() || file.length() == 0L) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_DCIM + "/Camera")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                uri?.let {
                    contentResolver.openOutputStream(it)?.use { out ->
                        file.inputStream().use { input -> input.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    contentResolver.update(it, values, null, null)
                }
            } else {
                val publicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Camera")
                if (!publicDir.exists()) publicDir.mkdirs()
                val dest = File(publicDir, file.name)
                file.inputStream().use { input -> FileOutputStream(dest).use { output -> input.copyTo(output) } }
                sendBroadcast(Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, android.net.Uri.fromFile(dest)))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            try { if (file.exists()) file.delete() } catch (_: Exception) {}
        }
    }

    private fun startRecording() {
        if (isRecording) return
        val device = cameraDevice ?: return
        try {
            videoOutputFile = createVideoFile()
            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION") MediaRecorder()
            }.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setOutputFile(videoOutputFile!!.absolutePath)
                setVideoEncodingBitRate(8_000_000)
                setVideoFrameRate(30)
                setVideoSize(videoSize.width, videoSize.height)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOrientationHint(stillJpegOrientation())
                prepare()
            }
            val texture = textureView.surfaceTexture ?: return
            texture.setDefaultBufferSize(videoSize.width, videoSize.height)
            val previewSurface = Surface(texture)
            val recorderSurface = mediaRecorder!!.surface
            val surfaces = listOf(previewSurface, recorderSurface)
            device.createCaptureSession(surfaces, object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    captureSession = session
                    try {
                        val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD)
                        builder.addTarget(previewSurface)
                        builder.addTarget(recorderSurface)
                        applyManualControls(builder)
                        session.setRepeatingRequest(builder.build(), null, backgroundHandler)
                        mediaRecorder?.start()
                        isRecording = true
                        runOnUiThread {
                            recordButton.setBackgroundResource(R.drawable.bg_shutter_recording)
                            Toast.makeText(this@MainActivity, "Recording…", Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
                override fun onConfigureFailed(session: CameraCaptureSession) {
                    Toast.makeText(this@MainActivity, "Record session failed", Toast.LENGTH_SHORT).show()
                }
            }, backgroundHandler)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Cannot start recording", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateRecordingRequest() {
        val session = captureSession ?: return
        val device = cameraDevice ?: return
        if (!isRecording) return
        try {
            val texture = textureView.surfaceTexture ?: return
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD)
            builder.addTarget(Surface(texture))
            mediaRecorder?.surface?.let { builder.addTarget(it) }
            applyManualControls(builder)
            session.setRepeatingRequest(builder.build(), null, backgroundHandler)
        } catch (_: Exception) {}
    }

    private fun stopRecording() {
        if (!isRecording) return
        try {
            mediaRecorder?.apply {
                try { stop() } catch (_: Exception) {}
                reset()
                release()
            }
        } catch (_: Exception) {}
        mediaRecorder = null
        isRecording = false
        val file = videoOutputFile
        videoOutputFile = null
        runOnUiThread {
            recordButton.setBackgroundResource(R.drawable.bg_circle_dark)
            Toast.makeText(this, "Saving video…", Toast.LENGTH_SHORT).show()
        }
        backgroundHandler?.post {
            file?.let { publishVideo(it) }
            runOnUiThread {
                Toast.makeText(this, "Video saved", Toast.LENGTH_SHORT).show()
                startPreview()
            }
        }
    }

    private fun openGallery() {
        val candidates = listOf(
            "com.miui.gallery",
            "com.gallery20",
            "com.sec.android.gallery3d",
            "com.coloros.gallery3d",
            "com.vivo.gallery",
            "com.huawei.photos",
            "com.google.android.apps.photos"
        )
        for (pkg in candidates) {
            try {
                val intent = packageManager.getLaunchIntentForPackage(pkg)
                if (intent != null) {
                    startActivity(intent)
                    return
                }
            } catch (_: Exception) {}
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                type = "image/*"
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(Intent.createChooser(intent, "Open gallery"))
        } catch (_: Exception) {
            Toast.makeText(this, "No gallery app found", Toast.LENGTH_SHORT).show()
        }
    }

    private fun mapSensorRectToView(
        sensorFace: Rect, activeArray: Rect, viewW: Int, viewH: Int, sensorOrient: Int
    ): RectF? {
        val crop = currentCropRegion ?: activeArray
        val nx1 = (sensorFace.left - crop.left).toFloat() / crop.width()
        val ny1 = (sensorFace.top - crop.top).toFloat() / crop.height()
        val nx2 = (sensorFace.right - crop.left).toFloat() / crop.width()
        val ny2 = (sensorFace.bottom - crop.top).toFloat() / crop.height()
        return RectF(nx1 * viewW, ny1 * viewH, nx2 * viewW, ny2 * viewH)
    }

    private fun mapPreviewBoxToView(box: RectF, srcW: Int, srcH: Int): RectF {
        val vw = textureView.width.toFloat().coerceAtLeast(1f)
        val vh = textureView.height.toFloat().coerceAtLeast(1f)
        return RectF(
            box.left / srcW * vw,
            box.top / srcH * vh,
            box.right / srcW * vw,
            box.bottom / srcH * vh
        )
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
        val x = event.values[0]
        val y = event.values[1]
        val level = abs(x) < 0.6f && abs(y) > 8f || abs(y) < 0.6f && abs(x) > 8f
        runOnUiThread {
            crossHorizontal.setBackgroundColor(
                if (level) Color.parseColor("#00E676") else Color.WHITE
            )
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun startBackgroundThread() {
        backgroundThread = HandlerThread("CameraBg").also { it.start() }
        backgroundHandler = Handler(backgroundThread!!.looper)
    }

    private fun stopBackgroundThread() {
        backgroundThread?.quitSafely()
        try {
            backgroundThread?.join()
            backgroundThread = null
            backgroundHandler = null
        } catch (_: InterruptedException) {}
    }

    override fun onResume() {
        super.onResume()
        orientationEventListener?.enable()
        accelerometer?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        startBackgroundThread()
        if (textureView.isAvailable) openCamera()
        else {
            textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) = openCamera()
                override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                    schedulePreviewMirror()
                    refreshGuideInset()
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
