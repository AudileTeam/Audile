package com.mrsep.musicrecognizer.feature.recognition.car

import com.mrsep.musicrecognizer.core.domain.preferences.PreferencesRepository
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import android.text.format.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import android.Manifest
import android.app.PendingIntent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.support.v4.media.MediaBrowserCompat.MediaItem
import android.support.v4.media.MediaDescriptionCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media.MediaBrowserServiceCompat
import com.mrsep.musicrecognizer.core.domain.preferences.TrackFilter
import com.mrsep.musicrecognizer.core.domain.recognition.model.RecognitionStatus
import com.mrsep.musicrecognizer.core.domain.track.TrackRepository
import com.mrsep.musicrecognizer.feature.recognition.MutableRecognitionStatusHolder
import com.mrsep.musicrecognizer.feature.recognition.di.CarStatusHolder
import com.mrsep.musicrecognizer.feature.recognition.service.AudioCaptureServiceMode
import com.mrsep.musicrecognizer.feature.recognition.service.RecognitionControlService
import com.mrsep.musicrecognizer.feature.recognition.service.ext.getCachedImageOrNull
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import android.content.ComponentName
import android.content.ServiceConnection
import android.os.IBinder
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.channels.awaitClose
import javax.inject.Inject
import com.mrsep.musicrecognizer.core.strings.R as StringsR
import com.mrsep.musicrecognizer.core.ui.R as UiR

private const val TAG = "CarMediaBrowserService"

/**
 * Exposes Audile as a media app to Android Auto.
 *
 * Pressing play starts a one-time microphone recognition through [RecognitionControlService];
 * the result is shown on the car's now-playing screen. The session never plays audio and never
 * requests audio focus, so the radio keeps playing while the song is being identified.
 */
@AndroidEntryPoint
class CarMediaBrowserService : MediaBrowserServiceCompat() {

    @Inject
    @CarStatusHolder
    internal lateinit var statusHolder: MutableRecognitionStatusHolder

    @Inject
    lateinit var trackRepository: TrackRepository

    @Inject
    lateinit var preferencesRepository: PreferencesRepository

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private lateinit var session: MediaSessionCompat

    /** Overrides the recognition status when a recognition could not be started. */
    private val blockedState = MutableStateFlow<CarScreenState.Blocked?>(null)
    private var startWatchdogJob: Job? = null

    /** Follows the library's "Show recognition date" option. */
    private val showRecognitionDate = MutableStateFlow(false)

