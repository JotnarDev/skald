package dev.jotnar.skald.data.music

import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/** Lectura por posiciones: un archivo (FileChannel) o, en las pruebas, un ByteArray. */
interface Bytes {
    val size: Long
    fun read(pos: Long, n: Int): ByteArray
}

class ChannelBytes(private val ch: FileChannel) : Bytes {
    override val size get() = ch.size()
    override fun read(pos: Long, n: Int): ByteArray {
        val len = minOf(n.toLong(), (size - pos).coerceAtLeast(0)).toInt()
        val buf = ByteBuffer.allocate(len)
        while (buf.hasRemaining()) if (ch.read(buf, pos + buf.position()) < 0) break
        return buf.array().copyOf(buf.position())
    }
}

class ArrayBytes(private val a: ByteArray) : Bytes {
    override val size get() = a.size.toLong()
    override fun read(pos: Long, n: Int) = a.copyOfRange(pos.toInt().coerceAtMost(a.size), (pos + n).toInt().coerceAtMost(a.size))
}

/**
 * Letra incrustada en el archivo de audio: ID3v2 USLT (MP3), comentario Vorbis LYRICS/UNSYNCEDLYRICS
 * (FLAC) o el átomo ©lyr (M4A/ALAC). Si el texto trae marcas [mm:ss] sale sincronizada.
 */
object EmbeddedLyrics {
    private const val MAX_TAG = 4 * 1024 * 1024

    fun read(b: Bytes): String? = runCatching {
        val head = b.read(0, 12)
        when {
            head.size >= 10 && head.startsWith("ID3") -> id3(b)
            head.startsWith("fLaC") -> flac(b)
            head.size >= 8 && String(head, 4, 4, Charsets.ISO_8859_1) == "ftyp" -> mp4(b)
            else -> null
        }
    }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    private fun ByteArray.startsWith(s: String) = size >= s.length && s.indices.all { this[it] == s[it].code.toByte() }
    private fun u8(a: ByteArray, i: Int) = a[i].toInt() and 0xFF
    private fun be32(a: ByteArray, i: Int) = (u8(a, i) shl 24) or (u8(a, i + 1) shl 16) or (u8(a, i + 2) shl 8) or u8(a, i + 3)
    private fun le32(a: ByteArray, i: Int) = u8(a, i) or (u8(a, i + 1) shl 8) or (u8(a, i + 2) shl 16) or (u8(a, i + 3) shl 24)
    private fun syncsafe(a: ByteArray, i: Int) = (u8(a, i) shl 21) or (u8(a, i + 1) shl 14) or (u8(a, i + 2) shl 7) or u8(a, i + 3)

    // --- MP3: ID3v2.3 / 2.4, marco USLT ---
    private fun id3(b: Bytes): String? {
        val h = b.read(0, 10)
        val version = u8(h, 3)
        if (version !in 3..4) return null
        val size = syncsafe(h, 6).coerceAtMost(MAX_TAG)
        val tag = b.read(10, size)
        var i = 0
        if (u8(h, 5) and 0x40 != 0) i += if (version == 4) syncsafe(tag, 0) else be32(tag, 0) + 4 // cabecera extendida
        while (i + 10 <= tag.size) {
            val id = String(tag, i, 4, Charsets.ISO_8859_1)
            if (id[0].code == 0) break
            val len = if (version == 4) syncsafe(tag, i + 4) else be32(tag, i + 4)
            if (len <= 0 || i + 10 + len > tag.size) break
            if (id == "USLT") return uslt(tag.copyOfRange(i + 10, i + 10 + len))
            i += 10 + len
        }
        return null
    }

    /** codificación (1) · idioma (3) · descripción terminada en 0 · texto. */
    fun uslt(f: ByteArray): String? {
        if (f.size < 5) return null
        val enc = u8(f, 0)
        val wide = enc == 1 || enc == 2
        var p = 4
        if (wide) { while (p + 1 < f.size && !(f[p].toInt() == 0 && f[p + 1].toInt() == 0)) p += 2; p += 2 }
        else { while (p < f.size && f[p].toInt() != 0) p++; p += 1 }
        if (p > f.size) return null
        val body = f.copyOfRange(p, f.size)
        val cs = when (enc) { 0 -> Charsets.ISO_8859_1; 1 -> Charsets.UTF_16; 2 -> Charsets.UTF_16BE; else -> Charsets.UTF_8 }
        return String(body, cs).trimEnd('\u0000')
    }

    // --- FLAC: bloque VORBIS_COMMENT ---
    private fun flac(b: Bytes): String? {
        var pos = 4L
        while (pos + 4 <= b.size) {
            val h = b.read(pos, 4)
            val last = u8(h, 0) and 0x80 != 0
            val type = u8(h, 0) and 0x7F
            val len = (u8(h, 1) shl 16) or (u8(h, 2) shl 8) or u8(h, 3)
            if (type == 4) return vorbis(b.read(pos + 4, len.coerceAtMost(MAX_TAG)))
            if (last) break
            pos += 4 + len
        }
        return null
    }

    fun vorbis(c: ByteArray): String? {
        var i = 4 + le32(c, 0)
        val n = le32(c, i); i += 4
        val found = HashMap<String, String>()
        repeat(n) {
            if (i + 4 > c.size) return@repeat
            val len = le32(c, i); i += 4
            if (len < 0 || i + len > c.size) return@repeat
            val kv = String(c, i, len, Charsets.UTF_8); i += len
            val k = kv.substringBefore('=').uppercase()
            if (k == "LYRICS" || k == "UNSYNCEDLYRICS" || k == "SYNCEDLYRICS") found[k] = kv.substringAfter('=')
        }
        return found["SYNCEDLYRICS"] ?: found["LYRICS"] ?: found["UNSYNCEDLYRICS"]
    }

    // --- MP4: moov/udta/meta/ilst/©lyr/data ---
    private fun mp4(b: Bytes): String? {
        val moov = atom(b, 0, b.size, "moov") ?: return null
        val udta = atom(b, moov.first, moov.second, "udta") ?: return null
        val meta = atom(b, udta.first, udta.second, "meta") ?: return null
        val ilst = atom(b, meta.first + 4, meta.second, "ilst") ?: return null // meta tiene 4 bytes de versión
        val lyr = atom(b, ilst.first, ilst.second, "©lyr") ?: return null
        val data = atom(b, lyr.first, lyr.second, "data") ?: return null
        val len = (data.second - data.first - 8).toInt().coerceIn(0, MAX_TAG)
        return String(b.read(data.first + 8, len), Charsets.UTF_8)
    }

    /** Busca un átomo hijo entre [from, to): devuelve (inicio del contenido, fin). */
    private fun atom(b: Bytes, from: Long, to: Long, name: String): Pair<Long, Long>? {
        var pos = from
        while (pos + 8 <= to) {
            val h = b.read(pos, 16)
            var size = be32(h, 0).toLong() and 0xFFFFFFFFL
            val type = String(h, 4, 4, Charsets.ISO_8859_1)
            var header = 8
            if (size == 1L && h.size >= 16) { size = ((be32(h, 8).toLong() and 0xFFFFFFFFL) shl 32) or (be32(h, 12).toLong() and 0xFFFFFFFFL); header = 16 }
            if (size == 0L) size = to - pos
            if (size < header) return null
            if (type == name) return (pos + header) to (pos + size)
            pos += size
        }
        return null
    }
}
