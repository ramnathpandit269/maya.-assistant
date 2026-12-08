package com.example.overlay

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.MayaLocalStore
import com.example.model.MayaOrbState
import com.example.voice.MayaRimSnapshot
import com.example.voice.MayaRuntimeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

class MayaOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var rimOverlayView: MayaRimOverlayView? = null
    private var miniOrbBg: GradientDrawable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundSafe()
        if (Settings.canDrawOverlays(this)) {
            showScreenRimOverlay()
            showMiniOrb()
            observeMayaVoiceState()
            rimOverlayView?.updateSnapshot(MayaRuntimeState.snapshot.value)
            _isRunning.value = true
        } else {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_OVERLAY) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun startForegroundSafe() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm != null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Maya Floating Mini-Orb",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "फ्लोटिंग माया मिनी-ऑर्ब ओवरले सेवा"
            }
            nm.createNotificationChannel(channel)
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val openPi = PendingIntent.getActivity(
            this,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, MayaOverlayService::class.java).apply {
            action = ACTION_STOP_OVERLAY
        }
        val stopPi = PendingIntent.getService(
            this,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText("माया को तुरंत खोलने के लिए मिनी-ऑर्ब टैप करें")
            .setOngoing(true)
            .setContentIntent(openPi)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "बंद करें", stopPi)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun showScreenRimOverlay() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        windowManager = wm

        val rimView = MayaRimOverlayView(this).apply {
            visibility = View.GONE
        }

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        runCatching {
            wm.addView(rimView, params)
            rimOverlayView = rimView
        }
    }

    private fun showMiniOrb() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        windowManager = wm

        val density = resources.displayMetrics.density
        val orbSizePx = (64 * density).toInt()
        val ringPadPx = (4 * density).toInt()

        val orbBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#E604070D"))
            setStroke((2.5f * density).toInt(), Color.parseColor("#00F3FF"))
        }
        miniOrbBg = orbBg

        val container = FrameLayout(this).apply {
            background = orbBg
            elevation = 12 * density
            setPadding(ringPadPx, ringPadPx, ringPadPx, ringPadPx)
        }

        val avatarView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#0A1628"))
            }
            val customPath = MayaLocalStore(this@MayaOverlayService).loadSettings().customAvatarPath
            if (customPath.isNotBlank() && File(customPath).exists()) {
                val bmp = BitmapFactory.decodeFile(customPath)
                if (bmp != null) {
                    setImageBitmap(bmp)
                } else {
                    setImageResource(R.drawable.img_maya_avatar_1796648135637)
                }
            } else {
                setImageResource(R.drawable.img_maya_avatar_1796648135637)
            }
        }

        container.addView(
            avatarView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            orbSizePx,
            orbSizePx,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).toInt()
            y = (220 * density).toInt()
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isClick = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isClick = true
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        isClick = false
                    }
                    params.x = initialX + dx
                    params.y = initialY + dy
                    runCatching { wm.updateViewLayout(container, params) }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (isClick) {
                        val openIntent = Intent(this, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            putExtra(EXTRA_START_LISTENING, true)
                        }
                        startActivity(openIntent)
                    }
                    true
                }

                else -> false
            }
        }

        runCatching {
            wm.addView(container, params)
            overlayView = container
        }
    }

    private fun observeMayaVoiceState() {
        stateJob?.cancel()
        stateJob = serviceScope.launch {
            MayaRuntimeState.snapshot.collect { snap ->
                rimOverlayView?.updateSnapshot(snap)
                updateMiniOrbAccent(snap)
            }
        }
    }

    private fun updateMiniOrbAccent(snap: MayaRimSnapshot) {
        val density = resources.displayMetrics.density
        val strokeColor = when {
            snap.orbState == MayaOrbState.LISTENING -> Color.parseColor("#F59E0B")
            snap.orbState == MayaOrbState.SPEAKING -> Color.parseColor("#EC4899")
            snap.orbState == MayaOrbState.PROCESSING -> Color.parseColor("#9333EA")
            snap.isLiveMode -> Color.parseColor("#10B981")
            else -> Color.parseColor("#00F3FF")
        }
        val strokeWidthPx = ((2.5f + snap.audioLevel * 2.5f) * density).toInt()
        miniOrbBg?.setStroke(strokeWidthPx, strokeColor)
    }

    override fun onDestroy() {
        super.onDestroy()
        _isRunning.value = false
        stateJob?.cancel()
        serviceScope.cancel()
        rimOverlayView?.release()
        rimOverlayView?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        rimOverlayView = null
        overlayView?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        overlayView = null
    }

    private class MayaRimOverlayView(context: Context) : View(context) {

        private val density = resources.displayMetrics.density
        private val cornerRadiusPx = 28f * density

        private var rotationDeg = 0f
        private var currentAlpha = 0f
        private var audioLevel = 0f
        private var stateBoost = 1f
        private var isActive = false

        private val primaryColors = intArrayOf(
            Color.parseColor("#2563EB"),
            Color.parseColor("#00F3FF"),
            Color.parseColor("#9333EA"),
            Color.parseColor("#EC4899"),
            Color.parseColor("#FBBF24"),
            Color.parseColor("#06D6D0"),
            Color.parseColor("#2563EB")
        )
        private val primaryPositions = floatArrayOf(0f, 0.17f, 0.34f, 0.52f, 0.70f, 0.85f, 1f)

        private val paintOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val paintMid = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val paintCore = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        private val shaderMatrix = Matrix()
        private var sweepShader: SweepGradient? = null
        private val rect = RectF()

        private val spinAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 3400L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                rotationDeg = anim.animatedValue as Float
                if (currentAlpha > 0.01f) {
                    invalidate()
                }
            }
        }

        private var fadeAnimator: ValueAnimator? = null

        fun updateSnapshot(snap: MayaRimSnapshot) {
            audioLevel = snap.audioLevel
            stateBoost = when (snap.orbState) {
                MayaOrbState.SPEAKING -> 1.15f
                MayaOrbState.LISTENING -> 1.05f
                MayaOrbState.PROCESSING -> 0.95f
                MayaOrbState.IDLE -> if (snap.isLiveMode) 0.75f else 0f
            }

            val nextActive = snap.isRimActive
            if (nextActive != isActive) {
                isActive = nextActive
                animateVisibility(nextActive)
            } else if (isActive) {
                invalidate()
            }
        }

        private fun animateVisibility(show: Boolean) {
            fadeAnimator?.cancel()
            if (show && visibility != VISIBLE) {
                visibility = VISIBLE
            }
            if (show) {
                if (spinAnimator.isPaused) {
                    spinAnimator.resume()
                } else if (!spinAnimator.isStarted) {
                    spinAnimator.start()
                }
            }
            fadeAnimator = ValueAnimator.ofFloat(currentAlpha, if (show) 1f else 0f).apply {
                duration = 360L
                addUpdateListener { anim ->
                    currentAlpha = anim.animatedValue as Float
                    invalidate()
                    if (!show && currentAlpha <= 0.01f) {
                        visibility = GONE
                        if (spinAnimator.isRunning) {
                            spinAnimator.pause()
                        }
                    }
                }
                start()
            }
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (w > 0 && h > 0) {
                sweepShader = SweepGradient(w / 2f, h / 2f, primaryColors, primaryPositions)
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (currentAlpha <= 0.01f || width == 0 || height == 0) return
            val shader = sweepShader ?: return

            val cx = width / 2f
            val cy = height / 2f
            shaderMatrix.setRotate(rotationDeg, cx, cy)
            shader.setLocalMatrix(shaderMatrix)

            val w = width.toFloat()
            val h = height.toFloat()

            // Outer soft glow
            val outerStroke = (20f + audioLevel * 12f) * density * stateBoost.coerceAtLeast(0.7f)
            paintOuter.shader = shader
            paintOuter.strokeWidth = outerStroke
            paintOuter.alpha = (46 * currentAlpha).toInt().coerceIn(0, 255)
            rect.set(0f, 0f, w, h)
            canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, paintOuter)

            // Mid neon rim
            val midStroke = (10f + audioLevel * 7f) * density * stateBoost.coerceAtLeast(0.75f)
            paintMid.shader = shader
            paintMid.strokeWidth = midStroke
            paintMid.alpha = (95 * currentAlpha).toInt().coerceIn(0, 255)
            val midInset = 1.5f * density
            rect.set(midInset, midInset, w - midInset, h - midInset)
            canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, paintMid)

            // Crisp core rotating light bar
            val coreStroke = (3.5f + audioLevel * 2.5f) * density
            paintCore.shader = shader
            paintCore.strokeWidth = coreStroke
            paintCore.alpha = (238 * currentAlpha).toInt().coerceIn(0, 255)
            val halfCore = coreStroke / 2f
            rect.set(halfCore, halfCore, w - halfCore, h - halfCore)
            canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, paintCore)
        }

        fun release() {
            fadeAnimator?.cancel()
            spinAnimator.cancel()
        }
    }

    companion object {
        const val CHANNEL_ID = "maya_overlay_channel"
        const val NOTIFICATION_ID = 7021
        const val ACTION_STOP_OVERLAY = "com.akshay.maya.ACTION_STOP_OVERLAY"
        const val EXTRA_START_LISTENING = "extra_start_listening"
        const val EXTRA_AUTO_LISTEN = EXTRA_START_LISTENING

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, MayaOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MayaOverlayService::class.java))
            _isRunning.value = false
        }
    }
}
