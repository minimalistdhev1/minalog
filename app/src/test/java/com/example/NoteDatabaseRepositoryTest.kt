package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.repository.NoteFilter
import com.example.data.repository.RoomNoteRepository
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NoteDatabaseRepositoryTest {

  private lateinit var context: Context
  private lateinit var dbFile: File
  private lateinit var database: AppDatabase
  private lateinit var repository: RoomNoteRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    dbFile = File(context.cacheDir, "test_mandms_${System.nanoTime()}.db")
    database = openDatabase()
    repository = RoomNoteRepository(database.noteDao(), Dispatchers.Unconfined)
  }

  @After
  fun tearDown() {
    if (database.isOpen) {
      database.close()
    }
    dbFile.delete()
    File("${dbFile.path}-wal").delete()
    File("${dbFile.path}-shm").delete()
  }

  private fun openDatabase(): AppDatabase {
    return Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
      .allowMainThreadQueries()
      .build()
  }

  @Test
  fun `create and retrieve note`() = runTest {
    val id =
      repository
        .createNote(
          title = "Morning Clarity",
          content = "Begin slowly and pay attention to what matters.",
          isFavourite = false,
          isDailyAffirmation = true,
        )
        .getOrThrow()

    assertTrue(id > 0L)

    val fetched = repository.getNoteById(id).getOrThrow()
    assertNotNull(fetched)
    assertEquals("Morning Clarity", fetched?.title)
    assertEquals("Begin slowly and pay attention to what matters.", fetched?.content)
    assertTrue(fetched?.isDailyAffirmation == true)

    val allNotes = repository.observeNotes(NoteFilter.ALL, "").first()
    assertEquals(1, allNotes.size)
  }

  @Test
  fun `edit existing note updates title content and timestamp`() = runTest {
    val id = repository.createNote(title = "Draft", content = "Initial thought").getOrThrow()
    val original = repository.getNoteById(id).getOrThrow()!!

    repository
      .updateNote(original.copy(title = "Refined Thought", content = "Updated body text"))
      .getOrThrow()

    val updated = repository.getNoteById(id).getOrThrow()!!
    assertEquals("Refined Thought", updated.title)
    assertEquals("Updated body text", updated.content)
    assertTrue(updated.updatedAt >= original.updatedAt)
  }

  @Test
  fun `delete note removes it from database`() = runTest {
    val id = repository.createNote(title = "Temporary", content = "To be deleted").getOrThrow()
    assertNotNull(repository.getNoteById(id).getOrThrow())

    repository.deleteNote(id).getOrThrow()

    assertNull(repository.getNoteById(id).getOrThrow())
    val allNotes = repository.observeNotes(NoteFilter.ALL, "").first()
    assertTrue(allNotes.isEmpty())
  }

  @Test
  fun `toggle favourite updates status and filters correctly`() = runTest {
    val favId = repository.createNote(title = "Starred", content = "Keep this close").getOrThrow()
    repository.createNote(title = "Regular", content = "Everyday observation").getOrThrow()

    repository.toggleFavourite(favId, true).getOrThrow()

    val favourites = repository.observeNotes(NoteFilter.FAVOURITES, "").first()
    assertEquals(1, favourites.size)
    assertEquals(favId, favourites.first().id)
    assertTrue(favourites.first().isFavourite)

    repository.toggleFavourite(favId, false).getOrThrow()
    val afterUnstar = repository.observeNotes(NoteFilter.FAVOURITES, "").first()
    assertTrue(afterUnstar.isEmpty())
  }

  @Test
  fun `search matches both title and content`() = runTest {
    repository.createNote(title = "Ocean Breeze", content = "Quiet shore at dawn").getOrThrow()
    repository
      .createNote(title = "Evening Walk", content = "Watched the golden sunset near pine trees")
      .getOrThrow()
    repository.createNote(title = "100% Focus", content = "Escaped wildcard test").getOrThrow()

    val byTitle = repository.observeNotes(NoteFilter.ALL, "ocean").first()
    assertEquals(1, byTitle.size)
    assertEquals("Ocean Breeze", byTitle.first().title)

    val byContent = repository.observeNotes(NoteFilter.ALL, "pine trees").first()
    assertEquals(1, byContent.size)
    assertEquals("Evening Walk", byContent.first().title)

    val wildcardLiteral = repository.observeNotes(NoteFilter.ALL, "100%").first()
    assertEquals(1, wildcardLiteral.size)
    assertEquals("100% Focus", wildcardLiteral.first().title)
  }

  @Test
  fun `notes persist across database close and application recreation`() = runTest {
    val id =
      repository
        .createNote(
          title = "Persistent Anchor",
          content = "Still here after closing and reopening.",
          isFavourite = true,
          isDailyAffirmation = true,
        )
        .getOrThrow()

    // Simulate app termination / database shutdown
    database.close()

    // Reopen fresh Room instance backed by the same SQLite file
    database = openDatabase()
    val recreatedRepository = RoomNoteRepository(database.noteDao(), Dispatchers.Unconfined)

    val restored = recreatedRepository.getNoteById(id).getOrThrow()
    assertNotNull(restored)
    assertEquals("Persistent Anchor", restored?.title)
    assertEquals("Still here after closing and reopening.", restored?.content)
    assertTrue(restored?.isFavourite == true)
    assertTrue(restored?.isDailyAffirmation == true)
  }
}
