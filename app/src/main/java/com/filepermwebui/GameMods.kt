package com.lcpatch

import org.json.JSONArray
import org.json.JSONObject
import org.tukaani.xz.XZInputStream
import java.io.*
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.zip.CheckedInputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

internal enum class ModAction { Toggle, Up, Down, Delete }
internal data class GameMod(val id: String, val name: String, val enabled: Boolean, val kind: String,
                            val files: Int, val skipped: Int)

private const val LIMIT = 512L * 1024 * 1024
internal val bankName = Regex("""[A-Za-z0-9_ .!()-]{1,160}\.bank""")
private val carraKey = Regex("""(?:^|/)([0-9a-f]{32})/(?:[0-9a-f]{32}/)?(-?\d{1,20})(?:\.\d+)?$""")
private val bundleKey = Regex("""(?:^|/)([0-9a-f]{32})(?:/[0-9a-f]{32})?/__data$""")

private fun InputStream.saveLimited(out: File, max: Long) {
    val buffer = ByteArray(65536)
    out.outputStream().buffered().use { stream ->
        var total = 0L
        while (true) {
            val n = read(buffer)
            if (n < 0) break
            total += n
            require(total <= max) { "模組解壓後超過大小限制" }
            stream.write(buffer, 0, n)
        }
    }
}

// Never execute installers or use archive paths as destination paths.
private class PcModReader(val dir: File) {
    private var budget = LIMIT * 3
    private var entries = 0
    private val formats = linkedSetOf<String>()
    var files = 0
    var skipped = 0
    val kind get() = formats.joinToString(" / ")

    fun bank(name: String, input: File) {
        require(bankName.matches(name) && !name.startsWith('.')) { "不支援此音效檔名" }
        RandomAccessFile(input, "r").use { f ->
            require(f.length() >= 20 && f.readInt() == 0x52494646 &&
                Integer.reverseBytes(f.readInt()).toLong() == f.length() - 8 &&
                f.readInt() == 0x46455620) { "FMOD Bank 格式錯誤或檔案不完整" }
        }
        val out = File(dir, name)
        require(!out.exists() && input.renameTo(out)) { "音效檔重複或無法儲存" }
        formats += "FMOD"
        files++
    }

    private fun texture(group: String, id: Long, bytes: ByteArray) {
        if (ModTexture.parse(bytes) == null) { skipped++; return }
        val target = File(dir, "$group.$id.tex")
        require(!target.exists()) { "模組包含重複貼圖" }
        require(files < 2048) { "模組內容過大" }
        target.writeBytes(bytes)
        files++
    }

    fun archive(source: File, depth: Int = 0) {
        require(depth <= 2) { "壓縮檔層級過多" }
        ZipFile(source).use { zip ->
            fun extract(item: ZipEntry, dest: File, xz: Boolean = false) {
                require(item.size in 0..LIMIT) { "模組檔案過大" }
                val crc = CRC32()
                CheckedInputStream(zip.getInputStream(item), crc).use { stream ->
                    if (xz) XZInputStream(stream, 80 * 1024).use { it.saveLimited(dest, minOf(budget, 32L shl 20)) }
                    else stream.saveLimited(dest, minOf(budget, LIMIT))
                }
                require(crc.value == item.crc && (xz || item.size == dest.length())) { "壓縮檔內容損毀" }
                budget -= dest.length()
            }
            val items = zip.entries()
            while (items.hasMoreElements()) {
                require(++entries <= 8192) { "模組檔案過多" }
                val entry = items.nextElement()
                if (entry.isDirectory) continue
                val path = entry.name.replace('\\', '/')
                val name = path.substringAfterLast('/')
                val carra = carraKey.find(path)
                val bundle = bundleKey.find(path)
                val temp = File(dir, "part-$depth.tmp")
                when {
                    carra != null -> {
                        formats += if ('.' in name) "Carra2" else "Carra"
                        extract(entry, temp, xz = true)
                        texture(carra.groupValues[1], carra.groupValues[2].toLong(), temp.readBytes())
                    }
                    name.endsWith(".carra", true) || name.endsWith(".carra2", true) -> {
                        extract(entry, temp)
                        archive(temp, depth + 1)
                    }
                    name.endsWith(".bank") -> {
                        extract(entry, temp)
                        bank(name, temp)
                    }
                    bundle != null && "Uninstallation/" !in path -> {
                        extract(entry, temp)
                        val scratch = File(dir, "expanded.tmp")
                        val data = UnityModBundle.open(temp, scratch)
                        budget -= scratch.length()
                        require(budget >= 0) { "模組解壓後過大" }
                        val originals = mutableMapOf<Long, ByteArray>()
                        val baseline = zip.getEntry(path.replace("Installation/", "Uninstallation/"))
                        if (baseline != null && baseline.name != entry.name) {
                            val base = File(dir, "base.tmp")
                            extract(baseline, base)
                            val raw = File(dir, "original.tmp")
                            val original = UnityModBundle.open(base, raw)
                            budget -= raw.length()
                            require(budget >= 0)
                            for (t in original.textures()) {
                                if (t.size <= 32 shl 20)
                                    originals[t.id] = original.read(t, t.size).sha256()
                            }
                            base.delete()
                            raw.delete()
                        }
                        formats += if (baseline != null && baseline.name != entry.name) "Lunartique" else "UnityFS"
                        for (t in data.textures()) {
                            if (t.size > 32 shl 20) { skipped++; continue }
                            val bytes = data.read(t, t.size)
                            if (originals[t.id]?.contentEquals(bytes.sha256()) == true) continue
                            texture(bundle.groupValues[1], t.id, bytes)
                        }
                        scratch.delete()
                    }
                }
                temp.delete()
            }
        }
    }

