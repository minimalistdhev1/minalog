package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.backup.BackupJsonCodec
import com.example.backup.BackupPayloadData
import com.example.backup.BackupPreferencesPayload
import com.example.data.local.AppDatabase
import com.example.data.local.JournalEntity
import com.example.data.local.JournalSpinePalette
import com.example.data.local.SpineColorFamily
import com.example.data.preferences.JournalLibraryViewMode
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.repository.DefaultPreferencesRepository
import com.example.data.repository.RoomJournalRepository
import com.example.ui.util.LocalImageStorageHelper
import com.example.ui.viewmodel.JournalLibraryViewModel
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JournalCoverAndSpineTest {

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  private fun createImageFile(dir: File, name: String, color: Int): File {
    val file = File(dir, name)
    val bmp = Bitmap.createBitmap(240, 320, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
    try {
      FileOutputStream(file).use { out ->
        assertTrue(bmp.compress(Bitmap.CompressFormat.PNG, 90, out))
      }
    } finally {
      bmp.recycle()
    }
    return file
  }

  private fun waitUntilCondition(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (!predicate() && System.currentTimeMillis() < deadline) {
      shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(20)
    }
    shadowOf(Looper.getMainLooper()).idle()
  }

  @Test
  fun `grid cover appears strictly on front cover beside opaque spine without entering journal pages`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (composeRule.activity.application as MandMsApplication).container
    val tempFiles = mutableListOf<File>()
    var journalId: Long? = null

    try {
      val coverA = createImageFile(context.cacheDir, "grid_cov_a.png", Color.MAGENTA).also { tempFiles.add(it) }
      val coverB = createImageFile(context.cacheDir, "grid_cov_b.png", Color.CYAN).also { tempFiles.add(it) }

      val id =
        runBlocking {
          val createdId = container.journalRepository.createJournal("Sketchbook Alpha").getOrThrow()
          val pageId = container.journalRepository.getPagesForJournalOnce(createdId).getOrThrow().first().id
          val existingPage = container.journalRepository.getPagesForJournalOnce(createdId).getOrThrow().first()
          container.journalRepository.updatePage(
            existingPage.copy(title = "Chapter 1", content = "Kept intact across cover changes.")
          ).getOrThrow()
          createdId
        }
      journalId = id

      val savedA =
        runBlocking {
          val path = LocalImageStorageHelper.saveJournalCoverFromUri(context, id, Uri.fromFile(coverA)).getOrThrow()
          container.journalRepository.updateCoverImagePath(id, path).getOrThrow()
          path
        }

      runBlocking {
        container.preferencesRepository.setJournalLibraryViewMode(JournalLibraryViewMode.GRID)
      }

      composeRule.waitForIdle()
      composeRule.onNodeWithTag("new_note_fab").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("fab_menu_journal").performClick()

      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_grid_cover_image_$id", useUnmergedTree = true)
          .fetchSemanticsNodes().isNotEmpty()
      }

      val cardBounds = composeRule.onNodeWithTag("journal_grid_card_$id").getUnclippedBoundsInRoot()
      val spineNode = composeRule.onNodeWithTag("journal_grid_spine_$id", useUnmergedTree = true).assertIsDisplayed()
      val coverNode = composeRule.onNodeWithTag("journal_grid_cover_image_$id", useUnmergedTree = true).assertIsDisplayed()

      val spineBounds = spineNode.getUnclippedBoundsInRoot()
      val coverBounds = coverNode.getUnclippedBoundsInRoot()

      // Spiral binding integrates physically inside the cover silhouette (inset cutouts + curved loops).
      assertTrue(
        "Integrated binding (${spineBounds.left}..${spineBounds.right}) must sit within cover bounds (${coverBounds.left}..${coverBounds.right})",
        spineBounds.left >= coverBounds.left && spineBounds.right <= coverBounds.right,
      )
      assertTrue("Notebook card remains portrait", (cardBounds.bottom - cardBounds.top) > (cardBounds.right - cardBounds.left))

      // Opening journal must NOT render the cover image inside journal pages, and existing page content stays intact
      composeRule.onNodeWithTag("journal_grid_card_$id").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_book_surface").fetchSemanticsNodes().isNotEmpty()
      }
      assertTrue(composeRule.onAllNodesWithTag("journal_cover_preview").fetchSemanticsNodes().isEmpty())

      val pagesBefore = runBlocking { container.journalRepository.getPagesForJournalOnce(id).getOrThrow() }
      assertEquals(1, pagesBefore.size)
      assertEquals("Chapter 1", pagesBefore.first().title)
      assertEquals("Kept intact across cover changes.", pagesBefore.first().content)

      // Replace cover repeatedly without losing pages or recreating journal
      val savedB =
        runBlocking {
          val path = LocalImageStorageHelper.saveJournalCoverFromUri(context, id, Uri.fromFile(coverB)).getOrThrow()
          container.journalRepository.updateCoverImagePath(id, path).getOrThrow()
          LocalImageStorageHelper.deleteJournalCoverFile(savedA)
          path
        }

      val pagesAfter = runBlocking { container.journalRepository.getPagesForJournalOnce(id).getOrThrow() }
      assertEquals(1, pagesAfter.size)
      assertEquals("Chapter 1", pagesAfter.first().title)
      assertEquals("Kept intact across cover changes.", pagesAfter.first().content)
      assertEquals(savedB, runBlocking { container.journalRepository.getJournalById(id).getOrThrow()?.coverImagePath })

      composeRule.onNodeWithTag("journal_notebook_back_button").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_grid_cover_image_$id", useUnmergedTree = true)
          .fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_grid_cover_image_$id", useUnmergedTree = true).assertIsDisplayed()
    } finally {
      runBlocking { container.preferencesRepository.setJournalLibraryViewMode(JournalLibraryViewMode.LIST) }
      journalId?.let { id ->
        runBlocking {
          container.journalRepository.getJournalById(id).getOrNull()?.coverImagePath?.let {
            LocalImageStorageHelper.deleteJournalCoverFile(it)
          }
          container.journalRepository.deleteJournal(id)
        }
      }
      tempFiles.forEach { runCatching { it.delete() } }
    }
  }

  @Test
  fun `spine colour palette covers all families randomizes without repeating preserves independence and persists across restart`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (composeRule.activity.application as MandMsApplication).container
    val tempFiles = mutableListOf<File>()
    var j1Id: Long? = null
    var j2Id: Long? = null

    try {
      // Palette covers all requested colour families
      val families = JournalSpinePalette.swatches.map { it.family }.toSet()
      SpineColorFamily.entries.forEach { family ->
        assertTrue("Missing spine colour family $family", family in families)
      }

      val coverFile = createImageFile(context.cacheDir, "indep_cov.png", Color.GREEN).also { tempFiles.add(it) }

      val (id1, id2) =
        runBlocking {
          val a = container.journalRepository.createJournal("Morning Notes").getOrThrow()
          val b = container.journalRepository.createJournal("Evening Reflections").getOrThrow()
          a to b
        }
      j1Id = id1
      j2Id = id2

      // Distinct initial varied spine colours assigned automatically (non-gray)
      val entity1 = runBlocking { container.journalRepository.getJournalById(id1).getOrThrow()!! }
      val entity2 = runBlocking { container.journalRepository.getJournalById(id2).getOrThrow()!! }
      assertNotNull(entity1.spineColorArgb)
      assertNotNull(entity2.spineColorArgb)
      assertNotEquals(entity1.spineColorArgb, entity2.spineColorArgb)

      // Apply a cover picture first -> spine colour stays unchanged
      val savedCover =
        runBlocking {
          val path = LocalImageStorageHelper.saveJournalCoverFromUri(context, id1, Uri.fromFile(coverFile)).getOrThrow()
          container.journalRepository.updateCoverImagePath(id1, path).getOrThrow()
          path
        }
      assertEquals(entity1.spineColorArgb, runBlocking { container.journalRepository.getJournalById(id1).getOrThrow()!!.spineColorArgb })

      runBlocking {
        container.preferencesRepository.setJournalLibraryViewMode(JournalLibraryViewMode.GRID)
      }
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("new_note_fab").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("fab_menu_journal").performClick()

      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_library_grid").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_library_grid").performScrollToNode(hasTestTag("journal_grid_card_$id1"))
      composeRule.onNodeWithTag("journal_more_$id1", useUnmergedTree = true).performClick()
      composeRule.waitUntil(3_000) {
        composeRule.onAllNodesWithTag("journal_menu_spine_color_$id1").fetchSemanticsNodes().isNotEmpty()
      }
      // Overflow menu contains Replace Wallpaper, Accent Colour, and Randomize
      composeRule.onNodeWithTag("journal_menu_cover_$id1").assertIsDisplayed()
      composeRule.onNodeWithTag("journal_menu_randomize_$id1").assertIsDisplayed()
      composeRule.onNodeWithTag("journal_menu_spine_color_$id1").performClick()

      // Choose Purple, Blue, Green, and Orange swatches via UI and verify persistence on each selection
      val familiesToTest =
        listOf(
          SpineColorFamily.PURPLE,
          SpineColorFamily.BLUE,
          SpineColorFamily.GREEN,
          SpineColorFamily.ORANGE,
        )
      var lastSelectedColor: Int = entity1.spineColorArgb ?: 0
      familiesToTest.forEach { family ->
        val swatch = JournalSpinePalette.swatches.first { it.family == family }
        composeRule.waitUntil(3_000) {
          composeRule.onAllNodesWithTag("spine_color_swatch_${swatch.id}").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("spine_color_swatch_${swatch.id}").performClick()
        waitUntilCondition {
          runBlocking { container.journalRepository.getJournalById(id1).getOrNull()?.spineColorArgb == swatch.argb }
        }
        assertEquals(savedCover, runBlocking { container.journalRepository.getJournalById(id1).getOrThrow()!!.coverImagePath })
        lastSelectedColor = swatch.argb
      }

      // Tap Randomize multiple times -> each press produces a different colour while keeping the cover image intact
      val randomizedSequence = mutableListOf<Int>()
      repeat(3) {
        val before = lastSelectedColor
        composeRule.onNodeWithTag("spine_color_randomize_button").performClick()
        waitUntilCondition {
          val updated = runBlocking { container.journalRepository.getJournalById(id1).getOrNull()?.spineColorArgb }
          updated != null && updated != before
        }
        val updated = runBlocking { container.journalRepository.getJournalById(id1).getOrThrow()!! }
        assertNotEquals(before, updated.spineColorArgb)
        assertEquals(savedCover, updated.coverImagePath)
        lastSelectedColor = updated.spineColorArgb!!
        randomizedSequence.add(lastSelectedColor)
      }
      assertTrue("Repeated randomize must produce multiple varied colours", randomizedSequence.toSet().size >= 2)

      composeRule.onNodeWithTag("spine_color_done_button").performClick()
      composeRule.waitForIdle()

      // Switch to List view -> Grid -> Recreate -> chosen accent colour & cover survive intact
      composeRule.onNodeWithTag("journal_library_view_toggle").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_library_list").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_library_list").assertIsDisplayed()
      composeRule.onNodeWithTag("journal_library_view_toggle").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_library_grid").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_library_grid").assertIsDisplayed()

      composeRule.activityRule.scenario.recreate()
      composeRule.waitForIdle()
      val persisted = runBlocking { container.journalRepository.getJournalById(id1).getOrThrow()!! }
      assertEquals(lastSelectedColor, persisted.spineColorArgb)
      assertEquals(savedCover, persisted.coverImagePath)
    } finally {
      runBlocking { container.preferencesRepository.setJournalLibraryViewMode(JournalLibraryViewMode.LIST) }
      listOfNotNull(j1Id, j2Id).forEach { id ->
        runBlocking {
          container.journalRepository.getJournalById(id).getOrNull()?.coverImagePath?.let {
            LocalImageStorageHelper.deleteJournalCoverFile(it)
          }
          container.journalRepository.deleteJournal(id)
        }
      }
      tempFiles.forEach { runCatching { it.delete() } }
    }
  }

  @Test
  fun `migration 3 to 4 backfills varied spine colours and backup json preserves spineColorArgb`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val dbFile = File(context.cacheDir, "mig_3_4_${System.nanoTime()}.db")
      // Build a v3 SQLite database cleanly before running Room MIGRATION_3_4
      val helper =
        FrameworkSQLiteOpenHelperFactory()
          .create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
              .name(dbFile.absolutePath)
              .callback(
                object : SupportSQLiteOpenHelper.Callback(3) {
                  override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                      """
                      CREATE TABLE IF NOT EXISTS notes (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        content TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        isFavourite INTEGER NOT NULL DEFAULT 0,
                        isDailyAffirmation INTEGER NOT NULL DEFAULT 0
                      )
                      """.trimIndent()
                    )
                    AppDatabase.MIGRATION_1_2.migrate(db)
                    AppDatabase.MIGRATION_2_3.migrate(db)
                    db.execSQL(
                      "INSERT INTO journals (id, title, journalType, createdAt, updatedAt) VALUES (1, 'Legacy Journal A', 'TEXT', 1000, 1000)"
                    )
                    db.execSQL(
                      "INSERT INTO journals (id, title, journalType, createdAt, updatedAt) VALUES (2, 'Legacy Journal B', 'TEXT', 1000, 1000)"
                    )
                  }

                  override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                }
              )
              .build()
          )
      helper.writableDatabase.close()
      helper.close()

      val db =
        Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
          .addMigrations(AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7)
          .build()
      try {
        val repo = RoomJournalRepository(db.journalDao(), Dispatchers.Unconfined)
        val prefs = DefaultPreferencesRepository(UserPreferencesDataStore(context))
        val vm = JournalLibraryViewModel(repo, prefs)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val collectJob = scope.launch { vm.uiState.collect {} }

        waitUntilCondition { vm.uiState.value.journals.size == 2 }
        val j1 = repo.getJournalById(1L).getOrThrow()!!
        val j2 = repo.getJournalById(2L).getOrThrow()!!
        assertNotNull(j1.spineColorArgb)
        assertNotNull(j2.spineColorArgb)
        assertNotEquals(j1.spineColorArgb, j2.spineColorArgb)

        // Backup JSON round-trip preserves spineColorArgb
        val customColor = JournalSpinePalette.swatches.first { it.family == SpineColorFamily.TEAL }.argb
        val payload =
          BackupPayloadData(
            notes = emptyList(),
            journals =
              listOf(
                JournalEntity(
                  id = 1L,
                  title = "Legacy Journal A",
                  journalType = "TEXT",
                  coverImagePath = null,
                  lastOpenedPageId = null,
                  spineColorArgb = customColor,
                  isProtected = false,
                  encryptedMetadata = null,
                  encryptionVersion = 0,
                  createdAt = 1000L,
                  updatedAt = 1000L,
                )
              ),
            pages = emptyList(),
            audioAttachments = emptyList(),
            protectedRecords = emptyList(),
            preferences =
              BackupPreferencesPayload(
                themeMode = "LIGHT",
                appFontFamily = "SERIF",
                journalLibraryViewMode = "LIST",
                widgetDefaultsColorPreset = "WHITE",
                widgetDefaultsCustomColorArgb = -1,
                widgetDefaultsTextSizeSp = 17f,
                widgetDefaultsFontFamily = "SERIF",
                widgetDefaultsLayoutPreset = "DEFAULT",
                widgetDefaultsAppearanceMode = "NO_BACKGROUND",
              ),
            coverFileMapByJournalId = emptyMap(),
            audioFileMapByAttachmentId = emptyMap(),
            wallpaperArchivePath = null,
          )
        val decoded =
          BackupJsonCodec.decodePayload(BackupJsonCodec.encodePayload(payload, emptyMap()))
        assertEquals(customColor, decoded.payload.journals.first().spineColorArgb)
        collectJob.cancel()
      } finally {
        db.close()
        dbFile.delete()
      }
    }

  @Test
  fun `protected journal shows privacy overlay lock indicator and visible spine without altering original cover file`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (composeRule.activity.application as MandMsApplication).container
    val tempFiles = mutableListOf<File>()
    var protectedId: Long? = null

    try {
      val originalFile = createImageFile(context.cacheDir, "prot_cov.png", Color.RED).also { tempFiles.add(it) }
      val blueSwatch = JournalSpinePalette.swatches.first { it.family == SpineColorFamily.BLUE }

      val id =
        runBlocking {
          val createdId = container.journalRepository.createJournal("Private Sketch").getOrThrow()
          val savedCover =
            LocalImageStorageHelper.saveJournalCoverFromUri(context, createdId, Uri.fromFile(originalFile)).getOrThrow()
          container.journalRepository.updateCoverImagePath(createdId, savedCover).getOrThrow()
          container.journalRepository.updateSpineColor(createdId, blueSwatch.argb).getOrThrow()
          val beforeBytes = File(savedCover).readBytes()
          container.securityManager.protectJournal(
            createdId,
            com.example.security.PrimaryAuthMethod.PIN,
            "2580",
          ).getOrThrow()
          container.securityManager.lockAll()
          assertTrue("Original stored cover image must never be modified when locking", File(savedCover).readBytes().contentEquals(beforeBytes))
          createdId
        }
      protectedId = id

      runBlocking {
        container.preferencesRepository.setJournalLibraryViewMode(JournalLibraryViewMode.GRID)
      }
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("new_note_fab").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("fab_menu_journal").performClick()

      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_library_grid").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_library_grid").performScrollToNode(hasTestTag("journal_grid_card_$id"))
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_grid_cover_image_$id", useUnmergedTree = true)
          .fetchSemanticsNodes().isNotEmpty()
      }

      // Protected journal keeps spine visible, shows cover behind privacy overlay + lock indicator + PROTECTED label
      val spineBounds =
        composeRule.onNodeWithTag("journal_grid_spine_$id", useUnmergedTree = true)
          .assertIsDisplayed()
          .getUnclippedBoundsInRoot()
      val coverBounds =
        composeRule.onNodeWithTag("journal_grid_cover_image_$id", useUnmergedTree = true)
          .assertIsDisplayed()
          .getUnclippedBoundsInRoot()
      assertTrue(
        "Integrated binding (${spineBounds.left}..${spineBounds.right}) must sit within cover bounds (${coverBounds.left}..${coverBounds.right})",
        spineBounds.left >= coverBounds.left && spineBounds.right <= coverBounds.right,
      )
      composeRule.onNodeWithTag("journal_lock_badge_$id", useUnmergedTree = true).assertIsDisplayed()
      composeRule.onNodeWithTag("journal_grid_protected_overlay_$id", useUnmergedTree = true).assertIsDisplayed()

      // Accent colour saved on protected journal remains intact and customisable
      assertEquals(blueSwatch.argb, runBlocking { container.journalRepository.getJournalById(id).getOrThrow()!!.spineColorArgb })
    } finally {
      runBlocking { container.preferencesRepository.setJournalLibraryViewMode(JournalLibraryViewMode.LIST) }
      protectedId?.let { id ->
        runBlocking { container.journalRepository.deleteJournal(id) }
      }
      tempFiles.forEach { runCatching { it.delete() } }
    }
  }
}
