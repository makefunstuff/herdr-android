# Design

How Herdr for Android looks and why. It wears the **Decision Deck** visual language:
Warm Charcoal with a vermilion accent in dark, Warm Paper with a vermilion accent in light,
tactile rounded surfaces, and a Decision Stack triage home. It is laid out as Shepherdr 3.1's
phone web app: a drawer of spaces, a bottom bar of Chat, Tasks and Artifacts.

Everything below lives in code in two places, and screens use nothing else:

- `ui/theme/Theme.kt`: colours (`Herdr.colors`, the Material scheme), type (`Sans`, `Mono`,
  `CodeStyle`), spacing (`Space`), corners (`Radius`), frames (`Frame`), the terminal's colours.
- `ui/design/`: the components (`Components.kt`, `Chat.kt`, `NavBar.kt`), the workbench's own pieces
  (`Workbench.kt`: glyphs, chip icons, `Led`, `SlotNumber`, `CircuitBackdrop`, from the generated
  `WorkbenchArt.kt`), the icon set (`HerdrIcons.kt`) and `AgentMark`.

A screen that needs a number, a colour or a shape that isn't there adds it here first.

## Credit

The faces are Geist and Geist Mono (SIL OFL 1.1). The Decision Deck tokens come from the approved
`Deck-Stack` prototypes in the redesign concepts. Icons the glyph set has no one for are Lucide (ISC).
Notices: [`THIRD_PARTY_NOTICES.md`](../THIRD_PARTY_NOTICES.md).

## Identity: a decision deck

Warm, flat, tactile: rounded cards on a warm ground, vermilion for your own action, sentence-case
headings in Geist, mono reserved for what is read as data.

1. **Flat, rounded.** No gradients, glows or shadows. What floats (a sheet, a dialog, a toast)
   is framed, not lifted. Corners follow `Radius`: `s` 10dp, `m` 14dp, `l` 18dp, `xl` 22dp,
   `xxl` 26dp, pills 999dp.
2. **Hairlines, 1dp.** A module (a card, a group of rows, a tile) is a 1dp hairline in
   `lineStrong` on its fill. What is in focus or shown is edged in vermilion.
3. **Vermilion is yours.** It marks your own action (Send, the primary button, the +), links,
   focus and what is shown (the chosen tab, the shown space). The states have their own colours.
4. **Sentence case.** Headings, titles, buttons and labels are Geist in sentence case. Geist Mono
   is for commands, paths, counters, diffs and compact status badges.
5. **One status, shown once.** A task or an agent says its state once: a badge with its word, the
   section it sits in, or its button (Accept), never two of them. Colour is never alone.
6. **No module inside a module.** A card holds rows and sections, never another card.

## Layout (Shepherdr 3.1's phone)

- **Bottom bar**: **Chat** (the shown space), **Tasks** (owns the Needs you count, the only badge),
  **Artifacts** (the shown space's; where its machine has no Shepherdr, the machine's herdr.doc docs).
  Each a glyph over its name; the chosen one vermilion, with a 2dp vermilion bar along its top edge.
- **Drawer of spaces** (`ui/spaces/Spaces.kt`): the brand row (the HERDR chip, *HERDR*, search),
  then each machine as a numbered bus with its meter (thin bars for CPU, memory and its tightest
  plan) and its spaces as numbered slots; the shown one on `selected`. At its foot, *Settings* and
  *Add machine*.
- **Chat tab**: the shown space's Assistant (Shepherdr), else its agent (the one that needs you
  first), else its terminals. The bar's leading button opens the drawer.
