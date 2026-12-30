package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAllNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes ORDER BY isPinned DESC, updatedAt DESC")
    suspend fun getAllNotesOnce(): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    suspend fun getNoteById(id: String): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: NoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotes(notes: List<NoteEntity>)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNoteById(id: String)

    @Query("DELETE FROM notes")
    suspend fun deleteAllNotes()
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY isCompleted ASC, CASE WHEN dueDateEpochDay IS NULL THEN 1 ELSE 0 END ASC, dueDateEpochDay ASC, updatedAt DESC")
    fun observeAllTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks ORDER BY updatedAt DESC")
    suspend fun getAllTasksOnce(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun getTaskById(id: String): TaskEntity?

    @Query("SELECT * FROM tasks WHERE sourceNoteId = :noteId")
    suspend fun getTasksForNote(noteId: String): List<TaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: TaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTasks(tasks: List<TaskEntity>)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTaskById(id: String)

    @Query("DELETE FROM tasks WHERE sourceNoteId = :noteId")
    suspend fun deleteTasksForNote(noteId: String)

    @Query("DELETE FROM tasks")
    suspend fun deleteAllTasks()
}

@Dao
interface MindMapDao {
    @Query("SELECT * FROM mind_map_boards ORDER BY updatedAt DESC")
    fun observeAllBoards(): Flow<List<MindMapBoardEntity>>

    @Query("SELECT * FROM mind_map_boards ORDER BY updatedAt DESC")
    suspend fun getAllBoardsOnce(): List<MindMapBoardEntity>

    @Query("SELECT * FROM mind_map_boards WHERE id = :id LIMIT 1")
    suspend fun getBoardById(id: String): MindMapBoardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBoard(board: MindMapBoardEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBoards(boards: List<MindMapBoardEntity>)

    @Query("DELETE FROM mind_map_boards WHERE id = :id")
    suspend fun deleteBoardById(id: String)

    @Query("DELETE FROM mind_map_boards")
    suspend fun deleteAllBoards()
}

@Dao
interface NoteTemplateDao {
    @Query("SELECT * FROM note_templates ORDER BY createdAt DESC")
    fun observeAllTemplates(): Flow<List<NoteTemplateEntity>>

    @Query("SELECT * FROM note_templates ORDER BY createdAt DESC")
    suspend fun getAllTemplatesOnce(): List<NoteTemplateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplate(template: NoteTemplateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplates(templates: List<NoteTemplateEntity>)

    @Query("DELETE FROM note_templates WHERE id = :id")
    suspend fun deleteTemplateById(id: String)

    @Query("DELETE FROM note_templates")
    suspend fun deleteAllTemplates()
}

@Database(
    entities = [NoteEntity::class, TaskEntity::class, MindMapBoardEntity::class, NoteTemplateEntity::class],
    version = 4,
    exportSchema = false
)
abstract class FolioDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun taskDao(): TaskDao
    abstract fun mindMapDao(): MindMapDao
    abstract fun noteTemplateDao(): NoteTemplateDao

    companion object {
        @Volatile
        private var INSTANCE: FolioDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `mind_map_boards` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `layoutDirectionKey` TEXT NOT NULL,
                        `isAutoLayout` INTEGER NOT NULL,
                        `nodesJson` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `notes` ADD COLUMN `backlinksJson` TEXT NOT NULL DEFAULT '[]'"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `note_templates` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `folder` TEXT NOT NULL,
                        `tagsJson` TEXT NOT NULL,
                        `colorKey` TEXT NOT NULL,
                        `checklistJson` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `repeat` TEXT NOT NULL DEFAULT 'none'")
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `repeatAnchorDay` INTEGER")
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `nextOccurrenceCreated` INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): FolioDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FolioDatabase::class.java,
                    "folio_workspace.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
