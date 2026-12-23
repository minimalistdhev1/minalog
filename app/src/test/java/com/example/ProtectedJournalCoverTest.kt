package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.JournalSpinePalette
import com.example.data.local.SpineColorFamily
import com.example.data.preferences.JournalLibraryViewMode
import com.example.security.PrimaryAuthMethod
import com.example.security.ProtectedScope
import com.example.ui.util.LocalImageStorageHelper
import java.io.File
import java.io.FileOutputStream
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
class ProtectedJournalCoverTest {

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  private fun createSplitPatternImage(dir: File, name: String): File {
    val file = File(dir, name)
    val w = 240
    val h = 320
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    try {
      val leftColor = Color.rgb(220, 40, 40)
      val rightColor = Color.rgb(30, 80, 230)
      val px = IntArray(w * h)
      for (y in 0 until h) {
        val row = y * w
        for (x in 0 until w) {
          px[row + x] = if (x < w / 2) leftColor else rightColor
        }
      }
      bmp.setPixels(px, 0, w, 0, 0, w, h)
      FileOutputStream(file).use { out ->
        assertTrue(bmp.compress(Bitmap.CompressFormat.PNG, 100, out))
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
  fun `in-memory blurred preview blurs sharp boundaries without altering original cover file`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val srcFile = createSplitPatternImage(context.cacheDir, "blur_check_${System.nanoTime()}.png")
      try {
        val savedPath =
          LocalImageStorageHelper.saveJournalCoverFromUri(context, 991L, Uri.fromFile(srcFile))
            .getOrThrow()
        val storedFile = File(savedPath)
        val beforeBytes = storedFile.readBytes()

        val sharp =
          LocalImageStorageHelper.loadImageBitmap(
            path = savedPath,
            maxDimPx = 220,
            context = context,
          )!!
        val blurred =
          LocalImageStorageHelper.loadBlurredPreviewBitmap(
            path = savedPath,
            maxDimPx = 220,
            blurRadius = 7,
            context = context,
          )!!

        assertTrue(
          "Original file on disk must remain byte-for-byte unmodified after generating blurred preview",
          storedFile.readBytes().contentEquals(beforeBytes),
        )

        val sharpAndroid = sharp.asAndroidBitmap()
        val blurAndroid = blurred.asAndroidBitmap()
        val midY = blurAndroid.height / 2
        val seamLeftX = (blurAndroid.width / 2) - 2
        val farLeftX = 2
        val blurEdgePixel = blurAndroid.getPixel(seamLeftX, midY)
        val blurFarPixel = blurAndroid.getPixel(farLeftX, midY)
        assertTrue(
          "Blurred seam pixel should contain blended blue channel from neighboring half",
          Color.blue(blurEdgePixel) > Color.blue(blurFarPixel) + 15,
        )
        assertNotEquals(sharpAndroid.getPixel(seamLeftX, midY), blurEdgePixel)

        LocalImageStorageHelper.deleteJournalCoverFile(savedPath)
      } finally {
        srcFile.delete()
      }
      Unit
    }

  @Test
  fun `protected journal preserves cover wallpaper behind privacy overlay across lock unlock restart and relock cycles`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (composeRule.activity.application as MandMsApplication).container
    val tempFiles = mutableListOf<File>()
    var journalId: Long? = null

    try {
      val srcCover = createSplitPatternImage(context.cacheDir, "prot_cycle_${System.nanoTime()}.png")
        .also { tempFiles.add(it) }
      val emeraldSwatch = JournalSpinePalette.swatches.first { it.family == SpineColorFamily.GREEN }

      val id =
        runBlocking {
          val createdId = container.journalRepository.createJournal("Secret Travelogue").getOrThrow()
          val page = container.journalRepository.getPagesForJournalOnce(createdId).getOrThrow().first()
          container.journalRepository.updatePage(
            page.copy(title = "Hidden Entry", content = "Private coordinates 48.8566")
          ).getOrThrow()
          val savedCover =
            LocalImageStorageHelper.saveJournalCoverFromUri(context, createdId, Uri.fromFile(srcCover))
              .getOrThrow()
          container.journalRepository.updateCoverImagePath(createdId, savedCover).getOrThrow()
          container.journalRepository.updateSpineColor(createdId, emeraldSwatch.argb).getOrThrow()
          container.preferencesRepository.setJournalLibraryViewMode(JournalLibraryViewMode.GRID)
          createdId
        }
      journalId = id

      val initialJournal = runBlocking { container.journalRepository.getJournalById(id).getOrThrow()!! }
      val coverPath = initialJournal.coverImagePath!!
      val originalBytes = File(coverPath).readBytes()

      // 1. Navigate to Journal Library -> unlocked journal renders sharp cover without lock overlay
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("new_note_fab").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("fab_menu_journal").performClick()

      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_grid_cover_image_$id", useUnmergedTree = true)
          .fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_grid_cover_image_$id", useUnmergedTree = true).assertIsDisplayed()
      assertTrue(
        composeRule.onAllNodesWithTag("journal_grid_protected_overlay_$id", useUnmergedTree = true)
          .fetchSemanticsNodes().isEmpty()
      )
      assertTrue(
        composeRule.onAllNodesWithTag("journal_lock_badge_$id", useUnmergedTree = true)
          .fetchSemanticsNodes().isEmpty()
      )

      // 2. Lock the journal with PIN "2580" -> cover wallpaper reference & file must remain preserved
      runBlocking {
        container.securityManager.protectJournal(id, PrimaryAuthMethod.PIN, "2580").getOrThrow()
        container.securityManager.lockAll()
      }

      val lockedDbJournal = runBlocking { container.journalRepository.getJournalById(id).getOrThrow()!! }
      assertTrue(lockedDbJournal.isProtected)
      assertEquals("", lockedDbJournal.title)
      assertEquals(coverPath, lockedDbJournal.coverImagePath)
      assertTrue(File(coverPath).readBytes().contentEquals(originalBytes))

      // Verify Library Grid renders cover picture behind privacy overlay + padlock + PROTECTED + spine
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_grid_protected_overlay_$id", useUnmergedTree = true)
          .fetchSemanticsNodes().isNotEmpty()
      }
      val cardBounds = composeRule.onNodeWithTag("journal_grid_card_$id").getUnclippedBoundsInRoot()
      val spineBounds =
        composeRule.onNodeWithTag("journal_grid_spine_$id", useUnmergedTree = true)
          .assertIsDisplayed()
          .getUnclippedBoundsInRoot()
      val coverBounds =
        composeRule.onNodeWithTag("journal_grid_cover_image_$id", useUnmergedTree = true)
          .assertIsDisplayed()
          .getUnclippedBoundsInRoot()
      // Integrated spiral binding anchors inside the cover silhouette rather than floating outside.
      assertTrue(
        "Integrated binding (${spineBounds.left}..${spineBounds.right}) must sit inside cover (${coverBounds.left}..${coverBounds.right})",
        spineBounds.left >= coverBounds.left && spineBounds.right <= coverBounds.right,
      )
      assertTrue((cardBounds.bottom - cardBounds.top) > (cardBounds.right - cardBounds.left))
      composeRule.onNodeWithTag("journal_lock_badge_$id", useUnmergedTree = true).assertIsDisplayed()
      val letterTops =
        listOf("L", "O", "C", "K", "E", "D").map { ch ->
          composeRule.onNode(
            hasText(ch) and hasAnyAncestor(hasTestTag("journal_grid_protected_overlay_$id")),
            useUnmergedTree = true,
          ).assertIsDisplayed().getUnclippedBoundsInRoot().top
        }
      assertTrue(
        "Vertical LOCKED letters must stack strictly top-to-bottom: $letterTops",
        letterTops.zipWithNext().all { (a, b) -> a < b },
      )
      composeRule.onNode(
        hasText("Protected Journal") and hasAnyAncestor(hasTestTag("journal_grid_card_$id")),
        useUnmergedTree = true,
      ).assertIsDisplayed()
      assertTrue(composeRule.onAllNodesWithText("Secret Travelogue").fetchSemanticsNodes().isEmpty())
      assertTrue(composeRule.onAllNodesWithText("Private coordinates 48.8566").fetchSemanticsNodes().isEmpty())

      // Also check List view keeps cover thumbnail behind lock overlay
      composeRule.onNodeWithTag("journal_library_view_toggle").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_list_cover_image_$id", useUnmergedTree = true)
          .fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_list_cover_image_$id", useUnmergedTree = true).assertIsDisplayed()
      composeRule.onNodeWithTag("journal_list_protected_overlay_$id", useUnmergedTree = true).assertIsDisplayed()
      composeRule.onNodeWithTag("journal_lock_badge_$id", useUnmergedTree = true).assertIsDisplayed()
      composeRule.onNodeWithTag("journal_library_view_toggle").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_library_grid").fetchSemanticsNodes().isNotEmpty()
      }

      // 3. Open locked journal -> authenticate with PIN -> cover restores sharply without re-picking
      composeRule.onNodeWithTag("journal_library_grid").performScrollToNode(hasTestTag("journal_grid_card_$id"))
      composeRule.onNodeWithTag("journal_grid_card_$id").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("security_unlock_gate").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("unlock_pin_input").performTextInput("2580")
      composeRule.onNodeWithTag("unlock_submit_button").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_book_surface").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText("Secret Travelogue").assertIsDisplayed()

      // Return to Library while unlocked in active session -> sharp cover displayed without privacy overlay
      composeRule.onNodeWithTag("journal_notebook_back_button").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_grid_protected_overlay_$id", useUnmergedTree = true)
          .fetchSemanticsNodes().isEmpty() &&
          composeRule.onAllNodesWithTag("journal_grid_cover_image_$id", useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_grid_cover_image_$id", useUnmergedTree = true).assertIsDisplayed()
      assertTrue(
        composeRule.onAllNodesWithTag("journal_grid_protected_overlay_$id", useUnmergedTree = true)
          .fetchSemanticsNodes().isEmpty()
      )

      // 4. Relock -> returns to privacy overlay + padlock + PROTECTED with cover intact
      runBlocking { container.securityManager.lockItem(ProtectedScope.JOURNAL, id) }
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_grid_protected_overlay_$id", useUnmergedTree = true)
          .fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_grid_cover_image_$id", useUnmergedTree = true).assertIsDisplayed()
      composeRule.onNodeWithTag("journal_lock_badge_$id", useUnmergedTree = true).assertIsDisplayed()

      // 5. Simulate app restart (lockAll + Activity recreate) -> still shows cover behind privacy overlay
      runBlocking { container.securityManager.lockAll() }
      composeRule.activityRule.scenario.recreate()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_library_grid").fetchSemanticsNodes().isNotEmpty() ||
          composeRule.onAllNodesWithTag("new_note_fab").fetchSemanticsNodes().isNotEmpty()
      }
      if (composeRule.onAllNodesWithTag("journal_library_grid").fetchSemanticsNodes().isEmpty()) {
        composeRule.onNodeWithTag("new_note_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fab_menu_journal").performClick()
      }
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_grid_protected_overlay_$id", useUnmergedTree = true)
          .fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_grid_cover_image_$id", useUnmergedTree = true).assertIsDisplayed()
      composeRule.onNodeWithTag("journal_grid_spine_$id", useUnmergedTree = true).assertIsDisplayed()
      composeRule.onNodeWithTag("journal_lock_badge_$id", useUnmergedTree = true).assertIsDisplayed()
      val restartedLetterTops =
        listOf("L", "O", "C", "K", "E", "D").map { ch ->
          composeRule.onNode(
            hasText(ch) and hasAnyAncestor(hasTestTag("journal_grid_protected_overlay_$id")),
            useUnmergedTree = true,
          ).assertIsDisplayed().getUnclippedBoundsInRoot().top
        }
      assertTrue(
        "Vertical LOCKED letters must stack strictly top-to-bottom after restart: $restartedLetterTops",
        restartedLetterTops.zipWithNext().all { (a, b) -> a < b },
      )

      // 6. Second unlock & relock cycle + removing protection -> cover path & bytes remain intact
      composeRule.onNodeWithTag("journal_library_grid").performScrollToNode(hasTestTag("journal_grid_card_$id"))
      composeRule.onNodeWithTag("journal_grid_card_$id").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("security_unlock_gate").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("unlock_pin_input").performTextInput("2580")
      composeRule.onNodeWithTag("unlock_submit_button").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_book_surface").fetchSemanticsNodes().isNotEmpty()
      }

      runBlocking { container.securityManager.removeJournalProtection(id).getOrThrow() }
      val unprotected = runBlocking { container.journalRepository.getJournalById(id).getOrThrow()!! }
      assertFalse(unprotected.isProtected)
      assertEquals(coverPath, unprotected.coverImagePath)
      assertTrue(File(coverPath).readBytes().contentEquals(originalBytes))

      composeRule.onNodeWithTag("journal_notebook_back_button").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_grid_cover_image_$id", useUnmergedTree = true)
          .fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_grid_cover_image_$id", useUnmergedTree = true).assertIsDisplayed()
      assertTrue(
        composeRule.onAllNodesWithTag("journal_grid_protected_overlay_$id", useUnmergedTree = true)
          .fetchSemanticsNodes().isEmpty()
      )
      assertNotNull(runBlocking { container.journalRepository.getJournalById(id).getOrNull()?.coverImagePath })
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
}
