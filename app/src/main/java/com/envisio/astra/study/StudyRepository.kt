package com.envisio.astra.study

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

data class LocalStudyDocument(val id: String, val kind: String, val name: String, val content: String, val pageCount: Int)
data class LocalStudyWorkspace(val pdfs: List<LocalStudyDocument>, val latestPhoto: LocalStudyDocument?, val notes: String)

/** Local-first study store. Every write is marked pending for the future Supabase sync worker. */
class StudyRepository(private val context: Context, private val database: AstraStudyRoomDatabase) {
    private val dao = database.studyDao()

    suspend fun loadWorkspace(): LocalStudyWorkspace = withContext(Dispatchers.IO) {
        importLegacyDatabaseIfNeeded()
        val documents = dao.documents().map { LocalStudyDocument(it.id, it.kind, it.name, it.content, it.pageCount) }
        LocalStudyWorkspace(
            pdfs = documents.filter { it.kind == KIND_PDF },
            latestPhoto = documents.lastOrNull { it.kind == KIND_PHOTO },
            notes = dao.note(NOTES_ID)?.content.orEmpty()
        )
    }

    suspend fun saveDocument(kind: String, name: String, content: String, pageCount: Int = 0) = withContext(Dispatchers.IO) {
        if (content.isBlank()) return@withContext
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        dao.insertDocument(StudyDocumentEntity(id, kind, name, content, pageCount, now, now))
        dao.insertPage(StudyPageEntity(id, 1, content, updatedAt = now))
    }

    suspend fun saveNotes(content: String) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        dao.insertNote(StudyNoteEntity(NOTES_ID, "Workspace notes", content, updatedAt = now))
    }

    suspend fun saveConversationMessage(sessionId: String, source: String, role: String, content: String) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        dao.insertConversation(ConversationEntity(sessionId, "$source conversation", source, now, now))
        dao.insertMessage(ConversationMessageEntity(UUID.randomUUID().toString(), sessionId, role, content, now))
        dao.touchConversation(sessionId, now)
    }

    suspend fun saveQuiz(id: String, title: String, format: String, rawText: String) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        dao.insertQuiz(QuizEntity(id, title, format, createdAt = now, updatedAt = now))
        dao.insertQuestion(QuizQuestionEntity(id, 1, rawText, updatedAt = now))
    }

    private suspend fun importLegacyDatabaseIfNeeded() {
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        if (prefs.getBoolean(LEGACY_IMPORTED, false)) return
        val file = context.getDatabasePath(LEGACY_DATABASE)
        if (!file.exists()) {
            prefs.edit().putBoolean(LEGACY_IMPORTED, true).apply()
            return
        }
        runCatching {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { legacy ->
                legacy.query("study_documents", arrayOf("id", "kind", "name", "content", "page_count", "created_at", "updated_at"), null, null, null, null, null).use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0); val now = System.currentTimeMillis()
                        dao.insertDocument(StudyDocumentEntity(id, cursor.getString(1), cursor.getString(2), cursor.getString(3), cursor.getInt(4), cursor.getLong(5), cursor.getLong(6), SYNC_PENDING))
                        dao.insertPage(StudyPageEntity(id, 1, cursor.getString(3), updatedAt = now))
                    }
                }
                legacy.query("study_notes", arrayOf("content", "updated_at"), "id = 1", null, null, null, null).use { cursor ->
                    if (cursor.moveToFirst()) dao.insertNote(StudyNoteEntity(NOTES_ID, "Workspace notes", cursor.getString(0), updatedAt = cursor.getLong(1)))
                }
                legacy.query("study_sessions", arrayOf("id", "source", "created_at", "updated_at"), null, null, null, null, null).use { cursor ->
                    while (cursor.moveToNext()) dao.insertSession(StudySessionEntity(cursor.getString(0), "${cursor.getString(1)} conversation", cursor.getString(1), cursor.getLong(2), cursor.getLong(3)))
                }
            }
            prefs.edit().putBoolean(LEGACY_IMPORTED, true).apply()
        }
    }

    companion object {
        const val KIND_PDF = com.envisio.astra.study.KIND_PDF
        const val KIND_PHOTO = com.envisio.astra.study.KIND_PHOTO
        const val KIND_SCREEN_SCAN = com.envisio.astra.study.KIND_SCREEN_SCAN
        private const val NOTES_ID = "workspace-notes"
        private const val PREFERENCES = "astra_study_migration"
        private const val LEGACY_IMPORTED = "legacy_sqlite_imported"
        private const val LEGACY_DATABASE = "astra_study.db"
    }
}
