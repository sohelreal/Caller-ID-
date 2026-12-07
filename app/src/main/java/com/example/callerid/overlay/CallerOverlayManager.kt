package com.example.callerid.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.TextView
import com.example.callerid.R

object CallerOverlayManager {

    private var overlayView: View? = null

    fun showOverlay(context: Context, number: String, name: String, category: String) {
        if (!Settings.canDrawOverlays(context)) return
        removeOverlay(context)

        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val inflater = LayoutInflater.from(context)
        val view = inflater.inflate(R.layout.view_caller_overlay, null)

        view.findViewById<TextView>(R.id.tvCallerName).text = name
        view.findViewById<TextView>(R.id.tvCallerNumber).text = "$number • $category"
        view.findViewById<ImageButton>(R.id.btnCloseOverlay).setOnClickListener {
            removeOverlay(context)
        }

        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER_VERTICAL
            x = 0
            y = -150
        }

        overlayView = view
        windowManager.addView(view, params)
    }

    fun removeOverlay(context: Context) {
        overlayView?.let {
            val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            windowManager.removeView(it)
            overlayView = null
        }
    }
}
