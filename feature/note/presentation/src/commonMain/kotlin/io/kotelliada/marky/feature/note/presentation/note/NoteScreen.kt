package io.kotelliada.marky.feature.note.presentation.note

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.kotelliada.marky.core.designsystem.components.MarkyAppBar
import io.kotelliada.marky.core.designsystem.components.MarkyAppBarDefaults
import io.kotelliada.marky.core.designsystem.components.MarkyButton
import io.kotelliada.marky.core.designsystem.components.MarkyButtonVariant
import io.kotelliada.marky.core.designsystem.components.MarkyDialog
import io.kotelliada.marky.core.designsystem.components.MarkyEmptyState
import io.kotelliada.marky.core.designsystem.components.MarkyFormattingToolbar
import io.kotelliada.marky.core.designsystem.components.MarkyIconButton
import io.kotelliada.marky.core.designsystem.components.MarkyIconToggleButton
import io.kotelliada.marky.core.designsystem.components.MarkyLayoutDefaults
import io.kotelliada.marky.core.designsystem.components.MarkyMenu
import io.kotelliada.marky.core.designsystem.components.MarkyMenuDivider
import io.kotelliada.marky.core.designsystem.components.MarkyMenuItem
import io.kotelliada.marky.core.designsystem.components.MarkyNoteColumn
import io.kotelliada.marky.core.designsystem.components.MarkyNoteLayout
import io.kotelliada.marky.core.designsystem.components.MarkyNoteMeta
import io.kotelliada.marky.core.designsystem.components.MarkySegmentedControl
import io.kotelliada.marky.core.designsystem.components.MarkyShortcut
import io.kotelliada.marky.core.designsystem.components.MarkySnackbarHost
import io.kotelliada.marky.core.designsystem.components.MarkySnackbarResult
import io.kotelliada.marky.core.designsystem.components.MarkyTitleField
import io.kotelliada.marky.core.designsystem.components.MarkyToolbarPlacement
import io.kotelliada.marky.core.designsystem.components.matches
import io.kotelliada.marky.core.designsystem.components.rememberMarkySnackbarHostState
import io.kotelliada.marky.core.designsystem.icons.MarkyIcons
import io.kotelliada.marky.core.designsystem.markdown.MarkyEditorField
import io.kotelliada.marky.core.designsystem.markdown.markyMarkdownStyles
import io.kotelliada.marky.core.designsystem.theme.MarkyTheme
import io.kotelliada.marky.core.filepicker.rememberFileSaveLauncher
import io.kotelliada.marky.core.markdown.MarkdownFormat
import io.kotelliada.marky.core.presentation.file.MarkdownFileType
import io.kotelliada.marky.core.presentation.time.longText
import io.kotelliada.marky.core.presentation.util.ObserveAsEvents
import io.kotelliada.marky.feature.note.presentation.resources.Res
import io.kotelliada.marky.feature.note.presentation.resources.back_to_notes
import io.kotelliada.marky.feature.note.presentation.resources.cancel
import io.kotelliada.marky.feature.note.presentation.resources.delete
import io.kotelliada.marky.feature.note.presentation.resources.delete_body
import io.kotelliada.marky.feature.note.presentation.resources.delete_failed
import io.kotelliada.marky.feature.note.presentation.resources.delete_note
import io.kotelliada.marky.feature.note.presentation.resources.delete_title
import io.kotelliada.marky.feature.note.presentation.resources.device_full
import io.kotelliada.marky.feature.note.presentation.resources.edit_note
import io.kotelliada.marky.feature.note.presentation.resources.export_as_md
import io.kotelliada.marky.feature.note.presentation.resources.export_failed
import io.kotelliada.marky.feature.note.presentation.resources.exported
import io.kotelliada.marky.feature.note.presentation.resources.mode_edit
import io.kotelliada.marky.feature.note.presentation.resources.mode_preview
import io.kotelliada.marky.feature.note.presentation.resources.more_actions
import io.kotelliada.marky.feature.note.presentation.resources.note_meta
import io.kotelliada.marky.feature.note.presentation.resources.nothing_to_preview
import io.kotelliada.marky.feature.note.presentation.resources.nothing_to_preview_body
import io.kotelliada.marky.feature.note.presentation.resources.pin_failed
import io.kotelliada.marky.feature.note.presentation.resources.pin_to_top
import io.kotelliada.marky.feature.note.presentation.resources.save_failed
import io.kotelliada.marky.feature.note.presentation.resources.try_again
import io.kotelliada.marky.feature.note.presentation.resources.unpin
import io.kotelliada.marky.feature.note.presentation.resources.unpin_failed
import io.kotelliada.marky.feature.note.presentation.resources.untitled
import io.kotelliada.marky.feature.note.presentation.resources.word_count
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * One note: title, meta and the body in Edit or Preview, with pin, export and delete.
 *
 * @param isNew the note was just created: it opens in Edit with the title focused.
 * @param onBackClick phone only: the app bar's Back.
 * @param onNoteDeleted the note was deleted after confirming; leave the screen.
 * @param onNoteMissing the note doesn't exist (any more); leave the screen.
 */
