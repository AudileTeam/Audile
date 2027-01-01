package com.mrsep.musicrecognizer.core.domain.track.model

import io.kotest.matchers.shouldBe
import org.junit.Test

internal class TrackInfoFormatTest {

    @Test
    fun titleFirstByDefault() {
        formatTitleAndArtist(title = "Blinding Lights", artist = "The Weeknd", artistFirst = false) shouldBe
                "Blinding Lights - The Weeknd"
    }

    @Test
    fun artistFirstWhenEnabled() {
        formatTitleAndArtist(title = "Blinding Lights", artist = "The Weeknd", artistFirst = true) shouldBe
                "The Weeknd - Blinding Lights"
    }
}
