package com.envisio.astra.data.model

import android.graphics.Rect

data class OcrBlock(
    val text: String,
    val boundingBox: Rect? = null,
    val lines: List<String> = emptyList()
)

data class OcrResult(
    val fullText: String,
    val blocks: List<OcrBlock> = emptyList(),
    val isEmpty: Boolean = fullText.isBlank()
)
