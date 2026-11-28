package io.kotelliada.marky.feature.note.presentation.note

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.containsOnly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isTrue
import io.kotelliada.marky.core.domain.note.Note
import io.kotelliada.marky.core.domain.util.DataError
import io.kotelliada.marky.core.filepicker.SaveFileResult
import io.kotelliada.marky.core.markdown.MarkdownBlock
import io.kotelliada.marky.core.markdown.MarkdownFormat
import io.kotelliada.marky.core.presentation.time.TimeSince
import io.kotelliada.marky.core.presentation.util.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class NoteViewModelTest {

    // Break vectors:
    // - before the note is read: nothing is editable; a note that doesn't exist closes the screen
    // - later reads after saving must not overwrite what is being typed, but refresh pin, meta
    // - autosave: only after a quiet 500 ms, one save for many keystrokes, none for caret moves,
    //   the last change still saved when the screen closes, nothing saved after deleting
    // - save failures: one message per failure streak, device full told apart, a vanished note silent
    // - title: pasted line breaks; emoji kept
    // - modes: preview parses the unsaved text; toolbar only in Edit and not while the title has focus
    // - tasks: a tick writes [x] and saves; a stale offset does nothing
    // - pin: optimistic, reverted on failure with the right message
    // - export: Untitled file name, saved name from the dialog, failure names the file, cancel is silent
    // - delete: confirm flow, failure keeps the note and unsaved text, already gone counts as deleted

    private val start = Instant.parse("2026-11-23T12:00:00Z")
    private lateinit var clock: FakeClock
    private lateinit var repository: FakeNoteRepository
    private val note = Note(
        id = 7,
        title = "Lisbon trip",
        body = "Hotel is near *Príncipe Real*.\n\n- [ ] Tram 28 pass",
        plainText = "Hotel is near Príncipe Real. Tram 28 pass",
        pinned = false,
        createdAt = Instant.parse("2026-11-01T09:00:00Z"),
        editedAt = Instant.parse("2026-11-23T09:00:00Z"),
    )

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        clock = FakeClock(start)
        repository = FakeNoteRepository(clock).apply { put(note) }
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(isNew: Boolean = false, noteId: Long = note.id): NoteViewModel {
        val viewModel = NoteViewModel(
            noteId = noteId,
            isNew = isNew,
            noteRepository = repository,
            noteFileCodec = FakeNoteFileCodec(),
            clock = clock,
            timeZone = TimeZone.UTC,
            applicationScope = ApplicationScope(CoroutineScope(UnconfinedTestDispatcher(testScheduler))),
        )
        // Keep the state hot, as the screen does; unconfined so it is current before each assertion.
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val NoteViewModel.current get() = state.value

    private fun NoteViewModel.type(text: String, selection: TextRange = TextRange(text.length)) =
        onAction(NoteAction.OnBodyChange(TextFieldValue(text, selection)))

    // ---------- Loading ----------

    @Test
    fun `an existing note opens in preview with its text parsed and the caret at the end`() = runTest {
        val state = viewModel().current
        assertThat(state.isLoaded).isTrue()
        assertThat(state.mode).isEqualTo(NoteMode.Preview)
        assertThat(state.title).isEqualTo("Lisbon trip")
        assertThat(state.body.selection).isEqualTo(TextRange(note.body.length))
        assertThat(state.blocks.map { it::class }).containsExactly(MarkdownBlock.Paragraph::class, MarkdownBlock.TaskList::class)
        assertThat(state.wordCount).isEqualTo(8)
        assertThat(state.editedAt).isEqualTo(TimeSince.Hours(3))
    }

    @Test
    fun `a new note opens in edit`() = runTest {
        val state = viewModel(isNew = true).current
        assertThat(state.mode).isEqualTo(NoteMode.Edit)
        assertThat(state.isNew).isTrue()
    }

    @Test
    fun `nothing can be changed before the note is read`() = runTest {
        repository.notes.value = emptyMap()
        val viewModel = viewModel()
        viewModel.onAction(NoteAction.OnTitleChange("typed too early"))
        repository.put(note)
        assertThat(viewModel.current.title).isEqualTo("Lisbon trip")
        assertThat(repository.updates).isEmpty()
    }

    @Test
    fun `a note that does not exist closes the screen`() = runTest {
        val viewModel = viewModel(noteId = 404)
        viewModel.events.test { assertThat(awaitItem()).isEqualTo(NoteEvent.NoteMissing) }
    }

    @Test
    fun `a note deleted elsewhere closes the screen`() = runTest {
        val viewModel = viewModel()
        viewModel.events.test {
            repository.notes.value = emptyMap()
            assertThat(awaitItem()).isEqualTo(NoteEvent.NoteMissing)
        }
    }

    // ---------- Autosave ----------

    @Test
    fun `typing saves once - 500 ms after the last keystroke - with the latest text`() = runTest {
        val viewModel = viewModel(isNew = true)
        viewModel.type("O")
        advanceTimeBy(300.milliseconds)
        viewModel.type("Oa")
        advanceTimeBy(499.milliseconds)
        assertThat(repository.updates).isEmpty()
        advanceTimeBy(2.milliseconds)
        assertThat(repository.updates).containsExactly("Lisbon trip" to "Oa")
    }

    @Test
    fun `moving the caret or selecting does not save`() = runTest {
        val viewModel = viewModel(isNew = true)
        viewModel.type(note.body, TextRange(0, 5))
        advanceTimeBy(1.minutes)
        assertThat(repository.updates).isEmpty()
    }

    @Test
    fun `a save coming back does not overwrite text typed meanwhile but refreshes the meta`() = runTest {
        val viewModel = viewModel(isNew = true)
        viewModel.type("first")
        clock.now = start + 2.hours
        advanceTimeBy(600.milliseconds)
        viewModel.type("first, then more")
        repository.put(repository.notes.value.getValue(note.id).copy(body = "first", pinned = true))
        assertThat(viewModel.current.body.text).isEqualTo("first, then more")
        assertThat(viewModel.current.isPinned).isTrue()
        assertThat(viewModel.current.editedAt).isEqualTo(TimeSince.JustNow)
    }

    @Test
    fun `the last change is saved when the screen closes before the delay`() = runTest {
        val viewModel = viewModel(isNew = true)
        val store = ViewModelStore().apply { put("note", viewModel) }
        viewModel.type("written just before leaving")
        store.clear()
        assertThat(repository.updates).containsExactly("Lisbon trip" to "written just before leaving")
    }

    @Test
    fun `closing without changes saves nothing`() = runTest {
        val viewModel = viewModel()
        ViewModelStore().apply { put("note", viewModel) }.clear()
        assertThat(repository.updates).isEmpty()
    }

    @Test
    fun `pasted line breaks in the title become spaces and emoji stay`() = runTest {
        val viewModel = viewModel()
        viewModel.onAction(NoteAction.OnTitleChange("Lisbon\r\ntrip 👨‍👩‍👧‍👦\n2026"))
        assertThat(viewModel.current.title).isEqualTo("Lisbon trip 👨‍👩‍👧‍👦 2026")
    }

    // ---------- Save failures ----------

    @Test
    fun `a failing save shows one message until a save succeeds again`() = runTest {
        val viewModel = viewModel(isNew = true)
        repository.updateError = DataError.Local.UNKNOWN
        viewModel.events.test {
            viewModel.type("a")
            advanceTimeBy(600.milliseconds)
            assertThat(awaitItem()).isEqualTo(NoteEvent.ShowMessage(NoteMessage.SaveFailed("Lisbon trip", isDeviceFull = false)))
            viewModel.type("ab")
            advanceTimeBy(600.milliseconds)
            expectNoEvents()
            repository.updateError = null
            viewModel.type("abc")
            advanceTimeBy(600.milliseconds)
            repository.updateError = DataError.Local.DISK_FULL
            viewModel.type("abcd")
            advanceTimeBy(600.milliseconds)
            assertThat(awaitItem()).isEqualTo(NoteEvent.ShowMessage(NoteMessage.SaveFailed("Lisbon trip", isDeviceFull = true)))
        }
    }

    @Test
    fun `text that failed to save is saved again when the screen closes`() = runTest {
        val viewModel = viewModel(isNew = true)
        repository.updateError = DataError.Local.UNKNOWN
        viewModel.type("keep me")
        advanceTimeBy(600.milliseconds)
        repository.updateError = null
        ViewModelStore().apply { put("note", viewModel) }.clear()
        assertThat(repository.updates.last()).isEqualTo("Lisbon trip" to "keep me")
    }

    // ---------- Modes and toolbar ----------

    @Test
    fun `switching to preview shows the unsaved text`() = runTest {
        val viewModel = viewModel(isNew = true)
        viewModel.type("## Day 2")
        viewModel.onAction(NoteAction.OnModeChange(NoteMode.Preview))
        assertThat(viewModel.current.blocks.single()).isInstanceOf(MarkdownBlock.Heading::class)
        viewModel.onAction(NoteAction.OnToggleMode)
        assertThat(viewModel.current.mode).isEqualTo(NoteMode.Edit)
    }

    @Test
    fun `active formats follow the selection in edit`() = runTest {
        val viewModel = viewModel(isNew = true)
        val start = note.body.indexOf("Príncipe")
        viewModel.type(note.body, TextRange(start, start + "Príncipe Real".length))
        assertThat(viewModel.current.activeFormats).containsOnly(MarkdownFormat.Italic)
    }

    @Test
    fun `a toolbar tool formats the selection and saves`() = runTest {
        val viewModel = viewModel(isNew = true)
        viewModel.type("Go 😀 now", TextRange(3, 5))
        viewModel.onAction(NoteAction.OnToolClick(MarkdownFormat.Bold))
        assertThat(viewModel.current.body).isEqualTo(TextFieldValue("Go **😀** now", TextRange(5, 7)))
        assertThat(viewModel.current.activeFormats).containsOnly(MarkdownFormat.Bold)
        advanceTimeBy(600.milliseconds)
        assertThat(repository.updates.last().second).isEqualTo("Go **😀** now")
    }

    @Test
    fun `the toolbar does nothing while the title has focus or in preview`() = runTest {
        val viewModel = viewModel(isNew = true)
        viewModel.type("text", TextRange(0, 4))
        viewModel.onAction(NoteAction.OnTitleFocusChange(true))
        assertThat(viewModel.current.isToolbarEnabled).isFalse()
        viewModel.onAction(NoteAction.OnToolClick(MarkdownFormat.Bold))
        assertThat(viewModel.current.body.text).isEqualTo("text")
        viewModel.onAction(NoteAction.OnTitleFocusChange(false))
        viewModel.onAction(NoteAction.OnModeChange(NoteMode.Preview))
        viewModel.onAction(NoteAction.OnToolClick(MarkdownFormat.Bold))
        assertThat(viewModel.current.body.text).isEqualTo("text")
    }

    // ---------- Tasks ----------

    @Test
    fun `ticking a task writes x into the text - updates the preview and saves`() = runTest {
        val viewModel = viewModel()
        val task = (viewModel.current.blocks[1] as MarkdownBlock.TaskList).items.single()
        viewModel.onAction(NoteAction.OnTaskToggle(task.checkboxOffset))
        assertThat(viewModel.current.body.text).isEqualTo("Hotel is near *Príncipe Real*.\n\n- [x] Tram 28 pass")
        assertThat((viewModel.current.blocks[1] as MarkdownBlock.TaskList).items.single().checked).isTrue()
        advanceTimeBy(600.milliseconds)
        assertThat(repository.updates.single().second).isEqualTo("Hotel is near *Príncipe Real*.\n\n- [x] Tram 28 pass")
    }

    @Test
    fun `a task offset that no longer points at a box does nothing`() = runTest {
        val viewModel = viewModel()
        viewModel.onAction(NoteAction.OnTaskToggle(0))
        viewModel.onAction(NoteAction.OnTaskToggle(Int.MAX_VALUE))
        advanceTimeBy(1.minutes)
        assertThat(viewModel.current.body.text).isEqualTo(note.body)
        assertThat(repository.updates).isEmpty()
    }

    // ---------- Pin and menu ----------

    @Test
    fun `pinning shows at once - closes the menu and is not an edit`() = runTest {
        val viewModel = viewModel()
        viewModel.onAction(NoteAction.OnMenuClick)
        viewModel.onAction(NoteAction.OnPinClick)
        assertThat(viewModel.current.isPinned).isTrue()
        assertThat(viewModel.current.isMenuOpen).isFalse()
        assertThat(repository.pinCalls).containsExactly(true)
        assertThat(repository.updates).isEmpty()
    }

    @Test
    fun `a failed unpin goes back to pinned and says so`() = runTest {
        repository.put(note.copy(pinned = true))
        val viewModel = viewModel()
        repository.pinError = DataError.Local.UNKNOWN
        viewModel.events.test {
            viewModel.onAction(NoteAction.OnPinClick)
            assertThat(awaitItem()).isEqualTo(NoteEvent.ShowMessage(NoteMessage.PinFailed("Lisbon trip", wasPinning = false)))
        }
        assertThat(viewModel.current.isPinned).isTrue()
    }

    // ---------- Export ----------

    @Test
    fun `export saves the note as its title - Untitled when there is none`() = runTest {
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onAction(NoteAction.OnExportClick("Untitled"))
            assertThat((awaitItem() as NoteEvent.SaveFile).file.fileName).isEqualTo("Lisbon trip.md")
            viewModel.onAction(NoteAction.OnTitleChange(""))
            viewModel.onAction(NoteAction.OnExportClick("Untitled"))
            assertThat((awaitItem() as NoteEvent.SaveFile).file.fileName).isEqualTo("Untitled.md")
        }
    }

    @Test
    fun `the export message names the file as saved - or as offered when it failed - and cancel says nothing`() = runTest {
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onAction(NoteAction.OnExportClick("Untitled"))
            awaitItem()
            viewModel.onAction(NoteAction.OnExportResult(SaveFileResult.Saved("Lisbon 2026.md")))
            assertThat(awaitItem()).isEqualTo(NoteEvent.ShowMessage(NoteMessage.Exported("Lisbon 2026.md")))
            viewModel.onAction(NoteAction.OnExportResult(SaveFileResult.Failed))
            assertThat(awaitItem()).isEqualTo(NoteEvent.ShowMessage(NoteMessage.ExportFailed("Lisbon trip.md")))
            viewModel.onAction(NoteAction.OnExportResult(SaveFileResult.Cancelled))
            expectNoEvents()
        }
    }

    // ---------- Delete ----------

    @Test
    fun `delete asks first - then deletes without reporting the note as missing`() = runTest {
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onAction(NoteAction.OnMenuClick)
            viewModel.onAction(NoteAction.OnDeleteClick)
            assertThat(viewModel.current.isDeleteDialogVisible).isTrue()
            assertThat(viewModel.current.isMenuOpen).isFalse()
            viewModel.onAction(NoteAction.OnDeleteConfirm)
            assertThat(awaitItem()).isEqualTo(NoteEvent.NoteDeleted)
            expectNoEvents()
        }
        assertThat(viewModel.current.isDeleteDialogVisible).isFalse()
    }

    @Test
    fun `cancelling the dialog keeps the note`() = runTest {
        val viewModel = viewModel()
        viewModel.onAction(NoteAction.OnDeleteClick)
        viewModel.onAction(NoteAction.OnDeleteDismiss)
        assertThat(viewModel.current.isDeleteDialogVisible).isFalse()
        assertThat(repository.deleteCalls).isEqualTo(0)
    }

    @Test
    fun `unsaved text is not saved after deleting - even when the screen closes`() = runTest {
        val viewModel = viewModel(isNew = true)
        viewModel.type("about to be deleted")
        viewModel.onAction(NoteAction.OnDeleteClick)
        viewModel.onAction(NoteAction.OnDeleteConfirm)
        advanceTimeBy(1.minutes)
        ViewModelStore().apply { put("note", viewModel) }.clear()
        assertThat(repository.updates).isEmpty()
    }

    @Test
    fun `a failed delete says so and keeps saving the text`() = runTest {
        val viewModel = viewModel(isNew = true)
        repository.deleteError = DataError.Local.UNKNOWN
        viewModel.events.test {
            viewModel.type("still here")
            viewModel.onAction(NoteAction.OnDeleteClick)
            viewModel.onAction(NoteAction.OnDeleteConfirm)
            assertThat(awaitItem()).isEqualTo(NoteEvent.ShowMessage(NoteMessage.DeleteFailed("Lisbon trip")))
        }
        advanceTimeBy(600.milliseconds)
        assertThat(repository.updates.last().second).isEqualTo("still here")
    }

    @Test
    fun `a note already gone counts as deleted`() = runTest {
        val viewModel = viewModel()
        repository.deleteError = DataError.Local.NOT_FOUND
        viewModel.events.test {
            viewModel.onAction(NoteAction.OnDeleteConfirm)
            assertThat(awaitItem()).isEqualTo(NoteEvent.NoteDeleted)
        }
    }

    // ---------- Meta ----------

    @Test
    fun `the meta moves on every minute`() = runTest {
        val viewModel = viewModel()
        assertThat(viewModel.current.editedAt).isEqualTo(TimeSince.Hours(3))
        clock.now = start + 1.hours
        advanceTimeBy(1.minutes + 1.milliseconds)
        assertThat(viewModel.current.editedAt).isEqualTo(TimeSince.Hours(4))
    }

    @Test
    fun `words are counted across any whitespace - emoji included`() {
        assertThat(NoteViewModel.countWords("")).isEqualTo(0)
        assertThat(NoteViewModel.countWords("   \n\t ")).isEqualTo(0)
        assertThat(NoteViewModel.countWords(" Oat  milk\n👍🏽 Lemons ")).isEqualTo(4)
    }
}