- **Tasks tab / Decision Stack** (`ui/agents/TasksScreen.kt`, `ui/agents/DecisionStack.kt`):
  the top bar carries a **Fleet pill** (`● Fleet · N online · M active ▾`, opening the fleet), a
  **List / Stack** toggle, and Settings. In Stack view a segmented queue progress bar (`1 OF N`)
  sits over a tactile stacked card deck with peeking underlying card edges: a **Bash / Tool
  Permission** card (badge + space/host, summary, inset command + diff block, inline *Always allow*
  switch, *Open chat* / *Inspect diff & steer* links), an **Agent Question** card (`QUESTION · <ID>`,
  concise prompt, one-tap option cards, open-chat / voice fallback), a **Ready PR** card
  (`READY · PR #N`, summary, three stat tiles, *Inspect diff*), and a calm emerald **Queue clear**
  card with shortcuts to the fleet and a new task. A bottom **One-Thumb Decision Dock**
  (*Deny* | voice / reply | primary vermilion CTA) decides from thumb reach. List view shows the
  classic groups: a *Filter tasks* field and filter row, then *Pinned*, *Needs you*, *Ready*
  (with Accept), *Working*, *Queued*, *To do*, *Done*, *Idle*. One row per task: a task's agent
  is its row. A + offers *New task*, *Assistant* and *Start an agent*.
- **Wide** (840dp and more): the drawer stays open on the left as a sidebar; the app fills the rest.

## Colour

Dark is Warm Charcoal & Vermilion, light is Warm Paper & Vermilion. Light text variants of the
vermilion, working and done states are darkened one step from the prototype fills so every
foreground/background pair holds ≥ 4.5:1 (`ContrastTest`). The light `primary` fill is
`#C93A18`, darkened from the prototype `#D9411E` (white on it is only 4.44:1).

| Token (`Herdr.colors`) | Dark | Light | Use |
| --- | --- | --- | --- |
| `ground` | `#121110` | `#F2EFE9` | Screens, the chat canvas, the terminal |
| `panel` | `#161413` | `#EAE5DC` | Bars, the nav bar, the drawer, sheets, dialogs, toasts |
| `card` | `#1C1A18` | `#FAF8F4` | Cards, tiles, tracks |
| `hover` | `#262320` | `#EFECE5` | Pressed rows, keys |
| `selected` | `#2B2724` | `#EBE7DF` | The shown space, the chosen action |
| `input` | `#131210` | `#FFFFFF` | Text fields |
| `line` | `#2A2724` | `#DDD7CC` | Rules between rows, a section heading's rule |
| `lineStrong` | `#3A3631` | `#C9C2B6` | Module frames, keycaps, an off switch |
| `frame` | `#472A20` | `#C9A189` | A quiet warm frame |
| `text` | `#EAE4DC` | `#262320` | Body and row text |
| `strong` | `#F5F2EC` | `#181614` | Titles, emphasis |
| `muted` | `#A8A29A` | `#5A554E` | Secondary lines, icons, headings, meta |
| `off` | `#78716C` | `#8C857B` | Disabled, a resting LED (not text) |
| `accent` | `#FF5A36` | `#B93414` (text variant) | Vermilion that reads as text and frames focus |
| `primary` / `onPrimary` | `#FF5A36` / `#120906` | `#C93A18` / `#FFFFFF` | The fill of your own action, with ink |
| `teal` | `#4FD1C5` | `#0A5A52` | The runtimes' chip ink |
| `notice` | `#FACC15` | `#92400E` | Offline, stale, near a limit |
| `scrim` | `#050606` 60% | `#281F16` 35% | Under sheets, dialogs, the drawer |

### States

| State | Dark | Light | Agent | Task |
| --- | --- | --- | --- | --- |
| Working | `#FACC15` | `#92400E` | working | working, merging |
| Blocked | `#FB7185` | `#A81A36` | needs you | needs you |
| Done | `#4ADE80` | `#0B5E35` | done | ready, done |
| Idle | `#A8A29A` | `#5A554E` | idle, other | queued, to do |

A state shows as a badge (`DeckBadge`, `StatusBadge`) with its word in the state's colour on its
tint, or as the section it sits in. Red is also the colour of destructive actions. Code takes its
own syntax colours (`HerdrColors.syntax(role)`); the terminal takes the sixteen ANSI colours, any
cell held at 4.5:1 on its background.

## Type