    override fun onCreate() {
        super.onCreate() // Required by hilt injection
        session = MediaSessionCompat(this, TAG).apply {
            setCallback(SessionCallback())
            packageManager.getLaunchIntentForPackage(packageName)?.let { launchIntent ->
                setSessionActivity(
                    PendingIntent.getActivity(
                        this@CarMediaBrowserService,
                        0,
                        launchIntent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                )
            }
            isActive = true
        }
        sessionToken = session.sessionToken
        serviceScope.launch {
            preferencesRepository.userPreferencesFlow
                .map { preferences -> preferences.showRecognitionDateInLibrary }
                .distinctUntilChanged()
                .collect { show ->
                    showRecognitionDate.value = show
                    notifyChildrenChanged(MEDIA_ID_RECENT)
                }
        }
        serviceScope.launch {
            combine(statusHolder.status, blockedState, showRecognitionDate) { status, blocked, showDate ->
                (blocked ?: status.toCarScreenState()) to showDate
            }.collectLatest { (state, showDate) -> render(state, showDate) }
        }
        serviceScope.launch {
            // A recognition started elsewhere (phone, widget) replaces a stale error
            statusHolder.status.collect { status ->
                if (status !is RecognitionStatus.Ready) blockedState.value = null
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        session.isActive = false
        session.release()
        statusHolder.resetFinalStatus()
        super.onDestroy()
    }

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?): BrowserRoot {
        // Android Auto and System UI ask for the "recently played" root to show a resumable media card.
        // Offering the recognize item there keeps Audile on the overview with a working play button.
        if (rootHints?.getBoolean(BrowserRoot.EXTRA_RECENT) == true) {
            return BrowserRoot(MEDIA_ID_RECENT_ROOT, Bundle().apply { putBoolean(BrowserRoot.EXTRA_RECENT, true) })
        }
        val extras = Bundle().apply {
            // Show the recent tracks as a list rather than a grid
            putInt(CONTENT_STYLE_BROWSABLE_HINT, CONTENT_STYLE_LIST_ITEM_HINT_VALUE)
            putInt(CONTENT_STYLE_PLAYABLE_HINT, CONTENT_STYLE_LIST_ITEM_HINT_VALUE)
        }
        return BrowserRoot(MEDIA_ID_ROOT, extras)
    }

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaItem>>) {
        when (parentId) {
            MEDIA_ID_ROOT -> result.sendResult(mutableListOf(recognizeItem(), recentTracksFolder()))
            MEDIA_ID_RECENT_ROOT -> result.sendResult(mutableListOf(recognizeItem()))
            MEDIA_ID_RECENT -> {
                result.detach()
                serviceScope.launch {
                    val showDate = preferencesRepository.userPreferencesFlow.first().showRecognitionDateInLibrary
                    val previews = trackRepository
                        .getPreviewsByFilterFlow(TrackFilter.getDefault())
                        .first()
                        .take(RECENT_TRACKS_LIMIT)
                    result.sendResult(
                        previews.mapTo(mutableListOf()) { preview ->
                            MediaItem(
                                MediaDescriptionCompat.Builder()
                                    .setMediaId(MEDIA_ID_TRACK_PREFIX + preview.id)
                                    .setTitle(preview.title)
                                    .setSubtitle(artistLine(preview.artist, preview.recognitionDate, showDate))
                                    .build(),
                                // Not playable: Audile has nothing to play, the list is for reference
                                0
                            )
                        }
                    )
                }
            }
            else -> result.sendResult(mutableListOf())
        }
    }

    private fun recognizeItem() = MediaItem(
        MediaDescriptionCompat.Builder()
            .setMediaId(MEDIA_ID_RECOGNIZE)
            .setTitle(getString(StringsR.string.car_recognize_item_title))
            .setSubtitle(getString(StringsR.string.car_recognize_item_subtitle))
            .setIconUri(resourceUri(UiR.drawable.ic_retro_microphone))
            .build(),
        MediaItem.FLAG_PLAYABLE
    )

    private fun recentTracksFolder() = MediaItem(
        MediaDescriptionCompat.Builder()
            .setMediaId(MEDIA_ID_RECENT)
            .setTitle(getString(StringsR.string.car_recent_tracks))
            .build(),
        MediaItem.FLAG_BROWSABLE
    )

    /** Appends the recognition time in the user's locale and 12/24-hour setting if [showDate] is set. */
    private fun artistLine(artist: String, recognitionDate: Instant, showDate: Boolean): String {
        if (!showDate) return artist
        val zone = ZoneId.systemDefault()
        val locale = Locale.getDefault()
        val skeleton = CarTimestamp.skeleton(
            instant = recognitionDate,
            today = LocalDate.now(zone),
            zone = zone,
            is24Hour = DateFormat.is24HourFormat(this),
        )
        val formatter = DateTimeFormatter
            .ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
            .withZone(zone)
        return CarTimestamp.withArtist(artist, formatter.format(recognitionDate))
    }

    private fun resourceUri(resId: Int): Uri = Uri.Builder()
        .scheme("android.resource")
        .authority(resources.getResourcePackageName(resId))
        .appendPath(resources.getResourceTypeName(resId))
        .appendPath(resources.getResourceEntryName(resId))
        .build()

    private fun startRecognition() {
        if (statusHolder.status.value is RecognitionStatus.Recognizing) return
        val micGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        if (!micGranted) {
            blockedState.value = CarScreenState.Blocked(
                StringsR.string.car_permission_title,
                StringsR.string.car_permission_message
            )
            return
        }
        blockedState.value = null
        try {
            RecognitionControlService.startRecognition(this, AudioCaptureServiceMode.Microphone)
        } catch (e: Exception) {
            // e.g. ForegroundServiceStartNotAllowedException
            Log.e(TAG, "Failed to start recognition service", e)
            showStartFailed()
            return
        }
        // The service may also refuse to go foreground with microphone access and stop itself
        startWatchdogJob?.cancel()
        startWatchdogJob = serviceScope.launch {
            delay(START_TIMEOUT_MS)
            if (statusHolder.status.value !is RecognitionStatus.Recognizing &&
                statusHolder.status.value !is RecognitionStatus.Done
            ) {
                Log.w(TAG, "Recognition didn't start within ${START_TIMEOUT_MS}ms")
                showStartFailed()
            }
        }
    }

    private fun showStartFailed() {
        blockedState.value = CarScreenState.Blocked(
            StringsR.string.car_start_failed_title,
            StringsR.string.car_start_failed_message
        )
    }

    private fun cancelRecognition() {
        startWatchdogJob?.cancel()
        if (statusHolder.status.value is RecognitionStatus.Recognizing) {
            RecognitionControlService.cancelRecognition(this)
        }
    }

    private suspend fun render(state: CarScreenState, showDate: Boolean) {
        when (state) {
            is CarScreenState.Listening, is CarScreenState.Match, is CarScreenState.Failure ->
                startWatchdogJob?.cancel()
            CarScreenState.Idle, is CarScreenState.Blocked -> Unit
        }
        val metadata = MediaMetadataCompat.Builder()
        val playback = PlaybackStateCompat.Builder()
            .setActions(PLAY_ACTIONS)
        when (state) {
            CarScreenState.Idle -> {
                metadata.putText(MediaMetadataCompat.METADATA_KEY_TITLE, getString(StringsR.string.car_idle_title))
                metadata.putText(MediaMetadataCompat.METADATA_KEY_ARTIST, getString(StringsR.string.car_idle_subtitle))
                playback.setState(PlaybackStateCompat.STATE_PAUSED, UNKNOWN_POSITION, 0f)
            }

            is CarScreenState.Listening -> {
                metadata.putText(MediaMetadataCompat.METADATA_KEY_TITLE, getString(StringsR.string.main_screen_listening))
                val subtitle = getString(
                    if (state.extraTime) {
                        StringsR.string.notification_listening_subtitle_extra_time
                    } else {
                        StringsR.string.notification_listening_subtitle
                    }
                )
                metadata.putText(MediaMetadataCompat.METADATA_KEY_ARTIST, subtitle)
                playback.setActions(LISTENING_ACTIONS)
                    .addCustomAction(
                        CUSTOM_ACTION_CANCEL,
                        getString(StringsR.string.car_cancel),
                        UiR.drawable.rounded_close_24
                    )
                    // Android Auto only makes a session its current media source (the card on
                    // the overview) once it reports PLAYING. No audio focus is requested, so the
                    // car radio keeps playing while we listen.
                    .setState(PlaybackStateCompat.STATE_PLAYING, UNKNOWN_POSITION, 1f)
                session.setMetadata(metadata.build())
                session.setPlaybackState(playback.build())
                // Runs until the state changes (collectLatest cancels this render)
                showSoundLevel(metadata, subtitle)
                return
            }

            is CarScreenState.Match -> {
                metadata.putString(MediaMetadataCompat.METADATA_KEY_MEDIA_ID, MEDIA_ID_TRACK_PREFIX + state.trackId)
                metadata.putText(MediaMetadataCompat.METADATA_KEY_TITLE, state.title)
                metadata.putText(
                    MediaMetadataCompat.METADATA_KEY_ARTIST,
                    artistLine(state.artist, state.recognitionDate, showDate)
                )
                state.album?.let { metadata.putText(MediaMetadataCompat.METADATA_KEY_ALBUM, it) }
                playback.setState(PlaybackStateCompat.STATE_PAUSED, UNKNOWN_POSITION, 0f)
                // Publish the text right away, the artwork follows once it's decoded
                session.setMetadata(metadata.build())
                session.setPlaybackState(playback.build())
                state.artworkUrl?.let { url ->
                    getCachedImageOrNull(url, allowHardware = false, ARTWORK_SIZE_PX, ARTWORK_SIZE_PX)
                }?.let { bitmap ->
                    metadata.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, bitmap)
                    session.setMetadata(metadata.build())
                }
                return
            }

            is CarScreenState.Failure -> {
                metadata.putText(MediaMetadataCompat.METADATA_KEY_TITLE, getString(state.titleRes))
                metadata.putText(MediaMetadataCompat.METADATA_KEY_ARTIST, getString(StringsR.string.widget_tap_to_try_again))
                playback.setState(PlaybackStateCompat.STATE_PAUSED, UNKNOWN_POSITION, 0f)
            }

            is CarScreenState.Blocked -> {
                metadata.putText(MediaMetadataCompat.METADATA_KEY_TITLE, getString(state.titleRes))
                metadata.putText(MediaMetadataCompat.METADATA_KEY_ARTIST, getString(state.messageRes))
                playback.setState(PlaybackStateCompat.STATE_ERROR, UNKNOWN_POSITION, 0f)
                    .setErrorMessage(PlaybackStateCompat.ERROR_CODE_APP_ERROR, getString(state.messageRes))
            }
        }
        session.setMetadata(metadata.build())
        session.setPlaybackState(playback.build())
    }

