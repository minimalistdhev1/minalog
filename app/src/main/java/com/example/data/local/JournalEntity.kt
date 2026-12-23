package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "journals")
data class JournalEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val title: String = "",
  val coverImagePath: String? = null,
  val isProtected: Boolean = false,
  val encryptedMetadata: String? = null,
  val encryptionVersion: Int = 0,
  val lastOpenedPageId: Long? = null,
  val journalType: String = JOURNAL_TYPE_TEXT,
  val spineColorArgb: Int? = null,
  val isFavourite: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
  val deletedAt: Long? = null,
  val textColorArgb: Int? = null,
) {
  companion object {
    const val JOURNAL_TYPE_TEXT = "TEXT"
    const val JOURNAL_TYPE_AUDIO = "AUDIO"
  }
}
