package com.mrsep.musicrecognizer.feature.track.presentation.track

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mrsep.musicrecognizer.core.domain.track.model.MusicService
import com.mrsep.musicrecognizer.core.ui.resources.titleId
import com.mrsep.musicrecognizer.core.strings.R as StringsR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShareBottomSheet(
    track: TrackUi,
    artistFirst: Boolean,
    sheetState: SheetState,
    onDismissRequest: () -> Unit,
    onShareClick: (String) -> Unit,
    onCopyClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        modifier = modifier
    ) {
        var titleSelected by rememberSaveable(track.title) { mutableStateOf(true) }
        var artistSelected by rememberSaveable(track.artist) { mutableStateOf(true) }
        var albumSelected by rememberSaveable(track.album) { mutableStateOf(false) }
        var yearSelected by rememberSaveable(track.year) { mutableStateOf(false) }
        var selectedMusicServices by rememberSaveable(track.trackLinks) {
            mutableStateOf(setOf<MusicService>())
        }
        var lyricsSelected by rememberSaveable(track.lyrics) { mutableStateOf(false) }

        fun buildStringToShare() = buildString {
            val titleAndArtist = listOf(
                titleSelected to track.title,
                artistSelected to track.artist,
            ).let { if (artistFirst) it.reversed() else it }
            titleAndArtist.forEach { (selected, value) ->
                if (selected) if (isNotBlank()) append(" - $value") else append(value)
            }
            if (albumSelected && track.album != null) {
                if (isNotBlank()) append(" - ${track.album}") else append(track.album)
            }
            if (yearSelected && track.year != null) {
                if (isNotBlank()) append(" (${track.year})") else append(track.year)
            }
            if (lyricsSelected && track.lyrics != null) {
                if (isNotEmpty()) append("\n\n${track.lyrics.plain}") else append(track.lyrics.plain)
            }
            track.trackLinks
                .filter { selectedMusicServices.contains(it.service) }
                .joinToString("\n") { it.url }
                .takeIf { serviceUrls -> serviceUrls.isNotBlank() }?.let { serviceUrls ->
                    if (isNotEmpty()) append("\n\n$serviceUrls") else append(serviceUrls)
                }
        }

        val shareAllowed = titleSelected || artistSelected || albumSelected ||
                yearSelected || selectedMusicServices.isNotEmpty() || lyricsSelected

        Text(
            text = stringResource(StringsR.string.share),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(16.dp))
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .fillMaxWidth()
                .weight(1f, false)
        ) {
            ShareGroup(title = stringResource(StringsR.string.track_metadata)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    val titleChip = @Composable {
                        FilterChip(
                            selected = titleSelected,
                            onClick = { titleSelected = !titleSelected },
                            label = { Text(text = stringResource(StringsR.string.title)) }
                        )
                    }
                    val artistChip = @Composable {
                        FilterChip(
                            selected = artistSelected,
                            onClick = { artistSelected = !artistSelected },
                            label = { Text(text = stringResource(StringsR.string.artist)) }
                        )
                    }
                    if (artistFirst) {
                        artistChip()
                        titleChip()
                    } else {
                        titleChip()
                        artistChip()
                    }
                    track.album?.let {
                        FilterChip(
                            selected = albumSelected,
                            onClick = { albumSelected = !albumSelected },
                            label = { Text(text = stringResource(StringsR.string.album)) }
                        )
                    }
                    track.year?.let {
                        FilterChip(
                            selected = yearSelected,
                            onClick = { yearSelected = !yearSelected },
                            label = { Text(text = stringResource(StringsR.string.year)) }
                        )
                    }
                    track.lyrics?.let {
                        FilterChip(
                            selected = lyricsSelected,
                            onClick = { lyricsSelected = !lyricsSelected },
                            label = { Text(text = stringResource(StringsR.string.lyrics)) }
                        )
                    }
                }
            }
            if (track.trackLinks.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                ShareGroup(title = stringResource(StringsR.string.share_music_services_links)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        track.trackLinks.forEach { (_, serviceType) ->
                            val selected = selectedMusicServices.contains(serviceType)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedMusicServices = if (selected) {
                                        selectedMusicServices - serviceType
                                    } else {
                                        selectedMusicServices + serviceType
                                    }
                                },
                                label = { Text(text = stringResource(serviceType.titleId())) }
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            TextButton(
                onClick = { onCopyClick(buildStringToShare()) },
                enabled = shareAllowed
            ) {
                Text(
                    text = stringResource(StringsR.string.copy),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            TextButton(
                onClick = { onShareClick(buildStringToShare()) },
                enabled = shareAllowed
            ) {
                Text(
                    text = stringResource(StringsR.string.share),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ShareGroup(
    modifier: Modifier = Modifier,
    title: String,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .semantics { heading() }
        )
        Spacer(Modifier.height(12.dp))
        content()
        Spacer(Modifier.height(4.dp))
    }
}
