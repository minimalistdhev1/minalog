package com.example.backup

import com.example.data.local.AudioAttachmentEntity
import com.example.data.local.JournalEntity
import com.example.data.local.JournalPageEntity
import com.example.data.local.NoteEntity
import com.example.data.local.ProtectedRecordEntity
import org.json.JSONArray
import org.json.JSONObject

object BackupJsonCodec {

  fun encodeManifest(manifest: BackupManifest): String {
    val root = JSONObject()
    root.put("formatVersion", manifest.formatVersion)
    root.put("appVersionName", manifest.appVersionName)
    root.put("createdAtEpochMs", manifest.createdAtEpochMs)
    root.put("dataSha256", manifest.dataSha256)
    root.put("notesCount", manifest.notesCount)
    root.put("affirmationsCount", manifest.affirmationsCount)
    root.put("favouritesCount", manifest.favouritesCount)
    root.put("journalsCount", manifest.journalsCount)
    root.put("journalPagesCount", manifest.journalPagesCount)
    root.put("coverImagesCount", manifest.coverImagesCount)
    root.put("audioCount", manifest.audioCount)
    root.put("protectedItemsCount", manifest.protectedItemsCount)
    root.put("hasTransparentWallpaper", manifest.hasTransparentWallpaper)
    root.put("skippedMissingMediaCount", manifest.skippedMissingMediaCount)

    val mediaArray = JSONArray()
    manifest.mediaEntries.forEach { entry ->
      mediaArray.put(
        JSONObject().apply {
          put("archivePath", entry.archivePath)
          put("category", entry.category)
          put("originalFileName", entry.originalFileName)
          put("sizeBytes", entry.sizeBytes)
          put("sha256", entry.sha256)
        }
      )
    }
    root.put("mediaEntries", mediaArray)
    return root.toString(2)
  }

  fun decodeManifest(rawJson: String): BackupManifest {
    val root = JSONObject(rawJson)
    val version = root.getInt("formatVersion")
    val mediaArray = root.optJSONArray("mediaEntries") ?: JSONArray()
    val mediaEntries =
      buildList(mediaArray.length()) {
        for (i in 0 until mediaArray.length()) {
          val obj = mediaArray.getJSONObject(i)
          add(
            BackupMediaManifestEntry(
              archivePath = obj.getString("archivePath"),
              category = obj.getString("category"),
              originalFileName = obj.getString("originalFileName"),
              sizeBytes = obj.getLong("sizeBytes"),
              sha256 = obj.getString("sha256"),
            )
          )
        }
      }
    return BackupManifest(
      formatVersion = version,
      appVersionName = root.optString("appVersionName", ""),
      createdAtEpochMs = root.getLong("createdAtEpochMs"),
      dataSha256 = root.getString("dataSha256"),
      notesCount = root.optInt("notesCount", 0),
      affirmationsCount = root.optInt("affirmationsCount", 0),
      favouritesCount = root.optInt("favouritesCount", 0),
      journalsCount = root.optInt("journalsCount", 0),
      journalPagesCount = root.optInt("journalPagesCount", 0),
      coverImagesCount = root.optInt("coverImagesCount", 0),
      audioCount = root.optInt("audioCount", 0),
      protectedItemsCount = root.optInt("protectedItemsCount", 0),
      hasTransparentWallpaper = root.optBoolean("hasTransparentWallpaper", false),
      skippedMissingMediaCount = root.optInt("skippedMissingMediaCount", 0),
      mediaEntries = mediaEntries,
    )
  }

