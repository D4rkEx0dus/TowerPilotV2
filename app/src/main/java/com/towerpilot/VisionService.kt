package com.towerpilot

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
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
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class VisionService : Service() {
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var lastTap = 0L
    private var lastFrameAt = 0L
    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() { stopSelf() }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        startForeground(81, notification())
        stopRequested = false
        val code = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (data == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = manager.getMediaProjection(code, data)
        projection?.registerCallback(projectionCallback, Handler(mainLooper))
        startCapture()
        return START_NOT_STICKY
    }

    private fun startCapture() {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val density = metrics.densityDpi
        thread = HandlerThread("TowerPilotVision").also { it.start() }
        handler = Handler(thread!!.looper)
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader!!.setOnImageAvailableListener({ source ->
            if (stopRequested) {
                stopCapture()
            } else {
                val image = source.acquireLatestImage()
                if (image != null) {
                    try {
                        process(image, width, height)
                    } finally {
                        image.close()
                    }
                }
            }
        }, handler)
        display = projection?.createVirtualDisplay(
            "TowerPilotCapture", width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader!!.surface, null, handler
        )
    }

    private fun process(image: Image, width: Int, height: Int) {
        val now = System.currentTimeMillis()
        if (now - lastFrameAt < 100) return
        lastFrameAt = now
        val plane = image.planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * width
        val paddedWidth = width + rowPadding / pixelStride
        val padded = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
        padded.copyPixelsFromBuffer(buffer)
        val bitmap = Bitmap.createBitmap(padded, 0, 0, width, height)
        padded.recycle()

        val candidates = detectBlocks(bitmap)
        bitmap.recycle()
        if (candidates.size < 2) return

        // Two distinct horizontal block bands are required. If the scene is ambiguous,
        // fail closed and do not tap.
        val pair = candidates.sortedByDescending { it.area }.take(6)
            .flatMapIndexed { i, a -> candidates.drop(i + 1).map { b -> a to b } }
            .filter { (a, b) -> abs(a.cy - b.cy) > height * 0.025f }
            .maxByOrNull { (a, b) -> a.area + b.area } ?: return

        val (one, two) = pair
        val target = if (one.cy < two.cy) one else two
        val moving = if (one.cy < two.cy) two else one
        val overlap = min(target.right, moving.right) - max(target.left, moving.left)
        val smallerWidth = min(target.width, moving.width)
        if (smallerWidth <= 0f) return
        val alignedRatio = overlap / smallerWidth
        // Only tap when the horizontal centers are close and the detected bands overlap.
        val centerError = abs(target.cx - moving.cx)
        if (alignedRatio >= 0.72f && centerError < smallerWidth * 0.16f &&
            now - lastTap > 500L) {
            if (TapAccessibilityService.tapAt(width / 2f, height * 0.55f)) lastTap = now
        }
    }

    private fun detectBlocks(bitmap: Bitmap): List<Block> {
        val w = bitmap.width
        val h = bitmap.height
        val x0 = (w * 0.08f).toInt()
        val x1 = (w * 0.92f).toInt()
        val y0 = (h * 0.16f).toInt()
        val y1 = (h * 0.88f).toInt()
        val bands = mutableListOf<Block>()
        var y = y0
        while (y < y1) {
            var bestStart = -1
            var bestEnd = -1
            var x = x0
            while (x < x1) {
                val color = bitmap.getPixel(x, y)
                val r = (color shr 16) and 255
                val g = (color shr 8) and 255
                val b = color and 255
                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val saturated = maxC - minC > 38 && maxC > 65
                if (saturated) {
                    val start = x
                    while (x < x1) {
                        val c = bitmap.getPixel(x, y)
                        val rr = (c shr 16) and 255
                        val gg = (c shr 8) and 255
                        val bb = c and 255
                        if (max(rr, max(gg, bb)) - min(rr, min(gg, bb)) <= 30) break
                        x++
                    }
                    val end = x
                    if (end - start > bestEnd - bestStart) {
                        bestStart = start
                        bestEnd = end
                    }
                } else x++
            }
            val runWidth = bestEnd - bestStart
            if (runWidth >= w * 0.045f && runWidth <= w * 0.72f) {
                val existing = bands.indexOfFirst { abs(it.cy - y) < 14 && abs(it.cx - (bestStart + bestEnd) / 2f) < w * 0.08f }
                if (existing >= 0) {
                    val old = bands[existing]
                    bands[existing] = old.copy(
                        left = min(old.left, bestStart.toFloat()),
                        right = max(old.right, bestEnd.toFloat()),
                        top = min(old.top, y.toFloat()),
                        bottom = max(old.bottom, y.toFloat())
                    )
                } else {
                    bands.add(Block(bestStart.toFloat(), bestEnd.toFloat(), y.toFloat(), y.toFloat()))
                }
            }
            y += 4
        }
        return bands.map { it.copy(area = it.width * max(4f, it.bottom - it.top + 4f)) }
            .filter { it.area > w * 1.2f }
    }

    private fun stopCapture() {
        display?.release(); display = null
        reader?.close(); reader = null
        projection?.unregisterCallback(projectionCallback)
        projection?.stop(); projection = null
        thread?.quitSafely(); thread = null
        handler = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopCapture()
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "TowerPilot capture", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun notification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else Notification.Builder(this)
        return builder.setContentTitle("TowerPilot is active")
            .setContentText("Local screen analysis is running. Stop it from the app.")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .build()
    }

    private data class Block(
        val left: Float, val right: Float, val top: Float, val bottom: Float,
        val area: Float = 0f
    ) {
        val width get() = right - left
        val cx get() = (left + right) / 2f
        val cy get() = (top + bottom) / 2f
    }

    companion object {
        const val EXTRA_RESULT_CODE = "projection_result_code"
        const val EXTRA_RESULT_DATA = "projection_result_data"
        const val CHANNEL = "towerpilot_capture"
        @Volatile var stopRequested = false
    }
}
