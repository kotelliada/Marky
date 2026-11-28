package io.kotelliada.marky.core.designsystem.components

import androidx.compose.ui.input.key.Key
import assertk.assertThat
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import kotlin.test.Test

class ShortcutMatchTest {

    // Break vectors:
    // - Ctrl on Windows/Linux vs ⌘ on macOS: the other primary key must not trigger it
    // - extra modifiers: Shift on a plain shortcut, missing Shift on a Shift shortcut, Alt
    // - the letter's case in the definition, a different letter, a bare letter without modifier
    // - Backspace and Escape keys

    private fun MarkyShortcut.pressed(
        key: Key,
        ctrl: Boolean = false,
        meta: Boolean = false,
        shift: Boolean = false,
        alt: Boolean = false,
        commandKey: Boolean = false,
    ) = matches(key, ctrl, meta, shift, alt, commandKey)

    @Test
    fun `ctrl shortcuts use Ctrl on windows and linux and Command on macOS`() {
        val bold = MarkyShortcut.ctrl('b')
        assertThat(bold.pressed(Key.B, ctrl = true)).isTrue()
        assertThat(bold.pressed(Key.B, meta = true, commandKey = true)).isTrue()
        assertThat(bold.pressed(Key.B, meta = true)).isFalse()
        assertThat(bold.pressed(Key.B, ctrl = true, commandKey = true)).isFalse()
    }

    @Test
    fun `extra or missing modifiers do not match`() {
        val pin = MarkyShortcut.ctrl('p', shift = true)
        assertThat(pin.pressed(Key.P, ctrl = true, shift = true)).isTrue()
        assertThat(pin.pressed(Key.P, ctrl = true)).isFalse()
        assertThat(MarkyShortcut.ctrl('p').pressed(Key.P, ctrl = true, shift = true)).isFalse()
        assertThat(MarkyShortcut.ctrl('p').pressed(Key.P, ctrl = true, alt = true)).isFalse()
        assertThat(MarkyShortcut.ctrl('p').pressed(Key.P, ctrl = true, meta = true)).isFalse()
    }

    @Test
    fun `letters match whatever case the shortcut was written in and only their own key`() {
        assertThat(MarkyShortcut.ctrl('E').pressed(Key.E, ctrl = true)).isTrue()
        assertThat(MarkyShortcut.ctrl('e').pressed(Key.R, ctrl = true)).isFalse()
        assertThat(MarkyShortcut.ctrl('e').pressed(Key.E)).isFalse()
    }

    @Test
    fun `backspace and escape match their keys`() {
        assertThat(MarkyShortcut(MarkyShortcut.Key.Backspace, ctrl = true).pressed(Key.Backspace, ctrl = true)).isTrue()
        assertThat(MarkyShortcut(MarkyShortcut.Key.Backspace, ctrl = true).pressed(Key.Delete, ctrl = true)).isFalse()
        assertThat(MarkyShortcut(MarkyShortcut.Key.Escape).pressed(Key.Escape)).isTrue()
    }
}
