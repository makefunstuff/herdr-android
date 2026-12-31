package com.makefunstuff.herdr.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.makefunstuff.herdr.R
import com.makefunstuff.herdr.core.api.AgentStatus
import com.makefunstuff.herdr.core.board.BoardTone
import com.makefunstuff.herdr.core.code.Role
import com.makefunstuff.herdr.core.terminal.TerminalPalette

/*
 * The app's look, as docs/DESIGN.md describes it: the Decision Deck language. Dark is Warm
 * Charcoal with a vermilion accent; light is Warm Paper with a vermilion accent. Tactile rounded
 * surfaces (see [Radius]), sentence-case Geist headings and prose, Geist Mono for commands,
 * paths, counters, diffs and compact status badges. Light text variants of the vermilion and
 * amber/green states are darkened a step from the prototype fills so every foreground/background
 * pair stays at or above 4.5:1 (see ContrastTest); the fills themselves keep the approved tones.
 * Screens read these through MaterialTheme and [Herdr]; nothing else defines a colour.
 */

/** The tokens, named as the app's screens use them; each one's workbench theme key is beside it. */
@Immutable
class HerdrColors(
    /** `background`: the screen's ground, the chat canvas, the terminal. */
    val ground: Color,
    /** `chrome`: the bars, the nav bar, the drawer, sheets and dialogs. */
    val panel: Color,
    /** `surface`: chips, secondary buttons, tracks, your chat turns, a module's header strip. */
    val card: Color,
    /** `hover`, a step darker in dark so the blocked red keeps 4.5:1 on it: a pressed row, chip or key; icon tiles. */
    val hover: Color,
    /** `input`: text fields. */
    val input: Color,
    /** A hairline between rows, a field's edge: quieter than [lineStrong]. */
    val line: Color,
    /** `border`: a module's frame, a keycap, an unchecked switch. */
    val lineStrong: Color,
    /** A warm vermilion-tinted frame for a module (a card, a sheet, a panel). [accent] marks the one in focus. */
    val frame: Color,
    /** `selected`: the chosen row (the open space, the chosen segment). */
    val selected: Color,
    /** `foreground`: body and row titles. */
    val text: Color,
    /** Titles, a chosen segment, emphasis. */
    val strong: Color,
    /** `muted`: secondary lines, icons, module headings, meta. */
    val muted: Color,
    /** `dim`: disabled controls, a resting LED, pins. Not for text that must be read. */
    val off: Color,
    /** Vermilion that reads as text (links, the chosen tab, focus, the cursor). */
    val accent: Color,
    /** Vermilion, as a fill: your own action (Send, primary buttons, the + button). */
    val primary: Color,
    /** `accent_foreground`: ink on [primary]. */
    val onPrimary: Color,
    /** `blocked`: needs you, blocked, failed, destructive. */
    val red: Color,
    /** `working`: an agent or a task at work. */
    val working: Color,
    /** `done`: finished, connected, passed, ready to accept. */
    val done: Color,
    /** `idle`, as text: idle, to do, stopped, unknown. */
    val idle: Color,
    /** The runtimes' chip ink (bun, node, python): teal. */
    val teal: Color,
    /** A warning that something is partial or stale (offline, outdated, minor). */
    val notice: Color,
    /** Text on the danger tint (the destructive button). */
    val dangerText: Color,
    /** Under sheets and dialogs. */
    val scrim: Color,
    /** The edge of your chat turns. */
    val bubbleBorder: Color,
    /** `selection`: the terminal's selected cells. */
    val termSelection: Color,
    /** The circuit board behind empty screens: its traces, buses, pads and parts (quiet, under any text's contrast). */
    val circuit: List<Color>,
    /** The terminal's 16 ANSI colours: the theme's `ansi`. */
    val ansi: List<Color>,
    val dark: Boolean,
) {
    /** [card] under its old name: chips, tiles and secondary buttons. */
    val field: Color get() = card
    /** [hover] under its old name: a focused field, a pressed key, a sheet's handle. */
    val fieldFocused: Color get() = hover
    /** Tertiary text: the theme has three text strengths, so meta is [muted] too. */
    val faint: Color get() = muted

    /** A state's quiet background: 14% in dark, 12% in light. */
    fun tint(c: Color): Color = c.copy(alpha = if (dark) 0.14f else 0.12f)

    /** A chosen pick, a marked line. */
    val accentTint: Color get() = accent.copy(alpha = if (dark) 0.13f else 0.10f)

    /** Accent text on [accentTint] (a selected chip): darkened in light, where the tinted panel is too dark for [accent]. */
    val accentOnTint: Color get() = if (dark) accent else Color(0xFF9E2A10)

    /** Decision Deck surfaces are flat fills with hairlines; anything that floats is framed instead. */
    val shadow: Color get() = Color.Transparent

    /** The destructive button's fill. */
    val dangerTint: Color get() = red.copy(alpha = if (dark) 0.12f else 0.10f)

    /** The destructive button's opaque dark fill (prototype `#231918`); light keeps the tint. */
    val dangerFill: Color get() = if (dark) Color(0xFF231918) else Color(0xFFFDECEF)

    /**
     * A chart's two series (a machine's RAM and CPU): blue and orange, checked for colour-blind
     * separation and 3:1 on `card` in both themes. Not states.
     */
    val chart1: Color get() = if (dark) Color(0xFF4AA3D8) else Color(0xFF2A78D6)
    val chart2: Color get() = Color(0xFFD95926)

    /** Code's colours: comments muted, functions vermilion, inserted and deleted the done and blocked states, and six of their own. */
    fun syntax(role: Role): Color = when (role) {
        Role.Keyword -> if (dark) Color(0xFFFF7A6B) else Color(0xFF953414)
        Role.Str -> if (dark) Color(0xFFA6E08F) else Color(0xFF365E14)
        Role.Number -> if (dark) Color(0xFFCFA0F0) else Color(0xFF7A3F8A)
        Role.Type -> if (dark) Color(0xFF7FC4F0) else Color(0xFF155A72)
        Role.Variable -> if (dark) Color(0xFF8BE8DE) else Color(0xFF0A5A52)
        Role.Meta -> if (dark) Color(0xFFB07AD8) else Color(0xFF5D4791)
        Role.Comment -> muted
        Role.Function -> if (dark) accent else Color(0xFF9E2A10)
        Role.Inserted -> done
        Role.Deleted -> red
    }

    /** A diff's added or removed line: the state's tint, a little lighter, so even a dim comment reads on it. */
    fun lineTint(c: Color): Color = c.copy(alpha = 0.10f)

    /** The code viewer's line numbers, quieter than the code beside them. */
    val lineNumber: Color get() = muted
}

