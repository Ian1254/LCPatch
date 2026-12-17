package com.lcpatch

import java.io.File
import java.io.FileOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipFile

/** Verify APK CRCs as well as sizes; a receipt alone cannot prove an intact deployment. */
internal class ContainerNativeLibraries(private val target: File) {
    private data class Library(val apk: File, val entry: String, val name: String, val size: Long, val crc: Long)

    private fun manifest(apks: List<File>): List<Library> {
        require(apks.isNotEmpty() && apks.all { it.isFile }) { "遊戲 APK 不完整" }
        val libraries = apks.flatMap { apk -> ZipFile(apk).use { zip ->
            zip.entries().asSequence().filter { !it.isDirectory && it.name.startsWith("lib/arm64-v8a/") && it.name.endsWith(".so") }
                .map { entry ->
                    val name = entry.name.removePrefix("lib/arm64-v8a/")
                    require(name.matches(Regex("[A-Za-z0-9_.+-]+\\.so")) && entry.size > 0 && entry.crc >= 0) { "原生函式庫清單無效" }
                    Library(apk, entry.name, name, entry.size, entry.crc)
                }.toList()
        } }
        require(libraries.map { it.name }.distinct().size == libraries.size) { "APK 含有重複原生函式庫" }
        require(libraries.any { it.name == "libil2cpp.so" } && libraries.any { it.name == "libunity.so" }) { "缺少 arm64 遊戲核心" }
        return libraries
    }

    private fun complete(directory: File, libraries: List<Library>): Boolean =
        directory.list()?.toSet() == libraries.map { it.name }.toSet() && libraries.all { lib ->
            val file = File(directory, lib.name)
            if (!file.isFile || file.length() != lib.size) false else {
                val crc = CRC32()
                file.inputStream().use { input -> val buffer = ByteArray(65536)
                    while (true) { val n = input.read(buffer); if (n < 0) break; crc.update(buffer, 0, n) }
                }
                crc.value == lib.crc
            }
        }

    fun isComplete(apks: List<File>): Boolean = complete(target, manifest(apks))

    /** Caller holds the container lock and has stopped the game before replacing libraries. */
    fun ensure(apks: List<File>) {
        val libraries = manifest(apks)
        if (complete(target, libraries)) return
        check(target.parentFile!!.mkdirs() || target.parentFile!!.isDirectory)
        val staging = File(target.parentFile, ".${target.name}.extract")
        staging.deleteRecursively()
        check(staging.mkdirs())
        try {
            libraries.groupBy { it.apk }.forEach { (apk, entries) -> ZipFile(apk).use { zip ->
                entries.forEach { lib ->
                    val output = File(staging, lib.name)
                    zip.getInputStream(zip.getEntry(lib.entry)).use { input -> FileOutputStream(output).use {
                        check(input.copyTo(it) == lib.size) { "原生函式庫複製不完整" }
                        it.fd.sync()
                    } }
                    check(output.setReadable(true, true) && output.setExecutable(true, true))
                }
            } }
            check(complete(staging, libraries)) { "原生函式庫校驗失敗" }
            ContainerFiles.publishDirectory(staging, target)
        } finally { staging.deleteRecursively() }
    }
}
