package com.mrsep.musicrecognizer.feature.recognition.scheduler

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mrsep.musicrecognizer.core.domain.preferences.PreferencesRepository
import com.mrsep.musicrecognizer.core.domain.recognition.model.NetworkError
import com.mrsep.musicrecognizer.core.domain.recognition.model.NetworkResult
import com.mrsep.musicrecognizer.core.domain.track.TrackRepository
import com.mrsep.musicrecognizer.core.domain.track.model.LyricsSource
import com.mrsep.musicrecognizer.core.metadata.lyrics.LyricsFetcher
import com.mrsep.musicrecognizer.core.metadata.lyrics.kugou.KuGouLyricsFetcher
import com.mrsep.musicrecognizer.core.metadata.lyrics.lrclib.LrcLibLyricsFetcher
import com.mrsep.musicrecognizer.core.metadata.lyrics.paxsenix.PaxsenixLyricsFetcher
import com.mrsep.musicrecognizer.feature.recognition.scheduler.TrackMetadataFetchManagerImpl.Companion.buildWorkTagForTrack
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.await
import java.util.UUID

@HiltWorker
internal class LyricsFetchWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val trackRepository: TrackRepository,
    private val preferencesRepository: PreferencesRepository,
    private val lrcLibLyricsFetcher: LrcLibLyricsFetcher,
    private val paxsenixLyricsFetcher: PaxsenixLyricsFetcher,
    private val kuGouLyricsFetcher: KuGouLyricsFetcher,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        Log.d(TAG, "$TAG started with attempt #$runAttemptCount")
        val trackId = inputData.getTrackId()
        val allowedSources = inputData.getAllowedSources()

        val failedSourcesToRetry = fetchAndUpdateLyrics(trackId, allowedSources)

        return when {
            failedSourcesToRetry.isEmpty() -> Result.success()

            runAttemptCount >= MAX_ATTEMPTS -> {
                Log.w(TAG, "$TAG canceled, attempt=$runAttemptCount, maxAttempts=$MAX_ATTEMPTS")
                Result.failure()
            }

            else -> {
                val workManager = WorkManager.getInstance(appContext)
                val updatedRequest = buildOneTimeWorkRequest(trackId, failedSourcesToRetry, id)
                val updateResult = workManager.updateWork(updatedRequest).await()
                if (updateResult == WorkManager.UpdateResult.NOT_APPLIED) {
                    Log.e(TAG, "Failed to update work request")
                    Result.failure()
                } else {
                    Result.retry()
                }
            }
        }
    }

    /* Returns the set of sources whose fetch failed and should be retried */
    private suspend fun fetchAndUpdateLyrics(
        trackId: String,
        allowedSources: Set<LyricsSource>,
    ): Set<LyricsSource> {
        if (allowedSources.isEmpty()) return emptySet()
        val sourcesToRetry = mutableSetOf<LyricsSource>()
        val enabledSources = preferencesRepository.userPreferencesFlow.first()
            .lyricsSources
            .filter { it.enabled }
            .map { it.source }
        for (source in enabledSources) {
            if (source !in allowedSources) continue

            val track = trackRepository.getTrackFlow(trackId).first() ?: return emptySet()
            if (track.lyrics != null) return emptySet()

            when (val result = source.fetcher().fetch(track)) {
                is NetworkResult.Success -> {
                    val lyrics = result.data ?: continue
                    trackRepository.updateTransform(trackId) { previous ->
                        if (previous.lyrics != null) previous else previous.copy(lyrics = lyrics)
                    }
                    return emptySet()
                }

                is NetworkError.BadConnection -> sourcesToRetry += source
                is NetworkError.HttpError -> if (result.isServerError) sourcesToRetry += source
                is NetworkError.UnhandledError -> Unit
            }
        }
        return sourcesToRetry
    }

    private fun LyricsSource.fetcher(): LyricsFetcher = when (this) {
        LyricsSource.LrcLib -> lrcLibLyricsFetcher
        LyricsSource.Paxsenix -> paxsenixLyricsFetcher
        LyricsSource.KuGou -> kuGouLyricsFetcher
    }

    companion object {
        const val TAG = "LyricsFetchWorker"
        private const val MAX_ATTEMPTS = 3
        private const val INPUT_KEY_TRACK_ID = "TRACK_ID"
        private const val INPUT_KEY_ALLOWED_SOURCES = "ALLOWED_SOURCES"

        fun buildUniqueWorkerName(trackId: String) = "LYRICS_FETCHER_ID#$trackId"

        fun buildOneTimeWorkRequest(
            trackId: String,
            allowedSources: Set<LyricsSource> = LyricsSource.entries.toSet(),
            workId: UUID? = null,
        ): OneTimeWorkRequest {
            val data = Data.Builder()
                .putString(INPUT_KEY_TRACK_ID, trackId)
                .putStringArray(INPUT_KEY_ALLOWED_SOURCES, allowedSources.toNameArray())
                .build()
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            return OneTimeWorkRequestBuilder<LyricsFetchWorker>()
                .apply { workId?.let { setId(workId) } }
                .addTag(TAG)
                .addTag(buildWorkTagForTrack(trackId))
                .apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    }
                }
                .setConstraints(constraints)
                .setInputData(data)
                .build()
        }

        private fun Set<LyricsSource>.toNameArray(): Array<String?> =
            map(LyricsSource::name).toTypedArray()

        private fun Data.getTrackId() = getString(INPUT_KEY_TRACK_ID)
            ?: error("$TAG requires track ID as parameter")

        private fun Data.getAllowedSources() = getNullableStringArray(INPUT_KEY_ALLOWED_SOURCES)
            ?.mapNotNull { source ->
                source?.let { runCatching { LyricsSource.valueOf(source) }.getOrNull() }
            }
            ?.toSet()
            ?: error("$TAG requires set of allowed sources as parameter")
    }
}
