package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "journal_pages",
  foreignKeys =
    [
      ForeignKey(
        entity = JournalEntity::class,
        parentColumns = ["id"],
        childColumns = ["journalId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index(value = ["journalId"]), Index(value = ["journalId", "pageNumber"])],
)
data class JournalPageEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val journalId: Long,
  val pageNumber: Int,
  val title: String = "",
  val content: String = "",
  val isProtected: Boolean = false,
  val encryptedTitle: String? = null,
  val encryptedContent: String? = null,
  val encryptionVersion: Int = 0,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)
