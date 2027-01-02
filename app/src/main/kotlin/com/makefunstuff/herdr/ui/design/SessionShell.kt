package com.makefunstuff.herdr.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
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
 */
@Composable
fun SessionModeBar(
    selected: SessionMode,
    onSelect: (SessionMode) -> Unit,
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
        SessionMode.entries.forEach { mode ->
            val on = mode == selected
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(Radius.s))
                    .background(if (on) c.selected else Color.Transparent)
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
 */
@Composable
fun SessionHeader(
    title: String,
    subtitle: String?,
    statusColor: Color,
    onBack: (() -> Unit)?,
    onFleet: (() -> Unit)? = null,
    fleetLabel: String = "Fleet",
    modifier: Modifier = Modifier,
) {
    val c = Herdr.colors
    Row(
        modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Box(
                Modifier.size(44.dp)
                    .clip(RoundedCornerShape(Radius.m))
                    .background(c.card)
                    .hairline(RoundedCornerShape(Radius.m), c.line)
                    .clickable(role = Role.Button, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(HerdrIcons.ArrowLeft, contentDescription = "Back", tint = c.text, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(Space.m))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).background(statusColor, RoundedCornerShape(Radius.pill)))
                Spacer(Modifier.width(7.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    color = c.strong,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = c.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 14.dp),
                )
            }
        }
        if (onFleet != null) {
            Spacer(Modifier.width(Space.s))
            Box(
                Modifier.heightIn(min = 44.dp)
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
    }
}
