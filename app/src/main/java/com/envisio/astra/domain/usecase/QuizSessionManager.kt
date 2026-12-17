package com.envisio.astra.domain.usecase

import com.envisio.astra.domain.model.QuizCaptureMode
import com.envisio.astra.domain.model.QuizPage
import com.envisio.astra.domain.model.QuizSession
import java.security.MessageDigest

class QuizSessionManager(mode: QuizCaptureMode) {
    var session: QuizSession = QuizSession(mode)
        private set

    fun addPage(text: String): Boolean {
        val normalized = text.trim().replace(Regex("\\s+"), " ")
        if (normalized.isBlank()) return false

        val hash = sha256(normalized)
        if (session.pages.any { it.contentHash == hash }) return false

        session = session.copy(
            pages = session.pages + QuizPage(
                number = session.pages.size + 1,
                text = text.trim(),
                contentHash = hash
            )
        )
        return true
    }

    fun clear() {
        session = QuizSession(session.mode)
    }

    fun switchMode(mode: QuizCaptureMode) {
        session = session.copy(mode = mode)
    }

    private fun sha256(value: String): String = MessageDigest
        .getInstance("SHA-256")
        .digest(value.toByteArray())
        .joinToString("") { "%02x".format(it) }
}
