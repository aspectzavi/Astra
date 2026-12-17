package com.envisio.astra.capture

import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.media.Image
import com.envisio.astra.core.logging.AppLogger

object BitmapFrameProcessor {

    private const val TAG = "BitmapFrameProcessor"

    fun convertImageToBitmap(image: Image): Bitmap? {
        if (image.format != PixelFormat.RGBA_8888) {
            AppLogger.w(TAG, "Unsupported Image format: ${image.format}. Expected RGBA_8888.")
        }

        val width = image.width
        val height = image.height
        val planes = image.planes
        if (planes.isEmpty()) return null

        val buffer = planes[0].buffer ?: return null
        val pixelStride = planes[0].pixelStride
        val rowStride = planes[0].rowStride

        val rowPadding = rowStride - pixelStride * width
        val paddedWidth = width + rowPadding / pixelStride

        return try {
            val paddedBitmap = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
            paddedBitmap.copyPixelsFromBuffer(buffer)

            if (paddedWidth != width) {
                val croppedBitmap = Bitmap.createBitmap(paddedBitmap, 0, 0, width, height)
                paddedBitmap.recycle()
                croppedBitmap
            } else {
                paddedBitmap
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to convert Image to Bitmap", e)
            null
        }
    }
}
