package com.shiny.music.playback.lossless

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

class AlacDecoderTest {
    private fun md5OfDecoded(name: String): String {
        val file = ByteBuffer.wrap(javaClass.classLoader!!.getResourceAsStream("alac/$name.bin")!!.use { it.readBytes() })
        val config = AlacConfig.parse(ByteArray(24).also(file::get))!!
        val decoder = AlacDecoder(config)
        val output = ByteBuffer.allocate(config.frameLength * config.channels * config.outputBytes).order(ByteOrder.LITTLE_ENDIAN)
        val digest = MessageDigest.getInstance("MD5")
        while (file.hasRemaining()) {
            val packet = ByteArray(file.getInt()).also(file::get)
            output.clear()
            decoder.decode(packet, packet.size, output)
            digest.update(output.array(), 0, output.position())
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    @Test fun matchesFfmpegBitForBit() {
        assertEquals("210fd8c19034cd4f909f0c8622efe398", md5OfDecoded("s16"))
        assertEquals("08d261cfa3c2542bd4d033770ad66068", md5OfDecoded("s24"))
        assertEquals("0c50c8dbbe619480774ea7bd33736b66", md5OfDecoded("mono16"))
    }

    @Test fun refusesBrokenInput() {
        assertNull(AlacConfig.parse(ByteArray(24)))
        val cookie = ByteBuffer.allocate(24).putInt(4096).put(0).put(16).put(40).put(10).put(14).put(2)
            .putShort(255).putInt(0).putInt(0).putInt(44_100).array()
        val decoder = AlacDecoder(AlacConfig.parse(cookie)!!)
        val random = java.util.Random(1)
        repeat(500) {
            val junk = ByteArray(200).also(random::nextBytes)
            junk[0] = 0x20
            assertThrows(IOException::class.java) { decoder.decode(junk, junk.size, ByteBuffer.allocate(4096 * 4)) }
        }
    }
}
