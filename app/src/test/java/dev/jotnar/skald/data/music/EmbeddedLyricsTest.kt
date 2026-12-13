package dev.jotnar.skald.data.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream

class EmbeddedLyricsTest {
    private fun be32(v: Int) = byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())
    private fun le32(v: Int) = byteArrayOf(v.toByte(), (v ushr 8).toByte(), (v ushr 16).toByte(), (v ushr 24).toByte())
    private fun syncsafe(v: Int) = byteArrayOf((v shr 21 and 0x7F).toByte(), (v shr 14 and 0x7F).toByte(), (v shr 7 and 0x7F).toByte(), (v and 0x7F).toByte())
    private fun bytes(vararg parts: ByteArray) = ByteArrayOutputStream().apply { parts.forEach { write(it) } }.toByteArray()

    private fun mp3(frame: ByteArray, version: Int = 3): ByteArray {
        val size = if (version == 4) syncsafe(frame.size) else be32(frame.size)
        val tit2 = bytes("TIT2".toByteArray(), if (version == 4) syncsafe(3) else be32(3), byteArrayOf(0, 0), byteArrayOf(3) + "Hi".toByteArray())
        val tag = bytes(tit2, "USLT".toByteArray(), size, byteArrayOf(0, 0), frame)
        return bytes("ID3".toByteArray(), byteArrayOf(version.toByte(), 0, 0), syncsafe(tag.size), tag, ByteArray(64))
    }

    @Test fun mp3Utf8AndUtf16() {
        val utf8 = bytes(byteArrayOf(3), "eng".toByteArray(), byteArrayOf(0), "[00:01.00] Glass harbour\n[00:05.50] Lights".toByteArray())
        val l = Lrc.parse(EmbeddedLyrics.read(ArrayBytes(mp3(utf8)))!!)!!
        assertEquals(true, l.synced)
        assertEquals(5500L, l.lines[1].startMs)
        val utf16 = bytes(byteArrayOf(1), "spa".toByteArray(), byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0, 0), "Canción\nsin tiempo".toByteArray(Charsets.UTF_16))
        assertEquals("Canción\nsin tiempo", EmbeddedLyrics.read(ArrayBytes(mp3(utf16, version = 4))))
    }

    @Test fun flacVorbisComment() {
        val vendor = "ref".toByteArray()
        val c1 = "TITLE=Song".toByteArray(); val c2 = "LYRICS=line one\nline two".toByteArray()
        val vc = bytes(le32(vendor.size), vendor, le32(2), le32(c1.size), c1, le32(c2.size), c2)
        val streaminfo = bytes(byteArrayOf(0, 0, 0, 34), ByteArray(34))
        val block = bytes(byteArrayOf(0x84.toByte(), (vc.size shr 16).toByte(), (vc.size shr 8).toByte(), vc.size.toByte()), vc)
        assertEquals("line one\nline two", EmbeddedLyrics.read(ArrayBytes(bytes("fLaC".toByteArray(), streaminfo, block))))
    }

    @Test fun mp4LyricsAtom() {
        fun atom(type: String, body: ByteArray) = bytes(be32(body.size + 8), type.toByteArray(Charsets.ISO_8859_1), body)
        val data = atom("data", bytes(be32(1), be32(0), "Words here".toByteArray()))
        val ilst = atom("ilst", atom("©lyr", data))
        val meta = atom("meta", bytes(be32(0), ilst))
        val file = bytes(atom("ftyp", "M4A 0000".toByteArray()), atom("mdat", ByteArray(100)), atom("moov", bytes(atom("mvhd", ByteArray(20)), atom("udta", meta))))
        assertEquals("Words here", EmbeddedLyrics.read(ArrayBytes(file)))
    }

    @Test fun nothingInOtherFiles() {
        assertNull(EmbeddedLyrics.read(ArrayBytes("OggS....".toByteArray())))
        assertNull(EmbeddedLyrics.read(ArrayBytes(mp3(bytes(byteArrayOf(3), "eng".toByteArray(), byteArrayOf(0))))))
    }
}
