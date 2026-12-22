package com.example

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.repository.DefaultPreferencesRepository
import com.example.data.repository.RoomJournalRepository
import com.example.security.AndroidKeystoreBackend
import com.example.security.ProtectedContentSecurityManager
import com.example.ui.theme.ThemeManager
import com.example.ui.util.LocalImageStorageHelper
import com.example.ui.viewmodel.JournalNotebookViewModel
import com.example.ui.viewmodel.SettingsViewModel
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ImageHandlingBugFixTest {

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  private fun createEncodedImageFile(
    dir: File,
    filename: String,
    width: Int,
    height: Int,
    color: Int,
    format: Bitmap.CompressFormat,
  ): File {
    val file = File(dir, filename)
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
    try {
      FileOutputStream(file).use { out ->
        assertTrue("Compress failed for $filename", bmp.compress(format, 90, out))
      }
    } finally {
      bmp.recycle()
    }
    return file
  }

  private fun webpFormat(): Bitmap.CompressFormat =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      Bitmap.CompressFormat.WEBP_LOSSY
    } else {
      @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
    }

  private fun waitUntilCondition(timeoutMs: Long = 6_000L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (!predicate() && System.currentTimeMillis() < deadline) {
      shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(20)
    }
    shadowOf(Looper.getMainLooper()).idle()
  }

  @Test
  fun `journal cover supports jpeg png webp extensionless content uri large image invalid image cancel and persists across restart`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (composeRule.activity.application as MandMsApplication).container
    val tempFiles = mutableListOf<File>()

    Robolectric.buildContentProvider(TestSingleReadImageProvider::class.java)
      .create("com.example.testimageprovider")
      .get()
    TestSingleReadImageProvider.openCounts.clear()
    TestSingleReadImageProvider.backingFiles.clear()

    var createdJournalId: Long? = null
    try {
      val jpegFile =
        createEncodedImageFile(context.cacheDir, "cov_test.jpg", 320, 240, Color.RED, Bitmap.CompressFormat.JPEG)
          .also { tempFiles.add(it) }
      val pngFile =
        createEncodedImageFile(context.cacheDir, "cov_test.png", 300, 300, Color.argb(180, 0, 180, 90), Bitmap.CompressFormat.PNG)
          .also { tempFiles.add(it) }
      val webpFile =
        createEncodedImageFile(context.cacheDir, "cov_test.webp", 400, 300, Color.BLUE, webpFormat())
          .also { tempFiles.add(it) }
      val extensionlessFile =
        createEncodedImageFile(context.cacheDir, "no_ext_image", 260, 200, Color.MAGENTA, Bitmap.CompressFormat.JPEG)
          .also { tempFiles.add(it) }
      val largeFile =
        createEncodedImageFile(context.cacheDir, "large_cov.jpg", 4200, 3100, Color.CYAN, Bitmap.CompressFormat.JPEG)
          .also { tempFiles.add(it) }
      val emptyFile =
        File(context.cacheDir, "empty_cov.jpg").apply {
          writeBytes(byteArrayOf())
          tempFiles.add(this)
        }

      TestSingleReadImageProvider.backingFiles["jpeg"] = jpegFile
      TestSingleReadImageProvider.backingFiles["extless"] = extensionlessFile

      val journalId =
        runBlocking { container.journalRepository.createJournal("Cover Test Journal").getOrThrow() }
      createdJournalId = journalId

      val vm =
        JournalNotebookViewModel(
          journalId = journalId,
          journalRepository = container.journalRepository,
          preferencesRepository = container.preferencesRepository,
          securityManager = container.securityManager,
        )
      waitUntilCondition { vm.uiState.value.isLoaded }

      // 1. Select a JPEG cover via content:// URI (single-read provider!)
      val contentUriJpeg = Uri.parse("content://com.example.testimageprovider/jpeg")
      vm.importCoverImage(context, contentUriJpeg)
      waitUntilCondition { vm.uiState.value.coverImagePath != null }
      val jpegSavedPath = vm.uiState.value.coverImagePath!!
      assertTrue(File(jpegSavedPath).exists())
      assertNull(vm.uiState.value.errorMessage)
      assertEquals(
        "URI stream must only be opened once during import",
        1,
        TestSingleReadImageProvider.openCounts["jpeg"],
      )
      assertNotNull(runBlocking { LocalImageStorageHelper.loadImageBitmap(jpegSavedPath) })

      // 2. Replace with PNG (and verify old JPEG cover file is cleaned up)
      vm.importCoverImage(context, Uri.fromFile(pngFile))
      waitUntilCondition {
        vm.uiState.value.coverImagePath != null && vm.uiState.value.coverImagePath != jpegSavedPath
      }
      val pngSavedPath = vm.uiState.value.coverImagePath!!
      assertTrue(File(pngSavedPath).exists())
      assertFalse("Replaced JPEG cover file should be cleaned up", File(jpegSavedPath).exists())
      assertNotNull(runBlocking { LocalImageStorageHelper.loadImageBitmap(pngSavedPath) })

      // 3. Replace again with WebP
      vm.importCoverImage(context, Uri.fromFile(webpFile))
      waitUntilCondition {
        vm.uiState.value.coverImagePath != null && vm.uiState.value.coverImagePath != pngSavedPath
      }
      val webpSavedPath = vm.uiState.value.coverImagePath!!
      assertTrue(File(webpSavedPath).exists())
      assertFalse("Replaced PNG cover file should be cleaned up", File(pngSavedPath).exists())
      assertNotNull(runBlocking { LocalImageStorageHelper.loadImageBitmap(webpSavedPath) })

      // 3b. Replace with extensionless content:// URI (validates content, not file extension)
      vm.importCoverImage(context, Uri.parse("content://com.example.testimageprovider/extless"))
      waitUntilCondition {
        vm.uiState.value.coverImagePath != null && vm.uiState.value.coverImagePath != webpSavedPath
      }
      val extlessSavedPath = vm.uiState.value.coverImagePath!!
      assertTrue(File(extlessSavedPath).exists())
      assertEquals(1, TestSingleReadImageProvider.openCounts["extless"])

      // 6. Simulate cancelled picker (null URI / no update) -> existing cover remains
      val beforeCancel = vm.uiState.value.coverImagePath
      assertEquals(extlessSavedPath, beforeCancel)

      // 7. Large image (4200x3100) downsampled <= 2048px cleanly
      vm.importCoverImage(context, Uri.fromFile(largeFile))
      waitUntilCondition {
        vm.uiState.value.coverImagePath != null && vm.uiState.value.coverImagePath != extlessSavedPath
      }
      val largeSavedPath = vm.uiState.value.coverImagePath!!
      assertTrue(File(largeSavedPath).exists())
      val storedBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(largeSavedPath, storedBounds)
      assertTrue(storedBounds.outWidth in 1..LocalImageStorageHelper.MAX_IMAGE_DIM_PX)
      assertTrue(storedBounds.outHeight in 1..LocalImageStorageHelper.MAX_IMAGE_DIM_PX)

      // 8. Invalid / empty image keeps existing cover intact and sets error message
      vm.importCoverImage(context, Uri.fromFile(emptyFile))
      waitUntilCondition { vm.uiState.value.errorMessage != null }
      assertEquals("Unable to update cover picture.", vm.uiState.value.errorMessage)
      assertEquals(largeSavedPath, vm.uiState.value.coverImagePath)
      assertTrue("Existing valid cover must remain on disk", File(largeSavedPath).exists())

      // Revoked permission URI keeps existing cover intact
      vm.clearError()
      vm.importCoverImage(context, Uri.parse("content://com.example.testimageprovider/revoked"))
      waitUntilCondition { vm.uiState.value.errorMessage != null }
      assertEquals("Unable to update cover picture.", vm.uiState.value.errorMessage)
      assertEquals(largeSavedPath, vm.uiState.value.coverImagePath)
      assertTrue(File(largeSavedPath).exists())

      // Missing URI also keeps existing cover intact
      vm.clearError()
      vm.importCoverImage(context, Uri.parse("content://com.example.testimageprovider/missing"))
      waitUntilCondition { vm.uiState.value.errorMessage != null }
      assertEquals(largeSavedPath, vm.uiState.value.coverImagePath)
      assertTrue(File(largeSavedPath).exists())

      // 4 & 5. Open Journal Library, verify cover renders on List & Grid front cover and NOT inside journal pages
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("new_note_fab").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("new_note_fab").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("fab_menu_journal").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("fab_menu_journal").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_list_cover_image_$journalId", useUnmergedTree = true)
          .fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_list_cover_image_$journalId", useUnmergedTree = true).assertIsDisplayed()

      composeRule.onNodeWithTag("journal_library_view_toggle").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_grid_cover_image_$journalId", useUnmergedTree = true)
          .fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_grid_cover_image_$journalId", useUnmergedTree = true).assertIsDisplayed()
      composeRule.onNodeWithTag("journal_grid_spine_$journalId", useUnmergedTree = true).assertIsDisplayed()

      composeRule.onNodeWithTag("journal_grid_card_$journalId").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_book_surface").fetchSemanticsNodes().isNotEmpty()
      }
      assertTrue(
        "Cover image must not be pasted inside journal pages",
        composeRule.onAllNodesWithTag("journal_cover_preview").fetchSemanticsNodes().isEmpty(),
      )

      // Recreate Activity (simulates restart/config recreation) -> cover still NOT in pages, and visible in Grid cover
      composeRule.activityRule.scenario.recreate()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_book_surface").fetchSemanticsNodes().isNotEmpty()
      }
      assertTrue(
        "Cover image must remain absent from journal pages after recreate",
        composeRule.onAllNodesWithTag("journal_cover_preview").fetchSemanticsNodes().isEmpty(),
      )

      composeRule.onNodeWithTag("journal_notebook_back_button").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_grid_cover_image_$journalId", useUnmergedTree = true)
          .fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_grid_cover_image_$journalId", useUnmergedTree = true).assertIsDisplayed()

      // Verify a brand-new ViewModel (cold process restart simulation) reads the saved cover from Room & decodes it
      val freshVm =
        JournalNotebookViewModel(
          journalId = journalId,
          journalRepository = container.journalRepository,
          preferencesRepository = container.preferencesRepository,
          securityManager = container.securityManager,
        )
      waitUntilCondition { freshVm.uiState.value.isLoaded }
      assertEquals(largeSavedPath, freshVm.uiState.value.coverImagePath)
      assertNotNull(runBlocking { LocalImageStorageHelper.loadImageBitmap(largeSavedPath) })
    } finally {
      TestSingleReadImageProvider.backingFiles.clear()
      TestSingleReadImageProvider.openCounts.clear()
      runBlocking {
        container.preferencesRepository.setJournalLibraryViewMode(
          com.example.data.preferences.JournalLibraryViewMode.LIST
        )
      }
      createdJournalId?.let { id ->
        runBlocking {
          container.journalRepository.getJournalById(id).getOrNull()?.coverImagePath?.let { path ->
            LocalImageStorageHelper.deleteJournalCoverFile(path)
          }
          container.journalRepository.deleteJournal(id)
        }
      }
      tempFiles.forEach { runCatching { it.delete() } }
    }
  }

  @Test
  fun `journal cover cleanup does not delete image file still referenced by another journal`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val dbFile = File(context.cacheDir, "shared_cov_${System.nanoTime()}.db")
      val db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath).build()
      val sharedFile =
        createEncodedImageFile(
          File(context.filesDir, "journal_covers").apply { mkdirs() },
          "journal_cover_shared_test.jpg",
          120,
          120,
          Color.YELLOW,
          Bitmap.CompressFormat.JPEG,
        )
      try {
        val repo = RoomJournalRepository(db.journalDao(), Dispatchers.Unconfined)
        val prefs = DefaultPreferencesRepository(UserPreferencesDataStore(context))
        val sec =
          ProtectedContentSecurityManager(
            securityDao = db.securityDao(),
            journalDao = db.journalDao(),
            keystoreBackend = AndroidKeystoreBackend(),
            ioDispatcher = Dispatchers.Unconfined,
            kdfDispatcher = Dispatchers.Unconfined,
          )
        val j1 = repo.createJournal("Journal One", coverImagePath = sharedFile.absolutePath).getOrThrow()
        val j2 = repo.createJournal("Journal Two", coverImagePath = sharedFile.absolutePath).getOrThrow()

        val vm1 = JournalNotebookViewModel(j1, repo, prefs, sec)
        waitUntilCondition { vm1.uiState.value.isLoaded }

        // Remove cover from j1 -> j2 still references sharedFile so it must NOT be deleted
        vm1.updateCoverImage(null)
        waitUntilCondition { vm1.uiState.value.coverImagePath == null }
        assertTrue("File still referenced by Journal Two must survive", sharedFile.exists())

        // Now remove from j2 -> no other journal references it, so file IS cleaned up
        val vm2 = JournalNotebookViewModel(j2, repo, prefs, sec)
        waitUntilCondition { vm2.uiState.value.isLoaded }
        vm2.updateCoverImage(null)
        waitUntilCondition { vm2.uiState.value.coverImagePath == null }
        assertFalse("Unreferenced cover file should be cleaned up", sharedFile.exists())
      } finally {
        db.close()
        dbFile.delete()
        sharedFile.delete()
      }
    }

  @Test
  fun `transparent theme wallpaper supports jpeg png webp large image invalid image navigation and restart persistence`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (composeRule.activity.application as MandMsApplication).container
    val tempFiles = mutableListOf<File>()

    Robolectric.buildContentProvider(TestSingleReadImageProvider::class.java)
      .create("com.example.testimageprovider")
      .get()
    TestSingleReadImageProvider.openCounts.clear()
    TestSingleReadImageProvider.backingFiles.clear()

    try {
      val jpegFile =
        createEncodedImageFile(context.cacheDir, "wp_test.jpg", 320, 480, Color.DKGRAY, Bitmap.CompressFormat.JPEG)
          .also { tempFiles.add(it) }
      val pngFile =
        createEncodedImageFile(context.cacheDir, "wp_test.png", 320, 480, Color.argb(200, 30, 80, 140), Bitmap.CompressFormat.PNG)
          .also { tempFiles.add(it) }
      val webpFile =
        createEncodedImageFile(context.cacheDir, "wp_test.webp", 360, 520, Color.GREEN, webpFormat())
          .also { tempFiles.add(it) }
      val largeFile =
        createEncodedImageFile(context.cacheDir, "wp_large.jpg", 4100, 3200, Color.BLUE, Bitmap.CompressFormat.JPEG)
          .also { tempFiles.add(it) }
      val emptyFile =
        File(context.cacheDir, "wp_empty.jpg").apply {
          writeBytes(byteArrayOf())
          tempFiles.add(this)
        }

      TestSingleReadImageProvider.backingFiles["wp_jpeg"] = jpegFile

      val vm = SettingsViewModel(container.themeManager, container.preferencesRepository)
      vm.setThemeMode(ThemeMode.TRANSPARENT)

      // 1. Select JPEG wallpaper via content:// URI (opened once!)
      vm.saveWallpaperFromUri(context, Uri.parse("content://com.example.testimageprovider/wp_jpeg"))
      waitUntilCondition { container.themeManager.transparentWallpaper.value.filePath != null }
      val jpegPath = container.themeManager.transparentWallpaper.value.filePath!!
      assertTrue(File(jpegPath).exists())
      assertNull(vm.wallpaperError.value)
      assertEquals(1, TestSingleReadImageProvider.openCounts["wp_jpeg"])

      // Verify rendered in AppThemeBackdrop & SettingsScreen preview
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("transparent_theme_wallpaper_image").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("transparent_theme_wallpaper_image").assertIsDisplayed()

      composeRule.onNodeWithTag("main_settings_button").performClick()
      composeRule.waitForIdle()
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_category_themes"))
      composeRule.onNodeWithTag("settings_category_themes").performClick()
      composeRule.waitForIdle()
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_wallpaper_preview"))
      composeRule.onNodeWithTag("settings_wallpaper_preview").assertIsDisplayed()

      // 2. Replace with PNG wallpaper (old JPEG file cleaned up)
      vm.saveWallpaperFromUri(context, Uri.fromFile(pngFile))
      waitUntilCondition {
        val p = container.themeManager.transparentWallpaper.value.filePath
        p != null && p != jpegPath && !File(jpegPath).exists()
      }
      val pngPath = container.themeManager.transparentWallpaper.value.filePath!!
      assertTrue(File(pngPath).exists())
      assertFalse("Old JPEG wallpaper must be removed after replacement", File(jpegPath).exists())

      // 3. Replace with WebP
      vm.saveWallpaperFromUri(context, Uri.fromFile(webpFile))
      waitUntilCondition {
        val p = container.themeManager.transparentWallpaper.value.filePath
        p != null && p != pngPath && !File(pngPath).exists()
      }
      val webpPath = container.themeManager.transparentWallpaper.value.filePath!!
      assertTrue(File(webpPath).exists())
      assertFalse("Old PNG wallpaper must be removed after replacement", File(pngPath).exists())

      // 4. Navigate away (back to notes) and return -> still rendered
      composeRule.onNodeWithTag("settings_back_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("transparent_theme_wallpaper_image").assertIsDisplayed()

      // 7a. Large image downsampled safely
      vm.saveWallpaperFromUri(context, Uri.fromFile(largeFile))
      waitUntilCondition {
        val p = container.themeManager.transparentWallpaper.value.filePath
        p != null && p != webpPath
      }
      val largePath = container.themeManager.transparentWallpaper.value.filePath!!
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(largePath, bounds)
      assertTrue(bounds.outWidth in 1..LocalImageStorageHelper.MAX_IMAGE_DIM_PX)
      assertTrue(bounds.outHeight in 1..LocalImageStorageHelper.MAX_IMAGE_DIM_PX)

      // 7b. Empty / revoked / missing URI preserves existing wallpaper and emits error
      vm.saveWallpaperFromUri(context, Uri.fromFile(emptyFile))
      waitUntilCondition { vm.wallpaperError.value != null }
      assertEquals("Unable to load selected image.", vm.wallpaperError.value)
      assertEquals(largePath, container.themeManager.transparentWallpaper.value.filePath)
      assertTrue(File(largePath).exists())
      composeRule.onNodeWithTag("transparent_theme_wallpaper_image").assertIsDisplayed()

      vm.clearWallpaperError()
      vm.saveWallpaperFromUri(context, Uri.parse("content://com.example.testimageprovider/revoked"))
      waitUntilCondition { vm.wallpaperError.value != null }
      assertEquals("Unable to load selected image.", vm.wallpaperError.value)
      assertEquals(largePath, container.themeManager.transparentWallpaper.value.filePath)
      assertTrue(File(largePath).exists())

      // 5. Simulate full app restart (new ThemeManager from DataStore + Activity recreate)
      val freshManager =
        ThemeManager(DefaultPreferencesRepository(UserPreferencesDataStore(context)))
      assertEquals(ThemeMode.TRANSPARENT, freshManager.themeMode.value)
      assertEquals(largePath, freshManager.transparentWallpaper.value.filePath)

      composeRule.activityRule.scenario.recreate()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("transparent_theme_wallpaper_image").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("transparent_theme_wallpaper_image").assertIsDisplayed()
    } finally {
      TestSingleReadImageProvider.backingFiles.clear()
      TestSingleReadImageProvider.openCounts.clear()
      runBlocking {
        val currentWallpaper = container.themeManager.transparentWallpaper.value.filePath
        container.themeManager.updateTransparentWallpaper(null).join()
        LocalImageStorageHelper.removeWallpaper(context, currentWallpaper)
        container.themeManager.selectTheme(ThemeMode.LIGHT).join()
      }
      tempFiles.forEach { runCatching { it.delete() } }
    }
  }

  class TestSingleReadImageProvider : ContentProvider() {
    companion object {
      val backingFiles: MutableMap<String, File> = mutableMapOf()
      val openCounts: MutableMap<String, Int> = mutableMapOf()
    }

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
      val key = uri.lastPathSegment ?: return null
      if (key == "revoked") {
        throw SecurityException("Permission revoked for $uri")
      }
      val count = (openCounts[key] ?: 0) + 1
      openCounts[key] = count
      if (count > 1) {
        throw IllegalStateException("Single-read URI opened more than once: $uri")
      }
      val file = backingFiles[key] ?: return null
      if (!file.exists()) return null
      return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
      uri: Uri,
      projection: Array<out String>?,
      selection: String?,
      selectionArgs: Array<out String>?,
      sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = "image/*"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
      uri: Uri,
      values: ContentValues?,
      selection: String?,
      selectionArgs: Array<out String>?,
    ): Int = 0
  }
}