  fun encodePayload(
    payload: BackupPayloadData,
    biometricResetHints: Map<String, Boolean>,
  ): String {
    val root = JSONObject()
    root.put("formatVersion", BackupConstants.BACKUP_FORMAT_VERSION)

    val notesArray = JSONArray()
    payload.notes.forEach { note ->
      val noteWallpaperArchivePath = payload.noteWallpaperMapByNoteId[note.id]
      notesArray.put(
        JSONObject().apply {
          put("id", note.id)
          put("title", note.title)
          put("content", note.content)
          put("createdAt", note.createdAt)
          put("updatedAt", note.updatedAt)
          put("isFavourite", note.isFavourite)
          put("isDailyAffirmation", note.isDailyAffirmation)
          put("isProtected", note.isProtected)
          if (note.encryptedTitle != null) put("encryptedTitle", note.encryptedTitle)
          if (note.encryptedContent != null) put("encryptedContent", note.encryptedContent)
          put("encryptionVersion", note.encryptionVersion)
          if (noteWallpaperArchivePath != null) {
            put("wallpaperArchivePath", noteWallpaperArchivePath)
          } else if (note.wallpaperPath?.startsWith("asset://") == true) {
            put("wallpaperAssetUri", note.wallpaperPath)
          }
          if (note.deletedAt != null) put("deletedAt", note.deletedAt)
          if (note.textColorArgb != null) put("textColorArgb", note.textColorArgb)
          if (note.affirmationFontFamily != null) put("affirmationFontFamily", note.affirmationFontFamily)
          if (note.affirmationAlignment != null) put("affirmationAlignment", note.affirmationAlignment)
          put("affirmationEnabled", note.affirmationEnabled)
        }
      )
    }
    root.put("notes", notesArray)

    val journalsArray = JSONArray()
    payload.journals.forEach { journal ->
      val coverArchivePath = payload.coverFileMapByJournalId[journal.id]
      journalsArray.put(
        JSONObject().apply {
          put("id", journal.id)
          put("title", journal.title)
          if (coverArchivePath != null) {
            put("coverArchivePath", coverArchivePath)
          } else if (journal.coverImagePath?.startsWith("asset://") == true) {
            put("coverAssetUri", journal.coverImagePath)
          }
          put("isProtected", journal.isProtected)
          if (journal.encryptedMetadata != null) {
            put("encryptedMetadata", journal.encryptedMetadata)
          }
          put("encryptionVersion", journal.encryptionVersion)
          if (journal.lastOpenedPageId != null) put("lastOpenedPageId", journal.lastOpenedPageId)
          put("journalType", journal.journalType)
          if (journal.spineColorArgb != null) put("spineColorArgb", journal.spineColorArgb)
          put("isFavourite", journal.isFavourite)
          put("createdAt", journal.createdAt)
          put("updatedAt", journal.updatedAt)
          if (journal.deletedAt != null) put("deletedAt", journal.deletedAt)
          if (journal.textColorArgb != null) put("textColorArgb", journal.textColorArgb)
        }
      )
    }
    root.put("journals", journalsArray)

    val pagesArray = JSONArray()
    payload.pages.forEach { page ->
      pagesArray.put(
        JSONObject().apply {
          put("id", page.id)
          put("journalId", page.journalId)
          put("pageNumber", page.pageNumber)
          put("title", page.title)
          put("content", page.content)
          put("isProtected", page.isProtected)
          if (page.encryptedTitle != null) put("encryptedTitle", page.encryptedTitle)
          if (page.encryptedContent != null) put("encryptedContent", page.encryptedContent)
          put("encryptionVersion", page.encryptionVersion)
          put("createdAt", page.createdAt)
          put("updatedAt", page.updatedAt)
        }
      )
    }
    root.put("journalPages", pagesArray)

    val audioArray = JSONArray()
    payload.audioAttachments.forEach { audio ->
      val audioArchivePath = payload.audioFileMapByAttachmentId[audio.id]
      audioArray.put(
        JSONObject().apply {
          put("id", audio.id)
          put("parentScope", audio.parentScope)
          put("parentId", audio.parentId)
          if (audio.journalId != null) put("journalId", audio.journalId)
          put("displayName", audio.displayName)
          if (audioArchivePath != null) put("audioArchivePath", audioArchivePath)
          put("durationMs", audio.durationMs)
          put("isProtected", audio.isProtected)
          if (audio.encryptedMetadata != null) put("encryptedMetadata", audio.encryptedMetadata)
          put("encryptionVersion", audio.encryptionVersion)
          put("createdAt", audio.createdAt)
          put("updatedAt", audio.updatedAt)
        }
      )
    }
    root.put("audioAttachments", audioArray)

    // Strictly omit biometric and device-credential Keystore aliases, wrapped DEKs, and hardware flags;
    // preserve portable Argon2id recovery code wrappers when configured.
    val protectedArray = JSONArray()
    payload.protectedRecords.forEach { rec ->
      protectedArray.put(
        JSONObject().apply {
          put("recordKey", rec.recordKey)
          put("scope", rec.scope)
          put("targetId", rec.targetId)
          put("authMethod", rec.authMethod)
          put("kdfAlgorithm", rec.kdfAlgorithm)
          put("kdfSaltBase64", rec.kdfSaltBase64)
          put("kdfIterations", rec.kdfIterations)
          put("kdfMemoryKiB", rec.kdfMemoryKiB)
          put("kdfParallelism", rec.kdfParallelism)
          put("credentialWrappedDekBase64", rec.credentialWrappedDekBase64)
          put("hadBiometricBeforeBackup", biometricResetHints[rec.recordKey] ?: false)
          put("recoveryEnabled", rec.recoveryEnabled)
          if (rec.recoveryEnabled && rec.recoveryWrappedDekBase64 != null && rec.recoverySaltBase64 != null) {
            put("recoverySaltBase64", rec.recoverySaltBase64)
            put("recoveryKdfAlgorithm", rec.recoveryKdfAlgorithm ?: "ARGON2ID_V1")
            put("recoveryKdfIterations", rec.recoveryKdfIterations)
            put("recoveryKdfMemoryKiB", rec.recoveryKdfMemoryKiB)
            put("recoveryKdfParallelism", rec.recoveryKdfParallelism)
            put("recoveryWrappedDekBase64", rec.recoveryWrappedDekBase64)
          }
          put("updatedAt", rec.updatedAt)
        }
      )
    }
    root.put("protectedRecords", protectedArray)

    val prefs = payload.preferences
    root.put(
      "preferences",
      JSONObject().apply {
        put("themeMode", prefs.themeMode)
        put("appFontFamily", prefs.appFontFamily)
        if (prefs.transparentWallpaperFileName != null) {
          put("transparentWallpaperFileName", prefs.transparentWallpaperFileName)
        }
        if (payload.wallpaperArchivePath != null) {
          put("wallpaperArchivePath", payload.wallpaperArchivePath)
        }
        put("transparentWallpaperVersion", prefs.transparentWallpaperVersion)
        if (prefs.selectedAffirmationId != null) {
          put("selectedAffirmationId", prefs.selectedAffirmationId)
        }
        if (prefs.lastOpenedJournalId != null) {
          put("lastOpenedJournalId", prefs.lastOpenedJournalId)
        }
        put("journalLibraryViewMode", prefs.journalLibraryViewMode)
        put("homeSortOrder", prefs.homeSortOrder)
        if (prefs.homeViewModes.isNotEmpty()) {
          put(
            "homeViewModes",
            JSONObject().apply {
              prefs.homeViewModes.forEach { (k, v) -> put(k, v) }
            },
          )
        }
        put("widgetDefaultsColorPreset", prefs.widgetDefaultsColorPreset)
        put("widgetDefaultsCustomColorArgb", prefs.widgetDefaultsCustomColorArgb)
        put("widgetDefaultsTextSizeSp", prefs.widgetDefaultsTextSizeSp.toDouble())
        put("widgetDefaultsFontFamily", prefs.widgetDefaultsFontFamily)
        put("widgetDefaultsLayoutPreset", prefs.widgetDefaultsLayoutPreset)
        put("widgetDefaultsAppearanceMode", prefs.widgetDefaultsAppearanceMode)
        if (prefs.savedCustomTextColorsHex.isNotEmpty()) {
          put("savedCustomTextColorsHex", JSONArray(prefs.savedCustomTextColorsHex))
        }
        if (prefs.affirmationHeaderTextColorArgb != null) {
          put("affirmationHeaderTextColorArgb", prefs.affirmationHeaderTextColorArgb)
        }
        if (!prefs.affirmationHeaderCoverAssetUri.isNullOrBlank()) {
          put("affirmationHeaderCoverAssetUri", prefs.affirmationHeaderCoverAssetUri)
        }
      },
    )

    return root.toString()
  }

