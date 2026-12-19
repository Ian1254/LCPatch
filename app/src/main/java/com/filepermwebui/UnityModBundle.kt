package com.lcpatch

import net.jpountz.lz4.LZ4Factory
import java.io.*
import java.nio.ByteBuffer
import java.nio.ByteOrder

private fun ByteBuffer.skipBytes(n: Int) {
    require(n in 0..remaining())
    position(position() + n)
}

private fun ByteBuffer.zString(): String {
    val start = position()
    while (get().toInt() != 0) require(position() - start <= 512)
    return String(array(), start, position() - start - 1, Charsets.UTF_8)
}

private fun RandomAccessFile.readBlock(packed: Int, size: Int, flags: Int): ByteArray {
    require(packed in 1..(8 shl 20) && size in 1..(8 shl 20))
    val bytes = ByteArray(packed).also { readFully(it) }
    return when (flags and 63) {
        0 -> bytes.also { require(packed == size) }
        2, 3 -> ByteArray(size).also {
            val written = LZ4Factory.safeInstance().safeDecompressor().decompress(bytes, 0, packed, it, 0, size)
            require(written == size)
        }
        else -> error("不支援此 UnityFS 壓縮格式")
    }
}

internal data class BundleEntry(val offset: Long, val size: Long, val flags: Int, val name: String)
internal data class TextureEntry(val id: Long, val offset: Long, val size: Int)

