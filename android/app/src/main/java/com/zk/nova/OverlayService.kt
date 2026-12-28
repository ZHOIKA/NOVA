package com.zk.nova

import android.app.*
import android.content.*
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.PixelFormat
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import org.json.JSONObject
import java.net.ServerSocket
import java.util.Locale
import kotlin.concurrent.thread

class OverlayService : Service() {
    private var wm: WindowManager? = null
    private var panel: LinearLayout? = null
    private var title: TextView? = null
    private var server: ServerSocket? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        startForeground(7, notification())
        Handler(Looper.getMainLooper()).post { createOverlay() }
        thread { serverLoop() }
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("nova_overlay", "NOVA", NotificationManager.IMPORTANCE_LOW)
        )
        return Notification.Builder(this, "nova_overlay")
            .setContentTitle("NOVA")
            .setContentText("Painel ativo")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
    }

    private fun cardBackground(): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.rgb(18, 24, 43), Color.rgb(40, 22, 70))
        ).apply {
            cornerRadius = 28f
            setStroke(2, Color.rgb(82, 67, 135))
        }

    private fun createOverlay() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager

        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 18, 22, 18)
            background = cardBackground()
            elevation = 18f
        }

        title = TextView(this).apply {
            text = "NOVA"
            setTextColor(Color.WHITE)
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(4, 2, 4, 14)
        }

        panel!!.addView(title)

        val params = WindowManager.LayoutParams(
            760,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= 26)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )

        params.gravity = Gravity.TOP or Gravity.END
        params.x = 18
        params.y = 100

        wm!!.addView(panel, params)
        title!!.setOnTouchListener(DragListener(wm!!, params, panel!!))
    }

    private fun serverLoop() {
        try {
            server = ServerSocket(8765, 25, java.net.InetAddress.getByName("127.0.0.1"))
            while (!server!!.isClosed) {
                val c = server!!.accept()
                val line = c.getInputStream().bufferedReader().readLine() ?: "{}"
                val json = JSONObject(line)
                Handler(Looper.getMainLooper()).post { applyAction(json) }
                c.getOutputStream().bufferedWriter().apply {
                    write(JSONObject().put("ok", true).toString())
                    newLine()
                    flush()
                }
                c.close()
            }
        } catch (_: Exception) {
        }
    }

    private fun event(id: String, type: String, value: Any) {
        try {
            java.net.Socket("127.0.0.1", 8766).use { socket ->
                socket.getOutputStream().bufferedWriter().apply {
                    write(
                        JSONObject()
                            .put("id", id)
                            .put("type", type)
                            .put("value", value)
                            .toString()
                    )
                    newLine()
                    flush()
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun applyAction(j: JSONObject) {
        when (j.optString("action")) {
            "ping" -> Unit
            "show" -> panel?.visibility = View.VISIBLE
            "hide" -> panel?.visibility = View.GONE
            "clear" -> if ((panel?.childCount ?: 0) > 1) {
                panel?.removeViews(1, (panel?.childCount ?: 1) - 1)
            }
            "set_title" -> title?.text = j.optString("text", "NOVA")
            "add_label" -> addLabel(j)
            "add_button" -> addButton(j)
            "add_toggle" -> addToggle(j)
            "add_slider" -> addSlider(j)
        }
    }

    private fun addLabel(j: JSONObject) {
        panel?.addView(TextView(this).apply {
            text = j.optString("text")
            setTextColor(Color.rgb(214, 220, 239))
            textSize = 13f
            setPadding(6, 8, 6, 8)
        })
    }

    private fun addButton(j: JSONObject) {
        val id = j.optString("id")
        panel?.addView(Button(this).apply {
            text = j.optString("text")
            setTextColor(Color.WHITE)
            isAllCaps = false
            textSize = 14f
            background = GradientDrawable().apply {
                setColor(Color.rgb(124, 77, 255))
                cornerRadius = 18f
            }
            setPadding(16, 4, 16, 4)
            elevation = 5f
            setOnClickListener { event(id, "click", JSONObject.NULL) }
        })
    }

    private fun addToggle(j: JSONObject) {
        val id = j.optString("id")
        panel?.addView(Switch(this).apply {
            text = j.optString("text")
            isChecked = j.optBoolean("value")
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding(6, 6, 6, 6)
            setOnCheckedChangeListener { _, value -> event(id, "toggle", value) }
        })
    }

    private fun addSlider(j: JSONObject) {
        val id = j.optString("id")
        val min = j.optDouble("min", 0.0)
        val max = j.optDouble("max", 1.0)
        val value = j.optDouble("value", min)

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(6, 8, 6, 8)
        }

        val label = TextView(this).apply {
            setTextColor(Color.rgb(214, 220, 239))
            textSize = 13f
            text = j.optString("text")
        }

        val seek = SeekBar(this).apply {
            max = 1000
            progress = (((value - min) / (max - min).coerceAtLeast(0.0001)) * 1000).toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, progress: Int, fromUser: Boolean) {
                    val v = min + (max - min) * progress / 1000.0
                    label.text = String.format(Locale.US, "%s = %.2f", j.optString("text"), v)
                    if (fromUser) event(id, "slider", v)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }

        box.addView(label)
        box.addView(seek)
        panel?.addView(box)
    }

    override fun onDestroy() {
        try { server?.close() } catch (_: Exception) {}
        try { panel?.let { wm?.removeView(it) } } catch (_: Exception) {}
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null

    private class DragListener(
        private val wm: WindowManager,
        private val params: WindowManager.LayoutParams,
        private val view: View
    ) : View.OnTouchListener {
        private var sx = 0f
        private var sy = 0f
        private var ix = 0
        private var iy = 0

        override fun onTouch(v: View, event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    sx = event.rawX
                    sy = event.rawY
                    ix = params.x
                    iy = params.y
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = ix + (sx - event.rawX).toInt()
                    params.y = iy + (event.rawY - sy).toInt()
                    wm.updateViewLayout(view, params)
                }
            }
            return true
        }
    }
}
