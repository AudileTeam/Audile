package com.mrsep.musicrecognizer.core.data.preferences

import android.util.Log
import androidx.datastore.core.DataStore
import com.mrsep.musicrecognizer.core.datastore.UserPreferencesProto
import com.mrsep.musicrecognizer.core.datastore.UserPreferencesProto.getDefaultInstance
import com.mrsep.musicrecognizer.core.datastore.UserPreferencesProtoKt
import com.mrsep.musicrecognizer.core.datastore.copy
import com.mrsep.musicrecognizer.core.common.di.IoDispatcher
import com.mrsep.musicrecognizer.core.data.PersistentStoreLock
import com.mrsep.musicrecognizer.core.domain.preferences.AcrCloudConfig
import com.mrsep.musicrecognizer.core.domain.preferences.AuddConfig
import com.mrsep.musicrecognizer.core.domain.preferences.AudioCaptureMode
import com.mrsep.musicrecognizer.core.domain.preferences.AutoBackupPreferences
import com.mrsep.musicrecognizer.core.domain.preferences.AutoBackupResult
import com.mrsep.musicrecognizer.core.domain.preferences.FallbackPolicy
import com.mrsep.musicrecognizer.core.domain.preferences.HapticFeedback
import com.mrsep.musicrecognizer.core.domain.preferences.LyricsSourcePreference
import com.mrsep.musicrecognizer.core.domain.preferences.LyricsStyle
import com.mrsep.musicrecognizer.core.domain.preferences.PreferencesRepository
import com.mrsep.musicrecognizer.core.domain.preferences.SnappedWindowPosition
import com.mrsep.musicrecognizer.core.domain.preferences.ThemeMode
import com.mrsep.musicrecognizer.core.domain.preferences.TrackFilter
import com.mrsep.musicrecognizer.core.domain.preferences.UserPreferences
import com.mrsep.musicrecognizer.core.domain.recognition.model.RecognitionProvider
import com.mrsep.musicrecognizer.core.domain.track.model.LyricsSource
import com.mrsep.musicrecognizer.core.domain.track.model.MusicService
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

private const val TAG = "PreferencesRepositoryImpl"

