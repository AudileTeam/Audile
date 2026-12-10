package com.mrsep.musicrecognizer.car

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaControllerCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import com.mrsep.musicrecognizer.core.strings.R as StringsR

/**
 * Connects to the car media service the same way Android Auto does
 * and drives a recognition through the media session.
 */
@RunWith(AndroidJUnit4::class)
class CarMediaBrowserServiceTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var browser: MediaBrowserCompat
    private lateinit var controller: MediaControllerCompat

    @Before
    fun connect() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(context.packageName, Manifest.permission.RECORD_AUDIO)
        val connected = CountDownLatch(1)
        onMain {
            browser = MediaBrowserCompat(
                context,
                ComponentName(context, SERVICE_CLASS),
                object : MediaBrowserCompat.ConnectionCallback() {
                    override fun onConnected() = connected.countDown()
                },
                null
            )
            browser.connect()
        }
        assertTrue("Media browser did not connect", connected.await(10, TimeUnit.SECONDS))
        controller = MediaControllerCompat(context, browser.sessionToken)
    }

    @After
    fun disconnect() {
        onMain { browser.disconnect() }
    }

    @Test
    fun rootOffersRecognizeItemAndRecentFolder() {
        assertEquals("root", browser.root)
        val latch = CountDownLatch(1)
        var items: List<MediaBrowserCompat.MediaItem> = emptyList()
        onMain {
            browser.subscribe(browser.root, object : MediaBrowserCompat.SubscriptionCallback() {
                override fun onChildrenLoaded(parentId: String, children: MutableList<MediaBrowserCompat.MediaItem>) {
                    items = children
                    latch.countDown()
                }
            })
        }
        assertTrue(latch.await(10, TimeUnit.SECONDS))
        assertEquals(listOf("recognize", "recent"), items.map { it.mediaId })
        assertTrue(items[0].isPlayable)
        assertTrue(items[1].isBrowsable)
    }

    @Test
    fun recentRootOffersRecognizeItemForMediaCard() {
        val connected = CountDownLatch(1)
        lateinit var recentBrowser: MediaBrowserCompat
        onMain {
            recentBrowser = MediaBrowserCompat(
                context,
                ComponentName(context, SERVICE_CLASS),
                object : MediaBrowserCompat.ConnectionCallback() {
                    override fun onConnected() = connected.countDown()
                },
                android.os.Bundle().apply {
                    putBoolean(androidx.media.MediaBrowserServiceCompat.BrowserRoot.EXTRA_RECENT, true)
                }
            )
            recentBrowser.connect()
        }
        assertTrue(connected.await(10, TimeUnit.SECONDS))
        assertEquals("recent_root", recentBrowser.root)
        val latch = CountDownLatch(1)
        var items: List<MediaBrowserCompat.MediaItem> = emptyList()
        onMain {
            recentBrowser.subscribe(recentBrowser.root, object : MediaBrowserCompat.SubscriptionCallback() {
                override fun onChildrenLoaded(parentId: String, children: MutableList<MediaBrowserCompat.MediaItem>) {
                    items = children
                    latch.countDown()
                }
            })
        }
        assertTrue(latch.await(10, TimeUnit.SECONDS))
        onMain { recentBrowser.disconnect() }
        assertEquals(listOf("recognize"), items.map { it.mediaId })
        assertTrue(items.single().isPlayable)
    }

    @Test
    fun idleSessionInvitesToPressPlay() {
        waitFor("idle state") { controller.playbackState?.state == PlaybackStateCompat.STATE_PAUSED }
        assertEquals(context.getString(StringsR.string.car_idle_title), title())
        assertTrue(controller.playbackState.actions and PlaybackStateCompat.ACTION_PLAY != 0L)
    }

    @Test
    fun playListensAndFinishesWithResult() {
        waitFor("idle state") { controller.playbackState?.state == PlaybackStateCompat.STATE_PAUSED }
        controller.transportControls.playFromMediaId("recognize", null)
        waitFor("listening", 10) { controller.playbackState?.state == PlaybackStateCompat.STATE_BUFFERING }
        assertEquals(context.getString(StringsR.string.main_screen_listening), title())

        // The emulator microphone records silence, so any finished result (match or failure) is fine
        waitFor("result", 90) { controller.playbackState?.state != PlaybackStateCompat.STATE_BUFFERING }
        assertEquals(PlaybackStateCompat.STATE_PAUSED, controller.playbackState.state)
        assertNotEquals(context.getString(StringsR.string.main_screen_listening), title())
    }

    @Test
    fun pauseCancelsRecognition() {
        waitFor("idle state") { controller.playbackState?.state == PlaybackStateCompat.STATE_PAUSED }
        controller.transportControls.play()
        waitFor("listening", 10) { controller.playbackState?.state == PlaybackStateCompat.STATE_BUFFERING }
        controller.transportControls.pause()
        waitFor("cancelled", 10) { title() == context.getString(StringsR.string.car_idle_title) }
        assertEquals(PlaybackStateCompat.STATE_PAUSED, controller.playbackState.state)
    }

    private fun title() = controller.metadata?.getString(MediaMetadataCompat.METADATA_KEY_TITLE)

    private fun onMain(block: () -> Unit) {
        val done = CountDownLatch(1)
        mainHandler.post { block(); done.countDown() }
        done.await(5, TimeUnit.SECONDS)
    }

    private fun waitFor(what: String, seconds: Long = 5, condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds)
        while (System.nanoTime() < deadline) {
            if (condition()) return
            Thread.sleep(100)
        }
        throw AssertionError("Timed out waiting for $what (state=${controller.playbackState?.state}, title=${title()})")
    }

    private companion object {
        const val SERVICE_CLASS = "com.mrsep.musicrecognizer.feature.recognition.car.CarMediaBrowserService"
    }
}
