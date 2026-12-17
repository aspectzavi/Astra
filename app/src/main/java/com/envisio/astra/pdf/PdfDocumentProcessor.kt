package com.envisio.astra.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.envisio.astra.ocr.TextRecognitionProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PdfDocumentData(
    val name: String,
    val pageCount: Int,
    val text: String
)

class PdfDocumentProcessor(
    private val context: Context,
    private val ocrProcessor: TextRecognitionProcessor
) {
    suspend fun extract(uri: Uri, maxPages: Int = 30): PdfDocumentData = withContext(Dispatchers.IO) {
        val name = context.contentResolver.query(uri, arrayOf("_display_name"), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: "Imported PDF"
        context.contentResolver.openFileDescriptor(uri, "r").use { descriptor ->
            requireNotNull(descriptor) { "Could not open this PDF." }
            PdfRenderer(descriptor).use { renderer ->
                val pages = minOf(renderer.pageCount, maxPages)
                val extracted = buildString {
                    for (index in 0 until pages) {
                        renderer.openPage(index).use { page ->
                            val scale = minOf(1.5f, 1800f / page.width.coerceAtLeast(1))
                            val bitmap = Bitmap.createBitmap(
                                (page.width * scale).toInt().coerceAtLeast(1),
                                (page.height * scale).toInt().coerceAtLeast(1),
                                Bitmap.Config.ARGB_8888
                            )
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val result = ocrProcessor.processImage(bitmap)
                            bitmap.recycle()
                            append("--- Page ${index + 1} ---\n")
                            append(result.fullText)
                            append("\n\n")
                        }
                    }
                }
                PdfDocumentData(name, renderer.pageCount, extracted.trim())
            }
        }
    }
}