  data class DecodedPayload(
    val payload: BackupPayloadData,
    val hadBiometricHints: Map<String, Boolean>,
  )

  fun decodePayload(rawJson: String): DecodedPayload {
    val root = JSONObject(rawJson)
    val noteWallpaperMap = mutableMapOf<Long, String>()
    val notesArr = root.optJSONArray("notes") ?: JSONArray()
    val notes =
      buildList(notesArr.length()) {
        for (i in 0 until notesArr.length()) {
          val obj = notesArr.getJSONObject(i)
          val id = obj.getLong("id")
          obj.optNullableString("wallpaperArchivePath")?.let { noteWallpaperMap[id] = it }
          add(
            NoteEntity(
              id = id,
              title = obj.optString("title", ""),
              content = obj.optString("content", ""),
              createdAt = obj.getLong("createdAt"),
              updatedAt = obj.getLong("updatedAt"),
              isFavourite = obj.optBoolean("isFavourite", false),
              isDailyAffirmation = obj.optBoolean("isDailyAffirmation", false),
              isProtected = obj.optBoolean("isProtected", false),
              encryptedTitle = obj.optNullableString("encryptedTitle"),
              encryptedContent = obj.optNullableString("encryptedContent"),
              encryptionVersion = obj.optInt("encryptionVersion", 0),
              wallpaperPath = obj.optNullableString("wallpaperAssetUri"),
              deletedAt = obj.optNullableLong("deletedAt"),
              textColorArgb = obj.optNullableInt("textColorArgb"),
              affirmationFontFamily = obj.optNullableString("affirmationFontFamily"),
              affirmationAlignment = obj.optNullableString("affirmationAlignment"),
              affirmationEnabled = obj.optBoolean("affirmationEnabled", true),
            )
          )
        }
      }

    val coverMap = mutableMapOf<Long, String>()
    val journalsArr = root.optJSONArray("journals") ?: JSONArray()
    val journals =
      buildList(journalsArr.length()) {
        for (i in 0 until journalsArr.length()) {
          val obj = journalsArr.getJSONObject(i)
          val id = obj.getLong("id")
          obj.optNullableString("coverArchivePath")?.let { coverMap[id] = it }
          val lastPage =
            if (obj.has("lastOpenedPageId") && !obj.isNull("lastOpenedPageId")) {
              obj.getLong("lastOpenedPageId")
            } else null
          val spineColor =
            if (obj.has("spineColorArgb") && !obj.isNull("spineColorArgb")) {
              obj.getInt("spineColorArgb")
            } else null
          add(
            JournalEntity(
              id = id,
              title = obj.optString("title", ""),
              coverImagePath = obj.optNullableString("coverAssetUri"),
              isProtected = obj.optBoolean("isProtected", false),
              encryptedMetadata = obj.optNullableString("encryptedMetadata"),
              encryptionVersion = obj.optInt("encryptionVersion", 0),
              lastOpenedPageId = lastPage,
              journalType = obj.optString("journalType", JournalEntity.JOURNAL_TYPE_TEXT),
              spineColorArgb = spineColor,
              isFavourite = obj.optBoolean("isFavourite", false),
              createdAt = obj.getLong("createdAt"),
              updatedAt = obj.getLong("updatedAt"),
              deletedAt = obj.optNullableLong("deletedAt"),
              textColorArgb = obj.optNullableInt("textColorArgb"),
            )
          )
        }
      }

    val pagesArr = root.optJSONArray("journalPages") ?: JSONArray()
    val pages =
      buildList(pagesArr.length()) {
        for (i in 0 until pagesArr.length()) {
          val obj = pagesArr.getJSONObject(i)
          add(
            JournalPageEntity(
              id = obj.getLong("id"),
              journalId = obj.getLong("journalId"),
              pageNumber = obj.getInt("pageNumber"),
              title = obj.optString("title", ""),
              content = obj.optString("content", ""),
              isProtected = obj.optBoolean("isProtected", false),
              encryptedTitle = obj.optNullableString("encryptedTitle"),
              encryptedContent = obj.optNullableString("encryptedContent"),
              encryptionVersion = obj.optInt("encryptionVersion", 0),
              createdAt = obj.getLong("createdAt"),
              updatedAt = obj.getLong("updatedAt"),
            )
          )
        }
      }

    val audioMap = mutableMapOf<Long, String>()
    val audioArr = root.optJSONArray("audioAttachments") ?: JSONArray()
    val audio =
      buildList(audioArr.length()) {
        for (i in 0 until audioArr.length()) {
          val obj = audioArr.getJSONObject(i)
          val id = obj.getLong("id")
          obj.optNullableString("audioArchivePath")?.let { audioMap[id] = it }
          val jId =
            if (obj.has("journalId") && !obj.isNull("journalId")) {
              obj.getLong("journalId")
            } else null
          add(
            AudioAttachmentEntity(
              id = id,
              parentScope = obj.getString("parentScope"),
              parentId = obj.getLong("parentId"),
              journalId = jId,
              displayName = obj.optString("displayName", ""),
              filePath = "",
              durationMs = obj.optLong("durationMs", 0L),
              isProtected = obj.optBoolean("isProtected", false),
              encryptedMetadata = obj.optNullableString("encryptedMetadata"),
              encryptionVersion = obj.optInt("encryptionVersion", 0),
              createdAt = obj.getLong("createdAt"),
              updatedAt = obj.getLong("updatedAt"),
            )
          )
        }
      }

    val bioHints = mutableMapOf<String, Boolean>()
    val protectedArr = root.optJSONArray("protectedRecords") ?: JSONArray()
    val protectedRecords =
      buildList(protectedArr.length()) {
        for (i in 0 until protectedArr.length()) {
          val obj = protectedArr.getJSONObject(i)
          val recordKey = obj.getString("recordKey")
          bioHints[recordKey] = obj.optBoolean("hadBiometricBeforeBackup", false)
          val recEnabled = obj.optBoolean("recoveryEnabled", false)
          val recSalt = obj.optNullableString("recoverySaltBase64")
          val recWrapped = obj.optNullableString("recoveryWrappedDekBase64")
          add(
            ProtectedRecordEntity(
              recordKey = recordKey,
              scope = obj.getString("scope"),
              targetId = obj.getLong("targetId"),
              authMethod = obj.getString("authMethod"),
              kdfAlgorithm = obj.getString("kdfAlgorithm"),
              kdfSaltBase64 = obj.getString("kdfSaltBase64"),
              kdfIterations = obj.getInt("kdfIterations"),
              kdfMemoryKiB = obj.getInt("kdfMemoryKiB"),
              kdfParallelism = obj.getInt("kdfParallelism"),
              credentialWrappedDekBase64 = obj.getString("credentialWrappedDekBase64"),
              biometricEnabled = false,
              biometricWrappedDekBase64 = null,
              biometricKeyAlias = null,
              hardwareBackedReported = false,
              failedAttempts = 0,
              lockoutUntilEpochMs = 0L,
              recoveryEnabled = recEnabled && recSalt != null && recWrapped != null,
              recoverySaltBase64 = recSalt,
              recoveryKdfAlgorithm = obj.optNullableString("recoveryKdfAlgorithm"),
              recoveryKdfIterations = obj.optInt("recoveryKdfIterations", 0),
              recoveryKdfMemoryKiB = obj.optInt("recoveryKdfMemoryKiB", 0),
              recoveryKdfParallelism = obj.optInt("recoveryKdfParallelism", 0),
              recoveryWrappedDekBase64 = recWrapped,
              recoveryFailedAttempts = 0,
              recoveryLockoutUntilEpochMs = 0L,
              deviceCredentialEnabled = false,
              deviceCredentialWrappedDekBase64 = null,
              deviceCredentialKeyAlias = null,
              updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
            )
          )
        }
      }

    val prefsObj = root.getJSONObject("preferences")
    val selectedAffId =
      if (prefsObj.has("selectedAffirmationId") && !prefsObj.isNull("selectedAffirmationId")) {
        prefsObj.getLong("selectedAffirmationId")
      } else null
    val lastJournalId =
      if (prefsObj.has("lastOpenedJournalId") && !prefsObj.isNull("lastOpenedJournalId")) {
        prefsObj.getLong("lastOpenedJournalId")
      } else null

    val homeViewModesObj = prefsObj.optJSONObject("homeViewModes")
    val homeViewModes =
      buildMap {
        if (homeViewModesObj != null) {
          val keys = homeViewModesObj.keys()
          while (keys.hasNext()) {
            val k = keys.next()
            val v = homeViewModesObj.optString(k, "")
            if (v.isNotBlank()) put(k, v)
          }
        }
      }

    val prefs =
      BackupPreferencesPayload(
        themeMode = prefsObj.optString("themeMode", "LIGHT"),
        appFontFamily = prefsObj.optString("appFontFamily", "SERIF"),
        transparentWallpaperFileName = prefsObj.optNullableString("transparentWallpaperFileName"),
        transparentWallpaperVersion = prefsObj.optLong("transparentWallpaperVersion", 0L),
        selectedAffirmationId = selectedAffId,
        lastOpenedJournalId = lastJournalId,
        journalLibraryViewMode = prefsObj.optString("journalLibraryViewMode", "LIST"),
        homeSortOrder = prefsObj.optString("homeSortOrder", "NEWEST_FIRST"),
        homeViewModes = homeViewModes,
        widgetDefaultsColorPreset = prefsObj.optString("widgetDefaultsColorPreset", "WHITE"),
        widgetDefaultsCustomColorArgb = prefsObj.optInt("widgetDefaultsCustomColorArgb", -1),
        widgetDefaultsTextSizeSp = prefsObj.optDouble("widgetDefaultsTextSizeSp", 17.0).toFloat(),
        widgetDefaultsFontFamily = prefsObj.optString("widgetDefaultsFontFamily", "SERIF"),
        widgetDefaultsLayoutPreset = prefsObj.optString("widgetDefaultsLayoutPreset", "DEFAULT"),
        widgetDefaultsAppearanceMode =
          prefsObj.optString("widgetDefaultsAppearanceMode", "NO_BACKGROUND"),
        savedCustomTextColorsHex =
          prefsObj.optJSONArray("savedCustomTextColorsHex")?.let { arr ->
            List(arr.length()) { idx -> arr.optString(idx, "") }.filter { it.isNotBlank() }
          } ?: emptyList(),
        affirmationHeaderTextColorArgb =
          prefsObj.optNullableInt("affirmationHeaderTextColorArgb"),
        affirmationHeaderCoverAssetUri =
          prefsObj.optNullableString("affirmationHeaderCoverAssetUri"),
      )

    return DecodedPayload(
      payload =
        BackupPayloadData(
          notes = notes,
          journals = journals,
          pages = pages,
          audioAttachments = audio,
          protectedRecords = protectedRecords,
          preferences = prefs,
          coverFileMapByJournalId = coverMap,
          audioFileMapByAttachmentId = audioMap,
          wallpaperArchivePath = prefsObj.optNullableString("wallpaperArchivePath"),
          noteWallpaperMapByNoteId = noteWallpaperMap,
        ),
      hadBiometricHints = bioHints,
    )
  }

  private fun JSONObject.optNullableString(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return optString(key, "").takeIf { it.isNotBlank() }
  }

  private fun JSONObject.optNullableLong(key: String): Long? {
    if (!has(key) || isNull(key)) return null
    return optLong(key)
  }

  private fun JSONObject.optNullableInt(key: String): Int? {
    if (!has(key) || isNull(key)) return null
    return optInt(key)
  }
}