    /** Shows the live microphone level next to [subtitle], so the driver sees that Audile hears the music. */
    private suspend fun showSoundLevel(metadata: MediaMetadataCompat.Builder, subtitle: String) = coroutineScope {
        val latestLevel = MutableStateFlow(0f)
        launch { soundLevelFlow().collect { latestLevel.value = it } }
        val history = ArrayDeque<Float>(CarSoundMeter.PEAK_WINDOW)
        while (isActive) {
            history.addLast(latestLevel.value)
            if (history.size > CarSoundMeter.PEAK_WINDOW) history.removeFirst()
            metadata.putText(
                MediaMetadataCompat.METADATA_KEY_ARTIST,
                "$subtitle  ${CarSoundMeter.render(history)}"
            )
            session.setMetadata(metadata.build())
            delay(SOUND_LEVEL_INTERVAL_MS)
        }
    }

    /**
     * Sound level of the running recognition. Binds without BIND_AUTO_CREATE,
     * so it never starts the recognition service on its own.
     */
    private fun soundLevelFlow(): Flow<Float> = callbackFlow {
        val connection = object : ServiceConnection {
            private var job: Job? = null

            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                val binder = service as? RecognitionControlService.MainScreenBinder ?: return
                job = launch { binder.soundLevel.collect { send(it) } }
            }

            override fun onServiceDisconnected(name: ComponentName) {
                job?.cancel()
            }
        }
        val isBound = bindService(
            RecognitionControlService.bindMainScreenIntent(this@CarMediaBrowserService),
            connection,
            0
        )
        awaitClose { if (isBound) unbindService(connection) }
    }

    private inner class SessionCallback : MediaSessionCompat.Callback() {
        override fun onPlay() = startRecognition()

        override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
            if (mediaId == MEDIA_ID_RECOGNIZE) startRecognition()
        }

        // Voice: "Hey Google, play Audile" ends up here with an empty query
        override fun onPlayFromSearch(query: String?, extras: Bundle?) = startRecognition()

        override fun onPause() = cancelRecognition()

        override fun onStop() = cancelRecognition()

        override fun onCustomAction(action: String?, extras: Bundle?) {
            if (action == CUSTOM_ACTION_CANCEL) cancelRecognition()
        }
    }

    internal companion object {
        const val MEDIA_ID_ROOT = "root"
        const val MEDIA_ID_RECOGNIZE = "recognize"
        const val MEDIA_ID_RECENT = "recent"
        const val MEDIA_ID_RECENT_ROOT = "recent_root"
        const val MEDIA_ID_TRACK_PREFIX = "track:"
        private const val CUSTOM_ACTION_CANCEL = "cancel"

        private const val RECENT_TRACKS_LIMIT = 20
        private const val START_TIMEOUT_MS = 4_000L
        private const val ARTWORK_SIZE_PX = 512
        private const val SOUND_LEVEL_INTERVAL_MS = 250L
        private const val UNKNOWN_POSITION = PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN

        private const val PLAY_ACTIONS = PlaybackStateCompat.ACTION_PLAY or
                PlaybackStateCompat.ACTION_PLAY_PAUSE or
                PlaybackStateCompat.ACTION_PLAY_FROM_MEDIA_ID or
                PlaybackStateCompat.ACTION_PLAY_FROM_SEARCH
        private const val LISTENING_ACTIONS = PlaybackStateCompat.ACTION_PAUSE or
                PlaybackStateCompat.ACTION_STOP or
                PlaybackStateCompat.ACTION_PLAY_PAUSE

        // Android Auto content style hints
        private const val CONTENT_STYLE_BROWSABLE_HINT = "android.media.browse.CONTENT_STYLE_BROWSABLE_HINT"
        private const val CONTENT_STYLE_PLAYABLE_HINT = "android.media.browse.CONTENT_STYLE_PLAYABLE_HINT"
        private const val CONTENT_STYLE_LIST_ITEM_HINT_VALUE = 1
    }
}