@Composable
fun NoteRoot(
    noteId: Long,
    isNew: Boolean,
    layout: NoteLayout,
    onBackClick: () -> Unit,
    onNoteDeleted: () -> Unit,
    onNoteMissing: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NoteViewModel = koinViewModel(key = "note-$noteId") { parametersOf(noteId, isNew) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbars = rememberMarkySnackbarHostState()
    val scope = rememberCoroutineScope()
    val untitled = stringResource(Res.string.untitled)
    val saveLauncher = rememberFileSaveLauncher(
        type = MarkdownFileType,
        dialogTitle = stringResource(Res.string.export_as_md),
        onResult = { viewModel.onAction(NoteAction.OnExportResult(it)) },
    )

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is NoteEvent.SaveFile -> saveLauncher.launch(event.file.fileName, event.file.bytes)
            NoteEvent.NoteDeleted -> onNoteDeleted()
            NoteEvent.NoteMissing -> onNoteMissing()
            is NoteEvent.ShowMessage -> scope.launch {
                val message = event.message
                val retry = message is NoteMessage.ExportFailed
                val result = snackbars.showSnackbar(
                    message = message.text(untitled),
                    actionLabel = if (retry) getString(Res.string.try_again) else null,
                    isError = message !is NoteMessage.Exported,
                )
                if (retry && result == MarkySnackbarResult.ActionPerformed) viewModel.onAction(NoteAction.OnExportClick(untitled))
            }
        }
    }

    NoteScreen(
        state = state,
        layout = layout,
        onAction = viewModel::onAction,
        onBackClick = onBackClick,
        modifier = modifier,
        snackbarHost = { MarkySnackbarHost(snackbars) },
    )
}

private suspend fun NoteMessage.text(untitled: String): String = when (this) {
    is NoteMessage.Exported -> getString(Res.string.exported, fileName)
    is NoteMessage.ExportFailed -> getString(Res.string.export_failed, fileName)
    is NoteMessage.SaveFailed -> getString(if (isDeviceFull) Res.string.device_full else Res.string.save_failed, title.ifBlank { untitled })
    is NoteMessage.PinFailed -> getString(if (wasPinning) Res.string.pin_failed else Res.string.unpin_failed, title.ifBlank { untitled })
    is NoteMessage.DeleteFailed -> getString(Res.string.delete_failed, title.ifBlank { untitled })
}

@Composable
fun NoteScreen(
    state: NoteState,
    layout: NoteLayout,
    onAction: (NoteAction) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHost: @Composable () -> Unit = {},
) {
    val phone = layout == NoteLayout.Phone
    val untitled = stringResource(Res.string.untitled)
    val scroll = rememberScrollState()
    val titleFocus = remember { FocusRequester() }
    val editorFocus = remember { FocusRequester() }
    val paneFocus = remember { FocusRequester() }
    var isEditorFocused by remember { mutableStateOf(false) }

    // A new note starts with the title focused, so writing starts at once. In the desktop pane
    // an opened note takes keyboard focus, so its shortcuts (Ctrl E, Ctrl Shift P, …) work at once.
    LaunchedEffect(state.isLoaded) {
        when {
            !state.isLoaded -> Unit
            state.isNew -> titleFocus.requestFocus()
            !phone -> paneFocus.requestFocus()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MarkyTheme.colors.bg)
            .then(if (phone) Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)) else Modifier)
            .onPreviewKeyEvent { event ->
                handleShortcut(event, state, isTextFocused = isEditorFocused || state.isTitleFocused, untitled, onAction)
            }
            .then(if (phone) Modifier else Modifier.focusRequester(paneFocus).focusable()),
    ) {
        NoteBar(state = state, layout = layout, onAction = onAction, onBackClick = onBackClick, showDivider = !phone || scroll.value > 0)
        if (!phone && state.mode == NoteMode.Edit) Toolbar(state, MarkyToolbarPlacement.Top, onAction)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.isLoaded) {
                Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                    val noteLayout = if (phone) MarkyNoteLayout.Phone else MarkyNoteLayout.Desktop
                    MarkyNoteColumn(noteLayout) {
                        MarkyTitleField(
                            title = state.title,
                            onTitleChange = { onAction(NoteAction.OnTitleChange(it)) },
                            keyboardOptions = KeyboardOptions(imeAction = if (state.mode == NoteMode.Edit) ImeAction.Next else ImeAction.Done),
                            keyboardActions = KeyboardActions(onNext = { editorFocus.requestFocus() }),
                            modifier = Modifier
                                .focusRequester(titleFocus)
                                .onFocusChanged { onAction(NoteAction.OnTitleFocusChange(it.isFocused)) },
                        )
                        MarkyNoteMeta(text = metaText(state), layout = noteLayout)
                        when (state.mode) {
                            NoteMode.Edit -> Editor(state, onAction, editorFocus) { isEditorFocused = it }
                            NoteMode.Preview -> if (state.body.text.isBlank()) {
                                EmptyPreview(onAction)
                            } else {
                                MarkdownPreview(blocks = state.blocks, onTaskToggle = { onAction(NoteAction.OnTaskToggle(it)) })
                            }
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .align(if (phone) Alignment.BottomCenter else Alignment.BottomStart)
                    .padding(if (phone) MarkyLayoutDefaults.PhoneSnackbarPadding else MarkyLayoutDefaults.DesktopSnackbarPadding)
                    .then(if (phone) Modifier else Modifier.widthIn(max = MarkyLayoutDefaults.DesktopSnackbarMaxWidth)),
            ) { snackbarHost() }
        }
        if (phone && state.mode == NoteMode.Edit) Toolbar(state, MarkyToolbarPlacement.AboveKeyboard, onAction)
    }

    if (state.isDeleteDialogVisible) {
        MarkyDialog(
            title = stringResource(Res.string.delete_title, state.title.ifBlank { untitled }),
            body = stringResource(Res.string.delete_body),
            confirmLabel = stringResource(Res.string.delete),
            dismissLabel = stringResource(Res.string.cancel),
            onConfirm = { onAction(NoteAction.OnDeleteConfirm) },
            onDismiss = { onAction(NoteAction.OnDeleteDismiss) },
        )
    }
}

