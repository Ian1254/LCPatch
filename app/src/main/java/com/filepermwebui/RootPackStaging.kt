package com.lcpatch

import java.io.File

/** Replace only a direct child of the App's private staging directory. */
internal fun rootPackStagingCommand(source: File, target: File, staging: File, uid: Int): String {
    val root = staging.canonicalFile
    val destination = target.canonicalFile
    // The external source may only be readable by Root under scoped storage.
    // Normalize its spelling without resolving it through the App's filesystem access.
    val origin = source.absoluteFile.toPath().normalize().toFile()
    require(destination != root && destination.parentFile == root) { "無效的漢化暫存目錄" }
    require(destination == File(root, target.name)) { "漢化暫存目錄不可為符號連結" }
    require(!origin.toPath().startsWith(destination.toPath()) &&
        !destination.toPath().startsWith(origin.toPath())) { "漢化來源與暫存目錄不可重疊" }
    require(uid >= 0) { "無效的 App UID" }
    fun quote(value: String) = "'" + value.replace("'", "'\\''") + "'"
    val output = quote(destination.absolutePath)
    // Root-owned leftovers cannot reliably be removed with File.deleteRecursively().
    // Copy contents into an empty directory so cp never nests a new pack in an old one.
    return "test -d ${quote(origin.absolutePath)} && rm -rf -- $output && mkdir -p -- $output && " +
        "cp -R -- ${quote(File(origin, ".").path)} $output && " +
        "chown -R $uid:$uid $output && chmod -R 0755 $output && " +
        "{ restorecon -RF $output 2>/dev/null || true; }"
}

internal fun requireSourcePackVersion(expected: String?, actual: String) {
    require(expected == null || expected == actual) { "漢化包版本不一致（預期 $expected，讀取 $actual），請重新整理後再套用" }
}
