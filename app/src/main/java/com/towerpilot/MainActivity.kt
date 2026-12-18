package com.towerpilot

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    private val captureRequest = 4107

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        status = TextView(this).apply {
            textSize = 16f
            text = "Ready. Enable TowerPilot Accessibility first, then grant screen capture."
            gravity = Gravity.CENTER
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 36, 28, 36)
            addView(TextView(this@MainActivity).apply {
                text = "TowerPilot"
                textSize = 30f
                gravity = Gravity.CENTER
            })
            addView(TextView(this@MainActivity).apply {
                text = "Experimental visual stacking-game assistant. Processing stays on this phone."
                textSize = 15f
                gravity = Gravity.CENTER
                setPadding(0, 20, 0, 20)
            })
            addView(status)
            addView(Button(this@MainActivity).apply {
                text = "1. Enable Accessibility"
                setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            })
            addView(Button(this@MainActivity).apply {
                text = "2. Grant screen capture and start"
                setOnClickListener { requestCapture() }
            })
            addView(Button(this@MainActivity).apply {
                text = "STOP"
                setOnClickListener {
                    stopService(Intent(this@MainActivity, VisionService::class.java))
                    TapAccessibilityService.stopTapping()
                    status.text = "Stopped."
                }
            })
        }
        setContentView(root)
    }

    private fun requestCapture() {
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), captureRequest)
    }

    @Deprecated("Deprecated by Android; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == captureRequest && resultCode == RESULT_OK && data != null) {
            val service = Intent(this, VisionService::class.java).apply {
                putExtra(VisionService.EXTRA_RESULT_CODE, resultCode)
                putExtra(VisionService.EXTRA_RESULT_DATA, data)
            }
            startForegroundService(service)
            status.text = "Screen capture active. Keep the game visible. Use STOP to halt."
        } else if (requestCode == captureRequest) {
            status.text = "Screen capture permission was not granted."
        }
    }
}
