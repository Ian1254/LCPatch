package com.lcpatch

import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** App-owned packs; replacing a pack preserves the previous copy on failure. */
internal class LocalPackStorage(private val root: File) {
    fun list(): List<File> = root.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }
        ?.sortedBy { it.name.lowercase() }.orEmpty()

    fun read(path: String): DownloadedTranslation {
        val file = validatedPackPath(root, path)
        check(file.isDirectory) { "找不到指定的已下載漢化包" }
        val script = File(file, ".lcpatch-script").takeIf(File::isFile)?.readText()?.trim()
            ?.takeIf { it in setOf("簡體", "繁體") } ?: "日文字形"
        return DownloadedTranslation(file.name, file.absolutePath, script, File(file, ".lcpatch-pua").isFile,
            readLocalPackVersion(file))
    }

    fun downloaded(): List<DownloadedTranslation> = list().map { file ->
        try {
            read(file.absolutePath)
        } catch (_: Exception) {
            // Keep damaged directories visible so users can delete or replace them.
            DownloadedTranslation(file.name, file.absolutePath)
        }
    }

    fun stage(path: String, target: File) {
        val source = validatedPackPath(root, path)
        check(source.isDirectory) { "找不到 App 內的漢化目錄" }
        check(target.deleteRecursively()) { "無法清理漢化暫存目錄" }
        source.copyRecursively(target)
    }

    fun delete(path: String) {
        val target=validatedPackPath(root,path)
        if(!java.nio.file.Files.exists(target.toPath(),java.nio.file.LinkOption.NOFOLLOW_LINKS)) return
        java.nio.file.Files.walkFileTree(target.toPath(),object: java.nio.file.SimpleFileVisitor<java.nio.file.Path>() {
            override fun visitFile(file: java.nio.file.Path,attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult {
                java.nio.file.Files.delete(file)
                return java.nio.file.FileVisitResult.CONTINUE
            }
            override fun postVisitDirectory(directory: java.nio.file.Path,error: java.io.IOException?): java.nio.file.FileVisitResult {
                if(error!=null) throw error
                java.nio.file.Files.delete(directory)
                return java.nio.file.FileVisitResult.CONTINUE
            }
        })
        check(!target.exists()) {"無法刪除漢化包"}
    }

    fun replace(source: File, name: String): File {
        require(name.isNotBlank() && name !in setOf(".", "..") && '/' !in name && '\\' !in name)
        require(root.mkdirs() || root.isDirectory)
        val target = File(root, name)
        val next = File(root, ".$name.next")
        val old = File(root, ".$name.old")
        next.deleteRecursively()
        source.copyRecursively(next, overwrite = true)
        old.deleteRecursively()
        if (target.exists()) check(target.renameTo(old)) { "無法保留原有漢化" }
        if (!next.renameTo(target)) {
            if (old.exists()) check(old.renameTo(target)) { "無法還原原有漢化" }
            error("無法儲存漢化")
        }
        old.deleteRecursively()
        return target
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
