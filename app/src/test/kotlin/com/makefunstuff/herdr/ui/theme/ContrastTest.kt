package com.makefunstuff.herdr.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.makefunstuff.herdr.core.api.AgentStatus
import com.makefunstuff.herdr.core.board.BoardTone
import com.makefunstuff.herdr.core.code.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WCAG contrast of the text/background pairs the app actually uses (AA: 4.5:1 for text, 3:1 for
 * marks), in both themes, on every surface text sits on.
 */
class ContrastTest {
    private fun ratio(a: Color, b: Color): Double {
        val x = a.luminance().toDouble() + 0.05; val y = b.luminance().toDouble() + 0.05
        return maxOf(x, y) / minOf(x, y)
    }

    private fun check(name: String, s: ColorScheme, h: HerdrColors) {
        val fails = mutableListOf<String>()
        fun need(label: String, fg: Color, bg: Color, min: Double = 4.5) {
            val r = ratio(fg, bg)
            println("$name $label %.2f".format(r))
            if (r < min) fails += "$name $label = %.2f < $min".format(r)
        }
        // The grounds text sits on: the screen, bars and sheets, cards, a pressed or chosen row, fields.
        val grounds = listOf("ground" to h.ground, "panel" to h.panel, "card" to h.card, "hover" to h.hover, "input" to h.input)
        for ((g, bg) in grounds) {
            need("text on $g", h.text, bg); need("strong on $g", h.strong, bg); need("muted on $g", h.muted, bg)
            need("accent on $g", h.accent, bg); need("error on $g", s.error, bg)
            AgentStatus.entries.forEach { need("status ${it.name} on $g", h.status(it), bg) }
            BoardTone.entries.forEach { need("tone ${it.name} on $g", h.tone(it), bg) }
            need("notice on $g", h.notice, bg)
        }
        for ((g, bg) in listOf("ground" to h.ground, "panel" to h.panel, "card" to h.card)) {
            // A status badge: the state's word in its colour on its tint.
            listOf(h.red, h.working, h.done).forEach { need("state %08X on its tint over $g".format(it.value.toLong() shr 32), it, h.tint(it).compositeOver(bg)) }
            need("text on danger tint over $g", h.text, h.dangerTint.compositeOver(bg))
            need("danger text on danger tint over $g", h.dangerText, h.dangerTint.compositeOver(bg))
            need("danger text on danger fill", h.dangerText, h.dangerFill)
            // Hairlines and switches off: marks, 3:1 is not required of decorative edges, but the
            // strong edge (a keycap, an unchecked switch's track) must show against its surface.
            need("idle dot mark on $g", h.idle, bg, 3.0)
        }
        // Code: every syntax colour on the viewer's ground, on a marked line and on a diff's added and removed lines.
        val code = listOf("panel" to h.panel, "marked line" to h.accentTint.compositeOver(h.panel),
            "added line" to h.lineTint(h.done).compositeOver(h.panel), "removed line" to h.lineTint(h.red).compositeOver(h.panel))
        for ((g, bg) in code) Role.entries.forEach { need("syntax ${it.name} on $g", h.syntax(it), bg) }
        // Your own action: ink on the amber fill.
        need("onPrimary on primary", h.onPrimary, h.primary)
        need("scheme onPrimary on primary", s.onPrimary, s.primary)
        // The chosen lens: its vermilion glyph on the neutral pill.
        need("accent mark on hover", h.accent, h.hover, 3.0)
        // A selected chip: accent text on its tint over the grounds text sits on.
        need("accentOnTint on accent tint over ground", h.accentOnTint, h.accentTint.compositeOver(h.ground))
        need("accentOnTint on accent tint over panel", h.accentOnTint, h.accentTint.compositeOver(h.panel))
        need("accentOnTint on accent tint over card", h.accentOnTint, h.accentTint.compositeOver(h.card))
        // The toast: strong text on the panel, framed in vermilion (red for an error).
        need("toast text", h.strong, h.panel)
        need("toast error mark", h.red, h.panel, 3.0)
        // The vermilion accent of what is in focus shows against the ground.
        need("focus frame", h.accent, h.ground, 3.0)
        // The shown space's slot: its name in vermilion on the selected fill.
        need("chosen slot name", h.accent, h.selected)
        // The terminal: its text and cursor on its ground.
        val term = h.terminalPalette()
        need("terminal text", Color(term.foreground), Color(term.background))
        need("terminal cursor", Color(term.cursor), Color(term.background), 3.0)
        assertTrue(fails.joinToString("\n"), fails.isEmpty())
    }

    @Test fun dark() = check("dark", Dark, DarkHerdr)
    @Test fun light() = check("light", Light, LightHerdr)

    /** Dark is Warm Charcoal & Vermilion, light is Warm Paper & Vermilion (docs/DESIGN.md). */
    @Test fun decisionDeckPalettes() {
        fun hex(c: Color) = "#%06X".format(c.value.toLong().ushr(32).toInt() and 0xFFFFFF)
        assertEquals(
            listOf("#121110", "#161413", "#1C1A18", "#131210", "#2A2724", "#3A3631", "#2B2724", "#EAE4DC", "#F5F2EC", "#A8A29A", "#FF5A36", "#FF5A36", "#120906", "#FB7185", "#FACC15", "#4ADE80"),
            DarkHerdr.run { listOf(ground, panel, card, input, line, lineStrong, selected, text, strong, muted, accent, primary, onPrimary, red, working, done) }.map(::hex),
        )
        // Light: the primary fill is darkened one step from the prototype #D9411E to #C93A18
        // (white on #D9411E is only 4.44:1); accent / working / done as text are darkened
        // further for 4.5:1 on panel. The prototype fills are not asserted as theme values.
        assertEquals(
            listOf("#F2EFE9", "#EAE5DC", "#FAF8F4", "#FFFFFF", "#DDD7CC", "#C9C2B6", "#EBE7DF", "#262320", "#181614", "#5A554E", "#B93414", "#C93A18", "#FFFFFF", "#A81A36", "#92400E", "#0B5E35"),
            LightHerdr.run { listOf(ground, panel, card, input, line, lineStrong, selected, text, strong, muted, accent, primary, onPrimary, red, working, done) }.map(::hex),
        )
        assertEquals("#2B2724", hex(DarkHerdr.termSelection))
    }

    /** Each state keeps its own colour, none of them the vermilion accent or primary. */
    @Test fun statesKeepTheirColours() {
        // Idle and Unknown share the idle colour by design; the four named states are distinct.
        for (h in listOf(DarkHerdr, LightHerdr)) {
            val states = listOf(AgentStatus.Blocked, AgentStatus.Working, AgentStatus.Done, AgentStatus.Idle).map { h.status(it) }
            assertEquals(states.size, states.toSet().size)
            states.forEach { assertTrue(it != h.accent && it != h.primary) }
        }
    }
}
