package com.mrsep.musicrecognizer.core.audio.audiorecord.soundsource

import android.media.AudioFormat
import android.media.AudioRecord

internal object SoundSourceConfigProvider {

    val config by lazy {
        val sampleRates = intArrayOf(
            48_000,
            44_100,
        )
        val channelMask = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        for (sampleRate in sampleRates) {
            val minBufferSize = AudioRecord.getMinBufferSize(sampleRate, channelMask, encoding)
            if (minBufferSize > 0) {
                val format = AudioFormat.Builder()
                    .setChannelMask(channelMask)
                    .setEncoding(encoding)
                    .setSampleRate(sampleRate)
                    .build()
                return@lazy SoundSourceConfig(format, minBufferSize)
            }
        }
        null
    }
}
