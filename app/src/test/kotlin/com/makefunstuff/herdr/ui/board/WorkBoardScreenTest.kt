package com.makefunstuff.herdr.ui.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkBoardScreenTest {
    @Test
    fun prNumberIgnoresFilesAndQuerySuffixes() {
        assertEquals("7", prNumberOf("https://github.com/o/r/pull/7"))
        assertEquals("7", prNumberOf("https://github.com/o/r/pull/7/files"))
        assertEquals("7", prNumberOf("https://github.com/o/r/pull/7?diff=split"))
        assertNull(prNumberOf(""))
    }
}