private fun ansi(vararg v: Long) = v.map { Color(it) }

/** herdr-app/themes/workbench.json, the `ansi` list: the terminal's colours in both themes (the light one holds them at 4.5:1). */
private val WORKBENCH_ANSI = ansi(
    0xFF0D0F10, 0xFFE0574A, 0xFF7FC46A, 0xFFFFB000, 0xFF4AA3D8, 0xFFB07AD8, 0xFF4FD1C5, 0xFFC9CFCC,
    0xFF4A5257, 0xFFFF7A6B, 0xFFA6E08F, 0xFFFFCC4D, 0xFF7FC4F0, 0xFFCFA0F0, 0xFF8BE8DE, 0xFFFFFFFF,
)

internal val DarkHerdr = HerdrColors(
    ground = Color(0xFF121110), panel = Color(0xFF161413), card = Color(0xFF1C1A18), hover = Color(0xFF262320),
    input = Color(0xFF131210), line = Color(0xFF2A2724), lineStrong = Color(0xFF3A3631), frame = Color(0xFF472A20),
    selected = Color(0xFF2B2724),
    text = Color(0xFFEAE4DC), strong = Color(0xFFF5F2EC), muted = Color(0xFFA8A29A), off = Color(0xFF78716C),
    accent = Color(0xFFFF5A36), primary = Color(0xFFFF5A36), onPrimary = Color(0xFF120906),
    red = Color(0xFFFB7185), working = Color(0xFFFACC15), done = Color(0xFF4ADE80), idle = Color(0xFFA8A29A),
    teal = Color(0xFF4FD1C5), notice = Color(0xFFFACC15), dangerText = Color(0xFFFDA4AF),
    scrim = Color(0x99050606), bubbleBorder = Color(0xFF3A3631), termSelection = Color(0xFF2B2724),
    circuit = listOf(Color(0xFF1C1916), Color(0xFF26221E), Color(0xFF2C2825), Color(0xFF2A2018)),
    ansi = WORKBENCH_ANSI,
    dark = true,
)

