package com.mrsep.musicrecognizer.feature.preferences.presentation

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.mrsep.musicrecognizer.core.domain.preferences.LyricsSourcePreference
import com.mrsep.musicrecognizer.core.domain.track.model.LyricsSource
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import com.mrsep.musicrecognizer.core.strings.R as StringsR
import com.mrsep.musicrecognizer.core.ui.R as UiR

@Composable
internal fun LyricsSourcesDialog(
    modifier: Modifier = Modifier,
    lyricsSources: List<LyricsSourcePreference>,
    onLyricsSourcesChanged: (List<LyricsSourcePreference>) -> Unit,
    onDismissClick: () -> Unit,
) {
    var sources by rememberSaveable(stateSaver = LyricsSourceListSaver) {
        mutableStateOf(lyricsSources)
    }
    val initialSources = remember { lyricsSources }
    val dismissDialog = {
        if (sources != initialSources) onLyricsSourcesChanged(sources)
        onDismissClick()
    }
    val hapticFeedback = LocalHapticFeedback.current
    val lazyListState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        sources = sources.toMutableList().apply {
            add(to.index, removeAt(from.index))
        }
        hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    }

    AlertDialog(
        modifier = modifier,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = {
            Text(text = stringResource(StringsR.string.lyrics_sources_dialog_title))
        },
        confirmButton = {
            TextButton(onClick = dismissDialog) {
                Text(text = stringResource(StringsR.string.close))
            }
        },
        dismissButton = {
            TextButton(onClick = { sources = LyricsSourcePreference.defaultOrder }) {
                Text(text = stringResource(StringsR.string.reset))
            }
        },
        text = {
            Column {
                Text(
                    text = stringResource(StringsR.string.lyrics_sources_dialog_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(16.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    state = lazyListState,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(sources, key = { it.source }) { preference ->
                        ReorderableItem(
                            reorderableState,
                            key = preference.source,
                            animateItemModifier = Modifier.animateItem(),
                        ) { isDragging ->
                            val elevation by animateDpAsState(if (isDragging) 4.dp else 0.dp)
                            LyricsSourceRow(
                                source = preference.source,
                                enabled = preference.enabled,
                                elevation = elevation,
                                onToggle = { sources = sources.withToggled(preference.source) },
                                dragHandleModifier = Modifier.draggableHandle(
                                    onDragStarted = {
                                        hapticFeedback.performHapticFeedback(
                                            HapticFeedbackType.GestureThresholdActivate
                                        )
                                    },
                                    onDragStopped = {
                                        hapticFeedback.performHapticFeedback(
                                            HapticFeedbackType.GestureEnd
                                        )
                                    },
                                ),
                            )
                        }
                    }
                }
            }
        },
        onDismissRequest = dismissDialog,
    )
}

@Composable
private fun LyricsSourceRow(
    source: LyricsSource,
    enabled: Boolean,
    elevation: Dp,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    dragHandleModifier: Modifier,
) {
    val shape = MaterialTheme.shapes.large
    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(elevation, shape, clip = false)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .toggleable(
                value = enabled,
                onValueChange = { onToggle() },
                role = Role.Checkbox,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = enabled,
            onCheckedChange = null,
            modifier = Modifier.minimumInteractiveComponentSize(),
        )
        Text(
            text = source.title(),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = {},
            modifier = dragHandleModifier,
        ) {
            Icon(
                painter = painterResource(UiR.drawable.outline_drag_handle_24),
                contentDescription = stringResource(StringsR.string.reorder),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

internal fun LyricsSource.title() = when (this) {
    LyricsSource.LrcLib -> "LRCLIB"
    LyricsSource.Paxsenix -> "Paxsenix"
    LyricsSource.KuGou -> "KuGou"
}

private fun List<LyricsSourcePreference>.withToggled(source: LyricsSource) = map { preference ->
    if (preference.source == source) preference.copy(enabled = !preference.enabled) else preference
}

// Avoid listSaver: it encodes an empty list as null, which rememberSaveable treats as missing state
private val LyricsSourceListSaver = Saver<List<LyricsSourcePreference>, List<String>>(
    save = { sources -> sources.map { "${it.source.name}:${if (it.enabled) "1" else "0"}" } },
    restore = { saved ->
        val parsed = saved.mapNotNull { token ->
            val name = token.substringBefore(':', "")
            val flag = token.substringAfter(':', "")
            val source = LyricsSource.entries.find { it.name == name } ?: return@mapNotNull null
            if (flag != "0" && flag != "1") return@mapNotNull null
            LyricsSourcePreference(source, flag == "1")
        }
        LyricsSourcePreference.normalize(parsed)
    },
)
