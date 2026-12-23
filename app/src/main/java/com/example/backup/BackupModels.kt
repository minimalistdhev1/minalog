package com.example.backup

import com.example.data.local.AudioAttachmentEntity
import com.example.data.local.JournalEntity
import com.example.data.local.JournalPageEntity
import com.example.data.local.NoteEntity
import com.example.data.local.ProtectedRecordEntity
import com.example.security.KdfParams
import com.example.security.PrimaryAuthMethod
import java.io.File

object BackupConstants {
  const val BACKUP_FORMAT_VERSION = 1
  const val BACKUP_FILE_EXTENSION = "mmbackup"
  const val BACKUP_MAGIC = "MMBK"
  const val MANIFEST_ENTRY = "manifest.json"
  const val DATA_ENTRY = "data.json"
  const val MEDIA_PREFIX = "media/"
  const val MEDIA_COVERS_DIR = "media/journal_covers/"
  const val MEDIA_NOTE_WALLPAPERS_DIR = "media/note_wallpapers/"
  const val MEDIA_AUDIO_DIR = "media/audio/"
  const val MEDIA_WALLPAPER_DIR = "media/wallpaper/"
  const val CHUNK_SIZE_BYTES = 64 * 1024
  const val MIN_BACKUP_PASSWORD_LENGTH = 8
}

data class OperationProgress(
  val stageLabel: String,
  val completedUnits: Int,
  val totalUnits: Int,
) {
  val fraction: Float
    get() = if (totalUnits <= 0) 0f else (completedUnits.toFloat() / totalUnits.toFloat()).coerceIn(0f, 1f)
}

data class BackupMediaManifestEntry(
  val archivePath: String,
  val category: String,
  val originalFileName: String,
  val sizeBytes: Long,
  val sha256: String,
)

data class BackupPreferencesPayload(
  val themeMode: String,
  val appFontFamily: String,
  val transparentWallpaperFileName: String? = null,
  val transparentWallpaperVersion: Long = 0L,
  val selectedAffirmationId: Long? = null,
  val lastOpenedJournalId: Long? = null,
  val journalLibraryViewMode: String,
  val homeSortOrder: String = "NEWEST_FIRST",
  val homeViewModes: Map<String, String> = emptyMap(),
  val widgetDefaultsColorPreset: String,
  val widgetDefaultsCustomColorArgb: Int,
  val widgetDefaultsTextSizeSp: Float,
  val widgetDefaultsFontFamily: String,
  val widgetDefaultsLayoutPreset: String,
  val widgetDefaultsAppearanceMode: String,
  val savedCustomTextColorsHex: List<String> = emptyList(),
  val affirmationHeaderTextColorArgb: Int? = null,
  val affirmationHeaderCoverAssetUri: String? = null,
)

data class BackupManifest(
  val formatVersion: Int,
  val appVersionName: String,
  val createdAtEpochMs: Long,
  val dataSha256: String,
  val notesCount: Int,
  val affirmationsCount: Int,
  val favouritesCount: Int,
  val journalsCount: Int,
  val journalPagesCount: Int,
  val coverImagesCount: Int,
  val audioCount: Int,
  val protectedItemsCount: Int,
  val hasTransparentWallpaper: Boolean,
  val skippedMissingMediaCount: Int,
  val mediaEntries: List<BackupMediaManifestEntry>,
)

data class BackupPayloadData(
  val notes: List<NoteEntity>,
  val journals: List<JournalEntity>,
  val pages: List<JournalPageEntity>,
  val audioAttachments: List<AudioAttachmentEntity>,
  val protectedRecords: List<ProtectedRecordEntity>,
  val preferences: BackupPreferencesPayload,
  val coverFileMapByJournalId: Map<Long, String>,
  val audioFileMapByAttachmentId: Map<Long, String>,
  val wallpaperArchivePath: String?,
  val noteWallpaperMapByNoteId: Map<Long, String> = emptyMap(),
)

data class BackupCreateReport(
  val formatVersion: Int,
  val createdAtEpochMs: Long,
  val archiveSizeBytes: Long,
  val notesCount: Int,
  val affirmationsCount: Int,
  val journalsCount: Int,
  val pagesCount: Int,
  val mediaFilesCount: Int,
  val protectedItemsCount: Int,
  val skippedMissingMediaCount: Int,
  val verified: Boolean,
)

data class BackupPreviewSummary(
  val formatVersion: Int,
  val appVersionName: String,
  val createdAtEpochMs: Long,
  val notesCount: Int,
  val affirmationsCount: Int,
  val favouritesCount: Int,
  val journalsCount: Int,
  val pagesCount: Int,
  val coverImagesCount: Int,
  val audioCount: Int,
  val protectedItemsCount: Int,
  val hasWallpaper: Boolean,
  val skippedMissingMediaInBackup: Int,
)

data class RestoredProtectedItemInfo(
  val scope: String,
  val targetId: Long,
  val authMethod: PrimaryAuthMethod,
  val hadBiometricBeforeBackup: Boolean = false,
)

data class RestoreReport(
  val notesRestored: Int,
  val affirmationsRestored: Int,
  val journalsRestored: Int,
  val pagesRestored: Int,
  val coverImagesRestored: Int,
  val audioFilesRestored: Int,
  val protectedItemsRestored: List<RestoredProtectedItemInfo>,
  val skippedMissingMedia: List<String>,
  val biometricBindingsReset: Boolean,
)

class StagedRestoreSession internal constructor(
  internal val workingDir: File,
  val preview: BackupPreviewSummary,
  internal val manifest: BackupManifest,
  internal val payload: BackupPayloadData,
  internal val hadBiometricHints: Map<String, Boolean> = emptyMap(),
) {
  fun cleanup() {
    workingDir.deleteRecursively()
  }
}

data class BackupEnvelopeHeader(
  val formatVersion: Int,
  val kdfParams: KdfParams,
  val salt: ByteArray,
  val chunkSize: Int,
  val rawHeaderBytes: ByteArray,
)

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
  PDF("PDF Document (.pdf)", "pdf", "application/pdf"),
  TXT("Plain Text (.txt)", "txt", "text/plain"),
  MARKDOWN("Markdown (.md)", "md", "text/markdown"),
}

enum class ExportItemKind {
  NOTE,
  AFFIRMATION,
  JOURNAL,
}

data class ExportableItem(
  val kind: ExportItemKind,
  val id: Long,
  val displayTitle: String,
  val updatedAt: Long,
  val isProtected: Boolean,
  val isUnlocked: Boolean,
  val isFavourite: Boolean = false,
  val pageCount: Int = 0,
  val hasCoverImage: Boolean = false,
  val audioCount: Int = 0,
) {
  val selectionKey: String
    get() = "${kind.name}:$id"
}

data class ExportRequest(
  val selectedItems: List<ExportableItem>,
  val documentFormat: ExportFormat,
  val includeCoverImages: Boolean = true,
  val includeAudioRecordings: Boolean = true,
)

data class ExportedFileRecord(
  val fileName: String,
  val mimeType: String,
  val sizeBytes: Long,
  val kindLabel: String,
)

data class ExportReport(
  val exportedFiles: List<ExportedFileRecord>,
  val skippedItems: List<String>,
  val destinationLabel: String,
) {
  val totalFilesCount: Int
    get() = exportedFiles.size
}
