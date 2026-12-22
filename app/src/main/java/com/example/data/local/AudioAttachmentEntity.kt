package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "audio_attachments",
  indices =
    [
      Index(value = ["parentScope", "parentId"]),
      Index(value = ["journalId"]),
    ],
)
data class AudioAttachmentEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val parentScope: String,
  val parentId: Long,
  val journalId: Long? = null,
  val displayName: String = "",
  val filePath: String = "",
  val durationMs: Long = 0L,
  val isProtected: Boolean = false,
  val encryptedMetadata: String? = null,
  val encryptionVersion: Int = 0,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
) {
  companion object {
    const val SCOPE_NOTE = "NOTE"
    const val SCOPE_JOURNAL_PAGE = "JOURNAL_PAGE"
  }
}
