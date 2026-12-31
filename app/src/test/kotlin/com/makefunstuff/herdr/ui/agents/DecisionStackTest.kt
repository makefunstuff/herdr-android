package com.makefunstuff.herdr.ui.agents

import com.makefunstuff.herdr.core.chat.BlockedPrompt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DecisionStackTest {
    @Test
    fun negativeScopeIsNotAGrant() {
        val p = BlockedPrompt.parse(" Allow it?\n\n→ Allow once\n  No, don't ask again for this project\n")!!
        assertNull(p.grantIndex())
        assertTrue(!p.isScopedOption(1))
    }

    @Test
    fun bareCommandIsAPermissionEvenWithoutAHeader() {
        val p = BlockedPrompt.parse(" git push\n Do you want to proceed?\n ❯ 1. Yes\n  2. No\n")!!
        assertTrue(p.hasCommand)
        assertTrue(isPermission(p))
    }

    @Test
    fun scopedLabelIsClassifiedFromTheOptionItself() {
        val p = BlockedPrompt.parse(" Allow it?\n\n→ Allow for this session\n  Allow for future sessions\n  Deny\n")!!
        assertEquals(0, p.grantIndex())
        assertTrue(p.isScopedOption(0))
        assertTrue(p.isScopedOption(1))
        assertTrue(!p.isScopedOption(2))
    }
}
