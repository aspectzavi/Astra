package com.envisio.astra

import android.content.Context
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.envisio.astra.service.FloatingWidgetService

/**
 * Transparent handoff activity used only for Android's screen-capture consent
 * dialog. It finishes immediately after consent, returning the user to the
 * app that was underneath Astra instead of showing Astra's main screen.
 */
class ProjectionPermissionActivity : ComponentActivity() {

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            FloatingWidgetService.startService(
                this,
                result.resultCode,
                result.data,
                captureAfterStart = true
            )
        } else {
            FloatingWidgetService.showPermissionDenied(this)
        }
        finish()
        overridePendingTransition(0, 0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overridePendingTransition(0, 0)
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(manager.createScreenCaptureIntent())
    }
}
