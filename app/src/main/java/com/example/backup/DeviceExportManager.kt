package com.example.backup

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.StatFs
import android.provider.DocumentsContract
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.audio.AudioStorageHelper
import com.example.data.local.AudioAttachmentEntity
import com.example.data.local.BackupDao
import com.example.data.local.JournalEntity
import com.example.data.local.JournalPageEntity
import com.example.data.local.NoteEntity
import com.example.security.ProtectedContentSecurityManager
import com.example.security.ProtectedScope
import com.example.ui.util.LocalImageStorageHelper
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.CancellationException
import kotlin.math.min
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface ExportDestinationWriter {
  val destinationLabel: String

  fun listExistingNames(): Set<String>

  fun createAndWrite(
    fileName: String,
    mimeType: String,
    writer: (OutputStream) -> Unit,
  ): Long
}

class FileDirectoryExportWriter(private val directory: File) : ExportDestinationWriter {
  override val destinationLabel: String = directory.name.ifBlank { directory.absolutePath }

  override fun listExistingNames(): Set<String> {
    if (!directory.exists() || !directory.isDirectory) return emptySet()
    return directory.list()?.toSet().orEmpty()
  }

  override fun createAndWrite(
    fileName: String,
    mimeType: String,
    writer: (OutputStream) -> Unit,
  ): Long {
    directory.mkdirs()
    val target = File(directory, fileName)
    if (target.exists()) {
      throw IOException("Refusing to overwrite existing file: $fileName")
    }
    val temp = File(directory, ".export_${System.nanoTime()}_$fileName.tmp")
    var committed = false
    return try {
      FileOutputStream(temp).use { fos ->
        writer(fos)
        fos.flush()
        runCatching { fos.fd.sync() }
      }
      if (!temp.renameTo(target)) {
        temp.copyTo(target, overwrite = false)
        temp.delete()
      }
      committed = true
      target.length()
    } finally {
      if (!committed) {
        runCatching { if (temp.exists()) temp.delete() }
        runCatching { if (target.exists()) target.delete() }
      }
    }
  }
}

class SafTreeExportWriter(
  private val context: Context,
  private val treeUri: Uri,
) : ExportDestinationWriter {
  private val resolver = context.applicationContext.contentResolver
  private val treeDocId: String = DocumentsContract.getTreeDocumentId(treeUri)
  private val parentDocUri: Uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)

  override val destinationLabel: String by lazy {
    val queriedName =
      runCatching {
          resolver.query(
            parentDocUri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null,
          )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
          }
        }
        .getOrNull()
    queriedName?.takeIf { it.isNotBlank() } ?: "Selected device folder"
  }

  override fun listExistingNames(): Set<String> {
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
    val names = mutableSetOf<String>()
    runCatching {
      resolver.query(
        childrenUri,
        arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
        null,
        null,
        null,
      )?.use { cursor ->
        while (cursor.moveToNext()) {
          cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { names.add(it) }
        }
      }
    }
    return names
  }

  override fun createAndWrite(
    fileName: String,
    mimeType: String,
    writer: (OutputStream) -> Unit,
  ): Long {
    val createdUri =
      DocumentsContract.createDocument(resolver, parentDocUri, mimeType, fileName)
        ?: throw IOException("Unable to create $fileName in the selected folder.")
    var success = false
    return try {
      val stream =
        resolver.openOutputStream(createdUri, "w")
          ?: resolver.openOutputStream(createdUri)
          ?: throw IOException("Unable to open output stream for $fileName.")
      val counting = CountingOutputStream(stream)
      counting.use { out ->
        writer(out)
        out.flush()
      }
      success = true
      counting.bytesWritten
    } finally {
      if (!success) {
        runCatching { DocumentsContract.deleteDocument(resolver, createdUri) }
      }
    }
  }
}

private class CountingOutputStream(private val delegate: OutputStream) : OutputStream() {
  var bytesWritten: Long = 0L
    private set

  override fun write(b: Int) {
    delegate.write(b)
    bytesWritten++
  }

  override fun write(b: ByteArray, off: Int, len: Int) {
    delegate.write(b, off, len)
    bytesWritten += len
  }

