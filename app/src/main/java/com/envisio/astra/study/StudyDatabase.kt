package com.envisio.astra.study

import android.content.Context
import androidx.room.Database
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

@Entity(tableName = "study_documents", indices = [Index("kind"), Index("updatedAt")])
data class StudyDocumentEntity(@PrimaryKey val id: String, val kind: String, val name: String, val content: String = "", val pageCount: Int = 0, val createdAt: Long, val updatedAt: Long, val syncState: String = SYNC_PENDING)

@Entity(tableName = "study_pages", primaryKeys = ["documentId", "pageNumber"], foreignKeys = [ForeignKey(entity = StudyDocumentEntity::class, parentColumns = ["id"], childColumns = ["documentId"], onDelete = ForeignKey.CASCADE)], indices = [Index("documentId")])
data class StudyPageEntity(val documentId: String, val pageNumber: Int, val text: String, val imageUri: String? = null, val updatedAt: Long, val syncState: String = SYNC_PENDING)

@Entity(tableName = "study_notes", indices = [Index("updatedAt")])
data class StudyNoteEntity(@PrimaryKey val id: String, val title: String, val content: String, val documentId: String? = null, val updatedAt: Long, val syncState: String = SYNC_PENDING)

@Entity(tableName = "quizzes", indices = [Index("updatedAt")])
data class QuizEntity(@PrimaryKey val id: String, val title: String, val format: String, val sourceDocumentId: String? = null, val createdAt: Long, val updatedAt: Long, val syncState: String = SYNC_PENDING)

@Entity(tableName = "quiz_questions", primaryKeys = ["quizId", "questionNumber"], foreignKeys = [ForeignKey(entity = QuizEntity::class, parentColumns = ["id"], childColumns = ["quizId"], onDelete = ForeignKey.CASCADE)], indices = [Index("quizId")])
data class QuizQuestionEntity(val quizId: String, val questionNumber: Int, val question: String, val answer: String? = null, val explanation: String? = null, val optionsJson: String? = null, val updatedAt: Long, val syncState: String = SYNC_PENDING)

@Entity(tableName = "conversations", indices = [Index("updatedAt")])
data class ConversationEntity(@PrimaryKey val id: String, val title: String, val source: String, val createdAt: Long, val updatedAt: Long, val syncState: String = SYNC_PENDING)

@Entity(tableName = "conversation_messages", foreignKeys = [ForeignKey(entity = ConversationEntity::class, parentColumns = ["id"], childColumns = ["conversationId"], onDelete = ForeignKey.CASCADE)], indices = [Index("conversationId"), Index("createdAt")])
data class ConversationMessageEntity(@PrimaryKey val id: String, val conversationId: String, val role: String, val content: String, val createdAt: Long, val syncState: String = SYNC_PENDING)

@Entity(tableName = "study_sessions", indices = [Index("updatedAt")])
data class StudySessionEntity(@PrimaryKey val id: String, val title: String, val source: String, val startedAt: Long, val updatedAt: Long, val syncState: String = SYNC_PENDING)

@Dao
interface StudyDao {
    @Query("SELECT * FROM study_documents ORDER BY createdAt ASC") suspend fun documents(): List<StudyDocumentEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertDocument(document: StudyDocumentEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertPage(page: StudyPageEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertNote(note: StudyNoteEntity)
    @Query("SELECT * FROM study_notes WHERE id = :id LIMIT 1") suspend fun note(id: String): StudyNoteEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertQuiz(quiz: QuizEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertQuestion(question: QuizQuestionEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertConversation(conversation: ConversationEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertMessage(message: ConversationMessageEntity)
    @Query("UPDATE conversations SET updatedAt = :updatedAt, syncState = :syncState WHERE id = :id") suspend fun touchConversation(id: String, updatedAt: Long, syncState: String = SYNC_PENDING)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertSession(session: StudySessionEntity)
}

@Database(entities = [StudyDocumentEntity::class, StudyPageEntity::class, StudyNoteEntity::class, QuizEntity::class, QuizQuestionEntity::class, ConversationEntity::class, ConversationMessageEntity::class, StudySessionEntity::class], version = 1, exportSchema = false)
abstract class AstraStudyRoomDatabase : RoomDatabase() {
    abstract fun studyDao(): StudyDao

    companion object {
        @Volatile private var instance: AstraStudyRoomDatabase? = null
        fun create(context: Context): AstraStudyRoomDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AstraStudyRoomDatabase::class.java, "astra_study_room.db").build().also { instance = it }
        }
    }
}

const val SYNC_PENDING = "pending"
const val KIND_PDF = "pdf"
const val KIND_PHOTO = "photo"
const val KIND_SCREEN_SCAN = "screen_scan"
