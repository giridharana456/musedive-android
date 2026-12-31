// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.ColumnScope

/**
 * Design tokens and controls borrowed from the open component libraries — shadcn/ui's hairline-bordered cards,
 * muted captions and segmented tabs, Radix's switch rows, and the list rows of Ionic and React Native Paper —
 * drawn in MuseDive's own palette so light, dark and violet keep their character. No code is copied from them.
 */
object Shadcn {
    val radius = 12.dp
    val radiusSmall = 8.dp
    val border = 1.dp
}

/** A bordered card: surface fill, one hairline, generous inside padding (shadcn/ui Card). */
@Composable
fun BorderedCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val palette = LocalPalette.current
    Column(
        modifier
            .fillMaxWidth()
            .background(palette.surface, ContinuousShape(Shadcn.radius))
            .border(Shadcn.border, palette.hairline, ContinuousShape(Shadcn.radius))
            .padding(Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.m),
        content = content,
    )
}

/**
 * A setting row: title, optional muted description, switch at the end. The whole row is the touch target and
 * carries Switch semantics (Radix Switch), so TalkBack reads it as one control.
 */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
) {
    val palette = LocalPalette.current
    Row(
        modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .defaultMinSize(minHeight = 48.dp)
            .padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MuseType.note, color = if (enabled) palette.ink else palette.ink2)
            description?.let { Text(it, style = MuseType.small, color = palette.ink2) }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** One-of-many tabs: a quiet trough with the chosen option filled in ink (shadcn/ui Tabs, segmented). */
@Composable
fun Segmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val palette = LocalPalette.current
    val trough = ContinuousShape(Shadcn.radiusSmall)
    val chip = ContinuousShape(Shadcn.radiusSmall - 4.dp)
    Row(
        modifier
            .fillMaxWidth()
            .background(palette.key, trough)
            .border(Shadcn.border, palette.hairline, trough)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEachIndexed { index, label ->
            val on = index == selected
            Text(
                label,
                style = MuseType.small,
                color = if (on) palette.surface else palette.ink2,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .background(if (on) palette.ink else Color.Transparent, chip)
                    .selectable(selected = on, role = Role.Tab, onClick = { onSelect(index) })
                    .padding(vertical = 9.dp, horizontal = 2.dp),
            )
        }
    }
}

/** A bordered text input with an optional label above and placeholder inside (shadcn/ui Input). */
@Composable
fun InputField(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
) {
    val palette = LocalPalette.current
    val shape = ContinuousShape(Shadcn.radiusSmall)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        label?.let { Text(it, style = MuseType.small, color = palette.ink2) }
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = MuseType.note.copy(color = palette.ink),
            cursorBrush = SolidColor(palette.ink),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(palette.key, shape)
                        .border(Shadcn.border, palette.hairline, shape)
                        .padding(horizontal = Space.m, vertical = Space.s),
                ) {
                    if (value.isEmpty()) Text(placeholder, style = MuseType.note, color = palette.ink2.copy(alpha = 0.75f))
                    inner()
                }
            },
        )
    }
}

/** A small pill tag for a state at a glance (shadcn/ui Badge). */
@Composable
fun Badge(text: String, modifier: Modifier = Modifier, tone: Color? = null) {
    val palette = LocalPalette.current
    Row(
        modifier
            .background(tone?.copy(alpha = 0.14f) ?: palette.key, ContinuousShape(Radius.key))
            .border(Shadcn.border, tone?.copy(alpha = 0.5f) ?: palette.hairline, ContinuousShape(Radius.key))
            .padding(horizontal = Space.m, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = { Text(text, style = MuseType.mono, color = tone ?: palette.ink2) },
    )
}

/** A list row with a hairline separator underneath, like the settings lists of Ionic and Paper. */
@Composable
fun ListRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val palette = LocalPalette.current
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).padding(vertical = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
        Box(Modifier.fillMaxWidth().padding(top = Space.xs).background(palette.hairline).defaultMinSize(minHeight = 1.dp))
    }
}