internal val LightHerdr = HerdrColors(
    ground = Color(0xFFF2EFE9), panel = Color(0xFFEAE5DC), card = Color(0xFFFAF8F4), hover = Color(0xFFEFECE5),
    input = Color(0xFFFFFFFF), line = Color(0xFFDDD7CC), lineStrong = Color(0xFFC9C2B6), frame = Color(0xFFC9A189),
    selected = Color(0xFFEBE7DF),
    text = Color(0xFF262320), strong = Color(0xFF181614), muted = Color(0xFF5A554E), off = Color(0xFF8C857B),
    // Text variants darkened from the prototype fills (#D9411E / #B45309 / #117A46) to hold 4.5:1 on panel.
    accent = Color(0xFFB93414), primary = Color(0xFFC93A18), onPrimary = Color(0xFFFFFFFF),
    red = Color(0xFFA81A36), working = Color(0xFF92400E), done = Color(0xFF0B5E35), idle = Color(0xFF5A554E),
    teal = Color(0xFF0A5A52), notice = Color(0xFF92400E), dangerText = Color(0xFF8F1D1D),
    scrim = Color(0x59281F16), bubbleBorder = Color(0xFFC9C2B6), termSelection = Color(0xFFF0D9AE),
    circuit = listOf(Color(0xFFE6E2D6), Color(0xFFE0DBCD), Color(0xFFDBD5C5), Color(0xFFE3D6B6)),
    ansi = WORKBENCH_ANSI,
    dark = false,
)

val LocalHerdrColors = staticCompositionLocalOf { DarkHerdr }

/** The theme's extra tokens: `Herdr.colors.card`, `Herdr.colors.red`… */
object Herdr {
    val colors: HerdrColors
        @Composable @ReadOnlyComposable get() = LocalHerdrColors.current
}

/** The 4dp grid. Screens space with these, not with their own numbers. */
object Space {
    val xxs = 2.dp
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
    /** A screen's side margin. */
    val screen = 16.dp
    /** Inside a module. */
    val card = 12.dp
}

/** Corners: tactile Decision Deck radii, kept by name so a screen says what it draws. */
object Radius {
    val s = 10.dp
    val m = 14.dp
    val l = 18.dp
    val xl = 22.dp
    val xxl = 26.dp
    val pill = 999.dp
}

/** Frames: a module's 1dp edge; [focus], the vermilion edge of what is in focus. */
object Frame {
    val width = 1.dp
    val focus = 1.dp
}

/** Geist (OFL): headings, titles and prose. */
val Sans = FontFamily(
    Font(R.font.geist_regular, FontWeight.Normal),
    Font(R.font.geist_medium, FontWeight.Medium),
    Font(R.font.geist_semibold, FontWeight.SemiBold),
    Font(R.font.geist_semibold, FontWeight.Bold),
)

/** Geist Mono (OFL): commands, paths, counters, diffs and compact status badges. */
val Mono = FontFamily(
    Font(R.font.geist_mono_regular, FontWeight.Normal),
    Font(R.font.geist_mono_medium, FontWeight.Medium),
    Font(R.font.geist_mono_semibold, FontWeight.SemiBold),
    Font(R.font.geist_mono_semibold, FontWeight.Bold),
)

