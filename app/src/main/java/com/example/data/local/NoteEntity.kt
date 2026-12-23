package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notes")
data class NoteEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val title: String = "",
  val content: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
  val isFavourite: Boolean = false,
  val isDailyAffirmation: Boolean = false,
  val isProtected: Boolean = false,
  val encryptedTitle: String? = null,
  val encryptedContent: String? = null,
  val encryptionVersion: Int = 0,
  val wallpaperPath: String? = null,
  val deletedAt: Long? = null,
  val textColorArgb: Int? = null,
  val affirmationFontFamily: String? = null,
  val affirmationAlignment: String? = null,
  val affirmationEnabled: Boolean = true,
)