**Geist** (`Sans`) is for reading and headings: titles, headings, labels, buttons, prose, row
titles, body. **Geist Mono** (`Mono`) is for data: code, paths, counters, diffs and compact status
badges. Both bundled (`res/font`, Regular, Medium, SemiBold). In sp, so they follow the phone's
font size:

| Style | Size / line | Face | Use |
| --- | --- | --- | --- |
| `headlineMedium` | 18 / 23.4 | Sans SemiBold | Top-level titles (Tasks) |
| `headlineSmall` | 18 / 23.4 | Sans SemiBold | A task's title, Markdown h1 |
| `titleLarge` | 15 / 20.3 | Sans SemiBold | Detail bars, sheets, dialogs, empty states |
| `titleMedium` | 14 / 21 | Sans Medium | Row and card titles |
| `titleSmall` | 12 / 16.8 | Sans SemiBold | Section headings, tiles |
| `bodyLarge` | 15 / 24 | Sans | Chat prose, your turns, menu rows |
| `bodyMedium` | 14 / 21 | Sans | Body and dialog copy |
| `bodySmall` | 12 / 18 | Sans | Subtitles, hints, meta |
| `labelLarge` | 13 / 18.2 | Sans Medium | Buttons, chips, segments |
| `labelMedium` | 12 / 16.2 | Mono Medium | Counts, pills |
| `labelSmall` | 11 / 14.3, +0.08em | Mono SemiBold | Compact status badges |
| `CodeStyle` | 13 / 20 | Mono | Code, the terminal |

## Spacing, size and frames

`Space`: a 4dp grid, `xs` 4, `s` 8, `m` 12, `l` 16, `xl` 20, `xxl` 24, `xxxl` 32. Screen margin 16,
card padding 12. `Radius`: `s` 10, `m` 14, `l` 18, `xl` 22, `xxl` 26, `pill` 999. `Frame`: 1dp.
Targets at least 48dp; bars 56dp; rows 48–56dp; icons 20dp; chip icons 20–22dp; LEDs 6–7dp.

## Icons

- **Dot-matrix glyphs** (`GlyphArt`) wherever the glyph set draws one: search, settings, plus,
  minus, X, check, chevrons, server, monitor, terminal, folder, files, branch, pull request,
  compare, pin, archive, clock, layers, the sidebar. `HerdrIcons` returns them under Lucide's
  names, so screens don't change.
- **Lucide** (`HerdrIcons`) for the rest, at its own geometry (24-unit grid, 2-unit strokes).
- **Chip-package icons** (`ChipIcon`, `chipFor(program)`, `AgentMark`) for programs and agents:
  Claude, Codex, a generic agent chip for the other agents; shell, git, vim, nvim, make, htop, ssh
  in the tools' grey; bun, node, npm, python, go, cargo, docker in the runtimes' teal.

## Surfaces

| Surface | Fill | Edge |
| --- | --- | --- |
| Screen | `ground` | |
| Top bar, nav bar, bottom action bar | `panel` | a `lineStrong` rule on the content side |
| Card (`DeckCardSurface`, `QuietCard`) | `card` | `lineStrong` hairline, `Radius.l`; chosen: `selected` with a vermilion edge |
| Sheet (`HerdrSheet`, `HerdrMenu`) | `panel` | a `Radius.xl` top, a short `lineStrong` handle |
| Dialog (`HerdrDialog`) | `panel` | vermilion frame |
| Drawer | `panel` | `lineStrong` rule at its edge |
| Toast | `panel` | vermilion frame (red for an error) |
| Composer, prompt card | `card` | `lineStrong`; the prompt card red, vermilion while typing |
| + (`HerdrFab`) | `primary` | pill |
| Code block, terminal | `panel` / `ground` | |

## Components

