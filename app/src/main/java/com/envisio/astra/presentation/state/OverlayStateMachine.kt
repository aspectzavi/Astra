package com.envisio.astra.presentation.state

/** Events accepted by the floating assistant. Keeping these transitions in
 * one place prevents capture, send and reset from becoming unrelated flags. */
sealed interface OverlayEvent {
    data object Reset : OverlayEvent
    data object CaptureStarted : OverlayEvent
    data class PageCollected(val count: Int) : OverlayEvent
    data class CollectionFinished(val count: Int) : OverlayEvent
    data class AnswerStarted(val count: Int) : OverlayEvent
    data class AnswerReady(
        val answer: String,
        val explanation: String? = null,
        val modelUsed: String? = null,
        val pageCount: Int = 1
    ) : OverlayEvent
    data class Failed(val message: String, val retryable: Boolean, val pageCount: Int = 0) : OverlayEvent
    data class External(val state: OverlayState) : OverlayEvent
}

enum class OverlayPhase { IDLE, CAPTURING, COLLECTING, ANSWERING, ANSWER_READY, ERROR }

data class OverlayMachineState(
    val phase: OverlayPhase = OverlayPhase.IDLE,
    val pageCount: Int = 0,
    val renderedState: OverlayState = OverlayState.Idle
)

class OverlayStateMachine {
    var state: OverlayMachineState = OverlayMachineState()
        private set

    fun dispatch(event: OverlayEvent): OverlayMachineState {
        state = when (event) {
            OverlayEvent.Reset -> OverlayMachineState()
            OverlayEvent.CaptureStarted -> state.copy(
                phase = OverlayPhase.CAPTURING,
                renderedState = OverlayState.Processing
            )
            is OverlayEvent.PageCollected -> state.copy(
                phase = OverlayPhase.COLLECTING,
                pageCount = event.count.coerceAtLeast(0),
                renderedState = OverlayState.Success(
                    "Page ${event.count} added. Continue collecting pages or tap Send when finished.",
                    pageCount = event.count
                )
            )
            is OverlayEvent.CollectionFinished -> state.copy(
                phase = OverlayPhase.COLLECTING,
                pageCount = event.count.coerceAtLeast(0),
                renderedState = OverlayState.Success(
                    "Automatic collection finished. Collected ${event.count} page${if (event.count == 1) "" else "s"}. Tap Send to ask Astra using all collected pages.",
                    pageCount = event.count
                )
            )
            is OverlayEvent.AnswerStarted -> state.copy(
                phase = OverlayPhase.ANSWERING,
                pageCount = event.count.coerceAtLeast(0),
                renderedState = OverlayState.Processing
            )
            is OverlayEvent.AnswerReady -> state.copy(
                phase = OverlayPhase.ANSWER_READY,
                pageCount = event.pageCount.coerceAtLeast(0),
                renderedState = OverlayState.Success(
                    event.answer,
                    event.explanation,
                    event.modelUsed,
                    event.pageCount
                )
            )
            is OverlayEvent.Failed -> state.copy(
                phase = OverlayPhase.ERROR,
                pageCount = event.pageCount.coerceAtLeast(0),
                renderedState = OverlayState.Error(event.message, event.retryable, event.pageCount)
            )
            is OverlayEvent.External -> state.copy(
                phase = when (event.state) {
                    OverlayState.Idle -> OverlayPhase.IDLE
                    OverlayState.Processing -> OverlayPhase.ANSWERING
                    is OverlayState.Success -> OverlayPhase.ANSWER_READY
                    is OverlayState.Error -> OverlayPhase.ERROR
                },
                pageCount = when (event.state) {
                    is OverlayState.Success -> event.state.pageCount
                    is OverlayState.Error -> event.state.pageCount
                    else -> state.pageCount
                },
                renderedState = event.state
            )
        }
        return state
    }
}
