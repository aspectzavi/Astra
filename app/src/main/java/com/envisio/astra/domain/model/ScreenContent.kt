package com.envisio.astra.domain.model

import com.envisio.astra.data.model.OcrBlock

data class ScreenContent(
    val rawText: String,
    val blocks: List<OcrBlock> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis()
)