  override fun flush() = delegate.flush()

  override fun close() = delegate.close()
}

class DeviceExportManager(
  private val context: Context,
  private val backupDao: BackupDao,
  private val securityManager: ProtectedContentSecurityManager,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val appContext = context.applicationContext

  suspend fun loadExportableCatalog(): List<ExportableItem> =
    withContext(ioDispatcher) {
      val notes = backupDao.getAllNotesOnce()
      val journals = backupDao.getAllJournalsOnce()
      val pages = backupDao.getAllPagesOnce().groupBy { it.journalId }
      val audio = backupDao.getAllAudioOnce()
      val noteAudioMap =
        audio.filter { it.parentScope == AudioAttachmentEntity.SCOPE_NOTE }.groupBy { it.parentId }
      val journalAudioMap = audio.filter { it.journalId != null }.groupBy { it.journalId!! }

      val noteItems =
        notes.map { note ->
          val unlocked =
            !note.isProtected || securityManager.isItemUnlocked(ProtectedScope.NOTE, note.id)
          val title =
            when {
              note.isProtected && !unlocked ->
                if (note.isDailyAffirmation) "Protected Affirmation" else "Protected Note"
              note.isProtected ->
                securityManager
                  .decryptNote(note.id, note.encryptedTitle, note.encryptedContent)
                  .getOrNull()
                  ?.title
                  ?.ifBlank { null }
                  ?: if (note.isDailyAffirmation) "Saved Affirmation" else "Untitled Note"
              else ->
                note.title.ifBlank {
                  if (note.isDailyAffirmation) {
                    note.content.lineSequence().firstOrNull()?.take(42)?.ifBlank { null }
                      ?: "Saved Affirmation"
                  } else {
                    "Untitled Note"
                  }
                }
            }
          ExportableItem(
            kind = if (note.isDailyAffirmation) ExportItemKind.AFFIRMATION else ExportItemKind.NOTE,
            id = note.id,
            displayTitle = title,
            updatedAt = note.updatedAt,
            isProtected = note.isProtected,
            isUnlocked = unlocked,
            isFavourite = note.isFavourite,
            audioCount = if (unlocked) noteAudioMap[note.id]?.size ?: 0 else 0,
          )
        }

      val journalItems =
        journals.map { journal ->
          val unlocked =
            !journal.isProtected ||
              securityManager.isItemUnlocked(ProtectedScope.JOURNAL, journal.id)
          val decryptedMeta =
            if (!journal.isProtected) {
              journal.title.ifBlank { "My Journal" } to journal.coverImagePath
            } else if (unlocked) {
              val meta = securityManager.decryptJournalMetadata(journal).getOrNull()
              (meta?.title?.ifBlank { "My Journal" } ?: "My Journal") to meta?.coverImagePath
            } else {
              "Protected Journal" to null
            }
          val coverFile =
            if (unlocked && !decryptedMeta.second.isNullOrBlank()) {
              LocalImageStorageHelper.resolveReadableImageFile(decryptedMeta.second, appContext)
            } else null

          ExportableItem(
            kind = ExportItemKind.JOURNAL,
            id = journal.id,
            displayTitle = decryptedMeta.first,
            updatedAt = journal.updatedAt,
            isProtected = journal.isProtected,
            isUnlocked = unlocked,
            pageCount = pages[journal.id]?.size ?: 0,
            hasCoverImage = coverFile != null,
            audioCount = if (unlocked) journalAudioMap[journal.id]?.size ?: 0 else 0,
          )
        }

      (noteItems + journalItems).sortedByDescending { it.updatedAt }
    }

  suspend fun exportSingleDocumentToUri(
    item: ExportableItem,
    format: ExportFormat,
    destUri: Uri,
    isCancelled: () -> Boolean = { false },
    onProgress: (OperationProgress) -> Unit = {},
  ): Result<ExportReport> =
    withContext(ioDispatcher) {
      runCatching {
        checkNotCancelled(isCancelled)
        onProgress(OperationProgress("Preparing ${item.displayTitle}…", 1, 3))
        ensureMinimumStorage(1L * 1024L * 1024L)

        val resolved = resolveSingleExportContent(item)
        onProgress(OperationProgress("Writing ${format.label}…", 2, 3))

        val outStream =
          appContext.contentResolver.openOutputStream(destUri, "w")
            ?: appContext.contentResolver.openOutputStream(destUri)
            ?: throw IOException("Unable to open selected export destination.")
        val counting = CountingOutputStream(outStream)
        counting.use { stream ->
          writeResolvedDocument(resolved, format, stream)
          stream.flush()
        }
        onProgress(OperationProgress("Export complete", 3, 3))
        val finalName = suggestSingleFileName(resolved.title, format.extension)
        ExportReport(
          exportedFiles =
            listOf(
              ExportedFileRecord(
                fileName = finalName,
                mimeType = format.mimeType,
                sizeBytes = counting.bytesWritten,
                kindLabel = resolved.kindLabel,
              )
            ),
          skippedItems = emptyList(),
          destinationLabel = "Selected file",
        )
      }
    }

  suspend fun exportToDestination(
    request: ExportRequest,
    destinationWriter: ExportDestinationWriter,
    isCancelled: () -> Boolean = { false },
    onProgress: (OperationProgress) -> Unit = {},
  ): Result<ExportReport> =
    withContext(ioDispatcher) {
      runCatching {
        require(request.selectedItems.isNotEmpty()) {
          "Select at least one note, affirmation, or journal to export."
        }
        ensureMinimumStorage(2L * 1024L * 1024L)

        val usedNames = destinationWriter.listExistingNames().toMutableSet()
        val exported = mutableListOf<ExportedFileRecord>()
        val skipped = mutableListOf<String>()
        val total = request.selectedItems.size

        request.selectedItems.forEachIndexed { index, item ->
          checkNotCancelled(isCancelled)
          onProgress(
            OperationProgress("Exporting ${item.displayTitle}…", index, total)
          )

          val resolved = resolveSingleExportContent(item)
          val docFileName = allocateUniqueFileName(resolved.title, request.documentFormat.extension, usedNames)
          val writtenBytes =
            destinationWriter.createAndWrite(docFileName, request.documentFormat.mimeType) { out ->
              writeResolvedDocument(resolved, request.documentFormat, out)
            }
          exported.add(
            ExportedFileRecord(
              fileName = docFileName,
              mimeType = request.documentFormat.mimeType,
              sizeBytes = writtenBytes,
              kindLabel = resolved.kindLabel,
            )
          )

          if (request.includeCoverImages && resolved.coverImageFile != null) {
            val coverFile = resolved.coverImageFile
            if (coverFile.exists() && coverFile.isFile) {
              val ext = coverFile.extension.lowercase().ifBlank { "jpg" }
              val mime =
                when (ext) {
                  "png" -> "image/png"
                  "webp" -> "image/webp"
                  else -> "image/jpeg"
                }
              val coverOutName = allocateUniqueFileName("${resolved.title} - Cover", ext, usedNames)
              val coverBytes =
                destinationWriter.createAndWrite(coverOutName, mime) { out ->
                  FileInputStream(coverFile).buffered().use { src -> src.copyTo(out) }
                }
              exported.add(
                ExportedFileRecord(
                  fileName = coverOutName,
                  mimeType = mime,
                  sizeBytes = coverBytes,
                  kindLabel = "Cover Image",
                )
              )
            }
          }

          if (request.includeAudioRecordings) {
            resolved.audioAttachments.forEachIndexed { aIdx, att ->
              checkNotCancelled(isCancelled)
              val audioExported =
                exportSingleAudioAttachment(
                  attachment = att,
                  parentScope = resolved.securityScope,
                  parentTargetId = resolved.targetId,
                  parentTitle = resolved.title,
                  index = aIdx + 1,
                  usedNames = usedNames,
                  writer = destinationWriter,
                )
              if (audioExported != null) {
                exported.add(audioExported)
              } else {
                skipped.add("${resolved.title} audio #${aIdx + 1} (file missing)")
              }
            }
          }
        }

        onProgress(OperationProgress("Export complete", total, total))
        ExportReport(
          exportedFiles = exported,
          skippedItems = skipped,
          destinationLabel = destinationWriter.destinationLabel,
        )
      }
    }

  private data class ResolvedPage(
    val pageNumber: Int,
    val title: String,
    val content: String,
    val updatedAt: Long,
  )

  private data class ResolvedExportContent(
    val targetId: Long,
    val securityScope: ProtectedScope,
    val kindLabel: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val isFavourite: Boolean,
    val bodyText: String,
    val pages: List<ResolvedPage>,
    val coverImageFile: File?,
    val audioAttachments: List<AudioAttachmentEntity>,
  )

  private suspend fun resolveSingleExportContent(item: ExportableItem): ResolvedExportContent {
    return when (item.kind) {
      ExportItemKind.NOTE, ExportItemKind.AFFIRMATION -> {
        val note =
          backupDao.getAllNotesOnce().firstOrNull { it.id == item.id }
            ?: throw IllegalStateException("Note no longer exists.")
        if (note.isProtected && !securityManager.isItemUnlocked(ProtectedScope.NOTE, note.id)) {
          throw SecurityException("Unlock \"${item.displayTitle}\" before exporting.")
        }
        val (title, content) =
          if (note.isProtected) {
            val dec =
              securityManager
                .decryptNote(note.id, note.encryptedTitle, note.encryptedContent)
                .getOrThrow()
            dec.title to dec.content
          } else {
            note.title to note.content
          }
        val effectiveTitle =
          title.ifBlank { if (note.isDailyAffirmation) "Daily Affirmation" else "Untitled Note" }
        val audio =
          backupDao
            .getAllAudioOnce()
            .filter { it.parentScope == AudioAttachmentEntity.SCOPE_NOTE && it.parentId == note.id }

        ResolvedExportContent(
          targetId = note.id,
          securityScope = ProtectedScope.NOTE,
          kindLabel = if (note.isDailyAffirmation) "Daily Affirmation" else "Note",
          title = effectiveTitle,
          createdAt = note.createdAt,
          updatedAt = note.updatedAt,
          isFavourite = note.isFavourite,
          bodyText = content,
          pages = emptyList(),
          coverImageFile = null,
          audioAttachments = audio,
        )
      }

      ExportItemKind.JOURNAL -> {
        val journal =
          backupDao.getAllJournalsOnce().firstOrNull { it.id == item.id }
            ?: throw IllegalStateException("Journal no longer exists.")
        if (
          journal.isProtected &&
            !securityManager.isItemUnlocked(ProtectedScope.JOURNAL, journal.id)
        ) {
          throw SecurityException("Unlock \"${item.displayTitle}\" before exporting.")
        }
        val (title, coverPath) =
          if (journal.isProtected) {
            val meta = securityManager.decryptJournalMetadata(journal).getOrThrow()
            meta.title.ifBlank { "My Journal" } to meta.coverImagePath
          } else {
            journal.title.ifBlank { "My Journal" } to journal.coverImagePath
          }

        val rawPages =
          backupDao
            .getAllPagesOnce()
            .filter { it.journalId == journal.id }
            .sortedBy { it.pageNumber }

        val resolvedPages =
          rawPages.map { page ->
            val dec =
              if (journal.isProtected || page.isProtected) {
                securityManager.decryptJournalPage(journal.id, page).getOrThrow()
              } else {
                com.example.security.DecryptedJournalPageContent(page.title, page.content)
              }
            ResolvedPage(
              pageNumber = page.pageNumber,
              title = dec.title,
              content = dec.content,
              updatedAt = page.updatedAt,
            )
          }

        val coverFile =
          LocalImageStorageHelper.resolveReadableImageFile(coverPath, appContext)
            ?: resolveProtectedJournalCoverFallback(journal)

        val audio = backupDao.getAllAudioOnce().filter { it.journalId == journal.id }

        ResolvedExportContent(
          targetId = journal.id,
          securityScope = ProtectedScope.JOURNAL,
          kindLabel =
            if (journal.journalType == JournalEntity.JOURNAL_TYPE_AUDIO) "Audio Journal"
            else "Journal",
          title = title,
          createdAt = journal.createdAt,
          updatedAt = journal.updatedAt,
          isFavourite = journal.isFavourite,
          bodyText = "",
          pages = resolvedPages,
          coverImageFile = coverFile,
          audioAttachments = audio,
        )
      }
    }
  }

  private fun exportSingleAudioAttachment(
    attachment: AudioAttachmentEntity,
    parentScope: ProtectedScope,
    parentTargetId: Long,
    parentTitle: String,
    index: Int,
    usedNames: MutableSet<String>,
    writer: ExportDestinationWriter,
  ): ExportedFileRecord? {
    val labelBase =
      if (attachment.isProtected) {
        securityManager
          .decryptAudioMetadata(parentScope, parentTargetId, attachment)
          .getOrNull()
          ?.displayName
          ?.ifBlank { null } ?: "Recording $index"
      } else {
        attachment.displayName.ifBlank { "Recording $index" }
      }
    val fileName = allocateUniqueFileName("$parentTitle - $labelBase", "m4a", usedNames)
    return if (attachment.isProtected) {
      val plainBytes =
        securityManager.decryptAudioBytes(parentScope, parentTargetId, attachment).getOrNull()
          ?: return null
      try {
        val written =
          writer.createAndWrite(fileName, "audio/mp4") { out ->
            out.write(plainBytes)
          }
        ExportedFileRecord(
          fileName = fileName,
          mimeType = "audio/mp4",
          sizeBytes = written,
          kindLabel = "Audio Recording",
        )
      } finally {
        plainBytes.fill(0)
      }
    } else {
      val srcFile = resolvePlainAudioFile(attachment) ?: return null
      val written =
        writer.createAndWrite(fileName, "audio/mp4") { out ->
          FileInputStream(srcFile).buffered().use { src -> src.copyTo(out) }
        }
      ExportedFileRecord(
        fileName = fileName,
        mimeType = "audio/mp4",
        sizeBytes = written,
        kindLabel = "Audio Recording",
      )
    }
  }

  private fun writeResolvedDocument(
    item: ResolvedExportContent,
    format: ExportFormat,
    output: OutputStream,
  ) {
    when (format) {
      ExportFormat.TXT -> output.write(formatAsPlainText(item).toByteArray(StandardCharsets.UTF_8))
      ExportFormat.MARKDOWN ->
        output.write(formatAsMarkdown(item).toByteArray(StandardCharsets.UTF_8))
      ExportFormat.PDF -> writePdfDocument(item, output)
    }
  }

  private fun formatAsPlainText(item: ResolvedExportContent): String {
    val df = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    return buildString {
      appendLine(item.title)
      appendLine("=".repeat(item.title.length.coerceIn(8, 48)))
      appendLine("Type: ${item.kindLabel}")
      appendLine("Created: ${df.format(Date(item.createdAt))}")
      appendLine("Updated: ${df.format(Date(item.updatedAt))}")
      if (item.isFavourite) appendLine("Favourite: Yes")
      appendLine()
      if (item.pages.isEmpty()) {
        appendLine(item.bodyText.ifBlank { "(Empty)" })
      } else {
        item.pages.forEach { page ->
          val pageHeader =
            if (page.title.isNotBlank()) "Page ${page.pageNumber}: ${page.title}"
            else "Page ${page.pageNumber}"
          appendLine(pageHeader)
          appendLine("-".repeat(pageHeader.length.coerceIn(6, 40)))
          appendLine(page.content.ifBlank { "(Empty page)" })
          appendLine()
        }
      }
      if (item.audioAttachments.isNotEmpty()) {
        appendLine("Audio Recordings: ${item.audioAttachments.size} attachment(s)")
      }
    }
  }

  private fun formatAsMarkdown(item: ResolvedExportContent): String {
    val df = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    return buildString {
      appendLine("# ${item.title}")
      appendLine()
      appendLine("- **Type:** ${item.kindLabel}")
      appendLine("- **Created:** ${df.format(Date(item.createdAt))}")
      appendLine("- **Updated:** ${df.format(Date(item.updatedAt))}")
      if (item.isFavourite) appendLine("- **Favourite:** Yes")
      appendLine()
      appendLine("---")
      appendLine()
      if (item.pages.isEmpty()) {
        appendLine(item.bodyText.ifBlank { "_(Empty)_" })
      } else {
        item.pages.forEach { page ->
          val heading =
            if (page.title.isNotBlank()) "## Page ${page.pageNumber} — ${page.title}"
            else "## Page ${page.pageNumber}"
          appendLine(heading)
          appendLine()
          appendLine(page.content.ifBlank { "_(Empty page)_" })
          appendLine()
        }
      }
      if (item.audioAttachments.isNotEmpty()) {
        appendLine("---")
        appendLine("_Audio attachments: ${item.audioAttachments.size}_")
      }
    }
  }

  private fun writePdfDocument(item: ResolvedExportContent, output: OutputStream) {
    val pageWidth = 595 // A4 points
    val pageHeight = 842
    val margin = 48
    val contentWidth = pageWidth - margin * 2
    val footerLimit = pageHeight - margin - 24
    val df = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    val metaLine =
      buildString {
        append(item.kindLabel)
        append(" • Updated ")
        append(df.format(Date(item.updatedAt)))
        if (item.isFavourite) append(" • Favourite")
      }

    var doc: PdfDocument? = null
    var firstPage: PdfDocument.Page? = null
    try {
      val candidate = PdfDocument()
      doc = candidate
      firstPage = candidate.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
    } catch (_: Throwable) {
      runCatching { doc?.close() }
      doc = null
      firstPage = null
    }

    if (doc == null || firstPage == null) {
      PureKotlinPdfWriter.write(
        data =
          PureKotlinPdfWriter.PdfExportData(
            title = item.title,
            metadataLine = metaLine,
            bodyText = item.bodyText,
            sections =
              item.pages.map { page ->
                val heading =
                  if (page.title.isNotBlank()) "Page ${page.pageNumber}: ${page.title}"
                  else "Page ${page.pageNumber}"
                PureKotlinPdfWriter.PdfSection(heading = heading, body = page.content)
              },
            coverImageFile = item.coverImageFile,
          ),
        output = output,
      )
      return
    }

    try {
      val titlePaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.BLACK
          textSize = 20f
          typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
      val metaPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.DKGRAY
          textSize = 10f
          typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
      val headingPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.BLACK
          textSize = 14f
          typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
      val bodyPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.BLACK
          textSize = 11.5f
          typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
      val rulePaint =
        Paint().apply {
          color = Color.LTGRAY
          strokeWidth = 1f
        }

      var pageNumber = 1
      var currentPage: PdfDocument.Page = firstPage
      var canvas: Canvas = currentPage.canvas
      var y = margin.toFloat()

      fun finishCurrentAndStartNext() {
        canvas.drawText(
          "Page $pageNumber • ${item.title.take(40)}",
          margin.toFloat(),
          (pageHeight - 28).toFloat(),
          metaPaint,
        )
        doc.finishPage(currentPage)
        pageNumber++
        currentPage =
          doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        canvas = currentPage.canvas
        y = margin.toFloat()
      }

      fun drawWrappedText(text: String, paint: TextPaint, extraSpacingBottom: Float = 8f) {
        val safe = text.ifEmpty { " " }
        val layout =
          StaticLayout.Builder.obtain(safe, 0, safe.length, paint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1.15f)
            .build()
        for (line in 0 until layout.lineCount) {
          val lineTop = layout.getLineTop(line)
          val lineBottom = layout.getLineBottom(line)
          val lineHeight = (lineBottom - lineTop).toFloat()
          if (y + lineHeight > footerLimit) {
            finishCurrentAndStartNext()
          }
          val lineStr =
            safe.substring(layout.getLineStart(line), layout.getLineEnd(line)).trimEnd('\n')
          val baseline = y - layout.getLineAscent(line)
          canvas.drawText(lineStr, margin.toFloat(), baseline, paint)
          y += lineHeight
        }
        y += extraSpacingBottom
      }

      drawWrappedText(item.title, titlePaint, extraSpacingBottom = 6f)
      drawWrappedText(metaLine, metaPaint, extraSpacingBottom = 10f)
      canvas.drawLine(margin.toFloat(), y, (pageWidth - margin).toFloat(), y, rulePaint)
      y += 14f

      item.coverImageFile?.let { coverFile ->
        runCatching {
          val opts = BitmapFactory.Options().apply { inJustDecodeBounds = false }
          val bmp = BitmapFactory.decodeFile(coverFile.absolutePath, opts)
          if (bmp != null) {
            try {
              val maxDrawW = contentWidth.toFloat()
              val maxDrawH = 220f
              val scale =
                min(maxDrawW / bmp.width.coerceAtLeast(1), maxDrawH / bmp.height.coerceAtLeast(1))
              val drawW = (bmp.width * scale).toInt().coerceAtLeast(1)
              val drawH = (bmp.height * scale).toInt().coerceAtLeast(1)
              if (y + drawH > footerLimit) {
                finishCurrentAndStartNext()
              }
              val dst = Rect(margin, y.toInt(), margin + drawW, y.toInt() + drawH)
              canvas.drawBitmap(bmp, null, dst, null)
              y += drawH + 14f
            } finally {
              bmp.recycle()
            }
          }
        }
      }

      if (item.pages.isEmpty()) {
        drawWrappedText(item.bodyText.ifBlank { "(Empty)" }, bodyPaint, extraSpacingBottom = 12f)
      } else {
        item.pages.forEach { page ->
          val heading =
            if (page.title.isNotBlank()) "Page ${page.pageNumber}: ${page.title}"
            else "Page ${page.pageNumber}"
          drawWrappedText(heading, headingPaint, extraSpacingBottom = 4f)
          drawWrappedText(page.content.ifBlank { "(Empty page)" }, bodyPaint, extraSpacingBottom = 14f)
        }
      }

      canvas.drawText(
        "Page $pageNumber • ${item.title.take(40)}",
        margin.toFloat(),
        (pageHeight - 28).toFloat(),
        metaPaint,
      )
      doc.finishPage(currentPage)
      doc.writeTo(output)
    } finally {
      doc.close()
    }
  }

  private fun resolveProtectedJournalCoverFallback(journal: JournalEntity): File? {
    val coversDir = File(appContext.filesDir, "journal_covers")
    if (!coversDir.exists() || !coversDir.isDirectory) return null
    val prefix = "journal_cover_${journal.id}_"
    return coversDir
      .listFiles()
      ?.filter { it.isFile && it.name.startsWith(prefix) && it.length() > 0L }
      ?.maxByOrNull { it.lastModified() }
  }

  private fun resolvePlainAudioFile(audio: AudioAttachmentEntity): File? {
    if (audio.filePath.isBlank()) return null
    val direct = File(audio.filePath)
    if (direct.exists() && direct.isFile && direct.length() > 0L) return direct
    val fallback = File(AudioStorageHelper.audioDirectory(appContext), direct.name)
    return if (fallback.exists() && fallback.isFile && fallback.length() > 0L) fallback else null
  }

  private fun allocateUniqueFileName(
    rawTitle: String,
    extension: String,
    usedNames: MutableSet<String>,
  ): String {
    val base = sanitizeFileBaseName(rawTitle)
    val ext = extension.trimStart('.')
    var candidate = "$base.$ext"
    var counter = 1
    while (usedNames.any { it.equals(candidate, ignoreCase = true) }) {
      candidate = "$base ($counter).$ext"
      counter++
    }
    usedNames.add(candidate)
    return candidate
  }

  fun suggestSingleFileName(rawTitle: String, extension: String): String {
    return "${sanitizeFileBaseName(rawTitle)}.${extension.trimStart('.')}"
  }

  private fun sanitizeFileBaseName(rawTitle: String): String {
    val cleaned =
      rawTitle
        .replace(Regex("[\\\\/:*?\"<>|\u0000\r\n\t]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(64)
        .trimEnd('.', ' ')
    return cleaned.ifBlank { "Minalog_Export" }
  }

  private fun ensureMinimumStorage(minBytes: Long) {
    val avail = runCatching { StatFs(appContext.filesDir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
    if (avail in 1L until minBytes) {
      throw InsufficientBackupStorageException("Insufficient device storage to export files.")
    }
  }

  private fun checkNotCancelled(isCancelled: () -> Boolean) {
    if (isCancelled()) throw CancellationException("Export cancelled.")
  }
}
