package com.lcpatch

import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE

/** Every mutable container file is beneath the host's private filesDir. */
internal class ContainerFiles(filesDir: File) {
    val root = File(filesDir, "container-runtime")
    val runtime = File(root, "Localize/cn")
    val disabled = File(root, "Localize/.lcpatch-cn-disabled")
    val log = File(root, "lcpatch-native.log")
    val packs = File(root, "packs")
    val staging = File(root, "staging")
    private val operationLock = File(root, ".operation.lock")

    fun <T> locked(action: () -> T): T = synchronized(lock) {
        check(root.mkdirs() || root.isDirectory)
        FileChannel.open(operationLock.toPath(), CREATE, WRITE).use { channel ->
            channel.lock().use { action() }
        }
    }

    fun selected(enabled: Boolean): File = if (enabled) runtime else disabled

    fun install(source: File, enabled: Boolean, stopGame: () -> Unit = {}) = locked {
        check(source.walkTopDown().any { it.isFile && it.extension.equals("json", true) }) { "漢化目錄沒有 JSON" }
        stopGame()
        replaceDirectory(source, selected(enabled))
    }

    fun setEnabled(enabled: Boolean, stopGame: () -> Unit = {}) = locked {
        stopGame()
        val from = selected(!enabled)
        val to = selected(enabled)
        if (!from.exists()) {
            check(!enabled || to.isDirectory) { "尚未套用容器漢化" }
        } else {
            check(!to.exists()) { "容器啟用與停用目錄同時存在，請重新套用" }
            move(from, to)
        }
    }

    companion object {
        private val lock = Any()

        fun move(source: File, target: File) {
            check(target.parentFile!!.mkdirs() || target.parentFile!!.isDirectory)
            Files.move(source.toPath(), target.toPath(), ATOMIC_MOVE)
        }

        /** Stage beside the destination; recover the previous generation after an interrupted swap. */
        fun replaceDirectory(source: File, target: File) {
            check(target.parentFile!!.mkdirs() || target.parentFile!!.isDirectory)
            val next = File(target.parentFile, ".${target.name}.next")
            val old = File(target.parentFile, ".${target.name}.old")
            if (!target.exists() && old.exists()) move(old, target)
            next.deleteRecursively()
            try {
                source.copyRecursively(next, overwrite = false)
                publishDirectory(next, target)
            } finally { next.deleteRecursively() }
        }

        fun publishDirectory(staged: File, target: File) {
            val old = File(target.parentFile, ".${target.name}.old")
            if (!target.exists() && old.exists()) move(old, target)
            old.deleteRecursively()
            if (target.exists()) move(target, old)
            try { move(staged, target) } catch (error: Exception) {
                if (old.exists()) move(old, target)
                throw error
            }
            old.deleteRecursively()
        }
    }
}
