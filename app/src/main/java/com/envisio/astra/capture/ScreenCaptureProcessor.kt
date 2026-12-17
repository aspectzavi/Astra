package com.envisio.astra.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import com.envisio.astra.core.logging.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class ScreenCaptureProcessor(
    private val context: Context,
    private val projectionController: MediaProjectionController
) {

    private val mainHandler = Handler(Looper.getMainLooper())

    // Android 14+ allows only one createVirtualDisplay() call per
    // MediaProjection instance. Keep this session alive and reuse its frames.
    private var imageReader: ImageReader? = null
    private var virtualDisplay: VirtualDisplay? = null

    suspend fun captureCurrentScreen(timeoutMs: Long = 5000L): Bitmap? =
        withContext(Dispatchers.Main.immediate) {
            val mediaProjection = projectionController.getOrCreateMediaProjection()
            if (mediaProjection == null) {
                AppLogger.w(TAG, "Capture failed: MediaProjection is null or unauthorized.")
                return@withContext null
            }

            val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)

            val width = metrics.widthPixels
            val height = metrics.heightPixels
            val densityDpi = metrics.densityDpi

            if (width <= 0 || height <= 0) {
                AppLogger.e(TAG, "Invalid screen dimensions: ${width}x${height}")
                return@withContext null
            }

            try {
                ensureCaptureSession(mediaProjection, width, height, densityDpi)
                val reader = imageReader ?: return@withContext null

                AppLogger.i(TAG, "Waiting for screen frame (${width}x${height} @ ${densityDpi}dpi)")

                // After the result panel has been hidden, the latest buffered
                // frame is the current underlying app. Use it immediately so
                // repeated captures also work when the page did not change.
                val bufferedImage = try {
                    reader.acquireLatestImage()
                } catch (e: Exception) {
                    AppLogger.w(TAG, "Unable to acquire buffered screen frame", e)
                    null
                }
                if (bufferedImage != null) {
                    try {
                        val bitmap = BitmapFrameProcessor.convertImageToBitmap(bufferedImage)
                        if (bitmap != null) return@withContext bitmap
                    } finally {
                        bufferedImage.close()
                    }
                }

                val capturedBitmap = withTimeoutOrNull(timeoutMs) {
                    suspendCancellableCoroutine<Bitmap?> { continuation ->
                        reader.setOnImageAvailableListener({ availableReader ->
                            val image = try {
                                availableReader.acquireLatestImage()
                            } catch (e: Exception) {
                                AppLogger.w(TAG, "Error acquiring latest image", e)
                                null
                            }

                            if (image != null) {
                                try {
                                    val bitmap = BitmapFrameProcessor.convertImageToBitmap(image)
                                    if (continuation.isActive) {
                                        continuation.resume(bitmap)
                                    } else {
                                        bitmap?.recycle()
                                    }
                                } finally {
                                    image.close()
                                }
                            }
                        }, mainHandler)

                        continuation.invokeOnCancellation {
                            mainHandler.post {
                                if (imageReader === reader) {
                                    reader.setOnImageAvailableListener(null, null)
                                }
                            }
                        }
                    }
                }

                reader.setOnImageAvailableListener(null, null)

                if (capturedBitmap == null) {
                    AppLogger.w(TAG, "Screen capture timed out after ${timeoutMs}ms")
                }

                capturedBitmap
            } catch (e: Exception) {
                AppLogger.e(TAG, "Unexpected error during screen capture", e)
                releaseSession()
                null
            }
        }

    private fun ensureCaptureSession(
        mediaProjection: android.media.projection.MediaProjection,
        width: Int,
        height: Int,
        densityDpi: Int
    ) {
        if (imageReader != null && virtualDisplay != null) return

        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        virtualDisplay = mediaProjection.createVirtualDisplay(
            VIRTUAL_DISPLAY_NAME,
            width,
            height,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader!!.surface,
            null,
            mainHandler
        )
        AppLogger.i(TAG, "MediaProjection capture session created (${width}x${height}).")
    }

    fun releaseSession() {
        mainHandler.post {
            try {
                imageReader?.setOnImageAvailableListener(null, null)
                virtualDisplay?.release()
                imageReader?.close()
            } catch (e: Exception) {
                AppLogger.w(TAG, "Error releasing capture session", e)
            } finally {
                virtualDisplay = null
                imageReader = null
            }
        }
    }

    companion object {
        private const val TAG = "ScreenCaptureProcessor"
        private const val VIRTUAL_DISPLAY_NAME = "AstraScreenCaptureDisplay"
    }
}
