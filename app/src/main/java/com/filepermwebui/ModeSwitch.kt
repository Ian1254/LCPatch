package com.lcpatch

internal data class ModeSwitch(val root: Boolean, val translation: Boolean, val mods: Boolean) {
    val movesFiles get() = translation || mods
    val content get() = listOfNotNull(if (translation) "漢化" else null, if (mods) "遊戲模組" else null).joinToString("和")

    // Use sibling renames. A user-disabled translation stays in its own disabled directory.
    fun command(cache: String, stop: String): String {
        require(movesFiles && cache.startsWith('/') && '\'' !in cache)
        val paths = listOfNotNull(if (translation) "Localize/cn" else null, if (mods) "LCPatchMods" else null)
        val pairs = paths.map {
            val live = "'$cache/$it'"
            val parked = "'$cache/$it.mode-paused'"
            if (root) parked to live else live to parked
        }
        return buildString {
            appendLine("set -e")
            for ((from, to) in pairs) {
                appendLine("if [ -e $from ] && [ -e $to ]; then echo '目標目錄已存在，已保留原檔'; exit 1; fi")
                for (path in listOf(from, to)) {
                    appendLine("if [ -L $path ] || { [ -e $path ] && [ ! -d $path ]; }; then echo '快取路徑異常，已保留原檔'; exit 1; fi")
                }
            }
            appendLine(stop)
            appendLine("first=0")
            pairs.forEachIndexed { i, (from, to) ->
                appendLine("if [ -d $from ]; then")
                appendLine("  if ! mv $from $to; then")
                if (i > 0) appendLine("    if [ \"\$first\" = 1 ]; then mv ${pairs.first().second} ${pairs.first().first}; fi")
                appendLine("    exit 1")
                appendLine("  fi")
                if (i == 0) appendLine("  first=1")
                appendLine("fi")
                appendLine("if [ ! -d $to ]; then echo missing-$i; fi")
            }
        }
    }
}
