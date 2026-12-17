package com.envisio.astra.domain.model

enum class QuizFormat(val label: String, val instruction: String) {
    MIXED("Mixed", "mix multiple-choice, true/false, and short-answer questions"),
    MULTIPLE_CHOICE("Multiple choice", "multiple-choice questions with four options and the correct answer"),
    TRUE_FALSE("True / false", "true-or-false questions with corrections for false statements"),
    SHORT_ANSWER("Short answer", "short-answer questions with model answers"),
    FLASHCARD("Flashcards", "question-and-answer flashcards for active recall")
}
