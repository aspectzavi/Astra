package com.envisio.astra.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Point
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.envisio.astra.core.logging.AppLogger
import com.envisio.astra.domain.model.QuizCaptureMode
import com.envisio.astra.presentation.overlay.FloatingResultCard
import com.envisio.astra.presentation.state.OverlayState
import com.envisio.astra.presentation.state.OverlayEvent
import com.envisio.astra.presentation.state.OverlayStateMachine
import com.envisio.astra.presentation.theme.AccentPurple
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

class FloatingOverlayController(
    private val context: Context,
    private val onFabClick: () -> Unit,
    private val onRetryClick: () -> Unit,
    private val onAddPage: () -> Unit,
    private val onAnswerQuiz: () -> Unit,
    private val onSwitchQuizMode: () -> Unit,
    private val onFollowUp: (String) -> Unit
) {

    private val windowManager: WindowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var fabView: View? = null
    private var fabParams: WindowManager.LayoutParams? = null

    private var resultOverlayView: FrameLayout? = null
    private var resultOverlayParams: WindowManager.LayoutParams? = null
    private var resultPanelPassThrough = false
    private var savedPanelX: Int? = null
    private var savedPanelY: Int? = null
    private var savedPanelWidth: Int? = null
    private var savedPanelHeight: Int? = null

    private val _overlayState = MutableStateFlow<OverlayState>(OverlayState.Idle)
    private val stateMachine = OverlayStateMachine()
    val overlayState: StateFlow<OverlayState> = _overlayState.asStateFlow()
    private val _captureMode = MutableStateFlow(QuizCaptureMode.MANUAL)
    private val _capturedPageCount = MutableStateFlow(0)
    private val _resultCollapsed = MutableStateFlow(false)
    val captureMode: StateFlow<QuizCaptureMode> = _captureMode.asStateFlow()
    val capturedPageCount: StateFlow<Int> = _capturedPageCount.asStateFlow()
    val resultCollapsed: StateFlow<Boolean> = _resultCollapsed.asStateFlow()

    private val touchSlop: Int = ViewConfiguration.get(context).scaledTouchSlop

    fun showFloatingWidget() {
        if (fabView != null) return

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 100
            y = 300
        }
        this.fabParams = params

        // Intercept the gesture at the native overlay level. ComposeView can
        // consume pointer events internally, which otherwise prevents the
        // window from receiving a reliable tap/drag sequence.
        val buttonContainer = object : FrameLayout(context) {
            override fun onInterceptTouchEvent(event: MotionEvent): Boolean = true
        }
        val buttonView = ComposeView(context).apply {
            val sizePx = (56 * context.resources.displayMetrics.density).toInt()
            layoutParams = FrameLayout.LayoutParams((300 * context.resources.displayMetrics.density).toInt(), sizePx)
            isClickable = true
            setContent {
                val currentMode by captureMode.collectAsState()
                val currentPageCount by capturedPageCount.collectAsState()
                AstraFabContent(currentMode, currentPageCount)
            }
        }
        setupViewTreeOwners(buttonContainer)
        buttonContainer.addView(buttonView)

        // The native container is the sole touch target; the Compose child is
        // visual only.
        setupFabTouchListener(buttonContainer)

        try {
            windowManager.addView(buttonContainer, params)
            this.fabView = buttonContainer
            AppLogger.i(TAG, "Floating action button overlay added.")
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to add FAB overlay window", e)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupFabTouchListener(view: View) {
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        view.setOnTouchListener { _, event ->
            val params = fabParams ?: return@setOnTouchListener false

            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val deltaX = (event.rawX - initialTouchX).toInt()
                    val deltaY = (event.rawY - initialTouchY).toInt()

                    params.x = initialX + deltaX
                    params.y = initialY + deltaY

                    clampFabPosition(params)

                    try {
                        windowManager.updateViewLayout(fabView, params)
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "Error updating FAB layout", e)
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    val deltaX = abs(event.rawX - initialTouchX)
                    val deltaY = abs(event.rawY - initialTouchY)
                    if (deltaX < touchSlop && deltaY < touchSlop) {
                        AppLogger.i(TAG, "FAB tapped.")
                        val density = context.resources.displayMetrics.density
                        when {
                            event.x < 76 * density -> onFabClick()
                            event.x < 150 * density -> onAddPage()
                            event.x < 225 * density -> onAnswerQuiz()
                            else -> onSwitchQuizMode()
                        }
                    }
                    true
                }

                else -> false
            }
        }
    }

    private fun clampFabPosition(params: WindowManager.LayoutParams) {
        val displaySize = Point()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getSize(displaySize)

        val overlayWidth = fabView?.width?.takeIf { it > 0 }
            ?: (300 * context.resources.displayMetrics.density).toInt()
        val overlayHeight = fabView?.height?.takeIf { it > 0 }
            ?: (56 * context.resources.displayMetrics.density).toInt()
        val maxX = displaySize.x - overlayWidth - 10
        val maxY = displaySize.y - overlayHeight - 10

        params.x = params.x.coerceIn(10, maxX)
        params.y = params.y.coerceIn(10, maxY)
    }

    fun showResultPanel(state: OverlayState) {
        render(stateMachine.dispatch(OverlayEvent.External(state)).renderedState)

        if (resultOverlayView == null) {
            createResultPanelWindow()
        }
    }

    fun updateState(state: OverlayState) {
        render(stateMachine.dispatch(OverlayEvent.External(state)).renderedState)
    }

    fun beginCapture() {
        render(stateMachine.dispatch(OverlayEvent.CaptureStarted).renderedState)
        if (resultOverlayView == null) createResultPanelWindow()
    }

    fun pageCollected(count: Int) = render(stateMachine.dispatch(OverlayEvent.PageCollected(count)).renderedState)

    fun collectionFinished(count: Int) = render(stateMachine.dispatch(OverlayEvent.CollectionFinished(count)).renderedState)

    fun beginAnswer(count: Int) {
        render(stateMachine.dispatch(OverlayEvent.AnswerStarted(count)).renderedState)
        if (resultOverlayView == null) createResultPanelWindow()
    }

    fun answerReady(answer: String, explanation: String?, modelUsed: String?, pageCount: Int) =
        render(stateMachine.dispatch(OverlayEvent.AnswerReady(answer, explanation, modelUsed, pageCount)).renderedState).also {
            // The answer is taller than the processing card. Releasing a
            // previously resized height keeps the follow-up composer visible.
            resultOverlayParams?.let { params ->
                params.height = WindowManager.LayoutParams.WRAP_CONTENT
                resultOverlayView?.let { view ->
                    runCatching { windowManager.updateViewLayout(view, params) }
                }
            }
        }

    fun failed(message: String, retryable: Boolean, pageCount: Int = 0) =
        render(stateMachine.dispatch(OverlayEvent.Failed(message, retryable, pageCount)).renderedState)

    fun resetState() = render(stateMachine.dispatch(OverlayEvent.Reset).renderedState)

    private fun render(state: OverlayState) {
        _overlayState.value = state
    }

    fun updateCaptureStatus(mode: QuizCaptureMode, pageCount: Int) {
        _captureMode.value = mode
        _capturedPageCount.value = pageCount.coerceAtLeast(0)
    }

    private fun createResultPanelWindow() {
        val density = context.resources.displayMetrics.density
        val maximumPanelWidth = (420 * density).toInt()
        val defaultPanelWidth = (context.resources.displayMetrics.widthPixels * 0.86f)
            .toInt()
            .coerceAtMost(maximumPanelWidth)
        val panelWidth = savedPanelWidth ?: defaultPanelWidth
        // Keep the panel content-driven. Reusing a height measured while the
        // panel was processing could clip the answer and follow-up composer.
        val panelHeight = WindowManager.LayoutParams.WRAP_CONTENT
        val params = WindowManager.LayoutParams(
            panelWidth,
            panelHeight,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            // This window must be focusable so the follow-up text field can
            // receive input and open the keyboard after an answer is shown.
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            x = savedPanelX ?: 0
            y = savedPanelY ?: 80
            alpha = 0.92f
        }
        this.resultOverlayParams = params

        val container = object : FrameLayout(context) {
            override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
                // The header and resize grip have their own native listeners.
                // Never steal gestures from Compose: the answer body needs
                // vertical drags for its internal scroll state.
                return false
            }
        }
        val composeView = ComposeView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
            setContent {
                // Collect the flow as Compose state so result updates redraw the panel.
                val currentState by overlayState.collectAsState()
                val currentMode by captureMode.collectAsState()
                val currentPageCount by capturedPageCount.collectAsState()
                val isResultCollapsed by resultCollapsed.collectAsState()
                FloatingResultCard(
                    state = currentState,
                    capturedPageCount = currentPageCount,
                    captureMode = currentMode,
                    isCollapsed = isResultCollapsed,
                    onClose = { hideResultPanel() },
                    onRetry = { onRetryClick() },
                    onCaptureNew = { onFabClick() },
                    onAddPage = { onAddPage() },
                    onAnswerQuiz = { onAnswerQuiz() },
                    onSwitchQuizMode = { onSwitchQuizMode() },
                    onToggleCollapsed = { _resultCollapsed.value = !_resultCollapsed.value },
                    onTogglePassThrough = { enablePassThrough() },
                    onFollowUp = onFollowUp
                )
            }
        }

        setupViewTreeOwners(container)
        container.addView(composeView)

        // Keep the close/collapse buttons interactive while exposing the title
        // area as a native drag handle.
        val dragHandle = View(context).apply {
            val handleHeight = (56 * context.resources.displayMetrics.density).toInt()
            val actionButtonsWidth = (140 * context.resources.displayMetrics.density).toInt()
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                handleHeight
            ).apply {
                leftMargin = (48 * context.resources.displayMetrics.density).toInt()
                rightMargin = actionButtonsWidth
            }
        }
        container.addView(dragHandle)
        setupResultDragListener(dragHandle)

        val resizeHandle = TextView(context).apply {
            val handleSize = (40 * context.resources.displayMetrics.density).toInt()
            layoutParams = FrameLayout.LayoutParams(handleSize, handleSize).apply {
                gravity = Gravity.TOP or Gravity.START
            }
            text = "↘"
            textSize = 18f
            setTextColor(android.graphics.Color.WHITE)
            alpha = 0.65f
            gravity = Gravity.CENTER
            contentDescription = "Resize answer panel"
        }
        container.addView(resizeHandle)
        setupResultResizeListener(resizeHandle)

        try {
            windowManager.addView(container, params)
            this.resultOverlayView = container
            AppLogger.i(TAG, "Result overlay window added.")
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to add result overlay window", e)
        }
    }

    fun toggleResultCollapsed() {
        _resultCollapsed.value = !_resultCollapsed.value
    }

    fun hideResultPanel() {
        resultOverlayParams?.let { params ->
            savedPanelX = params.x
            savedPanelY = params.y
            if (params.width > 0) savedPanelWidth = params.width

            val measuredHeight = resultOverlayView?.height ?: 0
            if (measuredHeight > 0) savedPanelHeight = measuredHeight
            else if (params.height > 0) savedPanelHeight = params.height
        }

        resultOverlayView?.let {
            try {
                windowManager.removeView(it)
                AppLogger.i(TAG, "Result overlay window removed.")
            } catch (e: Exception) {
                AppLogger.w(TAG, "Error removing result overlay window", e)
            }
        }
        resultOverlayView = null
        resultPanelPassThrough = false
        _overlayState.value = OverlayState.Idle
    }

    /* Legacy duplicated window block retained only as a comment during migration.
                    onClose = { hideResultPanel() },
                    onRetry = { onRetryClick() },
                    onCaptureNew = { onFabClick() },
                    onAddPage = { onAddPage() },
                    onAnswerQuiz = { onAnswerQuiz() },
                    onSwitchQuizMode = { onSwitchQuizMode() },
                    onTogglePassThrough = { enablePassThrough() },
                    onFollowUp = onFollowUp
                )
            }
        }

        setupViewTreeOwners(container)
        container.addView(composeView)

        // Keep the close button and action buttons interactive while exposing
        // the header area as a native drag handle.
        val dragHandle = View(context).apply {
            val handleHeight = (56 * context.resources.displayMetrics.density).toInt()
            val closeButtonWidth = (64 * context.resources.displayMetrics.density).toInt()
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                handleHeight
            ).apply {
                leftMargin = (48 * context.resources.displayMetrics.density).toInt()
                rightMargin = closeButtonWidth
            }
        }
        container.addView(dragHandle)
        setupResultDragListener(dragHandle)

        val resizeHandle = TextView(context).apply {
            val handleSize = (40 * context.resources.displayMetrics.density).toInt()
            layoutParams = FrameLayout.LayoutParams(handleSize, handleSize).apply {
                gravity = Gravity.TOP or Gravity.START
            }
            text = "↘"
            textSize = 18f
            setTextColor(android.graphics.Color.WHITE)
            alpha = 0.65f
            gravity = Gravity.CENTER
            contentDescription = "Resize answer panel"
        }
        container.addView(resizeHandle)
        setupResultResizeListener(resizeHandle)

        try {
            windowManager.addView(container, params)
            this.resultOverlayView = container
            AppLogger.i(TAG, "Result overlay window added.")
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to add result overlay window", e)
        }
    }

    fun hideResultPanel() {
        resultOverlayParams?.let { params ->
            savedPanelX = params.x
            savedPanelY = params.y
            if (params.width > 0) savedPanelWidth = params.width

            val measuredHeight = resultOverlayView?.height ?: 0
            if (measuredHeight > 0) savedPanelHeight = measuredHeight
            else if (params.height > 0) savedPanelHeight = params.height
        }

        resultOverlayView?.let {
            try {
                windowManager.removeView(it)
                AppLogger.i(TAG, "Result overlay window removed.")
            } catch (e: Exception) {
                AppLogger.w(TAG, "Error removing result overlay window", e)
            }
        }
        resultOverlayView = null
        resultPanelPassThrough = false
        _overlayState.value = OverlayState.Idle
    }

    */

    private fun enablePassThrough() {
        val overlay = resultOverlayView ?: return
        val params = resultOverlayParams ?: return
        resultPanelPassThrough = true
        params.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        try {
            windowManager.updateViewLayout(overlay, params)
            AppLogger.i(TAG, "Result overlay touch pass-through enabled.")
        } catch (e: Exception) {
            resultPanelPassThrough = false
            AppLogger.w(TAG, "Unable to enable result overlay pass-through", e)
        }
    }

    fun restoreTouchIfPassThrough(): Boolean {
        if (!resultPanelPassThrough) return false

        val overlay = resultOverlayView ?: return false
        val params = resultOverlayParams ?: return false
        resultPanelPassThrough = false
        params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        try {
            windowManager.updateViewLayout(overlay, params)
            AppLogger.i(TAG, "Result overlay touch restored.")
        } catch (e: Exception) {
            AppLogger.w(TAG, "Unable to restore result overlay touch", e)
        }
        return true
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupResultDragListener(view: View) {
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        view.setOnTouchListener { _, event ->
            val params = resultOverlayParams ?: return@setOnTouchListener false

            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    // This window is bottom-gravity anchored: a larger y offset
                    // moves it upward, so invert the finger's vertical delta.
                    params.y = initialY - (event.rawY - initialTouchY).toInt()
                    try {
                        windowManager.updateViewLayout(resultOverlayView, params)
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "Error moving result overlay", e)
                    }
                    true
                }

                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> true

                else -> false
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupResultResizeListener(view: View) {
        var initialX = 0
        var initialWidth = 0
        var initialHeight = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        val density = context.resources.displayMetrics.density
        val minimumWidth = (280 * density).toInt()
        val minimumHeight = (220 * density).toInt()

        view.setOnTouchListener { _, event ->
            val params = resultOverlayParams ?: return@setOnTouchListener false
            val overlay = resultOverlayView ?: return@setOnTouchListener false

            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialWidth = overlay.width
                    initialHeight = overlay.height
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val deltaX = (event.rawX - initialTouchX).toInt()
                    val deltaY = (event.rawY - initialTouchY).toInt()
                    val displayWidth = context.resources.displayMetrics.widthPixels
                    val displayHeight = context.resources.displayMetrics.heightPixels

                    params.width = (initialWidth - deltaX).coerceIn(minimumWidth, displayWidth)
                    params.height = (initialHeight - deltaY).coerceIn(minimumHeight, displayHeight)
                    // Keep the opposite (bottom-right) corner approximately
                    // anchored while resizing from the top-left grip.
                    params.x = initialX + deltaX / 2

                    try {
                        windowManager.updateViewLayout(overlay, params)
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "Error resizing result overlay", e)
                    }
                    true
                }

                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> true

                else -> false
            }
        }
    }

    fun removeAllOverlays() {
        hideResultPanel()
        fabView?.let {
            try {
                windowManager.removeView(it)
                AppLogger.i(TAG, "FAB overlay window removed.")
            } catch (e: Exception) {
                AppLogger.w(TAG, "Error removing FAB overlay window", e)
            }
        }
        fabView = null
    }

    private fun setupViewTreeOwners(view: View) {
        val lifecycleOwner = OverlayLifecycleOwner()
        lifecycleOwner.performRestore(null)
        lifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        view.setViewTreeLifecycleOwner(lifecycleOwner)
        view.setViewTreeViewModelStoreOwner(lifecycleOwner)
        view.setViewTreeSavedStateRegistryOwner(lifecycleOwner)
    }

    private class OverlayLifecycleOwner :
        LifecycleOwner,
        ViewModelStoreOwner,
        SavedStateRegistryOwner {

        private val lifecycleRegistry = LifecycleRegistry(this)
        private val savedStateRegistryController = SavedStateRegistryController.create(this)
        private val store = ViewModelStore()

        override val lifecycle: Lifecycle
            get() = lifecycleRegistry

        override val viewModelStore: ViewModelStore
            get() = store

        override val savedStateRegistry: SavedStateRegistry
            get() = savedStateRegistryController.savedStateRegistry

        fun handleLifecycleEvent(event: Lifecycle.Event) {
            lifecycleRegistry.handleLifecycleEvent(event)
        }

        fun performRestore(savedState: android.os.Bundle?) {
            savedStateRegistryController.performRestore(savedState)
        }
    }

    companion object {
        private const val TAG = "FloatingOverlayController"
    }
}

@Composable
private fun AstraFabContent(mode: QuizCaptureMode, pageCount: Int) {
    Surface(
        modifier = Modifier.size(width = 300.dp, height = 56.dp),
        shape = CircleShape,
        color = AccentPurple,
        shadowElevation = 8.dp
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Scan", fontSize = 12.sp, color = androidx.compose.ui.graphics.Color.White)
                Text("Capture", fontSize = 12.sp, color = androidx.compose.ui.graphics.Color.White)
                Text("Send $pageCount", fontSize = 12.sp, color = androidx.compose.ui.graphics.Color.White)
                Text(if (mode == QuizCaptureMode.AUTOMATIC) "Mode: Auto" else "Mode: Manual", fontSize = 11.sp, color = androidx.compose.ui.graphics.Color.White)
            }
            /*
            Text(
                text = "✨",
                fontSize = 22.sp
            )*/
        }
    }
}
