package com.mrsep.musicrecognizer.core.metadata.lyrics

import com.mrsep.musicrecognizer.core.domain.recognition.model.NetworkResult
import com.mrsep.musicrecognizer.core.domain.track.model.Lyrics
import com.mrsep.musicrecognizer.core.domain.track.model.LyricsSource
import com.mrsep.musicrecognizer.core.domain.track.model.Track

interface LyricsFetcher {
    val source: LyricsSource
    suspend fun fetch(track: Track): NetworkResult<Lyrics?>
}