internal val Dark = darkColorScheme(
    primary = DarkHerdr.primary, onPrimary = DarkHerdr.onPrimary,
    primaryContainer = DarkHerdr.hover, onPrimaryContainer = DarkHerdr.strong,
    inversePrimary = LightHerdr.accent,
    secondary = DarkHerdr.muted, onSecondary = DarkHerdr.ground,
    secondaryContainer = DarkHerdr.card, onSecondaryContainer = DarkHerdr.text,
    tertiary = DarkHerdr.accent, onTertiary = DarkHerdr.onPrimary,
    tertiaryContainer = DarkHerdr.hover, onTertiaryContainer = DarkHerdr.strong,
    background = DarkHerdr.ground, onBackground = DarkHerdr.text,
    surface = DarkHerdr.ground, onSurface = DarkHerdr.text,
    surfaceVariant = DarkHerdr.card, onSurfaceVariant = DarkHerdr.muted,
    surfaceTint = Color.Transparent,
    inverseSurface = DarkHerdr.strong, inverseOnSurface = DarkHerdr.ground,
    error = DarkHerdr.red, onError = DarkHerdr.ground,
    errorContainer = Color(0xFF231918), onErrorContainer = DarkHerdr.dangerText,
    outline = DarkHerdr.lineStrong, outlineVariant = DarkHerdr.line,
    scrim = Color(0xFF080604),
    surfaceBright = DarkHerdr.hover, surfaceDim = DarkHerdr.ground,
    surfaceContainerLowest = DarkHerdr.ground, surfaceContainerLow = DarkHerdr.panel,
    surfaceContainer = DarkHerdr.panel, surfaceContainerHigh = DarkHerdr.card,
    surfaceContainerHighest = DarkHerdr.hover,
)

internal val Light = lightColorScheme(
    primary = LightHerdr.primary, onPrimary = LightHerdr.onPrimary,
    primaryContainer = LightHerdr.hover, onPrimaryContainer = LightHerdr.strong,
    inversePrimary = DarkHerdr.accent,
    secondary = LightHerdr.muted, onSecondary = LightHerdr.panel,
    secondaryContainer = LightHerdr.card, onSecondaryContainer = LightHerdr.text,
    tertiary = LightHerdr.accent, onTertiary = LightHerdr.panel,
    tertiaryContainer = LightHerdr.hover, onTertiaryContainer = LightHerdr.strong,
    background = LightHerdr.ground, onBackground = LightHerdr.text,
    surface = LightHerdr.ground, onSurface = LightHerdr.text,
    surfaceVariant = LightHerdr.card, onSurfaceVariant = LightHerdr.muted,
    surfaceTint = Color.Transparent,
    inverseSurface = LightHerdr.strong, inverseOnSurface = LightHerdr.panel,
    error = LightHerdr.red, onError = LightHerdr.panel,
    errorContainer = Color(0xFFFDECEF), onErrorContainer = LightHerdr.dangerText,
    outline = LightHerdr.lineStrong, outlineVariant = LightHerdr.line,
    scrim = Color(0xFF281F16),
    surfaceBright = LightHerdr.panel, surfaceDim = LightHerdr.hover,
    surfaceContainerLowest = LightHerdr.input, surfaceContainerLow = LightHerdr.panel,
    surfaceContainer = LightHerdr.panel, surfaceContainerHigh = LightHerdr.card,
    surfaceContainerHighest = LightHerdr.hover,
)

private fun style(size: Int, line: Double, weight: FontWeight = FontWeight.Normal, tracking: Double = 0.0, family: FontFamily = Sans) = TextStyle(
    fontFamily = family, fontSize = size.sp, lineHeight = (size * line).sp, fontWeight = weight,
    letterSpacing = if (tracking == 0.0) TextStyle.Default.letterSpacing else tracking.em,
)

/**
 * The type scale in sp, so it follows the phone's font size. The console's voice (titles, module
 * headings, labels, buttons, the nav) is Geist Mono, written in capitals where it names a place
 * (`Caps`); what is read at length (prose, row titles, body) is Geist, so a phone stays readable.
 */