    private fun ByteArray.sha256() = java.security.MessageDigest.getInstance("SHA-256").digest(this)
}

internal class GameModStore(val root: File) {
    private val index = File(root, "mods.json")

    fun list(): List<GameMod> {
        if (!index.exists()) return emptyList()
        val array = JSONArray(index.readText())
        return List(array.length()) { i ->
            val item = array.getJSONObject(i)
            val id = UUID.fromString(item.getString("id")).toString()
            GameMod(id, item.getString("name"), item.getBoolean("enabled"), item.getString("kind"),
                item.getInt("files"), item.getInt("skipped"))
        }
    }

    private fun save(mods: List<GameMod>): List<GameMod> {
        val entries = JSONArray()
        mods.forEach {
            entries.put(JSONObject().put("id", it.id).put("name", it.name).put("kind", it.kind)
                .put("enabled", it.enabled).put("files", it.files).put("skipped", it.skipped))
        }
        val temp = File(root, "mods.tmp")
        temp.writeText(entries.toString())
        Files.move(temp.toPath(), index.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        return mods
    }

    fun importPc(name: String, input: InputStream): List<GameMod> {
        val mods = list()
        val fileName = name.substringAfterLast('/').take(180)
        val names = mods.mapTo(hashSetOf()) { it.name }
        var label = fileName
        var suffix = 2
        while (label in names) label = "$fileName (${suffix++})"
        val id = UUID.randomUUID().toString()
        val folder = File(root, id)
        check(folder.mkdirs()) { "無法建立模組目錄" }
        try {
            val source = File(folder, "input.tmp")
            input.saveLimited(source, LIMIT)
            val reader = PcModReader(folder)
            if (fileName.endsWith(".bank")) reader.bank(fileName, source) else reader.archive(source)
            source.delete()
            require(reader.files > 0) { "找不到相容的 Carra、UnityFS 貼圖或 FMOD 音效" }
            return save(mods + GameMod(id, label, false, reader.kind, reader.files, reader.skipped))
        } catch (error: Throwable) {
            folder.deleteRecursively()
            throw error
        }
    }

    fun change(id: String, action: ModAction): List<GameMod> {
        val mods = list().toMutableList()
        val i = mods.indexOfFirst { it.id == id }
        require(i >= 0) { "模組不存在" }
        val mod = mods[i]
        when (action) {
            ModAction.Toggle -> mods[i] = mod.copy(enabled = !mod.enabled)
            ModAction.Up -> if (i > 0) mods.add(i - 1, mods.removeAt(i))
            ModAction.Down -> if (i < mods.lastIndex) mods.add(i + 1, mods.removeAt(i))
            ModAction.Delete -> mods.removeAt(i)
        }
        save(mods)
        if (action == ModAction.Delete) File(root, mod.id).deleteRecursively()
        return mods
    }
}
