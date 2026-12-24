package com.example

import android.content.Context
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.example.security.BiometricCapability
import com.example.security.PrimaryAuthMethod
import com.example.security.ProtectedScope
import com.example.ui.security.ChangeAuthMethodDialog
import com.example.ui.security.PatternLockView
import com.example.ui.security.ProtectionSetupDialog
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class PatternLockTrackingAndSetupTest {

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  private fun createMeasuredPatternView(
    context: Context,
    widthPx: Int = 720,
    heightPx: Int = 720,
    paddingPx: Int = 0,
  ): PatternLockView {
    return PatternLockView(context).apply {
      setPadding(paddingPx, paddingPx, paddingPx, paddingPx)
      measure(
        View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
      )
      layout(0, 0, measuredWidth, measuredHeight)
    }
  }

  private fun sendTouch(
    view: PatternLockView,
    downTime: Long,
    action: Int,
    x: Float,
    y: Float,
    pointerId: Int = 0,
  ) {
    val ev = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
    // For single-pointer events, default pointerId is 0.
    assertEquals(pointerId, ev.getPointerId(0))
    view.onTouchEvent(ev)
    ev.recycle()
  }

  private fun dotCenterInView(view: PatternLockView, dot: Int): Offset {
    val m = view.gridMetrics()
    return Offset(m.centerX(dot), m.centerY(dot))
  }

  private fun dotCenterInComposeBounds(width: Float, height: Float, dot: Int): Offset {
    val col = dot % 3
    val row = dot / 3
    val cellW = width / 3f
    val cellH = height / 3f
    return Offset(col * cellW + cellW / 2f, row * cellH + cellH / 2f)
  }

  @Test
  fun `native PatternLockView tracks continuous drag zigzag fast sweeps slow moves knight moves and prevents duplicates`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val view = createMeasuredPatternView(context, widthPx = 720, heightPx = 720)

    var latestNodes = emptyList<Int>()
    var completedNodes: List<Int>? = null
    view.onNodesChangedListener = { latestNodes = it }
    view.onPatternCompletedListener = { completedNodes = it }

    // 1 & 2. Continuous multi-direction zigzag without lifting finger: 0 -> 1 -> 4 -> 3 -> 6 -> 7 -> 8
    val t0 = SystemClock.uptimeMillis()
    val zigzag = listOf(0, 1, 4, 3, 6, 7, 8)
    val startPt = dotCenterInView(view, zigzag.first())
    sendTouch(view, t0, MotionEvent.ACTION_DOWN, startPt.x, startPt.y)
    assertTrue(view.isGestureActive())
    assertEquals(listOf(0), latestNodes)

    for (targetDot in zigzag.drop(1)) {
      val pt = dotCenterInView(view, targetDot)
      sendTouch(view, t0, MotionEvent.ACTION_MOVE, pt.x, pt.y)
    }
    assertEquals(zigzag, latestNodes)
    assertEquals(null, completedNodes)

    val endPt = dotCenterInView(view, zigzag.last())
    sendTouch(view, t0, MotionEvent.ACTION_UP, endPt.x, endPt.y)
    assertFalse(view.isGestureActive())
    assertEquals(zigzag, completedNodes)

    // 3. Fast diagonal & horizontal sweep in a single ACTION_MOVE jump must not miss intermediate dots:
    //    0 -> 8 must include center 4; then 8 -> 6 must include bottom-middle 7.
    completedNodes = null
    val t1 = SystemClock.uptimeMillis()
    val p0 = dotCenterInView(view, 0)
    val p8 = dotCenterInView(view, 8)
    val p6 = dotCenterInView(view, 6)
    sendTouch(view, t1, MotionEvent.ACTION_DOWN, p0.x, p0.y)
    sendTouch(view, t1, MotionEvent.ACTION_MOVE, p8.x, p8.y)
    assertEquals(listOf(0, 4, 8), latestNodes)
    sendTouch(view, t1, MotionEvent.ACTION_MOVE, p6.x, p6.y)
    sendTouch(view, t1, MotionEvent.ACTION_UP, p6.x, p6.y)
    assertEquals(listOf(0, 4, 8, 7, 6), completedNodes)

    // 4. Slow incremental drag across 2 -> 5 -> 4 -> 1 -> 0 (many small interpolated steps)
    completedNodes = null
    val t2 = SystemClock.uptimeMillis()
    val slowWaypoints = listOf(2, 5, 4, 1, 0).map { dotCenterInView(view, it) }
    sendTouch(view, t2, MotionEvent.ACTION_DOWN, slowWaypoints[0].x, slowWaypoints[0].y)
    for (seg in 0 until slowWaypoints.lastIndex) {
      val a = slowWaypoints[seg]
      val b = slowWaypoints[seg + 1]
      for (step in 1..20) {
        val f = step / 20f
        sendTouch(
          view,
          t2,
          MotionEvent.ACTION_MOVE,
          a.x + (b.x - a.x) * f,
          a.y + (b.y - a.y) * f,
        )
      }
    }
    sendTouch(view, t2, MotionEvent.ACTION_UP, slowWaypoints.last().x, slowWaypoints.last().y)
    assertEquals(listOf(2, 5, 4, 1, 0), completedNodes)

    // 5. Knight move (0 -> 5 -> 6 -> 1) does NOT trigger neighboring dots 1 or 4 on the first leg,
    //    and duplicate prevention skips already-selected intermediate dot 4 in (4 -> 0 -> 8).
    completedNodes = null
    val t3 = SystemClock.uptimeMillis()
    val knightPts = listOf(0, 5, 6, 1).map { dotCenterInView(view, it) }
    sendTouch(view, t3, MotionEvent.ACTION_DOWN, knightPts[0].x, knightPts[0].y)
    knightPts.drop(1).forEach { pt -> sendTouch(view, t3, MotionEvent.ACTION_MOVE, pt.x, pt.y) }
    sendTouch(view, t3, MotionEvent.ACTION_UP, knightPts.last().x, knightPts.last().y)
    assertEquals(listOf(0, 5, 6, 1), completedNodes)

    completedNodes = null
    val t4 = SystemClock.uptimeMillis()
    val dupPts = listOf(4, 0, 8, 5).map { dotCenterInView(view, it) }
    sendTouch(view, t4, MotionEvent.ACTION_DOWN, dupPts[0].x, dupPts[0].y)
    dupPts.drop(1).forEach { pt -> sendTouch(view, t4, MotionEvent.ACTION_MOVE, pt.x, pt.y) }
    sendTouch(view, t4, MotionEvent.ACTION_UP, dupPts.last().x, dupPts.last().y)
    assertEquals(listOf(4, 0, 8, 5), completedNodes)
  }

  @Test
  fun `native PatternLockView handles ACTION_CANCEL clearing and secondary pointer tracking and grid padding sizes`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    // Test ACTION_CANCEL clears partial input and does not invoke completion
    val view = createMeasuredPatternView(context, widthPx = 500, heightPx = 360, paddingPx = 24)
    var latestNodes = emptyList<Int>()
    var completedCount = 0
    var cancelledCount = 0
    view.onNodesChangedListener = { latestNodes = it }
    view.onPatternCompletedListener = { completedCount++ }
    view.onPatternCancelledListener = { cancelledCount++ }

    val t0 = SystemClock.uptimeMillis()
    val p0 = dotCenterInView(view, 0)
    val p1 = dotCenterInView(view, 1)
    val p4 = dotCenterInView(view, 4)
    sendTouch(view, t0, MotionEvent.ACTION_DOWN, p0.x, p0.y)
    sendTouch(view, t0, MotionEvent.ACTION_MOVE, p1.x, p1.y)
    sendTouch(view, t0, MotionEvent.ACTION_MOVE, p4.x, p4.y)
    assertEquals(listOf(0, 1, 4), latestNodes)

    sendTouch(view, t0, MotionEvent.ACTION_CANCEL, p4.x, p4.y)
    assertFalse(view.isGestureActive())
    assertTrue(latestNodes.isEmpty())
    assertTrue(view.currentNodes().isEmpty())
    assertEquals(0, completedCount)
    assertEquals(1, cancelledCount)

    // Multi-pointer: primary pointer 0 draws 0 -> 3 -> 6 -> 7 while pointer 1 enters and lifts without breaking pointer 0
    var completedPattern: List<Int>? = null
    view.onPatternCompletedListener = { completedPattern = it }

    val down0 = MotionEvent.obtain(t0, t0 + 10, MotionEvent.ACTION_DOWN, p0.x, p0.y, 0)
    view.onTouchEvent(down0)
    down0.recycle()

    val p3 = dotCenterInView(view, 3)
    val p6 = dotCenterInView(view, 6)
    val p7 = dotCenterInView(view, 7)

    // Second finger touches down on dot 2 (pointerId=1) -> pointer 0 remains active
    val props =
      arrayOf(
        MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER },
        MotionEvent.PointerProperties().apply { id = 1; toolType = MotionEvent.TOOL_TYPE_FINGER },
      )
    val p2 = dotCenterInView(view, 2)
    val coordsDown1 =
      arrayOf(
        MotionEvent.PointerCoords().apply { x = p3.x; y = p3.y; pressure = 1f; size = 1f },
        MotionEvent.PointerCoords().apply { x = p2.x; y = p2.y; pressure = 1f; size = 1f },
      )
    val pDown1 =
      MotionEvent.obtain(
        t0,
        t0 + 20,
        MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
        2,
        props,
        coordsDown1,
        0,
        0,
        1f,
        1f,
        0,
        0,
        0,
        0,
      )
    view.onTouchEvent(pDown1)
    pDown1.recycle()

    // Move both pointers: only pointer 0 is tracked (p0 -> p6 crossing p3)
    val coordsMove =
      arrayOf(
        MotionEvent.PointerCoords().apply { x = p6.x; y = p6.y; pressure = 1f; size = 1f },
        MotionEvent.PointerCoords().apply { x = p8.x; y = p8.y; pressure = 1f; size = 1f },
      )
    val moveMulti =
      MotionEvent.obtain(t0, t0 + 30, MotionEvent.ACTION_MOVE, 2, props, coordsMove, 0, 0, 1f, 1f, 0, 0, 0, 0)
    view.onTouchEvent(moveMulti)
    moveMulti.recycle()
    assertEquals(listOf(0, 3, 6), latestNodes)

    // Secondary pointer lifts (ACTION_POINTER_UP for index 1) -> active gesture keeps going!
    val pUp1 =
      MotionEvent.obtain(
        t0,
        t0 + 40,
        MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
        2,
        props,
        coordsMove,
        0,
        0,
        1f,
        1f,
        0,
        0,
        0,
        0,
      )
    view.onTouchEvent(pUp1)
    pUp1.recycle()
    assertTrue(view.isGestureActive())
    assertEquals(null, completedPattern)

    // Primary pointer finishes on p7
    sendTouch(view, t0, MotionEvent.ACTION_MOVE, p7.x, p7.y)
    sendTouch(view, t0, MotionEvent.ACTION_UP, p7.x, p7.y)
    assertEquals(listOf(0, 3, 6, 7), completedPattern)

    // Compact small square view also stays properly aligned
    val compactView = createMeasuredPatternView(context, widthPx = 270, heightPx = 270)
    var compactCompleted: List<Int>? = null
    compactView.onPatternCompletedListener = { compactCompleted = it }
    val tc = SystemClock.uptimeMillis()
    val cPts = listOf(8, 4, 0, 1, 2).map { dotCenterInView(compactView, it) }
    sendTouch(compactView, tc, MotionEvent.ACTION_DOWN, cPts[0].x, cPts[0].y)
    cPts.drop(1).forEach { pt -> sendTouch(compactView, tc, MotionEvent.ACTION_MOVE, pt.x, pt.y) }
    sendTouch(compactView, tc, MotionEvent.ACTION_UP, cPts.last().x, cPts.last().y)
    assertEquals(listOf(8, 4, 0, 1, 2), compactCompleted)
  }

  private val p8: Offset = Offset(600f, 600f)

  @Test
  fun `end to end two stage pattern setup mismatch retry restart protect and continuous drag unlock`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (composeRule.activity.application as MandMsApplication).container
    var createdNoteId: Long? = null

    try {
      createdNoteId =
        runBlocking {
          container.noteRepository
            .createNote(title = "Pattern Secret", content = "Continuous drag verified.")
            .getOrThrow()
        }
      val noteId = createdNoteId

      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("home_grid_content").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("home_grid_content").performScrollToNode(hasTestTag("home_grid_note_card_$noteId"))
      composeRule.onNodeWithTag("home_grid_note_card_$noteId").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText("Continuous drag verified.").fetchSemanticsNodes().isNotEmpty() &&
          composeRule.onAllNodesWithTag("editor_more_button").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("editor_more_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("editor_protection_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("security_disclosure_continue").performClick()
      composeRule.waitForIdle()

      // Switch to Pattern setup -> Screen 1: Create Pattern
      composeRule.onNodeWithTag("setup_method_pattern").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("pattern_setup_stage_title").assertTextContains("Create Pattern", substring = true)
      assertTrue(composeRule.onAllNodesWithTag("setup_pattern_confirm_pad").fetchSemanticsNodes().isEmpty())

      // Attempt ACTION_CANCEL during continuous drag -> clears partial dots without error/advance
      composeRule.onNodeWithTag("setup_pattern_first_pad").performScrollTo()
      composeRule.onNodeWithTag("setup_pattern_first_pad").performTouchInput {
        val w = width.toFloat()
        val h = height.toFloat()
        down(dotCenterInComposeBounds(w, h, 0))
        moveTo(dotCenterInComposeBounds(w, h, 1))
        moveTo(dotCenterInComposeBounds(w, h, 4))
        cancel()
      }
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("setup_pattern_first_status").assertTextContains("Drag across at least 4 dots")
      composeRule.onNodeWithTag("pattern_setup_stage_title").assertTextContains("Create Pattern", substring = true)

      // Attempt < 4 dots (0 -> 1 -> 2) -> stays on Screen 1, shows error, clears grid
      composeRule.onNodeWithTag("setup_pattern_first_pad").performScrollTo()
      composeRule.onNodeWithTag("setup_pattern_first_pad").performTouchInput {
        val w = width.toFloat()
        val h = height.toFloat()
        down(dotCenterInComposeBounds(w, h, 0))
        moveTo(dotCenterInComposeBounds(w, h, 2))
        up()
      }
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("setup_error_text").assertIsDisplayed()
      composeRule.onNodeWithTag("pattern_setup_stage_title").assertTextContains("Create Pattern", substring = true)
      composeRule.onNodeWithTag("setup_pattern_first_status").assertTextContains("Drag across at least 4 dots")

      // Fast continuous diagonal+horizontal sweep (0 -> 8 -> 6) must capture intermediates 4 and 7 -> advances to Screen 2
      composeRule.onNodeWithTag("setup_pattern_first_pad").performScrollTo()
      composeRule.onNodeWithTag("setup_pattern_first_pad").performTouchInput {
        val w = width.toFloat()
        val h = height.toFloat()
        down(dotCenterInComposeBounds(w, h, 0))
        moveTo(dotCenterInComposeBounds(w, h, 8))
        moveTo(dotCenterInComposeBounds(w, h, 6))
        up()
      }
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("setup_pattern_confirm_pad").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("pattern_setup_stage_title").assertTextContains("Confirm Pattern", substring = true)
      composeRule.onNodeWithTag("setup_pattern_confirm_status").assertTextContains("Drag across at least 4 dots")

      // Enter different pattern on Screen 2 (0 -> 3 -> 4 -> 5) -> rejected, shows mismatch error, clears grid
      composeRule.onNodeWithTag("setup_pattern_confirm_pad").performScrollTo()
      composeRule.onNodeWithTag("setup_pattern_confirm_pad").performTouchInput {
        val w = width.toFloat()
        val h = height.toFloat()
        down(dotCenterInComposeBounds(w, h, 0))
        moveTo(dotCenterInComposeBounds(w, h, 3))
        moveTo(dotCenterInComposeBounds(w, h, 5)) // fast jump across 4!
        up()
      }
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("setup_error_text").assertIsDisplayed()
      composeRule.onNodeWithTag("setup_error_text").assertTextContains("do not match", substring = true)
      composeRule.onNodeWithTag("setup_pattern_confirm_status").assertTextContains("Drag across at least 4 dots")

      // Restart setup -> returns to Screen 1 with empty grid so we can draw a different pattern
      composeRule.onNodeWithTag("setup_pattern_restart_button").performScrollTo()
      composeRule.onNodeWithTag("setup_pattern_restart_button").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("setup_pattern_first_pad").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("pattern_setup_stage_title").assertTextContains("Create Pattern", substring = true)
      composeRule.onNodeWithTag("setup_pattern_first_status").assertTextContains("Drag across at least 4 dots")

      // Create a multi-direction pattern [2, 1, 0, 3, 6, 7] continuously and confirm it on Screen 2
      val chosenPattern = listOf(2, 1, 0, 3, 6, 7)
      composeRule.onNodeWithTag("setup_pattern_first_pad").performScrollTo()
      composeRule.onNodeWithTag("setup_pattern_first_pad").performTouchInput {
        val w = width.toFloat()
        val h = height.toFloat()
        down(dotCenterInComposeBounds(w, h, chosenPattern.first()))
        chosenPattern.drop(1).forEach { dot -> moveTo(dotCenterInComposeBounds(w, h, dot)) }
        up()
      }
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("setup_pattern_confirm_pad").fetchSemanticsNodes().isNotEmpty()
      }

      // Confirm matching pattern by dragging continuously across the same dots
      composeRule.onNodeWithTag("setup_pattern_confirm_pad").performScrollTo()
      composeRule.onNodeWithTag("setup_pattern_confirm_pad").performTouchInput {
        val w = width.toFloat()
        val h = height.toFloat()
        down(dotCenterInComposeBounds(w, h, chosenPattern.first()))
        chosenPattern.drop(1).forEach { dot -> moveTo(dotCenterInComposeBounds(w, h, dot)) }
        up()
      }

      // Mandatory one-time offline recovery code acknowledgment step
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("recovery_code_display").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("setup_recovery_saved_checkbox").performScrollTo().performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("setup_confirm_button").performClick()

      // Note becomes protected cleanly; Argon2id + AES-GCM record stores no plaintext sequence
      composeRule.waitUntil(10_000) {
        runBlocking { container.noteRepository.getNoteById(noteId).getOrNull()?.isProtected == true }
      }
      val storedNote = runBlocking { container.noteRepository.getNoteById(noteId).getOrThrow()!! }
      assertEquals("", storedNote.content)
      assertNotNull(storedNote.encryptedContent)
      val securityRecord =
        runBlocking {
          container.database.securityDao()
            .getRecord(container.securityManager.recordKey(ProtectedScope.NOTE, noteId))
        }
      assertNotNull(securityRecord)
      assertEquals(PrimaryAuthMethod.PATTERN.name, securityRecord!!.authMethod)
      assertFalse(securityRecord.credentialWrappedDekBase64.contains("2-1-0-3-6-7"))

      // Lock the note now so SecurityUnlockGate appears
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("editor_more_button").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("editor_more_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("editor_protection_button").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("manage_lock_now_button").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("manage_lock_now_button").performScrollTo().performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("unlock_pattern_pad").fetchSemanticsNodes().isNotEmpty()
      }

      // Attempt wrong pattern by continuous drag -> rejected and grid clears
      composeRule.onNodeWithTag("unlock_pattern_pad").performScrollTo()
      composeRule.onNodeWithTag("unlock_pattern_pad").performTouchInput {
        val w = width.toFloat()
        val h = height.toFloat()
        down(dotCenterInComposeBounds(w, h, 0))
        moveTo(dotCenterInComposeBounds(w, h, 4))
        moveTo(dotCenterInComposeBounds(w, h, 8))
        moveTo(dotCenterInComposeBounds(w, h, 7))
        up()
      }
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("unlock_error_message").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("unlock_pattern_status").assertTextContains("Drag across at least 4 dots")

      // Drag the saved pattern continuously on SecurityUnlockGate -> authenticates and decrypts note!
      composeRule.onNodeWithTag("unlock_pattern_pad").performScrollTo()
      composeRule.onNodeWithTag("unlock_pattern_pad").performTouchInput {
        val w = width.toFloat()
        val h = height.toFloat()
        down(dotCenterInComposeBounds(w, h, chosenPattern.first()))
        chosenPattern.drop(1).forEach { dot -> moveTo(dotCenterInComposeBounds(w, h, dot)) }
        up()
      }
      composeRule.waitUntil(10_000) {
        composeRule.onAllNodesWithTag("unlock_pattern_pad").fetchSemanticsNodes().isEmpty()
      }
      composeRule.onNodeWithText("Continuous drag verified.").assertIsDisplayed()
    } finally {
      createdNoteId?.let { id ->
        runBlocking {
          container.securityManager.lockAll()
          container.noteRepository.deleteNote(id)
        }
      }
      shadowOf(Looper.getMainLooper()).idle()
    }
  }

  @Test
  fun `change auth method dialog supports two stage pattern creation via continuous drag`() {
    val container = (composeRule.activity.application as MandMsApplication).container
    var createdNoteId: Long? = null

    try {
      createdNoteId =
        runBlocking {
          val id =
            container.noteRepository
              .createNote(title = "Change To Pattern", content = "Switch from PIN to pattern.")
              .getOrThrow()
          container.securityManager.protectNote(id, PrimaryAuthMethod.PIN, "1234").getOrThrow()
          id
        }
      val noteId = createdNoteId

      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("home_grid_content").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("home_grid_content").performScrollToNode(hasTestTag("home_grid_note_card_$noteId"))
      composeRule.onNodeWithTag("home_grid_note_card_$noteId").performClick()

      // protectNote leaves the note unlocked in session; wait for full note load before opening Manage dialog
      composeRule.waitUntil(10_000) {
        composeRule.onAllNodesWithText("Switch from PIN to pattern.").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("editor_more_button").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("editor_more_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("editor_protection_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("manage_change_auth_button").performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("change_current_pin").performTextInput("1234")
      composeRule.onNodeWithTag("change_new_method_pattern").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("change_pattern_stage_title").assertTextContains("Create New Pattern", substring = true)

      // Draw pattern 6 -> 4 -> 2 -> 5 continuously (6->2 crosses center 4!)
      val newPat = listOf(6, 4, 2, 5)
      composeRule.onNodeWithTag("change_new_pattern_pad").performScrollTo()
      composeRule.onNodeWithTag("change_new_pattern_pad").performTouchInput {
        val w = width.toFloat()
        val h = height.toFloat()
        down(dotCenterInComposeBounds(w, h, 6))
        moveTo(dotCenterInComposeBounds(w, h, 2))
        moveTo(dotCenterInComposeBounds(w, h, 5))
        up()
      }
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("change_confirm_pattern_pad").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("change_pattern_stage_title").assertTextContains("Confirm New Pattern", substring = true)

      // Mismatch attempt on Screen 2 -> shows error, stays on Confirm stage
      composeRule.onNodeWithTag("change_confirm_pattern_pad").performScrollTo()
      composeRule.onNodeWithTag("change_confirm_pattern_pad").performTouchInput {
        val w = width.toFloat()
        val h = height.toFloat()
        down(dotCenterInComposeBounds(w, h, 0))
        moveTo(dotCenterInComposeBounds(w, h, 1))
        moveTo(dotCenterInComposeBounds(w, h, 4))
        moveTo(dotCenterInComposeBounds(w, h, 7))
        up()
      }
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("change_error_text").assertTextContains("do not match", substring = true)

      // Confirm with exact drag -> automatically applies & closes ChangeAuthMethodDialog
      composeRule.onNodeWithTag("change_confirm_pattern_pad").performScrollTo()
      composeRule.onNodeWithTag("change_confirm_pattern_pad").performTouchInput {
        val w = width.toFloat()
        val h = height.toFloat()
        down(dotCenterInComposeBounds(w, h, newPat.first()))
        newPat.drop(1).forEach { dot -> moveTo(dotCenterInComposeBounds(w, h, dot)) }
        up()
      }

      composeRule.waitUntil(10_000) {
        runBlocking {
          container.securityManager.getStatus(ProtectedScope.NOTE, noteId).authMethod ==
            PrimaryAuthMethod.PATTERN
        }
      }

      // Verify new pattern authenticates when locked
      runBlocking { container.securityManager.lockItem(ProtectedScope.NOTE, noteId) }
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("unlock_pattern_pad").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("unlock_pattern_pad").performScrollTo()
      composeRule.onNodeWithTag("unlock_pattern_pad").performTouchInput {
        val w = width.toFloat()
        val h = height.toFloat()
        down(dotCenterInComposeBounds(w, h, newPat.first()))
        newPat.drop(1).forEach { dot -> moveTo(dotCenterInComposeBounds(w, h, dot)) }
        up()
      }
      composeRule.waitUntil(10_000) {
        composeRule.onAllNodesWithTag("unlock_pattern_pad").fetchSemanticsNodes().isEmpty()
      }
      composeRule.onNodeWithText("Switch from PIN to pattern.").assertIsDisplayed()
    } finally {
      createdNoteId?.let { id ->
        runBlocking {
          container.securityManager.lockAll()
          container.noteRepository.deleteNote(id)
        }
      }
      shadowOf(Looper.getMainLooper()).idle()
    }
  }
}
