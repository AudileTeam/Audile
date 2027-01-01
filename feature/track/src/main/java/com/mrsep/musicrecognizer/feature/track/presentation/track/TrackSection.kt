package com.mrsep.musicrecognizer.feature.track.presentation.track

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.compose.ui.unit.dp
import com.mrsep.musicrecognizer.core.domain.recognition.model.RecognitionProvider
import com.mrsep.musicrecognizer.core.domain.track.model.MusicService
import com.mrsep.musicrecognizer.core.ui.theme.MusicRecognizerTheme
import kotlinx.collections.immutable.toImmutableList

@Composable
internal fun TrackSection(
    modifier: Modifier = Modifier,
    track: TrackUi,
    artistFirst: Boolean,
    isLoadingLinks: Boolean,
    isExpandedScreen: Boolean,
    onArtworkClick: (() -> Unit)? = null,
    onArtworkClickLabel: String?,
    onArtworkLongClick: (() -> Unit)? = null,
    onArtworkLongClickLabel: String?,
    createSeedColor: Boolean,
    onSeedColorCreated: (Int) -> Unit,
) {
    if (isExpandedScreen) {
        Row(modifier = modifier) {
            AlbumArtwork(
                artworkThumbUrl = track.artworkThumbUrl,
                artworkUrl = track.artworkUrl,
                elevation = 2.dp,
                shape = MaterialTheme.shapes.extraLarge,
                onLoadedArtworkClick = onArtworkClick,
                onLoadedArtworkClickLabel = onArtworkClickLabel,
                onLoadedArtworkLongClick = onArtworkLongClick,
                onLoadedArtworkLongClickLabel = onArtworkLongClickLabel,
                createSeedColor = createSeedColor,
                onSeedColorCreated = onSeedColorCreated,
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp)
                    .fillMaxWidth(0.33f)
                    .aspectRatio(1f)
            )
            Column(modifier = Modifier.padding(end = 16.dp)) {
                TrackInfoColumn(
                    title = track.title,
                    artist = track.artist,
                    artistFirst = artistFirst,
                    album = track.album,
                    year = track.year,
                    modifier = Modifier
                        .animateContentSize()
                        .fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))
                MusicServiceChipsFlowRow(
                    isLoading = isLoadingLinks,
                    trackLinks = track.trackLinks,
                    modifier = Modifier
                        .animateContentSize(animationSpec = tween(2000))
                        .fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    } else {
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AlbumArtwork(
                artworkThumbUrl = track.artworkThumbUrl,
                artworkUrl = track.artworkUrl,
                elevation = 2.dp,
                shape = MaterialTheme.shapes.extraLarge,
                onLoadedArtworkClick = onArtworkClick,
                onLoadedArtworkClickLabel = onArtworkClickLabel,
                onLoadedArtworkLongClick = onArtworkLongClick,
                onLoadedArtworkLongClickLabel = onArtworkLongClickLabel,
                createSeedColor = createSeedColor,
                onSeedColorCreated = onSeedColorCreated,
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .sizeIn(maxWidth = 600.dp)
                    .aspectRatio(1f),
            )
            Spacer(Modifier.height(16.dp))
            TrackInfoColumn(
                title = track.title,
                artist = track.artist,
                artistFirst = artistFirst,
                album = track.album,
                year = track.year,
                modifier = Modifier
                    .animateContentSize()
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(8.dp))
            MusicServiceChipsFlowRow(
                isLoading = isLoadingLinks,
                trackLinks = track.trackLinks,
                modifier = Modifier
                    .animateContentSize(animationSpec = tween(500))
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@PreviewScreenSizes
@Composable
private fun Preview() {
    MusicRecognizerTheme(dynamicColor = false) {
        TrackSection(
            track = TrackUi(
                id = "1",
                title = "Track title",
                artist = "Track artist",
                album = "Track album",
                year = "2024",
                artworkUrl = null,
                artworkThumbUrl = null,
                trackLinks = MusicService.entries.map { TrackLink("", it) }.toImmutableList(),
                isFavorite = false,
                duration = "2:45",
                recognizedAt = "2:22",
                recognizedBy = RecognitionProvider.Audd,
                lastRecognitionDate = "{lastRecognitionDate}",
                releaseDate = "{releaseDate}",
                themeSeedColor = null,
                lyrics = null,
                isrc = "isrc-example"
            ),
            artistFirst = false,
            isLoadingLinks = false,
            isExpandedScreen = true,
            onArtworkClick = {},
            onArtworkLongClick = {},
            onArtworkClickLabel = null,
            onArtworkLongClickLabel = null,
            createSeedColor = false,
            onSeedColorCreated = {},
            modifier = Modifier.verticalScroll(rememberScrollState())
        )
    }
}
