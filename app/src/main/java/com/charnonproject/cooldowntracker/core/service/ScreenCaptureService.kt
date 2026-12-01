/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.core.service

import android.app.Activity
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.WindowManager
import androidx.core.app.ServiceCompat
import androidx.core.graphics.createBitmap
import com.charnonproject.cooldowntracker.core.notification.NotificationHelper
import com.charnonproject.cooldowntracker.data.ocr.SurveyOcrProcessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import timber.log.Timber
import kotlin.time.Duration.Companion.milliseconds

class ScreenCaptureService : Service() {

    private val notificationHelper: NotificationHelper by inject()
    private val ocrProcessor: SurveyOcrProcessor by inject()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val resultData: Intent? =
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)

        if (resultCode != Activity.RESULT_OK || resultData == null) {
            ScreenCaptureBus.emit(Result.failure(IllegalStateException("ยกเลิกการแคปหน้าจอ")))
            stopSelf()
            return START_NOT_STICKY
        }

        // Android 14+ บังคับ startForeground ด้วย MEDIA_PROJECTION ก่อนเรียก getMediaProjection
        val notification = notificationHelper.buildSidebarNotification()
        ServiceCompat.startForeground(
            this,
            CAPTURE_NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        )

        serviceScope.launch {
            // รอ 350ms ให้หน้าต่างขอสิทธิ์ของระบบปิดสนิทก่อนแคป
            delay(350L.milliseconds)
            captureSingleFrame(resultCode, resultData)
        }

        return START_NOT_STICKY
    }

    private fun captureSingleFrame(resultCode: Int, resultData: Intent) {
        try {
            val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mgr.getMediaProjection(resultCode, resultData)
            if (projection == null) {
                ScreenCaptureBus.emit(Result.failure(IllegalStateException("ไม่สามารถเปิด MediaProjection ได้")))
                stopSelf()
                return
            }
            mediaProjection = projection

            val wm = getSystemService(WINDOW_SERVICE) as WindowManager
            val bounds = wm.currentWindowMetrics.bounds
            val width = bounds.width().coerceAtLeast(1)
            val height = bounds.height().coerceAtLeast(1)
            val densityDpi = resources.displayMetrics.densityDpi

            val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            imageReader = reader

            projection.registerCallback(
                object : MediaProjection.Callback() {
                    override fun onStop() {
                        releaseCapture()
                    }
                },
                Handler(Looper.getMainLooper())
            )

            var handled = false
            reader.setOnImageAvailableListener({ r ->
                if (handled) return@setOnImageAvailableListener
                val image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                handled = true
                try {
                    val plane = image.planes[0]
                    val buffer = plane.buffer
                    val pixelStride = plane.pixelStride
                    val rowStride = plane.rowStride
                    val rowPadding = rowStride - pixelStride * width

                    val rawBitmap = createBitmap(width + rowPadding / pixelStride, height)
                    rawBitmap.copyPixelsFromBuffer(buffer)
                    val cropped = Bitmap.createBitmap(rawBitmap, 0, 0, width, height)
                    rawBitmap.recycle()

                    serviceScope.launch {
                        val ocrResult = ocrProcessor.extractFromBitmap(cropped, cropTopBand = true)
                        cropped.recycle()
                        ScreenCaptureBus.emit(ocrResult)
                        releaseCapture()
                        stopSelf()
                    }
                } catch (t: Throwable) {
                    Timber.e(t, "Failed to decode captured frame")
                    ScreenCaptureBus.emit(Result.failure(t))
                    releaseCapture()
                    stopSelf()
                } finally {
                    image.close()
                }
            }, Handler(Looper.getMainLooper()))

            virtualDisplay = projection.createVirtualDisplay(
                "CooldownSurveyCapture",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                Handler(Looper.getMainLooper())
            )
        } catch (t: Throwable) {
            Timber.e(t, "Screen capture failed")
            ScreenCaptureBus.emit(Result.failure(t))
            releaseCapture()
            stopSelf()
        }
    }

    private fun releaseCapture() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
    }

    override fun onDestroy() {
        releaseCapture()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CAPTURE_NOTIFICATION_ID = 1005
        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_RESULT_DATA = "extra_result_data"

        fun captureOnce(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            context.startForegroundService(intent)
        }
    }
}