internal val HerdrTypography = Typography(
    // Top-level screen titles: sentence case, Geist semibold.
    headlineLarge = style(18, 1.3, FontWeight.SemiBold),
    headlineMedium = style(18, 1.3, FontWeight.SemiBold),
    // A task's title, Markdown h1.
    headlineSmall = style(18, 1.3, FontWeight.SemiBold),
    // A detail bar's title, sheet and dialog titles: sentence case, Geist semibold.
    titleLarge = style(15, 1.35, FontWeight.SemiBold),
    // Row titles: the reading face, medium.
    titleMedium = style(14, 1.5, FontWeight.Medium),
    // Module headings: sentence case, Geist semibold.
    titleSmall = style(12, 1.4, FontWeight.SemiBold),
    // Chat prose, your turns, menu rows, form values.
    bodyLarge = style(15, 1.6),
    // Body and dialog copy, secondary lines.
    bodyMedium = style(14, 1.5),
    // Subtitles, hints, meta lines.
    bodySmall = style(12, 1.5),
    // Buttons, chips, segments: sentence case, Geist medium.
    labelLarge = style(13, 1.4, FontWeight.Medium),
    // Counts, pills, nav labels: mono.
    labelMedium = style(12, 1.35, FontWeight.Medium, 0.02, Mono),
    // Compact status badges and counters: mono, tracked.
    labelSmall = style(11, 1.3, FontWeight.SemiBold, 0.08, Mono),
)

/** Code and terminal text: Geist Mono. */
val CodeStyle = TextStyle(fontFamily = Mono, fontSize = 13.sp, lineHeight = 20.sp)

internal val HerdrShapesM3 = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(Radius.s),
    small = androidx.compose.foundation.shape.RoundedCornerShape(Radius.m),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(Radius.l),
    large = androidx.compose.foundation.shape.RoundedCornerShape(Radius.xl),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(Radius.xxl),
)

/** Kept for call sites that used to shout in capitals: Decision Deck writes sentence case. */
fun String.caps(): String = this

@Composable
fun HerdrTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalHerdrColors provides if (dark) DarkHerdr else LightHerdr) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            shapes = HerdrShapesM3,
            typography = HerdrTypography,
            content = content,
        )
    }
}

/**
 * A board status's colour: the board's tones folded onto the four agent states, so a
 * task and an agent in the same state look the same. Working and reviewing are at work; ready to
 * approve and done are done; to do, queued and archived are idle; everything that needs you is red.
 * The written status always goes with it.
 */
fun HerdrColors.tone(t: BoardTone): Color = when (t) {
    BoardTone.Amber, BoardTone.Blue -> working
    BoardTone.Red -> red
    BoardTone.Green, BoardTone.Teal -> done
    BoardTone.Pink, BoardTone.Grey -> idle
}

/** The Decision Deck agent state colours. */
fun HerdrColors.status(s: AgentStatus): Color = when (s) {
    AgentStatus.Blocked -> red
    AgentStatus.Working -> working
    AgentStatus.Done -> done
    AgentStatus.Idle, AgentStatus.Unknown -> idle
}

@Composable
@ReadOnlyComposable
fun AgentStatus.color(): Color = LocalHerdrColors.current.status(this)

fun AgentStatus.title(): String = when (this) {
    AgentStatus.Blocked -> "Needs you"
    AgentStatus.Working -> "Working"
    AgentStatus.Done -> "Done"
    AgentStatus.Idle -> "Idle"
    AgentStatus.Unknown -> "Other"
}

/** Its state in the one word every screen uses ("needs you", not herdr-core's "question"); a state the app lacks as herdr says it. */
fun com.makefunstuff.herdr.core.api.AgentInfo.statusWord(): String =
    if (agentStatus == AgentStatus.Unknown) statusLabel else agentStatus.title().lowercase()

/**
 * The terminal's colours: the workbench's ground, text and amber cursor over its own ANSI colours;
 * any cell's text is held at 4.5:1 on its background.
 */
fun HerdrColors.terminalPalette(): TerminalPalette = TerminalPalette(
    foreground = text.toArgb(),
    background = ground.toArgb(),
    cursor = accent.toArgb(),
    ansi = ansi.map { it.toArgb() }.toIntArray(),
    minimumContrast = 4.5,
)
