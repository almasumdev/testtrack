package com.eazyverse.testtrack.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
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
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Display
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.math.abs

/**
 * The night's camera: one picture of each app, taken the moment its visit counts. The feedback run
 * uses it too ([shoot]), one of the two at a time.
 *
 * Started once a night with the screen-share consent the Crew page collected, and kept for the
 * whole round, because Android hands out one consent for one virtual display and asks again for
 * the next. Each [take] grabs the newest frame off the mirror while the app is still in front,
 * with the testing control in it on purpose: the picture then carries the app's name and its
 * place in the round, as the August app's did.
 *
 * Two things the August app learned are kept. A screen that is not changing sends no new frames,
 * so the last frame in hand is used rather than waiting for one; and an app still on its splash is
 * a near-blank frame, which is retried rather than filed as proof.
 *
 * Capture, the blank check and the encode all run off the main thread. [lock] guards the reader,
 * the last frame and the size together, so a grab, a rotation and the status-bar chip stopping the
 * share can land in any order and still see one consistent camera. The mirror is remade when the
 * screen size changes, so a rotated screen is not filed as a stretched portrait frame.
 */
class VisitCameraService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var windowContext: Context? = null

    /** Guards [reader], [lastFrame], [width] and [height]; they only change together. */
    private val lock = Any()
    private var reader: ImageReader? = null
    private var width = 0
    private var height = 0

    /** The last good frame off the mirror, for a screen that has stopped changing. */
    private var lastFrame: Bitmap? = null

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        // First, always: a projection may only be taken by a service already in the foreground.
        goForeground(intent?.getIntExtra(EXTRA_LINE, 0)?.takeIf { it != 0 } ?: R.string.sys_camera_notification)
        when (intent?.action) {
            ACTION_START ->
                runCatching { start(intent) }.onFailure {
                    Telemetry.broke("visit_camera_start", it)
                    finish()
                }
            else -> finish()
        }
        return START_NOT_STICKY
    }

    private fun start(intent: Intent) {
        val code = intent.getIntExtra(EXTRA_CODE, 0)

        @Suppress("DEPRECATION")
        val data: Intent =
            (
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
                } else {
                    intent.getParcelableExtra(EXTRA_DATA)
                }
            ) ?: error("no consent token")
        // A round that starts while an old camera still runs lets the old projection go first.
        release()
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mp = manager.getMediaProjection(code, data) ?: error("consent token already used")
        projection = mp
        // Android 14 wants the callback before the display. Stopping from the status bar chip
        // lands here too.
        mp.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() {
                    handler.post { if (projection === mp) finish() }
                }
            },
            handler,
        )
        val (w, h, dpi) = screen()
        val ir = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, READER_IMAGES)
        synchronized(lock) {
            width = w
            height = h
            reader = ir
        }
        display =
            mp.createVirtualDisplay(
                "TestTrackNight",
                w,
                h,
                dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                ir.surface,
                null,
                handler,
            )
        current = this
        ready.value = true
    }

    /**
     * The newest frame, or the last one kept when the screen has not changed since. Safe off the
     * main thread. The frame returned is the caller's own copy.
     */
    private fun grab(): Bitmap? =
        synchronized(lock) {
            val source = reader ?: return@synchronized null
            var image: Image? = null
            try {
                image = source.acquireLatestImage()
                if (image == null) {
                    lastFrame?.copy(Bitmap.Config.ARGB_8888, false)
                } else {
                    val plane = image.planes[0]
                    val padding = plane.rowStride - plane.pixelStride * width
                    val padded = Bitmap.createBitmap(width + padding / plane.pixelStride, height, Bitmap.Config.ARGB_8888)
                    padded.copyPixelsFromBuffer(plane.buffer)
                    val frame = Bitmap.createBitmap(padded, 0, 0, width, height).also { padded.recycle() }
                    lastFrame?.recycle()
                    lastFrame = frame.copy(Bitmap.Config.ARGB_8888, false)
                    frame
                }
            } catch (_: Exception) {
                null
            } finally {
                image?.close()
            }
        }

    /**
     * Remake the mirror at the screen's size now, if it has turned or changed since the last look.
     * Runs on the service handler. A new reader takes the display over before the old one goes, and
     * the kept frame is dropped, since it is the old shape.
     */
    private fun resizeIfNeeded() {
        val mirror = display ?: return
        val (w, h, dpi) = screen()
        val same = synchronized(lock) { w == width && h == height }
        if (same) return
        val next = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, READER_IMAGES)
        try {
            mirror.resize(w, h, dpi)
            mirror.surface = next.surface
        } catch (e: Exception) {
            next.close()
            throw e
        }
        val old =
            synchronized(lock) {
                val previous = reader
                reader = next
                width = w
                height = h
                lastFrame?.recycle()
                lastFrame = null
                previous
            }
        old?.close()
    }

    /** Ask the handler to [resizeIfNeeded] and wait for it, bounded so a stopped camera cannot hang a grab. */
    private suspend fun syncSize() {
        val done = CompletableDeferred<Unit>()
        val queued =
            handler.post {
                try {
                    resizeIfNeeded()
                } catch (e: Exception) {
                    Telemetry.broke("visit_camera_resize", e)
                } finally {
                    done.complete(Unit)
                }
            }
        if (queued) withTimeoutOrNull(RESIZE_WAIT_MS) { done.await() }
    }

    /** The frames waiting and the one kept are thrown away, so the next grab is of the screen from now on. */
    private fun flush() =
        synchronized(lock) {
            runCatching { reader?.acquireLatestImage()?.close() }
            lastFrame?.recycle()
            lastFrame = null
        }

    /** One try: null when there was no usable frame, otherwise the outcome of saving it. */
    private fun snap(write: (Bitmap) -> File?): Taken? {
        val frame = grab() ?: return null
        if (blank(frame)) {
            frame.recycle()
            return null
        }
        return Taken(write(frame))
    }

    private class Taken(
        val file: File?,
    )

    private fun release() {
        display?.release()
        display = null
        synchronized(lock) {
            reader?.close()
            reader = null
            lastFrame?.recycle()
            lastFrame = null
        }
        projection?.stop()
        projection = null
    }

    private fun finish() {
        handler.removeCallbacksAndMessages(null)
        release()
        if (current === this) current = null
        ready.value = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun goForeground(line: Int) {
        ensureChannel(this)
        val notification: Notification =
            Notification
                .Builder(this, CHANNEL)
                .setContentTitle("TestTrack")
                .setContentText(tr(line))
                .setSmallIcon(R.drawable.ic_notification)
                .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    /** Width, height and density of the screen as it is now, turned or not. Main thread. */
    private fun screen(): Triple<Int, Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val ctx = windowContext()
            val wm = ctx.getSystemService(WindowManager::class.java)
            val bounds = wm.maximumWindowMetrics.bounds
            return Triple(bounds.width(), bounds.height(), ctx.resources.configuration.densityDpi)
        }
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        @Suppress("DEPRECATION")
        val dm = DisplayMetrics().also { wm.defaultDisplay.getRealMetrics(it) }
        return Triple(dm.widthPixels, dm.heightPixels, dm.densityDpi)
    }

    /** A service has no screen of its own; a window context follows the display's size and turn. */
    @RequiresApi(Build.VERSION_CODES.R)
    private fun windowContext(): Context {
        windowContext?.let { return it }
        val created =
            runCatching {
                val display = (getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).getDisplay(Display.DEFAULT_DISPLAY)
                createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
            }.getOrElse {
                Telemetry.broke("visit_camera_window_context", it)
                this
            }
        windowContext = created
        return created
    }

    /** TestTrack was swiped away: the night's camera goes with it, and so does the sharing chip. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        // The round's own guard service may already be gone (Android stops idle ones); this one is foreground.
        runCatching { onTaskRemovedHook?.invoke(this) }.onFailure { Telemetry.broke("visit_camera_closed", it) }
        finish()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        release()
        if (current === this) current = null
        ready.value = false
        super.onDestroy()
    }

    companion object {
        private const val ACTION_START = "com.eazyverse.testtrack.VISIT_CAMERA"
        private const val EXTRA_CODE = "code"
        private const val EXTRA_DATA = "data"
        private const val EXTRA_LINE = "line"
        internal const val CHANNEL = "visit_camera"
        private const val NOTIF_ID = 4218
        private const val TRIES = 8
        private const val RETRY_MS = 400L
        private const val READER_IMAGES = 2
        private const val RESIZE_WAIT_MS = 1_500L
        private const val FRAME_MS = 60L

        @Volatile private var current: VisitCameraService? = null
        private val ready = MutableStateFlow(false)

        /** The channel, made or renamed in the app's language. */
        internal fun ensureChannel(context: Context) {
            context
                .getSystemService(NotificationManager::class.java)
                ?.createNotificationChannel(
                    NotificationChannel(CHANNEL, tr(R.string.sys_camera_channel), NotificationManager.IMPORTANCE_LOW),
                )
        }

        /** Whether tonight's camera is on, ready for a picture. */
        val on: StateFlow<Boolean> = ready

        /**
         * Called when TestTrack is swiped away while the camera is up, set by the round (data does
         * not call up into the view model). The round ends only once however many services say it.
         */
        @Volatile var onTaskRemovedHook: ((Context) -> Unit)? = null

        /**
         * Turn the camera on for a round, with the consent [code] and [data] the page collected.
         * [line] is what its notification says; the night's own when none is given.
         */
        fun start(
            context: Context,
            code: Int,
            data: Intent,
            @StringRes line: Int = 0,
        ) {
            context.startForegroundService(
                Intent(context, VisitCameraService::class.java)
                    .setAction(ACTION_START)
                    .putExtra(EXTRA_CODE, code)
                    .putExtra(EXTRA_DATA, data)
                    .putExtra(EXTRA_LINE, line),
            )
        }

        /** Off at the end of the round, so Android's sharing chip goes with it. */
        fun stop(context: Context) {
            current?.handler?.post { current?.finish() }
            context.stopService(Intent(context, VisitCameraService::class.java))
        }

        /**
         * One picture of what is on screen now, saved under [name], or null when none could be had:
         * the camera is off, or every frame stayed blank. Waits a moment for a camera still starting.
         */
        suspend fun take(
            context: Context,
            name: String,
        ): File? {
            withTimeoutOrNull(3_000) { while (current == null) delay(100) } ?: return null
            return tries { save(context, it, name) }
        }

        /**
         * The feedback run's picture. The frames from before are thrown away, then [hide] takes its
         * control off the screen and the mirror is read for [settleMs], so the newest frame is in
         * hand and never an older screen. [write] saves the frame and recycles it. Null when the
         * camera is off or no usable frame came.
         */
        suspend fun shoot(
            settleMs: Long,
            hide: () -> Unit,
            write: (Bitmap) -> File?,
        ): File? {
            val camera = current ?: return null
            camera.syncSize()
            withContext(Dispatchers.Default) { camera.flush() }
            hide()
            val until = SystemClock.elapsedRealtime() + settleMs
            while (SystemClock.elapsedRealtime() < until) {
                delay(FRAME_MS)
                withContext(Dispatchers.Default) { camera.grab()?.recycle() }
            }
            return tries(write)
        }

        private suspend fun tries(write: (Bitmap) -> File?): File? {
            repeat(TRIES) { attempt ->
                val camera = current ?: return null
                // Looked at again before every try, so a turn between two retries is followed.
                camera.syncSize()
                val taken = withContext(Dispatchers.Default) { camera.snap(write) }
                if (taken != null) return taken.file
                if (attempt < TRIES - 1) delay(RETRY_MS)
            }
            return null
        }

        /**
         * One colour all over: a screen still drawing, or a black frame, not proof of anything.
         *
         * Sampled finely and called blank only when almost nothing differs, since a plain light
         * screen (a settings list, a form) is mostly one colour and is still a real picture of it.
         * A test on a real device took Settings for blank with a coarser rule and kept no picture.
         */
        internal fun blank(bitmap: Bitmap): Boolean {
            val first = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
            var differ = 0
            var total = 0
            for (y in 1 until 48) {
                for (x in 1 until 24) {
                    total++
                    if (!near(bitmap.getPixel(bitmap.width * x / 24, bitmap.height * y / 48), first)) differ++
                }
            }
            return differ < total / 200
        }

        private fun near(
            a: Int,
            b: Int,
        ): Boolean =
            abs((a shr 16 and 0xff) - (b shr 16 and 0xff)) < 12 &&
                abs((a shr 8 and 0xff) - (b shr 8 and 0xff)) < 12 &&
                abs((a and 0xff) - (b and 0xff)) < 12

        /** Encode and write the picture. Never throws: a full disk or a failed encode is a null. */
        private fun save(
            context: Context,
            bitmap: Bitmap,
            name: String,
        ): File? {
            var file: File? = null
            return try {
                val dir = File(context.filesDir, VisitPictures.DIR).apply { mkdirs() }
                val target = File(dir, "$name.webp")
                file = target
                target.outputStream().use { ProofImages.visitWebp(bitmap, it) }
                target
            } catch (e: Throwable) {
                Telemetry.broke("visit_camera_save", e)
                runCatching { file?.delete() }
                null
            } finally {
                runCatching { bitmap.recycle() }
            }
        }
    }
}
