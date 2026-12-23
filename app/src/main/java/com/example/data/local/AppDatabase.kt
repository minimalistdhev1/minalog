package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities =
    [
      NoteEntity::class,
      JournalEntity::class,
      JournalPageEntity::class,
      ProtectedRecordEntity::class,
      AudioAttachmentEntity::class,
    ],
  version = 7,
  exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
  abstract fun noteDao(): NoteDao

  abstract fun journalDao(): JournalDao

  abstract fun securityDao(): SecurityDao

  abstract fun audioAttachmentDao(): AudioAttachmentDao

  abstract fun backupDao(): BackupDao

  companion object {
    const val DATABASE_NAME = "mandms_notes.db"

    val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE notes ADD COLUMN isProtected INTEGER NOT NULL DEFAULT 0"
          )
          db.execSQL("ALTER TABLE notes ADD COLUMN encryptedTitle TEXT")
          db.execSQL("ALTER TABLE notes ADD COLUMN encryptedContent TEXT")
          db.execSQL(
            "ALTER TABLE notes ADD COLUMN encryptionVersion INTEGER NOT NULL DEFAULT 0"
          )

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS journals (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              title TEXT NOT NULL,
              coverImagePath TEXT,
              isProtected INTEGER NOT NULL DEFAULT 0,
              encryptedMetadata TEXT,
              encryptionVersion INTEGER NOT NULL DEFAULT 0,
              lastOpenedPageId INTEGER,
              createdAt INTEGER NOT NULL,
              updatedAt INTEGER NOT NULL
            )
            """
              .trimIndent()
          )

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS journal_pages (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              journalId INTEGER NOT NULL,
              pageNumber INTEGER NOT NULL,
              title TEXT NOT NULL,
              content TEXT NOT NULL,
              isProtected INTEGER NOT NULL DEFAULT 0,
              encryptedTitle TEXT,
              encryptedContent TEXT,
              encryptionVersion INTEGER NOT NULL DEFAULT 0,
              createdAt INTEGER NOT NULL,
              updatedAt INTEGER NOT NULL,
              FOREIGN KEY(journalId) REFERENCES journals(id) ON DELETE CASCADE
            )
            """
              .trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_journal_pages_journalId ON journal_pages(journalId)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_journal_pages_journalId_pageNumber ON journal_pages(journalId, pageNumber)"
          )

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS protected_records (
              recordKey TEXT PRIMARY KEY NOT NULL,
              scope TEXT NOT NULL,
              targetId INTEGER NOT NULL,
              authMethod TEXT NOT NULL,
              kdfAlgorithm TEXT NOT NULL,
              kdfSaltBase64 TEXT NOT NULL,
              kdfIterations INTEGER NOT NULL,
              kdfMemoryKiB INTEGER NOT NULL,
              kdfParallelism INTEGER NOT NULL,
              credentialWrappedDekBase64 TEXT NOT NULL,
              biometricEnabled INTEGER NOT NULL DEFAULT 0,
              biometricWrappedDekBase64 TEXT,
              biometricKeyAlias TEXT,
              hardwareBackedReported INTEGER NOT NULL DEFAULT 0,
              failedAttempts INTEGER NOT NULL DEFAULT 0,
              lockoutUntilEpochMs INTEGER NOT NULL DEFAULT 0,
              updatedAt INTEGER NOT NULL
            )
            """
              .trimIndent()
          )
        }
      }

    val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE journals ADD COLUMN journalType TEXT NOT NULL DEFAULT 'TEXT'"
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS audio_attachments (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              parentScope TEXT NOT NULL,
              parentId INTEGER NOT NULL,
              journalId INTEGER,
              displayName TEXT NOT NULL,
              filePath TEXT NOT NULL,
              durationMs INTEGER NOT NULL DEFAULT 0,
              isProtected INTEGER NOT NULL DEFAULT 0,
              encryptedMetadata TEXT,
              encryptionVersion INTEGER NOT NULL DEFAULT 0,
              createdAt INTEGER NOT NULL,
              updatedAt INTEGER NOT NULL
            )
            """
              .trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_audio_attachments_parentScope_parentId ON audio_attachments(parentScope, parentId)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_audio_attachments_journalId ON audio_attachments(journalId)"
          )
        }
      }

    val MIGRATION_3_4 =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE journals ADD COLUMN spineColorArgb INTEGER DEFAULT NULL")
          db.execSQL(
            """
            UPDATE journals
            SET spineColorArgb = CASE (ABS(id) % 8)
              WHEN 0 THEN -8634643
              WHEN 1 THEN -14326805
              WHEN 2 THEN -15310250
              WHEN 3 THEN -15887192
              WHEN 4 THEN -1419764
              WHEN 5 THEN -2349530
              WHEN 6 THEN -2414727
              ELSE -3503612
            END
            WHERE spineColorArgb IS NULL
            """.trimIndent()
          )
        }
      }

    val MIGRATION_4_5 =
      object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE notes ADD COLUMN wallpaperPath TEXT DEFAULT NULL")
          db.execSQL("ALTER TABLE journals ADD COLUMN isFavourite INTEGER NOT NULL DEFAULT 0")
        }
      }

    val MIGRATION_5_6 =
      object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE protected_records ADD COLUMN recoveryEnabled INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE protected_records ADD COLUMN recoverySaltBase64 TEXT")
          db.execSQL("ALTER TABLE protected_records ADD COLUMN recoveryKdfAlgorithm TEXT")
          db.execSQL("ALTER TABLE protected_records ADD COLUMN recoveryKdfIterations INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE protected_records ADD COLUMN recoveryKdfMemoryKiB INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE protected_records ADD COLUMN recoveryKdfParallelism INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE protected_records ADD COLUMN recoveryWrappedDekBase64 TEXT")
          db.execSQL("ALTER TABLE protected_records ADD COLUMN recoveryFailedAttempts INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE protected_records ADD COLUMN recoveryLockoutUntilEpochMs INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE protected_records ADD COLUMN deviceCredentialEnabled INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE protected_records ADD COLUMN deviceCredentialWrappedDekBase64 TEXT")
          db.execSQL("ALTER TABLE protected_records ADD COLUMN deviceCredentialKeyAlias TEXT")
        }
      }

    val MIGRATION_6_7 =
      object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE notes ADD COLUMN deletedAt INTEGER DEFAULT NULL")
          db.execSQL("ALTER TABLE notes ADD COLUMN textColorArgb INTEGER DEFAULT NULL")
          db.execSQL("ALTER TABLE notes ADD COLUMN affirmationFontFamily TEXT DEFAULT NULL")
          db.execSQL("ALTER TABLE notes ADD COLUMN affirmationAlignment TEXT DEFAULT NULL")
          db.execSQL("ALTER TABLE notes ADD COLUMN affirmationEnabled INTEGER NOT NULL DEFAULT 1")
          db.execSQL("ALTER TABLE journals ADD COLUMN deletedAt INTEGER DEFAULT NULL")
          db.execSQL("ALTER TABLE journals ADD COLUMN textColorArgb INTEGER DEFAULT NULL")
        }
      }

    @Volatile private var instance: AppDatabase? = null

    fun getInstance(context: Context): AppDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DATABASE_NAME,
              )
              .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
              )
              .build()
              .also { instance = it }
        }
    }
  }
}
