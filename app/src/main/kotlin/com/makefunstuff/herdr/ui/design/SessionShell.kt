package com.makefunstuff.herdr.ui.design

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.makefunstuff.herdr.ui.theme.Herdr
import com.makefunstuff.herdr.ui.theme.Radius
import com.makefunstuff.herdr.ui.theme.Space

/** The four modes of an agent session, as the Decision Deck's session switcher. */
enum class SessionMode(val label: String) {
    Chat("Chat"),
    Diff("Diff"),
    Steps("Steps"),
    Term("Term"),
}

/**
 * The 4-mode session switcher: a rounded track with four segments. The chosen segment sits on the
 * selected fill with strong text; the others are dim. As the desktop's shown space slot.
 * Every segment is at least a 48dp touch target. [modes] narrows the segments where a screen's
 * backend has no data for a mode; a null [selected] highlights none (a menu-reached page is showing).
 */
@Composable
fun SessionModeBar(
    selected: SessionMode?,
    onSelect: (SessionMode) -> Unit,
    modes: List<SessionMode> = SessionMode.entries,
    modifier: Modifier = Modifier,
) {
    val c = Herdr.colors
    Row(
        modifier.fillMaxWidth()
            .padding(horizontal = Space.screen)
            .clip(RoundedCornerShape(Radius.m))
            .background(c.panel)
            .hairline(RoundedCornerShape(Radius.m), c.line)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        modes.forEach { mode ->
            val on = mode == selected
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(Radius.s))
                    .background(if (on) (if (c.dark) c.selected else c.card) else Color.Transparent)
                    .clickable(role = Role.Tab, onClick = { onSelect(mode) })
                    .semantics { this.selected = on }
                    .padding(horizontal = Space.xs),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    mode.label,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (on) c.strong else c.muted,
                )
            }
        }
    }
}

/**
 * The session header: a rounded back button, a status dot with the title, a mono subtitle under it
 * (agent · host · ctx%), and a [Fleet] shortcut on the right. As the Decision Deck's chat header.
 * Supports the same drawer, overflow, title-tap and screen-change affordances as [HerdrTopBar].
 * Every interactive target is at least a 48dp touch target.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SessionHeader(
    title: String,
    subtitle: String?,
    statusColor: Color,
    statusWord: String? = null,
    onBack: (() -> Unit)?,
    backLabel: String = "Back",
    onFleet: (() -> Unit)? = null,
    fleetLabel: String = "Fleet",
    onTitle: (() -> Unit)? = null,
    titleAction: String = "Open",
    onMore: (() -> Unit)? = null,
    moreLabel: String = "More",
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = Herdr.colors
    val drawer = LocalBarDrawer.current?.takeIf { onBack == null || LocalInTab.current }
    val more = LocalBarMore.current
    val change = LocalScreenChange.current
    if (change != null) SideEffect { change.title = title }
    Row(
        modifier.fillMaxWidth()
            .background(c.panel)
            .drawBehind {
                drawLine(c.lineStrong, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1.dp.toPx())
            }
            .statusBarsPadding()
            // Space.screen only at a free edge; next to an icon (back, drawer, Fleet, more) Space.xs.
            .padding(start = if (onBack == null && drawer == null) Space.screen else Space.xs, end = Space.xs)
            .padding(vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (drawer != null) {
            BarIcon(HerdrIcons.Menu, "Spaces", drawer)
        } else if (onBack != null) {
            Box(
                Modifier.size(48.dp)
                    .clip(RoundedCornerShape(Radius.m))
                    .background(c.card)
                    .hairline(RoundedCornerShape(Radius.m), c.line)
                    .clickable(role = Role.Button, onClick = onBack)
                    .semantics { contentDescription = backLabel },
                contentAlignment = Alignment.Center,
            ) {
                Icon(HerdrIcons.ArrowLeft, contentDescription = null, tint = c.text, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(Space.s))
        }
        Column(
            Modifier.weight(1f).heightIn(min = 48.dp).then(
                if (onTitle != null) Modifier.combinedClickable(
                    onClickLabel = titleAction, onClick = onTitle,
                    onLongClick = change?.let { { it.open() } },
                    onLongClickLabel = change?.let { "Change this screen" },
                ) else if (change != null) Modifier.pointerInput(change) {
                    detectTapGestures(onLongPress = { change.open() })
                }.semantics {
                    onLongClick("Change this screen") { change.open(); true }
                } else Modifier,
            ),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Decorative: the visible status word below the title is the announcement.
                Box(Modifier.size(7.dp).background(statusColor, RoundedCornerShape(Radius.pill)))
                Spacer(Modifier.width(7.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    color = c.strong,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            // Keep the status out of the title's row: at large font scales it must not starve
            // the title when the header also has back, action and overflow buttons.
            if (statusWord != null || subtitle != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 14.dp),
                ) {
                    if (statusWord != null) {
                        Text(
                            statusWord,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (subtitle != null) {
                        if (statusWord != null) {
                            Text("·", style = MaterialTheme.typography.labelMedium, color = c.muted, modifier = Modifier.padding(horizontal = Space.xs))
                        }
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = c.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
        if (onFleet != null) {
            Spacer(Modifier.width(Space.s))
            Box(
                Modifier.heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(Radius.m))
                    .background(c.card)
                    .hairline(RoundedCornerShape(Radius.m), c.line)
                    .clickable(role = Role.Button, onClick = onFleet)
                    .padding(horizontal = Space.m),
                contentAlignment = Alignment.Center,
            ) {
                Text(fleetLabel, style = MaterialTheme.typography.labelLarge, color = c.text)
            }
        }
        if (onMore != null) {
            BarIcon(HerdrIcons.Ellipsis, moreLabel, onMore)
        }
        if (more != null) {
            Row(verticalAlignment = Alignment.CenterVertically, content = more)
        }
    }
}