internal class PreferencesRepositoryImpl @Inject constructor(
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val dataStore: DataStore<UserPreferencesProto>,
    private val storeLock: PersistentStoreLock,
) : PreferencesRepository {

    override val userPreferencesFlow: Flow<UserPreferences> = dataStore.data
        .ioExceptionCatcherOnRead()
        .map(UserPreferencesProto::toDomain)
        .flowOn(ioDispatcher)

    override suspend fun setOnboardingCompleted(value: Boolean) {
        safeWriter { onboardingCompleted = value }
    }

    override suspend fun setCurrentRecognitionProvider(value: RecognitionProvider) {
        safeWriter { currentRecognitionProvider = value.toProto() }
    }

    override suspend fun setAuddConfig(value: AuddConfig) {
        safeWriter { apiToken = value.apiToken }
    }

    override suspend fun setAcrCloudConfig(value: AcrCloudConfig) {
        safeWriter { acrCloudConfig = value.toProto() }
    }

    override suspend fun setDefaultAudioCaptureMode(value: AudioCaptureMode) {
        safeWriter { defaultAudioCaptureMode = value.toProto() }
    }

    override suspend fun setMainButtonLongPressAudioCaptureMode(value: AudioCaptureMode) {
        safeWriter { mainButtonLongPressAudioCaptureMode = value.toProto() }
    }

    override suspend fun setLastUsedAudioCaptureMode(value: AudioCaptureMode) {
        safeWriter { lastUsedAudioCaptureMode = value.toProto() }
    }

    override suspend fun setUsePrerecording(value: Boolean) {
        safeWriter { usePrerecording = value }
    }

    override suspend fun setUseAltDeviceSoundSource(value: Boolean) {
        safeWriter { useAltDeviceSoundSource = value }
    }

    override suspend fun setFallbackPolicy(value: FallbackPolicy) {
        safeWriter { fallbackPolicy = value.toProto() }
    }

    override suspend fun setAutoDeleteSavedRecordingOnMatch(value: Boolean) {
        safeWriter { autoDeleteSavedRecordingOnMatch = value }
    }

    override suspend fun setRecognizeOnStartup(value: Boolean) {
        safeWriter { recognizeOnStartup = value }
    }

    override suspend fun setNotificationServiceEnabled(value: Boolean) {
        safeWriter { notificationServiceEnabled = value }
    }

    override suspend fun setFloatingButtonEnabled(value: Boolean) {
        safeWriter { floatingButtonEnabled = value }
    }

    override suspend fun setFloatingButtonPosition(value: SnappedWindowPosition) {
        safeWriter { floatingButtonPosition = value.toProto() }
    }

    override suspend fun setDynamicColorsEnabled(value: Boolean) {
        safeWriter { dynamicColorsEnabled = value }
    }

    override suspend fun setArtworkBasedThemeEnabled(value: Boolean) {
        safeWriter { artworkBasedThemeEnabled = value }
    }

    override suspend fun setRequiredMusicServices(services: List<MusicService>) {
        check(services.toSet().size == services.size) {
            "RequiredMusicServices must contain only unique values"
        }
        safeWriter {
            requiredMusicServices.clear()
            requiredMusicServices.addAll(services.map(MusicService::toProto))
        }
    }

    override suspend fun setLyricsStyle(value: LyricsStyle) {
        safeWriter { lyricsStyle = value.toProto() }
    }

    override suspend fun setLyricsSources(sources: List<LyricsSourcePreference>) {
        val uniqueSources = sources.map { it.source }.toSet()
        check(uniqueSources.size == sources.size && uniqueSources == LyricsSource.entries.toSet()) {
            "Lyrics sources must contain each source once"
        }
        safeWriter {
            lyricsSources.clear()
            lyricsSources.addAll(sources.map(LyricsSourcePreference::toProto))
        }
    }

    override suspend fun setTrackFilter(value: TrackFilter) {
        safeWriter { trackFilter = value.toProto() }
    }

    override suspend fun setHapticFeedback(value: HapticFeedback) {
        safeWriter { hapticFeedback = value.toProto() }
    }

    override suspend fun setUseGridForLibrary(value: Boolean) {
        safeWriter { useGridForLibrary = value }
    }

    override suspend fun setUseGridForRecognitionQueue(value: Boolean) {
        safeWriter { useGridForRecognitionQueue = value }
    }

    override suspend fun setShowRecognitionDateInLibrary(value: Boolean) {
        safeWriter { showRecognitionDateInLibrary = value }
    }

    override suspend fun setShowCreationDateInQueue(value: Boolean) {
        safeWriter { showCreationDateInQueue = value }
    }

    override suspend fun setArtistFirstInTrackInfo(value: Boolean) {
        safeWriter { artistFirstInTrackInfo = value }
    }

    override suspend fun setThemeMode(value: ThemeMode) {
        safeWriter { themeMode = value.toProto() }
    }

    override suspend fun setUsePureBlackForDarkTheme(value: Boolean) {
        safeWriter { usePureBlackForDarkTheme = value }
    }

    override suspend fun setAutoBackupEnabled(value: Boolean) {
        safeWriter {
            autoBackup = autoBackup.copy { enabled = value }
        }
    }

    override suspend fun setAutoBackupTreeUri(value: String) {
        safeWriter {
            autoBackup = autoBackup.copy { treeUri = value }
        }
    }

    override suspend fun setAutoBackupIntervalDays(value: Int) {
        if (value !in AutoBackupPreferences.INTERVAL_DAYS) return
        safeWriter {
            autoBackup = autoBackup.copy { intervalDays = value }
        }
    }

    override suspend fun setAutoBackupKeepCount(value: Int) {
        if (value !in AutoBackupPreferences.KEEP_COUNTS) return
        safeWriter {
            autoBackup = autoBackup.copy { keepCount = value }
        }
    }

    override suspend fun setAutoBackupLastResult(result: AutoBackupResult?) {
        safeWriter {
            if (result == null) {
                clearLastAutoBackupResult()
                autoBackupConsecutiveFailures = 0
            } else {
                lastAutoBackupResult = result.toProto()
                when (result) {
                    is AutoBackupResult.Success -> autoBackupConsecutiveFailures = 0
                    is AutoBackupResult.Failure -> autoBackupConsecutiveFailures += 1
                }
            }
        }
    }

    override suspend fun setAllowQueueOnLowBattery(value: Boolean) {
        safeWriter { allowQueueOnLowBattery = value }
    }

    private fun Flow<UserPreferencesProto>.ioExceptionCatcherOnRead(): Flow<UserPreferencesProto> {
        return this.catch { e ->
            Log.e(TAG, "Failed to read user preferences", e)
            when (e) {
                is IOException -> emit(getDefaultInstance())
                else -> throw e
            }
        }
    }

    private suspend inline fun safeWriter(
        crossinline action: UserPreferencesProtoKt.Dsl.() -> Unit
    ) {
        storeLock.withShared {
            withContext(ioDispatcher) {
                try {
                    dataStore.updateData { currentPreferences ->
                        currentPreferences.copy {
                            action()
                        }
                    }
                } catch (e: IOException) {
                    Log.e(TAG, "Failed to update user preferences", e)
                }
            }
        }
    }
}
