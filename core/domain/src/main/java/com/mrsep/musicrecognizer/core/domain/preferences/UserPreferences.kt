package com.mrsep.musicrecognizer.core.domain.preferences

import com.mrsep.musicrecognizer.core.domain.recognition.model.RecognitionProvider
import com.mrsep.musicrecognizer.core.domain.track.model.MusicService

data class UserPreferences(
    val onboardingCompleted: Boolean,
    val currentRecognitionProvider: RecognitionProvider,
    val auddConfig: AuddConfig,
    val acrCloudConfig: AcrCloudConfig,
    val defaultAudioCaptureMode: AudioCaptureMode,
    val mainButtonLongPressAudioCaptureMode: AudioCaptureMode,
    val lastUsedAudioCaptureMode: AudioCaptureMode,
    val usePrerecording: Boolean,
    val useAltDeviceSoundSource: Boolean,
    val fallbackPolicy: FallbackPolicy,
    val autoDeleteSavedRecordingOnMatch: Boolean,
    val recognizeOnStartup: Boolean,
    val requiredMusicServices: List<MusicService>,
    val notificationServiceEnabled: Boolean,
    val floatingButtonEnabled: Boolean,
    val floatingButtonPosition: SnappedWindowPosition,
    val dynamicColorsEnabled: Boolean,
    val artworkBasedThemeEnabled: Boolean,
    val lyricsStyle: LyricsStyle,
    val lyricsSources: List<LyricsSourcePreference>,
    val trackFilter: TrackFilter,
    val hapticFeedback: HapticFeedback,
    val useGridForLibrary: Boolean,
    val useGridForRecognitionQueue: Boolean,
    val showRecognitionDateInLibrary: Boolean,
    val showCreationDateInQueue: Boolean,
    val artistFirstInTrackInfo: Boolean,
    val themeMode: ThemeMode,
    val usePureBlackForDarkTheme: Boolean,
    val autoBackup: AutoBackupPreferences,
    val autoBackupLastResult: AutoBackupResult?,
    val autoBackupConsecutiveFailures: Int,
    val allowQueueOnLowBattery: Boolean,
)

enum class AudioCaptureMode { Microphone, Device, Auto }

enum class FallbackAction(val save: Boolean, val launch: Boolean) {

    Ignore(false, false),
    Save(true, false),
    SaveAndLaunch(true, true);

    operator fun component1() = save
    operator fun component2() = launch
}

enum class ThemeMode { FollowSystem, AlwaysLight, AlwaysDark }

enum class FontSize { Small, Normal, Large, Huge }
