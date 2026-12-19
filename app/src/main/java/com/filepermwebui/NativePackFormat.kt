package com.lcpatch

import java.io.File
import org.json.JSONTokener

/** Scan metadata for PUA too, but only parse language files under Localize. */
internal fun validateNativePack(directory: File, read: (File) -> String = { it.readText() }) {
    require(!File(directory, ".lcpatch-pua").exists()) { "此漢化包包含 PUA 轉碼，請改用無 root 日文字形漢化包" }
    val localizePrefix = File(directory, "Localize").path + File.separator
    var found = false
    for (file in directory.walkTopDown()) {
        if (!file.extension.equals("json", true) || !file.isFile) continue
        val text = read(file)
        require(decodePuaUnicodeEscapes(text).none { it.code in 0xE000..0xF8FF }) {
            "無 root 模式無法顯示 PUA 字元，請匯入已替換日文字形的漢化包"
        }
        if (!file.path.startsWith(localizePrefix)) continue
        found = true
        try {
            JSONTokener(text).nextValue()
        } catch (error: Exception) {
            throw IllegalArgumentException("JSON 格式錯誤：${file.name}", error)
        }
    }
    require(found) { "漢化目錄內沒有 JSON 文件" }
}

internal fun nativeExportPath(language: OverrideLanguage): String {
    require(language.id in setOf("jp", "kr")) { "無 root 模式只支援日語與韓語" }
    return "Android/data/com.ProjectMoon.LimbusCompany/files/Assets/Resources_moved/Localize/${language.id}"
}

internal fun nativeLanguageSource(localize: File, language: OverrideLanguage): File {
    require(language.id in setOf("jp", "kr"))
    return localize.listFiles()?.singleOrNull { it.isDirectory && it.name.equals(language.id, true) }
        ?: error("請使用包含 Localize/${language.id} 的無 root 專用漢化包；此包不適用 ${language.label}")
}

internal fun safePackName(value: String): String = value
    .replace(Regex("[\\\\/:*?\"<>|]"), "_")
    .trim().take(80).trimEnd('.')
    .takeIf { it.isNotBlank() && !it.startsWith('.') } ?: "translation"
