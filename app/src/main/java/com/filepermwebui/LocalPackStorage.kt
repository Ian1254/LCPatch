package com.lcpatch

import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** App-owned packs; replacing a pack preserves the previous copy on failure. */
internal class LocalPackStorage(private val root: File) {
    // Different repository instances share the same packs and transaction names.
    private companion object { val lock = Any() }

    private fun <T> locked(action: () -> T): T = synchronized(lock) {
        require(!Files.isSymbolicLink(root.toPath())) { "無效的漢化包目錄" }
        action()
    }

    private fun validName(name: String) = name.isNotBlank() && !name.startsWith('.') && '/' !in name && '\\' !in name

    // Only the backup was published. A .next directory may still be incomplete.
    private fun recover(target: File): File {
        val old = File(root, ".${target.name}.old")
        if (Files.notExists(target.toPath(), NOFOLLOW_LINKS) && Files.isDirectory(old.toPath(), NOFOLLOW_LINKS)) {
            Files.move(old.toPath(), target.toPath())
        }
        return target
    }

    fun list(): List<File> = locked {
        if (Files.notExists(root.toPath(), NOFOLLOW_LINKS)) return@locked emptyList()
        (root.list() ?: throw IOException("無法讀取漢化包目錄")).forEach { entry ->
            if (entry.startsWith('.') && entry.endsWith(".old")) {
                val name = entry.removeSuffix(".old").removePrefix(".")
                if (validName(name)) {
                    try {
                        recover(File(root, name))
                    } catch (_: IOException) {
                        // Keep other packs visible; retry this backup on the next access.
                    }
                }
            }
        }
        (root.listFiles() ?: throw IOException("無法讀取漢化包目錄")).filter { validName(it.name) && Files.isDirectory(it.toPath(), NOFOLLOW_LINKS) }
            .sortedBy { it.name.lowercase() }
    }

    private fun requirePack(directory: File) {
        check(Files.isDirectory(directory.toPath(), NOFOLLOW_LINKS)) { "找不到指定的已下載漢化包" }
        // copyRecursively would otherwise follow nested links.
        Files.find(directory.toPath(), Int.MAX_VALUE, { _, attrs -> attrs.isSymbolicLink }).use {
            require(!it.findAny().isPresent) { "漢化包內含符號連結" }
        }
    }

    fun read(path: String): DownloadedTranslation = locked {
        val file = recover(validatedPackPath(root, path))
        // A metadata refresh must not walk every file in every installed pack.
        check(Files.isDirectory(file.toPath(), NOFOLLOW_LINKS)) { "找不到指定的已下載漢化包" }
        val script = File(file, ".lcpatch-script").takeIf(File::isFile)?.readText()?.trim()
            ?.takeIf { it in setOf("簡體", "繁體") } ?: "日文字形"
        DownloadedTranslation(file.name, file.absolutePath, script, File(file, ".lcpatch-pua").isFile,
            readLocalPackVersion(file))
    }

    fun downloaded(): List<DownloadedTranslation> = locked {
        list().map { file ->
            try {
                read(file.absolutePath)
            } catch (_: Exception) {
                // Keep damaged directories visible so users can delete or replace them.
                DownloadedTranslation(file.name, file.absolutePath)
            }
        }
    }

    fun stage(path: String, target: File) = locked {
        val source = recover(validatedPackPath(root, path))
        requirePack(source)
        removeTree(target)
        check(source.copyRecursively(target)) { "無法複製漢化包" }
    }

    fun delete(path: String) = locked {
        val target = validatedPackPath(root, path)
        // Remove the fallback first so deletion cannot be undone on reopen.
        removeTree(File(root, ".${target.name}.old"))
        removeTree(File(root, ".${target.name}.next"))
        removeTree(target)
    }

    private fun removeTree(target: File) {
        if (Files.notExists(target.toPath(), NOFOLLOW_LINKS)) return
        Files.walkFileTree(target.toPath(), object : SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                Files.delete(file)
                return FileVisitResult.CONTINUE
            }
            override fun postVisitDirectory(directory: Path, error: IOException?): FileVisitResult {
                if (error != null) throw error
                Files.delete(directory)
                return FileVisitResult.CONTINUE
            }
        })
    }

    fun replace(source: File, name: String, consumeSource: Boolean = false): File = locked {
        require(validName(name))
        require(root.mkdirs() || root.isDirectory)
        val target = recover(File(root, name))
        val hasLive = Files.isDirectory(target.toPath(), NOFOLLOW_LINKS)
        require(hasLive || Files.notExists(target.toPath(), NOFOLLOW_LINKS)) { "無效的漢化包路徑" }
        val next = File(root, ".$name.next")
        val old = File(root, ".$name.old")
        requirePack(source)
        removeTree(next)
        // Downloads and imports use disposable staging directories on the same volume.
        if (!consumeSource || !source.renameTo(next)) {
            check(source.copyRecursively(next)) { "無法儲存漢化" }
        }
        removeTree(old)
        if (hasLive) Files.move(target.toPath(), old.toPath())
        try {
            Files.move(next.toPath(), target.toPath())
        } catch (error: IOException) {
            recover(target)
            throw error
        }
        try {
            removeTree(old)
        } catch (_: IOException) {
            // Already published. The next replace or delete retries cleanup before moving the live pack.
        }
        target
    }
}

internal suspend fun zipDirectory(
    directory: File, output: OutputStream, language: OverrideLanguage? = null,
    progress: suspend (ApplyProgress) -> Unit = {}
) {
    ZipOutputStream(output.buffered()).use { zip ->
        val files = directory.walkTopDown().filter {
            it.isFile && (language == null || it.extension.equals("json", true))
        }.toList()
        require(files.isNotEmpty()) { "漢化包沒有可套用的語言文件" }
        val names = hashSetOf<String>()
        val buffer = ByteArray(64 * 1024)
        val stage = "正在整理${language?.label.orEmpty()}覆蓋文件"
        progress(ApplyProgress(stage, 0, files.size))
        files.forEachIndexed { index, file ->
            val relative = file.relativeTo(directory)
            val name = if (language == null) relative.invariantSeparatorsPath else
                File(relative.parentFile, correctedLanguageFileName(relative.name, language.prefix)).invariantSeparatorsPath
            require(names.add(name.lowercase())) { "漢化包內有同名語言文件：$name" }
            zip.putNextEntry(ZipEntry(name))
            file.inputStream().use { input ->
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    zip.write(buffer, 0, count)
                }
            }
            zip.closeEntry()
            if (index == files.lastIndex || (index + 1) % 16 == 0) progress(ApplyProgress(stage, index + 1, files.size))
        }
    }
}

/** Only direct, non-hidden pack directories may be deleted; reject aliases and escapes. */
internal fun validatedPackPath(root: File,path: String): File {
    val base=root.canonicalFile
    val candidate=File(path).absoluteFile
    require(candidate.name.isNotBlank() && !candidate.name.startsWith(".")) {"無效的漢化包路徑"}
    require(candidate.parentFile==root.absoluteFile && candidate.parentFile?.canonicalFile==base && candidate.canonicalFile==File(base,candidate.name)) {"漢化包路徑超出下載目錄"}
    return candidate
}
