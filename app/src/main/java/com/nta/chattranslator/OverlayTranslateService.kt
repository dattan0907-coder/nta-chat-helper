package com.nta.chattranslator

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import kotlin.math.abs

class OverlayTranslateService : Service() {

    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        private const val CHANNEL_ID = "nta_overlay_channel"
        private const val NOTIF_ID = 1001

        @Volatile
        var isRunning: Boolean = false
            private set
    }

    private lateinit var windowManager: WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var tvBubbleLabel: TextView? = null

    private var panelView: View? = null
    private var isBusy = false
    private var lastResultText = ""

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            mainHandler.post {
                Toast.makeText(
                    this@OverlayTranslateService,
                    "Phiên chụp màn hình đã dừng.",
                    Toast.LENGTH_SHORT
                ).show()
                stopSelf()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        isRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundCompat()

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode == Activity.RESULT_OK && resultData != null) {
            setupMediaProjection(resultCode, resultData)
        }

        if (bubbleView == null) {
            showFloatingBubble()
        }

        return START_NOT_STICKY
    }

    private fun startForegroundCompat() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "NTA Chat AI Overlay",
            NotificationManager.IMPORTANCE_LOW
        )
        manager.createNotificationChannel(channel)

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("NTA Chat AI đang bật")
            .setContentText("Chạm nút nổi trong game để dịch ngữ cảnh.")
            .setSmallIcon(R.drawable.ic_app)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun setupMediaProjection(resultCode: Int, data: Intent) {
        releaseProjection()
        val pm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = pm.getMediaProjection(resultCode, data) ?: return
        mediaProjection = projection
        projection.registerCallback(projectionCallback, mainHandler)

        val metrics = resources.displayMetrics
        val width = (metrics.widthPixels / 2).coerceAtLeast(360)
        val height = (metrics.heightPixels / 2).coerceAtLeast(640)
        val density = metrics.densityDpi

        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        virtualDisplay = projection.createVirtualDisplay(
            "NTAChatCapture",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            null,
            null,
            mainHandler
        )
    }

    private fun showFloatingBubble() {
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_bubble, null)
        tvBubbleLabel = view.findViewById(R.id.tvBubbleLabel)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 20
            y = 320
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var downTime = 0L
        var moved = false
        var longPressTriggered = false

        val longPressRunnable = Runnable {
            if (!moved) {
                longPressTriggered = true
                vibrateShort()
                showQuickPanel()
            }
        }

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    downTime = System.currentTimeMillis()
                    moved = false
                    longPressTriggered = false
                    mainHandler.postDelayed(longPressRunnable, 450)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 12 || abs(dy) > 12) {
                        moved = true
                        mainHandler.removeCallbacks(longPressRunnable)
                        params.x = initialX + dx
                        params.y = initialY + dy
                        windowManager.updateViewLayout(view, params)
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    val elapsed = System.currentTimeMillis() - downTime
                    if (!moved && !longPressTriggered && elapsed < 450) {
                        onBubbleTapped()
                    }
                    true
                }

                else -> false
            }
        }

        bubbleView = view
        bubbleParams = params
        windowManager.addView(view, params)
    }

    private fun onBubbleTapped() {
        if (isBusy) return

        val acc = ChatAccessibilityService.instance
        val currentText = acc?.getCurrentEditableText()

        if (!currentText.isNullOrBlank()) {
            translateTextWithContext(currentText, tryReplaceInPlace = true)
        } else {
            showQuickPanel()
        }
    }

    private fun showQuickPanel() {
        if (panelView != null) {
            removePanel()
            return
        }

        val view = LayoutInflater.from(this).inflate(R.layout.overlay_panel, null)
        val btnCycleLang = view.findViewById<Button>(R.id.btnCycleLang)
        val btnCycleTone = view.findViewById<Button>(R.id.btnCycleTone)
        val btnClose = view.findViewById<Button>(R.id.btnClosePanel)
        val etInput = view.findViewById<EditText>(R.id.etQuickInput)
        val btnTranslate = view.findViewById<Button>(R.id.btnTranslateSend)
        val btnReadChat = view.findViewById<Button>(R.id.btnReadChat)
        val tvResult = view.findViewById<TextView>(R.id.tvResult)
        val btnCopy = view.findViewById<Button>(R.id.btnCopyResult)
        val btnShutdown = view.findViewById<Button>(R.id.btnShutdownService)

        btnCycleLang.text = Prefs.getLang(this)
        btnCycleLang.setOnClickListener {
            val cur = Prefs.getLang(this)
            val idx = Prefs.LANGUAGES.indexOf(cur).coerceAtLeast(0)
            val next = Prefs.LANGUAGES[(idx + 1) % Prefs.LANGUAGES.size]
            Prefs.setLang(this, next)
            btnCycleLang.text = next
        }

        btnCycleTone.text = Prefs.getToneShortLabel(Prefs.getTone(this))
        btnCycleTone.setOnClickListener {
            val cur = Prefs.getTone(this)
            val idx = Prefs.TONES.indexOf(cur).coerceAtLeast(0)
            val next = Prefs.TONES[(idx + 1) % Prefs.TONES.size]
            Prefs.setTone(this, next)
            btnCycleTone.text = Prefs.getToneShortLabel(next)
        }

        btnClose.setOnClickListener { removePanel() }

        btnShutdown.setOnClickListener {
            removePanel()
            stopSelf()
        }

        btnCopy.setOnClickListener {
            if (lastResultText.isNotEmpty()) {
                copyToClipboard(lastResultText)
                Toast.makeText(this, "Đã copy!", Toast.LENGTH_SHORT).show()
            }
        }

        btnTranslate.setOnClickListener {
            val text = etInput.text?.toString()?.trim().orEmpty()
            if (text.isEmpty()) {
                Toast.makeText(this, "Nhập câu tiếng Việt trước nhé.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            view.visibility = View.INVISIBLE
            mainHandler.postDelayed({
                translateTextWithContext(
                    vietnameseText = text,
                    tryReplaceInPlace = false,
                    onDone = { success, output ->
                        if (panelView == view) {
                            view.visibility = View.VISIBLE
                            tvResult.visibility = View.VISIBLE
                            tvResult.text = output
                            if (success) {
                                lastResultText = output
                                copyToClipboard(output)
                                btnCopy.visibility = View.VISIBLE
                                Toast.makeText(
                                    this,
                                    "Đã dịch & copy sẵn vào clipboard!",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                )
            }, 90)
        }

        btnReadChat.setOnClickListener {
            view.visibility = View.INVISIBLE
            mainHandler.postDelayed({
                summarizeChatWithContext { _, output ->
                    if (panelView == view) {
                        view.visibility = View.VISIBLE
                        tvResult.visibility = View.VISIBLE
                        tvResult.text = output
                        btnCopy.visibility = View.GONE
                    }
                }
            }, 90)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 140
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        panelView = view
        windowManager.addView(view, params)
    }

    private fun removePanel() {
        panelView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        panelView = null
    }

    private fun translateTextWithContext(
        vietnameseText: String,
        tryReplaceInPlace: Boolean,
        onDone: ((Boolean, String) -> Unit)? = null
    ) {
        if (isBusy) return
        isBusy = true
        setBubbleState("...")

        val apiKey = Prefs.getApiKey(this)
        val modelId = Prefs.getModelId(this)
        val lang = Prefs.getLang(this)
        val tone = Prefs.getTone(this)

        executor.execute {
            val jpeg = captureScreenJpeg()
            val result = GeminiClient.translateForGame(
                apiKey = apiKey,
                modelId = modelId,
                vietnameseText = vietnameseText,
                targetLang = lang,
                tone = tone,
                screenshotJpeg = jpeg
            )

            mainHandler.post {
                isBusy = false
                setBubbleState("AI")

                if (result.success) {
                    vibrateShort()
                    lastResultText = result.text
                    if (tryReplaceInPlace) {
                        val replaced =
                            ChatAccessibilityService.instance?.replaceCurrentEditableText(result.text) == true
                        if (replaced) {
                            Toast.makeText(this, "Đã dịch: ${result.text}", Toast.LENGTH_SHORT).show()
                        } else {
                            copyToClipboard(result.text)
                            Toast.makeText(
                                this,
                                "Game chặn ghi đè → Đã copy: ${result.text}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                } else {
                    Toast.makeText(this, result.text, Toast.LENGTH_LONG).show()
                }
                onDone?.invoke(result.success, result.text)
            }
        }
    }

    private fun summarizeChatWithContext(onDone: (Boolean, String) -> Unit) {
        if (isBusy) return
        isBusy = true
        setBubbleState("...")

        val apiKey = Prefs.getApiKey(this)
        val modelId = Prefs.getModelId(this)

        executor.execute {
            val jpeg = captureScreenJpeg()
            val result = GeminiClient.summarizeIncomingChat(apiKey, modelId, jpeg)
            mainHandler.post {
                isBusy = false
                setBubbleState("AI")
                if (result.success) vibrateShort()
                onDone(result.success, result.text)
            }
        }
    }

    private fun captureScreenJpeg(): ByteArray? {
        val reader = imageReader ?: return null
        val vd = virtualDisplay ?: return null

        var image: Image? = null
        var fullBitmap: Bitmap? = null
        var croppedBitmap: Bitmap? = null
        return try {
            reader.acquireLatestImage()?.close()
            vd.surface = reader.surface

            for (attempt in 0 until 5) {
                try {
                    Thread.sleep(60)
                } catch (_: InterruptedException) {
                    break
                }
                image = reader.acquireLatestImage()
                if (image != null) break
            }

            val img = image ?: return null
            val plane = img.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * img.width

            fullBitmap = Bitmap.createBitmap(
                img.width + rowPadding / pixelStride,
                img.height,
                Bitmap.Config.ARGB_8888
            )
            fullBitmap.copyPixelsFromBuffer(buffer)

            val cropWidth = img.width.coerceAtMost(fullBitmap.width)
            val cropHeight = ((img.height * 0.78f).toInt()).coerceIn(1, fullBitmap.height)
            croppedBitmap = Bitmap.createBitmap(fullBitmap, 0, 0, cropWidth, cropHeight)

            val out = ByteArrayOutputStream()
            croppedBitmap.compress(Bitmap.CompressFormat.JPEG, 70, out)
            out.toByteArray()
        } catch (_: Exception) {
            null
        } finally {
            try {
                vd.surface = null
            } catch (_: Exception) {
            }
            image?.close()
            croppedBitmap?.recycle()
            fullBitmap?.recycle()
        }
    }

    private fun setBubbleState(label: String) {
        tvBubbleLabel?.text = label
    }

    private fun copyToClipboard(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("NTA_Translation", text))
    }

    private fun vibrateShort() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(
                    VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                v.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseProjection() {
        try {
            virtualDisplay?.surface = null
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null

        try {
            imageReader?.close()
        } catch (_: Exception) {
        }
        imageReader = null

        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        mediaProjection = null
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        removePanel()
        bubbleView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        bubbleView = null
        releaseProjection()
        executor.shutdownNow()
    }
}