| Component | Anatomy |
| --- | --- |
| `HerdrTopBar` | `panel`, a strong rule under it. Top level: the drawer's button, the title in sentence case, actions. Detail: back arrow, title, the place under it dim. |
| `HerdrNavBar` / `NavItem` | See Layout. |
| `SectionHeading` | Sentence case in `muted` (or a state's colour when it needs you), then a 1dp `line` rule to the edge or to its trailing action. |
| `FleetPill` | A pill with a done-colour dot: `Fleet · N online · M active ▾`; opens the fleet. |
| `StackToggle` | A pill segmented control: Stack / List. |
| `QueueProgress` | Segmented bar, one segment per waiting item, `1 OF N` in mono. |
| `DecisionDeck` / `DecisionCard` | The stacked deck over peeking card edges; permission, question, ready PR, secret and coordinator cards. |
| `DecisionDock` | *Deny* | voice / reply | primary vermilion CTA, thumb reach. |
| `QueueClearCard` | Emerald-framed calm confirmation with *Live fleet* and *New task*. |
| `QuietCard` | A module: a `lineStrong` hairline on `card`, rounded. Holds rows and sections. |
| Needs you rows (`WaitingRow`) | One row per item: the agent's chip, the title, its key and space, the question in two lines, and its one action beside it (Accept, Give it, Answer). No status badge: the section says it. |
| `ListRow`, `ActionRow`, `MenuRow` | Optional leading cell, title, a dim line, trailing or chevron. |
| `PrimaryButton` / `SecondaryButton` / `QuietButton` / `DangerButton` | Rounded, 48dp, sentence-case labels: vermilion with ink / framed on the ground / bare / the danger tint framed in red. |
| `HerdrChip` | A pill; chosen: vermilion frame, vermilion text on vermilion's tint. |
| `SegmentedPills` | One framed track; the chosen segment vermilion with ink. |
| `ViewTabs` | The views of one thing under its bar: on `panel` over a `lineStrong` rule, names in sentence case, the shown one vermilion with a 2dp vermilion bar along its bottom edge. |
| `HerdrField` | Label, the box on `input` framed in `lineStrong`, vermilion while focused. |
| `HerdrSwitch`, `SwitchRow` | A rounded track with a rounded knob; on, vermilion with an ink knob. |
| `StatusBadge`, `StatusLabel`, `Led` | See States. |
| `SlotNumber` | The space index cell: "01" in mono, framed; vermilion with ink when shown. |
| `IconTile` | A rounded framed tile; a status LED cut into its corner. |
| `ChatComposer`, chat | As before in behaviour (one round of controls, Send, Stop, mic, attach, held messages, the prompt card docked over it); rounded and flat, framed in `lineStrong`, vermilion while typing. |
| Prompt card | Framed in red (the chat's status line says it needs you); its action tag on the right; its choices as rounded buttons. |
| Terminal | `ground`, `text`, vermilion cursor; keys framed, an armed modifier vermilion. |

## States

- **Empty** (`EmptyState`): a rounded framed tile with a dim glyph, the title in sentence case,
  one dim sentence, the button that fixes it when there is one.
- **Loading** (`LoadingState`, `Spinner`): a thin dim spinner, a dim line. Before any machine
  answers, the Tasks tab says *Connecting to N machines…*, not an error.
- **Error**: `ErrorMessage` (danger tint, red frame, one sentence, Retry); `ErrorState` full-area.
- **Offline**: a `notice` "Offline · showing the last known state" over the stale content.

## Motion

Short and quiet: navigation fades and slides (200ms); sheets rise; dialogs fade (150ms); toasts drop
in from the top; the nav's vermilion bar cross-fades (180ms). A working agent's dot breathes; nothing
else moves on its own.

## Accessibility

- Every target is at least 48dp (terminal keys 52×48).
- Text 4.5:1 and marks 3:1 in both themes, on every surface text sits on and on the state tints
  (`ContrastTest`); the vermilion focus frame 3:1 on the ground.
- Layouts hold at 200% font scale; all type is in sp.
- Icon-only buttons have content descriptions; rows that open something say what; headings are
  headings; states are words, not only colours.
- Nothing is only behind a long press: a card or row with a long-press sheet offers its actions as
  TalkBack custom actions on itself.
- Back is predictive (`BackHandler`s, never `onBackPressed`).
- Chats and the terminal have their own text sizes (Settings → **Text size**).
