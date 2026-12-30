package com.makefunstuff.herdr.ui.terminal

import com.makefunstuff.herdr.core.terminal.TerminalEmulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Tapping a terminal cell resolves URLs safely even when a resize shrinks the grid (issue #138). */
class TerminalUrlAtTest {
    @Test
    fun inBoundsCellReturnsUrl() {
        val emu = TerminalEmulator(cols = 80, rows = 24)
        emu.feed("see https://example.com/docs for details")

        assertEquals("https://example.com/docs", urlAt(emu, CellPoint(row = 0, col = 10)))
        assertNull(urlAt(emu, CellPoint(row = 0, col = 0)))
    }

    @Test
    fun staleRowAfterResizeShrinkReturnsNull() {
        val emu = TerminalEmulator(cols = 80, rows = 24)
        emu.feed("\u001b[21;1Hhttps://example.com/issue-138")
        assertEquals("https://example.com/issue-138", urlAt(emu, CellPoint(row = 20, col = 5)))

        // Opening the soft keyboard shrinks the viewport before the tap fallback reads the emulator.
        emu.resize(newCols = 80, newRows = 12)
        assertNull(urlAt(emu, CellPoint(row = 20, col = 5)))
    }

    @Test
    fun outOfBoundsCoordinatesReturnNull() {
        val emu = TerminalEmulator(cols = 40, rows = 10)
        emu.feed("https://example.com")

        assertNull(urlAt(emu, CellPoint(row = -1, col = 0)))
        assertNull(urlAt(emu, CellPoint(row = 10, col = 0)))
        assertNull(urlAt(emu, CellPoint(row = 0, col = -1)))
        assertNull(urlAt(emu, CellPoint(row = 0, col = 40)))
    }

    @Test
    fun nullEmulatorReturnsNull() {
        assertNull(urlAt(null, CellPoint(row = 0, col = 0)))
    }
}
