package com.envisio.astra.capture

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import com.envisio.astra.core.logging.AppLogger

class MediaProjectionController(private val context: Context) {

    private val projectionManager: MediaProjectionManager by lazy {
        context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    }

    private var mediaProjection: MediaProjection? = null
    private var projectionResultCode: Int = 0
    private var projectionResultData: Intent? = null

    private var onProjectionStoppedListener: (() -> Unit)? = null

    fun setProjectionData(resultCode: Int, data: Intent) {
        AppLogger.i(TAG, "Updating MediaProjection authorization data (resultCode=$resultCode)")
        this.projectionResultCode = resultCode
        this.projectionResultData = data
    }

    fun hasValidAuthorization(): Boolean {
        return projectionResultCode == android.app.Activity.RESULT_OK && projectionResultData != null
    }

    @Synchronized
    fun getOrCreateMediaProjection(): MediaProjection? {
        if (mediaProjection != null) {
            return mediaProjection
        }

        val data = projectionResultData ?: run {
            AppLogger.w(TAG, "Cannot create MediaProjection: Intent data is null")
            return null
        }

        return try {
            val projection = projectionManager.getMediaProjection(projectionResultCode, data)
            projection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    AppLogger.i(TAG, "MediaProjection session stopped by system or user.")
                    synchronized(this@MediaProjectionController) {
                        mediaProjection = null
                    }
                    onProjectionStoppedListener?.invoke()
                }
            }, null)

            this.mediaProjection = projection
            AppLogger.i(TAG, "MediaProjection session created successfully.")
            projection
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to create MediaProjection", e)
            null
        }
    }

    fun setOnProjectionStoppedListener(listener: (() -> Unit)?) {
        this.onProjectionStoppedListener = listener
    }

    @Synchronized
    fun stopProjection() {
        try {
            mediaProjection?.stop()
            mediaProjection = null
            AppLogger.i(TAG, "MediaProjection explicitly stopped.")
        } catch (e: Exception) {
            AppLogger.w(TAG, "Error stopping MediaProjection", e)
        }
    }

    fun clearAuthorizationData() {
        stopProjection()
        projectionResultCode = 0
        projectionResultData = null
        AppLogger.i(TAG, "MediaProjection authorization data cleared.")
    }

    companion object {
        private const val TAG = "MediaProjectionController"
    }
}