/**
 * Note shortcuts (design: "Keyboard shortcuts"). Formatting only applies while the body has
 * focus; Ctrl Backspace deletes a word while typing, so it asks to delete the note only when no
 * text field has focus.
 */
private fun handleShortcut(
    event: KeyEvent,
    state: NoteState,
    isTextFocused: Boolean,
    untitled: String,
    onAction: (NoteAction) -> Unit,
): Boolean {
    val action = when {
        event.matches(ToggleModeShortcut) -> NoteAction.OnToggleMode
        event.matches(PinShortcut) -> NoteAction.OnPinClick
        event.matches(ExportShortcut) -> NoteAction.OnExportClick(untitled)
        event.matches(DeleteShortcut) && !isTextFocused -> NoteAction.OnDeleteClick
        state.mode == NoteMode.Edit && isTextFocused && state.isToolbarEnabled -> when {
            event.matches(BoldShortcut) -> NoteAction.OnToolClick(MarkdownFormat.Bold)
            event.matches(ItalicShortcut) -> NoteAction.OnToolClick(MarkdownFormat.Italic)
            event.matches(LinkShortcut) -> NoteAction.OnToolClick(MarkdownFormat.Link)
            else -> null
        }
        else -> null
    } ?: return false
    onAction(action)
    return true
}

private val ToggleModeShortcut = MarkyShortcut.ctrl('e')
private val PinShortcut = MarkyShortcut.ctrl('p', shift = true)
private val ExportShortcut = MarkyShortcut.ctrl('s', shift = true)
private val DeleteShortcut = MarkyShortcut(MarkyShortcut.Key.Backspace, ctrl = true)
private val BoldShortcut = MarkyShortcut.ctrl('b')
private val ItalicShortcut = MarkyShortcut.ctrl('i')
private val LinkShortcut = MarkyShortcut.ctrl('k')

@Composable
private fun metaText(state: NoteState): String {
    val edited = state.editedAt ?: return ""
    val words = pluralStringResource(Res.plurals.word_count, state.wordCount, state.wordCount)
    return stringResource(Res.string.note_meta, edited.longText(), words)
}

@Composable
private fun Editor(state: NoteState, onAction: (NoteAction) -> Unit, focusRequester: FocusRequester, onFocusChange: (Boolean) -> Unit) {
    val styles = markyMarkdownStyles()
    val tint = remember(styles) { MarkdownSyntaxTint(styles) }
    MarkyEditorField(
        value = state.body,
        onValueChange = { onAction(NoteAction.OnBodyChange(it)) },
        visualTransformation = tint,
        modifier = Modifier
            .focusRequester(focusRequester)
            .onFocusChanged { onFocusChange(it.isFocused) },
    )
}