// UnityFS v7/8. Keep expanded blocks on disk so a large bundle need not fit in the Java heap.
internal class UnityModBundle private constructor(
    private val data: File, private val header: ByteArray, private val entries: List<BundleEntry>
) {
    companion object {
        fun open(input: File, scratch: File): UnityModBundle = RandomAccessFile(input, "r").use { file ->
            val h = ByteBuffer.wrap(ByteArray(128).also { file.readFully(it) })
            require(h.zString() == "UnityFS" && h.int in 7..8) { "不支援此 UnityFS 版本" }
            h.zString()
            h.zString()
            val header = h.array().copyOf(h.position())
            require(h.long == file.length())
            val packed = h.int
            val size = h.int
            val flags = h.int
            val start = (h.position() + 15L) and -16L
            file.seek(if (flags and 128 != 0) file.length() - packed else start)
            val info = ByteBuffer.wrap(file.readBlock(packed, size, flags))
            if (flags and 128 != 0) file.seek(start)
            if (flags and 512 != 0) file.seek((file.filePointer + 15) and -16L)
            info.skipBytes(16)
            val count = info.int.also { require(it in 1..32768) }
            scratch.outputStream().buffered().use { out ->
                var total = 0L
                repeat(count) {
                    val raw = info.int
                    val stored = info.int
                    val kind = info.short.toInt()
                    total += raw
                    require(raw > 0 && stored > 0 && total <= 512L shl 20)
                    if (kind and 63 == 0) {
                        require(stored == raw)
                        var left = raw
                        val buffer = ByteArray(minOf(raw, 65536))
                        while (left > 0) {
                            val n = minOf(left, buffer.size)
                            file.readFully(buffer, 0, n)
                            out.write(buffer, 0, n)
                            left -= n
                        }
                    } else out.write(file.readBlock(stored, raw, kind))
                }
            }
            val entries = List(info.int.also { require(it in 1..64) }) {
                BundleEntry(info.long, info.long, info.int, info.zString()).also {
                    require(it.offset >= 0 && it.size in 1..(scratch.length() - it.offset))
                }
            }
            UnityModBundle(scratch, header, entries)
        }
    }

    // SerializedFile v22, little endian. Only class 28 (Texture2D) is eligible.
    fun textures(): List<TextureEntry> = RandomAccessFile(data, "r").use { file ->
        val cab = entries.single { it.flags and 4 != 0 }
        file.seek(cab.offset)
        val h = ByteBuffer.wrap(ByteArray(48).also { file.readFully(it) })
        require(h.getInt(8) == 22 && h.get(16).toInt() == 0)
        val base = h.getLong(32)
        require(base in 49L..minOf(cab.size, 16L shl 20))
        val meta = ByteBuffer.wrap(ByteArray(base.toInt() - 48).also { file.readFully(it) }).order(ByteOrder.LITTLE_ENDIAN)
        meta.zString()
        meta.skipBytes(4)
        val tree = meta.get().toInt() != 0
        val types = IntArray(meta.int.also { require(it in 1..16384) }) {
            val type = meta.int
            meta.skipBytes(if (type == 114) 35 else 19)
            if (tree) {
                val nodes = meta.int.also { require(it in 0..500000) }
                val strings = meta.int.also { require(it in 0..meta.remaining()) }
                meta.skipBytes(nodes * 32 + strings)
                meta.skipBytes(meta.int.also { require(it in 0..16384) } * 4)
            }
            type
        }
        buildList {
            repeat(meta.int.also { require(it in 0..300000) }) {
                meta.skipBytes((-meta.position()) and 3)
                val id = meta.long
                val offset = meta.long
                val length = meta.int
                val type = types[meta.int]
                require(length >= 0 && offset in 0..(cab.size - base - length))
                if (type == 28) add(TextureEntry(id, cab.offset + base + offset, length))
            }
        }
    }

    fun read(entry: TextureEntry, limit: Int = 512): ByteArray = RandomAccessFile(data, "r").use { f ->
        f.seek(entry.offset)
        ByteArray(minOf(entry.size, limit)).also { f.readFully(it) }
    }

    private val stream = entries.last().takeIf { last ->
        last.name.endsWith(".resS") && entries.dropLast(1).all { it.offset + it.size <= last.offset }
    }

    // Only select textures backed by the resource stream that save() can extend.
    fun mobileTexture(entry: TextureEntry): ModTexture? = mobileTexture(read(entry, 704))

    private fun mobileTexture(bytes: ByteArray): ModTexture? {
        val stream = stream ?: return null
        val texture = ModTexture.parse(bytes, mobile = true) ?: return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val p = (buf.int + 7) and -4
        val offset = buf.getLong(p + 92)
        val length = buf.getInt(p + 104)
        if (texture.pixelSize <= 0 || offset !in 0L..(stream.size - texture.pixelSize) ||
            length !in 1..256 || p + 108 + length > bytes.size) return null
        if (!bytes.decodeToString(p + 108, p + 108 + length).endsWith("/" + stream.name)) return null
        return texture
    }

    // Append pixels to the last resource stream. All other object offsets and references stay intact.
    fun replace(entry: TextureEntry, texture: ModTexture, rgba: ByteArray) {
        val stream = requireNotNull(stream)
        val bytes = read(entry, 704)
        val current = mobileTexture(bytes)
        require(current != null && current.key == texture.key &&
            current.width == texture.width && current.height == texture.height) { "遊戲資源已變更，請重試" }
        require(rgba.size == texture.width * texture.height * 4)
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val p = (buf.int + 7) and -4
        RandomAccessFile(data, "rw").use { f ->
            val offset = (f.length() + 15) and -16L
            require(offset + rgba.size <= 768L shl 20 && offset >= stream.offset + stream.size)
            buf.putInt(p + 12, rgba.size)
            buf.putInt(p + 20, 4) // RGBA32
            buf.putInt(p + 24, 1)
            buf.putLong(p + 92, offset - stream.offset)
            buf.putInt(p + 100, rgba.size)
            f.seek(entry.offset)
            f.write(bytes)
            f.seek(offset)
            f.write(rgba)
        }
    }

    fun save(output: File) {
        val length = data.length()
        val info = ByteArrayOutputStream()
        DataOutputStream(info).use { out ->
            out.write(ByteArray(16))
            val blocks = ((length + 131071) / 131072).toInt()
            out.writeInt(blocks)
            repeat(blocks) { i ->
                val size = minOf(131072L, length - i * 131072L).toInt()
                out.writeInt(size)
                out.writeInt(size)
                out.writeShort(0)
            }
            out.writeInt(entries.size)
            entries.forEachIndexed { i, e ->
                out.writeLong(e.offset)
                out.writeLong(if (i == entries.lastIndex) length - e.offset else e.size)
                out.writeInt(e.flags)
                out.write(e.name.toByteArray())
                out.writeByte(0)
            }
        }
        val headerSize = (header.size + 20 + 15) and -16
        val padding = (-info.size()) and 15
        output.parentFile!!.mkdirs()
        DataOutputStream(output.outputStream().buffered()).use { out ->
            out.write(header)
            out.writeLong(headerSize + info.size() + padding + length)
            out.writeInt(info.size())
            out.writeInt(info.size())
            out.writeInt(0x240)
            out.write(ByteArray(headerSize - header.size - 20))
            info.writeTo(out)
            out.write(ByteArray(padding))
            data.inputStream().use { it.copyTo(out) }
        }
    }
}
