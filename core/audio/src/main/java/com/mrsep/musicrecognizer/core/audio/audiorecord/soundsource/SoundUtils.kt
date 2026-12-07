package com.mrsep.musicrecognizer.core.audio.audiorecord.soundsource

import java.nio.ByteBuffer
import java.nio.ByteOrder

fun ByteArray.toShortArray(): ShortArray {
    val output = ShortArray(size / Short.SIZE_BYTES)
    ByteBuffer.wrap(this).order(ByteOrder.nativeOrder()).asShortBuffer().get(output)
    return output
}