@Composable
private fun Toolbar(state: NoteState, placement: MarkyToolbarPlacement, onAction: (NoteAction) -> Unit) {
    MarkyFormattingToolbar(
        onToolClick = { onAction(NoteAction.OnToolClick(it.toFormat())) },
        activeTools = remember(state.activeFormats) { state.activeFormats.mapTo(mutableSetOf()) { it.toTool() } },
        enabled = state.isToolbarEnabled,
        placement = placement,
    )
}

@Composable
private fun EmptyPreview(onAction: (NoteAction) -> Unit) {
    MarkyEmptyState(
        glyph = "¶",
        title = stringResource(Res.string.nothing_to_preview),
        body = stringResource(Res.string.nothing_to_preview_body),
        actions = {
            MarkyButton(
                text = stringResource(Res.string.edit_note),
                onClick = { onAction(NoteAction.OnModeChange(NoteMode.Edit)) },
                variant = MarkyButtonVariant.Secondary,
                icon = MarkyIcons.Edit,
            )
        },
    )
}

/** Phone: Back, mode, pin and More. Desktop pane bar: the same without Back, always with its hairline. */
@Composable
private fun NoteBar(state: NoteState, layout: NoteLayout, onAction: (NoteAction) -> Unit, onBackClick: () -> Unit, showDivider: Boolean) {
    val phone = layout == NoteLayout.Phone
    val untitled = stringResource(Res.string.untitled)
    MarkyAppBar(
        showDivider = showDivider,
        contentPadding = if (phone) MarkyAppBarDefaults.PhonePadding else MarkyAppBarDefaults.PaneBarPadding,
        windowInsets = if (phone) WindowInsets.statusBars else WindowInsets(0),
    ) {
        if (phone) {
            MarkyIconButton(icon = MarkyIcons.Back, contentDescription = stringResource(Res.string.back_to_notes), onClick = onBackClick)
        }
        MarkySegmentedControl(
            options = listOf(stringResource(Res.string.mode_edit), stringResource(Res.string.mode_preview)),
            selectedIndex = if (state.mode == NoteMode.Edit) 0 else 1,
            onSelect = { onAction(NoteAction.OnModeChange(if (it == 0) NoteMode.Edit else NoteMode.Preview)) },
            enabled = state.isLoaded,
            // `.mk-appbar .mk-seg` sits 4 dp further from Back; the pane bar starts with it.
            modifier = if (phone) Modifier.padding(start = 4.dp) else Modifier,
        )
        Spacer(Modifier.weight(1f))
        MarkyIconToggleButton(
            icon = MarkyIcons.Pin,
            checkedIcon = MarkyIcons.PinFilled,
            contentDescription = stringResource(if (state.isPinned) Res.string.unpin else Res.string.pin_to_top),
            checked = state.isPinned,
            onCheckedChange = { onAction(NoteAction.OnPinClick) },
            enabled = state.isLoaded,
            shortcut = PinShortcut,
        )
        Box {
            MarkyIconButton(
                icon = MarkyIcons.More,
                contentDescription = stringResource(Res.string.more_actions),
                onClick = { onAction(NoteAction.OnMenuClick) },
                enabled = state.isLoaded,
                interactionSource = rememberHeldPress(state.isMenuOpen),
            )
            MarkyMenu(expanded = state.isMenuOpen, onDismissRequest = { onAction(NoteAction.OnMenuDismiss) }) {
                MarkyMenuItem(
                    text = stringResource(if (state.isPinned) Res.string.unpin else Res.string.pin_to_top),
                    icon = if (state.isPinned) MarkyIcons.Unpin else MarkyIcons.Pin,
                    onClick = { onAction(NoteAction.OnPinClick) },
                    shortcut = PinShortcut,
                )
                MarkyMenuItem(
                    text = stringResource(Res.string.export_as_md),
                    icon = MarkyIcons.Export,
                    onClick = { onAction(NoteAction.OnExportClick(untitled)) },
                    shortcut = ExportShortcut,
                )
                MarkyMenuDivider()
                MarkyMenuItem(
                    text = stringResource(Res.string.delete_note),
                    icon = MarkyIcons.Trash,
                    onClick = { onAction(NoteAction.OnDeleteClick) },
                    isDestructive = true,
                    shortcut = DeleteShortcut,
                )
            }
        }
    }
}

/** The More button looks pressed while its menu is open (design: "Icon button (pressed)"). */
@Composable
private fun rememberHeldPress(held: Boolean): MutableInteractionSource {
    val source = remember { MutableInteractionSource() }
    LaunchedEffect(held) {
        if (!held) return@LaunchedEffect
        val press = PressInteraction.Press(Offset.Zero)
        source.emit(press)
        try {
            awaitCancellation()
        } finally {
            source.tryEmit(PressInteraction.Release(press))
        }
    }
    return source
}
